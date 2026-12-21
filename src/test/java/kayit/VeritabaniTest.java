package kayit;

import com.biletix.biletix.VeriDeposu;
import exception.*;
import kapi.BiletImzasi;
import kapi.KapiKontrolu;
import model.*;
import odeme.HavaleOdeme;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import satis.*;

import java.math.BigDecimal;
import java.nio.file.*;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Gerçek PostgreSQL ile çalışır; geçici bir şema açar ve sonunda siler, asıl veriye dokunmaz. Normalde atlanır:
 * {@code ./mvnw test -Dtest=VeritabaniTest -Dbiletix.dbtest=$HOME/.biletix/veritabani.properties}
 */
@EnabledIfSystemProperty(named = "biletix.dbtest", matches = ".+")
@TestMethodOrder(MethodOrderer.MethodName.class)
class VeritabaniTest {
    static final String SEMA = "deneme_" + Long.toString(System.nanoTime(), 36);
    static Path klasor;
    static String oncekiKlasor;
    static int sayac;

    @BeforeAll static void kur() throws Exception {
        oncekiKlasor = System.getProperty("biletix.veri");
        klasor = Files.createTempDirectory("biletix-db-test");
        System.setProperty("biletix.veri", klasor.toString());
        System.setProperty("biletix.sema", SEMA);
        // Anahtar kopyalanmaz (deneme kendi anahtarını üretir); mail ayarı da kopyalanmaz (gerçek mail gitmesin).
        Files.write(klasor.resolve("veritabani.properties"), Files.readAllLines(Path.of(System.getProperty("biletix.dbtest")))
                .stream().filter(s -> !s.startsWith("anahtar=") && !s.startsWith("mail_")).toList());
        String kopya = System.getProperty("biletix.dbtest.veri");   // istenirse gerçek kayıt dosyasının kopyasıyla
        if (kopya != null) for (String ad : List.of("veri.bin", "anahtar.key", "bilet-imza-ozel.key", "bilet-imza-acik.key"))
            Files.copy(Path.of(kopya, ad), klasor.resolve(ad));
        VeriDeposu.baslat();
        assertTrue(KayitServisi.ortakAc(), "boş veritabanına taşınmalı");
        KayitServisi.baslat();
    }

    @AfterAll static void temizle() throws Exception {
        KayitServisi.ortakKapat();
        try (Connection c = ham(); Statement st = c.createStatement()) { st.execute("drop schema " + SEMA + " cascade"); }
        try (var akis = Files.walk(klasor)) { for (Path p : akis.sorted(Comparator.reverseOrder()).toList()) Files.delete(p); }
        System.clearProperty("biletix.sema");
        if (oncekiKlasor == null) System.clearProperty("biletix.veri"); else System.setProperty("biletix.veri", oncekiKlasor);
    }

    static VeritabaniAyari ayar() throws Exception { return VeritabaniAyari.oku(klasor.resolve("veritabani.properties")); }

    static Connection ham() throws Exception {
        VeritabaniAyari a = ayar();
        Properties p = new Properties();
        p.setProperty("user", a.kullanici());
        p.setProperty("password", a.sifre());
        p.setProperty("sslmode", "verify-full");
        p.setProperty("sslfactory", "org.postgresql.ssl.DefaultJavaSSLFactory");
        return DriverManager.getConnection(a.jdbc(), p);
    }

    /** İkinci bilgisayar: ayrı bağlantı, ayrı nesneler. */
    static class Bilgisayar {
        final Veritabani vt;
        VeriPaketi p;
        Bilgisayar() throws Exception { vt = new Veritabani(ayar(), SEMA); p = vt.yukle().paket(); }
        Musteri musteri(String kAdi) { return (Musteri) p.kullanicilar.stream().filter(k -> k.getKullaniciAdi().equals(kAdi)).findFirst().orElseThrow(); }
        Etkinlik etkinlik(String id) { return p.etkinlikler.stream().filter(e -> e.getId().equals(id)).findFirst().orElseThrow(); }
        Fatura sat(Musteri m, Bilet b, IndirimKuponu k) throws Exception {
            Sepet s = new Sepet();
            s.biletEkle(b);
            BigDecimal t = s.toplamTutar();
            Fatura f = new Fatura("FTR-TEST-" + vt.faturaSirasi(), LocalDateTime.now(), m.getId(), m.getAdSoyad(), List.of(b), t,
                    BigDecimal.ZERO, k == null ? null : k.getKod(), t, odeme());
            vt.satisYaz(f, k);
            return f;
        }
    }

