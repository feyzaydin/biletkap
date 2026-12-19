package model;

/** ORGANIZATOR rolündeki kullanıcı. Raporlara ve yönetici paneline erişebilir (ARAYUZLER.md Bölüm 5). */
public class Organizator extends Kullanici {
    public Organizator(String kullaniciAdi, String sifreHash, String ad, String soyad,
              String tcKimlikNo, String telefon, String eposta) {
        super(kullaniciAdi, sifreHash, ad, soyad, tcKimlikNo, telefon, eposta);
    }

    @Override public Rol getRol() { return Rol.ORGANIZATOR; }
}
