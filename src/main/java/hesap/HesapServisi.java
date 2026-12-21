package hesap;

import bildirim.MailServisi;
import exception.BiletSistemiException;
import guvenlik.GirisKorumasi;
import guvenlik.GuvenlikLogu;
import guvenlik.MailKodu;
import guvenlik.MailKodu.Amac;
import guvenlik.SifreHasher;
import guvenlik.SifrePolitikasi;
import kayit.KayitServisi;
import model.Dogrulayici;
import model.Kullanici;
import model.KullaniciDeposu;
import model.Musteri;
import satis.SatisYoneticisi;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Mail koduyla onaylanan hesap işlemleri: üyelik, şifre yenileme, telefon ve e-posta değiştirme, hesap silme.
 * Hatalar ekranda gösterilebilir mesajla IllegalArgumentException olarak döner.
 * Kod gönderen metodlar, az önce gönderilmiş bir kod varsa yenisini göndermez ve false döner.
 */
public final class HesapServisi {
    private HesapServisi() {}

    // ----------------- Üyelik -----------------

    /** Kod gönderilmeden önce formun tamamı denetlenir; boşuna mail gitmez. Şifre dizilerine dokunmaz. */
    public static void uyelikKontrol(String kullaniciAdi, char[] sifre, char[] tekrar, String tc, String telefon, String eposta) {
        sifreKontrol(sifre, tekrar, kullaniciAdi);
        String ad = Dogrulayici.kullaniciAdi(kullaniciAdi);
        if (ad.equalsIgnoreCase(KullaniciDeposu.YONETICI_ADI) || ad.equalsIgnoreCase(KullaniciDeposu.GOREVLI_ADI)
                || KullaniciDeposu.getInstance().bul(ad).isPresent())
            throw new IllegalArgumentException("Bu kullanıcı adı alınmış.");
        epostaBosMu(Dogrulayici.eposta(eposta), null);
        String tcNo = Dogrulayici.tcKimlikNo(tc);
        if (hepsi().stream().anyMatch(k -> k.getTcKimlikNo().equals(tcNo)))
            throw new IllegalArgumentException("Bu TC Kimlik No ile kayıtlı bir hesap var.");
        telefonBosMu(Dogrulayici.telefon(telefon), null);
    }

    // ----------------- Şifremi unuttum -----------------

    /** Adres kayıtlı değilse de aynı şekilde davranır; kimin üye olduğu buradan öğrenilemez. */
    public static boolean sifreKoduGonder(String eposta, Consumer<String> basarisiz) {
        // Kod ekranda görünseydi, adresi bilen herkes ortak veritabanındaki hesabı ele geçirebilirdi.
        if (KayitServisi.ortakMi() && !MailServisi.aktif())
            throw new IllegalArgumentException("Bu bilgisayarda mail ayarı yok; şifre yenilenemez.");
        String e = Dogrulayici.eposta(eposta);
        KayitServisi.tazele();
        return MailKodu.gonder(Amac.SIFRE, e, musteriBul(e).isPresent(), basarisiz);
    }

    /** @return hesabın kullanıcı adı (unutmuş olabilir). Diziler her durumda sıfırlanır. */
    public static String sifreYenile(String eposta, String kod, char[] yeni, char[] tekrar) {
        try {
            String e = Dogrulayici.eposta(eposta);
            KayitServisi.tazele();
            Optional<Musteri> m = musteriBul(e);
            sifreKontrol(yeni, tekrar, m.map(Kullanici::getKullaniciAdi).orElse(""));
            MailKodu.dogrula(Amac.SIFRE, e, kod);
            Musteri x = m.orElseThrow(() -> new IllegalArgumentException("Kod hatalı."));
            x.sifreHashDegistir(SifreHasher.hashle(yeni));
            KayitServisi.kaydetZorunlu();
            GuvenlikLogu.kaydet(GuvenlikLogu.Olay.SIFRE_YENILENDI, x.getKullaniciAdi(), "mail koduyla");
            MailServisi.bilgi(e, "Biletix şifreniz değişti", "Merhaba " + x.getAd() + ",\nBiletix şifreniz az önce değiştirildi. "
                    + "Bunu siz yapmadıysanız hemen \"Şifremi unuttum\" ile yeni şifre belirleyin.", List.of());
            return x.getKullaniciAdi();
        } finally {
            SifreHasher.temizle(yeni);
            SifreHasher.temizle(tekrar);
        }
    }

