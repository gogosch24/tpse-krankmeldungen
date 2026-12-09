package ui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import model.Einstellungen;
import model.PD_Mitarbeiter;
import model.Sachbearbeiter;
import service.LoeschService;
import service.MailEntwurf;
import service.MailProgramm;
import service.PdfFormularService.Formular;
import service.ValidierungException;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Einstellungen (Skizze 0.0): Speicherort (0.1), E-Mail-Vorlage (0.2), Formular-Vorlage (0.3),
 * Empfänger (0.4) und Nutzer (0.5).
 */
final class EinstellungenSeiten {

    /** Vorschlag für die E-Mail, solange in den Einstellungen noch keine Vorlage gespeichert ist. */
    static final String STANDARD_MAIL = "Guten Tag {empfaenger},\n\nbeigefügt erhalten Sie die o. g. {art} für {vorname} {nachname}.\n\nMit freundlichen Grüßen";

    private final KrankmeldungApp app;

    EinstellungenSeiten(KrankmeldungApp app) {
        this.app = app;
    }

    private HBox kopf(String titel, String untertitel) {
        return UiKit.seitenKopf(app::zurueck, titel, untertitel, null);
    }

    Node menue() {
        return UiKit.seite(680,
                kopf("Einstellungen", "Selten gebraucht. Gilt für alle, die das Programm nutzen."),
                UiKit.menuListe(
                        UiKit.menuZeile("nt", "folder", "Speicherort", "Wo PDF-Dateien und Daten liegen, Löschfristen.", () -> app.zeige("einst-ort"), false),
                        UiKit.menuZeile("nt", "mail", "E-Mail-Vorlage", "Text der E-Mail ans Personaldezernat.", () -> app.zeige("einst-mail"), false),
                        UiKit.menuZeile("nt", "doc", "Formular-Vorlage", "Die PDF-Formulare und die meldende Stelle.", () -> app.zeige("einst-formular"), false),
                        UiKit.menuZeile("nt", "send", "Empfänger", "Wer welche Meldung bekommt.", () -> app.zeige("einst-empf"), false),
                        UiKit.menuZeile("nt", "users", "Nutzer", "Wer das Programm nutzt, mit Name und Telefonnummer.", () -> app.zeige("einst-nutzer"), false)));
    }

    /** Lädt die Einstellungen, ändert sie über die übergebene Aktion und speichert sie wieder. */
    private void speichere(Consumer<Einstellungen> aenderung) {
        try {
            Einstellungen e = app.einstellungenRepo.load();
            aenderung.accept(e);
            app.einstellungenRepo.save(e);
            app.kopfAktualisieren();
            app.toast("Einstellungen gespeichert");
        } catch (InvalidPathException ex) {
            app.toast("Dieser Pfad ist ungültig: " + ex.getInput(), "err");
        } catch (Exception ex) {
            app.fehler(ex);
        }
    }

    private static HBox rechts(Node... knoepfe) {
        HBox h = new HBox(10, knoepfe);
        h.setAlignment(Pos.CENTER_RIGHT);
        return h;
    }

    // ------------------------------------------------------------------
    // Speicherort (Skizze 0.1)
    // ------------------------------------------------------------------

