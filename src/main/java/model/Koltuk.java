package model;

import java.io.Serializable;
import java.util.UUID;

public class Koltuk implements Serializable {
    private String id = UUID.randomUUID().toString();
    private char line;
    private int number;
    private boolean vip;

    public Koltuk(char line, int number, boolean vip){
        this.line=line;
        this.number=number;
        this.vip=vip;
    }
    public String getId(){ return id;}
    public char getLine(){ return line;}
    public int getNumber(){ return number;}
    public boolean isVip(){ return vip;}
    public String getKod(){ return ""+line+number;}

}
