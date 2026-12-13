package com.biletix.biletix;

import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.DragEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;
import model.*;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

public class EtkinlikFormuController {

    private static final Locale TR = Locale.forLanguageTag("tr");
    private static final DateTimeFormatter SAAT_BICIMI = DateTimeFormatter.ofPattern("HH:mm");
    private static final Map<Tur, String> TUR_ADLARI = SanatciFormuController.TUR_ADLARI;

    /** Etkinlik türüne göre sanatçı bölümünün davranışı. */
    private enum EtkinlikTuru {
        KONSER("Sanatçı", "SANATÇI", false, EnumSet.of(Tur.POP, Tur.ROCK, Tur.RAP, Tur.JAZZ, Tur.PIYANIST)),
        TIYATRO("Oyuncu Kadrosu", "OYUNCULAR", true, EnumSet.of(Tur.OYUNCU)),
        STANDUP("Komedyen", "KOMEDYEN", false, EnumSet.of(Tur.KOMEDYEN)),
        FESTIVAL("Sanatçılar ve Sponsorlar", "SANATÇILAR", true, EnumSet.allOf(Tur.class));

        final String sanatciBasligi;
        final String alanEtiketi;
        final boolean cokluSanatci;      // birden fazla sanatçı eklenebilir mi
        final Set<Tur> izinliTurler;     // bu etkinlikte yer alabilecek sanatçı türleri

        EtkinlikTuru(String sanatciBasligi, String alanEtiketi, boolean cokluSanatci, Set<Tur> izinliTurler) {
            this.sanatciBasligi = sanatciBasligi;
            this.alanEtiketi = alanEtiketi;
            this.cokluSanatci = cokluSanatci;
            this.izinliTurler = izinliTurler;
        }
    }

    // --- Tür ---
    @FXML private ToggleGroup grpTur;
    @FXML private ToggleButton tglKonser;
    @FXML private ToggleButton tglTiyatro;
    @FXML private ToggleButton tglStandUp;
    @FXML private ToggleButton tglFestival;

    // --- Etkinlik bilgileri ---
    @FXML private TextField txtAd;
    @FXML private TextArea txtAciklama;
    @FXML private DatePicker dpTarih;
    @FXML private ComboBox<String> cmbSaat;
    @FXML private TextField txtFiyat;
    @FXML private ComboBox<Integer> cmbYas;

    // --- Mekan ---
    @FXML private ComboBox<Mekan> cmbMekan;
    @FXML private ComboBox<Salon> cmbSalon;
    @FXML private Label lblMekanBilgi;

    // --- Konser / Stand-up: tek sanatçı ---
    @FXML private Label lblSanatciBaslik;
    @FXML private VBox pnlTekSanatci;
    @FXML private Label lblTekSanatci;
    @FXML private ComboBox<Sanatci> cmbSanatci;
    @FXML private Label lblSanatciAd;
    @FXML private Label lblSanatciTur;
    @FXML private Label lblSanatciBio;

    // --- Tiyatro / Festival: çoklu sanatçı ---
    @FXML private VBox pnlCokluSanatci;
    @FXML private Label lblCokluSanatci;
    @FXML private ComboBox<Sanatci> cmbCokluSanatci;
    @FXML private Button btnSanatciEkle;
    @FXML private ListView<Sanatci> lstSanatcilar;
    @FXML private Label lblSanatciSayisi;

    // --- Yalnızca festival ---
    @FXML private VBox pnlFestival;
    @FXML private Spinner<Integer> spnSure;
    @FXML private TextField txtSponsor;
    @FXML private ListView<String> lstSponsorlar;

    // --- Afiş ---
    @FXML private StackPane pnlAfis;
    @FXML private ImageView imgAfis;
    @FXML private Label lblAfisYerTutucu;
    @FXML private Label lblAfisDosya;
    @FXML private Button btnAfisKaldir;

    // --- Alt çubuk ---
    @FXML private Label lblDurum;
    @FXML private Label lblRozet;
    @FXML private Button btnKaydet;

