package service;

import database.EinstellungenRepository;
import database.MeldungDateiRepository;
import database.MeldungRepository;
import database.MitarbeiterRepository;
import model.Einstellungen;
import model.Gesundmeldung;
import model.Meldung;
import model.Mitarbeiter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Löschfristen: Abgeschlossene Meldungen (Gesundmeldung erfasst) werden nach einer einstellbaren Zahl von
 * Tagen gelöscht – samt der PDF-Dateien, die das Programm dazu erzeugt hat. Dauerhaft bleiben nur die Stammdaten.
 *
 * <p>Die Frist beginnt am Tag der Wiederaufnahme der Arbeit (fehlt er, am letzten Tag der Arbeitsunfähigkeit).
 * Offene Meldungen werden nie automatisch gelöscht.</p>
 *
 * <p>Gelöscht werden die PDF-Dateien, die das Programm zur Meldung erzeugt hat: in der Ablage des Programms
 * und die mit „PDF speichern …“ gesicherten Kopien (beide stehen in "meldung_datei"). Dazu kommen ältere
 * PDF-Dateien der Person in der Ablage, die noch ohne Eintrag gespeichert wurden (erkannt am Dateinamen).
 * Nie gelöscht wird die vom Nutzer gewählte Datei der AU-Bescheinigung.</p>
 */
public class LoeschService {

    /** Größte erlaubte Frist (10 Jahre) – schützt vor Tippfehlern wie 30000. */
    public static final int MAX_FRIST_TAGE = 3650;

    /** Eine abgeschlossene Meldung, deren Frist abgelaufen ist. */
    public record Faellig(Meldung meldung, LocalDate stichtag, LocalDate loeschenAb) {
        public Mitarbeiter mitarbeiter() {
            return meldung.getMitarbeiter();
        }
    }

    /** Was beim Löschen passiert ist. */
    public record Ergebnis(int meldungen, int dateien, List<Path> nichtLoeschbar) {
        public boolean vollstaendig() {
            return nichtLoeschbar.isEmpty();
        }
    }

    private final MeldungRepository meldungRepo = new MeldungRepository();
    private final MeldungDateiRepository dateiRepo = new MeldungDateiRepository();
    private final MitarbeiterRepository mitarbeiterRepo = new MitarbeiterRepository();
    private final EinstellungenRepository einstellungenRepo = new EinstellungenRepository();

    // ------------------------------------------------------------------
    // Frist
    // ------------------------------------------------------------------

    /** Prüft eine eingegebene Frist. Leer = keine automatische Löschung. Gibt die Fehler zurück (leer = gültig). */
    public static List<String> pruefeFrist(String eingabe) {
        List<String> fehler = new ArrayList<>();
        if (eingabe == null || eingabe.isBlank()) return fehler;
        try {
            int tage = Integer.parseInt(eingabe.trim());
            if (tage < 1 || tage > MAX_FRIST_TAGE) fehler.add("Bitte eine Frist zwischen 1 und " + MAX_FRIST_TAGE + " Tagen eingeben.");
        } catch (NumberFormatException e) {
            fehler.add("Bitte die Frist als ganze Zahl von Tagen eingeben, z. B. 30.");
        }
        return fehler;
    }

    /** Speichert die Frist (null = keine automatische Löschung). */
    public void fristSpeichern(Integer tage) throws ValidierungException, SQLException {
        List<String> fehler = pruefeFrist(tage == null ? null : String.valueOf(tage));
        if (!fehler.isEmpty()) throw new ValidierungException(fehler);
        Einstellungen e = einstellungenRepo.load();
        e.setLoeschfristTage(tage);
        einstellungenRepo.save(e);
    }

    public Integer frist() throws SQLException {
        return einstellungenRepo.load().getLoeschfristTage();
    }

    /** true, wenn die Meldung abgeschlossen ist (Gesundmeldung erfasst). */
    public static boolean istAbgeschlossen(Meldung m) {
        return m instanceof Gesundmeldung;
    }

