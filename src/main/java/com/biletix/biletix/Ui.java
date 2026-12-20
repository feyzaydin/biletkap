package com.biletix.biletix;

import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

/** 2. Kişi ekranlarının ortak küçük yardımcıları (tema.css sınıflarını kullanır). */
final class Ui {
    private Ui() {}

    static final NumberFormat TL = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("tr-TR"));

    static String tl(BigDecimal b) { return TL.format(b); }

    static Label etiket(String metin, String... siniflar) {
        Label l = new Label(metin);
        l.getStyleClass().addAll(siniflar);
        return l;
    }

    static Button dugme(String metin, String... siniflar) {
        Button b = new Button(metin);
        b.getStyleClass().add("dugme");
        b.getStyleClass().addAll(siniflar);
        return b;
    }

    static Region bosluk() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    /** biletix siyah başlık çubuğu + kırmızı şerit. */
    static VBox baslik(String altBaslik, javafx.scene.Node... sag) {
        HBox h = new HBox(etiket("biletix", "logo"), etiket("●", "logo-nokta"), etiket(altBaslik, "baslik-alt"), bosluk());
        h.getChildren().addAll(sag);
        h.setAlignment(Pos.CENTER_LEFT);
        h.getStyleClass().add("baslik-cubugu");
        Region serit = new Region();
        serit.getStyleClass().add("serit");
        return new VBox(h, serit);
    }

    /** Pencere ekrandan büyük olmasın: istenen boyut, ekranın kullanılabilir alanının %95'i ile sınırlanır. */
    static javafx.scene.Scene sahne(Parent kok, double gen, double yuk) {
        javafx.geometry.Rectangle2D e = javafx.stage.Screen.getPrimary().getVisualBounds();
        return new javafx.scene.Scene(kok, Math.min(gen, e.getWidth() * 0.95), Math.min(yuk, e.getHeight() * 0.95));
    }

    /** Pencereyi ekranın ortasına alır (sahne değiştikten sonra eski konum taşabilir). */
    static void ortala(javafx.stage.Stage p) {
        p.sizeToScene();
        p.centerOnScreen();
    }

    static <T extends Parent> T temali(T kok) {
        kok.getStylesheets().add(Ui.class.getResource("/tema.css").toExternalForm());
        kok.getStylesheets().add(Ui.class.getResource("/musteri.css").toExternalForm());
        return kok;
    }

    /** 3. Kişi: tarih seçicileri bilgisayarın dilinden bağımsız olarak gg.aa.yyyy gösterir. */
    static javafx.scene.control.DatePicker tarihSecici(java.time.LocalDate deger) {
        javafx.scene.control.DatePicker dp = new javafx.scene.control.DatePicker(deger);
        java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy");
        dp.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(java.time.LocalDate d) { return d == null ? "" : d.format(f); }
            @Override public java.time.LocalDate fromString(String s) {
                try { return s == null || s.isBlank() ? null : java.time.LocalDate.parse(s.strip(), f); }
                catch (java.time.format.DateTimeParseException e) { return null; }
            }
        });
        dp.setPromptText("gg.aa.yyyy");
        return dp;
    }

    static void durum(Label l, String mesaj, String sinif) {
        l.setText(mesaj);
        l.getStyleClass().removeAll("basari", "hata");
        if (sinif != null) l.getStyleClass().add(sinif);
    }
}
