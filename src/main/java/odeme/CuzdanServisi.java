package odeme;

import exception.OdemeBasarisizException;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * Müşterilerin dijital cüzdan bakiyeleri (müşteri id → bakiye).
 * Bakiye Musteri sınıfına eklenmedi: arkadaşın sınıfını değiştirmemek için ayrı serviste tutulur.
 * Demo için her müşteri 1000 TL ile başlar.
 */
public final class CuzdanServisi {
    public static final BigDecimal BASLANGIC_BAKIYESI = new BigDecimal("1000.00");
    private static final Map<String, BigDecimal> BAKIYELER = new HashMap<>();

    private CuzdanServisi() {}

    public static synchronized BigDecimal bakiye(String musteriId) {
        return BAKIYELER.computeIfAbsent(musteriId, id -> BASLANGIC_BAKIYESI);
    }

    /** Bakiye kontrolü ve düşme tek adımda (synchronized): iki ödeme aynı anda aynı parayı harcayamaz. */
    static synchronized void cek(String musteriId, BigDecimal tutar) throws OdemeBasarisizException {
        BigDecimal mevcut = bakiye(musteriId);
        if (mevcut.compareTo(tutar) < 0)
            throw new OdemeBasarisizException("Cüzdan bakiyesi yetersiz (bakiye: " + mevcut + " TL).");
        BAKIYELER.put(musteriId, mevcut.subtract(tutar));
    }

    static synchronized void yatir(String musteriId, BigDecimal tutar) {
        BAKIYELER.put(musteriId, bakiye(musteriId).add(tutar));
    }

    /** Kayıt servisi için: tüm bakiyelerin kopyası. */
    public static synchronized Map<String, BigDecimal> tumBakiyeler() { return Map.copyOf(BAKIYELER); }

    /** Kayıt servisi için: dosyadan okunan bakiyeleri geri yükler. */
    public static synchronized void geriYukle(Map<String, BigDecimal> kayit) {
        BAKIYELER.clear();
        BAKIYELER.putAll(kayit);
    }
}
