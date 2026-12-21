package com.biletix.biletix;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

/**
 * Bankanın telefona gönderdiği kodu (ve mail ayarı yoksa mailleri) ekranın sağ üst köşesinde "telefon bildirimi" gibi gösterir
 * (simülasyon). Tıklayınca ya da 12 saniye sonra kapanır.
 */
final class TelefonBildirimi {
    private static int acik = 0;

    private TelefonBildirimi() {}

    static void goster(String mesaj) {
        if (!Platform.isFxApplicationThread()) { Platform.runLater(() -> goster(mesaj)); return; }
        Label baslik = Ui.etiket(mesaj.startsWith("✉") ? "Mail (simülasyon)" : "📱  Telefon bildirimi (simülasyon)", "alan-etiketi");
        Label metin = Ui.etiket(mesaj);
        metin.setWrapText(true);
        metin.setMaxWidth(340);
        VBox kutu = new VBox(6, baslik, metin);
        kutu.setPadding(new Insets(12, 14, 12, 14));
        kutu.setStyle("-fx-background-color: white; -fx-background-radius: 12; -fx-border-color: #1B2A5E;"
                + " -fx-border-radius: 12; -fx-border-width: 2;");
        Ui.temali(kutu);

        Stage s = new Stage(StageStyle.UNDECORATED);
        s.setAlwaysOnTop(true);
        s.setScene(new Scene(kutu));
        Rectangle2D e = Screen.getPrimary().getVisualBounds();
        s.setX(e.getMaxX() - 390);
        s.setY(e.getMinY() + 20 + (acik % 4) * 130);
        acik++;
        kutu.setOnMouseClicked(ev -> s.close());
        s.setOnHidden(ev -> acik = Math.max(0, acik - 1));
        s.show();
        PauseTransition bekle = new PauseTransition(Duration.seconds(12));
        bekle.setOnFinished(ev -> s.close());
        bekle.play();
    }
}
