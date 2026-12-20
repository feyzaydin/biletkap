package com.biletix.biletix;

import guvenlik.GuvenlikLogu;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.stage.Window;
import guvenlik.GirisKorumasi;
import javafx.stage.FileChooser;
import model.Kullanici;
import model.Musteri;
import model.RezervasyonDurumu;
import rapor.CsvYazici;
import rapor.RaporServisi;
import satis.Fatura;
import rapor.RaporServisi.EtkinlikRaporu;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Raporlar ve Yönetim penceresi (3. Kişi): genel bakış, etkinlikler, satışlar, kullanıcılar, güvenlik.
 * Veriyi RaporServisi verir; yetki kontrolü de orada yapılır (müşteri bu pencereyi açsa bile veri gelmez).
 * Kişisel veriler (TC, telefon, e-posta) yönetici ekranında da maskelidir: en az yetki / veri minimizasyonu.
 */
final class RaporEkrani {
    private static final DateTimeFormatter TARIH = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter ZAMAN = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final Kullanici isteyen;
    private final Stage pencere = new Stage();
    private final TabPane sekmeler = new TabPane();
    private final Label lblDurum = Ui.etiket("", "durum");

    private RaporEkrani(Kullanici isteyen) { this.isteyen = isteyen; }

    static void ac(Window sahip) {
        RaporEkrani r = new RaporEkrani(Oturum.getKullanici());
        r.olustur(sahip);
    }

    private void olustur(Window sahip) {
        Button yenile = Ui.dugme("Yenile", "dugme-cerceve", "dugme-kucuk");
        yenile.setOnAction(e -> doldur());
        sekmeler.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        HBox alt = new HBox(lblDurum);
        alt.getStyleClass().add("alt-cubuk");
        BorderPane kok = Ui.temali(new BorderPane(sekmeler, Ui.baslik("Raporlar & Yönetim", yenile), null, alt, null));
        pencere.initOwner(sahip);
        pencere.setTitle("Biletix – Raporlar ve Yönetim");
        pencere.setScene(Ui.sahne(kok, 1200, 820));
        doldur();
        pencere.show();
    }

    private void doldur() {
        int secili = Math.max(0, sekmeler.getSelectionModel().getSelectedIndex());
        sekmeler.getTabs().clear();
        try {
            RaporServisi.Ozet oz = RaporServisi.ozet(isteyen);
            List<EtkinlikRaporu> satirlar = RaporServisi.etkinlikRaporlari(isteyen);
            Map<String, BigDecimal> turGeliri = RaporServisi.turBazindaGelir(isteyen);

            HBox kutular = new HBox(12,
                    kutu("NET GELİR", Ui.tl(oz.netGelir()), "lacivert"),
                    kutu("SATILAN BİLET", String.valueOf(oz.satilanBilet()), null),
                    kutu("İADE", oz.iadeEdilenBilet() + " bilet · " + Ui.tl(oz.iadeTutari()), "kirmizi"),
                    kutu("SATIŞ (FATURA)", String.valueOf(oz.faturaSayisi()), null),
                    kutu("DAVETİYE", String.valueOf(oz.davetiye()), null),
                    kutu("ORTALAMA DOLULUK", String.format("%%%.0f", oz.ortalamaDoluluk() * 100), null));

            HBox grafikler = new HBox(16, pasta(turGeliri), cubuk(satirlar));
            HBox.setHgrow(grafikler.getChildren().get(1), Priority.ALWAYS);

            // Rol tabanlı erişim (en az yetki): ORGANIZATOR / kapı görevlisi kişisel verileri, kuponları ve
            // güvenlik kayıtlarını görmez. Aynı kontroller servislerde de yapılır.
            boolean admin = isteyen.getRol() == model.Rol.ADMIN;
            sekmeler.getTabs().addAll(
                    new Tab("Genel Bakış", sayfa(kutular, grafikler)),
                    new Tab("Etkinlikler", sayfa(tablo(satirlar))),
                    new Tab("Satışlar", sayfa(satislarKarti(RaporServisi.faturalar(isteyen)))));
            if (admin) sekmeler.getTabs().addAll(
                    new Tab("Kullanıcılar", sayfa(kullanicilarKarti(RaporServisi.kullanicilar(isteyen)))),
                    new Tab("Kuponlar", sayfa(kuponlarKarti())));
            sekmeler.getTabs().add(new Tab("Kapı Kontrol", sayfa(kapiKarti())));
            if (admin) sekmeler.getTabs().add(new Tab("Güvenlik", sayfa(guvenlikKarti())));
            sekmeler.getSelectionModel().select(secili);
        } catch (SecurityException ex) {
            sekmeler.getTabs().add(new Tab("Yetki", sayfa(Ui.etiket(ex.getMessage(), "durum", "hata"))));
        }
    }

