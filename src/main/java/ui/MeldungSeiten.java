package ui;

import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;
import model.*;
import service.StammdatenService;

import java.io.File;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * 1.1 Krankmeldung, 1.2 Gesundmeldung, ② Prüfen & senden und 1.4 Aktuelle Meldungen.
 * Speichert Krankheitsdaten über MitarbeiterRepository.update() und die Meldung über MeldungRepository.
 * PDF und E-Mail gibt es noch nicht – diese Knöpfe zeigen "Noch nicht fertig".
 */
final class MeldungSeiten {

    private final KrankmeldungApp app;

    MeldungSeiten(KrankmeldungApp app) {
        this.app = app;
    }

    Node krankmeldung() {
        return new Assistent(false).wurzel();
    }

    Node gesundmeldung() {
        return new Assistent(true).wurzel();
    }

    // ==================================================================
    // 1.4 Aktuelle Meldungen
    // ==================================================================

    Node aktuelleMeldungen() throws SQLException {
        List<Meldung> alle = new ArrayList<>(app.meldungRepo.findAll());
        alle.sort(Comparator.comparing((Meldung m) -> m instanceof Gesundmeldung));
        long offen = alle.stream().filter(m -> !(m instanceof Gesundmeldung)).count();

        VBox liste = new VBox();
        liste.getStyleClass().addAll("card", "card-flach");
        if (alle.isEmpty()) {
            StackPane leer = new StackPane(UiKit.muted("Im Moment gibt es keine Meldungen."));
            leer.setStyle("-fx-padding: 40;");
            liste.getChildren().add(leer);
        }
        int nr = 1;
        for (Meldung m : alle) {
            Mitarbeiter ma = m.getMitarbeiter();
            Label av = new Label(UiKit.initialen(ma.getVorname(), ma.getNachname()));
            av.getStyleClass().add("avatar");
            VBox wer = new VBox(0, UiKit.label(ma.getNachname() + ", " + ma.getVorname(), "name"), UiKit.muted(unterzeile(m)));
            HBox.setHgrow(wer, Priority.ALWAYS);
            String[] st = status(m);
            Label sb = UiKit.einzeilig("zuletzt " + String.join(", ", m.getSachbearbeiter()), "muted");
            Button loeschen = new Button();
            loeschen.setGraphic(UiKit.icon("trash"));
            loeschen.getStyleClass().addAll("btn", "btn-ghost", "btn-sm", "btn-danger");
            loeschen.setTooltip(new Tooltip("Meldung löschen (Krankheitsdaten werden zurückgesetzt)"));
            loeschen.setOnAction(e -> {
                if (!app.bestaetigen("Meldung löschen?", "Die Meldung für " + ma.getVorname() + " " + ma.getNachname()
                        + " wird gelöscht und die Krankheitsdaten zurückgesetzt (MeldungRepository.deleteByMitarbeiterId).", "Löschen")) return;
                try {
                    app.meldungRepo.deleteByMitarbeiterId(ma.getId());
                    app.toast("Meldung gelöscht", "warn");
                    app.zeige("meldungen");
                } catch (SQLException ex) {
                    app.fehler(ex);
                }
            });
            HBox zeile = new HBox(14, UiKit.einzeilig("Meldung " + nr++, "mono", "muted"), av, wer, UiKit.badge(st[1], st[0]), sb, loeschen);
            zeile.getStyleClass().add("mzeile");
            zeile.setAlignment(Pos.CENTER_LEFT);
            liste.getChildren().add(zeile);
        }
        HBox fuss = new HBox(9, UiKit.icon("info"), UiKit.muted("Nur zur Übersicht. Eine Gesundmeldung oder ein nachgereichtes Attest erfassen Sie über die Startseite."));
        fuss.setStyle("-fx-padding: 11 18;");
        fuss.setAlignment(Pos.CENTER_LEFT);
        liste.getChildren().add(fuss);

        return UiKit.seite(1000,
                UiKit.seitenKopf(app::zurueck, "Aktuelle Meldungen", app.nummer("meldungen"),
                        "Laufende Krankmeldungen und zuletzt abgeschlossene Vorgänge.", UiKit.badge(offen + " offen", null)),
                liste);
    }

    private static String unterzeile(Meldung m) {
        Mitarbeiter ma = m.getMitarbeiter();
        if (m instanceof Gesundmeldung) return "Gesund gemeldet · zurück am " + (ma.getTagWiederaufnahme() == null ? "–" : UiKit.datumWt(ma.getTagWiederaufnahme().toLocalDate()));
        if (m instanceof mitAttest) return "Mit Attest · " + UiKit.datum(ma.getArbeitsunfaehigMitAuVon()) + " bis " + UiKit.datum(ma.getArbeitsunfaehigMitAuBis());
        return "Ohne Attest · seit " + UiKit.datumWt(ma.getArbeitsunfaehigOhneAuVon());
    }

    /** {Badge-Farbe, Text} */
    private static String[] status(Meldung m) {
        if (m instanceof Gesundmeldung) return new String[]{"green", "Abgeschlossen"};
        if (m instanceof mitAttest) return new String[]{"blue", "Wartet auf Gesundmeldung"};
        LocalDate von = m.getMitarbeiter().getArbeitsunfaehigOhneAuVon();
        long tag = von == null ? 0 : ChronoUnit.DAYS.between(von, LocalDate.now()) + 1;
        return tag > 3 ? new String[]{"red", "Attest nötig · Tag " + tag} : new String[]{"blue", "Wartet auf Gesundmeldung · Tag " + Math.max(tag, 1) + " von 3"};
    }

    // ==================================================================
    // Assistent für Krank- und Gesundmeldung
    // ==================================================================

    private final class Assistent {
        private final boolean gesund;
        private final VBox seite = new VBox(18);
        private String schritt = "mit";

