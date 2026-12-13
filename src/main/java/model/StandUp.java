package model;

public class StandUp extends Etkinlik implements Sanatci_Icerir{
    private Sanatci artist;

    public StandUp(String name, int date, int time, Salon place, String descrip, int age_limit, Sanatci artist){
        super(name,date,time,place,descrip,age_limit);
        this.artist=artist;
    }
    @Override
    public Sanatci getArtist(){ return artist;}
    @Override
    public String getTur(){ return "StandUp";}
}
