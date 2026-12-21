package com.biletix.biletix;

import hesap.HesapServisi;
import javafx.event.ActionEvent;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/** "Şifremi unuttum": e-posta ve yeni şifre alınır, maile gelen kodla onaylanır. */
final class SifreUnuttumEkrani {
    private SifreUnuttumEkrani() {}

    /** @return şifre yenilendiyse kullanıcı adı, vazgeçildiyse null */
    static String goster(Window sahip) {
        TextField eposta = new TextField();
        eposta.setPromptText("Üye olurken yazdığınız e-posta");
        eposta.setTextFormatter(new TextFormatter<>(GirisEkrani.azami(model.Dogrulayici.EPOSTA_AZAMI)));
        PasswordField s1 = new PasswordField(), s2 = new PasswordField();
        for (TextField t : new TextField[]{eposta, s1, s2}) t.getStyleClass().add("giris");
        Label hata = Ui.etiket("", "alan-hatasi");
        hata.setWrapText(true);
        hata.setMaxWidth(420);
        hata.setMinHeight(34);
        ButtonType devam = new ButtonType("Kod Gönder", ButtonBar.ButtonData.OK_DONE);
        ButtonType vazgec = new ButtonType("Vazgeç", ButtonBar.ButtonData.CANCEL_CLOSE);
        String[] sonuc = {null};

        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(sahip);
        d.setTitle("Biletix – Şifremi unuttum");
        d.setHeaderText("Yeni şifrenizi belirleyin. Adres kayıtlıysa mailinize onay kodu gelir.");
        d.getDialogPane().setContent(new VBox(8, Ui.etiket("E-POSTA", "alan-etiketi"), eposta,
                Ui.etiket("YENİ ŞİFRE", "alan-etiketi"), s1, Ui.etiket("YENİ ŞİFRE (TEKRAR)", "alan-etiketi"), s2,
                Ui.sifreKurallari(s1), hata));
        Ui.temali(d.getDialogPane());
        d.getDialogPane().getButtonTypes().addAll(devam, vazgec);
        d.getDialogPane().lookupButton(devam).addEventFilter(ActionEvent.ACTION, e -> {
            char[] a = oku(s1), b = oku(s2);
            try {
                if (!java.util.Arrays.equals(a, b)) throw new IllegalArgumentException("Şifreler eşleşmiyor.");
                guvenlik.SifrePolitikasi.kontrol(a, "");
                boolean oldu = KodEkrani.sor(d.getDialogPane().getScene().getWindow(), "Mailinize gelen kodu girin",
                        eposta.getText().strip(), h -> HesapServisi.sifreKoduGonder(eposta.getText(), h),
                        kod -> sonuc[0] = HesapServisi.sifreYenile(eposta.getText(), kod, a.clone(), b.clone()));
                if (!oldu) e.consume();
            } catch (IllegalArgumentException ex) {
                hata.setText(ex.getMessage());
                e.consume();
            } finally {
                guvenlik.SifreHasher.temizle(a);
                guvenlik.SifreHasher.temizle(b);
            }
        });
        d.showAndWait();
        s1.clear();
        s2.clear();
        return sonuc[0];
    }

    /** Alanı temizlemeden okur: hata olursa şifre yeniden yazılmasın. */
    private static char[] oku(PasswordField p) {
        char[] c = new char[p.getLength()];
        for (int i = 0; i < c.length; i++) c[i] = p.getCharacters().charAt(i);
        return c;
    }
}
