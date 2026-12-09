package service;

import database.DatabaseManager;
import database.EinstellungenRepository;
import database.MeldungRepository;
import database.MitarbeiterRepository;
import database.PdMitarbeiterRepository;
import database.SachbearbeiterRepository;
import model.Einstellungen;
import model.Gesundmeldung;
import model.Mitarbeiter;
import model.PD_Mitarbeiter;
import model.Sachbearbeiter;
import model.ohneAttest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import service.StammdatenService.Gruppe;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Tests für die Prüf-Schicht der Stammdaten.
 * Gleiches Muster wie die Repository-Tests: nur fiktive Daten, im Test angelegte
 * Datensätze werden nach jedem Test wieder gelöscht.
 */
class StammdatenServiceTest {

    private final StammdatenService service = new StammdatenService();

    // Direkter Zugriff nur fürs Vorbereiten und Aufräumen der Testdaten
    private final MitarbeiterRepository mitarbeiterRepo = new MitarbeiterRepository();
    private final PdMitarbeiterRepository pdRepo = new PdMitarbeiterRepository();
    private final SachbearbeiterRepository sachbearbeiterRepo = new SachbearbeiterRepository();
    private final EinstellungenRepository einstellungenRepo = new EinstellungenRepository();
    private Einstellungen gesichert;

    private final List<Integer> mitarbeiterIds = new ArrayList<>();
    private final List<Integer> pdIds = new ArrayList<>();
    private final List<Integer> sachbearbeiterIds = new ArrayList<>();

    @BeforeAll
    static void initDb() {
        // Stellt sicher, dass die Tabellen existieren
        DatabaseManager.initDatabase();
    }

    @BeforeEach
    void einstellungenSichern() throws SQLException {
        // Die Tests ändern die Standard-Zuständigkeit – echte Einstellungen danach wiederherstellen
        gesichert = einstellungenRepo.load();
    }

    @AfterEach
    void cleanup() throws SQLException {
        einstellungenRepo.save(gesichert);
        // Räumt nach dem Test nur die im Test angelegten Datensätze wieder auf
        for (int id : mitarbeiterIds) mitarbeiterRepo.delete(id);
        for (int id : pdIds) pdRepo.delete(id);
        for (int id : sachbearbeiterIds) sachbearbeiterRepo.delete(id);
        mitarbeiterIds.clear();
        pdIds.clear();
        sachbearbeiterIds.clear();
    }

    // ------------------------------------------------------------------
    // Fake-Daten (nur fiktive Personen – niemals echte Daten verwenden!)
    // ------------------------------------------------------------------

