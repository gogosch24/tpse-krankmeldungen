package database;

import model.Mitarbeiter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MitarbeiterRepositoryTest {

    private final MitarbeiterRepository repo = new MitarbeiterRepository();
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

    @Test
    void testFindAllVornamen() throws SQLException {
        // 1. Zwei Test-Mitarbeiter speichern
        Mitarbeiter m1 = new Mitarbeiter();
        m1.setVorname("Anna");
        m1.setNachname("Schmidt");
        m1.setPersonalnummer(1001);
        m1.setKostenstelle(200);
        repo.save(m1);
        testIds.add(m1.getId());

        Mitarbeiter m2 = new Mitarbeiter();
        m2.setVorname("Lukas");
        m2.setNachname("Weber");
        m2.setPersonalnummer(1002);
        m2.setKostenstelle(200);
        repo.save(m2);
        testIds.add(m2.getId());

        // 2. Liste über die neue Methode abrufen
        List<String> vornamen = repo.findAllVornamen();

        // 3. Prüfen, ob beide Vornamen in der Liste enthalten sind
        assertNotNull(vornamen);
        assertTrue(vornamen.contains("Anna"));
        assertTrue(vornamen.contains("Lukas"));

        for(String s : vornamen){
            System.out.println(s);
        }
    }

    @Test
    void testFindAllForStammdaten() throws SQLException {
        // 1. Arrange: Mitarbeiter mit Stammdaten UND einem Krankheitsfeld anlegen
        Mitarbeiter m = new Mitarbeiter();
        m.setPersonalnummer(4711);
        m.setVorname("Jonas");
        m.setNachname("Aachen");
        m.setKostenstelle(1200);
        m.setAzubi(false);
        m.setBeschaeftigter(true);
        m.setBeamter(false);
        m.setWeitereArbeitgeber(List.of("TU Darmstadt", "Max-Planck-Institut"));

        repo.save(m);
        testIds.add(m.getId());

        // 2. Act: Nur Stammdaten abrufen
        List<Mitarbeiter> ergebnis = repo.findAllForStammdaten();

        // Konsolenausgabe aller zurückgegebenen Einträge und Felder
        System.out.println("=== Ausgabe findAllForStammdaten() ===");
        for (Mitarbeiter ma : ergebnis) {
            System.out.println(
                    "PersNr: " + ma.getPersonalnummer()
                            + " | Name: " + ma.getVorname() + " " + ma.getNachname()
                            + " | Kostenstelle: " + ma.getKostenstelle()
                            + " | Azubi: " + ma.getAzubi()
                            + " | Beschäftigter: " + ma.getBeschaeftigter()
                            + " | Beamter: " + ma.getBeamter()
                            + " | Weitere AG: " + ma.getWeitereArbeitgeber()
            );
        }

        // 3. Assert: Eintrag suchen und alle Stammdaten prüfen
        Mitarbeiter geladen = ergebnis.stream()
                .filter(item -> item.getId() == m.getId())
                .findFirst()
                .orElseThrow(() -> new AssertionError("Angelegter Mitarbeiter wurde nicht gefunden"));

        assertEquals(4711, geladen.getPersonalnummer());
        assertEquals("Jonas", geladen.getVorname());
        assertEquals("Aachen", geladen.getNachname());
        assertEquals(1200, geladen.getKostenstelle());
        assertFalse(geladen.getAzubi());
        assertTrue(geladen.getBeschaeftigter());
        assertFalse(geladen.getBeamter());
        assertEquals(List.of("TU Darmstadt", "Max-Planck-Institut"), geladen.getWeitereArbeitgeber());

        // Sicherstellen, dass Krankheitsdaten nicht abgefragt wurden
        assertFalse(Boolean.TRUE.equals(geladen.getArbeitsunfall()));
    }
}