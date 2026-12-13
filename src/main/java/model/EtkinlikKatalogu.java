package model;

import java.util.ArrayList;

public class EtkinlikKatalogu {
    private static EtkinlikKatalogu instance;
    private ArrayList<Etkinlik> events;

    private EtkinlikKatalogu(){
        events= new ArrayList<>();
    }

    public static EtkinlikKatalogu getInstance(){
        if(instance==null){
            instance=new EtkinlikKatalogu();
        }
        return instance;
    }

    public void add(Etkinlik e){
        events.add(e);
    }
    public void remove(Etkinlik e){
        events.remove(e);
    }
    public ArrayList<Etkinlik> getEvents(){
        return events;
    }
}
