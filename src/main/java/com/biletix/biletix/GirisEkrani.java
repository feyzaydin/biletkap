package com.biletix.biletix;

import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import model.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * Giriş ve Kayıt ekranı (2. Kişi).
 * <ul>
 *   <li>TC alanı yalnızca rakam ve en fazla 11 karakter, telefon alanı yalnızca rakam ve en fazla 10 karakter kabul eder.</li>
 *   <li>Her alan yazılırken {@link Dogrulayici} ile denetlenir ve altında uyarı gösterilir.</li>
 *   <li>Şifre {@code char[]} olarak okunur, alan hemen temizlenir.</li>
 *   <li>Giriş hatasında yalnızca genel mesaj gösterilir.</li>
 * </ul>
 */
public final class GirisEkrani {

    private final Stage pencere;
    private final Label lblDurum = Ui.etiket("Hesabınız yoksa \"Kayıt Ol\" sekmesinden üye olabilirsiniz.", "durum");

    private GirisEkrani(Stage pencere) { this.pencere = pencere; }

    public static void goster(Stage pencere) { new GirisEkrani(pencere).olustur(); }

    private void olustur() {
        TabPane sekmeler = new TabPane(new Tab("Giriş Yap", girisFormu(false)), new Tab("Kayıt Ol", kayitFormu()),
                new Tab("Görevli Girişi", girisFormu(true)));
        sekmeler.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        VBox kart = new VBox(sekmeler);
        kart.getStyleClass().addAll("kart", "giris-karti");
        kart.setMaxWidth(520);
        StackPane orta = new StackPane(kart);
        orta.setPadding(new Insets(30));
        StackPane.setAlignment(kart, Pos.TOP_CENTER);
        ScrollPane kaydirma = new ScrollPane(orta);
        kaydirma.setFitToWidth(true);
        kaydirma.getStyleClass().add("sayfa");

        HBox alt = new HBox(lblDurum);
        alt.getStyleClass().add("alt-cubuk");

        BorderPane kok = Ui.temali(new BorderPane(kaydirma, Ui.baslik("Giriş"), null, alt, null));
        pencere.setTitle("Biletix – Giriş");
        pencere.setScene(Ui.sahne(kok, 1100, 780));
        Ui.ortala(pencere);
        pencere.show();
    }

    // ================= GİRİŞ =================

    private Parent girisFormu(boolean gorevliGirisi) {
        TextField txtKullanici = alan("Kullanıcı adı");
        PasswordField txtSifre = new PasswordField();
        txtSifre.getStyleClass().add("giris");
        txtSifre.setPromptText("Şifre");
        Button btnGiris = Ui.dugme("Giriş Yap", "dugme-kirmizi");
        btnGiris.setMaxWidth(Double.MAX_VALUE);
        // İki giriş sekmesi olduğu için varsayılan düğme yerine alanlarda Enter dinlenir.
        txtKullanici.setOnAction(e -> txtSifre.requestFocus());
        txtSifre.setOnAction(e -> btnGiris.fire());

        btnGiris.setOnAction(e -> {
            char[] sifre = sifreOku(txtSifre);
            String kAdi = txtKullanici.getText();
            // 3. Kişi: kaba kuvvet koruması — kilitliyken şifre hiç denenmez.
            Optional<java.time.Duration> kilit = guvenlik.GirisKorumasi.kalanKilit(kAdi);
            if (kilit.isPresent()) {
                guvenlik.SifreHasher.temizle(sifre);
                geriSay(kAdi, btnGiris);
                return;
            }
            kayit.KayitServisi.tazele();   // hesap az önce başka bir bilgisayarda açılmış olabilir
            Optional<Kullanici> k = KullaniciDeposu.getInstance().girisYap(kAdi, sifre);
            if (k.isEmpty()) {
                Optional<java.time.Duration> yeniKilit = guvenlik.GirisKorumasi.hataliGiris(kAdi);
                if (yeniKilit.isPresent()) geriSay(kAdi, btnGiris);
                else Ui.durum(lblDurum, "Kullanıcı adı veya şifre hatalı. Kalan deneme: "
                        + guvenlik.GirisKorumasi.kalanDeneme(kAdi), "hata");
                return;
            }
            guvenlik.GirisKorumasi.basariliGiris(kAdi);
            if ((k.get().getRol() == Rol.ORGANIZATOR) != gorevliGirisi) {
                Ui.durum(lblDurum, gorevliGirisi ? "Bu hesap görevli hesabı değil; \"Giriş Yap\" sekmesini kullanın."
                        : "Görevli hesapları \"Görevli Girişi\" sekmesinden giriş yapar.", "hata");
                return;
            }
            Oturum.ac(k.get());
            yonlendir();
        });

        VBox v = new VBox(8, Ui.etiket(gorevliGirisi ? "Görevli girişi" : "Hoş geldiniz", "sekme-baslik"),
                Ui.etiket("KULLANICI ADI", "alan-etiketi"), txtKullanici,
                Ui.etiket("ŞİFRE", "alan-etiketi"), txtSifre, new Region(), btnGiris);
        if (!gorevliGirisi) {
            Hyperlink unuttum = new Hyperlink("Şifremi unuttum");
            unuttum.setOnAction(e -> {
                String ad = SifreUnuttumEkrani.goster(pencere);
                if (ad == null) return;
                txtKullanici.setText(ad);
                txtSifre.requestFocus();
                Ui.durum(lblDurum, "Şifreniz yenilendi. Kullanıcı adınız: " + ad, "basari");
            });
            v.getChildren().add(unuttum);
        }
        v.setPadding(new Insets(22));
        return v;
    }

