package com.biletix.biletix;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import model.Ilce;
import model.Mekan;
import model.Salon;
import model.SalonDuzeni;
import model.Sehir;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

public class MekanFormuController {


    // --- Mekan bilgileri ---
    @FXML private TextField txtMekanAdi;
    @FXML private ComboBox<Sehir> cmbSehir;
    @FXML private ComboBox<Ilce> cmbIlce;
    @FXML private TextArea txtAdres;

    // --- Salon bilgileri ---
    @FXML private TextField txtSalonAdi;
    @FXML private Spinner<Integer> spnSiraSayisi;
    @FXML private Spinner<Integer> spnKoltukSayisi;
    @FXML private Spinner<Integer> spnVipSira;
    @FXML private Spinner<Integer> spnAyakta;
    @FXML private ComboBox<SalonDuzeni> cmbDuzen;
    @FXML private Button btnSalonEkle;
    @FXML private ListView<Salon> lstSalonlar;

    // --- Alt çubuk ---
    @FXML private Label lblDurum;
    @FXML private Button btnKaydet;
    @FXML private Button btnIptal;

    private final ObservableList<Salon> salonlar = FXCollections.observableArrayList();
    private final List<Mekan> kaydedilenMekanlar = new ArrayList<>();

    /** Kaydedilen mekanı dışarıya (ör. katalog) iletmek için isteğe bağlı geri çağırım. */
    private Consumer<Mekan> onMekanKaydedildi;
    private Runnable onIptal;

