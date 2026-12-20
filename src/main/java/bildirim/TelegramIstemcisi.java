package bildirim;

import kayit.KayitServisi;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Telegram Bot API ile mesaj gönderir (ek kütüphane yok, Java'nın kendi HttpClient'ı).
 * <p>
 * Ayar dosyası: ~/.biletix/telegram.properties
 * <pre>
 * token=123456789:AAH...
 * chat_id=          (boş bırakılabilir: bota /start yazınca uygulama kendisi bulur ve kaydeder)
 * </pre>
 * Güvenlik:
 * <ul>
 *   <li>Token bir şifredir: KODA ve REPOYA YAZILMAZ (repo herkese açık). Sadece bu dosyada durur,
 *       dosya izinleri 600 yapılır (yalnızca sahibi okur), token hiçbir yere loglanmaz.</li>
 *   <li>Token biçimi doğrulanır; böylece dosyaya yazılan bozuk bir değer URL'yi değiştiremez.</li>
 *   <li>Gönderim arka planda ve zaman aşımıyla yapılır: internet yoksa uygulama donmaz.</li>
 * </ul>
 * Demo sadeleştirmesi: tüm bildirimler tek bir sohbete (demo telefonuna) gider. Gerçek sistemde her müşteri
 * kendi Telegram hesabını bağlardı.
 */
public final class TelegramIstemcisi {
    private static final Pattern TOKEN = Pattern.compile("\\d{5,15}:[A-Za-z0-9_-]{30,60}");
    private static final Pattern CHAT_ID = Pattern.compile("-?\\d{1,20}");
    private static final Pattern SON_SOHBET = Pattern.compile("\"chat\":\\{\"id\":(-?\\d+)");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    private static String token;
    private static String chatId;
    private static long okunanDegisim = -1;   // dosya değişirse yeniden okunur (uygulamayı kapatmaya gerek kalmaz)
    private static String durum = "Telegram kapalı: ~/.biletix/telegram.properties bulunamadı.";

    private TelegramIstemcisi() {}

    private static Path dosya() { return KayitServisi.klasor().resolve("telegram.properties"); }

    /** Token geçerli biçimdeyse true (chat_id henüz bulunmamış olabilir; ilk gönderimde bulunur). */
    public static synchronized boolean ayarliMi() {
        long degisim = -2;
        try { if (Files.exists(dosya())) degisim = Files.getLastModifiedTime(dosya()).toMillis(); } catch (IOException ignored) { }
        if (degisim != okunanDegisim) { okunanDegisim = degisim; token = null; chatId = null; oku(); }
        return token != null;
    }

    /** Konsolda gösterilecek tanı mesajı (token'ı içermez). */
    public static synchronized String durum() {
        ayarliMi();
        return durum;
    }

    private static void oku() {
        Path d = dosya();
        if (!Files.exists(d)) { durum = "Telegram kapalı: " + d + " bulunamadı."; return; }
        try (InputStream in = Files.newInputStream(d)) {
            Properties p = new Properties();
            p.load(in);
            String t = p.getProperty("token", "").strip();
            String c = p.getProperty("chat_id", "").strip();
            if (TOKEN.matcher(t).matches()) token = t;
            if (CHAT_ID.matcher(c).matches()) chatId = c;
            durum = token == null
                    ? (t.isEmpty() ? "Telegram kapalı: dosyada 'token=' satırı yok ya da boş."
                                   : "Telegram kapalı: token biçimi geçersiz (" + t.length() + " karakter; tırnak, boşluk ya da eksik parça olmamalı).")
                    : (chatId == null ? "Telegram açık; sohbet ilk bildirimde bulunacak (bota /start yazdığınızdan emin olun)."
                                      : "Telegram açık; sohbet kayıtlı.");
            try {
                Files.setPosixFilePermissions(d, PosixFilePermissions.fromString("rw-------"));
            } catch (UnsupportedOperationException ignored) { /* Windows */ }
        } catch (IOException e) {
            System.err.println("[biletix] telegram.properties okunamadı.");
        }
    }

