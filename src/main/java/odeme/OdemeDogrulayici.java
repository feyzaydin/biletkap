package odeme;

import java.math.BigDecimal;
import java.math.BigInteger;

/** Ödeme bilgilerinin biçim kontrolleri. Saf fonksiyonlar: test etmesi kolay. */
public final class OdemeDogrulayici {

    private OdemeDogrulayici() {}

    /** Boşluk ve tireleri atar: "4242 4242-4242 4242" → "4242424242424242" */
    public static String sadeceRakam(String metin) {
        return metin == null ? "" : metin.replaceAll("[\\s-]", "");
    }

    /**
     * Luhn algoritması: kart numarasının son hanesi bir kontrol hanesidir.
     * Yanlış yazılan numaraların çoğunu bankaya gitmeden yakalar.
     */
    public static boolean luhnGecerli(String kartNo) {
        if (!kartNo.matches("\\d{16}")) return false;
        int toplam = 0;
        boolean ikiKat = false;
        for (int i = kartNo.length() - 1; i >= 0; i--) {
            int rakam = kartNo.charAt(i) - '0';
            if (ikiKat) {
                rakam *= 2;
                if (rakam > 9) rakam -= 9;
            }
            toplam += rakam;
            ikiKat = !ikiKat;
        }
        return toplam % 10 == 0;
    }

    /**
     * TR IBAN kontrolü (ISO 13616, mod-97): "TR" + 24 rakam, kontrol haneleri tutmalı.
     */
    public static boolean ibanGecerli(String iban) {
        if (!iban.matches("TR\\d{24}")) return false;
        String duzenli = iban.substring(4) + iban.substring(0, 4);   // ilk 4 karakter sona
        StringBuilder sayi = new StringBuilder();
        for (char c : duzenli.toCharArray()) {
            sayi.append(Character.isLetter(c) ? String.valueOf(c - 'A' + 10) : String.valueOf(c));
        }
        return new BigInteger(sayi.toString()).mod(BigInteger.valueOf(97)).intValue() == 1;
    }

    /**
     * Kart sahibi / gönderen adı: 2. Kişi'nin kayıt ekranındaki kuralın aynısı (Dogrulayici.isim):
     * 2–50 karakter, yalnızca harf ve boşluk. Rakam ya da özel karakter içeren ad kabul edilmez.
     */
    public static String isimKontrol(String ad, String alanAdi) throws exception.OdemeBasarisizException {
        try {
            return model.Dogrulayici.isim(ad, alanAdi);
        } catch (IllegalArgumentException e) {
            throw new exception.OdemeBasarisizException(e.getMessage());
        }
    }

    /** Tutar pozitif mi? (eksi tutarla "ödeme" yapıp para kazanmayı engeller) */
    public static boolean tutarGecerli(BigDecimal tutar) {
        return tutar != null && tutar.signum() > 0;
    }
}
