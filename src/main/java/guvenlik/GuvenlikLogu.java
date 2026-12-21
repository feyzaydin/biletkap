package guvenlik;

import kayit.KayitServisi;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.List;

/**
 * Güvenlik olaylarının kurcalamaya dayanıklı (tamper-evident) kaydı.
 * <p>
 * Her satır, bir önceki satırın SHA-256 özetini de içine katarak özetlenir (hash zinciri — blockchain'deki
 * bloklar gibi). Biri dosyadan bir satırı silerse ya da değiştirirse zincir o noktada kopar ve
 * {@link #dogrula()} bunu yakalar. Bu, "ben o iadeyi yapmadım" inkârına (repudiation) karşı kanıttır.
 * <p>
 * Gizlilik: loga şifre, kart, TC, telefon gibi kişisel/hassas veri YAZILMAZ; sadece kullanıcı adı ve olay.
 * Log injection: kullanıcıdan gelen metindeki satır sonu ve ayraç karakterleri temizlenir; böylece
 * kimse kullanıcı adına "\n" koyarak sahte log satırı üretemez.
 */
public final class GuvenlikLogu {

    public enum Olay {
        GIRIS_BASARILI, GIRIS_HATALI, HESAP_KILITLENDI, KILITLI_HESABA_DENEME, KILIT_KALDIRILDI,
        SATIS, ODEME_REDDEDILDI, IADE, KUPON_REDDEDILDI, KUPON_DENEME_SINIRI,
        YETKISIZ_ISLEM, ETKINLIK_IPTAL, VERI_DISA_AKTARILDI, KUPON_OLUSTURULDU,
        BILET_KULLANILDI, SAHTE_BILET, KULLANILMIS_BILET_DENEMESI, PERSONEL_HESABI_ACILDI,
        YONETICI_IADESI, DAVETIYE_VERILDI, VERI_BUTUNLUK_HATASI, LOG_BUTUNLUK_HATASI,
        KUPON_SILINDI, PERSONEL_SIFRESI_DEGISTI, OGRENCI_ONAYLANDI,
        SIFRE_YENILENDI, TELEFON_DEGISTI, EPOSTA_DEGISTI, HESAP_SILINDI
    }

    private static final String BASLANGIC = "0".repeat(64);
    private static final DateTimeFormatter ZAMAN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static String sonOzet;

    private GuvenlikLogu() {}

    public static Path dosya() { return KayitServisi.klasor().resolve("guvenlik.log"); }

