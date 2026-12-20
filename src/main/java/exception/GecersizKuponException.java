package exception;

/** Kupon yok, süresi dolmuş, daha önce kullanılmış ya da deneme sınırı aşılmış. */
public class GecersizKuponException extends BiletSistemiException {
    public GecersizKuponException(String mesaj) {
        super(mesaj);
    }
}
