package model;

import java.util.HashSet;
import java.util.Set;

public abstract class Etkinlik {
    private String name;
    private int date;
    private int time;
    private Salon place;
    private String descrip;
    private int age_limit;
    private double price;
    /** Afiş görselinin adresi (file:/... URI). Afişi olmayan etkinlikte null. */
    private String poster;
    /** Bu etkinlikte dolu olan koltukların kodları ("A1", "C12"...). Her etkinliğin kendi listesi vardır. */
    private Set<String> doluKoltuklar = new HashSet<>();

    public Etkinlik(String name, int date,int time, Salon place, String descrip, int age_limit){
        this.name=name;
        this.date=date;
        this.time=time;
        this.place=place;
        this.descrip=descrip;
        this.age_limit=age_limit;
    }

    public String getName(){ return name;}
    public int getDate(){ return date;}
    public int getTime(){ return time;}
    public Salon getPlace(){ return place;}
    public String getDescrip(){ return descrip;}
    public int getAge_limit(){ return age_limit;}
    public double getPrice(){ return price;}
    public String getPoster(){ return poster;}

    public void setName(String name){ this.name=name;}
    public void setDate(int date){ this.date=date;}
    public void setTime(int time){ this.time=time;}
    public void setPlace(Salon place){ this.place=place;}
    public void setDescrip(String descrip){ this.descrip=descrip;}
    public void setAge_limit(int age_limit){ this.age_limit=age_limit;}
    public void setPrice(double price){ this.price=price;}
    public void setPoster(String poster){ this.poster=poster;}

    public boolean isDolu(Koltuk k){ return doluKoltuklar.contains(k.getKod());}
    public int getDoluKoltukSayisi(){ return doluKoltuklar.size();}
    public Set<String> getDoluKoltuklar(){ return Set.copyOf(doluKoltuklar);}
    public void doldur(String kod){ doluKoltuklar.add(kod);}
    public void bosalt(String kod){ doluKoltuklar.remove(kod);}

    public abstract String getTur();
}


