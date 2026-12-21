package satis;

import exception.GecersizKuponException;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

/**
 * Yüzde indirim kuponu.
 * <p>
 * İş mantığı kuralları (business logic abuse önlemleri):
 * <ul>
 *   <li>Her müşteri bir kuponu yalnızca BİR KEZ kullanabilir.</li>
 *   <li>Kuponun toplam kullanım sınırı ve son geçerlilik tarihi vardır.</li>
 *   <li>İndirim en fazla %90'dır; tutar asla eksiye düşmez.</li>
 * </ul>
 */
public class IndirimKuponu implements Serializable {
    /** Sabit sürüm numarası: sınıfa metod eklemek eski kayıt dosyalarını bozmasın. */
    private static final long serialVersionUID = 1588213125411614374L;

    private final String kod;
    private final int yuzde;
    private final LocalDate sonGecerlilik;
    private final int toplamLimit;
    private final Set<String> kullananMusteriler = new HashSet<>();

    public IndirimKuponu(String kod, int yuzde, LocalDate sonGecerlilik, int toplamLimit) {
        if (kod == null || !kod.matches("[A-Z0-9]{3,20}"))
            throw new IllegalArgumentException("Kupon kodu 3-20 büyük harf/rakam olmalıdır.");
        if (yuzde < 1 || yuzde > 90) throw new IllegalArgumentException("İndirim %1-%90 arasında olmalıdır.");
        if (toplamLimit < 1) throw new IllegalArgumentException("Kullanım sınırı en az 1 olmalıdır.");
        this.kod = kod;
        this.yuzde = yuzde;
        this.sonGecerlilik = sonGecerlilik;
        this.toplamLimit = toplamLimit;
    }

    /** Kupon bu müşteri için bugün kullanılabilir mi? Değilse sebebiyle exception fırlatır. */
    void kontrolEt(String musteriId, LocalDate bugun) throws GecersizKuponException {
        if (bugun.isAfter(sonGecerlilik))
            throw new GecersizKuponException("Bu kuponun süresi dolmuş.");
        if (kullananMusteriler.contains(musteriId))
            throw new GecersizKuponException("Bu kuponu daha önce kullandınız.");
        if (kullananMusteriler.size() >= toplamLimit)
            throw new GecersizKuponException("Bu kuponun kullanım hakkı tükenmiş.");
    }

    /** Ödeme başarılı olduktan sonra SatisYoneticisi çağırır. */
    void kullan(String musteriId) {
        kullananMusteriler.add(musteriId);
    }

    /** Kayıt servisi için: kuponu kullanan müşteriler. */
    public Set<String> getKullananlar() { return Set.copyOf(kullananMusteriler); }
    public void kullananlariYukle(Set<String> musteriler) { kullananMusteriler.addAll(musteriler); }

    public BigDecimal indirimHesapla(BigDecimal tutar) {
        BigDecimal indirim = tutar.multiply(BigDecimal.valueOf(yuzde))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        return indirim.min(tutar);
    }

    /** Müşteri bu kuponu daha önce kullandı mı? (Kampanyalar sayfası için) */
    public boolean kullandiMi(String musteriId) { return kullananMusteriler.contains(musteriId); }

    public boolean suresiDolduMu() { return LocalDate.now().isAfter(sonGecerlilik); }

    public int getToplamLimit() { return toplamLimit; }
    public int getKullanimSayisi() { return kullananMusteriler.size(); }

    public String getKod() { return kod; }
    public int getYuzde() { return yuzde; }
    public LocalDate getSonGecerlilik() { return sonGecerlilik; }
    public int getKalanKullanim() { return toplamLimit - kullananMusteriler.size(); }
}