    /** Ab diesem Tag läuft die Frist: Tag der Wiederaufnahme, sonst letzter Tag der Arbeitsunfähigkeit. */
    public static LocalDate stichtag(Mitarbeiter m) {
        if (m == null) return null;
        if (m.getTagWiederaufnahme() != null) return m.getTagWiederaufnahme().toLocalDate();
        LocalDate mit = m.getArbeitsunfaehigMitAuBis();
        LocalDate ohne = m.getArbeitsunfaehigOhneAuBis();
        if (mit == null) return ohne;
        if (ohne == null) return mit;
        return mit.isAfter(ohne) ? mit : ohne;
    }

    /**
     * Ab wann die Meldung gelöscht werden darf (erster Tag nach Ablauf der Frist),
     * oder null, wenn sie nicht abgeschlossen ist, keine Frist gilt oder kein Stichtag bekannt ist.
     */
    public static LocalDate loeschenAb(Meldung m, Integer fristTage) {
        if (!istAbgeschlossen(m) || fristTage == null) return null;
        LocalDate stichtag = stichtag(m.getMitarbeiter());
        return stichtag == null ? null : stichtag.plusDays(fristTage + 1L);
    }

    // ------------------------------------------------------------------
    // Fällige Meldungen finden und löschen
    // ------------------------------------------------------------------

    /** Alle abgeschlossenen Meldungen, deren Frist an diesem Tag abgelaufen ist (ältester Stichtag zuerst). */
    public List<Faellig> faellige(LocalDate heute, Integer fristTage) throws SQLException {
        List<Faellig> liste = new ArrayList<>();
        if (fristTage == null) return liste;
        for (Meldung m : meldungRepo.findAll()) {
            LocalDate ab = loeschenAb(m, fristTage);
            if (ab != null && !heute.isBefore(ab)) liste.add(new Faellig(m, stichtag(m.getMitarbeiter()), ab));
        }
        liste.sort(Comparator.comparing(Faellig::stichtag));
        return liste;
    }

    /** Fällige Meldungen mit der gespeicherten Frist. */
    public List<Faellig> faellige(LocalDate heute) throws SQLException {
        return faellige(heute, frist());
    }

    /**
     * Löscht alle fälligen Meldungen samt PDF-Dateien (Aufruf beim Programmstart und über „Jetzt aufräumen“).
     * Ohne gespeicherte Frist wird nichts gelöscht.
     */
    public Ergebnis aufraeumen(LocalDate heute) throws SQLException {
        int meldungen = 0, dateien = 0;
        List<Path> fehler = new ArrayList<>();
        for (Faellig f : faellige(heute)) {
            Ergebnis e = meldungLoeschen(f.mitarbeiter().getId());
            meldungen += e.meldungen();
            dateien += e.dateien();
            fehler.addAll(e.nichtLoeschbar());
        }
        return new Ergebnis(meldungen, dateien, fehler);
    }

    /**
     * Löscht die Meldung eines Mitarbeiters und alle dazu erzeugten PDF-Dateien.
     * Lässt sich eine Datei nicht löschen (z. B. weil sie gerade geöffnet ist), bleibt die Meldung bestehen,
     * damit nichts unbemerkt liegen bleibt – beim nächsten Aufräumen wird es erneut versucht.
     */
    public Ergebnis meldungLoeschen(int mitarbeiterId) throws SQLException {
        Ergebnis dateien = dateienLoeschen(mitarbeiterId);
        if (!dateien.vollstaendig()) return dateien;
        boolean gab = meldungRepo.findByMitarbeiterId(mitarbeiterId) != null;
        if (gab) meldungRepo.deleteByMitarbeiterId(mitarbeiterId);
        return new Ergebnis(gab ? 1 : 0, dateien.dateien(), List.of());
    }

