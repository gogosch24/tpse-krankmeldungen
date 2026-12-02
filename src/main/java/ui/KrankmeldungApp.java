package ui;

import database.DatabaseManager;
import database.EinstellungenRepository;
import database.MeldungRepository;
import database.MitarbeiterRepository;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.util.Duration;
import javafx.util.StringConverter;
import model.Gesundmeldung;
import model.Meldung;
import model.Sachbearbeiter;
import service.StammdatenService;

import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Testoberfläche nach dem Mockup "Krank- und Gesundmeldung (schlanke Variante)".
 * Jede Seite ruft direkt StammdatenService bzw. die Repositories auf – so lassen sich
 * die implementierten Methoden mit der echten Datenbank ausprobieren.
 */
public class KrankmeldungApp extends Application {

    /** Seitenbaum wie in der Team-Skizze: Seite → { übergeordnete Seite, Nummer }. */
    static final Map<String, String[]> SEITEN = new LinkedHashMap<>();

    static {
        SEITEN.put("start", new String[]{"", "1"});
        SEITEN.put("krank", new String[]{"start", "1.1"});
        SEITEN.put("gesund", new String[]{"start", "1.2"});
        SEITEN.put("meldungen", new String[]{"start", "1.4"});
        SEITEN.put("stamm", new String[]{"start", "1.3"});
        SEITEN.put("stamm-ma", new String[]{"stamm", "1.3.1"});
        SEITEN.put("stamm-ma-neu", new String[]{"stamm-ma", "1.3.1.1"});
        SEITEN.put("stamm-ma-edit", new String[]{"stamm-ma", "1.3.1.2"});
        SEITEN.put("stamm-ma-liste", new String[]{"stamm-ma", "1.3.1.3"});
        SEITEN.put("stamm-dez", new String[]{"stamm", "1.3.2"});
        SEITEN.put("stamm-dez-neu", new String[]{"stamm-dez", "1.3.2.1"});
        SEITEN.put("stamm-dez-edit", new String[]{"stamm-dez", "1.3.2.2"});
        SEITEN.put("stamm-dez-liste", new String[]{"stamm-dez", "1.3.2.3"});
        SEITEN.put("einst", new String[]{"start", "0.0"});
        SEITEN.put("einst-ort", new String[]{"einst", "0.1"});
        SEITEN.put("einst-mail", new String[]{"einst", "0.2"});
        SEITEN.put("einst-formular", new String[]{"einst", "0.3"});
        SEITEN.put("einst-empf", new String[]{"einst", "0.4"});
        SEITEN.put("einst-nutzer", new String[]{"einst", "0.5"});
    }

    // Zugriff auf Logik und Datenbank – von allen Seiten gemeinsam genutzt
    final StammdatenService service = new StammdatenService();
    final MitarbeiterRepository mitarbeiterRepo = new MitarbeiterRepository();
    final MeldungRepository meldungRepo = new MeldungRepository();
    final EinstellungenRepository einstellungenRepo = new EinstellungenRepository();

    private final StackPane inhalt = new StackPane();
    private final VBox toasts = new VBox(8);
    private final ComboBox<Sachbearbeiter> bearbeiter = new ComboBox<>();
    private Scene scene;
    private String seite = "start";

    private StammdatenSeiten stammdaten;
    private EinstellungenSeiten einstellungen;
    private MeldungSeiten meldungen;

    @Override
    public void init() {
        DatabaseManager.initDatabase();
    }

