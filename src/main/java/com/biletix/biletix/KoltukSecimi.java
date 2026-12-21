package com.biletix.biletix;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import model.*;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Müşterinin koltuk seçtiği pencere (2. Kişi). Salon, 1. Kişi'nin SalonCizimi ile aynı düzende çizilir.
 * Seçilen koltuklar için bilet nesneleri oluşturulup SEPETE eklenir; koltuk doldurulmaz (Bölüm 5).
 */
final class KoltukSecimi {

    private final Etkinlik etkinlik;
    private final Sepet sepet;
    private final Set<Koltuk> secili = new LinkedHashSet<>();
    private final Label lblSecim = Ui.etiket("", "durum");
    private final Label lblSecimUst = Ui.etiket("", "durum");
    private final ComboBox<BiletKategorisi> cmbKategori = new ComboBox<>();

    private KoltukSecimi(Etkinlik etkinlik, Sepet sepet) { this.etkinlik = etkinlik; this.sepet = sepet; }

    static void ac(Window sahip, Etkinlik etkinlik, String mekanAdi, Sepet sepet) {
        new KoltukSecimi(etkinlik, sepet).goster(sahip, mekanAdi);
    }

    private void goster(Window sahip, String mekanAdi) {
        Pane cizim = SalonCizimi.ciz(etkinlik.getPlace(), this::koltukDugumu);
        Group grup = new Group(cizim);
        StackPane tutucu = new StackPane(grup);
        ScrollPane kaydirma = new ScrollPane(tutucu);
        kaydirma.getStyleClass().add("sayfa");
        kaydirma.setPannable(true);
        VBox.setVgrow(kaydirma, Priority.ALWAYS);
        javafx.geometry.Rectangle2D ekran = javafx.stage.Screen.getPrimary().getVisualBounds();
        double olcek = Math.min(1, Math.min((Math.min(1200, ekran.getWidth() * 0.95) - 150) / Math.max(1, cizim.prefWidth(-1)),
                (Math.min(860, ekran.getHeight() * 0.95) - 380) / Math.max(1, cizim.prefHeight(-1))));
        olcek = Math.max(0.35, olcek);
        cizim.setScaleX(olcek);
        cizim.setScaleY(olcek);

        // Öğrenci bileti yalnızca onaylı öğrenciye sunulur; asıl kontrol SatisYoneticisi'nde.
        boolean ogrenci = Oturum.getKullanici() instanceof Musteri m && satis.OgrenciOnayi.ogrenciMi(m);
        cmbKategori.getItems().add(BiletKategorisi.STANDART);
        if (ogrenci) cmbKategori.getItems().add(BiletKategorisi.OGRENCI);
        cmbKategori.setValue(BiletKategorisi.STANDART);
        cmbKategori.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(BiletKategorisi k) { return k == null ? "" : MusteriEkrani.kategoriAdi(k); }
            @Override public BiletKategorisi fromString(String s) { return null; }
        });
        cmbKategori.setOnAction(e -> secimiYaz());

        HBox lejant = new HBox(16,
                lejant("Boş", "koltuk"), lejant("Boş VIP", "koltuk", "koltuk-vip"),
                lejant("Seçili", "koltuk", "koltuk-secili"), lejant("Sepette", "koltuk", "koltuk-sepette"),
                lejant("Dolu", "koltuk", "koltuk-dolu"), Ui.bosluk(),
                Ui.etiket("VIP OLMAYAN KOLTUKLAR İÇİN", "alan-etiketi"), cmbKategori);
        lejant.setAlignment(Pos.CENTER_LEFT);

        Button ekleUst = Ui.dugme("Sepete Ekle", "dugme-kirmizi");
        HBox ustEylem = new HBox(10, lblSecimUst, Ui.bosluk(), ekleUst);
        ustEylem.setAlignment(Pos.CENTER_LEFT);
        lblSecimUst.textProperty().bind(lblSecim.textProperty());
        lblSecim.getStyleClass().addListener((javafx.collections.ListChangeListener<String>) c ->
                lblSecimUst.getStyleClass().setAll(lblSecim.getStyleClass()));

        VBox kart = new VBox(12, ustEylem, new HBox(8, Ui.etiket(mekanAdi + " · " + etkinlik.getPlace().getName(), "kart-baslik"),
                Ui.bosluk(), Ui.etiket("Temel fiyat " + Ui.tl(etkinlik.getPrice()) + " · VIP ×1,5 · "
                        + (ogrenci ? "Öğrenci %50 indirimli (etkinlik başına 1)" : "Öğrenci indirimi için Profilim'den onay alın"), "ipucu")),
                new Separator(), lejant, kaydirma);
        kart.getStyleClass().add("kart");
        VBox.setVgrow(kart, Priority.ALWAYS);
        VBox icerik = new VBox(kart);
        icerik.setPadding(new Insets(20, 24, 20, 24));

        Stage p = new Stage();
        Button iptal = Ui.dugme("Vazgeç", "dugme-cerceve");
        iptal.setCancelButton(true);
        iptal.setOnAction(e -> p.close());
        Button ekle = Ui.dugme("Sepete Ekle", "dugme-kirmizi");
        ekle.setOnAction(e -> { if (sepeteEkle()) p.close(); });
        ekleUst.setOnAction(ekle.getOnAction());
        HBox alt = new HBox(10, lblSecim, Ui.bosluk(), iptal, ekle);
        alt.setAlignment(Pos.CENTER_LEFT);
        alt.getStyleClass().add("alt-cubuk");
        secimiYaz();

        BorderPane kok = Ui.temali(new BorderPane(icerik, Ui.baslik("Koltuk Seçimi", Ui.etiket(etkinlik.getName(), "rozet")),
                null, alt, null));
        p.initOwner(sahip);
        p.initModality(Modality.WINDOW_MODAL);
        p.setTitle("Biletix – Koltuk Seçimi – " + etkinlik.getName());
        p.setScene(Ui.sahne(kok, 1200, 860));
        p.showAndWait();
    }

    private Node koltukDugumu(Koltuk k) {
        Label l = Ui.etiket(String.valueOf(k.getNumber()), "koltuk");
        if (k.isVip()) l.getStyleClass().add("koltuk-vip");
        if (etkinlik.isDolu(k)) {
            l.getStyleClass().add("koltuk-dolu");
            l.setTooltip(new Tooltip(k.getKod() + " · Dolu"));
        } else if (sepetteMi(k)) {
            l.getStyleClass().add("koltuk-sepette");
            l.setTooltip(new Tooltip(k.getKod() + " · Sepetinizde"));
        } else {
            l.setTooltip(new Tooltip(k.getKod() + (k.isVip() ? " · VIP" : "") + " · Boş"));
            l.setOnMouseClicked(e -> {
                if (secili.remove(k)) l.getStyleClass().remove("koltuk-secili");
                else if (secili.size() + sepet.getBiletler().size() >= Sepet.AZAMI_BILET)
                    Ui.durum(lblSecim, "Sepete en fazla " + Sepet.AZAMI_BILET + " bilet eklenebilir.", "hata");
                else { secili.add(k); l.getStyleClass().add("koltuk-secili"); }
                secimiYaz();
            });
        }
        return l;
    }

    private boolean sepetteMi(Koltuk k) {
        return sepet.getBiletler().stream().anyMatch(b ->
                b.getEtkinlik().getId().equals(etkinlik.getId()) && b.getKoltuk().getKod().equals(k.getKod()));
    }

    private void secimiYaz() {
        if (secili.isEmpty()) { Ui.durum(lblSecim, "Koltuk seçmek için üzerine tıklayın.", null); return; }
        java.math.BigDecimal toplam = java.math.BigDecimal.ZERO;
        for (Koltuk k : secili) toplam = toplam.add(biletOlustur(k).fiyatHesapla());
        Ui.durum(lblSecim, "Seçilen: " + String.join(", ", secili.stream().map(Koltuk::getKod).toList())
                + "  ·  " + Ui.tl(toplam), "basari");
    }

    /** VIP koltuğa VIPBilet; diğerlerine seçilen kategori (Standart / Öğrenci). */
    private Bilet biletOlustur(Koltuk k) {
        if (k.isVip()) return new VIPBilet(etkinlik, k);
        return cmbKategori.getValue() == BiletKategorisi.OGRENCI ? new OgrenciBilet(etkinlik, k) : new StandartBilet(etkinlik, k);
    }

    private boolean sepeteEkle() {
        if (secili.isEmpty()) { Ui.durum(lblSecim, "Önce en az bir koltuk seçin.", "hata"); return false; }
        try {
            java.util.List<Bilet> yeni = secili.stream().map(this::biletOlustur).toList();
            java.util.List<Bilet> hepsi = new java.util.ArrayList<>(sepet.getBiletler());
            hepsi.addAll(yeni);
            satis.OgrenciOnayi.biletSiniri(Oturum.musteriGerekli(), hepsi);   // sepete hiçbiri eklenmeden denetlenir
            yeni.forEach(sepet::biletEkle);
            return true;
        } catch (exception.BiletSistemiException | RuntimeException ex) {
            Ui.durum(lblSecim, ex.getMessage(), "hata");
            return false;
        }
    }

    private static HBox lejant(String ad, String... siniflar) {
        Label kutu = Ui.etiket("", siniflar);
        kutu.setMouseTransparent(true);
        HBox h = new HBox(6, kutu, Ui.etiket(ad, "sayac"));
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }
}
