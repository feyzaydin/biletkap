package com.biletix.biletix;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import kapi.KatilimciServisi;
import kapi.KatilimciServisi.Katilimci;
import model.Etkinlik;
import model.Kullanici;

import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.Function;

/**
 * Kapı görevlisinin ekranı: solda etkinlikler, sağda seçilen etkinliğin kişi listesi ve bilet kontrolü.
 * Görevli yönetici paneline, raporlara ve kişisel verilere erişemez; veriyi KatilimciServisi verir.
 */
final class GorevliEkrani {
    private static final Locale TR = Locale.forLanguageTag("tr");
    private static final DateTimeFormatter ZAMAN = DateTimeFormatter.ofPattern("dd MMM yyyy, EEE · HH:mm", TR);
    private static final DateTimeFormatter SAAT = DateTimeFormatter.ofPattern("dd.MM HH:mm");

    private final Stage pencere;
    private final Kullanici gorevli = Oturum.getKullanici();
    private final ListView<Etkinlik> lstEtkinlik = new ListView<>();
    private final ObservableList<Katilimci> kisiler = FXCollections.observableArrayList();
    private final FilteredList<Katilimci> gorunen = new FilteredList<>(kisiler);
    private final TableView<Katilimci> tblKisi = new TableView<>(gorunen);
    private final TextField txtAra = new TextField();
    private final Label lblBaslik = Ui.etiket("Kişi Listesi", "kart-baslik");
    private final Label lblSayac = Ui.etiket("", "sayac");

    private boolean yenileniyor;

    private GorevliEkrani(Stage pencere) { this.pencere = pencere; }

    static void goster(Stage pencere) { new GorevliEkrani(pencere).olustur(); }

    private void olustur() {
        Button cikis = Ui.dugme("Çıkış", "dugme-cerceve", "dugme-kucuk");
        cikis.setOnAction(e -> { Oturum.kapat(); GirisEkrani.goster(pencere); });
        Label kim = Ui.etiket(gorevli.getAdSoyad() + "  ·  Görevli", "baslik-alt");

        HBox govde = new HBox(16, etkinlikKarti(), kisiKarti());
        govde.setPadding(new Insets(20, 24, 20, 24));

        pencere.setTitle("Biletix – Görevli");
        pencere.setScene(Ui.sahne(Ui.temali(new BorderPane(govde, Ui.baslik("Görevli", kim, cikis), null, null, null)), 1200, 800));
        Ui.ortala(pencere);
        lstEtkinlik.getSelectionModel().selectFirst();
    }

