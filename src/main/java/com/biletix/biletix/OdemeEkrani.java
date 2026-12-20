package com.biletix.biletix;

import exception.BiletSistemiException;
import exception.GecersizKuponException;
import exception.OdemeBasarisizException;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import model.Bilet;
import model.Musteri;
import model.Sepet;
import odeme.CuzdanServisi;
import odeme.DijitalCuzdanOdeme;
import odeme.HavaleOdeme;
import odeme.KrediKartiOdeme;
import odeme.Odeme;
import satis.Fatura;
import satis.IndirimKuponu;
import satis.KuponServisi;
import satis.SatisYoneticisi;

import java.math.BigDecimal;
import java.time.Year;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * Ödeme ekranı (3. Kişi): yöntem seçimi, kupon, onay.
 * <p>
 * Bu ekran hiçbir karar vermez: kontrolleri ve satışı SatisYoneticisi yapar; ekran sadece sorar ve
 * sonucu gösterir. Kart numarası ve CVV hiçbir alanda saklanmaz; her denemeden sonra CVV, başarılı
 * ödemeden sonra tüm kart alanları temizlenir.
 */
final class OdemeEkrani {

    private final Musteri musteri;
    private final Sepet sepet;
    private final Stage pencere = new Stage();
    private final Label lblDurum = Ui.etiket("", "durum");
    private final Label lblAra = Ui.etiket("", "hucre-kalin");
    private final Label lblIndirim = Ui.etiket("-", "hucre-kalin");
    private final Label lblToplam = Ui.etiket("", "toplam");
    private final Button btnOde = Ui.dugme("", "dugme-kirmizi");
    private final ToggleGroup yontem = new ToggleGroup();

    // Kredi kartı
    private final TextField txtKartSahibi = alan("Kart üzerindeki ad soyad");
    private final TextField txtKartNo = alan("0000 0000 0000 0000");
    private final ComboBox<String> cmbAy = new ComboBox<>();
    private final ComboBox<Integer> cmbYil = new ComboBox<>();
    private final PasswordField txtCvv = new PasswordField();
    // Havale
    private final TextField txtGonderen = alan("Gönderen ad soyad");
    private final TextField txtIban = alan("TR00 0000 0000 0000 0000 0000 00");
    // Kupon
    private final TextField txtKupon = alan("Kupon kodu");
    private String uygulananKupon;

    private Fatura sonuc;

    private OdemeEkrani(Musteri musteri, Sepet sepet) {
        this.musteri = musteri;
        this.sepet = sepet;
    }

    /** Ödeme penceresini açar; ödeme tamamlanırsa faturayı döner. */
    static Optional<Fatura> ac(Window sahip, Musteri musteri, Sepet sepet) {
        OdemeEkrani e = new OdemeEkrani(musteri, sepet);
        e.olustur(sahip);
        e.pencere.showAndWait();
        return Optional.ofNullable(e.sonuc);
    }

    /** Ad alanlarına sadece harf ve boşluk yazılabilir, en fazla 50 karakter. */
    private static void sadeceHarf(TextField t) {
        t.setTextFormatter(new TextFormatter<String>(d ->
                d.getControlNewText().matches("[\\p{L} ]{0,50}") ? d : null));
    }

    private void olustur(Window sahip) {
        sadeceHarf(txtKartSahibi);
        sadeceHarf(txtGonderen);
        VBox sol = new VBox(14, ozetKarti(), kuponKarti());
        sol.setPrefWidth(400);
        VBox sag = new VBox(14, yontemKarti());
        HBox.setHgrow(sag, Priority.ALWAYS);
        HBox orta = new HBox(18, sol, sag);
        orta.setPadding(new Insets(20, 24, 12, 24));

        Button iptal = Ui.dugme("Vazgeç", "dugme-cerceve");
        iptal.setOnAction(e -> { kartAlanlariniTemizle(); pencere.close(); });
        btnOde.setDefaultButton(true);
        btnOde.setOnAction(e -> ode());
        HBox alt = new HBox(10, lblDurum, Ui.bosluk(), iptal, btnOde);
        alt.setAlignment(Pos.CENTER_LEFT);
        alt.getStyleClass().add("alt-cubuk");

        BorderPane kok = Ui.temali(new BorderPane(orta, Ui.baslik("Ödeme"), null, alt, null));
        pencere.initOwner(sahip);
        pencere.initModality(Modality.WINDOW_MODAL);
        pencere.setTitle("Biletix – Ödeme");
        pencere.setScene(Ui.sahne(kok, 980, 640));
        pencere.setOnCloseRequest(e -> kartAlanlariniTemizle());
        tutarlariGuncelle();
        Ui.durum(lblDurum, "Ödeme yöntemini seçip bilgilerinizi girin.", null);
    }

