package ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.util.StringConverter;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gemeinsame Bausteine der Oberfläche (nach dem Mockup):
 * Texte, Icons, Knöpfe, Seitenkopf mit Zurück-Pfeil, Menüzeilen, Karten, Hinweise, Datumsfeld.
 *
 * Wichtig für eigene Erweiterungen: In Knöpfen und anderen Controls nur einzeilig(...) verwenden.
 * Ein Text mit Zeilenumbruch (text(...)) in der Grafik eines Knopfes lässt JavaFX eine viel zu
 * große Höhe berechnen.
 */
final class UiKit {

    private UiKit() {
    }

    static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    static final DateTimeFormatter DATUM_WT = DateTimeFormatter.ofPattern("EE, dd.MM.yyyy", Locale.GERMANY);
    static final DateTimeFormatter WOCHENTAG = DateTimeFormatter.ofPattern("EE", Locale.GERMANY);

    /** Icons aus dem Mockup (SVG-Pfade im 24×24-Raster, nur Linien). */
    private static final Map<String, String> ICONS = Map.ofEntries(
            Map.entry("back", "M15 18L9 12L15 6"),
            Map.entry("arrow", "M9 6L15 12L9 18"),
            Map.entry("chev", "M6 9L12 15L18 9"),
            Map.entry("thermo", "M10 14V5a2 2 0 0 1 4 0v9a4 4 0 1 1-4 0z M12 11v6"),
            Map.entry("heart", "M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.4A4 4 0 0 1 19 10c0 5.6-7 10-7 10z"),
            Map.entry("users", "M5.5 8a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0-7 0 M2.5 20c.5-4 3-6 6.5-6s6 2 6.5 6 M16 4.8a3.5 3.5 0 0 1 0 6.4 M18 14.5c2 .8 3.2 2.6 3.5 5.5"),
            Map.entry("user", "M8 8a4 4 0 1 0 8 0a4 4 0 1 0-8 0 M4 21c.6-4.5 3.6-7 8-7s7.4 2.5 8 7"),
            Map.entry("list", "M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01"),
            Map.entry("settings", "M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0 M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M18.4 5.6l-2.1 2.1M7.7 16.3l-2.1 2.1"),
            Map.entry("plus", "M12 5v14M5 12h14"),
            Map.entry("edit", "M4 20h4L19 9l-4-4L4 16z M13.5 6.5l4 4"),
            Map.entry("mail", "M3 5h18v14H3z M3 7l9 6 9-6"),
            Map.entry("folder", "M3 6h6l2 2h10v11H3z"),
            Map.entry("doc", "M6 3h8l4 4v14H6z M14 3v4h4M9 12h6M9 16h6"),
            Map.entry("send", "M21 3L10 14M21 3l-7 18-4-7-7-4z"),
            Map.entry("ext", "M14 5h5v5M19 5l-8 8M11 6H6v12h12v-5"),
            Map.entry("cert", "M6 3h8l4 4v14H6z M14 3v4h4 M9 14l2 2 4-4"),
            Map.entry("check", "M5 12l5 5 9-10"),
            Map.entry("x", "M6 6l12 12M18 6L6 18"),
            Map.entry("trash", "M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3"),
            Map.entry("upload", "M12 16V4M7 9l5-5 5 5M4 20h16"),
            Map.entry("refresh", "M20 12a8 8 0 1 1-2.5-5.8M20 4v5h-5"),
            Map.entry("search", "M4 11a7 7 0 1 0 14 0a7 7 0 1 0-14 0 M20 20l-4-4"),
            Map.entry("lock", "M5 11h14v9H5z M8 11V8a4 4 0 0 1 8 0v3"),
            Map.entry("clock", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0 M12 7v5l3 2"),
            Map.entry("calendar", "M3 5h18v16H3z M3 10h18M8 3v4M16 3v4"),
            Map.entry("info", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0 M12 11v5M12 8v.01"),
            Map.entry("warn", "M12 4L2.5 20h19z M12 10v4M12 17v.01")
    );

    // ------------------------------------------------------------------
    // Texte, Icons, Kleinteile
    // ------------------------------------------------------------------

    static Node icon(String name) {
        return icon(name, 24);
    }

    /** Icon in einem Kästchen der Größe groesse × groesse (das Original ist 24 × 24). */
    static Node icon(String name, double groesse) {
        SVGPath p = new SVGPath();
        p.setContent(ICONS.getOrDefault(name, ""));
        p.getStyleClass().add("ic");
        p.setScaleX(groesse / 24);
        p.setScaleY(groesse / 24);
        StackPane box = new StackPane(p);
        box.setMinSize(groesse, groesse);
        box.setPrefSize(groesse, groesse);
        box.setMaxSize(groesse, groesse);
        box.setMouseTransparent(true);
        return box;
    }

    /** Text, der bei wenig Platz in die nächste Zeile umbricht. Nicht in Knöpfen verwenden. */
    static Label text(String text, String... klassen) {
        Label l = new Label(text);
        l.getStyleClass().addAll(klassen);
        l.setWrapText(true);
        return l;
    }

    /** Einzeiliger Text ohne Umbruch – für Kopfzeilen, Knöpfe und Tabellenzellen. */
    static Label einzeilig(String text, String... klassen) {
        Label l = new Label(text);
        l.getStyleClass().addAll(klassen);
        l.setWrapText(false);
        return l;
    }

    static Label muted(String text) {
        return text(text, "muted");
    }

    static Label help(String text) {
        return text(text, "help");
    }

    /** Markierung als Pille; art = null (grau), green, amber, red, blue oder violet. */
    static Label badge(String text, String art) {
        Label l = new Label(text);
        l.getStyleClass().add("badge");
        if (art != null && !art.isEmpty()) l.getStyleClass().add("badge-" + art);
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    /** Runder Platzhalter mit den Anfangsbuchstaben einer Person. */
    static Label avatar(String vorname, String nachname, boolean akzent) {
        Label av = new Label(initialen(vorname, nachname));
        av.getStyleClass().add("avatar");
        if (akzent) av.getStyleClass().add("avatar-akzent");
        return av;
    }

    static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    // ------------------------------------------------------------------
    // Knöpfe
    // ------------------------------------------------------------------

    static Button knopf(String text, String... klassen) {
        Button b = new Button(text);
        b.getStyleClass().add("btn");
        b.getStyleClass().addAll(klassen);
        b.setMinWidth(Region.USE_PREF_SIZE);
        return b;
    }

    static Button knopfMitIcon(String icon, String text, String... klassen) {
        Button b = knopf(text, klassen);
        b.setGraphic(icon(icon, 18));
        return b;
    }

    /** Knopf nur mit Icon; der Text erscheint als Tooltip und wird von Screenreadern vorgelesen. */
    static Button iconKnopf(String icon, String beschreibung, String... klassen) {
        Button b = new Button();
        b.setGraphic(icon(icon, 18));
        b.getStyleClass().addAll("btn", "btn-icon");
        b.getStyleClass().addAll(klassen);
        b.setTooltip(new Tooltip(beschreibung));
        b.setAccessibleText(beschreibung);
        return b;
    }

    /**
     * Macht einen beliebigen Bereich (z. B. eine Kachel) bedienbar wie einen Knopf:
     * Mausklick, Tab-Taste zum Hinspringen, Enter oder Leertaste zum Auslösen.
     */
    static void alsKnopf(Region bereich, String beschreibung, Runnable aktion) {
        bereich.setFocusTraversable(true);
        bereich.setAccessibleRole(AccessibleRole.BUTTON);
        bereich.setAccessibleText(beschreibung);
        bereich.setOnMouseClicked(e -> {
            if (e.isStillSincePress()) aktion.run();
        });
        bereich.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE) {
                e.consume();
                aktion.run();
            }
        });
    }

