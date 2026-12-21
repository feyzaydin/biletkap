package guvenlik;

import bildirim.MailServisi;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Maile gönderilen doğrulama kodları. Kod, istendiği amaca ve adrese bağlıdır: üyelik için gelen kodla şifre değiştirilemez.
 * Mail yağmuruna karşı sınır: aynı adrese dakikada 1, saatte 5; bu bilgisayardan saatte toplam 40 kod.
 */
public final class MailKodu {
    public enum Amac {
        UYELIK("Biletix üyelik kodunuz", "Üyeliğinizi tamamlamak için"),
        SIFRE("Biletix şifre yenileme kodunuz", "Şifrenizi yenilemek için"),
        TELEFON("Biletix telefon değiştirme kodunuz", "Telefon numaranızı değiştirmek için"),
        EPOSTA("Biletix e-posta onay kodunuz", "Yeni e-posta adresinizi onaylamak için"),
        HESAP_SILME("Biletix hesap silme kodunuz", "HESABINIZI SİLMEK için"),
        OGRENCI("Biletix öğrenci onay kodunuz", "Öğrenci hesabınızı onaylamak için");

        final String konu, aciklama;
        Amac(String konu, String aciklama) { this.konu = konu; this.aciklama = aciklama; }
    }

    private static final Duration ARA = Duration.ofSeconds(60), SAAT = Duration.ofHours(1);
    private static final int SAATTE_ADRES = 5, SAATTE_TOPLAM = 40;
    private static final Map<String, DogrulamaKodu> KODLAR = new HashMap<>();
    private static final Map<String, Deque<Instant>> GONDERILEN = new HashMap<>();
    private static final Deque<Instant> TOPLAM = new ArrayDeque<>();

    private MailKodu() {}

    /**
     * @param gercek   false: hiçbir şey gönderilmez ama dışarıdan aynı görünür ("bu adres kayıtlı mı?" anlaşılmasın)
     * @param basarisiz gönderilemezse mesajla çağrılır (arka plandan)
     * @return false: son 1 dakika içinde kod gönderilmiş, yenisi gönderilmedi
     * @throws IllegalArgumentException bu saatte çok fazla kod istendi
     */
    public static synchronized boolean gonder(Amac amac, String eposta, boolean gercek, Consumer<String> basarisiz) {
        String anahtar = amac + "|" + eposta;
        Instant simdi = Instant.now();
        DogrulamaKodu onceki = KODLAR.get(anahtar);
        if (onceki != null && onceki.getOlusturma().plus(ARA).isAfter(simdi)) return false;
        GONDERILEN.values().forEach(d -> eskileriSil(d, simdi));
        GONDERILEN.values().removeIf(Deque::isEmpty);
        eskileriSil(TOPLAM, simdi);
        Deque<Instant> adres = GONDERILEN.computeIfAbsent(eposta, k -> new ArrayDeque<>());
        if (adres.size() >= SAATTE_ADRES || TOPLAM.size() >= SAATTE_TOPLAM)
            throw new IllegalArgumentException("Çok fazla kod istendi. Lütfen daha sonra tekrar deneyin.");
        adres.add(simdi);
        TOPLAM.add(simdi);
        KODLAR.values().removeIf(k -> k.getOlusturma().plus(SAAT).isBefore(simdi));
        DogrulamaKodu kod = new DogrulamaKodu();
        KODLAR.put(anahtar, kod);
        if (!gercek) return true;
        MailServisi.kod(eposta, amac.konu, amac.aciklama, kod.getKod(), hata -> {
            iptal(anahtar, kod);   // hemen yeniden istenebilsin
            basarisiz.accept(hata);
        });
        return true;
    }

    private static synchronized void iptal(String anahtar, DogrulamaKodu kod) { KODLAR.remove(anahtar, kod); }

    private static void eskileriSil(Deque<Instant> d, Instant simdi) {
        while (!d.isEmpty() && d.peekFirst().isBefore(simdi.minus(SAAT))) d.pollFirst();
    }

    /** Kod doğruysa döner ve kod biter; değilse gösterilebilir mesajla IllegalArgumentException. */
    public static synchronized void dogrula(Amac amac, String eposta, String girilen) {
        DogrulamaKodu k = KODLAR.get(amac + "|" + eposta);
        if (k == null) throw new IllegalArgumentException("Önce mailinize kod gönderin.");
        k.dogrula(girilen);
        KODLAR.remove(amac + "|" + eposta);
    }
}
