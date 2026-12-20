package bildirim;

import java.util.function.Consumer;

/**
 * Kullanıcıya "telefon bildirimi" gönderir: banka doğrulama kodu, satın alma onayı, iade bilgisi.
 * <p>
 * Kanal: Telegram ayarlıysa mesaj Telegram'a gider ({@link TelegramIstemcisi}). Ayarlı değilse ya da
 * gönderim başarısız olursa (internet yok vb.) mesaj uygulama içinde "telefon bildirimi" olarak gösterilir.
 * Böylece demo her koşulda çalışır.
 * <p>
 * Gizlilik: bildirimlerde TC, telefon, kart numarası gibi veriler yer almaz; en fazla ad ve kartın son 4 hanesi.
 */
public final class BildirimServisi {
    private static Consumer<String> yerelGosterici = m -> System.out.println("[bildirim] " + m);
    private static Consumer<String> dinleyici = m -> {};

    private BildirimServisi() {}

    /** Arayüz, Telegram yokken bildirimleri ekranda göstermek için kendini buraya kaydeder. */
    public static void setYerelGosterici(Consumer<String> g) { yerelGosterici = g; }

    /** Testler için: gönderilen her mesajı yakalar. */
    public static void setDinleyici(Consumer<String> d) { dinleyici = d == null ? m -> {} : d; }

    /** Telegram ayarlı mı? (ekranda "kod Telegram'a gönderildi" demek için) */
    public static boolean telegramAktif() { return TelegramIstemcisi.ayarliMi(); }

    /**
     * Görsel gönderir (ör. bilet QR'ı). Sadece Telegram ayarlıysa gönderilir; değilse sessizce atlanır
     * (bilet zaten Biletlerim'de görünür). Görsel tembel üretilir: Telegram yoksa hiç oluşturulmaz.
     */
    public static void gonderFoto(java.util.function.Supplier<byte[]> png, String aciklama) {
        if (!TelegramIstemcisi.ayarliMi()) return;
        try {
            TelegramIstemcisi.gonderFoto(png.get(), aciklama);
        } catch (RuntimeException e) {
            System.err.println("[biletix] Bilet görseli hazırlanamadı.");
        }
    }

    public static void gonder(String mesaj) {
        dinleyici.accept(mesaj);
        if (TelegramIstemcisi.ayarliMi()) {
            // Arka planda gönderilir; başarısız olursa uygulama içinde gösterilir.
            TelegramIstemcisi.gonder(mesaj, () -> yerelGosterici.accept(mesaj));
        } else {
            yerelGosterici.accept(mesaj);
        }
    }
}
