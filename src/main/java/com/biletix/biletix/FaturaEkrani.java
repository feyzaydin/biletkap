package com.biletix.biletix;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import model.Bilet;
import satis.Fatura;

import java.time.format.DateTimeFormatter;
import java.util.function.Function;

/** Satın alma sonrası fatura (3. Kişi). Kişisel veri olarak sadece ad-soyad, ödeme bilgisi maskeli. */
final class FaturaEkrani {
    private static final DateTimeFormatter ZAMAN = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private FaturaEkrani() {}

    static void goster(Window sahip, Fatura f) {
        Stage p = new Stage();

        Label basari = Ui.etiket("✓  Ödemeniz alındı, biletleriniz hazır!", "kart-baslik");
        basari.setStyle("-fx-text-fill: #1B2A5E;");

        GridPane bilgi = new GridPane();
        bilgi.setHgap(14);
        bilgi.setVgap(6);
        bilgi.addRow(0, Ui.etiket("FATURA NO", "alan-etiketi"), Ui.etiket(f.getNo(), "hucre-kalin"));
        bilgi.addRow(1, Ui.etiket("TARİH", "alan-etiketi"), Ui.etiket(f.getTarih().format(ZAMAN)));
        bilgi.addRow(2, Ui.etiket("MÜŞTERİ", "alan-etiketi"), Ui.etiket(f.getMusteriAdSoyad()));
        bilgi.addRow(3, Ui.etiket("ÖDEME", "alan-etiketi"),
                Ui.etiket(f.getOdeme().getYontemAdi() + " · " + f.getOdeme().getMaskeliBilgi()));

        TableView<Bilet> t = new TableView<>(FXCollections.observableArrayList(f.getBiletler()));
        t.getStyleClass().add("tablo");
        t.getColumns().add(sutun("ETKİNLİK", b -> b.getEtkinlik().getName(), 230));
        t.getColumns().add(sutun("TARİH", b -> b.getEtkinlik().getDate().format(ZAMAN), 130));
        t.getColumns().add(sutun("KOLTUK", b -> b.getKoltuk().getKod(), 70));
        t.getColumns().add(sutun("KATEGORİ", b -> MusteriEkrani.kategoriAdi(b.getKategori()), 90));
        t.getColumns().add(sutun("FİYAT", b -> Ui.tl(b.fiyatHesapla()), 100));
        t.setPrefHeight(190);

        GridPane tutar = new GridPane();
        tutar.setHgap(14);
        tutar.setVgap(4);
        tutar.addRow(0, Ui.etiket("ARA TOPLAM", "alan-etiketi"), Ui.etiket(Ui.tl(f.getAraToplam())));
        if (f.getIndirim().signum() > 0)
            tutar.addRow(1, Ui.etiket("İNDİRİM (" + f.getKuponKodu() + ")", "alan-etiketi"),
                    Ui.etiket("− " + Ui.tl(f.getIndirim())));
        tutar.addRow(2, Ui.etiket("TOPLAM", "alan-etiketi"), Ui.etiket(Ui.tl(f.getToplam()), "toplam"));
        tutar.addRow(3, Ui.etiket("KDV (%20, dahil)", "alan-etiketi"), Ui.etiket(Ui.tl(f.getKdvTutari()), "ipucu"));
        HBox tutarKutusu = new HBox(Ui.bosluk(), tutar);

        VBox kart = new VBox(12, basari, bilgi, t, tutarKutusu,
                Ui.etiket("Biletlerinizi \"Biletlerim\" sekmesinde görebilir, etkinliğe 24 saatten fazla varken iade edebilirsiniz.", "ipucu"));
        kart.getStyleClass().add("kart");
        VBox sayfa = new VBox(kart);
        sayfa.setPadding(new Insets(20, 24, 12, 24));

        Button kapat = Ui.dugme("Tamam", "dugme-kirmizi");
        kapat.setDefaultButton(true);
        kapat.setOnAction(e -> p.close());
        HBox alt = new HBox(Ui.bosluk(), kapat);
        alt.setAlignment(Pos.CENTER_RIGHT);
        alt.getStyleClass().add("alt-cubuk");

        BorderPane kok = Ui.temali(new BorderPane(sayfa, Ui.baslik("Fatura"), null, alt, null));
        p.initOwner(sahip);
        p.initModality(Modality.WINDOW_MODAL);
        p.setTitle("Biletix – Fatura " + f.getNo());
        p.setScene(Ui.sahne(kok, 720, 640));
        p.showAndWait();
    }

    private static TableColumn<Bilet, String> sutun(String ad, Function<Bilet, String> f, double gen) {
        TableColumn<Bilet, String> c = new TableColumn<>(ad);
        c.setCellValueFactory(d -> new SimpleStringProperty(f.apply(d.getValue())));
        c.setPrefWidth(gen);
        return c;
    }
}
