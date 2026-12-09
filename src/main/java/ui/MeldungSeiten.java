package ui;

import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import model.Einstellungen;
import model.Gesundmeldung;
import model.Meldung;
import model.Mitarbeiter;
import model.PD_Mitarbeiter;
import model.Sachbearbeiter;
import model.mitAttest;
import model.ohneAttest;
import service.LoeschService;
import service.MailEntwurf;
import service.MailProgramm;
import service.PdfFormularService;
import service.PdfFormularService.Formular;
import service.StammdatenService;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Krankmeldung (Skizze 1.1), Gesundmeldung (1.2), "Prüfen und senden" (②) und Aktuelle Meldungen (1.4).
 *
 * Gespeichert wird über MitarbeiterRepository.update() (Krankheitsdaten) und MeldungRepository (Meldung).
 * Das PDF füllt PdfFormularService aus, den E-Mail-Entwurf öffnet MailProgramm.
 */
final class MeldungSeiten {

    private final KrankmeldungApp app;

    /** Zuletzt gewählter Ordner bei „PDF speichern …“ (gilt, solange das Programm läuft). */
    private static File letzterExportOrdner;

    /** Startordner für „PDF speichern …“: Dokumente, sonst der Benutzerordner. */
    private static File standardExportOrdner() {
        File home = new File(System.getProperty("user.home", "."));
        for (String name : List.of("Documents", "Dokumente")) {
            File d = new File(home, name);
            if (d.isDirectory()) return d;
        }
        return home;
    }

    MeldungSeiten(KrankmeldungApp app) {
        this.app = app;
    }

    Node krankmeldung() {
        return new Assistent(false).wurzel();
    }

    Node gesundmeldung() {
        return new Assistent(true).wurzel();
    }

    // ==================================================================
    // Aktuelle Meldungen (Skizze 1.4)
    // ==================================================================

    Node aktuelleMeldungen() throws SQLException {
        List<Meldung> alle = new ArrayList<>(app.meldungRepo.findAll());
        alle.removeIf(m -> m.getMitarbeiter() == null);
        alle.sort(Comparator.comparing((Meldung m) -> m instanceof Gesundmeldung)
                .thenComparing(m -> m.getMitarbeiter().getNachname(), String.CASE_INSENSITIVE_ORDER));
        long offen = alle.stream().filter(MeldungSeiten::istOffen).count();

        Integer frist = app.loeschen.frist();
        Tabelle<Meldung> tabelle = new Tabelle<>(new double[]{32, 34, 24, 10},
                new String[]{"Person", "Stand", "Zuletzt bearbeitet", ""}, "Im Moment gibt es keine Meldungen.");
        tabelle.setze(alle, m -> {
            Mitarbeiter ma = m.getMitarbeiter();
            VBox wer = new VBox(0, UiKit.einzeilig(ma.getNachname() + ", " + ma.getVorname(), "tab-name"), UiKit.einzeilig(unterzeile(m), "prow-sub"));
            HBox person = new HBox(11, UiKit.avatar(ma.getVorname(), ma.getNachname(), false), wer);
            person.setAlignment(Pos.CENTER_LEFT);

            String[] st = stand(m);
            HBox standBox = new HBox(8, UiKit.badge(st[1], st[0]));
            if (st[2] != null) standBox.getChildren().add(UiKit.einzeilig(st[2], "prow-sub"));
            LocalDate loeschAb = LoeschService.loeschenAb(m, frist);
            if (loeschAb != null) {
                Label l = UiKit.einzeilig(loeschAb.isAfter(LocalDate.now()) ? "Löschung am " + UiKit.datum(loeschAb) : "Löschfrist abgelaufen", "prow-sub");
                l.setGraphic(UiKit.icon("clock", 14));
                l.setGraphicTextGap(5);
                standBox.getChildren().add(l);
            }
            standBox.setAlignment(Pos.CENTER_LEFT);

            Button loeschen = UiKit.iconKnopf("trash", "Meldung löschen", "btn-ghost", "btn-danger");
            loeschen.setOnAction(e -> {
                List<Path> dateien = List.of();
                try {
                    dateien = app.loeschen.dateienZu(ma.getId());
                } catch (Exception ex) {
                    KrankmeldungApp.protokolliere(ex);
                }
                StringBuilder liste = new StringBuilder();
                for (int i = 0; i < Math.min(5, dateien.size()); i++) {
                    Path d = dateien.get(i);
                    liste.append("\n• ").append(d.getFileName()).append("  (").append(d.getParent() == null ? "" : d.getParent().getFileName()).append(")");
                }
                if (dateien.size() > 5) liste.append("\n• und ").append(dateien.size() - 5).append(" weitere");
                app.bestaetigen("Meldung löschen?",
                        "Die Meldung für " + ma.getVorname() + " " + ma.getNachname() + " wird gelöscht und die Krankheitsdaten werden zurückgesetzt. "
                                + "Die Stammdaten bleiben erhalten."
                                + (dateien.isEmpty() ? "" : "\n\nEbenfalls endgültig gelöscht " + (dateien.size() == 1 ? "wird diese PDF-Datei:" : "werden diese " + dateien.size() + " PDF-Dateien:") + liste),
                        "Löschen", () -> {
                            try {
                                LoeschService.Ergebnis erg = app.loeschen.meldungLoeschen(ma.getId());
                                if (erg.vollstaendig()) {
                                    app.toast("Meldung gelöscht", "warn");
                                    app.zeige("meldungen");
                                } else {
                                    app.dialog("warn", "warn", "Meldung nicht gelöscht", UiKit.text("Diese PDF-Datei ist gerade in einem anderen Programm geöffnet:\n"
                                                    + erg.nichtLoeschbar().get(0).getFileName() + "\n\nBitte dort schließen und noch einmal löschen.", "modal-text"),
                                            List.of(new KrankmeldungApp.Aktion("Verstanden", "btn-primary", null)));
                                }
                            } catch (Exception ex) {
                                app.fehler(ex);
                            }
                        });
            });
            HBox aktion = new HBox(loeschen);
            aktion.setAlignment(Pos.CENTER_RIGHT);

            return new Node[]{person, standBox, UiKit.einzeilig(String.join(", ", UiKit.liste(m.getSachbearbeiter())), "tab-zahl"), aktion};
        }, null);

        HBox fuss = new HBox(9, UiKit.icon("info", 16), UiKit.text("Nur zur Übersicht. Eine Gesundmeldung oder ein nachgereichtes Attest erfassen Sie über die Startseite."));
        fuss.getStyleClass().add("tab-fuss");
        fuss.setAlignment(Pos.CENTER_LEFT);
        tabelle.getChildren().add(fuss);

        return UiKit.seite(1040,
                UiKit.seitenKopf(app::zurueck, "Aktuelle Meldungen", "Laufende Krankmeldungen und zuletzt abgeschlossene Vorgänge.",
                        UiKit.badge(offen + " offen", offen > 0 ? "violet" : null)),
                tabelle);
    }

    static boolean istOffen(Meldung m) {
        return m != null && !(m instanceof Gesundmeldung);
    }

    private static String unterzeile(Meldung m) {
        Mitarbeiter ma = m.getMitarbeiter();
        if (m instanceof Gesundmeldung) {
            return "Zurück am " + (ma.getTagWiederaufnahme() == null ? "–" : UiKit.datumWt(ma.getTagWiederaufnahme().toLocalDate()));
        }
        if (m instanceof mitAttest) {
            return "Mit Attest, " + UiKit.datum(ma.getArbeitsunfaehigMitAuVon()) + " bis " + UiKit.datum(ma.getArbeitsunfaehigMitAuBis());
        }
        return "Ohne Attest, seit " + UiKit.datumWt(ma.getArbeitsunfaehigOhneAuVon());
    }

    /** {Farbe der Markierung, Text, Zusatz oder null} */
    private static String[] stand(Meldung m) {
        if (m instanceof Gesundmeldung) return new String[]{"green", "Abgeschlossen", null};
        if (m instanceof mitAttest) return new String[]{"blue", "Wartet auf Gesundmeldung", null};
        LocalDate von = m.getMitarbeiter().getArbeitsunfaehigOhneAuVon();
        long tag = von == null ? 0 : ChronoUnit.DAYS.between(von, LocalDate.now()) + 1;
        if (tag > 3) return new String[]{"red", "Attest nötig", "Tag " + tag};
        return new String[]{"blue", "Wartet auf Gesundmeldung", tag >= 1 ? "Tag " + tag + " von 3" : null};
    }

    // ==================================================================
    // Assistent für Krank- und Gesundmeldung
    // ==================================================================

    /** Ergebnis der laufenden Prüfung der Angaben: Fehler verhindern das Speichern, der Rest sind Hinweise. */
    private static final class Pruefung {
        final List<String> fehler = new ArrayList<>();
        final List<String> warnungen = new ArrayList<>();
        final List<String> infos = new ArrayList<>();
        final List<String> ok = new ArrayList<>();
    }

    /** Was der Tagesstreifen zeigt. */
    private record Zeitraum(boolean ohneAttest, boolean abgeschlossen, LocalDate ersterTag, LocalDate letzterTag,
                            LocalDate zuletztGearbeitet, LocalDate wieder, LocalDate ohneBis) {
    }

    private static final Pattern UHRZEIT = Pattern.compile("^\\s*(\\d{1,2})(?:[:.](\\d{2}))?\\s*(?:Uhr)?\\s*$");

    private final class Assistent {
        private final boolean gesund;
        private final BorderPane wurzel = new BorderPane();
        private final VBox kopf = new VBox(12);
        private final StackPane koerper = new StackPane();
        private final ScrollPane scroll = new ScrollPane(koerper);
        private final HBox fuss = new HBox(12);
        private String schritt = "mit";

        private Mitarbeiter ma;              // vollständig geladen (inkl. Krankheitsdaten)
        private Meldung vorhanden;           // bestehende Meldung dieses Mitarbeiters oder null
        private String art;                  // "ohne", "mit" oder null (noch nicht gewählt)
        private boolean elektronisch = true; // Attesttyp: true = eAU über elektronisches Meldeverfahren
        private Path attestDatei;
        private String formular;             // kg / km / gm – welches PDF entstehen würde
        private byte[] pdfDaten;             // zuletzt ausgefülltes PDF (Prüfen-Schritt), null solange es entsteht
        // Entwurf: Angaben aus dem Schritt "Angaben". Gespeichert wird erst mit "Vorgang abschließen" –
        // bis dahin ändert sich am Status der Meldung nichts.
        private Mitarbeiter entwurfMa;
        private Meldung entwurfMeldung;
        private boolean mailGeoeffnet;
        private int pdfLauf;                 // zählt mit, damit ein veraltetes Ergebnis nichts überschreibt

