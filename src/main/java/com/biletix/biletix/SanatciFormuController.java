package com.biletix.biletix;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.StringConverter;
import model.Sanatci;
import model.Tur;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** "Yeni Sanatçı" penceresi: ad, soyad, yaş, biyografi ve tür alır. */
public class SanatciFormuController {

    private static final Locale TR = Locale.forLanguageTag("tr");

    static final Map<Tur, String> TUR_ADLARI = Map.of(
            Tur.ROCK, "Rock", Tur.POP, "Pop", Tur.RAP, "Rap", Tur.JAZZ, "Caz",
            Tur.KOMEDYEN, "Komedyen", Tur.OYUNCU, "Oyuncu", Tur.PIYANIST, "Piyanist");

    @FXML private TextField txtAd;
    @FXML private TextField txtSoyad;
    @FXML private Spinner<Integer> spnYas;
    @FXML private ComboBox<Tur> cmbTur;
    @FXML private TextArea txtBiyografi;
    @FXML private Label lblDurum;

    private Sanatci sonuc;

    /**
     * Pencereyi açar ve kapanana kadar bekler.
     *
     * @param sahip       pencerenin üstünde açılacağı form
     * @param izinliTurler seçilebilecek türler (ör. tiyatroda yalnızca Oyuncu)
     * @param onDoluAd    kutuya önceden yazılmış ad soyad (boş olabilir)
     * @return kaydedilen sanatçı; iptal edilirse boş
     */
    public static Optional<Sanatci> ac(Window sahip, Collection<Tur> izinliTurler, String onDoluAd) {
        try {
            FXMLLoader yukleyici = new FXMLLoader(SanatciFormuController.class.getResource("/SanatciFormu.fxml"));
            Scene sahne = new Scene(yukleyici.load());
            SanatciFormuController kontrol = yukleyici.getController();
            kontrol.hazirla(izinliTurler, onDoluAd);

            Stage pencere = new Stage();
            pencere.initOwner(sahip);
            pencere.initModality(Modality.WINDOW_MODAL);
            pencere.setTitle("Biletix – Yeni Sanatçı");
            pencere.setResizable(false);
            pencere.setScene(sahne);
            pencere.showAndWait();
            return Optional.ofNullable(kontrol.sonuc);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @FXML
    private void initialize() {
        cmbTur.setConverter(new StringConverter<>() {
            @Override public String toString(Tur t) { return t == null ? "" : TUR_ADLARI.get(t); }
            @Override public Tur fromString(String s) { return null; }
        });
        // Yaş kutusuna yalnızca rakam yazılabilsin
        spnYas.getEditor().setTextFormatter(new TextFormatter<String>(d ->
                d.getControlNewText().matches("\\d{0,3}") ? d : null));
    }

    private void hazirla(Collection<Tur> izinliTurler, String onDoluAd) {
        cmbTur.getItems().setAll(izinliTurler.stream().sorted().toList());
        if (cmbTur.getItems().size() == 1) {           // tiyatro → Oyuncu, stand-up → Komedyen
            cmbTur.setValue(cmbTur.getItems().get(0));
            cmbTur.setDisable(true);
        }
        // "ayla demir" yazılmışsa: son kelime soyad, öncesi ad
        String ad = adiDuzenle(onDoluAd);
        int bosluk = ad.lastIndexOf(' ');
        if (bosluk > 0) {
            txtAd.setText(ad.substring(0, bosluk));
            txtSoyad.setText(ad.substring(bosluk + 1));
        } else {
            txtAd.setText(ad);
        }
    }

    @FXML
    private void kaydet() {
        String ad = adiDuzenle(txtAd.getText());
        String soyad = adiDuzenle(txtSoyad.getText());
        Integer yas = yasiOku();
        Tur tur = cmbTur.getValue();

        if (ad.isEmpty())    { hata("Ad boş olamaz."); txtAd.requestFocus(); return; }
        if (soyad.isEmpty()) { hata("Soyad boş olamaz."); txtSoyad.requestFocus(); return; }
        if (yas == null)     { hata("Yaş 1 ile 120 arasında olmalı."); spnYas.requestFocus(); return; }
        if (tur == null)     { hata("Lütfen sanatçının türünü seçin."); cmbTur.requestFocus(); return; }

        String tamAd = (ad + " " + soyad).toLowerCase(TR);
        boolean varMi = VeriDeposu.getSanatcilar().stream().anyMatch(s -> s.getName().toLowerCase(TR).equals(tamAd));
        if (varMi) { hata(ad + " " + soyad + " zaten listede."); return; }

        String bio = txtBiyografi.getText() == null ? "" : txtBiyografi.getText().trim();
        sonuc = new Sanatci(ad, soyad, yas, bio, tur);
        VeriDeposu.getSanatcilar().add(sonuc);
        kapat();
    }

    @FXML
    private void iptal() {
        sonuc = null;
        kapat();
    }

    private Integer yasiOku() {
        try {
            int yas = Integer.parseInt(spnYas.getEditor().getText().trim());
            return yas >= 1 && yas <= 120 ? yas : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void kapat() {
        ((Stage) txtAd.getScene().getWindow()).close();
    }

    private void hata(String mesaj) {
        lblDurum.setText(mesaj);
        lblDurum.getStyleClass().remove("hata");
        lblDurum.getStyleClass().add("hata");
    }

    /** "  ayşe   nur " -> "Ayşe Nur" */
    static String adiDuzenle(String yazi) {
        if (yazi == null) return "";
        StringBuilder sb = new StringBuilder();
        for (String parca : yazi.trim().split("\\s+")) {
            if (parca.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(parca.substring(0, 1).toUpperCase(TR)).append(parca.substring(1));
        }
        return sb.toString();
    }
}
