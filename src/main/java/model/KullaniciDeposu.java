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
            if (kAdi.equalsIgnoreCase(YONETICI_ADI) || kAdi.equalsIgnoreCase(GOREVLI_ADI))
                throw new IllegalArgumentException("Bu kullanıcı adı alınmış.");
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
            // Büyük/küçük harf ayrımı vardır: "Selenay" hesabına "selenay" ile girilemez.
            String ad = kullaniciAdi.strip();
            Optional<Kullanici> k = bul(ad).filter(x -> x.getKullaniciAdi().equals(ad));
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

    // ================= Yönetici ve görevli şifreleri =================

    public static final String YONETICI_ADI = "admin";
    public static final String GOREVLI_ADI = "gorevli";

    private Optional<Kullanici> yonetici() {
        return kullanicilar.stream().filter(k -> k.getRol() == Rol.ADMIN).findFirst();
    }
    private Optional<Kullanici> gorevli() {
        return kullanicilar.stream().filter(k -> k.getRol() == Rol.ORGANIZATOR
                && k.getKullaniciAdi().equals(GOREVLI_ADI)).findFirst();
    }

    public synchronized boolean yoneticiVar() { return yonetici().isPresent(); }

    /** Yönetici ya da görevli hesabının şifresi henüz belirlenmediyse true (ilk açılış). */
    public synchronized boolean personelKurulumuGerekli() { return yonetici().isEmpty() || gorevli().isEmpty(); }

    /**
     * Yöneticinin ve kapı görevlisinin sabit şifresini belirler. Şifre koda gömülmez, terminale yazılmaz;
     * yalnızca hash'i saklanır. Yönetici hesabı zaten varsa mevcut şifresi doğrulanır.
     */
    public synchronized void personelSifreleriniAyarla(char[] mevcut, char[] yonetici, char[] yoneticiTekrar,
                                                       char[] gorevli, char[] gorevliTekrar) {
        try {
            Optional<Kullanici> eskiYonetici = yonetici();
            if (eskiYonetici.isPresent()) {
                String ad = eskiYonetici.get().getKullaniciAdi();
                if (guvenlik.GirisKorumasi.kalanKilit(ad).isPresent())
                    throw new IllegalArgumentException("Çok fazla hatalı deneme. Biraz bekleyip tekrar deneyin.");
                if (!SifreHasher.dogrula(mevcut, eskiYonetici.get().getSifreHash())) {
                    guvenlik.GirisKorumasi.hataliGiris(ad);
                    throw new IllegalArgumentException("Mevcut yönetici şifresi hatalı.");
                }
            }
            sifreKontrol("Yönetici", yonetici, yoneticiTekrar, YONETICI_ADI);
            sifreKontrol("Görevli", gorevli, gorevliTekrar, GOREVLI_ADI);
            if (java.util.Arrays.equals(yonetici, gorevli))
                throw new IllegalArgumentException("Yönetici ve görevli şifresi aynı olamaz.");

            // Kişisel alanlar örnektir (gerçek kişi değil); TC'ler algoritmaya uygun test numaralarıdır.
            Optional<Kullanici> eskiGorevli = gorevli();
            Kullanici g = new Organizator(GOREVLI_ADI, SifreHasher.hashle(gorevli), "Kapı", "Görevlisi",
                    "10000000078", "5000000001", "gorevli@biletix.local");
            Kullanici y = eskiYonetici.map(e -> (Kullanici) new Admin(e.getKullaniciAdi(), SifreHasher.hashle(yonetici),
                            e.getAd(), e.getSoyad(), e.getTcKimlikNo(), e.getTelefon(), e.getEposta()))
                    .orElseGet(() -> new Admin(YONETICI_ADI, SifreHasher.hashle(yonetici), "Sistem", "Yoneticisi",
                            "10000000146", "5000000000", "admin@biletix.local"));
            eskiGorevli.ifPresent(e -> g.kimligiYukle(e.getId()));   // aynı hesap: kimlik değişmez
            eskiYonetici.ifPresent(e -> y.kimligiYukle(e.getId()));
            degistirVeyaEkle(eskiGorevli, g);
            degistirVeyaEkle(eskiYonetici, y);
            guvenlik.GuvenlikLogu.kaydet(guvenlik.GuvenlikLogu.Olay.PERSONEL_SIFRESI_DEGISTI, y.getKullaniciAdi(),
                    "yönetici ve görevli şifresi belirlendi");
        } finally {
            for (char[] c : new char[][]{mevcut, yonetici, yoneticiTekrar, gorevli, gorevliTekrar}) SifreHasher.temizle(c);
        }
    }

    private static void sifreKontrol(String kim, char[] sifre, char[] tekrar, String kullaniciAdi) {
        if (!java.util.Arrays.equals(sifre, tekrar)) throw new IllegalArgumentException(kim + " şifreleri eşleşmiyor.");
        try {
            guvenlik.SifrePolitikasi.kontrol(sifre, kullaniciAdi);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(kim + ": " + e.getMessage());
        }
    }

    private void degistirVeyaEkle(Optional<Kullanici> eski, Kullanici yeni) {
        if (eski.isPresent()) kullanicilar.set(kullanicilar.indexOf(eski.get()), yeni);
        else ekle(yeni);
    }

    /** Örnek satış kayıtlarının müşterileri için (satis.OrnekSatislar). Yalnızca müşteri kabul eder. */
    public synchronized void ornekMusteriEkle(Musteri m) { ekle(m); }

    private static final String SAHTE_HASH = SifreHasher.hashle("sahte-sifre-zamanlama".toCharArray());
}
