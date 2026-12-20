package com.biletix.biletix;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;

public class HelloApplication extends Application {
    @Override
    public void start(Stage stage) throws IOException {
        // 2. Kişi: uygulama Giriş ekranıyla açılır; rolüne göre Yönetici Paneli ya da Müşteri ekranına geçilir.
        VeriDeposu.baslat();
        model.KullaniciDeposu.getInstance().ilkYoneticiyiHazirla().ifPresent(sifre ->
                System.out.println("[biletix] İlk yönetici hesabı oluşturuldu -> kullanıcı adı: admin  şifre: " + sifre));
        GirisEkrani.goster(stage);
    }
}
