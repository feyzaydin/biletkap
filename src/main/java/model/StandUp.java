package model;

import java.time.LocalDateTime;

public class StandUp extends Etkinlik implements Sanatci_Icerir{
    private Sanatci artist;

    public StandUp(String name, LocalDateTime date, Salon place, String descrip, int age_limit, Sanatci artist){
        super(name,date,place,descrip,age_limit);
        this.artist=artist;
    }
    @Override
    public Sanatci getArtist(){ return artist;}
    @Override
    public String getTur(){ return "StandUp";}
}
