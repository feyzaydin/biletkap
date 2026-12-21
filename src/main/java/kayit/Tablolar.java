package kayit;

import com.biletix.biletix.AfisDeposu;
import com.biletix.biletix.VeriDeposu;
import model.*;
import odeme.KayitliOdeme;
import satis.Fatura;
import satis.IndirimKuponu;
import satis.OgrenciOnayi;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URL;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Uygulama nesneleri ile veritabanı satırları arasındaki çeviri (nesne ↔ ilişkisel eşleme).
 * <p>
 * {@link #satirlar} bellekteki veriyi tablolara döker, {@link #paket} tablolardan aynı nesne ağını kurar. Aynı koltuk,
 * salon ve etkinlik her yerde AYNI nesnedir (Bilet bunu == ile denetler). Dolu koltuklar ayrıca saklanmaz: geçerli
 * biletlerden hesaplanır, bu yüzden doluluk ile satışlar hiçbir zaman çelişmez.
 */
final class Tablolar {
    /** GIZLI: şifreli saklanır. TEKIL: şifreli + benzersizlik denetimi için "_ozet" sütunu. */
    enum Tip { METIN, SAYI, PARA, ZAMAN, GUN, MANTIK, GIZLI, TEKIL }

    /**
     * @param anahtar baştan kaç sütunun satırı belirlediği
     * @param islem   true: yalnızca satış/iade/kapı işlemiyle yazılır, genel kayıtta karşılaştırılmaz
     */
    record Tablo(String ad, int anahtar, boolean islem, String sirala, LinkedHashMap<String, Tip> sutunlar) {
        List<String> anahtarlar() { return new ArrayList<>(sutunlar.keySet()).subList(0, anahtar); }
        String anahtari(Map<String, Object> satir) {
            StringBuilder s = new StringBuilder();
            for (String a : anahtarlar()) s.append(s.isEmpty() ? "" : "|").append(satir.get(a));
            return s.toString();
        }
    }

    /** Bağımlılık sırasıyla: eklerken baştan sona, silerken sondan başa gidilir. */
    static final List<Tablo> HEPSI = List.of(
            tablo("mekan", 1, false, "sira", "id", "ad", "ilce", "adres"),
            tablo("salon", 1, false, "sira", "id", "mekan_id", "ad", "sira_sayisi:SAYI", "sira_koltuk:SAYI", "vip_sira:SAYI", "ayakta:SAYI", "duzen"),
            tablo("sanatci", 1, false, "sira", "id", "ad", "soyad", "yas:SAYI", "bio", "tur"),
            tablo("etkinlik", 1, false, "sira", "id", "tur", "ad", "tarih:ZAMAN", "salon_id", "aciklama", "yas_siniri:SAYI",
                    "fiyat:PARA", "afis", "sure_gun:SAYI", "katalogda:MANTIK"),
            tablo("etkinlik_sanatci", 2, false, "etkinlik_id, no", "etkinlik_id", "no:SAYI", "sanatci_id"),
            tablo("etkinlik_sponsor", 2, false, "etkinlik_id, no", "etkinlik_id", "no:SAYI", "ad"),
            tablo("kullanici", 1, false, "sira", "id", "rol", "kullanici_adi", "sifre_hash", "ad", "soyad", "tc:TEKIL",
                    "telefon:TEKIL", "eposta:TEKIL", "dogum:GIZLI", "ogrenci_eposta:TEKIL", "ogrenci_bitis:GUN"),
            tablo("kupon", 1, false, "sira", "kod", "yuzde:SAYI", "son_gun:GUN", "toplam_limit:SAYI"),
            tablo("sepet_bilet", 1, false, "sira", "id", "musteri_id", "etkinlik_id", "koltuk", "kategori"),
            tablo("fatura", 1, true, "sira", "no", "tarih:ZAMAN", "musteri_id", "musteri_ad", "ara_toplam:PARA", "indirim:PARA",
                    "kupon", "toplam:PARA", "yontem", "odeme_bilgi:GIZLI"),
            tablo("bilet", 1, true, "sira", "id", "fatura_no", "musteri_id", "etkinlik_id", "koltuk", "kategori", "fiyat:PARA",
                    "durum", "olusturma:ZAMAN"),
            tablo("giris", 1, true, "zaman", "bilet_id", "zaman:ZAMAN"),
            tablo("kupon_kullanim", 2, true, "kod", "kod", "musteri_id"));

    static final String KURULUM = """
            create table S.surum (id int primary key check (id = 1), no bigint not null);
            insert into S.surum values (1, 1);
            create table S.ayar (ad text primary key, deger text not null);
            create sequence S.fatura_sirasi;
            create table S.mekan (id text primary key, ad text not null, ilce text not null, adres text not null,
                sira bigint generated always as identity);
            create table S.salon (id text primary key, mekan_id text not null references S.mekan, ad text not null,
                sira_sayisi int not null, sira_koltuk int not null, vip_sira int not null, ayakta int not null, duzen text not null,
                sira bigint generated always as identity);
            create table S.sanatci (id text primary key, ad text not null, soyad text not null, yas int not null, bio text,
                tur text not null, sira bigint generated always as identity);
            create table S.etkinlik (id text primary key, tur text not null, ad text not null, tarih timestamp not null,
                salon_id text not null references S.salon, aciklama text, yas_siniri int not null,
                fiyat numeric(12,2) not null check (fiyat >= 0), afis text, sure_gun int, katalogda boolean not null,
                sira bigint generated always as identity);
            create table S.etkinlik_sanatci (etkinlik_id text references S.etkinlik on delete cascade, no int,
                sanatci_id text not null references S.sanatci, primary key (etkinlik_id, no));
            create table S.etkinlik_sponsor (etkinlik_id text references S.etkinlik on delete cascade, no int,
                ad text not null, primary key (etkinlik_id, no));
            create table S.kullanici (id text primary key, rol text not null check (rol in ('MUSTERI','ORGANIZATOR','ADMIN')),
                kullanici_adi text not null, sifre_hash text not null, ad text not null, soyad text not null,
                tc text not null, tc_ozet text constraint kullanici_tc unique,
                telefon text not null, telefon_ozet text constraint kullanici_telefon unique,
                eposta text not null, eposta_ozet text constraint kullanici_eposta unique,
                dogum text, ogrenci_eposta text, ogrenci_eposta_ozet text constraint kullanici_okul unique, ogrenci_bitis date,
                sira bigint generated always as identity);
            create unique index kullanici_ad on S.kullanici (lower(kullanici_adi));
            create table S.kupon (kod text primary key, yuzde int not null check (yuzde between 1 and 90), son_gun date not null,
                toplam_limit int not null, sira bigint generated always as identity);
            create table S.kupon_kullanim (kod text references S.kupon on delete cascade, musteri_id text, primary key (kod, musteri_id));
            create table S.sepet_bilet (id text primary key, musteri_id text not null, etkinlik_id text not null,
                koltuk text not null, kategori text not null, sira bigint generated always as identity);
            create table S.fatura (no text primary key, tarih timestamp not null, musteri_id text not null, musteri_ad text not null,
                ara_toplam numeric(12,2) not null, indirim numeric(12,2) not null, kupon text, toplam numeric(12,2) not null,
                yontem text not null, odeme_bilgi text, sira bigint generated always as identity);
            create table S.bilet (id text primary key, fatura_no text not null references S.fatura, musteri_id text not null,
                etkinlik_id text not null references S.etkinlik, koltuk text not null, kategori text not null,
                fiyat numeric(12,2) not null, durum text not null check (durum in ('AKTIF','IADE_EDILDI')),
                olusturma timestamp not null, sira bigint generated always as identity);
            create unique index bilet_koltuk on S.bilet (etkinlik_id, koltuk) where durum = 'AKTIF';
            create unique index bilet_ogrenci on S.bilet (etkinlik_id, musteri_id) where durum = 'AKTIF' and kategori = 'OGRENCI';
            create table S.giris (bilet_id text primary key references S.bilet, zaman timestamp not null);
            create table S.afis (ad text primary key, veri bytea not null);
            """;

    /** Sema 2: ortak güvenlik kaydı ve giriş kilidi. Kurulumda ve sema 1 olan veritabanlarında çalışır; var olan veriye dokunmaz. */
    static final String YUKSELTME_2 = """
            create table S.guvenlik_log (bilgisayar text, satir int, icerik text not null, ozet text not null,
                primary key (bilgisayar, satir));
            create function S.degistirilemez() returns trigger language plpgsql as $$
                begin raise exception 'guvenlik kaydi degistirilemez'; end $$;
            create trigger log_koru before update or delete on S.guvenlik_log for each row execute function S.degistirilemez();
            create trigger log_koru_hepsi before truncate on S.guvenlik_log for each statement execute function S.degistirilemez();
            create table S.giris_kilidi (ad_ozet text primary key, hata int not null, seviye int not null,
                bitis timestamptz not null, son timestamptz not null);
            """;

    private static final String HAZIR = "hazir:";
    /** Afiş adı dosya yoluna çevrilir; bu biçim dışındaki adlar (ör. "../..") kabul edilmez. */
    static final String AFIS_ADI = "[0-9a-f-]{36}\\.(png|jpg)";

    private Tablolar() {}

    private static Tablo tablo(String ad, int anahtar, boolean islem, String sirala, String... sutunlar) {
        LinkedHashMap<String, Tip> s = new LinkedHashMap<>();
        for (String x : sutunlar) {
            String[] p = x.split(":");
            s.put(p[0], p.length == 1 ? Tip.METIN : Tip.valueOf(p[1]));
        }
        return new Tablo(ad, anahtar, islem, sirala, s);
    }

    static Tablo bul(String ad) { return HEPSI.stream().filter(t -> t.ad().equals(ad)).findFirst().orElseThrow(); }

    // ======================= NESNELER → SATIRLAR =======================

    /** Tablo adı → (anahtar → satır). */
    static final class Satirlar {
        final Map<String, LinkedHashMap<String, Map<String, Object>>> tablolar = new HashMap<>();
        Satirlar() { for (Tablo t : HEPSI) tablolar.put(t.ad(), new LinkedHashMap<>()); }

        LinkedHashMap<String, Map<String, Object>> get(String tablo) { return tablolar.get(tablo); }

        /** Değerler, tablodaki sütun sırasıyla verilir. */
        void ekle(String tablo, Object... degerler) {
            Tablo t = bul(tablo);
            Map<String, Object> s = new LinkedHashMap<>();
            int i = 0;
            for (String ad : t.sutunlar().keySet()) s.put(ad, sade(degerler[i++]));
            tablolar.get(tablo).put(t.anahtari(s), s);
        }
    }

    /** Veritabanının sakladığı duyarlılığa indirir; yoksa aynı değer "değişmiş" görünürdü. */
    static Object sade(Object d) {
        if (d instanceof LocalDateTime z) return z.truncatedTo(ChronoUnit.MICROS);
        if (d instanceof BigDecimal b) return b.setScale(2, RoundingMode.HALF_UP);
        if (d instanceof Enum<?> e) return e.name();
        return d;
    }

    static Satirlar satirlar(VeriPaketi p) {
        Satirlar s = new Satirlar();
        for (Mekan m : p.mekanlar) {
            s.ekle("mekan", m.getId(), m.getName(), m.getDistrict(), m.getAddress());
            for (Salon x : m.getSalons())
                s.ekle("salon", x.getId(), m.getId(), x.getName(), x.getLine_number(), x.getSeats_per_line(),
                        x.getVipline_number(), x.getStanding_capacity(), x.getDuzen() == null ? SalonDuzeni.KLASIK : x.getDuzen());
        }
        for (Sanatci x : p.sanatcilar)
            s.ekle("sanatci", x.getId(), x.getFirstName(), x.getLastName(), x.getAge(), x.getBio(), x.getGenre());
        for (Etkinlik e : p.etkinlikler) etkinlik(s, e, true);
        // Satıştan kaldırılmış ama bileti olan etkinlikler geçmiş kaydı olarak kalır.
        for (Fatura f : p.faturalar)
            for (Bilet b : f.getBiletler())
                if (!s.get("etkinlik").containsKey(b.getEtkinlik().getId())) etkinlik(s, b.getEtkinlik(), false);
        for (Kullanici k : p.kullanicilar) {
            LocalDate dogum = p.dogumTarihleri.get(k.getId());
            OgrenciOnayi.Onay o = p.ogrenciOnaylari.get(k.getId());
            s.ekle("kullanici", k.getId(), k.getRol(), k.getKullaniciAdi(), k.getSifreHash(), k.getAd(), k.getSoyad(),
                    k.getTcKimlikNo(), k.getTelefon(), k.getEposta(), dogum == null ? null : dogum.toString(),
                    o == null ? null : o.eposta(), o == null ? null : o.bitis());
        }
        for (IndirimKuponu k : p.kuponlar) {
            s.ekle("kupon", k.getKod(), k.getYuzde(), k.getSonGecerlilik(), k.getToplamLimit());
            for (String m : k.getKullananlar()) s.ekle("kupon_kullanim", k.getKod(), m);
        }
        p.sepetler.forEach((musteri, sepet) -> {
            for (Bilet b : sepet.getBiletler())
                s.ekle("sepet_bilet", b.getId(), musteri, b.getEtkinlik().getId(), b.getKoltuk().getKod(), b.getKategori());
        });
        for (Fatura f : p.faturalar) fatura(s, f);
        p.kullanilanBiletler.forEach((bilet, zaman) -> {
            if (s.get("bilet").containsKey(bilet)) s.ekle("giris", bilet, zaman);
        });
        return s;
    }

    private static void etkinlik(Satirlar s, Etkinlik e, boolean katalogda) {
        s.ekle("etkinlik", e.getId(), e.getTur(), e.getName(), e.getDate(), e.getPlace().getId(), e.getDescrip(), e.getAge_limit(),
                e.getPrice() == null ? BigDecimal.ZERO : e.getPrice(), afisAdi(e.getPoster()),
                e instanceof Festival f ? f.getDuration() : null, katalogda);
        List<Sanatci> kadro = e instanceof Tiyatro t ? t.getArtists() : e instanceof Festival f ? f.getArtists()
                : List.of(((Sanatci_Icerir) e).getArtist());
        for (int i = 0; i < kadro.size(); i++) s.ekle("etkinlik_sanatci", e.getId(), i, kadro.get(i).getId());
        if (e instanceof Festival f)
            for (int i = 0; i < f.getSponsors().size(); i++) s.ekle("etkinlik_sponsor", e.getId(), i, f.getSponsors().get(i));
    }

    static void fatura(Satirlar s, Fatura f) {
        s.ekle("fatura", f.getNo(), f.getTarih(), f.getMusteriId(), f.getMusteriAdSoyad(), f.getAraToplam(), f.getIndirim(),
                f.getKuponKodu(), f.getToplam(), f.getOdeme().getYontemAdi(), f.getOdeme().getMaskeliBilgi());
        for (Bilet b : f.getBiletler())
            s.ekle("bilet", b.getId(), f.getNo(), f.getMusteriId(), b.getEtkinlik().getId(), b.getKoltuk().getKod(),
                    b.getKategori(), b.fiyatHesapla(), b.getDurum(), b.getOlusturmaZamani());
    }

    // ======================= SATIRLAR → NESNELER =======================

    static VeriPaketi paket(Satirlar s) {
        Map<String, Mekan> mekanlar = new LinkedHashMap<>();
        Map<String, Salon> salonlar = new HashMap<>();
        Map<String, Sanatci> sanatcilar = new LinkedHashMap<>();
        Map<String, Etkinlik> etkinlikler = new LinkedHashMap<>();
        Map<String, Kullanici> kullanicilar = new LinkedHashMap<>();

        for (var r : s.get("mekan").values()) {
            Mekan m = new Mekan(m(r, "ad"), Ilce.valueOf(m(r, "ilce")), m(r, "adres"));
            m.kimligiYukle(m(r, "id"));
            mekanlar.put(m.getId(), m);
        }
        for (var r : s.get("salon").values()) {
            Salon x = new Salon(m(r, "ad"), n(r, "sira_sayisi"), n(r, "sira_koltuk"), n(r, "vip_sira"), n(r, "ayakta"),
                    SalonDuzeni.valueOf(m(r, "duzen")));
            x.kimligiYukle(m(r, "id"));
            salonlar.put(x.getId(), x);
            mekanlar.get(m(r, "mekan_id")).addSalon(x);
        }
        for (var r : s.get("sanatci").values()) {
            Sanatci x = new Sanatci(m(r, "ad"), m(r, "soyad"), n(r, "yas"), m(r, "bio"), Tur.valueOf(m(r, "tur")));
            x.kimligiYukle(m(r, "id"));
            sanatcilar.put(x.getId(), x);
        }
        Map<String, List<Sanatci>> kadrolar = new HashMap<>();
        for (var r : s.get("etkinlik_sanatci").values())
            kadrolar.computeIfAbsent(m(r, "etkinlik_id"), k -> new ArrayList<>()).add(sanatcilar.get(m(r, "sanatci_id")));
        List<Etkinlik> katalog = new ArrayList<>();
        for (var r : s.get("etkinlik").values()) {
            Etkinlik e = etkinlikKur(r, salonlar.get(m(r, "salon_id")), kadrolar.getOrDefault(m(r, "id"), List.of()));
            etkinlikler.put(e.getId(), e);
            if ((Boolean) r.get("katalogda")) katalog.add(e);
        }
        for (var r : s.get("etkinlik_sponsor").values())
            if (etkinlikler.get(m(r, "etkinlik_id")) instanceof Festival f) f.addSponsor(m(r, "ad"));

        HashMap<String, LocalDate> dogumlar = new HashMap<>();
        HashMap<String, OgrenciOnayi.Onay> onaylar = new HashMap<>();
        for (var r : s.get("kullanici").values()) {
            String id = m(r, "id"), kAdi = m(r, "kullanici_adi"), h = m(r, "sifre_hash"), ad = m(r, "ad"), soyad = m(r, "soyad"),
                    tc = m(r, "tc"), tel = m(r, "telefon"), mail = m(r, "eposta");
            Kullanici k = switch (Rol.valueOf(m(r, "rol"))) {
                case ADMIN -> new Admin(kAdi, h, ad, soyad, tc, tel, mail);
                case ORGANIZATOR -> new Organizator(kAdi, h, ad, soyad, tc, tel, mail);
                case MUSTERI -> new Musteri(kAdi, h, ad, soyad, tc, tel, mail);
            };
            k.kimligiYukle(id);
            kullanicilar.put(id, k);
            if (r.get("dogum") != null) dogumlar.put(id, LocalDate.parse(m(r, "dogum")));
            if (r.get("ogrenci_eposta") != null)
                onaylar.put(id, new OgrenciOnayi.Onay(m(r, "ogrenci_eposta"), (LocalDate) r.get("ogrenci_bitis")));
        }

        Map<String, List<Bilet>> faturaBiletleri = new HashMap<>();
        for (var r : s.get("bilet").values()) {
            Bilet b = biletKur(etkinlikler.get(m(r, "etkinlik_id")), m(r, "koltuk"), m(r, "kategori"));
            if (b == null) {
                System.err.println("[biletix] Koltuğu bulunamayan bilet atlandı: " + m(r, "id"));
                continue;
            }
            RezervasyonDurumu durum = RezervasyonDurumu.valueOf(m(r, "durum"));
            b.kaydiYukle(m(r, "id"), (LocalDateTime) r.get("olusturma"), durum, (BigDecimal) r.get("fiyat"));
            if (durum == RezervasyonDurumu.AKTIF) b.getEtkinlik().doldur(b.getKoltuk().getKod());
            faturaBiletleri.computeIfAbsent(m(r, "fatura_no"), k -> new ArrayList<>()).add(b);
            if (kullanicilar.get(m(r, "musteri_id")) instanceof Musteri x) x.biletEkle(b);
        }
        List<Fatura> faturalar = new ArrayList<>();
        for (var r : s.get("fatura").values())
            faturalar.add(new Fatura(m(r, "no"), (LocalDateTime) r.get("tarih"), m(r, "musteri_id"), m(r, "musteri_ad"),
                    faturaBiletleri.getOrDefault(m(r, "no"), List.of()), (BigDecimal) r.get("ara_toplam"),
                    (BigDecimal) r.get("indirim"), m(r, "kupon"), (BigDecimal) r.get("toplam"),
                    new KayitliOdeme(m(r, "yontem"), r.get("odeme_bilgi") == null ? "-" : m(r, "odeme_bilgi"))));

        List<IndirimKuponu> kuponlar = new ArrayList<>();
        Map<String, Set<String>> kullananlar = new HashMap<>();
        for (var r : s.get("kupon_kullanim").values())
            kullananlar.computeIfAbsent(m(r, "kod"), k -> new HashSet<>()).add(m(r, "musteri_id"));
        for (var r : s.get("kupon").values()) {
            IndirimKuponu k = new IndirimKuponu(m(r, "kod"), n(r, "yuzde"), (LocalDate) r.get("son_gun"), n(r, "toplam_limit"));
            k.kullananlariYukle(kullananlar.getOrDefault(k.getKod(), Set.of()));
            kuponlar.add(k);
        }

        Map<String, Sepet> sepetler = new HashMap<>();
        for (var r : s.get("sepet_bilet").values()) {
            Bilet b = biletKur(etkinlikler.get(m(r, "etkinlik_id")), m(r, "koltuk"), m(r, "kategori"));
            if (b == null) continue;                      // etkinlik silinmiş: sepetten düşer
            b.kaydiYukle(m(r, "id"), LocalDateTime.now(), RezervasyonDurumu.AKTIF, null);
            try {
                sepetler.computeIfAbsent(m(r, "musteri_id"), k -> new Sepet()).biletEkle(b);
            } catch (IllegalStateException koltukDoldu) {
                // Bu arada satılmış koltuk sepete geri konmaz.
            }
        }

        VeriPaketi p = new VeriPaketi(new ArrayList<>(mekanlar.values()), new ArrayList<>(sanatcilar.values()), katalog,
                new ArrayList<>(kullanicilar.values()), faturalar, kuponlar, sepetler, 0);
        p.dogumTarihleri = dogumlar;
        p.ogrenciOnaylari = onaylar;
        for (var r : s.get("giris").values()) p.kullanilanBiletler.put(m(r, "bilet_id"), (LocalDateTime) r.get("zaman"));
        return p;
    }

    private static Etkinlik etkinlikKur(Map<String, Object> r, Salon salon, List<Sanatci> kadro) {
        String ad = m(r, "ad"), aciklama = m(r, "aciklama");
        LocalDateTime tarih = (LocalDateTime) r.get("tarih");
        int yas = n(r, "yas_siniri");
        Etkinlik e = switch (m(r, "tur")) {
            case "Konser" -> new Konser(ad, tarih, salon, aciklama, kadro.get(0), yas);
            case "StandUp" -> new StandUp(ad, tarih, salon, aciklama, yas, kadro.get(0));
            case "Tiyatro" -> {
                Tiyatro t = new Tiyatro(ad, tarih, salon, aciklama, kadro.get(0), yas);
                kadro.stream().skip(1).forEach(t::addArtist);
                yield t;
            }
            case "Festival" -> {
                Festival f = new Festival(ad, tarih, salon, aciklama, yas, n(r, "sure_gun"));
                kadro.forEach(f::addArtist);
                yield f;
            }
            default -> throw new IllegalStateException("Bilinmeyen etkinlik türü");
        };
        e.kimligiYukle(m(r, "id"));
        e.setPrice((BigDecimal) r.get("fiyat"));
        e.setPoster(afisAdresi(m(r, "afis")));
        return e;
    }

    /** Etkinlik ya da koltuk artık yoksa null. */
    private static Bilet biletKur(Etkinlik e, String koltuk, String kategori) {
        Koltuk k = e == null ? null : e.getPlace().getKoltuk(koltuk);
        if (k == null || k.isVip() != kategori.equals("VIP")) return null;
        return switch (BiletKategorisi.valueOf(kategori)) {
            case VIP -> new VIPBilet(e, k);
            case OGRENCI -> new OgrenciBilet(e, k);
            case STANDART -> new StandartBilet(e, k);
        };
    }

    private static String m(Map<String, Object> r, String ad) { return (String) r.get(ad); }
    private static int n(Map<String, Object> r, String ad) { return (Integer) r.get(ad); }

    // ======================= AFİŞ =======================

    /** Bilgisayara özel dosya adresi yerine her bilgisayarda geçerli bir ad: "hazir:hamlet.png" ya da "<uuid>.png". */
    static String afisAdi(String adres) {
        if (adres == null) return null;
        String ad = adres.substring(adres.lastIndexOf('/') + 1);
        if (ad.matches(AFIS_ADI)) return ad;
        return VeriDeposu.class.getResource("/afisler/" + ad) != null ? HAZIR + ad : null;
    }

    static String afisAdresi(String ad) {
        if (ad == null) return null;
        if (ad.matches(AFIS_ADI)) return afisDosyasi(ad).toUri().toString();
        URL u = ad.startsWith(HAZIR) ? VeriDeposu.class.getResource("/afisler/" + ad.substring(HAZIR.length())) : null;
        return u == null ? null : u.toExternalForm();
    }

    static Path afisDosyasi(String ad) { return AfisDeposu.klasor().resolve(ad); }
}
