package satis;

import exception.GecersizKuponException;
import exception.IadeReddedildiException;
import exception.KoltukDoluException;
import exception.OdemeBasarisizException;
import guvenlik.GirisKorumasi;
import model.*;
import odeme.HavaleOdeme;
import odeme.KrediKartiOdeme;
import odeme.OdemeDogrulayici;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/** 3. Kişi: ödeme, satış, iade, kupon ve giriş koruması testleri. */
class UcuncuKisiTest {

    private static Etkinlik etkinlik;
    private static int musteriNo = 0;

    @BeforeAll
    static void hazirla() throws Exception {
        // Testler gerçek ~/.biletix klasörüne dokunmasın: geçici klasör.
        System.setProperty("biletix.veri", Files.createTempDirectory("biletix-test").toString());
        Salon salon = new Salon("Test Salonu", 10, 10, 1, 0, SalonDuzeni.KLASIK);
        etkinlik = new Konser("Test Konseri", LocalDateTime.now().plusDays(10), salon, "test",
                new Sanatci("Test", "Sanatci", 30, "test", Tur.POP), 0);
        etkinlik.setPrice(new BigDecimal("100"));
        EtkinlikKatalogu.getInstance().add(etkinlik);
    }

    private static Musteri yeniMusteri() {
        musteriNo++;
        return new Musteri("test" + musteriNo, "pbkdf2$1$AA==$AA==", "Test", "Kisi",
                "10000000146", "53212345" + String.format("%02d", musteriNo), "test" + musteriNo + "@ornek.com");
    }

    private static Koltuk bosStandartKoltuk() {
        return etkinlik.getPlace().getKoltuks().stream()
                .filter(k -> !k.isVip() && !etkinlik.isDolu(k)).findFirst().orElseThrow();
    }

    private static Sepet sepet(Koltuk k) {
        Sepet s = new Sepet();
        s.biletEkle(new StandartBilet(etkinlik, k));
        return s;
    }

    /** Test ödemesi: müşterinin hesabından ne kadar çekilip iade edildiğini sayar. */
    private record HesapOdeme(Musteri m) implements odeme.Odeme {
        static final BigDecimal BASLANGIC = new BigDecimal("1000.00");
        private static final java.util.Map<String, BigDecimal> HESAP = new java.util.HashMap<>();
        static BigDecimal bakiye(Musteri m) { return HESAP.getOrDefault(m.getId(), BASLANGIC); }
        @Override public void ode(BigDecimal t) { HESAP.put(m.getId(), bakiye(m).subtract(t)); }
        @Override public void iadeEt(BigDecimal t) { HESAP.put(m.getId(), bakiye(m).add(t)); }
        @Override public String getYontemAdi() { return "Test"; }
        @Override public String getMaskeliBilgi() { return "-"; }
    }

    private static KrediKartiOdeme kart(String no) throws OdemeBasarisizException {
        return new KrediKartiOdeme("Test Kisi", no, 12, 2099, "123");
    }

    /** Bankanın "telefona" gönderdiği kodu yakalar (testte SMS yerine). */
    private static volatile String sonKod;
    static {
        bildirim.BildirimServisi.setDinleyici(m -> {
            java.util.regex.Matcher mt = java.util.regex.Pattern.compile("kodunuz: (\\d{6})").matcher(m);
            if (mt.find()) sonKod = mt.group(1);
        });
    }

    /** 3D Secure doğrulaması yapılmış kart. */
    private static KrediKartiOdeme onayliKart(String no, String tutar) throws Exception {
        KrediKartiOdeme k = kart(no);
        k.dogrulamaBaslat(new BigDecimal(tutar)).dogrula(sonKod);
        return k;
    }

    // ---------- Ödeme doğrulama ----------
    @Test void luhnGecerli() { assertTrue(OdemeDogrulayici.luhnGecerli("4242424242424242")); }
    @Test void luhnHatali() { assertFalse(OdemeDogrulayici.luhnGecerli("4242424242424241")); }
    @Test void ibanGecerli() { assertTrue(OdemeDogrulayici.ibanGecerli("TR330006100519786457841326")); }
    @Test void ibanHatali() { assertFalse(OdemeDogrulayici.ibanGecerli("TR330006100519786457841327")); }
    @Test void suresiGecmisKart() {
        assertThrows(OdemeBasarisizException.class, () -> new KrediKartiOdeme("A", "4242424242424242", 1, 2020, "123"));
    }
    @Test void kartSahibiRakamIceremez() {
        assertThrows(OdemeBasarisizException.class, () -> new KrediKartiOdeme("Feyza123", "4242424242424242", 12, 2099, "123"));
    }
    @Test void gonderenRakamIceremez() {
        assertThrows(OdemeBasarisizException.class, () -> new HavaleOdeme("12345", "TR330006100519786457841326"));
    }
    @Test void kartNumarasiSaklanmaz() throws Exception {
        assertFalse(kart("4242 4242 4242 4242").getMaskeliBilgi().contains("42424242"));
    }