        Assistent(boolean gesund) {
            this.gesund = gesund;
            kopf.getStyleClass().add("whead");
            fuss.getStyleClass().add("wfoot");
            fuss.setAlignment(Pos.CENTER_LEFT);
            koerper.setPadding(new Insets(24, 26, 30, 26));
            scroll.setFitToWidth(true);
            scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            scroll.setFocusTraversable(false);
            scroll.getStyleClass().add("seiten-scroll");
            wurzel.getStyleClass().add("wiz");
            wurzel.setTop(kopf);
            wurzel.setCenter(scroll);
            wurzel.setBottom(fuss);
        }

        Node wurzel() {
            zeichne(true);
            return wurzel;
        }

        // ---------------- Ablauf ----------------

        private List<String> schritte() {
            List<String> s = new ArrayList<>();
            s.add("mit");
            if (gesund) {
                s.add("zeit");
                s.add("check");
            } else {
                s.add("art");
                if ("mit".equals(art)) s.add("weg");
                s.add("zeit");
                if (!"ohne".equals(art)) s.add("check");
            }
            return s;
        }

        private String titel() {
            if (gesund) return "Gesundmeldung";
            if (art == null || schritt.equals("mit") || schritt.equals("art")) return "Krankmeldung";
            if ("ohne".equals(art)) return "Krankmeldung ohne Attest";
            if (vorhanden instanceof mitAttest) return "Krankmeldung mit Attest, Verlängerung";
            if (vorhanden instanceof ohneAttest) return "Krankmeldung mit Attest, Attest nachgereicht";
            return "Krankmeldung mit Attest";
        }

        private void gehe(String s, boolean vorwaerts) {
            schritt = s;
            zeichne(vorwaerts);
        }

        private void weiter() {
            List<String> sl = schritte();
            gehe(sl.get(Math.min(sl.indexOf(schritt) + 1, sl.size() - 1)), true);
        }

        /** Zur Startseite. Steht im letzten Schritt ein nicht abgeschlossener Vorgang offen, wird vorher gefragt. */
        private void verlassen() {
            if ("check".equals(schritt) && entwurfMeldung != null) {
                app.bestaetigen("Vorgang nicht abschließen?",
                        (mailGeoeffnet ? "Die E-Mail wurde geöffnet, der Vorgang aber nicht abgeschlossen. " : "")
                                + "Die Angaben werden nicht gespeichert, der Status von " + ma.getVorname() + " " + ma.getNachname() + " bleibt wie bisher.",
                        "Ohne Abschließen verlassen", () -> app.zeige("start"));
            } else {
                app.zeige("start");
            }
        }

        private void zurueck() {
            List<String> sl = schritte();
            int idx = sl.indexOf(schritt);
            if (idx > 0) gehe(sl.get(idx - 1), false);
            else app.zeige("start");
        }

        /** Baut Kopf, Inhalt und Fußzeile des aktuellen Schritts neu auf. */
        private void zeichne(boolean vorwaerts) {
            fuss.getChildren().clear();
            VBox inhalt = new VBox(16);
            try {
                zeichneKopf();
                switch (schritt) {
                    case "mit" -> schrittMitarbeiter(inhalt);
                    case "art" -> schrittArt(inhalt);
                    case "weg" -> schrittBescheinigung(inhalt);
                    case "zeit" -> schrittAngaben(inhalt);
                    default -> schrittPruefen(inhalt);
                }
            } catch (Exception e) {
                // Statt eines leeren Fensters: Fehler anzeigen und einen neuen Versuch anbieten
                KrankmeldungApp.protokolliere(e);
                Button nochmal = UiKit.knopfMitIcon("refresh", "Erneut versuchen", "btn-sm");
                nochmal.setOnAction(ev -> zeichne(true));
                inhalt.getChildren().setAll(UiKit.hinweis("err", "Dieser Schritt konnte nicht geladen werden.", KrankmeldungApp.kurz(e)), new HBox(nochmal));
                inhalt.setMaxWidth(780);
                fuss.getChildren().clear();
            }
            StackPane.setAlignment(inhalt, Pos.TOP_CENTER);
            koerper.getChildren().setAll(inhalt);
            scroll.setVvalue(0);
            Anim.schrittEin(inhalt, vorwaerts);
        }

        private void zeichneKopf() {
            List<String> sl = schritte();
            int idx = sl.indexOf(schritt);
            Button abbrechen = UiKit.knopfMitIcon("x", "Abbrechen", "btn-ghost", "btn-sm");
            abbrechen.setOnAction(e -> verlassen());

            HBox zeile = new HBox(12, UiKit.zurueckKnopf(this::zurueck), UiKit.einzeilig(titel(), "h1"));
            if (ma != null && !schritt.equals("mit")) zeile.getChildren().add(UiKit.badge(ma.getNachname() + ", " + ma.getVorname(), null));
            zeile.getChildren().addAll(UiKit.spacer(), abbrechen);
            zeile.setAlignment(Pos.CENTER_LEFT);

            Map<String, String> namen = Map.of("mit", "Mitarbeiter", "art", "Attest?", "weg", "Bescheinigung", "zeit", "Angaben", "check", "Prüfen und senden");
            HBox stepper = new HBox(9);
            stepper.setAlignment(Pos.CENTER_LEFT);
            for (int i = 0; i < sl.size(); i++) {
                if (i > 0) {
                    Region linie = new Region();
                    linie.getStyleClass().add("step-linie");
                    if (i <= idx) linie.getStyleClass().add("done");
                    stepper.getChildren().add(linie);
                }
                StackPane kreis = new StackPane(i < idx ? UiKit.icon("check", 13) : UiKit.einzeilig(String.valueOf(i + 1)));
                kreis.getStyleClass().add("step-kreis");
                HBox s = new HBox(9, kreis, UiKit.einzeilig(namen.get(sl.get(i)), "step-text"));
                s.setAlignment(Pos.CENTER_LEFT);
                if (i == idx) s.getStyleClass().add("step-on");
                if (i < idx) s.getStyleClass().add("step-done");
                stepper.getChildren().add(s);
            }
            kopf.getChildren().setAll(zeile, stepper);
        }

        private Button weiterKnopf(String text) {
            Button b = UiKit.knopfMitIcon("arrow", text, "btn-primary");
            b.setContentDisplay(ContentDisplay.RIGHT);
            return b;
        }

        // ---------------- Schritt: Mitarbeiter wählen (Skizze 1.1 / 1.2) ----------------

        private void schrittMitarbeiter(VBox inhalt) throws SQLException {
            inhalt.setMaxWidth(620);
            Map<Integer, Meldung> meldungen = new HashMap<>();
            for (Meldung m : app.meldungRepo.findAll()) {
                if (m.getMitarbeiter() != null) meldungen.put(m.getMitarbeiter().getId(), m);
            }
            List<Mitarbeiter> personen = new ArrayList<>();
            if (gesund) {
                for (Meldung m : meldungen.values()) if (istOffen(m)) personen.add(m.getMitarbeiter());
                personen.sort(Comparator.comparing(Mitarbeiter::getNachname, String.CASE_INSENSITIVE_ORDER));
            } else {
                personen.addAll(app.service.mitarbeiterUebersicht());
            }

            inhalt.getChildren().add(new VBox(4,
                    UiKit.text(gesund ? "Wer ist wieder gesund?" : "Wer ist krank?", "frage"),
                    UiKit.text(gesund ? "Zur Auswahl stehen nur Personen, die aktuell krankgemeldet sind."
                            : "Die Stammdaten werden automatisch ins Formular übernommen.", "frage-sub")));

            if (personen.isEmpty()) {
                VBox leer = UiKit.karte(UiKit.muted(gesund ? "Im Moment ist niemand krankgemeldet." : "Es sind noch keine Mitarbeiter angelegt."));
                if (!gesund) {
                    Button anlegen = UiKit.knopfMitIcon("plus", "Mitarbeiter anlegen", "btn-primary");
                    anlegen.setOnAction(e -> app.zeige("stamm-ma-neu"));
                    leer.getChildren().add(new HBox(anlegen));
                }
                inhalt.getChildren().add(leer);
                return;
            }

            Sachbearbeiter ich = app.aktuellerBearbeiter();
            Auswahl.Darstellung<Mitarbeiter> d = new Auswahl.Darstellung<>();
            d.titel = m -> m.getNachname() + ", " + m.getVorname();
            d.unter = m -> gesund ? unterzeile(meldungen.get(m.getId()))
                    : "Pers.-Nr. " + m.getPersonalnummer() + ", " + StammdatenSeiten.statusText(m);
            d.kuerzel = m -> UiKit.initialen(m.getVorname(), m.getNachname());
            d.markierung = m -> !gesund && istOffen(meldungen.get(m.getId())) ? "krankgemeldet" : null;
            d.gesperrt = m -> istSelbst(m, ich) ? "Sie selbst" : null;
            Auswahl<Mitarbeiter> auswahl = new Auswahl<>("Mitarbeiter auswählen", personen, d);

            VBox details = new VBox();
            Button weiter = weiterKnopf("Weiter");
            weiter.setDisable(ma == null);
            weiter.setOnAction(e -> {
                if (gesund) formular = vorhanden instanceof mitAttest ? "gm" : "kg";
                weiter();
            });

            auswahl.beiAuswahl(gewaehlt -> {
                try {
                    Mitarbeiter voll = app.mitarbeiterRepo.findById(gewaehlt.getId()); // vollständig, inkl. Krankheitsdaten
                    if (voll == null) {
                        details.getChildren().setAll(UiKit.hinweis("warn", "Diese Person ist nicht mehr gespeichert."));
                        return;
                    }
                    ma = voll;
                    vorhanden = meldungen.get(voll.getId());
                    art = null;
                    weiter.setDisable(false);
                    zeigeDetails(details);
                    Anim.einblenden(details, 0, 8, Anim.D200, javafx.util.Duration.ZERO);
                    weiter.requestFocus();
                } catch (Exception ex) {
                    app.fehler(ex);
                }
            });

            inhalt.getChildren().addAll(new Feld("Mitarbeiter", auswahl, null), details);
            if (ma != null) {
                for (Mitarbeiter m : personen) if (m.getId() == ma.getId()) auswahl.zeige(m);
                zeigeDetails(details);
            } else {
                auswahl.oeffne(true);
            }
            fuss.getChildren().addAll(UiKit.einzeilig("Niemand kann sich selbst krank- oder gesundmelden.", "fnote"), UiKit.spacer(), weiter);
        }

