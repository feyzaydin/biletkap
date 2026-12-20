package exception;

/**
 * Bilet sisteminin tüm iş kuralı hatalarının ortak üst sınıfı.
 * <p>
 * Checked exception (Exception'dan türer): satinAl() / iadeEt() çağıran her ekran bu hataları
 * ele almak ZORUNDA kalır; "ödeme başarısız olursa ne olacak?" sorusu unutulamaz.
 * Mesajlar kullanıcıya gösterilmek üzere yazılır; teknik ayrıntı (stack trace) içermez.
 */
public class BiletSistemiException extends Exception {
    public BiletSistemiException(String mesaj) {
        super(mesaj);
    }

    /** Teknik sebep loga yazılmak üzere saklanır, kullanıcıya sadece sade mesaj gösterilir. */
    public BiletSistemiException(String mesaj, Throwable sebep) {
        super(mesaj, sebep);
    }
}