    // ------------------------------------------------------------------
    // Seitenaufbau
    // ------------------------------------------------------------------

    /** Seite mit begrenzter Breite, mittig, scrollbar. */
    static ScrollPane seite(double maxBreite, Node... kinder) {
        return rahmen(new VBox(18, kinder), maxBreite);
    }

    static ScrollPane rahmen(VBox inhalt, double maxBreite) {
        inhalt.setMaxWidth(maxBreite);
        inhalt.setFillWidth(true);
        StackPane zentriert = new StackPane(inhalt);
        StackPane.setAlignment(inhalt, Pos.TOP_CENTER);
        zentriert.setPadding(new Insets(26, 30, 40, 30));
        ScrollPane sp = new ScrollPane(zentriert);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.setFocusTraversable(false);
        sp.getStyleClass().add("seiten-scroll");
        return sp;
    }

    /** Runder Zurück-Pfeil oben links, wie in der Skizze. */
    static Button zurueckKnopf(Runnable zurueck) {
        Button bk = new Button();
        bk.setGraphic(icon("back", 20));
        bk.getStyleClass().add("btn-rund");
        bk.setTooltip(new Tooltip("Zurück"));
        bk.setAccessibleText("Zurück");
        bk.setOnAction(e -> zurueck.run());
        return bk;
    }