        private void zeigeDetails(VBox details) throws SQLException {
            List<PD_Mitarbeiter> empf = app.service.zustaendigeFuer(ma);
            VBox k = UiKit.karte(UiKit.kv(new String[][]{
                    {"Personalnummer", String.valueOf(ma.getPersonalnummer())},
                    {"Kostenstelle", String.valueOf(ma.getKostenstelle())},
                    {"Status", StammdatenSeiten.statusText(ma)},
                    {"Meldung geht an", empf.isEmpty() ? "niemand zuständig" : namen(empf) + " (" + empf.get(0).getEmail() + ")"},
                    UiKit.liste(ma.getWeitereArbeitgeberEmails()).isEmpty() ? null : new String[]{"In Kopie", String.join("; ", ma.getWeitereArbeitgeberEmails())},
                    gesund ? new String[]{"Krank seit", UiKit.datumWt(ersterTag(ma))} : null}));
            if (empf.isEmpty()) {
                k.getChildren().add(UiKit.hinweis("warn", "Für diese Gruppe ist im Dezernat niemand als zuständig eingetragen.",
                        "Bitte unter Stammdaten, Dezernat nachtragen."));
            } else {
                StammdatenService.Gruppe gr = StammdatenService.gruppeVon(ma);
                if (!app.service.standardFestgelegt(gr) && app.service.kandidaten(gr).size() > 1) {
                    k.getChildren().add(UiKit.hinweis("info", "Für " + gr.text() + " ist noch keine feste Person gewählt.",
                            "Festlegen unter Stammdaten, Dezernat, Übersicht."));
                }
            }
            if (!gesund && istOffen(vorhanden)) {
                k.getChildren().add(UiKit.hinweis("info", ma.getVorname() + " ist bereits krankgemeldet.",
                        vorhanden instanceof mitAttest ? "Mit Attest bis " + UiKit.datum(ma.getArbeitsunfaehigMitAuBis()) + ". Im nächsten Schritt können Sie eine Verlängerung erfassen."
                                : "Ohne Attest seit " + UiKit.datum(ma.getArbeitsunfaehigOhneAuVon()) + ". Im nächsten Schritt können Sie ein Attest nachtragen."));
            }
            details.getChildren().setAll(k);
        }

        // ---------------- Schritt: Attest? (Skizze 1.1) ----------------

        private void schrittArt(VBox inhalt) {
            inhalt.setMaxWidth(800);
            boolean offen = istOffen(vorhanden);
            String ohneText = offen ? ma.getVorname() + " ist bereits krankgemeldet. Bitte „Mit Attest“ wählen oder die Gesundmeldung erfassen."
                    : "Der Vorgang wird gespeichert. Die Meldung ans Personaldezernat entsteht erst mit der Gesundmeldung.";
            String mitText = !offen ? "Ein Attest liegt vor. Die Meldung geht sofort ans Personaldezernat."
                    : vorhanden instanceof mitAttest ? "Folgebescheinigung: Das bisherige Ende (" + UiKit.datum(ma.getArbeitsunfaehigMitAuBis()) + ") wird verlängert."
                    : "Die bisherigen Tage ohne Attest (seit " + UiKit.datum(ma.getArbeitsunfaehigOhneAuVon()) + ") werden übernommen.";
            String marke = !offen ? null : vorhanden instanceof mitAttest ? "Verlängerung" : "Attest nachtragen";

            Node ohne = auswahlKarte("k", "thermo", "Ohne Attest", null, ohneText, offen, () -> {
                art = "ohne";
                weiter();
            });
            Node mit = auswahlKarte("s", "cert", "Mit Attest", marke, mitText, false, () -> {
                art = "mit";
                if (vorhanden instanceof mitAttest alt) { // Verlängerung: Angaben zur Bescheinigung übernehmen
                    elektronisch = !Boolean.FALSE.equals(alt.getAttesttyp());
                    attestDatei = alt.getAttestDatei();
                }
                weiter();
            });

            HBox kind = new HBox(11, UiKit.icon("info", 18), UiKit.text("Kind krank? Dann immer „Mit Attest“: Das Attest vom Kinderarzt ist ab dem ersten Tag nötig und wird als Datei beigefügt."));
            kind.getStyleClass().add("hintbox");
            HBox.setHgrow(kind.getChildren().get(1), Priority.ALWAYS);

            inhalt.getChildren().addAll(new VBox(4, UiKit.text("Liegt ein Attest vor?", "frage"),
                            UiKit.text("Ohne Attest sind bis zu 3 Kalendertage möglich. Samstag und Sonntag zählen mit.", "frage-sub")),
                    UiKit.zweiSpalten(ohne, mit), kind);
            if (vorhanden instanceof Gesundmeldung) {
                inhalt.getChildren().add(UiKit.hinweis("warn", "Für " + ma.getVorname() + " ist noch eine abgeschlossene Meldung gespeichert. Sie wird durch die neue ersetzt."));
            }
            fuss.getChildren().add(UiKit.einzeilig("Bitte eine der beiden Möglichkeiten wählen.", "fnote"));
        }

        private Node auswahlKarte(String farbe, String icon, String titel, String marke, String text, boolean gesperrt, Runnable aktion) {
            StackPane ico = new StackPane(UiKit.icon(icon, 26));
            ico.getStyleClass().add("mico");
            ico.setMinSize(50, 50);
            ico.setMaxSize(50, 50);
            StackPane pfeil = new StackPane(UiKit.icon("arrow", 20));
            pfeil.getStyleClass().add("pfeil");
            HBox oben = new HBox(ico, UiKit.spacer(), pfeil);
            oben.setAlignment(Pos.TOP_LEFT);

            HBox titelZeile = new HBox(10, UiKit.einzeilig(titel, "choice-titel"));
            if (marke != null) titelZeile.getChildren().add(UiKit.badge(marke, "amber"));
            titelZeile.setAlignment(Pos.CENTER_LEFT);

            VBox k = new VBox(8, oben, titelZeile, UiKit.text(text, "mtext"));
            k.getStyleClass().addAll("choice", "c-" + farbe);
            if (gesperrt) {
                k.getStyleClass().add("gesperrt");
                k.setOnMouseClicked(e -> app.toast("Nicht auswählbar: " + ma.getVorname() + " ist bereits krankgemeldet.", "warn"));
            } else {
                UiKit.alsKnopf(k, titel + ". " + text, aktion);
                Anim.hover(k, pfeil);
            }
            return k;
        }

        // ---------------- Schritt: Bescheinigung (Skizze 1.1.2.1) ----------------

        private void schrittBescheinigung(VBox inhalt) {
            inhalt.setMaxWidth(800);
            VBox teilB = new VBox(14);
            Runnable zeichneTeilB = () -> {
                teilB.getChildren().clear();
                teilB.getStyleClass().remove("teil-aus");
                teilB.setDisable(elektronisch);
                if (elektronisch) teilB.getStyleClass().add("teil-aus");

                HBox upload = new HBox(14);
                upload.setAlignment(Pos.CENTER_LEFT);
                upload.getStyleClass().add("upbox");
                Button waehlen = UiKit.knopfMitIcon(attestDatei == null ? "upload" : "refresh", attestDatei == null ? "Datei auswählen" : "Ersetzen",
                        attestDatei == null ? "btn-primary" : "btn-sm");
                if (attestDatei == null) {
                    StackPane ic = new StackPane(UiKit.icon("upload", 22));
                    ic.getStyleClass().add("upbox-icon");
                    VBox t = new VBox(1, UiKit.einzeilig("Noch keine Datei", "fett"), UiKit.einzeilig("PDF oder Foto, optional", "prow-sub"));
                    HBox.setHgrow(t, Priority.ALWAYS);
                    upload.getChildren().addAll(ic, t, waehlen);
                } else {
                    upload.getStyleClass().add("hat");
                    Label au = new Label("AU");
                    au.getStyleClass().addAll("pdf-icon", "attest");
                    VBox t = new VBox(1, UiKit.einzeilig(attestDatei.getFileName().toString(), "fett"), UiKit.einzeilig("wird der E-Mail angehängt", "prow-sub"));
                    HBox.setHgrow(t, Priority.ALWAYS);
                    Button entfernen = UiKit.iconKnopf("trash", "Datei entfernen", "btn-ghost", "btn-danger");
                    upload.getChildren().addAll(au, t, waehlen, entfernen);
                    entfernen.setOnAction(e -> {
                        attestDatei = null;
                        zeichne(true);
                    });
                }
                waehlen.setOnAction(e -> {
                    FileChooser fc = new FileChooser();
                    fc.setTitle("Arbeitsunfähigkeitsbescheinigung auswählen");
                    fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF oder Bild", "*.pdf", "*.jpg", "*.jpeg", "*.png"));
                    File f = fc.showOpenDialog(waehlen.getScene().getWindow());
                    if (f != null) {
                        attestDatei = f.toPath();
                        zeichne(true);
                    }
                });
                teilB.getChildren().addAll(
                        UiKit.text("Arbeitsunfähigkeitsbescheinigung ist beigefügt bzw. es erfolgt die Übermittlung an das Personaldezernat "
                                + "direkt durch den/die Beschäftigte/n (Diagnose unkenntlich gemacht).", "fett"),
                        new Feld("Arbeitsunfähigkeitsbescheinigung anfügen", upload,
                                "Die Diagnose vorher unkenntlich machen. Das Personaldezernat braucht nur den Zeitraum."));
            };

            CheckBox eau = new CheckBox("Übermittlung der Arbeitsunfähigkeitsbescheinigung erfolgt über elektronisches Meldeverfahren");
            eau.setWrapText(true);
            eau.setSelected(elektronisch);
            eau.getStyleClass().add("opt");
            eau.setMaxWidth(Double.MAX_VALUE);
            eau.setOnAction(e -> {
                elektronisch = eau.isSelected();
                zeichneTeilB.run();
            });
            zeichneTeilB.run();

            Button weiter = weiterKnopf("Weiter");
            weiter.setOnAction(e -> weiter());
            inhalt.getChildren().addAll(new VBox(4, UiKit.text("Arbeitsunfähigkeitsbescheinigung", "frage"),
                            UiKit.text("Wie kommt die Bescheinigung von " + ma.getVorname() + " " + ma.getNachname() + " zum Personaldezernat?", "frage-sub")),
                    UiKit.karte(new VBox(5, eau, UiKit.help("Der Normalfall bei gesetzlich Versicherten (eAU).")), teilB));
            fuss.getChildren().addAll(UiKit.spacer(), weiter);
        }

