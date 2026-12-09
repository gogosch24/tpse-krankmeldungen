package database;

import model.Einstellungen;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * Verwaltet die globalen Programmeinstellungen (Speicherort, E-Mail-Vorlage und meldende Stelle).
 * In der Tabelle existiert immer genau ein Datensatz mit der festen ID 1.
 */
public class EinstellungenRepository {

    /**
     * Speichert oder überschreibt die Programmeinstellungen unter der festen ID 1.
     */
    public void save(Einstellungen einstellungen) throws SQLException {
        String sql = "MERGE INTO einstellungen (id, speicherort, mail_vorlage, meldende_stelle, loeschfrist_tage, standard_pd_angestellte, standard_pd_beamte) "
                + "KEY(id) VALUES (1, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            // Path-Objekt für die Speicherung in Text umwandeln
            stmt.setString(1, einstellungen.getSpeicherort() != null ? einstellungen.getSpeicherort().toString() : null);
            stmt.setString(2, einstellungen.getMailVorlage());
            stmt.setString(3, einstellungen.getMeldendeStelle());
            setzeZahl(stmt, 4, einstellungen.getLoeschfristTage());
            setzeZahl(stmt, 5, einstellungen.getStandardPdAngestellte());
            setzeZahl(stmt, 6, einstellungen.getStandardPdBeamte());
            stmt.executeUpdate();
        }
    }

    /**
     * Lädt die gespeicherten Einstellungen. Falls noch nichts gespeichert wurde,
     * wird ein leeres Standard-Einstellungen-Objekt zurückgegeben.
     */
    public Einstellungen load() throws SQLException {
        String sql = "SELECT * FROM einstellungen WHERE id = 1";
        Einstellungen einstellungen = new Einstellungen();

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            if (rs.next()) {
                String ort = rs.getString("speicherort");
                if (ort != null && !ort.isBlank()) {
                    // Gespeicherten Pfad-Text wieder in ein Java-Path-Objekt umwandeln
                    einstellungen.setSpeicherort(Path.of(ort));
                }
                einstellungen.setMailVorlage(rs.getString("mail_vorlage"));
                einstellungen.setMeldendeStelle(rs.getString("meldende_stelle"));
                einstellungen.setLoeschfristTage(leseZahl(rs, "loeschfrist_tage"));
                einstellungen.setStandardPdAngestellte(leseZahl(rs, "standard_pd_angestellte"));
                einstellungen.setStandardPdBeamte(leseZahl(rs, "standard_pd_beamte"));
            }
        }
        return einstellungen;
    }

    /** Integer oder NULL in die Datenbank schreiben. */
    private static void setzeZahl(PreparedStatement stmt, int index, Integer wert) throws SQLException {
        if (wert == null) stmt.setNull(index, Types.INTEGER);
        else stmt.setInt(index, wert);
    }

    /** Liest eine INT-Spalte; NULL bleibt null (getInt allein würde 0 liefern). */
    private static Integer leseZahl(ResultSet rs, String spalte) throws SQLException {
        int wert = rs.getInt(spalte);
        return rs.wasNull() ? null : wert;
    }
}