    // ================= ÖZET =================

    private VBox ozetKarti() {
        VBox satirlar = new VBox(6);
        for (Bilet b : sepet.getBiletler()) {
            Label ad = Ui.etiket(b.getEtkinlik().getName() + " · " + b.getKoltuk().getKod()
                    + " · " + MusteriEkrani.kategoriAdi(b.getKategori()));
            ad.setMaxWidth(260);
            HBox h = new HBox(8, ad, Ui.bosluk(), Ui.etiket(Ui.tl(b.fiyatHesapla()), "hucre-kalin"));
            satirlar.getChildren().add(h);
        }
        javafx.scene.Node liste = satirlar;
        if (sepet.getBiletler().size() > 6) {   // çok bilet varsa kaydırılabilir liste
            ScrollPane kaydir = new ScrollPane(satirlar);
            kaydir.setFitToWidth(true);
            kaydir.setPrefHeight(170);
            liste = kaydir;
        }

        GridPane toplamlar = new GridPane();
        toplamlar.setHgap(10);
        toplamlar.setVgap(6);
        toplamlar.addRow(0, Ui.etiket("ARA TOPLAM", "alan-etiketi"), lblAra);
        toplamlar.addRow(1, Ui.etiket("İNDİRİM", "alan-etiketi"), lblIndirim);
        toplamlar.addRow(2, Ui.etiket("ÖDENECEK", "alan-etiketi"), lblToplam);
        return kart(Ui.etiket("Sipariş Özeti (" + sepet.getBiletler().size() + " bilet)", "kart-baslik"),
                liste, new Separator(), toplamlar, Ui.etiket("Fiyatlara KDV dahildir.", "ipucu"));
    }

    private VBox kuponKarti() {
        txtKupon.setTextFormatter(new TextFormatter<String>(d ->
                d.getControlNewText().length() > 20 ? null : d));
        Button uygula = Ui.dugme("Uygula", "dugme-lacivert");
        uygula.setOnAction(e -> kuponUygula());
        HBox satir = new HBox(8, txtKupon, uygula);
        HBox.setHgrow(txtKupon, Priority.ALWAYS);
        return kart(Ui.etiket("İndirim Kuponu", "kart-baslik"), satir,
                Ui.etiket("Geçerli kuponları \"Kampanyalar\" sekmesinde görebilirsiniz.", "ipucu"));
    }

    private void kuponUygula() {
        if (txtKupon.getText().isBlank()) {
            uygulananKupon = null;
            tutarlariGuncelle();
            return;
        }
        try {
            IndirimKuponu k = KuponServisi.dogrula(txtKupon.getText(), musteri);
            uygulananKupon = k.getKod();
            Ui.durum(lblDurum, "%" + k.getYuzde() + " indirim uygulandı.", "basari");
        } catch (GecersizKuponException ex) {
            uygulananKupon = null;
            Ui.durum(lblDurum, ex.getMessage(), "hata");
        }
        tutarlariGuncelle();
    }

    private BigDecimal indirimTutari() {
        BigDecimal ara = sepet.toplamTutar();
        if (uygulananKupon == null) return BigDecimal.ZERO;
        return KuponServisi.tumKuponlar().stream().filter(k -> k.getKod().equals(uygulananKupon))
                .findFirst().map(k -> k.indirimHesapla(ara)).orElse(BigDecimal.ZERO);
    }

    private void tutarlariGuncelle() {
        BigDecimal ara = sepet.toplamTutar();
        BigDecimal indirim = indirimTutari();
        BigDecimal toplam = ara.subtract(indirim);
        lblAra.setText(Ui.tl(ara));
        lblIndirim.setText(indirim.signum() == 0 ? "-" : "− " + Ui.tl(indirim) + " (" + uygulananKupon + ")");
        lblToplam.setText(Ui.tl(toplam));
        btnOde.setText(Ui.tl(toplam) + " Öde");
    }

