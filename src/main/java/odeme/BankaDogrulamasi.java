package odeme;

import bildirim.BildirimServisi;
import exception.OdemeBasarisizException;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.text.NumberFormat;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

/**
 * 3D Secure simülasyonu: banka, kart sahibinin telefonuna tek kullanımlık 6 haneli kod gönderir;
 * ödeme ancak bu kod doğru girilirse yapılabilir (iki faktörlü doğrulama: kartı bilmek + telefona sahip olmak).
 * <p>
 * Kurallar:
 * <ul>
 *   <li>Kod {@link SecureRandom} ile üretilir (tahmin edilemez), 3 dakika geçerlidir.</li>
 *   <li>En fazla 3 deneme; sonra işlem iptal olur (kaba kuvvet önlemi).</li>
 *   <li>Kod belirli bir TUTARA bağlıdır: onaydan sonra tutar değişirse ödeme reddedilir.</li>
 *   <li>Karşılaştırma sabit zamanlıdır.</li>
 * </ul>
 * Gerçekte bu sayfa bankaya aittir; site müşteriyi bankanın sayfasına yönlendirir.
 */
public final class BankaDogrulamasi {
    public static final Duration GECERLILIK = Duration.ofMinutes(3);
    public static final int AZAMI_DENEME = 3;
    private static final SecureRandom RASTGELE = new SecureRandom();

    private final KrediKartiOdeme odeme;
    private final BigDecimal tutar;
    private final String kod;
    private final Instant bitis;
    private int kalanDeneme = AZAMI_DENEME;
    private boolean bitti;

    BankaDogrulamasi(KrediKartiOdeme odeme, BigDecimal tutar) {
        this.odeme = odeme;
        this.tutar = tutar;
        this.kod = String.format("%06d", RASTGELE.nextInt(1_000_000));
        this.bitis = Instant.now().plus(GECERLILIK);
        String tl = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("tr-TR")).format(tutar);
        BildirimServisi.gonder("🏦 Örnek Bank: Biletix'e " + tl + " tutarındaki **** " + odeme.getSonDortHane()
                + " kartlı ödemeniz için doğrulama kodunuz: " + kod
                + ". Kod 3 dakika geçerlidir. Bu kodu kimseyle paylaşmayın; bankanız sizden asla telefonla istemez.");
    }

    /**
     * Girilen kodu kontrol eder. Doğruysa ödeme bu tutar için onaylanır.
     * @throws OdemeBasarisizException kod yanlış (kalan hak mesajıyla), süre doldu ya da hak bitti
     */
    public synchronized void dogrula(String girilen) throws OdemeBasarisizException {
        if (bitti) throw new OdemeBasarisizException("Bu doğrulama artık geçersiz. Ödemeyi yeniden başlatın.");
        if (Instant.now().isAfter(bitis)) {
            bitti = true;
            throw new OdemeBasarisizException("Doğrulama kodunun süresi doldu. Ödeme iptal edildi.");
        }
        String temiz = girilen == null ? "" : girilen.strip();
        boolean dogru = java.security.MessageDigest.isEqual(
                temiz.getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                kod.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        if (dogru) {
            bitti = true;
            odeme.onayla(tutar);
            return;
        }
        kalanDeneme--;
        if (kalanDeneme <= 0) {
            bitti = true;
            throw new OdemeBasarisizException("Doğrulama kodu 3 kez yanlış girildi. Güvenliğiniz için ödeme iptal edildi.");
        }
        throw new OdemeBasarisizException("Doğrulama kodu hatalı. Kalan deneme hakkı: " + kalanDeneme);
    }

    public BigDecimal getTutar() { return tutar; }
    public Duration kalanSure() {
        Duration d = Duration.between(Instant.now(), bitis);
        return d.isNegative() ? Duration.ZERO : d;
    }
    public int getKalanDeneme() { return kalanDeneme; }
}
