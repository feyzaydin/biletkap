package com.biletix.biletix;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import model.Koltuk;
import model.Salon;
import model.SalonDuzeni;

import java.util.function.Function;

/**
 * Bir salonun koltuk planını salonun düzenine göre çizer (Klasik, Orta koridorlu, Amfi, Arena).
 * Yalnızca yerleşimle ilgilenir: koltuk düğümlerini (renk, tıklama) çağıran taraf oluşturur.
 * Tüm parçalar önce orta noktalarına göre yerleştirilir, en sonda çizim sol üst köşeye kaydırılır.
 */
final class SalonCizimi {

    static final double KOLTUK = 22;                  // koltuk kutusunun kenarı (tema.css .koltuk ile aynı)
    static final double ADIM = KOLTUK + 4;            // yan yana iki koltuğun merkezleri arası
    static final double SIRA_ADIMI = KOLTUK + 6;      // ardışık iki sıranın merkezleri arası
    static final double VIP_BOSLUK = 10;              // VIP sıralar ile diğerleri arasındaki ek boşluk
    static final double KORIDOR = 30;                 // orta koridor genişliği
    static final double KENAR = 16;                   // çizimin çevresindeki boşluk

    private final Salon salon;
    private final Function<Koltuk, Node> koltukDugumu;
    private final Pane pano = new Pane();
    private final int siraSayisi, koltukSayisi, vipSira;

    private SalonCizimi(Salon salon, Function<Koltuk, Node> koltukDugumu) {
        this.salon = salon;
        this.koltukDugumu = koltukDugumu;
        this.siraSayisi = salon.getLine_number();
        this.koltukSayisi = salon.getSeats_per_line();
        this.vipSira = salon.getVipline_number();
    }

    /** Salonu kendi düzenine göre çizer; koltukDugumu her koltuk için gösterilecek düğümü (22×22) döndürmelidir. */
    static Pane ciz(Salon salon, Function<Koltuk, Node> koltukDugumu) {
        SalonCizimi c = new SalonCizimi(salon, koltukDugumu);
        SalonDuzeni duzen = salon.getDuzen() == null ? SalonDuzeni.KLASIK : salon.getDuzen();
        switch (duzen) {
            case KLASIK         -> c.duzSiralar(0);
            case ORTA_KORIDORLU -> c.duzSiralar(KORIDOR);
            case AMFI           -> c.amfi();
            case ARENA          -> c.arena();
        }
        c.soluUsteKaydir();
        return c.pano;
    }

    // ================= Düzenler =================

    /** Klasik ve orta koridorlu: sahne üstte, sıralar düz. koridor > 0 ise sıralar ortadan ikiye bölünür. */
    private void duzSiralar(double koridor) {
        int solYari = (koltukSayisi + 1) / 2;
        double genislik = (koltukSayisi - 1) * ADIM + koridor + KOLTUK;

        double y = 18;
        kutu(etiket("SAHNE", "sahne"), genislik / 2, y, Math.max(genislik * 0.6, 120), 36);
        y += 18 + 22;
        if (salon.getStanding_capacity() > 0) {
            kutu(ayaktaAlani(), genislik / 2, y + 22, genislik, 44);
            y += 44 + 18;
        }
        double ilkSira = y + KOLTUK / 2;

        for (Koltuk k : salon.getKoltuks()) {
            int sira = k.getLine() - 'A';
            int no = k.getNumber();
            double x = KOLTUK / 2 + (no - 1) * ADIM + (no > solYari ? koridor : 0);
            koltuk(k, x, ilkSira + siraMesafesi(sira));
        }
        for (int i = 0; i < siraSayisi; i++) {
            double sy = ilkSira + siraMesafesi(i);
            siraEtiketi(i, -20, sy);
            siraEtiketi(i, genislik + 20, sy);
        }
    }

    /**
     * Amfi: sıralar sahnenin çevresinde iç içe yaylar çizer.
     * Koltuklar her sırada aynı aralıkla dizilir; arka sıraların yarıçapı büyük olduğu için yayları daha düz görünür.
     */
    private void amfi() {
        double enBuyukAci = Math.toRadians(120);
        double r0 = Math.max(koltukSayisi * ADIM / enBuyukAci, 150);
        double ayakta = salon.getStanding_capacity() > 0 ? 56 : 0;
        double onAci = koltukSayisi * ADIM / r0;      // ön sıranın kapladığı açı

        kutu(etiket("SAHNE", "sahne"), 0, 0.35 * r0, Math.min(1.1 * r0, 2 * r0 * Math.sin(onAci / 2) + 40), 36);
        if (ayakta > 0) kutu(ayaktaAlani(), 0, 0.35 * r0 + 52, Math.min(1.1 * r0, 260), 36);

        // Koltuk 1 solda olsun: açı büyüdükçe x küçülür (π/2 tam aşağı)
        for (Koltuk k : salon.getKoltuks()) {
            double r = r0 + ayakta + siraMesafesi(k.getLine() - 'A');
            double a = Math.PI / 2 + ((koltukSayisi + 1) / 2.0 - k.getNumber()) * ADIM / r;
            koltuk(k, r * Math.cos(a), r * Math.sin(a));
        }
        for (int i = 0; i < siraSayisi; i++) {
            double r = r0 + ayakta + siraMesafesi(i);
            double sol = Math.PI / 2 + ((koltukSayisi + 1) / 2.0) * ADIM / r;   // 1 numaralı koltuğun bir adım solu
            double sag = Math.PI - sol;
            siraEtiketi(i, r * Math.cos(sol), r * Math.sin(sol));
            siraEtiketi(i, r * Math.cos(sag), r * Math.sin(sag));
        }
    }

