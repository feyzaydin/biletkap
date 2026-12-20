package kapi;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.EncodeHintType;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.util.Map;

/** QR kod üretme ve okuma (ZXing kütüphanesi). Görüntü işlemesi JavaFX'ten bağımsız: piksel dizisi alır/verir. */
public final class QrKod {
    private QrKod() {}

    /** Metni QR matrisine çevirir; true = siyah kare. */
    public static boolean[][] uret(String metin, int boyut) {
        try {
            BitMatrix m = new QRCodeWriter().encode(metin, BarcodeFormat.QR_CODE, boyut, boyut,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 2));
            boolean[][] sonuc = new boolean[m.getHeight()][m.getWidth()];
            for (int y = 0; y < m.getHeight(); y++)
                for (int x = 0; x < m.getWidth(); x++) sonuc[y][x] = m.get(x, y);
            return sonuc;
        } catch (Exception e) {
            throw new IllegalStateException("QR üretilemedi", e);
        }
    }

    /** QR + altında kısa kod yazılı PNG (Telegram'a göndermek / dosyaya kaydetmek için). */
    public static byte[] png(String metin, String altYazi) {
        boolean[][] m = uret(metin, 360);
        int w = m[0].length, h = m.length, ek = 50;
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h + ek, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, w, h + ek);
        g.setColor(java.awt.Color.BLACK);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (m[y][x]) g.fillRect(x, y, 1, 1);
        g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.BOLD, 22));
        int tw = g.getFontMetrics().stringWidth(altYazi);
        g.drawString(altYazi, (w - tw) / 2, h + 32);
        g.dispose();
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(img, "png", out);
            return out.toByteArray();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** ARGB piksel dizisinden QR okur; okunamazsa null. */
    public static String oku(int[] argb, int genislik, int yukseklik) {
        try {
            BinaryBitmap bmp = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(genislik, yukseklik, argb)));
            return new QRCodeReader().decode(bmp, Map.of(DecodeHintType.TRY_HARDER, Boolean.TRUE)).getText();
        } catch (Exception e) {
            return null;
        }
    }
}
