package com.biletix.biletix;

import bildirim.MailServisi;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.function.Consumer;

/** Maile gelen 6 haneli kodu soran pencere. */
final class KodEkrani {
    /** Kodu gönderir; az önce gönderildiyse false döner. Gönderilemezse verilen işlev mesajla (arka plandan) çağrılır. */
    interface Gonderici { boolean gonder(Consumer<String> basarisiz); }

    private KodEkrani() {}

    /**
     * Kodu gönderir ve sorar. {@code onayla} girilen kodla çağrılır; IllegalArgumentException atarsa pencere açık kalır.
     * @return işlem tamamlandıysa true
     * @throws IllegalArgumentException kod hiç gönderilemedi (ör. adres kullanımda); pencere açılmaz
     */
    static boolean sor(Window sahip, String baslik, String eposta, Gonderici g, Consumer<String> onayla) {
        TextField kod = new TextField();
        kod.setPromptText("6 haneli kod");
        kod.getStyleClass().add("giris");
        kod.setStyle("-fx-font-size: 20px; -fx-alignment: center;");
        kod.setTextFormatter(new TextFormatter<>(GirisEkrani.sadeceRakam(6)));
        Label durum = Ui.etiket("", "durum");
        durum.setWrapText(true);
        durum.setMaxWidth(400);
        durum.setMinHeight(38);
        Button yeniden = Ui.dugme("Kodu Yeniden Gönder", "dugme-cerceve", "dugme-kucuk");
        yeniden.setStyle("-fx-text-fill: #1B2A5E; -fx-border-color: #1B2A5E;");
        Label not = Ui.etiket(MailServisi.aktif() ? "Kod 10 dakika geçerlidir. Gelmediyse spam klasörüne de bakın."
                : "Bu bilgisayarda mail ayarı yok: kod ekranın köşesinde görünür.", "ipucu");
        not.setWrapText(true);
        not.setMaxWidth(400);

        Consumer<String> basarisiz = m -> Platform.runLater(() -> Ui.durum(durum, m, "hata"));
        Runnable gonder = () -> Ui.durum(durum, g.gonder(basarisiz) ? "Kod " + eposta + " adresine gönderiliyor."
                : "Az önce kod gönderildi. Yeni kod için 1 dakika bekleyin.", null);
        gonder.run();
        yeniden.setOnAction(e -> {
            try { gonder.run(); } catch (IllegalArgumentException ex) { Ui.durum(durum, ex.getMessage(), "hata"); }
        });

        ButtonType tamam = new ButtonType("Onayla", ButtonBar.ButtonData.OK_DONE);
        ButtonType vazgec = new ButtonType("Vazgeç", ButtonBar.ButtonData.CANCEL_CLOSE);
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(sahip);
        d.setTitle("Biletix – Mail onayı");
        d.setHeaderText(baslik);
        d.getDialogPane().setContent(new VBox(12, kod, durum, new HBox(yeniden), not));
        Ui.temali(d.getDialogPane());
        d.getDialogPane().getButtonTypes().addAll(tamam, vazgec);
        Button b = (Button) d.getDialogPane().lookupButton(tamam);
        b.disableProperty().bind(kod.textProperty().length().lessThan(6));
        b.addEventFilter(ActionEvent.ACTION, e -> {
            try {
                onayla.accept(kod.getText());
            } catch (IllegalArgumentException ex) {
                Ui.durum(durum, ex.getMessage(), "hata");
                kod.clear();
                e.consume();
            }
        });
        d.setOnShown(e -> kod.requestFocus());
        return d.showAndWait().orElse(vazgec) == tamam;
    }
}
