package model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class Mekan implements Serializable {
    /** Sabit sürüm numarası: sınıfa metod eklemek eski kayıt dosyalarını bozmasın. */
    private static final long serialVersionUID = -6282664998387136587L;
    private String id = UUID.randomUUID().toString();
    private String name;
    private Ilce district;
    private String address;
    private ArrayList<Salon> salons;

    public Mekan(String name, Ilce district,String address){
        this.name=name;
        this.district=district;
        this.address=address;
        this.salons= new ArrayList<>();
    }

    public void addSalon(Salon salon){
        salons.add(salon);
    }
    public Sehir getCity(){return district.getSehir();}
    public String getId(){ return id;}
    /** Yalnızca veritabanından okurken çağrılır: nesne, kayıtlı kimliğiyle geri yüklenir. */
    public void kimligiYukle(String id){ this.id=id;}
    public String getName(){ return name;}
    public Ilce getDistrict(){return district;}
    public String getAddress(){return address;}
    public List<Salon> getSalons(){return List.copyOf(salons);}

}
