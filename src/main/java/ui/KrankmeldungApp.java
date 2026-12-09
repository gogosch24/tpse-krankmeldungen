package ui;

import database.DatabaseManager;
import database.EinstellungenRepository;
import database.MeldungRepository;
import database.MitarbeiterRepository;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import javafx.util.Duration;
import model.Gesundmeldung;
import model.Meldung;
import model.Sachbearbeiter;
import service.LoeschService;
import service.PdfFormularService;
import service.StammdatenService;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Hauptfenster der Testoberfläche (nach dem Mockup "Krank- und Gesundmeldung, schlanke Variante").
 *
 * Diese Klasse baut den Rahmen (Kopfzeile, Inhalt, Statusleiste), wechselt zwischen den Seiten und stellt
 * allen Seiten gemeinsame Dinge bereit: Zugriff auf Service und Repositories, kurze Meldungen, Dialoge
 * und die Fehlerbehandlung. Die Seiten selbst bauen StammdatenSeiten, EinstellungenSeiten und MeldungSeiten.
 */
public class KrankmeldungApp extends Application {

    /** Seitenbaum wie in der Team-Skizze: Seite → übergeordnete Seite (Ziel des Zurück-Pfeils). */
    static final Map<String, String> SEITEN = new LinkedHashMap<>();

    static {
        SEITEN.put("start", "");
        SEITEN.put("krank", "start");
        SEITEN.put("gesund", "start");
        SEITEN.put("meldungen", "start");
        SEITEN.put("stamm", "start");
        SEITEN.put("stamm-ma", "stamm");
        SEITEN.put("stamm-ma-neu", "stamm-ma");
        SEITEN.put("stamm-ma-edit", "stamm-ma");
        SEITEN.put("stamm-ma-liste", "stamm-ma");
        SEITEN.put("stamm-dez", "stamm");
        SEITEN.put("stamm-dez-neu", "stamm-dez");
        SEITEN.put("stamm-dez-edit", "stamm-dez");
        SEITEN.put("stamm-dez-liste", "stamm-dez");
        SEITEN.put("einst", "start");
        SEITEN.put("einst-ort", "einst");
        SEITEN.put("einst-mail", "einst");
        SEITEN.put("einst-formular", "einst");
        SEITEN.put("einst-empf", "einst");
        SEITEN.put("einst-nutzer", "einst");
    }

    /** Hier landen alle Fehler der Oberfläche mit Zeitpunkt und vollständiger Fehlerspur. */
    static final Path FEHLERPROTOKOLL = Path.of("data", "fehler.log");

    // Zugriff auf Logik und Datenbank – von allen Seiten gemeinsam genutzt
    final StammdatenService service = new StammdatenService();
    final MitarbeiterRepository mitarbeiterRepo = new MitarbeiterRepository();
    final MeldungRepository meldungRepo = new MeldungRepository();
    final EinstellungenRepository einstellungenRepo = new EinstellungenRepository();
    final PdfFormularService pdf = new PdfFormularService();
    final LoeschService loeschen = new LoeschService();

