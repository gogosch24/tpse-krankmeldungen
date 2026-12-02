package ui;

import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;
import model.Mitarbeiter;
import model.PD_Mitarbeiter;
import service.StammdatenService;
import service.ValidierungException;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 1.3 Stammdaten: Mitarbeiter (1.3.1) und Dezernat (1.3.2),
 * jeweils neu anlegen / bearbeiten / Übersicht – alles über den StammdatenService.
 */
final class StammdatenSeiten {

    private final KrankmeldungApp app;

    StammdatenSeiten(KrankmeldungApp app) {
        this.app = app;
    }

    private HBox kopf(String id, String titel, String untertitel, Node rechts) {
        return UiKit.seitenKopf(app::zurueck, titel, app.nummer(id), untertitel, rechts);
    }

    // ==================================================================
    // Menüs
    // ==================================================================

    Node menue() throws SQLException {
        int anzahlMa = app.service.mitarbeiterUebersicht().size();
        int anzahlPd = app.service.pdUebersicht().size();
        return UiKit.seite(680,
                kopf("stamm", "Stammdaten", "Diese Angaben werden in jedes Formular und jede E-Mail übernommen.", null),
                UiKit.menuListe(
                        UiKit.menuZeile("s", "users", "Mitarbeiter", anzahlMa + " Personen, für die Meldungen erfasst werden.", "1.3.1", () -> app.zeige("stamm-ma"), false),
                        UiKit.menuZeile("s", "mail", "Dezernat", anzahlPd + " Ansprechpersonen im Personaldezernat. An sie gehen die Meldungen.", "1.3.2", () -> app.zeige("stamm-dez"), false)));
    }

    Node mitarbeiterMenue() throws SQLException {
        int n = app.service.mitarbeiterUebersicht().size();
        return UiKit.seite(680,
                kopf("stamm-ma", "Mitarbeiter", "Stammdaten der Beschäftigten.", null),
                UiKit.menuListe(
                        UiKit.menuZeile("s", "plus", "Neu anlegen", "Eine neue Person aufnehmen.", "1.3.1.1", () -> app.zeige("stamm-ma-neu"), false),
                        UiKit.menuZeile("s", "edit", "Bearbeiten", "Person auswählen und ihre Daten ändern.", "1.3.1.2", () -> app.zeige("stamm-ma-edit"), false),
                        UiKit.menuZeile("s", "list", "Übersicht", "Alle " + n + " Einträge als Liste.", "1.3.1.3", () -> app.zeige("stamm-ma-liste"), false)));
    }

    Node dezernatMenue() throws SQLException {
        int n = app.service.pdUebersicht().size();
        return UiKit.seite(680,
                kopf("stamm-dez", "Dezernat", "Ansprechpersonen im Personaldezernat und ihre Zuständigkeit.", null),
                UiKit.menuListe(
                        UiKit.menuZeile("s", "plus", "Neu anlegen", "Eine neue Ansprechperson aufnehmen.", "1.3.2.1", () -> app.zeige("stamm-dez-neu"), false),
                        UiKit.menuZeile("s", "edit", "Bearbeiten", "Person auswählen und ihre Daten ändern.", "1.3.2.2", () -> app.zeige("stamm-dez-edit"), false),
                        UiKit.menuZeile("s", "list", "Übersicht", "Alle " + n + " Einträge als Liste.", "1.3.2.3", () -> app.zeige("stamm-dez-liste"), false)));
    }

    // ==================================================================
    // 1.3.1.1 / 1.3.1.2 Mitarbeiter anlegen / bearbeiten
    // ==================================================================

