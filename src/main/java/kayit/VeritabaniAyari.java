package kayit;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;

/**
 * Ortak veritabanının gizli ayarları: ~/.biletix/veritabani.properties (adres, sifre, anahtar; mail için mail_adres, mail_sifre).
 * Bu dosya koda, GitHub'a ya da kurulum paketine konmaz; hata mesajlarına da içeriği yazılmaz.
 */
record VeritabaniAyari(String jdbc, String kullanici, String sifre, byte[] anahtar) {

    static Path dosya() { return KayitServisi.klasor().resolve("veritabani.properties"); }

    /** Dosya var ve adres doluysa uygulama ortak veritabanı kipinde açılır. */
    static boolean var() {
        try {
            return Files.exists(dosya()) && !deger(Files.readAllLines(dosya()), "adres").isEmpty();
        } catch (IOException e) {
            return false;
        }
    }

    /** Dosyadaki tek bir değer; dosya ya da satır yoksa boş metin. */
    static String deger(String ad) {
        try {
            return Files.exists(dosya()) ? deger(Files.readAllLines(dosya()), ad) : "";
        } catch (IOException e) {
            return "";
        }
    }

    static VeritabaniAyari oku(Path dosya) throws IOException {
        List<String> satirlar = Files.readAllLines(dosya);
        String adres = deger(satirlar, "adres"), sifre = deger(satirlar, "sifre"), anahtar = deger(satirlar, "anahtar");
        URI u;
        String[] kim;
        try {
            u = URI.create(adres);
            kim = u.getRawUserInfo().split(":", 2);
        } catch (RuntimeException e) {
            throw new IOException("Ayar dosyasındaki adres geçersiz. postgresql:// ile başlamalıdır.");   // sebep eklenmez: adresi içerir
        }
        if (!adres.startsWith("postgres") || u.getHost() == null)
            throw new IOException("Ayar dosyasındaki adres geçersiz. postgresql:// ile başlamalıdır.");
        if (sifre.isEmpty()) {
            if (kim.length < 2) throw new IOException("Ayar dosyasında şifre yok.");
            sifre = URLDecoder.decode(kim[1], StandardCharsets.UTF_8);
        }
        byte[] a = null;
        if (!anahtar.isEmpty()) {
            try {
                a = Base64.getDecoder().decode(anahtar);
            } catch (IllegalArgumentException e) {
                a = new byte[0];
            }
            if (a.length != 32) throw new IOException("Ayar dosyasındaki anahtar eksik ya da bozuk.");
        }
        return new VeritabaniAyari("jdbc:postgresql://" + u.getHost() + (u.getPort() > 0 ? ":" + u.getPort() : "") + u.getPath(),
                URLDecoder.decode(kim[0], StandardCharsets.UTF_8), sifre, a);
    }

    /** Boş veritabanı ilk kez kurulurken şifreleme anahtarını üretir ve ayar dosyasına ekler. */
    VeritabaniAyari anahtarUret(Path dosya) throws IOException {
        byte[] a = new byte[32];
        new SecureRandom().nextBytes(a);
        Files.writeString(dosya, "\n# Kisisel verilerin sifreleme anahtari. KAYBOLURSA VERILER OKUNAMAZ; degistirmeyin.\nanahtar="
                + Base64.getEncoder().encodeToString(a) + "\n", StandardOpenOption.APPEND);
        return new VeritabaniAyari(jdbc, kullanici, sifre, a);
    }

    private static String deger(List<String> satirlar, String ad) {
        String d = "";
        for (String s : satirlar) if (s.strip().startsWith(ad + "=")) d = s.strip().substring(ad.length() + 1).strip();
        return d;
    }

    /** Şifre ve anahtar yanlışlıkla bir yere yazılmasın. */
    @Override public String toString() { return "VeritabaniAyari[gizli]"; }
}
