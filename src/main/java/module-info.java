module com.biletix.biletix {
    requires javafx.controls;
    requires javafx.fxml;
    requires jakarta.mail;    // doğrulama kodu ve bilet mailleri
    requires jakarta.activation;
    requires java.desktop;    // 3. Kişi: QR görselini PNG'ye yazmak (ImageIO)
    requires java.sql;         // ortak veritabanı
    requires org.postgresql.jdbc;
    requires com.google.zxing; // 3. Kişi: QR kod üretme/okuma


    opens com.biletix.biletix to javafx.fxml;
    exports com.biletix.biletix;
}