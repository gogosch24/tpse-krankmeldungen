package ui;

/**
 * Startpunkt für die .exe (jpackage): startet die Oberfläche.
 * Die Datenbank wird in KrankmeldungApp.init() angelegt bzw. migriert.
 */
public class Launcher {
    public static void main(String[] args) {
        KrankmeldungApp.main(args);
    }
}
