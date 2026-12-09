package ui;

import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import model.PD_Mitarbeiter;
import service.StammdatenService.Gruppe;
import service.ValidierungException;

import java.util.List;

/**
 * Karte „Wer bekommt die Meldungen?“: je Gruppe (Angestellte, Beamte) genau eine Person aus dem Dezernat.
 * Steht unter der Dezernat-Übersicht und in den Einstellungen bei „Empfänger“.
 * Die Auswahl wird sofort gespeichert; danach geht jede Meldung dieser Gruppe nur noch an diese Person.
 */
final class ZustaendigKarte {

    private final KrankmeldungApp app;
    private final Runnable nachAenderung;
    private final VBox karte = UiKit.karte();

    /**
     * @param nachAenderung wird nach dem Speichern aufgerufen (z. B. um die Tabelle neu zu zeichnen), darf null sein
     */
    ZustaendigKarte(KrankmeldungApp app, Runnable nachAenderung) {
        this.app = app;
        this.nachAenderung = nachAenderung;
        karte.getStyleClass().add("zust-karte");
        zeichne();
    }

    Node knoten() {
        return karte;
    }

    private void zeichne() {
        karte.getChildren().setAll(
                new VBox(2, UiKit.einzeilig("Wer bekommt die Meldungen?", "h2"),
                        UiKit.muted("Jede Meldung geht an genau eine Person. Zur Auswahl stehen alle, die für die Gruppe zuständig sind.")));
        try {
            karte.getChildren().add(zeile(Gruppe.ANGESTELLTE, "g", "users"));
            Region linie = new Region();
            linie.getStyleClass().add("zust-linie");
            karte.getChildren().add(linie);
            karte.getChildren().add(zeile(Gruppe.BEAMTE, "s", "cert"));
        } catch (Exception e) {
            app.fehler(e);
        }
    }

    private Node zeile(Gruppe g, String farbe, String icon) throws Exception {
        List<PD_Mitarbeiter> kandidaten = app.service.kandidaten(g);
        PD_Mitarbeiter aktuell = app.service.standardFuer(g);
        boolean fest = app.service.standardFestgelegt(g);

        // links: Gruppe
        StackPane ico = new StackPane(UiKit.icon(icon, 22));
        ico.getStyleClass().addAll("mico", "c-" + farbe);
        ico.setMinSize(44, 44);
        ico.setMaxSize(44, 44);
        VBox texte = new VBox(1, UiKit.einzeilig(g.text(), "zust-titel"),
                UiKit.einzeilig(kandidaten.isEmpty() ? "niemand zuständig" : UiKit.anzahl(kandidaten.size(), "Person", "Personen") + " zuständig", "prow-sub"));
        HBox links = new HBox(14, ico, texte);
        links.setAlignment(Pos.CENTER_LEFT);

        // rechts: Auswahl oder Hinweis
        VBox rechts = new VBox(7);
        if (kandidaten.isEmpty()) {
            Button bearbeiten = UiKit.knopfMitIcon("edit", "Zuständigkeit vergeben", "btn-sm");
            bearbeiten.setOnAction(e -> app.zeige("stamm-dez-edit"));
            HBox h = new HBox(10, UiKit.hinweis("warn", "Niemand ist für " + g.text() + " zuständig."), bearbeiten);
            h.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(h.getChildren().get(0), Priority.ALWAYS);
            rechts.getChildren().add(h);
        } else {
            Auswahl.Darstellung<PD_Mitarbeiter> d = new Auswahl.Darstellung<>();
            d.titel = p -> (p.getAnrede() == null ? "" : p.getAnrede() + " ") + p.getVorname() + " " + p.getNachname();
            d.unter = p -> p.getEmail() == null ? "" : p.getEmail();
            d.kuerzel = p -> UiKit.initialen(p.getVorname(), p.getNachname());
            d.markierung = p -> aktuell != null && p.getId() == aktuell.getId() ? "zurzeit" : null;
            Auswahl<PD_Mitarbeiter> auswahl = new Auswahl<>("Person wählen", kandidaten, d);
            if (aktuell != null) auswahl.zeige(aktuell);
            auswahl.setAccessibleText("Empfänger für " + g.text());
            auswahl.beiAuswahl(p -> festlegen(g, p));
            rechts.getChildren().addAll(auswahl, status(fest, kandidaten.size()));
        }

        GridPane grid = UiKit.spalten(new double[]{42, 58}, links, rechts);
        GridPane.setValignment(links, VPos.TOP);
        GridPane.setValignment(rechts, VPos.TOP);
        // Klappt rechts die Liste auf, bleibt die Gruppe links oben stehen
        GridPane.setFillHeight(links, false);
        links.setMinHeight(58);
        return grid;
    }

    /** Kleine Zeile unter der Auswahl: fest gewählt (grün) oder nur automatisch (gelb). */
    private static Node status(boolean fest, int anzahl) {
        Label t;
        if (fest || anzahl == 1) {
            t = UiKit.einzeilig(fest ? "Fest gewählt" : "Einzige zuständige Person", "zust-ok");
            t.setGraphic(UiKit.icon("check", 14));
        } else {
            t = UiKit.einzeilig("Noch nicht festgelegt – zurzeit automatisch die erste Person im Alphabet", "zust-offen");
            t.setGraphic(UiKit.icon("info", 14));
        }
        t.setGraphicTextGap(6);
        return t;
    }

    private void festlegen(Gruppe g, PD_Mitarbeiter p) {
        try {
            app.service.standardFestlegen(g, p.getId());
            app.toast((p.getAnrede() == null ? "" : p.getAnrede() + " ") + p.getVorname() + " " + p.getNachname()
                    + " bekommt jetzt die Meldungen für " + g.text() + ".");
            zeichne();
            if (nachAenderung != null) nachAenderung.run();
        } catch (ValidierungException e) {
            app.toast(String.join(" ", e.getFehler()), "err");
            zeichne();
        } catch (Exception e) {
            app.fehler(e);
        }
    }
}
