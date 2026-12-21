package com.biletix.biletix;

import guvenlik.GuvenlikLogu;
import javafx.application.Application;
import javafx.scene.control.Alert;
import javafx.stage.Stage;
import kayit.KayitServisi;

import java.io.IOException;

public class HelloApplication extends Application {
    @Override
    public void start(Stage stage) throws IOException {
        // 2. Kişi: uygulama Giriş ekranıyla açılır; rolüne göre Yönetici Paneli ya da Müşteri ekranına geçilir.
        VeriDeposu.baslat();

        // 3. Kişi: kayıtlı veriyi yükle (HMAC ile doğrulanır), sonra satış/iade sonrası otomatik kaydı bağla.
        KayitServisi.Sonuc sonuc = KayitServisi.yukle();
        KayitServisi.baslat();
        OrnekAfisler.tamamla();   // 3. Kişi: örnek etkinliklere hazır afişler

        // Örnek satışlar: her dolu koltuğun bir müşterisi olsun (kişi listesi ile doluluk uyuşsun).
        if (satis.OrnekSatislar.hazirla(sonuc != KayitServisi.Sonuc.YUKLENDI)) KayitServisi.kaydetSessiz();
        // 3. Kişi: IntelliJ'nin "Stop" düğmesiyle kapatılsa bile veriler kaydedilsin.
        Runtime.getRuntime().addShutdownHook(new Thread(KayitServisi::kaydetSessiz, "biletix-kayit"));
        // 3. Kişi: Telegram ayarlı değilse bildirimler ekranın köşesinde "telefon bildirimi" olarak görünür.
        bildirim.BildirimServisi.setYerelGosterici(TelefonBildirimi::goster);
        System.out.println("[biletix] " + bildirim.TelegramIstemcisi.durum());
        GirisEkrani.goster(stage);
        if (sonuc == KayitServisi.Sonuc.OKUNAMADI) {
            Alert a = new Alert(Alert.AlertType.WARNING, "Kayıt dosyası bu sürümle açılamadı. Silinmedi; "
                    + KayitServisi.klasor() + " klasöründe yedeklendi. Uygulama örnek verilerle açıldı.");
            a.initOwner(stage);
            a.setHeaderText("Eski kayıtlar yüklenemedi");
            a.showAndWait();
        }
        // İlk açılışta yönetici ve görevli şifresi ekranda belirlenir (koda gömülmez, terminale yazılmaz).
        if (model.KullaniciDeposu.getInstance().personelKurulumuGerekli()) PersonelSifreEkrani.goster(stage);

        // Açılış güvenlik kontrolleri: kayıt dosyası ya da güvenlik logu kurcalandıysa yöneticiyi uyar.
        int bozukSatir = GuvenlikLogu.dogrula();
        if (sonuc == KayitServisi.Sonuc.BUTUNLUK_HATASI || bozukSatir >= 0) {
            Alert a = new Alert(Alert.AlertType.WARNING);
            a.initOwner(stage);
            a.setTitle("Güvenlik Uyarısı");
            a.setHeaderText("Veri bütünlüğü ihlali tespit edildi");
            StringBuilder m = new StringBuilder();
            if (sonuc == KayitServisi.Sonuc.BUTUNLUK_HATASI)
                m.append("• Kayıt dosyası uygulama dışında değiştirilmiş (HMAC imzası tutmuyor). "
                        + "Güvenlik için YÜKLENMEDİ ve incelenmek üzere kenara alındı; örnek verilerle açıldı.\n");
            if (bozukSatir >= 0)
                m.append("• Güvenlik kaydının ").append(bozukSatir).append(". satırı değiştirilmiş (hash zinciri kopuk).\n");
            a.setContentText(m.toString());
            a.show();
        }
    }

    /** Uygulama kapanırken tüm veriler (yönetici paneli değişiklikleri dahil) kaydedilir. */
    @Override
    public void stop() {
        KayitServisi.kaydetSessiz();
    }
}
