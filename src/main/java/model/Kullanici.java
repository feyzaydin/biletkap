package model;

import java.io.Serializable;
import java.util.UUID;

/**
 * Tüm kullanıcıların ortak sınıfı (ARAYUZLER.md Bölüm 3).
 * <p>
 * Güvenlik (Bölüm 5): düz metin şifre tutulmaz, yalnızca {@code guvenlik.SifreHasher} ile üretilen hash saklanır.
 * Kişisel veriler (TC, telefon, e-posta) kurucuda {@link Dogrulayici} ile denetlenir; geçersiz veriyle nesne oluşmaz.
 */
public abstract class Kullanici implements Serializable {
    /** Sabit sürüm numarası: sınıfa metod eklemek eski kayıt dosyalarını bozmasın. */
    private static final long serialVersionUID = 4672609115415077418L;
    private String id = UUID.randomUUID().toString();
    private final String kullaniciAdi;
    private String sifreHash;
    private final String ad;
    private final String soyad;
    private final String tcKimlikNo;
    private String telefon;
    private String eposta;

    protected Kullanici(String kullaniciAdi, String sifreHash, String ad, String soyad,
                        String tcKimlikNo, String telefon, String eposta) {
        this.kullaniciAdi = Dogrulayici.kullaniciAdi(kullaniciAdi);
        this.ad = Dogrulayici.isim(ad, "Ad");
        this.soyad = Dogrulayici.isim(soyad, "Soyad");
        this.tcKimlikNo = Dogrulayici.tcKimlikNo(tcKimlikNo);
        this.telefon = Dogrulayici.telefon(telefon);
        this.eposta = Dogrulayici.eposta(eposta);
        if (sifreHash == null || sifreHash.isBlank()) throw new IllegalArgumentException("Şifre bilgisi eksik.");
        this.sifreHash = sifreHash;
    }

    public String getId() { return id; }
    /** Yalnızca veritabanından okurken ve şifre yenilenirken çağrılır: nesne, kayıtlı kimliğiyle geri yüklenir. */
    public void kimligiYukle(String id) { this.id = id; }
    public String getKullaniciAdi() { return kullaniciAdi; }
    public String getAd() { return ad; }
    public String getSoyad() { return soyad; }
    public String getAdSoyad() { return ad + " " + soyad; }
    public String getTcKimlikNo() { return tcKimlikNo; }
    public String getTelefon() { return telefon; }
    public String getEposta() { return eposta; }
    /** Yalnızca HesapServisi çağırır (mail koduyla onaylandıktan sonra). */
    public void telefonDegistir(String yeni) { this.telefon = Dogrulayici.telefon(yeni); }
    /** Yalnızca HesapServisi çağırır (yeni adres kodla onaylandıktan sonra). */
    public void epostaDegistir(String yeni) { this.eposta = Dogrulayici.eposta(yeni); }
    /** Yalnızca HesapServisi çağırır; düz şifre değil, SifreHasher sonucu verilir. */
    public void sifreHashDegistir(String yeniHash) {
        if (yeniHash == null || yeniHash.isBlank()) throw new IllegalArgumentException("Şifre bilgisi eksik.");
        this.sifreHash = yeniHash;
    }

    /** Yalnızca giriş doğrulamasında kullanılır; ekranda gösterilmez. */
    public String getSifreHash() { return sifreHash; }

    /** Ekranda gösterim için maskeli TC: 123******01 */
    public String getTcMaskeli() { return tcKimlikNo.substring(0, 3) + "******" + tcKimlikNo.substring(9); }
    /** Ekranda gösterim için maskeli telefon: 5** *** ** 67 */
    public String getTelefonMaskeli() { return telefon.charAt(0) + "** *** ** " + telefon.substring(8); }

    public abstract Rol getRol();

    /** Hassas alanlar (TC, telefon, hash) log/ekrana yanlışlıkla basılmasın diye toString'e eklenmez. */
    @Override public String toString() { return kullaniciAdi + " (" + getRol() + ")"; }
}
