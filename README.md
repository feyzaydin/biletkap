# Biletix – Proje Dokümantasyonu

Sürüm 2 · 21 Aralık 2026 · Selenay, Eyyup, Feyza · [github.com/feyzaydin/etkinlik-konser-organizasyonu](https://github.com/feyzaydin/etkinlik-konser-organizasyonu)

## İçindekiler

- [1. Projenin tanımı ve amacı](#b1)
  - [1.1 Bu sürümde neler değişti?](#b11)
- [2. Kullanılan teknolojiler](#b2)
- [3. Mimari ve paket yapısı](#b3)
- [4. Nesne yönelimli tasarım ve kalıtım](#b4)
  - [4.1 Kullanıcılar](#b41)
  - [4.2 Etkinlikler](#b42)
  - [4.3 Biletler](#b43)
  - [4.4 Ödeme yöntemleri](#b44)
  - [4.5 Hata türleri](#b45)
- [5. Veri saklama: ortak veritabanı](#b5)
- [6. Arayüz ve yetkiler](#b6)
- [7. İş akışları](#b7)
  - [7.1 Bilet satın alma ve iade](#b71)
  - [7.2 Kapıda bilet kontrolü](#b72)
  - [7.3 Mail koduyla onay](#b73)
- [8. Siber güvenlik](#b8)
  - [8.1 Tehdit modeli (STRIDE)](#b81)
  - [8.2 Kullanılan kriptografi](#b82)
  - [8.3 Veritabanı ve kod güvenliği](#b83)
  - [8.4 Güvenlik doğrulaması: denenen saldırılar](#b84)
  - [8.5 Veritabanında ne görünüyor?](#b85)
  - [8.6 İncelemede bulunan ve düzeltilen sorunlar](#b86)
  - [8.7 Bilinen sınırlar](#b87)
- [9. Canlıya alma](#b9)
- [10. Test, çıktılar ve değerlendirme](#b10)
  - [10.1 Otomatik testler](#b101)
  - [10.2 Ekran çıktıları](#b102)
  - [10.3 Değerlendirme](#b103)
- [11. Kaynakça](#b11k)
- [12. Yapay zekâ kullanım beyanı](#b12)

<a id="b1"></a>

## 1. Projenin tanımı ve amacı

Biletix; konser, tiyatro, stand-up ve festival biletlerinin satıldığı, Java ile yazılmış bir masaüstü uygulamasıdır. Etkinliğin yayınlanmasından koltuk seçimine, ödemeye ve etkinlik günü kapıda bilet kontrolüne kadar bütün süreci tek programda toplar. Bu sürümde farklı bilgisayarlardaki uygulamalar aynı veritabanını kullanır: birinde satılan koltuk diğerinde de dolu görünür.

Proje üç kişilik bir ekip tarafından geliştirildi:

- **Selenay:** Giriş ve kayıt ekranları; kimlik, telefon ve e-posta doğrulama; etkinlik, mekan, salon ve sanatçı modeli; salon planı; yönetici paneli. Bu sürümde: hata düzeltmeleri, indirim kuralları, ortak veritabanı, mail onayı ve hesap işlemleri.
- **Eyyup:** Kullanıcı rolleri ve sınıf hiyerarşisi; bilet türleri ve katsayıyla fiyat hesaplama; bilet durumları; sepet ve sepet sınırı.
- **Feyza:** Ödeme sistemi ve 3D Secure; satış, fatura, iade ve kupon yönetimi; raporlar ve CSV; QR bilet ve kapı kontrolü; güvenlik önlemlerinin ilk sürümü; birim testleri ve canlıya alma.

**Kime hizmet ediyor?**

- **Müşteri:** Koltuk seçer, kredi kartı ya da havale ile öder, QR kodlu biletini ve faturasını alır, gerekirse iade eder, hesabını yönetir.
- **Görevli:** Yalnızca etkinliklerin kişi listesini görür ve kapıda bilet kontrol eder.
- **Yönetici (admin):** Etkinlikleri, kuponları, iadeleri, raporları ve güvenlik kayıtlarını yönetir.

Amaç, nesne yönelimli programlamanın temel kavramlarını gerçek bir iş problemine uygulamak ve sonucu güvenli bir ürüne dönüştürmektir.

<a id="b11"></a>

### 1.1 Bu sürümde neler değişti?

| Konu | Önceki sürüm | Bu sürüm |
|---|---|---|
| Veri | Her bilgisayarda ayrı dosya | Bütün bilgisayarlarda ortak PostgreSQL veritabanı |
| Kişisel veriler | Dosyada imzalı, şifresiz | Veritabanında AES-256-GCM ile şifreli |
| Üyelik | Herhangi bir e-posta yazılabiliyordu | Maile gelen kod girilmeden hesap açılmaz |
| Hesap işlemleri | Yoktu | Şifremi unuttum, telefon ve e-posta değiştirme, hesap silme |
| Öğrenci indirimi | Herkes seçebiliyordu | Okul e-postası onayı ve etkinlik başına 1 bilet sınırı |
| Yönetici şifresi | Rastgele üretilip terminale yazılıyordu | İlk kurulumda ekranda belirlenir, yalnızca özeti saklanır |
| Görevli yetkisi | Satış ve raporları görebiliyordu | Yalnızca kişi listesi ve bilet kontrolü |
| Bildirim | Telegram | Mail; bilet QR’ı da mailde |
| Güvenlik kaydı | Her bilgisayarda ayrı | Ortak, silinemez, bilgisayar adıyla |
| Ödeme | Dijital cüzdan da vardı | Kredi kartı ve havale; dijital cüzdan kaldırıldı |
| Test | 62 otomatik test | 109 otomatik test |

<a id="b2"></a>

## 2. Kullanılan teknolojiler

| Alan | Teknoloji | Sürüm | Ne için kullanıldı |
|---|---|---|---|
| Programlama dili | Java (OpenJDK) | 27 | Bütün uygulama mantığı |
| Arayüz | JavaFX, FXML, CSS | 21.0.6 | Pencereler, tablolar, grafikler, salon planı |
| Veritabanı | PostgreSQL (Neon, Frankfurt) | bulut | Ortak veri saklama |
| Veritabanı sürücüsü | PostgreSQL JDBC | 42.7.15 | Java’dan veritabanına bağlanma |
| Mail | Jakarta Mail (Eclipse Angus) | 2.0.5 | Doğrulama kodu ve bilet maili (Gmail SMTP) |
| QR kod | ZXing core | 3.5.3 | QR kodun üretilmesi ve okunması |
| Kriptografi | Java Security API | JDK ile gelir | AES-256-GCM, PBKDF2, HMAC-SHA256, Ed25519, SHA-256, SecureRandom |
| Test | JUnit 5 | – | Birim ve canlı veritabanı testleri |
| Derleme | Apache Maven (Wrapper) | – | Derleme, kütüphane indirme, test |
| Paketleme | jpackage | JDK ile gelir | Linux kurulum paketi (.deb) |
| Sürüm kontrolü | Git + GitHub | – | Dallar, pull request, Release |

Şifreleme için ek kütüphane kullanılmadı ve kendi algoritmamızı yazmadık; bütün kriptografi JDK’nın hazır gerçeklemeleriyle yapıldı.

<a id="b3"></a>

## 3. Mimari ve paket yapısı

Kod dört katmana ayrıldı. Böylece örneğin ödeme kuralları değiştiğinde ekran kodu değişmez.

<p align="center"><img src="docs/rapor/diyagram-01-mimari.svg" alt="Diyagram 1 · Katmanlı mimari" width="880"><br><sub>Diyagram 1 · Katmanlı mimari</sub></p>

Ekranlar `com.biletix.biletix`; iş kuralları `satis`, `odeme`, `rapor`, `kapi`, `hesap` ve `bildirim`; sınıflar `model` ve `exception`; altyapı `kayit` ve `guvenlik` paketlerindedir. Projede 105 ana ve 10 test dosyası olmak üzere 115 Java dosyası vardır.

<a id="b4"></a>

## 4. Nesne yönelimli tasarım ve kalıtım

Ortak özellikler bir üst sınıfta bir kez yazıldı; alt sınıflar yalnızca kendilerini farklı kılan kısmı ekledi. Diyagramlarda içi boş üçgen uçlu ok “bundan türer”, kesikli çizgi “bu arayüzü uygular” demektir.

| OOP kavramı | Projede nerede |
|---|---|
| Kalıtım | `Admin`, `Organizator`, `Musteri` → `Kullanici`; dört etkinlik türü → `Etkinlik`; üç bilet türü → `Bilet`; özel hatalar → `BiletSistemiException` |
| Soyut sınıf ve metot | `Kullanici.getRol()`, `Etkinlik.getTur()`, `Bilet.katsayi()` |
| Arayüz | `Odeme`, `Sanatci_Icerir`, `OrtakKayit` (satış servisi veritabanını yalnızca bu arayüzle tanır) |
| Çok biçimlilik | Satış servisi ödemenin türünü bilmeden `ode()` çağırır; fiyat her bilet türünün kendi katsayısıyla hesaplanır |
| Kapsülleme | Alanlar `private`; listeler dışarıya değiştirilemez kopya olarak verilir |

<a id="b41"></a>

### 4.1 Kullanıcılar

<p align="center"><img src="docs/rapor/diyagram-02-kullanici.svg" alt="Diyagram 2 · Kullanıcı kalıtımı" width="880"><br><sub>Diyagram 2 · Kullanıcı kalıtımı</sub></p>

Program hangi ekranların açılacağına `getRol()` sonucuna göre karar verir.

<a id="b42"></a>

### 4.2 Etkinlikler

<p align="center"><img src="docs/rapor/diyagram-03-etkinlik.svg" alt="Diyagram 3 · Etkinlik kalıtımı ve Sanatci_Icerir arayüzü" width="880"><br><sub>Diyagram 3 · Etkinlik kalıtımı ve Sanatci_Icerir arayüzü</sub></p>

Koltuk seçimi, satış ve raporlar etkinliğin türüne bakmadan çalışır. Festival birden çok sanatçı içerdiği için arayüzü uygulamaz.

<a id="b43"></a>

### 4.3 Biletler

<p align="center"><img src="docs/rapor/diyagram-04-bilet.svg" alt="Diyagram 4 · Bilet kalıtımı" width="880"><br><sub>Diyagram 4 · Bilet kalıtımı</sub></p>

Bu yapı “Template Method” kalıbının örneğidir: hesaplama üst sınıfta sabittir, değişen parça (katsayı) alt sınıftadır.

<a id="b44"></a>

### 4.4 Ödeme yöntemleri

<p align="center"><img src="docs/rapor/diyagram-05-odeme.svg" alt="Diyagram 5 · Ödeme arayüzü ve çok biçimlilik" width="880"><br><sub>Diyagram 5 · Ödeme arayüzü ve çok biçimlilik</sub></p>

Yeni bir ödeme yöntemi eklemek için bu arayüzü uygulayan bir sınıf yazmak yeterlidir. Dijital cüzdan bu sürümde satıştan kaldırıldı; satış servisi bundan etkilenmedi.

<a id="b45"></a>

### 4.5 Hata türleri

<p align="center"><img src="docs/rapor/diyagram-06-hata.svg" alt="Diyagram 6 · Özel istisna hiyerarşisi" width="880"><br><sub>Diyagram 6 · Özel istisna hiyerarşisi</sub></p>

Bu hatalar “kontrol edilen” (checked) türdendir: satış ya da iade yapan her ekran bunları ele almak zorundadır.

<a id="b5"></a>

## 5. Veri saklama: ortak veritabanı

Önceki sürümde her bilgisayarın kendi veri dosyası vardı; iki kişi aynı koltuğu ayrı ayrı satabiliyordu. Bu sürümde asıl kaynak ortak PostgreSQL veritabanıdır.

<p align="center"><img src="docs/rapor/diyagram-07-veri.svg" alt="Diyagram 7 · Aynı koltuk iki bilgisayardan istenirse" width="880"><br><sub>Diyagram 7 · Aynı koltuk iki bilgisayardan istenirse</sub></p>

- **Önce veritabanı, sonra ekran:** Satış, iade ve kapı girişi tek bir veritabanı işlemi (transaction) olarak yazılır. Reddedilirse uygulamada hiçbir şey değişmez.
- **Son söz veritabanında:** Aynı koltuğa ikinci geçerli bilet, aynı kişiye ikinci öğrenci bileti ve aynı TC ile ikinci hesap, veritabanındaki tekillik kurallarıyla da engellenir.
- **Yalnızca değişen yazılır:** İki yönetici farklı alanları değiştirirse birbirlerinin değişikliğini ezmez.
- **Güncellik:** Diğer bilgisayarların değişiklikleri girişte, sekme değiştirirken ve koltuk seçerken alınır.

| Tablo grubu | Tablolar |
|---|---|
| Etkinlik | `mekan`, `salon`, `sanatci`, `etkinlik`, `etkinlik_sanatci`, `etkinlik_sponsor`, `afis` |
| Kişi | `kullanici`, `sepet_bilet` |
| Satış | `fatura`, `bilet`, `kupon`, `kupon_kullanim`, `giris` |
| Güvenlik ve yönetim | `guvenlik_log`, `giris_kilidi`, `ayar`, `surum` |

Bağlantı bilgileri `~/.biletix/veritabani.properties` dosyasındadır; GitHub’a konmaz; teslimde öğretim elemanına parolalı arşiv olarak verilir. Dosya yoksa uygulama yalnızca o bilgisayara ait, HMAC-SHA256 ile imzalı `veri.bin` dosyasıyla çalışır. Yerel kipte yapılanlar ortak veritabanına aktarılmaz.

<a id="b6"></a>

## 6. Arayüz ve yetkiler

Arayüz JavaFX ile yazıldı; renkler ve yazı tipleri tek bir CSS temasından gelir. Hangi ekranın açılacağını kullanıcının rolü belirler. Yetki yalnızca düğme gizlenerek değil, servis katmanında da kontrol edilir.

| Ekran / işlem | Müşteri | Görevli | Admin |
|---|---|---|---|
| Etkinlik galerisi, koltuk seçimi, sepet, ödeme | ✓ |  |  |
| Biletlerim: QR bilet, fatura, iade | ✓ |  |  |
| Kampanyalar | ✓ |  |  |
| Profilim: öğrenci onayı, telefon ve e-posta değiştirme, hesap silme | ✓ |  |  |
| Etkinlik kişi listesi ve QR görüntüleme |  | ✓ |  |
| Kapıda bilet kontrolü |  | ✓ | ✓ |
| Etkinlik, mekan ve sanatçı yönetimi |  |  | ✓ |
| Raporlar, satışlar ve CSV |  |  | ✓ |
| Kullanıcı listesi (TC ve telefon maskeli) |  |  | ✓ |
| Kupon oluşturma ve silme |  |  | ✓ |
| Yönetici iadesi ve davetiye (gerekçe zorunlu) |  |  | ✓ |
| Güvenlik kayıtları |  |  | ✓ |

<a id="b7"></a>

## 7. İş akışları

<a id="b71"></a>

### 7.1 Bilet satın alma ve iade

<p align="center"><img src="docs/rapor/diyagram-08-satis.svg" alt="Diyagram 8 · Bilet satın alma akışı" width="880"><br><sub>Diyagram 8 · Bilet satın alma akışı</sub></p>

Müşteri, etkinliğe 24 saatten fazla varken biletini iade edebilir. Admin gerekçe yazarak süre sınırı olmadan iade yapabilir. Bir etkinlik silinirse bütün biletleri otomatik iade edilir. İade tutarı, kupon indirimi düşülmüş olan gerçekten ödenmiş tutardır.

| İndirim kuralı | Uygulama |
|---|---|
| Öğrenci bileti (%50) | Okul e-postası (.edu.tr) kodla onaylanmalı; onay 1 yıl geçerli; etkinlik başına 1 bilet |
| OGRENCI10 | Yalnızca onaylı öğrenci hesabı |
| GENC10 | Yalnızca 18 yaş altı; kapıda kimlik uyarısı çıkar |
| HOSGELDIN50 | Yalnızca ilk alışveriş |
| Bütün kuponlar | Kişi başı 1 kullanım; öğrenci biletiyle birleşmez |
| Yaş sınırı | Etkinlik günündeki yaşa bakılır |

<a id="b72"></a>

### 7.2 Kapıda bilet kontrolü

<p align="center"><img src="docs/rapor/diyagram-09-kapi.svg" alt="Diyagram 9 · Kapıda QR bilet doğrulama" width="880"><br><sub>Diyagram 9 · Kapıda QR bilet doğrulama</sub></p>

<a id="b73"></a>

### 7.3 Mail koduyla onay

<p align="center"><img src="docs/rapor/diyagram-10-mail.svg" alt="Diyagram 10 · Mail koduyla onaylanan işlemler" width="880"><br><sub>Diyagram 10 · Mail koduyla onaylanan işlemler</sub></p>

Üyelik, şifre yenileme, telefon ve e-posta değiştirme, hesap silme ve öğrenci onayı bu akışı kullanır. E-posta değiştirmek için ayrıca şu anki şifre istenir; böylece açık bırakılmış bir ekrandan hesap ele geçirilemez. Hesap silinince ad, TC, telefon, e-posta ve doğum tarihi silinir; geçmiş satışlar raporlar bozulmasın diye “Silinmiş Müşteri” adıyla kalır.

<a id="b8"></a>

## 8. Siber güvenlik

Bu bölüm üç soruya cevap verir: Neye karşı korunuyoruz? Nasıl korunuyoruz? Korumanın çalıştığını nasıl kontrol ettik?

<a id="b81"></a>

### 8.1 Tehdit modeli (STRIDE)

| Tehdit | Örnek | Uygulamadaki önlem |
|---|---|---|
| Kimlik taklidi <br>(Spoofing) | Şifre tahmini; başkasının e-postasıyla üyelik | PBKDF2 şifre özeti, güçlü şifre kuralı, 3 hatada artan kilit (30 sn, 2 dk, 10 dk), mail koduyla onay |
| Veriyle oynama <br>(Tampering) | Sahte QR üretmek; kayıt dosyasında rolü ADMIN yapmak; şifreli değeri başka satıra taşımak | Ed25519 bilet imzası; HMAC-SHA256 imzalı dosya; AES-GCM bütünlük kontrolü |
| İnkar <br>(Repudiation) | “Bu iadeyi ben yapmadım” | Hash zincirli, değiştirilemeyen ortak güvenlik kaydı; yönetici iadesinde gerekçe zorunlu |
| Bilgi sızıntısı <br>(Information disclosure) | Veritabanının kopyalanması; ekrandan TC okunması | Kişisel alanlar şifreli; ekranda maskeli; kart numarası ve CVV saklanmaz; TLS bağlantı |
| Hizmeti engelleme <br>(Denial of service) | Birinin hesabını kalıcı kilitletmek; mail yağmuru | Kilit geçicidir; kod ve alarm maillerine saatlik sınır; sepet koltuğu ayırmaz |
| Yetki yükseltme <br>(Elevation of privilege) | Görevlinin satışları görmesi; müşterinin başkasının biletini iade etmesi | Rol tabanlı erişim, servis katmanında yetki kontrolü, en az yetki ilkesi |

Bunlara ek olarak iş mantığı istismarı (çift iade, aynı koltuğu iki kez satma, kuponu tekrar kullanma, kupon kodu deneme), CSV formül enjeksiyonu, log enjeksiyonu, SQL enjeksiyonu, mail başlığı enjeksiyonu ve güvensiz seri durumdan çıkarma ele alındı.

<a id="b82"></a>

### 8.2 Kullanılan kriptografi

| Yöntem | Nerede | Neden bu yöntem? |
|---|---|---|
| PBKDF2-HMAC-SHA256 | Şifreler: 210.000 tekrar, kişiye özel 16 bayt tuz | Yavaş ve tuzlu olduğu için ele geçen özetlerden şifre bulmak zorlaşır |
| AES-256-GCM | TC, telefon, e-posta, doğum tarihi, okul adresi, maskeli ödeme bilgisi | Hem gizler hem değişikliği fark eder. Her değer rastgele IV ile şifrelenir ve kendi tablosuna, sütununa, satırına bağlanır |
| HMAC-SHA256 | “Bu TC kayıtlı mı?” kontrolü; yerel dosyanın imzası | Şifreli veri çözülmeden karşılaştırılır. Anahtarsız özet kullanılsaydı 11 haneli TC denenerek bulunabilirdi |
| Ed25519 | QR biletlerin dijital imzası | Açık anahtarla doğrulanır; özel anahtar olmadan geçerli bilet üretilemez |
| SHA-256 zinciri | Güvenlik kaydı | Her satır öncekinin özetini taşır; aradan satır silinirse zincir kopar |
| SecureRandom | Doğrulama ve banka kodları, tuz, IV | Tahmin edilemez rastgelelik |
| TLS | Veritabanı ve mail bağlantısı | Şifreli bağlantı; sunucu sertifikası ve adı doğrulanır (`verify-full`) |

<a id="b83"></a>

### 8.3 Veritabanı ve kod güvenliği

- **SQL enjeksiyonu:** Kullanıcıdan gelen değerler SQL metnine eklenmez, hazırlanmış sorgulara (`PreparedStatement`) parametre olarak verilir.
- **Yarış durumu:** Yazan işlemler satır kilidiyle sıraya girer; koltuk ve öğrenci bileti ayrıca tekil indekslerle korunur.
- **Silinemez kayıt:** `guvenlik_log` tablosunda UPDATE, DELETE ve TRUNCATE veritabanı tetikleyicisiyle reddedilir.
- **Kod maili:** Mail gönderilemezse kod ekranda gösterilmez; yoksa interneti kesen biri, adrese sahip olmadan kodu öğrenirdi. “Şifremi unuttum” ekranı adresin kayıtlı olup olmadığını söylemez.
- **Gizli bilgiler:** Veritabanı şifresi, şifreleme anahtarı ve mail şifresi kodda yoktur; ayar dosyası `.gitignore` ile engellenir. Ekip üyeleri ve öğretim elemanı dışında kimseyle paylaşılmaz; parolalı arşivle verilir, parola ayrı iletilir.
- **Kod inceleme:** Değişiklikler ayrı dalda yapılır ve pull request ile ana dala alınır.

<a id="b84"></a>

### 8.4 Güvenlik doğrulaması: denenen saldırılar

Aşağıdaki saldırıların her biri otomatik testle denendi. “Canlı” yazanlar gerçek PostgreSQL sunucusunda, geçici bir alanda çalıştırıldı; alan test sonunda silindi.

| Denenen saldırı ya da hata | Beklenen ve görülen sonuç | Test |
|---|---|---|
| Aynı anda dört bağlantıdan aynı koltuğu almak | Yalnızca bir satış kabul edildi | `i_ayniAndaDortBilgisayarTekBilet` (canlı) |
| Aynı bileti iki bilgisayardan iade etmek ya da iki kez okutmak | İkincisi reddedildi | `d_ciftIadeVeCiftGirisEngellenir` (canlı) |
| Kuponu iki bilgisayarda kullanmak | İkinci kullanım reddedildi | `e_kuponIkiBilgisayardaIkiKezKullanilmaz` (canlı) |
| Aynı TC ile ikinci hesap açmak | Reddedildi | `g_ayniTcIkiHesaptaAcilamaz` (canlı) |
| Kişisel verileri veritabanından okumak | Alanlar şifreli bulundu | `b_kisiselVerilerSifreli` (canlı) |
| Yanlış anahtarla açmak | Veri okunamadı | `j_yanlisAnahtarAcikcaReddedilir` (canlı) |
| Şifreli değeri başka satıra taşımak | Çözülmedi | `sifreliDegerBaskaSatiraTasinamaz` |
| Güvenlik kaydını silmek ya da değiştirmek | Veritabanı reddetti | `k_guvenlikKaydiOrtakVeDegistirilemez` (canlı) |
| Şifreyi farklı bilgisayarlardan denemek | Toplam 3 hatada hesap her yerde kilitlendi | `l_girisKilidiButunBilgisayarlardaGecerli` (canlı) |
| Silinen hesapla bilet almak | Reddedildi | `n_hesapSilinirSatisKalir` (canlı) |
| Şifre yenileme kodunu başka işlemde kullanmak | Reddedildi; kod bir kez kullanılabildi | `sifreMailKoduylaYenilenir` |
| Kayıtlı olmayan adresle kimin üye olduğunu öğrenmek | Ekran aynı davrandı, mail gitmedi | `kayitsizAdresBelliOlmazVeKodGitmez` |
| Mail kutusunu kod yağmuruna tutmak | Saatte 5 koddan sonrası reddedildi | `saatteEnFazlaBesKod` |
| Mail konusuna satır sonu koyup gizli alıcı eklemek | Tek alıcıya gitti | `mailDogruAliciyaTurkceVeQrIleGider` |
| Sahte QR okutmak | “Sahte bilet” | `sahteQrReddedilir` |
| Başka etkinliğin biletiyle girmek | Reddedildi, bilet kullanılmış sayılmadı | `baskaEtkinliginBiletiKapidanGecemez…` |
| Başkasının biletini iade etmek | Reddedildi | `baskasininBiletiIadeEdilemez` |
| Onaylanandan farklı tutar çekmek | Ödeme reddedildi | `onaylananTutardanFarkliOdemeReddedilir` |
| CSV hücresine formül yazmak | Formül etkisizleştirildi | `csvFormulleriEtkisizlestirilir` |
| Afiş adıyla başka klasöre erişmek (../) | Ad kabul edilmedi | `afisAdiDosyaYoluKacirmaz` |

**Kütüphane kontrolü:** Doğrudan kullanılan kütüphanelerin sürümleri 21 Aralık 2026’da OSV açık veritabanında sorgulandı; bilinen bir güvenlik açığı kaydı çıkmadı. **Gizli bilgi taraması:** Veritabanı ve mail değişiklikleri GitHub’a gönderilmeden önce 51 dosya, gerçek şifre ve anahtarlar için tarandı; hiçbiri bulunmadı.

<a id="b85"></a>

### 8.5 Veritabanında ne görünüyor?

Uydurma bir müşterinin veritabanındaki satırı ve kaydı silme denemesinin gerçek çıktısı:

```text
kullanici_adi = deniz
sifre_hash    = pbkdf2$210000$ypjhcJQmP1j7nXrBP2Fs8g==$z…
tc            = I4C1jkss16NiKk6nM6qKgdOJutviS/xYIqWO5aOlUWIw0O0nz+ks
telefon       = 1EN6tWB/DPNHah7c/Zp+V9DMFtG3bcC7C/9NdFCf99O57kSaaJo=
eposta        = dTAGWK0vXRAbJelci2EiUUh24TL81b6umwBrj6meE+ZOsYJw2cAbrM2S0A==

delete from guvenlik_log  →  ERROR: guvenlik kaydi degistirilemez
update guvenlik_log       →  ERROR: guvenlik kaydi degistirilemez
```

<p align="center"><img src="docs/rapor/y-guvenlik.png" alt="Şekil 1 · Ortak güvenlik kaydı. “deniz” hesabı kapi-2 bilgisayarında 2, kasa-1 bilgisayarında 1 hatalı denemeden sonra kilitlendi" width="700"><br><sub>Şekil 1 · Ortak güvenlik kaydı. “deniz” hesabı kapi-2 bilgisayarında 2, kasa-1 bilgisayarında 1 hatalı denemeden sonra kilitlendi</sub></p>

<p align="center"><img src="docs/rapor/g-sahte.png" alt="Şekil 2 · Uydurma imzalı QR kapıda reddedildi" width="700"><br><sub>Şekil 2 · Uydurma imzalı QR kapıda reddedildi</sub></p>

<p align="center"><img src="docs/rapor/g-kullanilmis.png" alt="Şekil 3 · Aynı bilet ikinci kez okutulunca: “zaten kullanılmış”" width="700"><br><sub>Şekil 3 · Aynı bilet ikinci kez okutulunca: “zaten kullanılmış”</sub></p>

<a id="b86"></a>

### 8.6 İncelemede bulunan ve düzeltilen sorunlar

| Bulunan sorun | Risk | Düzeltme |
|---|---|---|
| Yönetici şifresi terminale yazılıyordu | Terminali gören herkes yönetici olabilirdi | Şifre ekranda belirlenir, yalnızca özeti saklanır |
| Görevli raporları ve satışları görebiliyordu | Gereksiz yetki, müşteri bilgisi sızıntısı | Yetki kişi listesi ve kapı kontrolüne indirildi |
| Öğrenci bileti onaysız alınabiliyordu | Herkes %50 indirim alabilirdi | Okul e-postası onayı ve etkinlik başına 1 bilet |
| Aynı koltuk iki bilgisayarda satılabiliyordu | Çifte satış | Ortak veritabanı ve tekil koltuk kuralı |
| İptal edilen etkinlik kayıt sırasında yeniden satışa açılabiliyordu | Olmayan etkinliğe bilet satışı | Etkinlik kayıttan önce katalogdan çıkarılır; testi yazıldı |
| Güvenlik kaydı ve giriş kilidi bilgisayara özeldi | Saldırgan başka bilgisayardan denemeye devam edebilirdi | İkisi de ortak veritabanına alındı |
| Şifre kuralı yalnızca uzunluk, harf ve rakam istiyordu | Kolay tahmin edilen şifreler | Büyük harf, küçük harf, rakam ve özel karakter zorunlu |

<a id="b87"></a>

### 8.7 Bilinen sınırlar

Hiçbir sistem tamamen güvenli değildir. Bildiğimiz zayıf noktalar şunlardır:

- **Arada sunucu yok:** Uygulama veritabanına doğrudan bağlanır. Ayar dosyasını ele geçiren biri uygulamadaki yetki, kilit ve kod kontrollerini atlayıp veriyi okuyabilir, güvenlik kaydındaki korumayı da kaldırabilir. Bu yüzden dosya yalnızca ekip üyelerine ve öğretim elemanına verilir. Kalıcı çözüm, şifreyi yalnızca kendinde tutan bir ara sunucudur (API).
- **Şifrelenmeyen alanlar:** Ad, soyad ve kullanıcı adı veritabanında açık durur.
- **PBKDF2 tekrar sayısı:** 210.000 kullanıyoruz; OWASP bu yöntem için 600.000 öneriyor. Tekrar sayısı özetle birlikte saklandığı için eski şifreleri bozmadan yükseltilebilir.
- **Kupon:** Hesabını silip yeniden üye olan biri hoş geldin kuponunu tekrar kullanabilir.
- **Kod sınırı:** Mail kodu sayacı bilgisayara özeldir; uygulama yeniden başlatılınca sıfırlanır.
- **Simülasyon:** 3D Secure gerçek bir bankaya bağlı değildir; banka kodu ekranda görünür.
- **Denetim:** Testler proje içinde, yapay zekâ desteğiyle yazıldı; bağımsız bir sızma testi yapılmadı.

<a id="b9"></a>

## 9. Canlıya alma

<p align="center"><img src="docs/rapor/diyagram-11-paket.svg" alt="Diyagram 11 · Canlıya alma adımları" width="880"><br><sub>Diyagram 11 · Canlıya alma adımları</sub></p>

`paketle.sh` betiği uygulamayı kendi Java ortamıyla birlikte bir `.deb` paketine dönüştürür; indiren kişi dosyayı SHA-256 özetiyle doğrulayabilir. GitHub’daki **v1.0.0 paketi önceki sürüme aittir**; ortak veritabanlı sürüm şu an kaynak koddan çalıştırılır:

1. Kodu indirin, JDK 27 kurulu olsun.
2. Ortak veri kullanılacaksa `veritabani.properties` dosyasını `~/.biletix` klasörüne koyun. Bu adım isteğe bağlıdır.
3. `./mvnw javafx:run` komutuyla çalıştırın.

Dosya olmadan uygulama örnek verilerle ve yerel kayıtla açılır, doğrulama kodları ekranda görünür. Ortak veritabanı ayarı teslim klasöründe parolalı arşiv (`ayar.zip`) olarak bulunur, parolası ayrı iletilir; GitHub’da yer almaz.

<a id="b10"></a>

## 10. Test, çıktılar ve değerlendirme

<a id="b101"></a>

### 10.1 Otomatik testler

Toplam 109 testin tamamı geçti: 95’i internet gerektirmeyen testler, 14’ü canlı veritabanı testidir. Canlı testler ayar dosyası verilmeden çalıştırılırsa atlanır. Testler gerçek mail göndermez.

| Test sınıfı | Sayı | Kapsadığı konular |
|---|---|---|
| UcuncuKisiTest | 52 | Kart, IBAN, 3D Secure, satış, iade, kupon, indirim kuralları, şifre kuralı, yaş sınırı, QR, kapı kontrolü |
| IkinciKisiTest | 22 | TC, telefon, e-posta doğrulama; kayıt ve giriş; bilet fiyatı; koltuk ve sepet |
| VeritabaniTest | 14 | Canlı: eş zamanlı satış, şifreleme, ortak kilit ve kayıt, hesap silme, sürüm yükseltme |
| HesapServisiTest | 7 | Şifre yenileme, telefon ve e-posta değiştirme, hesap silme, kod sınırı |
| TablolarTest | 3 | Alan şifreleme, ayar dosyası, afiş adı |
| PersonelSifreTest | 3 | Yönetici ve görevli şifresi |
| DogrulamaKoduTest | 3 | Süre, deneme hakkı, tek kullanım |
| MailIstemcisiTest | 2 | Mail biçimi, başlık ve HTML enjeksiyonu |
| KayitServisiTest | 2 | Yerel dosyayı kaydetme ve yükleme |
| TarihAlaniTest | 1 | Tarih alanı |

Önceki sürümde 53 adımlık elle test listesi de uygulanmıştı. Bu sürümün yeni ekranları ayrıca açılarak denendi ve uygulama ekip üyelerinin bilgisayarlarından ortak veritabanına bağlanarak kullanıldı.

<a id="b102"></a>

### 10.2 Ekran çıktıları

Görüntüler uydurma kişilerle, geçici bir veritabanı alanında alındı.

<p align="center"><img src="docs/rapor/m-galeri.png" alt="Şekil 4 · Müşteri ekranı: etkinlik galerisi" width="700"><br><sub>Şekil 4 · Müşteri ekranı: etkinlik galerisi</sub></p>

<p align="center"><img src="docs/rapor/m-koltuk.png" alt="Şekil 5 · Koltuk seçimi; dolu koltuklar bütün bilgisayarlarda ortaktır" width="700"><br><sub>Şekil 5 · Koltuk seçimi; dolu koltuklar bütün bilgisayarlarda ortaktır</sub></p>

<p align="center"><img src="docs/rapor/m-3d.png" alt="Şekil 6 · 3D Secure (simülasyon): yanlış kod" width="380"><br><sub>Şekil 6 · 3D Secure (simülasyon): yanlış kod</sub></p>

<p align="center"><img src="docs/rapor/m-qr.png" alt="Şekil 7 · İmzalı QR bilet" width="380"><br><sub>Şekil 7 · İmzalı QR bilet</sub></p>

<p align="center"><img src="docs/rapor/m-fatura.png" alt="Şekil 8 · Kuponlu satışın faturası; kart numarası maskeli" width="700"><br><sub>Şekil 8 · Kuponlu satışın faturası; kart numarası maskeli</sub></p>

<p align="center"><img src="docs/rapor/h-profil.png" alt="Şekil 9 · Profilim: maskeli bilgiler, öğrenci onayı ve hesap işlemleri" width="700"><br><sub>Şekil 9 · Profilim: maskeli bilgiler, öğrenci onayı ve hesap işlemleri</sub></p>

<p align="center"><img src="docs/rapor/h-kod.png" alt="Şekil 10 · Mail kodu penceresi" width="380"><br><sub>Şekil 10 · Mail kodu penceresi</sub></p>

<p align="center"><img src="docs/rapor/h-unuttum.png" alt="Şekil 11 · Şifremi unuttum" width="380"><br><sub>Şekil 11 · Şifremi unuttum</sub></p>

<p align="center"><img src="docs/rapor/y-genel.png" alt="Şekil 12 · Yönetici raporları: gelir ve doluluk" width="700"><br><sub>Şekil 12 · Yönetici raporları: gelir ve doluluk</sub></p>

<a id="b103"></a>

### 10.3 Değerlendirme

**Ulaşılanlar:** Etkinlikten kapı kontrolüne kadar bütün süreç, birden fazla bilgisayarda ortak veriyle çalışıyor. Hesaplar mail ile doğrulanıyor, kişisel veriler şifreli saklanıyor ve güvenlik önlemleri otomatik testlerle denetleniyor. Nesne yönelimli tasarım sayesinde yeni ödeme ya da bilet türü tek sınıfla eklenebiliyor.

**Gelecekte yapılabilecekler:** Veritabanı ile uygulama arasına bir sunucu koymak, PBKDF2 tekrar sayısını yükseltmek, gerçek bir ödeme sağlayıcısının test ortamına bağlanmak, yeni sürüm için Windows ve Linux paketleri üretmek, telefonla QR okutan bir kapı uygulaması yazmak.

<a id="b11k"></a>

## 11. Kaynakça

1. Oracle. *Java Platform, Standard Edition Documentation.* docs.oracle.com/en/java/javase
2. OpenJFX. *JavaFX Documentation.* openjfx.io
3. Apache Software Foundation. *Apache Maven.* maven.apache.org
4. PostgreSQL Global Development Group. *PostgreSQL Documentation.* postgresql.org/docs
5. PostgreSQL JDBC Driver. *Documentation.* jdbc.postgresql.org
6. Neon. *Neon Documentation.* neon.com/docs
7. Eclipse Foundation. *Eclipse Angus (Jakarta Mail).* eclipse-ee4j.github.io/angus-mail
8. ZXing Project. *ZXing barcode library.* github.com/zxing/zxing
9. JUnit Team. *JUnit 5 User Guide.* junit.org
10. Krawczyk, H., Bellare, M., Canetti, R. *HMAC: Keyed-Hashing for Message Authentication*, RFC 2104, 1997.
11. Josefsson, S., Liusvaara, I. *Edwards-Curve Digital Signature Algorithm (EdDSA)*, RFC 8032, 2017.
12. Moriarty, K. ve diğerleri. *PKCS #5: Password-Based Cryptography Specification Version 2.1*, RFC 8018, 2017.
13. Dworkin, M. *Recommendation for Block Cipher Modes of Operation: Galois/Counter Mode (GCM) and GMAC*, NIST SP 800-38D, 2007.
14. OWASP Foundation. *Password Storage Cheat Sheet.* cheatsheetseries.owasp.org
15. OWASP Foundation. *Forgot Password Cheat Sheet.* cheatsheetseries.owasp.org
16. OWASP Foundation. *CSV Injection.* owasp.org/www-community/attacks/CSV_Injection
17. OSV. *Open Source Vulnerabilities.* osv.dev
18. Shostack, A. *Threat Modeling: Designing for Security.* Wiley, 2014.
19. Gamma, E., Helm, R., Johnson, R., Vlissides, J. *Design Patterns.* Addison-Wesley, 1994.
20. Proje kaynak kodu: github.com/feyzaydin/etkinlik-konser-organizasyonu

<a id="b12"></a>

## 12. Yapay zekâ kullanım beyanı

Bu projenin 2. sürümünde Anthropic’in yapay zekâ aracı **Claude (Claude Code)** kullanıldı. Başlıca kullanıldığı yerler şunlardır:

| Alan | Yapay zekânın katkısı | Ekibin katkısı |
|---|---|---|
| Ortak veritabanı | Tabloların tasarımı, bağlantı, şifreleme ve eş zamanlı satış kodunun büyük bölümü | İhtiyacın belirlenmesi, ortak veritabanına geçme kararı, Neon hesabının kurulması |
| Mail ve hesap işlemleri | Doğrulama kodu, şifremi unuttum, bilgi değiştirme ve hesap silme kodunun büyük bölümü | Telegram yerine mail kararı, onay gerektiren işlemlerin seçilmesi, mail hesabının kurulması |
| Güvenlik ve testler | Güvenlik önerileri, bu sürümde eklenen testlerin yazılması ve çalıştırılması | Uygulamanın farklı bilgisayarlarda ortak veritabanıyla denenmesi |
| Bu rapor | Metin, diyagramlar ve ekran görüntülerinin hazırlanması | Kapsamın belirlenmesi, görev dağılımı bilgisi |

Yapay zekânın yazdığı kod otomatik testlerle denetlendi ve pull request ile ana dala alındı. Projenin içeriğinden ve teslim edilen son halinden ekip sorumludur.