    static HavaleOdeme odeme() throws Exception { return new HavaleOdeme("Deneme Kisi", "TR330006100519786457841326"); }

    static Musteri uye() throws Exception {
        int n = ++sayac;
        Musteri m = KullaniciDeposu.getInstance().musteriKaydet("dbtest" + n, "Deneme2026!".toCharArray(), "Deneme2026!".toCharArray(),
                "Test", "Kisi", tc(500 + n), String.format("511000%04d", n), "dbtest" + n + "@ornek.com");
        YasKontrolu.kaydet(m.getId(), LocalDate.of(1990, 5, 17));
        KayitServisi.kaydetZorunlu();
        return m;
    }
    static String tc(int sira) {
        String d = String.format("100000%03d", sira);
        int tek = 0, cift = 0, top = 0;
        for (int i = 0; i < 9; i++) { int x = d.charAt(i) - '0'; if (i % 2 == 0) tek += x; else cift += x; top += x; }
        int on = Math.floorMod(tek * 7 - cift, 10);
        return d + on + (top + on) % 10;
    }
    static Etkinlik etkinlik() { return EtkinlikKatalogu.getInstance().getEvents().stream().filter(e -> e.getName().equals("Yaz Akşamı Konseri")).findFirst().orElseThrow(); }
    static Koltuk bos(Etkinlik e) { return e.getPlace().getKoltuks().stream().filter(k -> !k.isVip() && !e.isDolu(k)).findFirst().orElseThrow(); }
    static Musteri guncel(Musteri m) { return (Musteri) KullaniciDeposu.getInstance().bul(m.getKullaniciAdi()).orElseThrow(); }
    static Fatura al(Musteri m, Bilet b, String kupon) throws Exception {
        Sepet s = new Sepet();
        s.biletEkle(b);
        return SatisYoneticisi.getInstance().satinAl(m, s, odeme(), kupon);
    }
    static long say(String sorgu) throws Exception {
        try (Connection c = ham(); Statement st = c.createStatement(); ResultSet r = st.executeQuery(sorgu.replace("S.", SEMA + "."))) { r.next(); return r.getLong(1); }
    }

    @Test void a_tasinanVeriAynenGeriOkunur() throws Exception {
        Bilgisayar b = new Bilgisayar(), c = new Bilgisayar();
        assertEquals(Tablolar.satirlar(b.p).tablolar, Tablolar.satirlar(c.p).tablolar);
        assertEquals(KullaniciDeposu.getInstance().getKullanicilar().size(), b.p.kullanicilar.size());
        assertEquals(SatisYoneticisi.getInstance().getFaturalar().size(), b.p.faturalar.size());
        for (Etkinlik e : EtkinlikKatalogu.getInstance().getEvents())
            assertEquals(e.getDoluKoltuklar(), b.etkinlik(e.getId()).getDoluKoltuklar());
        long surum = say("select no from S.surum");
        KayitServisi.kaydet();
        assertEquals(surum, say("select no from S.surum"), "değişiklik yokken hiçbir şey yazılmamalı");
    }

    @Test void b_kisiselVerilerSifreli() throws Exception {
        Musteri m = uye();
        try (Connection c = ham(); PreparedStatement ps = c.prepareStatement("select k::text from " + SEMA + ".kullanici k where kullanici_adi = ?")) {
            ps.setString(1, m.getKullaniciAdi());
            ResultSet r = ps.executeQuery();
            assertTrue(r.next());
            for (String gizli : List.of(m.getTcKimlikNo(), m.getTelefon(), m.getEposta(), "1990-05-17", "Deneme2026!"))
                assertFalse(r.getString(1).contains(gizli));
        }
        assertEquals(m.getTcKimlikNo(), new Bilgisayar().musteri(m.getKullaniciAdi()).getTcKimlikNo());
    }