    public static synchronized void kaydet(Olay olay, String kim, String detay) {
        try {
            if (sonOzet == null) sonOzet = sonOzetiBul();
            String icerik = LocalDateTime.now().format(ZAMAN) + "|" + olay + "|" + temizle(kim) + "|" + temizle(detay);
            String ozet = sha256(sonOzet + "|" + icerik);
            Files.createDirectories(dosya().getParent());
            Files.writeString(dosya(), icerik + "|" + ozet + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            sonOzet = ozet;
            alarmGonder(olay, kim, detay);
        } catch (IOException e) {
            // Log yazılamaması uygulamayı durdurmaz; ama sessizce de yutulmaz.
            System.err.println("[biletix] Güvenlik logu yazılamadı: " + e.getMessage());
        }
    }

    // ======================= GÜVENLİK ALARMI =======================

    /** Bu olaylarda projenin mail kutusuna anında alarm gider; admin log okumak zorunda kalmaz. */
    private static final java.util.Set<Olay> ALARM = java.util.EnumSet.of(
            Olay.HESAP_KILITLENDI, Olay.KUPON_DENEME_SINIRI, Olay.YETKISIZ_ISLEM, Olay.SAHTE_BILET,
            Olay.KULLANILMIS_BILET_DENEMESI, Olay.VERI_BUTUNLUK_HATASI, Olay.LOG_BUTUNLUK_HATASI,
            Olay.PERSONEL_HESABI_ACILDI, Olay.YONETICI_IADESI, Olay.DAVETIYE_VERILDI);
    /** Aynı olay + kişi için en fazla 2 dakikada bir alarm (alarm yağmurunu önler). */
    private static final java.util.Map<String, java.time.Instant> SON_ALARM = new java.util.HashMap<>();

    private static void alarmGonder(Olay olay, String kim, String detay) {
        if (!ALARM.contains(olay)) return;
        String anahtar = olay + "|" + kim;
        java.time.Instant simdi = java.time.Instant.now();
        java.time.Instant son = SON_ALARM.get(anahtar);
        if (son != null && son.isAfter(simdi.minusSeconds(120))) return;
        SON_ALARM.put(anahtar, simdi);
        String ne = switch (olay) {
            case HESAP_KILITLENDI -> "Hesap kilitlendi (3 hatalı giriş)";
            case KUPON_DENEME_SINIRI -> "Kupon tahmin denemesi engellendi";
            case YETKISIZ_ISLEM -> "Yetkisiz işlem denemesi";
            case SAHTE_BILET -> "Kapıda SAHTE bilet okutuldu";
            case KULLANILMIS_BILET_DENEMESI -> "Kapıda daha önce kullanılmış bilet okutuldu";
            case VERI_BUTUNLUK_HATASI -> "Kayıt dosyası uygulama dışında değiştirilmiş";
            case LOG_BUTUNLUK_HATASI -> "Güvenlik kaydı değiştirilmiş";
            case PERSONEL_HESABI_ACILDI -> "Yeni personel (organizatör) hesabı açıldı";
            case YONETICI_IADESI -> "Kural dışı yönetici iadesi yapıldı";
            case DAVETIYE_VERILDI -> "Ücretsiz davetiye verildi";
            default -> olay.toString();
        };
        bildirim.MailServisi.alarm("🚨 Biletix Güvenlik Alarmı: " + ne + " · kullanıcı: " + temizle(kim)
                + " · " + temizle(detay) + " · " + LocalDateTime.now().format(ZAMAN));
    }

    /**
     * Zinciri baştan sona yeniden hesaplar.
     * @return -1 her şey sağlamsa; aksi halde zincirin koptuğu satır numarası (1'den başlar)
     */
    public static synchronized int dogrula() {
        if (!Files.exists(dosya())) return -1;
        try {
            return zincirKontrol(satirlar());
        } catch (IOException e) {
            return 1;
        }
    }

    /** Yerel kaydın bütün satırları (kayıt servisi ortak veritabanına aktarır). */
    public static synchronized List<String> satirlar() throws IOException {
        return Files.exists(dosya()) ? Files.readAllLines(dosya(), StandardCharsets.UTF_8) : List.of();
    }

    /** Hash zinciri sağlamsa -1; değilse koptuğu satır numarası (1'den başlar). */
    public static int zincirKontrol(List<String> satirlar) {
        String onceki = BASLANGIC;
        for (int i = 0; i < satirlar.size(); i++) {
            String satir = satirlar.get(i);
            int ayrac = satir.lastIndexOf('|');
            if (ayrac < 0) return i + 1;
            String icerik = satir.substring(0, ayrac);
            String kayitliOzet = satir.substring(ayrac + 1);
            String beklenen = sha256(onceki + "|" + icerik);
            if (!MessageDigest.isEqual(beklenen.getBytes(StandardCharsets.US_ASCII),
                    kayitliOzet.getBytes(StandardCharsets.US_ASCII))) return i + 1;
            onceki = kayitliOzet;
        }
        return -1;
    }

    /** Son n kaydı (özet sütunu olmadan) döner; rapor ekranında göstermek için. */
    public static synchronized List<String> sonKayitlar(int n) {
        try {
            if (!Files.exists(dosya())) return List.of();
            List<String> satirlar = Files.readAllLines(dosya(), StandardCharsets.UTF_8);
            return satirlar.subList(Math.max(0, satirlar.size() - n), satirlar.size()).stream()
                    .map(s -> s.contains("|") ? s.substring(0, s.lastIndexOf('|')) : s)
                    .toList().reversed();
        } catch (IOException e) {
            return List.of();
        }
    }

    private static String sonOzetiBul() throws IOException {
        if (!Files.exists(dosya())) return BASLANGIC;
        List<String> satirlar = Files.readAllLines(dosya(), StandardCharsets.UTF_8);
        if (satirlar.isEmpty()) return BASLANGIC;
        String son = satirlar.get(satirlar.size() - 1);
        return son.substring(son.lastIndexOf('|') + 1);
    }

    /** Satır sonu ve ayraç karakterlerini temizler, uzunluğu sınırlar (log injection önlemi). */
    static String temizle(String s) {
        if (s == null) return "-";
        String t = s.replaceAll("[\\r\\n|\\t]", "_");
        return t.length() > 120 ? t.substring(0, 120) + "…" : t;
    }

    private static String sha256(String metin) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(metin.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