    /** Seitenkopf: Zurück-Pfeil, Titel, Untertitel und rechts optional ein Zusatz (z. B. eine Anzahl). */
    static HBox seitenKopf(Runnable zurueck, String titel, String untertitel, Node rechts) {
        VBox texte = new VBox(3, einzeilig(titel, "h1"));
        if (untertitel != null) texte.getChildren().add(text(untertitel, "sub"));
        HBox.setHgrow(texte, Priority.ALWAYS);

        HBox kopf = new HBox(14, zurueckKnopf(zurueck), texte);
        if (rechts != null) kopf.getChildren().add(rechts);
        kopf.setAlignment(Pos.CENTER_LEFT);
        return kopf;
    }

    /**
     * Große Menüzeile (Startseite und Untermenüs) mit farbigem Streifen links.
     * farbe: k = rot, g = grün, s = blau, v = violett, nt = grau.
     */
    static HBox menuZeile(String farbe, String icon, String titel, String text, Runnable aktion, boolean gross) {
        double kante = gross ? 56 : 48;
        StackPane ico = new StackPane(icon(icon, gross ? 28 : 25));
        ico.getStyleClass().add("mico");
        ico.setMinSize(kante, kante);
        ico.setMaxSize(kante, kante);

        VBox tx = new VBox(2, einzeilig(titel, "mtitel"), text(text, "mtext"));
        HBox.setHgrow(tx, Priority.ALWAYS);
        tx.setMaxWidth(Double.MAX_VALUE);

        StackPane pfeil = new StackPane(icon("arrow", 20));
        pfeil.getStyleClass().add("pfeil");

        HBox zeile = new HBox(16, ico, tx, pfeil);
        zeile.setAlignment(Pos.CENTER_LEFT);
        zeile.getStyleClass().addAll("mrow", "c-" + farbe);
        if (gross) zeile.getStyleClass().add("gross");
        alsKnopf(zeile, titel + ". " + text, aktion);
        Anim.hover(zeile, pfeil);
        return zeile;
    }

    /** Stapelt Menüzeilen untereinander und blendet sie beim Öffnen der Seite kurz nacheinander ein. */
    static VBox menuListe(Node... zeilen) {
        VBox v = new VBox(14, zeilen);
        v.setPadding(new Insets(6, 0, 0, 0));
        Anim.gestaffelt(List.of(zeilen));
        return v;
    }

    static VBox karte(Node... kinder) {
        VBox v = new VBox(16, kinder);
        v.getStyleClass().add("card");
        return v;
    }

