package database;

import model.Einstellungen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests für die globalen Einstellungen (Entwurf 0.0).
 * Die Tabelle hat genau einen Datensatz (ID 1). Damit echte Einstellungen nicht verloren gehen,
 * werden sie vor jedem Test gesichert und danach wiederhergestellt.
 */
class EinstellungenRepositoryTest {

    private final EinstellungenRepository repo = new EinstellungenRepository();
    private Einstellungen gesichert;

    @BeforeAll
    static void initDb() {
        // Stellt sicher, dass die Tabellen existieren
        DatabaseManager.initDatabase();
    }

    @BeforeEach
    void sichern() throws SQLException {
        gesichert = repo.load();
    }

    @AfterEach
    void wiederherstellen() throws SQLException {
        repo.save(gesichert);
    }

    /** Fiktive Einstellungen. */
    private Einstellungen fakeEinstellungen() {
        Einstellungen e = new Einstellungen();
        e.setSpeicherort(Path.of("fake-laufwerk", "Krankmeldungen"));
        e.setMailVorlage("Liebe {Anrede} {Nachname},\n\nbeigefügt erhalten Sie o.g. Meldung.");
        e.setMeldendeStelle("Dezernat I");
        return e;
    }

    @Test
    void testSaveUndLoad() throws SQLException {
        // 1. Arrange + 2. Act
        repo.save(fakeEinstellungen());
        Einstellungen geladen = repo.load();

        System.out.println("=== testSaveUndLoad ===");
        System.out.println("Speicherort: " + geladen.getSpeicherort()
                + " | Meldende Stelle: " + geladen.getMeldendeStelle()
                + " | Mail-Vorlage: " + geladen.getMailVorlage().replace("\n", "\\n"));

        // 3. Assert
        assertEquals(Path.of("fake-laufwerk", "Krankmeldungen"), geladen.getSpeicherort());
        assertEquals("Liebe {Anrede} {Nachname},\n\nbeigefügt erhalten Sie o.g. Meldung.", geladen.getMailVorlage());
        assertEquals("Dezernat I", geladen.getMeldendeStelle());
    }

    @Test
    void testSaveUeberschreibtStattNeuAnzulegen() throws SQLException {
        // Zweimal speichern → es bleibt bei einem Datensatz, der zweite Stand gewinnt
        repo.save(fakeEinstellungen());

        Einstellungen neu = fakeEinstellungen();
        neu.setMeldendeStelle("Dezernat II");
        neu.setSpeicherort(null);
        repo.save(neu);

        Einstellungen geladen = repo.load();
        assertEquals("Dezernat II", geladen.getMeldendeStelle());
        assertNull(geladen.getSpeicherort());
        assertEquals(1, anzahlZeilen());
    }

    private int anzahlZeilen() throws SQLException {
        try (var conn = DatabaseManager.getConnection();
             var stmt = conn.createStatement();
             var rs = stmt.executeQuery("SELECT COUNT(*) FROM einstellungen")) {
            rs.next();
            return rs.getInt(1);
        }
    }
}
