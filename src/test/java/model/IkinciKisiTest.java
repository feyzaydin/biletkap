package model;

import guvenlik.SifreHasher;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class IkinciKisiTest {

    // ---------- TC Kimlik No ----------
    @Test void gecerliTc() { assertEquals("10000000146", Dogrulayici.tcKimlikNo(" 10000000146 ")); }
    @Test void tc10Hane() { assertThrows(IllegalArgumentException.class, () -> Dogrulayici.tcKimlikNo("1000000014")); }
    @Test void tc12Hane() { assertThrows(IllegalArgumentException.class, () -> Dogrulayici.tcKimlikNo("100000001460")); }
    @Test void tcSifirlaBaslar() { assertThrows(IllegalArgumentException.class, () -> Dogrulayici.tcKimlikNo("01234567890")); }
    @Test void tcHarf() { assertThrows(IllegalArgumentException.class, () -> Dogrulayici.tcKimlikNo("1000000014a")); }
    @Test void tcAlgoritmaTutmuyor() { assertThrows(IllegalArgumentException.class, () -> Dogrulayici.tcKimlikNo("10000000147")); }
    @Test void tcBos() { assertThrows(IllegalArgumentException.class, () -> Dogrulayici.tcKimlikNo("  ")); }

    // ---------- Telefon ----------
    @Test void gecerliTelefon() { assertEquals("5321234567", Dogrulayici.telefon("5321234567")); }
    @Test void telefon9Hane() { assertThrows(IllegalArgumentException.class, () -> Dogrulayici.telefon("532123456")); }
    @Test void telefon11HaneBasta0() { assertThrows(IllegalArgumentException.class, () -> Dogrulayici.telefon("05321234567")); }
    @Test void telefon5IleBaslamaz() { assertThrows(IllegalArgumentException.class, () -> Dogrulayici.telefon("2121234567")); }
    @Test void telefonBosluk() { assertThrows(IllegalArgumentException.class, () -> Dogrulayici.telefon("532 123 4567")); }

    // ---------- E-posta / kullanıcı adı / isim ----------
    @Test void eposta() {
        assertEquals("ali.veli@ornek.com", Dogrulayici.eposta("Ali.Veli@Ornek.com"));
        for (String k : new String[]{"ali", "ali@", "@ornek.com", "ali@ornek", "ali veli@ornek.com", "a..b@ornek.com", "ali@ornek.com<script>"})
            assertThrows(IllegalArgumentException.class, () -> Dogrulayici.eposta(k), k);
    }
    @Test void kullaniciAdi() {
        assertEquals("ali_42", Dogrulayici.kullaniciAdi("ali_42"));
        for (String k : new String[]{"al", "1ali", "ali-veli", "ali veli", "a".repeat(21), "ali';--"})
            assertThrows(IllegalArgumentException.class, () -> Dogrulayici.kullaniciAdi(k), k);
    }
    @Test void isim() {
        assertEquals("Şükrü Can", Dogrulayici.isim("  Şükrü   Can ", "Ad"));
        assertThrows(IllegalArgumentException.class, () -> Dogrulayici.isim("A1", "Ad"));
        assertThrows(IllegalArgumentException.class, () -> Dogrulayici.isim("<b>", "Ad"));
    }

    // ---------- Şifre ----------
    @Test void sifreHashDuzMetinDegil() {
        String h = SifreHasher.hashle("Gizli123!".toCharArray());
        assertFalse(h.contains("Gizli123!"));
        assertTrue(SifreHasher.dogrula("Gizli123!".toCharArray(), h));
        assertFalse(SifreHasher.dogrula("gizli123!".toCharArray(), h));
        assertNotEquals(h, SifreHasher.hashle("Gizli123!".toCharArray()), "tuz her seferinde farklı olmalı");
    }

    // ---------- Kayıt / giriş ----------
    @Test void kayitVeGiris() {
        KullaniciDeposu d = KullaniciDeposu.getInstance();
        char[] s = "Sifre123!".toCharArray();
        Musteri m = d.musteriKaydet("testkisi", s, "Sifre123!".toCharArray(), "Test", "Kişi",
                "10000000146", "5551112233", "test@ornek.com");
        assertArrayEquals(new char[9], s, "şifre dizisi bellekte sıfırlanmalı");
        assertEquals(Rol.MUSTERI, m.getRol());
        assertEquals("100******46", m.getTcMaskeli());
        assertFalse(m.toString().contains("10000000146"));
        assertTrue(d.girisYap("testkisi", "Sifre123!".toCharArray()).isPresent());
        assertTrue(d.girisYap("TestKisi", "Sifre123!".toCharArray()).isEmpty(), "kullanıcı adında büyük/küçük harf ayrımı");
        assertTrue(d.girisYap("testkisi", "sifre123!".toCharArray()).isEmpty(), "şifrede büyük/küçük harf ayrımı");
        assertTrue(d.girisYap("testkisi", "yanlis".toCharArray()).isEmpty());
        assertTrue(d.girisYap("olmayan", "Sifre123!".toCharArray()).isEmpty());
        // aynı TC / telefon / e-posta / kullanıcı adı ile ikinci kayıt reddedilir
        assertThrows(IllegalArgumentException.class, () -> d.musteriKaydet("baskasi", "x".toCharArray(), "x".toCharArray(),
                "Baska", "Kisi", "10000000146", "5559998877", "b@ornek.com"));
        assertThrows(IllegalArgumentException.class, () -> d.musteriKaydet("TESTKISI", "x".toCharArray(), "x".toCharArray(),
                "Baska", "Kisi", "12345678950", "5559998877", "b@ornek.com"));
        assertThrows(IllegalArgumentException.class, () -> d.musteriKaydet("yeni1", "a".toCharArray(), "b".toCharArray(),
                "Baska", "Kisi", "12345678950", "5559998877", "b@ornek.com"), "şifreler eşleşmiyor");
    }

    // ---------- Bilet ve sepet ----------
    private Konser etkinlik() {
        Salon s = new Salon("Test", 3, 4, 1, 0);      // A sırası VIP
        Konser k = new Konser("Test Konseri", LocalDateTime.now().plusDays(3), s, "", null, 0);
        k.setPrice(new BigDecimal("100"));
        return k;
    }

    @Test void biletFiyatlari() {
        Konser e = etkinlik();
        Salon s = e.getPlace();
        assertEquals(new BigDecimal("150.00"), new VIPBilet(e, s.getKoltuk("A1")).fiyatHesapla());
        assertEquals(new BigDecimal("100.00"), new StandartBilet(e, s.getKoltuk("B1")).fiyatHesapla());
        assertEquals(new BigDecimal("50.00"), new OgrenciBilet(e, s.getKoltuk("B2")).fiyatHesapla());
    }

    @Test void biletKoltukUyumu() {
        Konser e = etkinlik();
        assertThrows(IllegalArgumentException.class, () -> new StandartBilet(e, e.getPlace().getKoltuk("A1")));
        assertThrows(IllegalArgumentException.class, () -> new VIPBilet(e, e.getPlace().getKoltuk("B1")));
        Koltuk baskaSalon = new Salon("Diger", 3, 4, 1, 0).getKoltuk("B1");
        assertThrows(IllegalArgumentException.class, () -> new StandartBilet(e, baskaSalon));
    }

    @Test void sepet() {
        Konser e = etkinlik();
        Sepet sp = new Sepet();
        sp.biletEkle(new VIPBilet(e, e.getPlace().getKoltuk("A1")));
        sp.biletEkle(new OgrenciBilet(e, e.getPlace().getKoltuk("B1")));
        assertEquals(new BigDecimal("200.00"), sp.toplamTutar());
        assertThrows(IllegalStateException.class, () -> sp.biletEkle(new StandartBilet(e, e.getPlace().getKoltuk("B1"))));
        e.doldur("C1");
        assertThrows(IllegalStateException.class, () -> sp.biletEkle(new StandartBilet(e, e.getPlace().getKoltuk("C1"))));
        assertThrows(UnsupportedOperationException.class, () -> sp.getBiletler().clear());
        sp.temizle();
        assertTrue(sp.isBos());
    }

    @Test void sepetAzami() {
        Salon s = new Salon("Buyuk", 5, 5, 0, 0);
        Konser e = new Konser("K", LocalDateTime.now().plusDays(1), s, "", null, 0);
        Sepet sp = new Sepet();
        for (int i = 0; i < Sepet.AZAMI_BILET; i++) sp.biletEkle(new StandartBilet(e, s.getKoltuks().get(i)));
        assertThrows(IllegalStateException.class, () -> sp.biletEkle(new StandartBilet(e, s.getKoltuks().get(10))));
    }

    @Test void iadeIkiKezYapilamaz() {
        Konser e = etkinlik();
        Bilet b = new StandartBilet(e, e.getPlace().getKoltuk("B1"));
        b.setDurum(RezervasyonDurumu.IADE_EDILDI);
        assertThrows(IllegalStateException.class, () -> b.setDurum(RezervasyonDurumu.IADE_EDILDI));
    }
}
