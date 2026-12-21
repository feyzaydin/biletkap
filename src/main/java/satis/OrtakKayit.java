package satis;

import exception.BiletSistemiException;
import model.Bilet;
import model.Etkinlik;
import model.Musteri;

import java.util.List;

/**
 * Ortak veritabanı kipinde satış, iade ve kapı girişinin tek hakemi (kayit.Veritabani uygular).
 * <p>
 * Kural: önce buraya yazılır, KABUL EDİLİRSE bellekteki veri değişir. Böylece iki bilgisayar aynı koltuğu satamaz,
 * aynı bileti iki kez iade edemez, aynı bileti iki kapıdan geçiremez. Exception = hiçbir şey değişmedi.
 */
public interface OrtakKayit {
    /** Ödemeden önce: koltuklar hâlâ boş mu, etkinlik satışta mı, kupon kullanılabilir mi? */
    void satisOncesi(Musteri m, List<Bilet> biletler, IndirimKuponu kupon) throws BiletSistemiException;
    /** Bütün bilgisayarlarda benzersiz, artan fatura sırası. */
    long faturaSirasi() throws BiletSistemiException;
    void satisYaz(Fatura f, IndirimKuponu kupon) throws BiletSistemiException;
    void iadeYaz(Bilet b) throws BiletSistemiException;
    /** Etkinliği satıştan kaldırır ve verilen (aktif) biletlerin hepsini iade eder; ya hepsi ya hiçbiri. */
    void etkinlikIptalYaz(Etkinlik e, List<Bilet> biletler) throws BiletSistemiException;
    /** Müşteriyi siler, faturalarını isimsiz bırakır. Yaklaşan etkinliğe bileti varsa reddeder. */
    void hesapSilYaz(Musteri m) throws BiletSistemiException;
    /** @return true: giriş yazıldı; false: bilet bu arada başka bir kapıda kullanılmış ya da iade edilmiş */
    boolean girisYaz(Bilet b, java.time.LocalDateTime zaman) throws BiletSistemiException;
}