        private Mitarbeiter ma;          // vollständig geladen (inkl. Krankheitsdaten)
        private Meldung vorhanden;       // bestehende Meldung dieses Mitarbeiters oder null
        private Boolean mitAttest;       // gewählte Art (null = noch nicht gewählt)
        private boolean elektronisch = true; // Attesttyp: true = eAU über elektronisches Meldeverfahren
        private Path attestDatei;
        private String formular;         // kg / km / gm – welches PDF entstehen würde

        Assistent(boolean gesund) {
            this.gesund = gesund;
        }

        Node wurzel() {
            zeichne();
            return UiKit.rahmen(seite, 1000);
        }

        private List<String> schritte() {
            List<String> s = new ArrayList<>();
            s.add("mit");
            if (gesund) {
                s.add("zeit");
                s.add("check");
            } else {
                s.add("art");
                if (Boolean.TRUE.equals(mitAttest)) s.add("weg");
                s.add("zeit");
                if (!Boolean.FALSE.equals(mitAttest)) s.add("check");
            }
            return s;
        }

        private String titel() {
            if (gesund) return "Gesundmeldung";
            if (mitAttest == null || schritt.equals("mit") || schritt.equals("art")) return "Krankmeldung";
            return mitAttest ? "Krankmeldung mit Attest" : "Krankmeldung ohne Attest";
        }

        private String nummer() {
            switch (schritt) {
                case "mit": return gesund ? "1.2" : "1.1";
                case "art": return "1.1";
                case "weg": return "1.1.2.1";
                case "zeit": return gesund ? "1.2.1" : (Boolean.TRUE.equals(mitAttest) ? "1.1.2.2" : "1.1.1");
                default: return "②";
            }
        }

        private void gehe(String s) {
            schritt = s;
            zeichne();
        }

        private void zeichne() {
            seite.getChildren().clear();
            List<String> sl = schritte();
            int idx = sl.indexOf(schritt);
            Runnable zurueck = () -> {
                if (idx > 0 && !schritt.equals("check")) gehe(sl.get(idx - 1));
                else app.zeige("start");
            };
            Button abbrechen = UiKit.knopfMitIcon("x", "Abbrechen", "btn-ghost", "btn-sm");
            abbrechen.setOnAction(e -> app.zeige("start"));
            String wer = ma != null && !schritt.equals("mit") ? ma.getNachname() + ", " + ma.getVorname() : null;
            seite.getChildren().addAll(UiKit.seitenKopf(zurueck, titel(), nummer(), wer, schritt.equals("check") ? null : abbrechen), stepper(sl, idx));
            try {
                switch (schritt) {
                    case "mit": schrittMitarbeiter(); break;
                    case "art": schrittArt(); break;
                    case "weg": schrittBescheinigung(); break;
                    case "zeit": schrittAngaben(); break;
                    default: schrittPruefen();
                }
            } catch (SQLException e) {
                seite.getChildren().add(UiKit.hinweis("err", "Datenbankfehler: " + e.getMessage()));
            }
        }

        private Node stepper(List<String> sl, int idx) {
            Map<String, String> namen = Map.of("mit", "Mitarbeiter", "art", "Attest?", "weg", "Bescheinigung", "zeit", "Angaben", "check", "Prüfen & senden");
            HBox h = new HBox();
            h.getStyleClass().add("stepper");
            h.setAlignment(Pos.CENTER_LEFT);
            for (int i = 0; i < sl.size(); i++) {
                if (i > 0) {
                    Region linie = new Region();
                    linie.getStyleClass().add("step-linie");
                    h.getChildren().add(linie);
                }
                Label l = new Label((i < idx ? "✓ " : (i + 1) + "  ") + namen.get(sl.get(i)));
                l.getStyleClass().add("step");
                if (i == idx) l.getStyleClass().add("step-on");
                if (i < idx) l.getStyleClass().add("step-done");
                h.getChildren().add(l);
            }
            return h;
        }

        private HBox fuss(Node... rechts) {
            HBox f = new HBox(10);
            f.getStyleClass().add("fuss");
            f.getChildren().add(UiKit.spacer());
            f.getChildren().addAll(rechts);
            return f;
        }

        // ---------------- Schritt: Mitarbeiter wählen (1.1 / 1.2) ----------------

