package odeme;

import exception.OdemeBasarisizException;

import java.math.BigDecimal;

/** Havale/EFT ile ödeme (simülasyon). IBAN mod-97 ile doğrulanır, sadece maskeli hali saklanır. */
public class HavaleOdeme implements Odeme {
    /** Sabit sürüm numarası: sınıfa metod eklemek eski kayıt dosyalarını bozmasın. */
    private static final long serialVersionUID = 6629846468889401110L;

    private final String gonderen;
    private final String ibanMaskeli;

    public HavaleOdeme(String gonderen, String iban) throws OdemeBasarisizException {
        String temiz = OdemeDogrulayici.sadeceRakam(iban).toUpperCase();
        String ad = OdemeDogrulayici.isimKontrol(gonderen, "Gönderenin adı");
        if (!OdemeDogrulayici.ibanGecerli(temiz))
            throw new OdemeBasarisizException("IBAN geçersiz. TR ile başlayan 26 karakterlik IBAN girin.");
        this.gonderen = ad;
        this.ibanMaskeli = "TR** **** **** **** **** **" + temiz.substring(24);
    }

    @Override
    public void ode(BigDecimal tutar) throws OdemeBasarisizException {
        if (!OdemeDogrulayici.tutarGecerli(tutar))
            throw new OdemeBasarisizException("Geçersiz ödeme tutarı.");
    }

    @Override public void iadeEt(BigDecimal tutar) { /* simülasyon: aynı IBAN'a iade */ }
    @Override public String getYontemAdi() { return "Havale/EFT"; }
    @Override public String getMaskeliBilgi() { return ibanMaskeli + " (" + gonderen + ")"; }
}