    // ----------------- Telefon ve e-posta -----------------

    public static boolean telefonKoduGonder(Musteri m, String yeni, Consumer<String> basarisiz) {
        KayitServisi.tazele();
        Musteri g = guncel(m);
        telefonBosMu(Dogrulayici.telefon(yeni), g);
        return MailKodu.gonder(Amac.TELEFON, g.getEposta(), true, basarisiz);
    }

    public static void telefonDegistir(Musteri m, String yeni, String kod) {
        String tel = Dogrulayici.telefon(yeni);
        KayitServisi.tazele();
        Musteri g = guncel(m);
        telefonBosMu(tel, g);
        MailKodu.dogrula(Amac.TELEFON, g.getEposta(), kod);
        g.telefonDegistir(tel);
        KayitServisi.kaydetZorunlu();
        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.TELEFON_DEGISTI, g.getKullaniciAdi(), "mail koduyla");
    }

    /**
     * Kod YENİ adrese gider (adres gerçekten kişinin mi?). Hesabın sahibi olduğu ise şifreyle kanıtlanır:
     * açık bırakılmış bir ekrandan e-posta değiştirilip hesap ele geçirilemez.
     */
    public static boolean epostaKoduGonder(Musteri m, char[] sifre, String yeni, Consumer<String> basarisiz) {
        try {
            String e = Dogrulayici.eposta(yeni);
            KayitServisi.tazele();
            Musteri g = guncel(m);
            if (GirisKorumasi.kalanKilit(g.getKullaniciAdi()).isPresent())
                throw new IllegalArgumentException("Çok fazla hatalı deneme. Biraz bekleyip tekrar deneyin.");
            if (!SifreHasher.dogrula(sifre, g.getSifreHash())) {
                GirisKorumasi.hataliGiris(g.getKullaniciAdi());
                throw new IllegalArgumentException("Şifreniz hatalı.");
            }
            epostaBosMu(e, g);
            return MailKodu.gonder(Amac.EPOSTA, e, true, basarisiz);
        } finally {
            SifreHasher.temizle(sifre);
        }
    }

    public static void epostaDegistir(Musteri m, String yeni, String kod) {
        String e = Dogrulayici.eposta(yeni);
        KayitServisi.tazele();
        Musteri g = guncel(m);
        epostaBosMu(e, g);
        MailKodu.dogrula(Amac.EPOSTA, e, kod);
        String eski = g.getEposta();
        g.epostaDegistir(e);
        KayitServisi.kaydetZorunlu();
        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.EPOSTA_DEGISTI, g.getKullaniciAdi(), "şifre ve mail koduyla");
        MailServisi.bilgi(eski, "Biletix e-posta adresiniz değişti", "Merhaba " + g.getAd() + ",\nBiletix hesabınızın e-posta adresi "
                + "değiştirildi; bundan sonra mailler yeni adrese gidecek. Bunu siz yapmadıysanız yöneticiye bildirin.", List.of());
    }

    // ----------------- Hesap silme -----------------

    public static boolean silmeKoduGonder(Musteri m, Consumer<String> basarisiz) {
        KayitServisi.tazele();
        Musteri g = guncel(m);
        silinebilirMi(g);
        return MailKodu.gonder(Amac.HESAP_SILME, g.getEposta(), true, basarisiz);
    }

    /**
     * Kişisel bilgiler silinir (ad, TC, telefon, e-posta, doğum tarihi, okul adresi, sepet). Geçmiş satışlar
     * raporlar bozulmasın diye isimsiz kalır; güvenlik kaydındaki kullanıcı adı silinemez.
     */
    public static void hesapSil(Musteri m, String kod) {
        KayitServisi.tazele();
        Musteri g = guncel(m);
        silinebilirMi(g);
        MailKodu.dogrula(Amac.HESAP_SILME, g.getEposta(), kod);
        try {
            SatisYoneticisi.getInstance().musteriyiAnonimlestir(g);
        } catch (BiletSistemiException e) {
            throw new IllegalArgumentException(e.getMessage());
        }
        String id = g.getId();
        KullaniciDeposu depo = KullaniciDeposu.getInstance();
        depo.geriYukle(depo.getKullanicilar().stream().filter(k -> !k.getId().equals(id)).toList());
        satis.YasKontrolu.geriYukle(cikar(satis.YasKontrolu.tumu(), id));
        satis.OgrenciOnayi.geriYukle(cikar(satis.OgrenciOnayi.tumu(), id));
        satis.SepetDeposu.geriYukle(cikar(satis.SepetDeposu.tumu(), id));
        KayitServisi.kaydetSessiz();
        GuvenlikLogu.kaydet(GuvenlikLogu.Olay.HESAP_SILINDI, g.getKullaniciAdi(), "mail koduyla");
        MailServisi.bilgi(g.getEposta(), "Biletix hesabınız silindi", "Merhaba " + g.getAd()
                + ",\nHesabınız ve kişisel bilgileriniz silindi. Geçmiş satış kayıtları isimsiz olarak saklanır.", List.of());
    }

    private static void silinebilirMi(Musteri m) {
        if (SatisYoneticisi.gelecekBiletiVar(m))
            throw new IllegalArgumentException("Yaklaşan etkinliğe biletiniz var. Önce iade edin ya da etkinlikten sonra silin.");
    }

    // ----------------- Yardımcılar -----------------

    private static <T> Map<String, T> cikar(Map<String, T> kopya, String id) {
        kopya.remove(id);
        return kopya;
    }

    private static List<Kullanici> hepsi() { return KullaniciDeposu.getInstance().getKullanicilar(); }

    /** Yalnızca müşteri hesapları: personel şifresini yönetici belirler. */
    private static Optional<Musteri> musteriBul(String eposta) {
        return hepsi().stream().filter(k -> k instanceof Musteri && k.getEposta().equals(eposta)).map(k -> (Musteri) k).findFirst();
    }

    /** Veri bu arada yeniden yüklenmiş olabilir: aynı kişinin güncel nesnesi. */
    private static Musteri guncel(Musteri m) {
        return hepsi().stream().filter(k -> k instanceof Musteri && k.getId().equals(m.getId())).map(k -> (Musteri) k).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Bu hesap artık yok."));
    }

    private static void sifreKontrol(char[] sifre, char[] tekrar, String kullaniciAdi) {
        if (sifre == null || sifre.length == 0) throw new IllegalArgumentException("Şifre boş bırakılamaz.");
        if (!Arrays.equals(sifre, tekrar)) throw new IllegalArgumentException("Şifreler eşleşmiyor.");
        SifrePolitikasi.kontrol(sifre, kullaniciAdi);
    }

    private static void epostaBosMu(String e, Musteri kendisi) {
        for (Kullanici k : hepsi())
            if (k.getEposta().equals(e)) throw new IllegalArgumentException(k == kendisi
                    ? "Bu zaten kayıtlı e-posta adresiniz." : "Bu e-posta ile kayıtlı bir hesap var.");
    }

    private static void telefonBosMu(String tel, Musteri kendisi) {
        for (Kullanici k : hepsi())
            if (k.getTelefon().equals(tel)) throw new IllegalArgumentException(k == kendisi
                    ? "Bu zaten kayıtlı telefon numaranız." : "Bu telefon numarası ile kayıtlı bir hesap var.");
    }
}
