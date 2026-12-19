package model;

/** ADMIN rolündeki kullanıcı. Raporlara ve yönetici paneline erişebilir (ARAYUZLER.md Bölüm 5). */
public class Admin extends Kullanici {
    public Admin(String kullaniciAdi, String sifreHash, String ad, String soyad,
              String tcKimlikNo, String telefon, String eposta) {
        super(kullaniciAdi, sifreHash, ad, soyad, tcKimlikNo, telefon, eposta);
    }

    @Override public Rol getRol() { return Rol.ADMIN; }
}
