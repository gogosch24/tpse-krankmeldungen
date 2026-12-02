package ui;

import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.shape.SVGPath;
import javafx.util.StringConverter;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Gemeinsame Bausteine der Oberfläche (nach dem Mockup):
 * Seitenkopf mit Zurück-Pfeil und Seitennummer, Menüzeilen, Karten, Hinweise, Formularfelder.
 */
final class UiKit {

    private UiKit() {
    }

    static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    static final DateTimeFormatter DATUM_WT = DateTimeFormatter.ofPattern("EE, dd.MM.yyyy", Locale.GERMANY);

    /** Icons aus dem Mockup (SVG-Pfade im 24×24-Raster, nur Linien). */
    private static final Map<String, String> ICONS = Map.ofEntries(
            Map.entry("back", "M15 18L9 12L15 6"),
            Map.entry("arrow", "M9 6L15 12L9 18"),
            Map.entry("thermo", "M10 14V5a2 2 0 0 1 4 0v9a4 4 0 1 1-4 0z M12 11v6"),
            Map.entry("heart", "M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.4A4 4 0 0 1 19 10c0 5.6-7 10-7 10z"),
            Map.entry("users", "M5.5 8a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0-7 0 M2.5 20c.5-4 3-6 6.5-6s6 2 6.5 6 M16 4.8a3.5 3.5 0 0 1 0 6.4 M18 14.5c2 .8 3.2 2.6 3.5 5.5"),
            Map.entry("list", "M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01"),
            Map.entry("settings", "M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0 M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M18.4 5.6l-2.1 2.1M7.7 16.3l-2.1 2.1"),
            Map.entry("plus", "M12 5v14M5 12h14"),
            Map.entry("edit", "M4 20h4L19 9l-4-4L4 16z M13.5 6.5l4 4"),
            Map.entry("mail", "M3 5h18v14H3z M3 7l9 6 9-6"),
            Map.entry("folder", "M3 6h6l2 2h10v11H3z"),
            Map.entry("doc", "M6 3h8l4 4v14H6z M14 3v4h4M9 12h6M9 16h6"),
            Map.entry("send", "M21 3L10 14M21 3l-7 18-4-7-7-4z"),
            Map.entry("cert", "M6 3h8l4 4v14H6z M14 3v4h4 M9 14l2 2 4-4"),
            Map.entry("check", "M5 12l5 5 9-10"),
            Map.entry("x", "M6 6l12 12M18 6L6 18"),
            Map.entry("trash", "M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3"),
            Map.entry("upload", "M12 16V4M7 9l5-5 5 5M4 20h16"),
            Map.entry("info", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0 M12 11v5M12 8v.01"),
            Map.entry("warn", "M12 4L2.5 20h19z M12 10v4M12 17v.01"),
            Map.entry("clock", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0 M12 7v5l3 2"),
            Map.entry("user","M8 8a4 4 0 1 0 8 0a4 4 0 1 0-8 0 M4 21c.6-4.5 3.6-7 8-7s7.4 2.5 8 7")
    );

    // ------------------------------------------------------------------
    // Grundbausteine
    // ------------------------------------------------------------------

    static Node icon(String name) {
        SVGPath p = new SVGPath();
        p.setContent(ICONS.getOrDefault(name, ""));
        p.getStyleClass().add("ic");
        StackPane box = new StackPane(p);
        box.setMinSize(24, 24);
        box.setPrefSize(24, 24);
        box.setMaxSize(24, 24);
        return box;
    }

    static Label label(String text, String... klassen) {
        Label l = new Label(text);
        l.getStyleClass().addAll(klassen);
        l.setWrapText(true);
        return l;
    }

    /** Einzeiliger Text ohne Umbruch – für Kopfzeilen und Zeilen mit Knöpfen (verhindert falsche Höhen). */
    static Label einzeilig(String text, String... klassen) {
        Label l = new Label(text);
        l.getStyleClass().addAll(klassen);
        l.setWrapText(false);
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    static Label muted(String text) {
        return label(text, "muted");
    }

    static Label help(String text) {
        return label(text, "help");
    }

    static Label num(String nummer) {
        Label l = new Label(nummer);
        l.getStyleClass().add("num");
        l.setTooltip(new Tooltip("Nummer dieser Seite in der Team-Skizze"));
        return l;
    }

    static Label badge(String text, String art) {
        Label l = new Label(text);
        l.getStyleClass().add("badge");
        if (art != null && !art.isEmpty()) l.getStyleClass().add("badge-" + art);
        return l;
    }

    static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    static Button knopf(String text, String... klassen) {
        Button b = new Button(text);
        b.getStyleClass().add("btn");
        b.getStyleClass().addAll(klassen);
        return b;
    }

    static Button knopfMitIcon(String icon, String text, String... klassen) {
        Button b = knopf(text, klassen);
        b.setGraphic(icon(icon));
        b.setGraphicTextGap(8);
        return b;
    }

    // ------------------------------------------------------------------
    // Seitenaufbau
    // ------------------------------------------------------------------

    /** Seite mit begrenzter Breite, mittig, scrollbar. */
    static ScrollPane seite(double maxBreite, Node... kinder) {
        VBox inhalt = new VBox(18, kinder);
        return rahmen(inhalt, maxBreite);
    }

    static ScrollPane rahmen(VBox inhalt, double maxBreite) {
        inhalt.setMaxWidth(maxBreite);
        inhalt.setFillWidth(true);
        StackPane zentriert = new StackPane(inhalt);
        StackPane.setAlignment(inhalt, Pos.TOP_CENTER);
        zentriert.setPadding(new Insets(26, 30, 40, 30));
        ScrollPane sp = new ScrollPane(zentriert);
        sp.setFitToWidth(true);
        sp.getStyleClass().add("seiten-scroll");
        return sp;
    }

    /** Seitenkopf wie im Mockup: runder Zurück-Pfeil oben links, Titel mit Seitennummer, Untertitel. */
    static HBox seitenKopf(Runnable zurueck, String titel, String nummer, String untertitel, Node rechts) {
        Button bk = new Button();
        bk.setGraphic(icon("back"));
        bk.getStyleClass().add("btn-rund");
        bk.setTooltip(new Tooltip("Zurück"));
        bk.setOnAction(e -> zurueck.run());

        HBox titelZeile = new HBox(10, einzeilig(titel, "h1"));
        titelZeile.setAlignment(Pos.CENTER_LEFT);
        if (nummer != null && !nummer.isEmpty()) titelZeile.getChildren().add(num(nummer));

        VBox texte = new VBox(4, titelZeile);
        if (untertitel != null) texte.getChildren().add(label(untertitel, "sub"));

        HBox kopf = new HBox(14, bk, texte, spacer());
        if (rechts != null) kopf.getChildren().add(rechts);
        kopf.setAlignment(Pos.CENTER_LEFT);
        return kopf;
    }

    /** Große Menüzeile (Startseite und Untermenüs), farbiger Streifen links. */
    static HBox menuZeile(String farbe, String icon, String titel, String text, String nummer, Runnable aktion, boolean gross) {
        StackPane ico = new StackPane(icon(icon));
        ico.getStyleClass().addAll("mico", "c-" + farbe);

        VBox tx = new VBox(2, label(titel, "mtitel"), label(text, "mtext"));
        HBox.setHgrow(tx, Priority.ALWAYS);
        tx.setMaxWidth(Double.MAX_VALUE);

        HBox zeile = new HBox(16, ico, tx);
        if (nummer != null) zeile.getChildren().add(num(nummer));
        zeile.getChildren().add(icon("arrow"));
        zeile.setAlignment(Pos.CENTER_LEFT);
        zeile.getStyleClass().addAll("mrow", "c-" + farbe);
        if (gross) zeile.getStyleClass().add("gross");
        zeile.setCursor(Cursor.HAND);
        zeile.setOnMouseClicked(e -> aktion.run());
        return zeile;
    }

    static VBox menuListe(Node... zeilen) {
        VBox v = new VBox(14, zeilen);
        v.setPadding(new Insets(8, 0, 0, 0));
        return v;
    }

    static VBox karte(Node... kinder) {
        VBox v = new VBox(14, kinder);
        v.getStyleClass().add("card");
        return v;
    }

    /** Beschriftetes Feld: Label, Eingabe, optional Hilfetext. */
    static VBox feld(String beschriftung, Node eingabe, String hilfe) {
        VBox v = new VBox(6, label(beschriftung, "flabel"), eingabe);
        if (eingabe instanceof Region r) r.setMaxWidth(Double.MAX_VALUE);
        if (hilfe != null) v.getChildren().add(label(hilfe, "help"));
        return v;
    }

    /** Zwei Spalten gleicher Breite, Felder werden zeilenweise verteilt. */
    static GridPane zweiSpalten(Node... felder) {
        GridPane g = new GridPane();
        g.setHgap(16);
        g.setVgap(14);
        ColumnConstraints a = new ColumnConstraints();
        a.setPercentWidth(50);
        ColumnConstraints b = new ColumnConstraints();
        b.setPercentWidth(50);
        g.getColumnConstraints().addAll(a, b);
        for (int i = 0; i < felder.length; i++) {
            if (felder[i] != null) g.add(felder[i], i % 2, i / 2);
        }
        return g;
    }

    /** Hinweisbox: art = err, warn, ok oder info. */
    static HBox hinweis(String art, String text) {
        String ic = switch (art) {
            case "ok" -> "check";
            case "info" -> "info";
            default -> "warn";
        };
        Label l = label(text);
        l.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(l, Priority.ALWAYS);
        HBox h = new HBox(10, icon(ic), l);
        h.getStyleClass().addAll("note", "note-" + art);
        h.setAlignment(Pos.TOP_LEFT);
        return h;
    }

    static VBox fehlerListe(List<String> fehler) {
        VBox v = new VBox(6);
        for (String f : fehler) v.getChildren().add(hinweis("err", f));
        return v;
    }

    /** Zweispaltige Schlüssel/Wert-Liste (z. B. Stammdaten eines Mitarbeiters). */
    static GridPane kv(String[][] zeilen) {
        GridPane g = new GridPane();
        g.setHgap(16);
        g.setVgap(7);
        int r = 0;
        for (String[] z : zeilen) {
            if (z == null) continue;
            Label wert = label(z[1] == null || z[1].isBlank() ? "–" : z[1], "kv-val");
            g.add(label(z[0], "kv-key"), 0, r);
            g.add(wert, 1, r);
            r++;
        }
        return g;
    }

    // ------------------------------------------------------------------
    // Eingaben
    // ------------------------------------------------------------------

    static TextField textfeld(String wert, String platzhalter) {
        TextField t = new TextField(wert == null ? "" : wert);
        t.setPromptText(platzhalter);
        return t;
    }

    /** Datumsfeld mit deutschem Format TT.MM.JJJJ (Eingabe per Tastatur oder Kalender). */
    static DatePicker datumsfeld(LocalDate wert) {
        DatePicker dp = new DatePicker(wert);
        dp.setConverter(new StringConverter<LocalDate>() {
            @Override
            public String toString(LocalDate d) {
                return d == null ? "" : DATUM.format(d);
            }

            @Override
            public LocalDate fromString(String s) {
                if (s == null || s.isBlank()) return null;
                try {
                    return LocalDate.parse(s.trim(), DATUM);
                } catch (DateTimeParseException e) {
                    return null;
                }
            }
        });
        dp.setPromptText("TT.MM.JJJJ");
        dp.setMaxWidth(Double.MAX_VALUE);
        return dp;
    }

    /** Tabellenspalte mit Text aus einer Funktion. */
    static <T> TableColumn<T, String> spalte(String titel, Function<T, String> wert) {
        TableColumn<T, String> c = new TableColumn<>(titel);
        c.setCellValueFactory(z -> new SimpleStringProperty(wert.apply(z.getValue())));
        return c;
    }

    // ------------------------------------------------------------------
    // Datum
    // ------------------------------------------------------------------

    static String datum(java.time.LocalDate d) {
        return d == null ? "–" : DATUM.format(d);
    }

    static String datumWt(LocalDate d) {
        return d == null ? "–" : DATUM_WT.format(d);
    }

    static boolean istWochenende(LocalDate d) {
        return d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY;
    }

    /** Nächster Werktag nach d (Feiertage werden noch nicht berücksichtigt). */
    static LocalDate naechsterArbeitstag(LocalDate d) {
        LocalDate x = d.plusDays(1);
        while (istWochenende(x)) x = x.plusDays(1);
        return x;
    }

    /** Letzter Werktag vor d (Feiertage werden noch nicht berücksichtigt). */
    static LocalDate letzterArbeitstag(LocalDate d) {
        LocalDate x = d.minusDays(1);
        while (istWochenende(x)) x = x.minusDays(1);
        return x;
    }

    static String jaNein(Boolean b) {
        return Boolean.TRUE.equals(b) ? "Ja" : "Nein";
    }

    static String initialen(String vorname, String nachname) {
        String a = vorname == null || vorname.isEmpty() ? "" : vorname.substring(0, 1);
        String b = nachname == null || nachname.isEmpty() ? "" : nachname.substring(0, 1);
        return (a + b).toUpperCase();
    }
}
