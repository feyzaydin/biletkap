package odeme;

import exception.OdemeBasarisizException;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Ödeme yöntemlerinin ortak sözleşmesi (interface + polimorfizm).
 * SatisYoneticisi hangi yöntemle ödendiğini bilmez; sadece ode() / iadeEt() çağırır.
 * <p>
 * Serializable: fatura ile birlikte kaydedilir. Bu yüzden uygulamalar kart numarası, CVV
 * gibi hassas verileri ALAN OLARAK TUTMAZ; sadece maskeli hali saklanır.
 */
public interface Odeme extends Serializable {

    /** Tutarı tahsil eder. Başarısızsa kullanıcıya gösterilebilir mesajla exception fırlatır. */
    void ode(BigDecimal tutar) throws OdemeBasarisizException;

    /** İade edilen tutarı aynı yönteme geri öder. */
    void iadeEt(BigDecimal tutar);

    /** "Kredi Kartı", "Havale/EFT", "Dijital Cüzdan" */
    String getYontemAdi();

    /** Faturada gösterilecek maskeli bilgi: "**** **** **** 4242" gibi. */
    String getMaskeliBilgi();
}
