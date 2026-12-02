package ui;

import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

import java.util.ArrayList;
import java.util.List;

/**
 * Umschalter mit wenigen festen Möglichkeiten nebeneinander, z. B. Nein | Ja oder Frau | Herrn.
 * Ersetzt ein Dropdown: Alle Möglichkeiten sind sofort sichtbar, ein Klick genügt.
 */
final class Umschalter extends HBox {

    private final ToggleGroup gruppe = new ToggleGroup();
    private final List<Runnable> beobachter = new ArrayList<>();

    /** @param wert die anfangs gewählte Möglichkeit oder null (dann ist noch nichts gewählt) */
    Umschalter(String wert, String... moeglichkeiten) {
        getStyleClass().add("seg");
        setMaxWidth(Region.USE_PREF_SIZE);
        for (String m : moeglichkeiten) {
            ToggleButton b = new ToggleButton(m);
            b.getStyleClass().add("seg-knopf");
            b.setToggleGroup(gruppe);
            b.setUserData(m);
            b.setSelected(m.equals(wert));
            getChildren().add(b);
        }
        gruppe.selectedToggleProperty().addListener((obs, alt, neu) -> {
            if (neu == null) {
                // Ein Klick auf die bereits gewählte Möglichkeit soll sie nicht abwählen
                if (alt != null) alt.setSelected(true);
                return;
            }
            beobachter.forEach(Runnable::run);
        });
    }

    /** Gewählte Möglichkeit oder null. */
    String wert() {
        return gruppe.getSelectedToggle() == null ? null : (String) gruppe.getSelectedToggle().getUserData();
    }

    void setze(String wert) {
        gruppe.getToggles().forEach(t -> {
            if (t.getUserData().equals(wert)) t.setSelected(true);
        });
    }

    void beiAenderung(Runnable r) {
        beobachter.add(r);
    }
}