    @FXML
    private void initialize() {
        // Şehirler
        cmbSehir.setItems(FXCollections.observableArrayList(Sehir.values()));
        cmbSehir.setConverter(new EnumConverter<>());
        cmbIlce.setConverter(new EnumConverter<>());
        cmbIlce.setDisable(true);

        // Şehir değişince ilçeleri filtrele
        cmbSehir.valueProperty().addListener((obs, eski, yeni) -> ilceleriDoldur(yeni));

        // VIP sıra sayısı toplam sıra sayısını geçemez
        spnSiraSayisi.valueProperty().addListener((obs, eski, yeni) -> vipSiniriniGuncelle(yeni));
        vipSiniriniGuncelle(spnSiraSayisi.getValue());

        // Elle yazılan değerler odak kaybında da işlensin
        for (Spinner<Integer> s : List.of(spnSiraSayisi, spnKoltukSayisi, spnVipSira, spnAyakta)) {
            s.focusedProperty().addListener((obs, eski, odakta) -> {
                if (!odakta) degeriIsle(s);
            });
        }

        // Salon düzeni: koltuk planının nasıl çizileceği
        cmbDuzen.setItems(FXCollections.observableArrayList(SalonDuzeni.values()));
        cmbDuzen.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(SalonDuzeni d, boolean empty) {
                super.updateItem(d, empty);
                setText(empty || d == null ? null : d.getAd() + "  —  " + d.getAciklama());
            }
        });
        cmbDuzen.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(SalonDuzeni d, boolean empty) {
                super.updateItem(d, empty);
                setText(empty || d == null ? null : d.getAd());
            }
        });
        cmbDuzen.setValue(SalonDuzeni.KLASIK);

        // Salon listesi
        lstSalonlar.setItems(salonlar);
        lstSalonlar.setPlaceholder(new Label("Henüz salon eklenmedi"));
        lstSalonlar.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Salon salon, boolean empty) {
                super.updateItem(salon, empty);
                setText(empty || salon == null ? null : salonOzeti(salon));
            }
        });

        // Seçili salonu Delete tuşu veya çift tıkla sil
        lstSalonlar.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DELETE || e.getCode() == KeyCode.BACK_SPACE) seciliSalonuSil();
        });
        lstSalonlar.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) seciliSalonuSil();
        });

        // Enter ile salon ekleme
        txtSalonAdi.setOnAction(e -> salonEkle());

        bilgi("Tüm alanları doldurup kaydedin.");
    }

    // ================= Olaylar =================

    @FXML
    private void salonEkle() {
        String ad = txtSalonAdi.getText() == null ? "" : txtSalonAdi.getText().trim();
        if (ad.isEmpty()) {
            hata("Salon adı boş olamaz.");
            txtSalonAdi.requestFocus();
            return;
        }
        boolean ayniAd = salonlar.stream().anyMatch(s -> s.getName().equalsIgnoreCase(ad));
        if (ayniAd) {
            hata("\"" + ad + "\" adında bir salon zaten var.");
            return;
        }

        int sira = degeriIsle(spnSiraSayisi);
        int koltuk = degeriIsle(spnKoltukSayisi);
        int vip = degeriIsle(spnVipSira);
        int ayakta = degeriIsle(spnAyakta);

        if (vip > sira) {
            hata("VIP sıra sayısı toplam sıra sayısından büyük olamaz.");
            return;
        }

        salonlar.add(new Salon(ad, sira, koltuk, vip, ayakta, cmbDuzen.getValue()));
        txtSalonAdi.clear();
        txtSalonAdi.requestFocus();
        basari("\"" + ad + "\" eklendi. Silmek için çift tıklayın.");
    }

    @FXML
    private void kaydet() {
        String ad = metin(txtMekanAdi);
        String adres = metin(txtAdres);
        Ilce ilce = cmbIlce.getValue();

        if (ad.isEmpty()) {
            hata("Mekan adı boş olamaz.");
            txtMekanAdi.requestFocus();
            return;
        }
        if (cmbSehir.getValue() == null) {
            hata("Lütfen bir şehir seçin.");
            cmbSehir.requestFocus();
            return;
        }
        if (ilce == null) {
            hata("Lütfen bir ilçe seçin.");
            cmbIlce.requestFocus();
            return;
        }
        if (adres.isEmpty()) {
            hata("Adres boş olamaz.");
            txtAdres.requestFocus();
            return;
        }
        if (salonlar.isEmpty()) {
            hata("En az bir salon ekleyin.");
            txtSalonAdi.requestFocus();
            return;
        }

        Mekan mekan = new Mekan(ad, ilce, adres);
        salonlar.forEach(mekan::addSalon);
        kaydedilenMekanlar.add(mekan);
        VeriDeposu.getMekanlar().add(mekan);
        if (onMekanKaydedildi != null) onMekanKaydedildi.accept(mekan);

        formuTemizle();
        basari("\"" + mekan.getName() + "\" kaydedildi (" + mekan.getSalons().size() + " salon).");
    }

    @FXML
    private void iptal() {
        if (onIptal != null) { onIptal.run(); return; }
        formuTemizle();
        bilgi("Form temizlendi.");
    }

    // ================= Dışarıya açık =================

    public void setOnMekanKaydedildi(Consumer<Mekan> geriCagirim) {
        this.onMekanKaydedildi = geriCagirim;
    }

    /** Ayarlanırsa İptal düğmesi formu temizlemek yerine bunu çalıştırır (ör. pencereyi kapatır). */
    public void setOnIptal(Runnable onIptal) {
        this.onIptal = onIptal;
    }

    public List<Mekan> getKaydedilenMekanlar() {
        return List.copyOf(kaydedilenMekanlar);
    }

    // ================= Yardımcılar =================

    private void ilceleriDoldur(Sehir sehir) {
        cmbIlce.getSelectionModel().clearSelection();
        cmbIlce.setValue(null);
        if (sehir == null) {
            cmbIlce.getItems().clear();
            cmbIlce.setDisable(true);
            return;
        }
        List<Ilce> ilceler = Arrays.stream(Ilce.values())
                .filter(i -> i.getSehir() == sehir)
                .toList();
        cmbIlce.setItems(FXCollections.observableArrayList(ilceler));
        cmbIlce.setDisable(ilceler.isEmpty());
        if (ilceler.isEmpty()) {
            hata(EnumConverter.guzelAd(sehir.name()) + " için tanımlı ilçe yok.");
        } else {
            bilgi("İlçe seçin.");
        }
    }

    private void vipSiniriniGuncelle(Integer siraSayisi) {
        if (siraSayisi == null) return;
        var fabrika = (SpinnerValueFactory.IntegerSpinnerValueFactory) spnVipSira.getValueFactory();
        fabrika.setMax(siraSayisi);
        if (fabrika.getValue() > siraSayisi) fabrika.setValue(siraSayisi);
    }

    /** Spinner'a elle yazılan metni değere çevirir; geçersizse eski değere döner. */
    private int degeriIsle(Spinner<Integer> spinner) {
        var fabrika = (SpinnerValueFactory.IntegerSpinnerValueFactory) spinner.getValueFactory();
        String yazi = spinner.getEditor().getText();
        try {
            int deger = Integer.parseInt(yazi.trim());
            deger = Math.max(fabrika.getMin(), Math.min(fabrika.getMax(), deger));
            fabrika.setValue(deger);
        } catch (NumberFormatException e) {
            // geçersiz giriş: mevcut değer korunur
        }
        spinner.getEditor().setText(String.valueOf(fabrika.getValue()));
        return fabrika.getValue();
    }

    private void seciliSalonuSil() {
        Salon secili = lstSalonlar.getSelectionModel().getSelectedItem();
        if (secili == null) return;
        salonlar.remove(secili);
        bilgi("\"" + secili.getName() + "\" kaldırıldı.");
    }

    private void formuTemizle() {
        txtMekanAdi.clear();
        txtAdres.clear();
        txtSalonAdi.clear();
        cmbSehir.setValue(null);
        salonlar.clear();
        spnSiraSayisi.getValueFactory().setValue(10);
        spnKoltukSayisi.getValueFactory().setValue(20);
        spnVipSira.getValueFactory().setValue(2);
        spnAyakta.getValueFactory().setValue(0);
        cmbDuzen.setValue(SalonDuzeni.KLASIK);
        txtMekanAdi.requestFocus();
    }

    private static String salonOzeti(Salon s) {
        int koltuk = s.getLine_number() * s.getSeats_per_line();
        int toplam = koltuk + s.getStanding_capacity();
        StringBuilder sb = new StringBuilder();
        sb.append(s.getName()).append("  —  ").append(s.getDuzen().getAd()).append(", ")
          .append(s.getLine_number()).append(" sıra × ").append(s.getSeats_per_line()).append(" koltuk");
        if (s.getVipline_number() > 0) sb.append(" (").append(s.getVipline_number()).append(" VIP sıra)");
        if (s.getStanding_capacity() > 0) sb.append(" + ").append(s.getStanding_capacity()).append(" ayakta");
        sb.append("  ·  Toplam ").append(toplam);
        return sb.toString();
    }

    private static String metin(TextInputControl alan) {
        return alan.getText() == null ? "" : alan.getText().trim();
    }

    private void bilgi(String mesaj)  { durum(mesaj, null); }
    private void basari(String mesaj) { durum(mesaj, "basari"); }
    private void hata(String mesaj)   { durum(mesaj, "hata"); }

    /** Durum mesajının rengi tema.css'teki .durum / .durum.basari / .durum.hata sınıflarından gelir. */
    private void durum(String mesaj, String sinif) {
        lblDurum.setText(mesaj);
        lblDurum.getStyleClass().removeAll("basari", "hata");
        if (sinif != null) lblDurum.getStyleClass().add(sinif);
    }

    /** ISTANBUL -> "İstanbul", KADIKOY -> "Kadıköy" gibi okunur adlar. */
    static final class EnumConverter<E extends Enum<E>> extends javafx.util.StringConverter<E> {
        private static final java.util.Map<String, String> ADLAR = java.util.Map.of(
                "ISTANBUL", "İstanbul", "ANKARA", "Ankara", "IZMIR", "İzmir",
                "ANTALYA", "Antalya", "BURSA", "Bursa",
                "KADIKOY", "Kadıköy", "BESIKTAS", "Beşiktaş", "CANKAYA", "Çankaya", "KONAK", "Konak");

        static String guzelAd(String ad) {
            return ADLAR.getOrDefault(ad, ad.charAt(0) + ad.substring(1).toLowerCase(java.util.Locale.forLanguageTag("tr")));
        }

        @Override public String toString(E e) { return e == null ? "" : guzelAd(e.name()); }
        @Override public E fromString(String s) { return null; }
    }
}
