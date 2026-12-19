package model;

import java.math.BigDecimal;

/** VIP bilet: temel fiyatın %50 fazlası; yalnızca VIP koltuklar için. */
public class VIPBilet extends Bilet {
    private static final BigDecimal KATSAYI = new BigDecimal("1.50");

    public VIPBilet(Etkinlik etkinlik, Koltuk koltuk) { super(etkinlik, koltuk); }

    @Override protected BigDecimal katsayi() { return KATSAYI; }
    @Override public BiletKategorisi getKategori() { return BiletKategorisi.VIP; }
}
