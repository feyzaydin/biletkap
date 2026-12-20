package model;

import java.util.regex.Pattern;

/**
 * Kullanıcıdan gelen verilerin doğrulanması. Her metot girdiyi temizler (baştaki/sondaki boşluklar),
 * kurala uymuyorsa kullanıcıya gösterilebilecek bir mesajla {@link IllegalArgumentException} fırlatır,
 * uyuyorsa temizlenmiş değeri döner.
 * <p>
 * Kurallar hem ekranda (anlık uyarı) hem de model kurucusunda (asıl güvence) uygulanır:
 * ekran atlatılsa bile geçersiz veriyle Kullanici nesnesi oluşturulamaz.
 */
public final class Dogrulayici {

    private Dogrulayici() {}

    /** 3–20 karakter; yalnızca İngilizce harf, rakam ve alt çizgi; harfle başlar. */
    private static final Pattern KULLANICI_ADI = Pattern.compile("[A-Za-z][A-Za-z0-9_]{2,19}");
    /** Yerel kısım@alan.uzantı; boşluk ve özel karakter enjeksiyonuna izin vermez. */
    private static final Pattern EPOSTA = Pattern.compile(
            "[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,24}");
    /** Türkçe harfler dahil, kelimeler arasında tek boşluk; 2–50 karakter. */
    private static final Pattern ISIM = Pattern.compile("[A-Za-zÇĞİÖŞÜçğıöşü]+( [A-Za-zÇĞİÖŞÜçğıöşü]+)*");

    public static final int EPOSTA_AZAMI = 100;

    /** TC Kimlik No: tam 11 rakam, ilk hane 0 olamaz, 10. ve 11. haneler resmi algoritmayla tutmalı. */
    public static String tcKimlikNo(String girdi) {
        String tc = temizle(girdi, "TC Kimlik No");
        if (!tc.matches("\\d{11}"))
            throw new IllegalArgumentException("TC Kimlik No tam 11 rakam olmalıdır.");
        int[] d = new int[11];
        for (int i = 0; i < 11; i++) d[i] = tc.charAt(i) - '0';
        if (d[0] == 0)
            throw new IllegalArgumentException("TC Kimlik No 0 ile başlayamaz.");
        int tekler = d[0] + d[2] + d[4] + d[6] + d[8];
        int ciftler = d[1] + d[3] + d[5] + d[7];
        int onuncu = Math.floorMod(tekler * 7 - ciftler, 10);
        int toplam = 0;
        for (int i = 0; i < 10; i++) toplam += d[i];
        if (d[9] != onuncu || d[10] != toplam % 10)
            throw new IllegalArgumentException("Geçerli bir TC Kimlik No giriniz.");
        return tc;
    }

    /** Cep telefonu: başında 0 olmadan tam 10 rakam, 5 ile başlar (5XXXXXXXXX). */
    public static String telefon(String girdi) {
        String tel = temizle(girdi, "Telefon");
        if (!tel.matches("\\d{10}"))
            throw new IllegalArgumentException("Telefon numarası başında 0 olmadan tam 10 rakam olmalıdır (5XXXXXXXXX).");
        if (tel.charAt(0) != '5')
            throw new IllegalArgumentException("Cep telefonu numarası 5 ile başlamalıdır.");
        return tel;
    }

    public static String eposta(String girdi) {
        String e = temizle(girdi, "E-posta");
        if (e.length() > EPOSTA_AZAMI || !EPOSTA.matcher(e).matches() || e.contains(".."))
            throw new IllegalArgumentException("Geçerli bir e-posta adresi giriniz (ornek@alan.com).");
        return e.toLowerCase(java.util.Locale.ROOT);
    }

    public static String kullaniciAdi(String girdi) {
        String k = temizle(girdi, "Kullanıcı adı");
        if (!KULLANICI_ADI.matcher(k).matches())
            throw new IllegalArgumentException(
                    "Kullanıcı adı 3–20 karakter olmalı, harfle başlamalı; yalnızca harf, rakam ve _ içerebilir.");
        return k;
    }

    public static String isim(String girdi, String alanAdi) {
        String s = temizle(girdi, alanAdi).replaceAll("\\s+", " ");
        if (s.length() < 2 || s.length() > 50 || !ISIM.matcher(s).matches())
            throw new IllegalArgumentException(alanAdi + " 2–50 karakter olmalı ve yalnızca harf içermelidir.");
        return s;
    }

    private static String temizle(String girdi, String alanAdi) {
        if (girdi == null || girdi.isBlank())
            throw new IllegalArgumentException(alanAdi + " boş bırakılamaz.");
        return girdi.strip();
    }
}
