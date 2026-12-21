package kayit;

import com.biletix.biletix.VeriDeposu;
import org.junit.jupiter.api.Test;

import java.nio.file.*;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Veritabanı gerektirmeyen parçalar: ayar dosyası ve şifreleme. */
class TablolarTest {
    @Test void sifreliDegerBaskaSatiraTasinamaz() throws Exception {
        AlanSifreleme s = new AlanSifreleme(new byte[32]);
        String a = s.sifrele("10000000146", "kullanici|tc|1");
        assertEquals("10000000146", s.coz(a, "kullanici|tc|1"));
        assertNotEquals(a, s.sifrele("10000000146", "kullanici|tc|1"));       // aynı değer iki kez aynı görünmez
        assertEquals(s.ozet("x", "tc"), s.ozet("x", "tc"));
        assertThrows(java.security.GeneralSecurityException.class, () -> s.coz(a, "kullanici|tc|2"));
        byte[] baska = new byte[32];
        baska[0] = 1;
        assertThrows(java.security.GeneralSecurityException.class, () -> new AlanSifreleme(baska).coz(a, "kullanici|tc|1"));
    }

    @Test void ayarDosyasiOkunurHataSifreyiGostermez() throws Exception {
        Path f = Files.createTempFile("ayar", ".properties");
        Files.write(f, List.of("adres=postgresql://ali:****@ep-x.neon.tech/neondb?sslmode=require", "sifre=Gizli1"));
        VeritabaniAyari a = VeritabaniAyari.oku(f);
        assertEquals("jdbc:postgresql://ep-x.neon.tech/neondb", a.jdbc());
        assertEquals("Gizli1", a.sifre());
        assertFalse(a.toString().contains("Gizli1"));
        assertArrayEquals(a.anahtarUret(f).anahtar(), VeritabaniAyari.oku(f).anahtar());
        Files.write(f, List.of("adres=http://ali:Gizli1@x y"));
        assertFalse(assertThrows(java.io.IOException.class, () -> VeritabaniAyari.oku(f)).getMessage().contains("Gizli1"));
        Files.delete(f);
    }

    @Test void afisAdiDosyaYoluKacirmaz() {
        VeriDeposu.baslat();
        assertNull(Tablolar.afisAdresi("../../.ssh/id_rsa"));
        assertNotNull(Tablolar.afisAdresi("hazir:hamlet.png"));
        assertEquals("hazir:hamlet.png", Tablolar.afisAdi(Tablolar.afisAdresi("hazir:hamlet.png")));
    }
}
