package kayit;

import model.Etkinlik;
import model.Kullanici;
import model.Mekan;
import model.Sanatci;
import model.Sepet;
import satis.Fatura;
import satis.IndirimKuponu;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dosyaya yazılan tüm uygulama verisi, TEK bir nesne grafiği olarak.
 * <p>
 * Neden tek paket? Bilet, koltuğun salona ait olduğunu "aynı nesne mi" (==) diye kontrol ediyor.
 * Her şey tek seferde serialize edilince aynı koltuk/salon/etkinlik nesneleri geri okunduğunda
 * da aynı nesne olarak kalır; ayrı ayrı (ya da JSON ile) kaydetseydik bu bağlar kopardı.
 */
final class VeriPaketi implements Serializable {
    private static final long serialVersionUID = 2L;
    static final int SURUM = 2;

    final int surum = SURUM;
    final ArrayList<Mekan> mekanlar = new ArrayList<>();
    final ArrayList<Sanatci> sanatcilar = new ArrayList<>();
    final ArrayList<Etkinlik> etkinlikler = new ArrayList<>();
    final ArrayList<Kullanici> kullanicilar = new ArrayList<>();
    final ArrayList<Fatura> faturalar = new ArrayList<>();
    final ArrayList<IndirimKuponu> kuponlar = new ArrayList<>();
    final HashMap<String, Sepet> sepetler = new HashMap<>();
    /** Sonradan eklendi: eski kayıt dosyalarında null gelir (serialVersionUID sabit olduğu için dosya yine okunur). */
    HashMap<String, java.time.LocalDate> dogumTarihleri = new HashMap<>();
    HashMap<String, java.time.LocalDateTime> kullanilanBiletler = new HashMap<>();
    HashMap<String, satis.OgrenciOnayi.Onay> ogrenciOnaylari = new HashMap<>();
    /** Eski dosyalarda false gelir: 18 yaş altı kuponu bir kez eklenir; yönetici sonradan silerse geri gelmez. */
    boolean gencKuponuTanimli = true;
    long faturaSayaci;

    VeriPaketi(List<Mekan> m, List<Sanatci> s, List<Etkinlik> e, List<Kullanici> k,
               List<Fatura> f, List<IndirimKuponu> ku,
               Map<String, Sepet> sep, long sayac) {
        mekanlar.addAll(m);
        sanatcilar.addAll(s);
        etkinlikler.addAll(e);
        kullanicilar.addAll(k);
        faturalar.addAll(f);
        kuponlar.addAll(ku);
        sepetler.putAll(sep);
        faturaSayaci = sayac;
    }
}
