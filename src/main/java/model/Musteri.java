package model;

import java.util.ArrayList;
import java.util.List;

/** Bilet satın alan kullanıcı (ARAYUZLER.md Bölüm 3). */
public class Musteri extends Kullanici {
    private final ArrayList<Bilet> biletler = new ArrayList<>();

    public Musteri(String kullaniciAdi, String sifreHash, String ad, String soyad,
                   String tcKimlikNo, String telefon, String eposta) {
        super(kullaniciAdi, sifreHash, ad, soyad, tcKimlikNo, telefon, eposta);
    }

    @Override public Rol getRol() { return Rol.MUSTERI; }

    /** Değiştirilemez kopya döner; liste dışarıdan değiştirilemez. */
    public List<Bilet> getBiletler() { return List.copyOf(biletler); }

    /** Yalnızca SatisYoneticisi çağırır (ödeme başarılı olduktan sonra). Ekranlar doğrudan çağırmaz: Bölüm 5. */
    public void biletEkle(Bilet b) {
        if (b == null) throw new IllegalArgumentException("Bilet boş olamaz.");
        if (biletler.contains(b)) throw new IllegalStateException("Bu bilet zaten müşteriye eklenmiş.");
        biletler.add(b);
    }
}
