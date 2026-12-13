package model;

public class Koltuk {
    private char line;
    private int number;
    private boolean vip;

    public Koltuk(char line, int number, boolean vip){
        this.line=line;
        this.number=number;
        this.vip=vip;
    }
    public char getLine(){ return line;}
    public int getNumber(){ return number;}
    public boolean isVip(){ return vip;}
    public String getKod(){ return ""+line+number;}

}
