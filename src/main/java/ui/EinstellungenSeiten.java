package ui;

import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import model.Einstellungen;
import model.PD_Mitarbeiter;
import model.Sachbearbeiter;
import service.ValidierungException;

import java.io.File;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;

/**
 * 0.0 Einstellungen: Speicherort (0.1), E-Mail-Vorlage (0.2), Formular-Vorlage (0.3),
 * Empfänger (0.4) und Nutzer (0.5).
 */
final class EinstellungenSeiten {

    /** Vorschlag für die E-Mail, solange in den Einstellungen noch keine Vorlage gespeichert ist. */
    static final String STANDARD_MAIL = "Guten Tag {empfaenger},\n\nbeigefügt erhalten Sie die o. g. {art} für {vorname} {nachname}.\n\nMit freundlichen Grüßen";

    private final KrankmeldungApp app;

    EinstellungenSeiten(KrankmeldungApp app) {
        this.app = app;
    }

    private HBox kopf(String id, String titel, String untertitel) {
        return UiKit.seitenKopf(app::zurueck, titel, app.nummer(id), untertitel, null);
    }

    Node menue() {
        return UiKit.seite(680,
                kopf("einst", "Einstellungen", "Selten gebraucht. Gilt für alle, die das Programm nutzen."),
                UiKit.menuListe(
                        UiKit.menuZeile("nt", "folder", "Speicherort", "Wo PDF-Dateien und Daten liegen, Löschfristen.", "0.1", () -> app.zeige("einst-ort"), false),
                        UiKit.menuZeile("nt", "mail", "E-Mail-Vorlage", "Betreff und Text der E-Mail, Versandweg.", "0.2", () -> app.zeige("einst-mail"), false),
                        UiKit.menuZeile("nt", "doc", "Formular-Vorlage", "Die PDF-Formulare und die meldende Stelle.", "0.3", () -> app.zeige("einst-formular"), false),
                        UiKit.menuZeile("nt", "send", "Empfänger", "Wer welche Meldung bekommt.", "0.4", () -> app.zeige("einst-empf"), false),
                        UiKit.menuZeile("nt", "users", "Nutzer", "Wer das Programm nutzt (Name und Telefonnummer).", "0.5", () -> app.zeige("einst-nutzer"), false)));
    }

    /** Lädt die Einstellungen, ändert sie über die übergebene Aktion und speichert sie wieder. */
    private void speichere(java.util.function.Consumer<Einstellungen> aenderung) {
        try {
            Einstellungen e = app.einstellungenRepo.load();
            aenderung.accept(e);
            app.einstellungenRepo.save(e);
            app.toast("Einstellungen gespeichert");
        } catch (SQLException ex) {
            app.fehler(ex);
        } catch (InvalidPathException ex) {
            app.toast("Ungültiger Pfad: " + ex.getInput(), "err");
        }
    }

