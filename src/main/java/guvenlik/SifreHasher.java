package guvenlik;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * GEÇİCİ SÜRÜM — ARAYUZLER.md Bölüm 5'e göre bu sınıf 3. Kişi'ye aittir.
 * 2. Kişi'nin giriş/kayıt ekranları çalışabilsin diye sözleşmedeki imzalarla yazıldı;
 * 3. Kişi kendi sürümünü getirince bu dosya onunkiyle değiştirilir.
 * <p>
 * PBKDF2-HMAC-SHA256, kullanıcıya özel 16 baytlık rastgele tuz, 210.000 tekrar (OWASP önerisi).
 * Kayıt biçimi: {@code pbkdf2$tekrar$tuzBase64$hashBase64}. Karşılaştırma sabit zamanlıdır.
 */
public final class SifreHasher {
    private static final int TEKRAR = 210_000;
    private static final int TUZ_BAYT = 16;
    private static final int ANAHTAR_BIT = 256;
    private static final SecureRandom RASTGELE = new SecureRandom();

    private SifreHasher() {}

    public static String hashle(char[] sifre) {
        if (sifre == null || sifre.length == 0) throw new IllegalArgumentException("Şifre boş olamaz.");
        byte[] tuz = new byte[TUZ_BAYT];
        RASTGELE.nextBytes(tuz);
        byte[] hash = pbkdf2(sifre, tuz, TEKRAR);
        Base64.Encoder b = Base64.getEncoder();
        return "pbkdf2$" + TEKRAR + "$" + b.encodeToString(tuz) + "$" + b.encodeToString(hash);
    }

    public static boolean dogrula(char[] sifre, String kayitliHash) {
        if (sifre == null || kayitliHash == null) return false;
        String[] p = kayitliHash.split("\\$");
        if (p.length != 4 || !p[0].equals("pbkdf2")) return false;
        try {
            int tekrar = Integer.parseInt(p[1]);
            byte[] tuz = Base64.getDecoder().decode(p[2]);
            byte[] beklenen = Base64.getDecoder().decode(p[3]);
            return MessageDigest.isEqual(pbkdf2(sifre, tuz, tekrar), beklenen);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static byte[] pbkdf2(char[] sifre, byte[] tuz, int tekrar) {
        PBEKeySpec spec = new PBEKeySpec(sifre, tuz, tekrar, ANAHTAR_BIT);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Şifre işlenemedi.", e);
        } finally {
            spec.clearPassword();
        }
    }

    /** Şifre dizisini bellekte sıfırlar (kullanımdan hemen sonra çağrılır). */
    public static void temizle(char[] sifre) {
        if (sifre != null) Arrays.fill(sifre, '\0');
    }
}