    private static VBox sayfa(javafx.scene.Node... icerik) {
        VBox v = new VBox(16, icerik);
        v.setPadding(new Insets(20, 24, 20, 24));
        return v;
    }

    private static VBox kutu(String ad, String deger, String renk) {
        Label d = Ui.etiket(deger, "istatistik-deger");
        if (renk != null) d.getStyleClass().add(renk);
        VBox v = new VBox(Ui.etiket(ad, "istatistik-ad"), d);
        v.getStyleClass().add("istatistik");
        HBox.setHgrow(v, Priority.ALWAYS);
        v.setMaxWidth(Double.MAX_VALUE);
        return v;
    }

    private static VBox pasta(Map<String, BigDecimal> turGeliri) {
        PieChart p = new PieChart();
        turGeliri.forEach((tur, gelir) -> {
            if (gelir.signum() > 0) p.getData().add(new PieChart.Data(tur + " (" + Ui.tl(gelir) + ")", gelir.doubleValue()));
        });
        p.setLegendVisible(false);
        p.setLabelsVisible(true);
        p.setPrefSize(440, 420);
        Label bos = Ui.etiket("Henüz satış yok.", "ipucu");
        return kart("Türe Göre Gelir", p.getData().isEmpty() ? bos : p);
    }

    private static VBox cubuk(List<EtkinlikRaporu> satirlar) {
        CategoryAxis x = new CategoryAxis();
        NumberAxis y = new NumberAxis(0, 100, 20);
        y.setLabel("Doluluk %");
        BarChart<String, Number> b = new BarChart<>(x, y);
        XYChart.Series<String, Number> seri = new XYChart.Series<>();
        for (EtkinlikRaporu r : satirlar)
            seri.getData().add(new XYChart.Data<>(kisalt(r.ad()), Math.round(r.dolulukOrani() * 100)));
        b.getData().add(seri);
        for (XYChart.Data<String, Number> d : seri.getData())
            if (d.getNode() != null) d.getNode().setStyle("-fx-bar-fill: #1B2A5E;");   // tema laciverti
        x.setTickLabelRotation(-25);
        b.setLegendVisible(false);
        b.setAnimated(false);
        b.setPrefHeight(420);
        return kart("Etkinlik Doluluk Oranları", b);
    }

    private VBox tablo(List<EtkinlikRaporu> satirlar) {
        TableView<EtkinlikRaporu> t = new TableView<>(FXCollections.observableArrayList(satirlar));
        t.getStyleClass().add("tablo");
        t.getColumns().add(sutun("TARİH", r -> r.tarih().format(TARIH), 100));
        t.getColumns().add(sutun("ETKİNLİK", EtkinlikRaporu::ad, 240));
        t.getColumns().add(sutun("TÜR", EtkinlikRaporu::tur, 90));
        t.getColumns().add(sutun("SATILAN", r -> String.valueOf(r.satilanBilet()), 80));
        t.getColumns().add(sutun("İADE", r -> String.valueOf(r.iadeEdilenBilet()), 60));
        t.getColumns().add(sutun("DOLU / KAPASİTE", r -> r.doluKoltuk() + " / " + r.kapasite(), 120));
        t.getColumns().add(sutun("DOLULUK", r -> String.format("%%%.0f", r.dolulukOrani() * 100), 80));
        t.getColumns().add(sutun("NET GELİR", r -> Ui.tl(r.netGelir()), 120));
        t.setPrefHeight(520);
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        Button csv = Ui.dugme("CSV olarak dışa aktar", "dugme-cerceve", "dugme-kucuk");
        csv.setOnAction(e -> csvKaydet("etkinlikler",
                List.of("Tarih", "Etkinlik", "Tür", "Satılan", "İade", "Dolu", "Kapasite", "Doluluk %", "Net gelir (TL)"),
                satirlar.stream().map(r -> List.of(r.tarih().format(TARIH), r.ad(), r.tur(),
                        String.valueOf(r.satilanBilet()), String.valueOf(r.iadeEdilenBilet()),
                        String.valueOf(r.doluKoltuk()), String.valueOf(r.kapasite()),
                        String.format("%.0f", r.dolulukOrani() * 100), r.netGelir().toPlainString())).toList()));
        return kart("Etkinlik Bazında Satışlar", t, new HBox(Ui.bosluk(), csv));
    }

