package com.biletix.biletix;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import model.Etkinlik;
import model.Koltuk;
import model.Salon;
import model.SalonDuzeni;

import java.util.List;

/**
 * Yönetici için bir etkinliğin koltuk planı.
 * Salon kendi düzenine göre çizilir (bkz. SalonCizimi). Dolu ve boş koltuklar renkle ayrılır.
 * Bir koltuğa tıklamak onu dolu ya da boş yapar (ör. gişe satışı, iptal); değişiklik hemen etkinliğe yazılır.
 */
public final class KoltukPlani {

    private final Etkinlik etkinlik;
    private final Salon salon;
    private final List<Koltuk> koltuklar;

    private final Label lblDolu = etiket("", "istatistik-deger", "kirmizi");
    private final Label lblBos = etiket("", "istatistik-deger");
    private final Label lblVipDolu = etiket("", "istatistik-deger", "lacivert");
    private final Label lblDurum = etiket("Bir koltuğa tıklayarak dolu ya da boş yapabilirsiniz.", "durum");

    private KoltukPlani(Etkinlik etkinlik) {
        this.etkinlik = etkinlik;
        this.salon = etkinlik.getPlace();
        this.koltuklar = salon.getKoltuks();
    }

    public static void ac(Window sahip, Etkinlik etkinlik, String mekanAdi) {
        new KoltukPlani(etkinlik).goster(sahip, mekanAdi);
    }

    private void goster(Window sahip, String mekanAdi) {
        SalonDuzeni duzen = salon.getDuzen() == null ? SalonDuzeni.KLASIK : salon.getDuzen();
        long vip = koltuklar.stream().filter(Koltuk::isVip).count();

        // ----- Başlık
        Region bosluk = new Region();
        HBox.setHgrow(bosluk, Priority.ALWAYS);
        HBox baslik = new HBox(etiket("biletix", "logo"), etiket("●", "logo-nokta"), etiket("Koltuk Planı", "baslik-alt"),
                bosluk, etiket(etkinlik.getName(), "rozet"));
        baslik.setAlignment(Pos.CENTER_LEFT);
        baslik.getStyleClass().add("baslik-cubugu");
        Region serit = new Region();
        serit.getStyleClass().add("serit");

        // ----- İstatistikler
        HBox istatistikler = new HBox(12,
                istatistik(etiket(String.valueOf(koltuklar.size()), "istatistik-deger"), "TOPLAM KOLTUK"),
                istatistik(lblDolu, "DOLU"),
                istatistik(lblBos, "BOŞ"),
                istatistik(lblVipDolu, "VIP DOLU / " + vip),
                istatistik(etiket(String.valueOf(salon.getStanding_capacity()), "istatistik-deger"), "AYAKTA"));
        istatistikler.getChildren().forEach(n -> HBox.setHgrow(n, Priority.ALWAYS));
        sayilariGuncelle();

        // ----- Salon çizimi, yakınlaştırma için bir Group içinde
        Pane cizim = SalonCizimi.ciz(salon, this::koltukDugumu);
        Group grup = new Group(cizim);
        StackPane tutucu = new StackPane(grup);
        tutucu.setAlignment(Pos.CENTER);
        ScrollPane kaydirma = new ScrollPane(tutucu);
        kaydirma.getStyleClass().add("sayfa");
        kaydirma.setPannable(true);
        // Çizim pencereden küçükse ortada dursun, büyükse kaydırılabilsin
        tutucu.minWidthProperty().bind(Bindings.createDoubleBinding(
                () -> kaydirma.getViewportBounds().getWidth(), kaydirma.viewportBoundsProperty()));
        tutucu.minHeightProperty().bind(Bindings.createDoubleBinding(
                () -> kaydirma.getViewportBounds().getHeight(), kaydirma.viewportBoundsProperty()));
        VBox.setVgrow(kaydirma, Priority.ALWAYS);

        Slider yakinlik = new Slider(0.3, 1.6, 1);
        yakinlik.setPrefWidth(160);
        Label yuzde = etiket("", "sayac");
        yuzde.textProperty().bind(Bindings.createStringBinding(
                () -> "%" + Math.round(yakinlik.getValue() * 100), yakinlik.valueProperty()));
        cizim.scaleXProperty().bind(yakinlik.valueProperty());
        cizim.scaleYProperty().bind(yakinlik.valueProperty());

        // ----- Açıklama (lejant) ve yakınlaştırma
        Region bosluk3 = new Region();
        HBox.setHgrow(bosluk3, Priority.ALWAYS);
        HBox lejant = new HBox(16,
                lejantOgesi("Boş", "koltuk"),
                lejantOgesi("Boş VIP", "koltuk", "koltuk-vip"),
                lejantOgesi("Dolu", "koltuk", "koltuk-dolu"),
                lejantOgesi("Dolu VIP", "koltuk", "koltuk-dolu", "koltuk-vip"),
                bosluk3, etiket("Yakınlaştır", "sayac"), yakinlik, yuzde);
        lejant.setAlignment(Pos.CENTER_LEFT);

        // ----- Kart
        HBox kartBaslik = new HBox(8, isaret(),
                etiket(mekanAdi + "  ·  " + salon.getName(), "kart-baslik"),
                etiket(duzen.getAd() + " düzeni", "tur-rozet", "tur-konser"));
        kartBaslik.setAlignment(Pos.CENTER_LEFT);
        VBox kart = new VBox(14, kartBaslik, new Separator(), istatistikler, lejant, kaydirma);
        kart.getStyleClass().add("kart");
        VBox.setVgrow(kart, Priority.ALWAYS);

        // ----- Alt çubuk
        Region bosluk2 = new Region();
        HBox.setHgrow(bosluk2, Priority.ALWAYS);
        Button kapat = new Button("Kapat");
        kapat.getStyleClass().addAll("dugme", "dugme-cerceve");
        kapat.setPrefWidth(110);
        kapat.setCancelButton(true);
        HBox altCubuk = new HBox(lblDurum, bosluk2, kapat);
        altCubuk.setAlignment(Pos.CENTER_LEFT);
        altCubuk.getStyleClass().add("alt-cubuk");

        VBox icerik = new VBox(kart);
        icerik.setPadding(new Insets(20, 24, 20, 24));
        VBox.setVgrow(icerik, Priority.ALWAYS);

        BorderPane kok = new BorderPane(icerik, new VBox(baslik, serit), null, altCubuk, null);
        kok.getStylesheets().add(KoltukPlani.class.getResource("/tema.css").toExternalForm());

        Stage pencere = new Stage();
        pencere.initOwner(sahip);
        pencere.initModality(Modality.WINDOW_MODAL);
        pencere.setTitle("Biletix – Koltuk Planı – " + etkinlik.getName());
        Rectangle2D ekran = Screen.getPrimary().getVisualBounds();
        pencere.setScene(new Scene(kok, Math.min(1200, ekran.getWidth() * 0.9), Math.min(900, ekran.getHeight() * 0.9)));
        kapat.setOnAction(e -> pencere.close());

        // Açılışta büyük salonlar pencereye sığacak kadar küçültülür (en fazla %100)
        pencere.setOnShown(e -> Platform.runLater(() -> {
            double sigan = Math.min(
                    (kaydirma.getViewportBounds().getWidth() - 20) / cizim.getWidth(),
                    (kaydirma.getViewportBounds().getHeight() - 20) / cizim.getHeight());
            yakinlik.setValue(Math.max(yakinlik.getMin(), Math.min(1, sigan)));
        }));
        pencere.showAndWait();
    }

