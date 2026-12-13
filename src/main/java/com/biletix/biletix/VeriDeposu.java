package com.biletix.biletix;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import model.*;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Random;

/**
 * Formların ortak kullandığı mekan ve sanatçı listeleri.
 * Mekan Formu'nda kaydedilen mekanlar buraya eklenir; Etkinlik Formu buradan okur.
 * Başlangıçta deneme amaçlı örnek veriler yüklenir.
 */
public final class VeriDeposu {

    private static final ObservableList<Mekan> MEKANLAR = FXCollections.observableArrayList();
    private static final ObservableList<Sanatci> SANATCILAR = FXCollections.observableArrayList();

    static {
        ornekVerileriYukle();
    }

    private VeriDeposu() {}

    public static ObservableList<Mekan> getMekanlar() { return MEKANLAR; }
    public static ObservableList<Sanatci> getSanatcilar() { return SANATCILAR; }

    /** Örnek verilerin yüklendiğinden emin olmak için uygulama başında çağrılır. */
    public static void baslat() { }

    /** Bir salonun hangi mekana ait olduğunu bulur (Etkinlik yalnızca Salon tutar). */
    public static Optional<Mekan> mekanBul(Salon salon) {
        return MEKANLAR.stream().filter(m -> m.getSalons().contains(salon)).findFirst();
    }

    /** yyyyMMdd biçimindeki int tarihi LocalDate'e çevirir. */
    public static LocalDate tarih(int yyyyMMdd) {
        return LocalDate.of(yyyyMMdd / 10000, yyyyMMdd / 100 % 100, yyyyMMdd % 100);
    }

    /** LocalDate'i modelin kullandığı yyyyMMdd int biçimine çevirir. */
    public static int tarihInt(LocalDate t) {
        return t.getYear() * 10000 + t.getMonthValue() * 100 + t.getDayOfMonth();
    }

    private static void ornekVerileriYukle() {
        Mekan sahne = new Mekan("Boğaz Sahnesi", Ilce.BESIKTAS, "Örnek Cad. No:1, Beşiktaş");
        sahne.addSalon(new Salon("Ana Salon", 20, 30, 3, 500, SalonDuzeni.ORTA_KORIDORLU));
        sahne.addSalon(new Salon("Küçük Salon", 8, 15, 1, 0, SalonDuzeni.KLASIK));

        Mekan kadikoy = new Mekan("Moda Kültür Merkezi", Ilce.KADIKOY, "Örnek Sok. No:5, Kadıköy");
        kadikoy.addSalon(new Salon("Salon 1", 12, 20, 2, 0, SalonDuzeni.AMFI));

        Mekan ankara = new Mekan("Başkent Arena", Ilce.CANKAYA, "Örnek Blv. No:10, Çankaya");
        ankara.addSalon(new Salon("Arena", 26, 40, 4, 3000, SalonDuzeni.ARENA));

        Mekan izmir = new Mekan("Kordon Açıkhava", Ilce.KONAK, "Örnek Kordon No:3, Konak");
        izmir.addSalon(new Salon("Açıkhava", 15, 40, 2, 2000, SalonDuzeni.AMFI));

        MEKANLAR.addAll(sahne, kadikoy, ankara, izmir);

        SANATCILAR.addAll(
                new Sanatci("Deniz", "Aras", 29, "Pop şarkıcısı", Tur.POP),
                new Sanatci("Kuzey", "Akın", 34, "Anadolu rock müzisyeni", Tur.ROCK),
                new Sanatci("Rüzgar", "Aydın", 26, "Rap sanatçısı", Tur.RAP),
                new Sanatci("Ece", "Tan", 41, "Caz vokalisti", Tur.JAZZ),
                new Sanatci("Selim", "Uçar", 52, "Klasik piyanist", Tur.PIYANIST),
                new Sanatci("Mert", "Kaya", 38, "Stand-up komedyeni", Tur.KOMEDYEN),
                new Sanatci("Zeynep", "Er", 31, "Stand-up komedyeni", Tur.KOMEDYEN),
                new Sanatci("Ayla", "Demir", 45, "Tiyatro oyuncusu", Tur.OYUNCU),
                new Sanatci("Can", "Yurt", 36, "Tiyatro oyuncusu", Tur.OYUNCU)
        );

        ornekEtkinlikleriYukle();
    }

