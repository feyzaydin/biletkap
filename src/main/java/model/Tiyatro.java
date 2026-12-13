package model;

import java.util.ArrayList;

public class Tiyatro extends Etkinlik implements Sanatci_Icerir{
    private ArrayList<Sanatci> artists;   // oyuncu kadrosu; ilk sıradaki başrol

    public Tiyatro(String name, int date, int time, Salon place,String descrip, Sanatci artist,int age_limit){
        super(name,date,time,place,descrip,age_limit);
        this.artists=new ArrayList<>();
        this.artists.add(artist);
    }
    public void addArtist(Sanatci artist){
        artists.add(artist);
    }
    /** Başrol oyuncusu (kadronun ilk kişisi). */
    @Override
    public Sanatci getArtist(){ return artists.get(0);}
    public ArrayList<Sanatci> getArtists(){ return artists;}
    @Override
    public String getTur(){ return "Tiyatro";}
}
