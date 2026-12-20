package odeme;

import exception.OdemeBasarisizException;

import java.math.BigDecimal;
import java.time.YearMonth;

/**
 * Kredi kartıyla ödeme (simülasyon — gerçek bankaya bağlanmaz).
 * <p>
 * Güvenlik: kart numarası ve CVV kurucuda doğrulanır ve ALAN OLARAK SAKLANMAZ.
 * Nesnede sadece son 4 hane kalır; nesne dosyaya kaydedilse bile kart bilgisi sızmaz (PCI DSS mantığı).
 * <p>
 * Demo kartları (Luhn'a uygun):
 * 4242 4242 4242 4242 → başarılı,  4000 0000 0000 0002 → banka reddeder.
 */
public class KrediKartiOdeme implements Odeme {
    /** Sabit sürüm numarası: sınıfa metod eklemek eski kayıt dosyalarını bozmasın. */
    private static final long serialVersionUID = 7347294787420991514L;

    private final String kartSahibi;
    private final String sonDortHane;
    /** 3D Secure ile onaylanan tutar. transient: dosyaya kaydedilmez, her ödemede yeniden doğrulanır. */
    private transient BigDecimal onaylananTutar;

    public KrediKartiOdeme(String kartSahibi, String kartNo, int ay, int yil, String cvv)
            throws OdemeBasarisizException {
        String no = OdemeDogrulayici.sadeceRakam(kartNo);
        String sahip = OdemeDogrulayici.isimKontrol(kartSahibi, "Kart sahibinin adı");
        if (!OdemeDogrulayici.luhnGecerli(no))
            throw new OdemeBasarisizException("Kart numarası geçersiz.");
        if (cvv == null || !cvv.matches("\\d{3}"))
            throw new OdemeBasarisizException("CVV 3 haneli olmalıdır.");
        if (yil < 100) yil += 2000;
        if (ay < 1 || ay > 12 || YearMonth.of(yil, ay).isBefore(YearMonth.now()))
            throw new OdemeBasarisizException("Kartın son kullanma tarihi geçmiş ya da hatalı.");
        this.kartSahibi = sahip;
        this.sonDortHane = no.substring(12);
        // kartNo ve cvv burada bırakılır; hiçbir alana atanmaz.
    }

    /** 3D Secure doğrulamasını başlatır: bankadan telefona kod gönderilir. */
    public BankaDogrulamasi dogrulamaBaslat(BigDecimal tutar) throws OdemeBasarisizException {
        if (!OdemeDogrulayici.tutarGecerli(tutar))
            throw new OdemeBasarisizException("Geçersiz ödeme tutarı.");
        onaylananTutar = null;
        return new BankaDogrulamasi(this, tutar);
    }

    /** Sadece BankaDogrulamasi çağırır (kod doğru girildiğinde). */
    void onayla(BigDecimal tutar) { this.onaylananTutar = tutar; }

    @Override
    public void ode(BigDecimal tutar) throws OdemeBasarisizException {
        if (!OdemeDogrulayici.tutarGecerli(tutar))
            throw new OdemeBasarisizException("Geçersiz ödeme tutarı.");
        // 3D Secure: kod doğrulanmadan ya da onaylanan tutardan farklı bir tutarla ödeme yapılamaz.
        if (onaylananTutar == null)
            throw new OdemeBasarisizException("Ödeme banka tarafından doğrulanmadı (3D Secure).");
        if (onaylananTutar.compareTo(tutar) != 0)
            throw new OdemeBasarisizException("Onaylanan tutar ile ödeme tutarı uyuşmuyor. Ödemeyi yeniden başlatın.");
        onaylananTutar = null;   // tek kullanımlık onay: aynı onayla ikinci ödeme yapılamaz
        if (sonDortHane.equals("0002"))   // banka simülasyonu: test kartı reddedilir
            throw new OdemeBasarisizException("Banka ödemeyi onaylamadı. Başka bir kart deneyin.");
    }

    @Override
    public void iadeEt(BigDecimal tutar) {
        // Simülasyon: gerçek sistemde bankaya iade isteği gönderilirdi.
    }

    public String getSonDortHane() { return sonDortHane; }
    @Override public String getYontemAdi() { return "Kredi Kartı"; }
    @Override public String getMaskeliBilgi() { return "**** **** **** " + sonDortHane + " (" + kartSahibi + ")"; }
}
