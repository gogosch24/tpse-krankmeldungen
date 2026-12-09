package service;

import model.Einstellungen;
import model.Gesundmeldung;
import model.Meldung;
import model.Mitarbeiter;
import model.PD_Mitarbeiter;
import model.Sachbearbeiter;
import model.mitAttest;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDCheckBox;
import org.apache.pdfbox.pdmodel.interactive.form.PDChoice;
import org.apache.pdfbox.pdmodel.interactive.form.PDField;
import org.apache.pdfbox.pdmodel.interactive.form.PDRadioButton;
import org.apache.pdfbox.pdmodel.interactive.form.PDTextField;
import org.apache.pdfbox.pdmodel.interactive.form.PDVariableText;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * Füllt die echten PDF-Formulare der TU Darmstadt mit Daten aus der Datenbank aus (Apache PDFBox).
 *
 * <p>Die leeren Formulare liegen im Programm unter {@code /vorlagen/}. Welche Angabe in welches
 * PDF-Feld gehört, steht in {@code /vorlagen/felder.properties} – nicht im Java-Code. Aktualisiert
 * das Personaldezernat ein Formular, wird die neue PDF-Datei über die Einstellungen ausgetauscht
 * (landet in {@code data/vorlagen/}); geänderte Feldnamen lassen sich in
 * {@code data/vorlagen/felder.properties} zuordnen, ohne neu zu kompilieren.</p>
 *
 * <p>Die Klasse kennt keine Oberfläche: Sie liefert das ausgefüllte PDF als Bytes, speichert es
 * oder rendert eine Seite als Bild für die Vorschau.</p>
 */
public class PdfFormularService {

    /** Die drei Formulare des Personaldezernats. Das Kürzel ist dasselbe wie im Assistenten. */
    public enum Formular {
        KRANK_UND_GESUND_OHNE_AU("kg", "Krank- und Gesundmeldung ohne AU-B", "Krank- und Gesundmeldung",
                "Krank_Gesundmeldung_ohne_AU-B_12.22.pdf", "Dezember 2022", "Krank-und-Gesundmeldung"),
        KRANK_MIT_AU("km", "Krankmeldung mit AU-B", "Krankmeldung",
                "Krankmeldung_mit_AU-B_03.23.pdf", "März 2023", "Krankmeldung-mit-Attest"),
        GESUND("gm", "Gesundmeldung", "Gesundmeldung",
                "Gesundmeldung_Stand_12.2022.pdf", "Dezember 2022", "Gesundmeldung");

        private final String kuerzel;
        private final String titel;
        private final String art;
        private final String vorlage;
        private final String stand;
        private final String dateiTeil;

        Formular(String kuerzel, String titel, String art, String vorlage, String stand, String dateiTeil) {
            this.kuerzel = kuerzel;
            this.titel = titel;
            this.art = art;
            this.vorlage = vorlage;
            this.stand = stand;
            this.dateiTeil = dateiTeil;
        }

        /** kg, km oder gm – wie im Assistenten und in felder.properties. */
        public String kuerzel() { return kuerzel; }

        /** Name des Formulars, z. B. "Krankmeldung mit AU-B". */
        public String titel() { return titel; }

        /** Art der Meldung für Betreff und E-Mail-Text, z. B. "Krankmeldung". */
        public String art() { return art; }

        /** Dateiname der leeren Vorlage. */
        public String vorlage() { return vorlage; }

        /** Stand der mitgelieferten Vorlage, z. B. "März 2023". */
        public String stand() { return stand; }

        public static Formular vonKuerzel(String kuerzel) {
            for (Formular f : values()) {
                if (f.kuerzel.equals(kuerzel)) return f;
            }
            throw new IllegalArgumentException("Unbekanntes Formular: " + kuerzel);
        }
    }

    /** Angaben, die als Kreuz (Checkbox) im Formular stehen. */
    private static final List<String> KREUZE = List.of("azubi", "beschaeftigt", "beamt", "eau", "au_beigefuegt");

    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter UHRZEIT = DateTimeFormatter.ofPattern("HH:mm");

