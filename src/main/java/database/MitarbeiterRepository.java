package database;

import model.Mitarbeiter;

import java.sql.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Verwaltet alle Datenbankzugriffe (Speichern, Lesen, Ändern, Löschen)
 * für die Tabelle "mitarbeiter".
 */
public class MitarbeiterRepository {

    /**
     * Speichert einen neuen Mitarbeiter in der Datenbank und schreibt die
     * von H2 automatisch vergebene ID direkt in das Java-Objekt zurück.
     */
    public void save(Mitarbeiter m) throws SQLException {
        // Fragezeichen (?) sind Platzhalter, die sicher gegen SQL-Injection befüllt werden
        String sql = """
            INSERT INTO mitarbeiter (
                vorname, nachname, personalnummer, kostenstelle,
                azubi, beschaeftigter, beamter, weitere_arbeitgeber, weitere_arbeitgeber_emails,
                zuletzt_gearbeitet, tag_wiederaufnahme,
                arbeitsunfaehig_ohne_au_von, arbeitsunfaehig_ohne_au_bis,
                arbeitsunfaehig_mit_au_von, arbeitsunfaehig_mit_au_bis,
                eigenverschulden, arbeitsunfall, durch_dritte_verursacht, bemerkung
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

        // try-with-resources schließt Verbindung und Statement am Ende automatisch
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            fillStatement(stmt, m);
            stmt.executeUpdate(); // Führt das INSERT in der Datenbank aus

            // Die von H2 erzeugte AUTO_INCREMENT-ID auslesen und dem Objekt zuweisen
            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (keys.next()) {
                    m.setId(keys.getInt(1));
                }
            }
        }
    }

    /**
     * Aktualisiert alle Daten eines bereits vorhandenen Mitarbeiters anhand seiner ID.
     */
    public void update(Mitarbeiter m) throws SQLException {
        String sql = """
            UPDATE mitarbeiter SET
                vorname = ?, nachname = ?, personalnummer = ?, kostenstelle = ?,
                azubi = ?, beschaeftigter = ?, beamter = ?, weitere_arbeitgeber = ?,
                weitere_arbeitgeber_emails = ?,
                zuletzt_gearbeitet = ?, tag_wiederaufnahme = ?,
                arbeitsunfaehig_ohne_au_von = ?, arbeitsunfaehig_ohne_au_bis = ?,
                arbeitsunfaehig_mit_au_von = ?, arbeitsunfaehig_mit_au_bis = ?,
                eigenverschulden = ?, arbeitsunfall = ?, durch_dritte_verursacht = ?, bemerkung = ?
            WHERE id = ?
            """;

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            fillStatement(stmt, m);
            // Das 20. Fragezeichen gehört zur WHERE-Bedingung (welche Zeile geändert wird)
            stmt.setInt(20, m.getId());
            stmt.executeUpdate();
        }
    }

    /**
     * Lädt alle gespeicherten Mitarbeitenden alphabetisch sortiert aus der Datenbank.
     */
    public List<Mitarbeiter> findAll() throws SQLException {
        List<Mitarbeiter> liste = new ArrayList<>();
        String sql = "SELECT * FROM mitarbeiter ORDER BY nachname, vorname";

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            // Zeile für Zeile durch das Ergebnis wandern und in Java-Objekte umwandeln
            while (rs.next()) {
                liste.add(mapRow(rs));
            }
        }
        return liste;
    }

    /**
     * Sucht genau einen Mitarbeiter anhand seiner Datenbank-ID.
     * Gibt null zurück, falls kein Eintrag gefunden wurde.
     */
    public Mitarbeiter findById(int id) throws SQLException {
        String sql = "SELECT * FROM mitarbeiter WHERE id = ?";

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    /**
     * Setzt nach dem Löschen einer Meldung nur die krankheitsbezogenen Felder zurück.
     * Dauerhafte Stammdaten (Name, Personalnummer, Status, Bemerkung) bleiben erhalten.
     */
    public void resetKrankheitsdaten(int mitarbeiterId) throws SQLException {
        String sql = """
            UPDATE mitarbeiter SET
                zuletzt_gearbeitet = NULL,
                tag_wiederaufnahme = NULL,
                arbeitsunfaehig_ohne_au_von = NULL,
                arbeitsunfaehig_ohne_au_bis = NULL,
                arbeitsunfaehig_mit_au_von = NULL,
                arbeitsunfaehig_mit_au_bis = NULL,
                eigenverschulden = FALSE,
                arbeitsunfall = FALSE,
                durch_dritte_verursacht = FALSE
            WHERE id = ?
            """;

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, mitarbeiterId);
            stmt.executeUpdate();
        }
    }

    /**
     * Löscht einen Mitarbeiter komplett aus der Datenbank.
     * Durch "ON DELETE CASCADE" wird eine eventuelle Meldung automatisch mitgelöscht.
     */
    public void delete(int id) throws SQLException {
        String sql = "DELETE FROM mitarbeiter WHERE id = ?";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, id);
            stmt.executeUpdate();
        }
    }

    /**
     * Hilfsmethode: Überträgt die Java-Attribute eines Mitarbeiter-Objekts
     * in die SQL-Platzhalter (1 bis 19) und wandelt Java-Typen in SQL-Typen um.
     */
    private void fillStatement(PreparedStatement stmt, Mitarbeiter m) throws SQLException {
        // Platzhalter 1 bis 9 sind die Stammdaten (gleiche Reihenfolge wie bei updateStammdaten)
        fillStammdaten(stmt, m);

        // LocalDateTime und LocalDate in SQL-Zeitstempel bzw. SQL-Datum umwandeln (falls gesetzt)
        stmt.setTimestamp(10, m.getZuletztGearbeitet() != null ? Timestamp.valueOf(m.getZuletztGearbeitet()) : null);
        stmt.setTimestamp(11, m.getTagWiederaufnahme() != null ? Timestamp.valueOf(m.getTagWiederaufnahme()) : null);
        stmt.setDate(12, m.getArbeitsunfaehigOhneAuVon() != null ? Date.valueOf(m.getArbeitsunfaehigOhneAuVon()) : null);
        stmt.setDate(13, m.getArbeitsunfaehigOhneAuBis() != null ? Date.valueOf(m.getArbeitsunfaehigOhneAuBis()) : null);
        stmt.setDate(14, m.getArbeitsunfaehigMitAuVon() != null ? Date.valueOf(m.getArbeitsunfaehigMitAuVon()) : null);
        stmt.setDate(15, m.getArbeitsunfaehigMitAuBis() != null ? Date.valueOf(m.getArbeitsunfaehigMitAuBis()) : null);

        stmt.setBoolean(16, Boolean.TRUE.equals(m.getEigenverschulden()));
        stmt.setBoolean(17, Boolean.TRUE.equals(m.getArbeitsunfall()));
        stmt.setBoolean(18, Boolean.TRUE.equals(m.getDurchDritteVerursacht()));
        stmt.setString(19, m.getBemerkung());
    }

    /**
     * Hilfsmethode: Baut aus einer gelesenen Datenbankzeile (ResultSet)
     * wieder ein vollständiges Java-Mitarbeiter-Objekt zusammen.
     */
    private Mitarbeiter mapRow(ResultSet rs) throws SQLException {
        // Erst die Stammdaten, danach die krankheitsbezogenen Felder
        Mitarbeiter m = mapStammdaten(rs);

        // SQL-Datumswerte nur dann in LocalDate/LocalDateTime umwandeln, wenn sie nicht NULL sind
        Timestamp zg = rs.getTimestamp("zuletzt_gearbeitet");
        if (zg != null) m.setZuletztGearbeitet(zg.toLocalDateTime());

        Timestamp tw = rs.getTimestamp("tag_wiederaufnahme");
        if (tw != null) m.setTagWiederaufnahme(tw.toLocalDateTime());

        Date ohneVon = rs.getDate("arbeitsunfaehig_ohne_au_von");
        if (ohneVon != null) m.setArbeitsunfaehigOhneAuVon(ohneVon.toLocalDate());

        Date ohneBis = rs.getDate("arbeitsunfaehig_ohne_au_bis");
        if (ohneBis != null) m.setArbeitsunfaehigOhneAuBis(ohneBis.toLocalDate());

        Date mitVon = rs.getDate("arbeitsunfaehig_mit_au_von");
        if (mitVon != null) m.setArbeitsunfaehigMitAuVon(mitVon.toLocalDate());

        Date mitBis = rs.getDate("arbeitsunfaehig_mit_au_bis");
        if (mitBis != null) m.setArbeitsunfaehigMitAuBis(mitBis.toLocalDate());

        m.setEigenverschulden(rs.getBoolean("eigenverschulden"));
        m.setArbeitsunfall(rs.getBoolean("arbeitsunfall"));
        m.setDurchDritteVerursacht(rs.getBoolean("durch_dritte_verursacht"));
        m.setBemerkung(rs.getString("bemerkung"));
        return m;
    }

    /**
     * Gibt eine Liste aller gespeicherten Vornamen zurück.
     */
    public List<String> findAllVornamen() throws SQLException {
        return findAll().stream()
                .map(Mitarbeiter::getVorname)
                .toList();
    }

    /**
     * Lädt alle Mitarbeitenden nur mit ihren Stammdaten (Übersicht 1.3.1.3 und Auswahl-Dropdowns).
     * Krankheitsdaten werden bewusst nicht abgefragt.
     */
    public List<Mitarbeiter> findAllForStammdaten() throws SQLException {
        List<Mitarbeiter> liste = new ArrayList<>();
        String sql = """
            SELECT id, personalnummer, vorname, nachname, kostenstelle,
                   azubi, beschaeftigter, beamter, weitere_arbeitgeber, weitere_arbeitgeber_emails
            FROM mitarbeiter
            ORDER BY nachname, vorname
            """;

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                liste.add(mapStammdaten(rs));
            }
        }
        return liste;
    }

    // ------------------------------------------------------------------
    // Stammdaten (Entwurf 1.3.1: neu anlegen / bearbeiten / Übersicht)
    // ------------------------------------------------------------------

    /**
     * Lädt nur die Stammdaten eines Mitarbeiters (für die Maske "bearbeiten", 1.3.1.2).
     * Krankheitsdaten werden bewusst nicht abgefragt.
     * Gibt null zurück, falls kein Eintrag gefunden wurde.
     */
    public Mitarbeiter findStammdatenById(int id) throws SQLException {
        String sql = """
            SELECT id, personalnummer, vorname, nachname, kostenstelle,
                   azubi, beschaeftigter, beamter, weitere_arbeitgeber, weitere_arbeitgeber_emails
            FROM mitarbeiter
            WHERE id = ?
            """;

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return mapStammdaten(rs);
                }
            }
        }
        return null;
    }

    /**
     * Ändert NUR die Stammdaten eines Mitarbeiters (Maske "bearbeiten", 1.3.1.2).
     * Krankheitsdaten einer laufenden Meldung (Zeiträume, Arbeitsunfall, ...) und die
     * Bemerkung bleiben unverändert. Deshalb diese Methode statt update() verwenden,
     * wenn der Mitarbeiter über findAllForStammdaten() / findStammdatenById() geladen wurde –
     * update() würde die dort nicht geladenen Krankheitsfelder mit leeren Werten überschreiben.
     */
    public void updateStammdaten(Mitarbeiter m) throws SQLException {
        String sql = """
            UPDATE mitarbeiter SET
                vorname = ?, nachname = ?, personalnummer = ?, kostenstelle = ?,
                azubi = ?, beschaeftigter = ?, beamter = ?, weitere_arbeitgeber = ?,
                weitere_arbeitgeber_emails = ?
            WHERE id = ?
            """;

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            fillStammdaten(stmt, m);
            // Das 10. Fragezeichen gehört zur WHERE-Bedingung (welche Zeile geändert wird)
            stmt.setInt(10, m.getId());
            stmt.executeUpdate();
        }
    }

    /**
     * Prüft, ob eine Personalnummer bereits vergeben ist (z. B. vor dem Speichern in 1.3.1.1 / 1.3.1.2).
     * Die Tabelle hat keinen UNIQUE-Constraint, deshalb muss die Oberfläche das vorher prüfen.
     *
     * @param personalnummer zu prüfende Personalnummer
     * @param ausserId       ID des Mitarbeiters, der gerade bearbeitet wird (wird ignoriert).
     *                       Beim Neuanlegen 0 übergeben, da H2 IDs ab 1 vergibt.
     */
    public boolean existsPersonalnummer(int personalnummer, int ausserId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM mitarbeiter WHERE personalnummer = ? AND id <> ?";

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, personalnummer);
            stmt.setInt(2, ausserId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    /**
     * Hilfsmethode: Überträgt nur die Stammdaten in die SQL-Platzhalter 1 bis 9.
     * Wird von save(), update() und updateStammdaten() gemeinsam genutzt.
     */
    private void fillStammdaten(PreparedStatement stmt, Mitarbeiter m) throws SQLException {
        stmt.setString(1, m.getVorname());
        stmt.setString(2, m.getNachname());
        stmt.setInt(3, m.getPersonalnummer());
        stmt.setInt(4, m.getKostenstelle());

        // Boolean.TRUE.equals(...) verhindert NullPointerExceptions, falls ein Boolean null ist
        stmt.setBoolean(5, Boolean.TRUE.equals(m.getAzubi()));
        stmt.setBoolean(6, Boolean.TRUE.equals(m.getBeschaeftigter()));
        stmt.setBoolean(7, Boolean.TRUE.equals(m.getBeamter()));

        // Listen (Arbeitgeber und deren E-Mails) mit Semikolon zu je einem Text verbinden
        stmt.setString(8, listeZuText(m.getWeitereArbeitgeber()));
        stmt.setString(9, listeZuText(m.getWeitereArbeitgeberEmails()));
    }

    /** Verbindet eine Liste mit ";" zu einem Text; leere Liste oder null → NULL in der Datenbank. */
    private String listeZuText(List<String> liste) {
        return (liste == null || liste.isEmpty()) ? null : String.join(";", liste);
    }

    /** Zerlegt einen ";"-getrennten Text wieder in eine Liste; NULL → leere Liste. */
    private List<String> textZuListe(String text) {
        return (text == null || text.isBlank())
                ? new ArrayList<>()
                : new ArrayList<>(Arrays.asList(text.split(";")));
    }

    /**
     * Hilfsmethode: Baut aus einer Datenbankzeile ein Mitarbeiter-Objekt, das nur
     * die Stammdaten enthält. Wird von mapRow(), findAllForStammdaten() und
     * findStammdatenById() gemeinsam genutzt.
     */
    private Mitarbeiter mapStammdaten(ResultSet rs) throws SQLException {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(rs.getInt("id"));
        m.setPersonalnummer(rs.getInt("personalnummer"));
        m.setVorname(rs.getString("vorname"));
        m.setNachname(rs.getString("nachname"));
        m.setKostenstelle(rs.getInt("kostenstelle"));
        m.setAzubi(rs.getBoolean("azubi"));
        m.setBeschaeftigter(rs.getBoolean("beschaeftigter"));
        m.setBeamter(rs.getBoolean("beamter"));

        // Semikolon-getrennte Texte wieder in Java-Listen zerlegen
        m.setWeitereArbeitgeber(textZuListe(rs.getString("weitere_arbeitgeber")));
        m.setWeitereArbeitgeberEmails(textZuListe(rs.getString("weitere_arbeitgeber_emails")));
        return m;
    }
}