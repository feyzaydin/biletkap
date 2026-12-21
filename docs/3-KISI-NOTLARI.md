# 3. Kişi — Ödeme, Raporlar, Entegrasyon ve Güvenlik

## Ne yapıldı

| Paket | Sınıflar | Görev |
|---|---|---|
| `exception` | `BiletSistemiException` + 4 alt sınıf | Kullanıcıya gösterilecek iş kuralı hataları (kalıtım) |
| `odeme` | `Odeme` (interface), `KrediKartiOdeme`, `HavaleOdeme`, `OdemeDogrulayici` | Ödeme yöntemleri (polimorfizm), Luhn ve IBAN doğrulama |
| `satis` | `SatisYoneticisi`, `Fatura`, `IndirimKuponu`, `KuponServisi` | Satın alma, iade, kupon, fatura |
| `rapor` | `RaporServisi` | Gelir, satılan bilet, doluluk (sadece yöneticiler) |
| `kayit` | `KayitServisi`, `VeriPaketi` | Verileri HMAC imzalı dosyaya kaydetme / geri yükleme |
| `guvenlik` | `GirisKorumasi`, `GuvenlikLogu` | 3 hatalı girişte kilit, hash zincirli güvenlik kaydı |
| `guvenlik` (ek) | `SifrePolitikasi` | Kayıtta şifre gücü kuralı |
| `satis` (ek) | `SepetDeposu` | Sepet çıkış yapınca / uygulama kapanınca kaybolmaz |
| `rapor` (ek) | `CsvYazici` | CSV dışa aktarma (CSV injection korumalı) |
| `odeme` (ek) | `BankaDogrulamasi` | 3D Secure simülasyonu: 6 haneli kod, 3 dk, 3 deneme, tutara bağlı |
| `kapi` | `BiletImzasi`, `KapiKontrolu`, `KatilimciServisi`, `QrKod` | Ed25519 imzalı QR bilet, kısa kod, kapı kontrolü (sahte / kullanılmış / iade / başka etkinlik), etkinlik kişi listesi |
| `satis` (ek) | `YasKontrolu` | Doğum tarihi ve etkinlik yaş sınırı |
| `satis` (ek) | `SatisYoneticisi.yoneticiIadesi`, `davetiyeOlustur`; `odeme.DavetiyeOdeme` | Gerekçeli yönetici iadesi, 0 TL davetiye (raporda ayrı) |
| `model` (ek) | `KullaniciDeposu.organizatorOlustur` | ADMIN'in açtığı görevli (organizatör) hesabı |
| `bildirim` | `BildirimServisi`, `TelegramIstemcisi` | Doğrulama kodu, satın alma, iade, iptal bildirimleri (Telegram ya da ekranda simüle) |
| `com.biletix.biletix` | `OdemeEkrani`, `FaturaEkrani`, `RaporEkrani` | Ekranlar; "Raporlar & Yönetim" penceresinde Genel Bakış, Etkinlikler, Satışlar, Kullanıcılar, Güvenlik sekmeleri |

Arkadaşların dosyalarındaki küçük bağlantılar (hepsinde "3. Kişi" yorumu var):
- `MusteriEkrani`: "Ödemeye Geç" artık ödeme ekranını açıyor; Biletlerim'e iade düğmesi eklendi.
- `GirisEkrani`: giriş kilidi; yönetici panelinin başlığına "Raporlar" düğmesi.
- `HelloApplication`: açılışta kayıt yükleme + bütünlük uyarısı, kapanışta kaydetme.
- `KullaniciDeposu`: `geriYukle(...)` metodu (kayıttan kullanıcıları yüklemek için).
- `GirisEkrani`: kayıt formuna doğum tarihi.
- `Oturum`: müşteri girişinde kayıtlı sepeti yükler.
- `MusteriEkrani` (Etkinlikler): tablo yerine afişli kart galerisi; örnek etkinliklerin afişleri `src/main/resources/afisler` (özgün çizimler, `OrnekAfisler`).
- `KullaniciDeposu`: kayıtta şifre politikası kontrolü.
- `AdminPaneliController`: tabloya afiş sütunu; etkinlik silinirse (iptal) satılmış biletler otomatik iade edilir; silme onayında uyarı.

## Demo için bilgiler

