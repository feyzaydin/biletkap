package com.biletix.biletix;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import model.Musteri;
import satis.OgrenciOnayi;
import satis.YasKontrolu;

import java.time.format.DateTimeFormatter;

/** Müşterinin "Profilim" sekmesi: kendi bilgileri ve öğrenci onayı. */
final class ProfilSayfasi {
    private static final DateTimeFormatter TARIH = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private ProfilSayfasi() {}

    static Tab sekme(Musteri m) {
        Tab t = new Tab("Profilim");
        VBox sayfa = new VBox(16, bilgiler(m), ogrenci(m));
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
        // Mail sistemi bağlanınca bu not kalkacak.
        Label not = Ui.etiket("Onay 1 yıl geçerlidir. Mail gönderimi henüz bağlı değil: kod şimdilik ekranda bildirim olarak görünür.", "ipucu");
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
                OgrenciOnayi.kodGonder(m, eposta.getText());
                kodSatiri.setVisible(true);
                kod.requestFocus();
                Ui.durum(durum, "Kod gönderildi. 10 dakika içinde girin.", null);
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