        private void schrittMitarbeiter() throws SQLException {
            Map<Integer, Meldung> meldungen = new HashMap<>();
            for (Meldung m : app.meldungRepo.findAll()) meldungen.put(m.getMitarbeiter().getId(), m);

            List<Mitarbeiter> optionen = new ArrayList<>();
            if (gesund) {
                for (Meldung m : meldungen.values()) if (!(m instanceof Gesundmeldung)) optionen.add(m.getMitarbeiter());
                optionen.sort(Comparator.comparing(Mitarbeiter::getNachname, String.CASE_INSENSITIVE_ORDER));
            } else {
                optionen.addAll(app.service.mitarbeiterUebersicht());
            }

            VBox mitte = new VBox(16);
            mitte.setMaxWidth(640);
            mitte.getChildren().addAll(UiKit.label(gesund ? "Wer ist wieder gesund?" : "Wer ist krank?", "frage"),
                    UiKit.muted(gesund ? "Zur Auswahl stehen nur Personen, die aktuell krankgemeldet sind." : "Die Stammdaten werden automatisch ins Formular übernommen."));

            if (optionen.isEmpty()) {
                mitte.getChildren().add(UiKit.karte(UiKit.muted(gesund ? "Im Moment ist niemand krankgemeldet." : "Es sind noch keine Mitarbeiter angelegt (Stammdaten › Mitarbeiter).")));
                seite.getChildren().add(mitte);
                return;
            }

            ComboBox<Mitarbeiter> cb = new ComboBox<>(FXCollections.observableArrayList(optionen));
            cb.setPromptText("Mitarbeiter auswählen");
            cb.setMaxWidth(Double.MAX_VALUE);
            cb.setConverter(new StringConverter<Mitarbeiter>() {
                @Override
                public String toString(Mitarbeiter m) {
                    if (m == null) return "";
                    Meldung x = meldungen.get(m.getId());
                    return StammdatenService.anzeigename(m) + (!gesund && x != null && !(x instanceof Gesundmeldung) ? "  · krankgemeldet" : "");
                }

                @Override
                public Mitarbeiter fromString(String s) {
                    return null;
                }
            });
            VBox details = new VBox();
            Button weiter = UiKit.knopfMitIcon("arrow", "Weiter", "btn-primary");
            weiter.setContentDisplay(ContentDisplay.RIGHT);
            weiter.setDisable(ma == null);
            weiter.setOnAction(e -> {
                if (gesund) {
                    formular = ma.getArbeitsunfaehigMitAuVon() != null ? "gm" : "kg";
                    gehe("zeit");
                } else gehe("art");
            });

            Runnable zeigeDetails = () -> {
                details.getChildren().clear();
                if (ma == null) return;
                try {
                    List<PD_Mitarbeiter> empf = app.service.zustaendigeFuer(ma);
                    String an = empf.isEmpty() ? "niemand zuständig – bitte unter Stammdaten › Dezernat eintragen" : namen(empf);
                    VBox k = UiKit.karte(UiKit.kv(new String[][]{
                            {"Personalnummer", String.valueOf(ma.getPersonalnummer())},
                            {"Kostenstelle", String.valueOf(ma.getKostenstelle())},
                            {"Status", StammdatenSeiten.statusText(ma)},
                            {"Meldung geht an", an},
                            ma.getWeitereArbeitgeberEmails().isEmpty() ? null : new String[]{"In CC", String.join("; ", ma.getWeitereArbeitgeberEmails())},
                            gesund ? new String[]{"Krank seit", UiKit.datumWt(ersterTag(ma))} : null}));
                    if (!gesund && vorhanden != null && !(vorhanden instanceof Gesundmeldung)) {
                        k.getChildren().add(UiKit.hinweis("info", ma.getVorname() + " ist bereits krankgemeldet"
                                + (vorhanden instanceof mitAttest ? " (mit Attest). Im nächsten Schritt können Sie eine Verlängerung erfassen."
                                : " (ohne Attest). Im nächsten Schritt können Sie ein Attest nachtragen.")));
                    }
                    details.getChildren().add(k);
                } catch (SQLException ex) {
                    app.fehler(ex);
                }
            };

            cb.setOnAction(e -> {
                Mitarbeiter gewaehlt = cb.getValue();
                if (gewaehlt == null) return;
                try {
                    ma = app.mitarbeiterRepo.findById(gewaehlt.getId()); // vollständig, inkl. Krankheitsdaten
                    vorhanden = meldungen.get(gewaehlt.getId());
                    mitAttest = null;
                    weiter.setDisable(false);
                    zeigeDetails.run();
                } catch (SQLException ex) {
                    app.fehler(ex);
                }
            });
            if (ma != null) {
                for (Mitarbeiter m : optionen) if (m.getId() == ma.getId()) cb.setValue(m);
            }

            mitte.getChildren().addAll(UiKit.feld("Mitarbeiter", cb, null), details);
            seite.getChildren().addAll(mitte, fuss(UiKit.muted("Niemand kann sich selbst krank- oder gesundmelden."), weiter));
        }

        // ---------------- Schritt: Attest? (1.1) ----------------

        private void schrittArt() {
            boolean offen = vorhanden != null && !(vorhanden instanceof Gesundmeldung);
            String ohneText = offen ? ma.getVorname() + " ist bereits krankgemeldet. Bitte „Mit Attest“ wählen oder die Gesundmeldung erfassen."
                    : "Der Vorgang wird gespeichert. Die Meldung ans Personaldezernat entsteht erst mit der Gesundmeldung.";
            String mitText = !offen ? "Ein Attest liegt vor. Die Meldung geht sofort ans Personaldezernat."
                    : vorhanden instanceof mitAttest ? "Folgebescheinigung: Das bisherige Ende (" + UiKit.datum(ma.getArbeitsunfaehigMitAuBis()) + ") wird verlängert."
                    : "Die bisherigen Tage ohne Attest (seit " + UiKit.datum(ma.getArbeitsunfaehigOhneAuVon()) + ") werden übernommen.";

            Node ohne = auswahlKarte("k", "thermo", "Ohne Attest", "1.1.1", ohneText, offen, () -> {
                mitAttest = false;
                gehe("zeit");
            });
            Node mit = auswahlKarte("s", "cert", "Mit Attest", "1.1.2", mitText, false, () -> {
                mitAttest = true;
                if (vorhanden instanceof mitAttest ma2) { // Verlängerung: Angaben zur Bescheinigung übernehmen
                    elektronisch = !Boolean.FALSE.equals(ma2.getAttesttyp());
                    attestDatei = ma2.getAttestDatei();
                }
                gehe("weg");
            });
            GridPane zwei = UiKit.zweiSpalten(ohne, mit);
            VBox inhalt = new VBox(16, UiKit.label("Liegt ein Attest vor?", "frage"),
                    UiKit.muted("Ohne Attest sind bis zu 3 Kalendertage möglich. Samstag und Sonntag zählen mit."), zwei,
                    UiKit.hinweis("info", "Kind krank? Dann immer „Mit Attest“: Das Attest vom Kinderarzt ist ab dem ersten Tag nötig und wird als Datei beigefügt."));
            if (vorhanden instanceof Gesundmeldung) {
                inhalt.getChildren().add(UiKit.hinweis("warn", "Für " + ma.getVorname() + " ist noch eine abgeschlossene Meldung gespeichert. Sie wird durch die neue ersetzt."));
            }
            seite.getChildren().add(inhalt);
        }