        // ---------------- Schritt: Angaben (Skizze 1.1.1 / 1.1.2.2 / 1.2.1) ----------------

        private void schrittAngaben(VBox inhalt) {
            inhalt.setMaxWidth(1120);
            if (gesund) angabenGesund(inhalt);
            else if ("mit".equals(art)) angabenMitAttest(inhalt);
            else angabenOhneAttest(inhalt);
        }

        /** Formular links, Prüfung rechts; die Prüfung bleibt oben stehen. */
        private void zweiteilig(VBox inhalt, VBox formularKarte, VBox pruefKarte) {
            GridPane g = UiKit.spalten(new double[]{56, 44}, formularKarte, pruefKarte);
            GridPane.setValignment(formularKarte, VPos.TOP);
            GridPane.setValignment(pruefKarte, VPos.TOP);
            GridPane.setFillHeight(formularKarte, false);
            GridPane.setFillHeight(pruefKarte, false);
            inhalt.getChildren().add(g);
        }

        /** Füllt die Karte "Prüfung" und schaltet den Speichern-Knopf je nach Fehlern frei. */
        private void zeigePruefung(VBox karte, Pruefung p, Zeitraum z, Label fehlerNote, Button speichern) {
            karte.getChildren().setAll(new VBox(3, UiKit.einzeilig("Prüfung", "h2"),
                    UiKit.text("Für die Attestpflicht zählen Kalendertage, auch Samstag und Sonntag.", "help")), tagesstreifen(z));
            if (z.ersterTag() != null && z.letzterTag() != null && !z.letzterTag().isBefore(z.ersterTag())) {
                long tage = ChronoUnit.DAYS.between(z.ersterTag(), z.letzterTag()) + 1;
                long arbeitstage = 0;
                for (LocalDate d = z.ersterTag(); !d.isAfter(z.letzterTag()); d = d.plusDays(1)) if (UiKit.istArbeitstag(d)) arbeitstage++;
                Label zahl = UiKit.einzeilig(String.valueOf(tage), "count-zahl");
                if (z.ohneAttest() && tage > 3) zahl.getStyleClass().add("bad");
                HBox count = new HBox(8, zahl, UiKit.text((tage == 1 ? "Kalendertag" : "Kalendertage") + " krank, davon "
                        + UiKit.anzahl(arbeitstage, "Arbeitstag", "Arbeitstage"), "sub"));
                count.setAlignment(Pos.BASELINE_LEFT);
                karte.getChildren().add(count);
            }
            VBox noten = new VBox(8);
            p.fehler.forEach(t -> noten.getChildren().add(UiKit.hinweis("err", t)));
            p.warnungen.forEach(t -> noten.getChildren().add(UiKit.hinweis("warn", t)));
            p.infos.forEach(t -> noten.getChildren().add(UiKit.hinweis("info", t)));
            if (p.fehler.isEmpty()) p.ok.forEach(t -> noten.getChildren().add(UiKit.hinweis("ok", t)));
            if (!noten.getChildren().isEmpty()) karte.getChildren().add(noten);

            fehlerNote.setText(p.fehler.isEmpty() ? "" : StammdatenSeiten.fehlerZahl(p.fehler.size()));
            speichern.setDisable(!p.fehler.isEmpty());
        }

        /**
         * Zeigt den Zeitraum Tag für Tag: zuletzt gearbeitet, krank, ab dem 4. Tag ohne Attest rot, zurück.
         * Lange Zeiträume werden in der Mitte gekürzt.
         */
        private Node tagesstreifen(Zeitraum z) {
            if (z.ersterTag() == null) {
                StackPane leer = new StackPane(UiKit.muted("Sobald ein Datum eingetragen ist, erscheint hier der Zeitraum Tag für Tag."));
                leer.setPadding(new Insets(18, 6, 18, 6));
                return leer;
            }
            LocalDate heute = LocalDate.now();
            LocalDate erster = z.ersterTag();
            LocalDate letzter = z.letzterTag() == null || z.letzterTag().isBefore(erster) ? erster : z.letzterTag();
            LocalDate start = z.zuletztGearbeitet() != null && z.zuletztGearbeitet().isBefore(erster) ? z.zuletztGearbeitet() : erster.minusDays(1);
            LocalDate ende = z.abgeschlossen() && z.wieder() != null && z.wieder().isAfter(letzter) ? z.wieder() : letzter.plusDays(1);
            if (z.ohneAttest() && !z.abgeschlossen() && ende.isBefore(erster.plusDays(3))) ende = erster.plusDays(3);
            if (ChronoUnit.DAYS.between(start, ende) > 40) ende = start.plusDays(40);

            List<LocalDate> tage = new ArrayList<>();
            for (LocalDate d = start; !d.isAfter(ende); d = d.plusDays(1)) tage.add(d);
            if (tage.size() > 8) {
                List<LocalDate> kurz = new ArrayList<>(tage.subList(0, 4));
                kurz.add(null); // Lücke
                kurz.addAll(tage.subList(tage.size() - 3, tage.size()));
                tage = kurz;
            }

            HBox streifen = new HBox(6);
            streifen.setPadding(new Insets(10, 0, 2, 0));
            for (LocalDate d : tage) {
                if (d == null) {
                    streifen.getChildren().add(UiKit.einzeilig("···", "day-luecke"));
                    continue;
                }
                String klasse = "";
                String text = "";
                boolean krank = !d.isBefore(erster) && !d.isAfter(letzter);
                if (d.equals(z.zuletztGearbeitet()) && !krank) {
                    klasse = "work";
                    text = "gearbeitet";
                } else if (krank) {
                    klasse = "sick";
                    text = z.ohneAttest() ? "krank" : (z.ohneBis() != null && !d.isAfter(z.ohneBis()) ? "ohne" : "Attest");
                    if (z.ohneAttest() && ChronoUnit.DAYS.between(erster, d) >= 3) {
                        klasse = "over";
                        text = "Attest!";
                    }
                } else if (z.abgeschlossen() && d.equals(z.wieder())) {
                    klasse = "back";
                    text = "zurück";
                } else if (!UiKit.istArbeitstag(d)) {
                    text = "frei";
                } else if (z.ohneAttest() && !z.abgeschlossen() && d.isAfter(letzter)) {
                    text = ChronoUnit.DAYS.between(erster, d) >= 3 ? "Attest!" : "offen";
                }
                VBox zelle = new VBox(0,
                        UiKit.einzeilig(UiKit.WOCHENTAG.format(d).replace(".", ""), "day-wd"),
                        UiKit.einzeilig(String.valueOf(d.getDayOfMonth()), "day-nr"),
                        UiKit.einzeilig(text.isEmpty() ? " " : text, "day-lb"));
                zelle.getStyleClass().add("day");
                if (!klasse.isEmpty()) zelle.getStyleClass().add(klasse);
                if (UiKit.istWochenende(d)) zelle.getStyleClass().add("we");
                zelle.setMaxWidth(Double.MAX_VALUE);

                StackPane platz = new StackPane(zelle);
                if (d.equals(heute)) {
                    Label marke = UiKit.einzeilig("heute", "day-heute");
                    StackPane.setAlignment(marke, Pos.TOP_CENTER);
                    marke.setTranslateY(-8);
                    platz.getChildren().add(marke);
                }
                HBox.setHgrow(platz, Priority.ALWAYS);
                streifen.getChildren().add(platz);
            }
            return streifen;
        }

        /** Neuer Fall: alte Krankheitsdaten einer früheren, abgeschlossenen Meldung entfernen. */
        private void neuerFallFallsNoetig(Mitarbeiter ziel) {
            if (!istOffen(vorhanden)) {
                ziel.setZuletztGearbeitet(null);
                ziel.setTagWiederaufnahme(null);
                ziel.setArbeitsunfaehigOhneAuVon(null);
                ziel.setArbeitsunfaehigOhneAuBis(null);
                ziel.setArbeitsunfaehigMitAuVon(null);
                ziel.setArbeitsunfaehigMitAuBis(null);
                ziel.setEigenverschulden(false);
                ziel.setArbeitsunfall(false);
                ziel.setDurchDritteVerursacht(false);
                ziel.setBemerkung(null);
            }
        }

        /** Bisherige Sachbearbeitung der offenen Meldung plus die aktuelle Bearbeiterin (ohne Dopplung). */
        private List<String> sachbearbeiterListe() {
            List<String> l = new ArrayList<>();
            if (istOffen(vorhanden)) l.addAll(UiKit.liste(vorhanden.getSachbearbeiter()));
            String ich = app.bearbeiterName();
            if (!l.contains(ich)) l.add(ich);
            return l;
        }

        // ---- ohne Attest ----