    /** Löscht alle PDF-Dateien zur Meldung (auch bevor ein Mitarbeiter ganz gelöscht wird). */
    public Ergebnis dateienLoeschen(int mitarbeiterId) throws SQLException {
        int geloescht = 0;
        List<Path> fehler = new ArrayList<>();
        List<Path> eingetragen = dateiRepo.findByMitarbeiterId(mitarbeiterId);
        for (Path p : eingetragen) {
            try {
                if (Files.deleteIfExists(p)) geloescht++;
                dateiRepo.entfernen(mitarbeiterId, p);
            } catch (IOException | SecurityException e) {
                fehler.add(p);
            }
        }
        for (Path p : aeltereDateien(mitarbeiterId, eingetragen)) {
            try {
                if (Files.deleteIfExists(p)) geloescht++;
            } catch (IOException | SecurityException e) {
                fehler.add(p);
            }
        }
        return new Ergebnis(0, geloescht, fehler);
    }

    /** Alle noch vorhandenen PDF-Dateien zur Meldung (für die Rückfrage vor dem Löschen). */
    public List<Path> dateienZu(int mitarbeiterId) throws SQLException {
        List<Path> eingetragen = dateiRepo.findByMitarbeiterId(mitarbeiterId);
        List<Path> l = new ArrayList<>();
        for (Path p : eingetragen) if (Files.exists(p)) l.add(p);
        l.addAll(aeltereDateien(mitarbeiterId, eingetragen));
        return l;
    }

    /** Anzahl der zur Meldung gehörenden PDF-Dateien, die es noch gibt. */
    public int anzahlDateien(int mitarbeiterId) throws SQLException {
        return dateienZu(mitarbeiterId).size();
    }

    /**
     * PDF-Dateien dieser Person in der Ablage des Programms, die (noch) nicht eingetragen sind –
     * etwa aus der Zeit, bevor das Programm sich die Dateien gemerkt hat. Erkannt am Dateinamen;
     * Dateien, die für eine andere Person eingetragen sind, bleiben unberührt.
     */
    private List<Path> aeltereDateien(int mitarbeiterId, List<Path> eingetragen) throws SQLException {
        List<Path> l = new ArrayList<>();
        Mitarbeiter m = mitarbeiterRepo.findById(mitarbeiterId);
        if (m == null) return l;
        List<Path> bekannt = new ArrayList<>();
        for (Path p : eingetragen) bekannt.add(p.toAbsolutePath().normalize());
        for (Path ordner : ablagen()) {
            if (!Files.isDirectory(ordner)) continue;
            try (var inhalt = Files.list(ordner)) {
                for (Path p : inhalt.toList()) {
                    Path n = p.toAbsolutePath().normalize();
                    if (Files.isRegularFile(n) && PdfFormularService.gehoertZu(n.getFileName().toString(), m)
                            && !bekannt.contains(n) && !l.contains(n) && !dateiRepo.gemerktFuerAndere(n, mitarbeiterId)) {
                        l.add(n);
                    }
                }
            } catch (IOException nichtLesbar) {
                // Ordner (z. B. Netzlaufwerk) gerade nicht erreichbar – eingetragene Dateien werden trotzdem gelöscht
            }
        }
        return l;
    }

    /** Ablage des Programms: der eingestellte Speicherort und der Standardordner data/meldungen. */
    private List<Path> ablagen() throws SQLException {
        List<Path> l = new ArrayList<>();
        l.add(PdfFormularService.zielOrdner(einstellungenRepo.load()).toAbsolutePath().normalize());
        Path standard = PdfFormularService.zielOrdner(null).toAbsolutePath().normalize();
        if (!l.contains(standard)) l.add(standard);
        return l;
    }

    /** Trägt eine neu gespeicherte PDF-Datei ein, damit sie später mitgelöscht wird. */
    public void dateiMerken(int mitarbeiterId, Path datei) throws SQLException {
        dateiRepo.merken(mitarbeiterId, datei);
    }
}
