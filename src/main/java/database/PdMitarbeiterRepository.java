package database;

import model.PD_Mitarbeiter;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Verwaltet alle Datenbankzugriffe (Speichern, Lesen, Ändern, Löschen)
 * für die Tabelle "pd_mitarbeiter".
 */
public class PdMitarbeiterRepository {

    /**
     * Speichert einen neuen PD-Mitarbeiter in der Datenbank und schreibt die
     * von H2 automatisch vergebene ID direkt in das Java-Objekt zurück.
     */
    public void save(PD_Mitarbeiter pd) throws SQLException {
        String sql = """
            INSERT INTO pd_mitarbeiter (
                vorname, nachname, email, zustaendigkeit_angestellter, zustaendigkeit_beamte
            ) VALUES (?, ?, ?, ?, ?)
            """;

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            fillStatement(stmt, pd);
            stmt.executeUpdate();

            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (keys.next()) {
                    pd.setId(keys.getInt(1));
                }
            }
        }
    }

    /**
     * Aktualisiert alle Daten eines bereits vorhandenen PD-Mitarbeiters anhand seiner ID.
     */
    public void update(PD_Mitarbeiter pd) throws SQLException {
        String sql = """
            UPDATE pd_mitarbeiter SET
                vorname = ?, nachname = ?, email = ?,
                zustaendigkeit_angestellter = ?, zustaendigkeit_beamte = ?
            WHERE id = ?
            """;

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            fillStatement(stmt, pd);
            stmt.setInt(6, pd.getId());
            stmt.executeUpdate();
        }
    }

    /**
     * Lädt alle gespeicherten PD-Mitarbeitenden alphabetisch sortiert aus der Datenbank.
     */
    public List<PD_Mitarbeiter> findAll() throws SQLException {
        List<PD_Mitarbeiter> liste = new ArrayList<>();
        String sql = "SELECT * FROM pd_mitarbeiter ORDER BY nachname, vorname";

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
     * Sucht genau einen PD-Mitarbeiter anhand seiner Datenbank-ID.
     * Gibt null zurück, falls kein Eintrag gefunden wurde.
     */
    public PD_Mitarbeiter findById(int id) throws SQLException {
        String sql = "SELECT * FROM pd_mitarbeiter WHERE id = ?";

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
     * Löscht einen PD-Mitarbeiter anhand seiner ID aus der Datenbank.
     */
    public void delete(int id) throws SQLException {
        String sql = "DELETE FROM pd_mitarbeiter WHERE id = ?";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, id);
            stmt.executeUpdate();
        }
    }

    /**
     * Hilfsmethode: Überträgt die Java-Attribute eines PD_Mitarbeiter-Objekts
     * in die SQL-Platzhalter (1 bis 5).
     */
    private void fillStatement(PreparedStatement stmt, PD_Mitarbeiter pd) throws SQLException {
        stmt.setString(1, pd.getVorname());
        stmt.setString(2, pd.getNachname());
        stmt.setString(3, pd.getEmail());
        stmt.setBoolean(4, Boolean.TRUE.equals(pd.getZustaendigkeitAngestellter()));
        stmt.setBoolean(5, Boolean.TRUE.equals(pd.getZustaendigkeitBeamte()));
    }

    /**
     * Hilfsmethode: Baut aus einer gelesenen Datenbankzeile (ResultSet)
     * wieder ein vollständiges Java-PD_Mitarbeiter-Objekt zusammen.
     */
    private PD_Mitarbeiter mapRow(ResultSet rs) throws SQLException {
        PD_Mitarbeiter pd = new PD_Mitarbeiter();
        pd.setId(rs.getInt("id"));
        pd.setVorname(rs.getString("vorname"));
        pd.setNachname(rs.getString("nachname"));
        pd.setEmail(rs.getString("email"));
        pd.setZustaendigkeitAngestellter(rs.getBoolean("zustaendigkeit_angestellter"));
        pd.setZustaendigkeitBeamte(rs.getBoolean("zustaendigkeit_beamte"));
        return pd;
    }
}