    private javafx.animation.Timeline sayac;

    /** 3. Kişi: kilit süresini saniye saniye geri sayar; kullanıcı her saniye kalan süreyi görür. */
    private void geriSay(String kAdi, Button btnGiris) {
        if (sayac != null) sayac.stop();
        Runnable guncelle = () -> {
            Optional<java.time.Duration> k = guvenlik.GirisKorumasi.kilitDurumu(kAdi);
            if (k.isPresent()) {
                long s = k.get().toSeconds() + 1;
                Ui.durum(lblDurum, "Çok fazla hatalı deneme. Güvenliğiniz için giriş kilitlendi: "
                        + String.format("%d:%02d", s / 60, s % 60) + " sonra tekrar deneyin.", "hata");
            } else {
                Ui.durum(lblDurum, "Kilit kalktı, tekrar deneyebilirsiniz.", null);
                sayac.stop();
            }
        };
        sayac = new javafx.animation.Timeline(new javafx.animation.KeyFrame(javafx.util.Duration.seconds(1), e -> guncelle.run()));
        sayac.setCycleCount(javafx.animation.Animation.INDEFINITE);
        guncelle.run();
        sayac.play();
    }

    /** Rolüne göre ekran: Admin → Yönetici Paneli (1. Kişi), Görevli → Görevli ekranı, Müşteri → Müşteri ekranı. */
    private void yonlendir() {
        if (Oturum.yoneticiMi()) {
            try {
                FXMLLoader y = new FXMLLoader(GirisEkrani.class.getResource("/AdminPaneli.fxml"));
                Parent panel = y.load();
                cikisDugmesiEkle(panel);
                pencere.setScene(Ui.sahne(panel, 1240, 780));
                pencere.setTitle("Biletix – Yönetici Paneli");
                Ui.ortala(pencere);
            } catch (IOException ex) {
                Ui.durum(lblDurum, "Yönetici paneli açılamadı.", "hata");
            }
        } else if (Oturum.getKullanici().getRol() == Rol.ORGANIZATOR) {
            GorevliEkrani.goster(pencere);
        } else {
            MusteriEkrani.goster(pencere);
        }
    }

    /**
     * 1. Kişi'nin AdminPaneli.fxml dosyasında çıkış düğmesi yok. Dosyasını değiştirmemek için
     * üst başlık çubuğuna (.baslik-cubugu) kullanıcı adı ve "Çıkış" düğmesi buradan eklenir.
     */
    private void cikisDugmesiEkle(Parent panel) {
        javafx.scene.Node n = panel.lookup(".baslik-cubugu");
        if (!(n instanceof HBox baslik)) return;
        Kullanici k = Oturum.getKullanici();
        Label kim = Ui.etiket(k.getAdSoyad() + " · " + k.getRol(), "baslik-alt");
        Button cikis = Ui.dugme("Çıkış", "dugme-cerceve");
        cikis.setOnAction(e -> { Oturum.kapat(); goster(pencere); });
        // 3. Kişi: Raporlar penceresi (yetki kontrolü RaporServisi'nde de yapılır).
        Button raporlar = Ui.dugme("📊  Raporlar & Yönetim", "dugme-kirmizi");
        raporlar.setOnAction(e -> RaporEkrani.ac(pencere));
        baslik.getChildren().addAll(raporlar, new Separator(javafx.geometry.Orientation.VERTICAL), kim, cikis);
    }

    // ================= KAYIT =================

    private final List<Runnable> kontroller = new ArrayList<>();
    private boolean hataVar;

