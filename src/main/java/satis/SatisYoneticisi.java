package satis;

import exception.BiletSistemiException;
import exception.GecersizKuponException;
import exception.IadeReddedildiException;
import exception.KoltukDoluException;
import exception.OdemeBasarisizException;
import bildirim.MailServisi;
import guvenlik.GuvenlikLogu;
import model.Bilet;
import model.Etkinlik;
import model.EtkinlikKatalogu;
import model.Musteri;
import model.RezervasyonDurumu;
import model.Sepet;
import odeme.Odeme;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Satın alma ve iade işlemlerinin TEK yetkili sınıfı (Singleton).
 * <p>
 * ARAYUZLER.md Bölüm 5: koltuk ve bilet durumu (Etkinlik.doldur/bosalt, Bilet.setDurum,
 * Musteri.biletEkle) yalnızca buradan değiştirilir. Ekranlar karar vermez, sadece bu sınıfı çağırır.
 * <p>
 * Satın alma sırası ("önce kontrol, sonra para, en son değişiklik"):
 * <ol>
 *   <li>Kontrol: müşteri, sepet, etkinlik hâlâ satışta mı, koltuklar hâlâ boş mu, kupon geçerli mi</li>
 *   <li>Ödeme: başarısızsa exception → HİÇBİR ŞEY değişmemiş olur</li>
 *   <li>Değişiklik: koltuklar dolar, biletler müşteriye eklenir, fatura kesilir</li>
 * </ol>
 * Metodlar synchronized: iki satış aynı anda aynı koltuğu alamaz (race condition / TOCTOU önlemi).
 */
public final class SatisYoneticisi {
    /** Etkinliğe bu süreden az kalmışsa iade yapılmaz. */
    public static final int IADE_SON_SAAT = 24;

    private static SatisYoneticisi instance;

    private final List<Fatura> faturalar = new ArrayList<>();
    private long faturaSayaci = 0;
    /** Satış/iade sonrası çağrılır (KayitServisi buraya "dosyaya kaydet" işini bağlar). */
    private Runnable degisiklikDinleyicisi = () -> {};

    /** Ortak veritabanı kipinde dolu; yerel dosya kipinde null. */
    private OrtakKayit ortak;

    private SatisYoneticisi() {}

    /** Kayıt servisi bağlar. */
    public synchronized void setOrtakKayit(OrtakKayit o) { ortak = o; }
    public synchronized OrtakKayit getOrtakKayit() { return ortak; }

    public static synchronized SatisYoneticisi getInstance() {
        if (instance == null) instance = new SatisYoneticisi();
        return instance;
    }

    public void setDegisiklikDinleyicisi(Runnable r) { this.degisiklikDinleyicisi = r == null ? () -> {} : r; }

    /** Başka servisler (ör. kapı kontrolü) veriyi değiştirdiğinde kaydı tetikler. */
    public void kaydetmeyiTetikle() { degisiklikDinleyicisi.run(); }

    // ======================= SATIN ALMA =======================

    public Fatura satinAl(Musteri m, Sepet s, Odeme o) throws BiletSistemiException {
        return satinAl(m, s, o, null);
    }