- **Kartlar:** `4242 4242 4242 4242` → onaylanır · `4000 0000 0000 0002` → banka reddeder (CVV: herhangi 3 hane, SKT: ileri bir tarih)
- **IBAN:** `TR33 0006 1005 1978 6457 8413 26`
- **Kuponlar:** `OGRENCI10` (%10, onaylı öğrenci) · `GENC10` (%10, 18 yaş altı; kapıda kimlik sorulur) · `YILBASI25` (%25) ·
  `HOSGELDIN50` (%50, yalnızca ilk alışveriş) — her müşteri bir kuponu bir kez kullanır; öğrenci biletiyle birleşmez
- **Öğrenci onayı:** Profilim → "Öğrenciyim": `.edu.tr` adresine kod, 1 yıl geçerli, bir adres tek hesapta;
  etkinlik başına 1 öğrenci bileti, kapıda öğrenci belgesi sorulur
- **Örnek müşteriler:** `ornek_0` … `ornek_79`; doluluk ve kişi listesi için üretilir, bu hesaplara giriş yapılamaz
- **Yönetici ve görevli şifresi:** ilk açılışta ekranda belirlenir (kullanıcı adları `admin` ve `gorevli`). Terminale ya da
  koda yazılmaz. Sonradan Raporlar & Yönetim → Kullanıcılar → "Yönetici / Görevli Şifresi…" ile değiştirilir.
- **Verileri sıfırlamak:** uygulama kapalıyken `~/.biletix` klasörünü silin (şifreler yeniden belirlenir).
- Uygulamayı pencereyi kapatarak kapatın; IntelliJ'nin kırmızı "Stop" düğmesi kapanışta kaydetmeyi atlar
  (satış ve iadeler zaten anında kaydedilir, yönetici paneli değişiklikleri kapanışta kaydedilir).

## Telegram kurulumu (isteğe bağlı)

1. Telegram'da @BotFather'a `/newbot` yazıp bot oluşturun, verdiği token'ı not alın (kimseyle paylaşmayın, repoya yazmayın).
2. Oluşan bota kendi telefonunuzdan `/start` yazın.
3. Uygulamayı en az bir kez çalıştırdıktan sonra terminalde `nano ~/.biletix/telegram.properties` açıp tek satır yazın:
   `token=BURAYA_TOKEN` → Ctrl+O, Enter, Ctrl+X.
4. Uygulamayı yeniden başlatın. İlk bildirimde uygulama sohbeti kendisi bulur ve kaydeder.
Telegram ayarlı değilse ya da internet yoksa bildirimler ekranın sağ üstünde "telefon bildirimi" olarak görünür.

## Sunum: canlı güvenlik gösterileri

1. **Kaba kuvvet:** 3 kez yanlış şifre → "giriş 30 saniye kilitlendi". Raporlar → Güvenlik sekmesinde kayıtlar görünür.
2. **3D Secure:** kartla ödemede banka penceresi açılır; kod telefona (Telegram) gelir. Yanlış kod → kalan hak; 3 yanlışta ödeme iptal.
3. **Ödeme reddi:** `4000…0002` kartıyla öde → hata; koltuk dolmadı, bilet eklenmedi ("önce kontrol, sonra para, en son değişiklik").
4. **Kayıt dosyası kurcalama:** uygulamayı kapat, terminalde
   `printf 'X' | dd of=~/.biletix/veri.bin bs=1 seek=500 conv=notrunc` → uygulamayı aç →
   "Kayıt dosyası değiştirilmiş, yüklenmedi" uyarısı (HMAC).
5. **Güvenlik kaydı kurcalama:** `~/.biletix/guvenlik.log` dosyasında bir satırdaki kullanıcı adını değiştir →
   Raporlar → Güvenlik: "X. satırda değiştirilmiş" (hash zinciri).

## Tehdit modeli (STRIDE)