    Node speicherort() throws SQLException {
        Einstellungen e = app.einstellungenRepo.load();
        TextField pfad = UiKit.textfeld(e.getSpeicherort() == null ? "" : e.getSpeicherort().toString(), "z. B. K:\\Dez1\\Krankmeldungen\\Dokumente");
        HBox.setHgrow(pfad, Priority.ALWAYS);
        Button waehlen = UiKit.knopfMitIcon("folder", "Ordner wählen");
        waehlen.setOnAction(ev -> {
            DirectoryChooser dc = new DirectoryChooser();
            dc.setTitle("Speicherort wählen");
            File f = dc.showDialog(waehlen.getScene().getWindow());
            if (f != null) pfad.setText(f.getAbsolutePath());
        });
        TextField db = UiKit.textfeld(Path.of("data", "krankmeldungen.mv.db").toAbsolutePath().toString(), "");
        db.setEditable(false);

        // ---- Löschfrist ----
        TextField frist = UiKit.textfeld(e.getLoeschfristTage() == null ? "" : String.valueOf(e.getLoeschfristTage()), "z. B. 30");
        frist.setTextFormatter(new TextFormatter<String>(c -> c.getControlNewText().matches("\\d{0,4}") ? c : null));
        frist.setPrefWidth(110);
        frist.setMaxWidth(110);
        HBox fristZeile = new HBox(10, frist, UiKit.einzeilig("Tage nach der Rückkehr", "muted"));
        fristZeile.setAlignment(Pos.CENTER_LEFT);
        Feld fristFeld = new Feld("Aufbewahrungsfrist", fristZeile,
                "Leer lassen: Es wird nichts automatisch gelöscht. Offene Meldungen werden nie gelöscht.");
        Label vorschau = UiKit.text("", "fett");
        Label vorschauNamen = UiKit.text("", "help");
        Button aufraeumen = UiKit.knopfMitIcon("trash", "Jetzt aufräumen");
        Runnable zeigeVorschau = () -> {
            fristFeld.ok();
            List<String> fehler = LoeschService.pruefeFrist(frist.getText());
            if (!fehler.isEmpty()) {
                fristFeld.fehler(fehler.get(0));
                vorschau.setText("");
                vorschauNamen.setText("");
                aufraeumen.setDisable(true);
                return;
            }
            if (frist.getText().isBlank()) {
                vorschau.setText("Keine automatische Löschung.");
                vorschauNamen.setText("Abgeschlossene Meldungen bleiben, bis sie unter „Aktuelle Meldungen“ von Hand gelöscht werden.");
                aufraeumen.setDisable(true);
                return;
            }
            try {
                List<LoeschService.Faellig> f = app.loeschen.faellige(LocalDate.now(), Integer.parseInt(frist.getText().trim()));
                vorschau.setText(f.isEmpty() ? "Zurzeit ist nichts zu löschen."
                        : UiKit.anzahl(f.size(), "abgeschlossene Meldung ist", "abgeschlossene Meldungen sind") + " älter als die Frist.");
                vorschauNamen.setText(f.isEmpty() ? "Beim Start des Programms wird automatisch aufgeräumt." : namenListe(f));
                aufraeumen.setDisable(f.isEmpty());
            } catch (Exception ex) {
                app.fehler(ex);
            }
        };
        frist.textProperty().addListener((o, a, n) -> zeigeVorschau.run());
        zeigeVorschau.run();
        aufraeumen.setOnAction(ev -> {
            try {
                Integer tage = Integer.parseInt(frist.getText().trim());
                List<LoeschService.Faellig> f = app.loeschen.faellige(LocalDate.now(), tage);
                app.bestaetigen(UiKit.anzahl(f.size(), "Meldung", "Meldungen") + " endgültig löschen?",
                        namenListe(f) + "\n\nGelöscht werden die Meldungen und die dazu gespeicherten PDF-Dateien. "
                                + "Die Stammdaten bleiben erhalten. Die Frist von " + tage + " Tagen wird gespeichert.",
                        "Löschen", () -> {
                            aufraeumen.setDisable(true);
                            app.imHintergrund(() -> {
                                app.loeschen.fristSpeichern(tage);
                                return app.loeschen.aufraeumen(LocalDate.now());
                            }, erg -> {
                                zeigeErgebnis(erg);
                                zeigeVorschau.run();
                            }, ex -> {
                                aufraeumen.setDisable(false);
                                app.fehler(ex);
                            });
                        });
            } catch (Exception ex) {
                app.fehler(ex);
            }
        });

        Button speichern = UiKit.knopfMitIcon("check", "Änderungen speichern", "btn-primary");
        speichern.setOnAction(ev -> {
            if (!LoeschService.pruefeFrist(frist.getText()).isEmpty()) {
                frist.requestFocus();
                return;
            }
            Integer tage = frist.getText().isBlank() ? null : Integer.valueOf(frist.getText().trim());
            speichere(x -> {
                x.setSpeicherort(pfad.getText().isBlank() ? null : Path.of(pfad.getText().trim()));
                x.setLoeschfristTage(tage);
            });
        });

        return UiKit.seite(780,
                kopf("Speicherort", "Ablage der PDF-Dateien, Datenbank und Löschfristen."),
                UiKit.karte(UiKit.einzeilig("Ablage der PDF-Dateien", "h2"),
                        new Feld("Speicherort", new HBox(8, pfad, waehlen),
                                "Ein Laufwerk, auf das alle Bearbeiterinnen zugreifen können. Leer: Ordner data/meldungen im Programmordner."),
                        new Feld("Datenbank-Datei", db, "Enthält Stammdaten und offene Vorgänge. Wird zurzeit im Startordner des Programms angelegt.")),
                UiKit.karte(UiKit.einzeilig("Löschfrist", "h2"),
                        UiKit.muted("Dauerhaft bleiben nur die Stammdaten. Abgeschlossene Meldungen und ihre PDF-Dateien werden nach Ablauf der Frist "
                                + "gelöscht – automatisch beim Programmstart oder hier sofort."),
                        fristFeld,
                        new VBox(3, vorschau, vorschauNamen),
                        new HBox(aufraeumen)),
                rechts(speichern));
    }

