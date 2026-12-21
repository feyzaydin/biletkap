package bildirim;

import java.util.function.Consumer;

/**
 * Ekranın köşesinde görünen bildirim. İki işi vardır: bankanın telefona gönderdiği 3D Secure kodunu taklit etmek ve
 * mail ayarı olmayan bilgisayarda mail yerine geçmek ({@link MailServisi}).
 * <p>
 * Gizlilik: bildirimlerde TC, telefon, kart numarası gibi veriler yer almaz; en fazla ad ve kartın son 4 hanesi.
 */
public final class BildirimServisi {
    private static Consumer<String> yerelGosterici = m -> System.out.println("[bildirim] " + m);
    private static Consumer<String> dinleyici = m -> {};

    private BildirimServisi() {}

    /** Arayüz, bildirimleri ekranda göstermek için kendini buraya kaydeder. */
    public static void setYerelGosterici(Consumer<String> g) { yerelGosterici = g; }

    /** Testler için: gönderilen her mesajı (mailler dahil) yakalar. */
    public static void setDinleyici(Consumer<String> d) { dinleyici = d == null ? m -> {} : d; }

    static void dinleyiciyeYaz(String mesaj) { dinleyici.accept(mesaj); }

    public static void gonder(String mesaj) {
        dinleyici.accept(mesaj);
        yerelGosterici.accept(mesaj);
    }
}