        private void angabenOhneAttest(VBox inhalt) {
            LocalDate heute = LocalDate.now();
            DatePicker zuletzt = UiKit.datumsfeld(UiKit.letzterArbeitstag(heute));
            DatePicker bis = UiKit.datumsfeld(null);
            TextField uhr = UiKit.textfeld("16:00", "");
            uhr.setDisable(true);

            VBox pruefKarte = UiKit.karte();
            Label fehlerNote = UiKit.einzeilig("", "fnote-err");
            Button speichern = UiKit.knopfMitIcon("check", "Krankmeldung speichern", "btn-primary");

            Runnable pruefen = () -> {
                Pruefung p = new Pruefung();
                LocalDate z = zuletzt.getValue();
                LocalDate von = z == null ? null : UiKit.naechsterArbeitstag(z);
                LocalDate b = bis.getValue();
                LocalDate letzter = null;
                if (z == null) {
                    p.fehler.add("Bitte „Zuletzt gearbeitet am“ angeben.");
                } else {
                    if (z.isAfter(heute)) p.fehler.add("„Zuletzt gearbeitet am“ liegt in der Zukunft.");
                    p.infos.add("Arbeitsunfähig ab " + UiKit.datumWt(von) + ", dem nächsten Arbeitstag nach dem letzten Arbeitstag.");
                    if (b != null) {
                        letzter = b;
                        long n = ChronoUnit.DAYS.between(von, b) + 1;
                        if (b.isBefore(von)) p.fehler.add("„Arbeitsunfähig bis“ liegt vor dem ersten Krankheitstag (" + UiKit.datum(von) + ").");
                        else if (n > 3) p.fehler.add(n + " Kalendertage: Ab dem 4. Tag ist ein Attest nötig. Bitte zurückgehen und „Mit Attest“ wählen.");
                        else p.ok.add(UiKit.anzahl(n, "Kalendertag", "Kalendertage") + " ohne Attest, das ist zulässig.");
                    } else {
                        letzter = heute.isAfter(von) ? heute : von;
                        long n = ChronoUnit.DAYS.between(von, heute) + 1;
                        if (n > 3) p.warnungen.add("Heute ist bereits Tag " + n + ". Ab dem 4. Kalendertag ist ein Attest nötig.");
                        else if (n >= 1) p.infos.add("Heute ist Tag " + n + " von 3. Ein Attest ist nötig ab " + UiKit.datumWt(von.plusDays(3)) + ".");
                    }
                }
                zeigePruefung(pruefKarte, p, new Zeitraum(true, false, von, letzter, z, null, null), fehlerNote, speichern);
            };
            zuletzt.valueProperty().addListener((o, a, n) -> pruefen.run());
            bis.valueProperty().addListener((o, a, n) -> pruefen.run());

            speichern.setOnAction(e -> {
                LocalDate z = zuletzt.getValue();
                if (z == null) return;
                try {
                    neuerFallFallsNoetig(ma);
                    ma.setZuletztGearbeitet(z.atTime(16, 0));
                    ma.setArbeitsunfaehigOhneAuVon(UiKit.naechsterArbeitstag(z));
                    ma.setArbeitsunfaehigOhneAuBis(bis.getValue());
                    app.mitarbeiterRepo.update(ma);
                    ohneAttest m = new ohneAttest();
                    m.setMitarbeiter(ma);
                    m.setSachbearbeiter(sachbearbeiterListe());
                    app.meldungRepo.saveOrUpdate(m);
                    app.toast(ma.getVorname() + " " + ma.getNachname() + " ist krankgemeldet");
                    app.zeige("start");
                } catch (Exception ex) {
                    app.fehler(ex);
                }
            });

            VBox formularKarte = UiKit.karte(
                    UiKit.hinweis("info", "Der Vorgang wird nur gespeichert. Die Meldung ans Personaldezernat entsteht erst mit der Gesundmeldung."),
                    UiKit.zweiSpalten(new Feld("Zuletzt gearbeitet am", zuletzt, null), new Feld("Uhrzeit", uhr, "Ohne Attest immer 16:00 Uhr."),
                            new Feld("Arbeitsunfähig bis (voraussichtlich)", bis, "Optional. Lässt sich bei der Gesundmeldung noch ändern.")));
            zweiteilig(inhalt, formularKarte, pruefKarte);
            fuss.getChildren().addAll(UiKit.spacer(), fehlerNote, speichern);
            pruefen.run();
        }

        // ---- mit Attest (neu, Attest nachgereicht oder Verlängerung) ----

        private void angabenMitAttest(VBox inhalt) {
            LocalDate heute = LocalDate.now();
            boolean verlaengerung = vorhanden instanceof mitAttest;
            boolean nachgereicht = vorhanden instanceof ohneAttest;
            boolean offen = istOffen(vorhanden);
            LocalDateTime zg = offen ? ma.getZuletztGearbeitet() : null;
            LocalDate altOhneVon = offen ? ma.getArbeitsunfaehigOhneAuVon() : null;
            LocalDate altOhneBis = offen ? ma.getArbeitsunfaehigOhneAuBis() : null;
            LocalDate altesEnde = verlaengerung ? ma.getArbeitsunfaehigMitAuBis() : null;
            // Attest nachgereicht: Die Tage ohne Attest enden spätestens am 3. Tag, das Attest beginnt am Tag danach
            if (nachgereicht && altOhneVon != null && altOhneBis == null) {
                long bisher = Math.max(0, ChronoUnit.DAYS.between(altOhneVon, heute) - 1);
                altOhneBis = altOhneVon.plusDays(Math.min(2, bisher));
            }

            DatePicker zuletzt = UiKit.datumsfeld(zg != null ? zg.toLocalDate() : UiKit.letzterArbeitstag(heute));
            TextField uhr = UiKit.textfeld(zg != null ? zg.toLocalTime().toString() : "16:00", "z. B. 16:00");
            DatePicker ohneVon = UiKit.datumsfeld(altOhneVon);
            DatePicker ohneBis = UiKit.datumsfeld(altOhneBis);
            DatePicker mitVon = UiKit.datumsfeld(verlaengerung ? ma.getArbeitsunfaehigMitAuVon()
                    : nachgereicht && altOhneBis != null ? altOhneBis.plusDays(1) : heute);
            DatePicker mitBis = UiKit.datumsfeld(null);
            mitVon.setDisable(verlaengerung);
            Umschalter unfall = new Umschalter(UiKit.jaNein(offen ? ma.getArbeitsunfall() : false), "Nein", "Ja");
            Umschalter dritte = new Umschalter(UiKit.jaNein(offen ? ma.getDurchDritteVerursacht() : false), "Nein", "Ja");
            Umschalter eigen = new Umschalter(UiKit.jaNein(offen ? ma.getEigenverschulden() : false), "Nein", "Ja");
            Feld fUhr = new Feld("Uhrzeit", uhr, null);

            VBox unfallHinweis = new VBox();
            VBox pruefKarte = UiKit.karte();
            Label fehlerNote = UiKit.einzeilig("", "fnote-err");
            Button speichern = weiterKnopf("Weiter zur Prüfung");

            Runnable pruefen = () -> {
                Pruefung p = new Pruefung();
                LocalDate z = zuletzt.getValue(), oV = ohneVon.getValue(), oB = ohneBis.getValue(), mV = mitVon.getValue(), mB = mitBis.getValue();
                LocalDate erster = oV != null ? oV : mV;
                if (mV == null) p.fehler.add("Bitte „Arbeitsunfähig mit Attest ab“ angeben.");
                if (mB == null) p.fehler.add("Bitte „voraussichtlich bis“ laut Bescheinigung angeben.");
                if (mV != null && mB != null) {
                    if (mB.isBefore(mV)) p.fehler.add("„voraussichtlich bis“ liegt vor „ab“.");
                    else p.ok.add("Bescheinigung über " + UiKit.anzahl(ChronoUnit.DAYS.between(mV, mB) + 1, "Kalendertag", "Kalendertage") + ".");
                }
                if (verlaengerung && altesEnde != null && mB != null && !mB.isAfter(altesEnde)) {
                    p.fehler.add("Die Verlängerung muss nach dem bisherigen Ende (" + UiKit.datum(altesEnde) + ") liegen.");
                }
                if ((oV == null) != (oB == null)) {
                    p.fehler.add("Tage ohne Attest: bitte „vom“ und „bis“ angeben oder beide Felder leer lassen.");
                } else if (oV != null) {
                    if (oB.isBefore(oV)) p.fehler.add("Tage ohne Attest: „bis“ liegt vor „vom“.");
                    else if (mV != null && !oB.isBefore(mV)) p.fehler.add("Die Tage ohne Attest müssen vor dem Beginn des Attests liegen.");
                    else if (ChronoUnit.DAYS.between(oV, oB) + 1 > 3) p.warnungen.add("Mehr als 3 Kalendertage ohne Attest. Bitte die Daten prüfen.");
                }
                if (!verlaengerung) {
                    if (z == null) p.fehler.add("Bitte „Zuletzt gearbeitet am“ angeben.");
                    else if (erster != null && z.isAfter(erster)) p.fehler.add("„Zuletzt gearbeitet am“ liegt nach dem ersten Krankheitstag.");
                    else if (erster != null && z.isBefore(UiKit.letzterArbeitstag(erster))) {
                        p.infos.add("Der letzte Arbeitstag liegt nicht direkt vor der Krankheit, zum Beispiel wegen Urlaub. Das ist in Ordnung.");
                    }
                    if (uhrzeit(uhr.getText()) == null) {
                        p.fehler.add("Bitte die Uhrzeit als Stunde und Minute angeben, zum Beispiel 16:00.");
                        fUhr.fehler("Beispiel: 16:00");
                    } else {
                        fUhr.ok();
                    }
                }
                boolean ja = "Ja".equals(unfall.wert());
                dritte.setDisable(!ja);
                eigen.setDisable(!ja);
                if (!ja) {
                    dritte.setze("Nein");
                    eigen.setze("Nein");
                }
                unfallHinweis.getChildren().setAll(ja
                        ? UiKit.hinweis("warn", "Bei einem Arbeitsunfall sind zusätzliche Meldungen nötig (Unfallanzeige). Diese laufen weiter getrennt.")
                        : UiKit.help("Vorbelegt mit „Nein“. Die beiden unteren Fragen gehören zum Arbeitsunfall und werden erst dann gefragt."));
                zeigePruefung(pruefKarte, p, new Zeitraum(false, true, erster, mB != null ? mB : mV, verlaengerung ? null : z, null, oB), fehlerNote, speichern);
            };
            for (DatePicker dp : List.of(zuletzt, ohneVon, ohneBis, mitVon, mitBis)) dp.valueProperty().addListener((o, a, n) -> pruefen.run());
            uhr.textProperty().addListener((o, a, n) -> pruefen.run());
            unfall.beiAenderung(pruefen);

            speichern.setOnAction(e -> {
                try {
                    // Nur vormerken – in die Datenbank kommt es erst mit "Vorgang abschließen"
                    Mitarbeiter e2 = app.mitarbeiterRepo.findById(ma.getId());
                    neuerFallFallsNoetig(e2);
                    if (!verlaengerung) e2.setZuletztGearbeitet(zuletzt.getValue().atTime(uhrzeit(uhr.getText())));
                    e2.setArbeitsunfaehigOhneAuVon(ohneVon.getValue());
                    e2.setArbeitsunfaehigOhneAuBis(ohneBis.getValue());
                    e2.setArbeitsunfaehigMitAuVon(mitVon.getValue());
                    e2.setArbeitsunfaehigMitAuBis(mitBis.getValue());
                    e2.setArbeitsunfall("Ja".equals(unfall.wert()));
                    e2.setDurchDritteVerursacht("Ja".equals(dritte.wert()));
                    e2.setEigenverschulden("Ja".equals(eigen.wert()));
                    if (verlaengerung) e2.setBemerkung("Verlängerung");

                    mitAttest m = new mitAttest();
                    m.setMitarbeiter(e2);
                    m.setSachbearbeiter(sachbearbeiterListe());
                    m.setAttesttyp(elektronisch);
                    m.setAttestDatei(elektronisch ? null : attestDatei);
                    entwurfMa = e2;
                    entwurfMeldung = m;
                    formular = "km";
                    gehe("check", true);
                } catch (Exception ex) {
                    app.fehler(ex);
                }
            });

            VBox formularKarte = UiKit.karte();
            if (verlaengerung) {
                formularKarte.getChildren().add(UiKit.hinweis("info", "Bisheriges Ende: " + UiKit.datum(altesEnde) + ".",
                        "Tragen Sie das neue Ende laut Folgebescheinigung ein."));
            }
            if (nachgereicht) {
                formularKarte.getChildren().add(UiKit.hinweis("info", "Der Vorgang wird in eine Krankmeldung mit Attest umgewandelt.",
                        "Die ersten Krankheitstage ohne Attest bleiben im Formular erhalten."));
            }
            if (!verlaengerung) {
                formularKarte.getChildren().add(UiKit.zweiSpalten(new Feld("Zuletzt gearbeitet am", zuletzt, null), fUhr));
            }
            VBox fragen = new VBox(8,
                    frage("Liegt ein Arbeits-/Dienstunfall vor?", unfall),
                    frage("Wurde die Arbeits-/Dienstunfähigkeit durch einen Dritten verursacht?", dritte),
                    frage("Liegt ein Eigenverschulden vor?", eigen), unfallHinweis);
            formularKarte.getChildren().addAll(
                    UiKit.zweiSpalten(new Feld("Arbeitsunfähig mit Attest ab", mitVon, null), new Feld("voraussichtlich bis", mitBis, "Laut Bescheinigung."),
                            new Feld("Zuvor ohne Attest krank vom", ohneVon, "Optional."), new Feld("bis", ohneBis, null)),
                    fragen);
            zweiteilig(inhalt, formularKarte, pruefKarte);
            fuss.getChildren().addAll(UiKit.spacer(), fehlerNote, speichern);
            pruefen.run();
        }