    /** "Berger, Jonas (zurück seit 01.11.2026)" – höchstens sechs, dann "und n weitere". */
    private static String namenListe(List<LoeschService.Faellig> f) {
        List<String> n = new java.util.ArrayList<>();
        for (int i = 0; i < Math.min(6, f.size()); i++) {
            LoeschService.Faellig x = f.get(i);
            n.add(x.mitarbeiter().getNachname() + ", " + x.mitarbeiter().getVorname() + " (zurück seit " + UiKit.datum(x.stichtag()) + ")");
        }
        String text = String.join("\n", n);
        if (f.size() > 6) text += "\nund " + (f.size() - 6) + " weitere";
        return text;
    }

    /** Meldung nach dem Aufräumen. */
    private void zeigeErgebnis(LoeschService.Ergebnis erg) {
        if (!erg.vollstaendig()) {
            app.toast(UiKit.anzahl(erg.meldungen(), "Meldung", "Meldungen") + " gelöscht. " + erg.nichtLoeschbar().size()
                    + " PDF-Datei(en) waren geöffnet und bleiben bis zum nächsten Aufräumen.", "warn");
        } else {
            app.toast(UiKit.anzahl(erg.meldungen(), "Meldung", "Meldungen") + " und "
                    + UiKit.anzahl(erg.dateien(), "PDF-Datei", "PDF-Dateien") + " gelöscht.");
        }
    }

    // ------------------------------------------------------------------
    // E-Mail-Vorlage (Skizze 0.2)
    // ------------------------------------------------------------------

    Node mailVorlage() throws SQLException {
        Einstellungen e = app.einstellungenRepo.load();
        TextArea text = new TextArea(e.getMailVorlage() == null || e.getMailVorlage().isBlank() ? STANDARD_MAIL : e.getMailVorlage());
        text.setPrefRowCount(7);
        text.setWrapText(true);

        FlowPane platzhalter = new FlowPane(6, 6);
        for (String p : List.of("{art}", "{empfaenger}", "{vorname}", "{nachname}")) {
            Button chip = new Button(p);
            chip.getStyleClass().add("chip");
            chip.setOnAction(ev -> {
                text.insertText(text.getCaretPosition(), p);
                text.requestFocus();
            });
            platzhalter.getChildren().add(chip);
        }

        // Vorschau mit Beispieldaten, aktualisiert sich beim Tippen
        Label betreff = UiKit.text("", "fett");
        Label vorschau = UiKit.text("", "sub");
        Runnable zeigeVorschau = () -> {
            betreff.setText("Krank- und Gesundmeldung für Berger, Jonas");
            vorschau.setText(text.getText().replace("{art}", "Krank- und Gesundmeldung").replace("{empfaenger}", "Frau Schreiber")
                    .replace("{vorname}", "Jonas").replace("{nachname}", "Berger") + "\n\n[Ihre Outlook-Signatur]");
        };
        text.textProperty().addListener((o, a, n) -> zeigeVorschau.run());
        zeigeVorschau.run();

        Button speichern = UiKit.knopfMitIcon("check", "Änderungen speichern", "btn-primary");
        speichern.setOnAction(ev -> speichere(x -> x.setMailVorlage(text.getText())));

        return UiKit.seite(780,
                kopf("E-Mail-Vorlage", "Text der E-Mail ans Personaldezernat."),
                UiKit.karte(UiKit.einzeilig("Textbaustein der E-Mail", "h2"),
                        new Feld("Text", text, null),
                        new Feld("Platzhalter einfügen", platzhalter,
                                "Der Betreff entsteht automatisch aus Art der Meldung und Name.")),
                UiKit.karte(UiKit.einzeilig("Vorschau", "h2"),
                        UiKit.muted("Mit Beispieldaten: Jonas Berger, Krank- und Gesundmeldung."),
                        betreff, vorschau),
                UiKit.karte(UiKit.einzeilig("Versand über Outlook", "h2"),
                        UiKit.muted("Das Programm öffnet einen fertigen Entwurf in Outlook, mit Empfänger, Betreff, Text und PDF. "
                                + "Gesendet wird dort von Hand, mit der gewohnten Signatur."),
                        new HBox(testKnopf(text))),
                rechts(speichern));
    }