    private final ObservableList<Sanatci> cokluSanatcilar = FXCollections.observableArrayList();
    private final ObservableList<String> sponsorlar = FXCollections.observableArrayList();
    private FilteredList<Sanatci> uygunSanatcilar;
    private EtkinlikTuru seciliTur = EtkinlikTuru.KONSER;
    private Consumer<Etkinlik> onEtkinlikKaydedildi;
    private Runnable onIptal;
    /** Düzenleme modunda değiştirilen etkinlik; yeni etkinlikte null. */
    private Etkinlik duzenlenen;
    /** Bu formda yeni seçilen, henüz kopyalanmamış afiş dosyası (kayıtta kopyalanır). */
    private Path yeniAfis;
    /** Düzenlenen etkinliğin zaten kayıtlı olan afişi (URI). */
    private String mevcutAfis;

    @FXML
    private void initialize() {
        // Tür düğmeleri
        tglKonser.setUserData(EtkinlikTuru.KONSER);
        tglTiyatro.setUserData(EtkinlikTuru.TIYATRO);
        tglStandUp.setUserData(EtkinlikTuru.STANDUP);
        tglFestival.setUserData(EtkinlikTuru.FESTIVAL);
        grpTur.selectedToggleProperty().addListener((obs, eski, yeni) -> {
            if (yeni == null) {           // seçili düğmeye tekrar tıklanınca seçim kalkmasın
                grpTur.selectToggle(eski);
                return;
            }
            turDegisti((EtkinlikTuru) yeni.getUserData());
        });

        // Saat ve yaş sınırı
        for (int s = 10; s <= 23; s++) {
            cmbSaat.getItems().addAll(String.format("%02d:00", s), String.format("%02d:30", s));
        }
        cmbYas.setItems(FXCollections.observableArrayList(0, 7, 13, 16, 18));
        cmbYas.setConverter(donusturucu(y -> y == 0 ? "Genel izleyici" : y + "+"));
        cmbYas.setValue(0);

        // Fiyat kutusuna yalnızca rakam ve tek bir virgül/nokta (en fazla 2 kuruş hanesi) yazılabilir;
        // eksi işareti ve harfler kutuya hiç girmez.
        txtFiyat.setTextFormatter(new TextFormatter<String>(degisiklik ->
                degisiklik.getControlNewText().matches("\\d{0,7}([.,]\\d{0,2})?") ? degisiklik : null));

        // Geçmiş tarihleri kapat
        dpTarih.setDayCellFactory(dp -> new DateCell() {
            @Override
            public void updateItem(LocalDate tarih, boolean empty) {
                super.updateItem(tarih, empty);
                setDisable(empty || tarih.isBefore(LocalDate.now()));
            }
        });

        // Mekan ve salon
        cmbMekan.setItems(VeriDeposu.getMekanlar());
        cmbMekan.setConverter(donusturucu(m -> m.getName() + " — " + ilceSehir(m)));
        cmbSalon.setConverter(donusturucu(Salon::getName));
        cmbMekan.valueProperty().addListener((obs, eski, yeni) -> mekanDegisti(yeni));
        cmbSalon.valueProperty().addListener((obs, eski, yeni) -> salonBilgisiniGoster());

        // Sanatçı kutuları: listeden seçilir ya da ad yazılarak aranır (türe göre süzülür)
        uygunSanatcilar = new FilteredList<>(VeriDeposu.getSanatcilar());
        for (ComboBox<Sanatci> kutu : List.of(cmbSanatci, cmbCokluSanatci)) {
            kutu.setItems(uygunSanatcilar);
            kutu.setConverter(sanatciDonusturucu());
            kutu.setCellFactory(lv -> sanatciHucresi());
        }
        cmbSanatci.getEditor().textProperty().addListener((obs, eski, yeni) -> sanatciKartiniGoster(sanatciOku(cmbSanatci)));
        cmbCokluSanatci.getEditor().setOnAction(e -> sanatciEkle());

        // Tiyatro kadrosu / festival sanatçıları
        lstSanatcilar.setItems(cokluSanatcilar);
        lstSanatcilar.setPlaceholder(new Label("Henüz kimse eklenmedi"));
        lstSanatcilar.setCellFactory(lv -> sanatciHucresi());
        cokluSanatcilar.addListener((ListChangeListener<Sanatci>) c -> sanatciSayisiniGoster());

        // Sponsorlar
        lstSponsorlar.setItems(sponsorlar);
        lstSponsorlar.setPlaceholder(new Label("Henüz sponsor eklenmedi"));
        ciftTiklaSil(lstSanatcilar, cokluSanatcilar);
        ciftTiklaSil(lstSponsorlar, sponsorlar);
        txtSponsor.setOnAction(e -> sponsorEkle());

        // Afiş: dosya önizleme kutusuna sürüklenip bırakılabilir
        pnlAfis.setOnDragOver(this::afisSurukleniyor);
        pnlAfis.setOnDragExited(e -> pnlAfis.getStyleClass().remove("surukleniyor"));
        pnlAfis.setOnDragDropped(this::afisBirakildi);
        afisiGoster();

        turDegisti(EtkinlikTuru.KONSER);
        bilgi("Tüm alanları doldurup kaydedin.");
    }

