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
 * Uygulama verisini dosyaya kaydeder ve açılışta geri yükler.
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
        if (kayitDurduruldu)
            throw new IOException("Eski kayıt dosyası okunamadı ve yedeklenemedi; üzerine yazılmıyor: " + veriDosyasi());
        VeriPaketi paket = new VeriPaketi(
                VeriDeposu.getMekanlar(), VeriDeposu.getSanatcilar(),
                EtkinlikKatalogu.getInstance().getEvents(), KullaniciDeposu.getInstance().getKullanicilar(),
                SatisYoneticisi.getInstance().getFaturalar(), KuponServisi.tumKuponlar(),
                SepetDeposu.tumu(), SatisYoneticisi.getInstance().getFaturaSayaci());

        paket.dogumTarihleri.putAll(satis.YasKontrolu.tumu());
        paket.ogrenciOnaylari.putAll(satis.OgrenciOnayi.tumu());
        paket.kullanilanBiletler.putAll(kapi.KapiKontrolu.tumu());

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

    /** Kaydetme hatası uygulamayı çökertmesin; hata konsola yazılır. */
    public static void kaydetSessiz() {
        try {
            kaydet();
        } catch (IOException | RuntimeException e) {
            System.err.println("[biletix] Veriler kaydedilemedi: " + e.getMessage());
        }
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
