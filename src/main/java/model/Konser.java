package model;

public class Konser extends Etkinlik implements Sanatci_Icerir{
    private Sanatci artist;

    public Konser(String name, int date, int time, Salon place, String descrip, Sanatci artist, int age_limit) {
        super(name, date, time, place, descrip,age_limit);
        this.artist = artist;
    }
    @Override
    public Sanatci getArtist(){ return artist;}
    @Override
    public String getTur(){return "Konser";}
}
