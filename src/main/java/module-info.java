module com.biletix.biletix {
    requires javafx.controls;
    requires javafx.fxml;


    opens com.biletix.biletix to javafx.fxml;
    exports com.biletix.biletix;
}