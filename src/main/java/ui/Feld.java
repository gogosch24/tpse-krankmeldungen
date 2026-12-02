package ui;

import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.VBox;

/**
 * Beschriftetes Eingabefeld mit Platz für eine Fehlermeldung direkt darunter.
 *
 *   Feld vorname = new Feld("Vorname", textfeld, null);
 *   vorname.fehler("Bitte einen Vornamen eingeben.");   // roter Rand + Meldung unter dem Feld
 *   vorname.ok();                                        // Fehler wieder entfernen
 *
 * Sobald die Nutzerin im Feld etwas ändert, verschwindet die Fehlermeldung von selbst.
 */
final class Feld extends VBox {

    private final Node eingabe;
    private final Label fehler = new Label();

    Feld(String beschriftung, Node eingabe, String hilfe) {
        super(6);
        this.eingabe = eingabe;

        Label titel = UiKit.einzeilig(beschriftung, "flabel");
        if (eingabe instanceof Control c) {
            titel.setLabelFor(c);
            c.setMaxWidth(Double.MAX_VALUE); // Eingabefelder füllen die Breite; Gruppen (z. B. Umschalter) bleiben kompakt
        }

        fehler.getStyleClass().add("feld-fehler");
        fehler.setWrapText(true);
        fehler.setGraphic(UiKit.icon("warn", 14));
        fehler.setGraphicTextGap(5);
        zeigeFehler(false);

        getChildren().addAll(titel, eingabe, fehler);
        if (hilfe != null) getChildren().add(UiKit.help(hilfe));

        // Fehler verschwindet, sobald die Eingabe geändert wird
        if (eingabe instanceof TextInputControl t) t.textProperty().addListener((o, a, n) -> ok());
        if (eingabe instanceof DatePicker d) d.valueProperty().addListener((o, a, n) -> ok());
    }

    void fehler(String text) {
        fehler.setText(text);
        zeigeFehler(true);
        String klasse = eingabe instanceof Control ? "bad" : "gruppe-bad";
        if (!eingabe.getStyleClass().contains(klasse)) eingabe.getStyleClass().add(klasse);
    }

    void ok() {
        if (!fehler.isVisible()) return;
        zeigeFehler(false);
        eingabe.getStyleClass().removeAll("bad", "gruppe-bad");
    }

    boolean hatFehler() {
        return fehler.isVisible();
    }

    Node eingabe() {
        return eingabe;
    }

    private void zeigeFehler(boolean sichtbar) {
        fehler.setVisible(sichtbar);
        fehler.setManaged(sichtbar);
    }
}
