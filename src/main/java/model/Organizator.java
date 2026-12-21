package model;

/** ORGANIZATOR rolündeki kullanıcı (kapı görevlisi). Yalnızca katılımcı listesini görür ve bilet okutur. */
public class Organizator extends Kullanici {
    public Organizator(String kullaniciAdi, String sifreHash, String ad, String soyad,
              String tcKimlikNo, String telefon, String eposta) {
        super(kullaniciAdi, sifreHash, ad, soyad, tcKimlikNo, telefon, eposta);
    }

    @Override public Rol getRol() { return Rol.ORGANIZATOR; }
}
