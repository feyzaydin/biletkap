package com.biletix.biletix;

import model.Kullanici;
import model.Musteri;
import model.Rol;
import model.Sepet;

/**
 * Oturumdaki kullanıcı ve sepeti. Sözleşmedeki EkranYoneticisi.getOturumdakiKullanici() 3. Kişi'ye aittir;
 * o gelene kadar 2. Kişi ekranları oturumu buradan okur.
 */
public final class Oturum {
    private static Kullanici kullanici;
    private static Sepet sepet = new Sepet();

    private Oturum() {}

    public static Kullanici getKullanici() { return kullanici; }
    public static Sepet getSepet() { return sepet; }

    /** 3. Kişi: müşterinin sepeti SepetDeposu'ndan gelir; çıkış yapınca ya da uygulama kapanınca kaybolmaz. */
    static void ac(Kullanici k) {
        kullanici = k;
        sepet = k instanceof Musteri m ? satis.SepetDeposu.al(m.getId()) : new Sepet();
    }
    /** Ortak veritabanından veri yeniden yüklenince: oturum aynı kişinin yeni nesnesine bağlanır. */
    static void yenidenBagla() {
        if (kullanici == null) return;
        String id = kullanici.getId();
        model.KullaniciDeposu.getInstance().getKullanicilar().stream().filter(k -> k.getId().equals(id)).findFirst()
                .ifPresent(Oturum::ac);
    }
    static void kapat() { kullanici = null; sepet = new Sepet(); }

    /** Yetki kontrolü ekranda değil burada yapılır: yalnızca butonu gizlemek yetmez (Bölüm 5). */
    public static Musteri musteriGerekli() {
        if (kullanici instanceof Musteri m) return m;
        throw new SecurityException("Bu işlem için müşteri olarak giriş yapmalısınız.");
    }

    public static boolean yoneticiMi() {
        return kullanici != null && kullanici.getRol() == Rol.ADMIN;
    }
}
