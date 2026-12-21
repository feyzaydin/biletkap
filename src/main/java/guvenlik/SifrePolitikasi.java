package guvenlik;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Kayıt sırasında şifre gücü kontrolü.
 * <p>
 * PBKDF2 ile hash'lemek şifreyi saklamayı güvenli yapar ama zayıf şifreyi kurtarmaz: "12345678" gibi bir
 * şifre, saldırganın ilk deneyeceği sözlük kelimeleri arasındadır. Kurallar (NIST SP 800-63B'den esinlenerek):
 * <ul>
 *   <li>en az 8, en fazla 128 karakter</li>
 *   <li>en az bir büyük harf, bir küçük harf, bir rakam ve bir özel karakter</li>
 *   <li>kullanıcı adını içeremez</li>
 *   <li>bilinen yaygın şifrelerden biri olamaz</li>
 * </ul>
 */
public final class SifrePolitikasi {
    public static final int EN_AZ = 8;
    public static final int EN_FAZLA = 128;

    private static final Set<String> YAYGIN = Set.of(
            "12345678", "123456789", "1234567890", "11111111", "00000000", "87654321",
            "password", "password1", "password123", "qwerty123", "qwertyui", "1q2w3e4r", "abc12345",
            "parola123", "admin123", "biletix1", "biletix123", "galatasaray1",
            "fenerbahce1", "besiktas1", "trabzon61", "istanbul34", "turkiye1", "asdf1234", "iloveyou1");

    private SifrePolitikasi() {}

    /** Her kural ve sağlanıp sağlanmadığı, sırayla (ekranda yazarken göstermek için). */
    public static Map<String, Boolean> kurallar(char[] sifre) {
        boolean buyuk = false, kucuk = false, rakam = false, ozel = false;
        for (char c : sifre) {
            if (Character.isUpperCase(c)) buyuk = true;
            else if (Character.isLowerCase(c)) kucuk = true;
            else if (Character.isDigit(c)) rakam = true;
            else if (!Character.isWhitespace(c) && !Character.isLetter(c)) ozel = true;
        }
        Map<String, Boolean> k = new LinkedHashMap<>();
        k.put("En az " + EN_AZ + " karakter", sifre.length >= EN_AZ);
        k.put("Büyük harf", buyuk);
        k.put("Küçük harf", kucuk);
        k.put("Rakam", rakam);
        k.put("Özel karakter (! . @ gibi)", ozel);
        return k;
    }

    /** Kurala uymuyorsa kullanıcıya gösterilebilir mesajla IllegalArgumentException fırlatır. */
    public static void kontrol(char[] sifre, String kullaniciAdi) {
        if (sifre == null || sifre.length < EN_AZ)
            throw new IllegalArgumentException("Şifre en az " + EN_AZ + " karakter olmalıdır.");
        if (sifre.length > EN_FAZLA)
            throw new IllegalArgumentException("Şifre en fazla " + EN_FAZLA + " karakter olabilir.");
        List<String> eksik = kurallar(sifre).entrySet().stream().filter(k -> !k.getValue()).map(Map.Entry::getKey).toList();
        if (!eksik.isEmpty())
            throw new IllegalArgumentException("Şifrede eksik: " + String.join(", ", eksik).toLowerCase(Locale.forLanguageTag("tr")) + ".");

        // Karşılaştırma için geçici String; hemen kapsam dışına çıkar.
        String kucuk = new String(sifre).toLowerCase(Locale.ROOT);
        if (kullaniciAdi != null && kullaniciAdi.strip().length() >= 3
                && kucuk.contains(kullaniciAdi.strip().toLowerCase(Locale.ROOT)))
            throw new IllegalArgumentException("Şifre kullanıcı adınızı içeremez.");
        // "Password1!" da yaygındır: özel karakterler atılarak da bakılır.
        if (YAYGIN.contains(kucuk) || YAYGIN.contains(kucuk.replaceAll("[^\\p{L}\\p{Nd}]", "")))
            throw new IllegalArgumentException("Bu şifre çok yaygın ve kolay tahmin edilir; başka bir şifre seçin.");
    }
}
