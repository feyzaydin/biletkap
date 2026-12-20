package model;

import guvenlik.SifreHasher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Kayıtlı kullanıcılar: kayıt ve giriş işlemleri (Singleton).
 * <ul>
 *   <li>Kullanıcı adı, e-posta, TC ve telefon benzersizdir.</li>
 *   <li>Giriş hatasında "kullanıcı yok" ile "şifre yanlış" ayırt edilmez (kullanıcı adı tahminini önler).</li>
 *   <li>Şifreler {@code char[]} olarak alınır ve işlemden sonra bellekte sıfırlanır.</li>
 *   <li>Kayıt ekranından yalnızca MUSTERI oluşturulur; ADMIN/ORGANIZATOR rolü dışarıdan seçilemez.</li>
 * </ul>
 * Dosyaya kaydetme 3. Kişi'nin VeriDeposu'nun işidir; model Serializable olduğu için doğrudan eklenebilir.
 */
public final class KullaniciDeposu {
    private static KullaniciDeposu instance;
    private final ArrayList<Kullanici> kullanicilar = new ArrayList<>();

    private KullaniciDeposu() {}

    public static synchronized KullaniciDeposu getInstance() {
        if (instance == null) instance = new KullaniciDeposu();
        return instance;
    }

    public synchronized List<Kullanici> getKullanicilar() { return List.copyOf(kullanicilar); }

    /** Yeni müşteri kaydı. Hata durumunda kullanıcıya gösterilebilir mesajla IllegalArgumentException fırlatır. */
    public synchronized Musteri musteriKaydet(String kullaniciAdi, char[] sifre, char[] sifreTekrar, String ad,
                                              String soyad, String tc, String telefon, String eposta) {
        try {
            if (sifre == null || sifre.length == 0) throw new IllegalArgumentException("Şifre boş bırakılamaz.");
            if (!java.util.Arrays.equals(sifre, sifreTekrar)) throw new IllegalArgumentException("Şifreler eşleşmiyor.");
            guvenlik.SifrePolitikasi.kontrol(sifre, kullaniciAdi);   // 3. Kişi: şifre gücü kuralı
            // Önce tüm alanlar doğrulanır, sonra (pahalı) hash hesaplanır.
            String kAdi = Dogrulayici.kullaniciAdi(kullaniciAdi);
            Dogrulayici.isim(ad, "Ad");
            Dogrulayici.isim(soyad, "Soyad");
            String tcNo = Dogrulayici.tcKimlikNo(tc);
            String tel = Dogrulayici.telefon(telefon);
            String mail = Dogrulayici.eposta(eposta);
            benzersizMi(kAdi, tcNo, tel, mail);
            Musteri m = new Musteri(kAdi, SifreHasher.hashle(sifre), ad, soyad, tcNo, tel, mail);
            kullanicilar.add(m);
            return m;
        } finally {
            SifreHasher.temizle(sifre);
            SifreHasher.temizle(sifreTekrar);
        }
    }

    /**
     * 3. Kişi ekledi: ADMIN, kapı görevlisi / organizatör hesabı açar. Kayıt ekranı sadece müşteri açabildiği için
     * (kimse kendini yönetici yapamasın) personel hesapları yalnızca buradan, yalnızca ADMIN tarafından açılır.
     * Şifre politikası ve tüm doğrulamalar müşteri kaydıyla aynıdır; işlem güvenlik loguna yazılır.
     */
    public synchronized Organizator organizatorOlustur(Kullanici yapan, String kullaniciAdi, char[] sifre, char[] sifreTekrar,
                                                     String ad, String soyad, String tc, String telefon, String eposta) {
        try {
            if (yapan == null || yapan.getRol() != Rol.ADMIN)
                throw new SecurityException("Personel hesabını yalnızca ADMIN açabilir.");
            if (sifre == null || sifre.length == 0) throw new IllegalArgumentException("Şifre boş bırakılamaz.");
            if (!java.util.Arrays.equals(sifre, sifreTekrar)) throw new IllegalArgumentException("Şifreler eşleşmiyor.");
            guvenlik.SifrePolitikasi.kontrol(sifre, kullaniciAdi);
            String kAdi = Dogrulayici.kullaniciAdi(kullaniciAdi);
            Dogrulayici.isim(ad, "Ad");
            Dogrulayici.isim(soyad, "Soyad");
            String tcNo = Dogrulayici.tcKimlikNo(tc);
            String tel = Dogrulayici.telefon(telefon);
            String mail = Dogrulayici.eposta(eposta);
            benzersizMi(kAdi, tcNo, tel, mail);
            Organizator o = new Organizator(kAdi, SifreHasher.hashle(sifre), ad, soyad, tcNo, tel, mail);
            kullanicilar.add(o);
            guvenlik.GuvenlikLogu.kaydet(guvenlik.GuvenlikLogu.Olay.PERSONEL_HESABI_ACILDI, yapan.getKullaniciAdi(), kAdi);
            return o;
        } finally {
            SifreHasher.temizle(sifre);
            SifreHasher.temizle(sifreTekrar);
        }
    }

