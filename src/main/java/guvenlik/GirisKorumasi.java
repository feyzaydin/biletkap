package guvenlik;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Kaba kuvvet (brute force) şifre denemelerine karşı giriş koruması.
 * <p>
 * Kural: aynı kullanıcı adıyla art arda 3 hatalı girişte hesap GEÇİCİ olarak kilitlenir.
 * Kilit süresi her seferinde artar: 30 sn → 2 dk → 10 dk. Başarılı giriş sayaçları sıfırlar.
 * <p>
 * Neden kalıcı ban değil? Saldırgan, kurbanın kullanıcı adıyla bilerek yanlış şifre girip
 * hesabı kalıcı kilitletebilirdi (lockout DoS). Geçici ve artan kilit, saldırganı dakikada birkaç
 * denemeye indirir ama gerçek kullanıcıyı sonsuza kadar dışarıda bırakmaz.
 * <p>
 * Neden "şifre sıfırlama" değil? Sıfırlamanın güvenli olması için ikinci bir kanal (e-posta/SMS kodu)
 * gerekir; doğrulamasız sıfırlama hesabın ele geçirilmesine yol açar.
 * <p>
 * Var olmayan kullanıcı adları da aynı şekilde sayılır: böylece kilit mesajından
 * "bu kullanıcı adı var mı?" bilgisi çıkarılamaz (kullanıcı adı keşfi önlemi).
 */
public final class GirisKorumasi {
    public static final int AZAMI_HATALI_GIRIS = 3;
    private static final Duration[] KILIT_SURELERI = {
            Duration.ofSeconds(30), Duration.ofMinutes(2), Duration.ofMinutes(10)
    };

    private static final Map<String, Durum> DURUMLAR = new HashMap<>();

    private static final class Durum {
        int hataSayisi;
        int kilitSeviyesi;
        Instant kilitBitis = Instant.EPOCH;
    }

    private GirisKorumasi() {}

    /** Hesap kilitliyse kalan süreyi döner. Giriş denemesinden ÖNCE çağrılır. */
    public static synchronized Optional<Duration> kalanKilit(String kullaniciAdi) {
        Durum d = DURUMLAR.get(anahtar(kullaniciAdi));
        if (d == null) return Optional.empty();
        Duration kalan = Duration.between(Instant.now(), d.kilitBitis);
        if (kalan.isNegative() || kalan.isZero()) return Optional.empty();
        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.KILITLI_HESABA_DENEME, kullaniciAdi, "kalan " + kalan.toSeconds() + " sn");
        return Optional.of(kalan);
    }

    /**
     * Hatalı girişi kaydeder.
     * @return bu hata yüzünden hesap kilitlendiyse kilit süresi, aksi halde boş
     */
    public static synchronized Optional<Duration> hataliGiris(String kullaniciAdi) {
        temizlik();
        Durum d = DURUMLAR.computeIfAbsent(anahtar(kullaniciAdi), k -> new Durum());
        d.hataSayisi++;
        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.GIRIS_HATALI, kullaniciAdi, d.hataSayisi + ". hatalı deneme");
        if (d.hataSayisi < AZAMI_HATALI_GIRIS) return Optional.empty();

        Duration sure = KILIT_SURELERI[Math.min(d.kilitSeviyesi, KILIT_SURELERI.length - 1)];
        d.kilitBitis = Instant.now().plus(sure);
        d.kilitSeviyesi++;
        d.hataSayisi = 0;
        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.HESAP_KILITLENDI, kullaniciAdi, sure.toSeconds() + " sn");
        return Optional.of(sure);
    }

    /** Kaç deneme hakkı kaldı (ekranda uyarı göstermek için). */
    public static synchronized int kalanDeneme(String kullaniciAdi) {
        Durum d = DURUMLAR.get(anahtar(kullaniciAdi));
        return AZAMI_HATALI_GIRIS - (d == null ? 0 : d.hataSayisi);
    }

    /** Hesap şu an kilitli mi (log yazmadan; yönetici ekranı için). */
    public static synchronized Optional<Duration> kilitDurumu(String kullaniciAdi) {
        Durum d = DURUMLAR.get(anahtar(kullaniciAdi));
        if (d == null) return Optional.empty();
        Duration kalan = Duration.between(Instant.now(), d.kilitBitis);
        return kalan.isNegative() || kalan.isZero() ? Optional.empty() : Optional.of(kalan);
    }

    /** Son kilitten bu yana hatalı deneme sayısı (yönetici ekranı için). */
    public static synchronized int hataliDenemeSayisi(String kullaniciAdi) {
        Durum d = DURUMLAR.get(anahtar(kullaniciAdi));
        return d == null ? 0 : d.hataSayisi;
    }

    /**
     * Yönetici, kilitli bir hesabın kilidini elle kaldırır ("kalıcı kararlar insanda kalır").
     * Yetki burada da kontrol edilir; işlem güvenlik loguna yazılır.
     */
    public static synchronized void kilidiKaldir(String kullaniciAdi, model.Kullanici yapan) {
        if (yapan == null || yapan.getRol() != model.Rol.ADMIN)
            throw new SecurityException("Hesap kilidini yalnızca ADMIN kaldırabilir.");
        DURUMLAR.remove(anahtar(kullaniciAdi));
        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.KILIT_KALDIRILDI, yapan.getKullaniciAdi(), kullaniciAdi);
    }

    public static synchronized void basariliGiris(String kullaniciAdi) {
        DURUMLAR.remove(anahtar(kullaniciAdi));
        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.GIRIS_BASARILI, kullaniciAdi, "-");
    }

    private static String anahtar(String kullaniciAdi) {
        return kullaniciAdi == null ? "" : kullaniciAdi.strip().toLowerCase(Locale.ROOT);
    }

    /** Rastgele kullanıcı adlarıyla belleği doldurma saldırısına karşı: süresi geçmiş kayıtlar silinir. */
    private static void temizlik() {
        if (DURUMLAR.size() < 1000) return;
        Instant simdi = Instant.now();
        DURUMLAR.values().removeIf(d -> d.kilitBitis.isBefore(simdi.minus(Duration.ofMinutes(30))));
    }
}
