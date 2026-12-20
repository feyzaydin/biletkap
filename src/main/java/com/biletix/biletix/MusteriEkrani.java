package com.biletix.biletix;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import model.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.Locale;

/**
 * Müşteri ekranı (2. Kişi): Etkinlikler → Koltuk seçimi → Sepetim → (Ödeme: 3. Kişi) ; Biletlerim.
 * Koltuk durumu burada DEĞİŞTİRİLMEZ; sepete eklemek koltuğu doldurmaz (Bölüm 5).
 */
public final class MusteriEkrani {

    static final DateTimeFormatter TARIH = DateTimeFormatter.ofPattern("dd MMM yyyy, EEEE HH:mm", Locale.forLanguageTag("tr"));

    private final Stage pencere;
    private final Musteri musteri;
    private final Label lblDurum = Ui.etiket("", "durum");
    private final Tab tabSepet = new Tab();
    private final TableView<Bilet> tblSepet = new TableView<>();
    private final Label lblToplam = Ui.etiket("", "toplam");
    private final TableView<Bilet> tblBiletler = new TableView<>();

    private MusteriEkrani(Stage pencere) {
        this.pencere = pencere;
        this.musteri = Oturum.musteriGerekli();   // müşteri değilse ekran açılmaz
    }

    public static void goster(Stage pencere) { new MusteriEkrani(pencere).olustur(); }

    private void olustur() {
        Button cikis = Ui.dugme("Çıkış", "dugme-cerceve", "dugme-kucuk");
        cikis.setOnAction(e -> { Oturum.kapat(); GirisEkrani.goster(pencere); });
        Label kim = Ui.etiket(musteri.getAdSoyad() + "  ·  " + musteri.getTelefonMaskeli(), "baslik-alt");

        tabSepet.setContent(sepetSayfasi());
        TabPane sekmeler = new TabPane(new Tab("Etkinlikler", etkinlikSayfasi()), tabSepet,
                new Tab("Biletlerim", biletlerimSayfasi()));
        sekmeler.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        sekmeler.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> yenile());

        HBox alt = new HBox(lblDurum);
        alt.getStyleClass().add("alt-cubuk");
        Ui.durum(lblDurum, "Hoş geldiniz, " + musteri.getAd() + ". Bir etkinlik seçip koltuklarınızı belirleyin.", null);

