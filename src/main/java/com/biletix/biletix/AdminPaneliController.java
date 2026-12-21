package com.biletix.biletix;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import model.*;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class AdminPaneliController {

    private static final Locale TR = Locale.forLanguageTag("tr");
    private static final DateTimeFormatter TARIH = DateTimeFormatter.ofPattern("dd MMM yyyy, EEE", TR);
    private static final String TUM_TURLER = "Tüm türler";

    @FXML private TextField txtAra;
    @FXML private ComboBox<String> cmbTurFiltre;
    @FXML private ComboBox<Sehir> cmbSehirFiltre;
    @FXML private DatePicker dpBaslangic;
    @FXML private DatePicker dpBitis;
    @FXML private CheckBox chkGecmis;

    @FXML private Label lblSayac;
    @FXML private TableView<Etkinlik> tblEtkinlikler;
    @FXML private TableColumn<Etkinlik, Etkinlik> colTarih;
    @FXML private TableColumn<Etkinlik, Etkinlik> colAd;
    @FXML private TableColumn<Etkinlik, Etkinlik> colTur;
    @FXML private TableColumn<Etkinlik, String> colSanatci;
    @FXML private TableColumn<Etkinlik, Etkinlik> colMekan;
    @FXML private TableColumn<Etkinlik, String> colFiyat;
    @FXML private TableColumn<Etkinlik, String> colYas;
    @FXML private TableColumn<Etkinlik, String> colDoluluk;

    @FXML private Label lblDurum;

    private final ObservableList<Etkinlik> etkinlikler = FXCollections.observableArrayList();
    private FilteredList<Etkinlik> filtreli;

    @FXML
    private void initialize() {
        VeriDeposu.baslat();

        // ----- Filtreler
        cmbTurFiltre.getItems().setAll(TUM_TURLER, "Konser", "Tiyatro", "StandUp", "Festival");
        cmbTurFiltre.setConverter(donusturucu(t -> t.equals("StandUp") ? "Stand-up" : t));
        cmbTurFiltre.setValue(TUM_TURLER);

        cmbSehirFiltre.getItems().add(null);                 // "Tüm şehirler"
        cmbSehirFiltre.getItems().addAll(Sehir.values());
        cmbSehirFiltre.setConverter(donusturucu(s -> MekanFormuController.EnumConverter.guzelAd(s.name()), "Tüm şehirler"));
        cmbSehirFiltre.setButtonCell(new ListCell<>() {
            @Override protected void updateItem(Sehir s, boolean empty) {
                super.updateItem(s, empty);
                setText(s == null ? "Tüm şehirler" : MekanFormuController.EnumConverter.guzelAd(s.name()));
            }
        });

        filtreli = new FilteredList<>(etkinlikler);
        txtAra.textProperty().addListener((o, a, b) -> filtrele());
        cmbTurFiltre.valueProperty().addListener((o, a, b) -> filtrele());
        cmbSehirFiltre.valueProperty().addListener((o, a, b) -> filtrele());
        dpBaslangic.valueProperty().addListener((o, a, b) -> filtrele());
        dpBitis.valueProperty().addListener((o, a, b) -> filtrele());
        chkGecmis.selectedProperty().addListener((o, a, b) -> filtrele());

        // ----- Tablo: her zaman tarihe (sonra saate) göre sıralı
        SortedList<Etkinlik> sirali = new SortedList<>(filtreli,
                Comparator.comparing(Etkinlik::getDate));
        tblEtkinlikler.setItems(sirali);
        tblEtkinlikler.setPlaceholder(new Label("Aramanıza uyan etkinlik yok."));
        sutunlariHazirla();

        // Satıra tıklayınca Düzenle / Koltukları Gör / Sil menüsü
        tblEtkinlikler.setRowFactory(tv -> {
            TableRow<Etkinlik> satir = new TableRow<>() {
                @Override protected void updateItem(Etkinlik e, boolean empty) {
                    super.updateItem(e, empty);
                    getStyleClass().remove("gecmis");
                    if (!empty && e != null && e.getDate().toLocalDate().isBefore(LocalDate.now())) {
                        getStyleClass().add("gecmis");
                    }
                }
            };
            satir.setOnMouseClicked(olay -> {
                if (satir.isEmpty() || olay.getButton() == MouseButton.MIDDLE) return;
                secenekMenusu(satir.getItem()).show(satir, olay.getScreenX(), olay.getScreenY());
            });
            return satir;
        });

        yenile();
        bilgi("Hoş geldiniz. Bir etkinliğe tıklayarak düzenleyebilir, koltuklarını görebilir ya da silebilirsiniz.");
    }

    // ================= Üst düğmeler =================

    @FXML
    private void yeniMekan() {
        Stage pencere = pencereAc("/MekanFormu.fxml", "Biletix – Yeni Mekan", k -> k);
        MekanFormuController k = (MekanFormuController) pencere.getUserData();
        k.setOnIptal(pencere::close);
        k.setOnMekanKaydedildi(m -> {
            pencere.close();
            basari("\"" + m.getName() + "\" mekanı eklendi (" + m.getSalons().size() + " salon).");
        });
        pencere.showAndWait();
    }

    @FXML
    private void yeniEtkinlik() {
        etkinlikFormunuAc(null);
    }

    // ================= Filtreler =================

    @FXML
    private void filtreleriTemizle() {
        txtAra.clear();
        cmbTurFiltre.setValue(TUM_TURLER);
        cmbSehirFiltre.setValue(null);
        dpBaslangic.setValue(null);
        dpBitis.setValue(null);
        chkGecmis.setSelected(false);
    }

    private void filtrele() {
        String aranan = txtAra.getText() == null ? "" : txtAra.getText().trim().toLowerCase(TR);
        String tur = cmbTurFiltre.getValue();
        Sehir sehir = cmbSehirFiltre.getValue();
        LocalDate bas = dpBaslangic.getValue();
        LocalDate bit = dpBitis.getValue();
        boolean gecmis = chkGecmis.isSelected();
        LocalDate bugun = LocalDate.now();

        filtreli.setPredicate(e -> {
            LocalDate t = e.getDate().toLocalDate();
            if (!gecmis && t.isBefore(bugun)) return false;
            if (bas != null && t.isBefore(bas)) return false;
            if (bit != null && t.isAfter(bit)) return false;
            if (tur != null && !tur.equals(TUM_TURLER) && !e.getTur().equals(tur)) return false;
            if (sehir != null && VeriDeposu.mekanBul(e.getPlace()).map(Mekan::getCity).orElse(null) != sehir) return false;
            if (aranan.isEmpty()) return true;
            String metin = String.join(" ", e.getName(), e.getDescrip(), sanatcilar(e), mekanAdi(e), e.getPlace().getName());
            return metin.toLowerCase(TR).contains(aranan);
        });
        sayaciGuncelle();
    }

    // ================= Satır menüsü =================

    private ContextMenu secenekMenusu(Etkinlik e) {
        MenuItem baslik = new MenuItem(e.getName().toUpperCase(TR));
        baslik.setDisable(true);
        baslik.getStyleClass().add("menu-baslik");

        MenuItem duzenle = new MenuItem("✎   Düzenle");
        duzenle.setOnAction(a -> guncel(e).ifPresent(this::etkinlikFormunuAc));

        MenuItem koltuklar = new MenuItem("▦   Koltukları Gör");
        koltuklar.setOnAction(a -> guncel(e).ifPresent(g -> KoltukPlani.ac(tblEtkinlikler.getScene().getWindow(), g, mekanAdi(g))));

        MenuItem sil = new MenuItem("🗑   Sil");
        sil.getStyleClass().add("menu-sil");
        sil.setOnAction(a -> guncel(e).ifPresent(this::sil));

        return new ContextMenu(baslik, new SeparatorMenuItem(), duzenle, koltuklar, new SeparatorMenuItem(), sil);
    }

    /** Ortak veritabanındaki değişiklikleri alır ve etkinliğin güncel halini verir (bu arada silinmişse uyarır). */
    private Optional<Etkinlik> guncel(Etkinlik e) {
        if (!kayit.KayitServisi.tazele()) return Optional.of(e);
        yenile();
        Optional<Etkinlik> g = EtkinlikKatalogu.getInstance().bul(e.getId());
        if (g.isEmpty()) hata("Bu etkinlik başka bir bilgisayarda silinmiş.");
        return g;
    }

    private void sil(Etkinlik e) {
        Alert onay = new Alert(Alert.AlertType.CONFIRMATION);
        onay.initOwner(tblEtkinlikler.getScene().getWindow());
        onay.setTitle("Biletix – Etkinliği Sil");
        onay.setHeaderText("Bu etkinliği silmek istediğinize emin misiniz?");
        // Uzun metin kesilmesin diye içerik kendi etiketlerimizle
        Label onayAd = new Label(e.getName());
        onayAd.getStyleClass().add("kart-baslik");
        Label onayBilgi = new Label(e.getDate().format(TARIH) + "  ·  " + saat(e)
                + "\n" + mekanAdi(e) + "  ·  " + e.getPlace().getName());
        onayBilgi.getStyleClass().add("sayac");
        // 3. Kişi: satılmış bilet varsa yönetici uyarılır; silme = iptal, biletler otomatik iade edilir.
        int satilan = satis.SatisYoneticisi.getInstance().aktifBiletSayisi(e);
        Label onayUyari = new Label(satilan > 0
                ? "Bu etkinliğe " + satilan + " bilet satılmış; silinirse hepsi otomatik iade edilir. Bu işlem geri alınamaz."
                : "Bu işlem geri alınamaz.");
        onayUyari.setWrapText(true);
        onayUyari.getStyleClass().addAll("alan-etiketi", "vurgulu");
        for (Label l : List.of(onayAd, onayBilgi, onayUyari)) l.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        VBox onayIcerik = new VBox(6, onayAd, onayBilgi, onayUyari);
        onayIcerik.setPadding(new javafx.geometry.Insets(16, 20, 6, 20));
        onay.getDialogPane().setContent(onayIcerik);
        Label isaret = new Label("!");
        isaret.getStyleClass().add("uyari-isareti");
        onay.setGraphic(isaret);

        ButtonType evet = new ButtonType("Evet, sil", ButtonBar.ButtonData.OK_DONE);
        ButtonType vazgec = new ButtonType("Vazgeç", ButtonBar.ButtonData.CANCEL_CLOSE);
        onay.getButtonTypes().setAll(vazgec, evet);

        DialogPane panel = onay.getDialogPane();
        panel.getStylesheets().add(getClass().getResource("/tema.css").toExternalForm());
        panel.setPrefWidth(440);
        panel.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        panel.lookupButton(evet).getStyleClass().addAll("dugme", "dugme-kirmizi");
        panel.lookupButton(vazgec).getStyleClass().addAll("dugme", "dugme-cerceve");
        ((Button) panel.lookupButton(evet)).setDefaultButton(false);
        ((Button) panel.lookupButton(vazgec)).setDefaultButton(true);   // Enter yanlışlıkla silmesin

        Optional<ButtonType> sonuc = onay.showAndWait();
        if (sonuc.isPresent() && sonuc.get() == evet) {
            int iade;
            try {
                iade = satis.SatisYoneticisi.getInstance().etkinlikIptalEt(e, Oturum.getKullanici());   // 3. Kişi
            } catch (exception.BiletSistemiException ex) {
                hata(ex.getMessage());
                return;
            }
            EtkinlikKatalogu.getInstance().remove(e);
            yenile();
            hata("\"" + e.getName() + "\" silindi." + (iade > 0 ? " " + iade + " bilet otomatik iade edildi." : ""));
        } else {
            bilgi("Silme işlemi iptal edildi.");
        }
    }

    // ================= Formlar =================

    /** Etkinlik formunu açar: e null ise yeni etkinlik, değilse düzenleme. */
    private void etkinlikFormunuAc(Etkinlik e) {
        Stage pencere = pencereAc("/EtkinlikFormu.fxml",
                e == null ? "Biletix – Yeni Etkinlik" : "Biletix – Etkinliği Düzenle", k -> k);
        EtkinlikFormuController k = (EtkinlikFormuController) pencere.getUserData();
        if (e != null) k.duzenle(e);
        k.setOnIptal(pencere::close);
        k.setOnEtkinlikKaydedildi(kaydedilen -> {
            pencere.close();
            yenile();
            tblEtkinlikler.getSelectionModel().select(kaydedilen);
            tblEtkinlikler.scrollTo(kaydedilen);
            basari("\"" + kaydedilen.getName() + "\" " + (e == null ? "eklendi." : "güncellendi."));
        });
        pencere.showAndWait();
    }

    /** FXML'i yükleyip panelin üstünde açılacak bir pencere hazırlar; controller'ı userData'ya koyar. */
    private Stage pencereAc(String fxml, String baslik, Function<Object, Object> ayar) {
        try {
            FXMLLoader yukleyici = new FXMLLoader(getClass().getResource(fxml));
            Parent kok = yukleyici.load();
            Stage pencere = new Stage();
            pencere.initOwner(tblEtkinlikler.getScene().getWindow());
            pencere.initModality(Modality.WINDOW_MODAL);
            pencere.setTitle(baslik);
            pencere.setScene(new Scene(kok));
            pencere.setUserData(ayar.apply(yukleyici.getController()));
            return pencere;
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    // ================= Tablo =================

    private void sutunlariHazirla() {
        afisSutunuEkle();   // 3. Kişi
        colTarih.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        colTarih.setCellFactory(c -> ikiSatirliHucre(
                e -> e.getDate().format(DateTimeFormatter.ofPattern("dd MMM yyyy", TR)),
                e -> e.getDate().format(DateTimeFormatter.ofPattern("EEEE", TR)) + "  ·  " + saat(e)));

        colAd.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        colAd.setCellFactory(c -> ikiSatirliHucre(Etkinlik::getName, Etkinlik::getDescrip));

        colTur.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        colTur.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(Etkinlik e, boolean empty) {
                super.updateItem(e, empty);
                if (empty || e == null) { setGraphic(null); return; }
                Label rozet = new Label(e.getTur().equals("StandUp") ? "Stand-up" : e.getTur());
                rozet.getStyleClass().addAll("tur-rozet", "tur-" + e.getTur().toLowerCase(TR));
                setGraphic(rozet);
                setText(null);
            }
        });

        colSanatci.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(sanatcilar(c.getValue())));

        colMekan.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        colMekan.setCellFactory(c -> ikiSatirliHucre(this::mekanAdi, e -> e.getPlace().getName() + VeriDeposu.mekanBul(e.getPlace())
                .map(m -> "  ·  " + MekanFormuController.EnumConverter.guzelAd(m.getCity().name())).orElse("")));

        colFiyat.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(String.format(TR, "%,.2f ₺", c.getValue().getPrice())));
        colYas.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getAge_limit() == 0 ? "Genel" : c.getValue().getAge_limit() + "+"));
        colDoluluk.setCellValueFactory(c -> {
            List<Koltuk> k = c.getValue().getPlace().getKoltuks();
            int dolu = c.getValue().getDoluKoltukSayisi();
            return new ReadOnlyObjectWrapper<>(k.isEmpty() ? "—" : "%" + Math.round(100.0 * dolu / k.size()) + "  (" + dolu + "/" + k.size() + ")");
        });
    }

    private TableCell<Etkinlik, Etkinlik> ikiSatirliHucre(Function<Etkinlik, String> ust, Function<Etkinlik, String> alt) {
        return new TableCell<>() {
            private final Label ustEtiket = new Label();
            private final Label altEtiket = new Label();
            private final VBox kutu = new VBox(1, ustEtiket, altEtiket);
            {
                ustEtiket.getStyleClass().add("hucre-kalin");
                altEtiket.getStyleClass().add("hucre-ikincil");
            }
            @Override protected void updateItem(Etkinlik e, boolean empty) {
                super.updateItem(e, empty);
                if (empty || e == null) { setGraphic(null); return; }
                ustEtiket.setText(ust.apply(e));
                altEtiket.setText(alt.apply(e));
                setGraphic(kutu);
                setText(null);
            }
        };
    }

    /**
     * 3. Kişi: tablonun soluna küçük afiş sütunu (müşteri galerisiyle aynı afişler).
     * FXML'e dokunmamak için sütun koddan eklenir; görseller önbelleğe alınır, kaydırırken tekrar yüklenmez.
     */
    private final java.util.Map<String, javafx.scene.image.Image> afisOnbellek = new java.util.HashMap<>();

    private void afisSutunuEkle() {
        TableColumn<Etkinlik, Etkinlik> colAfis = new TableColumn<>("AFİŞ");
        colAfis.setPrefWidth(70);
        colAfis.setMinWidth(70);
        colAfis.setMaxWidth(70);
        colAfis.setSortable(false);
        colAfis.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        colAfis.setCellFactory(c -> new TableCell<>() {
            private final javafx.scene.image.ImageView iv = new javafx.scene.image.ImageView();
            {
                iv.setFitWidth(40);
                iv.setFitHeight(57);
                javafx.scene.shape.Rectangle kirp = new javafx.scene.shape.Rectangle(40, 57);
                kirp.setArcWidth(8);
                kirp.setArcHeight(8);
                iv.setClip(kirp);
            }
            @Override protected void updateItem(Etkinlik e, boolean empty) {
                super.updateItem(e, empty);
                setText(null);
                if (empty || e == null || e.getPoster() == null) { setGraphic(null); return; }
                javafx.scene.image.Image img = afisOnbellek.computeIfAbsent(e.getPoster(), u -> AfisDeposu.gorsel(u, 80, 114));
                iv.setImage(img);
                setGraphic(img == null ? null : iv);
            }
        });
        tblEtkinlikler.getColumns().add(0, colAfis);
    }

    private void yenile() {
        etkinlikler.setAll(EtkinlikKatalogu.getInstance().getEvents());
        filtrele();
        tblEtkinlikler.refresh();
    }

    private void sayaciGuncelle() {
        int gorunen = filtreli.size(), toplam = etkinlikler.size();
        lblSayac.setText(gorunen == toplam ? toplam + " etkinlik" : gorunen + " / " + toplam + " etkinlik gösteriliyor");
    }

    // ================= Yardımcılar =================

    private static String saat(Etkinlik e) {
        return e.getDate().format(DateTimeFormatter.ofPattern("HH:mm"));
    }

    private String mekanAdi(Etkinlik e) {
        return VeriDeposu.mekanBul(e.getPlace()).map(Mekan::getName).orElse("—");
    }

    private static String sanatcilar(Etkinlik e) {
        Stream<Sanatci> liste = switch (e) {
            case Tiyatro t  -> t.getArtists().stream();
            case Festival f -> f.getArtists().stream();
            case Sanatci_Icerir s -> Stream.of(s.getArtist());
            default -> Stream.empty();
        };
        return liste.map(Sanatci::getName).collect(Collectors.joining(", "));
    }

    private static <T> StringConverter<T> donusturucu(Function<T, String> f) {
        return donusturucu(f, "");
    }

    private static <T> StringConverter<T> donusturucu(Function<T, String> f, String bos) {
        return new StringConverter<>() {
            @Override public String toString(T t) { return t == null ? bos : f.apply(t); }
            @Override public T fromString(String s) { return null; }
        };
    }

    private void bilgi(String m)  { durum(m, null); }
    private void basari(String m) { durum(m, "basari"); }
    private void hata(String m)   { durum(m, "hata"); }

    private void durum(String mesaj, String sinif) {
        lblDurum.setText(mesaj);
        lblDurum.getStyleClass().removeAll("basari", "hata");
        if (sinif != null) lblDurum.getStyleClass().add(sinif);
    }
}
