package ui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import model.Mitarbeiter;
import model.PD_Mitarbeiter;
import service.StammdatenService;
import service.StammdatenService.Gruppe;
import service.ValidierungException;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Stammdaten (Skizze 1.3): Mitarbeiter (1.3.1) und Dezernat (1.3.2),
 * jeweils neu anlegen / bearbeiten / Übersicht – alles über den StammdatenService.
 */
final class StammdatenSeiten {

    private final KrankmeldungApp app;

    StammdatenSeiten(KrankmeldungApp app) {
        this.app = app;
    }

    private HBox kopf(String titel, String untertitel, Node rechts) {
        return UiKit.seitenKopf(app::zurueck, titel, untertitel, rechts);
    }

    // ==================================================================
    // Menüs
    // ==================================================================

    Node menue() throws SQLException {
        int anzahlMa = app.service.mitarbeiterUebersicht().size();
        int anzahlPd = app.service.pdUebersicht().size();
        return UiKit.seite(680,
                kopf("Stammdaten", "Diese Angaben werden in jedes Formular und jede E-Mail übernommen.", null),
                UiKit.menuListe(
                        UiKit.menuZeile("s", "users", "Mitarbeiter", UiKit.anzahl(anzahlMa, "Person", "Personen") + ", für die Meldungen erfasst werden.", () -> app.zeige("stamm-ma"), false),
                        UiKit.menuZeile("s", "mail", "Dezernat", UiKit.anzahl(anzahlPd, "Ansprechperson", "Ansprechpersonen") + " im Personaldezernat. An sie gehen die Meldungen.", () -> app.zeige("stamm-dez"), false)));
    }

    Node mitarbeiterMenue() throws SQLException {
        int n = app.service.mitarbeiterUebersicht().size();
        return UiKit.seite(680,
                kopf("Mitarbeiter", "Stammdaten der Beschäftigten.", null),
                UiKit.menuListe(
                        UiKit.menuZeile("s", "plus", "Neu anlegen", "Eine neue Person aufnehmen.", () -> app.zeige("stamm-ma-neu"), false),
                        UiKit.menuZeile("s", "edit", "Bearbeiten", "Person auswählen und ihre Daten ändern.", () -> app.zeige("stamm-ma-edit"), false),
                        UiKit.menuZeile("s", "list", "Übersicht", n == 0 ? "Noch keine Einträge." : "Alle " + UiKit.anzahl(n, "Eintrag", "Einträge") + " als Liste.", () -> app.zeige("stamm-ma-liste"), false)));
    }

    Node dezernatMenue() throws SQLException {
        int n = app.service.pdUebersicht().size();
        return UiKit.seite(680,
                kopf("Dezernat", "Ansprechpersonen im Personaldezernat und ihre Zuständigkeit.", null),
                UiKit.menuListe(
                        UiKit.menuZeile("s", "plus", "Neu anlegen", "Eine neue Ansprechperson aufnehmen.", () -> app.zeige("stamm-dez-neu"), false),
                        UiKit.menuZeile("s", "edit", "Bearbeiten", "Person auswählen und ihre Daten ändern.", () -> app.zeige("stamm-dez-edit"), false),
                        UiKit.menuZeile("s", "list", "Übersicht", n == 0 ? "Noch keine Einträge." : "Alle " + UiKit.anzahl(n, "Eintrag", "Einträge") + " als Liste.", () -> app.zeige("stamm-dez-liste"), false)));
    }

    // ==================================================================
    // Fehlermeldungen des Service an den passenden Feldern anzeigen
    // ==================================================================

    /**
     * Der Service liefert Fehlermeldungen als Texte. Hier wird jede Meldung dem Feld zugeordnet,
     * dessen Stichwort im Text vorkommt (z. B. "Personalnummer"). Meldungen ohne passendes Feld
     * erscheinen gesammelt in der Box darunter. Das erste fehlerhafte Feld bekommt den Fokus.
     *
     * @return Anzahl der angezeigten Fehler
     */
    static int zeigeFehler(List<String> fehler, Map<String, Feld> felder, VBox rest) {
        felder.values().forEach(Feld::ok);
        rest.getChildren().clear();
        rest.setManaged(false);
        Feld erstes = null;
        for (String meldung : fehler) {
            Feld ziel = null;
            for (Map.Entry<String, Feld> e : felder.entrySet()) {
                if (meldung.contains(e.getKey())) {
                    ziel = e.getValue();
                    break;
                }
            }
            if (ziel == null) {
                rest.setManaged(true);
                rest.getChildren().add(UiKit.hinweis("err", meldung));
            } else if (!ziel.hatFehler()) {
                ziel.fehler(meldung);
                if (erstes == null) erstes = ziel;
            }
        }
        if (erstes != null) erstes.eingabe().requestFocus();
        return fehler.size();
    }