    // ================= Olaylar =================

    /** Konser / stand-up: "Yeni sanatçı oluştur" düğmesi. */
    @FXML
    private void yeniSanatciTek() {
        yeniSanatciPenceresi(cmbSanatci.getEditor().getText()).ifPresent(s -> {
            cmbSanatci.setValue(s);
            basari(s.getName() + " sanatçı listesine eklendi ve seçildi.");
        });
    }

    /** Tiyatro / festival: "Yeni sanatçı oluştur" düğmesi. */
    @FXML
    private void yeniSanatciCoklu() {
        yeniSanatciPenceresi(cmbCokluSanatci.getEditor().getText()).ifPresent(this::listeyeEkle);
    }

    @FXML
    private void sanatciEkle() {
        Sanatci s = sanatciOku(cmbCokluSanatci);
        if (s == null) {
            hata("Listeden birini seçin ya da yeni sanatçı oluşturun.");
            cmbCokluSanatci.requestFocus();
            return;
        }
        if (kayitliDegil(s)) {          // listede olmayan bir ad yazılmış: bilgilerini sor
            yeniSanatciCoklu();
            return;
        }
        listeyeEkle(s);
    }

    @FXML
    private void sponsorEkle() {
        String ad = metin(txtSponsor);
        if (ad.isEmpty()) {
            hata("Sponsor adı boş olamaz.");
            return;
        }
        if (sponsorlar.stream().anyMatch(x -> x.equalsIgnoreCase(ad))) {
            hata("\"" + ad + "\" zaten listede.");
            return;
        }
        sponsorlar.add(ad);
        txtSponsor.clear();
        basari("\"" + ad + "\" sponsor olarak eklendi.");
    }

    @FXML
    private void afisSec() {
        FileChooser secici = new FileChooser();
        secici.setTitle("Afiş Seç");
        // Linux'ta uzantı süzgeci büyük/küçük harfe duyarlı: ikisini de ekle
        secici.getExtensionFilters().add(new FileChooser.ExtensionFilter("Afiş görseli (PNG, JPG)",
                "*.png", "*.jpg", "*.jpeg", "*.PNG", "*.JPG", "*.JPEG"));
        File dosya = secici.showOpenDialog(lblDurum.getScene().getWindow());
        if (dosya != null) afisiAl(dosya.toPath());
    }

    @FXML
    private void afisKaldir() {
        yeniAfis = null;
        mevcutAfis = null;
        afisiGoster();
        bilgi("Afiş kaldırıldı.");
    }

    private void afisSurukleniyor(DragEvent e) {
        if (e.getDragboard().hasFiles() && e.getDragboard().getFiles().size() == 1) {
            e.acceptTransferModes(TransferMode.COPY);
            if (!pnlAfis.getStyleClass().contains("surukleniyor")) pnlAfis.getStyleClass().add("surukleniyor");
        }
        e.consume();
    }