        private Node frage(String text, Umschalter schalter) {
            Label l = UiKit.text(text);
            HBox.setHgrow(l, Priority.ALWAYS);
            l.setMaxWidth(Double.MAX_VALUE);
            HBox h = new HBox(14, l, schalter);
            h.setAlignment(Pos.CENTER_LEFT);
            return h;
        }

        // ---- Gesundmeldung ----

        private void angabenGesund(VBox inhalt) {
            boolean mitAu = "gm".equals(formular);
            LocalDate erster = ersterTag(ma);
            LocalDate attestBis = ma.getArbeitsunfaehigMitAuBis();
            LocalDate vorschlag = mitAu ? attestBis
                    : ma.getArbeitsunfaehigOhneAuBis() != null ? ma.getArbeitsunfaehigOhneAuBis() : UiKit.letzterArbeitstag(LocalDate.now());
            if (vorschlag != null && erster != null && vorschlag.isBefore(erster)) vorschlag = erster;
            DatePicker bis = UiKit.datumsfeld(vorschlag);
            DatePicker wieder = UiKit.datumsfeld(vorschlag == null ? null : UiKit.naechsterArbeitstag(vorschlag));
            // Die Wiederaufnahme folgt dem Ende, bis die Nutzerin sie selbst ändert
            boolean[] wiederVorgeschlagen = {true};
            boolean[] programmSetzt = {false};
            wieder.valueProperty().addListener((o, a, n) -> {
                if (!programmSetzt[0]) wiederVorgeschlagen[0] = false;
            });
            TextField bemerkung = UiKit.textfeld(ma.getBemerkung(), "Freitext, optional");
            FlowPane chips = new FlowPane(6, 6);
            Runnable zeichneChips = () -> {
                List<String> teile = teile(bemerkung.getText());
                for (Node n : chips.getChildren()) {
                    n.getStyleClass().remove("chip-on");
                    if (teile.contains(((Button) n).getText())) n.getStyleClass().add("chip-on");
                }
            };
            for (String c : List.of("Kind krank", "4-Tage-Woche", "Urlaub im Anschluss", "Gleitzeit im Anschluss")) {
                Button chip = new Button(c);
                chip.getStyleClass().add("chip");
                chip.setOnAction(e -> {
                    List<String> teile = teile(bemerkung.getText());
                    if (!teile.remove(c)) teile.add(c);
                    bemerkung.setText(String.join("; ", teile));
                });
                chips.getChildren().add(chip);
            }
            bemerkung.textProperty().addListener((o, a, n) -> zeichneChips.run());
            zeichneChips.run();

            VBox pruefKarte = UiKit.karte();
            Label fehlerNote = UiKit.einzeilig("", "fnote-err");
            Button speichern = weiterKnopf("Weiter zur Prüfung");

            Runnable pruefen = () -> {
                Pruefung p = new Pruefung();
                LocalDate b = bis.getValue(), w = wieder.getValue();
                if (b == null) {
                    p.fehler.add("Bitte „Arbeitsunfähig bis“ angeben.");
                } else if (erster != null && b.isBefore(erster)) {
                    p.fehler.add("„Arbeitsunfähig bis“ liegt vor dem Krankheitsbeginn (" + UiKit.datum(erster) + ").");
                } else {
                    if (!mitAu && erster != null) {
                        long n = ChronoUnit.DAYS.between(erster, b) + 1;
                        if (n > 3) p.fehler.add(n + " Kalendertage: Ab dem 4. Tag ist ein Attest nötig. Bitte zuerst über „Krankmeldung“ das Attest nachtragen.");
                        else p.ok.add(UiKit.anzahl(n, "Kalendertag", "Kalendertage") + " ohne Attest, das ist zulässig.");
                    }
                    if (mitAu && attestBis != null) {
                        if (b.isBefore(attestBis)) p.infos.add("Früher gesund als in der Bescheinigung (" + UiKit.datum(attestBis) + "). Gemeldet wird der tatsächliche Tag.");
                        else if (b.isAfter(attestBis)) p.warnungen.add("Länger krank als in der Bescheinigung (" + UiKit.datum(attestBis) + "). Liegt eine Folgebescheinigung vor?");
                    }
                    if (w == null) p.fehler.add("Bitte den Tag der Wiederaufnahme angeben.");
                    else if (!w.isAfter(b)) p.fehler.add("Die Wiederaufnahme muss nach dem letzten Krankheitstag liegen.");
                    else if (!UiKit.istArbeitstag(w)) p.warnungen.add(UiKit.datumWt(w) + " ist kein Arbeitstag.");
                    else if (!w.equals(UiKit.naechsterArbeitstag(b))) p.infos.add("Zwischen Krankheit und Wiederaufnahme liegen Arbeitstage. Bei Urlaub oder Gleitzeit bitte unter „Bemerkung“ vermerken.");
                    else p.ok.add("Wiederaufnahme am nächsten Arbeitstag.");
                }
                LocalDate zuletzt = ma.getZuletztGearbeitet() == null ? null : ma.getZuletztGearbeitet().toLocalDate();
                zeigePruefung(pruefKarte, p, new Zeitraum(!mitAu, true, erster, b, zuletzt, w, mitAu ? ma.getArbeitsunfaehigOhneAuBis() : null), fehlerNote, speichern);
            };
            bis.valueProperty().addListener((o, a, n) -> {
                if (n != null && wiederVorgeschlagen[0]) {
                    programmSetzt[0] = true;
                    wieder.setValue(UiKit.naechsterArbeitstag(n));
                    programmSetzt[0] = false;
                }
                pruefen.run();
            });
            wieder.valueProperty().addListener((o, a, n) -> pruefen.run());

            speichern.setOnAction(e -> {
                try {
                    // Offene Frage im Team: Bei "mit Attest" überschreibt das tatsächliche Ende hier das Datum
                    // der Bescheinigung – ein eigenes Feld "tatsächlich bis" gibt es im Modell noch nicht.
                    // Nur vormerken – abgeschlossen ist die Meldung erst mit "Vorgang abschließen"
                    Mitarbeiter e2 = app.mitarbeiterRepo.findById(ma.getId());
                    if (mitAu) e2.setArbeitsunfaehigMitAuBis(bis.getValue());
                    else e2.setArbeitsunfaehigOhneAuBis(bis.getValue());
                    e2.setTagWiederaufnahme(wieder.getValue().atStartOfDay());
                    e2.setBemerkung(bemerkung.getText().isBlank() ? null : bemerkung.getText().trim());

                    Gesundmeldung g = new Gesundmeldung();
                    g.setMitarbeiter(e2);
                    g.setSachbearbeiter(sachbearbeiterListe());
                    entwurfMa = e2;
                    entwurfMeldung = g;
                    gehe("check", true);
                } catch (Exception ex) {
                    app.fehler(ex);
                }
            });

            String[][] alt = mitAu ? new String[][]{
                    ma.getArbeitsunfaehigOhneAuVon() == null ? null : new String[]{"Ohne Bescheinigung", UiKit.datum(ma.getArbeitsunfaehigOhneAuVon()) + " bis " + UiKit.datum(ma.getArbeitsunfaehigOhneAuBis())},
                    {"Arbeitsunfähig seit", UiKit.datumWt(ma.getArbeitsunfaehigMitAuVon())},
                    {"Laut Bescheinigung bis", UiKit.datumWt(attestBis)},
                    {"Bescheinigung", vorhanden instanceof mitAttest a && Boolean.FALSE.equals(a.getAttesttyp()) ? "beigefügt bzw. direkt übermittelt" : "elektronisch übermittelt"}}
                    : new String[][]{
                    {"Arbeitsunfähig seit", UiKit.datumWt(ma.getArbeitsunfaehigOhneAuVon())},
                    {"Zuletzt gearbeitet", ma.getZuletztGearbeitet() == null ? "–" : UiKit.datumWt(ma.getZuletztGearbeitet().toLocalDate()) + ", " + ma.getZuletztGearbeitet().toLocalTime() + " Uhr"}};
            HBox fromKopf = new HBox(8, UiKit.icon("lock", 15), UiKit.einzeilig("Aus der Krankmeldung übernommen", "fett"), UiKit.spacer(), UiKit.einzeilig("nicht änderbar", "help"));
            fromKopf.setAlignment(Pos.CENTER_LEFT);
            VBox frombox = new VBox(10, fromKopf, UiKit.kv(alt));
            frombox.getStyleClass().add("frombox");

            VBox formularKarte = UiKit.karte(frombox,
                    UiKit.zweiSpalten(new Feld("Arbeitsunfähig bis", bis, null), new Feld("Tag der Wiederaufnahme", wieder, "Vorgeschlagen wird der nächste Arbeitstag.")),
                    new Feld("Bemerkung", new VBox(8, bemerkung, chips), null));
            zweiteilig(inhalt, formularKarte, pruefKarte);
            fuss.getChildren().addAll(UiKit.spacer(), fehlerNote, speichern);
            pruefen.run();
        }

