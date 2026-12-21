# Modüller Arası Arayüzler (Sözleşme)

Bu dosya, modüllerin **birbirini çağırdığı** metodların imzalarını tanımlar.
Burada yazan metodlar herkes için bağlayıcıdır: adı, parametreleri ve dönüş tipi
değiştirilmeden kullanılır. Sınıfların geri kalanı (alanlar, yardımcı metodlar,
ekran kodu) tamamen sınıfın sahibine aittir.

| Kişi | Modül | Paket |
|---|---|---|
| 1. Kişi — ____________ | Etkinlik Kataloğu ve Kontrol Paneli | `model` (etkinlik/mekan/koltuk), `com.biletix.biletix` (yönetici ekranları) |
| 2. Kişi — ____________ | Kullanıcı ve Bilet Sistemi | `com.biletapp.model` (kullanıcı/bilet) |
| 3. Kişi — ____________ | Ödeme, Raporlar ve Entegrasyon | `odeme`, `satis`, `rapor`, `kayit`, `guvenlik`, `exception`, `com.biletix.biletix` (ödeme/fatura/rapor ekranları) |

## 0. Teknoloji

- **Java 27 (JDK 27)**, **JavaFX 21** (Swing kullanılmaz), Maven. Ek kütüphane: ZXing (QR kod).
- Çalıştırma: `./mvnw javafx:run` (Windows: `mvnw.cmd javafx:run`). Açılış sınıfı
  `com.biletix.biletix.HelloApplication`, ilk ekran Yönetici Paneli (`AdminPaneli.fxml`).
- Proje tek bir Java modülüdür (`module com.biletix.biletix`, bkz. `src/main/java/module-info.java`).
  Yeni bir paket eklendiğinde FXML'in ulaşması gerekiyorsa `module-info.java`'ya
  `opens <paket> to javafx.fxml;` satırı eklenir.
- Ekranlar FXML + controller olarak yazılır; renkler ve stiller `src/main/resources/tema.css`'te.

---

## 1. Ortak kurallar

- **Para:** her zaman `java.math.BigDecimal` (asla `double` / `float`).
- **Id'ler:** `String` (oluştururken `UUID.randomUUID().toString()`).
- **Tarih/saat:** `java.time.LocalDateTime`.
- **Listeler:** dışarıya `List<...>` döndürülür; mümkünse `List.copyOf(...)` ile
  değiştirilemez kopya verilir (encapsulation).
- **İsimlendirme:** yeni sınıf ve metod adları Türkçe, karaktersiz (`ş`, `ğ`, `ı` yok):
  `Koltuk`, `fiyatHesapla()`, `isDolu()`. 1. Kişi'nin model sınıflarındaki mevcut
  adlar (`getName()`, `getPlace()`, `getPrice()`...) Bölüm 2'de yazıldığı gibi kalır.
- **Kaydetme:** tüm model sınıfları dosyaya kaydedilebilir olmalı. Alanlar sade
  tiplerden oluşsun (String, int, boolean, BigDecimal, LocalDateTime, List, Set, enum);
  `Thread`, `Stage`, `Node`, `Image` gibi JavaFX/ekran nesneleri model sınıflarında
  alan olarak tutulmaz (ör. afiş görseli değil, yalnızca adresi `String` olarak tutulur).
- **Hassas veri:** model sınıflarında kart numarası, CVV veya düz metin şifre
  alanı bulunmaz (bkz. Bölüm 5).

---

## 2. 1. Kişi'nin sağladıkları — Etkinlik, Mekan, Salon, Koltuk

Ortak kurallara uygundur: fiyat `BigDecimal`, tarih/saat tek bir `LocalDateTime`,
her model nesnesinin `UUID` ile oluşturulmuş `String` id'si var, listeler dışarıya
değiştirilemez `List` kopyası olarak verilir, model sınıfları `Serializable`'dır.
Eleman eklemek/çıkarmak için ilgili metod kullanılır (`addSalon`, `addArtist`, `add`...).

