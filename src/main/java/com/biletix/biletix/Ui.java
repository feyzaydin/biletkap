package com.biletix.biletix;

import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

/** 2. Kişi ekranlarının ortak küçük yardımcıları (tema.css sınıflarını kullanır). */
final class Ui {
    private Ui() {}

    static final NumberFormat TL = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("tr-TR"));

    static String tl(BigDecimal b) { return TL.format(b); }

    static Label etiket(String metin, String... siniflar) {
        Label l = new Label(metin);
        l.getStyleClass().addAll(siniflar);
        return l;
    }

    static Button dugme(String metin, String... siniflar) {
        Button b = new Button(metin);
        b.getStyleClass().add("dugme");
        b.getStyleClass().addAll(siniflar);
        return b;
    }

    static Region bosluk() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    /** biletix siyah başlık çubuğu + kırmızı şerit. */
    static VBox baslik(String altBaslik, javafx.scene.Node... sag) {
        HBox h = new HBox(etiket("biletix", "logo"), etiket("●", "logo-nokta"), etiket(altBaslik, "baslik-alt"), bosluk());
        h.getChildren().addAll(sag);
        h.setAlignment(Pos.CENTER_LEFT);
        h.getStyleClass().add("baslik-cubugu");
        Region serit = new Region();
        serit.getStyleClass().add("serit");
        return new VBox(h, serit);
    }

    /** Pencere ekrandan büyük olmasın: istenen boyut, ekranın kullanılabilir alanının %95'i ile sınırlanır. */
    static javafx.scene.Scene sahne(Parent kok, double gen, double yuk) {
        javafx.geometry.Rectangle2D e = javafx.stage.Screen.getPrimary().getVisualBounds();
        return new javafx.scene.Scene(kok, Math.min(gen, e.getWidth() * 0.95), Math.min(yuk, e.getHeight() * 0.95));
    }

    /** Pencereyi ekranın ortasına alır (sahne değiştikten sonra eski konum taşabilir). */
    static void ortala(javafx.stage.Stage p) {
        p.sizeToScene();
        p.centerOnScreen();
    }

    static <T extends Parent> T temali(T kok) {
        kok.getStylesheets().add(Ui.class.getResource("/tema.css").toExternalForm());
        kok.getStylesheets().add(Ui.class.getResource("/musteri.css").toExternalForm());
        return kok;
    }

    /** "uuuu" + STRICT: 31.02.2000 gibi olmayan günler sessizce 29 Şubat'a çevrilmez, reddedilir. */
    private static final java.time.format.DateTimeFormatter TARIH = java.time.format.DateTimeFormatter
            .ofPattern("dd.MM.uuuu").withResolverStyle(java.time.format.ResolverStyle.STRICT);

    /** gg.aa.yyyy metnini tarihe çevirir; geçerli bir tarih değilse null. */
    static java.time.LocalDate tarihCoz(String s) {
        try { return s == null ? null : java.time.LocalDate.parse(s.strip(), TARIH); }
        catch (java.time.format.DateTimeParseException e) { return null; }
    }

    /** Yalnızca rakam yazılır, noktalar kendiliğinden gelir: 15082003 → 15.08.2003. "5." yazılırsa 05. olur. */
    static javafx.scene.control.TextFormatter.Change tarihNoktala(javafx.scene.control.TextFormatter.Change d) {
        if (!d.isContentChange()) return d;
        String yeni = d.getControlNewText();
        int imlec = Math.min(d.getCaretPosition(), yeni.length());
        boolean ekleme = !d.getText().isEmpty();
        String bas = tarihRakamlari(yeni.substring(0, imlec)), tum = tarihRakamlari(yeni);
        if (tum.length() > 8) return null;
        String metin = noktaliYaz(tum, ekleme);
        d.setRange(0, d.getControlText().length());
        d.setText(metin);
        int yer = Math.min(noktaliYaz(bas, ekleme).length(), metin.length());
        d.setCaretPosition(yer);
        d.setAnchor(yer);
        return d;
    }

    /** Rakamları alır; noktadan önce tek hane kalmışsa başına 0 koyar (5.8.2003 → 05082003). */
    private static String tarihRakamlari(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c >= '0' && c <= '9') b.append(c);
            else if (c == '.' && (b.length() == 1 || b.length() == 3)) b.insert(b.length() - 1, '0');
        }
        return b.toString();
    }

    private static String noktaliYaz(String rakam, boolean ekleme) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < rakam.length(); i++) {
            b.append(rakam.charAt(i));
            boolean grupSonu = i == 1 || i == 3;
            if (grupSonu && (ekleme || i < rakam.length() - 1)) b.append('.');
        }
        return b.toString();
    }

    /** 3. Kişi: tarih seçicileri bilgisayarın dilinden bağımsız olarak gg.aa.yyyy gösterir. */
    static javafx.scene.control.DatePicker tarihSecici(java.time.LocalDate deger) {
        javafx.scene.control.DatePicker dp = new javafx.scene.control.DatePicker(deger);
        dp.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(java.time.LocalDate d) { return d == null ? "" : d.format(TARIH); }
            @Override public java.time.LocalDate fromString(String s) { return tarihCoz(s); }
        });
        dp.getEditor().setTextFormatter(new javafx.scene.control.TextFormatter<String>(Ui::tarihNoktala));
        dp.setPromptText("gg.aa.yyyy");
        return dp;
    }

    /** Şifre kuralları; yazdıkça sağlananlar ✓ olur. */
    static javafx.scene.layout.FlowPane sifreKurallari(javafx.scene.control.PasswordField p) {
        javafx.scene.layout.FlowPane f = new javafx.scene.layout.FlowPane(12, 2);
        Runnable yaz = () -> {
            char[] s = p.getText().toCharArray();
            f.getChildren().clear();
            guvenlik.SifrePolitikasi.kurallar(s).forEach((kural, tamam) -> {
                Label l = etiket((tamam ? "✓ " : "○ ") + kural, "ipucu");
                if (tamam) l.setStyle("-fx-text-fill: #1E8E3E; -fx-font-weight: bold;");
                f.getChildren().add(l);
            });
            guvenlik.SifreHasher.temizle(s);
        };
        p.textProperty().addListener((o, a, b) -> yaz.run());
        yaz.run();
        return f;
    }

    static void durum(Label l, String mesaj, String sinif) {
        l.setText(mesaj);
        l.getStyleClass().removeAll("basari", "hata");
        if (sinif != null) l.getStyleClass().add(sinif);
    }
}