    @Test void c_ayniKoltukIkiBilgisayardaSatilmaz() throws Exception {
        Musteri m = uye();
        Etkinlik e = etkinlik();
        Koltuk k = bos(e);
        Bilgisayar b = new Bilgisayar();                                   // ikisi de koltuğu boş görüyor
        Etkinlik be = b.etkinlik(e.getId());
        b.sat(b.musteri(m.getKullaniciAdi()), new StandartBilet(be, be.getPlace().getKoltuk(k.getKod())), null);

        KoltukDoluException ex = assertThrows(KoltukDoluException.class, () -> al(m, new StandartBilet(e, k), null));
        assertEquals(k.getKod(), ex.getKoltukKodu());
        assertTrue(m.getBiletler().isEmpty());
        assertTrue(KayitServisi.tazele());
        assertTrue(etkinlik().isDolu(etkinlik().getPlace().getKoltuk(k.getKod())));
        assertEquals(1, guncel(m).getBiletler().size(), "diğer bilgisayarda alınan bilet burada da görünmeli");
        // Uygulama kontrolü atlansa bile veritabanı kuralı ikinci bileti kabul etmez
        assertThrows(SQLException.class, () -> { try (Connection c = ham(); Statement st = c.createStatement()) {
            st.execute(("insert into S.bilet (id, fatura_no, musteri_id, etkinlik_id, koltuk, kategori, fiyat, durum, olusturma) "
                    + "select 'x', fatura_no, musteri_id, etkinlik_id, koltuk, kategori, fiyat, durum, olusturma from S.bilet where durum = 'AKTIF' limit 1").replace("S.", SEMA + ".")); } });
    }

    @Test void d_ciftIadeVeCiftGirisEngellenir() throws Exception {
        Musteri m = uye();
        Bilet b1 = al(m, new StandartBilet(etkinlik(), bos(etkinlik())), null).getBiletler().get(0);
        Bilet b2 = al(m, new StandartBilet(etkinlik(), bos(etkinlik())), null).getBiletler().get(0);
        Bilgisayar b = new Bilgisayar();
        b.vt.iadeYaz(b1);
        assertThrows(IadeReddedildiException.class, () -> SatisYoneticisi.getInstance().iadeEt(m, b1));
        assertEquals(RezervasyonDurumu.AKTIF, b1.getDurum());               // reddedilen işlem belleği değiştirmez

        assertTrue(b.vt.girisYaz(b2, LocalDateTime.now()));
        Organizator g = new Organizator("kapici", "x", "Kapı", "Görevlisi", tc(900), "5110009999", "kapici@ornek.com");
        assertEquals(KapiKontrolu.Durum.KULLANILMIS, KapiKontrolu.okut(BiletImzasi.qrIcerigi(b2), g, etkinlik()).durum());
        assertThrows(IadeReddedildiException.class, () -> b.vt.iadeYaz(b2));  // kullanılmış bilet iade edilemez
    }

    @Test void e_kuponIkiBilgisayardaIkiKezKullanilmaz() throws Exception {
        Musteri m = uye();
        Bilgisayar b = new Bilgisayar();
        Etkinlik be = b.etkinlik(etkinlik().getId());
        IndirimKuponu k = b.p.kuponlar.stream().filter(x -> x.getKod().equals("YILBASI25")).findFirst().orElseThrow();
        b.sat(b.musteri(m.getKullaniciAdi()), new StandartBilet(be, bos(be)), k);
        Koltuk baska = etkinlik().getPlace().getKoltuks().stream().filter(x -> !x.isVip() && !etkinlik().isDolu(x)).skip(5).findFirst().orElseThrow();
        assertThrows(GecersizKuponException.class, () -> al(m, new StandartBilet(etkinlik(), baska), "YILBASI25"));
    }

