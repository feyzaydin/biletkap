package com.biletix.biletix;

import hesap.HesapServisi;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import model.Musteri;
import satis.OgrenciOnayi;
import satis.YasKontrolu;

import java.time.format.DateTimeFormatter;

/** Müşterinin "Profilim" sekmesi: kendi bilgileri, öğrenci onayı ve hesap işlemleri. */
final class ProfilSayfasi {
    private static final DateTimeFormatter TARIH = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private ProfilSayfasi() {}

    /** @param degisti telefon gibi bir bilgi değişince üst başlığı yeniler */
    static Tab sekme(Stage pencere, Runnable degisti) {
        Tab t = new Tab("Profilim");
        VBox bilgi = new VBox();
        Runnable yenile = () -> {
            bilgi.getChildren().setAll(bilgiler(Oturum.musteriGerekli()));
            degisti.run();
        };
        bilgi.getChildren().setAll(bilgiler(Oturum.musteriGerekli()));
        t.setOnSelectionChanged(e -> { if (t.isSelected() && Oturum.getKullanici() instanceof Musteri) yenile.run(); });
        VBox sayfa = new VBox(16, bilgi, ogrenci(Oturum.musteriGerekli()), degistir(pencere, yenile), sil(pencere));
        sayfa.setPadding(new Insets(20, 24, 20, 24));
        ScrollPane sp = new ScrollPane(sayfa);
        sp.setFitToWidth(true);
        t.setContent(sp);
        return t;
    }

    private static VBox bilgiler(Musteri m) {
        GridPane g = new GridPane();
        g.setHgap(24);
        g.setVgap(8);
        String[][] satirlar = {
                {"AD SOYAD", m.getAdSoyad()}, {"KULLANICI ADI", m.getKullaniciAdi()}, {"TC KİMLİK NO", m.getTcMaskeli()},
                {"DOĞUM TARİHİ", YasKontrolu.dogumTarihi(m.getId()).map(d -> d.format(TARIH)).orElse("-")},
                {"TELEFON", m.getTelefonMaskeli()}, {"E-POSTA", m.getEposta()}};
        for (int i = 0; i < satirlar.length; i++)
            g.addRow(i, Ui.etiket(satirlar[i][0], "alan-etiketi"), Ui.etiket(satirlar[i][1], "hucre-kalin"));
        return kart("Bilgilerim", g);
    }

    private static VBox ogrenci(Musteri m) {
        Label durum = Ui.etiket("");
        TextField eposta = alan("ad.soyad@okul.edu.tr"), kod = alan("6 haneli kod");
        eposta.setTextFormatter(new TextFormatter<>(GirisEkrani.azami(model.Dogrulayici.EPOSTA_AZAMI)));
        kod.setTextFormatter(new TextFormatter<>(GirisEkrani.sadeceRakam(6)));
        kod.setMaxWidth(160);
        HBox.setHgrow(eposta, Priority.ALWAYS);
        eposta.setMaxWidth(360);
        Button gonder = Ui.dugme("Kod Gönder", "dugme-lacivert"), onayla = Ui.dugme("Onayla", "dugme-kirmizi");
        HBox kodSatiri = new HBox(10, kod, onayla);
        kodSatiri.setAlignment(Pos.CENTER_LEFT);
        kodSatiri.managedProperty().bind(kodSatiri.visibleProperty());
        kodSatiri.setVisible(false);
        HBox epostaSatiri = new HBox(10, eposta, gonder);
        epostaSatiri.setAlignment(Pos.CENTER_LEFT);
        Label not = Ui.etiket("Onay 1 yıl geçerlidir. " + (bildirim.MailServisi.aktif()
                ? "Kod gelmediyse spam klasörüne de bakın." : "Bu bilgisayarda mail ayarı yok: kod ekranın köşesinde görünür."), "ipucu");
        not.setWrapText(true);

        Runnable durumYaz = () -> {
            if (OgrenciOnayi.ogrenciMi(m)) {
                OgrenciOnayi.Onay o = OgrenciOnayi.onay(m.getId()).orElseThrow();
                Ui.durum(durum, "✓ Öğrenci hesabı: " + o.eposta() + " · son gün " + o.bitis().format(TARIH), "basari");
            } else {
                Ui.durum(durum, OgrenciOnayi.onay(m.getId()).isPresent() ? "Öğrenci onayınızın süresi doldu; yeniden onaylayın."
                        : "Öğrenci indirimi için okul e-postanızı onaylayın.", null);
            }
        };
        durum.getStyleClass().add("durum");
        durum.setWrapText(true);
        durumYaz.run();

        gonder.setOnAction(e -> {
            try {
                boolean gitti = OgrenciOnayi.kodGonder(m, eposta.getText(),
                        h -> javafx.application.Platform.runLater(() -> Ui.durum(durum, h, "hata")));
                kodSatiri.setVisible(true);
                kod.requestFocus();
                Ui.durum(durum, gitti ? "Kod gönderiliyor. 10 dakika içinde girin."
                        : "Az önce kod gönderildi. Yeni kod için 1 dakika bekleyin.", null);
            } catch (IllegalArgumentException ex) {
                Ui.durum(durum, ex.getMessage(), "hata");
            }
        });
        onayla.setOnAction(e -> {
            try {
                OgrenciOnayi.onayla(m, kod.getText());
                kayit.KayitServisi.kaydetSessiz();
                eposta.clear();
                kodSatiri.setVisible(false);
                durumYaz.run();
            } catch (IllegalArgumentException ex) {
                Ui.durum(durum, ex.getMessage(), "hata");
            }
            kod.clear();
        });
        eposta.setOnAction(e -> gonder.fire());
        kod.setOnAction(e -> onayla.fire());
        return kart("Öğrenciyim", durum, epostaSatiri, kodSatiri, not);
    }