    @Override
    public void start(Stage stage) {
        Locale.setDefault(Locale.GERMANY); // deutscher Kalender im DatePicker
        stammdaten = new StammdatenSeiten(this);
        einstellungen = new EinstellungenSeiten(this);
        meldungen = new MeldungSeiten(this);

        BorderPane rahmen = new BorderPane();
        rahmen.setTop(kopfzeile());
        rahmen.setCenter(inhalt);
        rahmen.setBottom(statusleiste());

        toasts.setAlignment(Pos.BOTTOM_CENTER);
        toasts.setPadding(new Insets(0, 0, 46, 0));
        toasts.setMouseTransparent(true);
        toasts.setPickOnBounds(false);

        StackPane wurzel = new StackPane(rahmen, toasts);
        scene = new Scene(wurzel, 1200, 840);
        scene.getStylesheets().add(css());

        stage.setTitle("Krank- und Gesundmeldung – Dezernat I");
        stage.setMinWidth(900);
        stage.setMinHeight(640);
        stage.setScene(scene);
        stage.show();

        ladeBearbeiter();
        zeige("start");
    }

    String css() {
        return getClass().getResource("/ui/style.css").toExternalForm();
    }

    public static void main(String[] args) {
        launch(args);
    }

    // ------------------------------------------------------------------
    // Kopfzeile, Statusleiste
    // ------------------------------------------------------------------

    private Node kopfzeile() {
        Label mark = new Label("+");
        mark.getStyleClass().add("brand-mark");
        VBox texte = new VBox(0, UiKit.einzeilig("Krank- & Gesundmeldung", "brand-titel"), UiKit.einzeilig("Dezernat I · Testoberfläche", "muted"));
        HBox brandInhalt = new HBox(10, mark, texte);
        brandInhalt.setAlignment(Pos.CENTER_LEFT);
        Button brand = new Button();
        brand.setGraphic(brandInhalt);
        brand.getStyleClass().add("brand");
        brand.setTooltip(new Tooltip("Zur Startseite"));
        brand.setOnAction(e -> zeige("start"));

        bearbeiter.setPromptText("Nutzer wählen");
        bearbeiter.setConverter(new StringConverter<Sachbearbeiter>() {
            @Override
            public String toString(Sachbearbeiter sb) {
                return sb == null ? "" : sb.getVorname() + " " + sb.getNachname();
            }

            @Override
            public Sachbearbeiter fromString(String s) {
                return null;
            }
        });
        bearbeiter.setTooltip(new Tooltip("Im fertigen Programm wird die Person am Windows-Konto erkannt. Hier zum Ausprobieren wählbar."));
        bearbeiter.setOnAction(e -> {
            if ("start".equals(seite)) zeige("start");
        });

        HBox kopf = new HBox(10, brand, UiKit.spacer(), UiKit.einzeilig("Bearbeiterin:", "muted"), bearbeiter);
        kopf.getStyleClass().add("apphead");
        kopf.setAlignment(Pos.CENTER_LEFT);
        // Kopfzeile nie höher als nötig – sonst kann sie den Inhalt nach unten drücken
        kopf.setMinHeight(Region.USE_PREF_SIZE);
        kopf.setMaxHeight(Region.USE_PREF_SIZE);
        return kopf;
    }

    private Node statusleiste() {
        Label dot = new Label("●");
        dot.getStyleClass().add("status-dot");
        Path db = Path.of("data", "krankmeldungen.mv.db").toAbsolutePath();
        HBox leiste = new HBox(new HBox(6, dot, new Label("Datenbank verbunden")), new Label(db.toString()),
                UiKit.spacer(), new Label(UiKit.datumWt(LocalDate.now())), new Label("Version 0.1 · Testoberfläche"));
        leiste.getStyleClass().add("statusbar");
        leiste.setAlignment(Pos.CENTER_LEFT);
        return leiste;
    }

    /** Lädt die Nutzer (Sachbearbeitende) neu in die Auswahl oben rechts. */
    void ladeBearbeiter() {
        Sachbearbeiter vorher = bearbeiter.getValue();
        try {
            List<Sachbearbeiter> liste = service.sachbearbeiterUebersicht();
            bearbeiter.getItems().setAll(liste);
            Sachbearbeiter neu = null;
            if (vorher != null) {
                for (Sachbearbeiter s : liste) if (s.getId() == vorher.getId()) neu = s;
            }
            if (neu == null && !liste.isEmpty()) neu = liste.get(0);
            bearbeiter.setValue(neu);
        } catch (SQLException e) {
            fehler(e);
        }
    }

