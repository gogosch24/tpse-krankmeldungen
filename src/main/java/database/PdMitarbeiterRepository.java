package database;

import model.Mitarbeiter;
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
                vorname, nachname, anrede, email, zustaendigkeit_angestellter, zustaendigkeit_beamte
            ) VALUES (?, ?, ?, ?, ?, ?)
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
                vorname = ?, nachname = ?, anrede = ?, email = ?,
                zustaendigkeit_angestellter = ?, zustaendigkeit_beamte = ?
            WHERE id = ?
            """;

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            fillStatement(stmt, pd);
            stmt.setInt(7, pd.getId());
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
     * Liefert die im Personaldezernat zuständigen Personen für einen Mitarbeiter
     * (Empfänger der Krank-/Gesundmeldung):
     * Beamtinnen/Beamte → zustaendigkeit_beamte, alle anderen (Beschäftigte, Azubis)
     * → zustaendigkeit_angestellter. Alphabetisch sortiert; leere Liste, falls niemand hinterlegt ist.
     */
    public List<PD_Mitarbeiter> findZustaendigeFuer(Mitarbeiter mitarbeiter) throws SQLException {
        boolean istBeamter = Boolean.TRUE.equals(mitarbeiter.getBeamter());

        // Spaltenname kommt aus zwei festen Konstanten (keine Benutzereingabe) → kein SQL-Injection-Risiko
        String spalte = istBeamter ? "zustaendigkeit_beamte" : "zustaendigkeit_angestellter";
        String sql = "SELECT * FROM pd_mitarbeiter WHERE " + spalte + " = TRUE ORDER BY nachname, vorname";

        List<PD_Mitarbeiter> liste = new ArrayList<>();
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                liste.add(mapRow(rs));
            }
        }
        return liste;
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
     * in die SQL-Platzhalter (1 bis 6).
     */
    private void fillStatement(PreparedStatement stmt, PD_Mitarbeiter pd) throws SQLException {
        stmt.setString(1, pd.getVorname());
        stmt.setString(2, pd.getNachname());
        stmt.setString(3, pd.getAnrede());
        stmt.setString(4, pd.getEmail());
        stmt.setBoolean(5, Boolean.TRUE.equals(pd.getZustaendigkeitAngestellter()));
        stmt.setBoolean(6, Boolean.TRUE.equals(pd.getZustaendigkeitBeamte()));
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
        pd.setAnrede(rs.getString("anrede"));
        pd.setEmail(rs.getString("email"));
        pd.setZustaendigkeitAngestellter(rs.getBoolean("zustaendigkeit_angestellter"));
        pd.setZustaendigkeitBeamte(rs.getBoolean("zustaendigkeit_beamte"));
        return pd;
    }
}