    private VBox etkinlikKarti() {
        lstEtkinlik.setItems(FXCollections.observableArrayList(KatilimciServisi.etkinlikler(gorevli)));
        lstEtkinlik.setPlaceholder(new Label("Yaklaşan etkinlik yok."));
        lstEtkinlik.setCellFactory(l -> new ListCell<>() {
            @Override protected void updateItem(Etkinlik e, boolean bos) {
                super.updateItem(e, bos);
                if (bos || e == null) { setGraphic(null); return; }
                Label ad = Ui.etiket(e.getName(), "hucre-kalin");
                Label alt = Ui.etiket(e.getDate().format(ZAMAN) + "\n" + e.getPlace().getName(), "hucre-ikincil");
                VBox v = new VBox(2, ad, alt);
                v.setPadding(new Insets(6, 4, 6, 4));
                setGraphic(v);
            }
        });
        lstEtkinlik.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> {
            if (yenileniyor) return;
            txtAra.clear();
            yenile();
        });
        VBox.setVgrow(lstEtkinlik, Priority.ALWAYS);
        VBox k = new VBox(12, Ui.etiket("Etkinlikler", "kart-baslik"), lstEtkinlik);
        k.getStyleClass().add("kart");
        k.setMinWidth(300);
        k.setPrefWidth(320);
        return k;
    }

    private VBox kisiKarti() {
        txtAra.setPromptText("Ad soyad ya da koltuk ara…");
        txtAra.getStyleClass().add("giris");
        txtAra.setPrefWidth(260);
        txtAra.textProperty().addListener((o, a, b) -> filtrele());
        HBox ust = new HBox(10, lblBaslik, Ui.bosluk(), lblSayac, txtAra);
        ust.setAlignment(Pos.CENTER_LEFT);
        lblSayac.setMinWidth(Region.USE_PREF_SIZE);

        tblKisi.getStyleClass().add("tablo");
        tblKisi.getColumns().add(sutun("AD SOYAD", Katilimci::adSoyad, 240));
        tblKisi.getColumns().add(sutun("KOLTUK", k -> k.bilet().getKoltuk().getKod(), 90));
        tblKisi.getColumns().add(sutun("BİLET", k -> MusteriEkrani.kategoriAdi(k.bilet().getKategori()), 100));
        tblKisi.getColumns().add(sutun("GİRİŞ", k -> k.giris() == null ? "Bekleniyor" : "✓ " + k.giris().format(SAAT), 130));
        tblKisi.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tblKisi.setPlaceholder(new Label("Bu listede kayıtlı kişi yok."));
        tblKisi.setRowFactory(tv -> {
            TableRow<Katilimci> r = new TableRow<>();
            r.setOnMouseClicked(e -> { if (e.getClickCount() == 2 && !r.isEmpty()) qrGoster(); });
            return r;
        });
        VBox.setVgrow(tblKisi, Priority.ALWAYS);

        Button qr = Ui.dugme("QR'ı Göster", "dugme-lacivert", "dugme-kucuk");
        qr.disableProperty().bind(tblKisi.getSelectionModel().selectedItemProperty().isNull());
        qr.setOnAction(e -> qrGoster());
        HBox alt = new HBox(10, Ui.etiket("Kişiye çift tıklayarak da QR'ını açabilirsiniz.", "ipucu"), Ui.bosluk(), qr);
        alt.setAlignment(Pos.CENTER_LEFT);

        VBox k = new VBox(12, ust, tblKisi, alt, new Separator(), Ui.etiket("Bilet Kontrolü", "kart-baslik"),
                KapiPaneli.olustur(pencere, gorevli, () -> lstEtkinlik.getSelectionModel().getSelectedItem(), this::yenile));
        k.getStyleClass().add("kart");
        HBox.setHgrow(k, Priority.ALWAYS);
        return k;
    }

    private void qrGoster() {
        Katilimci k = tblKisi.getSelectionModel().getSelectedItem();
        if (k != null) BiletEkrani.gorevliyeGoster(pencere, k.bilet(), k.adSoyad());
    }

    private void yenile() {
        if (kayit.KayitServisi.tazele()) etkinlikleriYenile();
        Etkinlik e = lstEtkinlik.getSelectionModel().getSelectedItem();
        if (e == null) kisiler.clear();
        else kisiler.setAll(KatilimciServisi.liste(gorevli, e));
        lblBaslik.setText(e == null ? "Kişi Listesi" : e.getName());
        lblSayac.setText(kisiler.size() + " kişi · " + kisiler.stream().filter(k -> k.giris() != null).count() + " giriş yaptı");
        filtrele();
    }

    /** Ortak veritabanında etkinlikler değiştiyse listeyi, seçimi koruyarak yeniler. */
    private void etkinlikleriYenile() {
        Etkinlik secili = lstEtkinlik.getSelectionModel().getSelectedItem();
        yenileniyor = true;
        lstEtkinlik.getItems().setAll(KatilimciServisi.etkinlikler(gorevli));
        lstEtkinlik.getItems().stream().filter(e -> secili != null && e.getId().equals(secili.getId())).findFirst()
                .ifPresent(e -> lstEtkinlik.getSelectionModel().select(e));
        yenileniyor = false;
    }

    private void filtrele() {
        String q = txtAra.getText().strip().toLowerCase(TR);
        gorunen.setPredicate(k -> q.isEmpty() || k.adSoyad().toLowerCase(TR).contains(q)
                || k.bilet().getKoltuk().getKod().toLowerCase(Locale.ROOT).equals(q));
    }

    private static TableColumn<Katilimci, String> sutun(String ad, Function<Katilimci, String> f, double gen) {
        TableColumn<Katilimci, String> c = new TableColumn<>(ad);
        c.setCellValueFactory(d -> new SimpleStringProperty(f.apply(d.getValue())));
        c.setPrefWidth(gen);
        return c;
    }
}