    Sachbearbeiter aktuellerBearbeiter() {
        return bearbeiter.getValue();
    }

    String bearbeiterName() {
        Sachbearbeiter s = bearbeiter.getValue();
        return s == null ? "unbekannt" : s.getVorname() + " " + s.getNachname();
    }

    // ------------------------------------------------------------------
    // Navigation
    // ------------------------------------------------------------------

    void zeige(String id) {
        zeige(id, null);
    }

    /** Zeigt eine Seite; param ist z. B. die ID eines Mitarbeiters für "bearbeiten". */
    void zeige(String id, Integer param) {
        seite = SEITEN.containsKey(id) ? id : "start";
        Node n;
        try {
            n = baueSeite(seite, param);
        } catch (SQLException e) {
            e.printStackTrace();
            n = UiKit.seite(780, UiKit.seitenKopf(this::zurueck, "Datenbankfehler", null, null, null),
                    UiKit.hinweis("err", e.getMessage()));
        }
        inhalt.getChildren().setAll(n);
        FadeTransition ft = new FadeTransition(Duration.millis(220), n);
        ft.setFromValue(0);
        ft.setToValue(1);
        ft.play();
    }

    void zurueck() {
        String eltern = SEITEN.get(seite)[0];
        zeige(eltern.isEmpty() ? "start" : eltern);
    }

    String nummer(String id) {
        String[] s = SEITEN.get(id);
        return s == null ? null : s[1];
    }

    private Node baueSeite(String id, Integer p) throws SQLException {
        switch (id) {
            case "krank": return meldungen.krankmeldung();
            case "gesund": return meldungen.gesundmeldung();
            case "meldungen": return meldungen.aktuelleMeldungen();
            case "stamm": return stammdaten.menue();
            case "stamm-ma": return stammdaten.mitarbeiterMenue();
            case "stamm-ma-neu": return stammdaten.mitarbeiterFormular(null, false);
            case "stamm-ma-edit": return stammdaten.mitarbeiterFormular(p, true);
            case "stamm-ma-liste": return stammdaten.mitarbeiterListe();
            case "stamm-dez": return stammdaten.dezernatMenue();
            case "stamm-dez-neu": return stammdaten.dezernatFormular(null, false);
            case "stamm-dez-edit": return stammdaten.dezernatFormular(p, true);
            case "stamm-dez-liste": return stammdaten.dezernatListe();
            case "einst": return einstellungen.menue();
            case "einst-ort": return einstellungen.speicherort();
            case "einst-mail": return einstellungen.mailVorlage();
            case "einst-formular": return einstellungen.formularVorlage();
            case "einst-empf": return einstellungen.empfaenger();
            case "einst-nutzer": return einstellungen.nutzer();
            default: return start();
        }
    }

    // ------------------------------------------------------------------
    // 1 Startseite
    // ------------------------------------------------------------------