        private Node auswahlKarte(String farbe, String icon, String titel, String nr, String text, boolean gesperrt, Runnable aktion) {
            StackPane ico = new StackPane(UiKit.icon(icon));
            ico.getStyleClass().addAll("mico", "c-" + farbe);
            HBox titelZeile = new HBox(10, UiKit.label(titel, "choice-titel"), UiKit.num(nr));
            titelZeile.setAlignment(Pos.CENTER_LEFT);
            VBox k = new VBox(8, ico, titelZeile, UiKit.label(text, "mtext"));
            k.getStyleClass().addAll("choice", "c-" + farbe);
            if (gesperrt) k.getStyleClass().add("dis");
            k.setCursor(gesperrt ? Cursor.DEFAULT : Cursor.HAND);
            k.setOnMouseClicked(e -> {
                if (gesperrt) app.toast("Nicht auswählbar", "warn");
                else aktion.run();
            });
            return k;
        }

        // ---------------- Schritt: Bescheinigung (1.1.2.1) ----------------

        private void schrittBescheinigung() {
            CheckBox eau = new CheckBox("Übermittlung der Arbeitsunfähigkeitsbescheinigung erfolgt über elektronisches Meldeverfahren");
            eau.setWrapText(true);
            eau.setSelected(elektronisch);
            eau.getStyleClass().add("opt-zeile");
            eau.setOnAction(e -> {
                elektronisch = eau.isSelected();
                zeichne();
            });

            VBox karte = UiKit.karte(eau, UiKit.help("Der Normalfall bei gesetzlich Versicherten (eAU)."));
            if (!elektronisch) {
                Label datei = UiKit.label(attestDatei == null ? "Noch keine Datei" : attestDatei.getFileName().toString(), "kv-val");
                Button waehlen = UiKit.knopfMitIcon("upload", "Datei auswählen", "btn-primary");
                waehlen.setOnAction(e -> {
                    FileChooser fc = new FileChooser();
                    fc.setTitle("Arbeitsunfähigkeitsbescheinigung auswählen");
                    fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF oder Bild", "*.pdf", "*.jpg", "*.jpeg", "*.png"));
                    File f = fc.showOpenDialog(waehlen.getScene().getWindow());
                    if (f != null) {
                        attestDatei = f.toPath();
                        zeichne();
                    }
                });
                Button entfernen = UiKit.knopfMitIcon("trash", "Entfernen", "btn-ghost", "btn-danger", "btn-sm");
                entfernen.setVisible(attestDatei != null);
                entfernen.setOnAction(e -> {
                    attestDatei = null;
                    zeichne();
                });
                HBox upload = new HBox(12, datei, UiKit.spacer(), entfernen, waehlen);
                upload.setAlignment(Pos.CENTER_LEFT);
                upload.getStyleClass().add("frombox");
                karte.getChildren().addAll(
                        UiKit.label("Arbeitsunfähigkeitsbescheinigung ist beigefügt bzw. es erfolgt die Übermittlung an das Personaldezernat "
                                + "direkt durch den/die Beschäftigte/n (Diagnose unkenntlich gemacht).", "flabel"),
                        UiKit.feld("Bescheinigung anfügen", upload, "Die Diagnose vorher unkenntlich machen. Das Personaldezernat braucht nur den Zeitraum."));
            }
            Button weiter = UiKit.knopfMitIcon("arrow", "Weiter", "btn-primary");
            weiter.setContentDisplay(ContentDisplay.RIGHT);
            weiter.setOnAction(e -> gehe("zeit"));
            seite.getChildren().addAll(UiKit.label("Arbeitsunfähigkeitsbescheinigung", "frage"),
                    UiKit.muted("Wie kommt die Bescheinigung von " + ma.getVorname() + " " + ma.getNachname() + " zum Personaldezernat?"),
                    karte, fuss(weiter));
        }

        // ---------------- Schritt: Angaben (1.1.1 / 1.1.2.2 / 1.2.1) ----------------

        private void schrittAngaben() {
            VBox fehler = new VBox(6);
            if (gesund) angabenGesund(fehler);
            else if (Boolean.TRUE.equals(mitAttest)) angabenMitAttest(fehler);
            else angabenOhneAttest(fehler);
        }

        /** Neuer Fall: alte Krankheitsdaten einer früheren, abgeschlossenen Meldung entfernen. */
        private void neuerFallFallsNoetig() {
            if (vorhanden == null || vorhanden instanceof Gesundmeldung) {
                ma.setZuletztGearbeitet(null);
                ma.setTagWiederaufnahme(null);
                ma.setArbeitsunfaehigOhneAuVon(null);
                ma.setArbeitsunfaehigOhneAuBis(null);
                ma.setArbeitsunfaehigMitAuVon(null);
                ma.setArbeitsunfaehigMitAuBis(null);
                ma.setEigenverschulden(false);
                ma.setArbeitsunfall(false);
                ma.setDurchDritteVerursacht(false);
                ma.setBemerkung(null);
            }
        }

        private List<String> sachbearbeiterListe() {
            List<String> l = new ArrayList<>();
            if (vorhanden != null && !(vorhanden instanceof Gesundmeldung) && vorhanden.getSachbearbeiter() != null) l.addAll(vorhanden.getSachbearbeiter());
            String ich = app.bearbeiterName();
            if (!l.contains(ich)) l.add(ich);
            return l;
        }