    @Test void f_farkliDegisikliklerBirbiriniEzmez() throws Exception {
        KayitServisi.tazele();
        Bilgisayar b = new Bilgisayar();
        Etkinlik benim = EtkinlikKatalogu.getInstance().getEvents().get(1);
        benim.setPrice(new BigDecimal("123.45"));                            // burada fiyat değişir
        Sanatci yeni = new Sanatci("Yeni", "Sanatçı", 30, "bio", Tur.POP);    // diğerinde sanatçı eklenir, açıklama değişir
        b.p.sanatcilar.add(yeni);
        b.etkinlik(benim.getId()).setDescrip("Diğer bilgisayardan açıklama");
        b.vt.kaydet(b.p);
        KayitServisi.kaydet();
        Etkinlik son = new Bilgisayar().etkinlik(benim.getId());
        assertEquals(new BigDecimal("123.45"), son.getPrice());
        assertEquals("Diğer bilgisayardan açıklama", son.getDescrip());
        assertTrue(KayitServisi.tazele());
        assertTrue(VeriDeposu.getSanatcilar().stream().anyMatch(s -> s.getId().equals(yeni.getId())));
    }

    @Test void g_ayniTcIkiHesaptaAcilamaz() throws Exception {
        KayitServisi.tazele();
        Bilgisayar b = new Bilgisayar();
        Musteri m = uye();
        b.p.kullanicilar.add(new Musteri("baskaad", "x", "Baska", "Kisi", m.getTcKimlikNo(), "5120000001", "baska@ornek.com"));
        assertTrue(assertThrows(Veritabani.CakismaException.class, () -> b.vt.kaydet(b.p)).getMessage().contains("TC"));
        // Bizim taraf: çakışan üyelik geri alınır, sonraki kayıtlar engellenmez
        Bilgisayar d = new Bilgisayar();
        d.p.kullanicilar.add(new Musteri("DbTest77", "x", "Baska", "Kisi", tc(950), "5120000002", "baska2@ornek.com"));
        d.vt.kaydet(d.p);
        sayac = 76;
        assertTrue(assertThrows(IllegalArgumentException.class, VeritabaniTest::uye).getMessage().contains("kullanıcı adı"));
        assertTrue(KayitServisi.tazele());
        assertEquals("DbTest77", KullaniciDeposu.getInstance().bul("dbtest77").orElseThrow().getKullaniciAdi());
        uye();
    }

    @Test void h_etkinlikIptaliHerYerdeIadeEder() throws Exception {
        KayitServisi.tazele();
        Musteri m = uye();
        Kullanici admin = new Admin("yonet", "x", "Sistem", "Yoneticisi", tc(960), "5120000003", "y@ornek.com");
        Etkinlik e = EtkinlikKatalogu.getInstance().getEvents().stream().filter(x -> x.getName().equals("Hamlet")).findFirst().orElseThrow();
        Bilgisayar b = new Bilgisayar();
        Etkinlik be = b.etkinlik(e.getId());
        b.sat(b.musteri(m.getKullaniciAdi()), new StandartBilet(be, bos(be)), null);
        assertThrows(BiletSistemiException.class, () -> SatisYoneticisi.getInstance().etkinlikIptalEt(e, admin));   // burada bilinmeyen bilet var
        KayitServisi.tazele();
        Etkinlik g = EtkinlikKatalogu.getInstance().bul(e.getId()).orElseThrow();
        assertTrue(SatisYoneticisi.getInstance().etkinlikIptalEt(g, admin) > 1);
        KayitServisi.kaydet();
        assertEquals(0, say("select count(*) from S.bilet where durum = 'AKTIF' and etkinlik_id = '" + e.getId() + "'"));
        assertEquals(0, say("select count(*) from S.etkinlik where katalogda and id = '" + e.getId() + "'"));
        assertThrows(BiletSistemiException.class, () -> b.sat(b.musteri(m.getKullaniciAdi()), new StandartBilet(be,
                be.getPlace().getKoltuks().get(be.getPlace().getKoltuks().size() - 1)), null));   // eski ekranda hâlâ satışta görünüyor
    }