    // ================= Koltuklar =================

    private Label koltukDugumu(Koltuk k) {
        Label l = etiket(String.valueOf(k.getNumber()), "koltuk");
        if (k.isVip()) l.getStyleClass().add("koltuk-vip");
        koltuguBoya(l, k);
        l.setOnMouseClicked(e -> {
            boolean doluydu = etkinlik.isDolu(k);
            if (doluydu) etkinlik.bosalt(k.getKod()); else etkinlik.doldur(k.getKod());
            koltuguBoya(l, k);
            sayilariGuncelle();
            lblDurum.setText(k.getKod() + (k.isVip() ? " (VIP)" : "") + (doluydu ? " boşaltıldı." : " dolu olarak işaretlendi."));
        });
        return l;
    }

    private void koltuguBoya(Label l, Koltuk k) {
        boolean dolu = etkinlik.isDolu(k);
        l.getStyleClass().remove("koltuk-dolu");
        if (dolu) l.getStyleClass().add("koltuk-dolu");
        l.setTooltip(new Tooltip(k.getKod() + (k.isVip() ? " · VIP" : "") + (dolu ? " · Dolu" : " · Boş")
                + "\nTıklayınca " + (dolu ? "boşaltılır" : "dolu yapılır")));
    }

    private void sayilariGuncelle() {
        long dolu = koltuklar.stream().filter(etkinlik::isDolu).count();
        long vipDolu = koltuklar.stream().filter(k -> k.isVip() && etkinlik.isDolu(k)).count();
        lblDolu.setText(String.valueOf(dolu));
        lblBos.setText(String.valueOf(koltuklar.size() - dolu));
        lblVipDolu.setText(String.valueOf(vipDolu));
    }

    // ================= Yardımcılar =================

    private static Label etiket(String metin, String... siniflar) {
        Label l = new Label(metin);
        l.getStyleClass().addAll(siniflar);
        return l;
    }

    private static Region isaret() {
        Region r = new Region();
        r.getStyleClass().addAll("isaret", "isaret-kirmizi");
        return r;
    }

    private static VBox istatistik(Label deger, String ad) {
        VBox kutu = new VBox(deger, etiket(ad, "istatistik-ad"));
        kutu.getStyleClass().add("istatistik");
        kutu.setMaxWidth(Double.MAX_VALUE);
        return kutu;
    }

    private static HBox lejantOgesi(String ad, String... siniflar) {
        HBox h = new HBox(6, etiket("", siniflar), etiket(ad, "sayac"));
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }
}