```java
package model;

public abstract class Etkinlik implements Serializable {
    // Alt sınıflar: Konser, Tiyatro, StandUp, Festival
    // Kurucu ör.: new Konser(String ad, LocalDateTime tarih, Salon salon, String aciklama, Sanatci s, int yasSiniri)
    public String getId();
    public String getName();
    public String getDescrip();
    public LocalDateTime getDate();           // tarih ve saat
    public Salon getPlace();
    public BigDecimal getPrice();             // temel bilet fiyatı (₺)
    public int getAge_limit();                // 0 = genel izleyici
    public String getPoster();                // afiş görselinin adresi (file:/... URI), yoksa null
    public abstract String getTur();          // "Konser", "Tiyatro", "StandUp", "Festival"

    // Koltuk doluluğu etkinliğe aittir: aynı salondaki iki etkinlik birbirini etkilemez.
    public boolean isDolu(Koltuk k);
    public int getDoluKoltukSayisi();
    public Set<String> getDoluKoltuklar();    // değiştirilemez kopya, koltuk kodları
    public void doldur(String koltukKodu);    // yalnızca SatisYoneticisi çağırır (bkz. Bölüm 5)
    public void bosalt(String koltukKodu);    // yalnızca SatisYoneticisi çağırır (bkz. Bölüm 5)

    // Düzenlemede yeni nesne oluşturulursa eski etkinliğin id'sini ve doluluğunu devralır
    public void eskisindenDevral(Etkinlik eski);
}

public interface Sanatci_Icerir {             // Konser, Tiyatro, StandUp
    Sanatci getArtist();                      // Tiyatro'da başrol (ilk oyuncu)
}
// Tiyatro ve Festival ayrıca: public List<Sanatci> getArtists();
// Festival ayrıca: getDuration() (gün), getSponsors()

public class Salon implements Serializable {
    public String getId();
    public String getName();
    public SalonDuzeni getDuzen();            // KLASIK, ORTA_KORIDORLU, AMFI, ARENA
    public int getLine_number();              // sıra sayısı (A, B, C...; en fazla 26)
    public int getSeats_per_line();
    public int getVipline_number();           // öndeki kaç sıra VIP
    public int getStanding_capacity();
    public List<Koltuk> getKoltuks();
    public Koltuk getKoltuk(String kod);      // "C12" → koltuk, yoksa null
}

public class Mekan implements Serializable {
    public String getId();
    public String getName();
    public String getAddress();
    public Ilce getDistrict();
    public Sehir getCity();
    public List<Salon> getSalons();
}

public class Koltuk implements Serializable { // yalnızca yerleşim bilgisi; doluluk Etkinlik'te
    public String getId();
    public char getLine();                    // 'A', 'B'...
    public int getNumber();
    public boolean isVip();
    public String getKod();                   // "C12": koltuğun etkinlik içindeki kimliği
}

public class EtkinlikKatalogu {               // Singleton
    public static EtkinlikKatalogu getInstance();
    public List<Etkinlik> getEvents();
    public Optional<Etkinlik> bul(String id);
    public void add(Etkinlik e);
    public void remove(Etkinlik e);
    public void degistir(Etkinlik eski, Etkinlik yeni);   // düzenlenen etkinliği aynı sırada değiştirir
}
```

```java
package com.biletix.biletix;

public final class VeriDeposu {               // mekan ve sanatçı listeleri (bellekte)
    public static ObservableList<Mekan> getMekanlar();
    public static ObservableList<Sanatci> getSanatcilar();
    public static Optional<Mekan> mekanBul(Salon salon);  // Salon → bağlı olduğu Mekan
}

public final class AfisDeposu {
    // Afişi istenen boyuta sığdırarak yükler; afiş yoksa/açılamıyorsa null (yer tutucu gösterin)
    public static Image gorsel(String uri, double genislik, double yukseklik);
}

public final class KoltukPlani {              // yönetici koltuk planı penceresi (yalnızca görüntüleme)
    public static void ac(Window sahip, Etkinlik etkinlik, String mekanAdi);
}
```

> `KoltukPlani` salonu kendi düzenine göre çizer (çizim: `SalonCizimi`); dolu/boş koltuklar
> renkle ayrılır. Koltuk durumunu değiştirmez: Bölüm 5 gereği bu yalnızca `SatisYoneticisi`'nin işidir.
> Müşterinin koltuk seçeceği ekran bu çizimi yeniden kullanabilir.

---

## 3. 2. Kişi'nin sağladıkları — Kullanıcı, Bilet, Sepet

