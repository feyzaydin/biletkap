package com.biletix.biletix;

import model.Etkinlik;
import model.EtkinlikKatalogu;

import java.net.URL;
import java.util.Map;

/**
 * Örnek etkinliklere hazır afiş bağlar (3. Kişi). Afişler projeye özel çizilmiş özgün görsellerdir
 * (src/main/resources/afisler). Sadece afişi OLMAYAN örnek etkinliklere bağlanır; yöneticinin
 * yüklediği afişlere dokunulmaz. Kayıtlı veriyle açılışta da çalışır, böylece eski kayıtlar da afiş kazanır.
 */
final class OrnekAfisler {
    private static final Map<String, String> AFISLER = Map.of(
            "Yaz Akşamı Konseri", "yaz-aksami-konseri.png",
            "Hamlet", "hamlet.png",
            "Gece Yarısı Gösterisi", "gece-yarisi-gosterisi.png",
            "Kordon Müzik Festivali", "kordon-muzik-festivali.png",
            "Piyano Resitali", "piyano-resitali.png",
            "Tek Kişilik Gösteri", "tek-kisilik-gosteri.png");

    private OrnekAfisler() {}

    static void tamamla() {
        for (Etkinlik e : EtkinlikKatalogu.getInstance().getEvents()) {
            String dosya = AFISLER.get(e.getName());
            if (dosya == null) continue;
            boolean eksik = e.getPoster() == null || AfisDeposu.gorsel(e.getPoster(), 10, 10) == null;
            if (!eksik) continue;
            URL url = OrnekAfisler.class.getResource("/afisler/" + dosya);
            if (url != null) e.setPoster(url.toExternalForm());
        }
    }
}