    /** Öffnet einen Test-Entwurf (ohne Empfänger und Anhang) mit dem aktuellen Text der Vorlage. */
    private Button testKnopf(TextArea text) {
        String name = MailProgramm.istWindows() ? "Outlook-Anbindung testen" : "Mailprogramm testen";
        Button b = UiKit.knopfMitIcon("ext", name);
        b.setOnAction(ev -> {
            b.setDisable(true);
            String inhalt = text.getText().replace("{art}", "Krank- und Gesundmeldung").replace("{empfaenger}", "Frau Schreiber")
                    .replace("{vorname}", "Jonas").replace("{nachname}", "Berger");
            MailEntwurf test = new MailEntwurf(List.of(), List.of(), "Test: Krank- und Gesundmeldung für Berger, Jonas", inhalt, List.of());
            app.imHintergrund(() -> MailProgramm.oeffne(test), erg -> {
                b.setDisable(false);
                app.toast("Test-Entwurf geöffnet. Bitte dort verwerfen.");
            }, ex -> {
                b.setDisable(false);
                KrankmeldungApp.protokolliere(ex);
                app.toast("Kein Mailprogramm gefunden: " + KrankmeldungApp.kurz(ex), "err");
            });
        });
        return b;
    }

    // ------------------------------------------------------------------
    // Formular-Vorlage (Skizze 0.3)
    // ------------------------------------------------------------------

