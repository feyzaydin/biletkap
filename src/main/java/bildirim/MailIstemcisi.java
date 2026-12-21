package bildirim;

import jakarta.activation.DataHandler;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.util.ByteArrayDataSource;

import java.io.IOException;
import java.util.Map;
import java.util.Properties;

/** SMTP ile tek bir mail gönderir. Bağlantı TLS ile şifrelidir ve sunucunun kimliği doğrulanır. */
final class MailIstemcisi {
    private final Session oturum;
    private final String sunucu, adres, sifre;
    private final int port;

    MailIstemcisi(String adres, String sifre) { this("smtp.gmail.com", 465, true, adres, sifre); }

    /** Şifresiz bağlantı yalnızca testteki sahte sunucu içindir. */
    MailIstemcisi(String sunucu, int port, boolean tls, String adres, String sifre) {
        this.sunucu = sunucu;
        this.port = port;
        this.adres = adres;
        this.sifre = sifre;
        Properties p = new Properties();
        p.put("mail.transport.protocol", "smtp");
        p.put("mail.smtp.auth", String.valueOf(tls));
        p.put("mail.smtp.ssl.enable", String.valueOf(tls));
        p.put("mail.smtp.ssl.checkserveridentity", "true");
        for (String s : new String[]{"connectiontimeout", "timeout", "writetimeout"}) p.put("mail.smtp." + s, "10000");
        oturum = Session.getInstance(p);
    }

    /** @param gorseller ad → PNG; HTML içinde {@code <img src="cid:ad">} ile kullanılır */
    void gonder(String kime, String konu, String metin, String html, Map<String, byte[]> gorseller)
            throws MessagingException, IOException {
        MimeMessage m = new MimeMessage(oturum);
        m.setFrom(new InternetAddress(adres, "Biletix", "UTF-8"));
        m.setRecipient(Message.RecipientType.TO, new InternetAddress(kime, true));
        m.setSubject(konu.replaceAll("[\\r\\n]", " "), "UTF-8");   // satır sonu ile sahte başlık eklenemez
        m.setSentDate(new java.util.Date());

        MimeMultipart govde = new MimeMultipart("alternative");
        MimeBodyPart duz = new MimeBodyPart();
        duz.setText(metin, "UTF-8");
        govde.addBodyPart(duz);

        MimeMultipart ilgili = new MimeMultipart("related");
        MimeBodyPart h = new MimeBodyPart();
        h.setContent(html, "text/html; charset=UTF-8");
        ilgili.addBodyPart(h);
        for (var g : gorseller.entrySet()) {
            MimeBodyPart b = new MimeBodyPart();
            b.setDataHandler(new DataHandler(new ByteArrayDataSource(g.getValue(), "image/png")));
            b.setContentID("<" + g.getKey() + ">");
            b.setFileName(g.getKey() + ".png");
            b.setDisposition(Part.INLINE);
            ilgili.addBodyPart(b);
        }
        MimeBodyPart zengin = new MimeBodyPart();
        zengin.setContent(ilgili);
        govde.addBodyPart(zengin);
        m.setContent(govde);
        m.saveChanges();

        try (Transport t = oturum.getTransport("smtp")) {
            t.connect(sunucu, port, adres, sifre);
            t.sendMessage(m, m.getAllRecipients());
        }
    }
}
