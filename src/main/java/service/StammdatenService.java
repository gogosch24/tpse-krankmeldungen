package service;

import database.EinstellungenRepository;
import database.MeldungRepository;
import database.MitarbeiterRepository;
import database.PdMitarbeiterRepository;
import database.SachbearbeiterRepository;
import model.Einstellungen;
import model.Gesundmeldung;
import model.Meldung;
import model.Mitarbeiter;
import model.PD_Mitarbeiter;
import model.Sachbearbeiter;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Schicht zwischen Oberfläche und Datenbank für alle Stammdaten
 * (Entwurf 1.3.1 Mitarbeiter, 1.3.2 Personaldezernat, 0.5 Nutzer/Sachbearbeiter).
 *
 * Die Oberfläche ruft nur diese Klasse auf, nicht die Repositories direkt:
 * - pruefe...()        → Liste mit Fehlermeldungen (leer = alles in Ordnung), z. B. zum Anzeigen im Formular
 * - ...Anlegen/Aendern → prüft zuerst und speichert nur, wenn alles gültig ist (sonst ValidierungException)
 * - loeschWarnung...() → Hinweistext für einen Bestätigungsdialog vor dem Löschen (null = keine Warnung)
 */
public class StammdatenService {

    /** Anredewerte genau wie im Auswahlfeld "Frau/Herrn" der PDF-Formulare. */
    public static final List<String> ANREDEN = List.of("Frau", "Herrn");

