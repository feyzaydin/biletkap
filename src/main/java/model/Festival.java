package model;

import java.time.LocalDateTime;

import java.util.ArrayList;
import java.util.List;

public class Festival extends Etkinlik{
    private ArrayList<Sanatci> artists;
    private int duration;
    private ArrayList<String> sponsors;

    public Festival(String name, LocalDateTime date, Salon place, String descrip,int age_limit, int duration){
        super(name,date,place,descrip,age_limit);
        this.duration=duration;
        this.artists=new ArrayList<>();
        this.sponsors=new ArrayList<>();
    }
    public void addArtist(Sanatci artist){
        artists.add(artist);
    }
    public void addSponsor(String sponsor){
        sponsors.add(sponsor);
    }
    public int getDuration(){ return duration;}
    public List<Sanatci> getArtists(){ return List.copyOf(artists);}
    public List<String> getSponsors(){ return List.copyOf(sponsors);}
    @Override
    public String getTur(){ return "Festival";}
}
