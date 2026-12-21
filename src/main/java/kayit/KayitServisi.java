package kayit;

import com.biletix.biletix.VeriDeposu;
import guvenlik.GuvenlikLogu;
import model.Etkinlik;
import model.EtkinlikKatalogu;
import model.KullaniciDeposu;
import satis.KuponServisi;
import satis.SepetDeposu;
import satis.SatisYoneticisi;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InvalidClassException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;

/**
 * Uygulama verisini kaydeder ve açılışta geri yükler. Ayar dosyasında veritabanı adresi varsa ortak veritabanı
 * ({@link Veritabani}), yoksa aşağıdaki yerel dosya kullanılır.
 * <p>
 * Dosya: ~/.biletix/veri.bin  —  biçim: "BLTX1" + 32 bayt HMAC-SHA256 imzası + serialize edilmiş veri
 * <p>
 * Üç katmanlı güvenlik:
 * <ol>
 *   <li><b>Bütünlük (HMAC-SHA256):</b> dosya kurcalanırsa (ör. biri rolünü ADMIN yaparsa ya da bileti
 *       bedavaya çevirirse) imza tutmaz ve dosya YÜKLENMEZ. Karşılaştırma sabit zamanlıdır.</li>
 *   <li><b>Deserialization filtresi:</b> imza doğru olsa bile sadece bizim model sınıflarımız ve temel
 *       Java tipleri okunabilir ("izin listesi"); bilinen Java deserialization saldırıları engellenir.</li>
 *   <li><b>Atomik yazma:</b> önce geçici dosyaya yazılır, sonra tek hamlede yerine taşınır. Yazma yarıda
 *       kesilirse (elektrik gitti vb.) eski sağlam dosya bozulmaz.</li>
 * </ol>
 * Bilinen sınır: anahtar aynı bilgisayarda (~/.biletix/anahtar.key, sadece sahibi okuyabilir) duruyor.
 * Bilgisayara tam erişimi olan biri anahtarı da okuyabilir; HMAC, dosyanın yalnız başına
 * değiştirilmesine ve başka yerden kopyalanmış sahte dosyalara karşı korur.
 */
public final class KayitServisi {

    public enum Sonuc { ILK_ACILIS, YUKLENDI, BUTUNLUK_HATASI, OKUNAMADI }

    private static final byte[] SIHIRLI = "BLTX1".getBytes(StandardCharsets.US_ASCII);
    private static final int IMZA_BOYU = 32;

    /** Sadece bu sınıflar okunabilir; geri kalan her şey reddedilir ("!*"). */
    private static final ObjectInputFilter FILTRE = ObjectInputFilter.Config.createFilter(
            "maxdepth=100;maxrefs=5000000;maxbytes=200000000;maxarray=10000000;"
                    + "kayit.VeriPaketi;model.*;satis.*;odeme.*;"
                    + "java.util.*;java.time.*;java.math.*;java.lang.*;!*");

    private KayitServisi() {}

    /** Veri klasörü. Testlerde -Dbiletix.veri=... ile değiştirilebilir. */
    public static Path klasor() {
        String ozel = System.getProperty("biletix.veri");
        return ozel != null ? Path.of(ozel) : Path.of(System.getProperty("user.home"), ".biletix");
    }

    public static Path veriDosyasi() { return klasor().resolve("veri.bin"); }
    private static Path anahtarDosyasi() { return klasor().resolve("anahtar.key"); }

    /** Satış ve iade sonrası otomatik kaydı bağlar. Uygulama açılışında bir kez çağrılır. */
    public static void baslat() {
        SatisYoneticisi.getInstance().setDegisiklikDinleyicisi(KayitServisi::kaydetSessiz);
    }

    // ======================= KAYDET =======================

    /** Okunamayan kayıt dosyası kenara alınamadıysa true: üzerine yazıp eski veriyi yok etmemek için kayıt durur. */
    private static boolean kayitDurduruldu;

