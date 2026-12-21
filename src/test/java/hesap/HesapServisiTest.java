package hesap;

import bildirim.BildirimServisi;
import guvenlik.MailKodu;
import model.*;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import satis.*;

import java.nio.file.Files;
import java.time.LocalDate;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class HesapServisiTest {
    private static String kod, oncekiKlasor;
    private static int sayac;

    @BeforeAll static void kur() throws Exception {
        oncekiKlasor = System.getProperty("biletix.veri");
        System.setProperty("biletix.veri", Files.createTempDirectory("biletix-hesap").toString());
        BildirimServisi.setDinleyici(m -> {
            var x = Pattern.compile("kodunuz: (\\d{6})").matcher(m);
            if (x.find()) kod = x.group(1);
        });
    }
    @AfterAll static void bitir() { if (oncekiKlasor != null) System.setProperty("biletix.veri", oncekiKlasor); else System.clearProperty("biletix.veri"); }

    private static char[] s(String x) { return x.toCharArray(); }
    private static String tc(int sira) {
        String d = String.format("100000%03d", sira);
        int tek = 0, cift = 0, top = 0;
        for (int i = 0; i < 9; i++) { int x = d.charAt(i) - '0'; if (i % 2 == 0) tek += x; else cift += x; top += x; }
        int on = Math.floorMod(tek * 7 - cift, 10);
        return d + on + (top + on) % 10;
    }
    private static Musteri uye() {
        int n = ++sayac;
        Musteri m = KullaniciDeposu.getInstance().musteriKaydet("hesap" + n, s("Deneme2026!"), s("Deneme2026!"), "Ayşe", "Deneme",
                tc(700 + n), String.format("521000%04d", n), "hesap" + n + "@ornek.com");
        YasKontrolu.kaydet(m.getId(), LocalDate.of(1990, 1, 1));
        return m;
    }
    private static String yanlis() { return kod.equals("000000") ? "000001" : "000000"; }

    @Test void sifreMailKoduylaYenilenir() {
        Musteri m = uye();
        assertTrue(HesapServisi.sifreKoduGonder(m.getEposta(), h -> {}));
        assertFalse(HesapServisi.sifreKoduGonder(m.getEposta(), h -> {}), "1 dakika içinde ikinci kod gitmez");
        String k = kod;
        assertThrows(IllegalArgumentException.class, () -> HesapServisi.sifreYenile(m.getEposta(), yanlis(), s("Yepyeni2026!"), s("Yepyeni2026!")));
        assertThrows(IllegalArgumentException.class, () -> HesapServisi.sifreYenile(m.getEposta(), k, s("zayif"), s("zayif")));
        assertThrows(IllegalArgumentException.class, () -> HesapServisi.telefonDegistir(m, "5219990001", k), "şifre kodu başka işte geçmez");
        assertEquals(m.getKullaniciAdi(), HesapServisi.sifreYenile(m.getEposta(), k, s("Yepyeni2026!"), s("Yepyeni2026!")));
        assertTrue(KullaniciDeposu.getInstance().girisYap(m.getKullaniciAdi(), s("Deneme2026!")).isEmpty());
        assertTrue(KullaniciDeposu.getInstance().girisYap(m.getKullaniciAdi(), s("Yepyeni2026!")).isPresent());
        assertThrows(IllegalArgumentException.class, () -> HesapServisi.sifreYenile(m.getEposta(), k, s("Baska2026!!"), s("Baska2026!!")), "kod tek kullanımlık");
    }

    @Test void kayitsizAdresBelliOlmazVeKodGitmez() {
        kod = null;
        assertTrue(HesapServisi.sifreKoduGonder("yok@ornek.com", h -> {}));
        assertNull(kod);
        assertThrows(IllegalArgumentException.class, () -> HesapServisi.sifreYenile("yok@ornek.com", "123456", s("Yepyeni2026!"), s("Yepyeni2026!")));
    }

    @Test void personelSifresiMaildenYenilenemez() {
        KullaniciDeposu d = KullaniciDeposu.getInstance();
        Organizator o = d.organizatorOlustur(new Admin("yonetici1", "x", "Sistem", "Yoneticisi", tc(790), "5210009990", "y@ornek.com"), "gorevli9",
                s("Deneme2026!"), s("Deneme2026!"), "Gör", "Evli", tc(791), "5210009991", "gorevli9@ornek.com");
        kod = null;
        HesapServisi.sifreKoduGonder(o.getEposta(), h -> {});
        assertNull(kod);
    }

    @Test void telefonVeEpostaDegisir() {
        Musteri m = uye(), baska = uye();
        assertThrows(IllegalArgumentException.class, () -> HesapServisi.telefonKoduGonder(m, baska.getTelefon(), h -> {}));
        HesapServisi.telefonKoduGonder(m, "5219990002", h -> {});
        HesapServisi.telefonDegistir(m, "5219990002", kod);
        assertEquals("5219990002", m.getTelefon());

        String eski = m.getEposta();
        assertThrows(IllegalArgumentException.class, () -> HesapServisi.epostaKoduGonder(m, s("yanlis"), "yeni1@ornek.com", h -> {}));
        assertThrows(IllegalArgumentException.class, () -> HesapServisi.epostaKoduGonder(m, s("Deneme2026!"), baska.getEposta(), h -> {}));
        HesapServisi.epostaKoduGonder(m, s("Deneme2026!"), "yeni1@ornek.com", h -> {});
        assertThrows(IllegalArgumentException.class, () -> HesapServisi.epostaDegistir(m, "yeni2@ornek.com", kod), "kod yalnızca gönderildiği adres için");
        assertEquals(eski, m.getEposta());
        HesapServisi.epostaDegistir(m, "yeni1@ornek.com", kod);
        assertEquals("yeni1@ornek.com", m.getEposta());
    }

    @Test void uyelikOncedenDenetlenir() {
        Musteri m = uye();
        assertThrows(IllegalArgumentException.class, () -> HesapServisi.uyelikKontrol("yeniuye", s("Deneme2026!"), s("Deneme2026!"), tc(780), "5210009980", m.getEposta()));
        assertThrows(IllegalArgumentException.class, () -> HesapServisi.uyelikKontrol("admin", s("Deneme2026!"), s("Deneme2026!"), tc(780), "5210009980", "u@ornek.com"));
        HesapServisi.uyelikKontrol("yeniuye", s("Deneme2026!"), s("Deneme2026!"), tc(780), "5210009980", "u@ornek.com");
    }

    @Test void hesapSilinirSatislarIsimsizKalir() throws Exception {
        Musteri m = uye();
        com.biletix.biletix.VeriDeposu.baslat();
        Etkinlik e = EtkinlikKatalogu.getInstance().getEvents().stream().filter(x -> x.getAge_limit() == 0
                && x.getDate().isAfter(java.time.LocalDateTime.now().plusDays(3))).findFirst().orElseThrow();
        Koltuk k = e.getPlace().getKoltuks().stream().filter(x -> !x.isVip() && !e.isDolu(x)).findFirst().orElseThrow();
        Sepet sepet = SepetDeposu.al(m.getId());
        Bilet b = new StandartBilet(e, k);
        sepet.biletEkle(b);
        Fatura f = SatisYoneticisi.getInstance().satinAl(m, sepet, new odeme.HavaleOdeme("Ayse Deneme", "TR330006100519786457841326"), null);
        assertThrows(IllegalArgumentException.class, () -> HesapServisi.silmeKoduGonder(m, h -> {}), "yaklaşan bileti var");
        SatisYoneticisi.getInstance().iadeEt(m, b);
        HesapServisi.silmeKoduGonder(m, h -> {});
        String dogru = kod;
        assertThrows(IllegalArgumentException.class, () -> HesapServisi.hesapSil(m, yanlis()));
        assertTrue(KullaniciDeposu.getInstance().bul(m.getKullaniciAdi()).isPresent());
        HesapServisi.hesapSil(m, dogru);
        assertTrue(KullaniciDeposu.getInstance().bul(m.getKullaniciAdi()).isEmpty());
        assertTrue(YasKontrolu.dogumTarihi(m.getId()).isEmpty());
        Fatura kalan = SatisYoneticisi.getInstance().getFaturalar().stream().filter(x -> x.getNo().equals(f.getNo())).findFirst().orElseThrow();
        assertEquals(SatisYoneticisi.SILINMIS, kalan.getMusteriAdSoyad());
        assertEquals("-", kalan.getOdeme().getMaskeliBilgi());
        assertEquals(f.getToplam(), kalan.getToplam());
        assertThrows(IllegalArgumentException.class, () -> HesapServisi.hesapSil(m, dogru));
    }

    @Test void saatteEnFazlaBesKod() {
        for (MailKodu.Amac a : MailKodu.Amac.values()) if (a != MailKodu.Amac.OGRENCI) MailKodu.gonder(a, "cok@ornek.com", true, h -> {});
        assertThrows(IllegalArgumentException.class, () -> MailKodu.gonder(MailKodu.Amac.OGRENCI, "cok@ornek.com", true, h -> {}));
    }
}
