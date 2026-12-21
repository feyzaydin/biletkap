package com.biletix.biletix;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import kapi.BiletImzasi;
import kapi.KapiKontrolu;
import kapi.QrKod;
import model.Bilet;
import model.RezervasyonDurumu;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.format.DateTimeFormatter;

/** Müşterinin dijital bileti (3. Kişi): imzalı QR + elle yazılabilir kısa kod. */
final class BiletEkrani {
    private static final DateTimeFormatter ZAMAN = DateTimeFormatter.ofPattern("dd MMMM yyyy, EEEE HH:mm",
            java.util.Locale.forLanguageTag("tr"));

    private BiletEkrani() {}

    static void goster(Window sahip, Bilet b) { goster(sahip, b, null); }

    /** Görevli ekranı: kişinin adı görünür, QR dosyaya kaydedilemez (bilet kopyalanmasın). */
    static void gorevliyeGoster(Window sahip, Bilet b, String adSoyad) { goster(sahip, b, adSoyad); }

    private static void goster(Window sahip, Bilet b, String gorevliIcinAd) {
        Stage p = new Stage();
        String icerik = BiletImzasi.qrIcerigi(b);
        String kisa = BiletImzasi.kisaKod(b);

        boolean[][] m = QrKod.uret(icerik, 300);
        WritableImage img = new WritableImage(m[0].length, m.length);
        PixelWriter pw = img.getPixelWriter();
        for (int y = 0; y < m.length; y++)
            for (int x = 0; x < m[0].length; x++) pw.setColor(x, y, m[y][x] ? Color.BLACK : Color.WHITE);
        ImageView qr = new ImageView(img);

        Label kod = Ui.etiket(kisa, "hucre-kalin");
        kod.setStyle("-fx-font-family: monospace; -fx-font-size: 20px;");
        String durum = b.getDurum() == RezervasyonDurumu.IADE_EDILDI ? "İADE EDİLDİ — geçersiz"
                : KapiKontrolu.kullanildiMi(b) ? "KULLANILDI — girişte okutuldu" : "Geçerli";
        Label lblDurum = Ui.etiket("Durum: " + durum, "alan-etiketi");

        Button kaydet = Ui.dugme("PNG olarak kaydet", "dugme-cerceve", "dugme-kucuk");
        kaydet.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setInitialFileName("bilet-" + kisa + ".png");
            File f = fc.showSaveDialog(p);
            if (f == null) return;
            try {
                Files.write(f.toPath(), QrKod.png(icerik, kisa));
            } catch (IOException ex) {
                lblDurum.setText("Kaydedilemedi: " + ex.getMessage());
            }
        });
        Button kapat = Ui.dugme("Kapat", "dugme-kirmizi", "dugme-kucuk");
        kapat.setOnAction(e -> p.close());

        Label uyari = Ui.etiket("🔒 Bu QR dijital olarak imzalıdır; sahtesi üretilemez. Kimseyle paylaşmayın: "
                + "kapıda ilk okutulan bilet geçerli sayılır, kopyası reddedilir.", "ipucu");
        uyari.setWrapText(true);

        VBox kart = new VBox(10,
                Ui.etiket(b.getEtkinlik().getName(), "kart-baslik"),
                Ui.etiket(b.getEtkinlik().getDate().format(ZAMAN)),
                Ui.etiket("Koltuk " + b.getKoltuk().getKod() + " · " + MusteriEkrani.kategoriAdi(b.getKategori()), "hucre-kalin"),
                qr, kod, lblDurum, uyari, new HBox(10, kaydet, Ui.bosluk(), kapat));
        if (gorevliIcinAd != null) {
            kaydet.setVisible(false);
            uyari.setVisible(false);
            uyari.setManaged(false);
            kart.getChildren().add(0, Ui.etiket(gorevliIcinAd, "sekme-baslik"));
        }
        kart.setAlignment(Pos.TOP_CENTER);
        kart.getStyleClass().add("kart");
        kart.setMaxWidth(380);
        VBox sayfa = new VBox(kart);
        sayfa.setAlignment(Pos.TOP_CENTER);
        sayfa.setPadding(new Insets(18));

        p.initOwner(sahip);
        p.initModality(Modality.WINDOW_MODAL);
        p.setTitle("Biletix – Dijital Bilet");
        p.setScene(Ui.sahne(Ui.temali(new BorderPane(sayfa, Ui.baslik(gorevliIcinAd == null ? "Biletim" : "Katılımcı Bileti"), null, null, null)), 440, 760));
        p.showAndWait();
    }
}
