package kayit;

import exception.BiletSistemiException;
import exception.GecersizKuponException;
import exception.IadeReddedildiException;
import exception.KoltukDoluException;
import guvenlik.GirisKorumasi;
import kayit.Tablolar.Satirlar;
import kayit.Tablolar.Tablo;
import kayit.Tablolar.Tip;
import model.Bilet;
import model.Etkinlik;
import model.Musteri;
import org.postgresql.util.PSQLException;
import satis.Fatura;
import satis.IndirimKuponu;
import satis.OgrenciOnayi;
import satis.OrtakKayit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Ortak PostgreSQL veritabanı (Neon). Bütün bilgisayarlar aynı veriyi görür.
 * <ul>
 *   <li><b>Bağlantı:</b> TLS + sertifika ve sunucu adı doğrulaması (verify-full); araya giren sahte sunucu kabul edilmez.</li>
 *   <li><b>SQL enjeksiyonu:</b> değerler her zaman parametreyle gönderilir; SQL'e yalnızca koddaki sabit adlar girer.</li>
 *   <li><b>Genel kayıt:</b> son bilinen hal ile bellekteki hal karşılaştırılır, yalnızca DEĞİŞEN sütunlar yazılır;
 *       bir bilgisayar, başkasının değiştirdiği satırları ezmez.</li>
 *   <li><b>Satış / iade / kapı:</b> {@link OrtakKayit}. Yazan her işlem önce "surum" satırını kilitler, böylece sıraya girer.
 *       Son güvence veritabanındaki benzersizlik kurallarıdır (aynı koltuğa iki geçerli bilet yazılamaz).</li>
 * </ul>
 */
final class Veritabani implements OrtakKayit, GirisKorumasi.OrtakKilit {
    /** Başka bir bilgisayardaki değişiklikle çakışan kayıt; veriler yeniden yüklenmelidir. */
    static final class CakismaException extends IOException {
        CakismaException(String mesaj) { super(mesaj); }
    }

    static final String ULASILAMADI = "Veritabanına ulaşılamadı. İnternet bağlantınızı kontrol edip tekrar deneyin.";
    private static final String SEMA_SURUMU = "2";

    private final VeritabaniAyari ayar;
    private final String sema;
    private final AlanSifreleme sifre;
    /** Son yüklenen/kaydedilen hal: değişiklikler buna göre bulunur. */
    private Satirlar bilinen = new Satirlar();
    private long bilinenSurum = -1;
    private Connection baglanti;
    private long sonKullanim;
    /** Satıştan önce bekleyen diğer değişiklikleri yazar (ör. az önce eklenen etkinlik). KayitServisi bağlar. */
    private BekleyenKayit bekleyen = () -> {};

    interface BekleyenKayit { void kaydet() throws IOException; }

    Veritabani(VeritabaniAyari ayar, String sema) {
        if (!sema.matches("[a-z][a-z0-9_]{0,40}")) throw new IllegalArgumentException("Geçersiz şema adı");
        this.ayar = ayar;
        this.sema = sema;
        this.sifre = ayar.anahtar() == null ? null : new AlanSifreleme(ayar.anahtar());
    }

    void setBekleyen(BekleyenKayit b) { bekleyen = b; }

    // ======================= BAĞLANTI =======================

    private String sql(String s) { return s.replace("S.", sema + "."); }

    private Connection baglan() throws SQLException {
        // Boşta kalan bağlantıyı sunucu kapatmış olabilir; yakın zamanda kullanıldıysa yoklamaya gerek yok.
        if (baglanti != null && (System.nanoTime() - sonKullanim < 20_000_000_000L || gecerli())) {
            sonKullanim = System.nanoTime();
            return baglanti;
        }
        kapat();
        Properties p = new Properties();
        p.setProperty("user", ayar.kullanici());
        p.setProperty("password", ayar.sifre());
        p.setProperty("sslmode", "verify-full");
        p.setProperty("sslfactory", "org.postgresql.ssl.DefaultJavaSSLFactory");   // Java'nın güvendiği kök sertifikalar
        p.setProperty("connectTimeout", "8");
        p.setProperty("socketTimeout", "20");
        p.setProperty("prepareThreshold", "0");      // Neon'un bağlantı havuzu sunucu tarafı hazır sorguları paylaşmaz
        p.setProperty("reWriteBatchedInserts", "true");
        p.setProperty("ApplicationName", "biletix");
        try {
            baglanti = DriverManager.getConnection(ayar.jdbc(), p);
        } catch (SQLException e) {
            // Tek seferlik ağ takılması ya da uykudan uyanan sunucu: bir kez daha denenir.
            if (!String.valueOf(e.getSQLState()).startsWith("08")) throw e;
            baglanti = DriverManager.getConnection(ayar.jdbc(), p);
        }
        baglanti.setAutoCommit(false);
        sonKullanim = System.nanoTime();
        return baglanti;
    }

