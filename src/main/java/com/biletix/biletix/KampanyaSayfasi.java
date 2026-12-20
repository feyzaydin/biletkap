package com.biletix.biletix;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.scene.input.Clipboard;
import model.Musteri;
import satis.IndirimKuponu;
import satis.KuponServisi;

import java.time.format.DateTimeFormatter;

/**
 * Müşterinin "Kampanyalar" sekmesi (3. Kişi): geçerli kuponlar, son kullanma tarihi ve müşterinin
 * o kuponu kullanıp kullanmadığı. Kod tek tıkla kopyalanıp ödeme ekranına yapıştırılabilir.
 * <p>
 * Not: buradaki kuponlar herkese açık kampanya kuponlarıdır. Kişiye özel kuponlar (ör. e-postayla
 * gönderilen) bu listede gösterilmemelidir; aksi halde herkes görebilirdi.
 */
final class KampanyaSayfasi {
    private static final DateTimeFormatter TARIH = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private KampanyaSayfasi() {}

    /** Sekme her seçildiğinde yeniden çizilir (kupon kullanıldıysa durumu güncellenir). */
    static Tab sekme(Musteri musteri) {
        Tab t = new Tab("Kampanyalar");
        t.setContent(icerik(musteri));
        t.setOnSelectionChanged(e -> { if (t.isSelected()) t.setContent(icerik(musteri)); });
        return t;
    }

    private static ScrollPane icerik(Musteri musteri) {
        Label durum = Ui.etiket("Kodu kopyalayıp ödeme ekranındaki \"İndirim Kuponu\" alanına yapıştırın. "
                + "Her kupon kişi başı bir kez kullanılabilir.", "ipucu");
        FlowPane kartlar = new FlowPane(16, 16);
        for (IndirimKuponu k : KuponServisi.tumKuponlar()) kartlar.getChildren().add(kart(k, musteri, durum));

        VBox sayfa = new VBox(14, Ui.etiket("Kampanyalar ve İndirim Kuponları", "kart-baslik"), durum, kartlar);
        sayfa.setPadding(new Insets(20, 24, 20, 24));
        ScrollPane sp = new ScrollPane(sayfa);
        sp.setFitToWidth(true);
        return sp;
    }

    private static VBox kart(IndirimKuponu k, Musteri m, Label durum) {
        Label yuzde = Ui.etiket("%" + k.getYuzde(), "istatistik-deger", "kirmizi");
        yuzde.setStyle("-fx-font-size: 34px;");
        Label aciklama = Ui.etiket(aciklama(k));
        aciklama.setWrapText(true);
        Label kod = Ui.etiket(k.getKod(), "hucre-kalin");
        kod.setStyle("-fx-font-family: monospace; -fx-font-size: 16px; -fx-border-color: #1B2A5E; "
                + "-fx-border-style: dashed; -fx-border-radius: 6; -fx-padding: 6 12 6 12;");

        String durumMetni;
        boolean kullanilabilir = false;
        if (k.kullandiMi(m.getId())) durumMetni = "✓ Bu kuponu kullandınız";
        else if (k.suresiDolduMu()) durumMetni = "Süresi doldu";
        else if (k.getKalanKullanim() <= 0) durumMetni = "Kullanım hakkı tükendi";
        else { durumMetni = "Kullanılabilir · kalan " + k.getKalanKullanim() + " hak"; kullanilabilir = true; }

        Button kopyala = Ui.dugme("Kodu Kopyala", "dugme-lacivert", "dugme-kucuk");
        kopyala.setDisable(!kullanilabilir);
        kopyala.setOnAction(e -> {
            ClipboardContent c = new ClipboardContent();
            c.putString(k.getKod());
            Clipboard.getSystemClipboard().setContent(c);
            Ui.durum(durum, k.getKod() + " kopyalandı. Ödeme ekranında kupon alanına yapıştırabilirsiniz (Ctrl+V).", "basari");
        });

        VBox v = new VBox(8, yuzde, aciklama, kod,
                Ui.etiket("Son gün: " + k.getSonGecerlilik().format(TARIH), "ipucu"),
                Ui.etiket(durumMetni, kullanilabilir ? "alan-etiketi" : "ipucu"), kopyala);
        v.getStyleClass().add("kart");
        v.setPrefWidth(260);
        v.setAlignment(Pos.TOP_LEFT);
        if (!kullanilabilir) v.setOpacity(0.6);
        return v;
    }

    private static String aciklama(IndirimKuponu k) {
        return switch (k.getKod()) {
            case "OGRENCI10" -> "Öğrencilere özel, tüm etkinliklerde %10 indirim.";
            case "YILBASI25" -> "Yılbaşı kampanyası: sepette %25 indirim.";
            case "HOSGELDIN50" -> "Yeni üyelere hoş geldin hediyesi: ilk alışverişte %50 indirim.";
            default -> "Tüm etkinliklerde %" + k.getYuzde() + " indirim.";
        };
    }
}