    Node formularVorlage() throws SQLException {
        Einstellungen e = app.einstellungenRepo.load();
        VBox vorlagen = new VBox();
        vorlagen.getStyleClass().addAll("card", "tab");
        Formular[] liste = Formular.values();
        for (int i = 0; i < liste.length; i++) {
            Formular f = liste[i];
            boolean eigen = app.pdf.hatEigeneVorlage(f);
            Label pdf = new Label("PDF");
            pdf.getStyleClass().add("pdf-icon");
            String datei = eigen ? "Ausgetauscht: " + app.pdf.eigeneVorlage(f).toAbsolutePath() : f.vorlage();
            Label dateiLabel = UiKit.einzeilig(datei, "muted", "mono");
            dateiLabel.setMinWidth(0);
            VBox texte = new VBox(1, UiKit.einzeilig(f.titel(), "tab-name"), dateiLabel);
            texte.setMinWidth(0);
            HBox.setHgrow(texte, Priority.ALWAYS);

            Button ansehen = UiKit.knopfMitIcon("ext", "Ansehen", "btn-sm", "btn-ghost");
            ansehen.setOnAction(ev -> vorlageAnsehen(f));
            Button austauschen = UiKit.knopfMitIcon("refresh", "Austauschen", "btn-sm");
            austauschen.setOnAction(ev -> vorlageAustauschen(f, austauschen));
            HBox zeile = new HBox(13, pdf, texte, UiKit.badge(eigen ? "Eigene Vorlage" : "Stand " + f.stand(), eigen ? "blue" : null), ansehen, austauschen);
            if (eigen) {
                Button zurueck = UiKit.knopf("Zurücksetzen", "btn-sm", "btn-ghost");
                zurueck.setOnAction(ev -> app.bestaetigen("Mitgelieferte Vorlage verwenden?",
                        "Die ausgetauschte Datei für „" + f.titel() + "“ wird gelöscht. Danach füllt das Programm wieder das mitgelieferte Formular (Stand " + f.stand() + ") aus.",
                        "Zurücksetzen", () -> {
                            try {
                                app.pdf.vorlageZuruecksetzen(f);
                                app.toast("Mitgelieferte Vorlage wird wieder verwendet");
                                app.zeige("einst-formular");
                            } catch (Exception ex) {
                                app.fehler(ex);
                            }
                        }));
                zeile.getChildren().add(zurueck);
            }
            zeile.setAlignment(Pos.CENTER_LEFT);
            zeile.getStyleClass().add("tab-zeile");
            if (i == 0) zeile.getStyleClass().add("erste");
            if (i == liste.length - 1) zeile.getStyleClass().add("letzte");
            vorlagen.getChildren().add(zeile);
        }

        TextField stelle = UiKit.textfeld(e.getMeldendeStelle(), "z. B. Dezernat I");
        Button speichern = UiKit.knopfMitIcon("check", "Änderungen speichern", "btn-primary");
        speichern.setOnAction(ev -> speichere(x -> x.setMeldendeStelle(stelle.getText().trim())));

        return UiKit.seite(780,
                kopf("Formular-Vorlage", "Die PDF-Formulare, die das Programm ausfüllt."),
                UiKit.hinweis("info", "Neues Formular vom Personaldezernat?",
                        "Mit „Austauschen“ die neue PDF-Datei wählen. Das Programm prüft, ob alle Felder vorhanden sind. "
                                + "Heißen Felder anders, lassen sie sich in data/vorlagen/felder.properties zuordnen."),
                vorlagen,
                UiKit.karte(UiKit.einzeilig("Feste Angaben im Formular", "h2"),
                        UiKit.muted("Gelten für das ganze Dezernat, nicht für einzelne Personen."),
                        new Feld("Meldende Stelle", stelle, "Steht oben links im Formular bei „meldende Stelle/Stempel“ und in der Kopfzeile dieses Programms."),
                        UiKit.help("Die Telefonnummer daneben kommt von der jeweiligen Bearbeiterin (Einstellungen, Nutzer).")),
                rechts(speichern));
    }

    /** Zeigt die leere Vorlage im PDF-Programm (als Kopie im Temp-Ordner, damit nichts verändert wird). */
    private void vorlageAnsehen(Formular f) {
        app.imHintergrund(() -> {
            Path kopie = Files.createTempFile("Vorlage-" + f.kuerzel() + "-", ".pdf");
            kopie.toFile().deleteOnExit();
            Files.write(kopie, app.pdf.vorlageBytes(f));
            MailProgramm.oeffneDatei(kopie);
            return null;
        }, x -> { }, ex -> app.toast("Ließ sich nicht öffnen: " + KrankmeldungApp.kurz(ex), "err"));
    }

