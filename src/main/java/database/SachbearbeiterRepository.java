package database;

import model.Sachbearbeiter;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Verwaltet die internen Sachbearbeitenden (Nutzer des Programms, Entwurf 0.5)
 * in der Tabelle "sachbearbeiter".
 */
public class SachbearbeiterRepository {

    /**
     * Legt einen neuen Sachbearbeiter an und speichert die generierte ID im Objekt.
     */
    public void save(Sachbearbeiter sb) throws SQLException {
        String sql = "INSERT INTO sachbearbeiter (vorname, nachname, telefonnummer) VALUES (?, ?, ?)";

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            fillStatement(stmt, sb);
            stmt.executeUpdate();

            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (keys.next()) {
                    sb.setId(keys.getInt(1));
                }
            }
        }
    }

    /**
     * Aktualisiert Name und Telefonnummer eines vorhandenen Sachbearbeiters anhand seiner ID.
     */
    public void update(Sachbearbeiter sb) throws SQLException {
        String sql = "UPDATE sachbearbeiter SET vorname = ?, nachname = ?, telefonnummer = ? WHERE id = ?";

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            fillStatement(stmt, sb);
            // Das 4. Fragezeichen gehört zur WHERE-Bedingung (welche Zeile geändert wird)
            stmt.setInt(4, sb.getId());
            stmt.executeUpdate();
        }
    }

    /**
     * Lädt alle Sachbearbeitenden alphabetisch sortiert (z. B. für das Auswahl-Dropdown).
     */
    public List<Sachbearbeiter> findAll() throws SQLException {
        List<Sachbearbeiter> liste = new ArrayList<>();
        String sql = "SELECT * FROM sachbearbeiter ORDER BY nachname, vorname";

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
     * Sucht genau einen Sachbearbeiter anhand seiner ID.
     * Gibt null zurück, falls kein Eintrag gefunden wurde.
     */
    public Sachbearbeiter findById(int id) throws SQLException {
        String sql = "SELECT * FROM sachbearbeiter WHERE id = ?";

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
     * Entfernt einen Sachbearbeiter anhand seiner ID aus der Datenbank.
     * Bereits erstellte Meldungen behalten den Namen, da er dort als Text gespeichert ist.
     */
    public void delete(int id) throws SQLException {
        String sql = "DELETE FROM sachbearbeiter WHERE id = ?";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, id);
            stmt.executeUpdate();
        }
    }

    /**
     * Hilfsmethode: Überträgt die Attribute in die SQL-Platzhalter 1 bis 3.
     */
    private void fillStatement(PreparedStatement stmt, Sachbearbeiter sb) throws SQLException {
        stmt.setString(1, sb.getVorname());
        stmt.setString(2, sb.getNachname());
        stmt.setString(3, sb.getTelefonnummer());
    }

    /**
     * Hilfsmethode: Baut aus einer Datenbankzeile ein Sachbearbeiter-Objekt.
     */
    private Sachbearbeiter mapRow(ResultSet rs) throws SQLException {
        Sachbearbeiter sb = new Sachbearbeiter();
        sb.setId(rs.getInt("id"));
        sb.setVorname(rs.getString("vorname"));
        sb.setNachname(rs.getString("nachname"));
        sb.setTelefonnummer(rs.getString("telefonnummer"));
        return sb;
    }
}