        private void angabenOhneAttest(VBox fehler) {
            LocalDate heute = LocalDate.now();
            DatePicker zuletzt = UiKit.datumsfeld(UiKit.letzterArbeitstag(heute));
            DatePicker bis = UiKit.datumsfeld(null);
            Label ab = UiKit.label("", "kv-val");
            Runnable aktualisieren = () -> ab.setText(zuletzt.getValue() == null ? "–" : UiKit.datumWt(UiKit.naechsterArbeitstag(zuletzt.getValue())));
            zuletzt.valueProperty().addListener((o, a, n) -> aktualisieren.run());
            aktualisieren.run();
            TextField uhr = UiKit.textfeld("16:00", "");
            uhr.setDisable(true);

            Button speichern = UiKit.knopfMitIcon("check", "Speichern", "btn-primary");
            speichern.setOnAction(e -> {
                List<String> f = new ArrayList<>();
                LocalDate z = zuletzt.getValue();
                if (z == null) f.add("Bitte „Zuletzt gearbeitet am“ angeben.");
                else if (z.isAfter(heute)) f.add("„Zuletzt gearbeitet am“ liegt in der Zukunft.");
                LocalDate von = z == null ? null : UiKit.naechsterArbeitstag(z);
                LocalDate b = bis.getValue();
                if (von != null && b != null) {
                    if (b.isBefore(von)) f.add("„Arbeitsunfähig bis“ liegt vor dem ersten Krankheitstag (" + UiKit.datum(von) + ").");
                    else if (ChronoUnit.DAYS.between(von, b) + 1 > 3) f.add("Mehr als 3 Kalendertage – ab dem 4. Tag ist ein Attest nötig. Bitte „Mit Attest“ wählen.");
                }
                if (!f.isEmpty()) {
                    fehler.getChildren().setAll(UiKit.fehlerListe(f));
                    return;
                }
                try {
                    neuerFallFallsNoetig();
                    ma.setZuletztGearbeitet(z.atTime(16, 0));
                    ma.setArbeitsunfaehigOhneAuVon(von);
                    ma.setArbeitsunfaehigOhneAuBis(b);
                    app.mitarbeiterRepo.update(ma);
                    ohneAttest m = new ohneAttest();
                    m.setMitarbeiter(ma);
                    m.setSachbearbeiter(sachbearbeiterListe());
                    app.meldungRepo.saveOrUpdate(m);
                    app.toast(ma.getVorname() + " " + ma.getNachname() + " ist krankgemeldet");
                    app.zeige("start");
                } catch (SQLException ex) {
                    app.fehler(ex);
                }
            });

            seite.getChildren().addAll(
                    UiKit.hinweis("info", "Der Vorgang wird nur gespeichert. Die Meldung ans Personaldezernat entsteht erst mit der Gesundmeldung."),
                    UiKit.karte(
                            UiKit.zweiSpalten(UiKit.feld("Zuletzt gearbeitet am", zuletzt, null), UiKit.feld("Uhrzeit", uhr, "Ohne Attest immer 16:00 Uhr."),
                                    UiKit.feld("Arbeitsunfähig ab", ab, "Nächster Arbeitstag nach dem letzten Arbeitstag (Feiertage noch nicht berücksichtigt)."),
                                    UiKit.feld("Arbeitsunfähig bis (voraussichtlich)", bis, "Optional. Lässt sich bei der Gesundmeldung noch ändern."))),
                    fehler, fuss(speichern));
        }

        private void angabenMitAttest(VBox fehler) {
            LocalDate heute = LocalDate.now();
            boolean verlaengerung = vorhanden instanceof mitAttest;
            LocalDateTime zg = ma.getZuletztGearbeitet();
            DatePicker zuletzt = UiKit.datumsfeld(zg != null ? zg.toLocalDate() : UiKit.letzterArbeitstag(heute));
            TextField uhr = UiKit.textfeld(zg != null ? zg.toLocalTime().toString() : "16:00", "HH:MM");
            DatePicker ohneVon = UiKit.datumsfeld(ma.getArbeitsunfaehigOhneAuVon());
            DatePicker ohneBis = UiKit.datumsfeld(ma.getArbeitsunfaehigOhneAuBis() != null ? ma.getArbeitsunfaehigOhneAuBis()
                    : ma.getArbeitsunfaehigOhneAuVon() != null ? UiKit.letzterArbeitstag(heute) : null);
            DatePicker mitVon = UiKit.datumsfeld(ma.getArbeitsunfaehigMitAuVon() != null ? ma.getArbeitsunfaehigMitAuVon() : heute);
            DatePicker mitBis = UiKit.datumsfeld(ma.getArbeitsunfaehigMitAuBis());
            ChoiceBox<String> unfall = jaNein(ma.getArbeitsunfall());
            ChoiceBox<String> dritte = jaNein(ma.getDurchDritteVerursacht());
            ChoiceBox<String> eigen = jaNein(ma.getEigenverschulden());
            LocalDate altesEnde = ma.getArbeitsunfaehigMitAuBis();

            Button weiter = UiKit.knopfMitIcon("arrow", "Speichern & weiter", "btn-primary");
            weiter.setContentDisplay(ContentDisplay.RIGHT);
            weiter.setOnAction(e -> {
                List<String> f = new ArrayList<>();
                LocalTime zeit = null;
                try {
                    zeit = LocalTime.parse(uhr.getText().trim());
                } catch (Exception ex) {
                    f.add("Bitte die Uhrzeit im Format HH:MM angeben, z. B. 16:00.");
                }
                if (zuletzt.getValue() == null) f.add("Bitte „Zuletzt gearbeitet am“ angeben.");
                if (mitVon.getValue() == null) f.add("Bitte „Arbeitsunfähig mit AU-B ab“ angeben.");
                if (mitBis.getValue() == null) f.add("Bitte „voraussichtlich bis“ laut Bescheinigung angeben.");
                if (mitVon.getValue() != null && mitBis.getValue() != null && mitBis.getValue().isBefore(mitVon.getValue())) f.add("„bis“ liegt vor „ab“.");
                if ((ohneVon.getValue() == null) != (ohneBis.getValue() == null)) f.add("Zeitraum ohne AU-B: bitte „vom“ und „bis“ angeben oder beide leer lassen.");
                if (verlaengerung && altesEnde != null && mitBis.getValue() != null && !mitBis.getValue().isAfter(altesEnde))
                    f.add("Die Verlängerung muss nach dem bisherigen Ende (" + UiKit.datum(altesEnde) + ") liegen.");
                if (!f.isEmpty()) {
                    fehler.getChildren().setAll(UiKit.fehlerListe(f));
                    return;
                }
                try {
                    neuerFallFallsNoetig();
                    ma.setZuletztGearbeitet(zuletzt.getValue().atTime(zeit));
                    ma.setArbeitsunfaehigOhneAuVon(ohneVon.getValue());
                    ma.setArbeitsunfaehigOhneAuBis(ohneBis.getValue());
                    ma.setArbeitsunfaehigMitAuVon(mitVon.getValue());
                    ma.setArbeitsunfaehigMitAuBis(mitBis.getValue());
                    ma.setArbeitsunfall("Ja".equals(unfall.getValue()));
                    ma.setDurchDritteVerursacht("Ja".equals(dritte.getValue()));
                    ma.setEigenverschulden("Ja".equals(eigen.getValue()));
                    if (verlaengerung) ma.setBemerkung("Verlängerung");
                    app.mitarbeiterRepo.update(ma);

                    mitAttest m = new mitAttest();
                    m.setMitarbeiter(ma);
                    m.setSachbearbeiter(sachbearbeiterListe());
                    m.setAttesttyp(elektronisch);
                    m.setAttestDatei(elektronisch ? null : attestDatei);
                    app.meldungRepo.saveOrUpdate(m);
                    formular = "km";
                    app.toast("Krankmeldung mit Attest gespeichert");
                    gehe("check");
                } catch (SQLException ex) {
                    app.fehler(ex);
                }
            });

            VBox karte = UiKit.karte();
            if (verlaengerung) karte.getChildren().add(UiKit.hinweis("info", "Bisheriges Ende: " + UiKit.datum(altesEnde) + ". Tragen Sie das neue Ende laut Folgebescheinigung ein."));
            if (vorhanden instanceof ohneAttest) karte.getChildren().add(UiKit.hinweis("info", "Der Vorgang wird in eine Krankmeldung mit Attest umgewandelt. Die ersten Krankheitstage ohne Attest bleiben erhalten."));
            karte.getChildren().addAll(
                    UiKit.zweiSpalten(UiKit.feld("Zuletzt gearbeitet am", zuletzt, null), UiKit.feld("Uhrzeit", uhr, null),
                            UiKit.feld("Ohne AU-B vom (optional)", ohneVon, null), UiKit.feld("bis", ohneBis, null),
                            UiKit.feld("Arbeitsunfähig mit AU-B ab", mitVon, null), UiKit.feld("voraussichtlich bis", mitBis, "Laut Bescheinigung.")),
                    frage("Liegt ein Arbeits-/Dienstunfall vor?", unfall),
                    frage("Wurde die Arbeits-/Dienstunfähigkeit durch einen Dritten verursacht?", dritte),
                    frage("Liegt ein Eigenverschulden vor?", eigen));
            seite.getChildren().addAll(karte, fehler, fuss(weiter));
        }

