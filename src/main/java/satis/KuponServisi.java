package satis;

import exception.GecersizKuponException;
import guvenlik.GuvenlikLogu;
import model.BiletKategorisi;
import model.Musteri;
import model.Sepet;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Kuponların doğrulanması.
 * <p>
 * Güvenlik: kupon kodları tahmin edilerek denenebilir (brute force). Bir müşteri 10 dakika içinde
 * 5 hatalı kupon denerse 10 dakika boyunca kupon giremez; her ret güvenlik loguna yazılır.
 */
public final class KuponServisi {
    public static final int AZAMI_HATALI_DENEME = 5;
    public static final Duration DENEME_PENCERESI = Duration.ofMinutes(10);

    /** Koşullu kuponlar: kural koda bağlıdır, yönetici silip farklı oranla yeniden açsa da geçerli kalır. */
    public static final String OGRENCI_KUPONU = "OGRENCI10";
    public static final String GENC_KUPONU = "GENC10";
    public static final String HOSGELDIN_KUPONU = "HOSGELDIN50";

    private static final Map<String, IndirimKuponu> KUPONLAR = new LinkedHashMap<>();
    private static final Map<String, Deque<Instant>> HATALI_DENEMELER = new HashMap<>();

    static {
        LocalDate yilSonu = LocalDate.of(LocalDate.now().getYear() + 1, 1, 31);
        ekle(new IndirimKuponu("OGRENCI10", 10, yilSonu, 1000));
        ekle(new IndirimKuponu("YILBASI25", 25, yilSonu, 100));
        ekle(new IndirimKuponu("HOSGELDIN50", 50, yilSonu, 20));
        gencKuponuEkle();
    }

    /** 18 yaş altı kuponu. Bu kupon çıkmadan önce kaydedilmiş dosyalar yüklenince de bir kez çağrılır. */
    public static synchronized void gencKuponuEkle() {
        if (!KUPONLAR.containsKey(GENC_KUPONU))
            ekle(new IndirimKuponu(GENC_KUPONU, 10, LocalDate.of(LocalDate.now().getYear() + 1, 1, 31), 1000));
    }

    /** Müşteri kuponun koşulunu sağlamıyorsa nedeni; sağlıyorsa boş. (Kampanyalar sayfası da kullanır.) */
    public static Optional<String> kosulEngeli(String kod, Musteri m) {
        return Optional.ofNullable(switch (kod) {
            case OGRENCI_KUPONU -> OgrenciOnayi.ogrenciMi(m) ? null
                    : "Bu kupon için Profilim sekmesinden öğrenci onayı almalısınız.";
            case GENC_KUPONU -> YasKontrolu.onSekizAltiMi(m) ? null : "Bu kupon yalnızca 18 yaş altı içindir.";
            // İade edilse de alışveriş sayılır; davetiye alışveriş değildir.
            case HOSGELDIN_KUPONU -> SatisYoneticisi.getInstance().faturalari(m).stream().allMatch(Fatura::isDavetiye) ? null
                    : "Bu kupon yalnızca ilk alışverişte geçerlidir.";
            default -> null;
        });
    }

    /** Öğrenci bileti zaten indirimlidir; kuponla birleşmez. */
    public static void sepetKontrol(Sepet s) throws GecersizKuponException {
        if (s.getBiletler().stream().anyMatch(b -> b.getKategori() == BiletKategorisi.OGRENCI))
            throw new GecersizKuponException("Öğrenci bileti bulunan sepette kupon kullanılamaz.");
    }

    private KuponServisi() {}

    private static void ekle(IndirimKuponu k) { KUPONLAR.put(k.getKod(), k); }