    /** Zwei Spalten gleicher Breite; die Felder werden zeilenweise verteilt. */
    static GridPane zweiSpalten(Node... felder) {
        return spalten(new double[]{50, 50}, felder);
    }

    /** Spalten mit Breiten in Prozent; die Elemente werden zeilenweise verteilt. */
    static GridPane spalten(double[] prozent, Node... elemente) {
        GridPane g = new GridPane();
        g.setHgap(18);
        g.setVgap(16);
        for (double p : prozent) {
            ColumnConstraints c = new ColumnConstraints();
            c.setPercentWidth(p);
            g.getColumnConstraints().add(c);
        }
        for (int i = 0; i < elemente.length; i++) {
            if (elemente[i] != null) g.add(elemente[i], i % prozent.length, i / prozent.length);
        }
        return g;
    }

    /** Hinweis mit Icon; art = err, warn, ok oder info. */
    static HBox hinweis(String art, String text) {
        return hinweis(art, null, text);
    }

    /** Hinweis mit hervorgehobenem Titel davor. */
    static HBox hinweis(String art, String titel, String text) {
        String ic = switch (art) {
            case "ok" -> "check";
            case "info" -> "info";
            case "err" -> "x";
            default -> "warn";
        };
        VBox texte = new VBox(1);
        if (titel != null) texte.getChildren().add(text(titel, "note-titel"));
        texte.getChildren().add(text(text));
        HBox.setHgrow(texte, Priority.ALWAYS);
        HBox h = new HBox(10, icon(ic, 18), texte);
        h.getStyleClass().addAll("note", "note-" + art);
        h.setAlignment(Pos.TOP_LEFT);
        return h;
    }

    /** Zweispaltige Liste aus Bezeichnung und Wert; leere Werte werden als Strich gezeigt, null-Zeilen übersprungen. */
    static GridPane kv(String[][] zeilen) {
        GridPane g = new GridPane();
        g.setHgap(18);
        g.setVgap(7);
        ColumnConstraints links = new ColumnConstraints();
        links.setMinWidth(Region.USE_PREF_SIZE);
        ColumnConstraints rechts = new ColumnConstraints();
        rechts.setHgrow(Priority.ALWAYS);
        g.getColumnConstraints().addAll(links, rechts);
        int r = 0;
        for (String[] z : zeilen) {
            if (z == null) continue;
            g.add(einzeilig(z[0], "kv-key"), 0, r);
            g.add(text(z[1] == null || z[1].isBlank() ? "–" : z[1], "kv-val"), 1, r);
            r++;
        }
        return g;
    }

    /** Gestrichelter Kasten für "hier erscheint später etwas". */
    static StackPane platzhalter(String text) {
        StackPane p = new StackPane(muted(text));
        p.getStyleClass().add("offen-box");
        return p;
    }

    // ------------------------------------------------------------------
    // Eingaben
    // ------------------------------------------------------------------

    static TextField textfeld(String wert, String platzhalter) {
        TextField t = new TextField(wert == null ? "" : wert);
        t.setPromptText(platzhalter);
        return t;
    }

    /** Suchfeld mit Lupe. */
    static StackPane suchfeld(TextField feld) {
        feld.getStyleClass().add("suche");
        Node lupe = icon("search", 17);
        StackPane box = new StackPane(feld, lupe);
        box.getStyleClass().add("suche-icon");
        StackPane.setAlignment(lupe, Pos.CENTER_LEFT);
        StackPane.setMargin(lupe, new Insets(0, 0, 0, 11));
        return box;
    }

    // Jahr: zuerst vierstellig versuchen, dann zweistellig – und danach darf keine Ziffer mehr folgen.
    // Sonst würde aus "01.12.2026" nur "20" gelesen und das Datum auf 2020 gesetzt.
    private static final Pattern DATUM_EINGABE = Pattern.compile("(\\d{1,2})\\.\\s*(\\d{1,2})\\.?\\s*(\\d{4}|\\d{2})?(?!\\d)");

