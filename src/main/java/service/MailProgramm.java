package service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Öffnet einen {@link MailEntwurf} im Mailprogramm des Rechners – nur mit der Java-Standardbibliothek.
 *
 * <p>Reihenfolge der Versuche:</p>
 * <ol>
 *   <li><b>Windows mit Outlook (klassisch):</b> Outlook wird über PowerShell ferngesteuert. Empfänger,
 *       Kopie, Betreff, Text und alle Anhänge stehen im Entwurf, die Signatur fügt Outlook selbst an.</li>
 *   <li><b>macOS:</b> Apple Mail per AppleScript (zum Entwickeln und Testen auf dem Mac).</li>
 *   <li><b>Sonst:</b> eine .eml-Datei mit „X-Unsent: 1“ – das Standard-Mailprogramm öffnet sie mit
 *       allen Anhängen (Outlook als Entwurf).</li>
 *   <li><b>Letzter Ausweg:</b> mailto-Link (ohne Anhänge) – das PDF speichert die Bearbeiterin dann selbst.</li>
 * </ol>
 *
 * <p>Gesendet wird nie automatisch. Alle Aufrufe können einige Sekunden dauern (Outlook startet)
 * und gehören deshalb nicht in den JavaFX-Thread.</p>
 */
public final class MailProgramm {

    /** Auf welchem Weg der Entwurf geöffnet wurde. */
    public enum Weg { OUTLOOK, APPLE_MAIL, EML_DATEI, MAILTO }

    /** Ergebnis für die Oberfläche: Weg und ein Satz für die Bearbeiterin. */
    public record Ergebnis(Weg weg, String hinweis) {
    }

    private MailProgramm() {
    }

    /** Öffnet den Entwurf auf dem besten verfügbaren Weg (siehe Klassenbeschreibung). */
    public static Ergebnis oeffne(MailEntwurf e) throws IOException {
        for (Path a : e.anhaenge()) {
            if (!Files.isRegularFile(a)) throw new IOException("Anhang nicht gefunden: " + a);
        }
        List<String> fehler = new ArrayList<>();

        if (istWindows()) {
            try {
                outlook(e);
                return new Ergebnis(Weg.OUTLOOK, "Der Entwurf ist in Outlook geöffnet. Bitte prüfen und dort senden.");
            } catch (IOException ex) {
                fehler.add("Outlook: " + ex.getMessage());
            }
        } else if (istMac()) {
            try {
                appleMail(e);
                return new Ergebnis(Weg.APPLE_MAIL, "Der Entwurf ist in Apple Mail geöffnet. Bitte prüfen und dort senden.");
            } catch (IOException ex) {
                fehler.add("Apple Mail: " + ex.getMessage());
            }
        }

        try {
            Path eml = Files.createTempFile("Entwurf-", ".eml");
            eml.toFile().deleteOnExit();
            e.speichereEml(eml);
            oeffneDatei(eml);
            return new Ergebnis(Weg.EML_DATEI, "Der Entwurf ist im Standard-Mailprogramm geöffnet. Bitte prüfen und dort senden.");
        } catch (IOException ex) {
            fehler.add(".eml: " + ex.getMessage());
        }

        try {
            oeffneUri(e.alsMailto());
            return new Ergebnis(Weg.MAILTO, "Der Entwurf ist geöffnet, aber ohne Anhang. Bitte das PDF über „PDF speichern …“ sichern und anhängen.");
        } catch (IOException ex) {
            fehler.add("mailto: " + ex.getMessage());
        }
        throw new IOException("Kein Mailprogramm gefunden. " + String.join(" | ", fehler));
    }

    // ------------------------------------------------------------------
    // Outlook (Windows) über PowerShell
    // ------------------------------------------------------------------