    // ================= SATIŞLAR =================

    private VBox satislarKarti(List<Fatura> faturalar) {
        TextField ara = new TextField();
        ara.setPromptText("Fatura no ya da müşteri adı ara…");
        ara.getStyleClass().add("giris");
        ara.setPrefWidth(320);

        TableView<Fatura> t = new TableView<>(FXCollections.observableArrayList(faturalar));
        t.getStyleClass().add("tablo");
        t.getColumns().add(sutun("FATURA NO", Fatura::getNo, 140));
        t.getColumns().add(sutun("TARİH", f -> f.getTarih().format(ZAMAN), 130));
        t.getColumns().add(sutun("MÜŞTERİ", Fatura::getMusteriAdSoyad, 160));
        t.getColumns().add(sutun("BİLET", f -> String.valueOf(f.getBiletler().size()), 60));
        t.getColumns().add(sutun("KUPON", f -> f.getKuponKodu() == null ? "-" : f.getKuponKodu(), 100));
        t.getColumns().add(sutun("TOPLAM", f -> Ui.tl(f.getToplam()), 110));
        t.getColumns().add(sutun("İADE", f -> f.getIadeEdilenTutar().signum() == 0 ? "-" : Ui.tl(f.getIadeEdilenTutar()), 100));
        t.getColumns().add(sutun("ÖDEME", f -> f.getOdeme().getYontemAdi() + " · " + f.getOdeme().getMaskeliBilgi(), 260));
        t.setPrefHeight(470);
        t.setPlaceholder(new Label("Henüz satış yok."));
        ara.textProperty().addListener((o, eski, yeni) -> {
            String q = yeni.strip().toLowerCase(java.util.Locale.forLanguageTag("tr"));
            t.setItems(FXCollections.observableArrayList(faturalar.stream().filter(f -> q.isEmpty()
                    || f.getNo().toLowerCase().contains(q)
                    || f.getMusteriAdSoyad().toLowerCase(java.util.Locale.forLanguageTag("tr")).contains(q)).toList()));
        });

        Button goster = Ui.dugme("Faturayı Göster", "dugme-cerceve", "dugme-kucuk");
        goster.disableProperty().bind(t.getSelectionModel().selectedItemProperty().isNull());
        goster.setOnAction(e -> FaturaEkrani.goster(pencere, t.getSelectionModel().getSelectedItem()));
        t.setRowFactory(tv -> {
            TableRow<Fatura> r = new TableRow<>();
            r.setOnMouseClicked(ev -> { if (ev.getClickCount() == 2 && !r.isEmpty()) FaturaEkrani.goster(pencere, r.getItem()); });
            return r;
        });
        Button csv = Ui.dugme("CSV olarak dışa aktar", "dugme-cerceve", "dugme-kucuk");
        csv.setOnAction(e -> csvKaydet("satislar",
                List.of("Fatura no", "Tarih", "Müşteri", "Bilet", "Kupon", "Toplam (TL)", "İade (TL)", "Net (TL)", "Ödeme"),
                t.getItems().stream().map(f -> List.of(f.getNo(), f.getTarih().format(ZAMAN), f.getMusteriAdSoyad(),
                        String.valueOf(f.getBiletler().size()), f.getKuponKodu() == null ? "" : f.getKuponKodu(),
                        f.getToplam().toPlainString(), f.getIadeEdilenTutar().toPlainString(),
                        f.getNetTutar().toPlainString(), f.getOdeme().getYontemAdi() + " " + f.getOdeme().getMaskeliBilgi())).toList()));

        HBox ust = new HBox(10, ara, Ui.bosluk(), Ui.etiket(faturalar.size() + " kayıt", "sayac"));
        ust.setAlignment(Pos.CENTER_LEFT);
        HBox altSatir = new HBox(10, Ui.etiket("Çift tıklayarak faturayı açabilirsiniz.", "ipucu"), Ui.bosluk(), goster, csv);
        if (isteyen.getRol() == model.Rol.ADMIN) {
            Button iade = Ui.dugme("Yönetici İadesi…", "dugme-cerceve", "dugme-kucuk");
            iade.disableProperty().bind(t.getSelectionModel().selectedItemProperty().isNull());
            iade.setOnAction(e -> yoneticiIadesi(t.getSelectionModel().getSelectedItem()));
            Button davetiye = Ui.dugme("Davetiye Oluştur…", "dugme-lacivert", "dugme-kucuk");
            davetiye.setOnAction(e -> davetiyeOlustur());
            altSatir.getChildren().addAll(iade, davetiye);
        }
        altSatir.setAlignment(Pos.CENTER_LEFT);
        return kart("Satışlar ve Davetiyeler", ust, t, altSatir);
    }

