package guvenlik;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;

/**
 * Tek kullanımlık 6 haneli doğrulama kodu: 10 dakika geçerli, en fazla 5 deneme, karşılaştırma sabit zamanlı.
 * Öğrenci onayında kullanılır; hesap doğrulama ve şifre sıfırlama da aynı sınıfı kullanabilir.
 */
public final class DogrulamaKodu {
    public static final Duration GECERLILIK = Duration.ofMinutes(10);
    public static final int AZAMI_DENEME = 5;
    private static final SecureRandom RASTGELE = new SecureRandom();

    private final String kod = String.format("%06d", RASTGELE.nextInt(1_000_000));
    private final Instant olusturma;
    private int kalanDeneme = AZAMI_DENEME;
    private boolean bitti;

    public DogrulamaKodu() { this(Instant.now()); }
    DogrulamaKodu(Instant olusturma) { this.olusturma = olusturma; }

    /** Yalnızca gönderilecek mesaja yazmak için. */
    public String getKod() { return kod; }
    public Instant getOlusturma() { return olusturma; }

    /** Kod doğruysa sessizce döner ve bir daha kullanılamaz; değilse gösterilebilir mesajla IllegalArgumentException. */
    public synchronized void dogrula(String girilen) {
        if (bitti) throw new IllegalArgumentException("Bu kod artık geçersiz. Yeni kod isteyin.");
        if (Instant.now().isAfter(olusturma.plus(GECERLILIK))) {
            bitti = true;
            throw new IllegalArgumentException("Kodun süresi doldu. Yeni kod isteyin.");
        }
        byte[] g = (girilen == null ? "" : girilen.strip()).getBytes(StandardCharsets.UTF_8);
        if (MessageDigest.isEqual(g, kod.getBytes(StandardCharsets.UTF_8))) { bitti = true; return; }
        if (--kalanDeneme <= 0) {
            bitti = true;
            throw new IllegalArgumentException("Kod çok kez yanlış girildi. Yeni kod isteyin.");
        }
        throw new IllegalArgumentException("Kod hatalı. Kalan deneme: " + kalanDeneme);
    }
}