| Tehdit | Örnek | Önlem |
|---|---|---|
| Spoofing (ödeme) | Çalıntı kart bilgisiyle ödeme | 3D Secure: telefona gelen tek kullanımlık kod, tutara bağlı, 3 deneme, 3 dk |
| Spoofing | Başkasının hesabıyla giriş | PBKDF2 (2. Kişi) + şifre politikası + 3 hatada artan süreli kilit (admin elle açabilir) |
| Tampering | Kayıt dosyasında rolü ADMIN yapmak | HMAC-SHA256 imzası; imza tutmazsa dosya hiç okunmaz |
| Repudiation | "O iadeyi ben yapmadım" | SHA-256 hash zincirli güvenlik kaydı |
| Information disclosure | Kart numarasının sızması | Kart no / CVV saklanmaz; faturada son 4 hane; logda kişisel veri yok |
| Denial of service | Hesabı kalıcı kilitletmek | Kalıcı değil, geçici ve artan kilit |
| Elevation of privilege | Müşterinin rapor görmesi, başkasının biletini iade etmesi | Yetki kontrolü servis katmanında (RaporServisi, iadeEt) |
| Deserialization | Kötü niyetli kayıt dosyasıyla kod çalıştırma | Önce HMAC, sonra `ObjectInputFilter` izin listesi |
| İş mantığı istismarı | Kuponu iki kez kullanmak, çift iade, kupon tahmin etmek | Tek kullanımlık kupon, durum kontrolü, 10 dakikada 5 deneme sınırı |
| Race condition | Aynı koltuğun iki kişiye satılması | `synchronized` satış; koltuk ödeme anında yeniden kontrol edilir |
| CSV injection | Etkinlik adına `=HYPERLINK(...)` yazıp yöneticinin Excel'inde çalıştırmak | `=`,`+`,`-`,`@` ile başlayan hücrelere `'` eklenir |
| Aşırı veri görme | Yöneticinin müşterilerin TC/telefonunu görmesi | Yönetici ekranında da maskeli (veri minimizasyonu) |
| Bilet sahteciliği / kopyalama | Sahte QR üretmek, aynı QR'ı iki kişiyle kullanmak | Ed25519 imza; kapıda ilk okutma geçerli, tekrarı reddedilir + alarm |
| İçeriden tehdit | Yöneticinin bedava bilet basması ya da kural dışı iade yapması | Davetiye ve yönetici iadesi sadece ADMIN, gerekçe zorunlu, raporda ayrı, log + alarm |
| Aşırı yetki | Kapı görevlisinin müşteri verilerini görmesi | Rol tabanlı erişim: ORGANIZATOR sadece etkinlik kişi listesini görür ve bilet okutur |
| Log injection | Kullanıcı adına satır sonu koyup sahte kayıt üretmek | Satır sonu ve ayraç karakterleri temizlenir |

## Sorulabilecek sorular

- **Neden JSON değil de Java serialization?** `Bilet` koltuğun salona ait olduğunu `==` ile kontrol ediyor; tek nesne
  grafiği olarak kaydedince bu bağlar korunuyor. Serialization'ın riskini HMAC + filtre ile kapattık.
- **Neden 3 hatada kalıcı ban ya da şifre sıfırlama değil?** Kalıcı ban saldırganın elinde silaha dönüşür; sıfırlama için
  ikinci kanal (e-posta/SMS) gerekir, doğrulamasız sıfırlama hesabı ele geçirtir.
- **HMAC anahtarı aynı bilgisayarda, bu güvenli mi?** Tam değil: bilgisayara tam erişimi olan anahtarı da okuyabilir.
  HMAC dosyanın tek başına değiştirilmesine ve dışarıdan getirilen sahte dosyaya karşı korur. Gerçek sistemde anahtar
  bir sunucuda / donanım modülünde tutulurdu.
- **Ödeme yarıda kalırsa?** Ödeme alındıktan sonra bir hata olursa doldurulan koltuklar geri boşaltılır ve para iade
  edilir (telafi işlemi / compensating transaction).

## Testler

Çalıştırma: `./mvnw test`. `src/test/java/satis/UcuncuKisiTest.java` — 44 test: Luhn, IBAN, süresi geçmiş kart, kart numarasının saklanmaması, 3D Secure (doğrulamasız ödeme, 3 yanlış kod, tutar değişimi, tek kullanımlık onay),
kart sahibi adında rakam olmaması, başarılı satış, reddedilen ödemede hiçbir şeyin değişmemesi, aynı koltuğun iki kez satılamaması, kupon indirimi,
kuponun ikinci kez kullanılamaması, kupon deneme sınırı, iade, başkasının biletinin iade edilememesi, etkinlik iptalinde otomatik iade, şifre politikası, CSV injection, kalıcı sepet, yaş sınırı, kupon oluşturma, QR üretme/okuma, kapı kontrolü (geçerli/kullanılmış/sahte/iade), görevli hesabı ve rol ayrımı, yönetici iadesi, davetiye, giriş kilidi.