    // ---------- 3D Secure ----------
    @Test void dogrulamasizKartOdemesiReddedilir() {
        assertThrows(OdemeBasarisizException.class, () -> kart("4242424242424242").ode(new BigDecimal("100")));
    }
    @Test void ucYanlisKoddaDogrulamaIptal() throws Exception {
        odeme.BankaDogrulamasi d = kart("4242424242424242").dogrulamaBaslat(new BigDecimal("100"));
        String yanlis = sonKod.equals("000000") ? "111111" : "000000";
        assertThrows(OdemeBasarisizException.class, () -> d.dogrula(yanlis));
        assertThrows(OdemeBasarisizException.class, () -> d.dogrula(yanlis));
        assertThrows(OdemeBasarisizException.class, () -> d.dogrula(yanlis));
        assertThrows(OdemeBasarisizException.class, () -> d.dogrula(sonKod));   // artık doğru kod da geçmez
    }
    @Test void onaylananTutardanFarkliOdemeReddedilir() throws Exception {
        KrediKartiOdeme k = onayliKart("4242424242424242", "100");
        assertThrows(OdemeBasarisizException.class, () -> k.ode(new BigDecimal("1000")));
    }
    @Test void ayniOnaylaIkinciOdemeYapilamaz() throws Exception {
        KrediKartiOdeme k = onayliKart("4242424242424242", "100");
        k.ode(new BigDecimal("100"));
        assertThrows(OdemeBasarisizException.class, () -> k.ode(new BigDecimal("100")));
    }

    // ---------- Satın alma ----------
    @Test void basariliSatisKoltuguDoldururVeSepetiBosaltir() throws Exception {
        Musteri m = yeniMusteri();
        Koltuk k = bosStandartKoltuk();
        Sepet s = sepet(k);
        Fatura f = SatisYoneticisi.getInstance().satinAl(m, s, onayliKart("4242424242424242", "100"));
        assertTrue(etkinlik.isDolu(k));
        assertEquals(1, m.getBiletler().size());
        assertTrue(s.isBos());
        assertEquals(0, new BigDecimal("100.00").compareTo(f.getToplam()));
    }

    @Test void reddedilenOdemedeHicbirSeyDegismez() {
        Musteri m = yeniMusteri();
        Koltuk k = bosStandartKoltuk();
        Sepet s = sepet(k);
        assertThrows(OdemeBasarisizException.class,
                () -> SatisYoneticisi.getInstance().satinAl(m, s, onayliKart("4000000000000002", "100")));
        assertFalse(etkinlik.isDolu(k));
        assertTrue(m.getBiletler().isEmpty());
        assertFalse(s.isBos());
    }

    @Test void ayniKoltukIkiKezSatilamaz() throws Exception {
        Musteri a = yeniMusteri(), b = yeniMusteri();
        Koltuk k = bosStandartKoltuk();
        Sepet sa = sepet(k), sb = sepet(k);   // ikisi de aynı koltuğu sepete koydu
        SatisYoneticisi.getInstance().satinAl(a, sa, new HesapOdeme(a));
        BigDecimal once = HesapOdeme.bakiye(b);
        assertThrows(KoltukDoluException.class,
                () -> SatisYoneticisi.getInstance().satinAl(b, sb, new HesapOdeme(b)));
        assertEquals(once, HesapOdeme.bakiye(b));   // para çekilmedi
    }

    // ---------- Kupon ----------
    @Test void kuponIndirimUygular() throws Exception {
        Musteri m = yeniMusteri();
        ogrenciYap(m, "kupon.test@okul.edu.tr");
        Fatura f = SatisYoneticisi.getInstance().satinAl(m, sepet(bosStandartKoltuk()),
                new HavaleOdeme("Test", "TR330006100519786457841326"), "OGRENCI10");
        assertEquals(0, new BigDecimal("90.00").compareTo(f.getToplam()));
    }

    @Test void kuponIkinciKezKullanilamaz() throws Exception {
        Musteri m = yeniMusteri();
        SatisYoneticisi.getInstance().satinAl(m, sepet(bosStandartKoltuk()), onayliKart("4242424242424242", "75"), "YILBASI25");
        assertThrows(GecersizKuponException.class, () -> SatisYoneticisi.getInstance()
                .satinAl(m, sepet(bosStandartKoltuk()), kart("4242424242424242"), "YILBASI25"));
    }

    @Test void kuponDenemeSiniri() {
        Musteri m = yeniMusteri();
        for (int i = 0; i < KuponServisi.AZAMI_HATALI_DENEME; i++)
            assertThrows(GecersizKuponException.class, () -> KuponServisi.dogrula("YANLIS" + Math.random(), m));
        // Sınırdan sonra doğru kupon da kabul edilmez (kaba kuvvet engeli)
        assertThrows(GecersizKuponException.class, () -> KuponServisi.dogrula("OGRENCI10", m));
    }

