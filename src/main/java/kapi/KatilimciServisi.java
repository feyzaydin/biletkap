package kapi;

import model.Bilet;
import model.Etkinlik;
import model.EtkinlikKatalogu;
import model.Kullanici;
import model.RezervasyonDurumu;
import model.Rol;
import satis.Fatura;
import satis.SatisYoneticisi;

import java.text.Collator;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Görevlinin görebildiği tek veri: bugünkü ve gelecek etkinlikler ile onların katılımcı listesi.
 * Katılımcıda yalnızca ad soyad ve bilet vardır; TC, telefon, e-posta, ödeme bilgisi verilmez (en az yetki).
 */
public final class KatilimciServisi {

    /** @param giris kapıdan giriş zamanı; henüz girmediyse null */
    public record Katilimci(String adSoyad, Bilet bilet, LocalDateTime giris) {}

    private KatilimciServisi() {}

    private static void yetkiKontrol(Kullanici k) {
        if (k == null || (k.getRol() != Rol.ADMIN && k.getRol() != Rol.ORGANIZATOR))
            throw new SecurityException("Katılımcı listesini yalnızca görevliler görebilir.");
    }

    public static List<Etkinlik> etkinlikler(Kullanici isteyen) {
        yetkiKontrol(isteyen);
        return EtkinlikKatalogu.getInstance().getEvents().stream()
                .filter(e -> !e.getDate().toLocalDate().isBefore(LocalDate.now()))
                .sorted(Comparator.comparing(Etkinlik::getDate)).toList();
    }

    /** Etkinliğin geçerli (iade edilmemiş) biletleri, ada göre sıralı. */
    public static List<Katilimci> liste(Kullanici isteyen, Etkinlik e) {
        yetkiKontrol(isteyen);
        List<Katilimci> l = new ArrayList<>();
        for (Fatura f : SatisYoneticisi.getInstance().getFaturalar())
            for (Bilet b : f.getBiletler())
                if (b.getEtkinlik().getId().equals(e.getId()) && b.getDurum() == RezervasyonDurumu.AKTIF)
                    l.add(new Katilimci(f.getMusteriAdSoyad(), b, KapiKontrolu.girisZamani(b)));
        Collator tr = Collator.getInstance(Locale.forLanguageTag("tr"));
        l.sort(Comparator.comparing(Katilimci::adSoyad, tr)
                .thenComparing(k -> k.bilet().getKoltuk().getLine())
                .thenComparing(k -> k.bilet().getKoltuk().getNumber()));
        return l;
    }
}