    private void afisBirakildi(DragEvent e) {
        boolean tamam = e.getDragboard().hasFiles() && afisiAl(e.getDragboard().getFiles().get(0).toPath());
        pnlAfis.getStyleClass().remove("surukleniyor");
        e.setDropCompleted(tamam);
        e.consume();
    }

    /** Seçilen dosyayı denetler; uygunsa önizlemede gösterir. Kopyalama kayıtta yapılır. */
    private boolean afisiAl(Path dosya) {
        String sorun = AfisDeposu.dogrula(dosya);
        if (sorun != null) {
            hata(sorun);
            return false;
        }
        yeniAfis = dosya;
        afisiGoster();
        basari("Afiş seçildi: " + dosya.getFileName());
        return true;
    }

    private void afisiGoster() {
        String uri = yeniAfis != null ? yeniAfis.toUri().toString() : mevcutAfis;
        Image img = AfisDeposu.gorsel(uri, 292, 416);   // önizlemenin 2 katı: yüksek DPI ekranlarda net görünsün
        imgAfis.setImage(img);
        lblAfisYerTutucu.setVisible(img == null);
        btnAfisKaldir.setDisable(uri == null);
        if (yeniAfis != null)        lblAfisDosya.setText(yeniAfis.getFileName().toString());
        else if (mevcutAfis != null) lblAfisDosya.setText(img == null ? "Kayıtlı afiş açılamadı, yenisini seçin." : "Kayıtlı afiş");
        else                         lblAfisDosya.setText("Afiş seçilmedi");
    }

