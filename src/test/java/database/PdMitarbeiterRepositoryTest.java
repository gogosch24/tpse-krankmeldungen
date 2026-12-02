package database;

import model.Mitarbeiter;
import model.PD_Mitarbeiter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests für die Stammdaten des Personaldezernats (Entwurf 1.3.2 "Dezernat").
 * Gleiches Muster wie MitarbeiterRepositoryTest: nur fiktive Daten, im Test angelegte
 * Datensätze werden nach jedem Test wieder gelöscht.
 */
class PdMitarbeiterRepositoryTest {

    private final PdMitarbeiterRepository repo = new PdMitarbeiterRepository();
    private final List<Integer> testIds = new ArrayList<>();

    @BeforeAll
    static void initDb() {
        // Stellt sicher, dass die Tabellen existieren
        DatabaseManager.initDatabase();
    }

    @AfterEach
    void cleanup() throws SQLException {
        // Räumt nach dem Test nur die im Test angelegten Datensätze wieder auf
        for (int id : testIds) {
            repo.delete(id);
        }
        testIds.clear();
    }

    // ------------------------------------------------------------------
    // Fake-Daten (nur fiktive Personen – niemals echte Daten verwenden!)
    // ------------------------------------------------------------------

    /** Erzeugt eine fiktive Person aus dem Personaldezernat (noch nicht gespeichert). */
    private PD_Mitarbeiter fakePd(String vorname, String nachname, boolean angestellte, boolean beamte) {
        PD_Mitarbeiter pd = new PD_Mitarbeiter();
        pd.setVorname(vorname);
        pd.setNachname(nachname);
        pd.setAnrede("Frau");
        pd.setEmail(vorname.toLowerCase() + "." + nachname.toLowerCase() + "@example.org");
        pd.setZustaendigkeitAngestellter(angestellte);
        pd.setZustaendigkeitBeamte(beamte);
        return pd;
    }

    /** Speichert die Person und merkt sich die ID für das Aufräumen in cleanup(). */
    private void speichern(PD_Mitarbeiter pd) throws SQLException {
        repo.save(pd);
        testIds.add(pd.getId());
    }