    // ---------- İade ----------
    @Test void iadeKoltuguBosaltirVeParayiIadeEder() throws Exception {
        Musteri m = yeniMusteri();
        Koltuk k = bosStandartKoltuk();
        SatisYoneticisi.getInstance().satinAl(m, sepet(k), new HesapOdeme(m));
        Bilet b = m.getBiletler().get(0);
        SatisYoneticisi.getInstance().iadeEt(m, b);
        assertFalse(etkinlik.isDolu(k));
        assertEquals(RezervasyonDurumu.IADE_EDILDI, b.getDurum());
        assertEquals(0, HesapOdeme.BASLANGIC.compareTo(HesapOdeme.bakiye(m)));
        assertThrows(IadeReddedildiException.class, () -> SatisYoneticisi.getInstance().iadeEt(m, b));
    }

    @Test void baskasininBiletiIadeEdilemez() throws Exception {
        Musteri sahibi = yeniMusteri(), saldirgan = yeniMusteri();
        SatisYoneticisi.getInstance().satinAl(sahibi, sepet(bosStandartKoltuk()), onayliKart("4242424242424242", "100"));
        Bilet b = sahibi.getBiletler().get(0);
        assertThrows(IadeReddedildiException.class, () -> SatisYoneticisi.getInstance().iadeEt(saldirgan, b));
        assertEquals(RezervasyonDurumu.AKTIF, b.getDurum());
    }

    @Test void etkinlikIptalindeBiletlerOtomatikIadeEdilir() throws Exception {
        Salon salon = new Salon("Iptal Salonu", 5, 5, 1, 0, SalonDuzeni.KLASIK);
        Etkinlik iptal = new Konser("Iptal Konseri", LocalDateTime.now().plusHours(5), salon, "test",
                new Sanatci("Test", "Sanatci", 30, "test", Tur.POP), 0);
        iptal.setPrice(new BigDecimal("200"));
        EtkinlikKatalogu.getInstance().add(iptal);
        Musteri m = yeniMusteri();
        Koltuk k = salon.getKoltuks().stream().filter(x -> !x.isVip()).findFirst().orElseThrow();
        Sepet s = new Sepet();
        s.biletEkle(new StandartBilet(iptal, k));
        SatisYoneticisi.getInstance().satinAl(m, s, new HesapOdeme(m));
        assertEquals(1, SatisYoneticisi.getInstance().aktifBiletSayisi(iptal));
        // Etkinliğe 24 saatten az kalmış olsa bile iptalde iade yapılır
        assertEquals(1, SatisYoneticisi.getInstance().etkinlikIptalEt(iptal, gorevli()));
        assertEquals(RezervasyonDurumu.IADE_EDILDI, m.getBiletler().get(0).getDurum());
        assertEquals(0, HesapOdeme.BASLANGIC.compareTo(HesapOdeme.bakiye(m)));
    }

    // ---------- Şifre politikası ----------
    @Test void kisaSifreReddedilir() {
        assertThrows(IllegalArgumentException.class, () -> guvenlik.SifrePolitikasi.kontrol("Ab1".toCharArray(), "ali"));
    }
    @Test void rakamsizSifreReddedilir() {
        assertThrows(IllegalArgumentException.class, () -> guvenlik.SifrePolitikasi.kontrol("SadeceHarf!".toCharArray(), "ali"));
    }
    @Test void yayginSifreReddedilir() {
        assertThrows(IllegalArgumentException.class, () -> guvenlik.SifrePolitikasi.kontrol("Password1!".toCharArray(), "ali"));
    }
    @Test void kullaniciAdiniIcerenSifreReddedilir() {
        assertThrows(IllegalArgumentException.class, () -> guvenlik.SifrePolitikasi.kontrol("Zeynepk2026!".toCharArray(), "zeynepk"));
    }
    @Test void buyukKucukHarfVeOzelKarakterZorunlu() {
        for (String s : new String[]{"bilet2026!z", "BILET2026!Z", "Bilet2026zz", "Bilet 2026z"})
            assertThrows(IllegalArgumentException.class, () -> guvenlik.SifrePolitikasi.kontrol(s.toCharArray(), "ali"), s);
        guvenlik.SifrePolitikasi.kontrol("Çiçek2026.".toCharArray(), "ali");   // Türkçe harfler sayılır
    }
    @Test void gucluSifreKabulEdilir() {
        guvenlik.SifrePolitikasi.kontrol("Bilet2026!z".toCharArray(), "zeynepk");
    }

    // ---------- CSV injection ----------
    @Test void csvFormulleriEtkisizlestirilir() throws Exception {
        java.nio.file.Path f = Files.createTempFile("rapor", ".csv");
        rapor.CsvYazici.yaz(f, java.util.List.of("Ad"), java.util.List.of(
                java.util.List.of("=HYPERLINK(\"http://saldirgan\")"), java.util.List.of("Normal")), "admin");
        String icerik = Files.readString(f);
        assertTrue(icerik.contains("\"'=HYPERLINK"));   // başına ' eklendi → Excel formül olarak çalıştırmaz
        assertTrue(icerik.contains("\"Normal\""));
    }