    @FXML
    private void kaydet() {
        String ad = metin(txtAd);
        String aciklama = metin(txtAciklama);
        LocalDate tarih = dpTarih.getValue();
        Salon salon = cmbSalon.getValue();
        Integer yas = cmbYas.getValue();

        if (ad.isEmpty())             { hata("Etkinlik adı boş olamaz."); txtAd.requestFocus(); return; }
        if (aciklama.isEmpty())       { hata("Açıklama boş olamaz."); txtAciklama.requestFocus(); return; }
        if (tarih == null)            { hata("Lütfen bir tarih seçin."); dpTarih.requestFocus(); return; }
        boolean tarihDegismedi = duzenlenen != null && VeriDeposu.tarihInt(tarih) == duzenlenen.getDate();
        if (tarih.isBefore(LocalDate.now()) && !tarihDegismedi) { hata("Geçmiş bir tarih seçilemez."); return; }

        LocalTime saat = saatiOku();
        if (saat == null)             { hata("Saat SS:DD biçiminde olmalı (örn. 20:30)."); cmbSaat.requestFocus(); return; }

        Double fiyat = fiyatiOku();
        if (fiyat == null)            { hata("Geçerli bir fiyat girin (örn. 450 veya 450,50). Fiyat negatif olamaz."); txtFiyat.requestFocus(); return; }
        if (yas == null)              { hata("Lütfen yaş sınırı seçin."); return; }
        if (cmbMekan.getValue() == null) { hata("Lütfen bir mekan seçin."); cmbMekan.requestFocus(); return; }
        if (salon == null)            { hata("Lütfen bir salon seçin."); cmbSalon.requestFocus(); return; }
        if (duzenlenen != null && duzenlenen.getDoluKoltukSayisi() > 0 && salon != duzenlenen.getPlace()) {
            hata("Bu etkinlikte " + duzenlenen.getDoluKoltukSayisi() + " koltuk dolu; salon değiştirilemez. "
                    + "Önce koltuk planından boşaltın.");
            return;
        }
        if (yeniAfis == null && mevcutAfis == null) { hata("Lütfen bir afiş ekleyin (PNG veya JPG)."); return; }

        // Model tarihi ve saati int olarak tutuyor: yyyyMMdd ve HHmm
        int tarihInt = tarih.getYear() * 10000 + tarih.getMonthValue() * 100 + tarih.getDayOfMonth();
        int saatInt = saat.getHour() * 100 + saat.getMinute();

        Etkinlik etkinlik;
        if (seciliTur.cokluSanatci) {
            if (cokluSanatcilar.isEmpty()) {
                hata(seciliTur == EtkinlikTuru.TIYATRO ? "Kadroya en az bir oyuncu ekleyin." : "Festivale en az bir sanatçı ekleyin.");
                cmbCokluSanatci.requestFocus();
                return;
            }
            if (seciliTur == EtkinlikTuru.TIYATRO) {
                Tiyatro t = new Tiyatro(ad, tarihInt, saatInt, salon, aciklama, cokluSanatcilar.get(0), yas);
                cokluSanatcilar.stream().skip(1).forEach(t::addArtist);
                etkinlik = t;
            } else {
                Festival f = new Festival(ad, tarihInt, saatInt, salon, aciklama, yas, spnSure.getValue());
                cokluSanatcilar.forEach(f::addArtist);
                sponsorlar.forEach(f::addSponsor);
                etkinlik = f;
            }
        } else {
            Sanatci sanatci = sanatciOku(cmbSanatci);
            if (sanatci == null) {
                hata("Bir " + seciliTur.sanatciBasligi.toLowerCase(TR) + " seçin ya da yeni sanatçı oluşturun.");
                cmbSanatci.requestFocus();
                return;
            }
            if (kayitliDegil(sanatci)) {
                hata(sanatci.getName() + " listede yok: önce \"Yeni sanatçı oluştur\" ile bilgilerini girin.");
                return;
            }
            etkinlik = seciliTur == EtkinlikTuru.KONSER
                    ? new Konser(ad, tarihInt, saatInt, salon, aciklama, sanatci, yas)
                    : new StandUp(ad, tarihInt, saatInt, salon, aciklama, yas, sanatci);
        }
        etkinlik.setPrice(fiyat);
        // Düzenlemede yeni nesne oluşturuluyor: dolu koltuklar eskisinden aktarılmalı (salon aynı, yukarıda denetlendi)
        if (duzenlenen != null) duzenlenen.getDoluKoltuklar().forEach(etkinlik::doldur);

        // Afiş en son kopyalanır: önceki denetimlerden biri başarısız olursa boşuna dosya oluşmasın
        String afis = mevcutAfis;
        if (yeniAfis != null) {
            try {
                afis = AfisDeposu.kaydet(yeniAfis);
            } catch (IOException ex) {
                hata("Afiş kaydedilemedi: " + ex.getMessage());
                return;
            }
        }
        etkinlik.setPoster(afis);
        mevcutAfis = afis;      // düzenlemede tekrar kaydedilirse aynı dosya yeniden kopyalanmasın
        yeniAfis = null;

        List<Etkinlik> katalog = EtkinlikKatalogu.getInstance().getEvents();
        if (duzenlenen != null) {
            // Tür değişmiş olabilir (ör. konser → festival); bu yüzden nesne yeniden oluşturulup aynı yere konur
            int sira = katalog.indexOf(duzenlenen);
            if (sira >= 0) katalog.set(sira, etkinlik); else katalog.add(etkinlik);
            duzenlenen = etkinlik;
        } else {
            katalog.add(etkinlik);
        }
        if (onEtkinlikKaydedildi != null) onEtkinlikKaydedildi.accept(etkinlik);
        if (duzenlenen != null) {
            basari("\"" + etkinlik.getName() + "\" güncellendi.");
            return;
        }

        formuTemizle();
        basari(etkinlik.getTur() + " \"" + etkinlik.getName() + "\" kataloğa eklendi ("
                + katalog.size() + " etkinlik).");
    }

    @FXML
    private void iptal() {
        if (onIptal != null) { onIptal.run(); return; }
        formuTemizle();
        bilgi("Form temizlendi.");
    }

    public void setOnEtkinlikKaydedildi(Consumer<Etkinlik> geriCagirim) {
        this.onEtkinlikKaydedildi = geriCagirim;
    }