    private Parent kayitFormu() {
        TextField ad = alan("Adınız"), soyad = alan("Soyadınız");
        TextField tc = alan("11 haneli TC Kimlik No");
        tc.setTextFormatter(new TextFormatter<>(sadeceRakam(11)));
        TextField tel = alan("5XXXXXXXXX (başında 0 olmadan)");
        tel.setTextFormatter(new TextFormatter<>(sadeceRakam(10)));
        TextField eposta = alan("ornek@alan.com");
        eposta.setTextFormatter(new TextFormatter<>(azami(Dogrulayici.EPOSTA_AZAMI)));
        TextField kAdi = alan("3–20 karakter, harf ile başlar");
        kAdi.setTextFormatter(new TextFormatter<>(azami(20)));
        PasswordField sifre = new PasswordField(), sifre2 = new PasswordField();
        sifre.getStyleClass().add("giris");
        sifre2.getStyleClass().add("giris");
        sifre.setPromptText("Şifre");
        sifre2.setPromptText("Şifre (tekrar)");

        GridPane g = new GridPane();
        g.setHgap(14);
        g.setVgap(4);
        ColumnConstraints c = new ColumnConstraints();
        c.setPercentWidth(50);
        g.getColumnConstraints().addAll(c, c);
        int satir = 0;
        satir = ikili(g, satir, "AD", ad, s -> Dogrulayici.isim(s, "Ad"), "SOYAD", soyad, s -> Dogrulayici.isim(s, "Soyad"));
        satir = tekli(g, satir, "TC KİMLİK NO", tc, Dogrulayici::tcKimlikNo);
        // 3. Kişi: yaş sınırlı etkinlikler için doğum tarihi
        DatePicker dogum = Ui.tarihSecici(null);
        dogum.setMaxWidth(Double.MAX_VALUE);
        dogum.getStyleClass().add("giris");
        g.add(Ui.etiket("DOĞUM TARİHİ", "alan-etiketi"), 0, satir++, 2, 1);
        g.add(dogum, 0, satir++, 2, 1);
        Label dogumHata = hataEtiketi();
        // Alan boşalınca mesaj silinmez: geçersiz tarih alandan çıkınca temizleniyor, nedeni görünür kalsın.
        dogum.getEditor().textProperty().addListener((o, eski, yeni) -> {
            if (!yeni.isEmpty()) dogumHata.setText(dogumHatasi(yeni));
        });
        g.add(dogumHata, 0, satir++, 2, 1);
        satir = tekli(g, satir, "CEP TELEFONU", tel, Dogrulayici::telefon);
        satir = tekli(g, satir, "E-POSTA", eposta, Dogrulayici::eposta);
        satir = tekli(g, satir, "KULLANICI ADI", kAdi, Dogrulayici::kullaniciAdi);
        g.add(Ui.etiket("ŞİFRE", "alan-etiketi"), 0, satir);
        g.add(Ui.etiket("ŞİFRE (TEKRAR)", "alan-etiketi"), 1, satir++);
        g.add(sifre, 0, satir);
        g.add(sifre2, 1, satir++);
        g.add(Ui.sifreKurallari(sifre), 0, satir++, 2, 1);

        Button kaydol = Ui.dugme("Kayıt Ol", "dugme-kirmizi");
        kaydol.setMaxWidth(Double.MAX_VALUE);
        kaydol.setOnAction(e -> {
            hataVar = false;
            kontroller.forEach(Runnable::run);
            char[] s1 = sifreOku(sifre), s2 = sifreOku(sifre2);
            if (hataVar) {
                java.util.Arrays.fill(s1, '\0');
                java.util.Arrays.fill(s2, '\0');
                Ui.durum(lblDurum, "Lütfen kırmızı ile işaretli alanları düzeltin.", "hata");
                return;
            }
            try {
                satis.YasKontrolu.dogrula(dogum.getValue());   // 3. Kişi
                kayit.KayitServisi.tazele();
                hesap.HesapServisi.uyelikKontrol(kAdi.getText(), s1, s2, tc.getText(), tel.getText(), eposta.getText());
                String mail = Dogrulayici.eposta(eposta.getText());
                boolean onaylandi = KodEkrani.sor(pencere, "Üyeliğinizi onaylayın", mail,
                        h -> guvenlik.MailKodu.gonder(guvenlik.MailKodu.Amac.UYELIK, mail, true, h),
                        kod -> guvenlik.MailKodu.dogrula(guvenlik.MailKodu.Amac.UYELIK, mail, kod));
                if (!onaylandi) throw new IllegalArgumentException("Üyelik için mailinize gelen kodu girmelisiniz.");
                kayit.KayitServisi.tazele();   // kod beklenirken başka bilgisayarda üyelik açılmış olabilir
                Musteri m = KullaniciDeposu.getInstance().musteriKaydet(kAdi.getText(), s1, s2,
                        ad.getText(), soyad.getText(), tc.getText(), tel.getText(), mail);
                satis.YasKontrolu.kaydet(m.getId(), dogum.getValue());
                kayit.KayitServisi.kaydetZorunlu();   // ortak veritabanı kabul etmezse üyelik açılmaz
                Ui.durum(lblDurum, "Kayıt başarılı. Hoş geldiniz, " + m.getAdSoyad() + "!", "basari");
                Oturum.ac(m);
                MusteriEkrani.goster(pencere);
            } catch (IllegalArgumentException ex) {
                java.util.Arrays.fill(s1, '\0');
                java.util.Arrays.fill(s2, '\0');
                Ui.durum(lblDurum, ex.getMessage(), "hata");
            }
        });

        VBox v = new VBox(10, Ui.etiket("Yeni üyelik", "sekme-baslik"), g,
                Ui.etiket("Kişisel verileriniz yalnızca bilet işlemleri için kullanılır; ekranlarda maskeli gösterilir.", "ipucu"),
                kaydol);
        v.setPadding(new Insets(22));
        return v;
    }

