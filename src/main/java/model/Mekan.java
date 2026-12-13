package model;

import java.util.ArrayList;

public class Mekan {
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
    public String getName(){ return name;}
    public Ilce getDistrict(){return district;}
    public String getAddress(){return address;}
    public ArrayList<Salon> getSalons(){return salons;}

}