    /** Gültiger fiktiver Mitarbeiter (Beschäftigte, ohne weitere Arbeitgeber). */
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
        m.setWeitereArbeitgeberEmails(new ArrayList<>());
        return m;
    }

    /** Gültige fiktive Person aus dem Personaldezernat. */
    private PD_Mitarbeiter fakePd(String vorname, String nachname, boolean angestellte, boolean beamte) {
        PD_Mitarbeiter pd = new PD_Mitarbeiter();
        pd.setVorname(vorname);
        pd.setNachname(nachname);
        pd.setAnrede("Frau");
        pd.setEmail(vorname.toLowerCase() + "." + nachname.toLowerCase() + "@example.org");
        pd.setZustaendigkeitAngestellter(angestellte);
        pd.setZustaendigkeitBeamte(beamte);
        return pd;
    }

    /** Gültige fiktive Sachbearbeiterin. */
    private Sachbearbeiter fakeSachbearbeiter(String vorname, String nachname) {
        Sachbearbeiter sb = new Sachbearbeiter();
        sb.setVorname(vorname);
        sb.setNachname(nachname);
        sb.setTelefonnummer("06151 16-00000");
        return sb;
    }

    private void mitarbeiterAnlegen(Mitarbeiter m) throws Exception {
        service.mitarbeiterAnlegen(m);
        mitarbeiterIds.add(m.getId());
    }

    private void pdAnlegen(PD_Mitarbeiter pd) throws Exception {
        service.pdAnlegen(pd);
        pdIds.add(pd.getId());
    }

    private void ausgeben(String titel, List<String> meldungen) {
        System.out.println("=== " + titel + " ===");
        meldungen.forEach(t -> System.out.println("- " + t));
    }

    /** Erwartet eine ValidierungException und gibt ihre Fehlerliste zurück. */
    private List<String> erwarteFehler(Aufruf aufruf) throws SQLException {
        try {
            aufruf.ausfuehren();
        } catch (ValidierungException e) {
            return e.getFehler();
        }
        throw new AssertionError("Es wurde eine ValidierungException erwartet");
    }

    @FunctionalInterface
    private interface Aufruf {
        void ausfuehren() throws ValidierungException, SQLException;
    }

    private static boolean enthaelt(List<String> fehler, String textteil) {
        return fehler.stream().anyMatch(f -> f.contains(textteil));
    }

    // ==================================================================
    // Mitarbeiter
    // ==================================================================

    @Test
    void testGueltigerMitarbeiterHatKeineFehlerUndWirdGespeichert() throws Exception {
        Mitarbeiter m = fakeMitarbeiter("Erika", "Servicefall", 980001);
        m.setWeitereArbeitgeber(List.of("Fake GmbH"));
        m.setWeitereArbeitgeberEmails(List.of("hr@fake-gmbh.example.org"));

        assertTrue(service.pruefeMitarbeiter(m).isEmpty());

        mitarbeiterAnlegen(m);
        assertTrue(m.getId() > 0);
        assertEquals("Servicefall", service.mitarbeiterLaden(m.getId()).getNachname());
    }

    @Test
    void testPflichtfelderFehlen() throws SQLException {
        Mitarbeiter m = new Mitarbeiter(); // alles leer
        m.setBeschaeftigter(true);

        List<String> fehler = erwarteFehler(() -> service.mitarbeiterAnlegen(m));
        ausgeben("testPflichtfelderFehlen", fehler);

        assertEquals(4, fehler.size());
        assertTrue(enthaelt(fehler, "Vornamen"));
        assertTrue(enthaelt(fehler, "Nachnamen"));
        assertTrue(enthaelt(fehler, "Personalnummer"));
        assertTrue(enthaelt(fehler, "Kostenstelle"));
        assertEquals(0, m.getId(), "Ungültige Daten dürfen nicht gespeichert werden");
    }

    @Test
    void testGenauEinStatus() throws SQLException {
        // Kein Status gewählt
        Mitarbeiter ohneStatus = fakeMitarbeiter("Kein", "Status", 980002);
        ohneStatus.setBeschaeftigter(false);
        assertTrue(enthaelt(service.pruefeMitarbeiter(ohneStatus), "genau einen Status"));

        // Zwei Status gewählt
        Mitarbeiter zweiStatus = fakeMitarbeiter("Zwei", "Status", 980003);
        zweiStatus.setBeamter(true);
        assertTrue(enthaelt(service.pruefeMitarbeiter(zweiStatus), "genau einen Status"));

        // Genau einer – jede Variante ist gültig
        for (int i = 0; i < 3; i++) {
            Mitarbeiter einStatus = fakeMitarbeiter("Ein", "Status", 980004);
            einStatus.setAzubi(i == 0);
            einStatus.setBeschaeftigter(i == 1);
            einStatus.setBeamter(i == 2);
            assertTrue(service.pruefeMitarbeiter(einStatus).isEmpty());
        }
    }

    @Test
    void testDoppeltePersonalnummer() throws Exception {
        Mitarbeiter erster = fakeMitarbeiter("Anna", "Erste", 980011);
        mitarbeiterAnlegen(erster);

        // Neuer Mitarbeiter mit derselben Nummer → abgelehnt
        Mitarbeiter zweiter = fakeMitarbeiter("Berta", "Zweite", 980011);
        List<String> fehler = erwarteFehler(() -> service.mitarbeiterAnlegen(zweiter));
        ausgeben("testDoppeltePersonalnummer", fehler);
        assertTrue(enthaelt(fehler, "bereits"));

        // Denselben Mitarbeiter mit seiner eigenen Nummer ändern → erlaubt
        erster.setNachname("Erste-Neu");
        service.mitarbeiterAendern(erster);
        assertEquals("Erste-Neu", service.mitarbeiterLaden(erster.getId()).getNachname());
    }

    @Test
    void testWeitereArbeitgeberBrauchenGueltigeEmail() throws SQLException {
        // Arbeitgeber ohne E-Mail
        Mitarbeiter ohneEmail = fakeMitarbeiter("Carl", "Cc", 980021);
        ohneEmail.setWeitereArbeitgeber(List.of("Fake GmbH"));
        assertTrue(enthaelt(service.pruefeMitarbeiter(ohneEmail), "genau eine E-Mail-Adresse"));

        // Ungültige E-Mail
        Mitarbeiter falscheEmail = fakeMitarbeiter("Carl", "Cc", 980021);
        falscheEmail.setWeitereArbeitgeber(List.of("Fake GmbH"));
        falscheEmail.setWeitereArbeitgeberEmails(List.of("keine-adresse"));
        assertTrue(enthaelt(service.pruefeMitarbeiter(falscheEmail), "ungültig"));

        // Semikolon im Namen würde die Liste in der Datenbank zerstören
        Mitarbeiter semikolon = fakeMitarbeiter("Carl", "Cc", 980021);
        semikolon.setWeitereArbeitgeber(List.of("Fake; GmbH"));
        semikolon.setWeitereArbeitgeberEmails(List.of("hr@fake.example.org"));
        assertTrue(enthaelt(service.pruefeMitarbeiter(semikolon), "Semikolon"));
    }

    @Test
    void testAendernBehaeltKrankheitsdaten() throws Exception {
        // 1. Arrange: Mitarbeiter mit laufender Krankmeldung
        Mitarbeiter m = fakeMitarbeiter("Dora", "Krank", 980031);
        mitarbeiterAnlegen(m);
        Mitarbeiter mitKrankheit = mitarbeiterRepo.findById(m.getId());
        mitKrankheit.setArbeitsunfaehigMitAuVon(LocalDate.of(2026, 10, 2));
        mitKrankheit.setArbeitsunfall(true);
        mitarbeiterRepo.update(mitKrankheit);

        // 2. Act: über die Bearbeiten-Maske nur die Kostenstelle ändern
        Mitarbeiter bearbeitet = service.mitarbeiterLaden(m.getId());
        bearbeitet.setKostenstelle(310000);
        service.mitarbeiterAendern(bearbeitet);

        // 3. Assert
        Mitarbeiter geladen = mitarbeiterRepo.findById(m.getId());
        assertEquals(310000, geladen.getKostenstelle());
        assertEquals(LocalDate.of(2026, 10, 2), geladen.getArbeitsunfaehigMitAuVon());
        assertTrue(geladen.getArbeitsunfall());
    }

    @Test
    void testAendernNichtGespeicherterMitarbeiter() throws SQLException {
        Mitarbeiter nieGespeichert = fakeMitarbeiter("Geist", "Nirgends", 980041);
        assertTrue(enthaelt(erwarteFehler(() -> service.mitarbeiterAendern(nieGespeichert)), "nicht (mehr) gespeichert"));
    }

    @Test
    void testUebersichtUndAnzeigename() throws Exception {
        Mitarbeiter m = fakeMitarbeiter("Emil", "Dropdown", 980051);
        mitarbeiterAnlegen(m);

        List<Integer> ids = service.mitarbeiterUebersicht().stream().map(Mitarbeiter::getId).toList();
        assertTrue(ids.contains(m.getId()));
        assertEquals("Dropdown, Emil (980051)", StammdatenService.anzeigename(m));
    }

    @Test
    void testLoeschWarnungMitarbeiter() throws Exception {
        MeldungRepository meldungRepo = new MeldungRepository();
        Mitarbeiter m = fakeMitarbeiter("Fritz", "Warnung", 980061);
        mitarbeiterAnlegen(m);

        // Ohne Meldung → keine Warnung
        assertNull(service.loeschWarnungMitarbeiter(m.getId()));

        // Offene Krankmeldung → Warnung "krankgemeldet"
        ohneAttest offen = new ohneAttest();
        offen.setMitarbeiter(m);
        offen.setSachbearbeiter(List.of("Fake Sachbearbeiterin"));
        meldungRepo.saveOrUpdate(offen);
        String warnungOffen = service.loeschWarnungMitarbeiter(m.getId());
        ausgeben("testLoeschWarnungMitarbeiter", List.of(warnungOffen));
        assertTrue(warnungOffen.contains("krankgemeldet"));

        // Abgeschlossene Meldung (Gesundmeldung) → Warnung "abgeschlossene Meldung"
        Gesundmeldung gesund = new Gesundmeldung();
        gesund.setMitarbeiter(m);
        gesund.setSachbearbeiter(List.of("Fake Sachbearbeiterin"));
        meldungRepo.saveOrUpdate(gesund);
        assertTrue(service.loeschWarnungMitarbeiter(m.getId()).contains("abgeschlossene Meldung"));

        // Löschen über den Service entfernt Mitarbeiter und Meldung
        service.mitarbeiterLoeschen(m.getId());
        assertNull(service.mitarbeiterLaden(m.getId()));
        assertNull(meldungRepo.findByMitarbeiterId(m.getId()));
    }

    // ==================================================================
    // Personaldezernat
    // ==================================================================

    @Test
    void testGueltigePdPersonWirdGespeichert() throws Exception {
        PD_Mitarbeiter pd = fakePd("Petra", "Servicepd", true, false);
        assertTrue(service.pruefePdMitarbeiter(pd).isEmpty());

        pdAnlegen(pd);
        PD_Mitarbeiter geladen = service.pdLaden(pd.getId());
        assertEquals("Frau", geladen.getAnrede());
        assertTrue(service.pdUebersicht().stream().anyMatch(p -> p.getId() == pd.getId()));
    }

    @Test
    void testUngueltigePdPerson() throws SQLException {
        PD_Mitarbeiter pd = fakePd("", "", false, false);
        pd.setAnrede("Hallo");
        pd.setEmail("kein-at-zeichen.example.org");

        List<String> fehler = erwarteFehler(() -> service.pdAnlegen(pd));
        ausgeben("testUngueltigePdPerson", fehler);

        assertEquals(5, fehler.size());
        assertTrue(enthaelt(fehler, "Vornamen"));
        assertTrue(enthaelt(fehler, "Nachnamen"));
        assertTrue(enthaelt(fehler, "Anrede"));
        assertTrue(enthaelt(fehler, "ungültig"));
        assertTrue(enthaelt(fehler, "Zuständigkeit"));

        // Keine Anrede gewählt (null) → normale Fehlermeldung statt Absturz
        PD_Mitarbeiter ohneAnrede = fakePd("Nora", "Ohneanrede", true, false);
        ohneAnrede.setAnrede(null);
        assertTrue(enthaelt(service.pruefePdMitarbeiter(ohneAnrede), "Anrede"));

        // Leere E-Mail hat eine eigene Meldung
        PD_Mitarbeiter ohneEmail = fakePd("Olaf", "Ohnemail", true, false);
        ohneEmail.setEmail(" ");
        assertTrue(enthaelt(service.pruefePdMitarbeiter(ohneEmail), "Bitte eine E-Mail-Adresse"));
    }

    @Test
    void testPdAendern() throws Exception {
        PD_Mitarbeiter pd = fakePd("Paul", "Aenderung", true, false);
        pdAnlegen(pd);

        pd.setAnrede("Herrn");
        pd.setEmail("paul.neu@example.org");
        service.pdAendern(pd);

        PD_Mitarbeiter geladen = service.pdLaden(pd.getId());
        assertEquals("Herrn", geladen.getAnrede());
        assertEquals("paul.neu@example.org", geladen.getEmail());

        // Ungültige Änderung wird abgelehnt und nicht gespeichert
        pd.setEmail("kaputt");
        erwarteFehler(() -> service.pdAendern(pd));
        assertEquals("paul.neu@example.org", service.pdLaden(pd.getId()).getEmail());
    }

    @Test
    void testKeineLoeschWarnungWennAndereZustaendigSind() throws Exception {
        // Zwei Personen für beide Gruppen → nach dem Löschen einer bleibt die andere zuständig
        PD_Mitarbeiter a = fakePd("Anke", "Doppelt", true, true);
        PD_Mitarbeiter b = fakePd("Bernd", "Doppelt", true, true);
        pdAnlegen(a);
        pdAnlegen(b);

        assertNull(service.loeschWarnungPd(a.getId()));
    }

    @Test
    void testLoeschWarnungWennLetzteZustaendigePerson() throws Exception {
        // Nur aussagekräftig, wenn die Datenbank sonst niemanden für Beamte enthält
        assumeTrue(pdRepo.findAll().stream().noneMatch(p -> Boolean.TRUE.equals(p.getZustaendigkeitBeamte())),
                "In der Datenbank ist bereits jemand für Beamte zuständig – Test übersprungen");

        PD_Mitarbeiter einzige = fakePd("Kathrin", "Einzigbeamt", false, true);
        pdAnlegen(einzige);

        String warnung = service.loeschWarnungPd(einzige.getId());
        ausgeben("testLoeschWarnungWennLetzteZustaendigePerson", List.of(warnung));
        assertTrue(warnung.contains("Beamte"));
        assertFalse(warnung.contains("Angestellte"), "Für Angestellte war schon vorher niemand da – keine neue Lücke");
    }

    @Test
    void testAenderungsWarnungPd() throws Exception {
        assumeTrue(pdRepo.findAll().stream().noneMatch(p -> Boolean.TRUE.equals(p.getZustaendigkeitAngestellter())),
                "In der Datenbank ist bereits jemand für Angestellte zuständig – Test übersprungen");

        PD_Mitarbeiter pd = fakePd("Sandra", "Einzigangestellt", true, false);
        pdAnlegen(pd);

        // Zuständigkeit wechseln → für Angestellte wäre niemand mehr da
        pd.setZustaendigkeitAngestellter(false);
        pd.setZustaendigkeitBeamte(true);
        String warnung = service.aenderungsWarnungPd(pd);
        assertTrue(warnung.contains("Angestellte"));

        // Unveränderte Person → keine Warnung
        assertNull(service.aenderungsWarnungPd(service.pdLaden(pd.getId())));
    }

    @Test
    void testZustaendigeFuer() throws Exception {
        PD_Mitarbeiter beamte = fakePd("Bea", "Servicebeamt", false, true);
        pdAnlegen(beamte);

        Mitarbeiter beamter = fakeMitarbeiter("Max", "Beamter", 980071);
        beamter.setBeschaeftigter(false);
        beamter.setBeamter(true);

        service.standardFestlegen(Gruppe.BEAMTE, beamte.getId());
        // Genau eine Person bekommt die Meldung
        assertEquals(List.of(beamte.getId()), service.zustaendigeFuer(beamter).stream().map(PD_Mitarbeiter::getId).toList());
        assertFalse(service.zustaendigeFuer(fakeMitarbeiter("Max", "Angestellt", 980072)).stream()
                .anyMatch(p -> p.getId() == beamte.getId()));
    }

    @Test
    void testStandardFestlegen() throws Exception {
        PD_Mitarbeiter a = fakePd("Anna", "Testzustaendig", true, false);
        PD_Mitarbeiter b = fakePd("Bert", "Testzustaendig", true, true);
        pdAnlegen(a);
        pdAnlegen(b);

        service.standardFestlegen(Gruppe.ANGESTELLTE, b.getId());
        assertTrue(service.standardFestgelegt(Gruppe.ANGESTELLTE));
        assertEquals(b.getId(), service.standardFuer(Gruppe.ANGESTELLTE).getId());
        assertEquals(List.of(b.getId()), service.zustaendigeFuer(fakeMitarbeiter("Max", "Angestellt", 980073))
                .stream().map(PD_Mitarbeiter::getId).toList());

        service.standardFestlegen(Gruppe.ANGESTELLTE, a.getId());
        assertEquals(a.getId(), service.standardFuer(Gruppe.ANGESTELLTE).getId());

        // Nur wer für die Gruppe zuständig ist, kann Standard werden
        ValidierungException ex = assertThrows(ValidierungException.class, () -> service.standardFestlegen(Gruppe.BEAMTE, a.getId()));
        assertTrue(ex.getFehler().get(0).contains("nicht für Beamte zuständig"));
    }

    @Test
    void testStandardVerschwindetMitZustaendigkeit() throws Exception {
        PD_Mitarbeiter a = fakePd("Anna", "Testwechsel", true, true);
        pdAnlegen(a);
        service.standardFestlegen(Gruppe.BEAMTE, a.getId());

        // Zuständigkeit für Beamte entzogen → Festlegung fällt weg
        a.setZustaendigkeitBeamte(false);
        service.pdAendern(a);
        assertNull(einstellungenRepo.load().getStandardPdBeamte());
        assertFalse(service.standardFestgelegt(Gruppe.BEAMTE));

        // Gelöscht → Festlegung für Angestellte fällt ebenfalls weg
        service.standardFestlegen(Gruppe.ANGESTELLTE, a.getId());
        service.pdLoeschen(a.getId());
        assertNull(einstellungenRepo.load().getStandardPdAngestellte());
    }

    // ==================================================================
    // Sachbearbeiter
    // ==================================================================

    @Test
    void testSachbearbeiterAnlegenAendernLoeschen() throws Exception {
        Sachbearbeiter sb = fakeSachbearbeiter("Sabine", "Servicesb");
        service.sachbearbeiterAnlegen(sb);
        sachbearbeiterIds.add(sb.getId());
        assertTrue(service.sachbearbeiterUebersicht().stream().anyMatch(s -> s.getId() == sb.getId()));

        sb.setTelefonnummer("+49 6151 16-99999");
        service.sachbearbeiterAendern(sb);
        assertEquals("+49 6151 16-99999", service.sachbearbeiterLaden(sb.getId()).getTelefonnummer());

        service.sachbearbeiterLoeschen(sb.getId());
        assertNull(service.sachbearbeiterLaden(sb.getId()));
    }

    @Test
    void testSachbearbeiterTelefonnummer() throws SQLException {
        Sachbearbeiter ohne = fakeSachbearbeiter("Tina", "Ohnetelefon");
        ohne.setTelefonnummer("");
        List<String> fehler = erwarteFehler(() -> service.sachbearbeiterAnlegen(ohne));
        ausgeben("testSachbearbeiterTelefonnummer", fehler);
        assertTrue(enthaelt(fehler, "Bitte eine Telefonnummer"));

        Sachbearbeiter buchstaben = fakeSachbearbeiter("Tina", "Buchstaben");
        buchstaben.setTelefonnummer("sechs-eins-fünf");
        assertTrue(enthaelt(service.pruefeSachbearbeiter(buchstaben), "nur Ziffern"));

        for (String gueltig : List.of("06151 16-12345", "+49 (0)6151/16-12345", "16-12345")) {
            Sachbearbeiter sb = fakeSachbearbeiter("Tina", "Gueltig");
            sb.setTelefonnummer(gueltig);
            assertTrue(service.pruefeSachbearbeiter(sb).isEmpty(), gueltig);
        }
    }
}
