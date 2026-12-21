package satis;

import exception.OdemeBasarisizException;
import model.*;
import odeme.HavaleOdeme;
import odeme.KrediKartiOdeme;
import odeme.Odeme;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Örnek etkinliklere geçmiş satış kayıtları üretir: her dolu koltuğun arkasında bir müşteri, bilet ve fatura vardır,
 * böylece salon doluluğu ile kişi listesi uyuşur. (Eskiden koltuklar rastgele "dolu" işaretleniyordu, kişisi yoktu.)
 * <p>
 * Kişiler uydurmadır: telefonlar kullanılmayan 500 aralığında, e-postalar .local uzantılıdır; bu hesaplara
 * giriş yapılamaz (geçerli bir şifre hash'leri yoktur).
 */
public final class OrnekSatislar {
    private static final int MUSTERI_SAYISI = 80;
    private static final String GIRIS_KAPALI = "giris-kapali";

    /** Örnek etkinlik adı → satılmış bilet sayısı. */
    private static final Map<String, Integer> SATISLAR = Map.of(
            "Yaz Akşamı Konseri", 90, "Hamlet", 72, "Gece Yarısı Gösterisi", 30,
            "Kordon Müzik Festivali", 84, "Piyano Resitali", 60, "Tek Kişilik Gösteri", 42);

    private static final String[] ADLAR = {"Elif", "Yusuf", "Defne", "Emir", "Nehir", "Kerem", "Ada", "Burak",
            "Selin", "Onur", "İrem", "Barış", "Ceren", "Tolga", "Gizem", "Serkan", "Melis", "Hakan", "Esra", "Umut"};
    private static final String[] SOYADLAR = {"Yıldız", "Çelik", "Arslan", "Koç", "Şahin", "Öztürk", "Aksoy",
            "Polat", "Güneş", "Kurt", "Bulut", "Özkan", "Taş", "Çetin", "Keskin", "Ünal", "Işık"};

    private OrnekSatislar() {}

    /**
     * Açılışta çağrılır. Arkasında bileti olmayan dolu koltukları boşaltır (eski kayıt dosyalarında kalmış olabilir).
     * İlk açılışta ya da böyle koltuklar bulunduysa örnek satışları üretir.
     * @return bir şey değiştiyse true (kaydedilmesi için)
     */
    public static boolean hazirla(boolean ilkAcilis) {
        boolean yetimVardi = yetimKoltuklariBosalt() > 0;
        if (!ilkAcilis && !yetimVardi) return false;
        if (KullaniciDeposu.getInstance().bul(kullaniciAdi(0)).isEmpty()) uret();
        return true;
    }

    static int yetimKoltuklariBosalt() {
        int sayi = 0;
        List<Fatura> faturalar = SatisYoneticisi.getInstance().getFaturalar();
        for (Etkinlik e : EtkinlikKatalogu.getInstance().getEvents()) {
            Set<String> biletli = new HashSet<>();
            for (Fatura f : faturalar)
                for (Bilet b : f.getBiletler())
                    if (b.getDurum() == RezervasyonDurumu.AKTIF && b.getEtkinlik().getId().equals(e.getId()))
                        biletli.add(b.getKoltuk().getKod());
            for (String kod : e.getDoluKoltuklar())
                if (!biletli.contains(kod)) { e.bosalt(kod); sayi++; }
        }
        return sayi;
    }

    private static void uret() {
        Random r = new Random(42);
        List<Musteri> musteriler = musteriler(r);

        // Her satış: bir etkinlikte yan yana 1-4 koltuk. Karıştırılıp eskiden yeniye tarihlenir.
        List<List<Bilet>> gruplar = new ArrayList<>();
        for (Etkinlik e : EtkinlikKatalogu.getInstance().getEvents()) {
            int kalan = SATISLAR.getOrDefault(e.getName(), 0);
            List<Koltuk> koltuklar = e.getPlace().getKoltuks();
            Set<String> secilen = new HashSet<>(e.getDoluKoltuklar());
            for (int deneme = 0; kalan > 0 && deneme < 5000; deneme++) {
                int bas = r.nextInt(koltuklar.size()), adet = Math.min(kalan, 1 + r.nextInt(4));
                List<Bilet> grup = new ArrayList<>();
                for (int i = bas; i < Math.min(bas + adet, koltuklar.size()); i++) {
                    Koltuk k = koltuklar.get(i);
                    if (k.getLine() != koltuklar.get(bas).getLine() || !secilen.add(k.getKod())) break;
                    grup.add(k.isVip() ? new VIPBilet(e, k) : new StandartBilet(e, k));
                }
                if (grup.isEmpty()) continue;
                gruplar.add(grup);
                kalan -= grup.size();
            }
        }
        Collections.shuffle(gruplar, r);
        Set<String> ogrenciBiletiOlan = new HashSet<>();
        LocalDateTime tarih = LocalDateTime.now().minusDays(30);
        long adim = 29L * 24 * 60 / Math.max(1, gruplar.size());   // dakika
        for (int i = 0; i < gruplar.size(); i++) {
            Musteri m = musteriler.get(i % musteriler.size());
            List<Bilet> grup = gruplar.get(i);
            Bilet ilk = grup.get(0);
            // Etkinlik başına kişi başı en fazla 1 öğrenci bileti
            if (!ilk.getKoltuk().isVip() && r.nextInt(3) == 0 && ogrenciBiletiOlan.add(m.getId() + ilk.getEtkinlik().getId()))
                grup.set(0, new OgrenciBilet(ilk.getEtkinlik(), ilk.getKoltuk()));
            SatisYoneticisi.getInstance().ornekSatisEkle(m, grup, odeme(m, r), tarih.plusMinutes(i * adim));
        }
    }

    private static Odeme odeme(Musteri m, Random r) {
        try {
            return r.nextInt(3) == 0 ? new HavaleOdeme(m.getAdSoyad(), "TR330006100519786457841326")
                    : new KrediKartiOdeme(m.getAdSoyad(), "4242424242424242", 12, LocalDate.now().getYear() + 2, "123");
        } catch (OdemeBasarisizException e) {
            throw new IllegalStateException("Örnek ödeme oluşturulamadı", e);
        }
    }

    private static List<Musteri> musteriler(Random r) {
        List<Musteri> l = new ArrayList<>();
        for (int i = 0; i < MUSTERI_SAYISI; i++) {
            // 20 ad × 17 soyad: aralarında asal adımlarla her kişinin ad soyadı farklı çıkar.
            Musteri m = new Musteri(kullaniciAdi(i), GIRIS_KAPALI, ADLAR[i % ADLAR.length], SOYADLAR[i % SOYADLAR.length],
                    testTc(200 + i), String.format("500000%04d", 100 + i), "ornek" + i + "@biletix.local");
            KullaniciDeposu.getInstance().ornekMusteriEkle(m);
            YasKontrolu.kaydet(m.getId(), LocalDate.now().minusYears(19 + r.nextInt(40)).minusDays(r.nextInt(365)));
            l.add(m);
        }
        return l;
    }

    private static String kullaniciAdi(int i) { return "ornek_" + i; }

    /** 100000 ile başlayan, algoritmaya uygun deneme numarası. */
    static String testTc(int sira) {
        String ilk9 = String.format("100000%03d", sira);
        int tek = 0, cift = 0, toplam = 0;
        for (int i = 0; i < 9; i++) {
            int d = ilk9.charAt(i) - '0';
            if (i % 2 == 0) tek += d; else cift += d;
            toplam += d;
        }
        int onuncu = Math.floorMod(tek * 7 - cift, 10);
        return ilk9 + onuncu + (toplam + onuncu) % 10;
    }
}
