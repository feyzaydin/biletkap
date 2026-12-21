package com.biletix.biletix;

import javafx.scene.image.Image;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Etkinlik afişleri.
 * Yönetici bir PNG/JPG seçtiğinde dosya kayıt anında ~/.biletix/afisler klasörüne kopyalanır.
 * Böylece özgün dosya taşınsa ya da silinse bile afiş görünmeye devam eder.
 * Etkinlik, kopyanın adresini (file:/... URI) tutar. Kullanıcı arayüzü afişi {@link #gorsel} ile yükler.
 */
public final class AfisDeposu {

    public static final List<String> UZANTILAR = List.of("png", "jpg", "jpeg");
    public static final long EN_BUYUK_BOYUT = 5L * 1024 * 1024;   // 5 MB
    // Dosya imzaları (ilk baytlar): uzantı değiştirilse de dosyanın gerçek türünü gösterir
    private static final byte[] PNG_IMZASI = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final byte[] JPG_IMZASI = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final Path KLASOR = Path.of(System.getProperty("user.home"), ".biletix", "afisler");

    /** Afiş kopyalarının klasörü (kayit.Veritabani diğer bilgisayarlardan gelen afişleri buraya indirir). */
    public static Path klasor() { return KLASOR; }

    private AfisDeposu() {}

    /** Dosya kullanılabilir bir afişse null, değilse kullanıcıya gösterilecek hata mesajını döndürür. */
    public static String dogrula(Path dosya) {
        if (dosya == null || !Files.isRegularFile(dosya)) return "Afiş dosyası bulunamadı.";
        if (!UZANTILAR.contains(uzanti(dosya))) return "Afiş yalnızca PNG veya JPG olabilir.";
        try {
            if (Files.size(dosya) > EN_BUYUK_BOYUT) return "Afiş en fazla 5 MB olabilir.";
            // Uzantı değiştirilmiş başka türden dosyalar (GIF, BMP, PDF...) burada yakalanır
            if (gercekTur(dosya) == null) return "Bu dosya gerçek bir PNG/JPG değil (yalnızca uzantısı değiştirilmiş olabilir).";
        } catch (IOException e) {
            return "Afiş dosyası okunamadı.";
        }
        // İmza doğru olsa da dosyanın geri kalanı bozuk olabilir: gerçekten açılabildiğini denetle
        Image deneme = new Image(dosya.toUri().toString(), 64, 64, true, false, false);
        return deneme.isError() ? "Dosya açılamadı; geçerli bir PNG/JPG görseli seçin." : null;
    }

    /** Afişi uygulama klasörüne kopyalar ve etkinliğe kaydedilecek URI'yi döndürür. */
    public static String kaydet(Path dosya) throws IOException {
        Files.createDirectories(KLASOR);
        String tur = gercekTur(dosya);
        if (tur == null) throw new IOException("Dosya PNG/JPG değil.");
        // Kopyanın uzantısı dosyanın gerçek türüne göre verilir (adı .png olan bir JPG, .jpg olarak saklanır)
        String ad = UUID.randomUUID() + "." + tur;
        Path hedef = KLASOR.resolve(ad);
        Files.copy(dosya, hedef, StandardCopyOption.REPLACE_EXISTING);
        return hedef.toUri().toString();
    }

    /**
     * Afişi istenen boyuta sığacak şekilde yükler (en-boy oranı korunur).
     * Afiş yoksa ya da açılamıyorsa null döner; arayüz bu durumda yer tutucu göstermelidir.
     */
    public static Image gorsel(String uri, double genislik, double yukseklik) {
        if (uri == null || uri.isBlank()) return null;
        Image img = new Image(uri, genislik, yukseklik, true, true, false);
        return img.isError() ? null : img;
    }

    /** Dosyanın ilk baytlarına bakar: "png", "jpg" ya da tanınmıyorsa null. */
    static String gercekTur(Path dosya) throws IOException {
        byte[] bas;
        try (InputStream in = Files.newInputStream(dosya)) {
            bas = in.readNBytes(PNG_IMZASI.length);
        }
        if (ileBaslar(bas, PNG_IMZASI)) return "png";
        if (ileBaslar(bas, JPG_IMZASI)) return "jpg";
        return null;
    }

    private static boolean ileBaslar(byte[] veri, byte[] imza) {
        return veri.length >= imza.length && Arrays.equals(veri, 0, imza.length, imza, 0, imza.length);
    }

    private static String uzanti(Path dosya) {
        String ad = dosya.getFileName().toString();
        int nokta = ad.lastIndexOf('.');
        return nokta < 0 ? "" : ad.substring(nokta + 1).toLowerCase(Locale.ROOT);
    }
}