    Node mitarbeiterFormular(Integer id, boolean bearbeiten) throws SQLException {
        String seitenId = bearbeiten ? "stamm-ma-edit" : "stamm-ma-neu";
        VBox box = new VBox(16);
        VBox inhalt = new VBox(18, kopf(seitenId, bearbeiten ? "Mitarbeiter bearbeiten" : "Mitarbeiter neu anlegen",
                bearbeiten ? "Person auswählen, Daten ändern, speichern." : "Diese Angaben stehen später in jedem Formular.", null));

        if (bearbeiten) {
            ComboBox<Mitarbeiter> auswahl = new ComboBox<>(FXCollections.observableArrayList(app.service.mitarbeiterUebersicht()));
            auswahl.setPromptText("Mitarbeiter auswählen");
            auswahl.setMaxWidth(Double.MAX_VALUE);
            auswahl.setConverter(new StringConverter<Mitarbeiter>() {
                @Override
                public String toString(Mitarbeiter m) {
                    return m == null ? "" : StammdatenService.anzeigename(m);
                }

                @Override
                public Mitarbeiter fromString(String s) {
                    return null;
                }
            });
            auswahl.setOnAction(e -> {
                Mitarbeiter gewaehlt = auswahl.getValue();
                if (gewaehlt == null) return;
                try {
                    zeichneMitarbeiter(box, app.service.mitarbeiterLaden(gewaehlt.getId()), true);
                } catch (SQLException ex) {
                    app.fehler(ex);
                }
            });
            inhalt.getChildren().add(UiKit.feld("Mitarbeiter", auswahl, null));
            box.getChildren().add(platzhalter());
            if (id != null) {
                for (Mitarbeiter m : auswahl.getItems()) {
                    if (m.getId() == id) auswahl.setValue(m); // löst setOnAction aus und lädt die Daten
                }
            }
        } else {
            Mitarbeiter neu = new Mitarbeiter();
            neu.setBeschaeftigter(true);
            neu.setWeitereArbeitgeber(new ArrayList<>());
            neu.setWeitereArbeitgeberEmails(new ArrayList<>());
            zeichneMitarbeiter(box, neu, false);
        }
        inhalt.getChildren().add(box);
        return UiKit.rahmen(inhalt, 780);
    }

    private Node platzhalter() {
        Label l = UiKit.muted("Nach der Auswahl erscheinen hier die Daten.");
        StackPane p = new StackPane(l);
        p.getStyleClass().add("offen");
        return p;
    }