    // ================= YÖNTEM =================

    private VBox yontemKarti() {
        RadioButton rKart = secenek("Kredi Kartı"), rHavale = secenek("Havale / EFT"), rCuzdan = secenek("Dijital Cüzdan");
        HBox secenekler = new HBox(18, rKart, rHavale, rCuzdan);

        VBox kart = kartFormu(), havale = havaleFormu(), cuzdan = cuzdanFormu();
        StackPane formlar = new StackPane(kart, havale, cuzdan);
        formlar.setAlignment(Pos.TOP_LEFT);
        kart.visibleProperty().bind(rKart.selectedProperty());
        havale.visibleProperty().bind(rHavale.selectedProperty());
        cuzdan.visibleProperty().bind(rCuzdan.selectedProperty());
        rKart.setSelected(true);

        Label guven = Ui.etiket("🔒 Kart ödemeleri bankanızın 3D Secure doğrulamasıyla onaylanır. "
                + "Kart numarası ve CVV kaydedilmez; faturada yalnızca son 4 hane görünür.", "ipucu");
        guven.setWrapText(true);
        VBox k = kart(Ui.etiket("Ödeme Yöntemi", "kart-baslik"), secenekler, new Separator(), formlar, guven);
        VBox.setVgrow(formlar, Priority.ALWAYS);
        return k;
    }

    private VBox kartFormu() {
        txtKartNo.setTextFormatter(new TextFormatter<String>(d ->
                d.getControlNewText().matches("[0-9 ]{0,19}") ? d : null));
        txtCvv.getStyleClass().add("giris");
        txtCvv.setPromptText("•••");
        txtCvv.setTextFormatter(new TextFormatter<String>(d -> d.getControlNewText().matches("\\d{0,3}") ? d : null));
        txtCvv.setPrefWidth(90);
        cmbAy.getItems().addAll(IntStream.rangeClosed(1, 12).mapToObj(i -> String.format("%02d", i)).toList());
        int buYil = Year.now().getValue();
        cmbYil.getItems().addAll(IntStream.rangeClosed(buYil, buYil + 10).boxed().toList());
        cmbAy.setPromptText("Ay");
        cmbYil.setPromptText("Yıl");
        cmbAy.getStyleClass().add("giris");
        cmbYil.getStyleClass().add("giris");

        HBox sktCvv = new HBox(10, dikey("SON KULLANMA", new HBox(6, cmbAy, cmbYil)), dikey("CVV", txtCvv));
        return new VBox(8, dikey("KART SAHİBİ", txtKartSahibi), dikey("KART NUMARASI", txtKartNo), sktCvv,
                Ui.etiket("Demo: 4242 4242 4242 4242 → onaylanır · 4000 0000 0000 0002 → banka reddeder", "ipucu"));
    }

    private VBox havaleFormu() {
        txtIban.setTextFormatter(new TextFormatter<String>(d ->
                d.getControlNewText().matches("[A-Za-z0-9 ]{0,34}") ? d : null));
        return new VBox(8, dikey("GÖNDEREN", txtGonderen), dikey("IBAN", txtIban),
                Ui.etiket("Demo IBAN: TR33 0006 1005 1978 6457 8413 26", "ipucu"));
    }

    private VBox cuzdanFormu() {
        Label bakiye = Ui.etiket(Ui.tl(CuzdanServisi.bakiye(musteri.getId())), "toplam");
        return new VBox(8, Ui.etiket("CÜZDAN BAKİYENİZ", "alan-etiketi"), bakiye,
                Ui.etiket("Ödeme tutarı bakiyenizden düşülür; iadeler bakiyenize geri yüklenir.", "ipucu"));
    }

    // ================= ÖDE =================

