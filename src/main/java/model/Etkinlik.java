package model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public abstract class Etkinlik implements Serializable {
    /** Sabit sürüm numarası: sınıfa metod eklemek eski kayıt dosyalarını bozmasın. */
    private static final long serialVersionUID = -2958117706875251566L;
    private String id = UUID.randomUUID().toString();
    private String name;
    private LocalDateTime date;          // tarih ve saat birlikte
    private Salon place;
    private String descrip;
    private int age_limit;
    private BigDecimal price = BigDecimal.ZERO;
    /** Afiş görselinin adresi (file:/... URI). Afişi olmayan etkinlikte null. */
    private String poster;
    /** Bu etkinlikte dolu olan koltukların kodları ("A1", "C12"...). Her etkinliğin kendi listesi vardır. */
    private Set<String> doluKoltuklar = new HashSet<>();

    public Etkinlik(String name, LocalDateTime date, Salon place, String descrip, int age_limit){
        this.name=name;
        this.date=date;
        this.place=place;
        this.descrip=descrip;
        this.age_limit=age_limit;
    }

    public String getId(){ return id;}
    /** Yalnızca veritabanından okurken çağrılır: nesne, kayıtlı kimliğiyle geri yüklenir. */
    public void kimligiYukle(String id){ this.id=id;}
    public String getName(){ return name;}
    public LocalDateTime getDate(){ return date;}
    public Salon getPlace(){ return place;}
    public String getDescrip(){ return descrip;}
    public int getAge_limit(){ return age_limit;}
    public BigDecimal getPrice(){ return price;}
    public String getPoster(){ return poster;}

    public void setName(String name){ this.name=name;}
    public void setDate(LocalDateTime date){ this.date=date;}
    public void setPlace(Salon place){ this.place=place;}
    public void setDescrip(String descrip){ this.descrip=descrip;}
    public void setAge_limit(int age_limit){ this.age_limit=age_limit;}
    public void setPrice(BigDecimal price){ this.price=price;}
    public void setPoster(String poster){ this.poster=poster;}

    public boolean isDolu(Koltuk k){ return doluKoltuklar.contains(k.getKod());}
    public int getDoluKoltukSayisi(){ return doluKoltuklar.size();}
    public Set<String> getDoluKoltuklar(){ return Set.copyOf(doluKoltuklar);}
    /** Yalnızca SatisYoneticisi çağırır (satış). Ekranlar doğrudan çağırmaz: ARAYUZLER.md Bölüm 5. */
    public void doldur(String kod){ doluKoltuklar.add(kod);}
    /** Yalnızca SatisYoneticisi çağırır (iade). Ekranlar doğrudan çağırmaz: ARAYUZLER.md Bölüm 5. */
    public void bosalt(String kod){ doluKoltuklar.remove(kod);}

    /**
     * Etkinlik düzenlenirken yeni bir nesne oluşturulursa (ör. türü değiştiyse) eski etkinliğin
     * kimliğini ve dolu koltuklarını devralır; böylece biletler ve raporlar aynı etkinliği görmeye devam eder.
     */
    public void eskisindenDevral(Etkinlik eski){
        this.id=eski.id;
        this.doluKoltuklar=new HashSet<>(eski.doluKoltuklar);
    }

    public abstract String getTur();
}


