package model;

import java.io.Serializable;
import java.util.UUID;

public class Sanatci implements Serializable {
    private String id = UUID.randomUUID().toString();
    private String firstName;
    private String lastName;
    private int age;
    private String bio;
    private Tur genre;

    public Sanatci(String firstName, String lastName, int age, String bio, Tur genre){
        this.firstName=firstName;
        this.lastName=lastName;
        this.age=age;
        this.bio=bio;
        this.genre=genre;
    }
    public String getId(){return id;}
    public String getFirstName(){return firstName;}
    public String getLastName(){return lastName;}
    /** Ad ve soyad birlikte, ör. "Ayla Demir". */
    public String getName(){return (firstName + " " + lastName).trim();}
    public int getAge(){return age;}
    public String getBio(){return bio;}
    public Tur getGenre(){return genre;}

    public void setFirstName(String firstName){this.firstName=firstName;}
    public void setLastName(String lastName){this.lastName=lastName;}
    public void setAge(int age){this.age=age;}
    public void setBio(String bio){this.bio=bio;}
    public void setGenre(Tur genre){this.genre=genre;}
}