    static String fehlerZahl(int n) {
        return n == 1 ? "1 Angabe fehlt oder passt nicht" : n + " Angaben fehlen oder passen nicht";
    }

    /** Eingabefeld, das nur Ziffern annimmt (höchstens neun, damit die Zahl in ein int passt). */
    private static TextField zahlenfeld(int wert) {
        TextField t = UiKit.textfeld(wert > 0 ? String.valueOf(wert) : "", "nur Ziffern");
        t.setTextFormatter(new TextFormatter<String>(c -> c.getControlNewText().matches("\\d{0,9}") ? c : null));
        return t;
    }

    private static int zahl(String text) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return 0; // der Service meldet dann "Bitte eine gültige … eingeben"
        }
    }

    /** Fußzeile eines Formulars: links Löschen (nur beim Bearbeiten), rechts Fehleranzahl und Speichern. */
    private static HBox fuss(Button loeschen, Label fehlerNote, Button speichern) {
        HBox f = new HBox(12);
        f.setAlignment(Pos.CENTER_LEFT);
        if (loeschen != null) f.getChildren().add(loeschen);
        f.getChildren().addAll(UiKit.spacer(), fehlerNote, speichern);
        return f;
    }

    /** Zeigt im Formularbereich einen Fehler mit der Möglichkeit, es noch einmal zu versuchen. */
    private void ladefehler(VBox box, Exception e, Runnable nochmal) {
        app.fehler(e);
        Button b = UiKit.knopfMitIcon("refresh", "Erneut versuchen", "btn-sm");
        b.setOnAction(ev -> nochmal.run());
        box.getChildren().setAll(UiKit.hinweis("err", "Die Daten konnten nicht geladen werden.", KrankmeldungApp.kurz(e)), b);
    }

    // ==================================================================
    // Mitarbeiter anlegen / bearbeiten (Skizze 1.3.1.1 und 1.3.1.2)
    // ==================================================================

    Node mitarbeiterFormular(Integer id, boolean bearbeiten) throws SQLException {
        VBox box = new VBox(16);
        VBox inhalt = new VBox(18, kopf(bearbeiten ? "Mitarbeiter bearbeiten" : "Mitarbeiter neu anlegen",
                bearbeiten ? "Person auswählen, Daten ändern, speichern." : "Diese Angaben stehen später in jedem Formular.", null));

        if (bearbeiten) {
            List<Mitarbeiter> alle = app.service.mitarbeiterUebersicht();
            Auswahl.Darstellung<Mitarbeiter> d = new Auswahl.Darstellung<>();
            d.titel = m -> m.getNachname() + ", " + m.getVorname();
            d.unter = m -> "Pers.-Nr. " + m.getPersonalnummer() + ", " + statusText(m);
            d.kuerzel = m -> UiKit.initialen(m.getVorname(), m.getNachname());
            Auswahl<Mitarbeiter> auswahl = new Auswahl<>("Mitarbeiter auswählen", alle, d);
            auswahl.beiAuswahl(m -> ladeMitarbeiter(box, m.getId()));
            inhalt.getChildren().add(new Feld("Mitarbeiter", auswahl, null));

            box.getChildren().add(UiKit.platzhalter(alle.isEmpty()
                    ? "Es sind noch keine Mitarbeiter angelegt." : "Nach der Auswahl erscheinen hier die Daten."));
            Mitarbeiter vorgewaehlt = null;
            if (id != null) {
                for (Mitarbeiter m : alle) if (m.getId() == id) vorgewaehlt = m;
            }
            if (vorgewaehlt != null) auswahl.waehle(vorgewaehlt);
            else if (!alle.isEmpty()) auswahl.oeffne(true);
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

    private void ladeMitarbeiter(VBox box, int id) {
        try {
            Mitarbeiter m = app.service.mitarbeiterLaden(id);
            if (m == null) {
                box.getChildren().setAll(UiKit.hinweis("warn", "Dieser Mitarbeiter ist nicht mehr gespeichert."));
                return;
            }
            zeichneMitarbeiter(box, m, true);
            Anim.einblenden(box, 0, 8, Anim.D200, javafx.util.Duration.ZERO);
        } catch (Exception e) {
            ladefehler(box, e, () -> ladeMitarbeiter(box, id));
        }
    }

    private void zeichneMitarbeiter(VBox box, Mitarbeiter m, boolean bearbeiten) {
        TextField vn = UiKit.textfeld(m.getVorname(), "");
        TextField nn = UiKit.textfeld(m.getNachname(), "");
        TextField pnr = zahlenfeld(m.getPersonalnummer());
        TextField kst = zahlenfeld(m.getKostenstelle());

        // Status: genau einer – deshalb drei Auswahlknöpfe in einer Gruppe
        ToggleGroup statusGruppe = new ToggleGroup();
        RadioButton azubi = statusKnopf("Azubi", statusGruppe, Boolean.TRUE.equals(m.getAzubi()));
        RadioButton besch = statusKnopf("Beschäftigte", statusGruppe, Boolean.TRUE.equals(m.getBeschaeftigter()));
        RadioButton beamt = statusKnopf("Beamte", statusGruppe, Boolean.TRUE.equals(m.getBeamter()));
        HBox status = new HBox(10, azubi, besch, beamt);

        // Weitere Arbeitgeber: je Zeile Name + E-Mail (für das CC)
        VBox agZeilen = new VBox(8);
        List<TextField[]> ag = new ArrayList<>();
        List<String> namen = UiKit.liste(m.getWeitereArbeitgeber());
        List<String> mails = UiKit.liste(m.getWeitereArbeitgeberEmails());
        for (int i = 0; i < Math.max(namen.size(), mails.size()); i++) {
            agZeile(agZeilen, ag, i < namen.size() ? namen.get(i) : "", i < mails.size() ? mails.get(i) : "");
        }
        Button agPlus = UiKit.knopfMitIcon("plus", "Arbeitgeber hinzufügen", "btn-sm");
        agPlus.setOnAction(e -> agZeile(agZeilen, ag, "", "")[0].requestFocus());
        VBox agBox = new VBox(8, agZeilen, agPlus);

        Feld fVn = new Feld("Vorname", vn, null);
        Feld fNn = new Feld("Nachname", nn, null);
        Feld fPnr = new Feld("Personalnummer", pnr, null);
        Feld fKst = new Feld("Kostenstelle", kst, null);
        Feld fStatus = new Feld("Status", status, null);
        Feld fAg = new Feld("Weitere Arbeitgeber", agBox, "Bekommen jede Meldung in Kopie (CC). Zu jedem Arbeitgeber gehört eine E-Mail-Adresse.");
        statusGruppe.selectedToggleProperty().addListener((o, a, n) -> fStatus.ok());

        // Stichwort im Fehlertext des Service → Feld ("Arbeitgeber" vor den allgemeineren Wörtern)
        Map<String, Feld> felder = new LinkedHashMap<>();
        felder.put("Arbeitgeber", fAg);
        felder.put("Vornamen", fVn);
        felder.put("Nachnamen", fNn);
        felder.put("Personalnummer", fPnr);
        felder.put("Kostenstelle", fKst);
        felder.put("Status", fStatus);

        VBox rest = new VBox(6);
        rest.setManaged(false);
        Label fehlerNote = UiKit.einzeilig("", "fnote-err");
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
                    app.toast(m.getVorname() + " " + m.getNachname() + " angelegt");
                }
                app.zeige("stamm-ma");
            } catch (ValidierungException ex) {
                fehlerNote.setText(fehlerZahl(zeigeFehler(ex.getFehler(), felder, rest)));
            } catch (Exception ex) {
                app.fehler(ex);
            }
        });

        Button loeschen = null;
        if (bearbeiten) {
            loeschen = UiKit.knopfMitIcon("trash", "Löschen", "btn-ghost", "btn-danger");
            loeschen.setOnAction(e -> mitarbeiterLoeschen(m));
        }

        VBox karte = UiKit.karte(UiKit.zweiSpalten(fVn, fNn, fPnr, fKst), fStatus, fAg);
        box.getChildren().setAll(karte, rest, fuss(loeschen, fehlerNote, speichern));
        if (!bearbeiten) vn.requestFocus();
    }

    private void mitarbeiterLoeschen(Mitarbeiter m) {
        try {
            String warnung = app.service.loeschWarnungMitarbeiter(m.getId());
            String text = "Die Stammdaten werden endgültig entfernt, zum Beispiel weil die Person ausgeschieden ist."
                    + (warnung != null ? "\n\n" + warnung : "");
            app.bestaetigen(m.getVorname() + " " + m.getNachname() + " löschen?", text, "Löschen", () -> {
                try {
                    app.service.mitarbeiterLoeschen(m.getId());
                    app.toast(m.getVorname() + " " + m.getNachname() + " gelöscht", "warn");
                    app.zeige("stamm-ma");
                } catch (Exception ex) {
                    app.fehler(ex);
                }
            });
        } catch (Exception ex) {
            app.fehler(ex);
        }
    }

    private TextField[] agZeile(VBox zeilen, List<TextField[]> ag, String name, String mail) {
        TextField n = UiKit.textfeld(name, "Name, z. B. Stadtwerke");
        n.setAccessibleText("Name des weiteren Arbeitgebers");
        TextField ma = UiKit.textfeld(mail, "E-Mail für die Kopie");
        ma.setAccessibleText("E-Mail des weiteren Arbeitgebers");
        TextField[] paar = {n, ma};
        Button weg = UiKit.iconKnopf("x", "Arbeitgeber entfernen", "btn-ghost");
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
        return paar;
    }

    private static RadioButton statusKnopf(String text, ToggleGroup gruppe, boolean an) {
        RadioButton r = new RadioButton(text);
        r.setToggleGroup(gruppe);
        r.setSelected(an);
        r.getStyleClass().add("opt");
        return r;
    }

    // ==================================================================
    // Mitarbeiter-Übersicht (Skizze 1.3.1.3)
    // ==================================================================

    Node mitarbeiterListe() throws SQLException {
        List<Mitarbeiter> alle = app.service.mitarbeiterUebersicht();
        Tabelle<Mitarbeiter> tabelle = new Tabelle<>(new double[]{30, 16, 15, 16, 23},
                new String[]{"Name", "Personalnummer", "Kostenstelle", "Status", "Weitere Arbeitgeber"},
                alle.isEmpty() ? "Es sind noch keine Mitarbeiter angelegt." : "Niemand gefunden. Bitte den Suchbegriff ändern.");

        Label anzahl = UiKit.badge("", null);
        TextField suche = UiKit.textfeld("", "Name oder Personalnummer");
        suche.setAccessibleText("Suchen");
        Runnable fuellen = () -> {
            String q = suche.getText().toLowerCase().trim();
            List<Mitarbeiter> treffer = new ArrayList<>();
            for (Mitarbeiter m : alle) {
                if (q.isEmpty() || (m.getVorname() + " " + m.getNachname() + " " + m.getPersonalnummer()).toLowerCase().contains(q)) treffer.add(m);
            }
            anzahl.setText(treffer.size() + " von " + alle.size());
            tabelle.setze(treffer, m -> new Node[]{
                    person(m.getVorname(), m.getNachname(), m.getNachname() + ", " + m.getVorname()),
                    UiKit.einzeilig(String.valueOf(m.getPersonalnummer()), "tab-zahl"),
                    UiKit.einzeilig(String.valueOf(m.getKostenstelle()), "tab-zahl"),
                    statusMarke(m),
                    arbeitgeber(m)
            }, m -> app.zeige("stamm-ma-edit", m.getId()));
        };
        suche.textProperty().addListener((o, a, n) -> fuellen.run());
        fuellen.run();

        Region suchBox = UiKit.suchfeld(suche);
        suchBox.setPrefWidth(300);
        HBox leiste = new HBox(suchBox);

        return UiKit.seite(1040,
                kopf("Mitarbeiter – Übersicht", "Zum Bearbeiten eine Zeile anklicken.", anzahl),
                leiste, tabelle);
    }

    /** Tabellenzelle: Kürzel im Kreis und Name. */
    private static Node person(String vorname, String nachname, String anzeige) {
        HBox h = new HBox(11, UiKit.avatar(vorname, nachname, false), UiKit.einzeilig(anzeige, "tab-name"));
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    private static Node statusMarke(Mitarbeiter m) {
        String farbe = Boolean.TRUE.equals(m.getBeamter()) ? "blue" : Boolean.TRUE.equals(m.getAzubi()) ? "amber" : null;
        HBox h = new HBox(UiKit.badge(statusText(m), farbe));
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    private static Node arbeitgeber(Mitarbeiter m) {
        List<String> n = UiKit.liste(m.getWeitereArbeitgeber());
        if (n.isEmpty()) return UiKit.einzeilig("–", "muted");
        Label l = UiKit.einzeilig(String.join(", ", n), "tab-zahl");
        List<String> e = UiKit.liste(m.getWeitereArbeitgeberEmails());
        if (!e.isEmpty()) l.setTooltip(new javafx.scene.control.Tooltip(String.join("\n", e)));
        return l;
    }

    static String statusText(Mitarbeiter m) {
        if (Boolean.TRUE.equals(m.getBeamter())) return "Beamt:in";
        if (Boolean.TRUE.equals(m.getAzubi())) return "Azubi";
        if (Boolean.TRUE.equals(m.getBeschaeftigter())) return "Beschäftigte:r";
        return "ohne Status";
    }

    // ==================================================================
    // Dezernat anlegen / bearbeiten (Skizze 1.3.2.1 und 1.3.2.2)
    // ==================================================================

    Node dezernatFormular(Integer id, boolean bearbeiten) throws SQLException {
        VBox box = new VBox(16);
        VBox inhalt = new VBox(18, kopf(bearbeiten ? "Dezernat bearbeiten" : "Dezernat neu anlegen",
                bearbeiten ? "Person auswählen, Daten ändern, speichern." : "Wer im Personaldezernat bekommt welche Meldungen?", null));

        if (bearbeiten) {
            List<PD_Mitarbeiter> alle = app.service.pdUebersicht();
            Auswahl.Darstellung<PD_Mitarbeiter> d = new Auswahl.Darstellung<>();
            d.titel = p -> p.getNachname() + ", " + p.getVorname();
            d.unter = p -> p.getEmail() == null ? "" : p.getEmail();
            d.kuerzel = p -> UiKit.initialen(p.getVorname(), p.getNachname());
            Auswahl<PD_Mitarbeiter> auswahl = new Auswahl<>("Person auswählen", alle, d);
            auswahl.beiAuswahl(p -> ladeDezernat(box, p.getId()));
            inhalt.getChildren().add(new Feld("Person im Dezernat", auswahl, null));

            box.getChildren().add(UiKit.platzhalter(alle.isEmpty()
                    ? "Es ist noch niemand im Dezernat angelegt." : "Nach der Auswahl erscheinen hier die Daten."));
            PD_Mitarbeiter vorgewaehlt = null;
            if (id != null) {
                for (PD_Mitarbeiter p : alle) if (p.getId() == id) vorgewaehlt = p;
            }
            if (vorgewaehlt != null) auswahl.waehle(vorgewaehlt);
            else if (!alle.isEmpty()) auswahl.oeffne(true);
        } else {
            zeichneDezernat(box, new PD_Mitarbeiter(), false);
        }
        inhalt.getChildren().add(box);
        return UiKit.rahmen(inhalt, 780);
    }

    private void ladeDezernat(VBox box, int id) {
        try {
            PD_Mitarbeiter pd = app.service.pdLaden(id);
            if (pd == null) {
                box.getChildren().setAll(UiKit.hinweis("warn", "Diese Person ist nicht mehr gespeichert."));
                return;
            }
            zeichneDezernat(box, pd, true);
            Anim.einblenden(box, 0, 8, Anim.D200, javafx.util.Duration.ZERO);
        } catch (Exception e) {
            ladefehler(box, e, () -> ladeDezernat(box, id));
        }
    }

    private void zeichneDezernat(VBox box, PD_Mitarbeiter pd, boolean bearbeiten) {
        Umschalter anrede = new Umschalter(pd.getAnrede(), StammdatenService.ANREDEN.toArray(new String[0]));
        TextField vn = UiKit.textfeld(pd.getVorname(), "");
        TextField nn = UiKit.textfeld(pd.getNachname(), "");
        TextField mail = UiKit.textfeld(pd.getEmail(), "vorname.nachname@…");
        CheckBox ang = new CheckBox("Angestellte und Azubis");
        ang.setSelected(Boolean.TRUE.equals(pd.getZustaendigkeitAngestellter()));
        ang.getStyleClass().add("opt");
        CheckBox bea = new CheckBox("Beamte");
        bea.setSelected(Boolean.TRUE.equals(pd.getZustaendigkeitBeamte()));
        bea.getStyleClass().add("opt");
        HBox zust = new HBox(10, ang, bea);

        Feld fAnrede = new Feld("Anrede", anrede, "Steht im Formular im Feld „Frau/Herrn“.");
        Feld fVn = new Feld("Vorname", vn, null);
        Feld fNn = new Feld("Nachname", nn, null);
        Feld fMail = new Feld("E-Mail", mail, "An diese Adresse geht die Meldung.");
        Feld fZust = new Feld("Zuständig für", zust, "Wer angehakt ist, bekommt die Meldungen dieser Gruppe.");
        anrede.beiAenderung(fAnrede::ok);
        ang.selectedProperty().addListener((o, a, n) -> fZust.ok());
        bea.selectedProperty().addListener((o, a, n) -> fZust.ok());

        Map<String, Feld> felder = new LinkedHashMap<>();
        felder.put("Vornamen", fVn);
        felder.put("Nachnamen", fNn);
        felder.put("Anrede", fAnrede);
        felder.put("E-Mail", fMail);
        felder.put("Zuständigkeit", fZust);

        VBox rest = new VBox(6);
        rest.setManaged(false);
        Label fehlerNote = UiKit.einzeilig("", "fnote-err");
        Button speichern = UiKit.knopfMitIcon("check", "Speichern", "btn-primary");
        speichern.setOnAction(e -> {
            pd.setAnrede(anrede.wert());
            pd.setVorname(vn.getText().trim());
            pd.setNachname(nn.getText().trim());
            pd.setEmail(mail.getText().trim());
            pd.setZustaendigkeitAngestellter(ang.isSelected());
            pd.setZustaendigkeitBeamte(bea.isSelected());

            // Erst die Eingaben prüfen, dann (nur beim Bearbeiten) vor einer Lücke bei den Empfängern warnen
            List<String> fehler = app.service.pruefePdMitarbeiter(pd);
            if (!fehler.isEmpty()) {
                fehlerNote.setText(fehlerZahl(zeigeFehler(fehler, felder, rest)));
                return;
            }
            Runnable sichern = () -> {
                try {
                    if (bearbeiten) {
                        app.service.pdAendern(pd);
                        app.toast("Änderungen gespeichert");
                    } else {
                        app.service.pdAnlegen(pd);
                        app.toast(pd.getVorname() + " " + pd.getNachname() + " angelegt");
                    }
                    app.zeige("stamm-dez");
                } catch (ValidierungException ex) {
                    fehlerNote.setText(fehlerZahl(zeigeFehler(ex.getFehler(), felder, rest)));
                } catch (Exception ex) {
                    app.fehler(ex);
                }
            };
            try {
                String warnung = bearbeiten ? app.service.aenderungsWarnungPd(pd) : null;
                if (warnung != null) app.bestaetigen("Trotzdem speichern?", warnung, "Speichern", sichern);
                else sichern.run();
            } catch (Exception ex) {
                app.fehler(ex);
            }
        });

        Button loeschen = null;
        if (bearbeiten) {
            loeschen = UiKit.knopfMitIcon("trash", "Löschen", "btn-ghost", "btn-danger");
            loeschen.setOnAction(e -> {
                try {
                    String warnung = app.service.loeschWarnungPd(pd.getId());
                    String text = "Die Person bekommt danach keine Meldungen mehr." + (warnung != null ? "\n\n" + warnung : "");
                    app.bestaetigen(pd.getVorname() + " " + pd.getNachname() + " löschen?", text, "Löschen", () -> {
                        try {
                            app.service.pdLoeschen(pd.getId());
                            app.toast(pd.getVorname() + " " + pd.getNachname() + " gelöscht", "warn");
                            app.zeige("stamm-dez");
                        } catch (Exception ex) {
                            app.fehler(ex);
                        }
                    });
                } catch (Exception ex) {
                    app.fehler(ex);
                }
            });
        }

        VBox karte = UiKit.karte(fAnrede, UiKit.zweiSpalten(fVn, fNn), fMail, fZust);
        box.getChildren().setAll(karte, rest, fuss(loeschen, fehlerNote, speichern));
        if (!bearbeiten) vn.requestFocus();
    }

    // ==================================================================
    // Dezernat-Übersicht (Skizze 1.3.2.3)
    // ==================================================================

    Node dezernatListe() throws SQLException {
        List<PD_Mitarbeiter> alle = app.service.pdUebersicht();
        Tabelle<PD_Mitarbeiter> tabelle = new Tabelle<>(new double[]{34, 38, 28},
                new String[]{"Name", "E-Mail", "Zuständig für"},
                alle.isEmpty() ? "Es ist noch niemand im Dezernat angelegt." : "Niemand gefunden. Bitte den Suchbegriff ändern.");

        Label anzahl = UiKit.badge("", null);
        TextField suche = UiKit.textfeld("", "Name oder E-Mail");
        suche.setAccessibleText("Suchen");
        Runnable fuellen = () -> {
            String q = suche.getText().toLowerCase().trim();
            List<PD_Mitarbeiter> treffer = new ArrayList<>();
            for (PD_Mitarbeiter p : alle) {
                if (q.isEmpty() || (p.getVorname() + " " + p.getNachname() + " " + p.getEmail()).toLowerCase().contains(q)) treffer.add(p);
            }
            anzahl.setText(treffer.size() + " von " + alle.size());
            int[] standard = standardIds();
            tabelle.setze(treffer, p -> new Node[]{
                    person(p.getVorname(), p.getNachname(), p.getNachname() + ", " + p.getVorname()),
                    UiKit.einzeilig(p.getEmail() == null ? "–" : p.getEmail(), "tab-zahl"),
                    zustaendigMarken(p, standard)
            }, p -> app.zeige("stamm-dez-edit", p.getId()));
        };
        suche.textProperty().addListener((o, a, n) -> fuellen.run());
        fuellen.run();

        Region suchBox = UiKit.suchfeld(suche);
        suchBox.setPrefWidth(300);
        HBox leiste = new HBox(suchBox);

        Node karte = alle.isEmpty() ? new VBox() : new ZustaendigKarte(app, fuellen).knoten();
        return UiKit.seite(1040,
                kopf("Dezernat – Übersicht", "Zum Bearbeiten eine Zeile anklicken.", anzahl),
                leiste, tabelle, karte);
    }

    /** IDs der Personen, die zurzeit die Meldungen bekommen: [Angestellte, Beamte], -1 = niemand. */
    private int[] standardIds() {
        try {
            PD_Mitarbeiter a = app.service.standardFuer(Gruppe.ANGESTELLTE);
            PD_Mitarbeiter b = app.service.standardFuer(Gruppe.BEAMTE);
            return new int[]{a == null ? -1 : a.getId(), b == null ? -1 : b.getId()};
        } catch (Exception e) {
            KrankmeldungApp.protokolliere(e);
            return new int[]{-1, -1};
        }
    }

    /** Marken der Zuständigkeit; wer die Meldungen der Gruppe zurzeit bekommt, hat einen Haken. */
    private static Label marke(String text, String art, boolean standard) {
        Label l = UiKit.badge(text, art);
        if (standard) {
            l.setGraphic(UiKit.icon("check", 13));
            l.setGraphicTextGap(5);
            l.getStyleClass().add("badge-standard");
            l.setTooltip(new javafx.scene.control.Tooltip("Bekommt zurzeit alle Meldungen für " + text));
        }
        return l;
    }

    private static Node zustaendigMarken(PD_Mitarbeiter p, int[] standard) {
        HBox h = new HBox(6);
        h.setAlignment(Pos.CENTER_LEFT);
        if (Boolean.TRUE.equals(p.getZustaendigkeitAngestellter())) h.getChildren().add(marke("Angestellte", "green", p.getId() == standard[0]));
        if (Boolean.TRUE.equals(p.getZustaendigkeitBeamte())) h.getChildren().add(marke("Beamte", "blue", p.getId() == standard[1]));
        if (h.getChildren().isEmpty()) h.getChildren().add(UiKit.einzeilig("–", "muted"));
        return h;
    }
}
