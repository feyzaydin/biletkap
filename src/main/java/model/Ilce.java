package model;

public enum Ilce {
    KADIKOY(Sehir.ISTANBUL),
    BESIKTAS(Sehir.ISTANBUL),
    CANKAYA(Sehir.ANKARA),
    KONAK(Sehir.IZMIR);

    private Sehir sehir;

    Ilce(Sehir sehir) { this.sehir = sehir; }

    public Sehir getSehir() { return sehir; }
}