    /** Ayarlanırsa İptal düğmesi formu temizlemek yerine bunu çalıştırır (ör. pencereyi kapatır). */
    public void setOnIptal(Runnable onIptal) {
        this.onIptal = onIptal;
    }

    /** Formu var olan bir etkinliğin bilgileriyle doldurur; Kaydet bu etkinliği günceller. */
    public void duzenle(Etkinlik e) {
        duzenlenen = e;
        lblRozet.setText("Etkinliği Düzenle");
        btnKaydet.setText("Değişiklikleri Kaydet");

        ToggleButton tur = switch (e) {
            case Tiyatro t  -> tglTiyatro;
            case StandUp s  -> tglStandUp;
            case Festival f -> tglFestival;
            default         -> tglKonser;
        };
        grpTur.selectToggle(tur);

        txtAd.setText(e.getName());
        txtAciklama.setText(e.getDescrip());
        dpTarih.setValue(VeriDeposu.tarih(e.getDate()));
        cmbSaat.getEditor().setText(String.format("%02d:%02d", e.getTime() / 100, e.getTime() % 100));
        txtFiyat.setText(String.format(TR, "%.2f", e.getPrice()));
        if (!cmbYas.getItems().contains(e.getAge_limit())) cmbYas.getItems().add(e.getAge_limit());
        cmbYas.setValue(e.getAge_limit());

        VeriDeposu.mekanBul(e.getPlace()).ifPresent(m -> {
            cmbMekan.setValue(m);
            cmbSalon.setValue(e.getPlace());
        });

        cokluSanatcilar.clear();
        sponsorlar.clear();
        switch (e) {
            case Tiyatro t  -> cokluSanatcilar.setAll(t.getArtists());
            case Festival f -> {
                cokluSanatcilar.setAll(f.getArtists());
                sponsorlar.setAll(f.getSponsors());
                spnSure.getValueFactory().setValue(f.getDuration());
            }
            case Sanatci_Icerir si -> cmbSanatci.setValue(si.getArtist());
            default -> { }
        }
        yeniAfis = null;
        mevcutAfis = e.getPoster();
        afisiGoster();
        bilgi("Değişiklikleri yapıp kaydedin.");
    }

    // ================= Sanatçı yardımcıları =================

    private Optional<Sanatci> yeniSanatciPenceresi(String onDoluAd) {
        Optional<Sanatci> sonuc = SanatciFormuController.ac(lblDurum.getScene().getWindow(), seciliTur.izinliTurler, onDoluAd);
        if (sonuc.isEmpty()) bilgi("Yeni sanatçı eklenmedi.");
        return sonuc;
    }

    private void listeyeEkle(Sanatci s) {
        if (cokluSanatcilar.stream().anyMatch(x -> ayniAd(x.getName(), s.getName()))) {
            hata(s.getName() + " zaten listede.");
            return;
        }
        cokluSanatcilar.add(s);
        cmbCokluSanatci.setValue(null);
        cmbCokluSanatci.getEditor().clear();
        cmbCokluSanatci.requestFocus();
        basari(s.getName() + " eklendi.");
    }

    /**
     * Kutuda yazılı olanı sanatçıya çevirir: listede aynı adda biri varsa onu döndürür.
     * Yoksa yalnızca adı taşıyan, kayıtlı olmayan geçici bir sanatçı döner (kayitliDegil = true).
     * Kutu boşsa null.
     */
    private Sanatci sanatciOku(ComboBox<Sanatci> kutu) {
        return kutu.getConverter().fromString(kutu.getEditor().getText());
    }

    private StringConverter<Sanatci> sanatciDonusturucu() {
        return new StringConverter<>() {
            @Override public String toString(Sanatci s) { return s == null ? "" : s.getName(); }

            @Override public Sanatci fromString(String yazi) {
                String ad = SanatciFormuController.adiDuzenle(yazi);
                if (ad.isEmpty()) return null;
                return VeriDeposu.getSanatcilar().stream()
                        .filter(s -> ayniAd(s.getName(), ad))
                        .findFirst()
                        // Geçici nesne: kutudaki yazı silinmesin diye; kaydedilmez
                        .orElseGet(() -> new Sanatci(ad, "", 0, "", null));
            }
        };
    }

