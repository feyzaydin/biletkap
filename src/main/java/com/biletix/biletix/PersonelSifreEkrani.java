package com.biletix.biletix;

import javafx.event.ActionEvent;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import model.KullaniciDeposu;

/** Yönetici ve görevli şifresini belirleme penceresi: ilk açılışta ve yönetici isteyince. */
final class PersonelSifreEkrani {
    private static final ButtonType KAYDET = new ButtonType("Kaydet", ButtonBar.ButtonData.OK_DONE);
    private static final ButtonType VAZGEC = new ButtonType("Vazgeç", ButtonBar.ButtonData.CANCEL_CLOSE);

    private PersonelSifreEkrani() {}

    /** @return şifreler kaydedildiyse true, vazgeçildiyse false */
    static boolean goster(Window sahip) {
        KullaniciDeposu depo = KullaniciDeposu.getInstance();
        boolean mevcutGerekli = depo.yoneticiVar();
        PasswordField mevcut = new PasswordField(), y1 = new PasswordField(), y2 = new PasswordField(),
                g1 = new PasswordField(), g2 = new PasswordField();

        GridPane g = new GridPane();
        g.setHgap(12);
        g.setVgap(8);
        int satir = 0;
        if (mevcutGerekli) g.addRow(satir++, Ui.etiket("MEVCUT YÖNETİCİ ŞİFRESİ", "alan-etiketi"), mevcut);
        g.addRow(satir++, Ui.etiket("YENİ YÖNETİCİ ŞİFRESİ", "alan-etiketi"), y1);
        g.addRow(satir++, Ui.etiket("YENİ YÖNETİCİ ŞİFRESİ (TEKRAR)", "alan-etiketi"), y2);
        g.add(Ui.sifreKurallari(y1), 0, satir++, 2, 1);
        g.addRow(satir++, Ui.etiket("GÖREVLİ ŞİFRESİ", "alan-etiketi"), g1);
        g.addRow(satir++, Ui.etiket("GÖREVLİ ŞİFRESİ (TEKRAR)", "alan-etiketi"), g2);
        g.add(Ui.sifreKurallari(g1), 0, satir, 2, 1);
        Label hata = Ui.etiket("", "alan-hatasi");
        hata.setWrapText(true);
        hata.setMaxWidth(430);
        hata.setMinHeight(34);

        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(sahip);
        d.setTitle("Biletix – Yönetici ve görevli şifresi");
        d.setHeaderText("Kullanıcı adları: \"" + KullaniciDeposu.YONETICI_ADI + "\" ve \"" + KullaniciDeposu.GOREVLI_ADI
                + "\".\nİki şifre birbirinden farklı olmalıdır.");
        d.getDialogPane().setContent(new VBox(10, g, hata));
        Ui.temali(d.getDialogPane());
        d.getDialogPane().getButtonTypes().addAll(KAYDET, VAZGEC);
        // Hata varsa pencere kapanmaz; mesaj içeride gösterilir.
        d.getDialogPane().lookupButton(KAYDET).addEventFilter(ActionEvent.ACTION, e -> {
            try {
                depo.personelSifreleriniAyarla(oku(mevcut), oku(y1), oku(y2), oku(g1), oku(g2));
                kayit.KayitServisi.kaydetSessiz();
            } catch (IllegalArgumentException ex) {
                hata.setText(ex.getMessage());
                e.consume();
            }
        });
        return d.showAndWait().orElse(VAZGEC) == KAYDET;
    }

    private static char[] oku(PasswordField p) { return GirisEkrani.sifreOku(p); }
}