    /** Fiktiver Mitarbeiter mit Status – wird für findZustaendigeFuer() NICHT gespeichert. */
    private Mitarbeiter fakeMitarbeiterMitStatus(boolean azubi, boolean beschaeftigter, boolean beamter) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname("Max");
        m.setNachname("Mustermann");
        m.setAzubi(azubi);
        m.setBeschaeftigter(beschaeftigter);
        m.setBeamter(beamter);
        return m;
    }

    private void ausgeben(String titel, List<PD_Mitarbeiter> liste) {
        System.out.println("=== " + titel + " ===");
        for (PD_Mitarbeiter pd : liste) {
            System.out.println(
                    "ID: " + pd.getId()
                            + " | Anrede: " + pd.getAnrede()
                            + " | Name: " + pd.getVorname() + " " + pd.getNachname()
                            + " | E-Mail: " + pd.getEmail()
                            + " | Angestellte: " + pd.getZustaendigkeitAngestellter()
                            + " | Beamte: " + pd.getZustaendigkeitBeamte()
            );
        }
    }

    // ------------------------------------------------------------------
    // save() / findById()  –  1.3.2.1 "neu anlegen"
    // ------------------------------------------------------------------

    @Test
    void testSaveUndFindById() throws SQLException {
        // 1. Arrange
        PD_Mitarbeiter pd = fakePd("Petra", "Personal", true, false);

        // 2. Act
        speichern(pd);
        PD_Mitarbeiter geladen = repo.findById(pd.getId());
        ausgeben("testSaveUndFindById", List.of(geladen));

        // 3. Assert
        assertTrue(pd.getId() > 0, "save() muss die von H2 vergebene ID ins Objekt schreiben");
        assertEquals("Petra", geladen.getVorname());
        assertEquals("Personal", geladen.getNachname());
        assertEquals("Frau", geladen.getAnrede());
        assertEquals("petra.personal@example.org", geladen.getEmail());
        assertTrue(geladen.getZustaendigkeitAngestellter());
        assertFalse(geladen.getZustaendigkeitBeamte());
    }

    @Test
    void testFindByIdUnbekannteId() throws SQLException {
        assertNull(repo.findById(-1));
    }

    @Test
    void testSaveOhneZustaendigkeitWirdFalse() throws SQLException {
        // Nicht gesetzte (null) Zuständigkeiten werden als FALSE gespeichert
        PD_Mitarbeiter pd = new PD_Mitarbeiter();
        pd.setVorname("Nina");
        pd.setNachname("Nullwert");
        speichern(pd);

        PD_Mitarbeiter geladen = repo.findById(pd.getId());
        assertFalse(geladen.getZustaendigkeitAngestellter());
        assertFalse(geladen.getZustaendigkeitBeamte());
        assertNull(geladen.getEmail());
        assertNull(geladen.getAnrede());
    }

    // ------------------------------------------------------------------
    // update()  –  1.3.2.2 "bearbeiten"
    // ------------------------------------------------------------------

    @Test
    void testUpdate() throws SQLException {
        // 1. Arrange
        PD_Mitarbeiter pd = fakePd("Paul", "Vertretung", true, false);
        speichern(pd);

        // 2. Act: z. B. Vertretung während Urlaub – E-Mail und Zuständigkeit ändern
        pd.setNachname("Vertretung-Neu");
        pd.setAnrede("Herrn");
        pd.setEmail("vertretung@example.org");
        pd.setZustaendigkeitAngestellter(false);
        pd.setZustaendigkeitBeamte(true);
        repo.update(pd);

        PD_Mitarbeiter geladen = repo.findById(pd.getId());
        ausgeben("testUpdate", List.of(geladen));

        // 3. Assert
        assertEquals("Paul", geladen.getVorname());
        assertEquals("Vertretung-Neu", geladen.getNachname());
        assertEquals("Herrn", geladen.getAnrede());
        assertEquals("vertretung@example.org", geladen.getEmail());
        assertFalse(geladen.getZustaendigkeitAngestellter());
        assertTrue(geladen.getZustaendigkeitBeamte());
    }

    // ------------------------------------------------------------------
    // findAll()  –  1.3.2.3 "Übersicht"
    // ------------------------------------------------------------------

    @Test
    void testFindAllSortiertNachNachnameUndVorname() throws SQLException {
        // 1. Arrange: absichtlich in "falscher" Reihenfolge speichern
        PD_Mitarbeiter c = fakePd("Zora", "Testdezernat", true, false);
        PD_Mitarbeiter b = fakePd("Albert", "Testdezernat", true, false);
        PD_Mitarbeiter a = fakePd("Mia", "Testaal", false, true);
        speichern(c);
        speichern(b);
        speichern(a);

        // 2. Act
        List<PD_Mitarbeiter> liste = repo.findAll();
        ausgeben("testFindAllSortiertNachNachnameUndVorname", liste);
        List<Integer> ids = liste.stream().map(PD_Mitarbeiter::getId).toList();

        // 3. Assert
        assertTrue(ids.contains(a.getId()) && ids.contains(b.getId()) && ids.contains(c.getId()));
        assertTrue(ids.indexOf(a.getId()) < ids.indexOf(b.getId()), "Testaal vor Testdezernat");
        assertTrue(ids.indexOf(b.getId()) < ids.indexOf(c.getId()), "Albert vor Zora");
    }

    // ------------------------------------------------------------------
    // delete()
    // ------------------------------------------------------------------

    @Test
    void testDelete() throws SQLException {
        PD_Mitarbeiter pd = fakePd("Lena", "Loeschen", true, true);
        speichern(pd);
        assertNotNull(repo.findById(pd.getId()));

        repo.delete(pd.getId());

        assertNull(repo.findById(pd.getId()));
    }

    // ------------------------------------------------------------------
    // findZustaendigeFuer()  –  Empfänger je nach Status des Mitarbeiters
    // ------------------------------------------------------------------

    @Test
    void testFindZustaendigeFuer() throws SQLException {
        // 1. Arrange: eine Person je Zuständigkeit + eine für beide
        PD_Mitarbeiter nurAngestellte = fakePd("Sandra", "Fakeangestellt", true, false);
        PD_Mitarbeiter nurBeamte = fakePd("Kathrin", "Fakebeamt", false, true);
        PD_Mitarbeiter beide = fakePd("Bea", "Fakebeides", true, true);
        PD_Mitarbeiter keine = fakePd("Kai", "Fakekeine", false, false);
        speichern(nurAngestellte);
        speichern(nurBeamte);
        speichern(beide);
        speichern(keine);

        // 2. Act
        List<Integer> fuerBeamten = ids(repo.findZustaendigeFuer(fakeMitarbeiterMitStatus(false, false, true)));
        List<Integer> fuerBeschaeftigte = ids(repo.findZustaendigeFuer(fakeMitarbeiterMitStatus(false, true, false)));
        List<Integer> fuerAzubi = ids(repo.findZustaendigeFuer(fakeMitarbeiterMitStatus(true, false, false)));
        ausgeben("testFindZustaendigeFuer (Beamter)",
                repo.findZustaendigeFuer(fakeMitarbeiterMitStatus(false, false, true)));

        // 3a. Assert: Beamte → nur Zuständigkeit Beamte
        assertTrue(fuerBeamten.contains(nurBeamte.getId()));
        assertTrue(fuerBeamten.contains(beide.getId()));
        assertFalse(fuerBeamten.contains(nurAngestellte.getId()));
        assertFalse(fuerBeamten.contains(keine.getId()));

        // 3b. Assert: Beschäftigte → Zuständigkeit Angestellte
        assertTrue(fuerBeschaeftigte.contains(nurAngestellte.getId()));
        assertTrue(fuerBeschaeftigte.contains(beide.getId()));
        assertFalse(fuerBeschaeftigte.contains(nurBeamte.getId()));
        assertFalse(fuerBeschaeftigte.contains(keine.getId()));

        // 3c. Assert: Azubis werden wie Beschäftigte behandelt
        assertEquals(fuerBeschaeftigte, fuerAzubi);
    }

    private List<Integer> ids(List<PD_Mitarbeiter> liste) {
        return liste.stream().map(PD_Mitarbeiter::getId).toList();
    }
}
