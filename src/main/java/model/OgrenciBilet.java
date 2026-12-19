package model;

import java.math.BigDecimal;

/** Öğrenci bileti: temel fiyatın %50'si; VIP olmayan koltuklar için. */
public class OgrenciBilet extends Bilet {
    private static final BigDecimal KATSAYI = new BigDecimal("0.50");

    public OgrenciBilet(Etkinlik etkinlik, Koltuk koltuk) { super(etkinlik, koltuk); }

    @Override protected BigDecimal katsayi() { return KATSAYI; }
    @Override public BiletKategorisi getKategori() { return BiletKategorisi.OGRENCI; }
}