    /**
     * Steuert Outlook über seine COM-Schnittstelle. Die Werte kommen als Umgebungsvariablen in das Skript –
     * so kann kein Anführungszeichen im Betreff das Skript verändern.
     * Exit-Code 3: Outlook (klassisch) ist nicht installiert, z. B. nur das „neue Outlook“.
     */
    static final String OUTLOOK_SKRIPT = """
            $ErrorActionPreference = 'Stop'
            try { $ol = New-Object -ComObject Outlook.Application } catch { exit 3 }
            try {
              $m = $ol.CreateItem(0)
              if ($env:KM_AN) { $m.To = $env:KM_AN }
              if ($env:KM_CC) { $m.CC = $env:KM_CC }
              $m.Subject = $env:KM_BETREFF
              if ($env:KM_ANHAENGE) {
                foreach ($a in ($env:KM_ANHAENGE -split "`n")) { if ($a.Trim()) { [void]$m.Attachments.Add($a.Trim()) } }
              }
              $m.Display()
              try {
                $doc = $m.GetInspector.WordEditor
                [void]$doc.Range(0, 0).InsertBefore($env:KM_TEXT)
              } catch {
                $h = $m.HTMLBody
                $i = $h.IndexOf('<body')
                if ($i -ge 0) { $i = $h.IndexOf('>', $i) + 1; $m.HTMLBody = $h.Insert($i, $env:KM_HTML) }
                else { $m.HTMLBody = $env:KM_HTML + $h }
              }
              exit 0
            } catch {
              [Console]::Error.WriteLine($_.Exception.Message)
              exit 4
            }
            """;

