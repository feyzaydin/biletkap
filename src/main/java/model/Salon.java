package model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class Salon implements Serializable {
    /** Sabit sürüm numarası: sınıfa metod eklemek eski kayıt dosyalarını bozmasın. */
    private static final long serialVersionUID = -1317801022433006540L;
    private String id = UUID.randomUUID().toString();
    private String name;
    private int standing_capacity;
    private ArrayList<Koltuk> koltuks;
    private int line_number;
    private int seats_per_line;
    private int vipline_number;
    private SalonDuzeni duzen;

    public Salon(String name,int line_number,int seats_per_line,int vipline_number,int standing_capacity){
        this(name,line_number,seats_per_line,vipline_number,standing_capacity,SalonDuzeni.KLASIK);
    }

    public Salon(String name,int line_number,int seats_per_line,int vipline_number,int standing_capacity,SalonDuzeni duzen){
        this.name=name;
        this.duzen=duzen;
        this.line_number=line_number;
        this.seats_per_line=seats_per_line;
        this.vipline_number=vipline_number;
        this.standing_capacity=standing_capacity;
        this.koltuks= new ArrayList<>();

        for(int i=0;i<line_number;i++){
            char line=(char)('A'+i);
            for(int j=1;j<=seats_per_line;j++){
                boolean vip=i<vipline_number;
                koltuks.add(new Koltuk(line,j,vip));
            }

        }
    }

    public String getId(){ return id;}
    /** Yalnızca veritabanından okurken çağrılır: nesne, kayıtlı kimliğiyle geri yüklenir. */
    public void kimligiYukle(String id){ this.id=id;}
    public String getName(){ return name;}
    public int getLine_number(){return line_number;}
    public int getSeats_per_line(){return seats_per_line;}
    public int getVipline_number(){return vipline_number;}
    public int getStanding_capacity(){ return standing_capacity;}
    public SalonDuzeni getDuzen(){ return duzen;}
    public void setDuzen(SalonDuzeni duzen){ this.duzen=duzen;}
    public List<Koltuk> getKoltuks(){ return List.copyOf(koltuks);}
    public Koltuk getKoltuk(String kod){
        for(Koltuk k : koltuks){
            if(k.getKod().equals(kod)){
                return k;
            }
        }
        return null;
    }

}
