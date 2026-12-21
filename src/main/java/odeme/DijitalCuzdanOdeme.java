package odeme;

import exception.OdemeBasarisizException;

import java.math.BigDecimal;

/**
 * KALDIRILDI: dijital cüzdanla artık ödeme yapılamaz. Sınıf yalnızca, daha önce cüzdanla ödenmiş faturaların
 * bulunduğu eski kayıt dosyaları açılabilsin diye duruyor (silinirse o dosyalar okunamaz).
 */
public class DijitalCuzdanOdeme implements Odeme {
    private static final long serialVersionUID = 7288335542075204934L;

    private final String musteriId;

    private DijitalCuzdanOdeme(String musteriId) { this.musteriId = musteriId; }

    @Override public void ode(BigDecimal tutar) throws OdemeBasarisizException {
        throw new OdemeBasarisizException("Dijital cüzdan artık kullanılmıyor.");
    }
    @Override public void iadeEt(BigDecimal tutar) { /* cüzdan bakiyesi yok; tutar faturada görünür */ }
    @Override public String getYontemAdi() { return "Dijital Cüzdan"; }
    @Override public String getMaskeliBilgi() { return "Eski kayıt"; }
}
