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
    private final Label lblDurum = Ui.etiket("", "durum");
    private final Tab tabSepet = new Tab();
    private final TableView<Bilet> tblSepet = new TableView<>();
    private final Label lblToplam = Ui.etiket("", "toplam");
    private final TableView<Bilet> tblBiletler = new TableView<>();
    private final CheckBox chkIadeler = new CheckBox("İade edilenleri göster");   // 3. Kişi

    private MusteriEkrani(Stage pencere) {
        this.pencere = pencere;
        Oturum.musteriGerekli();   // müşteri değilse ekran açılmaz
    }

    /** Alanda tutulmaz: ortak veritabanından veri tazelenince müşteri nesnesi değişir. */
    private static Musteri musteri() { return Oturum.musteriGerekli(); }

    public static void goster(Stage pencere) { new MusteriEkrani(pencere).olustur(); }

    private void olustur() {
        Button cikis = Ui.dugme("Çıkış", "dugme-cerceve", "dugme-kucuk");
        cikis.setOnAction(e -> { Oturum.kapat(); GirisEkrani.goster(pencere); });
        Label kim = Ui.etiket(musteri().getAdSoyad() + "  ·  " + musteri().getTelefonMaskeli(), "baslik-alt");

        tabSepet.setContent(sepetSayfasi());
        TabPane sekmeler = new TabPane(new Tab("Etkinlikler", etkinlikSayfasi()), tabSepet,
                new Tab("Biletlerim", biletlerimSayfasi()),
                KampanyaSayfasi.sekme(musteri()),   // 3. Kişi: kuponlar
                ProfilSayfasi.sekme(pencere, () -> kim.setText(musteri().getAdSoyad() + "  ·  " + musteri().getTelefonMaskeli())));
        sekmeler.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        sekmeler.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> { kayit.KayitServisi.tazele(); yenile(); });

        HBox alt = new HBox(lblDurum);
        alt.getStyleClass().add("alt-cubuk");
        Ui.durum(lblDurum, "Hoş geldiniz, " + musteri().getAd() + ". Bir etkinlik seçip koltuklarınızı belirleyin.", null);
        int cikan = satis.SepetDeposu.sonTemizlenen();   // 3. Kişi: kayıtlı sepetten bayat biletler
        if (cikan > 0)
            Ui.durum(lblDurum, "Hoş geldiniz, " + musteri().getAd() + ". Sepetinizdeki " + cikan
                    + " bilet artık satın alınamadığı (satıldı / etkinlik geçti) için çıkarıldı.", "hata");

        BorderPane kok = Ui.temali(new BorderPane(sekmeler, Ui.baslik("Bilet Al", kim, cikis), null, alt, null));
        pencere.setTitle("Biletix – " + musteri().getKullaniciAdi());
        pencere.setScene(Ui.sahne(kok, 1250, 800));
        Ui.ortala(pencere);
        yenile();
    }

    // ================= ETKİNLİKLER =================

    /**
     * Satıştaki etkinlikler afişli kartlar halinde (3. Kişi: tablo yerine galeri).
     * Geçmiş etkinliklere bilet satılmaz; kart tıklanınca koltuk seçimi açılır.
     */
    private final FlowPane galeri = new FlowPane(18, 18);

    /** Kartları yeniden çizer (boş koltuk sayıları satış/iade sonrası güncel kalsın). */
    private void galeriDoldur() {
        galeri.getChildren().clear();
        EtkinlikKatalogu.getInstance().getEvents().stream()
                .filter(e -> e.getDate().isAfter(LocalDateTime.now()))      // geçmiş etkinliğe bilet satılmaz
                .sorted(Comparator.comparing(Etkinlik::getDate))
                .forEach(e -> galeri.getChildren().add(etkinlikKarti(e)));
        if (galeri.getChildren().isEmpty()) galeri.getChildren().add(new Label("Satışta etkinlik yok."));
    }

    private VBox etkinlikSayfasi() {
        galeri.setPadding(new Insets(4));
        galeriDoldur();

        ScrollPane kaydir = new ScrollPane(galeri);
        kaydir.setFitToWidth(true);
        kaydir.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(kaydir, Priority.ALWAYS);

        HBox ust = new HBox(10, Ui.etiket("Satıştaki Etkinlikler", "kart-baslik"), Ui.bosluk(),
                Ui.etiket("Bir etkinliğe tıklayarak koltuğunuzu seçin", "ipucu"));
        ust.setAlignment(Pos.CENTER_LEFT);
        return kart(ust, kaydir);
    }

    private VBox etkinlikKarti(Etkinlik e) {
        final double gen = 220, yuk = 315;
        javafx.scene.Node gorsel;
        javafx.scene.image.Image img = AfisDeposu.gorsel(e.getPoster(), gen, yuk);
        if (img != null) {
            javafx.scene.image.ImageView iv = new javafx.scene.image.ImageView(img);
            iv.setFitWidth(gen);
            iv.setFitHeight(yuk);
            iv.setPreserveRatio(false);
            javafx.scene.shape.Rectangle kirp = new javafx.scene.shape.Rectangle(gen, yuk);
            kirp.setArcWidth(16);
            kirp.setArcHeight(16);
            iv.setClip(kirp);
            gorsel = iv;
        } else {
            Label yer = Ui.etiket(e.getTur(), "afis-yer-tutucu");
            StackPane kutu = new StackPane(yer);
            kutu.setPrefSize(gen, yuk);
            kutu.setStyle("-fx-background-color: #E8EBF2; -fx-background-radius: 8;");
            gorsel = kutu;
        }

        Label rozet = Ui.etiket(e.getTur(), "tur-rozet", "tur-" + e.getTur().toLowerCase(Locale.forLanguageTag("tr")));
        Label ad = Ui.etiket(e.getName(), "kart-baslik");
        ad.setStyle("-fx-font-size: 15px; -fx-text-fill: #0D0D0D;");
        ad.setWrapText(true);
        ad.setMaxWidth(gen);
        Label tarih = Ui.etiket(e.getDate().format(TARIH), "ipucu");
        Label mekan = Ui.etiket(VeriDeposu.mekanBul(e.getPlace()).map(Mekan::getName).orElse("-")
                + " · " + e.getPlace().getName(), "ipucu");
        mekan.setMaxWidth(gen);
        int bos = e.getPlace().getKoltuks().size() - e.getDoluKoltukSayisi();
        Label fiyat = Ui.etiket(Ui.tl(e.getPrice()), "toplam");
        fiyat.setStyle("-fx-font-size: 17px;");
        Label ek = Ui.etiket((e.getAge_limit() == 0 ? "Genel" : e.getAge_limit() + "+") + " · " + bos + " boş koltuk", "ipucu");
        HBox altSatir = new HBox(8, fiyat, Ui.bosluk(), ek);
        altSatir.setAlignment(Pos.CENTER_LEFT);
        Button sec = Ui.dugme(bos > 0 ? "Koltuk Seç" : "Tükendi", "dugme-kirmizi");
        sec.setMaxWidth(Double.MAX_VALUE);
        sec.setDisable(bos <= 0);
        sec.setOnAction(ev -> koltukSec(e));

        VBox k = new VBox(8, gorsel, rozet, ad, tarih, mekan, altSatir, sec);
        k.getStyleClass().add("kart");
        k.setPrefWidth(gen + 30);
        k.setMaxWidth(gen + 30);
        k.setStyle("-fx-padding: 14;");
        gorsel.setOnMouseClicked(ev -> { if (bos > 0) koltukSec(e); });
        gorsel.setCursor(javafx.scene.Cursor.HAND);
        return k;
    }

    private void koltukSec(Etkinlik e) {
        kayit.KayitServisi.tazele();   // koltuk planı güncel açılsın
        EtkinlikKatalogu.getInstance().bul(e.getId()).ifPresentOrElse(guncel -> {
            String mekan = VeriDeposu.mekanBul(guncel.getPlace()).map(Mekan::getName).orElse("");
            KoltukSecimi.ac(pencere, guncel, mekan, Oturum.getSepet());
        }, () -> Ui.durum(lblDurum, e.getName() + " artık satışta değil.", "hata"));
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
     * Sözleşme Bölüm 6: "Ödemeye geç" → ödeme ekranı (3. Kişi) → SatisYoneticisi.satinAl(...).
     * Koltuklar ancak ödeme başarılı olunca SatisYoneticisi tarafından doldurulur.
     */
    private void odemeyeGec() {
        int once = Oturum.getSepet().getBiletler().size();
        if (kayit.KayitServisi.tazele() && Oturum.getSepet().getBiletler().size() < once) {
            yenile();
            Ui.durum(lblDurum, "Sepetinizdeki bazı koltuklar az önce satıldı ve çıkarıldı. Sepetinizi kontrol edin.", "hata");
            return;
        }
        if (Oturum.getSepet().isBos()) { Ui.durum(lblDurum, "Sepetiniz boş.", "hata"); return; }
        OdemeEkrani.ac(pencere, musteri(), Oturum.getSepet()).ifPresentOrElse(f -> {
            yenile();
            Ui.durum(lblDurum, "Ödeme başarılı. Fatura no: " + f.getNo(), "basari");
            FaturaEkrani.goster(pencere, f);
        }, this::yenile);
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

        // 3. Kişi: iade düğmesi. Kurallar (sahiplik, 24 saat, çift iade) SatisYoneticisi'nde denetlenir.
        Button iade = Ui.dugme("Seçili Bileti İade Et", "dugme-cerceve");
        iade.disableProperty().bind(tblBiletler.getSelectionModel().selectedItemProperty().isNull());
        iade.setOnAction(e -> iadeEt(tblBiletler.getSelectionModel().getSelectedItem()));
        Button fatura = Ui.dugme("Faturayı Göster", "dugme-cerceve");
        fatura.disableProperty().bind(tblBiletler.getSelectionModel().selectedItemProperty().isNull());
        fatura.setOnAction(e -> satis.SatisYoneticisi.getInstance()
                .faturaBul(tblBiletler.getSelectionModel().getSelectedItem())
                .ifPresent(f -> FaturaEkrani.goster(pencere, f)));
        Label ipucu = Ui.etiket("Etkinliğe 24 saatten fazla varken iade edebilirsiniz; ücret ödeme yönteminize geri yatar.", "ipucu");
        ipucu.setWrapText(true);
        ipucu.setMinWidth(0);
        HBox.setHgrow(ipucu, Priority.ALWAYS);
        fatura.setMinWidth(Region.USE_PREF_SIZE);
        iade.setMinWidth(Region.USE_PREF_SIZE);
        Button goster = Ui.dugme("Bileti Göster (QR)", "dugme-kirmizi");   // 3. Kişi: dijital bilet
        goster.setMinWidth(Region.USE_PREF_SIZE);
        goster.disableProperty().bind(tblBiletler.getSelectionModel().selectedItemProperty().isNull());
        goster.setOnAction(e -> BiletEkrani.goster(pencere, tblBiletler.getSelectionModel().getSelectedItem()));
        HBox alt = new HBox(10, ipucu, goster, fatura, iade);
        alt.setAlignment(Pos.CENTER_LEFT);
        chkIadeler.setOnAction(e -> yenile());
        // İade edilen biletler soluk görünür (geçmiş kaydı olarak kalır).
        tblBiletler.setRowFactory(tv -> new TableRow<>() {
            @Override protected void updateItem(Bilet b, boolean bos) {
                super.updateItem(b, bos);
                setOpacity(!bos && b != null && b.getDurum() != RezervasyonDurumu.AKTIF ? 0.5 : 1);
            }
        });

        return kart(new HBox(10, Ui.etiket("Biletlerim", "kart-baslik"), chkIadeler, Ui.bosluk(),
                Ui.etiket("Kimlik: " + musteri().getTcMaskeli() + "  ·  " + musteri().getEposta(), "ipucu")), tblBiletler, alt);
    }

    private void iadeEt(Bilet b) {
        if (b.getDurum() != RezervasyonDurumu.AKTIF) { Ui.durum(lblDurum, "Bu bilet zaten iade edilmiş.", "hata"); return; }
        Alert onay = new Alert(Alert.AlertType.CONFIRMATION,
                b.getEtkinlik().getName() + " · " + b.getKoltuk().getKod() + " biletini iade etmek istiyor musunuz?",
                ButtonType.YES, ButtonType.NO);
        onay.initOwner(pencere);
        onay.setHeaderText("Bilet iadesi");
        if (onay.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) return;
        try {
            java.math.BigDecimal tutar = satis.SatisYoneticisi.getInstance().iadeEt(musteri(), b);
            Ui.durum(lblDurum, "İade tamamlandı: " + Ui.tl(tutar) + " ödeme yönteminize geri yatırıldı.", "basari");
        } catch (exception.BiletSistemiException | SecurityException ex) {
            Ui.durum(lblDurum, ex.getMessage(), "hata");
        }
        yenile();
    }

    // ================= Ortak =================

    private void yenile() {
        Sepet s = Oturum.getSepet();
        tblSepet.setItems(FXCollections.observableArrayList(s.getBiletler()));
        lblToplam.setText(Ui.tl(s.toplamTutar()));
        tabSepet.setText("Sepetim (" + s.getBiletler().size() + ")");
        // 3. Kişi: iade edilenler varsayılan olarak gizli; refresh() ile durum sütunu da güncellenir
        // (aynı Bilet nesneleri tekrar verildiğinde tablo hücreleri kendini yenilemiyordu).
        tblBiletler.setItems(FXCollections.observableArrayList(musteri().getBiletler().stream()
                .filter(b -> chkIadeler.isSelected() || b.getDurum() == RezervasyonDurumu.AKTIF).toList()));
        tblBiletler.refresh();
        tblSepet.refresh();
        galeriDoldur();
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