    private Node start() throws SQLException {
        Button einst = UiKit.knopfMitIcon("settings", "Einstellungen");
        einst.setOnAction(e -> zeige("einst"));
        HBox oben = new HBox(10, einst, UiKit.num("0.0"), UiKit.spacer(), UiKit.einzeilig("Startseite", "muted"), UiKit.num("1"));
        oben.setAlignment(Pos.CENTER_LEFT);

        Sachbearbeiter sb = aktuellerBearbeiter();
        VBox gruss = new VBox(4, UiKit.label("Guten Tag" + (sb != null ? ", " + sb.getVorname() : ""), "h1"),
                UiKit.label("Was möchten Sie tun?", "lead"));

        List<Meldung> alle = meldungRepo.findAll();
        long offen = alle.stream().filter(m -> !(m instanceof Gesundmeldung)).count();
        String stand = offen == 0 ? "Im Moment ist niemand krankgemeldet."
                : offen + (offen == 1 ? " Person" : " Personen") + " krankgemeldet";

        VBox seiteInhalt = new VBox(18, oben, gruss);
        if (sb == null) {
            seiteInhalt.getChildren().add(UiKit.hinweis("warn",
                    "Es ist noch kein Nutzer angelegt. Bitte unter Einstellungen › Nutzer (0.5) eintragen – "
                            + "Name und Telefonnummer der Bearbeiterin stehen in jeder Meldung."));
        }
        seiteInhalt.getChildren().add(UiKit.menuListe(
                UiKit.menuZeile("k", "thermo", "Krankmeldung", "Jemand hat sich krankgemeldet, ohne oder mit Attest.", "1.1", () -> zeige("krank"), true),
                UiKit.menuZeile("g", "heart", "Gesundmeldung", "Jemand ist wieder da.", "1.2", () -> zeige("gesund"), true),
                UiKit.menuZeile("s", "users", "Stammdaten", "Mitarbeiter und Dezernat anlegen, bearbeiten, ansehen.", "1.3", () -> zeige("stamm"), true),
                UiKit.menuZeile("v", "list", "Aktuelle Meldungen", stand, "1.4", () -> zeige("meldungen"), true)));
        return UiKit.rahmen(seiteInhalt, 680);
    }

    // ------------------------------------------------------------------
    // Rückmeldungen
    // ------------------------------------------------------------------

    void toast(String text) {
        toast(text, "ok");
    }

    /** Kurze Meldung unten in der Mitte; art = ok, warn oder err. */
    void toast(String text, String art) {
        Label t = new Label(text);
        t.getStyleClass().addAll("toast", "toast-" + art);
        toasts.getChildren().add(t);
        PauseTransition warten = new PauseTransition(Duration.seconds(3.2));
        warten.setOnFinished(e -> {
            FadeTransition aus = new FadeTransition(Duration.millis(300), t);
            aus.setToValue(0);
            aus.setOnFinished(x -> toasts.getChildren().remove(t));
            aus.play();
        });
        warten.play();
    }

    void fehler(Exception e) {
        e.printStackTrace();
        toast("Fehler: " + e.getMessage(), "err");
    }

    /**
     * Fehlermeldung für alles, was in der Logik noch nicht implementiert ist
     * (z. B. PDF erzeugen, Outlook öffnen). So sieht man beim Testen sofort, was noch fehlt.
     */
    void nochNichtFertig(String was) {
        Alert a = new Alert(Alert.AlertType.ERROR);
        a.setTitle("Noch nicht fertig");
        a.setHeaderText("Noch nicht fertig");
        a.setContentText(was + " ist noch nicht implementiert.");
        a.getDialogPane().getStylesheets().add(css());
        if (scene != null) a.initOwner(scene.getWindow());
        a.showAndWait();
    }

    /** Knopf für eine Funktion, die es noch nicht gibt: klickbar, zeigt dann nochNichtFertig(). */
    Button knopfNochNichtFertig(String icon, String text, String was, String... klassen) {
        Button b = UiKit.knopfMitIcon(icon, text, klassen);
        b.setOnAction(e -> nochNichtFertig(was));
        return b;
    }

    /** Bestätigungsdialog. Gibt true zurück, wenn der OK-Knopf gedrückt wurde. */
    boolean bestaetigen(String titel, String text, String okText) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION);
        a.setTitle(titel);
        a.setHeaderText(titel);
        a.setContentText(text);
        ButtonType ok = new ButtonType(okText, ButtonBar.ButtonData.OK_DONE);
        ButtonType abbrechen = new ButtonType("Abbrechen", ButtonBar.ButtonData.CANCEL_CLOSE);
        a.getButtonTypes().setAll(abbrechen, ok);
        a.getDialogPane().getStylesheets().add(css());
        if (scene != null) a.initOwner(scene.getWindow());
        return a.showAndWait().filter(b -> b == ok).isPresent();
    }
}
