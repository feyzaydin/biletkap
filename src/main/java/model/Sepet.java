package model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Müşterinin ödeme öncesi sepeti (ARAYUZLER.md Bölüm 3).
 * Sepete eklemek koltuğu doldurmaz; koltuk yalnızca ödeme başarılı olunca SatisYoneticisi tarafından doldurulur.
 * Ödeme anındaki son kontrol (koltuk hâlâ boş mu) SatisYoneticisi'nindir; buradaki kontroller erken uyarıdır.
 */
public class Sepet implements Serializable {
    /** Tek alışverişte en fazla bilet sayısı (karaborsa / toplu koltuk kilitleme önlemi). */
    public static final int AZAMI_BILET = 10;

    private final ArrayList<Bilet> biletler = new ArrayList<>();

    public List<Bilet> getBiletler() { return List.copyOf(biletler); }

    public void biletEkle(Bilet b) {
        if (b == null) throw new IllegalArgumentException("Bilet boş olamaz.");
        if (b.getDurum() != RezervasyonDurumu.AKTIF)
            throw new IllegalArgumentException("İade edilmiş bilet sepete eklenemez.");
        if (biletler.size() >= AZAMI_BILET)
            throw new IllegalStateException("Sepete en fazla " + AZAMI_BILET + " bilet eklenebilir.");
        if (b.getEtkinlik().isDolu(b.getKoltuk()))
            throw new IllegalStateException(b.getKoltuk().getKod() + " koltuğu dolu.");
        for (Bilet x : biletler)
            if (x.getEtkinlik().getId().equals(b.getEtkinlik().getId())
                    && x.getKoltuk().getKod().equals(b.getKoltuk().getKod()))
                throw new IllegalStateException(b.getKoltuk().getKod() + " koltuğu zaten sepette.");
        biletler.add(b);
    }

    public void biletCikar(Bilet b) { biletler.remove(b); }

    /** fiyatHesapla() toplamı, indirimsiz (kupon indirimi SatisYoneticisi'nde uygulanır). */
    public BigDecimal toplamTutar() {
        return biletler.stream().map(Bilet::fiyatHesapla).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public void temizle() { biletler.clear(); }

    public boolean isBos() { return biletler.isEmpty(); }
}
