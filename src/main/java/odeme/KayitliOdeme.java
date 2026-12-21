package odeme;

import exception.OdemeBasarisizException;

import java.math.BigDecimal;

/** Veritabanından okunan faturanın ödeme bilgisi: yalnızca yöntem ve maskeli bilgi. Yeni ödeme yapılamaz, iade edilebilir. */
public record KayitliOdeme(String getYontemAdi, String getMaskeliBilgi) implements Odeme {
    @Override public void ode(BigDecimal tutar) throws OdemeBasarisizException {
        throw new OdemeBasarisizException("Bu ödeme daha önce tamamlanmış.");
    }
    @Override public void iadeEt(BigDecimal tutar) { /* simülasyon: aynı yönteme iade */ }
}
