package kapi;

import guvenlik.GuvenlikLogu;
import model.Bilet;
import model.Etkinlik;
import model.Kullanici;
import model.RezervasyonDurumu;
import model.Rol;
import satis.Fatura;
import satis.SatisYoneticisi;

import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Kapı kontrolü: görevli QR'ı (ya da kısa kodu) okutur, sistem bileti doğrular ve "kullanıldı" olarak işaretler.
 * <p>
 * Sonuçlar: GECERLI (giriş yapıldı), SAHTE (imza tutmuyor / kod bilinmiyor), KULLANILMIS (aynı bilet ikinci kez —
 * replay saldırısı), IADE_EDILMIS,
 * YANLIS_ETKINLIK (bilet gerçek ama başka bir etkinliğin; kullanıldı işaretlenmez). Sahte ve tekrar denemeleri güvenlik loguna yazılır ve yöneticiye alarm gider.
 */
public final class KapiKontrolu {

    public enum Durum { GECERLI, SAHTE, KULLANILMIS, IADE_EDILMIS, YANLIS_ETKINLIK }

    /** @param uyari geçerli bilette görevlinin ayrıca yapması gereken kontrol; yoksa null */
    public record Sonuc(Durum durum, String mesaj, Bilet bilet, String uyari) {
        Sonuc(Durum durum, String mesaj, Bilet bilet) { this(durum, mesaj, bilet, null); }
    }

    /** bilet id → kapıdan giriş zamanı */
    private static final Map<String, LocalDateTime> KULLANILANLAR = new HashMap<>();

    private KapiKontrolu() {}

