package satis;

import model.Bilet;
import model.Musteri;
import model.RezervasyonDurumu;
import odeme.Odeme;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Bir satın almanın faturası.
 * <p>
 * Güvenlik: müşterinin TC / telefon gibi kişisel verileri faturaya kopyalanmaz; sadece ad-soyad
 * ve id tutulur. Ödeme nesnesi sadece maskeli bilgi içerir (bkz. Odeme).
 */
public class Fatura implements Serializable {
    /** Sabit sürüm numarası: sınıfa metod eklemek eski kayıt dosyalarını bozmasın. */
    private static final long serialVersionUID = -5530258880668766278L;

    /** Bilet fiyatlarına KDV dahildir; faturada ayrıca gösterilir. */
    public static final BigDecimal KDV_ORANI = new BigDecimal("0.20");

    private final String no;
    private final LocalDateTime tarih;
    private final String musteriId;
    private final String musteriAdSoyad;
    private final List<Bilet> biletler;
    private final BigDecimal araToplam;
    private final BigDecimal indirim;
    private final String kuponKodu;
    private final BigDecimal toplam;
    private final Odeme odeme;

    Fatura(String no, Musteri musteri, List<Bilet> biletler, BigDecimal araToplam,
           BigDecimal indirim, String kuponKodu, BigDecimal toplam, Odeme odeme) {
        this(no, musteri, biletler, araToplam, indirim, kuponKodu, toplam, odeme, LocalDateTime.now());
    }

    /** Tarihi dışarıdan alan kurucu: yalnızca örnek (geçmiş) satışlar için. */
    Fatura(String no, Musteri musteri, List<Bilet> biletler, BigDecimal araToplam,
           BigDecimal indirim, String kuponKodu, BigDecimal toplam, Odeme odeme, LocalDateTime tarih) {
        this.no = no;
        this.tarih = tarih;
        this.musteriId = musteri.getId();
        this.musteriAdSoyad = musteri.getAdSoyad();
        this.biletler = new ArrayList<>(biletler);
        this.araToplam = araToplam;
        this.indirim = indirim;
        this.kuponKodu = kuponKodu;
        this.toplam = toplam;
        this.odeme = odeme;
    }

    /** Yalnızca kayıt servisi: veritabanından okunan fatura. */
    public Fatura(String no, LocalDateTime tarih, String musteriId, String musteriAdSoyad, List<Bilet> biletler,
                  BigDecimal araToplam, BigDecimal indirim, String kuponKodu, BigDecimal toplam, Odeme odeme) {
        this.no = no;
        this.tarih = tarih;
        this.musteriId = musteriId;
        this.musteriAdSoyad = musteriAdSoyad;
        this.biletler = new ArrayList<>(biletler);
        this.araToplam = araToplam;
        this.indirim = indirim;
        this.kuponKodu = kuponKodu;
        this.toplam = toplam;
        this.odeme = odeme;
    }

    public String getNo() { return no; }
    public LocalDateTime getTarih() { return tarih; }
    public String getMusteriId() { return musteriId; }
    public String getMusteriAdSoyad() { return musteriAdSoyad; }
    public List<Bilet> getBiletler() { return List.copyOf(biletler); }
    public BigDecimal getAraToplam() { return araToplam; }
    public BigDecimal getIndirim() { return indirim; }
    public String getKuponKodu() { return kuponKodu; }
    public BigDecimal getToplam() { return toplam; }
    public Odeme getOdeme() { return odeme; }

    /** Toplamın içindeki KDV: toplam × 20 / 120. */
    public BigDecimal getKdvTutari() {
        return toplam.multiply(new BigDecimal("20")).divide(new BigDecimal("120"), 2, RoundingMode.HALF_UP);
    }

    /** Ücretsiz davetiye mi? (raporlarda satıştan ayrı sayılır) */
    public boolean isDavetiye() { return odeme.getYontemAdi().equals("Davetiye"); }

    public boolean iceriyor(Bilet b) {
        return biletler.stream().anyMatch(x -> x.getId().equals(b.getId()));
    }

    /**
     * Bilet için gerçekten ödenen tutar (kupon indirimi biletlere oranla dağıtılır).
     * İade bu tutar üzerinden yapılır: indirimli alınan bilet tam fiyattan iade edilemez.
     */
    public BigDecimal biletinOdenenTutari(Bilet b) {
        if (araToplam.signum() == 0) return BigDecimal.ZERO;
        return b.fiyatHesapla().multiply(toplam).divide(araToplam, 2, RoundingMode.HALF_UP);
    }

    public BigDecimal getIadeEdilenTutar() {
        return biletler.stream().filter(b -> b.getDurum() == RezervasyonDurumu.IADE_EDILDI)
                .map(this::biletinOdenenTutari).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Toplam − iadeler: bu faturadan kalan gerçek gelir. */
    public BigDecimal getNetTutar() {
        return toplam.subtract(getIadeEdilenTutar());
    }
}