    public static synchronized void kaydet() throws IOException {
        if (ortak != null) { ortakKaydet(); return; }
        if (kayitDurduruldu)
            throw new IOException("Eski kayıt dosyası okunamadı ve yedeklenemedi; üzerine yazılmıyor: " + veriDosyasi());
        VeriPaketi paket = topla();

        ByteArrayOutputStream bayt = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bayt)) {
            out.writeObject(paket);
        }
        byte[] veri = bayt.toByteArray();
        byte[] imza = hmac(veri);

        Files.createDirectories(klasor());
        Path gecici = klasor().resolve("veri.bin.tmp");
        Files.write(gecici, birlestir(SIHIRLI, imza, veri));
        sadeceSahibi(gecici);
        try {
            Files.move(gecici, veriDosyasi(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(gecici, veriDosyasi(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Bellekteki bütün veriyi tek pakette toplar. */
    private static VeriPaketi topla() {
        VeriPaketi paket = new VeriPaketi(
                VeriDeposu.getMekanlar(), VeriDeposu.getSanatcilar(),
                EtkinlikKatalogu.getInstance().getEvents(), KullaniciDeposu.getInstance().getKullanicilar(),
                SatisYoneticisi.getInstance().getFaturalar(), KuponServisi.tumKuponlar(),
                SepetDeposu.tumu(), SatisYoneticisi.getInstance().getFaturaSayaci());

        paket.dogumTarihleri.putAll(satis.YasKontrolu.tumu());
        paket.ogrenciOnaylari.putAll(satis.OgrenciOnayi.tumu());
        paket.kullanilanBiletler.putAll(kapi.KapiKontrolu.tumu());
        return paket;
    }

    /** Kaydetme hatası uygulamayı çökertmesin; hata konsola yazılır. */
    public static void kaydetSessiz() {
        try {
            kaydet();
            if (ortak != null) logGonder();
        } catch (IOException | RuntimeException e) {
            System.err.println("[biletix] Veriler kaydedilemedi: " + e.getMessage());
            if (ortak != null) uyar(e.getMessage());
        }
    }

    // ======================= ORTAK VERİTABANI =======================

    private static Veritabani ortak;
    /** Son kayıt çakıştı: bellekteki veri artık geçerli değil, ilk tazelemede baştan yüklenir. */
    private static boolean yenidenYukle;
    private static Runnable yenilenince = () -> {};
    private static java.util.function.Consumer<String> uyariGosterici = m -> {};
    private static String sonUyari;
    private static long sonUyariZamani, beklemeBitisi;

    /** Gizli ayar dosyasındaki mail ayarı; yoksa boş metin. Değer loglanmaz. */
    public static String ayar(String ad) {
        if (!ad.startsWith("mail_")) throw new IllegalArgumentException("Bu ayar dışarıya verilmez.");
        if ("kapali".equals(System.getProperty("biletix.mail"))) return "";   // testler gerçek mail göndermez
        return VeritabaniAyari.deger(ad);
    }

    /** Ayar dosyasında veritabanı adresi var mı? */
    public static boolean ortakAyarli() { return VeritabaniAyari.var(); }
    public static boolean ortakMi() { return ortak != null; }

    /** @param yenilenince veri baştan yüklenince (nesneler değişince) çalışır: oturum yeni nesnelere bağlanır */
    public static void ortakDinleyiciler(Runnable yenilenince, java.util.function.Consumer<String> uyariGosterici) {
        KayitServisi.yenilenince = yenilenince;
        KayitServisi.uyariGosterici = uyariGosterici;
    }

    /**
     * Ortak veritabanını açar. Veritabanı boşsa bu bilgisayardaki kayıtlar bir kez oraya taşınır (yerel dosya silinmez).
     * @return veriler bu açılışta taşındıysa true
     * @throws IOException bağlanılamadı; mesaj kullanıcıya gösterilebilir, bellekteki veri değişmemiştir
     */
    public static synchronized boolean ortakAc() throws IOException {
        Path dosya = VeritabaniAyari.dosya();
        sadeceSahibi(dosya);
        VeritabaniAyari ayar = VeritabaniAyari.oku(dosya);
        String sema = System.getProperty("biletix.sema", "biletix");
        Veritabani v = new Veritabani(ayar, sema);
        boolean ilk = !v.kuruluMu();
        if (ilk) {
            Sonuc s = yukle();
            if (s == Sonuc.BUTUNLUK_HATASI || s == Sonuc.OKUNAMADI)
                throw new IOException("Bu bilgisayardaki kayıt dosyası okunamadı; veritabanına taşınmadı.");
            satis.OrnekSatislar.hazirla(s != Sonuc.YUKLENDI);
            if (ayar.anahtar() == null) v = new Veritabani(ayar.anahtarUret(dosya), sema);
            v.kur(topla(), kapi.BiletImzasi.anahtarMetni());
        } else if (ayar.anahtar() == null) {
            throw new IOException("Ayar dosyasında şifreleme anahtarı yok. Dosyanın tamamını veritabanını kuran kişiden alın.");
        }
        v.yukselt();
        Veritabani.Yuklenen y = v.yukle();
        uygula(y.paket());
        kapi.BiletImzasi.anahtarYukle(y.imzaAnahtari());
        ortak = v;
        yenidenYukle = false;
        v.setBekleyen(KayitServisi::ortakKaydet);
        SatisYoneticisi.getInstance().setOrtakKayit(v);
        guvenlik.GirisKorumasi.setOrtakKilit(v);
        gonderilenLogBoyu = -1;
        return ilk;
    }

    /** Yalnızca testler: ortak kipten çıkar. */
    static synchronized void ortakKapat() {
        ortak = null;
        SatisYoneticisi.getInstance().setOrtakKayit(null);
        guvenlik.GirisKorumasi.setOrtakKilit(null);
    }

    private static void ortakKaydet() throws IOException {
        if (yenidenYukle) return;   // geçersiz veri yazılmaz; önce tazelenecek
        try {
            ortak.kaydet(topla());
        } catch (Veritabani.CakismaException e) {
            yenidenYukle = true;
            throw e;
        }
    }

    /** Kaydeder; olmazsa ekranda gösterilebilir IllegalArgumentException fırlatır ve değişikliği geçersiz sayar (ör. üyelik). */
    public static synchronized void kaydetZorunlu() {
        if (ortak == null) { kaydetSessiz(); return; }
        try {
            ortakKaydet();
        } catch (IOException e) {
            yenidenYukle = true;
            throw new IllegalArgumentException(e.getMessage());
        }
    }

    /**
     * Başka bilgisayarlardaki değişiklikleri alır. Giriş, sekme değiştirme, koltuk seçimi, kapı kontrolü gibi anlarda
     * arayüzden çağrılır. Değişiklik yoksa yalnızca tek kısa sorgu yapılır.
     * @return veri baştan yüklendiyse true: önceden alınmış nesneler (etkinlik, bilet...) artık eskidir
     */
    public static synchronized boolean tazele() {
        if (ortak == null) return false;
        try {
            if (!yenidenYukle) {
                try { ortakKaydet(); } catch (Veritabani.CakismaException e) { uyar(e.getMessage()); }
            }
            if (!yenidenYukle && !ortak.degistiMi()) return false;
            uygula(ortak.yukle().paket());
            yenidenYukle = false;
            yenilenince.run();
            return true;
        } catch (IOException e) {
            uyar(e.getMessage());
            return false;
        }
    }

    /** Birkaç saniyede bir: yönetici panelindeki değişiklikler gibi bekleyenleri yazar. Bağlantı yoksa bir süre denemez. */
    public static synchronized void otomatikKaydet() {
        if (ortak == null || System.nanoTime() - beklemeBitisi < 0) return;
        try {
            logGonder();
            ortakKaydet();
        } catch (IOException e) {
            beklemeBitisi = System.nanoTime() + 30_000_000_000L;
            uyar(e.getMessage());
        }
    }

    // ----------------- Ortak güvenlik kaydı -----------------

    private static long gonderilenLogBoyu = -1;

    /**
     * Bu bilgisayarın güvenlik kaydını (guvenlik.log) ortak veritabanına aktarır. Yerel dosya aynı zamanda bekleme
     * listesidir: bağlantı yokken yazılan satırlar sonraki denemede gider.
     */
    private static void logGonder() throws IOException {
        Path dosya = GuvenlikLogu.dosya();
        long boy = Files.exists(dosya) ? Files.size(dosya) : 0;
        if (boy == gonderilenLogBoyu) return;
        if (!ortak.logGonder(bilgisayarAdi(false), GuvenlikLogu.satirlar())) {
            // Gönderilmiş satırlar yerelde yok: kanıt veritabanında duruyor; bu bilgisayar yeni bir zincirle devam eder.
            bilgisayarAdi(true);
            GuvenlikLogu.kaydet(GuvenlikLogu.Olay.LOG_BUTUNLUK_HATASI, "sistem", "yerel güvenlik kaydı silinmiş ya da değiştirilmiş");
            ortak.logGonder(bilgisayarAdi(false), GuvenlikLogu.satirlar());
        }
        gonderilenLogBoyu = boy;
    }

    /** Kayıtlarda görünen ad: bilgisayarın adı + karışmasın diye rastgele ek. */
    private static String bilgisayarAdi(boolean yenile) throws IOException {
        Path yol = klasor().resolve("bilgisayar.txt");
        if (!yenile && Files.exists(yol)) {
            String ad = Files.readString(yol).strip();
            if (ad.matches("[A-Za-z0-9._-]{1,40}")) return ad;
        }
        String ad;
        try {
            ad = java.net.InetAddress.getLocalHost().getHostName();
        } catch (java.net.UnknownHostException e) {
            ad = "bilgisayar";
        }
        ad = ad.replaceAll("[^A-Za-z0-9._-]", "");
        ad = (ad.length() > 30 ? ad.substring(0, 30) : ad) + "-" + Integer.toHexString(0x1000 + new SecureRandom().nextInt(0xF000));
        Files.createDirectories(klasor());
        Files.writeString(yol, ad);
        return ad;
    }

    /** @param olaylar en yeniden eskiye: "zaman|olay|kim|detay|bilgisayar"; @param bozuk zinciri kopmuş bilgisayarlar */
    public record OrtakLog(java.util.List<String> olaylar, java.util.List<String> bozuk) {}

    /** Bütün bilgisayarların güvenlik kayıtları. Yalnızca ADMIN. */
    public static synchronized OrtakLog ortakGuvenlikKaydi(model.Kullanici isteyen, int azami) throws IOException {
        if (isteyen == null || isteyen.getRol() != model.Rol.ADMIN)
            throw new SecurityException("Güvenlik kayıtlarını yalnızca ADMIN görebilir.");
        logGonder();
        java.util.Map<String, java.util.List<Veritabani.LogSatiri>> gruplar = new java.util.TreeMap<>();
        java.util.List<Veritabani.LogSatiri> hepsi = ortak.logOku();
        for (var s : hepsi) gruplar.computeIfAbsent(s.bilgisayar(), k -> new java.util.ArrayList<>()).add(s);
        java.util.List<String> bozuk = new java.util.ArrayList<>();
        gruplar.forEach((ad, l) -> {
            boolean eksik = l.get(l.size() - 1).satir() != l.size();
            if (eksik || GuvenlikLogu.zincirKontrol(l.stream().map(Veritabani.LogSatiri::metin).toList()) >= 0) bozuk.add(ad);
        });
        // Önce ters çevrilir: aynı saniyedeki olaylarda da sonraki satır üstte görünsün (sıralama kararlıdır).
        return new OrtakLog(hepsi.reversed().stream().map(s -> s.icerik() + "|" + s.bilgisayar())
                .sorted(java.util.Comparator.comparing((String s) -> s.substring(0, Math.min(19, s.length()))).reversed())
                .limit(azami).toList(), bozuk);
    }

    /** Aynı uyarı art arda tekrarlanmaz. */
    private static void uyar(String mesaj) {
        if (mesaj.equals(sonUyari) && System.nanoTime() - sonUyariZamani < 60_000_000_000L) return;
        sonUyari = mesaj;
        sonUyariZamani = System.nanoTime();
        uyariGosterici.accept(mesaj);
    }

    // ======================= YÜKLE =======================

    /**
     * Kayıtlı veriyi yükler. Dosya yoksa (ilk açılış) örnek verilerle devam edilir.
     * İmza tutmazsa dosya YÜKLENMEZ; inceleme için "veri.bin.bozuk-..." adıyla kenara alınır.
     */
    public static synchronized Sonuc yukle() {
        if (!Files.exists(veriDosyasi())) return Sonuc.ILK_ACILIS;
        try {
            byte[] dosya = Files.readAllBytes(veriDosyasi());
            if (dosya.length < SIHIRLI.length + IMZA_BOYU
                    || !Arrays.equals(Arrays.copyOf(dosya, SIHIRLI.length), SIHIRLI))
                return butunlukHatasi("dosya biçimi tanınmadı");

            byte[] imza = Arrays.copyOfRange(dosya, SIHIRLI.length, SIHIRLI.length + IMZA_BOYU);
            byte[] veri = Arrays.copyOfRange(dosya, SIHIRLI.length + IMZA_BOYU, dosya.length);
            // Önce imza: imza tutmayan veri deserialize EDİLMEZ (saldırı yüzeyi hiç açılmaz).
            if (!MessageDigest.isEqual(imza, hmac(veri)))
                return butunlukHatasi("HMAC imzası tutmuyor");

            VeriPaketi p;
            try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(veri))) {
                in.setObjectInputFilter(FILTRE);
                p = (VeriPaketi) in.readObject();
            }
            if (p.surum != VeriPaketi.SURUM) return okunamadi("sürüm " + p.surum);
            uygula(p);
            return Sonuc.YUKLENDI;
        } catch (InvalidClassException e) {
            // Filtrenin reddi = saldırı şüphesi. Sürüm farkı (eski program sürümünün dosyası) ise kurcalama değildir.
            if (String.valueOf(e.getMessage()).contains("REJECTED"))
                return butunlukHatasi("izin verilmeyen sınıf: " + e.getMessage());
            return okunamadi("farklı bir sürüme ait: " + e.getMessage());
        } catch (IOException | ClassNotFoundException | ClassCastException e) {
            return okunamadi(String.valueOf(e.getMessage()));
        }
    }

    private static void uygula(VeriPaketi p) {
        VeriDeposu.getMekanlar().setAll(p.mekanlar);
        VeriDeposu.getSanatcilar().setAll(p.sanatcilar);
        EtkinlikKatalogu katalog = EtkinlikKatalogu.getInstance();
        for (Etkinlik e : katalog.getEvents()) katalog.remove(e);
        for (Etkinlik e : p.etkinlikler) katalog.add(e);
        KullaniciDeposu.getInstance().geriYukle(p.kullanicilar);
        SatisYoneticisi.getInstance().geriYukle(p.faturalar, p.faturaSayaci);
        KuponServisi.geriYukle(p.kuponlar);
        if (!p.gencKuponuTanimli) KuponServisi.gencKuponuEkle();
        satis.OgrenciOnayi.geriYukle(p.ogrenciOnaylari);
        SepetDeposu.geriYukle(p.sepetler == null ? new java.util.HashMap<>() : p.sepetler);
        satis.YasKontrolu.geriYukle(p.dogumTarihleri);
        kapi.KapiKontrolu.geriYukle(p.kullanilanBiletler);
    }

    private static Sonuc butunlukHatasi(String sebep) {
        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.VERI_BUTUNLUK_HATASI, "sistem", sebep);
        kenaraAl("bozuk");
        return Sonuc.BUTUNLUK_HATASI;
    }

    /** Okunamayan dosya silinmez, yedeklenir: önceden bir sonraki kayıt eski verinin üzerine yazıyordu. */
    private static Sonuc okunamadi(String sebep) {
        System.err.println("[biletix] Kayıt dosyası okunamadı (" + sebep + "); yedeklenip örnek verilerle açılıyor.");
        kenaraAl("okunamadi");
        return Sonuc.OKUNAMADI;
    }

    private static void kenaraAl(String ek) {
        String zaman = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        try {
            Files.move(veriDosyasi(), klasor().resolve("veri.bin." + ek + "-" + zaman));
        } catch (IOException e) {
            kayitDurduruldu = true;
            System.err.println("[biletix] Kayıt dosyası yedeklenemedi, bu oturumda kayıt yapılmayacak: " + e.getMessage());
        }
    }

    // ======================= ANAHTAR ve İMZA =======================

    static byte[] hmac(byte[] veri) throws IOException {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(anahtar(), "HmacSHA256"));
            return mac.doFinal(veri);
        } catch (GeneralSecurityException e) {
            throw new IOException("İmza hesaplanamadı", e);
        }
    }

    /** 256 bitlik rastgele anahtar; ilk açılışta SecureRandom ile üretilir, sadece sahibi okuyabilir. */
    private static byte[] anahtar() throws IOException {
        Path yol = anahtarDosyasi();
        if (Files.exists(yol)) {
            byte[] a = Files.readAllBytes(yol);
            if (a.length == 32) return a;
        }
        byte[] yeni = new byte[32];
        new SecureRandom().nextBytes(yeni);
        Files.createDirectories(klasor());
        Files.write(yol, yeni);
        sadeceSahibi(yol);
        return yeni;
    }

    /** Linux/macOS'ta dosya izinlerini 600 yapar (sadece sahibi okur/yazar). Windows'ta atlanır. */
    private static void sadeceSahibi(Path yol) {
        try {
            Files.setPosixFilePermissions(yol, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException | IOException ignored) {
            // POSIX olmayan dosya sistemi
        }
    }

    private static byte[] birlestir(byte[]... parcalar) {
        int boy = 0;
        for (byte[] p : parcalar) boy += p.length;
        byte[] sonuc = new byte[boy];
        int i = 0;
        for (byte[] p : parcalar) {
            System.arraycopy(p, 0, sonuc, i, p.length);
            i += p.length;
        }
        return sonuc;
    }
}
