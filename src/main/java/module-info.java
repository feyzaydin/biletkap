module com.biletix.biletix {
    requires javafx.controls;
    requires javafx.fxml;
    requires java.net.http;   // 3. Kişi: Telegram bildirimleri
    requires java.desktop;    // 3. Kişi: QR görselini PNG'ye yazmak (ImageIO)
    requires com.google.zxing; // 3. Kişi: QR kod üretme/okuma


    opens com.biletix.biletix to javafx.fxml;
    exports com.biletix.biletix;
}