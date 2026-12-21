package model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Bilet (ARAYUZLER.md Bölüm 3). Alt sınıflar: StandartBilet, VIPBilet, OgrenciBilet.
 * Kurucu: {@code new VIPBilet(etkinlik, koltuk)}.
 * <p>
 * Kurucu, koltuğun gerçekten etkinliğin salonuna ait olduğunu ve koltuk türünün bilet türüne
 * uyduğunu denetler (VIP koltuğa yalnızca VIP bilet, diğer koltuklara Standart/Öğrenci bilet).
 */
public abstract class Bilet implements Serializable {
    /** Sabit sürüm numarası: sınıfa metod eklemek eski kayıt dosyalarını bozmasın. */
    private static final long serialVersionUID = -3052884519513329933L;
    private String id = UUID.randomUUID().toString();
    private final Etkinlik etkinlik;
    private final Koltuk koltuk;
    private LocalDateTime olusturmaZamani = LocalDateTime.now();
    private RezervasyonDurumu durum = RezervasyonDurumu.AKTIF;
    /** Satış anındaki fiyat. Satılmamış (sepetteki) bilette null: fiyat etkinliğin güncel fiyatından hesaplanır. */
    private BigDecimal sabitFiyat;

    protected Bilet(Etkinlik etkinlik, Koltuk koltuk) {
        if (etkinlik == null || koltuk == null)
            throw new IllegalArgumentException("Bilet için etkinlik ve koltuk seçilmelidir.");
        if (etkinlik.getPlace() == null || etkinlik.getPlace().getKoltuk(koltuk.getKod()) != koltuk)
            throw new IllegalArgumentException("Seçilen koltuk bu etkinliğin salonunda değil.");
        if (koltuk.isVip() != (getKategori() == BiletKategorisi.VIP))
            throw new IllegalArgumentException(koltuk.isVip()
                    ? "VIP koltuk için yalnızca VIP bilet alınabilir."
                    : "VIP bilet yalnızca VIP koltuklar için alınabilir.");
        this.etkinlik = etkinlik;
        this.koltuk = koltuk;
    }

    public String getId() { return id; }
    /** Yalnızca veritabanından okurken çağrılır: bilet, kayıtlı bilgileriyle geri yüklenir (sepetteki bilette fiyat null). */
    public void kaydiYukle(String id, LocalDateTime olusturma, RezervasyonDurumu durum, BigDecimal fiyat) {
        this.id = id;
        this.olusturmaZamani = olusturma;
        this.durum = durum;
        this.sabitFiyat = fiyat;
    }
    /** Satışta çağrılır: etkinliğin fiyatı sonradan değişse de bu biletin fiyatı (ve iadesi) değişmez. */
    public void fiyatiSabitle() { if (sabitFiyat == null) sabitFiyat = fiyatHesapla(); }
    public Etkinlik getEtkinlik() { return etkinlik; }
    public Koltuk getKoltuk() { return koltuk; }
    public LocalDateTime getOlusturmaZamani() { return olusturmaZamani; }
    public RezervasyonDurumu getDurum() { return durum; }

    /** Yalnızca SatisYoneticisi çağırır (iade). Aynı bilet iki kez iade edilemez: Bölüm 5. */
    public void setDurum(RezervasyonDurumu d) {
        if (d == null) throw new IllegalArgumentException("Durum boş olamaz.");
        if (durum == RezervasyonDurumu.IADE_EDILDI)
            throw new IllegalStateException("İade edilmiş bilet tekrar değiştirilemez.");
        durum = d;
    }

    /** Etkinliğin temel fiyatı × kategori katsayısı, kuruşa yuvarlanmış. */
    public BigDecimal fiyatHesapla() {
        if (sabitFiyat != null) return sabitFiyat;
        BigDecimal temel = etkinlik.getPrice() == null ? BigDecimal.ZERO : etkinlik.getPrice();
        return temel.multiply(katsayi()).setScale(2, RoundingMode.HALF_UP);
    }

    /** Fiyat katsayısı: Standart 1.00, VIP 1.50, Öğrenci 0.50. */
    protected abstract BigDecimal katsayi();

    public abstract BiletKategorisi getKategori();

    @Override public String toString() {
        return etkinlik.getName() + " · " + koltuk.getKod() + " · " + getKategori();
    }
}
