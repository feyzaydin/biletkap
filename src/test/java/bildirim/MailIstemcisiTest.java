package bildirim;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Bu bilgisayarda açılan sahte bir mail sunucusuyla; dışarıya hiçbir şey gitmez. */
class MailIstemcisiTest {
    private static String konus(ServerSocket ss) {
        StringBuilder hepsi = new StringBuilder();
        try (Socket s = ss.accept()) {
            s.setSoTimeout(5000);
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            var out = s.getOutputStream();
            out.write("220 test\r\n".getBytes());
            boolean veri = false;
            for (String satir; (satir = in.readLine()) != null; ) {
                hepsi.append(satir).append('\n');
                String cevap = "250 tamam";
                if (veri) {
                    if (!satir.equals(".")) continue;
                    veri = false;
                } else if (satir.equals("DATA")) { veri = true; cevap = "354 yaz"; }
                else if (satir.equals("QUIT")) cevap = "221 gule gule";
                out.write((cevap + "\r\n").getBytes());
                out.flush();
                if (satir.equals("QUIT")) break;
            }
        } catch (java.io.IOException e) {
            hepsi.append("HATA ").append(e);
        }
        return hepsi.toString();
    }

    @Test void mailDogruAliciyaTurkceVeQrIleGider() throws Exception {
        try (ServerSocket ss = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            var gelen = CompletableFuture.supplyAsync(() -> konus(ss));
            new MailIstemcisi("127.0.0.1", ss.getLocalPort(), false, "biletix@ornek.com", "gizli-sifre").gonder("ayse@ornek.com",
                    "Şifre\r\nBcc: baska@ornek.com", "Kodunuz: 123456", "<p>İyi</p><img src=\"cid:bilet1\">", Map.of("bilet1", new byte[]{1, 2, 3}));
            String m = gelen.get(10, TimeUnit.SECONDS);
            assertTrue(m.contains("RCPT TO:<ayse@ornek.com>"), m);
            assertEquals(1, m.split("RCPT TO", -1).length - 1, "konuya yazılan satır sonuyla alıcı eklenemez");
            assertFalse(m.contains("\nBcc:"));
            assertTrue(m.contains("Kodunuz: 123456"));
            assertTrue(m.contains("Content-ID: <bilet1>") && m.contains("image/png"));
            assertFalse(m.contains("gizli-sifre"));
        }
    }

    @Test void adVeEtkinlikAdindakiHtmlCalismaz() { assertEquals("&lt;b&gt;&quot;&amp;", MailServisi.kacir("<b>\"&")); }
}