    private void zeichneMitarbeiter(VBox box, Mitarbeiter m, boolean bearbeiten) {
        box.getChildren().clear();

        TextField vn = UiKit.textfeld(m.getVorname(), "");
        TextField nn = UiKit.textfeld(m.getNachname(), "");
        TextField pnr = UiKit.textfeld(m.getPersonalnummer() > 0 ? String.valueOf(m.getPersonalnummer()) : "", "nur Ziffern");
        TextField kst = UiKit.textfeld(m.getKostenstelle() > 0 ? String.valueOf(m.getKostenstelle()) : "", "nur Ziffern");

        // Status: genau einer – deshalb RadioButtons in einer Gruppe
        ToggleGroup statusGruppe = new ToggleGroup();
        RadioButton azubi = radio("Azubi", statusGruppe, Boolean.TRUE.equals(m.getAzubi()));
        RadioButton besch = radio("Beschäftigte", statusGruppe, Boolean.TRUE.equals(m.getBeschaeftigter()));
        RadioButton beamt = radio("Beamte", statusGruppe, Boolean.TRUE.equals(m.getBeamter()));
        HBox status = new HBox(10, azubi, besch, beamt);

        // Weitere Arbeitgeber: je Zeile Name + E-Mail (für das CC)
        VBox agZeilen = new VBox(8);
        List<TextField[]> ag = new ArrayList<>();
        List<String> namen = m.getWeitereArbeitgeber() != null ? m.getWeitereArbeitgeber() : List.of();
        List<String> mails = m.getWeitereArbeitgeberEmails() != null ? m.getWeitereArbeitgeberEmails() : List.of();
        for (int i = 0; i < Math.max(namen.size(), mails.size()); i++) {
            agZeile(agZeilen, ag, i < namen.size() ? namen.get(i) : "", i < mails.size() ? mails.get(i) : "");
        }
        Button agPlus = UiKit.knopfMitIcon("plus", "Weiteren Arbeitgeber hinzufügen", "btn-sm");
        agPlus.setOnAction(e -> agZeile(agZeilen, ag, "", ""));

        VBox fehlerBox = new VBox(6);
        VBox karte = UiKit.karte(
                UiKit.zweiSpalten(UiKit.feld("Vorname", vn, null), UiKit.feld("Nachname", nn, null),
                        UiKit.feld("Personalnummer", pnr, null), UiKit.feld("Kostenstelle", kst, null)),
                UiKit.feld("Status", status, null),
                UiKit.feld("Weitere Arbeitgeber", new VBox(8, agZeilen, agPlus),
                        "Bekommen jede Meldung in Kopie (CC). Zu jedem Arbeitgeber gehört eine E-Mail-Adresse."));

        Button speichern = UiKit.knopfMitIcon("check", "Speichern", "btn-primary");
        speichern.setOnAction(e -> {
            m.setVorname(vn.getText().trim());
            m.setNachname(nn.getText().trim());
            m.setPersonalnummer(zahl(pnr.getText()));
            m.setKostenstelle(zahl(kst.getText()));
            m.setAzubi(azubi.isSelected());
            m.setBeschaeftigter(besch.isSelected());
            m.setBeamter(beamt.isSelected());
            List<String> agNamen = new ArrayList<>();
            List<String> agMails = new ArrayList<>();
            for (TextField[] z : ag) {
                String name = z[0].getText().trim();
                String mail = z[1].getText().trim();
                if (name.isEmpty() && mail.isEmpty()) continue; // leere Zeilen ignorieren
                agNamen.add(name);
                agMails.add(mail);
            }
            m.setWeitereArbeitgeber(agNamen);
            m.setWeitereArbeitgeberEmails(agMails);
            try {
                if (bearbeiten) {
                    app.service.mitarbeiterAendern(m);
                    app.toast("Änderungen gespeichert");
                } else {
                    app.service.mitarbeiterAnlegen(m);
                    app.toast(m.getVorname() + " " + m.getNachname() + " angelegt (ID " + m.getId() + ")");
                }
                app.zeige("stamm-ma");
            } catch (ValidierungException ex) {
                fehlerBox.getChildren().setAll(UiKit.fehlerListe(ex.getFehler()));
            } catch (SQLException ex) {
                app.fehler(ex);
            }
        });

        HBox fuss = new HBox(10);
        fuss.getStyleClass().add("fuss");
        if (bearbeiten) {
            Button loeschen = UiKit.knopfMitIcon("trash", "Löschen", "btn-ghost", "btn-danger");
            loeschen.setOnAction(e -> mitarbeiterLoeschen(m));
            fuss.getChildren().add(loeschen);
        }
        fuss.getChildren().addAll(UiKit.spacer(), speichern);

        box.getChildren().addAll(karte, fehlerBox, fuss);
    }

    private void mitarbeiterLoeschen(Mitarbeiter m) {
        try {
            String warnung = app.service.loeschWarnungMitarbeiter(m.getId());
            String text = "Die Stammdaten werden endgültig entfernt, zum Beispiel weil die Person ausgeschieden ist."
                    + (warnung != null ? "\n\nAchtung: " + warnung : "");
            if (app.bestaetigen(m.getVorname() + " " + m.getNachname() + " löschen?", text, "Löschen")) {
                app.service.mitarbeiterLoeschen(m.getId());
                app.toast("Gelöscht", "warn");
                app.zeige("stamm-ma");
            }
        } catch (SQLException ex) {
            app.fehler(ex);
        }
    }

    private void agZeile(VBox zeilen, List<TextField[]> ag, String name, String mail) {
        TextField n = UiKit.textfeld(name, "Name, z. B. Stadtwerke");
        TextField ma = UiKit.textfeld(mail, "E-Mail für das CC");
        TextField[] paar = {n, ma};
        Button weg = new Button();
        weg.setGraphic(UiKit.icon("x"));
        weg.getStyleClass().addAll("btn", "btn-ghost", "btn-sm");
        weg.setTooltip(new Tooltip("Entfernen"));
        HBox zeile = new HBox(8, n, ma, weg);
        HBox.setHgrow(n, Priority.ALWAYS);
        HBox.setHgrow(ma, Priority.ALWAYS);
        zeile.setAlignment(Pos.CENTER_LEFT);
        weg.setOnAction(e -> {
            zeilen.getChildren().remove(zeile);
            ag.remove(paar);
        });
        ag.add(paar);
        zeilen.getChildren().add(zeile);
    }

