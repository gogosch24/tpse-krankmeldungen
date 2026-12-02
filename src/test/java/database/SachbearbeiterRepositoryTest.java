package database;

import model.Sachbearbeiter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests für die Sachbearbeitenden / Nutzer des Programms (Entwurf 0.5).
 * Gleiches Muster wie MitarbeiterRepositoryTest: nur fiktive Daten, Aufräumen nach jedem Test.
 */
class SachbearbeiterRepositoryTest {

    private final SachbearbeiterRepository repo = new SachbearbeiterRepository();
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

    /** Erzeugt eine fiktive Sachbearbeiterin (noch nicht gespeichert). */
    private Sachbearbeiter fakeSachbearbeiter(String vorname, String nachname, String telefon) {
        Sachbearbeiter sb = new Sachbearbeiter();
        sb.setVorname(vorname);
        sb.setNachname(nachname);
        sb.setTelefonnummer(telefon);
        return sb;
    }

    /** Speichert und merkt sich die ID für das Aufräumen in cleanup(). */
    private void speichern(Sachbearbeiter sb) throws SQLException {
        repo.save(sb);
        testIds.add(sb.getId());
    }

    private void ausgeben(String titel, Sachbearbeiter sb) {
        System.out.println("=== " + titel + " ===");
        System.out.println("ID: " + sb.getId()
                + " | Name: " + sb.getVorname() + " " + sb.getNachname()
                + " | Telefon: " + sb.getTelefonnummer());
    }

    @Test
    void testSaveUndFindById() throws SQLException {
        // 1. Arrange
        Sachbearbeiter sb = fakeSachbearbeiter("Sabine", "Schreibtisch", "06151 16-00000");

        // 2. Act
        speichern(sb);
        Sachbearbeiter geladen = repo.findById(sb.getId());
        ausgeben("testSaveUndFindById", geladen);

        // 3. Assert
        assertTrue(sb.getId() > 0, "save() muss die von H2 vergebene ID ins Objekt schreiben");
        assertEquals("Sabine", geladen.getVorname());
        assertEquals("Schreibtisch", geladen.getNachname());
        assertEquals("06151 16-00000", geladen.getTelefonnummer());
    }

    @Test
    void testFindByIdUnbekannteId() throws SQLException {
        assertNull(repo.findById(-1));
    }

    @Test
    void testUpdate() throws SQLException {
        // 1. Arrange
        Sachbearbeiter sb = fakeSachbearbeiter("Tom", "Telefon", "06151 16-11111");
        speichern(sb);

        // 2. Act: z. B. neue Durchwahl nach Büroumzug
        sb.setNachname("Telefon-Neu");
        sb.setTelefonnummer("+49 6151 16-22222");
        repo.update(sb);

        Sachbearbeiter geladen = repo.findById(sb.getId());
        ausgeben("testUpdate", geladen);

        // 3. Assert
        assertEquals("Tom", geladen.getVorname());
        assertEquals("Telefon-Neu", geladen.getNachname());
        assertEquals("+49 6151 16-22222", geladen.getTelefonnummer());
    }

    @Test
    void testFindAllSortiertNachNachnameUndVorname() throws SQLException {
        // 1. Arrange: absichtlich in "falscher" Reihenfolge speichern
        Sachbearbeiter c = fakeSachbearbeiter("Zita", "Testbuero", "111");
        Sachbearbeiter b = fakeSachbearbeiter("Arne", "Testbuero", "222");
        Sachbearbeiter a = fakeSachbearbeiter("Mara", "Testaal", "333");
        speichern(c);
        speichern(b);
        speichern(a);

        // 2. Act
        List<Integer> ids = repo.findAll().stream().map(Sachbearbeiter::getId).toList();

        // 3. Assert
        assertTrue(ids.contains(a.getId()) && ids.contains(b.getId()) && ids.contains(c.getId()));
        assertTrue(ids.indexOf(a.getId()) < ids.indexOf(b.getId()), "Testaal vor Testbuero");
        assertTrue(ids.indexOf(b.getId()) < ids.indexOf(c.getId()), "Arne vor Zita");
    }

    @Test
    void testDelete() throws SQLException {
        Sachbearbeiter sb = fakeSachbearbeiter("Uwe", "Weg", "06151 16-33333");
        speichern(sb);
        assertNotNull(repo.findById(sb.getId()));

        repo.delete(sb.getId());

        assertNull(repo.findById(sb.getId()));
    }
}