    private static VBox degistir(Stage pencere, Runnable yenile) {
        Label durum = Ui.etiket("", "durum");
        durum.setWrapText(true);
        TextField tel = alan("5XXXXXXXXX"), eposta = alan("yeni@alan.com");
        tel.setTextFormatter(new TextFormatter<>(GirisEkrani.sadeceRakam(10)));
        eposta.setTextFormatter(new TextFormatter<>(GirisEkrani.azami(model.Dogrulayici.EPOSTA_AZAMI)));
        PasswordField sifre = new PasswordField();
        sifre.getStyleClass().add("giris");
        sifre.setPromptText("Şu anki şifreniz");
        Button telDegis = Ui.dugme("Telefonu Değiştir", "dugme-lacivert"), epostaDegis = Ui.dugme("E-postayı Değiştir", "dugme-lacivert");
        telDegis.setOnAction(e -> islem(durum, () -> {
            String yeni = tel.getText();
            Musteri m = Oturum.musteriGerekli();
            if (!KodEkrani.sor(pencere, "Telefonunuzu değiştirmek için mailinize gelen kodu girin", m.getEposta(),
                    h -> HesapServisi.telefonKoduGonder(m, yeni, h), kod -> HesapServisi.telefonDegistir(m, yeni, kod))) return;
            tel.clear();
            yenile.run();
            Ui.durum(durum, "Telefon numaranız değişti.", "basari");
        }));
        epostaDegis.setOnAction(e -> islem(durum, () -> {
            String yeni = eposta.getText().strip();
            Musteri m = Oturum.musteriGerekli();
            char[] s = GirisEkrani.sifreOku(sifre);
            try {
                if (!KodEkrani.sor(pencere, "Yeni adresinize gelen kodu girin", yeni,
                        h -> HesapServisi.epostaKoduGonder(m, s.clone(), yeni, h), kod -> HesapServisi.epostaDegistir(m, yeni, kod))) return;
            } finally {
                java.util.Arrays.fill(s, '\0');
            }
            eposta.clear();
            yenile.run();
            Ui.durum(durum, "E-posta adresiniz değişti.", "basari");
        }));
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(10);
        eposta.setPrefWidth(260);
        g.addRow(0, Ui.etiket("YENİ TELEFON", "alan-etiketi"), tel);
        g.add(telDegis, 3, 0);
        g.addRow(1, Ui.etiket("YENİ E-POSTA", "alan-etiketi"), eposta, sifre, epostaDegis);
        return kart("Telefon ve e-posta", g, durum);
    }

    private static VBox sil(Stage pencere) {
        Label durum = Ui.etiket("", "durum");
        durum.setWrapText(true);
        Label not = Ui.etiket("Kişisel bilgileriniz silinir ve geri getirilemez. Geçmiş satışlar isimsiz olarak kalır. "
                + "Yaklaşan etkinliğe biletiniz varsa önce iade etmelisiniz.", "ipucu");
        not.setWrapText(true);
        Button b = Ui.dugme("Hesabımı Sil", "dugme-kirmizi");
        b.setOnAction(e -> islem(durum, () -> {
            Musteri m = Oturum.musteriGerekli();
            if (!KodEkrani.sor(pencere, "Hesabınız kalıcı olarak silinecek. Onaylamak için mailinize gelen kodu girin", m.getEposta(),
                    h -> HesapServisi.silmeKoduGonder(m, h), kod -> HesapServisi.hesapSil(m, kod))) return;
            Oturum.kapat();
            GirisEkrani.goster(pencere);
        }));
        return kart("Hesabı sil", not, b, durum);
    }

    private static void islem(Label durum, Runnable is) {
        try {
            Ui.durum(durum, "", null);
            is.run();
        } catch (IllegalArgumentException ex) {
            Ui.durum(durum, ex.getMessage(), "hata");
        }
    }

    private static TextField alan(String ipucu) {
        TextField t = new TextField();
        t.setPromptText(ipucu);
        t.getStyleClass().add("giris");
        return t;
    }

    private static VBox kart(String baslik, javafx.scene.Node... icerik) {
        VBox k = new VBox(12, Ui.etiket(baslik, "kart-baslik"));
        k.getChildren().addAll(icerik);
        k.getStyleClass().add("kart");
        return k;
    }
}