    private static Sanatci sanatci(String tamAd) {
        return SANATCILAR.stream().filter(s -> s.getName().equals(tamAd)).findFirst().orElseThrow();
    }

    private static void ornekEtkinlikleriYukle() {
        Salon anaSalon = MEKANLAR.get(0).getSalons().get(0);
        Salon kucukSalon = MEKANLAR.get(0).getSalons().get(1);
        Salon moda = MEKANLAR.get(1).getSalons().get(0);
        Salon arena = MEKANLAR.get(2).getSalons().get(0);
        Salon kordon = MEKANLAR.get(3).getSalons().get(0);
        LocalDate bugun = LocalDate.now();

        Konser yaz = new Konser("Yaz Akşamı Konseri", tarihInt(bugun.plusDays(5)), 2100, anaSalon,
                "Sevilen şarkılarla açık hava havasında bir akşam.", sanatci("Deniz Aras"), 0);
        yaz.setPrice(650);

        Tiyatro hamlet = new Tiyatro("Hamlet", tarihInt(bugun.plusDays(2)), 2000, moda,
                "Shakespeare klasiği, yeni bir yorumla.", sanatci("Ayla Demir"), 13);
        hamlet.addArtist(sanatci("Can Yurt"));
        hamlet.setPrice(350);

        StandUp gece = new StandUp("Gece Yarısı Gösterisi", tarihInt(bugun.plusDays(9)), 2030, kucukSalon,
                "Gündelik hayata dair kahkaha dolu bir gösteri.", 18, sanatci("Mert Kaya"));
        gece.setPrice(400);

        Festival kordonFest = new Festival("Kordon Müzik Festivali", tarihInt(bugun.plusDays(20)), 1800, kordon,
                "Üç gün boyunca rock, rap ve caz.", 0, 3);
        kordonFest.addArtist(sanatci("Kuzey Akın"));
        kordonFest.addArtist(sanatci("Rüzgar Aydın"));
        kordonFest.addArtist(sanatci("Ece Tan"));
        kordonFest.addSponsor("Örnek Banka");
        kordonFest.addSponsor("Örnek İçecek");
        kordonFest.setPrice(900);

        Konser piyano = new Konser("Piyano Resitali", tarihInt(bugun.plusDays(14)), 1930, arena,
                "Klasik eserlerden oluşan bir resital.", sanatci("Selim Uçar"), 7);
        piyano.setPrice(500);

        StandUp zeynep = new StandUp("Tek Kişilik Gösteri", tarihInt(bugun.plusDays(30)), 2100, moda,
                "Zeynep Er'in yeni gösterisi.", 16, sanatci("Zeynep Er"));
        zeynep.setPrice(300);

        EtkinlikKatalogu katalog = EtkinlikKatalogu.getInstance();
        for (Etkinlik e : new Etkinlik[]{yaz, hamlet, gece, kordonFest, piyano, zeynep}) katalog.add(e);

        // Koltuk planında görünsün diye her etkinlikte farklı oranda koltuk dolu olsun
        Random r = new Random(42);
        Etkinlik[] etkinlikler = {yaz, hamlet, gece, kordonFest, piyano, zeynep};
        double[] oranlar      = {0.35, 0.60, 0.20, 0.50, 0.10, 0.30};
        for (int i = 0; i < etkinlikler.length; i++) {
            for (Koltuk k : etkinlikler[i].getPlace().getKoltuks()) {
                if (r.nextDouble() < oranlar[i]) etkinlikler[i].doldur(k.getKod());
            }
        }
    }
}
