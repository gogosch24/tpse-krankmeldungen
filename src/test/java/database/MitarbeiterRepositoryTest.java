package database;

import model.Mitarbeiter;
import model.ohneAttest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MitarbeiterRepositoryTest {

    private final MitarbeiterRepository repo = new MitarbeiterRepository();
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

    @Test
    void testFindAllVornamen() throws SQLException {
        // 1. Zwei Test-Mitarbeiter speichern
        Mitarbeiter m1 = new Mitarbeiter();
        m1.setVorname("Anna");
        m1.setNachname("Schmidt");
        m1.setPersonalnummer(1001);
        m1.setKostenstelle(200);
        repo.save(m1);
        testIds.add(m1.getId());

        Mitarbeiter m2 = new Mitarbeiter();
        m2.setVorname("Lukas");
        m2.setNachname("Weber");
        m2.setPersonalnummer(1002);
        m2.setKostenstelle(200);
        repo.save(m2);
        testIds.add(m2.getId());

        // 2. Liste über die neue Methode abrufen
        List<String> vornamen = repo.findAllVornamen();

        // 3. Prüfen, ob beide Vornamen in der Liste enthalten sind
        assertNotNull(vornamen);
        assertTrue(vornamen.contains("Anna"));
        assertTrue(vornamen.contains("Lukas"));

        for(String s : vornamen){
            System.out.println(s);
        }
    }

    @Test
    void testFindAllForStammdaten() throws SQLException {
        // 1. Arrange: Mitarbeiter mit Stammdaten UND einem Krankheitsfeld anlegen
        Mitarbeiter m = new Mitarbeiter();
        m.setPersonalnummer(4711);
        m.setVorname("Jonas");
        m.setNachname("Aachen");
        m.setKostenstelle(1200);
        m.setAzubi(false);
        m.setBeschaeftigter(true);
        m.setBeamter(false);
        m.setWeitereArbeitgeber(List.of("TU Darmstadt", "Max-Planck-Institut"));

        repo.save(m);
        testIds.add(m.getId());

        // 2. Act: Nur Stammdaten abrufen
        List<Mitarbeiter> ergebnis = repo.findAllForStammdaten();

        // Konsolenausgabe aller zurückgegebenen Einträge und Felder
        System.out.println("=== Ausgabe findAllForStammdaten() ===");
        for (Mitarbeiter ma : ergebnis) {
            System.out.println(
                    "PersNr: " + ma.getPersonalnummer()
                            + " | Name: " + ma.getVorname() + " " + ma.getNachname()
                            + " | Kostenstelle: " + ma.getKostenstelle()
                            + " | Azubi: " + ma.getAzubi()
                            + " | Beschäftigter: " + ma.getBeschaeftigter()
                            + " | Beamter: " + ma.getBeamter()
                            + " | Weitere AG: " + ma.getWeitereArbeitgeber()
            );
        }

        // 3. Assert: Eintrag suchen und alle Stammdaten prüfen
        Mitarbeiter geladen = ergebnis.stream()
                .filter(item -> item.getId() == m.getId())
                .findFirst()
                .orElseThrow(() -> new AssertionError("Angelegter Mitarbeiter wurde nicht gefunden"));

        assertEquals(4711, geladen.getPersonalnummer());
        assertEquals("Jonas", geladen.getVorname());
        assertEquals("Aachen", geladen.getNachname());
        assertEquals(1200, geladen.getKostenstelle());
        assertFalse(geladen.getAzubi());
        assertTrue(geladen.getBeschaeftigter());
        assertFalse(geladen.getBeamter());
        assertEquals(List.of("TU Darmstadt", "Max-Planck-Institut"), geladen.getWeitereArbeitgeber());

        // Sicherstellen, dass Krankheitsdaten nicht abgefragt wurden
        assertFalse(Boolean.TRUE.equals(geladen.getArbeitsunfall()));
    }

    // ------------------------------------------------------------------
    // Fake-Daten (nur fiktive Personen – niemals echte Daten verwenden!)
    // ------------------------------------------------------------------

    /** Erzeugt einen fiktiven Mitarbeiter nur mit Stammdaten (noch nicht gespeichert). */
    private Mitarbeiter fakeMitarbeiter(String vorname, String nachname, int personalnummer) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname(vorname);
        m.setNachname(nachname);
        m.setPersonalnummer(personalnummer);
        m.setKostenstelle(300000);
        m.setAzubi(false);
        m.setBeschaeftigter(true);
        m.setBeamter(false);
        m.setWeitereArbeitgeber(new ArrayList<>());
        return m;
    }

    /** Ergänzt einen fiktiven Mitarbeiter um fiktive Krankheitsdaten (Fall "mit Attest"). */
    private void fakeKrankheitsdaten(Mitarbeiter m) {
        m.setZuletztGearbeitet(LocalDateTime.of(2026, 9, 29, 16, 0));
        m.setArbeitsunfaehigOhneAuVon(LocalDate.of(2026, 9, 30));
        m.setArbeitsunfaehigOhneAuBis(LocalDate.of(2026, 10, 1));
        m.setArbeitsunfaehigMitAuVon(LocalDate.of(2026, 10, 2));
        m.setArbeitsunfaehigMitAuBis(LocalDate.of(2026, 10, 9));
        m.setEigenverschulden(false);
        m.setArbeitsunfall(true);
        m.setDurchDritteVerursacht(true);
        m.setBemerkung("Fake-Bemerkung: Verlängerung");
    }

    /** Speichert den Mitarbeiter und merkt sich die ID für das Aufräumen in cleanup(). */
    private void speichern(Mitarbeiter m) throws SQLException {
        repo.save(m);
        testIds.add(m.getId());
    }

    /** Konsolenausgabe im gleichen Stil wie testFindAllForStammdaten(). */
    private void ausgeben(String titel, Mitarbeiter ma) {
        System.out.println("=== " + titel + " ===");
        System.out.println(
                "ID: " + ma.getId()
                        + " | PersNr: " + ma.getPersonalnummer()
                        + " | Name: " + ma.getVorname() + " " + ma.getNachname()
                        + " | Kostenstelle: " + ma.getKostenstelle()
                        + " | Azubi: " + ma.getAzubi()
                        + " | Beschäftigter: " + ma.getBeschaeftigter()
                        + " | Beamter: " + ma.getBeamter()
                        + " | Weitere AG: " + ma.getWeitereArbeitgeber()
                        + " | AG-E-Mails: " + ma.getWeitereArbeitgeberEmails()
                        + " | Zuletzt gearbeitet: " + ma.getZuletztGearbeitet()
                        + " | AU mit AU-B: " + ma.getArbeitsunfaehigMitAuVon() + " bis " + ma.getArbeitsunfaehigMitAuBis()
                        + " | Arbeitsunfall: " + ma.getArbeitsunfall()
                        + " | Bemerkung: " + ma.getBemerkung()
        );
    }

    // ------------------------------------------------------------------
    // save() / findById()  –  1.3.1.1 "neu anlegen"
    // ------------------------------------------------------------------

    @Test
    void testSaveUndFindById() throws SQLException {
        // 1. Arrange: fiktiven Mitarbeiter mit Stammdaten und Krankheitsdaten anlegen
        Mitarbeiter m = fakeMitarbeiter("Erika", "Musterfrau", 990001);
        m.setWeitereArbeitgeber(List.of("Hochschule Darmstadt"));
        m.setWeitereArbeitgeberEmails(List.of("personal@h-da.example.org"));
        fakeKrankheitsdaten(m);

        // 2. Act
        speichern(m);
        Mitarbeiter geladen = repo.findById(m.getId());
        ausgeben("testSaveUndFindById", geladen);

        // 3. Assert: H2 hat eine ID vergeben und alle Felder kommen unverändert zurück
        assertTrue(m.getId() > 0, "save() muss die von H2 vergebene ID ins Objekt schreiben");
        assertNotNull(geladen);
        assertEquals("Erika", geladen.getVorname());
        assertEquals("Musterfrau", geladen.getNachname());
        assertEquals(990001, geladen.getPersonalnummer());
        assertEquals(300000, geladen.getKostenstelle());
        assertFalse(geladen.getAzubi());
        assertTrue(geladen.getBeschaeftigter());
        assertFalse(geladen.getBeamter());
        assertEquals(List.of("Hochschule Darmstadt"), geladen.getWeitereArbeitgeber());
        assertEquals(List.of("personal@h-da.example.org"), geladen.getWeitereArbeitgeberEmails());
        assertEquals(LocalDateTime.of(2026, 9, 29, 16, 0), geladen.getZuletztGearbeitet());
        assertNull(geladen.getTagWiederaufnahme());
        assertEquals(LocalDate.of(2026, 9, 30), geladen.getArbeitsunfaehigOhneAuVon());
        assertEquals(LocalDate.of(2026, 10, 1), geladen.getArbeitsunfaehigOhneAuBis());
        assertEquals(LocalDate.of(2026, 10, 2), geladen.getArbeitsunfaehigMitAuVon());
        assertEquals(LocalDate.of(2026, 10, 9), geladen.getArbeitsunfaehigMitAuBis());
        assertFalse(geladen.getEigenverschulden());
        assertTrue(geladen.getArbeitsunfall());
        assertTrue(geladen.getDurchDritteVerursacht());
        assertEquals("Fake-Bemerkung: Verlängerung", geladen.getBemerkung());
    }

    @Test
    void testFindByIdUnbekannteId() throws SQLException {
        // Eine ID, die es nicht gibt, liefert null statt einer Exception
        assertNull(repo.findById(-1));
    }

    @Test
    void testWeitereArbeitgeberLeereListe() throws SQLException {
        // Leere Liste wird als NULL gespeichert und wieder als leere Liste (nicht null) geladen
        Mitarbeiter m = fakeMitarbeiter("Ben", "Beispiel", 990002);
        speichern(m);

        Mitarbeiter geladen = repo.findById(m.getId());
        assertNotNull(geladen.getWeitereArbeitgeber());
        assertTrue(geladen.getWeitereArbeitgeber().isEmpty());
        assertNotNull(geladen.getWeitereArbeitgeberEmails());
        assertTrue(geladen.getWeitereArbeitgeberEmails().isEmpty());
    }

    // ------------------------------------------------------------------
    // update()  –  ändert alle Felder (Stammdaten + Krankheitsdaten)
    // ------------------------------------------------------------------

    @Test
    void testUpdate() throws SQLException {
        // 1. Arrange
        Mitarbeiter m = fakeMitarbeiter("Clara", "Testfall", 990003);
        speichern(m);

        // 2. Act: Stammdaten und Krankheitsdaten ändern
        m.setNachname("Testfall-Neu");
        m.setKostenstelle(310000);
        m.setBeschaeftigter(false);
        m.setBeamter(true);
        fakeKrankheitsdaten(m);
        m.setTagWiederaufnahme(LocalDateTime.of(2026, 10, 10, 8, 0));
        repo.update(m);

        Mitarbeiter geladen = repo.findById(m.getId());
        ausgeben("testUpdate", geladen);

        // 3. Assert
        assertEquals("Testfall-Neu", geladen.getNachname());
        assertEquals(310000, geladen.getKostenstelle());
        assertFalse(geladen.getBeschaeftigter());
        assertTrue(geladen.getBeamter());
        assertEquals(LocalDate.of(2026, 10, 2), geladen.getArbeitsunfaehigMitAuVon());
        assertEquals(LocalDateTime.of(2026, 10, 10, 8, 0), geladen.getTagWiederaufnahme());
        assertTrue(geladen.getArbeitsunfall());
    }

    // ------------------------------------------------------------------
    // findStammdatenById() / updateStammdaten()  –  1.3.1.2 "bearbeiten"
    // ------------------------------------------------------------------

    @Test
    void testFindStammdatenById() throws SQLException {
        // 1. Arrange: Mitarbeiter MIT Krankheitsdaten speichern
        Mitarbeiter m = fakeMitarbeiter("David", "Dummy", 990004);
        m.setWeitereArbeitgeber(List.of("Stadt Darmstadt"));
        m.setWeitereArbeitgeberEmails(List.of("personalamt@stadt.example.org"));
        fakeKrankheitsdaten(m);
        speichern(m);

        // 2. Act
        Mitarbeiter geladen = repo.findStammdatenById(m.getId());
        ausgeben("testFindStammdatenById", geladen);

        // 3. Assert: Stammdaten da, Krankheitsdaten und Bemerkung NICHT geladen
        assertEquals(m.getId(), geladen.getId());
        assertEquals("David", geladen.getVorname());
        assertEquals("Dummy", geladen.getNachname());
        assertEquals(990004, geladen.getPersonalnummer());
        assertEquals(List.of("Stadt Darmstadt"), geladen.getWeitereArbeitgeber());
        assertEquals(List.of("personalamt@stadt.example.org"), geladen.getWeitereArbeitgeberEmails());
        assertNull(geladen.getZuletztGearbeitet());
        assertNull(geladen.getArbeitsunfaehigMitAuVon());
        assertNull(geladen.getArbeitsunfall());
        assertNull(geladen.getBemerkung());

        // Unbekannte ID → null
        assertNull(repo.findStammdatenById(-1));
    }

    @Test
    void testUpdateStammdatenBehaeltKrankheitsdaten() throws SQLException {
        // 1. Arrange: Mitarbeiter mit laufender Krankmeldung (Krankheitsdaten gesetzt)
        Mitarbeiter m = fakeMitarbeiter("Eva", "Exempel", 990005);
        fakeKrankheitsdaten(m);
        speichern(m);

        // 2. Act: wie in der Maske 1.3.1.2 – nur Stammdaten laden, ändern, speichern
        Mitarbeiter bearbeitet = repo.findStammdatenById(m.getId());
        bearbeitet.setNachname("Exempel-Neu");
        bearbeitet.setPersonalnummer(990055);
        bearbeitet.setKostenstelle(320000);
        bearbeitet.setBeschaeftigter(false);
        bearbeitet.setAzubi(true);
        bearbeitet.setWeitereArbeitgeber(List.of("Fake GmbH", "Beispiel e.V."));
        bearbeitet.setWeitereArbeitgeberEmails(List.of("hr@fake-gmbh.example.org", "vorstand@beispiel.example.org"));
        repo.updateStammdaten(bearbeitet);

        Mitarbeiter geladen = repo.findById(m.getId());
        ausgeben("testUpdateStammdatenBehaeltKrankheitsdaten", geladen);

        // 3a. Assert: Stammdaten wurden geändert
        assertEquals("Eva", geladen.getVorname());
        assertEquals("Exempel-Neu", geladen.getNachname());
        assertEquals(990055, geladen.getPersonalnummer());
        assertEquals(320000, geladen.getKostenstelle());
        assertTrue(geladen.getAzubi());
        assertFalse(geladen.getBeschaeftigter());
        assertEquals(List.of("Fake GmbH", "Beispiel e.V."), geladen.getWeitereArbeitgeber());
        assertEquals(List.of("hr@fake-gmbh.example.org", "vorstand@beispiel.example.org"),
                geladen.getWeitereArbeitgeberEmails());

        // 3b. Assert: Krankheitsdaten und Bemerkung der laufenden Meldung sind NICHT verloren gegangen
        assertEquals(LocalDateTime.of(2026, 9, 29, 16, 0), geladen.getZuletztGearbeitet());
        assertEquals(LocalDate.of(2026, 10, 2), geladen.getArbeitsunfaehigMitAuVon());
        assertEquals(LocalDate.of(2026, 10, 9), geladen.getArbeitsunfaehigMitAuBis());
        assertTrue(geladen.getArbeitsunfall());
        assertTrue(geladen.getDurchDritteVerursacht());
        assertEquals("Fake-Bemerkung: Verlängerung", geladen.getBemerkung());
    }

    // ------------------------------------------------------------------
    // findAll() / findAllForStammdaten()  –  1.3.1.3 "Übersicht"
    // ------------------------------------------------------------------

    @Test
    void testFindAllSortiertNachNachnameUndVorname() throws SQLException {
        // 1. Arrange: absichtlich in "falscher" Reihenfolge speichern
        Mitarbeiter c = fakeMitarbeiter("Zoe", "Testsortierung", 990013);
        Mitarbeiter b = fakeMitarbeiter("Anton", "Testsortierung", 990012);
        Mitarbeiter a = fakeMitarbeiter("Moritz", "Testaal", 990011);
        speichern(c);
        speichern(b);
        speichern(a);

        // 2. Act: beide Übersichts-Methoden prüfen
        for (List<Mitarbeiter> liste : List.of(repo.findAll(), repo.findAllForStammdaten())) {
            List<Integer> ids = liste.stream().map(Mitarbeiter::getId).toList();

            // 3. Assert: Nachname zuerst, bei gleichem Nachnamen der Vorname
            assertTrue(ids.contains(a.getId()) && ids.contains(b.getId()) && ids.contains(c.getId()));
            assertTrue(ids.indexOf(a.getId()) < ids.indexOf(b.getId()), "Testaal vor Testsortierung");
            assertTrue(ids.indexOf(b.getId()) < ids.indexOf(c.getId()), "Anton vor Zoe");
        }
    }

    // ------------------------------------------------------------------
    // existsPersonalnummer()  –  Prüfung vor dem Speichern
    // ------------------------------------------------------------------

    @Test
    void testExistsPersonalnummer() throws SQLException {
        int nummer = 990021;

        // Vor dem Speichern ist die Nummer frei (beim Neuanlegen ausserId = 0)
        assertFalse(repo.existsPersonalnummer(nummer, 0));

        Mitarbeiter m = fakeMitarbeiter("Felix", "Fiktiv", nummer);
        speichern(m);

        // Neuanlegen eines weiteren Mitarbeiters mit derselben Nummer → bereits vergeben
        assertTrue(repo.existsPersonalnummer(nummer, 0));
        // Bearbeiten desselben Mitarbeiters → seine eigene Nummer zählt nicht als Duplikat
        assertFalse(repo.existsPersonalnummer(nummer, m.getId()));
    }

    // ------------------------------------------------------------------
    // delete() / resetKrankheitsdaten()
    // ------------------------------------------------------------------

    @Test
    void testDelete() throws SQLException {
        Mitarbeiter m = fakeMitarbeiter("Greta", "Geloescht", 990031);
        speichern(m);
        assertNotNull(repo.findById(m.getId()));

        repo.delete(m.getId());

        assertNull(repo.findById(m.getId()));
        assertNull(repo.findStammdatenById(m.getId()));
    }

    @Test
    void testDeleteLoeschtAuchMeldung() throws SQLException {
        // ON DELETE CASCADE: Meldung des Mitarbeiters wird beim Löschen automatisch mitgelöscht
        MeldungRepository meldungRepo = new MeldungRepository();
        Mitarbeiter m = fakeMitarbeiter("Hans", "Kaskade", 990032);
        speichern(m);

        ohneAttest meldung = new ohneAttest();
        meldung.setMitarbeiter(m);
        meldung.setSachbearbeiter(List.of("Fake Sachbearbeiterin"));
        meldungRepo.saveOrUpdate(meldung);
        assertNotNull(meldungRepo.findByMitarbeiterId(m.getId()));

        repo.delete(m.getId());

        assertNull(meldungRepo.findByMitarbeiterId(m.getId()));
    }

    @Test
    void testResetKrankheitsdaten() throws SQLException {
        // 1. Arrange
        Mitarbeiter m = fakeMitarbeiter("Ida", "Zurueck", 990041);
        m.setWeitereArbeitgeber(List.of("Fake GmbH"));
        fakeKrankheitsdaten(m);
        m.setTagWiederaufnahme(LocalDateTime.of(2026, 10, 10, 8, 0));
        speichern(m);

        // 2. Act
        repo.resetKrankheitsdaten(m.getId());
        Mitarbeiter geladen = repo.findById(m.getId());
        ausgeben("testResetKrankheitsdaten", geladen);

        // 3a. Assert: alle Krankheitsfelder leer bzw. FALSE
        assertNull(geladen.getZuletztGearbeitet());
        assertNull(geladen.getTagWiederaufnahme());
        assertNull(geladen.getArbeitsunfaehigOhneAuVon());
        assertNull(geladen.getArbeitsunfaehigOhneAuBis());
        assertNull(geladen.getArbeitsunfaehigMitAuVon());
        assertNull(geladen.getArbeitsunfaehigMitAuBis());
        assertFalse(geladen.getEigenverschulden());
        assertFalse(geladen.getArbeitsunfall());
        assertFalse(geladen.getDurchDritteVerursacht());

        // 3b. Assert: Stammdaten (und – so wie aktuell implementiert – die Bemerkung) bleiben
        assertEquals("Ida", geladen.getVorname());
        assertEquals(990041, geladen.getPersonalnummer());
        assertEquals(List.of("Fake GmbH"), geladen.getWeitereArbeitgeber());
        assertEquals("Fake-Bemerkung: Verlängerung", geladen.getBemerkung());
    }
}