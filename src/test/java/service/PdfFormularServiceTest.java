package service;

import model.Einstellungen;
import model.Gesundmeldung;
import model.Mitarbeiter;
import model.PD_Mitarbeiter;
import model.Sachbearbeiter;
import model.mitAttest;
import model.ohneAttest;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDCheckBox;
import org.apache.pdfbox.pdmodel.interactive.form.PDField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import service.PdfFormularService.Formular;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests für das Ausfüllen der echten PDF-Formulare.
 * Nur fiktive Daten; es wird nichts in der Datenbank gespeichert. Ausgetauschte Vorlagen landen
 * in einem temporären Ordner, der nach jedem Test gelöscht wird.
 */
class PdfFormularServiceTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 9);

    private Path ordner;
    private PdfFormularService service;

    @BeforeEach
    void vorbereiten() throws IOException {
        ordner = Files.createTempDirectory("pdf-test-");
        service = new PdfFormularService(ordner.resolve("vorlagen"));
    }

    @AfterEach
    void aufraeumen() throws IOException {
        try (Stream<Path> s = Files.walk(ordner)) {
            for (Path p : s.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        }
    }

    // ---------------- Testdaten (fiktiv) ----------------

    private static Mitarbeiter mitarbeiter() {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname("Jürgen");
        m.setNachname("Testmann-Müller");
        m.setPersonalnummer(900123);
        m.setKostenstelle(4711);
        m.setAzubi(false);
        m.setBeschaeftigter(true);
        m.setBeamter(false);
        m.setArbeitsunfaehigOhneAuVon(LocalDate.of(2026, 12, 1));
        m.setArbeitsunfaehigOhneAuBis(LocalDate.of(2026, 12, 3));
        m.setArbeitsunfaehigMitAuVon(LocalDate.of(2026, 12, 4));
        m.setArbeitsunfaehigMitAuBis(LocalDate.of(2026, 12, 12));
        m.setZuletztGearbeitet(LocalDateTime.of(2026, 11, 30, 16, 30));
        m.setTagWiederaufnahme(LocalDateTime.of(2026, 12, 14, 0, 0));
        m.setArbeitsunfall(true);
        m.setDurchDritteVerursacht(false);
        m.setEigenverschulden(null); // noch nicht beantwortet → "Bitte auswählen"
        m.setBemerkung("Fiktiver Testfall");
        return m;
    }

    private static Einstellungen einstellungen() {
        Einstellungen e = new Einstellungen();
        e.setMeldendeStelle("Dezernat I (Test)");
        return e;
    }

    private static PD_Mitarbeiter dezernat() {
        PD_Mitarbeiter p = new PD_Mitarbeiter();
        p.setAnrede("Frau");
        p.setVorname("Petra");
        p.setNachname("Probe");
        return p;
    }

    private static Sachbearbeiter ich() {
        Sachbearbeiter s = new Sachbearbeiter();
        s.setVorname("Sabine");
        s.setNachname("Beispiel");
        s.setTelefonnummer("16-12345");
        return s;
    }

    private static Map<String, String> felderImPdf(byte[] pdf) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            PDAcroForm form = doc.getDocumentCatalog().getAcroForm();
            Map<String, String> werte = new java.util.HashMap<>();
            for (PDField f : form.getFieldTree()) {
                String v = f instanceof PDCheckBox box ? (box.isChecked() ? "X" : "") : f.getValueAsString();
                werte.put(f.getFullyQualifiedName(), v);
            }
            return werte;
        }
    }

    // ---------------- Ausfüllen ----------------

    @Test
    void krankUndGesundmeldungOhneAuWirdAusgefuellt() throws IOException {
        byte[] pdf = service.ausfuellen(Formular.KRANK_UND_GESUND_OHNE_AU, mitarbeiter(), new Gesundmeldung(),
                einstellungen(), dezernat(), ich(), HEUTE);
        Map<String, String> f = felderImPdf(pdf);

        assertEquals("Dezernat I (Test)", f.get("meldende Stelle"));
        assertEquals("16-12345", f.get("Telefonnummer"));
        assertEquals("[Frau]", f.get("Frau/Herrn"));
        assertEquals("Petra Probe", f.get("Name Sachbearbeiter:in"));
        assertEquals("Testmann-Müller, Jürgen", f.get("Nachname, Vorname"));
        assertEquals("", f.get("Auszubildende/Auszubildender"));
        assertEquals("X", f.get("Beschäftigte/Beschäftigter"));
        assertEquals("", f.get("Beamtin/Beamter"));
        assertEquals("4711", f.get("Kostenstelle/Organisationseinheit"));
        assertEquals("900123", f.get("Personalnummer"));
        assertEquals("01.12.2026", f.get("Arbeits-/dienstunfähig von"));
        assertEquals("03.12.2026", f.get("Arbeits-/dienstunfähig bis"));
        assertEquals("14.12.2026", f.get("Tag der Wiederaufnahme"));
        assertEquals("30.11.2026", f.get("Zuletzt gearbeitet am"));
        assertEquals("16:30", f.get("Zuletzt gearbeitet bis"));
        assertEquals("[Ja]", f.get("Liegt ein Arbeits-/Dienstunfall vor?"));
        assertEquals("[Nein]", f.get("Wurde die Arbeits-/Dienstunfähigkeit durch einen Dritten verursacht?"));
        assertEquals("[Bitte auswählen]", f.get("Liegt ein Eingenverschulden vor?"));
        assertEquals("Fiktiver Testfall", f.get("Bemerkungen"));
        assertEquals("09.12.2026", f.get("Datum"));
        assertEquals("gez. Beispiel", f.get("Unterschrift"));
    }

    @Test
    void krankmeldungMitAuSetztDatenUndElektronischeAu() throws IOException {
        mitAttest meldung = new mitAttest();
        meldung.setAttesttyp(true); // eAU über elektronisches Meldeverfahren
        PD_Mitarbeiter herr = dezernat();
        herr.setAnrede("Herrn");

        Map<String, String> f = felderImPdf(service.ausfuellen(Formular.KRANK_MIT_AU, mitarbeiter(), meldung,
                einstellungen(), herr, ich(), HEUTE));

        assertEquals("[Herrn]", f.get("Frau/Herrn"));
        assertEquals("01.12.2026", f.get("Arbeits-/dienstunfähig ohne AU-B vom"));
        assertEquals("03.12.2026", f.get("Arbeits-/dienstunfähig ohne AU-B bis"));
        assertEquals("04.12.2026", f.get("Arbeits-/dienstunfähig mit AU-B ab"));
        assertEquals("12.12.2026", f.get("Arbeits-dienstunfähig mit AU-B voraussichtlich bis"));
        assertEquals("X", f.get("Übermittung der AU-B über elektr. Meldeverfahren"));
        assertEquals("", f.get("AU-B ist beigefügt bzw. direkt an Dez. VII"));
        assertEquals("[Bitte auswählen]", f.get("Liegt ein Eigenverschulden vor?"));
    }

    @Test
    void anredeFrauPasstAuchZurOptionMitLeerzeichen() throws IOException {
        // Im Formular mit AU-B heißt die Option "Frau " (mit Leerzeichen)
        Map<String, String> f = felderImPdf(service.ausfuellen(Formular.KRANK_MIT_AU, mitarbeiter(), new mitAttest(),
                einstellungen(), dezernat(), ich(), HEUTE));
        assertEquals("[Frau ]", f.get("Frau/Herrn"));
    }

    @Test
    void papierBescheinigungKreuztBeigefuegtAn() throws IOException {
        mitAttest meldung = new mitAttest();
        meldung.setAttesttyp(false);
        Map<String, String> f = felderImPdf(service.ausfuellen(Formular.KRANK_MIT_AU, mitarbeiter(), meldung,
                einstellungen(), dezernat(), ich(), HEUTE));
        assertEquals("", f.get("Übermittung der AU-B über elektr. Meldeverfahren"));
        assertEquals("X", f.get("AU-B ist beigefügt bzw. direkt an Dez. VII"));
    }

    @Test
    void gesundmeldungNutztEndeMitAu() throws IOException {
        Map<String, String> f = felderImPdf(service.ausfuellen(Formular.GESUND, mitarbeiter(), new Gesundmeldung(),
                einstellungen(), dezernat(), ich(), HEUTE));
        assertEquals("Testmann-Müller, Jürgen", f.get("Nachname Vorname"));
        assertEquals("01.12.2026", f.get("1 ArbeitsDienstunfähig  von"));
        assertEquals("12.12.2026", f.get("bis"));
        assertEquals("14.12.2026", f.get("2 Tag der Wiederaufnahme der Arbeitdes Dienstes"));
        assertEquals("X", f.get("Beschäftigte"));
        assertEquals("", f.get("Azubi"));
        assertEquals("4711", f.get("Kst/Org"));
        assertEquals("Dezernat I (Test)", f.get("meldende Stelle/Stempel"));
        assertEquals("09.12.2026", f.get("Darmstadt den"));
    }

    @Test
    void fehlendeAngabenLassenFelderLeer() throws IOException {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname("Nur");
        m.setNachname("Name");
        Map<String, String> f = felderImPdf(service.ausfuellen(Formular.KRANK_UND_GESUND_OHNE_AU, m, new ohneAttest(),
                null, null, null, HEUTE));
        assertEquals("Name, Nur", f.get("Nachname, Vorname"));
        assertEquals("", f.get("Personalnummer"));
        assertEquals("", f.get("Telefonnummer"));
        assertEquals("[Frau]", f.get("Frau/Herrn")); // Voreinstellung des Formulars bleibt
        assertEquals("[Bitte auswählen]", f.get("Liegt ein Arbeits-/Dienstunfall vor?"));
    }

    @Test
    void zeichenAusserhalbDerSchriftWerdenErsetzt() throws IOException {
        Mitarbeiter m = mitarbeiter();
        m.setVorname("Łukasz");
        m.setNachname("Wołoszyn");
        // Darf nicht abbrechen, auch wenn die Formularschrift kein "ł" kennt
        byte[] pdf = service.ausfuellen(Formular.GESUND, m, new Gesundmeldung(), einstellungen(), dezernat(), ich(), HEUTE);
        String name = felderImPdf(pdf).get("Nachname Vorname");
        assertTrue(name.equals("Wołoszyn, Łukasz") || name.equals("Woloszyn, Lukasz"), name);
        assertEquals("Woloszyn, Lukasz", PdfFormularService.nurWesteuropaeisch("Wołoszyn, Łukasz"));
        assertEquals("Müller, Jürgen", PdfFormularService.nurWesteuropaeisch("Müller, Jürgen"));
        assertEquals("Cerný", PdfFormularService.nurWesteuropaeisch("Černý")); // ý gibt es in Latin-1, Č nicht
    }

    @Test
    void schutzDesOriginalsBleibtErhalten() throws IOException {
        // Die TU-Formulare erlauben nur Ausfüllen und Drucken. Das Original bleibt vorne in der Datei
        // unverändert stehen, die Eintragungen hängen dahinter (wie beim Speichern in Acrobat Reader).
        byte[] original = service.vorlageBytes(Formular.KRANK_MIT_AU);
        byte[] pdf = service.ausfuellen(Formular.KRANK_MIT_AU, mitarbeiter(), new mitAttest(), einstellungen(), dezernat(), ich(), HEUTE);
        assertTrue(pdf.length > original.length);
        assertArrayEquals(original, java.util.Arrays.copyOf(pdf, original.length));
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertTrue(doc.isEncrypted());
            assertTrue(doc.getCurrentAccessPermission().canFillInForm());
            assertFalse(doc.getCurrentAccessPermission().canModify());
        }
    }

    @Test
    void alleEintragungenHabenDieselbeSchrift() throws IOException {
        for (Formular f : Formular.values()) {
            byte[] pdf = service.ausfuellen(f, mitarbeiter(), new mitAttest(), einstellungen(), dezernat(), ich(), HEUTE);
            try (PDDocument doc = Loader.loadPDF(pdf)) {
                for (PDField feld : doc.getDocumentCatalog().getAcroForm().getFieldTree()) {
                    if (feld instanceof org.apache.pdfbox.pdmodel.interactive.form.PDVariableText v && !v.getValueAsString().isEmpty()) {
                        String da = v.getDefaultAppearance();
                        // Helvetica 10 pt; nur ein zu langer Text darf für sein Feld kleiner sein
                        assertTrue(da.startsWith("/Helv 10 Tf") || da.matches("/Helv [6-9](\\.5)? Tf.*"), f.kuerzel() + " " + feld.getFullyQualifiedName() + ": " + da);
                        for (var w : v.getWidgets()) assertTrue(w.getRectangle().getHeight() <= 16.01f, "Feld zu hoch: " + feld.getFullyQualifiedName());
                    }
                }
            }
        }
    }

    @Test
    void vorschauLiefertEinBild() throws IOException {
        byte[] pdf = service.ausfuellen(Formular.KRANK_UND_GESUND_OHNE_AU, mitarbeiter(), new ohneAttest(),
                einstellungen(), dezernat(), ich(), HEUTE);
        BufferedImage bild = PdfFormularService.seiteAlsBild(pdf, 0, 0.5f);
        assertTrue(bild.getWidth() > 250 && bild.getHeight() > bild.getWidth());
    }

    // ---------------- Speichern ----------------

    @Test
    void dateinameOhneVerboteneZeichen() {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname("Anna Lena");
        m.setNachname("Test/Name:\"X\"");
        assertEquals("2026-12-09_Krankmeldung-mit-Attest_Test_Name__X__Anna-Lena.pdf",
                PdfFormularService.dateiname(Formular.KRANK_MIT_AU, m, HEUTE));
    }

    @Test
    void speichernUeberschreibtGleichenNamen() throws IOException {
        Path ziel = service.speichern(new byte[]{1, 2, 3}, ordner.resolve("ablage"), "test.pdf");
        assertTrue(Files.exists(ziel));
        service.speichern(new byte[]{4, 5}, ordner.resolve("ablage"), "test.pdf");
        assertEquals(2L, Files.size(ziel));
        try (Stream<Path> s = Files.list(ordner.resolve("ablage"))) {
            assertEquals(1L, s.count()); // keine Hilfsdatei liegen geblieben
        }
    }

    @Test
    void pfadWirdAnDerMeldungGemerkt() {
        mitAttest km = new mitAttest();
        PdfFormularService.pfadMerken(km, Formular.KRANK_MIT_AU, Path.of("a.pdf"));
        assertEquals(Path.of("a.pdf"), km.getPdfKrankmeldungsvorlageMitAttest());

        Gesundmeldung gm = new Gesundmeldung();
        PdfFormularService.pfadMerken(gm, Formular.GESUND, Path.of("b.pdf"));
        PdfFormularService.pfadMerken(gm, Formular.KRANK_UND_GESUND_OHNE_AU, Path.of("c.pdf"));
        assertEquals(Path.of("b.pdf"), gm.getPdfGesundmeldungsvorlageMitAttest());
        assertEquals(Path.of("c.pdf"), gm.getPdfKrankUndGesundmeldungsvorlageOhneAttest());
    }

    // ---------------- Vorlagen austauschen ----------------

    @Test
    void mitgelieferteVorlagenHabenAlleZugeordnetenFelder() throws IOException {
        for (Formular f : Formular.values()) {
            Path pdf = ordner.resolve(f.vorlage());
            Files.write(pdf, service.vorlageBytes(f));
            assertEquals(List.of(), service.pruefeVorlage(f, pdf), f.titel());
        }
    }

    @Test
    void falscheVorlageWirdAbgelehnt() throws IOException {
        // Gesundmeldung als Vorlage für die Krankmeldung mit AU-B: Felder fehlen
        Path falsch = ordner.resolve("falsch.pdf");
        Files.write(falsch, service.vorlageBytes(Formular.GESUND));
        ValidierungException ex = assertThrows(ValidierungException.class,
                () -> service.vorlageAustauschen(Formular.KRANK_MIT_AU, falsch));
        assertTrue(ex.getFehler().stream().anyMatch(t -> t.contains("Arbeits-/dienstunfähig mit AU-B ab")));
        assertFalse(service.hatEigeneVorlage(Formular.KRANK_MIT_AU));

        // Leeres PDF ohne Formularfelder
        Path leer = ordner.resolve("leer.pdf");
        try (PDDocument d = new PDDocument()) {
            d.addPage(new PDPage());
            d.save(leer.toFile());
        }
        assertEquals(List.of("Die Datei hat keine ausfüllbaren Formularfelder."), service.pruefeVorlage(Formular.GESUND, leer));

        // Gar kein PDF
        Path text = ordner.resolve("text.pdf");
        Files.writeString(text, "kein pdf");
        assertEquals(List.of("Die Datei lässt sich nicht als PDF lesen."), service.pruefeVorlage(Formular.GESUND, text));
    }

    @Test
    void vorlageAustauschenUndZuruecksetzen() throws Exception {
        Path neu = ordner.resolve("neu.pdf");
        Files.write(neu, service.vorlageBytes(Formular.GESUND));
        service.vorlageAustauschen(Formular.GESUND, neu);
        assertTrue(service.hatEigeneVorlage(Formular.GESUND));
        assertNotNull(service.ausfuellen(Formular.GESUND, mitarbeiter(), new Gesundmeldung(), einstellungen(), dezernat(), ich(), HEUTE));

        service.vorlageZuruecksetzen(Formular.GESUND);
        assertFalse(service.hatEigeneVorlage(Formular.GESUND));
    }

    @Test
    void eigeneZuordnungUeberschreibtFeldnamen() throws IOException {
        Files.createDirectories(ordner.resolve("vorlagen"));
        Files.writeString(ordner.resolve("vorlagen/felder.properties"), "gm.name = Neuer Feldname\n");
        assertEquals("Neuer Feldname", service.felder(Formular.GESUND).get("name"));
        assertEquals("Tel Nr", service.felder(Formular.GESUND).get("telefon"));
        // Das Feld gibt es im mitgelieferten PDF nicht → klare Fehlermeldung statt halb ausgefülltem Formular
        IOException ex = assertThrows(IOException.class, () -> service.ausfuellen(Formular.GESUND, mitarbeiter(),
                new Gesundmeldung(), einstellungen(), dezernat(), ich(), HEUTE));
        assertTrue(ex.getMessage().contains("Neuer Feldname"));
    }

    @Test
    void kuerzelPassenZumAssistenten() {
        assertEquals(Formular.KRANK_UND_GESUND_OHNE_AU, Formular.vonKuerzel("kg"));
        assertEquals(Formular.KRANK_MIT_AU, Formular.vonKuerzel("km"));
        assertEquals(Formular.GESUND, Formular.vonKuerzel("gm"));
        assertThrows(IllegalArgumentException.class, () -> Formular.vonKuerzel("xx"));
    }
}
