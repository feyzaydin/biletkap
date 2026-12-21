package kapi;

import kayit.KayitServisi;
import model.Bilet;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Biletlerin dijital imzası (Ed25519 — asimetrik kriptografi, JDK'nın içinde hazır).
 * <p>
 * Bilet kimliği ÖZEL anahtarla imzalanır; kapıda AÇIK anahtarla doğrulanır. Gerçek sistemde kapıdaki
 * cihazda sadece açık anahtar bulunur: cihaz çalınsa bile kimse sahte bilet üretemez (özel anahtar sunucuda kalır).
 * <p>
 * QR içeriği: {@code BLTX1:<bilet id>:<imza (base64url)>}<br>
 * Kısa kod (QR okunamazsa elle yazmak için): imzanın SHA-256 özetinden türetilir, ör. {@code BX-7K2PQ-9QXMA}.
 * Ed25519 imzası deterministiktir (aynı bilet → hep aynı imza), bu yüzden kısa kod da sabittir.
 */
public final class BiletImzasi {
    static final String ONEK = "BLTX1";
    private static final String KISA_ALFABE = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";   // karışan 0/O, 1/I yok
    private static KeyPair anahtarlar;

    private BiletImzasi() {}

    /** Biletin QR'a yazılacak imzalı içeriği. */
    public static String qrIcerigi(Bilet b) {
        return ONEK + ":" + b.getId() + ":" + Base64.getUrlEncoder().withoutPadding().encodeToString(imzala(b.getId()));
    }

    /** İnsanların okuyup yazabileceği kısa kod: BX-XXXXX-XXXXX (50 bit). */
    public static String kisaKod(Bilet b) {
        return kisaKodImzadan(imzala(b.getId()));
    }

    static String kisaKodImzadan(byte[] imza) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(imza);
            StringBuilder sb = new StringBuilder("BX-");
            for (int i = 0; i < 10; i++) {
                if (i == 5) sb.append('-');
                sb.append(KISA_ALFABE.charAt((h[i] & 0xFF) % KISA_ALFABE.length()));
            }
            return sb.toString();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    static byte[] imzala(String biletId) {
        try {
            Signature s = Signature.getInstance("Ed25519");
            s.initSign(anahtarlar().getPrivate());
            s.update(biletId.getBytes(StandardCharsets.UTF_8));
            return s.sign();
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException("Bilet imzalanamadı", e);
        }
    }

    /** İmza bu bilet kimliğine ait mi? (yalnızca AÇIK anahtar kullanılır) */
    static boolean dogrula(String biletId, byte[] imza) {
        try {
            Signature s = Signature.getInstance("Ed25519");
            s.initVerify(anahtarlar().getPublic());
            s.update(biletId.getBytes(StandardCharsets.UTF_8));
            return s.verify(imza);
        } catch (GeneralSecurityException | IOException | IllegalArgumentException e) {
            return false;
        }
    }

    /** Ortak veritabanı için: anahtar çifti metin olarak (veritabanında şifreli saklanır). */
    public static String anahtarMetni() throws IOException {
        try {
            KeyPair k = anahtarlar();
            return Base64.getEncoder().encodeToString(k.getPrivate().getEncoded()) + ":"
                    + Base64.getEncoder().encodeToString(k.getPublic().getEncoded());
        } catch (GeneralSecurityException e) {
            throw new IOException("Bilet imza anahtarı okunamadı", e);
        }
    }

    /** Bütün bilgisayarlar aynı anahtarı kullanır; yoksa başka bilgisayarda alınan bilet kapıda "sahte" görünürdü. */
    public static synchronized void anahtarYukle(String metin) throws IOException {
        try {
            String[] p = metin.split(":");
            KeyFactory kf = KeyFactory.getInstance("Ed25519");
            anahtarlar = new KeyPair(kf.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(p[1]))),
                    kf.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(p[0]))));
        } catch (GeneralSecurityException | RuntimeException e) {
            throw new IOException("Bilet imza anahtarı okunamadı", e);
        }
    }

    /** Anahtar çifti ilk kullanımda üretilir ve ~/.biletix içinde saklanır (özel anahtar: sadece sahibi okur). */
    private static synchronized KeyPair anahtarlar() throws IOException, GeneralSecurityException {
        if (anahtarlar != null) return anahtarlar;
        Path ozel = KayitServisi.klasor().resolve("bilet-imza-ozel.key");
        Path acik = KayitServisi.klasor().resolve("bilet-imza-acik.key");
        KeyFactory kf = KeyFactory.getInstance("Ed25519");
        if (Files.exists(ozel) && Files.exists(acik)) {
            PrivateKey pr = kf.generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(ozel)));
            PublicKey pu = kf.generatePublic(new X509EncodedKeySpec(Files.readAllBytes(acik)));
            anahtarlar = new KeyPair(pu, pr);
        } else {
            anahtarlar = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
            Files.createDirectories(KayitServisi.klasor());
            Files.write(ozel, anahtarlar.getPrivate().getEncoded());
            Files.write(acik, anahtarlar.getPublic().getEncoded());
            try {
                Files.setPosixFilePermissions(ozel, PosixFilePermissions.fromString("rw-------"));
            } catch (UnsupportedOperationException ignored) { /* Windows */ }
        }
        return anahtarlar;
    }
}