    /** Für alles, was dauern kann (PDF ausfüllen, Outlook starten), damit das Fenster nie hängt. */
    private final ExecutorService hintergrund = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "hintergrund");
        t.setDaemon(true); // hält das Programm beim Schließen nicht fest
        return t;
    });

    private final StackPane inhalt = new StackPane();
    private final StackPane dialogEbene = new StackPane();
    private final VBox toasts = new VBox(8);
    private final Label brandSub = UiKit.einzeilig("", "brand-sub");
    private final Button bearbeiterKnopf = new Button();
    private Stage fenster;
    private Scene scene;
    private String seite = "start";
    private Integer seitenParameter;
    private Sachbearbeiter bearbeiter;
    private Runnable dialogSchliessen;

    private StammdatenSeiten stammdaten;
    private EinstellungenSeiten einstellungen;
    private MeldungSeiten meldungen;

    @Override
    public void init() {
        DatabaseManager.initDatabase();
    }

    @Override
    public void start(Stage stage) {
        fenster = stage;
        Locale.setDefault(Locale.GERMANY); // deutscher Kalender im Datumsfeld
        ladeSchriften();
        // PDFBox sucht beim ersten Ausfüllen die Schriften des Rechners (einige Sekunden).
        // Das passiert jetzt im Hintergrund – die erste Vorschau ist danach sofort da.
        imHintergrund(() -> {
            pdf.vorwaermen();
            return null;
        }, x -> { }, KrankmeldungApp::protokolliere);
        // Löschfrist: abgeschlossene Meldungen, deren Frist abgelaufen ist, samt PDF-Dateien löschen
        imHintergrund(() -> loeschen.aufraeumen(LocalDate.now()), erg -> {
            if (erg.meldungen() > 0) {
                toast(UiKit.anzahl(erg.meldungen(), "abgeschlossene Meldung", "abgeschlossene Meldungen")
                        + " nach Ablauf der Löschfrist gelöscht.");
                if ("start".equals(seite) || "meldungen".equals(seite)) zeige(seite);
            }
            if (!erg.vollstaendig()) {
                toast(erg.nichtLoeschbar().size() + " PDF-Datei(en) ließen sich nicht löschen (geöffnet?). Nächster Versuch beim nächsten Start.", "warn");
            }
        }, KrankmeldungApp::protokolliere);
        // Fehler in Klick-Aktionen nicht still verschlucken, sondern anzeigen und protokollieren
        Thread.currentThread().setUncaughtExceptionHandler((t, e) -> {
            protokolliere(e);
            toast("Unerwarteter Fehler: " + kurz(e) + " – Details in " + FEHLERPROTOKOLL, "err");
        });

        stammdaten = new StammdatenSeiten(this);
        einstellungen = new EinstellungenSeiten(this);
        meldungen = new MeldungSeiten(this);

        BorderPane rahmen = new BorderPane();
        rahmen.setTop(kopfzeile());
        rahmen.setCenter(inhalt);
        rahmen.setBottom(statusleiste());

        dialogEbene.setPickOnBounds(false);
        toasts.setAlignment(Pos.BOTTOM_CENTER);
        toasts.setPadding(new Insets(0, 0, 96, 0)); // über der Fußzeile des Assistenten und der Statusleiste
        toasts.setMouseTransparent(true);

        scene = new Scene(new StackPane(rahmen, dialogEbene, toasts), 1200, 840);
        scene.getStylesheets().add(getClass().getResource("/ui/style.css").toExternalForm());

        stage.setMinWidth(900);
        stage.setMinHeight(640);
        stage.setScene(scene);
        kopfAktualisieren();
        stage.show();

        ladeBearbeiter();
        zeige("start");
    }

    @Override
    public void stop() {
        // Datenbank sauber schließen, damit das Programm nach dem Schließen des Fensters wirklich endet
        DatabaseManager.shutdown();
    }

    public static void main(String[] args) {
        launch(args);
    }

    /** Lädt die mitgelieferte Schrift Source Sans 3. Fehlt eine Datei, nimmt JavaFX die Systemschrift. */
    private void ladeSchriften() {
        for (String datei : List.of("SourceSans3-Regular.ttf", "SourceSans3-Semibold.ttf", "SourceSans3-Bold.ttf")) {
            try (InputStream in = getClass().getResourceAsStream("/ui/fonts/" + datei)) {
                if (in != null) Font.loadFont(in, 15);
            } catch (IOException e) {
                protokolliere(e);
            }
        }
    }

    // ------------------------------------------------------------------
    // Kopfzeile, Statusleiste
    // ------------------------------------------------------------------

    private Node kopfzeile() {
        StackPane mark = new StackPane(UiKit.icon("plus", 20));
        mark.getStyleClass().add("brand-mark");
        VBox texte = new VBox(0, UiKit.einzeilig("Krank- & Gesundmeldung", "brand-titel"), brandSub);
        HBox brandInhalt = new HBox(10, mark, texte);
        brandInhalt.setAlignment(Pos.CENTER_LEFT);
        Button brand = new Button();
        brand.setGraphic(brandInhalt);
        brand.getStyleClass().add("brand");
        brand.setTooltip(new Tooltip("Zur Startseite"));
        brand.setAccessibleText("Zur Startseite");
        brand.setOnAction(e -> zeige("start"));

        bearbeiterKnopf.getStyleClass().add("me");
        bearbeiterKnopf.setTooltip(new Tooltip("Bearbeiterin wechseln. Im fertigen Programm wird die Person am Windows-Konto erkannt."));
        bearbeiterKnopf.setOnAction(e -> bearbeiterWaehlen());

        HBox kopf = new HBox(10, brand, UiKit.spacer(), bearbeiterKnopf);
        kopf.getStyleClass().add("apphead");
        kopf.setAlignment(Pos.CENTER_LEFT);
        kopf.setMinHeight(Region.USE_PREF_SIZE);
        kopf.setMaxHeight(Region.USE_PREF_SIZE);
        return kopf;
    }

    private Node statusleiste() {
        Circle punkt = new Circle(3.5);
        punkt.getStyleClass().add("status-punkt");
        HBox verbunden = new HBox(6, punkt, UiKit.einzeilig("Datenbank verbunden"));
        verbunden.setAlignment(Pos.CENTER_LEFT);
        verbunden.setMinWidth(Region.USE_PREF_SIZE);
        Label pfad = UiKit.einzeilig(Path.of("data", "krankmeldungen.mv.db").toAbsolutePath().toString());
        pfad.setMinWidth(0);
        Label datum = UiKit.einzeilig(UiKit.datumWt(LocalDate.now()));
        datum.setMinWidth(Region.USE_PREF_SIZE);
        Label version = UiKit.einzeilig("Version 0.2, Testoberfläche");
        version.setMinWidth(Region.USE_PREF_SIZE);
        HBox leiste = new HBox(verbunden, pfad, UiKit.spacer(), datum, version);
        leiste.getStyleClass().add("statusbar");
        leiste.setAlignment(Pos.CENTER_LEFT);
        return leiste;
    }

    /** Zeigt die meldende Stelle aus den Einstellungen in Kopfzeile und Fenstertitel (z. B. "Dezernat I"). */
    void kopfAktualisieren() {
        String stelle = null;
        try {
            stelle = einstellungenRepo.load().getMeldendeStelle();
        } catch (Exception e) {
            protokolliere(e);
        }
        boolean leer = stelle == null || stelle.isBlank();
        brandSub.setText(leer ? "TU Darmstadt" : stelle);
        fenster.setTitle("Krank- und Gesundmeldung" + (leer ? "" : " – " + stelle));
    }

    // ------------------------------------------------------------------
    // Bearbeiterin (oben rechts)
    // ------------------------------------------------------------------

    /** Lädt die Nutzer neu. Die bisher gewählte Person bleibt gewählt, sonst wird die erste genommen. */
    void ladeBearbeiter() {
        try {
            List<Sachbearbeiter> liste = service.sachbearbeiterUebersicht();
            Sachbearbeiter neu = null;
            if (bearbeiter != null) {
                for (Sachbearbeiter s : liste) if (s.getId() == bearbeiter.getId()) neu = s;
            }
            if (neu == null && !liste.isEmpty()) neu = liste.get(0);
            bearbeiter = neu;
        } catch (Exception e) {
            fehler(e);
        }
        zeichneBearbeiterKnopf();
    }

    private void zeichneBearbeiterKnopf() {
        Label av = bearbeiter == null ? UiKit.avatar("?", "", false)
                : UiKit.avatar(bearbeiter.getVorname(), bearbeiter.getNachname(), true);
        HBox g = new HBox(9, av, UiKit.einzeilig(bearbeiter == null ? "Nutzer anlegen" : bearbeiterName(), "me-name"));
        g.setAlignment(Pos.CENTER_LEFT);
        bearbeiterKnopf.setGraphic(g);
        bearbeiterKnopf.setAccessibleText("Bearbeiterin: " + bearbeiterName() + ". Wechseln");
    }

    Sachbearbeiter aktuellerBearbeiter() {
        return bearbeiter;
    }

    String bearbeiterName() {
        return bearbeiter == null ? "unbekannt" : bearbeiter.getVorname() + " " + bearbeiter.getNachname();
    }

    /** Dialog mit allen Nutzern; ein Klick wählt die Bearbeiterin für die nächsten Meldungen. */
    private void bearbeiterWaehlen() {
        List<Sachbearbeiter> liste;
        try {
            liste = service.sachbearbeiterUebersicht();
        } catch (Exception e) {
            fehler(e);
            return;
        }
        VBox zeilen = new VBox(4);
        if (liste.isEmpty()) {
            zeilen.getChildren().add(UiKit.text("Es ist noch kein Nutzer angelegt. Name und Telefonnummer der Bearbeiterin stehen in jeder Meldung.", "modal-text"));
        } else {
            zeilen.getChildren().add(UiKit.text("Im fertigen Programm wird die Person am Windows-Konto erkannt. Hier zum Ausprobieren:", "modal-text"));
        }
        for (Sachbearbeiter s : liste) {
            boolean aktiv = bearbeiter != null && s.getId() == bearbeiter.getId();
            VBox texte = new VBox(0, UiKit.einzeilig(s.getVorname() + " " + s.getNachname(), "prow-titel"),
                    UiKit.einzeilig(s.getTelefonnummer() == null ? "" : "Tel. " + s.getTelefonnummer(), "prow-sub"));
            HBox.setHgrow(texte, Priority.ALWAYS);
            HBox z = new HBox(11, UiKit.avatar(s.getVorname(), s.getNachname(), aktiv), texte);
            if (aktiv) z.getChildren().add(UiKit.icon("check", 18));
            z.setAlignment(Pos.CENTER_LEFT);
            z.getStyleClass().add("prow");
            z.setStyle("-fx-background-radius: 9; -fx-border-color: transparent;");
            if (aktiv) z.getStyleClass().add("gewaehlt");
            UiKit.alsKnopf(z, s.getVorname() + " " + s.getNachname(), () -> {
                bearbeiter = s;
                zeichneBearbeiterKnopf();
                schliesseDialog();
                toast("Angemeldet als " + bearbeiterName());
                if ("start".equals(seite)) zeige("start");
            });
            zeilen.getChildren().add(z);
        }
        dialog("user", "info", "Bearbeiterin wechseln", zeilen, List.of(
                new Aktion("Schließen", "", null),
                new Aktion(liste.isEmpty() ? "Nutzer anlegen" : "Nutzer verwalten", "btn-primary", () -> zeige("einst-nutzer"))));
    }

    // ------------------------------------------------------------------
    // Navigation
    // ------------------------------------------------------------------

    void zeige(String id) {
        zeige(id, null);
    }

    /**
     * Zeigt eine Seite; param ist z. B. die ID eines Mitarbeiters für "bearbeiten".
     * Geht beim Aufbau etwas schief, erscheint eine Fehlerseite statt eines leeren Fensters.
     */
    void zeige(String id, Integer param) {
        seite = SEITEN.containsKey(id) ? id : "start";
        seitenParameter = param;
        Node n;
        try {
            n = baueSeite(seite, param);
        } catch (Exception e) {
            protokolliere(e);
            n = fehlerSeite(e);
        }
        inhalt.getChildren().setAll(n);
        Anim.seiteEin(n);
    }

    void zurueck() {
        String eltern = SEITEN.get(seite);
        zeige(eltern == null || eltern.isEmpty() ? "start" : eltern);
    }

    String aktuelleSeite() {
        return seite;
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

    private Node fehlerSeite(Exception e) {
        Button nochmal = UiKit.knopfMitIcon("refresh", "Erneut versuchen", "btn-primary");
        nochmal.setOnAction(ev -> zeige(seite, seitenParameter));
        Button start = UiKit.knopf("Zur Startseite");
        start.setOnAction(ev -> zeige("start"));
        return UiKit.seite(780,
                UiKit.seitenKopf(this::zurueck, "Diese Seite konnte nicht geladen werden", null, null),
                UiKit.hinweis("err", kurz(e), "Die vollständige Fehlermeldung steht in " + FEHLERPROTOKOLL.toAbsolutePath() + "."),
                new HBox(10, nochmal, start));
    }

    // ------------------------------------------------------------------
    // Startseite
    // ------------------------------------------------------------------

    private Node start() throws SQLException {
        Button einst = UiKit.knopfMitIcon("settings", "Einstellungen");
        einst.setOnAction(e -> zeige("einst"));
        HBox oben = new HBox(einst);

        VBox gruss = new VBox(4, UiKit.einzeilig("Guten Tag" + (bearbeiter != null ? ", " + bearbeiter.getVorname() : ""), "h1-start"),
                UiKit.text("Was möchten Sie tun?", "lead"));
        gruss.setPadding(new Insets(8, 0, 0, 0));

        List<Meldung> alle = meldungRepo.findAll();
        long offen = alle.stream().filter(m -> !(m instanceof Gesundmeldung)).count();
        String stand = offen == 0 ? "Im Moment ist niemand krankgemeldet."
                : UiKit.anzahl(offen, "Person", "Personen") + " krankgemeldet";

        VBox seiteInhalt = new VBox(18, oben, gruss);
        if (bearbeiter == null) {
            Button anlegen = UiKit.knopfMitIcon("plus", "Nutzer anlegen", "btn-sm");
            anlegen.setOnAction(e -> zeige("einst-nutzer"));
            HBox h = UiKit.hinweis("warn", "Es ist noch kein Nutzer angelegt.",
                    "Name und Telefonnummer der Bearbeiterin stehen in jeder Meldung.");
            h.getChildren().add(anlegen);
            seiteInhalt.getChildren().add(h);
        }
        seiteInhalt.getChildren().add(UiKit.menuListe(
                UiKit.menuZeile("k", "thermo", "Krankmeldung", "Jemand hat sich krankgemeldet, ohne oder mit Attest.", () -> zeige("krank"), true),
                UiKit.menuZeile("g", "heart", "Gesundmeldung", "Jemand ist wieder da.", () -> zeige("gesund"), true),
                UiKit.menuZeile("s", "users", "Stammdaten", "Mitarbeiter und Dezernat anlegen, bearbeiten, ansehen.", () -> zeige("stamm"), true),
                UiKit.menuZeile("v", "list", "Aktuelle Meldungen", stand, () -> zeige("meldungen"), true)));
        return UiKit.rahmen(seiteInhalt, 680);
    }

    // ------------------------------------------------------------------
    // Arbeit im Hintergrund
    // ------------------------------------------------------------------

    /**
     * Führt arbeit außerhalb des JavaFX-Threads aus. Danach läuft danach (bzw. beiFehler) wieder im
     * JavaFX-Thread und darf die Oberfläche ändern.
     */
    <T> void imHintergrund(Callable<T> arbeit, Consumer<T> danach, Consumer<Throwable> beiFehler) {
        hintergrund.submit(() -> {
            try {
                T ergebnis = arbeit.call();
                Platform.runLater(() -> danach.accept(ergebnis));
            } catch (Throwable e) {
                Platform.runLater(() -> beiFehler.accept(e));
            }
        });
    }

    // ------------------------------------------------------------------
    // Kurze Meldungen (unten in der Mitte)
    // ------------------------------------------------------------------

    void toast(String text) {
        toast(text, "ok");
    }

    /** Kurze Meldung, die nach gut drei Sekunden von selbst verschwindet; art = ok, warn oder err. */
    void toast(String text, String art) {
        Label l = UiKit.text(text);
        l.setMaxWidth(640);
        HBox t = new HBox(10, UiKit.icon("ok".equals(art) ? "check" : "warn".equals(art) ? "warn" : "x", 18), l);
        t.setAlignment(Pos.CENTER_LEFT);
        t.setMaxWidth(Region.USE_PREF_SIZE);
        t.getStyleClass().addAll("toast", "toast-" + art);
        toasts.getChildren().add(t);
        Anim.einblenden(t, 0, 8, Anim.D200, Duration.ZERO);
        PauseTransition warten = new PauseTransition(Duration.seconds("err".equals(art) ? 6 : 3.2));
        warten.setOnFinished(e -> Anim.ausblenden(t, 6, () -> toasts.getChildren().remove(t)));
        warten.play();
    }

    // ------------------------------------------------------------------
    // Fehler
    // ------------------------------------------------------------------

    /** Zeigt einen Fehler als Meldung und schreibt ihn ins Fehlerprotokoll. */
    void fehler(Throwable e) {
        protokolliere(e);
        toast("Fehler: " + kurz(e), "err");
    }

    static String kurz(Throwable e) {
        String m = e.getMessage();
        return m == null || m.isBlank() ? e.getClass().getSimpleName() : m;
    }

    /** Hängt den Fehler mit Zeitpunkt und Fehlerspur an data/fehler.log an (und gibt ihn auf der Konsole aus). */
    static void protokolliere(Throwable e) {
        e.printStackTrace();
        try {
            StringWriter sw = new StringWriter();
            sw.write("==== " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) + " ====\n");
            e.printStackTrace(new PrintWriter(sw));
            sw.write("\n");
            Files.createDirectories(FEHLERPROTOKOLL.toAbsolutePath().getParent());
            Files.writeString(FEHLERPROTOKOLL, sw.toString(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException | RuntimeException nichtSchreibbar) {
            // Das Protokoll ist nur eine Hilfe – wenn es nicht schreibbar ist, läuft das Programm trotzdem weiter
        }
    }

    // ------------------------------------------------------------------
    // Dialoge (liegen über der Seite, kein eigenes Fenster)
    // ------------------------------------------------------------------

    /** Ein Knopf in einem Dialog. beiKlick darf null sein (dann schließt der Knopf nur). */
    record Aktion(String text, String klasse, Runnable beiKlick) {
    }

    /**
     * Zeigt einen Dialog über der Seite.
     * Esc oder ein Klick neben den Dialog schließt ihn; Tab bleibt innerhalb des Dialogs.
     *
     * @param icon      Name des Icons im runden Feld links oben
     * @param iconArt   warn, frage oder info (Farbe des Icons)
     * @param aktionen  Knöpfe von links nach rechts; der erste bekommt den Fokus
     */
    void dialog(String icon, String iconArt, String titel, Node inhaltDialog, List<Aktion> aktionen) {
        schliesseDialog();
        Node fokusVorher = scene.getFocusOwner();

        StackPane ic = new StackPane(UiKit.icon(icon, 20));
        ic.getStyleClass().addAll("modal-icon", iconArt);
        Label t = UiKit.text(titel, "modal-titel");
        HBox.setHgrow(t, Priority.ALWAYS);
        HBox kopf = new HBox(13, ic, t);
        kopf.setAlignment(Pos.CENTER_LEFT);

        HBox knoepfe = new HBox(10);
        knoepfe.setAlignment(Pos.CENTER_RIGHT);
        knoepfe.setPadding(new Insets(6, 0, 0, 0));
        List<Button> liste = new ArrayList<>();
        for (Aktion a : aktionen) {
            Button b = UiKit.knopf(a.text());
            if (a.klasse() != null && !a.klasse().isEmpty()) b.getStyleClass().add(a.klasse());
            b.setOnAction(e -> {
                schliesseDialog();
                if (a.beiKlick() != null) a.beiKlick().run();
            });
            liste.add(b);
            knoepfe.getChildren().add(b);
        }

        VBox karte = new VBox(14, kopf, inhaltDialog, knoepfe);
        karte.getStyleClass().add("modal");
        karte.setMaxWidth(520);
        karte.setMaxHeight(Region.USE_PREF_SIZE);

        StackPane scrim = new StackPane(karte);
        scrim.getStyleClass().add("scrim");
        scrim.setPadding(new Insets(20));
        scrim.setOnMouseClicked(e -> {
            if (e.getTarget() == scrim) schliesseDialog();
        });
        scrim.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                schliesseDialog();
            } else if (e.getCode() == KeyCode.TAB) {
                // Tab bleibt im Dialog: von einem Element zum nächsten und am Ende wieder zum ersten
                e.consume();
                List<Node> ziele = new ArrayList<>();
                sammleFokusierbare(karte, ziele);
                if (ziele.isEmpty()) return;
                int i = ziele.indexOf(scene.getFocusOwner());
                int n = ziele.size();
                ziele.get(((i + (e.isShiftDown() ? -1 : 1)) % n + n) % n).requestFocus();
            } else if (e.getCode() == KeyCode.ENTER && scene.getFocusOwner() instanceof Button b && liste.contains(b)) {
                e.consume();
                b.fire();
            }
        });

        dialogSchliessen = () -> {
            dialogSchliessen = null;
            scrim.setMouseTransparent(true);
            Anim.ausblenden(scrim, 0, () -> dialogEbene.getChildren().remove(scrim));
            // Fokus dorthin zurück, wo er vor dem Dialog war (falls es das Element noch gibt)
            if (fokusVorher != null && fokusVorher.getScene() == scene) fokusVorher.requestFocus();
        };

        dialogEbene.getChildren().add(scrim);
        Anim.deckkraftEin(scrim, Anim.D150);
        Anim.pop(karte);
        if (!liste.isEmpty()) Platform.runLater(() -> liste.get(0).requestFocus());
    }

    void schliesseDialog() {
        if (dialogSchliessen != null) dialogSchliessen.run();
    }

    private static void sammleFokusierbare(Node n, List<Node> ziel) {
        if (n.isFocusTraversable() && !n.isDisabled() && n.isVisible()) ziel.add(n);
        if (n instanceof Parent p) {
            for (Node kind : p.getChildrenUnmodifiable()) sammleFokusierbare(kind, ziel);
        }
    }

    /**
     * Rückfrage vor einer Aktion, die sich nicht rückgängig machen lässt (z. B. Löschen).
     * Der Fokus liegt auf "Abbrechen", damit ein versehentliches Enter nichts löscht.
     */
    void bestaetigen(String titel, String text, String okText, Runnable beiOk) {
        dialog("warn", "frage", titel, UiKit.text(text, "modal-text"), List.of(
                new Aktion("Abbrechen", "", null),
                new Aktion(okText, "btn-primary", beiOk)));
    }

    /**
     * Meldung für alles, was in der Logik noch nicht implementiert ist (z. B. PDF erzeugen, Outlook öffnen).
     * So sieht man beim Testen sofort, was noch fehlt.
     */
    void nochNichtFertig(String was) {
        dialog("warn", "warn", "Noch nicht fertig",
                UiKit.text(was + " ist noch nicht implementiert.", "modal-text"),
                List.of(new Aktion("Verstanden", "btn-primary", null)));
    }

    /** Knopf für eine Funktion, die es noch nicht gibt: klickbar, zeigt dann nochNichtFertig(). */
    Button knopfNochNichtFertig(String icon, String text, String was, String... klassen) {
        Button b = UiKit.knopfMitIcon(icon, text, klassen);
        b.setOnAction(e -> nochNichtFertig(was));
        return b;
    }
}