        // ---------------- Schritt ②: Prüfen und senden ----------------

        private void schrittPruefen(VBox inhalt) throws SQLException {
            inhalt.setMaxWidth(1120);
            // Angezeigt wird der Entwurf aus dem Schritt "Angaben" – gespeichert ist davon noch nichts
            Mitarbeiter m = entwurfMa;
            Meldung meldung = entwurfMeldung;
            if (m == null || meldung == null) {
                inhalt.getChildren().add(UiKit.hinweis("warn", "Die Angaben fehlen.", "Bitte einen Schritt zurückgehen und die Angaben erneut bestätigen."));
                return;
            }
            mailGeoeffnet = false;
            Einstellungen einst = app.einstellungenRepo.load();
            List<PD_Mitarbeiter> empf = app.service.zustaendigeFuer(m);
            Sachbearbeiter ich = app.aktuellerBearbeiter();

            Formular f = Formular.vonKuerzel(formular);
            String artText = f.art();
            String dateiname = PdfFormularService.dateiname(f, m, LocalDate.now());
            // Ablage des Programms (Speicherort bzw. data/meldungen) – nur für den E-Mail-Anhang und die Löschfrist,
            // in der Oberfläche nicht sichtbar
            Path ablage = PdfFormularService.zielOrdner(einst);
            pdfDaten = null;
            int lauf = ++pdfLauf;

            // ---- links: das echte Formular ----
            StackPane blatt = new StackPane(ladeAnzeige("Formular wird ausgefüllt …"));
            blatt.setMinWidth(0);
            VBox wrap = new VBox(blatt);
            wrap.getStyleClass().add("paperwrap");
            wrap.setMinWidth(0);

            Label status = UiKit.text("Speichert eine Kopie des Formulars in einem Ordner Ihrer Wahl.", "help");
            Button speichern = UiKit.knopfMitIcon("doc", "PDF speichern …", "btn-sm");
            speichern.setDisable(true);
            HBox pdfLeiste = new HBox(12, speichern, status);
            pdfLeiste.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(status, Priority.ALWAYS);

            VBox links = new VBox(10,
                    new VBox(1, UiKit.einzeilig("1. Formular", "h2"),
                            UiKit.text("Das Originalformular „" + f.titel() + "“, ausgefüllt mit Ihren Angaben.", "help")),
                    wrap, pdfLeiste);

            // ---- rechts: E-Mail ----
            FlowPane an = new FlowPane(6, 6);
            for (PD_Mitarbeiter p : empf) an.getChildren().add(adresse(p.getEmail(), true));
            FlowPane cc = new FlowPane(6, 6);
            for (String a : UiKit.liste(m.getWeitereArbeitgeberEmails())) cc.getChildren().add(adresse(a, true));
            if (cc.getChildren().isEmpty()) cc.getChildren().add(UiKit.einzeilig("niemand", "muted"));

            TextField betreff = UiKit.textfeld(artText + " für " + m.getNachname() + ", " + m.getVorname(), "");
            String vorlage = einst.getMailVorlage() == null || einst.getMailVorlage().isBlank() ? EinstellungenSeiten.STANDARD_MAIL : einst.getMailVorlage();
            TextArea nachricht = new TextArea(vorlage.replace("{art}", artText).replace("{vorname}", m.getVorname())
                    .replace("{nachname}", m.getNachname()).replace("{empfaenger}", namen(empf)).replace("Guten Tag ,", "Guten Tag,"));
            nachricht.setWrapText(true);
            nachricht.setPrefRowCount(7);

            Label pdfUnter = UiKit.einzeilig("wird beim Öffnen der E-Mail angehängt", "prow-sub");
            VBox anhaenge = new VBox(8, dateiChip("PDF", false, dateiname, pdfUnter));
            Path attest = meldung instanceof mitAttest a ? a.getAttestDatei() : null;
            if (attest != null) {
                boolean da = Files.isRegularFile(attest);
                anhaenge.getChildren().add(dateiChip("AU", true, attest.getFileName().toString(),
                        UiKit.einzeilig(da ? "Bescheinigung" : "Datei nicht mehr vorhanden – wird nicht angehängt", da ? "prow-sub" : "fehlertext")));
            }

            VBox mailKarte = UiKit.karte();
            if (empf.isEmpty()) {
                mailKarte.getChildren().add(UiKit.hinweis("warn", "Für diese Gruppe ist im Dezernat niemand als zuständig eingetragen.",
                        "Bitte unter Stammdaten, Dezernat nachtragen."));
            } else {
                mailKarte.getChildren().add(new Feld("An", an, null));
            }
            mailKarte.getChildren().addAll(new Feld("In Kopie", cc, null), new Feld("Betreff", betreff, null),
                    new Feld("Nachricht", nachricht, MailProgramm.istWindows() ? "Ihre Signatur fügt Outlook selbst an." : null),
                    new Feld(anhaenge.getChildren().size() > 1 ? "Anhänge" : "Anhang", anhaenge, null));
            VBox rechts = new VBox(10,
                    new VBox(1, UiKit.einzeilig("2. E-Mail", "h2"), UiKit.text("An das Personaldezernat. Sachbearbeitung: " + String.join(", ", UiKit.liste(meldung.getSachbearbeiter())) + ".", "help")),
                    mailKarte);

            // Beide Spalten dürfen schmaler werden als ihr Inhalt es gern hätte – sonst rutscht die E-Mail aus dem Fenster
            links.setMinWidth(0);
            rechts.setMinWidth(0);
            GridPane g = UiKit.spalten(new double[]{54, 46}, links, rechts);
            GridPane.setValignment(links, VPos.TOP);
            GridPane.setValignment(rechts, VPos.TOP);
            inhalt.getChildren().add(g);

            // ---- Fußzeile: erst E-Mail öffnen, danach "Vorgang abschließen" ----
            String mailText = MailProgramm.istWindows() ? "In Outlook öffnen" : "Im Mailprogramm öffnen";
            Button mail = UiKit.knopfMitIcon("ext", mailText, "btn-primary");
            mail.setDisable(true);
            Button abschliessen = UiKit.knopfMitIcon("check", "Vorgang abschließen", "btn-primary");
            Label notiz = UiKit.einzeilig("Gespeichert wird erst mit „Vorgang abschließen“. Bis dahin bleibt der Status unverändert.", "fnote");
            Button start = UiKit.knopf("Zur Startseite", "btn-ghost");
            start.setOnAction(e -> verlassen());
            fuss.getChildren().addAll(notiz, UiKit.spacer(), start, mail);

            // Nach dem Öffnen der E-Mail: "Vorgang abschließen" wird zum Hauptknopf, die E-Mail lässt sich erneut öffnen
            Runnable nachMail = () -> {
                mailGeoeffnet = true;
                mail.setText("Erneut öffnen");
                mail.getStyleClass().remove("btn-primary");
                notiz.setText("Ist die E-Mail gesendet? Dann den Vorgang abschließen.");
                if (!fuss.getChildren().contains(abschliessen)) {
                    fuss.getChildren().add(abschliessen);
                    Anim.pop(abschliessen);
                }
                abschliessen.requestFocus();
            };

            abschliessen.setOnAction(e -> {
                abschliessen.setDisable(true);
                try {
                    // Erst jetzt ändert sich der Status: Krankheitsdaten und Meldung werden gespeichert
                    app.mitarbeiterRepo.update(m);
                    app.meldungRepo.saveOrUpdate(meldung);
                    app.toast(meldung instanceof Gesundmeldung
                            ? "Gesundmeldung für " + m.getVorname() + " " + m.getNachname() + " abgeschlossen"
                            : "Krankmeldung für " + m.getVorname() + " " + m.getNachname() + " abgeschlossen");
                    entwurfMeldung = null;
                    entwurfMa = null;
                    app.zeige("start");
                } catch (Exception ex) {
                    abschliessen.setDisable(false);
                    app.fehler(ex);
                }
            });

            speichern.setOnAction(e -> pdfExportieren(dateiname, ablage, speichern, status));

            mail.setOnAction(e -> {
                mail.setDisable(true);
                String vorher = mail.getText();
                mail.setText("Wird geöffnet …");
                List<String> anAdressen = new ArrayList<>();
                for (PD_Mitarbeiter p : empf) if (p.getEmail() != null && !p.getEmail().isBlank()) anAdressen.add(p.getEmail());
                List<String> kopie = UiKit.liste(m.getWeitereArbeitgeberEmails());
                String betreffText = betreff.getText();
                String text = nachricht.getText();
                app.imHintergrund(() -> {
                    Path p = pdfAblegen(f, meldung, ablage, dateiname);
                    List<Path> dateien = new ArrayList<>(List.of(p));
                    if (attest != null && Files.isRegularFile(attest)) dateien.add(attest);
                    return MailProgramm.oeffne(new MailEntwurf(anAdressen, kopie, betreffText, text, dateien));
                }, erg -> {
                    mail.setText(vorher);
                    mail.setDisable(false);
                    pdfUnter.setText("angehängt");
                    nachMail.run();
                    app.toast(erg.hinweis(), erg.weg() == MailProgramm.Weg.MAILTO ? "warn" : "ok");
                }, ex -> {
                    mail.setText(vorher);
                    mail.setDisable(false);
                    KrankmeldungApp.protokolliere(ex);
                    String grund = ex instanceof java.nio.file.FileSystemException ? speicherGrund(ex, ablage) : KrankmeldungApp.kurz(ex);
                    app.dialog("warn", "warn", "E-Mail ließ sich nicht öffnen", UiKit.text(grund
                                    + "\n\nSie können das PDF über „PDF speichern …“ sichern und von Hand versenden. Danach den Vorgang abschließen.", "modal-text"),
                            List.of(new KrankmeldungApp.Aktion("PDF speichern …", "", () -> pdfExportieren(dateiname, ablage, speichern, status)),
                                    new KrankmeldungApp.Aktion("Schließen", "btn-primary", null)));
                    nachMail.run();
                });
            });

            // ---- Formular im Hintergrund ausfüllen und als Bild zeigen ----
            PD_Mitarbeiter zHd = empf.isEmpty() ? null : empf.get(0);
            app.imHintergrund(() -> {
                byte[] daten = app.pdf.ausfuellen(f, m, meldung, einst, zHd, ich, LocalDate.now());
                return Map.entry(daten, alsFxBild(PdfFormularService.seiteAlsBild(daten, 0, 2f)));
            }, ergebnis -> {
                if (lauf != pdfLauf) return; // inzwischen eine andere Seite geöffnet
                pdfDaten = ergebnis.getKey();
                ImageView bild = new ImageView(ergebnis.getValue());
                bild.setPreserveRatio(true);
                bild.setSmooth(true);
                bild.getStyleClass().add("pdf-blatt");
                bild.fitWidthProperty().bind(Bindings.max(1, wrap.widthProperty().subtract(36)));
                blatt.getChildren().setAll(bild);
                Anim.deckkraftEin(bild, Anim.D200);
                speichern.setDisable(false);
                mail.setDisable(false);
            }, ex -> {
                if (lauf != pdfLauf) return;
                KrankmeldungApp.protokolliere(ex);
                blatt.getChildren().setAll(UiKit.hinweis("err", "Das Formular ließ sich nicht ausfüllen.", KrankmeldungApp.kurz(ex)));
            });
        }