    /**
     * Arena: sahne ortada, sıralar dört yandan çevreler.
     * Sıralar sırayla kuzey, doğu, güney, batıya dağıtılır (A kuzey, B doğu, C güney, D batı, E kuzey...).
     * Böylece öndeki (VIP) sıralar sahneye en yakın halkada kalır.
     * Koltuk numaraları saat yönünde artar.
     */
    private void arena() {
        double s = (koltukSayisi - 1) * ADIM + KOLTUK;   // ortadaki kare alanın kenarı = bir sıranın uzunluğu
        int vipHalka = (vipSira + 3) / 4;

        // Orta alan: varsa ayakta alanı, onun içinde sahne
        if (salon.getStanding_capacity() > 0) kutu(ayaktaAlani(), s / 2, s / 2, s, s);
        Label sahne = etiket("SAHNE", "sahne", "sahne-arena");
        kutu(sahne, s / 2, s / 2, Math.min(Math.max(s * 0.45, 70), s), Math.min(Math.max(s * 0.28, 40), s));

        for (Koltuk k : salon.getKoltuks()) {
            int sira = k.getLine() - 'A';
            double d = halkaMesafesi(sira / 4, vipHalka) + KOLTUK / 2;
            double t = KOLTUK / 2 + (k.getNumber() - 1) * ADIM;   // sıra boyunca konum
            switch (sira % 4) {
                case 0 -> koltuk(k, t, -d);             // kuzey: soldan sağa
                case 1 -> koltuk(k, s + d, t);          // doğu: yukarıdan aşağı
                case 2 -> koltuk(k, s - t, s + d);      // güney: sağdan sola
                default -> koltuk(k, -d, s - t);        // batı: aşağıdan yukarı
            }
        }
        // Sıra harfi her sıranın başına (1 numaralı koltuğun önüne) yazılır; her köşede yalnızca bir yönün harfleri olur
        double once = KOLTUK / 2 - ADIM;
        for (int i = 0; i < siraSayisi; i++) {
            double d = halkaMesafesi(i / 4, vipHalka) + KOLTUK / 2;
            switch (i % 4) {
                case 0 -> siraEtiketi(i, once, -d);
                case 1 -> siraEtiketi(i, s + d, once);
                case 2 -> siraEtiketi(i, s - once, s + d);
                default -> siraEtiketi(i, -d, s - once);
            }
        }
    }

    // ================= Yardımcılar =================

    /** Sıranın ilk sıraya uzaklığı; VIP sıralardan sonra ek boşluk bırakılır. */
    private double siraMesafesi(int sira) {
        return sira * SIRA_ADIMI + (vipSira > 0 && sira >= vipSira ? VIP_BOSLUK : 0);
    }

    private static double halkaMesafesi(int halka, int vipHalka) {
        return 12 + halka * SIRA_ADIMI + (vipHalka > 0 && halka >= vipHalka ? VIP_BOSLUK : 0);
    }

    private void koltuk(Koltuk k, double x, double y) {
        Node n = koltukDugumu.apply(k);
        n.relocate(x - KOLTUK / 2, y - KOLTUK / 2);
        pano.getChildren().add(n);
    }

    private void siraEtiketi(int sira, double x, double y) {
        kutu(etiket(String.valueOf((char) ('A' + sira)), "sira-etiketi"), x, y, KOLTUK, KOLTUK);
    }

    private Label ayaktaAlani() {
        return etiket("AYAKTA ALANI  ·  " + salon.getStanding_capacity() + " kişi", "ayakta-alani");
    }

    /** Bir bölgeyi (sahne, etiket...) orta noktası (x, y) olacak şekilde sabit boyutta yerleştirir. */
    private void kutu(Region r, double x, double y, double genislik, double yukseklik) {
        r.setMinSize(genislik, yukseklik);
        r.setPrefSize(genislik, yukseklik);
        r.setMaxSize(genislik, yukseklik);
        r.relocate(x - genislik / 2, y - yukseklik / 2);
        pano.getChildren().add(r);
    }

    /** Parçalar negatif konumlara taşmış olabilir: hepsini KENAR kadar boşlukla sol üst köşeye kaydır. */
    private void soluUsteKaydir() {
        double minX = pano.getChildren().stream().mapToDouble(Node::getLayoutX).min().orElse(0);
        double minY = pano.getChildren().stream().mapToDouble(Node::getLayoutY).min().orElse(0);
        for (Node n : pano.getChildren()) {
            n.relocate(n.getLayoutX() - minX + KENAR, n.getLayoutY() - minY + KENAR);
        }
        double maxX = 0, maxY = 0;
        for (Node n : pano.getChildren()) {
            double w = n instanceof Region r && r.getPrefWidth() > 0 ? r.getPrefWidth() : KOLTUK;
            double h = n instanceof Region r && r.getPrefHeight() > 0 ? r.getPrefHeight() : KOLTUK;
            maxX = Math.max(maxX, n.getLayoutX() + w);
            maxY = Math.max(maxY, n.getLayoutY() + h);
        }
        pano.setMinSize(maxX + KENAR, maxY + KENAR);
        pano.setPrefSize(maxX + KENAR, maxY + KENAR);
        pano.setMaxSize(maxX + KENAR, maxY + KENAR);
    }

    private static Label etiket(String metin, String... siniflar) {
        Label l = new Label(metin);
        l.getStyleClass().addAll(siniflar);
        return l;
    }
}
