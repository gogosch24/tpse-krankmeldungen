package ui;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.TranslateTransition;
import javafx.scene.Node;
import javafx.util.Duration;

import java.util.List;

/**
 * Alle Bewegungen der Oberfläche an einer Stelle.
 *
 * Regeln:
 * - nur vier Dauern (100 / 150 / 200 / 300 ms), damit sich alles gleich anfühlt
 * - Einblenden bremst ab (AUS), Ausblenden beschleunigt (EIN) und ist etwas kürzer
 * - bewegt werden nur Deckkraft und Position/Größe per Transform – nie das Layout
 * - jede Animation beantwortet eine Aktion der Nutzerin (Seite gewechselt, Schritt weiter, Dialog geöffnet)
 *
 * Abschalten (z. B. für automatische Tests): Programm mit -Danimationen=aus starten.
 */
final class Anim {

    private Anim() {
    }

    static boolean aktiv = !"aus".equalsIgnoreCase(System.getProperty("animationen", "an"));

    static final Duration D100 = Duration.millis(100);
    static final Duration D150 = Duration.millis(150);
    static final Duration D200 = Duration.millis(200);
    static final Duration D300 = Duration.millis(300);

    /** Abbremsen – für alles, was erscheint. */
    static final Interpolator AUS = Interpolator.SPLINE(0.16, 1, 0.3, 1);
    /** Beschleunigen – für alles, was verschwindet. */
    static final Interpolator EIN = Interpolator.SPLINE(0.7, 0, 0.84, 0);

    /**
     * Blendet einen Knoten ein und schiebt ihn dabei um (dx, dy) Pixel an seinen Platz.
     * Der Endzustand (sichtbar, unverschoben) wird am Schluss ausdrücklich gesetzt.
     */
    static void einblenden(Node n, double dx, double dy, Duration dauer, Duration verzoegerung) {
        if (!aktiv) {
            fertig(n);
            return;
        }
        n.setOpacity(0);
        n.setTranslateX(dx);
        n.setTranslateY(dy);

        FadeTransition f = new FadeTransition(dauer, n);
        f.setToValue(1);
        f.setInterpolator(AUS);
        TranslateTransition t = new TranslateTransition(dauer, n);
        t.setToX(0);
        t.setToY(0);
        t.setInterpolator(AUS);

        ParallelTransition p = new ParallelTransition(f, t);
        p.setDelay(verzoegerung);
        p.setOnFinished(e -> fertig(n));
        p.play();
    }

    private static void fertig(Node n) {
        n.setOpacity(1);
        n.setTranslateX(0);
        n.setTranslateY(0);
    }

    /** Neue Seite: kurz einblenden, 8 px von unten. */
    static void seiteEin(Node n) {
        einblenden(n, 0, 8, D200, Duration.ZERO);
    }

    /** Schritt im Assistenten: kommt von rechts (weiter) oder von links (zurück). */
    static void schrittEin(Node n, boolean vorwaerts) {
        einblenden(n, vorwaerts ? 16 : -16, 0, D200, Duration.ZERO);
    }

    /**
     * Mehrere Elemente kurz nacheinander einblenden (z. B. die Zeilen eines Menüs).
     * Höchstens 30 ms Abstand und insgesamt höchstens 200 ms Verzögerung – sonst wirkt es träge.
     */
    static void gestaffelt(List<? extends Node> knoten) {
        if (knoten.isEmpty()) return;
        double schritt = Math.min(30, 200.0 / knoten.size());
        for (int i = 0; i < knoten.size(); i++) {
            einblenden(knoten.get(i), 0, 8, D200, Duration.millis(i * schritt));
        }
    }

    /** Dialog oder Meldung erscheint: einblenden und minimal vergrößern (0,98 → 1). */
    static void pop(Node n) {
        if (!aktiv) {
            n.setOpacity(1);
            n.setScaleX(1);
            n.setScaleY(1);
            return;
        }
        n.setOpacity(0);
        n.setScaleX(0.98);
        n.setScaleY(0.98);
        FadeTransition f = new FadeTransition(D200, n);
        f.setToValue(1);
        f.setInterpolator(AUS);
        ScaleTransition s = new ScaleTransition(D200, n);
        s.setToX(1);
        s.setToY(1);
        s.setInterpolator(AUS);
        new ParallelTransition(f, s).play();
    }

    /** Blendet nur die Deckkraft ein (z. B. der abgedunkelte Hintergrund hinter einem Dialog). */
    static void deckkraftEin(Node n, Duration dauer) {
        if (!aktiv) {
            n.setOpacity(1);
            return;
        }
        n.setOpacity(0);
        FadeTransition f = new FadeTransition(dauer, n);
        f.setToValue(1);
        f.setInterpolator(AUS);
        f.play();
    }

    /** Blendet aus (etwas schneller als das Einblenden) und ruft danach die Aktion auf, z. B. Entfernen. */
    static void ausblenden(Node n, double dy, Runnable danach) {
        if (!aktiv) {
            danach.run();
            return;
        }
        FadeTransition f = new FadeTransition(D150, n);
        f.setToValue(0);
        f.setInterpolator(EIN);
        TranslateTransition t = new TranslateTransition(D150, n);
        t.setToY(dy);
        t.setInterpolator(EIN);
        ParallelTransition p = new ParallelTransition(f, t);
        p.setOnFinished(e -> danach.run());
        p.play();
    }

    /**
     * Rückmeldung beim Überfahren einer Kachel: Die Kachel hebt sich 2 px, der Pfeil rückt 4 px nach rechts.
     * Beim Verlassen geht beides zurück. Laufende Bewegungen werden dabei sauber abgelöst.
     */
    static void hover(Node kachel, Node pfeil) {
        TranslateTransition heben = new TranslateTransition(D150, kachel);
        heben.setInterpolator(AUS);
        TranslateTransition schieben = pfeil == null ? null : new TranslateTransition(D150, pfeil);
        if (schieben != null) schieben.setInterpolator(AUS);

        kachel.hoverProperty().addListener((obs, alt, drauf) -> {
            if (!aktiv) return;
            bewege(heben, 0, drauf ? -2 : 0);
            if (schieben != null) bewege(schieben, drauf ? 4 : 0, 0);
        });
    }

    private static void bewege(TranslateTransition t, double x, double y) {
        t.stop();
        t.setToX(x);
        t.setToY(y);
        t.playFromStart();
    }

    /** true, solange eine Animation läuft – wird nur in Tests gebraucht. */
    static boolean laeuft(Animation a) {
        return a != null && a.getStatus() == Animation.Status.RUNNING;
    }
}
