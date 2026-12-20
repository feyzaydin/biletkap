package com.biletix.biletix;

import bildirim.BildirimServisi;
import exception.OdemeBasarisizException;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import odeme.BankaDogrulamasi;
import odeme.KrediKartiOdeme;

import java.math.BigDecimal;

/**
 * 3D Secure doğrulama penceresi (simülasyon). Gerçekte bu sayfa bankanındır; site müşteriyi buraya yönlendirir.
 * Kurallar (süre, deneme hakkı, tutara bağlılık) BankaDogrulamasi sınıfındadır; bu pencere sadece sorar.
 */
final class BankaDogrulamaEkrani {
    private String sonuc = "Banka doğrulaması iptal edildi, ödeme yapılmadı.";

    private BankaDogrulamaEkrani() {}

    /** @return null ise doğrulama başarılı; değilse kullanıcıya gösterilecek hata mesajı */
    static String dogrula(Window sahip, KrediKartiOdeme kart, BigDecimal tutar) {
        BankaDogrulamaEkrani e = new BankaDogrulamaEkrani();
        try {
            BankaDogrulamasi d = kart.dogrulamaBaslat(tutar);
            e.goster(sahip, kart, d);
        } catch (OdemeBasarisizException ex) {
            return ex.getMessage();
        }
        return e.sonuc;
    }

    private void goster(Window sahip, KrediKartiOdeme kart, BankaDogrulamasi d) {
        Stage p = new Stage();
        Label banka = Ui.etiket("🏦  Örnek Bank · 3D Secure", "kart-baslik");
        Label bilgi = Ui.etiket("İşyeri: Biletix\nTutar: " + Ui.tl(d.getTutar()) + "\nKart: **** **** **** " + kart.getSonDortHane());
        Label kanal = Ui.etiket(BildirimServisi.telegramAktif()
                ? "Telefonunuza (Telegram) gönderilen 6 haneli doğrulama kodunu girin."
                : "Telefonunuza gönderilen 6 haneli doğrulama kodunu girin. (Simülasyon: kod ekranın köşesinde görünür.)", "ipucu");
        kanal.setWrapText(true);

        TextField kod = new TextField();
        kod.setPromptText("● ● ● ● ● ●");
        kod.getStyleClass().add("giris");
        kod.setStyle("-fx-font-size: 22px; -fx-alignment: center;");
        kod.setTextFormatter(new TextFormatter<String>(c -> c.getControlNewText().matches("\\d{0,6}") ? c : null));
        Label sure = Ui.etiket("", "alan-etiketi");
        Label durum = Ui.etiket("", "durum");
        durum.setWrapText(true);

        Timeline sayac = new Timeline(new KeyFrame(Duration.seconds(1), ev -> {
            long s = d.kalanSure().toSeconds();
            sure.setText(String.format("Kalan süre: %d:%02d", s / 60, s % 60));
            if (s <= 0) { sonuc = "Doğrulama kodunun süresi doldu. Ödeme iptal edildi."; p.close(); }
        }));
        sayac.setCycleCount(Timeline.INDEFINITE);
        sayac.play();

        Button onay = Ui.dugme("Onayla", "dugme-kirmizi");
        onay.setDefaultButton(true);
        onay.disableProperty().bind(kod.textProperty().length().lessThan(6));
        onay.setOnAction(ev -> {
            try {
                d.dogrula(kod.getText());
                sonuc = null;   // başarılı
                p.close();
            } catch (OdemeBasarisizException ex) {
                kod.clear();
                if (d.getKalanDeneme() <= 0 || d.kalanSure().isZero()) { sonuc = ex.getMessage(); p.close(); }
                else Ui.durum(durum, ex.getMessage(), "hata");
            }
        });
        Button iptal = Ui.dugme("İptal", "dugme-cerceve");
        iptal.setOnAction(ev -> p.close());

        HBox dugmeler = new HBox(10, sure, Ui.bosluk(), iptal, onay);
        dugmeler.setAlignment(Pos.CENTER_LEFT);
        VBox kart2 = new VBox(12, banka, bilgi, kanal, kod, durum, dugmeler);
        kart2.getStyleClass().add("kart");
        VBox sayfa = new VBox(kart2);
        sayfa.setPadding(new Insets(20));

        BorderPane kok = Ui.temali(new BorderPane(sayfa));
        p.initOwner(sahip);
        p.initModality(Modality.WINDOW_MODAL);
        p.setTitle("Örnek Bank – Güvenli Ödeme Doğrulaması");
        p.setScene(Ui.sahne(kok, 460, 430));
        p.setOnHidden(ev -> sayac.stop());
        p.showAndWait();
    }
}