    /** Kupon geçerliyse döner; değilse sebebiyle exception fırlatır ve hatalı denemeyi sayar. */
    public static synchronized IndirimKuponu dogrula(String kod, Musteri musteri) throws GecersizKuponException {
        String musteriId = musteri.getId();
        Deque<Instant> denemeler = HATALI_DENEMELER.computeIfAbsent(musteriId, id -> new ArrayDeque<>());
        Instant simdi = Instant.now();
        while (!denemeler.isEmpty() && denemeler.peekFirst().isBefore(simdi.minus(DENEME_PENCERESI)))
            denemeler.pollFirst();
        if (denemeler.size() >= AZAMI_HATALI_DENEME) {
            GuvenlikLogu.kaydet(GuvenlikLogu.Olay.KUPON_DENEME_SINIRI, musteri.getKullaniciAdi(), "kupon denemesi engellendi");
            throw new GecersizKuponException("Çok fazla hatalı kupon denemesi. Lütfen 10 dakika sonra tekrar deneyin.");
        }

        String temiz = kod == null ? "" : kod.strip().toUpperCase(Locale.ROOT);
        IndirimKuponu kupon = temiz.matches("[A-Z0-9]{3,20}") ? KUPONLAR.get(temiz) : null;
        try {
            if (kupon == null) throw new GecersizKuponException("Kupon kodu bulunamadı.");
            kupon.kontrolEt(musteriId, LocalDate.now());
        } catch (GecersizKuponException e) {
            denemeler.addLast(simdi);
            // Loga kullanıcının yazdığı kod değil, bizim ret sebebimiz yazılır (log injection önlemi).
            GuvenlikLogu.kaydet(GuvenlikLogu.Olay.KUPON_REDDEDILDI, musteri.getKullaniciAdi(), e.getMessage());
            throw e;
        }
        // Koşul reddi kod tahmini değildir; hatalı deneme olarak sayılmaz.
        Optional<String> engel = kosulEngeli(temiz, musteri);
        if (engel.isPresent()) throw new GecersizKuponException(engel.get());
        return kupon;
    }

    /** Ödeme başarılı olduktan sonra SatisYoneticisi çağırır. */
    static synchronized void kullanildi(IndirimKuponu kupon, String musteriId) {
        kupon.kullan(musteriId);
        HATALI_DENEMELER.remove(musteriId);
    }

    /**
     * Yönetici yeni kupon oluşturur. Yetki burada da kontrol edilir; işlem güvenlik loguna yazılır.
     * Kurallar IndirimKuponu kurucusunda: kod 3-20 büyük harf/rakam, indirim %1-%90, limit en az 1.
     */
    public static synchronized IndirimKuponu olustur(String kod, int yuzde, LocalDate sonGecerlilik, int limit,
                                                     model.Kullanici yapan) {
        if (yapan == null || yapan.getRol() != model.Rol.ADMIN)
            throw new SecurityException("Kupon oluşturma yetkisi yalnızca ADMIN'dedir.");
        String temiz = kod == null ? "" : kod.strip().toUpperCase(Locale.ROOT);
        if (KUPONLAR.containsKey(temiz)) throw new IllegalArgumentException(temiz + " kodlu bir kupon zaten var.");
        if (sonGecerlilik == null || sonGecerlilik.isBefore(LocalDate.now()))
            throw new IllegalArgumentException("Son geçerlilik tarihi bugün ya da ileri bir tarih olmalıdır.");
        IndirimKuponu k = new IndirimKuponu(temiz, yuzde, sonGecerlilik, limit);
        ekle(k);
        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.KUPON_OLUSTURULDU, yapan.getKullaniciAdi(),
                temiz + " %" + yuzde + " · " + limit + " hak · " + sonGecerlilik);
        return k;
    }

    /**
     * Yönetici kuponu siler; kod artık kullanılamaz. Eski faturalar etkilenmez (yalnızca kupon kodunu saklarlar).
     * Not: aynı kodla yeniden kupon açılırsa kullanım geçmişi sıfırdan başlar.
     */
    public static synchronized void sil(String kod, model.Kullanici yapan) {
        if (yapan == null || yapan.getRol() != model.Rol.ADMIN)
            throw new SecurityException("Kupon silme yetkisi yalnızca ADMIN'dedir.");
        IndirimKuponu k = KUPONLAR.remove(kod);
        if (k == null) throw new IllegalArgumentException("Kupon bulunamadı.");
        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.KUPON_SILINDI, yapan.getKullaniciAdi(),
                k.getKod() + " · " + k.getKullanimSayisi() + " kez kullanılmıştı");
    }

    public static synchronized List<IndirimKuponu> tumKuponlar() { return new ArrayList<>(KUPONLAR.values()); }

    /** Kayıt servisi için: dosyadan okunan kuponları geri yükler. */
    public static synchronized void geriYukle(List<IndirimKuponu> kuponlar) {
        KUPONLAR.clear();
        kuponlar.forEach(KuponServisi::ekle);
    }
}