    @Test void i_ayniAndaDortBilgisayarTekBilet() throws Exception {
        KayitServisi.tazele();
        Musteri m = uye();
        String e = etkinlik().getId(), koltuk = bos(etkinlik()).getKod();
        List<Bilgisayar> l = new ArrayList<>();
        for (int i = 0; i < 4; i++) l.add(new Bilgisayar());
        List<Boolean> sonuc = l.parallelStream().map(b -> {
            try {
                b.sat(b.musteri(m.getKullaniciAdi()), new StandartBilet(b.etkinlik(e), b.etkinlik(e).getPlace().getKoltuk(koltuk)), null);
                return true;
            } catch (KoltukDoluException x) { return false; } catch (Exception x) { throw new AssertionError(x); }
        }).toList();
        assertEquals(1, sonuc.stream().filter(x -> x).count());
    }

    @Test void k_guvenlikKaydiOrtakVeDegistirilemez() throws Exception {
        Kullanici admin = new Admin("yonet", "x", "Sistem", "Yoneticisi", tc(961), "5120000004", "y2@ornek.com");
        guvenlik.GuvenlikLogu.kaydet(guvenlik.GuvenlikLogu.Olay.SAHTE_BILET, "gorevli", "buradaki olay");
        // Diğer bilgisayar kendi zinciriyle yazar
        new Bilgisayar().vt.logGonder("diger-pc", List.of("2026-12-21 10:00:00|GIRIS_HATALI|ali|1. hatalı deneme|"
                + java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(
                ("0".repeat(64) + "|2026-12-21 10:00:00|GIRIS_HATALI|ali|1. hatalı deneme").getBytes("UTF-8")))));
        var log = KayitServisi.ortakGuvenlikKaydi(admin, 500);
        assertTrue(log.bozuk().isEmpty(), log.bozuk().toString());
        assertTrue(log.olaylar().stream().anyMatch(s -> s.contains("buradaki olay")));
        assertTrue(log.olaylar().stream().anyMatch(s -> s.endsWith("|diger-pc")));
        assertThrows(SecurityException.class, () -> KayitServisi.ortakGuvenlikKaydi(null, 5));
        for (String s : List.of("delete from S.guvenlik_log", "update S.guvenlik_log set icerik = 'x'", "truncate S.guvenlik_log"))
            assertThrows(SQLException.class, () -> { try (Connection c = ham(); Statement st = c.createStatement()) { st.execute(s.replace("S.", SEMA + ".")); } }, s);

