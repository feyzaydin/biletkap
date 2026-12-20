package model;

import java.time.LocalDateTime;

import java.util.ArrayList;
import java.util.List;

public class Tiyatro extends Etkinlik implements Sanatci_Icerir{
    private ArrayList<Sanatci> artists;   // oyuncu kadrosu; ilk sıradaki başrol

    public Tiyatro(String name, LocalDateTime date, Salon place,String descrip, Sanatci artist,int age_limit){
        super(name,date,place,descrip,age_limit);
        this.artists=new ArrayList<>();
        this.artists.add(artist);
    }
    public void addArtist(Sanatci artist){
        artists.add(artist);
    }
    /** Başrol oyuncusu (kadronun ilk kişisi). */
    @Override
    public Sanatci getArtist(){ return artists.get(0);}
    public List<Sanatci> getArtists(){ return List.copyOf(artists);}
    @Override
    public String getTur(){ return "Tiyatro";}
}