    /** Neue PDF-Datei wählen, prüfen und übernehmen. Passt sie nicht, zeigt ein Dialog die fehlenden Felder. */
    private void vorlageAustauschen(Formular f, Button knopf) {
        FileChooser fc = new FileChooser();
        fc.setTitle("Neue Vorlage für „" + f.titel() + "“ wählen");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF-Formular", "*.pdf", "*.PDF"));
        File datei = fc.showOpenDialog(knopf.getScene().getWindow());
        if (datei == null) return;
        knopf.setDisable(true);
        app.imHintergrund(() -> {
            app.pdf.vorlageAustauschen(f, datei.toPath());
            return null;
        }, x -> {
            app.toast("Vorlage „" + f.titel() + "“ ausgetauscht");
            app.zeige("einst-formular");
        }, ex -> {
            knopf.setDisable(false);
            if (ex instanceof ValidierungException v) {
                VBox liste = new VBox(4);
                liste.getChildren().add(UiKit.text("Die Datei „" + datei.getName() + "“ passt nicht zu „" + f.titel() + "“:", "modal-text"));
                List<String> fehler = v.getFehler();
                for (String t : fehler.subList(0, Math.min(8, fehler.size()))) liste.getChildren().add(UiKit.text("• " + t, "modal-text"));
                if (fehler.size() > 8) liste.getChildren().add(UiKit.text("… und " + (fehler.size() - 8) + " weitere.", "muted"));
                liste.getChildren().add(UiKit.text("Die bisherige Vorlage bleibt in Gebrauch.", "help"));
                app.dialog("warn", "warn", "Vorlage nicht übernommen", liste,
                        List.of(new KrankmeldungApp.Aktion("Verstanden", "btn-primary", null)));
            } else {
                app.fehler(ex);
            }
        });
    }

    // ------------------------------------------------------------------
    // Empfänger (Skizze 0.4)
    // ------------------------------------------------------------------

    Node empfaenger() throws SQLException {
        List<PD_Mitarbeiter> alle = app.service.pdUebersicht();
        Button bearbeiten = UiKit.knopfMitIcon("edit", "Dezernat bearbeiten", "btn-sm");
        bearbeiten.setOnAction(ev -> app.zeige("stamm-dez"));
        HBox info = UiKit.hinweis("info", "Wer für welche Gruppe zuständig sein kann, wird unter Stammdaten, Dezernat angehakt. "
                + "Hier wählen Sie, wer davon die Meldungen zurzeit bekommt.");
        info.getChildren().add(bearbeiten);
        return UiKit.seite(780,
                kopf("Empfänger", "Wer bekommt welche Meldung?"),
                info,
                alle.isEmpty() ? UiKit.platzhalter("Es ist noch niemand im Dezernat angelegt.") : new ZustaendigKarte(app, null).knoten());
    }

    // ------------------------------------------------------------------
    // Nutzer, also die Sachbearbeitenden (Skizze 0.5)
    // ------------------------------------------------------------------

    Node nutzer() throws SQLException {
        return nutzer(null);
    }

    /** @param gewaehlt Person, die im Formular unten zum Bearbeiten geöffnet ist; null = neue Person */
    private Node nutzer(Sachbearbeiter gewaehlt) throws SQLException {
        List<Sachbearbeiter> alle = app.service.sachbearbeiterUebersicht();
        Sachbearbeiter ich = app.aktuellerBearbeiter();

        VBox formular = new VBox();
        Tabelle<Sachbearbeiter> tabelle = new Tabelle<>(new double[]{50, 36, 14},
                new String[]{"Name", "Telefonnummer", ""}, "Noch niemand angelegt. Tragen Sie unten die erste Person ein.");
        tabelle.setze(alle, s -> {
            HBox name = new HBox(11, UiKit.avatar(s.getVorname(), s.getNachname(), ich != null && ich.getId() == s.getId()),
                    UiKit.einzeilig(s.getNachname() + ", " + s.getVorname(), "tab-name"));
            name.setAlignment(Pos.CENTER_LEFT);
            HBox marke = new HBox(ich != null && ich.getId() == s.getId() ? UiKit.badge("Sie", "green") : UiKit.einzeilig(""));
            marke.setAlignment(Pos.CENTER_RIGHT);
            return new Node[]{name, UiKit.einzeilig(s.getTelefonnummer() == null ? "–" : s.getTelefonnummer(), "tab-zahl"), marke};
        }, s -> {
            // Kopie bearbeiten, damit die Zeile in der Tabelle erst nach dem Speichern anders aussieht
            Sachbearbeiter kopie = new Sachbearbeiter();
            kopie.setId(s.getId());
            kopie.setVorname(s.getVorname());
            kopie.setNachname(s.getNachname());
            kopie.setTelefonnummer(s.getTelefonnummer());
            zeichneNutzerFormular(formular, kopie);
            Anim.einblenden(formular, 0, 8, Anim.D200, javafx.util.Duration.ZERO);
        });

        zeichneNutzerFormular(formular, gewaehlt == null ? new Sachbearbeiter() : gewaehlt);

        return UiKit.seite(780,
                kopf("Nutzer", "Wer nutzt das Programm?"),
                UiKit.muted("Im fertigen Programm wird die Person am Windows-Konto erkannt. Ihr Name steht im Formular bei „gez.“, "
                        + "ihre Telefonnummer neben der meldenden Stelle. Alle haben dieselben Rechte."),
                tabelle, formular);
    }

