package model;

import java.math.BigDecimal;

/** Standart bilet: etkinliğin temel fiyatı. */
public class StandartBilet extends Bilet {
    private static final BigDecimal KATSAYI = new BigDecimal("1.00");

    public StandartBilet(Etkinlik etkinlik, Koltuk koltuk) { super(etkinlik, koltuk); }

    @Override protected BigDecimal katsayi() { return KATSAYI; }
    @Override public BiletKategorisi getKategori() { return BiletKategorisi.STANDART; }
}
