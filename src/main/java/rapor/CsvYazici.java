package rapor;

import guvenlik.GuvenlikLogu;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Raporları Excel / LibreOffice'te açılabilen CSV dosyası olarak yazar.
 * <p>
 * Güvenlik — CSV injection (formula injection): bir hücre "=", "+", "-", "@" ile başlarsa Excel onu
 * FORMÜL olarak çalıştırır. Örneğin bir etkinlik adı {@code =HYPERLINK("http://saldirgan...")} olsaydı,
 * yönetici dosyayı açtığında zararlı bağlantı/komut çalışabilirdi. Bu karakterlerle başlayan her hücrenin
 * başına ' eklenir; Excel onu düz metin olarak gösterir (OWASP önerisi).
 * <p>
 * Ayraç olarak ";" kullanılır (Türkçe Excel'de ondalık ayraç virgüldür) ve dosya UTF-8 BOM ile başlar
 * (Türkçe karakterler bozuk görünmesin diye). Her dışa aktarma güvenlik loguna yazılır (veri sızıntısı izi).
 */
public final class CsvYazici {
    private static final String BOM = "\uFEFF";

    private CsvYazici() {}

    public static void yaz(Path dosya, List<String> basliklar, List<List<String>> satirlar, String yapan)
            throws IOException {
        StringBuilder sb = new StringBuilder(BOM);
        sb.append(satir(basliklar));
        for (List<String> s : satirlar) sb.append(satir(s));
        Files.writeString(dosya, sb.toString(), StandardCharsets.UTF_8);
        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.VERI_DISA_AKTARILDI, yapan,
                dosya.getFileName() + " · " + satirlar.size() + " satır");
    }

    private static String satir(List<String> hucreler) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < hucreler.size(); i++) {
            if (i > 0) sb.append(';');
            sb.append(guvenliHucre(hucreler.get(i)));
        }
        return sb.append("\r\n").toString();
    }

    /** Formül karakterlerini etkisizleştirir ve CSV kurallarına göre tırnaklar. */
    static String guvenliHucre(String deger) {
        String d = deger == null ? "" : deger;
        if (!d.isEmpty() && "=+-@\t\r".indexOf(d.charAt(0)) >= 0) d = "'" + d;
        return "\"" + d.replace("\"", "\"\"") + "\"";
    }
}
