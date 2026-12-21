package bildirim;

import kayit.KayitServisi;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Uygulamanın gönderdiği mailler: doğrulama kodları, bilet ve iade onayları, güvenlik alarmları.
 * <p>
 * Hesap ayar dosyasındadır (mail_adres, mail_sifre); koda ve GitHub'a yazılmaz. Ayar yoksa mesaj ekranda görünür.
 * Gönderim arka planda sırayla yapılır, uygulama donmaz. Mail gönderilemezse doğrulama kodu ekranda GÖSTERİLMEZ:
 * yoksa interneti kesen biri maile sahip olmadan kodu öğrenirdi.
 */
public final class MailServisi {
    /** Mailde gösterilecek QR gibi görsel. Tembel üretilir. */
    public record Gorsel(String aciklama, Supplier<byte[]> png) {}

    private static final ExecutorService SIRA = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "biletix-mail");
        t.setDaemon(true);
        return t;
    });

    private static final int SAATTE_ALARM = 15;
    private static final java.util.ArrayDeque<Long> ALARMLAR = new java.util.ArrayDeque<>();

    private MailServisi() {}

    /** Bu bilgisayarda mail ayarı var mı? */
    public static boolean aktif() { return istemci() != null; }

    private static MailIstemcisi istemci() {
        String adres = KayitServisi.ayar("mail_adres"), sifre = KayitServisi.ayar("mail_sifre").replaceAll("\\s", "");
        return adres.isEmpty() || sifre.isEmpty() ? null : new MailIstemcisi(adres, sifre);
    }

    /** Doğrulama kodu gönderir. @param basarisiz mail gönderilemezse gösterilebilir mesajla çağrılır (arka plandan) */
    public static void kod(String kime, String konu, String amac, String kod, Consumer<String> basarisiz) {
        String metin = amac + " doğrulama kodunuz: " + kod + "\n\nKod 10 dakika geçerlidir, kimseyle paylaşmayın. "
                + "Bu işlemi siz başlatmadıysanız bu maili dikkate almayın.";
        String html = "<p>" + kacir(amac) + " doğrulama kodunuz:</p><p style=\"font-size:32px;letter-spacing:8px;font-weight:bold;"
                + "color:#1B2A5E\">" + kacir(kod) + "</p><p style=\"color:#5A6478\">Kod 10 dakika geçerlidir, kimseyle paylaşmayın. "
                + "Bu işlemi siz başlatmadıysanız bu maili dikkate almayın.</p>";
        gonder(kime, konu, metin, html, List.of(), basarisiz);
    }

    /** Bilgi maili (satın alma, iade...). Gönderilemezse işlem etkilenmez. */
    public static void bilgi(String kime, String konu, String metin, List<Gorsel> gorseller) {
        StringBuilder html = new StringBuilder("<p>" + kacir(metin).replace("\n", "<br>") + "</p>");
        for (int i = 0; i < gorseller.size(); i++)
            html.append("<p><b>").append(kacir(gorseller.get(i).aciklama())).append("</b><br><img src=\"cid:bilet")
                    .append(i + 1).append("\" width=\"260\" alt=\"QR\"></p>");
        gonder(kime, konu, metin, html.toString(), gorseller, m -> {});
    }

    /** Güvenlik alarmı: projenin kendi mail kutusuna gider (yöneticiler oradan izler). */
    public static synchronized void alarm(String metin) {
        long simdi = System.currentTimeMillis();
        ALARMLAR.removeIf(z -> simdi - z > 3_600_000);
        if (ALARMLAR.size() >= SAATTE_ALARM) return;   // alarm yağmuru günlük mail hakkını bitirmesin; olaylar kayıtta durur
        ALARMLAR.add(simdi);
        String kutu = KayitServisi.ayar("mail_adres");
        gonder(kutu, "Biletix güvenlik alarmı", metin, "<p>" + kacir(metin) + "</p>", List.of(), m -> {});
    }

    private static void gonder(String kime, String konu, String metin, String html, List<Gorsel> gorseller, Consumer<String> basarisiz) {
        if (kime == null || kime.endsWith(".local") || SIRA.isShutdown()) return;   // silinmiş ya da örnek müşteri: gerçek adres yok
        MailIstemcisi istemci = istemci();
        if (istemci == null) {
            BildirimServisi.gonder("✉️ " + konu + "\n" + metin);
            return;
        }
        BildirimServisi.dinleyiciyeYaz(metin);
        SIRA.execute(() -> {
            try {
                Map<String, byte[]> png = new LinkedHashMap<>();
                for (Gorsel g : gorseller) png.put("bilet" + (png.size() + 1), g.png().get());
                istemci.gonder(kime, konu, metin, "<div style=\"font-family:sans-serif;font-size:15px;color:#222\">"
                        + "<h2 style=\"color:#E11D2E\">biletix</h2>" + html + "</div>", png);
            } catch (Exception e) {
                // Alıcı adresi ve sunucu ayrıntısı loglanmaz.
                System.err.println("[biletix] Mail gönderilemedi: " + e.getClass().getSimpleName());
                basarisiz.accept("Mail gönderilemedi. İnternet bağlantınızı ve adresi kontrol edip tekrar deneyin.");
            }
        });
    }

    /** Uygulama kapanırken: sıradaki mailler (ör. az önce alınan bilet) gitsin diye kısa süre beklenir. */
    public static void bitir() {
        SIRA.shutdown();
        try {
            SIRA.awaitTermination(12, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Ad ya da etkinlik adı içindeki HTML çalışmasın. */
    static String kacir(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