    private boolean gecerli() {
        try { return baglanti.isValid(4); } catch (SQLException e) { return false; }
    }

    private void kapat() {
        if (baglanti != null) try { baglanti.close(); } catch (SQLException ignored) { /* zaten kopmuş */ }
        baglanti = null;
    }

    private void geriAl() {
        try { if (baglanti != null) baglanti.rollback(); } catch (SQLException e) { kapat(); }
    }

    private static boolean baglantiHatasi(SQLException e) {
        String k = String.valueOf(e.getSQLState());
        return k.startsWith("08") || k.startsWith("57") || k.startsWith("53") || k.startsWith("28") || k.equals("null");
    }

    // ======================= KURULUM =======================

    synchronized boolean kuruluMu() throws IOException {
        try (PreparedStatement ps = baglan().prepareStatement("select to_regclass(?) is not null")) {
            ps.setString(1, sema + ".surum");
            try (ResultSet r = ps.executeQuery()) { r.next(); return r.getBoolean(1); }
        } catch (SQLException e) {
            throw cevir(e);
        } finally { geriAl(); }
    }

    /** Eski sürümle kurulmuş veritabanına yeni tabloları ekler; mevcut veri değişmez. */
    synchronized void yukselt() throws IOException {
        try {
            Connection c = baglan();
            try (Statement st = c.createStatement()) {
                st.execute("select pg_advisory_xact_lock(" + sema.hashCode() + ")");
                try (ResultSet r = st.executeQuery(sql("select deger from S.ayar where ad = 'sema'"))) {
                    if (!r.next() || !r.getString(1).equals("1")) return;
                }
                st.execute(sql(Tablolar.YUKSELTME_2));
                st.executeUpdate(sql("update S.ayar set deger = '2' where ad = 'sema'"));
            }
            c.commit();
        } catch (SQLException e) {
            throw cevir(e);
        } finally { geriAl(); }
    }

    /** Tabloları oluşturur ve verilen veriyi yazar; ya hepsi ya hiçbiri. */
    synchronized void kur(VeriPaketi p, String imzaAnahtari) throws IOException {
        Satirlar yeni = Tablolar.satirlar(p);
        try {
            Connection c = baglan();
            try (Statement st = c.createStatement()) {
                st.execute("select pg_advisory_xact_lock(" + sema.hashCode() + ")");   // iki bilgisayar aynı anda kuramaz
                st.execute("create schema " + sema);
                st.execute(sql(Tablolar.KURULUM));
                st.execute(sql(Tablolar.YUKSELTME_2));
                if (p.faturaSayaci > 0) st.execute(sql("select setval('S.fatura_sirasi', " + p.faturaSayaci + ")"));
            }
            for (Tablo t : Tablolar.HEPSI) ekle(c, t, new ArrayList<>(yeni.get(t.ad()).values()));
            ayarYaz(c, "sema", SEMA_SURUMU);
            ayarYaz(c, "imza", sifre.sifrele(imzaAnahtari, "ayar|imza"));   // QR'lar her bilgisayarda aynı anahtarla imzalanır
            afisleriYukle(c, yeni);
            c.commit();
        } catch (SQLException e) {
            throw cevir(e);
        } finally { geriAl(); }
    }