    /**
     * Datumsfeld: zeigt "Mo., 23.11.2026" und versteht beim Tippen auch 23.11.2026, 23.11.26 oder 23.11.
     * Im Kalender sind Samstag und Sonntag grau.
     */
    static DatePicker datumsfeld(LocalDate wert) {
        DatePicker dp = new DatePicker(wert);
        dp.setConverter(new StringConverter<LocalDate>() {
            @Override
            public String toString(LocalDate d) {
                return d == null ? "" : DATUM_WT.format(d);
            }

            @Override
            public LocalDate fromString(String s) {
                if (s == null) return null;
                Matcher m = DATUM_EINGABE.matcher(s);
                if (!m.find()) return null;
                try {
                    int jahr = m.group(3) == null ? LocalDate.now().getYear() : Integer.parseInt(m.group(3));
                    if (jahr < 100) jahr += 2000;
                    return LocalDate.of(jahr, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
                } catch (RuntimeException e) {
                    return null; // z. B. 31.02.
                }
            }
        });
        dp.setDayCellFactory(p -> new DateCell() {
            @Override
            public void updateItem(LocalDate d, boolean leer) {
                super.updateItem(d, leer);
                getStyleClass().remove("wochenende");
                if (!leer && d != null && istWochenende(d)) getStyleClass().add("wochenende");
            }
        });
        dp.setPromptText("TT.MM.JJJJ");
        dp.setShowWeekNumbers(false);
        dp.setMaxWidth(Double.MAX_VALUE);
        // Getippten Text auch dann übernehmen, wenn das Feld ohne Enter verlassen wird
        dp.focusedProperty().addListener((obs, alt, fokus) -> {
            if (!fokus) {
                LocalDate getippt = dp.getConverter().fromString(dp.getEditor().getText());
                if (getippt != null || dp.getEditor().getText().isBlank()) dp.setValue(getippt);
                dp.getEditor().setText(dp.getConverter().toString(dp.getValue()));
            }
        });
        return dp;
    }

    // ------------------------------------------------------------------
    // Datum und Text
    // ------------------------------------------------------------------

    static String datum(LocalDate d) {
        return d == null ? "–" : DATUM.format(d);
    }

    static String datumWt(LocalDate d) {
        return d == null ? "–" : DATUM_WT.format(d);
    }

    static boolean istWochenende(LocalDate d) {
        return d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY;
    }

    /** Arbeitstag = Montag bis Freitag (Feiertage werden noch nicht berücksichtigt). */
    static boolean istArbeitstag(LocalDate d) {
        return !istWochenende(d);
    }

    static LocalDate naechsterArbeitstag(LocalDate d) {
        LocalDate x = d.plusDays(1);
        while (!istArbeitstag(x)) x = x.plusDays(1);
        return x;
    }

    static LocalDate letzterArbeitstag(LocalDate d) {
        LocalDate x = d.minusDays(1);
        while (!istArbeitstag(x)) x = x.minusDays(1);
        return x;
    }

    static String jaNein(Boolean b) {
        return Boolean.TRUE.equals(b) ? "Ja" : "Nein";
    }

    static String initialen(String vorname, String nachname) {
        String a = vorname == null || vorname.isBlank() ? "" : vorname.trim().substring(0, 1);
        String b = nachname == null || nachname.isBlank() ? "" : nachname.trim().substring(0, 1);
        String ab = (a + b).toUpperCase();
        return ab.isEmpty() ? "?" : ab;
    }

    /** "1 Person" / "3 Personen" */
    static String anzahl(long n, String einzahl, String mehrzahl) {
        return n + " " + (n == 1 ? einzahl : mehrzahl);
    }

    static <T> List<T> liste(List<T> quelle) {
        return quelle == null ? new ArrayList<>() : quelle;
    }
}
