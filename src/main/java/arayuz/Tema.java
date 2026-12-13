package arayuz;

import javafx.scene.paint.Color;

/**
 * Biletix renk paleti: siyah, lacivert, kırmızı, beyaz.
 * Formların görünümü src/main/resources/tema.css dosyasından gelir; bu sınıf aynı
 * renkleri Java kodunda (ör. Color gerektiren yerlerde) kullanmak içindir.
 * Bir rengi değiştirirseniz tema.css içindeki .root değerini de güncelleyin.
 */
public final class Tema {

    // HEX değerleri (CSS / setStyle için)
    public static final String SIYAH_HEX     = "#0D0D0D";  // üst başlık, başlık yazıları
    public static final String LACIVERT_HEX  = "#1B2A5E";  // ana renk: seçili düğmeler, başarı mesajları
    public static final String KIRMIZI_HEX   = "#E11D2E";  // vurgu: şerit, Kaydet düğmesi, hata mesajları
    public static final String BEYAZ_HEX     = "#FFFFFF";  // kartlar
    public static final String ARKA_PLAN_HEX = "#F4F6FA";  // sayfa arka planı, giriş alanları
    public static final String GRI_HEX       = "#5A6478";  // etiketler, bilgi mesajları

    // Color nesneleri
    public static final Color SIYAH     = Color.web(SIYAH_HEX);
    public static final Color LACIVERT  = Color.web(LACIVERT_HEX);
    public static final Color VURGU     = Color.web(KIRMIZI_HEX);
    public static final Color KUTU      = Color.web(BEYAZ_HEX);
    public static final Color ARKA_PLAN = Color.web(ARKA_PLAN_HEX);
    public static final Color GRI       = Color.web(GRI_HEX);

    private Tema() {}
}