    /** Ordner für ausgetauschte Vorlagen und eine eigene felder.properties. */
    private final Path eigeneVorlagen;

    public PdfFormularService() {
        this(Path.of("data", "vorlagen"));
    }

    /** Für Tests: eigener Ordner statt data/vorlagen. */
    public PdfFormularService(Path eigeneVorlagen) {
        this.eigeneVorlagen = eigeneVorlagen;
    }

    // ------------------------------------------------------------------
    // Werte aus den Daten bestimmen
    // ------------------------------------------------------------------

    /**
     * Stellt alle Angaben für ein Formular zusammen (Schlüssel wie in felder.properties).
     * Werte sind Text (String), Kreuz (Boolean) oder null (Feld bleibt leer bzw. "Bitte auswählen").
     *
     * @param empf  zuständige Person im Personaldezernat (z. Hd.), darf null sein
     * @param ich   angemeldete Bearbeiterin (Telefon, Unterschrift), darf null sein
     * @param heute Datum unten im Formular
     */
    public Map<String, Object> werte(Formular f, Mitarbeiter m, Meldung meldung, Einstellungen einst,
                                     PD_Mitarbeiter empf, Sachbearbeiter ich, LocalDate heute) {
        Map<String, Object> w = new LinkedHashMap<>();
        w.put("meldende_stelle", einst == null ? null : einst.getMeldendeStelle());
        w.put("telefon", ich == null ? null : ich.getTelefonnummer());
        w.put("anrede", empf == null ? null : empf.getAnrede());
        w.put("dezernat_name", empf == null ? null : verbinde(" ", empf.getVorname(), empf.getNachname()));
        w.put("name", verbinde(", ", m.getNachname(), m.getVorname()));
        w.put("azubi", Boolean.TRUE.equals(m.getAzubi()));
        w.put("beschaeftigt", Boolean.TRUE.equals(m.getBeschaeftigter()));
        w.put("beamt", Boolean.TRUE.equals(m.getBeamter()));
        w.put("kostenstelle", m.getKostenstelle() > 0 ? String.valueOf(m.getKostenstelle()) : null);
        w.put("personalnummer", m.getPersonalnummer() > 0 ? String.valueOf(m.getPersonalnummer()) : null);

        LocalDateTime zuletzt = m.getZuletztGearbeitet();
        w.put("zuletzt_am", zuletzt == null ? null : zuletzt.format(DATUM));
        w.put("zuletzt_bis", zuletzt == null ? null : zuletzt.format(UHRZEIT));
        w.put("wiederaufnahme", m.getTagWiederaufnahme() == null ? null : m.getTagWiederaufnahme().format(DATUM));

        // Erster Krankheitstag: ohne AU-B vom, sonst mit AU-B ab
        LocalDate von = m.getArbeitsunfaehigOhneAuVon() != null ? m.getArbeitsunfaehigOhneAuVon() : m.getArbeitsunfaehigMitAuVon();
        LocalDate bis = f == Formular.GESUND ? m.getArbeitsunfaehigMitAuBis() : m.getArbeitsunfaehigOhneAuBis();
        w.put("krank_von", datum(von));
        w.put("krank_bis", datum(bis));
        w.put("ohne_au_von", datum(m.getArbeitsunfaehigOhneAuVon()));
        w.put("ohne_au_bis", datum(m.getArbeitsunfaehigOhneAuBis()));
        w.put("mit_au_ab", datum(m.getArbeitsunfaehigMitAuVon()));
        w.put("mit_au_bis", datum(m.getArbeitsunfaehigMitAuBis()));

        // Attesttyp: true = eAU über das elektronische Meldeverfahren, false = Bescheinigung liegt bei
        boolean eau = !(meldung instanceof mitAttest a && Boolean.FALSE.equals(a.getAttesttyp()));
        w.put("eau", eau);
        w.put("au_beigefuegt", !eau);

        w.put("arbeitsunfall", jaNein(m.getArbeitsunfall()));
        w.put("dritte", jaNein(m.getDurchDritteVerursacht()));
        w.put("eigenverschulden", jaNein(m.getEigenverschulden()));
        w.put("bemerkung", leerZuNull(m.getBemerkung()));
        w.put("datum", heute.format(DATUM));
        w.put("unterschrift", ich == null || ich.getNachname() == null ? null : "gez. " + ich.getNachname());
        return w;
    }