    // ------------------------------------------------------------------
    // 0.1 Speicherort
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
                kopf("einst-ort", "Speicherort", "Ablage der PDF-Dateien, Datenbank und Löschfristen."),
                UiKit.karte(UiKit.label("Ablage der PDF-Dateien", "h2"),
                        UiKit.feld("Speicherort", new HBox(8, pfad, waehlen),
                                "Ein Laufwerk, auf das alle Bearbeiterinnen zugreifen können. Ein geschützter Ordner ist ebenfalls möglich."),
                        UiKit.feld("Datenbank-Datei", db, "Enthält Stammdaten und offene Vorgänge. Wird zurzeit relativ zum Startordner angelegt.")),
                UiKit.karte(UiKit.label("Löschfristen", "h2"),
                        UiKit.muted("Dauerhaft bleiben nur die Stammdaten. Abgeschlossene Vorgänge und ihre PDF-Dateien werden automatisch gelöscht."),
                        new HBox(10,
                                app.knopfNochNichtFertig("clock", "Aufbewahrungsfrist festlegen", "Die Aufbewahrungsfrist für abgeschlossene Vorgänge"),
                                app.knopfNochNichtFertig("trash", "Jetzt aufräumen", "Das automatische Löschen abgeschlossener Vorgänge")),
                        UiKit.help("Zum Testen lassen sich Meldungen unter „Aktuelle Meldungen“ (1.4) von Hand löschen.")),
                speichern);
    }

    // ------------------------------------------------------------------
    // 0.2 E-Mail-Vorlage
    // ------------------------------------------------------------------

    Node mailVorlage() throws SQLException {
        Einstellungen e = app.einstellungenRepo.load();
        TextArea text = new TextArea(e.getMailVorlage() == null || e.getMailVorlage().isBlank() ? STANDARD_MAIL : e.getMailVorlage());
        text.setPrefRowCount(8);
        text.setWrapText(true);

        FlowPane platzhalter = new FlowPane(6, 6);
        for (String p : List.of("{art}", "{empfaenger}", "{vorname}", "{nachname}")) {
            Button chip = new Button(p);
            chip.getStyleClass().addAll("chip", "mono");
            chip.setOnAction(ev -> {
                text.insertText(text.getCaretPosition(), p);
                text.requestFocus();
            });
            platzhalter.getChildren().add(chip);
        }

        Button speichern = UiKit.knopfMitIcon("check", "Änderungen speichern", "btn-primary");
        speichern.setOnAction(ev -> speichere(x -> x.setMailVorlage(text.getText())));

        return UiKit.seite(780,
                kopf("einst-mail", "E-Mail-Vorlage", "Betreff und Text der E-Mail ans Personaldezernat."),
                UiKit.karte(UiKit.label("Textbaustein der E-Mail", "h2"),
                        UiKit.feld("Text", text, null),
                        UiKit.feld("Platzhalter einfügen", platzhalter,
                                "Der Betreff entsteht automatisch: „{art} für {nachname}, {vorname}“.")),
                UiKit.karte(UiKit.label("Versandweg", "h2"),
                        UiKit.muted("Die E-Mail wird als Outlook-Entwurf geöffnet oder direkt über den Mailserver gesendet. Gesendet wird nie von allein."),
                        new HBox(10,
                                app.knopfNochNichtFertig("mail", "Outlook-Anbindung testen", "Das Öffnen eines Outlook-Entwurfs"),
                                app.knopfNochNichtFertig("send", "Direktversand einrichten", "Der Direktversand über den Mailserver"))),
                speichern);
    }

    // ------------------------------------------------------------------
    // 0.3 Formular-Vorlage
    // ------------------------------------------------------------------

    Node formularVorlage() throws SQLException {
        Einstellungen e = app.einstellungenRepo.load();
        VBox vorlagen = new VBox();
        vorlagen.getStyleClass().add("card");
        String[][] liste = {
                {"Krank- und Gesundmeldung ohne AU-B", "Krank_Gesundmeldung_ohne_AU-B_12.22.pdf", "Dezember 2022"},
                {"Krankmeldung mit AU-B", "Krankmeldung_mit_AU-B_03.23.pdf", "März 2023"},
                {"Gesundmeldung", "Gesundmeldung_Stand_12.2022.pdf", "Dezember 2022"}};
        for (String[] v : liste) {
            Button tauschen = app.knopfNochNichtFertig("upload", "Austauschen", "Das Austauschen der Formular-Vorlage", "btn-sm");
            VBox texte = new VBox(2, UiKit.label(v[0], "vorschau-titel"), UiKit.label(v[1], "muted", "mono"));
            HBox.setHgrow(texte, Priority.ALWAYS);
            HBox zeile = new HBox(12, texte, UiKit.badge("Stand " + v[2], null), tauschen);
            zeile.setAlignment(Pos.CENTER_LEFT);
            zeile.setStyle("-fx-padding: 6 0;");
            vorlagen.getChildren().add(zeile);
        }

        TextField stelle = UiKit.textfeld(e.getMeldendeStelle(), "z. B. Dezernat I");
        Button speichern = UiKit.knopfMitIcon("check", "Änderungen speichern", "btn-primary");
        speichern.setOnAction(ev -> speichere(x -> x.setMeldendeStelle(stelle.getText().trim())));

        return UiKit.seite(780,
                kopf("einst-formular", "Formular-Vorlage", "Die PDF-Formulare, die das Programm ausfüllt."),
                UiKit.hinweis("info", "Geplante Erweiterung: Aktualisiert das Personaldezernat ein Formular, wird hier nur die PDF-Datei ausgetauscht."),
                vorlagen,
                UiKit.karte(UiKit.label("Feste Angaben im Formular", "h2"),
                        UiKit.muted("Gelten für das ganze Dezernat, nicht für einzelne Personen."),
                        UiKit.feld("Meldende Stelle", stelle, "Steht oben links im Formular („meldende Stelle/Stempel“)."),
                        UiKit.hinweis("info", "Die Telefonnummer daneben kommt von der jeweiligen Bearbeiterin (Einstellungen › Nutzer).")),
                speichern);
    }

    // ------------------------------------------------------------------
    // 0.4 Empfänger
    // ------------------------------------------------------------------

    Node empfaenger() throws SQLException {
        List<PD_Mitarbeiter> alle = app.service.pdUebersicht();
        Button bearbeiten = UiKit.knopfMitIcon("edit", "Dezernat bearbeiten", "btn-sm");
        bearbeiten.setOnAction(ev -> app.zeige("stamm-dez"));
        return UiKit.seite(780,
                kopf("einst-empf", "Empfänger", "Wer bekommt welche Meldung?"),
                UiKit.hinweis("info", "Die Empfänger kommen aus Stammdaten › Dezernat. Dort wird für jede Person angehakt, "
                        + "ob sie für Angestellte oder für Beamte zuständig ist."),
                bearbeiten,
                gruppe("Angestellte und Azubis", "Meldungen für Beschäftigte und Auszubildende gehen an:",
                        alle.stream().filter(p -> Boolean.TRUE.equals(p.getZustaendigkeitAngestellter())).toList()),
                gruppe("Beamte", "Meldungen für Beamtinnen und Beamte gehen an:",
                        alle.stream().filter(p -> Boolean.TRUE.equals(p.getZustaendigkeitBeamte())).toList()));
    }

    private Node gruppe(String titel, String sub, List<PD_Mitarbeiter> personen) {
        VBox k = UiKit.karte(UiKit.label(titel, "h2"), UiKit.muted(sub));
        if (personen.isEmpty()) {
            k.getChildren().add(UiKit.hinweis("warn", "Niemand zuständig. Meldungen für diese Gruppe haben dann keinen Empfänger."));
        }
        for (PD_Mitarbeiter p : personen) {
            Label av = new Label(UiKit.initialen(p.getVorname(), p.getNachname()));
            av.getStyleClass().add("avatar");
            HBox zeile = new HBox(11, av, new VBox(0,
                    UiKit.label((p.getAnrede() == null ? "" : p.getAnrede() + " ") + p.getVorname() + " " + p.getNachname(), "kv-val"),
                    UiKit.label(p.getEmail() == null ? "–" : p.getEmail(), "muted", "mono")));
            zeile.setAlignment(Pos.CENTER_LEFT);
            k.getChildren().add(zeile);
        }
        return k;
    }

    // ------------------------------------------------------------------
    // 0.5 Nutzer (Sachbearbeitende)
    // ------------------------------------------------------------------

    Node nutzer() throws SQLException {
        List<Sachbearbeiter> alle = app.service.sachbearbeiterUebersicht();
        TableView<Sachbearbeiter> tabelle = new TableView<>(FXCollections.observableArrayList(alle));
        tabelle.getColumns().add(UiKit.spalte("Name", (Sachbearbeiter s) -> s.getNachname() + ", " + s.getVorname()));
        tabelle.getColumns().add(UiKit.spalte("Telefonnummer", (Sachbearbeiter s) -> s.getTelefonnummer() == null ? "–" : s.getTelefonnummer()));
        tabelle.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tabelle.setPlaceholder(UiKit.muted("Noch niemand angelegt."));
        tabelle.setPrefHeight(230);

        // Formular darunter: leer = neue Person, Zeile angeklickt = diese Person bearbeiten
        Sachbearbeiter[] aktuell = {new Sachbearbeiter()};
        Label formTitel = UiKit.label("Neue Person", "h2");
        TextField vn = UiKit.textfeld("", "");
        TextField nn = UiKit.textfeld("", "");
        TextField tel = UiKit.textfeld("", "z. B. 06151 16-12345");
        VBox fehlerBox = new VBox(6);
        Button loeschen = UiKit.knopfMitIcon("trash", "Löschen", "btn-ghost", "btn-danger");
        loeschen.setVisible(false);
        Button neu = UiKit.knopfMitIcon("plus", "Neue Person", "btn-sm");
        Button speichern = UiKit.knopfMitIcon("check", "Speichern", "btn-primary");

        Runnable leeren = () -> {
            aktuell[0] = new Sachbearbeiter();
            formTitel.setText("Neue Person");
            vn.setText("");
            nn.setText("");
            tel.setText("");
            loeschen.setVisible(false);
            fehlerBox.getChildren().clear();
            tabelle.getSelectionModel().clearSelection();
        };
        neu.setOnAction(ev -> leeren.run());

        tabelle.getSelectionModel().selectedItemProperty().addListener((obs, alt, s) -> {
            if (s == null) return;
            aktuell[0] = s;
            formTitel.setText(s.getVorname() + " " + s.getNachname() + " bearbeiten");
            vn.setText(s.getVorname());
            nn.setText(s.getNachname());
            tel.setText(s.getTelefonnummer() == null ? "" : s.getTelefonnummer());
            loeschen.setVisible(true);
            fehlerBox.getChildren().clear();
        });

        speichern.setOnAction(ev -> {
            Sachbearbeiter s = aktuell[0];
            s.setVorname(vn.getText().trim());
            s.setNachname(nn.getText().trim());
            s.setTelefonnummer(tel.getText().trim());
            try {
                if (s.getId() > 0) app.service.sachbearbeiterAendern(s);
                else app.service.sachbearbeiterAnlegen(s);
                app.ladeBearbeiter();
                app.toast("Gespeichert");
                app.zeige("einst-nutzer");
            } catch (ValidierungException ex) {
                fehlerBox.getChildren().setAll(UiKit.fehlerListe(ex.getFehler()));
            } catch (SQLException ex) {
                app.fehler(ex);
            }
        });

        loeschen.setOnAction(ev -> {
            Sachbearbeiter s = aktuell[0];
            if (s.getId() <= 0) return;
            if (!app.bestaetigen(s.getVorname() + " " + s.getNachname() + " entfernen?",
                    "Die Person kann das Programm danach nicht mehr nutzen. Bereits erstellte Meldungen behalten ihren Namen.", "Entfernen")) return;
            try {
                app.service.sachbearbeiterLoeschen(s.getId());
                app.ladeBearbeiter();
                app.toast("Entfernt", "warn");
                app.zeige("einst-nutzer");
            } catch (SQLException ex) {
                app.fehler(ex);
            }
        });

        HBox kopfForm = new HBox(10, formTitel, UiKit.spacer(), neu);
        kopfForm.setAlignment(Pos.CENTER_LEFT);
        HBox fuss = new HBox(10, loeschen, UiKit.spacer(), speichern);
        fuss.getStyleClass().add("fuss");

        return UiKit.seite(780,
                kopf("einst-nutzer", "Nutzer", "Wer darf das Programm öffnen?"),
                UiKit.muted("Im fertigen Programm wird die Person am Windows-Konto erkannt. Ihr Name steht im Formular bei „gez.“, "
                        + "ihre Telefonnummer neben der meldenden Stelle. Alle haben dieselben Rechte."),
                tabelle,
                UiKit.karte(kopfForm,
                        UiKit.zweiSpalten(UiKit.feld("Vorname", vn, null), UiKit.feld("Nachname", nn, null),
                                UiKit.feld("Telefonnummer", tel, "Steht im Formular, unbedingt angeben."), new Region()),
                        fehlerBox, fuss));
    }
}
