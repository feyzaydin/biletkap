package guvenlik;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class DogrulamaKoduTest {
    @Test void tekKullanimlik() {
        DogrulamaKodu k = new DogrulamaKodu();
        k.dogrula(" " + k.getKod() + " ");
        assertThrows(IllegalArgumentException.class, () -> k.dogrula(k.getKod()));
    }
    @Test void suresiDolar() {
        DogrulamaKodu k = new DogrulamaKodu(Instant.now().minus(DogrulamaKodu.GECERLILIK).minusSeconds(1));
        assertThrows(IllegalArgumentException.class, () -> k.dogrula(k.getKod()));
    }
    @Test void denemeHakkiBiter() {
        DogrulamaKodu k = new DogrulamaKodu();
        for (int i = 0; i < DogrulamaKodu.AZAMI_DENEME; i++)
            assertThrows(IllegalArgumentException.class, () -> k.dogrula("yanlis"));
        assertThrows(IllegalArgumentException.class, () -> k.dogrula(k.getKod()), "hak bitince doğru kod da geçmez");
    }
}
