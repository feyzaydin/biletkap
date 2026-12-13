package model;

/** Salonun koltuk planının nasıl çizileceği. */
public enum SalonDuzeni {
    KLASIK("Klasik", "Sahnenin karşısında düz sıralar"),
    ORTA_KORIDORLU("Orta koridorlu", "Sıralar ortadan bir koridorla ikiye ayrılır"),
    AMFI("Amfi", "Sıralar sahnenin çevresinde yay çizer"),
    ARENA("Arena", "Sahne ortada, sıralar dört yandan çevreler");

    private final String ad;
    private final String aciklama;

    SalonDuzeni(String ad, String aciklama){
        this.ad=ad;
        this.aciklama=aciklama;
    }
    public String getAd(){ return ad;}
    public String getAciklama(){ return aciklama;}
}
