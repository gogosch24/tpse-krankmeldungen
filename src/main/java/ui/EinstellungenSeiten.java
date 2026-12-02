package ui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import model.Einstellungen;
import model.PD_Mitarbeiter;
import model.Sachbearbeiter;
import service.ValidierungException;

import java.io.File;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.sql.SQLException;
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

        Button speichern = UiKit.knopfMitIcon("check", "Änderungen speichern", "btn-primary");
        speichern.setOnAction(ev -> speichere(x -> x.setSpeicherort(pfad.getText().isBlank() ? null : Path.of(pfad.getText().trim()))));

        return UiKit.seite(780,
                kopf("Speicherort", "Ablage der PDF-Dateien, Datenbank und Löschfristen."),
                UiKit.karte(UiKit.einzeilig("Ablage der PDF-Dateien", "h2"),
                        new Feld("Speicherort", new HBox(8, pfad, waehlen),
                                "Ein Laufwerk, auf das alle Bearbeiterinnen zugreifen können. Ein geschützter Ordner ist ebenfalls möglich."),
                        new Feld("Datenbank-Datei", db, "Enthält Stammdaten und offene Vorgänge. Wird zurzeit im Startordner des Programms angelegt.")),
                UiKit.karte(UiKit.einzeilig("Löschfristen", "h2"),
                        UiKit.muted("Dauerhaft bleiben nur die Stammdaten. Abgeschlossene Vorgänge und ihre PDF-Dateien sollen automatisch gelöscht werden."),
                        new HBox(10,
                                app.knopfNochNichtFertig("clock", "Aufbewahrungsfrist festlegen", "Die Aufbewahrungsfrist für abgeschlossene Vorgänge"),
                                app.knopfNochNichtFertig("trash", "Jetzt aufräumen", "Das automatische Löschen abgeschlossener Vorgänge")),
                        UiKit.help("Zum Testen lassen sich Meldungen unter „Aktuelle Meldungen“ von Hand löschen.")),
                rechts(speichern));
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
                        new HBox(app.knopfNochNichtFertig("ext", "Outlook-Anbindung testen", "Das Öffnen eines Outlook-Entwurfs"))),
                rechts(speichern));
    }

    // ------------------------------------------------------------------
    // Formular-Vorlage (Skizze 0.3)
    // ------------------------------------------------------------------

    Node formularVorlage() throws SQLException {
        Einstellungen e = app.einstellungenRepo.load();
        VBox vorlagen = new VBox();
        vorlagen.getStyleClass().addAll("card", "tab");
        String[][] liste = {
                {"Krank- und Gesundmeldung ohne AU-B", "Krank_Gesundmeldung_ohne_AU-B_12.22.pdf", "Dezember 2022"},
                {"Krankmeldung mit AU-B", "Krankmeldung_mit_AU-B_03.23.pdf", "März 2023"},
                {"Gesundmeldung", "Gesundmeldung_Stand_12.2022.pdf", "Dezember 2022"}};
        for (int i = 0; i < liste.length; i++) {
            String[] v = liste[i];
            Label pdf = new Label("PDF");
            pdf.getStyleClass().add("pdf-icon");
            VBox texte = new VBox(1, UiKit.einzeilig(v[0], "tab-name"), UiKit.einzeilig(v[1], "muted", "mono"));
            HBox.setHgrow(texte, Priority.ALWAYS);
            HBox zeile = new HBox(13, pdf, texte, UiKit.badge("Stand " + v[2], null),
                    app.knopfNochNichtFertig("refresh", "Austauschen", "Das Austauschen der Formular-Vorlage", "btn-sm"));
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
                UiKit.hinweis("info", "Geplante Erweiterung", "Aktualisiert das Personaldezernat ein Formular, wird hier nur die PDF-Datei ausgetauscht."),
                vorlagen,
                UiKit.karte(UiKit.einzeilig("Feste Angaben im Formular", "h2"),
                        UiKit.muted("Gelten für das ganze Dezernat, nicht für einzelne Personen."),
                        new Feld("Meldende Stelle", stelle, "Steht oben links im Formular bei „meldende Stelle/Stempel“ und in der Kopfzeile dieses Programms."),
                        UiKit.help("Die Telefonnummer daneben kommt von der jeweiligen Bearbeiterin (Einstellungen, Nutzer).")),
                rechts(speichern));
    }

    // ------------------------------------------------------------------
    // Empfänger (Skizze 0.4)
    // ------------------------------------------------------------------

    Node empfaenger() throws SQLException {
        List<PD_Mitarbeiter> alle = app.service.pdUebersicht();
        Button bearbeiten = UiKit.knopfMitIcon("edit", "Dezernat bearbeiten", "btn-sm");
        bearbeiten.setOnAction(ev -> app.zeige("stamm-dez"));
        HBox info = UiKit.hinweis("info", "Die Empfänger kommen aus Stammdaten, Dezernat. Dort wird für jede Person angehakt, "
                + "ob sie für Angestellte oder für Beamte zuständig ist.");
        info.getChildren().add(bearbeiten);
        return UiKit.seite(780,
                kopf("Empfänger", "Wer bekommt welche Meldung?"),
                info,
                gruppe("Angestellte und Azubis", "Meldungen für Beschäftigte und Auszubildende gehen an:",
                        alle.stream().filter(p -> Boolean.TRUE.equals(p.getZustaendigkeitAngestellter())).toList()),
                gruppe("Beamte", "Meldungen für Beamtinnen und Beamte gehen an:",
                        alle.stream().filter(p -> Boolean.TRUE.equals(p.getZustaendigkeitBeamte())).toList()));
    }

    private Node gruppe(String titel, String sub, List<PD_Mitarbeiter> personen) {
        VBox k = UiKit.karte(new VBox(2, UiKit.einzeilig(titel, "h2"), UiKit.muted(sub)));
        if (personen.isEmpty()) {
            k.getChildren().add(UiKit.hinweis("warn", "Niemand zuständig.", "Meldungen für diese Gruppe haben dann keinen Empfänger."));
        }
        for (PD_Mitarbeiter p : personen) {
            HBox zeile = new HBox(11, UiKit.avatar(p.getVorname(), p.getNachname(), false), new VBox(0,
                    UiKit.einzeilig((p.getAnrede() == null ? "" : p.getAnrede() + " ") + p.getVorname() + " " + p.getNachname(), "tab-name"),
                    UiKit.einzeilig(p.getEmail() == null ? "–" : p.getEmail(), "prow-sub")));
            zeile.setAlignment(Pos.CENTER_LEFT);
            k.getChildren().add(zeile);
        }
        return k;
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