```java
package com.biletapp.model;

public enum Rol { MUSTERI, ORGANIZATOR, ADMIN }

public enum RezervasyonDurumu { AKTIF, IADE_EDILDI }

public enum BiletKategorisi { STANDART, VIP, OGRENCI }

public abstract class Kullanici {
    public String getId();
    public String getKullaniciAdi();
    public abstract Rol getRol();
}

public class Musteri extends Kullanici {
    public List<Bilet> getBiletler();
    public void biletEkle(Bilet b);           // yalnızca SatisYoneticisi çağırır
}

public abstract class Bilet {
    // Alt sınıflar: StandartBilet, VIPBilet, OgrenciBilet
    // Kurucu: new VIPBilet(Etkinlik e, Koltuk k)
    public String getId();
    public Etkinlik getEtkinlik();
    public Koltuk getKoltuk();
    public abstract BigDecimal fiyatHesapla();
    public abstract BiletKategorisi getKategori();
    public RezervasyonDurumu getDurum();
    public void setDurum(RezervasyonDurumu d); // yalnızca SatisYoneticisi çağırır
}

public class Sepet {
    public List<Bilet> getBiletler();
    public void biletEkle(Bilet b);
    public void biletCikar(Bilet b);
    public BigDecimal toplamTutar();          // fiyatHesapla() toplamı, indirimsiz
    public void temizle();
}
```

---

## 4. 3. Kişi'nin sağladıkları — Ödeme, Satış, Rapor, Kayıt, Güvenlik

```java
package odeme;

public interface Odeme extends Serializable {
    void ode(BigDecimal tutar) throws OdemeBasarisizException;
    void iadeEt(BigDecimal tutar);
    String getYontemAdi();                    // "Kredi Kartı", "Havale/EFT", "Davetiye"
    String getMaskeliBilgi();                 // "**** **** **** 4242 (Ad Soyad)"
}
// Uygulamalar: KrediKartiOdeme, HavaleOdeme (DijitalCuzdanOdeme kaldırıldı; yalnızca eski kayıtları açmak için duruyor)
// Kart no / CVV kurucuda doğrulanır (Luhn, SKT), ALAN OLARAK SAKLANMAZ; sadece son 4 hane kalır.
```

```java
package satis;

public final class SatisYoneticisi {          // Singleton — koltuk/bilet durumunu değiştiren TEK sınıf
    public static SatisYoneticisi getInstance();
    public Fatura satinAl(Musteri m, Sepet s, Odeme o) throws BiletSistemiException;
    public Fatura satinAl(Musteri m, Sepet s, Odeme o, String kuponKodu) throws BiletSistemiException;
    //   alt türler: KoltukDoluException, GecersizKuponException, OdemeBasarisizException
    public BigDecimal iadeEt(Musteri m, Bilet b) throws BiletSistemiException;   // iade edilen tutar
    //   IadeReddedildiException: başkasının bileti / zaten iade / etkinliğe < 24 saat
    public List<Fatura> getFaturalar();
    public Optional<Fatura> faturaBul(Bilet b);
}

public final class KuponServisi {             // OGRENCI10 (onaylı öğrenci), GENC10 (18 yaş altı), HOSGELDIN50 (ilk alışveriş), YILBASI25
    public static IndirimKuponu dogrula(String kod, Musteri m) throws GecersizKuponException;
    public static void sil(String kod, Kullanici yapan);   // sadece ADMIN
}
```

```java
package rapor;

public final class RaporServisi {             // yetki: sadece ADMIN (SecurityException)
    public static Ozet ozet(Kullanici isteyen);
    public static List<EtkinlikRaporu> etkinlikRaporlari(Kullanici isteyen);
    public static Map<String, BigDecimal> turBazindaGelir(Kullanici isteyen);
    public static double doluluk(Etkinlik e);  // 0.0 – 1.0
}
```

```java
package kayit;

public final class KayitServisi {             // ~/.biletix/veri.bin (HMAC-SHA256 imzalı)
    public static Sonuc yukle();              // ILK_ACILIS, YUKLENDI, BUTUNLUK_HATASI, OKUNAMADI
    public static void kaydet() throws IOException;
    public static void baslat();              // satış/iade sonrası otomatik kayıt
}
// 1. Kişi'nin com.biletix.biletix.VeriDeposu'su (bellekteki listeler) aynen kalır;
// dosyaya yazma işi KayitServisi'nde (Bölüm 7'deki ad çakışması böyle çözüldü).
```