        // Yerel kayıt silinirse eski satırlar veritabanında kalır, bilgisayar yeni zincirle devam eder
        long once = say("select count(*) from S.guvenlik_log");
        Files.write(guvenlik.GuvenlikLogu.dosya(), guvenlik.GuvenlikLogu.satirlar().subList(0, 1));
        var sonra = KayitServisi.ortakGuvenlikKaydi(admin, 500);
        assertTrue(sonra.olaylar().stream().anyMatch(s -> s.contains("LOG_BUTUNLUK_HATASI")));
        assertTrue(say("select count(*) from S.guvenlik_log") > once);
    }

    @Test void l_girisKilidiButunBilgisayarlardaGecerli() throws Exception {
        Bilgisayar b = new Bilgisayar();
        int[] sureler = {30, 120, 600};
        guvenlik.GirisKorumasi.hataliGiris("Kilitli");
        b.vt.kilitHatali("kilitli", 3, sureler);
        assertTrue(guvenlik.GirisKorumasi.hataliGiris("kilitli").isPresent(), "iki bilgisayardaki 3 hata kilitlemeli");
        assertTrue(b.vt.kilitOku(List.of("kilitli")).get("kilitli").kalanSaniye() > 20);
        for (int i = 0; i < 3; i++) b.vt.kilitHatali("baska", 3, sureler);          // diğer bilgisayarda kilitlenen
        assertTrue(guvenlik.GirisKorumasi.kalanKilit("baska").isPresent());
        for (int i = 0; i < 3; i++) b.vt.kilitHatali("baska", 3, sureler);
        assertTrue(b.vt.kilitOku(List.of("baska")).get("baska").kalanSaniye() > 100, "ikinci kilit daha uzun");
        Kullanici admin = new Admin("yonet", "x", "Sistem", "Yoneticisi", tc(961), "5120000004", "y2@ornek.com");
        guvenlik.GirisKorumasi.kilidiKaldir("baska", admin);
        assertTrue(b.vt.kilitOku(List.of("baska")).isEmpty());
        assertEquals(0, say("select count(*) from S.giris_kilidi where ad_ozet like '%kilitli%'"));
    }

    @Test void m_eskiSurumVeriKaybetmedenYukselir() throws Exception {
        long bilet = say("select count(*) from S.bilet");
        try (Connection c = ham(); Statement st = c.createStatement()) {
            st.execute(("drop table S.guvenlik_log; drop table S.giris_kilidi; drop function S.degistirilemez(); "
                    + "update S.ayar set deger = '1' where ad = 'sema'").replace("S.", SEMA + "."));
        }
        Veritabani v = new Veritabani(ayar(), SEMA);
        v.yukselt();
        v.yukselt();   // ikinci kez çalışması zararsız
        assertEquals(bilet, v.yukle().paket().faturalar.stream().mapToInt(f -> f.getBiletler().size()).sum());
        assertTrue(v.logOku().isEmpty());
    }

    @Test void n_hesapSilinirSatisKalir() throws Exception {
        String[] kod = {null};
        bildirim.BildirimServisi.setDinleyici(x -> {
            var e = java.util.regex.Pattern.compile("kodunuz: (\\d{6})").matcher(x);
            if (e.find()) kod[0] = e.group(1);
        });
        KayitServisi.tazele();   // önceki testlerde başka bilgisayardan satılan koltuklar
        Musteri m = uye();
        Etkinlik e = etkinlik();
        Fatura f = al(m, new StandartBilet(e, bos(e)), null);
        assertThrows(IllegalArgumentException.class, () -> hesap.HesapServisi.silmeKoduGonder(guncel(m), h -> {}));
        assertThrows(exception.BiletSistemiException.class, () -> new Bilgisayar().vt.hesapSilYaz(m), "veritabanı da reddeder");
        SatisYoneticisi.getInstance().iadeEt(guncel(m), guncel(m).getBiletler().get(0));
        Bilgisayar b = new Bilgisayar();   // silinmeden önce açılmış ikinci bilgisayar
        Musteri eski = b.musteri(m.getKullaniciAdi());
        hesap.HesapServisi.silmeKoduGonder(guncel(m), h -> {});
        hesap.HesapServisi.hesapSil(guncel(m), kod[0]);
        assertEquals(0, say("select count(*) from S.kullanici where id = '" + m.getId() + "'"));
        assertEquals(1, say("select count(*) from S.fatura where no = '" + f.getNo() + "' and musteri_ad = 'Silinmiş Müşteri' and odeme_bilgi is null"));
        Etkinlik be = b.etkinlik(e.getId());
        assertThrows(exception.BiletSistemiException.class, () -> b.sat(eski, new StandartBilet(be, bos(be)), null), "silinen hesaba bilet satılmaz");
        Fatura kalan = new Bilgisayar().p.faturalar.stream().filter(x -> x.getNo().equals(f.getNo())).findFirst().orElseThrow();
        assertEquals("-", kalan.getOdeme().getMaskeliBilgi());
        assertEquals(0, f.getToplam().compareTo(kalan.getToplam()));
    }

    @Test void j_yanlisAnahtarAcikcaReddedilir() throws Exception {
        VeritabaniAyari a = ayar();
        Veritabani v = new Veritabani(new VeritabaniAyari(a.jdbc(), a.kullanici(), a.sifre(), new byte[32]), SEMA);
        assertTrue(assertThrows(java.io.IOException.class, v::yukle).getMessage().contains("anahtar"));
    }
}