    private static RadioButton radio(String text, ToggleGroup gruppe, boolean an) {
        RadioButton r = new RadioButton(text);
        r.setToggleGroup(gruppe);
        r.setSelected(an);
        r.getStyleClass().add("opt-zeile");
        return r;
    }

    /** Text → Zahl; leer oder keine Zahl → 0 (der Service meldet dann "Bitte eine gültige … eingeben"). */
    private static int zahl(String text) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // ==================================================================
    // 1.3.1.3 Mitarbeiter-Übersicht
    // ==================================================================

    Node mitarbeiterListe() throws SQLException {
        List<Mitarbeiter> alle = app.service.mitarbeiterUebersicht();
        FilteredList<Mitarbeiter> gefiltert = new FilteredList<>(FXCollections.observableArrayList(alle));

        TableView<Mitarbeiter> tabelle = new TableView<>(gefiltert);
        tabelle.getColumns().add(UiKit.spalte("Name", (Mitarbeiter m) -> m.getNachname() + ", " + m.getVorname()));
        tabelle.getColumns().add(UiKit.spalte("Personalnummer", (Mitarbeiter m) -> String.valueOf(m.getPersonalnummer())));
        tabelle.getColumns().add(UiKit.spalte("Kostenstelle", (Mitarbeiter m) -> String.valueOf(m.getKostenstelle())));
        tabelle.getColumns().add(UiKit.spalte("Status", StammdatenSeiten::statusText));
        tabelle.getColumns().add(UiKit.spalte("Weitere Arbeitgeber", (Mitarbeiter m) -> agText(m)));
        tabelle.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tabelle.setPlaceholder(UiKit.muted("Niemand gefunden."));
        tabelle.setPrefHeight(520);
        tabelle.setRowFactory(tv -> {
            TableRow<Mitarbeiter> zeile = new TableRow<>();
            zeile.setOnMouseClicked(e -> {
                if (!zeile.isEmpty()) app.zeige("stamm-ma-edit", zeile.getItem().getId());
            });
            return zeile;
        });

        Label anzahl = UiKit.badge(alle.size() + " von " + alle.size(), null);
        TextField suche = UiKit.textfeld("", "Name oder Personalnummer suchen");
        suche.setMaxWidth(300);
        suche.textProperty().addListener((obs, alt, neu) -> {
            String q = neu.toLowerCase().trim();
            gefiltert.setPredicate(m -> q.isEmpty()
                    || (m.getVorname() + " " + m.getNachname() + " " + m.getPersonalnummer()).toLowerCase().contains(q));
            anzahl.setText(gefiltert.size() + " von " + alle.size());
        });

        return UiKit.seite(1000,
                kopf("stamm-ma-liste", "Mitarbeiter – Übersicht", "Zum Bearbeiten eine Zeile anklicken.", anzahl),
                suche, tabelle);
    }

    static String statusText(Mitarbeiter m) {
        if (Boolean.TRUE.equals(m.getBeamter())) return "Beamt:in";
        if (Boolean.TRUE.equals(m.getAzubi())) return "Azubi";
        if (Boolean.TRUE.equals(m.getBeschaeftigter())) return "Beschäftigte:r";
        return "–";
    }

    private static String agText(Mitarbeiter m) {
        List<String> n = m.getWeitereArbeitgeber();
        List<String> e = m.getWeitereArbeitgeberEmails();
        if (n == null || n.isEmpty()) return "–";
        List<String> teile = new ArrayList<>();
        for (int i = 0; i < n.size(); i++) {
            teile.add(n.get(i) + (e != null && i < e.size() ? " <" + e.get(i) + ">" : ""));
        }
        return String.join(", ", teile);
    }

    // ==================================================================
    // 1.3.2.1 / 1.3.2.2 Dezernat anlegen / bearbeiten
    // ==================================================================

