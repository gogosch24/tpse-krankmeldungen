package service;

import database.DatabaseManager;
import database.EinstellungenRepository;
import database.MeldungRepository;
import database.MitarbeiterRepository;
import model.Einstellungen;
import model.Gesundmeldung;
import model.Mitarbeiter;
import model.mitAttest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests für Löschfristen. Nur fiktive Personen; geprüft und gelöscht werden ausschließlich die im Test
 * angelegten Meldungen (aufraeumen() wird nicht aufgerufen, damit echte Daten unberührt bleiben).
 */
class LoeschServiceTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 9);

    private final LoeschService service = new LoeschService();
    private final MitarbeiterRepository mitarbeiterRepo = new MitarbeiterRepository();
    private final MeldungRepository meldungRepo = new MeldungRepository();
    private final EinstellungenRepository einstellungenRepo = new EinstellungenRepository();

    private final List<Integer> ids = new ArrayList<>();
    private Einstellungen gesichert;
    private Path ordner;

    @BeforeAll
    static void initDb() {
        DatabaseManager.initDatabase();
    }

    @BeforeEach
    void vorbereiten() throws Exception {
        gesichert = einstellungenRepo.load();
        ordner = Files.createTempDirectory("loesch-test-");
    }

    @AfterEach
    void aufraeumen() throws Exception {
        einstellungenRepo.save(gesichert);
        for (int id : ids) mitarbeiterRepo.delete(id);
        try (Stream<Path> s = Files.walk(ordner)) {
            for (Path p : s.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        }
    }

    /** Fiktiver Mitarbeiter, der am angegebenen Tag zurückgekommen ist. */
    private Mitarbeiter mitarbeiter(String nachname, int nummer, LocalDate zurueck) throws SQLException {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname("Test");
        m.setNachname(nachname);
        m.setPersonalnummer(nummer);
        m.setKostenstelle(300000);
        m.setBeschaeftigter(true);
        m.setAzubi(false);
        m.setBeamter(false);
        m.setArbeitsunfaehigOhneAuVon(zurueck.minusDays(3));
        m.setArbeitsunfaehigOhneAuBis(zurueck.minusDays(1));
        m.setTagWiederaufnahme(zurueck.atStartOfDay());
        mitarbeiterRepo.save(m);
        ids.add(m.getId());
        return mitarbeiterRepo.findById(m.getId());
    }

    private void abgeschlossen(Mitarbeiter m) throws SQLException {
        Gesundmeldung g = new Gesundmeldung();
        g.setMitarbeiter(m);
        g.setSachbearbeiter(List.of("Test Bearbeiterin"));
        meldungRepo.saveOrUpdate(g);
    }

    private Path pdf(Mitarbeiter m, String name) throws IOException, SQLException {
        Path p = Files.writeString(ordner.resolve(name), "%PDF-Test");
        service.dateiMerken(m.getId(), p);
        return p;
    }

    private boolean faellig(Mitarbeiter m, int frist) throws SQLException {
        return service.faellige(HEUTE, frist).stream().anyMatch(f -> f.mitarbeiter().getId() == m.getId());
    }

    @Test
    void fristBeginntAmTagDerWiederaufnahme() throws Exception {
        Mitarbeiter alt = mitarbeiter("Loeschalt", 990101, HEUTE.minusDays(31));
        Mitarbeiter genau = mitarbeiter("Loeschgenau", 990102, HEUTE.minusDays(30));
        abgeschlossen(alt);
        abgeschlossen(genau);

        assertTrue(faellig(alt, 30), "31 Tage nach Rückkehr ist die 30-Tage-Frist abgelaufen");
        assertFalse(faellig(genau, 30), "am 30. Tag wird noch nicht gelöscht");
        assertFalse(faellig(alt, 31));
        assertEquals(HEUTE, LoeschService.loeschenAb(meldungRepo.findByMitarbeiterId(alt.getId()), 30));
        assertTrue(service.faellige(HEUTE, null).isEmpty(), "ohne Frist wird nie etwas gelöscht");
    }

    @Test
    void offeneMeldungWirdNieFaellig() throws Exception {
        Mitarbeiter m = mitarbeiter("Loeschoffen", 990103, HEUTE.minusDays(400));
        mitAttest offen = new mitAttest();
        offen.setMitarbeiter(m);
        meldungRepo.saveOrUpdate(offen);
        assertFalse(faellig(m, 1));
        assertNull(LoeschService.loeschenAb(meldungRepo.findByMitarbeiterId(m.getId()), 1));
    }

    @Test
    void meldungLoeschenEntferntPdfsUndSetztKrankheitsdatenZurueck() throws Exception {
        Mitarbeiter m = mitarbeiter("Loeschpdf", 990104, HEUTE.minusDays(60));
        abgeschlossen(m);
        Path km = pdf(m, "Krankmeldung.pdf");
        Path gm = pdf(m, "Gesundmeldung.pdf");
        service.dateiMerken(m.getId(), gm); // doppelt eintragen schadet nicht
        assertEquals(2, service.anzahlDateien(m.getId()));

        LoeschService.Ergebnis e = service.meldungLoeschen(m.getId());
        assertEquals(1, e.meldungen());
        assertEquals(2, e.dateien());
        assertTrue(e.vollstaendig());
        assertFalse(Files.exists(km));
        assertFalse(Files.exists(gm));
        assertNull(meldungRepo.findByMitarbeiterId(m.getId()));
        assertEquals(0, service.anzahlDateien(m.getId()));
        // Stammdaten bleiben, Krankheitsdaten sind weg
        Mitarbeiter danach = mitarbeiterRepo.findById(m.getId());
        assertNotNull(danach);
        assertNull(danach.getTagWiederaufnahme());
    }

    @Test
    void loeschtAuchAeltereDateienUndExportierteKopie() throws Exception {
        // Ablage des Programms = Testordner
        Path ablage = Files.createDirectories(ordner.resolve("ablage"));
        Einstellungen e = einstellungenRepo.load();
        e.setSpeicherort(ablage);
        einstellungenRepo.save(e);

        Mitarbeiter m = mitarbeiter("Loeschfinder", 990106, HEUTE.minusDays(60));
        abgeschlossen(m);
        // ältere Datei aus der Zeit vor dem Merken: nur am Namen erkennbar
        Path alt = Files.writeString(ablage.resolve("2026-12-01_Krankmeldung-mit-Attest_Loeschfinder_Test.pdf"), "%PDF");
        // Kopie über "PDF speichern …" in einem eigenen Ordner: eingetragen
        Path kopie = Files.writeString(Files.createDirectories(ordner.resolve("Dokumente")).resolve("Meine Kopie.pdf"), "%PDF");
        service.dateiMerken(m.getId(), kopie);
        // Datei einer anderen Person und eine fremde Datei bleiben
        Path andere = Files.writeString(ablage.resolve("2026-12-01_Gesundmeldung_Andere_Test.pdf"), "%PDF");
        Path fremd = Files.writeString(ablage.resolve("Notizen.pdf"), "%PDF");

        assertEquals(2, service.dateienZu(m.getId()).size());
        LoeschService.Ergebnis erg = service.meldungLoeschen(m.getId());
        assertEquals(2, erg.dateien());
        assertFalse(Files.exists(alt));
        assertFalse(Files.exists(kopie));
        assertTrue(Files.exists(andere));
        assertTrue(Files.exists(fremd));
    }

    @Test
    void dateinameWirdDerPersonZugeordnet() {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname("Pia");
        m.setNachname("Stickel");
        assertTrue(PdfFormularService.gehoertZu("2026-12-09_Gesundmeldung_Stickel_Pia.pdf", m));
        assertTrue(PdfFormularService.gehoertZu("2026-12-09_Krankmeldung-mit-Attest_Stickel_Pia.pdf", m));
        assertTrue(PdfFormularService.gehoertZu("2026-12-09_Krank-und-Gesundmeldung_Stickel_Pia.pdf", m));
        assertFalse(PdfFormularService.gehoertZu("2026-12-09_Gesundmeldung_Stickel_Piaa.pdf", m));
        assertFalse(PdfFormularService.gehoertZu("2026-12-09_Gesundmeldung_Willems_Emily.pdf", m));
        assertFalse(PdfFormularService.gehoertZu("Stickel_Pia.pdf", m));
    }

    @Test
    void schonFehlendeDateiStoertNicht() throws Exception {
        Mitarbeiter m = mitarbeiter("Loeschweg", 990105, HEUTE.minusDays(60));
        abgeschlossen(m);
        Path p = pdf(m, "weg.pdf");
        Files.delete(p); // von Hand gelöscht
        LoeschService.Ergebnis e = service.meldungLoeschen(m.getId());
        assertEquals(1, e.meldungen());
        assertEquals(0, e.dateien());
        assertTrue(e.vollstaendig());
    }

    @Test
    void fristWirdGeprueftUndGespeichert() throws Exception {
        assertTrue(LoeschService.pruefeFrist("").isEmpty());
        assertTrue(LoeschService.pruefeFrist("30").isEmpty());
        assertFalse(LoeschService.pruefeFrist("0").isEmpty());
        assertFalse(LoeschService.pruefeFrist("abc").isEmpty());
        assertFalse(LoeschService.pruefeFrist("99999").isEmpty());

        service.fristSpeichern(45);
        assertEquals(45, service.frist());
        service.fristSpeichern(null);
        assertNull(service.frist());
        assertThrows(ValidierungException.class, () -> service.fristSpeichern(-3));
    }

    @Test
    void stichtagOhneWiederaufnahmeIstLetzterKrankheitstag() {
        Mitarbeiter m = new Mitarbeiter();
        m.setArbeitsunfaehigOhneAuBis(LocalDate.of(2026, 3, 3));
        m.setArbeitsunfaehigMitAuBis(LocalDate.of(2026, 3, 20));
        assertEquals(LocalDate.of(2026, 3, 20), LoeschService.stichtag(m));
        m.setTagWiederaufnahme(LocalDateTime.of(2026, 3, 23, 0, 0));
        assertEquals(LocalDate.of(2026, 3, 23), LoeschService.stichtag(m));
    }
}
