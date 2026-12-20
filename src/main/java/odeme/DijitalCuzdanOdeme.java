package odeme;

import exception.OdemeBasarisizException;

import java.math.BigDecimal;

/** Uygulama içi cüzdandan ödeme. Bakiye CuzdanServisi'nde tutulur. */
public class DijitalCuzdanOdeme implements Odeme {
    /** Sabit sürüm numarası: sınıfa metod eklemek eski kayıt dosyalarını bozmasın. */
    private static final long serialVersionUID = 7288335542075204934L;

    private final String musteriId;

    public DijitalCuzdanOdeme(String musteriId) {
        if (musteriId == null) throw new IllegalArgumentException("Müşteri bilgisi eksik.");
        this.musteriId = musteriId;
    }

    @Override
    public void ode(BigDecimal tutar) throws OdemeBasarisizException {
        if (!OdemeDogrulayici.tutarGecerli(tutar))
            throw new OdemeBasarisizException("Geçersiz ödeme tutarı.");
        CuzdanServisi.cek(musteriId, tutar);
    }

    @Override public void iadeEt(BigDecimal tutar) { CuzdanServisi.yatir(musteriId, tutar); }
    @Override public String getYontemAdi() { return "Dijital Cüzdan"; }
    @Override public String getMaskeliBilgi() { return "Biletix Cüzdan"; }
}
