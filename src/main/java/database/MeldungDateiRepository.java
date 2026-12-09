package database;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Merkt sich, welche PDF-Dateien zu der Meldung eines Mitarbeiters erzeugt wurden (Tabelle "meldung_datei").
 * So lassen sie sich zusammen mit der Meldung löschen, wenn die Löschfrist abgelaufen ist –
 * auch die Krankmeldung, deren Pfad beim Wechsel zur Gesundmeldung aus der Tabelle "meldung" verschwindet.
 */
public class MeldungDateiRepository {

    /** Trägt eine Datei ein. Ist sie schon eingetragen (gleicher Pfad), passiert nichts. */
    public void merken(int mitarbeiterId, Path datei) throws SQLException {
        String sql = "MERGE INTO meldung_datei (mitarbeiter_id, pfad) KEY(mitarbeiter_id, pfad) VALUES (?, ?)";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, mitarbeiterId);
            stmt.setString(2, datei.toAbsolutePath().normalize().toString());
            stmt.executeUpdate();
        }
    }

    /** Alle eingetragenen Dateien eines Mitarbeiters, älteste zuerst. */
    public List<Path> findByMitarbeiterId(int mitarbeiterId) throws SQLException {
        String sql = "SELECT pfad FROM meldung_datei WHERE mitarbeiter_id = ? ORDER BY erstellt, id";
        List<Path> liste = new ArrayList<>();
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, mitarbeiterId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) liste.add(Path.of(rs.getString("pfad")));
            }
        }
        return liste;
    }

    /** Entfernt einen Eintrag (nachdem die Datei gelöscht wurde). */
    public void entfernen(int mitarbeiterId, Path datei) throws SQLException {
        String sql = "DELETE FROM meldung_datei WHERE mitarbeiter_id = ? AND pfad = ?";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, mitarbeiterId);
            stmt.setString(2, datei.toString());
            stmt.executeUpdate();
        }
    }

    /** true, wenn diese Datei für einen anderen Mitarbeiter eingetragen ist (dann nicht anfassen). */
    public boolean gemerktFuerAndere(Path datei, int mitarbeiterId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM meldung_datei WHERE pfad = ? AND mitarbeiter_id <> ?";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, datei.toAbsolutePath().normalize().toString());
            stmt.setInt(2, mitarbeiterId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }
}