    /**
     * Sepeti satın alır. Başarılıysa sepet boşaltılır ve fatura döner.
     *
     * @throws KoltukDoluException      koltuk bu arada satıldı
     * @throws GecersizKuponException   kupon geçersiz / deneme sınırı aşıldı
     * @throws OdemeBasarisizException  ödeme reddedildi
     * @throws BiletSistemiException    etkinlik satıştan kalktı vb.
     */
    public synchronized Fatura satinAl(Musteri m, Sepet s, Odeme o, String kuponKodu) throws BiletSistemiException {
        // ---------- 1) KONTROL ----------
        if (m == null) throw new SecurityException("Satın alma için müşteri girişi gerekir.");
        if (s == null || s.isBos()) throw new BiletSistemiException("Sepetiniz boş.");
        if (o == null) throw new OdemeBasarisizException("Ödeme yöntemi seçilmedi.");

        List<Bilet> biletler = s.getBiletler();
        List<Etkinlik> guncelEtkinlikler = new ArrayList<>();
        for (Bilet b : biletler) {
            Etkinlik e = guncelEtkinlik(b);
            if (!e.getDate().isAfter(LocalDateTime.now()))
                throw new BiletSistemiException(e.getName() + " etkinliğinin satışı kapandı.");
            if (b.getDurum() != RezervasyonDurumu.AKTIF || e.isDolu(b.getKoltuk()))
                throw new KoltukDoluException(b.getKoltuk().getKod());
            YasKontrolu.kontrolEt(m, e);   // yaş sınırı
            if (b.getKategori() == model.BiletKategorisi.OGRENCI && !OgrenciOnayi.ogrenciMi(m))
                throw new BiletSistemiException("Öğrenci bileti için Profilim sekmesinden öğrenci onayı almalısınız.");
            guncelEtkinlikler.add(e);
        }

        OgrenciOnayi.biletSiniri(m, biletler);

        BigDecimal araToplam = s.toplamTutar();
        IndirimKuponu kupon = null;
        BigDecimal indirim = BigDecimal.ZERO;
        if (kuponKodu != null && !kuponKodu.isBlank()) {
            KuponServisi.sepetKontrol(s);
            kupon = KuponServisi.dogrula(kuponKodu, m);
            indirim = kupon.indirimHesapla(araToplam);
        }
        BigDecimal toplam = araToplam.subtract(indirim);

        // Ortak veritabanı: koltuk/kupon başka bir bilgisayarda alınmış olabilir; para çekilmeden önce sorulur.
        String faturaNo = null;
        if (ortak != null) {
            ortak.satisOncesi(m, biletler, kupon);
            faturaNo = yeniFaturaNo();
        }

        // ---------- 2) ÖDEME ----------
        if (toplam.signum() > 0) {
            try {
                o.ode(toplam);
            } catch (OdemeBasarisizException ex) {
                GuvenlikLogu.kaydet(GuvenlikLogu.Olay.ODEME_REDDEDILDI, m.getKullaniciAdi(),
                        o.getYontemAdi() + " " + toplam + " TL");
                throw ex;   // hiçbir koltuk dolmadı, hiçbir bilet eklenmedi
            }
        }

        // ---------- 3) DEĞİŞİKLİK ----------
        biletler.forEach(Bilet::fiyatiSabitle);
        Fatura f = new Fatura(faturaNo != null ? faturaNo : yeniFaturaNo(), m, biletler, araToplam, indirim,
                kupon == null ? null : kupon.getKod(), toplam, o);
        if (ortak != null) {
            try {
                ortak.satisYaz(f, kupon);   // önce veritabanı: reddederse bellekte hiçbir şey değişmez
            } catch (BiletSistemiException ex) {
                if (toplam.signum() > 0) o.iadeEt(toplam);
                throw ex;
            }
        }
        List<Bilet> eklenenler = new ArrayList<>();
        try {
            for (int i = 0; i < biletler.size(); i++) {
                Bilet b = biletler.get(i);
                guncelEtkinlikler.get(i).doldur(b.getKoltuk().getKod());
                m.biletEkle(b);
                eklenenler.add(b);
            }
        } catch (RuntimeException beklenmeyen) {
            // Telafi (compensating transaction): para alındı ama işlem yarıda kaldıysa her şey geri alınır.
            for (int i = 0; i < eklenenler.size(); i++)
                guncelEtkinlikler.get(i).bosalt(eklenenler.get(i).getKoltuk().getKod());
            if (toplam.signum() > 0) o.iadeEt(toplam);
            throw new BiletSistemiException("Satın alma tamamlanamadı, ödemeniz iade edildi.", beklenmeyen);
        }

        if (kupon != null) KuponServisi.kullanildi(kupon, m.getId());
        faturalar.add(f);
        s.temizle();

        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.SATIS, m.getKullaniciAdi(),
                f.getNo() + " " + biletler.size() + " bilet " + toplam + " TL " + o.getYontemAdi());
        MailServisi.bilgi(m.getEposta(), "Biletleriniz hazır · " + f.getNo(), "Sayın " + m.getAd() + ", " + f.getNo()
                + " numaralı siparişiniz onaylandı.\n" + biletler.size() + " bilet, toplam " + tl(toplam) + " (" + o.getYontemAdi()
                + ").\nQR'ları kimseyle paylaşmayın: ilk okutulan bilet geçerli sayılır. İyi eğlenceler!",
                biletler.stream().map(SatisYoneticisi::qr).toList());
        degisiklikDinleyicisi.run();
        return f;
    }

    // ======================= İADE =======================

    /**
     * Bileti iade eder ve iade edilen tutarı döner. Para, ödemenin yapıldığı yönteme geri gider.
     * Kurallar: bilet bu müşteriye ait olmalı, daha önce iade edilmemiş olmalı,
     * etkinliğe en az 24 saat kalmış olmalı.
     */
    public synchronized BigDecimal iadeEt(Musteri m, Bilet b) throws BiletSistemiException {
        if (m == null || b == null) throw new SecurityException("İade için müşteri girişi gerekir.");

        // Yetki: başkasının biletini iade etmek (IDOR) engellenir.
        boolean sahibi = m.getBiletler().stream().anyMatch(x -> x.getId().equals(b.getId()));
        if (!sahibi) {
            GuvenlikLogu.kaydet(GuvenlikLogu.Olay.YETKISIZ_ISLEM, m.getKullaniciAdi(), "başkasına ait bilet iade denemesi");
            throw new IadeReddedildiException("Bu bilet size ait değil.");
        }
        if (b.getDurum() == RezervasyonDurumu.IADE_EDILDI)
            throw new IadeReddedildiException("Bu bilet zaten iade edilmiş.");
        if (kapi.KapiKontrolu.kullanildiMi(b))
            throw new IadeReddedildiException("Kapıdan giriş yapılmış (kullanılmış) bilet iade edilemez.");

        Etkinlik e = guncelEtkinlik(b);
        if (LocalDateTime.now().plusHours(IADE_SON_SAAT).isAfter(e.getDate()))
            throw new IadeReddedildiException("Etkinliğe " + IADE_SON_SAAT + " saatten az kaldığı için iade yapılamaz.");

        Fatura f = faturaBul(b).orElseThrow(() -> new IadeReddedildiException("Bu biletin faturası bulunamadı."));
        BigDecimal tutar = f.biletinOdenenTutari(b);

        if (ortak != null) ortak.iadeYaz(b);
        b.setDurum(RezervasyonDurumu.IADE_EDILDI);
        e.bosalt(b.getKoltuk().getKod());
        if (tutar.signum() > 0) f.getOdeme().iadeEt(tutar);

        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.IADE, m.getKullaniciAdi(),
                f.getNo() + " " + b.getKoltuk().getKod() + " " + tutar + " TL");
        MailServisi.bilgi(m.getEposta(), "Bilet iadeniz alındı", "Sayın " + m.getAd() + ", " + e.getName() + " · "
                + b.getKoltuk().getKod() + " biletinizin iadesi alındı. " + iadeSuresi(f, tutar), List.of());
        degisiklikDinleyicisi.run();
        return tutar;
    }

    // ======================= YÖNETİCİ İŞLEMLERİ =======================

    /**
     * Kural dışı iade (müşteri hizmetleri istisnası): 24 saat kuralı ve sahiplik kontrolü uygulanmaz.
     * Görevler ayrılığı / içeriden tehdit önlemi: yalnızca ADMIN yapabilir, GEREKÇE ZORUNLUDUR, işlem kimin
     * yaptığıyla birlikte güvenlik kaydına yazılır ve yöneticilere alarm gider. Kapıdan geçmiş bilet iade edilemez.
     */
    public synchronized BigDecimal yoneticiIadesi(Bilet b, String gerekce, model.Kullanici yapan) throws BiletSistemiException {
        if (yapan == null || yapan.getRol() != model.Rol.ADMIN)
            throw new SecurityException("Yönetici iadesini yalnızca ADMIN yapabilir.");
        if (gerekce == null || gerekce.strip().length() < 10)
            throw new IadeReddedildiException("Gerekçe zorunludur (en az 10 karakter).");
        Fatura f = faturaBul(b).orElseThrow(() -> new IadeReddedildiException("Bu biletin faturası bulunamadı."));
        // Veri arada yeniden yüklendiyse ekrandaki bilet eski nesnedir; faturadaki günceli kullanılır.
        String biletId = b.getId();
        b = f.getBiletler().stream().filter(x -> x.getId().equals(biletId)).findFirst().orElseThrow();
        if (b.getDurum() == RezervasyonDurumu.IADE_EDILDI)
            throw new IadeReddedildiException("Bu bilet zaten iade edilmiş.");
        if (kapi.KapiKontrolu.kullanildiMi(b))
            throw new IadeReddedildiException("Kapıdan giriş yapılmış bilet iade edilemez.");
        BigDecimal tutar = f.biletinOdenenTutari(b);
        if (ortak != null) ortak.iadeYaz(b);
        b.setDurum(RezervasyonDurumu.IADE_EDILDI);
        EtkinlikKatalogu.getInstance().bul(b.getEtkinlik().getId()).orElse(b.getEtkinlik()).bosalt(b.getKoltuk().getKod());
        if (tutar.signum() > 0) f.getOdeme().iadeEt(tutar);
        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.YONETICI_IADESI, yapan.getKullaniciAdi(),
                f.getNo() + " " + b.getKoltuk().getKod() + " " + tutar + " TL · gerekçe: " + gerekce.strip());
        MailServisi.bilgi(eposta(f), "Biletiniz iade edildi", "Sayın " + f.getMusteriAdSoyad().split(" ")[0] + ", "
                + b.getEtkinlik().getName() + " · " + b.getKoltuk().getKod() + " biletiniz müşteri hizmetleri tarafından iade edildi. "
                + iadeSuresi(f, tutar), List.of());
        degisiklikDinleyicisi.run();
        return tutar;
    }

    /**
     * Ücretsiz davetiye (basın, misafir). Bilet normal bilet gibi imzalı QR alır ama 0 TL'lik ayrı bir faturayla
     * kaydedilir; raporlarda SATIŞTAN AYRI sayılır, böylece "bedava bilet basma" gizlenemez.
     * Yalnızca ADMIN, gerekçe zorunlu, kayıt + alarm.
     */
    public synchronized Fatura davetiyeOlustur(Etkinlik e, model.Koltuk k, Musteri m, String gerekce, model.Kullanici yapan)
            throws BiletSistemiException {
        if (yapan == null || yapan.getRol() != model.Rol.ADMIN)
            throw new SecurityException("Davetiyeyi yalnızca ADMIN verebilir.");
        if (gerekce == null || gerekce.strip().length() < 5)
            throw new BiletSistemiException("Davetiye gerekçesi zorunludur (ör. 'Basın - X gazetesi').");
        if (e == null || k == null || m == null) throw new BiletSistemiException("Etkinlik, koltuk ve müşteri seçilmelidir.");
        Etkinlik guncel = EtkinlikKatalogu.getInstance().bul(e.getId())
                .orElseThrow(() -> new BiletSistemiException("Etkinlik artık satışta değil."));
        // Veri arada yeniden yüklendiyse formdaki koltuk ve müşteri eski nesnelerdir; günceli bulunur.
        k = guncel.getPlace().getKoltuk(k.getKod());
        if (k == null) throw new BiletSistemiException("Etkinliğin salonu değişmiş; koltuğu yeniden seçin.");
        m = guncelMusteri(m);
        if (guncel.isDolu(k)) throw new KoltukDoluException(k.getKod());
        Bilet b = k.isVip() ? new model.VIPBilet(guncel, k) : new model.StandartBilet(guncel, k);
        b.fiyatiSabitle();
        BigDecimal fiyat = b.fiyatHesapla();
        Fatura f = new Fatura(yeniFaturaNo(), m, List.of(b), fiyat, fiyat, "DAVETIYE", BigDecimal.ZERO,
                new odeme.DavetiyeOdeme(yapan.getKullaniciAdi(), gerekce.strip()));
        if (ortak != null) ortak.satisYaz(f, null);
        guncel.doldur(k.getKod());
        m.biletEkle(b);
        faturalar.add(f);
        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.DAVETIYE_VERILDI, yapan.getKullaniciAdi(),
                guncel.getName() + " " + k.getKod() + " → " + m.getKullaniciAdi() + " · " + gerekce.strip());
        MailServisi.bilgi(m.getEposta(), "Davetiyeniz hazır", "Sayın " + m.getAd() + ", " + guncel.getName()
                + " için davetiyeniz hazır (Koltuk " + k.getKod() + ").", List.of(qr(b)));
        degisiklikDinleyicisi.run();
        return f;
    }

    // ======================= ETKİNLİK İPTALİ =======================

    /**
     * Yönetici bir etkinliği silerse (iptal) o etkinliğe satılmış TÜM aktif biletler otomatik iade edilir:
     * 24 saat kuralı uygulanmaz, para ödeme yöntemine geri gider. Aksi halde müşterinin parası
     * "silinmiş" bir etkinlikte kalırdı. Yalnızca ADMIN yapabilir.
     *
     * @return iade edilen bilet sayısı
     */
    public synchronized int etkinlikIptalEt(Etkinlik e, model.Kullanici yapan) throws BiletSistemiException {
        if (yapan == null || yapan.getRol() != model.Rol.ADMIN)
            throw new SecurityException("Etkinliği yalnızca ADMIN iptal edebilir.");
        if (ortak != null)
            ortak.etkinlikIptalYaz(e, faturalar.stream().flatMap(f -> f.getBiletler().stream())
                    .filter(b -> b.getEtkinlik().getId().equals(e.getId()) && b.getDurum() == RezervasyonDurumu.AKTIF).toList());
        int sayi = 0;
        BigDecimal toplam = BigDecimal.ZERO;
        for (Fatura f : faturalar) {
            BigDecimal faturaIadesi = BigDecimal.ZERO;
            for (Bilet b : f.getBiletler()) {
                if (!b.getEtkinlik().getId().equals(e.getId()) || b.getDurum() != RezervasyonDurumu.AKTIF) continue;
                BigDecimal tutar = f.biletinOdenenTutari(b);
                b.setDurum(RezervasyonDurumu.IADE_EDILDI);
                e.bosalt(b.getKoltuk().getKod());
                if (tutar.signum() > 0) f.getOdeme().iadeEt(tutar);
                faturaIadesi = faturaIadesi.add(tutar);
                toplam = toplam.add(tutar);
                sayi++;
            }
            if (faturaIadesi.signum() > 0)
                MailServisi.bilgi(eposta(f), "Etkinlik iptal edildi", "Sayın " + f.getMusteriAdSoyad().split(" ")[0] + ", " + e.getName()
                        + " etkinliği iptal edildi. Biletleriniz otomatik iade edildi. " + iadeSuresi(f, faturaIadesi), List.of());
        }
        // Kayıttan önce katalogdan çıkar; yoksa kayıt, etkinliği veritabanında yeniden satışa açardı.
        EtkinlikKatalogu.getInstance().bul(e.getId()).ifPresent(EtkinlikKatalogu.getInstance()::remove);
        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.ETKINLIK_IPTAL, yapan.getKullaniciAdi(), e.getName() + " · " + sayi + " bilet · " + toplam + " TL iade");
        degisiklikDinleyicisi.run();
        return sayi;
    }

    /** Etkinliğe satılmış aktif bilet sayısı (silme onayında uyarı göstermek için). */
    public synchronized int aktifBiletSayisi(Etkinlik e) {
        return (int) faturalar.stream().flatMap(f -> f.getBiletler().stream())
                .filter(b -> b.getEtkinlik().getId().equals(e.getId()) && b.getDurum() == RezervasyonDurumu.AKTIF)
                .count();
    }

    /** Yalnızca OrnekSatislar çağırır: ödeme ve bildirim olmadan geçmiş tarihli örnek satış kaydı ekler. */
    synchronized void ornekSatisEkle(Musteri m, List<Bilet> biletler, Odeme o, LocalDateTime tarih) {
        BigDecimal toplam = BigDecimal.ZERO;
        for (Bilet b : biletler) {
            b.getEtkinlik().doldur(b.getKoltuk().getKod());
            m.biletEkle(b);
            b.fiyatiSabitle();
            toplam = toplam.add(b.fiyatHesapla());
        }
        faturaSayaci++;
        faturalar.add(new Fatura(faturaNo(faturaSayaci), m, biletler, toplam, BigDecimal.ZERO, null, toplam, o, tarih));
    }

    // ======================= HESAP SİLME =======================

    public static final String SILINMIS = "Silinmiş Müşteri";

    /** Henüz gerçekleşmemiş bir etkinliğe geçerli bileti var mı? */
    public static boolean gelecekBiletiVar(Musteri m) {
        return m.getBiletler().stream().anyMatch(b -> b.getDurum() == RezervasyonDurumu.AKTIF
                && b.getEtkinlik().getDate().isAfter(LocalDateTime.now()));
    }

    /** Yalnızca HesapServisi çağırır: müşterinin faturaları isimsiz kalır, tutarlar ve biletler değişmez. */
    public synchronized void musteriyiAnonimlestir(Musteri m) throws BiletSistemiException {
        if (gelecekBiletiVar(m)) throw new BiletSistemiException("Yaklaşan etkinliğe bileti olan hesap silinemez.");
        if (ortak != null) ortak.hesapSilYaz(m);
        faturalar.replaceAll(f -> !f.getMusteriId().equals(m.getId()) ? f
                : new Fatura(f.getNo(), f.getTarih(), f.getMusteriId(), SILINMIS, f.getBiletler(), f.getAraToplam(), f.getIndirim(),
                f.getKuponKodu(), f.getToplam(), new odeme.KayitliOdeme(f.getOdeme().getYontemAdi(), "-")));
    }

    // ======================= SORGULAR =======================

    public synchronized List<Fatura> getFaturalar() { return List.copyOf(faturalar); }

    public synchronized List<Fatura> faturalari(Musteri m) {
        return faturalar.stream().filter(f -> f.getMusteriId().equals(m.getId())).toList();
    }

    public synchronized Optional<Fatura> faturaBul(Bilet b) {
        return faturalar.stream().filter(f -> f.iceriyor(b)).findFirst();
    }

    public synchronized long getFaturaSayaci() { return faturaSayaci; }

    /** Kayıt servisi için: dosyadan okunan faturaları geri yükler. */
    public synchronized void geriYukle(List<Fatura> kayit, long sayac) {
        faturalar.clear();
        faturalar.addAll(kayit);
        faturaSayaci = sayac;
    }

    // ======================= YARDIMCI =======================

    /**
     * Biletin etkinliğinin katalogdaki GÜNCEL halini bulur. Yönetici etkinliği düzenlerse katalogda yeni
     * bir nesne oluşabilir (Etkinlik.eskisindenDevral); doluluk her zaman güncel nesneye yazılmalıdır.
     */
    private Etkinlik guncelEtkinlik(Bilet b) throws BiletSistemiException {
        return EtkinlikKatalogu.getInstance().bul(b.getEtkinlik().getId())
                .orElseThrow(() -> new BiletSistemiException(b.getEtkinlik().getName() + " etkinliği artık satışta değil."));
    }

    /** Ödeme yöntemine göre iadenin ne zaman yansıyacağı (gerçek bankacılık süreleri). */
    private static String iadeSuresi(Fatura f, BigDecimal tutar) {
        String t = tl(tutar);
        return switch (f.getOdeme().getYontemAdi()) {
            case "Kredi Kartı" -> t + " kartınıza (" + f.getOdeme().getMaskeliBilgi().replaceAll(" \\(.*\\)", "")
                    + ") 3-7 iş günü içinde yansıyacaktır.";
            case "Havale/EFT" -> t + " hesabınıza 1-3 iş günü içinde gönderilecektir.";
            case "Davetiye" -> "Davetiye ücretsiz olduğu için ücret iadesi yoktur.";
            default -> t + " ödeme yönteminize iade edilecektir.";
        };
    }

    private static MailServisi.Gorsel qr(Bilet b) {
        String kod = kapi.BiletImzasi.kisaKod(b);
        return new MailServisi.Gorsel(b.getEtkinlik().getName() + " · Koltuk " + b.getKoltuk().getKod() + " · "
                + b.getEtkinlik().getDate().format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")) + " · " + kod,
                () -> kapi.QrKod.png(kapi.BiletImzasi.qrIcerigi(b), kod));
    }

    /** Fatura sahibinin adresi; hesabını sildiyse null (mail gitmez). */
    private static String eposta(Fatura f) {
        return model.KullaniciDeposu.getInstance().getKullanicilar().stream().filter(k -> k.getId().equals(f.getMusteriId()))
                .map(model.Kullanici::getEposta).findFirst().orElse(null);
    }

    private static String tl(BigDecimal b) {
        return java.text.NumberFormat.getCurrencyInstance(java.util.Locale.forLanguageTag("tr-TR")).format(b);
    }

    private static Musteri guncelMusteri(Musteri m) {
        return model.KullaniciDeposu.getInstance().getKullanicilar().stream()
                .filter(k -> k.getId().equals(m.getId()) && k instanceof Musteri).map(k -> (Musteri) k).findFirst().orElse(m);
    }

    private String yeniFaturaNo() throws BiletSistemiException {
        faturaSayaci = ortak != null ? ortak.faturaSirasi() : faturaSayaci + 1;
        return faturaNo(faturaSayaci);
    }

    private static String faturaNo(long sira) { return String.format("FTR-%d-%06d", Year.now().getValue(), sira); }
}