    Node dezernatFormular(Integer id, boolean bearbeiten) throws SQLException {
        String seitenId = bearbeiten ? "stamm-dez-edit" : "stamm-dez-neu";
        VBox box = new VBox(16);
        VBox inhalt = new VBox(18, kopf(seitenId, bearbeiten ? "Dezernat bearbeiten" : "Dezernat neu anlegen",
                bearbeiten ? "Person auswählen, Daten ändern, speichern." : "Wer im Personaldezernat bekommt welche Meldungen?", null));

        if (bearbeiten) {
            List<PD_Mitarbeiter> liste = app.service.pdUebersicht();
            ComboBox<PD_Mitarbeiter> auswahl = new ComboBox<>(FXCollections.observableArrayList(liste));
            auswahl.setPromptText("Person auswählen");
            auswahl.setMaxWidth(Double.MAX_VALUE);
            auswahl.setConverter(new StringConverter<PD_Mitarbeiter>() {
                @Override
                public String toString(PD_Mitarbeiter p) {
                    return p == null ? "" : p.getNachname() + ", " + p.getVorname() + " · " + (p.getEmail() == null ? "" : p.getEmail());
                }

                @Override
                public PD_Mitarbeiter fromString(String s) {
                    return null;
                }
            });
            auswahl.setOnAction(e -> {
                PD_Mitarbeiter gewaehlt = auswahl.getValue();
                if (gewaehlt == null) return;
                try {
                    zeichneDezernat(box, app.service.pdLaden(gewaehlt.getId()), true);
                } catch (SQLException ex) {
                    app.fehler(ex);
                }
            });
            inhalt.getChildren().add(UiKit.feld("Person im Dezernat", auswahl, null));
            box.getChildren().add(platzhalter());
            if (id != null) {
                for (PD_Mitarbeiter p : auswahl.getItems()) {
                    if (p.getId() == id) auswahl.setValue(p);
                }
            }
        } else {
            zeichneDezernat(box, new PD_Mitarbeiter(), false);
        }
        inhalt.getChildren().add(box);
        return UiKit.rahmen(inhalt, 780);
    }

    private void zeichneDezernat(VBox box, PD_Mitarbeiter pd, boolean bearbeiten) {
        box.getChildren().clear();

        ChoiceBox<String> anrede = new ChoiceBox<>(FXCollections.observableArrayList(StammdatenService.ANREDEN));
        anrede.setValue(pd.getAnrede());
        TextField vn = UiKit.textfeld(pd.getVorname(), "");
        TextField nn = UiKit.textfeld(pd.getNachname(), "");
        TextField mail = UiKit.textfeld(pd.getEmail(), "vorname.nachname@…");
        CheckBox ang = new CheckBox("Zuständigkeit Angestellte");
        ang.setSelected(Boolean.TRUE.equals(pd.getZustaendigkeitAngestellter()));
        ang.getStyleClass().add("opt-zeile");
        CheckBox bea = new CheckBox("Zuständigkeit Beamte");
        bea.setSelected(Boolean.TRUE.equals(pd.getZustaendigkeitBeamte()));
        bea.getStyleClass().add("opt-zeile");

        VBox fehlerBox = new VBox(6);
        VBox karte = UiKit.karte(
                UiKit.zweiSpalten(UiKit.feld("Anrede", anrede, "Steht im Formular im Feld „Frau/Herrn“."), new Region(),
                        UiKit.feld("Vorname", vn, null), UiKit.feld("Nachname", nn, null)),
                UiKit.feld("E-Mail", mail, null),
                UiKit.feld("Zuständigkeit", new HBox(10, ang, bea),
                        "Wer angehakt ist, bekommt die Meldungen dieser Gruppe. „Angestellte“ schließt Azubis ein."));

        Button speichern = UiKit.knopfMitIcon("check", "Speichern", "btn-primary");
        speichern.setOnAction(e -> {
            pd.setAnrede(anrede.getValue());
            pd.setVorname(vn.getText().trim());
            pd.setNachname(nn.getText().trim());
            pd.setEmail(mail.getText().trim());
            pd.setZustaendigkeitAngestellter(ang.isSelected());
            pd.setZustaendigkeitBeamte(bea.isSelected());
            try {
                if (bearbeiten) {
                    // Warnung, falls danach niemand mehr für eine Gruppe zuständig wäre
                    String warnung = app.service.aenderungsWarnungPd(pd);
                    if (warnung != null && !app.bestaetigen("Trotzdem speichern?", warnung, "Speichern")) return;
                    app.service.pdAendern(pd);
                    app.toast("Änderungen gespeichert");
                } else {
                    app.service.pdAnlegen(pd);
                    app.toast(pd.getVorname() + " " + pd.getNachname() + " angelegt (ID " + pd.getId() + ")");
                }
                app.zeige("stamm-dez");
            } catch (ValidierungException ex) {
                fehlerBox.getChildren().setAll(UiKit.fehlerListe(ex.getFehler()));
            } catch (SQLException ex) {
                app.fehler(ex);
            }
        });

        HBox fuss = new HBox(10);
        fuss.getStyleClass().add("fuss");
        if (bearbeiten) {
            Button loeschen = UiKit.knopfMitIcon("trash", "Löschen", "btn-ghost", "btn-danger");
            loeschen.setOnAction(e -> {
                try {
                    String warnung = app.service.loeschWarnungPd(pd.getId());
                    String text = "Die Person bekommt danach keine Meldungen mehr." + (warnung != null ? "\n\nAchtung: " + warnung : "");
                    if (app.bestaetigen(pd.getVorname() + " " + pd.getNachname() + " löschen?", text, "Löschen")) {
                        app.service.pdLoeschen(pd.getId());
                        app.toast("Gelöscht", "warn");
                        app.zeige("stamm-dez");
                    }
                } catch (SQLException ex) {
                    app.fehler(ex);
                }
            });
            fuss.getChildren().add(loeschen);
        }
        fuss.getChildren().addAll(UiKit.spacer(), speichern);

        box.getChildren().addAll(karte, fehlerBox, fuss);
    }

