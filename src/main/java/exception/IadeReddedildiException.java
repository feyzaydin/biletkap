package exception;

/** İade kurallarına uymayan istek: bilet başkasına ait, zaten iade edilmiş ya da etkinliğe çok az kalmış. */
public class IadeReddedildiException extends BiletSistemiException {
    public IadeReddedildiException(String mesaj) {
        super(mesaj);
    }
}