    // ---------- Kalıcı sepet ----------
    @Test void sepetCikisSonrasiKorunurSatilanKoltukTemizlenir() throws Exception {
        Musteri m = yeniMusteri(), baskasi = yeniMusteri();
        Koltuk k1 = bosStandartKoltuk();
        SepetDeposu.al(m.getId()).biletEkle(new StandartBilet(etkinlik, k1));
        assertEquals(1, SepetDeposu.al(m.getId()).getBiletler().size());   // tekrar girişte sepet duruyor
        SatisYoneticisi.getInstance().satinAl(baskasi, sepet(k1), onayliKart("4242424242424242", "100"));   // koltuğu başkası aldı
        assertTrue(SepetDeposu.al(m.getId()).isBos());                       // bayat bilet temizlendi
        assertEquals(1, SepetDeposu.sonTemizlenen());
    }

    // ---------- Yaş sınırı ----------
    @Test void yasSiniriKontrolEdilir() throws Exception {
        Salon salon = new Salon("Yas Salonu", 5, 5, 1, 0, SalonDuzeni.KLASIK);
        Etkinlik onSekiz = new StandUp("Gece Gosterisi", LocalDateTime.now().plusDays(30), salon, "test", 18,
                new Sanatci("Test", "Sanatci", 30, "test", Tur.KOMEDYEN));
        onSekiz.setPrice(new BigDecimal("100"));
        EtkinlikKatalogu.getInstance().add(onSekiz);
        Koltuk k = salon.getKoltuks().stream().filter(x -> !x.isVip()).findFirst().orElseThrow();

        Musteri genc = yeniMusteri();
        YasKontrolu.kaydet(genc.getId(), java.time.LocalDate.now().minusYears(16));
        Sepet s1 = new Sepet();
        s1.biletEkle(new StandartBilet(onSekiz, k));
        assertThrows(exception.BiletSistemiException.class,
                () -> SatisYoneticisi.getInstance().satinAl(genc, s1, new HesapOdeme(genc)));

        Musteri bilinmeyen = yeniMusteri();   // doğum tarihi girilmemiş
        Sepet s2 = new Sepet();
        s2.biletEkle(new StandartBilet(onSekiz, k));
        assertThrows(exception.BiletSistemiException.class,
                () -> SatisYoneticisi.getInstance().satinAl(bilinmeyen, s2, new HesapOdeme(bilinmeyen)));

        Musteri yetiskin = yeniMusteri();
        YasKontrolu.kaydet(yetiskin.getId(), java.time.LocalDate.now().minusYears(25));
        Sepet s3 = new Sepet();
        s3.biletEkle(new StandartBilet(onSekiz, k));
        SatisYoneticisi.getInstance().satinAl(yetiskin, s3, new HesapOdeme(yetiskin));
        assertTrue(onSekiz.isDolu(k));
    }
    @Test void gelecekDogumTarihiReddedilir() {
        assertThrows(IllegalArgumentException.class, () -> YasKontrolu.dogrula(java.time.LocalDate.now().plusDays(1)));
    }

    // ---------- Kupon oluşturma ----------
    @Test void adminKuponOlusturur() throws Exception {
        Kullanici admin = new Admin("kuponadmin", "pbkdf2$1$AA==$AA==", "Kupon", "Admin",
                "10000000146", "5320000001", "kupon@ornek.com");
        IndirimKuponu k = KuponServisi.olustur("bahar20", 20, java.time.LocalDate.now().plusDays(10), 5, admin);
        assertEquals("BAHAR20", k.getKod());
        assertThrows(IllegalArgumentException.class,
                () -> KuponServisi.olustur("BAHAR20", 20, java.time.LocalDate.now().plusDays(10), 5, admin));   // aynı kod
        assertThrows(IllegalArgumentException.class,
                () -> KuponServisi.olustur("COKFAZLA", 95, java.time.LocalDate.now().plusDays(10), 5, admin));  // > %90
        assertThrows(SecurityException.class,
                () -> KuponServisi.olustur("MUSTERI1", 10, java.time.LocalDate.now().plusDays(10), 5, yeniMusteri()));
        Musteri m = yeniMusteri();
        Fatura f = SatisYoneticisi.getInstance().satinAl(m, sepet(bosStandartKoltuk()),
                new HesapOdeme(m), "BAHAR20");
        assertEquals(0, new BigDecimal("80.00").compareTo(f.getToplam()));
    }

    // ---------- QR bilet ve kapı kontrolü ----------
    private static Kullanici gorevli() {
        return new Admin("kapigorevli", "pbkdf2$1$AA==$AA==", "Kapi", "Gorevli", "10000000146", "5320000002", "kapi@ornek.com");
    }