    // ------------------------------------------------------------------
    // Ausfüllen
    // ------------------------------------------------------------------

    /** Füllt das Formular mit den Daten aus und liefert das fertige PDF als Bytes. */
    public byte[] ausfuellen(Formular f, Mitarbeiter m, Meldung meldung, Einstellungen einst,
                             PD_Mitarbeiter empf, Sachbearbeiter ich, LocalDate heute) throws IOException {
        return ausfuellen(f, werte(f, m, meldung, einst, empf, ich, heute));
    }

    /**
     * Füllt das Formular mit fertigen Werten aus (Schlüssel wie in felder.properties).
     * Angaben, die dieses Formular nicht hat (z. B. Bemerkung in der Krankmeldung mit AU-B), werden übergangen.
     *
     * @throws IOException wenn die Vorlage nicht lesbar ist oder ein zugeordnetes Feld darin fehlt
     */
    public byte[] ausfuellen(Formular f, Map<String, Object> werte) throws IOException {
        Map<String, String> felder = felder(f);
        try (PDDocument doc = Loader.loadPDF(vorlageBytes(f))) {
            PDAcroForm form = doc.getDocumentCatalog().getAcroForm();
            if (form == null) throw new IOException("Die Vorlage „" + f.vorlage() + "“ enthält keine ausfüllbaren Felder.");
            // Das Programm erzeugt die Darstellung der Felder selbst – so sieht jedes PDF-Programm dasselbe
            form.setNeedAppearances(false);

            PDFont schrift = schriftBereitstellen(form);
            List<String> fehlend = new ArrayList<>();
            for (Map.Entry<String, String> e : felder.entrySet()) {
                PDField feld = form.getField(e.getValue());
                if (feld == null) {
                    fehlend.add(e.getValue());
                    continue;
                }
                setze(feld, werte.get(e.getKey()), schrift);
            }
            if (!fehlend.isEmpty()) {
                throw new IOException("In der Vorlage „" + f.vorlage() + "“ fehlen Felder: " + String.join(", ", fehlend)
                        + ". Bitte die Zuordnung in felder.properties prüfen.");
            }

            // Die TU-Formulare sind geschützt: erlaubt sind nur Ausfüllen und Drucken. Deshalb wird wie in
            // Acrobat Reader "inkrementell" gespeichert: Das Original bleibt Byte für Byte erhalten, samt Schutz,
            // und die ausgefüllten Felder werden angehängt.
            Set<COSDictionary> geaendert = new HashSet<>();
            sammle(form.getCOSObject(), geaendert, new HashSet<>());
            geaendert.add(doc.getDocumentCatalog().getCOSObject());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.saveIncremental(out, geaendert);
            return out.toByteArray();
        }
    }

    /**
     * Sammelt alles, was am Formular hängt (Felder, Widgets, Darstellungen, Schriften), damit es beim
     * inkrementellen Speichern geschrieben wird. Verweise auf Seite (/P) und Elternfeld (/Parent) werden
     * nicht verfolgt – sonst landet das ganze Dokument im Nachtrag.
     */
    private static void sammle(COSBase b, Set<COSDictionary> ziel, Set<COSBase> besucht) {
        if (b instanceof COSObject o) b = o.getObject();
        if (b == null || !besucht.add(b)) return;
        if (b instanceof COSDictionary d) {
            ziel.add(d);
            for (Map.Entry<COSName, COSBase> e : d.entrySet()) {
                if (!COSName.P.equals(e.getKey()) && !COSName.PARENT.equals(e.getKey())) sammle(e.getValue(), ziel, besucht);
            }
        } else if (b instanceof COSArray a) {
            for (COSBase x : a) sammle(x, ziel, besucht);
        }
    }