    private static void outlook(MailEntwurf e) throws IOException {
        // Text für Word: Absätze mit \r getrennt, danach eine Leerzeile vor der Signatur
        String text = e.text().replace("\r\n", "\n").replace('\r', '\n').strip().replace("\n", "\r") + "\r\r";
        String kodiert = Base64.getEncoder().encodeToString(OUTLOOK_SKRIPT.getBytes(StandardCharsets.UTF_16LE));
        ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive",
                "-ExecutionPolicy", "Bypass", "-EncodedCommand", kodiert);
        Map<String, String> env = pb.environment();
        env.put("KM_AN", String.join("; ", e.an()));
        env.put("KM_CC", String.join("; ", e.cc()));
        env.put("KM_BETREFF", e.betreff());
        env.put("KM_TEXT", text);
        env.put("KM_HTML", alsHtml(e.text()));
        env.put("KM_ANHAENGE", e.anhaenge().stream().map(p -> p.toAbsolutePath().toString()).collect(Collectors.joining("\n")));
        Ausgabe a = starte(pb, 90);
        if (a.code == 3) throw new IOException("Outlook (klassisch) ist nicht installiert.");
        if (a.code != 0) throw new IOException("PowerShell beendet mit Code " + a.code + (a.fehler.isBlank() ? "" : ": " + a.fehler.strip()));
    }

    /** Text als HTML-Absatz (nur falls Outlook den Text nicht über Word einfügen kann). */
    static String alsHtml(String text) {
        String t = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
                .replace("\r\n", "\n").replace('\r', '\n').strip().replace("\n", "<br>");
        return "<p style=\"font-family:Calibri,Arial,sans-serif;font-size:11pt\">" + t + "</p><p>&nbsp;</p>";
    }

    // ------------------------------------------------------------------
    // Apple Mail (macOS) über AppleScript
    // ------------------------------------------------------------------

    /** Werte kommen als Argumente (argv) – nicht als Text im Skript. Listen sind mit Zeilenumbrüchen getrennt. */
    static final String APPLE_MAIL_SKRIPT = """
            on run argv
              set betreff to item 1 of argv
              set inhalt to item 2 of argv
              set anListe to paragraphs of (item 3 of argv)
              set ccListe to paragraphs of (item 4 of argv)
              set dateien to paragraphs of (item 5 of argv)
              tell application "Mail"
                set m to make new outgoing message with properties {subject:betreff, content:inhalt & return & return, visible:true}
                tell m
                  repeat with a in anListe
                    if (a as text) is not "" then make new to recipient at end of to recipients with properties {address:(a as text)}
                  end repeat
                  repeat with a in ccListe
                    if (a as text) is not "" then make new cc recipient at end of cc recipients with properties {address:(a as text)}
                  end repeat
                  repeat with d in dateien
                    if (d as text) is not "" then
                      make new attachment with properties {file name:((POSIX file (d as text)) as alias)} at after the last paragraph
                    end if
                  end repeat
                end tell
                activate
              end tell
            end run
            """;

    private static void appleMail(MailEntwurf e) throws IOException {
        ProcessBuilder pb = new ProcessBuilder("osascript", "-",
                e.betreff(),
                e.text().replace("\r\n", "\n"),
                String.join("\n", e.an()),
                String.join("\n", e.cc()),
                e.anhaenge().stream().map(p -> p.toAbsolutePath().toString()).collect(Collectors.joining("\n")));
        Ausgabe a = starte(pb, 60, APPLE_MAIL_SKRIPT);
        if (a.code != 0) throw new IOException("osascript beendet mit Code " + a.code + (a.fehler.isBlank() ? "" : ": " + a.fehler.strip()));
    }

    // ------------------------------------------------------------------
    // Dateien, Ordner und Links mit dem Standardprogramm öffnen
    // ------------------------------------------------------------------

    /** Öffnet eine Datei mit dem Programm, das das Betriebssystem dafür vorsieht (z. B. PDF-Programm). */
    public static void oeffneDatei(Path datei) throws IOException {
        String pfad = datei.toAbsolutePath().toString();
        if (istWindows()) starteOhneWarten(new ProcessBuilder("explorer.exe", pfad));
        else if (istMac()) pruefe(starte(new ProcessBuilder("open", pfad), 15), "open");
        else pruefe(starte(new ProcessBuilder("xdg-open", pfad), 15), "xdg-open");
    }

    private static void oeffneUri(URI uri) throws IOException {
        String s = uri.toString();
        if (istWindows()) starteOhneWarten(new ProcessBuilder("rundll32.exe", "url.dll,FileProtocolHandler", s));
        else if (istMac()) pruefe(starte(new ProcessBuilder("open", s), 15), "open");
        else pruefe(starte(new ProcessBuilder("xdg-open", s), 15), "xdg-open");
    }

    // ------------------------------------------------------------------
    // Prozesse
    // ------------------------------------------------------------------

    private record Ausgabe(int code, String fehler) {
    }

    private static Ausgabe starte(ProcessBuilder pb, int sekunden) throws IOException {
        return starte(pb, sekunden, null);
    }

    /** Startet ein Programm, gibt ihm optional Text über stdin und wartet höchstens die angegebene Zeit. */
    private static Ausgabe starte(ProcessBuilder pb, int sekunden, String eingabe) throws IOException {
        pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
        Process p;
        try {
            p = pb.start();
        } catch (IOException nichtGefunden) {
            throw new IOException(pb.command().get(0) + " nicht verfügbar");
        }
        try (OutputStream in = p.getOutputStream()) {
            if (eingabe != null) in.write(eingabe.getBytes(StandardCharsets.UTF_8));
        }
        StringBuilder fehler = new StringBuilder();
        Thread leser = new Thread(() -> {
            try (InputStream err = p.getErrorStream()) {
                fehler.append(new String(err.readAllBytes(), StandardCharsets.UTF_8));
            } catch (IOException ignoriert) {
                // Fehlertext ist nur Zusatzinformation
            }
        }, "mail-stderr");
        leser.setDaemon(true);
        leser.start();
        try {
            if (!p.waitFor(sekunden, TimeUnit.SECONDS)) {
                p.destroy();
                throw new IOException(pb.command().get(0) + " antwortet nicht (nach " + sekunden + " s abgebrochen)");
            }
            leser.join(1000);
        } catch (InterruptedException unterbrochen) {
            Thread.currentThread().interrupt();
            throw new IOException("Abgebrochen");
        }
        return new Ausgabe(p.exitValue(), fehler.toString());
    }

    /** Für Programme, die sofort zurückkehren und deren Exit-Code nichts aussagt (explorer.exe). */
    private static void starteOhneWarten(ProcessBuilder pb) throws IOException {
        pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
        pb.redirectError(ProcessBuilder.Redirect.DISCARD);
        try {
            pb.start();
        } catch (IOException nichtGefunden) {
            throw new IOException(pb.command().get(0) + " nicht verfügbar");
        }
    }

    private static void pruefe(Ausgabe a, String programm) throws IOException {
        if (a.code != 0) throw new IOException(programm + " konnte die Datei nicht öffnen" + (a.fehler.isBlank() ? "" : ": " + a.fehler.strip()));
    }

    public static boolean istWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    static boolean istMac() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        return os.startsWith("mac") || os.contains("darwin");
    }
}
