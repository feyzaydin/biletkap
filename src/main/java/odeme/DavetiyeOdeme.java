package odeme;

import java.math.BigDecimal;

/**
 * Davetiye (ücretsiz bilet) için "ödeme". Para hareketi yoktur; kimin hangi gerekçeyle verdiği
 * faturada ve güvenlik kaydında kalır. Raporlarda satıştan ayrı sayılır.
 */
public class DavetiyeOdeme implements Odeme {
    private static final long serialVersionUID = 1L;
    private final String veren;
    private final String gerekce;

    public DavetiyeOdeme(String veren, String gerekce) {
        this.veren = veren;
        this.gerekce = gerekce;
    }

    @Override public void ode(BigDecimal tutar) { /* ücretsiz */ }
    @Override public void iadeEt(BigDecimal tutar) { /* para hareketi yok */ }
    @Override public String getYontemAdi() { return "Davetiye"; }
    @Override public String getMaskeliBilgi() { return "Veren: " + veren + " · " + gerekce; }
}