        private void angabenGesund(VBox fehler) {
            boolean mit = "gm".equals(formular);
            LocalDate erster = ersterTag(ma);
            LocalDate vorschlagBis = mit ? ma.getArbeitsunfaehigMitAuBis()
                    : ma.getArbeitsunfaehigOhneAuBis() != null ? ma.getArbeitsunfaehigOhneAuBis() : UiKit.letzterArbeitstag(LocalDate.now());
            if (vorschlagBis != null && erster != null && vorschlagBis.isBefore(erster)) vorschlagBis = erster;
            DatePicker bis = UiKit.datumsfeld(vorschlagBis);
            DatePicker wieder = UiKit.datumsfeld(vorschlagBis == null ? null : UiKit.naechsterArbeitstag(vorschlagBis));
            bis.valueProperty().addListener((o, a, n) -> {
                if (n != null) wieder.setValue(UiKit.naechsterArbeitstag(n));
            });
            TextField bemerkung = UiKit.textfeld(ma.getBemerkung(), "Freitext, optional");
            FlowPane chips = new FlowPane(6, 6);
            for (String c : List.of("Kind krank", "4-Tage-Woche", "Urlaub im Anschluss", "Gleitzeit im Anschluss")) {
                Button chip = new Button(c);
                chip.getStyleClass().add("chip");
                chip.setOnAction(e -> {
                    List<String> teile = new ArrayList<>();
                    for (String t : bemerkung.getText().split("\\s*;\\s*")) if (!t.isBlank()) teile.add(t);
                    if (teile.contains(c)) teile.remove(c);
                    else teile.add(c);
                    bemerkung.setText(String.join("; ", teile));
                });
                chips.getChildren().add(chip);
            }

            String[][] alt = mit ? new String[][]{
                    ma.getArbeitsunfaehigOhneAuVon() == null ? null : new String[]{"Ohne Bescheinigung", UiKit.datum(ma.getArbeitsunfaehigOhneAuVon()) + " – " + UiKit.datum(ma.getArbeitsunfaehigOhneAuBis())},
                    {"Arbeitsunfähig seit", UiKit.datumWt(ma.getArbeitsunfaehigMitAuVon())},
                    {"Laut Bescheinigung bis", UiKit.datumWt(ma.getArbeitsunfaehigMitAuBis())},
                    {"Bescheinigung", vorhanden instanceof mitAttest a && Boolean.FALSE.equals(a.getAttesttyp()) ? "beigefügt bzw. direkt übermittelt" : "elektronisch übermittelt"}}
                    : new String[][]{
                    {"Arbeitsunfähig seit", UiKit.datumWt(ma.getArbeitsunfaehigOhneAuVon())},
                    {"Zuletzt gearbeitet", ma.getZuletztGearbeitet() == null ? "–" : UiKit.datumWt(ma.getZuletztGearbeitet().toLocalDate()) + ", " + ma.getZuletztGearbeitet().toLocalTime() + " Uhr"}};
            VBox frombox = new VBox(10, UiKit.label("Aus der Krankmeldung übernommen · nicht änderbar", "muted"), UiKit.kv(alt));
            frombox.getStyleClass().add("frombox");

            Button weiter = UiKit.knopfMitIcon("arrow", "Speichern & weiter", "btn-primary");
            weiter.setContentDisplay(ContentDisplay.RIGHT);
            weiter.setOnAction(e -> {
                List<String> f = new ArrayList<>();
                LocalDate b = bis.getValue(), w = wieder.getValue();
                if (b == null) f.add("Bitte „Arbeitsunfähig bis“ angeben.");
                if (w == null) f.add("Bitte den Tag der Wiederaufnahme angeben.");
                if (b != null && erster != null && b.isBefore(erster)) f.add("„Arbeitsunfähig bis“ liegt vor dem Krankheitsbeginn (" + UiKit.datum(erster) + ").");
                if (b != null && w != null && !w.isAfter(b)) f.add("Die Wiederaufnahme muss nach dem letzten Krankheitstag liegen.");
                if (!mit && b != null && erster != null && ChronoUnit.DAYS.between(erster, b) + 1 > 3)
                    f.add("Mehr als 3 Kalendertage ohne Attest – bitte zuerst über „Krankmeldung“ ein Attest nachtragen.");
                if (!f.isEmpty()) {
                    fehler.getChildren().setAll(UiKit.fehlerListe(f));
                    return;
                }
                try {
                    // Offene Frage im Team: Bei "mit Attest" überschreibt das tatsächliche Ende hier das Datum
                    // der Bescheinigung – ein eigenes Feld "tatsächlich bis" gibt es im Modell noch nicht.
                    if (mit) ma.setArbeitsunfaehigMitAuBis(b);
                    else ma.setArbeitsunfaehigOhneAuBis(b);
                    ma.setTagWiederaufnahme(w.atStartOfDay());
                    ma.setBemerkung(bemerkung.getText().isBlank() ? null : bemerkung.getText().trim());
                    app.mitarbeiterRepo.update(ma);

                    Gesundmeldung g = new Gesundmeldung();
                    g.setMitarbeiter(ma);
                    g.setSachbearbeiter(sachbearbeiterListe());
                    app.meldungRepo.saveOrUpdate(g);
                    app.toast("Gesundmeldung gespeichert");
                    gehe("check");
                } catch (SQLException ex) {
                    app.fehler(ex);
                }
            });

            seite.getChildren().addAll(UiKit.karte(frombox,
                            UiKit.zweiSpalten(UiKit.feld("Arbeitsunfähig bis", bis, null), UiKit.feld("Tag der Wiederaufnahme", wieder, "Vorgeschlagen: nächster Arbeitstag.")),
                            UiKit.feld("Bemerkung", new VBox(6, bemerkung, chips), null)),
                    fehler, fuss(weiter));
        }

