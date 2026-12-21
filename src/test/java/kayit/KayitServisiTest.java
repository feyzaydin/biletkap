package kayit;

import org.junit.jupiter.api.*;

import java.nio.file.*;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class KayitServisiTest {
    private String oncekiKlasor;
    private Path klasor;

    @BeforeEach void hazirla() throws Exception {
        oncekiKlasor = System.getProperty("biletix.veri");
        klasor = Files.createTempDirectory("biletix-kayit-test");
        System.setProperty("biletix.veri", klasor.toString());
    }
    @AfterEach void geriAl() {
        if (oncekiKlasor == null) System.clearProperty("biletix.veri"); else System.setProperty("biletix.veri", oncekiKlasor);
    }

    /** İmzası doğru ama bu sürümün okuyamadığı dosya: eskiden bir sonraki kayıt üzerine yazıp veriyi yok ediyordu. */
    @Test void okunamayanDosyaSilinmezYedeklenir() throws Exception {
        byte[] veri = "eski surumun verisi".getBytes();
        byte[] imza = KayitServisi.hmac(veri);
        byte[] dosya = new byte[5 + imza.length + veri.length];
        System.arraycopy("BLTX1".getBytes(), 0, dosya, 0, 5);
        System.arraycopy(imza, 0, dosya, 5, imza.length);
        System.arraycopy(veri, 0, dosya, 5 + imza.length, veri.length);
        Files.write(KayitServisi.veriDosyasi(), dosya);

        assertEquals(KayitServisi.Sonuc.OKUNAMADI, KayitServisi.yukle());
        KayitServisi.kaydet();
        try (var akis = Files.list(klasor)) {
            List<Path> yedek = akis.filter(p -> p.getFileName().toString().startsWith("veri.bin.okunamadi-")).toList();
            assertEquals(1, yedek.size());
            assertArrayEquals(dosya, Files.readAllBytes(yedek.get(0)));
        }
    }

    @Test void kaydedilenVeriGeriYuklenir() throws Exception {
        KayitServisi.kaydet();
        assertEquals(KayitServisi.Sonuc.YUKLENDI, KayitServisi.yukle());
    }
}
