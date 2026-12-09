package database;

import org.h2.jdbcx.JdbcConnectionPool;
import org.h2.tools.Server;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseManager {

    private static final String DB_URL = "jdbc:h2:./data/krankmeldungen;AUTO_SERVER=TRUE";
    private static final String USER = "sa";
    private static final String PASSWORD = "";

    // Verbindungspool: hält die Datenbank offen, solange das Programm läuft.
    // Ohne Pool schließt H2 die Datenbank nach JEDEM Zugriff komplett (inkl. Aufräumen der Datei)
    // und öffnet sie beim nächsten Zugriff neu – das kostet pro Zugriff ca. 0,2 Sekunden.
    private static JdbcConnectionPool pool;
    private static Server webServer;

    /**
     * Liefert eine Verbindung aus dem Pool. Wie bisher mit try-with-resources verwenden:
     * close() gibt die Verbindung nur an den Pool zurück, die Datenbank bleibt offen.
     */
    public static synchronized Connection getConnection() throws SQLException {
        if (pool == null) {
            pool = JdbcConnectionPool.create(DB_URL, USER, PASSWORD);
        }
        return pool.getConnection();
    }

    /**
     * Beim Beenden des Programms aufrufen: stoppt die Webkonsole und schließt die Datenbank sauber.
     * Danach öffnet getConnection() bei Bedarf wieder einen neuen Pool.
     */
    public static synchronized void shutdown() {
        if (webServer != null) {
            webServer.stop();
            webServer = null;
        }
        if (pool != null) {
            pool.dispose();
            pool = null;
        }
    }

    public static void initDatabase() {
        String sqlMitarbeiter = """
            CREATE TABLE IF NOT EXISTS mitarbeiter (
                id INT AUTO_INCREMENT PRIMARY KEY,
                vorname VARCHAR(100) NOT NULL,
                nachname VARCHAR(100) NOT NULL,
                personalnummer INT,
                kostenstelle INT,
                azubi BOOLEAN DEFAULT FALSE,
                beschaeftigter BOOLEAN DEFAULT FALSE,
                beamter BOOLEAN DEFAULT FALSE,
                weitere_arbeitgeber VARCHAR(500),
                weitere_arbeitgeber_emails VARCHAR(1000),
                zuletzt_gearbeitet TIMESTAMP,
                tag_wiederaufnahme TIMESTAMP,
                arbeitsunfaehig_ohne_au_von DATE,
                arbeitsunfaehig_ohne_au_bis DATE,
                arbeitsunfaehig_mit_au_von DATE,
                arbeitsunfaehig_mit_au_bis DATE,
                eigenverschulden BOOLEAN DEFAULT FALSE,
                arbeitsunfall BOOLEAN DEFAULT FALSE,
                durch_dritte_verursacht BOOLEAN DEFAULT FALSE,
                bemerkung VARCHAR(500)
            );
            """;

        String sqlMeldung = """
            CREATE TABLE IF NOT EXISTS meldung (
                mitarbeiter_id INT PRIMARY KEY,
                typ VARCHAR(30) NOT NULL,
                sachbearbeiter VARCHAR(500),
                attesttyp BOOLEAN,
                attest_datei VARCHAR(500),
                pdf_krankmeldungsvorlage_mit_attest VARCHAR(500),
                pdf_gesundmeldungsvorlage_mit_attest VARCHAR(500),
                pdf_krank_und_gesundmeldungsvorlage_ohne_attest VARCHAR(500),
                FOREIGN KEY (mitarbeiter_id) REFERENCES mitarbeiter(id) ON DELETE CASCADE
            );
            """;

        String sqlSachbearbeiter = """
            CREATE TABLE IF NOT EXISTS sachbearbeiter (
                id INT AUTO_INCREMENT PRIMARY KEY,
                vorname VARCHAR(100) NOT NULL,
                nachname VARCHAR(100) NOT NULL,
                telefonnummer VARCHAR(50)
            );
            """;

        String sqlPdMitarbeiter = """
            CREATE TABLE IF NOT EXISTS pd_mitarbeiter (
                id INT AUTO_INCREMENT PRIMARY KEY,
                vorname VARCHAR(100) NOT NULL,
                nachname VARCHAR(100) NOT NULL,
                anrede VARCHAR(10),
                email VARCHAR(150),
                zustaendigkeit_angestellter BOOLEAN DEFAULT FALSE,
                zustaendigkeit_beamte BOOLEAN DEFAULT FALSE
            );
            """;

        // Alle PDF-Dateien, die zu einer Meldung erzeugt wurden – damit sie mit der Meldung gelöscht werden
        // können (Löschfrist). Eigene Tabelle, weil die Meldung beim Wechsel zur Gesundmeldung überschrieben wird.
        String sqlMeldungDatei = """
            CREATE TABLE IF NOT EXISTS meldung_datei (
                id INT AUTO_INCREMENT PRIMARY KEY,
                mitarbeiter_id INT NOT NULL,
                pfad VARCHAR(1000) NOT NULL,
                erstellt TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                UNIQUE (mitarbeiter_id, pfad),
                FOREIGN KEY (mitarbeiter_id) REFERENCES mitarbeiter(id) ON DELETE CASCADE
            );
            """;

        String sqlEinstellungen = """
            CREATE TABLE IF NOT EXISTS einstellungen (
                id INT PRIMARY KEY,
                speicherort VARCHAR(500),
                mail_vorlage VARCHAR(2000),
                meldende_stelle VARCHAR(200),
                loeschfrist_tage INT,
                standard_pd_angestellte INT,
                standard_pd_beamte INT
            );
            """;

        // Migration: CREATE TABLE IF NOT EXISTS ändert bereits vorhandene Tabellen nicht.
        // Damit ältere Datenbankdateien die neuen Spalten auch bekommen, werden sie hier
        // nachträglich ergänzt (IF NOT EXISTS → bei neuen Datenbanken passiert nichts).
        String[] sqlMigrationen = {
            "ALTER TABLE mitarbeiter ADD COLUMN IF NOT EXISTS weitere_arbeitgeber_emails VARCHAR(1000)",
            "ALTER TABLE sachbearbeiter ADD COLUMN IF NOT EXISTS telefonnummer VARCHAR(50)",
            "ALTER TABLE pd_mitarbeiter ADD COLUMN IF NOT EXISTS anrede VARCHAR(10)",
            "ALTER TABLE einstellungen ADD COLUMN IF NOT EXISTS meldende_stelle VARCHAR(200)",
            "ALTER TABLE einstellungen ADD COLUMN IF NOT EXISTS loeschfrist_tage INT",
            "ALTER TABLE einstellungen ADD COLUMN IF NOT EXISTS standard_pd_angestellte INT",
            "ALTER TABLE einstellungen ADD COLUMN IF NOT EXISTS standard_pd_beamte INT"
        };

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {

            stmt.execute(sqlMitarbeiter);
            stmt.execute(sqlMeldung);
            stmt.execute(sqlSachbearbeiter);
            stmt.execute(sqlPdMitarbeiter);
            stmt.execute(sqlEinstellungen);
            stmt.execute(sqlMeldungDatei);
            for (String migration : sqlMigrationen) {
                stmt.execute(migration);
            }

            // Webkonsole nur einmal pro Programmlauf starten – ein zweiter Aufruf von initDatabase()
            // (z. B. aus mehreren Testklassen) würde sonst mit "Port 8082 belegt" fehlschlagen
            // "-webDaemon": Die Webkonsole läuft als Hintergrund-Thread und hält das Programm nicht am Leben,
            // wenn das Fenster geschlossen wird (sonst bleibt der Prozess unsichtbar weiter aktiv).
            if (webServer == null) {
                try {
                    webServer = Server.createWebServer("-web", "-webPort", "8082", "-webDaemon").start();
                } catch (SQLException e) {
                    // Die Webkonsole ist nur ein Entwicklungswerkzeug – ohne sie läuft das Programm normal weiter
                    System.err.println("H2-Webkonsole nicht gestartet (Port 8082 belegt?): " + e.getMessage());
                }
            }

            System.out.println("H2-Datenbank passend zum UML-Modell initialisiert (http://localhost:8082).");

        } catch (SQLException e) {
            System.err.println("Fehler beim Initialisieren der Datenbank: " + e.getMessage());
            e.printStackTrace();
        }
    }
}