```java
package guvenlik;

public final class GirisKorumasi {            // 3 hatalı girişte artan süreli geçici kilit (30 sn → 2 dk → 10 dk)
    public static Optional<Duration> kalanKilit(String kullaniciAdi);
    public static Optional<Duration> hataliGiris(String kullaniciAdi);
    public static void basariliGiris(String kullaniciAdi);
}

public final class GuvenlikLogu {             // ~/.biletix/guvenlik.log, SHA-256 hash zinciri
    public static void kaydet(Olay olay, String kim, String detay);
    public static int dogrula();              // -1 sağlam, aksi halde değiştirilen satır no
}
// SifreHasher: 2. Kişi'nin yazdığı sürüm (PBKDF2, 210.000 tekrar) aynen kullanılıyor.
```

Ekranlar (`com.biletix.biletix`): `OdemeEkrani`, `FaturaEkrani`, `RaporEkrani`.
Oturum için ayrı bir `EkranYoneticisi` yazılmadı; 2. Kişi'nin `Oturum` sınıfı kullanılıyor.

### Exception'lar (`exception`)

```java
public class BiletSistemiException   extends Exception        // temel sınıf
public class KoltukDoluException     extends BiletSistemiException
public class GecersizKuponException  extends BiletSistemiException
public class OdemeBasarisizException extends BiletSistemiException
public class IadeReddedildiException extends BiletSistemiException
```

Ekranlarda bu exception'lar yakalanır ve kullanıcıya yalnızca `getMessage()`
gösterilir; stack trace ekrana basılmaz.

---

## 5. Güvenlik kuralları (herkes için)

- **Koltuk ve bilet durumu** (`Etkinlik.doldur/bosalt`, `setDurum`, `biletEkle`) yalnızca
  `SatisYoneticisi` üzerinden değiştirilir. Ekranlar bu metodları doğrudan çağırmaz;
  böylece ödeme yapılmadan koltuk dolu gösterilemez, bilet iki kez iade edilemez.
- **Yetki kontrolü servis katmanında yapılır**, sadece butonu gizlemek yetmez.
  Raporlar ve yönetici paneli yalnızca `ADMIN` içindir. `ORGANIZATOR` (kapı görevlisi) yalnızca
  `kapi.KatilimciServisi` (kişi listesi) ve `kapi.KapiKontrolu` (bilet okutma) kullanabilir.
- **Kart bilgisi** modelde ve dosyada tutulmaz; faturada yalnızca maskeli hali
  (`**** **** **** 1234`) yer alır. Kart numarası arayüzde `char[]` olarak alınır.
- **Şifreler** düz metin saklanmaz; 3. Kişi `com.biletapp.guvenlik.SifreHasher`
  sınıfını sağlar:
  ```java
  public static String hashle(char[] sifre);
  public static boolean dogrula(char[] sifre, String kayitliHash);
  ```
  `Kullanici` sınıfı şifre yerine bu hash'i tutar.

---

## 6. Akış: bir satın alma nasıl işler

```
[2. Kişi] Koltuk seçimi → new VIPBilet(etkinlik, koltuk) → sepet.biletEkle(bilet)
[2. Kişi] "Ödemeye geç" → OdemeEkrani.ac(...)
[3. Kişi] SatisYoneticisi.satinAl(musteri, sepet, odeme, kupon)
             1) Yetki kontrolü
             2) Sepetteki tüm koltuklar boş mu?   → etkinlik.isDolu(koltuk); doluysa KoltukDoluException
             3) Kupon geçerli mi?                   → değilse GecersizKuponException
             4) odeme.ode(tutar)                    → başarısızsa OdemeBasarisizException
             5) etkinlik.doldur(koltuk.getKod()), musteri.biletEkle(bilet)
             6) Fatura oluştur, güvenlik loguna yaz, KayitServisi.kaydet()
[3. Kişi] Fatura ekranı → Raporlar sekmesinde satış görünür
```

---

## 7. Açık konular (grubun kararı gerekiyor)

- ~~**Kaydetme**~~ → çözüldü: dosyaya yazma `kayit.KayitServisi`'nde; `VeriDeposu` adı 1. Kişi'de kaldı.
- ~~**Java sürümü**~~ → çözüldü: herkes JDK 27 kullanır (`pom.xml` ile uyumlu).

## 8. Değişiklik süreci

1. Bu dosyadaki bir imzayı değiştirmek isteyen, önce gruba yazar.
2. Değişiklik PR ile yapılır; diğer iki kişiden en az biri onaylar.
3. İmza değişirse onu kullanan herkes haberdar edilir.

## 9. Onay

- [ ] 1. Kişi onayladı
- [ ] 2. Kişi onayladı
- [ ] 3. Kişi onayladı
