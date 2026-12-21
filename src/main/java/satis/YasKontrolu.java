package satis;

import exception.BiletSistemiException;
import model.Bilet;
import model.Etkinlik;
import model.Musteri;

import java.time.LocalDate;
import java.time.Period;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Müşterilerin doğum tarihleri ve etkinlik yaş sınırı kontrolü.
 * <p>
 * Doğum tarihi Musteri sınıfına eklenmedi: 2. Kişi'nin sınıfını değiştirmemek ve eski kayıt dosyalarını
 * bozmamak için ayrı tutulur (müşteri id → doğum tarihi).
 * Yaş, ETKİNLİK TARİHİNDEKİ yaşa göre hesaplanır (bugün 17, etkinlik günü 18 olan alabilir).
 * Not: doğum tarihi kullanıcının beyanıdır; gerçek hayatta girişte kimlik kontrolü yapılır.
 */
public final class YasKontrolu {
    public static final int EN_KUCUK_UYELIK_YASI = 13;
    private static final Map<String, LocalDate> DOGUM_TARIHLERI = new HashMap<>();

    private YasKontrolu() {}

    /** Kayıt formunda çağrılır; geçersizse kullanıcıya gösterilebilir mesajla IllegalArgumentException. */
    public static void dogrula(LocalDate dogum) {
        if (dogum == null) throw new IllegalArgumentException("Doğum tarihinizi seçin.");
        if (dogum.isAfter(LocalDate.now())) throw new IllegalArgumentException("Doğum tarihi gelecekte olamaz.");
        if (dogum.isBefore(LocalDate.now().minusYears(120))) throw new IllegalArgumentException("Geçerli bir doğum tarihi girin.");
        if (Period.between(dogum, LocalDate.now()).getYears() < EN_KUCUK_UYELIK_YASI)
            throw new IllegalArgumentException("Üyelik için en az " + EN_KUCUK_UYELIK_YASI + " yaşında olmalısınız.");
    }

    public static synchronized void kaydet(String musteriId, LocalDate dogum) {
        dogrula(dogum);
        LocalDate eski = DOGUM_TARIHLERI.get(musteriId);
        if (eski != null && !eski.equals(dogum))   // yoksa yaş küçültülüp 18 yaş altı indirimi alınabilirdi
            throw new IllegalArgumentException("Doğum tarihi sonradan değiştirilemez.");
        DOGUM_TARIHLERI.put(musteriId, dogum);
    }

    public static synchronized Optional<LocalDate> dogumTarihi(String musteriId) {
        return Optional.ofNullable(DOGUM_TARIHLERI.get(musteriId));
    }

    /** Bugün 18 yaşından küçük mü? Doğum tarihi bilinmiyorsa false. */
    public static synchronized boolean onSekizAltiMi(Musteri m) {
        LocalDate d = DOGUM_TARIHLERI.get(m.getId());
        return d != null && Period.between(d, LocalDate.now()).getYears() < 18;
    }

    /** Sepette yaş sınırlı etkinlik var ama müşterinin doğum tarihi bilinmiyor mu? (ekran sormak için) */
    public static synchronized boolean dogumTarihiGerekli(Musteri m, Iterable<Bilet> biletler) {
        if (DOGUM_TARIHLERI.containsKey(m.getId())) return false;
        for (Bilet b : biletler) if (b.getEtkinlik().getAge_limit() > 0) return true;
        return false;
    }

    /** Satın almada SatisYoneticisi çağırır: yaş sınırını karşılamıyorsa satış yapılmaz. */
    static synchronized void kontrolEt(Musteri m, Etkinlik e) throws BiletSistemiException {
        if (e.getAge_limit() <= 0) return;
        LocalDate dogum = DOGUM_TARIHLERI.get(m.getId());
        if (dogum == null)
            throw new BiletSistemiException(e.getName() + " " + e.getAge_limit() + "+ bir etkinlik; doğum tarihinizi girmeniz gerekiyor.");
        int yas = Period.between(dogum, e.getDate().toLocalDate()).getYears();
        if (yas < e.getAge_limit())
            throw new BiletSistemiException(e.getName() + " " + e.getAge_limit() + "+ bir etkinlik; etkinlik tarihinde "
                    + yas + " yaşında olacağınız için bilet alamazsınız.");
    }

    public static synchronized Map<String, LocalDate> tumu() { return new HashMap<>(DOGUM_TARIHLERI); }

    public static synchronized void geriYukle(Map<String, LocalDate> kayit) {
        DOGUM_TARIHLERI.clear();
        if (kayit != null) DOGUM_TARIHLERI.putAll(kayit);
    }
}