    /** Kural dışı iade: bilet seçimi + zorunlu gerekçe. Kurallar ve yetki SatisYoneticisi'nde. */
    private void yoneticiIadesi(Fatura f) {
        List<model.Bilet> aktif = f.getBiletler().stream().filter(b -> b.getDurum() == RezervasyonDurumu.AKTIF).toList();
        if (aktif.isEmpty()) { Ui.durum(lblDurum, "Bu faturada iade edilecek aktif bilet yok.", "hata"); return; }
        ComboBox<model.Bilet> bilet = new ComboBox<>(FXCollections.observableArrayList(aktif));
        bilet.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(model.Bilet b) { return b == null ? "" : b.getEtkinlik().getName() + " · " + b.getKoltuk().getKod(); }
            @Override public model.Bilet fromString(String s) { return null; }
        });
        bilet.getSelectionModel().selectFirst();
        TextArea gerekce = new TextArea();
        gerekce.setPromptText("Gerekçe (zorunlu, en az 10 karakter) — ör. 'Müşteri hastane raporu iletti'");
        gerekce.setPrefRowCount(3);
        gerekce.setWrapText(true);
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(pencere);
        d.setTitle("Yönetici iadesi");
        d.setHeaderText(f.getNo() + " · " + f.getMusteriAdSoyad() + "\nKural dışı iade: 24 saat kuralı uygulanmaz. "
                + "İşlem adınızla ve gerekçesiyle güvenlik kaydına yazılır.");
        d.getDialogPane().setContent(new VBox(8, Ui.etiket("BİLET", "alan-etiketi"), bilet, Ui.etiket("GEREKÇE", "alan-etiketi"), gerekce));
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        if (d.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        try {
            BigDecimal tutar = satis.SatisYoneticisi.getInstance().yoneticiIadesi(bilet.getValue(), gerekce.getText(), isteyen);
            Ui.durum(lblDurum, "İade yapıldı: " + Ui.tl(tutar) + " (" + f.getNo() + ")", "basari");
            doldur();
        } catch (exception.BiletSistemiException | SecurityException ex) {
            Ui.durum(lblDurum, ex.getMessage(), "hata");
        }
    }

    /** Ücretsiz davetiye: etkinlik, boş koltuk, müşteri ve gerekçe seçilir. */
    private void davetiyeOlustur() {
        ComboBox<model.Etkinlik> etkinlik = new ComboBox<>(FXCollections.observableArrayList(
                model.EtkinlikKatalogu.getInstance().getEvents().stream()
                        .filter(e -> e.getDate().isAfter(java.time.LocalDateTime.now()))
                        .sorted(java.util.Comparator.comparing(model.Etkinlik::getDate)).toList()));
        etkinlik.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(model.Etkinlik e) { return e == null ? "" : e.getName() + " · " + e.getDate().format(TARIH); }
            @Override public model.Etkinlik fromString(String s) { return null; }
        });
        ComboBox<model.Koltuk> koltuk = new ComboBox<>();
        koltuk.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(model.Koltuk k) { return k == null ? "" : k.getKod() + (k.isVip() ? " (VIP)" : ""); }
            @Override public model.Koltuk fromString(String s) { return null; }
        });
        etkinlik.valueProperty().addListener((o, a, e) -> koltuk.setItems(e == null ? FXCollections.observableArrayList()
                : FXCollections.observableArrayList(e.getPlace().getKoltuks().stream().filter(k -> !e.isDolu(k)).toList())));
        ComboBox<model.Musteri> musteri = new ComboBox<>(FXCollections.observableArrayList(
                model.KullaniciDeposu.getInstance().getKullanicilar().stream()
                        .filter(k -> k instanceof model.Musteri).map(k -> (model.Musteri) k).toList()));
        musteri.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(model.Musteri m) { return m == null ? "" : m.getKullaniciAdi() + " · " + m.getAdSoyad(); }
            @Override public model.Musteri fromString(String s) { return null; }
        });
        TextField gerekce = new TextField();
        gerekce.setPromptText("Gerekçe (zorunlu) — ör. 'Basın - Örnek Gazetesi'");
        for (javafx.scene.control.Control c : List.of(etkinlik, koltuk, musteri, gerekce)) c.setMaxWidth(Double.MAX_VALUE);

        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(pencere);
        d.setTitle("Davetiye oluştur");
        d.setHeaderText("Ücretsiz bilet. Raporlarda satıştan ayrı sayılır; işlem adınızla güvenlik kaydına yazılır.");
        d.getDialogPane().setContent(new VBox(8,
                Ui.etiket("ETKİNLİK", "alan-etiketi"), etkinlik, Ui.etiket("BOŞ KOLTUK", "alan-etiketi"), koltuk,
                Ui.etiket("MÜŞTERİ", "alan-etiketi"), musteri, Ui.etiket("GEREKÇE", "alan-etiketi"), gerekce));
        d.getDialogPane().setPrefWidth(460);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        if (d.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        try {
            Fatura f = satis.SatisYoneticisi.getInstance().davetiyeOlustur(etkinlik.getValue(), koltuk.getValue(),
                    musteri.getValue(), gerekce.getText(), isteyen);
            Ui.durum(lblDurum, "Davetiye oluşturuldu: " + f.getNo() + " → " + f.getMusteriAdSoyad(), "basari");
            doldur();
        } catch (exception.BiletSistemiException | SecurityException ex) {
            Ui.durum(lblDurum, ex.getMessage(), "hata");
        }
    }

    // ================= KULLANICILAR =================

    private VBox kullanicilarKarti(List<Kullanici> kullanicilar) {
        TableView<Kullanici> t = new TableView<>(FXCollections.observableArrayList(kullanicilar));
        t.getStyleClass().add("tablo");
        t.getColumns().add(sutun("KULLANICI ADI", Kullanici::getKullaniciAdi, 140));
        t.getColumns().add(sutun("AD SOYAD", Kullanici::getAdSoyad, 160));
        t.getColumns().add(sutun("ROL", k -> k.getRol().toString(), 110));
        t.getColumns().add(sutun("TC", Kullanici::getTcMaskeli, 110));
        t.getColumns().add(sutun("TELEFON", Kullanici::getTelefonMaskeli, 120));
        t.getColumns().add(sutun("E-POSTA", k -> epostaMaskeli(k.getEposta()), 170));
        t.getColumns().add(sutun("BİLET", k -> k instanceof Musteri m
                ? String.valueOf(m.getBiletler().stream().filter(b -> b.getDurum() == RezervasyonDurumu.AKTIF).count()) : "-", 60));
        t.getColumns().add(sutun("DURUM", k -> GirisKorumasi.kilitDurumu(k.getKullaniciAdi())
                .map(d -> "🔒 Kilitli (" + d.toSeconds() + " sn)")
                .orElseGet(() -> GirisKorumasi.hataliDenemeSayisi(k.getKullaniciAdi()) > 0
                        ? "Aktif · " + GirisKorumasi.hataliDenemeSayisi(k.getKullaniciAdi()) + " hatalı deneme" : "Aktif"), 170));
        t.setPrefHeight(470);

        Button kilit = Ui.dugme("Kilidi Kaldır", "dugme-kirmizi", "dugme-kucuk");
        kilit.disableProperty().bind(t.getSelectionModel().selectedItemProperty().isNull());
        kilit.setOnAction(e -> {
            Kullanici k = t.getSelectionModel().getSelectedItem();
            try {
                GirisKorumasi.kilidiKaldir(k.getKullaniciAdi(), isteyen);
                Ui.durum(lblDurum, k.getKullaniciAdi() + " hesabının kilidi kaldırıldı.", "basari");
                t.refresh();
            } catch (SecurityException ex) {
                Ui.durum(lblDurum, ex.getMessage(), "hata");
            }
        });
        Label not = Ui.etiket("Hesaplar 3 hatalı girişte otomatik ve geçici kilitlenir (30 sn → 2 dk → 10 dk). "
                + "Kişisel veriler yönetici ekranında da maskelidir.", "ipucu");
        not.setWrapText(true);
        HBox.setHgrow(not, Priority.ALWAYS);
        Button personel = Ui.dugme("Görevli Hesabı Aç…", "dugme-lacivert", "dugme-kucuk");
        personel.setOnAction(e -> gorevliHesabiAc());
        return kart("Kullanıcılar (" + kullanicilar.size() + ")", t, new HBox(10, not, personel, kilit));
    }

    /** ADMIN, kapı görevlisi / organizatör hesabı açar (kayıt ekranı sadece müşteri açar). */
    private void gorevliHesabiAc() {
        TextField kAdi = new TextField(), ad = new TextField(), soyad = new TextField(), tc = new TextField(),
                tel = new TextField(), eposta = new TextField();
        PasswordField s1 = new PasswordField(), s2 = new PasswordField();
        kAdi.setPromptText("ör. kapi1");
        tel.setPromptText("5XXXXXXXXX");
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(6);
        String[] adlar = {"KULLANICI ADI", "AD", "SOYAD", "TC KİMLİK NO", "TELEFON", "E-POSTA", "ŞİFRE", "ŞİFRE (TEKRAR)"};
        javafx.scene.control.Control[] alanlar = {kAdi, ad, soyad, tc, tel, eposta, s1, s2};
        for (int i = 0; i < adlar.length; i++) { g.add(Ui.etiket(adlar[i], "alan-etiketi"), 0, i); g.add(alanlar[i], 1, i); }
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(pencere);
        d.setTitle("Görevli hesabı aç");
        d.setHeaderText("ORGANİZATÖR rolü: etkinlikler, raporlar, satışlar ve kapı kontrolü.\n"
                + "Kullanıcılar, kuponlar ve güvenlik kayıtlarını göremez (en az yetki).");
        d.getDialogPane().setContent(g);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        if (d.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        char[] p1 = s1.getText().toCharArray(), p2 = s2.getText().toCharArray();
        s1.clear();
        s2.clear();
        try {
            model.Organizator o = model.KullaniciDeposu.getInstance().organizatorOlustur(isteyen, kAdi.getText(), p1, p2,
                    ad.getText(), soyad.getText(), tc.getText(), tel.getText(), eposta.getText());
            kayit.KayitServisi.kaydetSessiz();
            Ui.durum(lblDurum, o.getKullaniciAdi() + " görevli hesabı açıldı.", "basari");
            doldur();
        } catch (IllegalArgumentException | SecurityException ex) {
            Ui.durum(lblDurum, ex.getMessage(), "hata");
        }
    }

    /** feyza.aydin@ornek.com → f***@ornek.com */
    private static String epostaMaskeli(String e) {
        int at = e.indexOf('@');
        return at <= 1 ? "***" + e.substring(Math.max(at, 0)) : e.charAt(0) + "***" + e.substring(at);
    }

    // ================= CSV =================

    private void csvKaydet(String ad, List<String> basliklar, List<List<String>> satirlar) {
        FileChooser fc = new FileChooser();
        fc.setTitle("CSV olarak kaydet");
        fc.setInitialFileName("biletix-" + ad + "-" + LocalDate.now() + ".csv");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV dosyası", "*.csv"));
        File f = fc.showSaveDialog(pencere);
        if (f == null) return;
        try {
            CsvYazici.yaz(f.toPath(), basliklar, new ArrayList<>(satirlar), isteyen.getKullaniciAdi());
            Ui.durum(lblDurum, f.getName() + " kaydedildi (" + satirlar.size() + " satır).", "basari");
        } catch (IOException ex) {
            Ui.durum(lblDurum, "Dosya kaydedilemedi: " + ex.getMessage(), "hata");
        }
    }

    // ================= KUPONLAR =================

    private VBox kuponlarKarti() {
        TableView<satis.IndirimKuponu> t = new TableView<>(FXCollections.observableArrayList(satis.KuponServisi.tumKuponlar()));
        t.getStyleClass().add("tablo");
        t.getColumns().add(sutun("KOD", satis.IndirimKuponu::getKod, 160));
        t.getColumns().add(sutun("İNDİRİM", k -> "%" + k.getYuzde(), 90));
        t.getColumns().add(sutun("SON GÜN", k -> k.getSonGecerlilik().format(TARIH), 120));
        t.getColumns().add(sutun("KULLANIM", k -> k.getKullanimSayisi() + " / " + k.getToplamLimit(), 110));
        t.getColumns().add(sutun("DURUM", k -> k.suresiDolduMu() ? "Süresi doldu"
                : k.getKalanKullanim() <= 0 ? "Tükendi" : "Aktif", 120));
        t.setPrefHeight(300);

        TextField kod = new TextField();
        kod.setPromptText("ör. BAHAR20");
        kod.getStyleClass().add("giris");
        kod.setTextFormatter(new TextFormatter<String>(c -> {
            c.setText(c.getText().toUpperCase(java.util.Locale.ROOT));
            return c.getControlNewText().matches("[A-Za-z0-9]{0,20}") ? c : null;
        }));
        Spinner<Integer> yuzde = new Spinner<>(1, 90, 10);
        yuzde.setEditable(true);
        yuzde.setPrefWidth(90);
        DatePicker son = Ui.tarihSecici(LocalDate.now().plusMonths(1));
        Spinner<Integer> limit = new Spinner<>(1, 100000, 100);
        limit.setEditable(true);
        limit.setPrefWidth(110);
        Button olustur = Ui.dugme("Kupon Oluştur", "dugme-kirmizi");
        olustur.setOnAction(e -> {
            try {
                satis.IndirimKuponu k = satis.KuponServisi.olustur(kod.getText(), yuzde.getValue(), son.getValue(),
                        limit.getValue(), isteyen);
                t.setItems(FXCollections.observableArrayList(satis.KuponServisi.tumKuponlar()));
                kod.clear();
                Ui.durum(lblDurum, k.getKod() + " oluşturuldu; müşteriler Kampanyalar sekmesinde görecek.", "basari");
                kayit.KayitServisi.kaydetSessiz();
            } catch (IllegalArgumentException | SecurityException ex) {
                Ui.durum(lblDurum, ex.getMessage(), "hata");
            }
        });
        HBox form = new HBox(12, alan("KUPON KODU", kod), alan("İNDİRİM %", yuzde), alan("SON GÜN", son),
                alan("KULLANIM HAKKI", limit), olustur);
        form.setAlignment(Pos.BOTTOM_LEFT);
        Label not = Ui.etiket("Kod 3-20 büyük harf/rakam olmalı, indirim en fazla %90. Her müşteri bir kuponu bir kez kullanabilir. "
                + "Oluşturulan her kupon güvenlik kaydına yazılır.", "ipucu");
        not.setWrapText(true);
        return kart("İndirim Kuponları", t, new Separator(), Ui.etiket("Yeni Kupon", "kart-baslik"), form, not);
    }

    private static VBox alan(String ad, javafx.scene.Node n) {
        return new VBox(4, Ui.etiket(ad, "alan-etiketi"), n);
    }

    // ================= KAPI KONTROL =================

    private VBox kapiKarti() {
        TextField giris = new TextField();
        giris.setPromptText("QR içeriği ya da kısa kod (ör. BX-7K2PQ-9QXMA)");
        giris.getStyleClass().add("giris");
        HBox.setHgrow(giris, Priority.ALWAYS);
        Label sonuc = new Label("Bileti okutun: QR görselini yükleyin ya da kısa kodu yazın.");
        sonuc.setWrapText(true);
        sonuc.setMaxWidth(Double.MAX_VALUE);
        sonuc.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-padding: 26; -fx-background-radius: 10;"
                + " -fx-background-color: #E8EBF2; -fx-text-fill: #5A6478;");

        java.util.function.Consumer<String> kontrol = metin -> {
            try {
                kapi.KapiKontrolu.Sonuc r = kapi.KapiKontrolu.okut(metin, isteyen);
                String renk = switch (r.durum()) {
                    case GECERLI -> "#1E8E3E";
                    case SAHTE -> "#E11D2E";
                    default -> "#E08A00";
                };
                String simge = switch (r.durum()) { case GECERLI -> "✅  "; case SAHTE -> "❌  "; default -> "⚠️  "; };
                sonuc.setText(simge + r.mesaj());
                sonuc.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-padding: 26; -fx-background-radius: 10;"
                        + " -fx-background-color: " + renk + "; -fx-text-fill: white;");
            } catch (SecurityException ex) {
                sonuc.setText(ex.getMessage());
            }
            giris.clear();
        };
        Button kontrolEt = Ui.dugme("Kontrol Et", "dugme-kirmizi");
        kontrolEt.setDefaultButton(true);
        kontrolEt.setOnAction(e -> kontrol.accept(giris.getText()));
        Button yukle = Ui.dugme("QR Görseli Yükle", "dugme-lacivert");
        yukle.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Görsel", "*.png", "*.jpg", "*.jpeg"));
            File f = fc.showOpenDialog(pencere);
            if (f == null) return;
            javafx.scene.image.Image img = new javafx.scene.image.Image(f.toURI().toString());
            int w = (int) img.getWidth(), h = (int) img.getHeight();
            String okunan = null;
            if (!img.isError() && w > 0 && h > 0) {
                int[] piksel = new int[w * h];
                img.getPixelReader().getPixels(0, 0, w, h, javafx.scene.image.PixelFormat.getIntArgbInstance(), piksel, 0, w);
                okunan = kapi.QrKod.oku(piksel, w, h);
            }
            if (okunan == null) {
                sonuc.setText("QR okunamadı. Görsel net değilse kısa kodu elle yazın.");
                return;
            }
            kontrol.accept(okunan);
        });
        HBox satir = new HBox(10, giris, kontrolEt, yukle);
        Label not = Ui.etiket("Bilet imzası Ed25519 ile doğrulanır. Geçerli bilet okutulunca \"kullanıldı\" işaretlenir; "
                + "aynı bilet ikinci kez okutulursa reddedilir ve yöneticiye alarm gider.", "ipucu");
        not.setWrapText(true);
        return kart("Kapı Kontrol", satir, sonuc, not);
    }

    /** Güvenlik kaydının hash zinciri sağlam mı + son olaylar. */
    private static VBox guvenlikKarti() {
        int bozuk = GuvenlikLogu.dogrula();
        Label durum = bozuk < 0
                ? Ui.etiket("✓ Güvenlik kaydı bütünlüğü sağlam (hash zinciri doğrulandı)", "durum", "basari")
                : Ui.etiket("✗ Güvenlik kaydı " + bozuk + ". satırda değiştirilmiş! Kayıtlara güvenmeyin.", "durum", "hata");
        if (bozuk >= 0) GuvenlikLogu.kaydet(GuvenlikLogu.Olay.LOG_BUTUNLUK_HATASI, "sistem", bozuk + ". satır");

        ListView<String> liste = new ListView<>(FXCollections.observableArrayList(
                GuvenlikLogu.sonKayitlar(25).stream().map(s -> s.replace("|", "   ·   ")).toList()));
        liste.setPrefHeight(480);
        liste.setPlaceholder(new Label("Henüz güvenlik olayı yok."));
        return kart("Güvenlik Olayları (son 25)", durum, liste);
    }

    private static String kisalt(String s) { return s.length() > 18 ? s.substring(0, 17) + "…" : s; }

    private static VBox kart(String baslik, javafx.scene.Node... icerik) {
        VBox k = new VBox(10, Ui.etiket(baslik, "kart-baslik"));
        k.getChildren().addAll(icerik);
        k.getStyleClass().add("kart");
        k.setAlignment(Pos.TOP_LEFT);
        return k;
    }

    private static <T> TableColumn<T, String> sutun(String ad, Function<T, String> f, double gen) {
        TableColumn<T, String> c = new TableColumn<>(ad);
        c.setCellValueFactory(d -> new SimpleStringProperty(f.apply(d.getValue())));
        c.setPrefWidth(gen);
        return c;
    }
}
