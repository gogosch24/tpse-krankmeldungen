package ui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Auswahl einer Person aus einer Liste mit Suche (im Mockup: Auswahlfeld mit Suche).
 *
 * Oben steht die gewählte Person; ein Klick klappt darunter die Liste mit Suchfeld auf.
 * Die Liste ist Teil der Seite und kein eigenes Fenster – dadurch gibt es keine Probleme
 * mit aufklappenden System-Menüs, und man kann nach Name oder Nummer suchen.
 *
 * @param <T> Typ der Einträge, z. B. Mitarbeiter
 */
final class Auswahl<T> extends VBox {

    /** Wie ein Eintrag dargestellt wird. */
    static final class Darstellung<T> {
        Function<T, String> titel;
        Function<T, String> unter;
        Function<T, String> kuerzel;
        /** Kleine Markierung rechts (z. B. "krankgemeldet") oder null. */
        Function<T, String> markierung = x -> null;
        /** Grund, warum der Eintrag nicht wählbar ist (z. B. "Sie selbst"), oder null. */
        Function<T, String> gesperrt = x -> null;
    }

    private final List<T> eintraege;
    private final Darstellung<T> d;
    private final String platzhalter;
    private final HBox kopf = new HBox(12);
    private final VBox liste = new VBox();
    private final VBox zeilen = new VBox();
    private final TextField suche = UiKit.textfeld("", "Name oder Nummer suchen");
    private final List<Consumer<T>> beobachter = new ArrayList<>();
    private T wert;
    private boolean offen;

    Auswahl(String platzhalter, List<T> eintraege, Darstellung<T> darstellung) {
        super(6);
        this.platzhalter = platzhalter;
        this.eintraege = eintraege;
        this.d = darstellung;

        kopf.getStyleClass().add("pickbtn");
        kopf.setAlignment(Pos.CENTER_LEFT);
        UiKit.alsKnopf(kopf, platzhalter, () -> oeffne(!offen));

        suche.setAccessibleText("Suchen");
        suche.textProperty().addListener((o, a, n) -> zeichneZeilen());
        suche.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                oeffne(false);
                kopf.requestFocus();
            } else if (e.getCode() == KeyCode.ENTER) {
                // Enter wählt den ersten wählbaren Treffer
                for (T t : treffer()) {
                    if (d.gesperrt.apply(t) == null) {
                        waehle(t);
                        break;
                    }
                }
            } else if (e.getCode() == KeyCode.DOWN && !zeilen.getChildren().isEmpty()) {
                zeilen.getChildren().get(0).requestFocus();
            }
        });
        StackPane suchBox = UiKit.suchfeld(suche);
        VBox suchRahmen = new VBox(suchBox);
        suchRahmen.getStyleClass().add("pick-suche");

        ScrollPane scroll = new ScrollPane(zeilen);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setMaxHeight(292);
        scroll.setFocusTraversable(false);
        scroll.getStyleClass().add("pick-scroll");

        liste.getChildren().addAll(suchRahmen, scroll);
        liste.getStyleClass().add("picklist");

        getChildren().add(kopf);
        zeichneKopf();
    }

    /** Wird aufgerufen, sobald eine Person gewählt wurde. */
    void beiAuswahl(Consumer<T> c) {
        beobachter.add(c);
    }

    T wert() {
        return wert;
    }

    /** Wählt einen Eintrag aus (auch vom Programm aus, z. B. beim Öffnen von "Bearbeiten" aus der Übersicht). */
    void waehle(T t) {
        wert = t;
        oeffne(false);
        zeichneKopf();
        beobachter.forEach(c -> c.accept(t));
    }

    /** Setzt die Anzeige, ohne die Beobachter zu benachrichtigen. */
    void zeige(T t) {
        wert = t;
        zeichneKopf();
    }

    void oeffne(boolean auf) {
        if (auf == offen) return;
        offen = auf;
        if (auf) {
            suche.clear();
            zeichneZeilen();
            getChildren().add(liste);
            kopf.getStyleClass().add("offen");
            Anim.deckkraftEin(liste, Anim.D150);
            suche.requestFocus();
        } else {
            getChildren().remove(liste);
            kopf.getStyleClass().remove("offen");
        }
    }

    private List<T> treffer() {
        String q = suche.getText() == null ? "" : suche.getText().toLowerCase().trim();
        List<T> l = new ArrayList<>();
        for (T t : eintraege) {
            if (q.isEmpty() || (d.titel.apply(t) + " " + d.unter.apply(t)).toLowerCase().contains(q)) l.add(t);
        }
        return l;
    }

    private void zeichneKopf() {
        kopf.getChildren().clear();
        if (wert == null) {
            Label p = UiKit.einzeilig(platzhalter, "pick-platzhalter");
            HBox.setHgrow(p, Priority.ALWAYS);
            p.setMaxWidth(Double.MAX_VALUE);
            kopf.getChildren().add(p);
        } else {
            Label av = new Label(d.kuerzel.apply(wert));
            av.getStyleClass().addAll("avatar", "avatar-akzent");
            VBox texte = new VBox(0, UiKit.einzeilig(d.titel.apply(wert), "pick-titel"), UiKit.einzeilig(d.unter.apply(wert), "prow-sub"));
            HBox.setHgrow(texte, Priority.ALWAYS);
            kopf.getChildren().addAll(av, texte);
        }
        kopf.getChildren().add(UiKit.icon("chev", 18));
    }

    private void zeichneZeilen() {
        zeilen.getChildren().clear();
        List<T> treffer = treffer();
        if (treffer.isEmpty()) {
            StackPane leer = new StackPane(UiKit.muted("Niemand gefunden."));
            leer.setStyle("-fx-padding: 22;");
            zeilen.getChildren().add(leer);
            return;
        }
        for (T t : treffer) zeilen.getChildren().add(zeile(t));
    }

    private Node zeile(T t) {
        String grund = d.gesperrt.apply(t);
        Label av = new Label(d.kuerzel.apply(t));
        av.getStyleClass().add("avatar");
        VBox texte = new VBox(0, UiKit.einzeilig(d.titel.apply(t), "prow-titel"), UiKit.einzeilig(d.unter.apply(t), "prow-sub"));
        HBox.setHgrow(texte, Priority.ALWAYS);
        HBox z = new HBox(11, av, texte);
        z.setAlignment(Pos.CENTER_LEFT);
        z.getStyleClass().add("prow");
        if (t == wert) z.getStyleClass().add("gewaehlt");

        String markierung = d.markierung.apply(t);
        if (grund != null) {
            z.getStyleClass().add("gesperrt");
            z.getChildren().add(UiKit.badge(grund, null));
        } else {
            if (markierung != null) z.getChildren().add(UiKit.badge(markierung, "amber"));
            UiKit.alsKnopf(z, d.titel.apply(t), () -> waehle(t));
            z.addEventHandler(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
                int i = zeilen.getChildren().indexOf(z);
                if (e.getCode() == KeyCode.DOWN && i < zeilen.getChildren().size() - 1) zeilen.getChildren().get(i + 1).requestFocus();
                if (e.getCode() == KeyCode.UP) (i == 0 ? suche : zeilen.getChildren().get(i - 1)).requestFocus();
                if (e.getCode() == KeyCode.ESCAPE) {
                    oeffne(false);
                    kopf.requestFocus();
                }
            });
        }
        return z;
    }
}
