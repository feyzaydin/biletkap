package rapor;

import model.Bilet;
import model.Etkinlik;
import model.EtkinlikKatalogu;
import model.Kullanici;
import model.RezervasyonDurumu;
import model.Rol;
import satis.Fatura;
import satis.SatisYoneticisi;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Yönetici raporları: gelir, satılan bilet, doluluk.
 * <p>
 * Yetki kontrolü BURADA yapılır (sadece "Raporlar" düğmesini gizlemek yetmez): her metod isteyen
 * kullanıcıyı alır; ADMIN ya da ORGANIZATOR değilse SecurityException fırlatır.
 * Gelir, satışlardan (faturalardan) hesaplanır ve iadeler düşülür.
 */
public final class RaporServisi {

    /** Bir etkinliğin rapor satırı. */
    public record EtkinlikRaporu(String ad, String tur, LocalDateTime tarih, int satilanBilet, int iadeEdilenBilet,
                                 int kapasite, int doluKoltuk, double dolulukOrani, BigDecimal netGelir) {}

    /** Panodaki özet kutucukları. */
    public record Ozet(BigDecimal brutSatis, BigDecimal iadeTutari, BigDecimal netGelir, int satilanBilet,
                       int iadeEdilenBilet, int faturaSayisi, double ortalamaDoluluk, int davetiye) {}

    private RaporServisi() {}

    private static void yetkiKontrol(Kullanici k) {
        if (k == null || (k.getRol() != Rol.ADMIN && k.getRol() != Rol.ORGANIZATOR))
            throw new SecurityException("Raporları yalnızca yöneticiler görebilir.");
    }

    public static Ozet ozet(Kullanici isteyen) {
        yetkiKontrol(isteyen);
        List<Fatura> faturalar = SatisYoneticisi.getInstance().getFaturalar();
        BigDecimal brut = BigDecimal.ZERO, iade = BigDecimal.ZERO;
        int satilan = 0, iadeSayisi = 0, davetiye = 0, satisFaturasi = 0;
        for (Fatura f : faturalar) {
            if (f.isDavetiye()) {   // davetiyeler satış değildir: ayrı sayılır
                davetiye += (int) f.getBiletler().stream().filter(b -> b.getDurum() == RezervasyonDurumu.AKTIF).count();
                continue;
            }
            satisFaturasi++;
            brut = brut.add(f.getToplam());
            iade = iade.add(f.getIadeEdilenTutar());
            for (Bilet b : f.getBiletler()) {
                if (b.getDurum() == RezervasyonDurumu.AKTIF) satilan++; else iadeSayisi++;
            }
        }
        double doluluk = EtkinlikKatalogu.getInstance().getEvents().stream()
                .mapToDouble(RaporServisi::doluluk).average().orElse(0);
        return new Ozet(brut, iade, brut.subtract(iade), satilan, iadeSayisi, satisFaturasi, doluluk, davetiye);
    }

    public static List<EtkinlikRaporu> etkinlikRaporlari(Kullanici isteyen) {
        yetkiKontrol(isteyen);
        List<Fatura> faturalar = SatisYoneticisi.getInstance().getFaturalar();
        List<EtkinlikRaporu> satirlar = new ArrayList<>();
        for (Etkinlik e : EtkinlikKatalogu.getInstance().getEvents()) {
            int satilan = 0, iade = 0;
            BigDecimal gelir = BigDecimal.ZERO;
            for (Fatura f : faturalar) {
                if (f.isDavetiye()) continue;   // davetiyeler satış sayılmaz
                for (Bilet b : f.getBiletler()) {
                    if (!b.getEtkinlik().getId().equals(e.getId())) continue;   // id ile: düzenlenen etkinlik de sayılır
                    if (b.getDurum() == RezervasyonDurumu.AKTIF) {
                        satilan++;
                        gelir = gelir.add(f.biletinOdenenTutari(b));
                    } else {
                        iade++;
                    }
                }
            }
            int kapasite = e.getPlace() == null ? 0 : e.getPlace().getKoltuks().size();
            satirlar.add(new EtkinlikRaporu(e.getName(), e.getTur(), e.getDate(), satilan, iade,
                    kapasite, e.getDoluKoltukSayisi(), doluluk(e), gelir));
        }
        satirlar.sort(Comparator.comparing(EtkinlikRaporu::tarih));
        return satirlar;
    }

    /** Tüm satışlar (yeniden eskiye). */
    public static List<Fatura> faturalar(Kullanici isteyen) {
        yetkiKontrol(isteyen);
        List<Fatura> l = new ArrayList<>(SatisYoneticisi.getInstance().getFaturalar());
        l.sort(Comparator.comparing(Fatura::getTarih).reversed());
        return l;
    }

    /** Kayıtlı kullanıcılar (yönetici ekranı; kişisel veriler ekranda maskelenir). */
    public static List<Kullanici> kullanicilar(Kullanici isteyen) {
        if (isteyen == null || isteyen.getRol() != Rol.ADMIN)   // en az yetki: kişisel veriler sadece ADMIN'e
            throw new SecurityException("Kullanıcı listesini yalnızca ADMIN görebilir.");
        return model.KullaniciDeposu.getInstance().getKullanicilar();
    }

    /** Türe göre net gelir (pasta grafiği için). */
    public static Map<String, BigDecimal> turBazindaGelir(Kullanici isteyen) {
        Map<String, BigDecimal> sonuc = new LinkedHashMap<>();
        for (EtkinlikRaporu r : etkinlikRaporlari(isteyen))
            sonuc.merge(r.tur(), r.netGelir(), BigDecimal::add);
        return sonuc;
    }

    /** Doluluk oranı 0.0 – 1.0 (koltuklu alanlar üzerinden). */
    public static double doluluk(Etkinlik e) {
        if (e.getPlace() == null || e.getPlace().getKoltuks().isEmpty()) return 0;
        return (double) e.getDoluKoltukSayisi() / e.getPlace().getKoltuks().size();
    }
}