    // Einfache Prüfung: etwas@etwas.endung, keine Leerzeichen, kein Semikolon (Trennzeichen in der DB)
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@;]+@[^\\s@;]+\\.[^\\s@;]+$");
    // Ziffern, Leerzeichen und + - / ( ), z. B. "06151 16-12345" oder "+49 6151 16-12345"
    private static final Pattern TELEFON = Pattern.compile("^[0-9 +()/\\-]+$");

    private final MitarbeiterRepository mitarbeiterRepo = new MitarbeiterRepository();
    private final PdMitarbeiterRepository pdRepo = new PdMitarbeiterRepository();
    private final SachbearbeiterRepository sachbearbeiterRepo = new SachbearbeiterRepository();
    private final MeldungRepository meldungRepo = new MeldungRepository();
    private final EinstellungenRepository einstellungenRepo = new EinstellungenRepository();
    private final LoeschService loeschService = new LoeschService();

    /** Die zwei Gruppen, für die im Personaldezernat jemand zuständig ist. */
    public enum Gruppe {
        ANGESTELLTE("Angestellte und Azubis"),
        BEAMTE("Beamte");

        private final String text;

        Gruppe(String text) {
            this.text = text;
        }

        /** Für die Oberfläche, z. B. "Angestellte und Azubis". */
        public String text() {
            return text;
        }
    }

    // ==================================================================
    // Mitarbeiter (Entwurf 1.3.1)
    // ==================================================================

    /**
     * Prüft die Stammdaten eines Mitarbeiters. Gibt alle Probleme zurück (leere Liste = gültig).
     * Für neue Mitarbeiter ist die ID 0, für bearbeitete die gespeicherte ID.
     */
    public List<String> pruefeMitarbeiter(Mitarbeiter m) throws SQLException {
        List<String> fehler = new ArrayList<>();

        if (istLeer(m.getVorname())) fehler.add("Bitte einen Vornamen eingeben.");
        if (istLeer(m.getNachname())) fehler.add("Bitte einen Nachnamen eingeben.");

        if (m.getPersonalnummer() <= 0) {
            fehler.add("Bitte eine gültige Personalnummer eingeben.");
        } else if (mitarbeiterRepo.existsPersonalnummer(m.getPersonalnummer(), m.getId())) {
            fehler.add("Die Personalnummer " + m.getPersonalnummer()
                    + " ist bereits für einen anderen Mitarbeiter vergeben.");
        }

        if (m.getKostenstelle() <= 0) {
            fehler.add("Bitte eine Kostenstelle/Organisationseinheit eingeben.");
        }

        // Genau ein Status, sonst sind Formular-Kreuz und zuständige Person im Personaldezernat unklar
        int anzahlStatus = (Boolean.TRUE.equals(m.getAzubi()) ? 1 : 0)
                + (Boolean.TRUE.equals(m.getBeschaeftigter()) ? 1 : 0)
                + (Boolean.TRUE.equals(m.getBeamter()) ? 1 : 0);
        if (anzahlStatus != 1) {
            fehler.add("Bitte genau einen Status wählen: Azubi, Beschäftigte/r oder Beamtin/Beamter.");
        }

        pruefeWeitereArbeitgeber(m, fehler);
        return fehler;
    }

    /** 1.3.1.1 "neu anlegen": prüft und speichert. Die neue ID steht danach im Objekt. */
    public void mitarbeiterAnlegen(Mitarbeiter m) throws ValidierungException, SQLException {
        m.setId(0); // neuer Datensatz – eine eventuell gesetzte ID darf die Duplikatprüfung nicht verfälschen
        pruefenOderAbbrechen(pruefeMitarbeiter(m));
        mitarbeiterRepo.save(m);
    }

    /**
     * 1.3.1.2 "bearbeiten": prüft und speichert NUR die Stammdaten.
     * Krankheitsdaten einer laufenden Meldung bleiben erhalten.
     */
    public void mitarbeiterAendern(Mitarbeiter m) throws ValidierungException, SQLException {
        if (m.getId() <= 0 || mitarbeiterRepo.findStammdatenById(m.getId()) == null) {
            throw new ValidierungException(List.of("Dieser Mitarbeiter ist nicht (mehr) gespeichert."));
        }
        pruefenOderAbbrechen(pruefeMitarbeiter(m));
        mitarbeiterRepo.updateStammdaten(m);
    }

    /** 1.3.1.2 Daten für die Bearbeiten-Maske laden (nur Stammdaten). null, wenn nicht vorhanden. */
    public Mitarbeiter mitarbeiterLaden(int id) throws SQLException {
        return mitarbeiterRepo.findStammdatenById(id);
    }

    /** 1.3.1.3 "Übersicht" und Mitarbeiter-Dropdowns: alle Mitarbeitenden alphabetisch, nur Stammdaten. */
    public List<Mitarbeiter> mitarbeiterUebersicht() throws SQLException {
        return mitarbeiterRepo.findAllForStammdaten();
    }

    /**
     * Text für das Dropdown, eindeutig auch bei gleichen Namen: "Nachname, Vorname (PersNr)".
     */
    public static String anzeigename(Mitarbeiter m) {
        return m.getNachname() + ", " + m.getVorname() + " (" + m.getPersonalnummer() + ")";
    }

    /**
     * Hinweis vor dem Löschen: Eine vorhandene Meldung würde durch ON DELETE CASCADE
     * ohne Rückfrage mitgelöscht. Gibt null zurück, wenn es keine Meldung gibt.
     */
    public String loeschWarnungMitarbeiter(int id) throws SQLException {
        Meldung meldung = meldungRepo.findByMitarbeiterId(id);
        if (meldung == null) {
            return null;
        }
        Mitarbeiter m = meldung.getMitarbeiter();
        String name = (m != null) ? m.getVorname() + " " + m.getNachname() : "Dieser Mitarbeiter";

        if (meldung instanceof Gesundmeldung) {
            return "Für " + name + " ist noch eine abgeschlossene Meldung gespeichert. "
                    + "Sie wird beim Löschen ebenfalls gelöscht.";
        }
        return name + " ist aktuell krankgemeldet (offene Meldung). "
                + "Die Meldung wird beim Löschen ebenfalls gelöscht und kann nicht mehr abgeschlossen werden.";
    }

    /**
     * Löscht einen Mitarbeiter. Vorher loeschWarnungMitarbeiter() anzeigen und bestätigen lassen.
     * Die zu seinen Meldungen erzeugten PDF-Dateien werden mitgelöscht.
     */
    public void mitarbeiterLoeschen(int id) throws SQLException {
        loeschService.dateienLoeschen(id);
        mitarbeiterRepo.delete(id);
    }

    // ==================================================================
    // Personaldezernat (Entwurf 1.3.2 "Dezernat")
    // ==================================================================

    /** Prüft eine Person aus dem Personaldezernat. Gibt alle Probleme zurück (leere Liste = gültig). */
    public List<String> pruefePdMitarbeiter(PD_Mitarbeiter pd) {
        List<String> fehler = new ArrayList<>();

        if (istLeer(pd.getVorname())) fehler.add("Bitte einen Vornamen eingeben.");
        if (istLeer(pd.getNachname())) fehler.add("Bitte einen Nachnamen eingeben.");

        // Erst auf null prüfen: List.of(...).contains(null) wirft eine NullPointerException
        if (pd.getAnrede() == null || !ANREDEN.contains(pd.getAnrede())) {
            fehler.add("Bitte die Anrede wählen (Frau oder Herrn).");
        }

        if (istLeer(pd.getEmail())) {
            fehler.add("Bitte eine E-Mail-Adresse eingeben – an sie wird die Meldung geschickt.");
        } else if (!EMAIL.matcher(pd.getEmail().trim()).matches()) {
            fehler.add("Die E-Mail-Adresse „" + pd.getEmail() + "“ ist ungültig.");
        }

        if (!Boolean.TRUE.equals(pd.getZustaendigkeitAngestellter())
                && !Boolean.TRUE.equals(pd.getZustaendigkeitBeamte())) {
            fehler.add("Bitte mindestens eine Zuständigkeit wählen (Angestellte oder Beamte).");
        }
        return fehler;
    }

    /** 1.3.2.1 "neu anlegen": prüft und speichert. Die neue ID steht danach im Objekt. */
    public void pdAnlegen(PD_Mitarbeiter pd) throws ValidierungException, SQLException {
        pruefenOderAbbrechen(pruefePdMitarbeiter(pd));
        pdRepo.save(pd);
    }

    /** 1.3.2.2 "bearbeiten": prüft und speichert. */
    public void pdAendern(PD_Mitarbeiter pd) throws ValidierungException, SQLException {
        if (pd.getId() <= 0 || pdRepo.findById(pd.getId()) == null) {
            throw new ValidierungException(List.of("Diese Person ist nicht (mehr) gespeichert."));
        }
        pruefenOderAbbrechen(pruefePdMitarbeiter(pd));
        pdRepo.update(pd);
        standardBereinigen(pd.getId(), pd);
    }

    public PD_Mitarbeiter pdLaden(int id) throws SQLException {
        return pdRepo.findById(id);
    }

    /** 1.3.2.3 "Übersicht": alle Personen des Personaldezernats alphabetisch. */
    public List<PD_Mitarbeiter> pdUebersicht() throws SQLException {
        return pdRepo.findAll();
    }

    /**
     * Empfänger der Meldung für diesen Mitarbeiter: genau die eine Standard-Person seiner Gruppe
     * (Beamte bzw. Angestellte/Azubis). Leere Liste, wenn im Dezernat niemand zuständig ist.
     */
    public List<PD_Mitarbeiter> zustaendigeFuer(Mitarbeiter m) throws SQLException {
        PD_Mitarbeiter p = standardFuer(gruppeVon(m));
        return p == null ? List.of() : List.of(p);
    }

    /** Beamte gehören zur Gruppe Beamte, alle anderen (Beschäftigte, Azubis) zu Angestellte. */
    public static Gruppe gruppeVon(Mitarbeiter m) {
        return m != null && Boolean.TRUE.equals(m.getBeamter()) ? Gruppe.BEAMTE : Gruppe.ANGESTELLTE;
    }

    /** Alle, die für diese Gruppe zuständig sein dürfen (Haken bei der Zuständigkeit), alphabetisch. */
    public List<PD_Mitarbeiter> kandidaten(Gruppe g) throws SQLException {
        List<PD_Mitarbeiter> l = new ArrayList<>();
        for (PD_Mitarbeiter p : pdRepo.findAll()) if (darf(p, g)) l.add(p);
        return l;
    }

    private static boolean darf(PD_Mitarbeiter p, Gruppe g) {
        return g == Gruppe.BEAMTE ? Boolean.TRUE.equals(p.getZustaendigkeitBeamte())
                : Boolean.TRUE.equals(p.getZustaendigkeitAngestellter());
    }

    private static Integer gespeicherteId(Einstellungen e, Gruppe g) {
        return g == Gruppe.BEAMTE ? e.getStandardPdBeamte() : e.getStandardPdAngestellte();
    }

    private static void setzeId(Einstellungen e, Gruppe g, Integer id) {
        if (g == Gruppe.BEAMTE) e.setStandardPdBeamte(id);
        else e.setStandardPdAngestellte(id);
    }

    /**
     * Die Person, die zurzeit die Meldungen dieser Gruppe bekommt:
     * die festgelegte, solange sie noch zuständig ist – sonst die erste zuständige Person (alphabetisch).
     * null, wenn niemand zuständig ist.
     */
    public PD_Mitarbeiter standardFuer(Gruppe g) throws SQLException {
        List<PD_Mitarbeiter> kandidaten = kandidaten(g);
        Integer id = gespeicherteId(einstellungenRepo.load(), g);
        if (id != null) {
            for (PD_Mitarbeiter p : kandidaten) if (p.getId() == id) return p;
        }
        return kandidaten.isEmpty() ? null : kandidaten.get(0);
    }

    /** true, wenn für die Gruppe ausdrücklich eine (noch zuständige) Person festgelegt ist. */
    public boolean standardFestgelegt(Gruppe g) throws SQLException {
        Integer id = gespeicherteId(einstellungenRepo.load(), g);
        if (id == null) return false;
        for (PD_Mitarbeiter p : kandidaten(g)) if (p.getId() == id) return true;
        return false;
    }

    /** Legt fest, wer die Meldungen dieser Gruppe bekommt. Die Person muss für die Gruppe zuständig sein. */
    public void standardFestlegen(Gruppe g, int pdId) throws ValidierungException, SQLException {
        PD_Mitarbeiter p = pdRepo.findById(pdId);
        if (p == null) throw new ValidierungException(List.of("Diese Person ist nicht (mehr) gespeichert."));
        if (!darf(p, g)) {
            throw new ValidierungException(List.of(p.getVorname() + " " + p.getNachname() + " ist nicht für "
                    + g.text() + " zuständig. Bitte zuerst die Zuständigkeit setzen."));
        }
        Einstellungen e = einstellungenRepo.load();
        setzeId(e, g, pdId);
        einstellungenRepo.save(e);
    }

    /** Entfernt die Festlegung, wenn sie auf diese Person zeigt und die Person nicht mehr zuständig ist (oder gelöscht wird). */
    private void standardBereinigen(int pdId, PD_Mitarbeiter nachher) throws SQLException {
        Einstellungen e = einstellungenRepo.load();
        boolean geaendert = false;
        for (Gruppe g : Gruppe.values()) {
            Integer id = gespeicherteId(e, g);
            if (id != null && id == pdId && (nachher == null || !darf(nachher, g))) {
                setzeId(e, g, null);
                geaendert = true;
            }
        }
        if (geaendert) einstellungenRepo.save(e);
    }

    /**
     * Hinweis vor dem Löschen: Ist danach niemand mehr für Beamte oder Angestellte zuständig,
     * gäbe es für diese Gruppe keinen Empfänger. Gibt null zurück, wenn alles in Ordnung ist.
     */
    public String loeschWarnungPd(int id) throws SQLException {
        List<PD_Mitarbeiter> vorher = pdRepo.findAll();
        List<PD_Mitarbeiter> nachher = new ArrayList<>();
        for (PD_Mitarbeiter pd : vorher) {
            if (pd.getId() != id) nachher.add(pd);
        }
        return zustaendigkeitsWarnung(vorher, nachher, "Nach dem Löschen");
    }

    /**
     * Hinweis vor dem Speichern einer Änderung: Wird einer Person eine Zuständigkeit entzogen,
     * die sonst niemand hat, gäbe es für diese Gruppe keinen Empfänger mehr. null = alles in Ordnung.
     */
    public String aenderungsWarnungPd(PD_Mitarbeiter geaendert) throws SQLException {
        List<PD_Mitarbeiter> vorher = pdRepo.findAll();
        List<PD_Mitarbeiter> nachher = new ArrayList<>();
        for (PD_Mitarbeiter pd : vorher) {
            nachher.add(pd.getId() == geaendert.getId() ? geaendert : pd);
        }
        return zustaendigkeitsWarnung(vorher, nachher, "Nach dieser Änderung");
    }

    /** Löscht eine Person aus dem Personaldezernat. Vorher loeschWarnungPd() anzeigen. */
    public void pdLoeschen(int id) throws SQLException {
        pdRepo.delete(id);
        standardBereinigen(id, null);
    }

    // ==================================================================
    // Sachbearbeiter / Nutzer (Entwurf 0.5)
    // ==================================================================

    /** Prüft einen Sachbearbeiter. Gibt alle Probleme zurück (leere Liste = gültig). */
    public List<String> pruefeSachbearbeiter(Sachbearbeiter sb) {
        List<String> fehler = new ArrayList<>();

        if (istLeer(sb.getVorname())) fehler.add("Bitte einen Vornamen eingeben.");
        if (istLeer(sb.getNachname())) fehler.add("Bitte einen Nachnamen eingeben.");

        String tel = sb.getTelefonnummer();
        if (istLeer(tel)) {
            fehler.add("Bitte eine Telefonnummer eingeben – sie muss im Formular angegeben werden.");
        } else if (!TELEFON.matcher(tel.trim()).matches() || tel.replaceAll("[^0-9]", "").length() < 3) {
            fehler.add("Die Telefonnummer darf nur Ziffern, Leerzeichen und + - / ( ) enthalten.");
        }
        return fehler;
    }

    public void sachbearbeiterAnlegen(Sachbearbeiter sb) throws ValidierungException, SQLException {
        pruefenOderAbbrechen(pruefeSachbearbeiter(sb));
        sachbearbeiterRepo.save(sb);
    }

    public void sachbearbeiterAendern(Sachbearbeiter sb) throws ValidierungException, SQLException {
        if (sb.getId() <= 0 || sachbearbeiterRepo.findById(sb.getId()) == null) {
            throw new ValidierungException(List.of("Diese Person ist nicht (mehr) gespeichert."));
        }
        pruefenOderAbbrechen(pruefeSachbearbeiter(sb));
        sachbearbeiterRepo.update(sb);
    }

    public Sachbearbeiter sachbearbeiterLaden(int id) throws SQLException {
        return sachbearbeiterRepo.findById(id);
    }

    public List<Sachbearbeiter> sachbearbeiterUebersicht() throws SQLException {
        return sachbearbeiterRepo.findAll();
    }

    public void sachbearbeiterLoeschen(int id) throws SQLException {
        sachbearbeiterRepo.delete(id);
    }

    // ==================================================================
    // Hilfsmethoden
    // ==================================================================

    private static boolean istLeer(String text) {
        return text == null || text.isBlank();
    }

    private static void pruefenOderAbbrechen(List<String> fehler) throws ValidierungException {
        if (!fehler.isEmpty()) {
            throw new ValidierungException(fehler);
        }
    }

    /**
     * Weitere Arbeitgeber: Name ohne Semikolon (Trennzeichen in der DB) und
     * zu jedem Arbeitgeber genau eine gültige E-Mail-Adresse für das CC.
     */
    private void pruefeWeitereArbeitgeber(Mitarbeiter m, List<String> fehler) {
        List<String> namen = m.getWeitereArbeitgeber() != null ? m.getWeitereArbeitgeber() : List.of();
        List<String> emails = m.getWeitereArbeitgeberEmails() != null ? m.getWeitereArbeitgeberEmails() : List.of();

        for (String name : namen) {
            if (istLeer(name)) {
                fehler.add("Der Name eines weiteren Arbeitgebers ist leer.");
            } else if (name.contains(";")) {
                fehler.add("Der Arbeitgeber „" + name + "“ darf kein Semikolon enthalten.");
            }
        }

        if (namen.size() != emails.size()) {
            fehler.add("Für jeden weiteren Arbeitgeber wird genau eine E-Mail-Adresse benötigt (für das CC).");
            return;
        }
        for (String email : emails) {
            if (istLeer(email) || !EMAIL.matcher(email.trim()).matches()) {
                fehler.add("Die E-Mail-Adresse „" + (email == null ? "" : email)
                        + "“ eines weiteren Arbeitgebers ist ungültig.");
            }
        }
    }

    /**
     * Warnt nur, wenn eine Gruppe (Beamte bzw. Angestellte) VORHER abgedeckt war und NACHHER nicht mehr –
     * war schon vorher niemand zuständig, entsteht durch diese Aktion keine neue Lücke.
     */
    private String zustaendigkeitsWarnung(List<PD_Mitarbeiter> vorher, List<PD_Mitarbeiter> nachher, String wann) {
        List<String> fehlend = new ArrayList<>();
        if (deckt(vorher, false) && !deckt(nachher, false)) fehlend.add("Angestellte/Azubis");
        if (deckt(vorher, true) && !deckt(nachher, true)) fehlend.add("Beamte");

        if (fehlend.isEmpty()) {
            return null;
        }
        return wann + " ist im Personaldezernat niemand mehr für " + String.join(" und ", fehlend)
                + " zuständig. Meldungen für diese Gruppe hätten keinen Empfänger.";
    }

    /** true, wenn mindestens eine Person in der Liste für Beamte (beamte=true) bzw. Angestellte zuständig ist. */
    private static boolean deckt(List<PD_Mitarbeiter> liste, boolean beamte) {
        return liste.stream().anyMatch(p -> Boolean.TRUE.equals(
                beamte ? p.getZustaendigkeitBeamte() : p.getZustaendigkeitAngestellter()));
    }
}
