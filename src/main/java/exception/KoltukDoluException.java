package exception;

/** Ödeme anında koltuğun başka biri tarafından alınmış olduğu durum. */
public class KoltukDoluException extends BiletSistemiException {
    private final String koltukKodu;

    public KoltukDoluException(String koltukKodu) {
        super(koltukKodu + " koltuğu az önce satıldı. Lütfen sepetinizden çıkarıp başka bir koltuk seçin.");
        this.koltukKodu = koltukKodu;
    }

    public String getKoltukKodu() {
        return koltukKodu;
    }
}