    private boolean kayitliDegil(Sanatci s) {
        return !VeriDeposu.getSanatcilar().contains(s);
    }

    private ListCell<Sanatci> sanatciHucresi() {
        return new ListCell<>() {
            @Override
            protected void updateItem(Sanatci s, boolean empty) {
                super.updateItem(s, empty);
                setText(empty || s == null ? null : s.getName() + "  ·  " + TUR_ADLARI.get(s.getGenre()) + "  ·  " + s.getAge() + " yaş");
            }
        };
    }

    private void sanatciKartiniGoster(Sanatci s) {
        if (s == null) {
            lblSanatciAd.setText("Sanatçı seçilmedi");
            lblSanatciTur.setText("—");
            lblSanatciBio.setText("Listeden seçin ya da \"Yeni sanatçı oluştur\" ile ekleyin.");
        } else if (kayitliDegil(s)) {
            lblSanatciAd.setText(s.getName());
            lblSanatciTur.setText("LİSTEDE YOK");
            lblSanatciBio.setText("Bu adda kayıtlı sanatçı yok. \"Yeni sanatçı oluştur\" ile bilgilerini girin.");
        } else {
            lblSanatciAd.setText(s.getName());
            lblSanatciTur.setText(TUR_ADLARI.get(s.getGenre()).toUpperCase(TR) + "  ·  " + s.getAge() + " YAŞ");
            lblSanatciBio.setText(s.getBio() == null || s.getBio().isBlank() ? "Biyografi girilmemiş." : s.getBio());
        }
    }

    private void sanatciSayisiniGoster() {
        int n = cokluSanatcilar.size();
        String kim = seciliTur == EtkinlikTuru.TIYATRO ? "oyuncu" : "sanatçı";
        lblSanatciSayisi.setText(n == 0 ? "Henüz kimse eklenmedi"
                : n + " " + kim + (seciliTur == EtkinlikTuru.TIYATRO ? " · ilk sıradaki başrol" : "")
                  + " · silmek için çift tıklayın");
    }

    // ================= Diğer yardımcılar =================

    private void turDegisti(EtkinlikTuru tur) {
        seciliTur = tur;
        goster(pnlTekSanatci, !tur.cokluSanatci);
        goster(pnlCokluSanatci, tur.cokluSanatci);
        goster(pnlFestival, tur == EtkinlikTuru.FESTIVAL);

        lblSanatciBaslik.setText(tur.sanatciBasligi);
        lblTekSanatci.setText(tur.alanEtiketi);
        lblCokluSanatci.setText(tur.alanEtiketi);
        btnSanatciEkle.setText(tur == EtkinlikTuru.TIYATRO ? "+ Oyuncu" : "+ Ekle");

        uygunSanatcilar.setPredicate(s -> tur.izinliTurler.contains(s.getGenre()));
        // Yeni türe uymayan seçimleri temizle (ör. konser sanatçısı tiyatro kadrosunda kalmasın)
        for (ComboBox<Sanatci> kutu : List.of(cmbSanatci, cmbCokluSanatci)) {
            Sanatci s = kutu.getValue();
            if (s != null && !kayitliDegil(s) && !tur.izinliTurler.contains(s.getGenre())) {
                kutu.setValue(null);
                kutu.getEditor().clear();
            }
        }
        int once = cokluSanatcilar.size();
        cokluSanatcilar.removeIf(s -> !tur.izinliTurler.contains(s.getGenre()));
        if (cokluSanatcilar.size() < once) bilgi("Bu türe uymayan " + (once - cokluSanatcilar.size()) + " kişi listeden çıkarıldı.");
        sanatciKartiniGoster(sanatciOku(cmbSanatci));
        sanatciSayisiniGoster();
    }

