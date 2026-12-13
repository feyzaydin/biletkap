package model;

import java.util.ArrayList;

public class Festival extends Etkinlik{
    private ArrayList<Sanatci> artists;
    private int duration;
    private ArrayList<String> sponsors;

    public Festival(String name, int date,int time, Salon place, String descrip,int age_limit, int duration){
        super(name,date,time,place,descrip,age_limit);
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
    public ArrayList<Sanatci> getArtists(){ return artists;}
    public ArrayList<String> getSponsors(){ return sponsors;}
    @Override
    public String getTur(){ return "Festival";}
}
