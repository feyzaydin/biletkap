package exception;

/** Ödeme reddedildi ya da ödeme bilgileri geçersiz. */
public class OdemeBasarisizException extends BiletSistemiException {
    public OdemeBasarisizException(String mesaj) {
        super(mesaj);
    }

    public OdemeBasarisizException(String mesaj, Throwable sebep) {
        super(mesaj, sebep);
    }
}