    private void ode() {
        try {
            // Sepette yaş sınırlı etkinlik var ve doğum tarihi bilinmiyorsa (eski hesaplar) bir kez sorulur.
            if (satis.YasKontrolu.dogumTarihiGerekli(musteri, sepet.getBiletler()) && !dogumTarihiSor()) return;
            Odeme o = odemeNesnesi();
            // Kredi kartında önce banka doğrulaması (3D Secure): kod, ödenecek tutara bağlıdır.
            if (o instanceof KrediKartiOdeme kart) {
                BigDecimal tutar = sepet.toplamTutar().subtract(indirimTutari());
                String hata = BankaDogrulamaEkrani.dogrula(pencere, kart, tutar);
                if (hata != null) { Ui.durum(lblDurum, hata, "hata"); return; }
            }
            sonuc = SatisYoneticisi.getInstance().satinAl(musteri, sepet, o, uygulananKupon);
            kartAlanlariniTemizle();
            pencere.close();
        } catch (exception.KoltukDoluException ex) {
            // Koltuk bu arada satıldıysa sepetten çıkarılır; kalan biletlerle devam edilebilir.
            sepet.getBiletler().stream().filter(b -> b.getKoltuk().getKod().equals(ex.getKoltukKodu()))
                    .forEach(sepet::biletCikar);
            Ui.durum(lblDurum, ex.getKoltukKodu() + " koltuğu az önce satıldı ve sepetinizden çıkarıldı."
                    + (sepet.isBos() ? " Sepetiniz boş." : " Kalan biletlerle ödemeyi tekrar deneyebilirsiniz."), "hata");
            tutarlariGuncelle();
            if (sepet.isBos()) btnOde.setDisable(true);
        } catch (BiletSistemiException | SecurityException ex) {
            // Kullanıcıya sadece sade mesaj; teknik ayrıntı gösterilmez.
            Ui.durum(lblDurum, ex.getMessage(), "hata");
        } finally {
            txtCvv.clear();   // CVV her denemeden sonra silinir
        }
    }

    /** Doğum tarihini sorar ve kaydeder; vazgeçilirse false. */
    private boolean dogumTarihiSor() {
        Dialog<java.time.LocalDate> d = new Dialog<>();
        d.initOwner(pencere);
        d.setTitle("Doğum tarihi");
        d.setHeaderText("Sepetinizde yaş sınırlı bir etkinlik var. Lütfen doğum tarihinizi girin.\n"
                + "(Girişte kimlik kontrolü yapılabilir.)");
        DatePicker dp = Ui.tarihSecici(null);
        d.getDialogPane().setContent(dp);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        d.setResultConverter(b -> b == ButtonType.OK ? dp.getValue() : null);
        java.util.Optional<java.time.LocalDate> t = d.showAndWait();
        if (t.isEmpty()) return false;
        try {
            satis.YasKontrolu.kaydet(musteri.getId(), t.get());
            return true;
        } catch (IllegalArgumentException ex) {
            Ui.durum(lblDurum, ex.getMessage(), "hata");
            return false;
        }
    }

    private Odeme odemeNesnesi() throws OdemeBasarisizException {
        String secili = ((RadioButton) yontem.getSelectedToggle()).getText();
        return switch (secili) {
            case "Kredi Kartı" -> {
                if (cmbAy.getValue() == null || cmbYil.getValue() == null)
                    throw new OdemeBasarisizException("Son kullanma tarihini seçin.");
                yield new KrediKartiOdeme(txtKartSahibi.getText(), txtKartNo.getText(),
                        Integer.parseInt(cmbAy.getValue()), cmbYil.getValue(), txtCvv.getText());
            }
            case "Havale / EFT" -> new HavaleOdeme(txtGonderen.getText(), txtIban.getText());
            default -> new DijitalCuzdanOdeme(musteri.getId());
        };
    }

    private void kartAlanlariniTemizle() {
        txtKartNo.clear();
        txtCvv.clear();
    }

    // ================= Yardımcılar =================

    private RadioButton secenek(String ad) {
        RadioButton r = new RadioButton(ad);
        r.setToggleGroup(yontem);
        r.setStyle("-fx-font-weight: bold;");
        return r;
    }

    private static TextField alan(String ipucu) {
        TextField t = new TextField();
        t.setPromptText(ipucu);
        t.getStyleClass().add("giris");
        return t;
    }

    private static VBox dikey(String etiket, javafx.scene.Node alan) {
        return new VBox(4, Ui.etiket(etiket, "alan-etiketi"), alan);
    }

    private static VBox kart(javafx.scene.Node... icerik) {
        VBox k = new VBox(10, icerik);
        k.getStyleClass().add("kart");
        return k;
    }
}
