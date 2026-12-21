package satis;

import bildirim.BildirimServisi;
import guvenlik.DogrulamaKodu;
import guvenlik.GuvenlikLogu;
import exception.BiletSistemiException;
import model.Bilet;
import model.BiletKategorisi;
import model.Dogrulayici;
import model.Musteri;
import model.RezervasyonDurumu;

import java.io.Serializable;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Öğrenci onayı: müşteri .edu.tr uzantılı okul adresine gelen kodu girince hesabı 1 yıl öğrenci sayılır.
 * Bir okul adresi yalnızca bir hesapta kullanılabilir (süresi dolsa bile başka hesaba geçemez).
 */
public final class OgrenciOnayi {
    /** Onaylanan okul adresi ve onayın son günü. */
    public record Onay(String eposta, LocalDate bitis) implements Serializable {}

    private record Bekleyen(String eposta, DogrulamaKodu kod) {}

    private static final Duration YENI_KOD_ARASI = Duration.ofSeconds(60);
    private static final Map<String, Onay> ONAYLAR = new HashMap<>();
    private static final Map<String, Bekleyen> BEKLEYENLER = new HashMap<>();

    private OgrenciOnayi() {}

    public static synchronized Optional<Onay> onay(String musteriId) { return Optional.ofNullable(ONAYLAR.get(musteriId)); }

    public static synchronized boolean ogrenciMi(Musteri m) {
        Onay o = ONAYLAR.get(m.getId());
        return o != null && !LocalDate.now().isAfter(o.bitis());
    }

    /** Okul adresini denetler ve kod gönderir; sorun varsa gösterilebilir mesajla IllegalArgumentException. */
    public static synchronized void kodGonder(Musteri m, String eposta) {
        String e = Dogrulayici.eposta(eposta);
        if (!e.endsWith(".edu.tr"))
            throw new IllegalArgumentException("Okul e-postanız .edu.tr ile bitmelidir.");
        baskaHesaptaMi(m, e);
        Bekleyen b = BEKLEYENLER.get(m.getId());
        if (b != null && b.kod().getOlusturma().plus(YENI_KOD_ARASI).isAfter(Instant.now()))
            throw new IllegalArgumentException("Az önce kod gönderildi. Yeni kod için 1 dakika bekleyin.");
        DogrulamaKodu kod = new DogrulamaKodu();
        BEKLEYENLER.put(m.getId(), new Bekleyen(e, kod));
        // Mail sistemi bağlanınca kod buradan okul adresine gönderilecek.
        BildirimServisi.gonder("🎓 Biletix: " + e + " için öğrenci doğrulama kodunuz: " + kod.getKod()
                + ". Kod 10 dakika geçerlidir, kimseyle paylaşmayın.");
    }

    public static synchronized Onay onayla(Musteri m, String girilenKod) {
        Bekleyen b = BEKLEYENLER.get(m.getId());
        if (b == null) throw new IllegalArgumentException("Önce okul e-postanıza kod gönderin.");
        b.kod().dogrula(girilenKod);
        BEKLEYENLER.remove(m.getId());
        baskaHesaptaMi(m, b.eposta());   // kod beklerken başka hesap almış olabilir
        Onay o = new Onay(b.eposta(), LocalDate.now().plusYears(1));
        ONAYLAR.put(m.getId(), o);
        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.OGRENCI_ONAYLANDI, m.getKullaniciAdi(), "son gün " + o.bitis());
        return o;
    }

    /**
     * Öğrenci her etkinlik için en fazla 1 geçerli öğrenci bileti alabilir (arkadaşlarına indirimli bilet dağıtamasın).
     * @param yeni alınmak istenen biletler; müşterinin iade edilmemiş biletleriyle birlikte sayılır
     */
    public static void biletSiniri(Musteri m, List<Bilet> yeni) throws BiletSistemiException {
        Set<String> etkinlikler = new HashSet<>();
        for (Bilet b : m.getBiletler())
            if (b.getKategori() == BiletKategorisi.OGRENCI && b.getDurum() == RezervasyonDurumu.AKTIF)
                etkinlikler.add(b.getEtkinlik().getId());
        for (Bilet b : yeni)
            if (b.getKategori() == BiletKategorisi.OGRENCI && !etkinlikler.add(b.getEtkinlik().getId()))
                throw new BiletSistemiException(b.getEtkinlik().getName()
                        + " için en fazla 1 öğrenci bileti alabilirsiniz; diğer koltuklar için Standart seçin.");
    }

    private static void baskaHesaptaMi(Musteri m, String eposta) {
        String yalin = yalin(eposta);
        for (Map.Entry<String, Onay> x : ONAYLAR.entrySet())
            if (!x.getKey().equals(m.getId()) && yalin(x.getValue().eposta()).equals(yalin))
                throw new IllegalArgumentException("Bu okul e-postası başka bir hesapta kullanılmış.");
    }

    /** ali+1@okul.edu.tr ile ali@okul.edu.tr aynı posta kutusudur. */
    private static String yalin(String e) { return e.replaceFirst("\\+[^@]*@", "@"); }

    /** Kayıt servisi için. */
    public static synchronized Map<String, Onay> tumu() { return new HashMap<>(ONAYLAR); }

    public static synchronized void geriYukle(Map<String, Onay> kayit) {
        ONAYLAR.clear();
        BEKLEYENLER.clear();
        if (kayit != null) ONAYLAR.putAll(kayit);
    }
}
