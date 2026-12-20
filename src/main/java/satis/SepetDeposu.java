package satis;

import model.Bilet;
import model.Etkinlik;
import model.EtkinlikKatalogu;
import model.Sepet;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Müşterilerin sepetleri (müşteri id → sepet). Çıkış yapınca ya da uygulama kapanınca sepet kaybolmaz.
 * <p>
 * Sepete eklemek koltuğu AYIRMAZ (bilinçli karar: biri bütün koltukları sepete atıp kilitleyemez — DoS önlemi).
 * Bu yüzden sepet geri yüklenirken bayatlamış biletler temizlenir: koltuk bu arada satıldıysa,
 * etkinlik geçtiyse ya da silindiyse bilet sepetten çıkarılır.
 */
public final class SepetDeposu {
    private static final Map<String, Sepet> SEPETLER = new HashMap<>();
    private static int sonTemizlenen;

    private SepetDeposu() {}

    /** Müşterinin kayıtlı sepetini döner (yoksa yeni sepet), bayat biletleri temizleyerek. */
    public static synchronized Sepet al(String musteriId) {
        Sepet s = SEPETLER.computeIfAbsent(musteriId, id -> new Sepet());
        sonTemizlenen = 0;
        for (Bilet b : s.getBiletler()) {
            Optional<Etkinlik> guncel = EtkinlikKatalogu.getInstance().bul(b.getEtkinlik().getId());
            boolean gecersiz = guncel.isEmpty()
                    || !guncel.get().getDate().isAfter(LocalDateTime.now())
                    || guncel.get().isDolu(b.getKoltuk());
            if (gecersiz) {
                s.biletCikar(b);
                sonTemizlenen++;
            }
        }
        return s;
    }

    /** Son al() çağrısında sepetten çıkarılan bilet sayısı (müşteriye bilgi vermek için). */
    public static synchronized int sonTemizlenen() { return sonTemizlenen; }

    /** Kayıt servisi için. */
    public static synchronized Map<String, Sepet> tumu() { return new HashMap<>(SEPETLER); }

    public static synchronized void geriYukle(Map<String, Sepet> kayit) {
        SEPETLER.clear();
        SEPETLER.putAll(kayit);
    }
}