    /** Setzt einen Wert passend zur Art des Feldes (Text, Kreuz, Auswahlliste). */
    private static void setze(PDField feld, Object wert, PDFont schrift) throws IOException {
        if (feld instanceof PDCheckBox box) {
            if (Boolean.TRUE.equals(wert)) box.check();
            else box.unCheck();
        } else if (feld instanceof PDRadioButton radio) {
            if (wert != null) {
                for (String an : radio.getOnValues()) {
                    if (an.trim().equalsIgnoreCase(wert.toString().trim())) radio.setValue(an);
                }
            }
        } else if (feld instanceof PDChoice auswahl) {
            // Nur Werte aus der Liste sind erlaubt. Verglichen wird ohne Leerzeichen am Rand,
            // weil z. B. im Formular mit AU-B die Option "Frau " heißt.
            String gewaehlt = auswahl.getValue().isEmpty() ? null : auswahl.getValue().get(0);
            if (wert != null) {
                for (String option : auswahl.getOptions()) {
                    if (option.trim().equalsIgnoreCase(wert.toString().trim())) gewaehlt = option;
                }
            }
            if (gewaehlt == null) return;
            // Auch eine unveränderte Auswahl ("Bitte auswählen") neu zeichnen – sonst bliebe sie in der alten Schrift
            gleicheSchrift(auswahl, gewaehlt, schrift);
            auswahl.setValue(gewaehlt);
        } else if (feld instanceof PDTextField text) {
            String s = wert == null ? "" : wert.toString().trim();
            gleicheSchrift(text, s, schrift);
            try {
                text.setValue(s);
            } catch (IllegalArgumentException | IOException zeichenFehlt) {
                // Die Schrift im Formular kennt nur westeuropäische Zeichen (z. B. kein "ł").
                // Dann wird das Zeichen ersetzt (ł → l), statt das ganze Formular abzubrechen.
                text.setValue(nurWesteuropaeisch(s));
            }
        }
    }

    /** Einheitliche Schrift für alle Eintragungen: Helvetica, 10 pt, schwarz. */
    static final float SCHRIFTGROESSE = 10f;
    private static final COSName SCHRIFT_NAME = COSName.getPDFName("Helv");

    /**
     * Stellt Schriftart und -größe des Feldes ein. Die Formulare haben "automatische Größe" – dadurch stand
     * ein Name in einem hohen Feld riesig, ein Datum im flachen Feld klein. Jetzt ist alles 10 pt.
     * Nur wenn ein Text sonst nicht in sein Feld passt, wird er für dieses eine Feld kleiner (mindestens 6 pt).
     */
    private static void gleicheSchrift(PDVariableText feld, String text, PDFont schrift) {
        float groesse = SCHRIFTGROESSE;
        if (schrift != null && text != null && !text.isEmpty() && !feld.getWidgets().isEmpty()) {
            float platz = feld.getWidgets().get(0).getRectangle().getWidth() - 4; // Innenabstand links und rechts
            try {
                float breite = schrift.getStringWidth(text) / 1000f * groesse;
                if (breite > platz && platz > 0) groesse = Math.max(6f, (float) Math.floor(groesse * platz / breite * 2) / 2);
            } catch (IOException | IllegalArgumentException zeichenFehlt) {
                // Breite nicht messbar (Sonderzeichen) – dann bei 10 pt bleiben
            }
        }
        String da = "/" + SCHRIFT_NAME.getName() + " " + (groesse == Math.floor(groesse) ? String.valueOf((int) groesse) : String.valueOf(groesse)) + " Tf 0 g";
        feld.setDefaultAppearance(da);
        // Manche Widgets haben eine eigene Angabe, die sonst Vorrang hätte
        for (PDAnnotationWidget w : feld.getWidgets()) {
            if (w.getCOSObject().containsKey(COSName.DA)) w.getCOSObject().setString(COSName.DA, da);
            // Einzeilige Felder, die viel höher als eine Zeile sind (Gesundmeldung: 29 pt), zeigen den Text
            // senkrecht in der Mitte – er schwebt dann über der Linie. Solche Felder werden von unten her
            // auf eine Zeilenhöhe begrenzt, damit der Text auf der Linie steht wie in den anderen Formularen.
            if (!(feld instanceof PDTextField t && t.isMultiline())) {
                PDRectangle r = w.getRectangle();
                if (r != null && r.getHeight() > MAX_ZEILENHOEHE) {
                    w.setRectangle(new PDRectangle(r.getLowerLeftX(), r.getLowerLeftY(), r.getWidth(), MAX_ZEILENHOEHE));
                    // Alte Darstellung verwerfen, sonst würde sie (mit der alten Höhe) gestaucht angezeigt
                    w.getCOSObject().removeItem(COSName.AP);
                }
            }
        }
    }