    /** Mesajı arka planda gönderir; başarısız olursa {@code basarisizsa} çalıştırılır. */
    static void gonder(String metin, Runnable basarisizsa) {
        Thread t = new Thread(() -> {
            try {
                if (chatId() == null) {
                    System.err.println("[biletix] Telegram: bota /start yazan sohbet bulunamadı. Telefondan bota /start yazıp tekrar deneyin.");
                    throw new IOException("chat_id yok");
                }
                String govde = "chat_id=" + enc(chatId()) + "&text=" + enc(metin);
                HttpRequest istek = HttpRequest.newBuilder(URI.create("https://api.telegram.org/bot" + token + "/sendMessage"))
                        .timeout(Duration.ofSeconds(8))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(govde)).build();
                HttpResponse<String> c = HTTP.send(istek, HttpResponse.BodyHandlers.ofString());
                if (c.statusCode() != 200) {
                    // 401: token yanlış · 400 "chat not found": sohbet yanlış · 403: bot engellenmiş
                    System.err.println("[biletix] Telegram yanıtı " + c.statusCode() + ": " + kisalt(c.body()));
                    throw new IOException("Telegram yanıtı: " + c.statusCode());
                }
            } catch (IOException | InterruptedException e) {
                // Token'ı içerebilecek ayrıntı (URL) loglanmaz; sadece kısa sebep.
                System.err.println("[biletix] Telegram bildirimi gönderilemedi, ekranda gösteriliyor: "
                        + e.getClass().getSimpleName() + (e.getMessage() == null ? "" : " - " + kisalt(e.getMessage())));
                basarisizsa.run();
            }
        }, "telegram-bildirim");
        t.setDaemon(true);
        t.start();
    }

    /** Görseli (PNG) açıklamasıyla arka planda gönderir (multipart/form-data). */
    static void gonderFoto(byte[] png, String aciklama) {
        Thread t = new Thread(() -> {
            try {
                if (chatId() == null) throw new IOException("chat_id yok");
                String sinir = "----biletix" + System.nanoTime();
                java.io.ByteArrayOutputStream govde = new java.io.ByteArrayOutputStream();
                String bas = "--" + sinir + "\r\nContent-Disposition: form-data; name=\"chat_id\"\r\n\r\n" + chatId() + "\r\n"
                        + "--" + sinir + "\r\nContent-Disposition: form-data; name=\"caption\"\r\n\r\n" + aciklama + "\r\n"
                        + "--" + sinir + "\r\nContent-Disposition: form-data; name=\"photo\"; filename=\"bilet.png\"\r\n"
                        + "Content-Type: image/png\r\n\r\n";
                govde.write(bas.getBytes(StandardCharsets.UTF_8));
                govde.write(png);
                govde.write(("\r\n--" + sinir + "--\r\n").getBytes(StandardCharsets.UTF_8));
                HttpRequest istek = HttpRequest.newBuilder(URI.create("https://api.telegram.org/bot" + token + "/sendPhoto"))
                        .timeout(Duration.ofSeconds(15))
                        .header("Content-Type", "multipart/form-data; boundary=" + sinir)
                        .POST(HttpRequest.BodyPublishers.ofByteArray(govde.toByteArray())).build();
                HttpResponse<String> c = HTTP.send(istek, HttpResponse.BodyHandlers.ofString());
                if (c.statusCode() != 200) throw new IOException("Telegram yanıtı: " + c.statusCode());
            } catch (IOException | InterruptedException e) {
                System.err.println("[biletix] Bilet görseli Telegram'a gönderilemedi: " + e.getClass().getSimpleName());
            }
        }, "telegram-foto");
        t.setDaemon(true);
        t.start();
    }

    /** chat_id yoksa bota en son yazan sohbeti bulur ve dosyaya kaydeder. */
    private static synchronized String chatId() throws IOException, InterruptedException {
        if (chatId != null) return chatId;
        HttpRequest istek = HttpRequest.newBuilder(URI.create("https://api.telegram.org/bot" + token + "/getUpdates"))
                .timeout(Duration.ofSeconds(8)).GET().build();
        HttpResponse<String> cevap = HTTP.send(istek, HttpResponse.BodyHandlers.ofString());
        if (cevap.statusCode() != 200) {
            System.err.println("[biletix] Telegram getUpdates yanıtı " + cevap.statusCode() + ": " + kisalt(cevap.body()));
            return null;
        }
        String yanit = cevap.body();
        Matcher m = SON_SOHBET.matcher(yanit);
        String bulunan = null;
        while (m.find()) bulunan = m.group(1);
        if (bulunan == null) return null;
        chatId = bulunan;
        Properties p = new Properties();
        p.setProperty("token", token);
        p.setProperty("chat_id", chatId);
        okunanDegisim = -3;   // kendi yazdığımız dosyayı bir sonraki kontrolde yeniden okuruz
        try (OutputStream out = Files.newOutputStream(dosya())) {
            p.store(out, "Biletix Telegram ayarı - token bir şifredir, kimseyle paylaşmayın");
        }
        System.out.println("[biletix] Telegram sohbeti bulundu ve kaydedildi.");
        return chatId;
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    /** Hata mesajını kısaltır ve token'ı (varsa) gizler. */
    private static String kisalt(String s) {
        if (s == null) return "";
        String t = token == null ? s : s.replace(token, "***");
        return t.length() > 200 ? t.substring(0, 200) + "…" : t;
    }
}