    @Test void qrUretilipOkunabilir() {
        boolean[][] m = kapi.QrKod.uret("BLTX1:deneme:abc", 200);
        int w = m[0].length, h = m.length;
        int[] piksel = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) piksel[y * w + x] = m[y][x] ? 0xFF000000 : 0xFFFFFFFF;
        assertEquals("BLTX1:deneme:abc", kapi.QrKod.oku(piksel, w, h));
    }

    @Test void kapidaGecerliSonraKullanilmis() throws Exception {
        Musteri m = yeniMusteri();
        SatisYoneticisi.getInstance().satinAl(m, sepet(bosStandartKoltuk()), new HesapOdeme(m));
        Bilet b = m.getBiletler().get(0);
        String qr = kapi.BiletImzasi.qrIcerigi(b);
        assertEquals(kapi.KapiKontrolu.Durum.GECERLI, kapi.KapiKontrolu.okut(qr, gorevli(), etkinlik).durum());
        assertEquals(kapi.KapiKontrolu.Durum.KULLANILMIS, kapi.KapiKontrolu.okut(qr, gorevli(), etkinlik).durum());   // replay
        // kullanılmış bilet iade edilemez
        assertThrows(IadeReddedildiException.class, () -> SatisYoneticisi.getInstance().iadeEt(m, b));
    }

    @Test void kisaKodlaGiris() throws Exception {
        Musteri m = yeniMusteri();
        SatisYoneticisi.getInstance().satinAl(m, sepet(bosStandartKoltuk()), new HesapOdeme(m));
        String kod = kapi.BiletImzasi.kisaKod(m.getBiletler().get(0));
        assertTrue(kod.matches("BX-[A-Z0-9]{5}-[A-Z0-9]{5}"));
        assertEquals(kapi.KapiKontrolu.Durum.GECERLI, kapi.KapiKontrolu.okut(kod.toLowerCase(), gorevli(), etkinlik).durum());
    }

    @Test void sahteQrReddedilir() throws Exception {
        Musteri m = yeniMusteri();
        SatisYoneticisi.getInstance().satinAl(m, sepet(bosStandartKoltuk()), new HesapOdeme(m));
        String qr = kapi.BiletImzasi.qrIcerigi(m.getBiletler().get(0));
        String sahte = qr.substring(0, qr.length() - 3) + (qr.endsWith("AAA") ? "BBB" : "AAA");   // imzanın sonu değişti
        assertEquals(kapi.KapiKontrolu.Durum.SAHTE, kapi.KapiKontrolu.okut(sahte, gorevli(), etkinlik).durum());
        assertEquals(kapi.KapiKontrolu.Durum.SAHTE, kapi.KapiKontrolu.okut("BX-AAAAA-AAAAA", gorevli(), etkinlik).durum());
        assertThrows(SecurityException.class, () -> kapi.KapiKontrolu.okut(qr, m, etkinlik));   // müşteri kapı görevlisi değil
    }

    @Test void iadeEdilmisBiletKapidanGecemez() throws Exception {
        Musteri m = yeniMusteri();
        SatisYoneticisi.getInstance().satinAl(m, sepet(bosStandartKoltuk()), new HesapOdeme(m));
        Bilet b = m.getBiletler().get(0);
        SatisYoneticisi.getInstance().iadeEt(m, b);
        assertEquals(kapi.KapiKontrolu.Durum.IADE_EDILMIS,
                kapi.KapiKontrolu.okut(kapi.BiletImzasi.qrIcerigi(b), gorevli(), etkinlik).durum());
    }

    // ---------- Rol ayrımı, yönetici iadesi, davetiye ----------
    @Test void gorevliHesabiSadeceAdminAcar() {
        Kullanici admin = gorevli();   // ADMIN
        Organizator o = KullaniciDeposu.getInstance().organizatorOlustur(admin, "kapi1", "Kapi2026!x".toCharArray(),
                "Kapi2026!x".toCharArray(), "Kapi", "Gorevli", "23456789138", "5320000003", "kapi1@ornek.com");
        assertEquals(Rol.ORGANIZATOR, o.getRol());
        assertThrows(SecurityException.class, () -> KullaniciDeposu.getInstance().organizatorOlustur(yeniMusteri(), "kapi2",
                "Kapi2026!x".toCharArray(), "Kapi2026!x".toCharArray(), "Kapi", "Iki", "34567891238", "5320000004", "kapi2@ornek.com"));
        // en az yetki: organizatör kişisel verileri göremez, kupon açamaz; kapıyı kontrol edebilir
        assertThrows(SecurityException.class, () -> rapor.RaporServisi.kullanicilar(o));
        assertThrows(SecurityException.class, () -> rapor.RaporServisi.ozet(o));
        assertThrows(SecurityException.class, () -> rapor.RaporServisi.faturalar(o));
        assertThrows(SecurityException.class, () -> SatisYoneticisi.getInstance().etkinlikIptalEt(etkinlik, o));
        assertThrows(SecurityException.class, () -> KuponServisi.olustur("ORG10", 10, java.time.LocalDate.now().plusDays(5), 5, o));
        assertEquals(kapi.KapiKontrolu.Durum.SAHTE, kapi.KapiKontrolu.okut("BX-AAAAA-BBBBB", o, etkinlik).durum());
    }

    @Test void yoneticiIadesiGerekceIsterVe24SaatKuraliniAsar() throws Exception {
        Salon salon = new Salon("Yakin Salon", 5, 5, 1, 0, SalonDuzeni.KLASIK);
        Etkinlik yakin = new Konser("Yakin Konser", LocalDateTime.now().plusHours(3), salon, "test",
                new Sanatci("Test", "Sanatci", 30, "test", Tur.POP), 0);
        yakin.setPrice(new BigDecimal("100"));
        EtkinlikKatalogu.getInstance().add(yakin);
        Musteri m = yeniMusteri();
        Sepet s = new Sepet();
        s.biletEkle(new StandartBilet(yakin, salon.getKoltuks().stream().filter(x -> !x.isVip()).findFirst().orElseThrow()));
        SatisYoneticisi.getInstance().satinAl(m, s, new HesapOdeme(m));
        Bilet b = m.getBiletler().get(0);
        assertThrows(IadeReddedildiException.class, () -> SatisYoneticisi.getInstance().iadeEt(m, b));           // müşteri: 24 saat kuralı
        assertThrows(IadeReddedildiException.class, () -> SatisYoneticisi.getInstance().yoneticiIadesi(b, "kısa", gorevli()));
        assertThrows(SecurityException.class, () -> SatisYoneticisi.getInstance().yoneticiIadesi(b, "Müşteri hastane raporu iletti", m));
        SatisYoneticisi.getInstance().yoneticiIadesi(b, "Müşteri hastane raporu iletti", gorevli());
        assertEquals(RezervasyonDurumu.IADE_EDILDI, b.getDurum());
        assertEquals(0, HesapOdeme.BASLANGIC.compareTo(HesapOdeme.bakiye(m)));
    }

    @Test void davetiyeUcretsizVeRapordaAyriSayilir() throws Exception {
        Kullanici admin = gorevli();
        rapor.RaporServisi.Ozet once = rapor.RaporServisi.ozet(admin);
        Musteri m = yeniMusteri();
        Koltuk k = bosStandartKoltuk();
        assertThrows(SecurityException.class, () -> SatisYoneticisi.getInstance().davetiyeOlustur(etkinlik, k, m, "Basın", m));
        Fatura f = SatisYoneticisi.getInstance().davetiyeOlustur(etkinlik, k, m, "Basın - Örnek Gazetesi", admin);
        assertTrue(f.isDavetiye());
        assertEquals(0, BigDecimal.ZERO.compareTo(f.getToplam()));
        assertTrue(etkinlik.isDolu(k));
        rapor.RaporServisi.Ozet sonra = rapor.RaporServisi.ozet(admin);
        assertEquals(once.davetiye() + 1, sonra.davetiye());
        assertEquals(once.netGelir(), sonra.netGelir());            // gelir değişmedi
        assertEquals(once.satilanBilet(), sonra.satilanBilet());    // satış sayılmadı
        assertEquals(kapi.KapiKontrolu.Durum.GECERLI,
                kapi.KapiKontrolu.okut(kapi.BiletImzasi.qrIcerigi(m.getBiletler().get(0)), admin, etkinlik).durum());
    }

    // ---------- Kişi listesi, kupon silme, örnek satışlar ----------
    @Test void baskaEtkinliginBiletiKapidanGecemezVeKullanilmisSayilmaz() throws Exception {
        Etkinlik diger = new Konser("Diger Konser", LocalDateTime.now().plusDays(3),
                new Salon("Diger Salon", 3, 3, 1, 0, SalonDuzeni.KLASIK), "test",
                new Sanatci("Test", "Sanatci", 30, "test", Tur.POP), 0);
        Musteri m = yeniMusteri();
        SatisYoneticisi.getInstance().satinAl(m, sepet(bosStandartKoltuk()), new HesapOdeme(m));
        String qr = kapi.BiletImzasi.qrIcerigi(m.getBiletler().get(0));
        assertEquals(kapi.KapiKontrolu.Durum.YANLIS_ETKINLIK, kapi.KapiKontrolu.okut(qr, gorevli(), diger).durum());
        assertEquals(kapi.KapiKontrolu.Durum.GECERLI, kapi.KapiKontrolu.okut(qr, gorevli(), etkinlik).durum());
        assertThrows(IllegalArgumentException.class, () -> kapi.KapiKontrolu.okut(qr, gorevli(), null));
    }

    @Test void kisiListesiIadeyiCikarirGirisiGosterir() throws Exception {
        Musteri m = yeniMusteri();
        SatisYoneticisi.getInstance().satinAl(m, sepet(bosStandartKoltuk()), new HesapOdeme(m));
        Bilet b = m.getBiletler().get(0);
        java.util.function.Supplier<java.util.Optional<kapi.KatilimciServisi.Katilimci>> bul = () ->
                kapi.KatilimciServisi.liste(gorevli(), etkinlik).stream().filter(k -> k.bilet() == b).findFirst();
        assertNull(bul.get().orElseThrow().giris());
        SatisYoneticisi.getInstance().iadeEt(m, b);
        assertTrue(bul.get().isEmpty());
        assertThrows(SecurityException.class, () -> kapi.KatilimciServisi.liste(m, etkinlik));
        // liste ile doluluk aynı sayıyı gösterir
        assertEquals(etkinlik.getDoluKoltukSayisi(), kapi.KatilimciServisi.liste(gorevli(), etkinlik).size());
    }

    @Test void kuponuSadeceAdminSiler() throws Exception {
        KuponServisi.olustur("SILINECEK", 10, java.time.LocalDate.now().plusDays(5), 5, gorevli());
        Musteri m = yeniMusteri();
        assertThrows(SecurityException.class, () -> KuponServisi.sil("SILINECEK", m));
        KuponServisi.sil("SILINECEK", gorevli());
        assertThrows(GecersizKuponException.class, () -> KuponServisi.dogrula("SILINECEK", m));
        assertThrows(IllegalArgumentException.class, () -> KuponServisi.sil("SILINECEK", gorevli()));
    }

    @Test void ornekSatislarDolulukIleUyusur() {
        Etkinlik hamlet = new Tiyatro("Hamlet", LocalDateTime.now().plusDays(20),
                new Salon("Moda", 12, 20, 2, 0, SalonDuzeni.AMFI), "test", new Sanatci("Test", "Sanatci", 30, "t", Tur.OYUNCU), 13);
        hamlet.setPrice(new BigDecimal("350"));
        hamlet.doldur("A1"); hamlet.doldur("B2");              // eski sürümden kalan, kişisi olmayan dolu koltuklar
        EtkinlikKatalogu.getInstance().add(hamlet);
        assertTrue(OrnekSatislar.hazirla(false));
        assertEquals(72, hamlet.getDoluKoltukSayisi());
        assertEquals(72, kapi.KatilimciServisi.liste(gorevli(), hamlet).size());
        assertEquals(0, OrnekSatislar.yetimKoltuklariBosalt());
        long ogrenci = kapi.KatilimciServisi.liste(gorevli(), hamlet).stream()
                .filter(k -> k.bilet().getKategori() == BiletKategorisi.OGRENCI).map(kapi.KatilimciServisi.Katilimci::adSoyad).count();
        long kisi = kapi.KatilimciServisi.liste(gorevli(), hamlet).stream()
                .filter(k -> k.bilet().getKategori() == BiletKategorisi.OGRENCI).map(kapi.KatilimciServisi.Katilimci::adSoyad).distinct().count();
        assertEquals(kisi, ogrenci, "örnek kişilerde de etkinlik başına en fazla 1 öğrenci bileti");
        assertFalse(OrnekSatislar.hazirla(false), "ikinci açılışta tekrar üretilmez");
        assertTrue(KullaniciDeposu.getInstance().girisYap("ornek_0", "giris-kapali".toCharArray()).isEmpty());
    }

    // ---------- İndirim kuralları ----------
    private static void ogrenciYap(Musteri m, String eposta) {
        OgrenciOnayi.kodGonder(m, eposta, h -> {});
        OgrenciOnayi.onayla(m, sonKod);
    }
    private static Fatura al(Musteri m, Bilet b, String kupon) throws Exception {
        Sepet s = new Sepet();
        s.biletEkle(b);
        return SatisYoneticisi.getInstance().satinAl(m, s, new HesapOdeme(m), kupon);
    }

    @Test void ogrenciIndirimiYalnizcaOnayliHesaba() throws Exception {
        Musteri m = yeniMusteri();
        Koltuk k = bosStandartKoltuk();
        assertThrows(exception.BiletSistemiException.class, () -> al(m, new OgrenciBilet(etkinlik, k), null));
        assertFalse(etkinlik.isDolu(k));
        assertThrows(GecersizKuponException.class, () -> KuponServisi.dogrula("OGRENCI10", m));
        assertThrows(IllegalArgumentException.class, () -> OgrenciOnayi.kodGonder(m, "ali@gmail.com", h -> {}));
        assertThrows(IllegalArgumentException.class, () -> OgrenciOnayi.kodGonder(m, "ali@sahteedu.tr", h -> {}));
        ogrenciYap(m, "ali@okul.edu.tr");
        assertEquals(0, new BigDecimal("50").compareTo(al(m, new OgrenciBilet(etkinlik, k), null).getToplam()));
        assertEquals("OGRENCI10", KuponServisi.dogrula("OGRENCI10", m).getKod());
    }

    @Test void okulAdresiIkinciHesaptaKullanilamaz() {
        ogrenciYap(yeniMusteri(), "tek@okul.edu.tr");
        Musteri b = yeniMusteri();
        assertThrows(IllegalArgumentException.class, () -> OgrenciOnayi.kodGonder(b, "Tek@okul.edu.tr", h -> {}));
        assertThrows(IllegalArgumentException.class, () -> OgrenciOnayi.kodGonder(b, "tek+2@okul.edu.tr", h -> {}));
    }

    @Test void suresiDolanOgrenciOnayiGecmez() {
        Musteri m = yeniMusteri();
        java.util.Map<String, OgrenciOnayi.Onay> onceki = OgrenciOnayi.tumu();
        OgrenciOnayi.geriYukle(java.util.Map.of(m.getId(), new OgrenciOnayi.Onay("x@okul.edu.tr", java.time.LocalDate.now().minusDays(1))));
        assertFalse(OgrenciOnayi.ogrenciMi(m));
        OgrenciOnayi.geriYukle(onceki);
    }

    @Test void ogrenciEtkinlikBasinaBirBiletAlir() throws Exception {
        Musteri m = yeniMusteri();
        ogrenciYap(m, "sinir@okul.edu.tr");
        java.util.List<Koltuk> bos = etkinlik.getPlace().getKoltuks().stream().filter(k -> !k.isVip() && !etkinlik.isDolu(k)).limit(2).toList();
        Sepet iki = new Sepet();
        for (Koltuk k : bos) iki.biletEkle(new OgrenciBilet(etkinlik, k));
        assertThrows(exception.BiletSistemiException.class, () -> SatisYoneticisi.getInstance().satinAl(m, iki, new HesapOdeme(m)));
        assertFalse(etkinlik.isDolu(bos.get(0)));
        assertEquals(HesapOdeme.BASLANGIC, HesapOdeme.bakiye(m));

        Bilet ilk = al(m, new OgrenciBilet(etkinlik, bos.get(0)), null).getBiletler().get(0);
        assertThrows(exception.BiletSistemiException.class, () -> al(m, new OgrenciBilet(etkinlik, bos.get(1)), null));
        SatisYoneticisi.getInstance().iadeEt(m, ilk);                       // iade edince hakkı geri gelir
        Bilet yeni = al(m, new OgrenciBilet(etkinlik, bos.get(1)), null).getBiletler().get(0);
        assertTrue(kapi.KapiKontrolu.okut(kapi.BiletImzasi.qrIcerigi(yeni), gorevli(), etkinlik).uyari().contains("öğrenci belgesi"));
    }

    @Test void ogrenciBiletiKuponlaBirlesmez() {
        Musteri m = yeniMusteri();
        ogrenciYap(m, "birlesme@okul.edu.tr");
        assertThrows(GecersizKuponException.class, () -> al(m, new OgrenciBilet(etkinlik, bosStandartKoltuk()), "YILBASI25"));
    }

    @Test void hosgeldinYalnizcaIlkAlisveriste() throws Exception {
        Musteri yeni = yeniMusteri(), eski = yeniMusteri();
        assertEquals(0, new BigDecimal("50").compareTo(al(yeni, new StandartBilet(etkinlik, bosStandartKoltuk()), "HOSGELDIN50").getToplam()));
        al(eski, new StandartBilet(etkinlik, bosStandartKoltuk()), null);
        assertThrows(GecersizKuponException.class, () -> al(eski, new StandartBilet(etkinlik, bosStandartKoltuk()), "HOSGELDIN50"));
    }

    @Test void gencKuponuYasVeKapiUyarisi() throws Exception {
        Musteri genc = yeniMusteri(), yetiskin = yeniMusteri(), bilinmeyen = yeniMusteri();
        java.time.LocalDate bugun = java.time.LocalDate.now();
        YasKontrolu.kaydet(genc.getId(), bugun.minusYears(18).plusDays(1));   // yarın 18
        YasKontrolu.kaydet(yetiskin.getId(), bugun.minusYears(18));           // bugün 18
        assertThrows(GecersizKuponException.class, () -> KuponServisi.dogrula("GENC10", yetiskin));
        assertThrows(GecersizKuponException.class, () -> KuponServisi.dogrula("GENC10", bilinmeyen));
        assertThrows(IllegalArgumentException.class, () -> YasKontrolu.kaydet(yetiskin.getId(), bugun.minusYears(15)));

        Fatura f = al(genc, new StandartBilet(etkinlik, bosStandartKoltuk()), "genc10");
        assertEquals(0, new BigDecimal("90").compareTo(f.getToplam()));
        assertNotNull(kapi.KapiKontrolu.okut(kapi.BiletImzasi.qrIcerigi(f.getBiletler().get(0)), gorevli(), etkinlik).uyari());
        Fatura normal = al(yetiskin, new StandartBilet(etkinlik, bosStandartKoltuk()), null);
        assertNull(kapi.KapiKontrolu.okut(kapi.BiletImzasi.qrIcerigi(normal.getBiletler().get(0)), gorevli(), etkinlik).uyari());
    }

    // ---------- Giriş koruması ----------
    @Test void ucHataliGiristeKilit() {
        String ad = "kilittest";
        assertTrue(GirisKorumasi.hataliGiris(ad).isEmpty());
        assertTrue(GirisKorumasi.hataliGiris(ad).isEmpty());
        assertTrue(GirisKorumasi.hataliGiris(ad).isPresent());
        assertTrue(GirisKorumasi.kalanKilit("KILITTEST").isPresent());   // büyük/küçük harf aynı hesap
    }
}