    /** Höhe, auf die zu hohe einzeilige Felder begrenzt werden (wie die Felder der Krankmeldung mit AU-B). */
    private static final float MAX_ZEILENHOEHE = 16f;

    /** Sorgt dafür, dass Helvetica in den Formular-Ressourcen steht (bei ausgetauschten Vorlagen evtl. nicht). */
    private static PDFont schriftBereitstellen(PDAcroForm form) throws IOException {
        PDResources dr = form.getDefaultResources();
        if (dr == null) {
            dr = new PDResources();
            form.setDefaultResources(dr);
        }
        PDFont f = dr.getFont(SCHRIFT_NAME);
        if (f == null) {
            f = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            dr.put(SCHRIFT_NAME, f);
        }
        return f;
    }

    /** Ersetzt Zeichen außerhalb von Latin-1 durch ihren Grundbuchstaben (Ł → L, č → c), sonst durch "?". */
    static String nurWesteuropaeisch(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (cp < 0x100) {
                b.appendCodePoint(cp);
                continue;
            }
            String ersatz = switch (cp) {
                case 'ł' -> "l";
                case 'Ł' -> "L";
                case 'đ' -> "d";
                case 'Đ' -> "D";
                case 'ı' -> "i";
                case 'ŉ' -> "n";
                case 'œ' -> "oe";
                case 'Œ' -> "Oe";
                case '–', '—' -> "-";
                case '„', '“', '”' -> "\"";
                case '‚', '‘', '’' -> "'";
                default -> {
                    String basis = Normalizer.normalize(new String(Character.toChars(cp)), Normalizer.Form.NFD)
                            .replaceAll("\\p{M}", "");
                    yield !basis.isEmpty() && basis.chars().allMatch(c -> c < 0x100) ? basis : "?";
                }
            };
            b.append(ersatz);
        }
        return b.toString();
    }

    // ------------------------------------------------------------------
    // Speichern und Vorschau
    // ------------------------------------------------------------------

    /** Zielordner für die PDF-Dateien: Speicherort aus den Einstellungen, sonst data/meldungen. */
    public static Path zielOrdner(Einstellungen e) {
        return e != null && e.getSpeicherort() != null ? e.getSpeicherort() : Path.of("data", "meldungen");
    }

    /** Dateiname wie 2026-12-09_Krankmeldung-mit-Attest_Berger_Jonas.pdf (ohne Zeichen, die Windows verbietet). */
    public static String dateiname(Formular f, Mitarbeiter m, LocalDate tag) {
        return tag + "_" + f.dateiTeil + "_" + dateiSicher(m.getNachname()) + "_" + dateiSicher(m.getVorname()) + ".pdf";
    }

    /**
     * true, wenn der Dateiname einer vom Programm erzeugten PDF-Datei dieser Person entspricht
     * (Aufbau wie bei {@link #dateiname}, beliebiges Datum, eines der drei Formulare).
     */
    public static boolean gehoertZu(String dateiname, Mitarbeiter m) {
        StringBuilder arten = new StringBuilder();
        for (Formular f : Formular.values()) arten.append(arten.length() == 0 ? "" : "|").append(java.util.regex.Pattern.quote(f.dateiTeil));
        String muster = "\\d{4}-\\d{2}-\\d{2}_(" + arten + ")_" + java.util.regex.Pattern.quote(dateiSicher(m.getNachname()))
                + "_" + java.util.regex.Pattern.quote(dateiSicher(m.getVorname())) + "\\.pdf";
        return dateiname.matches(muster);
    }

    private static String dateiSicher(String s) {
        String t = s == null ? "" : s.trim().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").replaceAll("\\s+", "-");
        return t.isEmpty() ? "_" : t;
    }

    /**
     * Schreibt das PDF in den Ordner (legt ihn bei Bedarf an). Eine Datei mit gleichem Namen wird ersetzt –
     * sie stammt vom selben Tag und derselben Person und wäre sonst veraltet.
     *
     * @throws IOException z. B. wenn die alte Datei gerade in einem PDF-Programm geöffnet ist
     */
    public Path speichern(byte[] pdf, Path ordner, String dateiname) throws IOException {
        Files.createDirectories(ordner);
        Path ziel = ordner.resolve(dateiname);
        // Erst in eine Hilfsdatei schreiben, dann ersetzen: so bleibt nie eine halbe Datei liegen
        Path tmp = Files.createTempFile(ordner, ".entsteht-", ".pdf");
        try {
            Files.write(tmp, pdf);
            try {
                Files.move(tmp, ziel, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomarNichtMoeglich) {
                Files.move(tmp, ziel, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
        return ziel;
    }

    /** Merkt sich an der Meldung, wo das PDF liegt (Spalten der Tabelle "meldung"). */
    public static void pfadMerken(Meldung meldung, Formular f, Path pdf) {
        if (meldung instanceof mitAttest a && f == Formular.KRANK_MIT_AU) {
            a.setPdfKrankmeldungsvorlageMitAttest(pdf);
        } else if (meldung instanceof Gesundmeldung g) {
            if (f == Formular.GESUND) g.setPdfGesundmeldungsvorlageMitAttest(pdf);
            else g.setPdfKrankUndGesundmeldungsvorlageOhneAttest(pdf);
        }
    }

    /** Rendert eine Seite des PDFs als Bild (für die Vorschau). skala 1 = 72 dpi. */
    public static BufferedImage seiteAlsBild(byte[] pdf, int seite, float skala) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            return new PDFRenderer(doc).renderImage(seite, skala, ImageType.RGB);
        }
    }

    /**
     * Einmal ausfüllen und rendern, ohne etwas zu speichern. Beim ersten Mal sucht PDFBox die Schriften
     * des Rechners – das kann einige Sekunden dauern. Beim Programmstart im Hintergrund aufgerufen,
     * ist die erste echte Vorschau danach sofort da.
     */
    public void vorwaermen() throws IOException {
        Map<String, Object> w = new LinkedHashMap<>();
        w.put("name", "Muster, Max");
        w.put("azubi", true);
        seiteAlsBild(ausfuellen(Formular.KRANK_UND_GESUND_OHNE_AU, w), 0, 0.3f);
    }

    // ------------------------------------------------------------------
    // Vorlagen und Feldzuordnung
    // ------------------------------------------------------------------

    /** Zuordnung Angabe → PDF-Feldname für ein Formular (mitgelieferte Datei, ggf. überschrieben). */
    public Map<String, String> felder(Formular f) throws IOException {
        Properties p = new Properties();
        try (InputStream in = PdfFormularService.class.getResourceAsStream("/vorlagen/felder.properties")) {
            if (in == null) throw new IOException("felder.properties fehlt im Programm.");
            try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                p.load(r);
            }
        }
        Path eigene = eigeneVorlagen.resolve("felder.properties");
        if (Files.isRegularFile(eigene)) {
            try (Reader r = Files.newBufferedReader(eigene, StandardCharsets.UTF_8)) {
                p.load(r);
            }
        }
        Map<String, String> felder = new LinkedHashMap<>();
        String praefix = f.kuerzel + ".";
        for (String schluessel : p.stringPropertyNames().stream().sorted().toList()) {
            if (schluessel.startsWith(praefix)) {
                felder.put(schluessel.substring(praefix.length()), p.getProperty(schluessel));
            }
        }
        return felder;
    }

    /** Pfad einer ausgetauschten Vorlage (existiert nur, wenn ausgetauscht wurde). */
    public Path eigeneVorlage(Formular f) {
        return eigeneVorlagen.resolve(f.vorlage);
    }

    public boolean hatEigeneVorlage(Formular f) {
        return Files.isRegularFile(eigeneVorlage(f));
    }

    /** Die leere Vorlage: die ausgetauschte, falls vorhanden, sonst die mitgelieferte. */
    public byte[] vorlageBytes(Formular f) throws IOException {
        if (hatEigeneVorlage(f)) return Files.readAllBytes(eigeneVorlage(f));
        try (InputStream in = PdfFormularService.class.getResourceAsStream("/vorlagen/" + f.vorlage)) {
            if (in == null) throw new IOException("Die Vorlage „" + f.vorlage + "“ fehlt im Programm.");
            return in.readAllBytes();
        }
    }

    /**
     * Prüft, ob eine PDF-Datei als Vorlage taugt: lesbar, mit Formularfeldern und mit allen Feldern,
     * die laut Zuordnung gebraucht werden. Liefert die Probleme; leer heißt: passt.
     */
    public List<String> pruefeVorlage(Formular f, Path pdf) {
        List<String> probleme = new ArrayList<>();
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            PDAcroForm form = doc.getDocumentCatalog().getAcroForm();
            if (form == null || form.getFields().isEmpty()) {
                probleme.add("Die Datei hat keine ausfüllbaren Formularfelder.");
                return probleme;
            }
            for (String feldname : felder(f).values()) {
                if (form.getField(feldname) == null) probleme.add("Feld fehlt: „" + feldname + "“");
            }
        } catch (IOException e) {
            probleme.add("Die Datei lässt sich nicht als PDF lesen.");
        }
        return probleme;
    }

    /**
     * Ersetzt die Vorlage durch eine neue PDF-Datei, nachdem sie geprüft wurde.
     *
     * @throws ValidierungException mit den gefundenen Problemen, wenn die Datei nicht passt
     */
    public void vorlageAustauschen(Formular f, Path neu) throws IOException, ValidierungException {
        List<String> probleme = pruefeVorlage(f, neu);
        if (!probleme.isEmpty()) throw new ValidierungException(probleme);
        Files.createDirectories(eigeneVorlagen);
        Files.copy(neu, eigeneVorlage(f), StandardCopyOption.REPLACE_EXISTING);
    }

    /** Zurück zur mitgelieferten Vorlage. */
    public void vorlageZuruecksetzen(Formular f) throws IOException {
        Files.deleteIfExists(eigeneVorlage(f));
    }

    // ------------------------------------------------------------------
    // Hilfen
    // ------------------------------------------------------------------

    private static String datum(LocalDate d) {
        return d == null ? null : d.format(DATUM);
    }

    /** true → "Ja", false → "Nein", null → nichts (im Formular bleibt "Bitte auswählen"). */
    private static String jaNein(Boolean b) {
        return b == null ? null : b ? "Ja" : "Nein";
    }

    private static String leerZuNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String verbinde(String trenner, String a, String b) {
        String x = a == null ? "" : a.trim();
        String y = b == null ? "" : b.trim();
        if (x.isEmpty()) return y.isEmpty() ? null : y;
        return y.isEmpty() ? x : x + trenner + y;
    }
}