        BorderPane kok = Ui.temali(new BorderPane(sekmeler, Ui.baslik("Bilet Al", kim, cikis), null, alt, null));
        pencere.setTitle("Biletix – " + musteri.getKullaniciAdi());
        pencere.setScene(Ui.sahne(kok, 1250, 800));
        Ui.ortala(pencere);
        yenile();
    }

    // ================= ETKİNLİKLER =================

    private VBox etkinlikSayfasi() {
        TableView<Etkinlik> t = new TableView<>();
        t.getStyleClass().add("tablo");
        t.getColumns().add(sutun("TARİH", e -> e.getDate().format(TARIH), 230));
        t.getColumns().add(sutun("ETKİNLİK", Etkinlik::getName, 230));
        t.getColumns().add(sutun("TÜR", Etkinlik::getTur, 90));
        t.getColumns().add(sutun("MEKAN", e -> VeriDeposu.mekanBul(e.getPlace()).map(Mekan::getName).orElse("-")
                + " · " + e.getPlace().getName(), 250));
        t.getColumns().add(sutun("FİYAT", e -> Ui.tl(e.getPrice()), 100));
        t.getColumns().add(sutun("YAŞ", e -> e.getAge_limit() == 0 ? "Genel" : e.getAge_limit() + "+", 70));
        t.getColumns().add(sutun("BOŞ KOLTUK", e -> String.valueOf(e.getPlace().getKoltuks().size() - e.getDoluKoltukSayisi()), 100));
        t.setItems(FXCollections.observableArrayList(EtkinlikKatalogu.getInstance().getEvents().stream()
                .filter(e -> e.getDate().isAfter(LocalDateTime.now()))      // geçmiş etkinliğe bilet satılmaz
                .sorted(Comparator.comparing(Etkinlik::getDate)).toList()));
        t.setPlaceholder(new Label("Satışta etkinlik yok."));
        VBox.setVgrow(t, Priority.ALWAYS);

        Button sec = Ui.dugme("Koltuk Seç", "dugme-kirmizi");
        sec.disableProperty().bind(t.getSelectionModel().selectedItemProperty().isNull());
        sec.setOnAction(e -> koltukSec(t.getSelectionModel().getSelectedItem()));
        t.setRowFactory(tv -> {
            TableRow<Etkinlik> r = new TableRow<>();
            r.setOnMouseClicked(ev -> { if (ev.getClickCount() == 2 && !r.isEmpty()) koltukSec(r.getItem()); });
            return r;
        });

        HBox ust = new HBox(10, Ui.etiket("Satıştaki Etkinlikler", "kart-baslik"), Ui.bosluk(),
                Ui.etiket("Çift tıklayarak da koltuk seçebilirsiniz", "ipucu"), sec);
        ust.setAlignment(Pos.CENTER_LEFT);
        return kart(ust, t);
    }

    private void koltukSec(Etkinlik e) {
        String mekan = VeriDeposu.mekanBul(e.getPlace()).map(Mekan::getName).orElse("");
        KoltukSecimi.ac(pencere, e, mekan, Oturum.getSepet());
        yenile();
    }

    // ================= SEPET =================

    private VBox sepetSayfasi() {
        tblSepet.getStyleClass().add("tablo");
        tblSepet.getColumns().add(sutun("ETKİNLİK", b -> b.getEtkinlik().getName(), 260));
        tblSepet.getColumns().add(sutun("TARİH", b -> b.getEtkinlik().getDate().format(TARIH), 230));
        tblSepet.getColumns().add(sutun("KOLTUK", b -> b.getKoltuk().getKod(), 80));
        tblSepet.getColumns().add(sutun("KATEGORİ", b -> kategoriAdi(b.getKategori()), 100));
        tblSepet.getColumns().add(sutun("FİYAT", b -> Ui.tl(b.fiyatHesapla()), 110));
        tblSepet.setPlaceholder(new Label("Sepetiniz boş."));
        VBox.setVgrow(tblSepet, Priority.ALWAYS);

        Button cikar = Ui.dugme("Seçileni Çıkar", "dugme-cerceve");
        cikar.disableProperty().bind(tblSepet.getSelectionModel().selectedItemProperty().isNull());
        cikar.setOnAction(e -> { Oturum.getSepet().biletCikar(tblSepet.getSelectionModel().getSelectedItem()); yenile(); });
        Button bosalt = Ui.dugme("Sepeti Boşalt", "dugme-cerceve");
        bosalt.setOnAction(e -> { Oturum.getSepet().temizle(); yenile(); });
        Button ode = Ui.dugme("Ödemeye Geç", "dugme-kirmizi");
        ode.setOnAction(e -> odemeyeGec());

        HBox alt = new HBox(10, cikar, bosalt, Ui.bosluk(), Ui.etiket("TOPLAM", "alan-etiketi"), lblToplam, ode);
        alt.setAlignment(Pos.CENTER_LEFT);
        return kart(new HBox(Ui.etiket("Sepetim", "kart-baslik")), tblSepet, alt);
    }

    /**
     * Sözleşme Bölüm 6: "Ödemeye geç" → EkranYoneticisi.goster("odeme") → SatisYoneticisi.satinAl(...).
     * Bu sınıflar 3. Kişi'ye ait ve henüz yok; o yüzden koltuk doldurulmaz, bilet müşteriye eklenmez.
     */
    private void odemeyeGec() {
        if (Oturum.getSepet().isBos()) { Ui.durum(lblDurum, "Sepetiniz boş.", "hata"); return; }
        Alert a = new Alert(Alert.AlertType.INFORMATION);
        a.initOwner(pencere);
        a.setTitle("Ödeme");
        a.setHeaderText("Toplam: " + Ui.tl(Oturum.getSepet().toplamTutar()));
        a.setContentText("Ödeme ekranı ve SatisYoneticisi 3. Kişi tarafından eklenecek.\n"
                + "Sepetiniz hazır; ödeme modülü bağlandığında satın alma buradan tamamlanacak.");
        a.showAndWait();
    }

    // ================= BİLETLERİM =================

    private VBox biletlerimSayfasi() {
        tblBiletler.getStyleClass().add("tablo");
        tblBiletler.getColumns().add(sutun("ETKİNLİK", b -> b.getEtkinlik().getName(), 260));
        tblBiletler.getColumns().add(sutun("TARİH", b -> b.getEtkinlik().getDate().format(TARIH), 230));
        tblBiletler.getColumns().add(sutun("KOLTUK", b -> b.getKoltuk().getKod(), 80));
        tblBiletler.getColumns().add(sutun("KATEGORİ", b -> kategoriAdi(b.getKategori()), 100));
        tblBiletler.getColumns().add(sutun("FİYAT", b -> Ui.tl(b.fiyatHesapla()), 110));
        tblBiletler.getColumns().add(sutun("DURUM", b -> b.getDurum() == RezervasyonDurumu.AKTIF ? "Aktif" : "İade edildi", 100));
        tblBiletler.setPlaceholder(new Label("Henüz satın alınmış biletiniz yok."));
        VBox.setVgrow(tblBiletler, Priority.ALWAYS);
        return kart(new HBox(10, Ui.etiket("Biletlerim", "kart-baslik"), Ui.bosluk(),
                Ui.etiket("Kimlik: " + musteri.getTcMaskeli() + "  ·  " + musteri.getEposta(), "ipucu")), tblBiletler);
    }

    // ================= Ortak =================

    private void yenile() {
        Sepet s = Oturum.getSepet();
        tblSepet.setItems(FXCollections.observableArrayList(s.getBiletler()));
        lblToplam.setText(Ui.tl(s.toplamTutar()));
        tabSepet.setText("Sepetim (" + s.getBiletler().size() + ")");
        tblBiletler.setItems(FXCollections.observableArrayList(musteri.getBiletler()));
    }

    static String kategoriAdi(BiletKategorisi k) {
        return switch (k) { case STANDART -> "Standart"; case VIP -> "VIP"; case OGRENCI -> "Öğrenci"; };
    }

    private static <T> TableColumn<T, String> sutun(String ad, java.util.function.Function<T, String> f, double gen) {
        TableColumn<T, String> c = new TableColumn<>(ad);
        c.setCellValueFactory(d -> new SimpleStringProperty(f.apply(d.getValue())));
        c.setPrefWidth(gen);
        return c;
    }

    private static VBox kart(javafx.scene.Node... icerik) {
        VBox k = new VBox(12, icerik);
        k.getStyleClass().add("kart");
        VBox.setVgrow(k, Priority.ALWAYS);
        VBox sayfa = new VBox(k);
        sayfa.setPadding(new Insets(20, 24, 20, 24));
        return sayfa;
    }
}
