package model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class EtkinlikKatalogu implements Serializable {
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
    /** Düzenlenen etkinliği yerinde değiştirir (sıra korunur); eski listede yoksa sona ekler. */
    public void degistir(Etkinlik eski, Etkinlik yeni){
        int sira=events.indexOf(eski);
        if(sira>=0) events.set(sira,yeni); else events.add(yeni);
    }
    public Optional<Etkinlik> bul(String id){
        return events.stream().filter(e -> e.getId().equals(id)).findFirst();
    }
    public List<Etkinlik> getEvents(){
        return List.copyOf(events);
    }
}
