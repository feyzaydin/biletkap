package com.biletix.biletix;

import guvenlik.GuvenlikLogu;
import javafx.application.Application;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.Stage;
import kayit.KayitServisi;

import java.io.IOException;

public class HelloApplication extends Application {
    @Override
    public void start(Stage stage) throws IOException {
        // 2. Kişi: uygulama Giriş ekranıyla açılır; rolüne göre Yönetici Paneli ya da Müşteri ekranına geçilir.
        VeriDeposu.baslat();

        // 3. Kişi: kayıtlı veriyi yükle (HMAC ile doğrulanır), sonra satış/iade sonrası otomatik kaydı bağla.
        // Ayar dosyasında ortak veritabanı varsa önce o açılır; ulaşılamazsa kullanıcı yerel dosyayla devam edebilir.
        KayitServisi.ortakDinleyiciler(Oturum::yenidenBagla, HelloApplication::veritabaniUyarisi);
        boolean ortak = KayitServisi.ortakAyarli() && ortakAc();
        if (kapaniyor) return;
        KayitServisi.Sonuc sonuc = ortak ? KayitServisi.Sonuc.YUKLENDI : KayitServisi.yukle();
        KayitServisi.baslat();
        OrnekAfisler.tamamla();   // 3. Kişi: örnek etkinliklere hazır afişler

        // Örnek satışlar: her dolu koltuğun bir müşterisi olsun (kişi listesi ile doluluk uyuşsun).
        if (!ortak && satis.OrnekSatislar.hazirla(sonuc != KayitServisi.Sonuc.YUKLENDI)) KayitServisi.kaydetSessiz();
        // 3. Kişi: IntelliJ'nin "Stop" düğmesiyle kapatılsa bile veriler kaydedilsin.
        Runtime.getRuntime().addShutdownHook(new Thread(KayitServisi::kaydetSessiz, "biletix-kayit"));
        // 3. Kişi: banka kodu (simülasyon) ve mail ayarı yoksa mailler ekranın köşesinde görünür.
        bildirim.BildirimServisi.setYerelGosterici(TelefonBildirimi::goster);
        System.out.println("[biletix] " + (bildirim.MailServisi.aktif() ? "Mail açık."
                : "Mail ayarı yok: doğrulama kodları ekranda görünür."));
        if (ortak) {
            // Yönetici panelindeki değişiklikler birkaç saniye içinde ortak veritabanına yazılır.
            var kayit = new javafx.animation.Timeline(new javafx.animation.KeyFrame(javafx.util.Duration.seconds(4),
                    e -> KayitServisi.otomatikKaydet()));
            kayit.setCycleCount(javafx.animation.Animation.INDEFINITE);
            kayit.play();
        }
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

    private static boolean kapaniyor;

    /** Ortak veritabanına bağlanır. Olmazsa sorar: tekrar dene / yerel dosyayla aç / kapat. */
    private static boolean ortakAc() {
        while (true) {
            try {
                boolean tasindi = KayitServisi.ortakAc();
                System.out.println("[biletix] Ortak veritabanına bağlandı" + (tasindi ? "; bu bilgisayardaki kayıtlar taşındı." : "."));
                return true;
            } catch (IOException e) {
                ButtonType tekrar = new ButtonType("Tekrar Dene"), yerel = new ButtonType("Yerel Dosyayla Aç"),
                        kapat = new ButtonType("Kapat", javafx.scene.control.ButtonBar.ButtonData.CANCEL_CLOSE);
                Alert a = new Alert(Alert.AlertType.WARNING, e.getMessage() + "\n\nYerel dosyayla açarsanız yaptıklarınız "
                        + "yalnızca bu bilgisayarda kalır; ortak veritabanına aktarılmaz.", tekrar, yerel, kapat);
                a.setTitle("Biletix");
                a.setHeaderText("Ortak veritabanı açılamadı");
                ButtonType secim = a.showAndWait().orElse(kapat);
                if (secim == yerel) return false;
                if (secim == kapat) {
                    kapaniyor = true;
                    javafx.application.Platform.exit();
                    return false;
                }
            }
        }
    }

    private static void veritabaniUyarisi(String mesaj) {
        if (!javafx.application.Platform.isFxApplicationThread()) return;   // kapanış sırasında pencere açılamaz
        // Zamanlayıcıdan da çağrılabilir: showAndWait orada kullanılamaz.
        javafx.application.Platform.runLater(() -> {
            Alert a = new Alert(Alert.AlertType.WARNING, mesaj);
            a.setTitle("Biletix");
            a.setHeaderText("Ortak veritabanı");
            a.show();
        });
    }

    /** Uygulama kapanırken tüm veriler (yönetici paneli değişiklikleri dahil) kaydedilir. */
    @Override
    public void stop() {
        if (kapaniyor) return;
        KayitServisi.kaydetSessiz();
        bildirim.MailServisi.bitir();
    }
}