    /**
     * QR içeriğini ya da kısa kodu doğrular; geçerliyse bileti kullanıldı olarak işaretler.
     * Bilet, görevlinin kapısında durduğu etkinliğe ait olmalıdır.
     * Yetki: yalnızca ADMIN / ORGANIZATOR (kapı görevlisi).
     */
    public static synchronized Sonuc okut(String girdi, Kullanici gorevli, Etkinlik kapidaki) {
        if (gorevli == null || (gorevli.getRol() != Rol.ADMIN && gorevli.getRol() != Rol.ORGANIZATOR))
            throw new SecurityException("Kapı kontrolü yalnızca görevliler tarafından yapılabilir.");
        if (kapidaki == null) throw new IllegalArgumentException("Önce kontrol edilecek etkinliği seçin.");
        String g = girdi == null ? "" : girdi.strip();
        Bilet b = g.startsWith(BiletImzasi.ONEK + ":") ? qrdanBul(g) : kisaKoddanBul(g);
        String kim = gorevli.getKullaniciAdi();

        if (b == null) {
            GuvenlikLogu.kaydet(GuvenlikLogu.Olay.SAHTE_BILET, kim, "imza/kod doğrulanamadı");
            return new Sonuc(Durum.SAHTE, "SAHTE BİLET — imza doğrulanamadı. Girişe izin vermeyin.", null);
        }
        String ozet = b.getEtkinlik().getName() + " · " + b.getKoltuk().getKod();
        if (!b.getEtkinlik().getId().equals(kapidaki.getId()))
            return new Sonuc(Durum.YANLIS_ETKINLIK, "BAŞKA ETKİNLİĞİN BİLETİ — bu kapıdan giremez. (" + ozet + ")", b);
        if (b.getDurum() == RezervasyonDurumu.IADE_EDILDI)
            return new Sonuc(Durum.IADE_EDILMIS, "Bu bilet İADE EDİLMİŞ, geçersiz. (" + ozet + ")", b);
        LocalDateTime once = KULLANILANLAR.get(b.getId());
        if (once != null) {
            GuvenlikLogu.kaydet(GuvenlikLogu.Olay.KULLANILMIS_BILET_DENEMESI, kim, ozet);
            return new Sonuc(Durum.KULLANILMIS, "Bu bilet ZATEN KULLANILMIŞ (giriş: "
                    + once.toLocalTime().withNano(0) + "). Kopya bilet olabilir. (" + ozet + ")", b);
        }
        LocalDateTime simdi = LocalDateTime.now();
        var ortak = SatisYoneticisi.getInstance().getOrtakKayit();
        if (ortak != null) {   // iki kapıda aynı anda okutulan bilet: ilk yazan geçer
            try {
                if (!ortak.girisYaz(b, simdi)) {
                    GuvenlikLogu.kaydet(GuvenlikLogu.Olay.KULLANILMIS_BILET_DENEMESI, kim, ozet);
                    return new Sonuc(Durum.KULLANILMIS, "Bu bilet az önce BAŞKA BİR KAPIDA kullanılmış ya da iade edilmiş. ("
                            + ozet + ")", b);
                }
            } catch (exception.BiletSistemiException e) {
                throw new IllegalArgumentException("Bilet kontrol edilemedi. " + e.getMessage());
            }
        }
        KULLANILANLAR.put(b.getId(), simdi);
        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.BILET_KULLANILDI, kim, ozet);
        SatisYoneticisi.getInstance().kaydetmeyiTetikle();
        return new Sonuc(Durum.GECERLI, "GEÇERLİ — giriş yapabilir. " + ozet, b, belgeUyarisi(b));
    }

    /** Kişiye özel indirimli bilette görevli belge sorar: indirimli bilet başkasına verilmiş olabilir. */
    private static String belgeUyarisi(Bilet b) {
        String kupon = SatisYoneticisi.getInstance().faturaBul(b).map(Fatura::getKuponKodu).orElse(null);
        if (b.getKategori() == model.BiletKategorisi.OGRENCI || satis.KuponServisi.OGRENCI_KUPONU.equals(kupon))
            return "Öğrenci indirimi kullanılmış: öğrenci belgesi sorun.";
        if (satis.KuponServisi.GENC_KUPONU.equals(kupon)) return "18 yaş altı indirimi kullanılmış: kimlik sorun.";
        return null;
    }

    /** Biletin kapıdan giriş zamanı; henüz girilmediyse null. */
    public static synchronized LocalDateTime girisZamani(Bilet b) { return KULLANILANLAR.get(b.getId()); }

    public static synchronized boolean kullanildiMi(Bilet b) { return KULLANILANLAR.containsKey(b.getId()); }

    private static Bilet qrdanBul(String qr) {
        String[] p = qr.split(":");
        if (p.length != 3) return null;
        byte[] imza;
        try {
            imza = Base64.getUrlDecoder().decode(p[2]);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (!BiletImzasi.dogrula(p[1], imza)) return null;   // önce imza: sahte QR'da veritabanına hiç bakılmaz
        return biletBul(p[1]);
    }

    private static Bilet kisaKoddanBul(String kod) {
        String k = kod.toUpperCase(Locale.ROOT).replace(" ", "");
        if (!k.matches("BX-[A-Z0-9]{5}-[A-Z0-9]{5}")) return null;
        for (Fatura f : SatisYoneticisi.getInstance().getFaturalar())
            for (Bilet b : f.getBiletler())
                if (java.security.MessageDigest.isEqual(BiletImzasi.kisaKod(b).getBytes(), k.getBytes())) return b;
        return null;
    }

    private static Bilet biletBul(String id) {
        for (Fatura f : SatisYoneticisi.getInstance().getFaturalar())
            for (Bilet b : f.getBiletler())
                if (b.getId().equals(id)) return b;
        return null;
    }

    public static synchronized Map<String, LocalDateTime> tumu() { return new HashMap<>(KULLANILANLAR); }

    public static synchronized void geriYukle(Map<String, LocalDateTime> kayit) {
        KULLANILANLAR.clear();
        if (kayit != null) KULLANILANLAR.putAll(kayit);
    }
}