        private ChoiceBox<String> jaNein(Boolean wert) {
            ChoiceBox<String> c = new ChoiceBox<>(FXCollections.observableArrayList("Nein", "Ja"));
            c.setValue(UiKit.jaNein(wert));
            return c;
        }

        private Node frage(String text, Node eingabe) {
            Label l = UiKit.label(text);
            HBox.setHgrow(l, Priority.ALWAYS);
            l.setMaxWidth(Double.MAX_VALUE);
            HBox h = new HBox(12, l, eingabe);
            h.setAlignment(Pos.CENTER_LEFT);
            return h;
        }

        // ---------------- Schritt ②: Prüfen & senden ----------------

        private void schrittPruefen() throws SQLException {
            // Alles frisch aus der Datenbank lesen – so sieht man, was wirklich gespeichert wurde
            Mitarbeiter m = app.mitarbeiterRepo.findById(ma.getId());
            Meldung meldung = app.meldungRepo.findByMitarbeiterId(ma.getId());
            Einstellungen einst = app.einstellungenRepo.load();
            List<PD_Mitarbeiter> empf = app.service.zustaendigeFuer(m);
            PD_Mitarbeiter erster = empf.isEmpty() ? null : empf.get(0);
            Sachbearbeiter ich = app.aktuellerBearbeiter();

            String art = "km".equals(formular) ? "Krankmeldung" : "gm".equals(formular) ? "Gesundmeldung" : "Krank- und Gesundmeldung";
            String formTitel = "km".equals(formular) ? "Krankmeldung mit AU-B" : "gm".equals(formular) ? "Gesundmeldung" : "Krank- und Gesundmeldung ohne AU-B";

            List<String[]> felder = new ArrayList<>(List.of(
                    new String[]{"meldende Stelle", einst.getMeldendeStelle()},
                    new String[]{"Telefonnummer", ich == null ? null : ich.getTelefonnummer()},
                    new String[]{"Frau/Herrn", erster == null ? null : erster.getAnrede()},
                    new String[]{"Name Sachbearbeiter:in", erster == null ? null : erster.getVorname() + " " + erster.getNachname()},
                    new String[]{"Nachname, Vorname", m.getNachname() + ", " + m.getVorname()},
                    new String[]{"Status", StammdatenSeiten.statusText(m)},
                    new String[]{"Kostenstelle/Organisationseinheit", String.valueOf(m.getKostenstelle())},
                    new String[]{"Personalnummer", String.valueOf(m.getPersonalnummer())}));
            String zuletzt = m.getZuletztGearbeitet() == null ? null : UiKit.datum(m.getZuletztGearbeitet().toLocalDate()) + " bis " + m.getZuletztGearbeitet().toLocalTime() + " Uhr";
            String wiederauf = m.getTagWiederaufnahme() == null ? null : UiKit.datum(m.getTagWiederaufnahme().toLocalDate());
            if ("km".equals(formular)) {
                mitAttest ma2 = meldung instanceof mitAttest x ? x : null;
                felder.add(new String[]{"1a. ohne AU-B vom – bis", m.getArbeitsunfaehigOhneAuVon() == null ? null : UiKit.datum(m.getArbeitsunfaehigOhneAuVon()) + " – " + UiKit.datum(m.getArbeitsunfaehigOhneAuBis())});
                felder.add(new String[]{"1b. mit AU-B ab – voraussichtlich bis", UiKit.datum(m.getArbeitsunfaehigMitAuVon()) + " – " + UiKit.datum(m.getArbeitsunfaehigMitAuBis())});
                felder.add(new String[]{"2a. elektronisches Meldeverfahren", ma2 != null && !Boolean.FALSE.equals(ma2.getAttesttyp()) ? "☒" : "☐"});
                felder.add(new String[]{"2b. AU-B beigefügt", ma2 != null && Boolean.FALSE.equals(ma2.getAttesttyp()) ? "☒ " + (ma2.getAttestDatei() == null ? "(keine Datei)" : ma2.getAttestDatei().getFileName()) : "☐"});
                felder.add(new String[]{"3. Zuletzt gearbeitet am", zuletzt});
            } else if ("gm".equals(formular)) {
                LocalDate von = m.getArbeitsunfaehigOhneAuVon() != null ? m.getArbeitsunfaehigOhneAuVon() : m.getArbeitsunfaehigMitAuVon();
                felder.add(new String[]{"1. Arbeits-/dienstunfähig von – bis", UiKit.datum(von) + " – " + UiKit.datum(m.getArbeitsunfaehigMitAuBis())});
                felder.add(new String[]{"2. Tag der Wiederaufnahme", wiederauf});
                felder.add(new String[]{"3. Bemerkungen", m.getBemerkung()});
            } else {
                felder.add(new String[]{"1. Arbeits-/dienstunfähig von – bis", UiKit.datum(m.getArbeitsunfaehigOhneAuVon()) + " – " + UiKit.datum(m.getArbeitsunfaehigOhneAuBis())});
                felder.add(new String[]{"2. Tag der Wiederaufnahme", wiederauf});
                felder.add(new String[]{"3. Zuletzt gearbeitet am", zuletzt});
            }
            if (!"gm".equals(formular)) {
                felder.add(new String[]{"4. Arbeits-/Dienstunfall?", UiKit.jaNein(m.getArbeitsunfall())});
                felder.add(new String[]{"5. Durch Dritte verursacht?", UiKit.jaNein(m.getDurchDritteVerursacht())});
                felder.add(new String[]{"6. Eigenverschulden?", UiKit.jaNein(m.getEigenverschulden())});
            }
            if ("kg".equals(formular)) felder.add(new String[]{"7. Bemerkungen", m.getBemerkung()});
            felder.add(new String[]{"Datum", UiKit.datum(LocalDate.now())});
            felder.add(new String[]{"Unterschrift", ich == null ? null : "gez. " + ich.getNachname()});

            VBox formularKarte = UiKit.karte(
                    UiKit.label("1. Formular · " + formTitel, "h2"),
                    UiKit.muted("Diese Werte würden ins PDF geschrieben – direkt aus der Datenbank gelesen."),
                    UiKit.kv(felder.toArray(new String[0][])),
                    app.knopfNochNichtFertig("doc", "PDF erzeugen", "Das Ausfüllen und Speichern des PDF-Formulars", "btn-primary"));

            String vorlage = einst.getMailVorlage() == null || einst.getMailVorlage().isBlank() ? EinstellungenSeiten.STANDARD_MAIL : einst.getMailVorlage();
            String text = vorlage.replace("{art}", art).replace("{vorname}", m.getVorname()).replace("{nachname}", m.getNachname())
                    .replace("{empfaenger}", namen(empf));
            TextArea mailText = new TextArea(text);
            mailText.setWrapText(true);
            mailText.setPrefRowCount(7);
            VBox mailKarte = UiKit.karte(
                    UiKit.label("2. E-Mail an das Personaldezernat", "h2"),
                    empf.isEmpty() ? UiKit.hinweis("warn", "Für diese Gruppe ist im Dezernat niemand als zuständig eingetragen.") : new Region(),
                    UiKit.kv(new String[][]{
                            {"An", empf.stream().map(PD_Mitarbeiter::getEmail).reduce((a, b) -> a + "; " + b).orElse("–")},
                            {"CC", String.join("; ", m.getWeitereArbeitgeberEmails())},
                            {"Betreff", art + " für " + m.getNachname() + ", " + m.getVorname()},
                            {"Sachbearbeitung", meldung == null ? "–" : String.join(", ", meldung.getSachbearbeiter())}}),
                    UiKit.feld("Nachricht", mailText, "Ihre Signatur fügt Outlook selbst an."),
                    new HBox(10,
                            app.knopfNochNichtFertig("mail", "In Outlook öffnen", "Das Öffnen des Outlook-Entwurfs mit PDF-Anhang", "btn-primary"),
                            app.knopfNochNichtFertig("send", "Direkt senden", "Der Direktversand über den Mailserver")));

            Button fertig = UiKit.knopfMitIcon("check", "Fertig – zur Startseite", "btn");
            fertig.setOnAction(e -> app.zeige("start"));
            seite.getChildren().addAll(
                    UiKit.hinweis("ok", "Gespeichert. Meldung in der Datenbank: " + (meldung == null ? "keine" : meldung.getClass().getSimpleName())
                            + " · Sachbearbeitung: " + (meldung == null ? "–" : String.join(", ", meldung.getSachbearbeiter()))),
                    UiKit.zweiSpalten(formularKarte, mailKarte),
                    fuss(fertig));
        }
    }

    // ==================================================================
    // Hilfen
    // ==================================================================

    private static String namen(List<PD_Mitarbeiter> l) {
        List<String> n = new ArrayList<>();
        for (PD_Mitarbeiter p : l) n.add((p.getAnrede() == null ? "" : p.getAnrede() + " ") + p.getVorname() + " " + p.getNachname());
        return n.isEmpty() ? "" : String.join(" und ", n);
    }

    /** Erster Krankheitstag: ohne AU-B vom, sonst mit AU-B ab. */
    private static LocalDate ersterTag(Mitarbeiter m) {
        return m.getArbeitsunfaehigOhneAuVon() != null ? m.getArbeitsunfaehigOhneAuVon() : m.getArbeitsunfaehigMitAuVon();
    }
}