    private void zeichneNutzerFormular(VBox formular, Sachbearbeiter s) {
        boolean neu = s.getId() <= 0;
        TextField vn = UiKit.textfeld(s.getVorname(), "");
        TextField nn = UiKit.textfeld(s.getNachname(), "");
        TextField tel = UiKit.textfeld(s.getTelefonnummer(), "z. B. 06151 16-12345");
        Feld fVn = new Feld("Vorname", vn, null);
        Feld fNn = new Feld("Nachname", nn, null);
        Feld fTel = new Feld("Telefonnummer", tel, "Steht im Formular und muss dort angegeben werden.");
        Map<String, Feld> felder = new LinkedHashMap<>();
        felder.put("Vornamen", fVn);
        felder.put("Nachnamen", fNn);
        felder.put("Telefonnummer", fTel);

        VBox rest = new VBox(6);
        rest.setManaged(false);
        Label fehlerNote = UiKit.einzeilig("", "fnote-err");
        Button speichern = UiKit.knopfMitIcon("check", neu ? "Person anlegen" : "Änderungen speichern", "btn-primary");
        speichern.setOnAction(ev -> {
            s.setVorname(vn.getText().trim());
            s.setNachname(nn.getText().trim());
            s.setTelefonnummer(tel.getText().trim());
            try {
                if (neu) app.service.sachbearbeiterAnlegen(s);
                else app.service.sachbearbeiterAendern(s);
                app.ladeBearbeiter();
                app.toast(neu ? s.getVorname() + " " + s.getNachname() + " angelegt" : "Änderungen gespeichert");
                app.zeige("einst-nutzer");
            } catch (ValidierungException ex) {
                fehlerNote.setText(StammdatenSeiten.fehlerZahl(StammdatenSeiten.zeigeFehler(ex.getFehler(), felder, rest)));
            } catch (Exception ex) {
                app.fehler(ex);
            }
        });

        HBox fuss = new HBox(12);
        fuss.setAlignment(Pos.CENTER_LEFT);
        if (!neu) {
            Button loeschen = UiKit.knopfMitIcon("trash", "Entfernen", "btn-ghost", "btn-danger");
            loeschen.setOnAction(ev -> app.bestaetigen(s.getVorname() + " " + s.getNachname() + " entfernen?",
                    "Die Person kann das Programm danach nicht mehr nutzen. Bereits erstellte Meldungen behalten ihren Namen.", "Entfernen", () -> {
                        try {
                            app.service.sachbearbeiterLoeschen(s.getId());
                            app.ladeBearbeiter();
                            app.toast(s.getVorname() + " " + s.getNachname() + " entfernt", "warn");
                            app.zeige("einst-nutzer");
                        } catch (Exception ex) {
                            app.fehler(ex);
                        }
                    }));
            Button abbrechen = UiKit.knopf("Abbrechen", "btn-ghost");
            abbrechen.setOnAction(ev -> zeichneNutzerFormular(formular, new Sachbearbeiter()));
            fuss.getChildren().addAll(loeschen, UiKit.spacer(), fehlerNote, abbrechen, speichern);
        } else {
            fuss.getChildren().addAll(UiKit.spacer(), fehlerNote, speichern);
        }

        formular.getChildren().setAll(UiKit.karte(
                UiKit.einzeilig(neu ? "Neue Person" : s.getVorname() + " " + s.getNachname() + " bearbeiten", "h2"),
                UiKit.zweiSpalten(fVn, fNn, fTel), rest, fuss));
    }
}
