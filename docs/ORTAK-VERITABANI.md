# Ortak veritabanı

Bütün bilgisayarlar aynı PostgreSQL (Neon) veritabanını kullanır: etkinlikler, hesaplar, satışlar, kapı girişleri,
kuponlar, güvenlik kayıtları ve hatalı giriş kilidi ortaktır.

## Kurulum (her bilgisayarda bir kez)

1. Güncel kodu çekin.
2. `veritabani.properties` dosyasını grup arkadaşınızdan **elden** alın ve ev klasörünüzdeki `.biletix` klasörüne koyun
   (Linux/macOS: `~/.biletix/`, Windows: `C:\Users\<adınız>\.biletix\`).
3. Uygulamayı her zamanki gibi çalıştırın. Terminalde "Ortak veritabanına bağlandı" yazar.

Dosyada veritabanı şifresi, şifreleme anahtarı ve mail hesabının uygulama şifresi vardır: **GitHub'a, mesaja ya da teslim paketine koymayın.**
Dosya yoksa uygulama eskisi gibi yalnızca o bilgisayardaki kayıtlarla açılır.

## Nasıl çalışır?

- `kayit.Veritabani`: bağlantı, yükleme, kaydetme. `kayit.Tablolar`: tablolar ve nesne ↔ satır çevirisi.
- Satış, iade ve kapı girişi önce veritabanına yazılır, kabul edilirse ekrana yansır (`satis.OrtakKayit`). Aynı koltuğa
  ikinci geçerli bileti veritabanı kuralı (`bilet_koltuk`) da reddeder.
- Diğer kayıtlarda yalnızca değişen sütunlar yazılır; yönetici değişiklikleri birkaç saniyede kendiliğinden gider.
- Başkalarının değişiklikleri girişte, sekme değiştirince ve koltuk seçerken alınır (`KayitServisi.tazele`). `true`
  dönerse eski `Etkinlik`/`Musteri` nesnelerini tutmayın, kimlikle yeniden bulun.
- TC, telefon, e-posta ve doğum tarihi AES-256-GCM ile şifrelidir (`kayit.AlanSifreleme`).
- `guvenlik_log` tablosunda satır değiştirme ve silme veritabanı tarafından reddedilir.

Canlı test (geçici bir alan açar, sonunda siler):
`./mvnw test -Dtest=VeritabaniTest -Dbiletix.dbtest=$HOME/.biletix/veritabani.properties`
