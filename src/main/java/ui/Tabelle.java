package ui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Übersichtstabelle in einer Karte: Kopfzeile, darunter eine Zeile pro Eintrag.
 * Anders als die Standard-Tabelle von JavaFX zeigt sie keine leeren Zeilen und keine Gitterlinien,
 * und jede Zelle kann beliebig gestaltet sein (z. B. Name mit Kürzel, farbige Markierung).
 *
 * @param <T> Typ der Einträge
 */
final class Tabelle<T> extends VBox {

    private final double[] breiten;
    private final VBox zeilen = new VBox();
    private final String leerText;

    /**
     * @param breiten  Spaltenbreiten in Prozent (Summe 100)
     * @param kopf     Überschriften, eine pro Spalte
     * @param leerText Text, wenn es keine Einträge gibt
     */
    Tabelle(double[] breiten, String[] kopf, String leerText) {
        this.breiten = breiten;
        this.leerText = leerText;
        getStyleClass().addAll("card", "tab");

        GridPane k = raster();
        k.getStyleClass().add("tab-kopf");
        for (int i = 0; i < kopf.length; i++) k.add(UiKit.einzeilig(kopf[i]), i, 0);
        getChildren().addAll(k, zeilen);
    }

    /**
     * Füllt die Tabelle neu.
     *
     * @param daten  Einträge
     * @param zellen liefert für einen Eintrag die Zellen (eine pro Spalte)
     * @param klick  wird bei Klick oder Enter auf einer Zeile aufgerufen; null = Zeilen sind nicht klickbar
     */
    void setze(List<T> daten, Function<T, Node[]> zellen, Consumer<T> klick) {
        zeilen.getChildren().clear();
        if (daten.isEmpty()) {
            StackPane leer = new StackPane(UiKit.muted(leerText));
            leer.getStyleClass().add("tab-leer");
            zeilen.getChildren().add(leer);
            return;
        }
        for (int n = 0; n < daten.size(); n++) {
            T t = daten.get(n);
            GridPane z = raster();
            z.getStyleClass().add("tab-zeile");
            if (n == daten.size() - 1) z.getStyleClass().add("letzte");
            Node[] c = zellen.apply(t);
            for (int i = 0; i < c.length; i++) {
                if (c[i] != null) z.add(c[i], i, 0);
            }
            if (klick != null) {
                z.getStyleClass().add("klickbar");
                UiKit.alsKnopf(z, "Bearbeiten", () -> klick.accept(t));
            }
            zeilen.getChildren().add(z);
        }
    }

    private GridPane raster() {
        GridPane g = new GridPane();
        g.setHgap(14);
        g.setAlignment(Pos.CENTER_LEFT);
        for (double b : breiten) {
            ColumnConstraints c = new ColumnConstraints();
            c.setPercentWidth(b);
            g.getColumnConstraints().add(c);
        }
        return g;
    }
}
