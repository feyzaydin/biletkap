package com.biletix.biletix;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import kapi.KapiKontrolu;
import model.Etkinlik;
import model.Kullanici;

import java.io.File;
import java.util.function.Supplier;

/** Bilet okutma alanı: QR görseli ya da kısa kod. Görevli ekranı ve yönetici penceresi aynı paneli kullanır. */
final class KapiPaneli {
    private static final String TEMEL = "-fx-font-weight: bold; -fx-padding: 18; -fx-background-radius: 10;";

    private KapiPaneli() {}

    /** @param sonra her okutmadan sonra çalışır (ör. katılımcı listesini yenilemek için) */
    static VBox olustur(Window pencere, Kullanici gorevli, Supplier<Etkinlik> etkinlik, Runnable sonra) {
        TextField giris = new TextField();
        giris.setPromptText("QR içeriği ya da kısa kod (ör. BX-7K2PQ-9QXMA)");
        giris.getStyleClass().add("giris");
        HBox.setHgrow(giris, Priority.ALWAYS);
        Label sonuc = new Label("Bileti okutun: QR görselini yükleyin ya da kısa kodu yazın.");
        sonuc.setWrapText(true);
        sonuc.setMaxWidth(Double.MAX_VALUE);
        sonuc.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        notr(sonuc);

        Label uyari = new Label();
        uyari.setWrapText(true);
        uyari.setMaxWidth(Double.MAX_VALUE);
        uyari.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        uyari.setStyle(TEMEL + "-fx-font-size: 16px; -fx-background-color: #FFE9B8; -fx-text-fill: #6B4300;");
        uyari.managedProperty().bind(uyari.visibleProperty());
        uyari.visibleProperty().bind(uyari.textProperty().isNotEmpty());

        java.util.function.Consumer<String> kontrol = metin -> {
            uyari.setText("");
            try {
                kayit.KayitServisi.tazele();   // bilet az önce başka bir bilgisayarda alınmış olabilir
                KapiKontrolu.Sonuc r = KapiKontrolu.okut(metin, gorevli, etkinlik.get());
                String renk = switch (r.durum()) {
                    case GECERLI -> "#1E8E3E";
                    case SAHTE, YANLIS_ETKINLIK -> "#E11D2E";
                    default -> "#E08A00";
                };
                String simge = switch (r.durum()) {
                    case GECERLI -> "✅  ";
                    case SAHTE, YANLIS_ETKINLIK -> "❌  ";
                    default -> "⚠️  ";
                };
                sonuc.setText(simge + r.mesaj());
                sonuc.setStyle(TEMEL + "-fx-font-size: 18px; -fx-background-color: " + renk + "; -fx-text-fill: white;");
                if (r.uyari() != null) uyari.setText("⚠  " + r.uyari());
                sonra.run();
            } catch (SecurityException | IllegalArgumentException ex) {
                sonuc.setText(ex.getMessage());
                notr(sonuc);
            }
            giris.clear();
        };
        Button kontrolEt = Ui.dugme("Kontrol Et", "dugme-kirmizi");
        kontrolEt.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        kontrolEt.setOnAction(e -> kontrol.accept(giris.getText()));
        giris.setOnAction(e -> kontrolEt.fire());
        Button yukle = Ui.dugme("QR Görseli Yükle", "dugme-lacivert");
        yukle.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        yukle.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Görsel", "*.png", "*.jpg", "*.jpeg"));
            File f = fc.showOpenDialog(pencere);
            if (f == null) return;
            String okunan = qrOku(f);
            if (okunan == null) {
                sonuc.setText("QR okunamadı. Görsel net değilse kısa kodu elle yazın.");
                notr(sonuc);
                return;
            }
            kontrol.accept(okunan);
        });
        Label not = Ui.etiket("Geçerli bilet okutulunca \"kullanıldı\" işaretlenir; aynı bilet ikinci kez okutulursa "
                + "ya da başka bir etkinliğe aitse reddedilir.", "ipucu");
        not.setWrapText(true);
        not.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        return new VBox(10, new HBox(10, giris, kontrolEt, yukle), sonuc, uyari, not);
    }

    private static void notr(Label l) {
        l.setStyle(TEMEL + "-fx-font-size: 16px; -fx-background-color: #E8EBF2; -fx-text-fill: #5A6478;");
    }

    private static String qrOku(File f) {
        javafx.scene.image.Image img = new javafx.scene.image.Image(f.toURI().toString());
        int w = (int) img.getWidth(), h = (int) img.getHeight();
        if (img.isError() || w <= 0 || h <= 0) return null;
        int[] piksel = new int[w * h];
        img.getPixelReader().getPixels(0, 0, w, h, javafx.scene.image.PixelFormat.getIntArgbInstance(), piksel, 0, w);
        return kapi.QrKod.oku(piksel, w, h);
    }
}
