package kayit;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * Kişisel verilerin (TC, telefon, e-posta, doğum tarihi...) veritabanında şifreli saklanması: AES-256-GCM.
 * <p>
 * Her değer rastgele bir IV ile şifrelenir ve bulunduğu yere (tablo, sütun, satır) bağlanır: şifreli bir değer başka
 * bir satıra kopyalanırsa çözülmez. "Bu TC zaten kayıtlı mı?" sorusu için değerin yanında anahtarlı özeti (HMAC) durur;
 * özetten değere dönülemez ve anahtar olmadan deneme yanılma ile de bulunamaz.
 */
final class AlanSifreleme {
    private static final SecureRandom RASTGELE = new SecureRandom();
    private final SecretKeySpec aes, ozet;

    AlanSifreleme(byte[] anahtar) {
        // Aynı anahtar iki farklı işte kullanılmaz: her iş için ayrı anahtar türetilir.
        aes = new SecretKeySpec(hmac(new SecretKeySpec(anahtar, "HmacSHA256"), "biletix-aes"), "AES");
        ozet = new SecretKeySpec(hmac(new SecretKeySpec(anahtar, "HmacSHA256"), "biletix-ozet"), "HmacSHA256");
    }

    String sifrele(String deger, String yer) {
        try {
            byte[] iv = new byte[12];
            RASTGELE.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, aes, new GCMParameterSpec(128, iv));
            c.updateAAD(yer.getBytes(StandardCharsets.UTF_8));
            byte[] s = c.doFinal(deger.getBytes(StandardCharsets.UTF_8));
            byte[] hepsi = Arrays.copyOf(iv, iv.length + s.length);
            System.arraycopy(s, 0, hepsi, iv.length, s.length);
            return Base64.getEncoder().encodeToString(hepsi);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Şifrelenemedi", e);
        }
    }

    /** @throws GeneralSecurityException anahtar yanlış ya da değer kurcalanmış */
    String coz(String sifreli, String yer) throws GeneralSecurityException {
        byte[] hepsi;
        try {
            hepsi = Base64.getDecoder().decode(sifreli);
        } catch (IllegalArgumentException e) {
            throw new GeneralSecurityException("biçim", e);
        }
        if (hepsi.length < 28) throw new GeneralSecurityException("biçim");
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, aes, new GCMParameterSpec(128, hepsi, 0, 12));
        c.updateAAD(yer.getBytes(StandardCharsets.UTF_8));
        return new String(c.doFinal(hepsi, 12, hepsi.length - 12), StandardCharsets.UTF_8);
    }

    String ozet(String deger, String sutun) {
        return Base64.getEncoder().encodeToString(hmac(ozet, sutun + "|" + deger));
    }

    private static byte[] hmac(SecretKeySpec anahtar, String metin) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(anahtar);
            return m.doFinal(metin.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