    private static String dogumHatasi(String metin) {
        if (metin.length() < 10) return "Tarihi gg.aa.yyyy olarak tamamlayın.";
        java.time.LocalDate t = Ui.tarihCoz(metin);
        if (t == null) return "Böyle bir tarih yok.";
        try {
            satis.YasKontrolu.dogrula(t);
            return "";
        } catch (IllegalArgumentException ex) {
            return ex.getMessage();
        }
    }

    private int tekli(GridPane g, int satir, String etiket, TextField t, Function<String, String> kural) {
        Label hata = hataEtiketi();
        bagla(t, hata, kural);
        g.add(Ui.etiket(etiket, "alan-etiketi"), 0, satir, 2, 1);
        g.add(t, 0, satir + 1, 2, 1);
        g.add(hata, 0, satir + 2, 2, 1);
        return satir + 3;
    }

    private int ikili(GridPane g, int satir, String e1, TextField t1, Function<String, String> k1,
                      String e2, TextField t2, Function<String, String> k2) {
        Label h1 = hataEtiketi(), h2 = hataEtiketi();
        bagla(t1, h1, k1);
        bagla(t2, h2, k2);
        g.add(Ui.etiket(e1, "alan-etiketi"), 0, satir);
        g.add(Ui.etiket(e2, "alan-etiketi"), 1, satir);
        g.add(t1, 0, satir + 1);
        g.add(t2, 1, satir + 1);
        g.add(h1, 0, satir + 2);
        g.add(h2, 1, satir + 2);
        return satir + 3;
    }

    /** Alan her değiştiğinde ve "Kayıt Ol"a basıldığında kuralı çalıştırır. */
    private void bagla(TextField t, Label hata, Function<String, String> kural) {
        Runnable kontrol = () -> {
            t.getStyleClass().removeAll("gecersiz", "gecerli");
            try {
                kural.apply(t.getText());
                hata.setText("");
                t.getStyleClass().add("gecerli");
            } catch (IllegalArgumentException ex) {
                hata.setText(ex.getMessage());
                t.getStyleClass().add("gecersiz");
                hataVar = true;
            }
        };
        t.textProperty().addListener((o, eski, yeni) -> {
            if (yeni.isEmpty()) { hata.setText(""); t.getStyleClass().removeAll("gecersiz", "gecerli"); }
            else kontrol.run();
        });
        kontroller.add(kontrol);
    }

    // ================= Yardımcılar =================

    private static TextField alan(String ipucu) {
        TextField t = new TextField();
        t.setPromptText(ipucu);
        t.getStyleClass().add("giris");
        return t;
    }

    private static Label hataEtiketi() {
        Label l = Ui.etiket("", "alan-hatasi");
        l.setWrapText(true);
        l.setMinHeight(16);
        return l;
    }

    /** Yalnızca rakam ve en fazla {@code azami} karakter kabul eden süzgeç (yapıştırma dahil). */
    static UnaryOperator<TextFormatter.Change> sadeceRakam(int azami) {
        return d -> d.getControlNewText().matches("\\d{0," + azami + "}") ? d : null;
    }

    static UnaryOperator<TextFormatter.Change> azami(int azami) {
        return d -> d.getControlNewText().length() <= azami ? d : null;
    }

    /** Şifreyi char[] olarak alır ve alanı temizler. */
    static char[] sifreOku(PasswordField p) {
        CharSequence cs = p.getCharacters();
        char[] c = new char[cs.length()];
        for (int i = 0; i < c.length; i++) c[i] = cs.charAt(i);
        p.clear();
        return c;
    }
}