    private void mekanDegisti(Mekan mekan) {
        cmbSalon.setValue(null);
        if (mekan == null) {
            cmbSalon.getItems().clear();
            cmbSalon.setDisable(true);
        } else {
            cmbSalon.setItems(FXCollections.observableArrayList(mekan.getSalons()));
            cmbSalon.setDisable(mekan.getSalons().isEmpty());
            if (mekan.getSalons().size() == 1) cmbSalon.setValue(mekan.getSalons().get(0));
        }
        salonBilgisiniGoster();
    }

    private void salonBilgisiniGoster() {
        Mekan m = cmbMekan.getValue();
        Salon s = cmbSalon.getValue();
        if (m == null) {
            lblMekanBilgi.setText("Mekan ve salon seçildiğinde kapasite burada görünür.");
        } else if (s == null) {
            lblMekanBilgi.setText(m.getAddress() + "\n" + m.getSalons().size() + " salon — bir salon seçin.");
        } else {
            int koltuk = s.getLine_number() * s.getSeats_per_line();
            int vip = s.getVipline_number() * s.getSeats_per_line();
            lblMekanBilgi.setText(m.getAddress() + "\n"
                    + koltuk + " koltuk (" + vip + " VIP)"
                    + (s.getStanding_capacity() > 0 ? " + " + s.getStanding_capacity() + " ayakta" : "")
                    + "  ·  Toplam kapasite: " + (koltuk + s.getStanding_capacity()));
        }
    }

    private LocalTime saatiOku() {
        String yazi = cmbSaat.getEditor().getText();
        if (yazi == null || yazi.isBlank()) yazi = cmbSaat.getValue();
        if (yazi == null) return null;
        yazi = yazi.trim().replace('.', ':');
        if (yazi.matches("\\d:\\d\\d")) yazi = "0" + yazi;
        try {
            return LocalTime.parse(yazi, SAAT_BICIMI);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** Fiyatı okur; boş, negatif, sayı olmayan (NaN/Infinity dahil) değerlerde null döner. */
    private Double fiyatiOku() {
        String yazi = metin(txtFiyat).replace(',', '.');
        if (!yazi.matches("\\d+(\\.\\d{1,2})?")) return null;   // yalnızca 450 / 450.5 / 450.50
        double d = Double.parseDouble(yazi);
        return Double.isFinite(d) && d >= 0 ? d : null;
    }

    private void formuTemizle() {
        txtAd.clear();
        txtAciklama.clear();
        dpTarih.setValue(null);
        cmbSaat.setValue(null);
        cmbSaat.getEditor().clear();
        txtFiyat.clear();
        cmbYas.setValue(0);
        cmbMekan.setValue(null);
        for (ComboBox<Sanatci> kutu : List.of(cmbSanatci, cmbCokluSanatci)) {
            kutu.setValue(null);
            kutu.getEditor().clear();
        }
        cokluSanatcilar.clear();
        sponsorlar.clear();
        txtSponsor.clear();
        spnSure.getValueFactory().setValue(3);
        yeniAfis = null;
        mevcutAfis = null;
        afisiGoster();
        txtAd.requestFocus();
    }

    private static String ilceSehir(Mekan m) {
        return MekanFormuController.EnumConverter.guzelAd(m.getDistrict().name()) + "/"
                + MekanFormuController.EnumConverter.guzelAd(m.getCity().name());
    }

    private static boolean ayniAd(String a, String b) {
        return a.toLowerCase(TR).equals(b.toLowerCase(TR));
    }

    private static void goster(VBox panel, boolean gorunsun) {
        panel.setVisible(gorunsun);
        panel.setManaged(gorunsun);
    }

    private static <T> void ciftTiklaSil(ListView<T> liste, ObservableList<T> veri) {
        liste.setOnMouseClicked(e -> {
            T secili = liste.getSelectionModel().getSelectedItem();
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2 && secili != null) {
                veri.remove(secili);
            }
        });
    }

    private static <T> StringConverter<T> donusturucu(Function<T, String> f) {
        return new StringConverter<>() {
            @Override public String toString(T t) { return t == null ? "" : f.apply(t); }
            @Override public T fromString(String s) { return null; }
        };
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
}