    // ==================================================================
    // 1.3.2.3 Dezernat-Übersicht
    // ==================================================================

    Node dezernatListe() throws SQLException {
        List<PD_Mitarbeiter> alle = new ArrayList<>(app.service.pdUebersicht());
        alle.sort(Comparator.comparing(PD_Mitarbeiter::getNachname, String.CASE_INSENSITIVE_ORDER));
        FilteredList<PD_Mitarbeiter> gefiltert = new FilteredList<>(FXCollections.observableArrayList(alle));

        TableView<PD_Mitarbeiter> tabelle = new TableView<>(gefiltert);
        tabelle.getColumns().add(UiKit.spalte("Name", (PD_Mitarbeiter p) -> p.getNachname() + ", " + p.getVorname()));
        tabelle.getColumns().add(UiKit.spalte("Anrede", (PD_Mitarbeiter p) -> p.getAnrede() == null ? "–" : p.getAnrede()));
        tabelle.getColumns().add(UiKit.spalte("E-Mail", (PD_Mitarbeiter p) -> p.getEmail() == null ? "–" : p.getEmail()));
        tabelle.getColumns().add(UiKit.spalte("Zuständig für", StammdatenSeiten::zustaendigText));
        tabelle.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tabelle.setPlaceholder(UiKit.muted("Niemand gefunden."));
        tabelle.setPrefHeight(420);
        tabelle.setRowFactory(tv -> {
            TableRow<PD_Mitarbeiter> zeile = new TableRow<>();
            zeile.setOnMouseClicked(e -> {
                if (!zeile.isEmpty()) app.zeige("stamm-dez-edit", zeile.getItem().getId());
            });
            return zeile;
        });

        Label anzahl = UiKit.badge(alle.size() + " von " + alle.size(), null);
        TextField suche = UiKit.textfeld("", "Name oder E-Mail suchen");
        suche.setMaxWidth(300);
        suche.textProperty().addListener((obs, alt, neu) -> {
            String q = neu.toLowerCase().trim();
            gefiltert.setPredicate(p -> q.isEmpty()
                    || (p.getVorname() + " " + p.getNachname() + " " + p.getEmail()).toLowerCase().contains(q));
            anzahl.setText(gefiltert.size() + " von " + alle.size());
        });

        return UiKit.seite(1000,
                kopf("stamm-dez-liste", "Dezernat – Übersicht", "Zum Bearbeiten eine Zeile anklicken.", anzahl),
                suche, tabelle);
    }

    static String zustaendigText(PD_Mitarbeiter p) {
        List<String> t = new ArrayList<>();
        if (Boolean.TRUE.equals(p.getZustaendigkeitAngestellter())) t.add("Angestellte");
        if (Boolean.TRUE.equals(p.getZustaendigkeitBeamte())) t.add("Beamte");
        return t.isEmpty() ? "–" : String.join(", ", t);
    }
}