    private void ayarYaz(Connection c, String ad, String deger) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql("insert into S.ayar values (?, ?)"))) {
            ps.setString(1, ad);
            ps.setString(2, deger);
            ps.executeUpdate();
        }
    }

    // ======================= YÜKLE =======================

    record Yuklenen(VeriPaketi paket, String imzaAnahtari) {}

    synchronized Yuklenen yukle() throws IOException {
        try {
            Connection c = baglan();
            StringBuilder q = new StringBuilder("set transaction isolation level repeatable read read only;"
                    + "select no from S.surum; select ad, deger from S.ayar");
            for (Tablo t : Tablolar.HEPSI)
                q.append("; select ").append(String.join(", ", t.sutunlar().keySet())).append(" from S.").append(t.ad())
                        .append(" order by ").append(t.sirala());
            Satirlar s = new Satirlar();
            Map<String, String> ayarlar = new HashMap<>();
            long surum;
            try (Statement st = c.createStatement()) {   // tek gidiş gelişte hepsi: tutarlı bir anın görüntüsü
                st.execute(sql(q.toString()));
                ResultSet r = sonraki(st);
                r.next();
                surum = r.getLong(1);
                r = sonraki(st);
                while (r.next()) ayarlar.put(r.getString(1), r.getString(2));
                if (!SEMA_SURUMU.equals(ayarlar.get("sema")))
                    throw new IOException("Veritabanı farklı bir uygulama sürümüne ait. Uygulamayı güncelleyin.");
                for (Tablo t : Tablolar.HEPSI) {
                    r = sonraki(st);
                    while (r.next()) satirOku(t, r, s);
                }
            }
            String imza = sifre.coz(ayarlar.get("imza"), "ayar|imza");
            afisleriIndir(c, s);
            VeriPaketi p = Tablolar.paket(s);
            bilinen = s;
            bilinenSurum = surum;
            return new Yuklenen(p, imza);
        } catch (GeneralSecurityException e) {
            throw new IOException("Veritabanındaki şifreli bilgiler çözülemedi: ayar dosyasındaki anahtar yanlış.");
        } catch (SQLException e) {
            throw cevir(e);
        } finally { geriAl(); }
    }

    private static ResultSet sonraki(Statement st) throws SQLException {
        while (!st.getMoreResults()) if (st.getUpdateCount() == -1) throw new SQLException("Beklenen sonuç gelmedi", "XX000");
        return st.getResultSet();
    }

    private void satirOku(Tablo t, ResultSet r, Satirlar s) throws SQLException, GeneralSecurityException {
        Map<String, Object> satir = new LinkedHashMap<>();
        for (var x : t.sutunlar().entrySet()) {
            String ad = x.getKey();
            Object d = switch (x.getValue()) {
                case METIN, GIZLI, TEKIL -> r.getString(ad);
                case SAYI -> r.getObject(ad, Integer.class);
                case PARA -> r.getBigDecimal(ad);
                case ZAMAN -> r.getObject(ad, LocalDateTime.class);
                case GUN -> r.getObject(ad, LocalDate.class);
                case MANTIK -> r.getBoolean(ad);
            };
            satir.put(ad, d);
        }
        String anahtar = t.anahtari(satir);
        for (var x : t.sutunlar().entrySet())
            if (gizli(x.getValue()) && satir.get(x.getKey()) != null)
                satir.put(x.getKey(), sifre.coz((String) satir.get(x.getKey()), yer(t, x.getKey(), anahtar)));
        s.get(t.ad()).put(anahtar, satir);
    }

    private static boolean gizli(Tip t) { return t == Tip.GIZLI || t == Tip.TEKIL; }
    private static String yer(Tablo t, String sutun, String anahtar) { return t.ad() + "|" + sutun + "|" + anahtar; }

    /** Başka bir bilgisayar veriyi değiştirdi mi? */
    synchronized boolean degistiMi() throws IOException {
        for (int deneme = 0; ; deneme++) {
            try (Statement st = baglan().createStatement(); ResultSet r = st.executeQuery(sql("select no from S.surum"))) {
                r.next();
                return r.getLong(1) != bilinenSurum;
            } catch (SQLException e) {
                if (deneme > 0 || !baglantiHatasi(e)) throw cevir(e);
                kapat();   // kopmuş bağlantı: bir kez yeniden bağlan
            } finally { geriAl(); }
        }
    }

    // ======================= GENEL KAYIT (yalnızca değişenler) =======================

    synchronized void kaydet(VeriPaketi p) throws IOException {
        Satirlar yeni = Tablolar.satirlar(p);
        Map<Tablo, List<String>> silinen = new LinkedHashMap<>();
        Map<Tablo, List<Map<String, Object>>> eklenen = new LinkedHashMap<>();
        Map<Tablo, List<String>> degisen = new LinkedHashMap<>();
        List<String> salonuDegisen = new ArrayList<>();
        for (Tablo t : Tablolar.HEPSI) {
            if (t.islem()) continue;
            var eski = bilinen.get(t.ad());
            var simdi = yeni.get(t.ad());
            List<String> sil = eski.keySet().stream().filter(k -> !simdi.containsKey(k)).toList();
            if (!sil.isEmpty()) silinen.put(t, sil);
            simdi.forEach((k, satir) -> {
                if (!eski.containsKey(k)) eklenen.computeIfAbsent(t, x -> new ArrayList<>()).add(satir);
                else if (!eski.get(k).equals(satir)) {
                    degisen.computeIfAbsent(t, x -> new ArrayList<>()).add(k);
                    if (t.ad().equals("etkinlik") && !satir.get("salon_id").equals(eski.get(k).get("salon_id"))) salonuDegisen.add(k);
                }
            });
        }
        if (silinen.isEmpty() && eklenen.isEmpty() && degisen.isEmpty()) return;

        try {
            Connection c = baglan();
            long surum = surumArtir(c);
            List<Tablo> tersten = new ArrayList<>(silinen.keySet());
            Collections.reverse(tersten);
            for (Tablo t : tersten) sil(c, t, silinen.get(t));
            for (Tablo t : Tablolar.HEPSI) {
                if (eklenen.containsKey(t)) ekle(c, t, eklenen.get(t));
                for (String k : degisen.getOrDefault(t, List.of()))
                    guncelle(c, t, k, bilinen.get(t.ad()).get(k), yeni.get(t.ad()).get(k));
            }
            if (!salonuDegisen.isEmpty()) salonKontrol(c, salonuDegisen);
            afisleriYukle(c, yeni);
            c.commit();
            for (Tablo t : Tablolar.HEPSI)
                if (!t.islem()) bilinen.tablolar.put(t.ad(), yeni.get(t.ad()));
            surumOgren(surum);
        } catch (SQLException e) {
            throw cevir(e);
        } finally { geriAl(); }
    }

    /** Yazan işlemler burada sıraya girer (satır kilidi, işlem bitene kadar). */
    private long surumArtir(Connection c) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute(sql("set local lock_timeout = '10s'; update S.surum set no = no + 1 returning no"));
            ResultSet r = sonraki(st);
            r.next();
            return r.getLong(1);
        }
    }

    /** Arada başkası yazmadıysa bellekteki hal günceldir; yazdıysa eski sürüm numarası kalır ve ilk fırsatta yeniden yüklenir. */
    private void surumOgren(long surum) { if (surum == bilinenSurum + 1) bilinenSurum = surum; }

    private void sil(Connection c, Tablo t, List<String> anahtarlar) throws SQLException {
        String kosul = String.join(" and ", t.anahtarlar().stream().map(a -> a + " = ?").toList());
        try (PreparedStatement ps = c.prepareStatement(sql("delete from S." + t.ad() + " where " + kosul))) {
            for (String k : anahtarlar) {
                int i = 1;
                for (String a : t.anahtarlar()) ps.setObject(i++, bilinen.get(t.ad()).get(k).get(a));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void ekle(Connection c, Tablo t, List<Map<String, Object>> satirlar) throws SQLException {
        if (satirlar.isEmpty()) return;
        List<String> adlar = new ArrayList<>();
        t.sutunlar().forEach((ad, tip) -> { adlar.add(ad); if (tip == Tip.TEKIL) adlar.add(ad + "_ozet"); });
        try (PreparedStatement ps = c.prepareStatement(sql("insert into S." + t.ad() + " (" + String.join(", ", adlar)
                + ") values (" + String.join(", ", Collections.nCopies(adlar.size(), "?")) + ")"))) {
            for (Map<String, Object> s : satirlar) {
                int i = 1;
                for (String ad : t.sutunlar().keySet()) i = degerYaz(ps, i, t, ad, s);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void guncelle(Connection c, Tablo t, String anahtar, Map<String, Object> eski, Map<String, Object> yeni)
            throws SQLException, CakismaException {
        List<String> degisen = t.sutunlar().keySet().stream().filter(a -> !Objects.equals(eski.get(a), yeni.get(a))).toList();
        List<String> atama = new ArrayList<>();
        for (String a : degisen) {
            atama.add(a + " = ?");
            if (t.sutunlar().get(a) == Tip.TEKIL) atama.add(a + "_ozet = ?");
        }
        String kosul = String.join(" and ", t.anahtarlar().stream().map(a -> a + " = ?").toList());
        try (PreparedStatement ps = c.prepareStatement(sql("update S." + t.ad() + " set " + String.join(", ", atama) + " where " + kosul))) {
            int i = 1;
            for (String a : degisen) i = degerYaz(ps, i, t, a, yeni);
            for (String a : t.anahtarlar()) ps.setObject(i++, yeni.get(a));
            if (ps.executeUpdate() == 0) throw new CakismaException("Değiştirdiğiniz kayıt başka bir bilgisayarda silinmiş.");
        }
    }

    private int degerYaz(PreparedStatement ps, int i, Tablo t, String ad, Map<String, Object> satir) throws SQLException {
        Object d = satir.get(ad);
        Tip tip = t.sutunlar().get(ad);
        if (gizli(tip)) {
            ps.setString(i++, d == null ? null : sifre.sifrele((String) d, yer(t, ad, t.anahtari(satir))));
            if (tip == Tip.TEKIL)
                ps.setString(i++, d == null ? null : sifre.ozet(ad.equals("ogrenci_eposta") ? OgrenciOnayi.yalin((String) d) : (String) d, ad));
        } else {
            ps.setObject(i++, d, switch (tip) {
                case SAYI -> Types.INTEGER;
                case PARA -> Types.NUMERIC;
                case ZAMAN -> Types.TIMESTAMP;
                case GUN -> Types.DATE;
                case MANTIK -> Types.BOOLEAN;
                default -> Types.VARCHAR;
            });
        }
        return i;
    }

    /** Salon değiştirilirken başka bir bilgisayarda bilet satılmış olabilir: o biletin koltuğu yok olurdu. */
    private void salonKontrol(Connection c, List<String> etkinlikler) throws SQLException, CakismaException {
        try (PreparedStatement ps = c.prepareStatement(sql("select 1 from S.bilet where etkinlik_id = any(?) limit 1"))) {
            ps.setArray(1, c.createArrayOf("text", etkinlikler.toArray()));
            try (ResultSet r = ps.executeQuery()) {
                if (r.next()) throw new CakismaException("Bu etkinliğe bilet satılmış; salonu değiştirilemez.");
            }
        }
    }

    // ======================= AFİŞLER =======================

    /** Yeni eklenen afiş dosyalarını veritabanına koyar. Ad rastgele olduğu için aynı ad hep aynı görseldir. */
    private void afisleriYukle(Connection c, Satirlar yeni) throws SQLException {
        Set<Object> bilinenler = new HashSet<>();
        bilinen.get("etkinlik").values().forEach(r -> bilinenler.add(r.get("afis")));
        for (var r : yeni.get("etkinlik").values()) {
            String ad = (String) r.get("afis");
            if (ad == null || !ad.matches(Tablolar.AFIS_ADI) || !bilinenler.add(ad)) continue;
            try (PreparedStatement ps = c.prepareStatement(sql("insert into S.afis values (?, ?) on conflict do nothing"))) {
                ps.setString(1, ad);
                ps.setBytes(2, Files.readAllBytes(Tablolar.afisDosyasi(ad)));
                ps.executeUpdate();
            } catch (IOException e) {
                System.err.println("[biletix] Afiş dosyası okunamadı: " + ad);
            }
        }
    }

    private void afisleriIndir(Connection c, Satirlar s) throws SQLException {
        List<Object> eksik = s.get("etkinlik").values().stream().map(r -> r.get("afis"))
                .filter(a -> a != null && ((String) a).matches(Tablolar.AFIS_ADI) && !Files.exists(Tablolar.afisDosyasi((String) a))).toList();
        if (eksik.isEmpty()) return;
        try (PreparedStatement ps = c.prepareStatement(sql("select ad, veri from S.afis where ad = any(?)"))) {
            ps.setArray(1, c.createArrayOf("text", eksik.toArray()));
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    Path hedef = Tablolar.afisDosyasi(r.getString(1));
                    Files.createDirectories(hedef.getParent());
                    Files.write(hedef, r.getBytes(2));
                }
            }
        } catch (IOException e) {
            System.err.println("[biletix] Afişler indirilemedi: " + e.getMessage());   // etkinlik afişsiz görünür
        }
    }

    // ======================= SATIŞ / İADE / KAPI =======================

    private interface Is { void yap(Connection c) throws SQLException, BiletSistemiException; }

    /**
     * Tek veritabanı işlemi: ya hepsi yazılır ya hiçbiri.
     * Onay (commit) sırasında bağlantı koparsa sonuç belirsizdir; yeniden bağlanıp {@code yazildiMi} sorgusuyla bakılır.
     */
    private void islem(Is is, String yazildiMi, String parametre) throws BiletSistemiException {
        boolean onayda = false;
        try {
            bekleyen.kaydet();
            Connection c = baglan();
            long surum = surumArtir(c);
            is.yap(c);
            onayda = true;
            c.commit();
            surumOgren(surum);
        } catch (SQLException e) {
            if (onayda && baglantiHatasi(e) && yazilmis(yazildiMi, parametre)) return;
            throw new BiletSistemiException(cevir(e).getMessage(), e);
        } catch (IOException e) {
            throw new BiletSistemiException(e.getMessage(), e);
        } finally { geriAl(); }
    }

    private boolean yazilmis(String sorgu, String parametre) {
        kapat();
        try (PreparedStatement ps = baglan().prepareStatement(sql(sorgu))) {
            ps.setString(1, parametre);
            try (ResultSet r = ps.executeQuery()) { return r.next(); }
        } catch (SQLException e) {
            return false;
        } finally { geriAl(); }
    }

    @Override public synchronized long faturaSirasi() throws BiletSistemiException {
        try (Statement st = baglan().createStatement(); ResultSet r = st.executeQuery(sql("select nextval('S.fatura_sirasi')"))) {
            r.next();
            return r.getLong(1);
        } catch (SQLException e) {
            throw new BiletSistemiException(cevir(e).getMessage(), e);
        } finally { geriAl(); }
    }

    @Override public synchronized void satisOncesi(Musteri m, List<Bilet> biletler, IndirimKuponu kupon) throws BiletSistemiException {
        try {
            bekleyen.kaydet();
            satisKontrol(baglan(), m.getId(), biletler, kupon);
        } catch (SQLException e) {
            throw new BiletSistemiException(cevir(e).getMessage(), e);
        } catch (IOException e) {
            throw new BiletSistemiException(e.getMessage(), e);
        } finally { geriAl(); }
    }

    private void satisKontrol(Connection c, String musteriId, List<Bilet> biletler, IndirimKuponu kupon)
            throws SQLException, BiletSistemiException {
        try (PreparedStatement ps = c.prepareStatement(sql("select 1 from S.kullanici where id = ?"))) {
            ps.setString(1, musteriId);
            try (ResultSet r = ps.executeQuery()) { if (!r.next()) throw new BiletSistemiException("Bu hesap artık yok."); }
        }
        Array etkinlikler = c.createArrayOf("text", biletler.stream().map(b -> b.getEtkinlik().getId()).toArray());
        try (PreparedStatement ps = c.prepareStatement(sql("select id from S.etkinlik where katalogda and tarih > ? and id = any(?)"))) {
            ps.setObject(1, LocalDateTime.now());
            ps.setArray(2, etkinlikler);
            Set<String> satista = new HashSet<>();
            try (ResultSet r = ps.executeQuery()) { while (r.next()) satista.add(r.getString(1)); }
            for (Bilet b : biletler)
                if (!satista.contains(b.getEtkinlik().getId()))
                    throw new BiletSistemiException(b.getEtkinlik().getName() + " etkinliği artık satışta değil.");
        }
        try (PreparedStatement ps = c.prepareStatement(sql("select b.koltuk from S.bilet b join unnest(?::text[], ?::text[]) i(e, k) "
                + "on b.etkinlik_id = i.e and b.koltuk = i.k where b.durum = 'AKTIF' limit 1"))) {
            ps.setArray(1, etkinlikler);
            ps.setArray(2, c.createArrayOf("text", biletler.stream().map(b -> b.getKoltuk().getKod()).toArray()));
            try (ResultSet r = ps.executeQuery()) { if (r.next()) throw new KoltukDoluException(r.getString(1)); }
        }
        if (kupon == null) return;
        try (PreparedStatement ps = c.prepareStatement(sql("select toplam_limit, (select count(*) from S.kupon_kullanim u where u.kod = k.kod), "
                + "exists (select 1 from S.kupon_kullanim u where u.kod = k.kod and u.musteri_id = ?) from S.kupon k where kod = ?"))) {
            ps.setString(1, musteriId);
            ps.setString(2, kupon.getKod());
            try (ResultSet r = ps.executeQuery()) {
                if (!r.next()) throw new GecersizKuponException("Bu kupon artık geçerli değil.");
                if (r.getBoolean(3)) throw new GecersizKuponException("Bu kuponu daha önce kullandınız.");
                if (r.getLong(2) >= r.getLong(1)) throw new GecersizKuponException("Bu kuponun kullanım hakkı tükenmiş.");
            }
        }
    }

    @Override public synchronized void satisYaz(Fatura f, IndirimKuponu kupon) throws BiletSistemiException {
        Satirlar s = new Satirlar();
        Tablolar.fatura(s, f);
        if (kupon != null) s.ekle("kupon_kullanim", kupon.getKod(), f.getMusteriId());
        islem(c -> {
            satisKontrol(c, f.getMusteriId(), f.getBiletler(), kupon);
            for (Tablo t : Tablolar.HEPSI) ekle(c, t, new ArrayList<>(s.get(t.ad()).values()));
        }, "select 1 from S.fatura where no = ?", f.getNo());
    }

    @Override public synchronized void iadeYaz(Bilet b) throws BiletSistemiException {
        islem(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql("update S.bilet set durum = 'IADE_EDILDI' where id = ? and durum = 'AKTIF' "
                    + "and not exists (select 1 from S.giris g where g.bilet_id = id)"))) {
                ps.setString(1, b.getId());
                if (ps.executeUpdate() == 0)
                    throw new IadeReddedildiException("Bu bilet zaten iade edilmiş ya da kapıda kullanılmış.");
            }
        }, "select 1 from S.bilet where id = ? and durum = 'IADE_EDILDI'", b.getId());
    }

    @Override public synchronized void etkinlikIptalYaz(Etkinlik e, List<Bilet> biletler) throws BiletSistemiException {
        islem(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql("update S.etkinlik set katalogda = false where id = ? and katalogda"))) {
                ps.setString(1, e.getId());
                if (ps.executeUpdate() == 0) throw new BiletSistemiException("Bu etkinlik başka bir bilgisayarda silinmiş.");
            }
            try (PreparedStatement ps = c.prepareStatement(sql("update S.bilet set durum = 'IADE_EDILDI' where etkinlik_id = ? and durum = 'AKTIF'"))) {
                ps.setString(1, e.getId());
                if (ps.executeUpdate() != biletler.size())   // bu arada bilet satılmış/iade edilmiş: eksik iade yapılmaz
                    throw new BiletSistemiException("Bu etkinliğin biletleri az önce değişti. Lütfen tekrar deneyin.");
            }
        }, "select 1 from S.etkinlik where id = ? and not katalogda", e.getId());
        Map<String, Object> satir = bilinen.get("etkinlik").get(e.getId());
        if (satir != null) satir.put("katalogda", false);
    }

    @Override public synchronized void hesapSilYaz(Musteri m) throws BiletSistemiException {
        islem(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql("select 1 from S.bilet b join S.etkinlik e on e.id = b.etkinlik_id "
                    + "where b.musteri_id = ? and b.durum = 'AKTIF' and e.tarih > ? limit 1"))) {
                ps.setString(1, m.getId());
                ps.setObject(2, LocalDateTime.now());
                try (ResultSet r = ps.executeQuery()) {
                    if (r.next()) throw new BiletSistemiException("Yaklaşan etkinliğe bileti olan hesap silinemez.");
                }
            }
            for (String s : List.of("update S.fatura set musteri_ad = '" + satis.SatisYoneticisi.SILINMIS + "', odeme_bilgi = null where musteri_id = ?",
                    "delete from S.sepet_bilet where musteri_id = ?", "delete from S.kullanici where id = ?"))
                try (PreparedStatement ps = c.prepareStatement(sql(s))) {
                    ps.setString(1, m.getId());
                    ps.executeUpdate();
                }
        }, "select 1 where not exists (select 1 from S.kullanici where id = ?)", m.getId());
    }

    @Override public synchronized boolean girisYaz(Bilet b, LocalDateTime zaman) throws BiletSistemiException {
        boolean[] yazildi = {false};
        islem(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql("insert into S.giris (bilet_id, zaman) "
                    + "select id, ? from S.bilet where id = ? and durum = 'AKTIF' on conflict do nothing"))) {
                ps.setObject(1, zaman);
                ps.setString(2, b.getId());
                yazildi[0] = ps.executeUpdate() == 1;
            }
        }, "select 1 from S.giris where bilet_id = ?", b.getId());
        return yazildi[0];
    }

    // ======================= GÜVENLİK KAYDI =======================

    /** Bir bilgisayarın güvenlik kaydındaki satır: özet, aynı bilgisayarın önceki satırına zincirlidir. */
    record LogSatiri(String bilgisayar, int satir, String icerik, String ozet) {
        String metin() { return icerik + "|" + ozet; }
    }

    /**
     * Yerel güvenlik kaydının henüz gönderilmemiş satırlarını ekler.
     * @return false: daha önce gönderilen satırlar yerelde silinmiş ya da değişmiş (hiçbir şey yazılmadı)
     */
    synchronized boolean logGonder(String bilgisayar, List<String> satirlar) throws IOException {
        try {
            Connection c = baglan();
            int son = 0;
            try (PreparedStatement ps = c.prepareStatement(sql("select satir, ozet from S.guvenlik_log where bilgisayar = ? order by satir desc limit 1"))) {
                ps.setString(1, bilgisayar);
                try (ResultSet r = ps.executeQuery()) {
                    if (r.next()) {
                        son = r.getInt(1);
                        if (satirlar.size() < son || !satirlar.get(son - 1).endsWith("|" + r.getString(2))) return false;
                    }
                }
            }
            if (son == satirlar.size()) return true;
            try (PreparedStatement ps = c.prepareStatement(sql("insert into S.guvenlik_log (bilgisayar, satir, icerik, ozet) values (?, ?, ?, ?) on conflict do nothing"))) {
                for (int i = son; i < satirlar.size(); i++) {
                    String s = satirlar.get(i);
                    int ayrac = s.lastIndexOf('|');
                    ps.setString(1, bilgisayar);
                    ps.setInt(2, i + 1);
                    ps.setString(3, ayrac < 0 ? s : s.substring(0, ayrac));
                    ps.setString(4, ayrac < 0 ? "" : s.substring(ayrac + 1));
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            c.commit();
            return true;
        } catch (SQLException e) {
            throw cevir(e);
        } finally { geriAl(); }
    }

    synchronized List<LogSatiri> logOku() throws IOException {
        try (Statement st = baglan().createStatement();
             ResultSet r = st.executeQuery(sql("select bilgisayar, satir, icerik, ozet from S.guvenlik_log order by bilgisayar, satir"))) {
            List<LogSatiri> l = new ArrayList<>();
            while (r.next()) l.add(new LogSatiri(r.getString(1), r.getInt(2), r.getString(3), r.getString(4)));
            return l;
        } catch (SQLException e) {
            throw cevir(e);
        } finally { geriAl(); }
    }

    // ======================= GİRİŞ KİLİDİ =======================
    // Süreler sunucu saatiyle hesaplanır (bilgisayarın saatini değiştirmek kilidi açmaz). Kullanıcı adı yerine özeti
    // saklanır: ad kutusuna yanlışlıkla şifre yazan birinin şifresi veritabanına düşmesin.

    @Override public synchronized Map<String, GirisKorumasi.Kilit> kilitOku(Collection<String> adlar) throws IOException {
        Map<String, String> ozetten = new HashMap<>();
        for (String ad : adlar) ozetten.put(sifre.ozet(ad, "giris"), ad);
        try (PreparedStatement ps = baglan().prepareStatement(sql("select ad_ozet, hata, seviye, extract(epoch from bitis - now()) "
                + "from S.giris_kilidi where ad_ozet = any(?) and son > now() - interval '30 minutes'"))) {
            ps.setArray(1, baglanti.createArrayOf("text", ozetten.keySet().toArray()));
            Map<String, GirisKorumasi.Kilit> k = new HashMap<>();
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) k.put(ozetten.get(r.getString(1)), new GirisKorumasi.Kilit(r.getInt(2), r.getInt(3), r.getDouble(4)));
            }
            return k;
        } catch (SQLException e) {
            throw cevir(e);
        } finally { geriAl(); }
    }

    @Override public synchronized GirisKorumasi.Kilit kilitHatali(String ad, int azami, int[] sureler) throws IOException {
        // Tek komutta artırılır: iki bilgisayardan aynı anda yapılan denemelerin ikisi de sayılır.
        String hata = "(case when k.son < now() - interval '30 minutes' then 0 else k.hata end + 1)";
        String seviye = "(case when k.son < now() - interval '30 minutes' then 0 else k.seviye end)";
        try {
            Connection c = baglan();
            GirisKorumasi.Kilit sonuc;
            try (PreparedStatement ps = c.prepareStatement(sql("insert into S.giris_kilidi as k values (?, 1, 0, to_timestamp(0), now()) "
                    + "on conflict (ad_ozet) do update set son = now(), hata = case when " + hata + " >= ? then 0 else " + hata + " end, "
                    + "seviye = case when " + hata + " >= ? then " + seviye + " + 1 else " + seviye + " end, "
                    + "bitis = case when " + hata + " >= ? then now() + (?::int[])[least(" + seviye + " + 1, ?)] * interval '1 second' else k.bitis end "
                    + "returning hata, seviye, extract(epoch from bitis - now())"))) {
                ps.setString(1, sifre.ozet(ad, "giris"));
                ps.setInt(2, azami);
                ps.setInt(3, azami);
                ps.setInt(4, azami);
                ps.setArray(5, c.createArrayOf("int4", Arrays.stream(sureler).boxed().toArray()));
                ps.setInt(6, sureler.length);
                try (ResultSet r = ps.executeQuery()) {
                    r.next();
                    sonuc = new GirisKorumasi.Kilit(r.getInt(1), r.getInt(2), r.getDouble(3));
                }
            }
            try (Statement st = c.createStatement()) { st.executeUpdate(sql("delete from S.giris_kilidi where son < now() - interval '1 day'")); }
            c.commit();
            return sonuc;
        } catch (SQLException e) {
            throw cevir(e);
        } finally { geriAl(); }
    }

    @Override public synchronized void kilitSil(String ad) throws IOException {
        try (PreparedStatement ps = baglan().prepareStatement(sql("delete from S.giris_kilidi where ad_ozet = ?"))) {
            ps.setString(1, sifre.ozet(ad, "giris"));
            ps.executeUpdate();
            baglanti.commit();
        } catch (SQLException e) {
            throw cevir(e);
        } finally { geriAl(); }
    }

    // ======================= HATALAR =======================

    /** Teknik hatayı kullanıcıya gösterilebilir mesaja çevirir; sunucu adı, SQL ya da kişisel veri içermez. */
    private IOException cevir(SQLException e) {
        String kod = String.valueOf(e.getSQLState());
        if (kod.startsWith("23")) {
            String kural = "";
            for (Throwable t = e; t != null; t = t.getCause())   // toplu yazmada asıl hata BatchUpdateException'ın içindedir
                if (t instanceof PSQLException p && p.getServerErrorMessage() != null)
                    kural = String.valueOf(p.getServerErrorMessage().getConstraint());
            return new CakismaException(switch (kural) {
                case "kullanici_ad" -> "Bu kullanıcı adı alınmış.";
                case "kullanici_eposta" -> "Bu e-posta ile kayıtlı bir hesap var.";
                case "kullanici_tc" -> "Bu TC Kimlik No ile kayıtlı bir hesap var.";
                case "kullanici_telefon" -> "Bu telefon numarası ile kayıtlı bir hesap var.";
                case "kullanici_okul" -> "Bu okul e-postası başka bir hesapta kullanılmış.";
                case "bilet_koltuk" -> "Seçtiğiniz koltuk az önce satıldı.";
                case "bilet_ogrenci" -> "Her etkinlik için en fazla 1 öğrenci bileti alabilirsiniz.";
                default -> "Kayıt, başka bir bilgisayarda yapılan değişiklikle çakıştı.";
            });
        }
        if (baglantiHatasi(e)) kapat();
        System.err.println("[biletix] Veritabanı hatası (kod " + kod + ")");
        if (kod.startsWith("28")) return new IOException("Veritabanı kullanıcı adı ya da şifresi yanlış (ayar dosyası).");
        return new IOException(baglantiHatasi(e) ? ULASILAMADI : "Veritabanı işlemi tamamlanamadı. Lütfen tekrar deneyin.");
    }
}