        /**
         * Legt das PDF in der Ablage des Programms ab (für den E-Mail-Anhang) und merkt es für die Löschfrist vor.
         * Läuft im Hintergrund. Die Ablage ist in der Oberfläche nicht sichtbar.
         */
        private Path pdfAblegen(Formular f, Meldung meldung, Path ablage, String dateiname) throws Exception {
            byte[] daten = pdfDaten;
            if (daten == null) throw new IllegalStateException("Das Formular ist noch nicht fertig ausgefüllt.");
            Path p = app.pdf.speichern(daten, ablage, dateiname);
            // Wird mit "Vorgang abschließen" zusammen mit der Meldung gespeichert
            PdfFormularService.pfadMerken(meldung, f, p.toAbsolutePath());
            app.loeschen.dateiMerken(meldung.getMitarbeiter().getId(), p);
            return p;
        }

        /**
         * "PDF speichern …": Die Bearbeiterin wählt selbst Ordner und Dateinamen (die Ablage des Programms ist als
         * Ziel nicht erlaubt). Die Kopie wird vorgemerkt und mit der Meldung zusammen gelöscht.
         */
        private void pdfExportieren(String dateiname, Path ablage, Button knopf, Label status) {
            if (pdfDaten == null) {
                app.toast("Das Formular wird noch ausgefüllt.", "warn");
                return;
            }
            FileChooser fc = new FileChooser();
            fc.setTitle("PDF speichern");
            fc.setInitialFileName(dateiname);
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF-Dokument", "*.pdf"));
            File start = letzterExportOrdner != null ? letzterExportOrdner : standardExportOrdner();
            if (start != null && start.isDirectory()) fc.setInitialDirectory(start);
            File ziel = fc.showSaveDialog(knopf.getScene().getWindow());
            if (ziel == null) return;
            Path zielPfad = ziel.toPath().toAbsolutePath().normalize();
            if (!zielPfad.getFileName().toString().toLowerCase().endsWith(".pdf")) zielPfad = zielPfad.resolveSibling(zielPfad.getFileName() + ".pdf");
            Path intern = ablage.toAbsolutePath().normalize();
            Path daten = Path.of("data").toAbsolutePath().normalize();
            if (zielPfad.startsWith(intern) || zielPfad.startsWith(daten)) {
                app.dialog("warn", "warn", "Bitte einen anderen Ordner wählen", UiKit.text(
                        "Dieser Ordner gehört dem Programm und wird von ihm verwaltet (Löschfristen). Bitte einen eigenen Ordner wählen, z. B. „Dokumente“.", "modal-text"),
                        List.of(new KrankmeldungApp.Aktion("Anderen Ordner wählen", "btn-primary", () -> pdfExportieren(dateiname, ablage, knopf, status)),
                                new KrankmeldungApp.Aktion("Abbrechen", "", null)));
                return;
            }
            Path endgueltig = zielPfad;
            byte[] inhaltPdf = pdfDaten;
            int mitarbeiterId = ma.getId();
            knopf.setDisable(true);
            app.imHintergrund(() -> {
                Files.write(endgueltig, inhaltPdf);
                // Auch die Kopie gehört zur Meldung: Beim Löschen der Meldung (oder nach der Löschfrist) wird sie mitgelöscht
                app.loeschen.dateiMerken(mitarbeiterId, endgueltig);
                return endgueltig;
            }, p -> {
                knopf.setDisable(false);
                letzterExportOrdner = p.getParent().toFile();
                status.setText("Gespeichert als " + p.getFileName() + " in " + p.getParent());
                app.toast("PDF gespeichert: " + p.getFileName());
            }, ex -> {
                knopf.setDisable(false);
                KrankmeldungApp.protokolliere(ex);
                app.dialog("warn", "warn", "PDF konnte nicht gespeichert werden", UiKit.text(speicherGrund(ex, endgueltig.getParent()), "modal-text"),
                        List.of(new KrankmeldungApp.Aktion("Verstanden", "btn-primary", null)));
            });
        }

        /** Verständlicher Grund, warum eine Datei nicht geschrieben werden konnte. */
        private String speicherGrund(Throwable ex, Path ordner) {
            if (ex instanceof java.nio.file.AccessDeniedException) {
                return "Kein Schreibrecht im Ordner " + ordner.toAbsolutePath() + ".";
            } else if (ex instanceof java.nio.file.NoSuchFileException) {
                return "Der Ordner " + ordner.toAbsolutePath() + " ist nicht erreichbar (Laufwerk verbunden?).";
            } else if (ex instanceof java.nio.file.FileSystemException) {
                return "Die PDF-Datei ist gerade in einem anderen Programm geöffnet. Bitte dort schließen und noch einmal versuchen.";
            }
            return KrankmeldungApp.kurz(ex);
        }

        /** Platzhalter in Blattgröße, solange das Formular ausgefüllt wird. */
        private Node ladeAnzeige(String text) {
            ProgressIndicator kreis = new ProgressIndicator();
            kreis.setMaxSize(34, 34);
            VBox box = new VBox(12, kreis, UiKit.einzeilig(text, "muted"));
            box.setAlignment(Pos.CENTER);
            box.getStyleClass().add("pdf-laden");
            return box;
        }

        private Node adresse(String adresse, boolean automatisch) {
            Label l = UiKit.einzeilig(adresse == null ? "–" : adresse, "chip", "chip-fest");
            if (automatisch) {
                l.getStyleClass().add("chip-auto");
                l.setTooltip(new javafx.scene.control.Tooltip("Automatisch aus den Stammdaten bestimmt"));
            }
            return l;
        }

        private Node dateiChip(String kuerzel, boolean attest, String name, Label unter) {
            Label ic = new Label(kuerzel);
            ic.getStyleClass().add("pdf-icon");
            if (attest) ic.getStyleClass().add("attest");
            Label n = UiKit.einzeilig(name, "fett");
            n.setMinWidth(0);
            unter.setMinWidth(0);
            VBox t = new VBox(0, n, unter);
            t.setMinWidth(0);
            HBox.setHgrow(t, Priority.ALWAYS);
            HBox h = new HBox(10, ic, t);
            h.setAlignment(Pos.CENTER_LEFT);
            h.getStyleClass().add("filechip");
            return h;
        }
    }

    // ==================================================================
    // Hilfen
    // ==================================================================

    /** Wandelt ein Bild aus PDFBox (AWT) in ein JavaFX-Bild um – ohne das Zusatzmodul javafx-swing. */
    private static Image alsFxBild(BufferedImage b) {
        int w = b.getWidth(), h = b.getHeight();
        int[] pixel = b.getRGB(0, 0, w, h, null, 0, w);
        WritableImage bild = new WritableImage(w, h);
        bild.getPixelWriter().setPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), pixel, 0, w);
        return bild;
    }

    private static String namen(List<PD_Mitarbeiter> l) {
        List<String> n = new ArrayList<>();
        for (PD_Mitarbeiter p : l) n.add((p.getAnrede() == null ? "" : p.getAnrede() + " ") + p.getVorname() + " " + p.getNachname());
        return String.join(" und ", n);
    }

    /** Erster Krankheitstag: ohne AU-B vom, sonst mit AU-B ab. */
    private static LocalDate ersterTag(Mitarbeiter m) {
        return m.getArbeitsunfaehigOhneAuVon() != null ? m.getArbeitsunfaehigOhneAuVon() : m.getArbeitsunfaehigMitAuVon();
    }

    /** "Niemand meldet sich selbst krank": erkannt am gleichen Vor- und Nachnamen wie die Bearbeiterin. */
    private static boolean istSelbst(Mitarbeiter m, Sachbearbeiter ich) {
        return ich != null && m.getVorname() != null && m.getNachname() != null
                && m.getVorname().trim().equalsIgnoreCase(ich.getVorname() == null ? "" : ich.getVorname().trim())
                && m.getNachname().trim().equalsIgnoreCase(ich.getNachname() == null ? "" : ich.getNachname().trim());
    }

    /** Liest "16:00", "16.00" oder "16" als Uhrzeit; null, wenn die Eingabe keine gültige Uhrzeit ist. */
    private static LocalTime uhrzeit(String text) {
        Matcher m = UHRZEIT.matcher(text == null ? "" : text);
        if (!m.matches()) return null;
        int h = Integer.parseInt(m.group(1));
        int min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        return h > 23 || min > 59 ? null : LocalTime.of(h, min);
    }

    /** Zerlegt "Kind krank; Urlaub im Anschluss" in seine Teile. */
    private static List<String> teile(String bemerkung) {
        List<String> l = new ArrayList<>();
        if (bemerkung == null) return l;
        for (String t : bemerkung.split("\\s*;\\s*")) if (!t.isBlank()) l.add(t.trim());
        return l;
    }
}
