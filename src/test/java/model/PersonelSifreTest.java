package model;

import org.junit.jupiter.api.*;

import java.nio.file.Files;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PersonelSifreTest {
    private final KullaniciDeposu d = KullaniciDeposu.getInstance();
    private List<Kullanici> onceki;

    @BeforeEach void bosDepo() throws Exception {
        if (System.getProperty("biletix.veri") == null)
            System.setProperty("biletix.veri", Files.createTempDirectory("biletix-test").toString());
        onceki = d.getKullanicilar();
        d.geriYukle(List.of());
        guvenlik.GirisKorumasi.basariliGiris("admin");
    }
    @AfterEach void geriAl() { d.geriYukle(onceki); }

    private void ayarla(String mevcut, String y, String g) {
        d.personelSifreleriniAyarla(mevcut.toCharArray(), y.toCharArray(), y.toCharArray(), g.toCharArray(), g.toCharArray());
    }
    private boolean girer(String ad, String sifre, Rol rol) {
        return d.girisYap(ad, sifre.toCharArray()).filter(k -> k.getRol() == rol).isPresent();
    }

    @Test void ilkKurulumVeDegistirme() {
        assertTrue(d.personelKurulumuGerekli());
        ayarla("", "Sahne2026x!", "Kapida2026x!");
        assertFalse(d.personelKurulumuGerekli());
        assertTrue(girer("admin", "Sahne2026x!", Rol.ADMIN));
        assertTrue(girer("gorevli", "Kapida2026x!", Rol.ORGANIZATOR));

        assertThrows(IllegalArgumentException.class, () -> ayarla("yanlis", "Yeni2026xx!", "Baska2026xx!"));
        assertTrue(girer("admin", "Sahne2026x!", Rol.ADMIN), "yanlış mevcut şifreyle değişmez");
        ayarla("Sahne2026x!", "Yeni2026xx!", "Baska2026xx!");
        assertTrue(girer("admin", "Yeni2026xx!", Rol.ADMIN));
        assertFalse(girer("admin", "Sahne2026x!", Rol.ADMIN));
        assertTrue(girer("gorevli", "Baska2026xx!", Rol.ORGANIZATOR));
        assertEquals(2, d.getKullanicilar().size(), "hesaplar çoğalmaz");
    }

    @Test void zayifYaDaAyniSifreReddedilir() {
        assertThrows(IllegalArgumentException.class, () -> ayarla("", "Admin123!", "Kapida2026x!"));
        assertThrows(IllegalArgumentException.class, () -> ayarla("", "Ayni2026xx!", "Ayni2026xx!"));
        assertTrue(d.getKullanicilar().isEmpty(), "yarım kurulum kalmaz");
    }

    @Test void musteriPersonelAdiAlamaz() {
        for (String ad : new String[]{"admin", "Gorevli"})
            assertThrows(IllegalArgumentException.class, () -> d.musteriKaydet(ad, "Sifre2026x!".toCharArray(),
                    "Sifre2026x!".toCharArray(), "Test", "Kisi", "10000000146", "5551112244", "t2@ornek.com"));
    }
}