    /** Yönetici/organizatör hesaplarını eklemek için (yalnızca uygulama içi, ekrandan erişilemez). */
    synchronized void ekle(Kullanici k) {
        benzersizMi(k.getKullaniciAdi(), k.getTcKimlikNo(), k.getTelefon(), k.getEposta());
        kullanicilar.add(k);
    }

    /** Başarılı girişte kullanıcıyı, aksi halde boş döner. Şifre dizisi her durumda sıfırlanır. */
    public Optional<Kullanici> girisYap(String kullaniciAdi, char[] sifre) {
        try {
            if (kullaniciAdi == null || sifre == null) return Optional.empty();
            Optional<Kullanici> k = bul(kullaniciAdi.strip());
            // Kullanıcı yoksa da hash hesaplanır: yanıt süresinden kullanıcı adının varlığı anlaşılamaz.
            String hash = k.map(Kullanici::getSifreHash).orElse(SAHTE_HASH);
            boolean dogru = SifreHasher.dogrula(sifre, hash);
            return dogru ? k : Optional.empty();
        } finally {
            SifreHasher.temizle(sifre);
        }
    }

    /**
     * 3. Kişi ekledi: uygulama açılışında kayıt dosyasındaki kullanıcıları geri yükler (KayitServisi).
     * Dosya HMAC ile doğrulandıktan sonra çağrılır; ekranlardan çağrılmaz.
     */
    public synchronized void geriYukle(List<Kullanici> kayitli) {
        kullanicilar.clear();
        kullanicilar.addAll(kayitli);
    }

    public synchronized Optional<Kullanici> bul(String kullaniciAdi) {
        return kullanicilar.stream().filter(k -> k.getKullaniciAdi().equalsIgnoreCase(kullaniciAdi)).findFirst();
    }

    private void benzersizMi(String kAdi, String tc, String tel, String mail) {
        for (Kullanici k : kullanicilar) {
            if (k.getKullaniciAdi().toLowerCase(Locale.ROOT).equals(kAdi.toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException("Bu kullanıcı adı alınmış.");
            if (k.getEposta().equals(mail)) throw new IllegalArgumentException("Bu e-posta ile kayıtlı bir hesap var.");
            if (k.getTcKimlikNo().equals(tc)) throw new IllegalArgumentException("Bu TC Kimlik No ile kayıtlı bir hesap var.");
            if (k.getTelefon().equals(tel)) throw new IllegalArgumentException("Bu telefon numarası ile kayıtlı bir hesap var.");
        }
    }

    /**
     * Hiç yönetici yoksa "admin" hesabını rastgele, güçlü bir şifreyle oluşturur ve şifreyi döner
     * (koda gömülü sabit şifre yoktur). Yönetici zaten varsa boş döner.
     */
    public synchronized Optional<String> ilkYoneticiyiHazirla() {
        if (kullanicilar.stream().anyMatch(k -> k.getRol() == Rol.ADMIN)) return Optional.empty();
        String harfler = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
        java.security.SecureRandom r = new java.security.SecureRandom();
        char[] sifre = new char[16];
        for (int i = 0; i < sifre.length; i++) sifre[i] = harfler.charAt(r.nextInt(harfler.length()));
        String metin = new String(sifre);
        // Örnek (gerçek olmayan) kişisel veriler; TC algoritmaya uygun bir test numarasıdır.
        ekle(new Admin("admin", SifreHasher.hashle(sifre), "Sistem", "Yoneticisi",
                "10000000146", "5000000000", "admin@biletix.local"));
        SifreHasher.temizle(sifre);
        return Optional.of(metin);
    }

    private static final String SAHTE_HASH = SifreHasher.hashle("sahte-sifre-zamanlama".toCharArray());
}
