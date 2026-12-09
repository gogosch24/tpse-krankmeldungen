package service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Eine E-Mail, die noch nicht verschickt ist: Empfänger, Kopie, Betreff, Text und Anhänge.
 *
 * <p>Verschickt wird nie vom Programm selbst. {@link MailProgramm} öffnet den Entwurf in Outlook
 * (oder im Standard-Mailprogramm), dort prüft die Bearbeiterin und klickt selbst auf „Senden“.
 * Deshalb braucht das Programm keine Zugangsdaten zum Mailserver.</p>
 *
 * @param an       Empfänger (E-Mail-Adressen)
 * @param cc       Kopie (E-Mail-Adressen), darf leer sein
 * @param betreff  Betreffzeile
 * @param text     Nachricht als einfacher Text, Zeilen mit \n getrennt
 * @param anhaenge Dateien, die angehängt werden
 */
public record MailEntwurf(List<String> an, List<String> cc, String betreff, String text, List<Path> anhaenge) {

    public MailEntwurf {
        an = adressen(an);
        cc = adressen(cc);
        betreff = betreff == null ? "" : betreff.replaceAll("[\\r\\n]+", " ").trim();
        text = text == null ? "" : text;
        anhaenge = anhaenge == null ? List.of() : List.copyOf(anhaenge);
    }

    /** Leere Einträge entfernen, Leerzeichen am Rand abschneiden, Zeilenumbrüche (Header-Einschleusung) verbieten. */
    private static List<String> adressen(List<String> liste) {
        List<String> l = new ArrayList<>();
        if (liste == null) return l;
        for (String a : liste) {
            if (a == null || a.isBlank()) continue;
            String t = a.trim();
            if (t.contains("\r") || t.contains("\n")) throw new IllegalArgumentException("Ungültige E-Mail-Adresse: " + t);
            if (!l.contains(t)) l.add(t);
        }
        return List.copyOf(l);
    }

    // ------------------------------------------------------------------
    // .eml-Datei (Standardformat für E-Mails, öffnet Outlook als Entwurf)
    // ------------------------------------------------------------------

    /**
     * Baut die E-Mail als .eml-Text (MIME, RFC 5322). Der Kopf "X-Unsent: 1" sagt Outlook,
     * dass die Datei als bearbeitbarer Entwurf mit „Senden“-Knopf geöffnet werden soll.
     */
    public String alsEml() throws IOException {
        String grenze = "----=_Teil_" + UUID.randomUUID().toString().replace("-", "");
        StringBuilder b = new StringBuilder();
        b.append("X-Unsent: 1\r\n");
        if (!an.isEmpty()) b.append("To: ").append(String.join(", ", an)).append("\r\n");
        if (!cc.isEmpty()) b.append("Cc: ").append(String.join(", ", cc)).append("\r\n");
        b.append("Subject: ").append(kopfText(betreff)).append("\r\n");
        b.append("MIME-Version: 1.0\r\n");
        b.append("Content-Type: multipart/mixed; boundary=\"").append(grenze).append("\"\r\n");
        b.append("\r\n");
        b.append("This is a multi-part message in MIME format.\r\n");

        // Text
        b.append("--").append(grenze).append("\r\n");
        b.append("Content-Type: text/plain; charset=UTF-8\r\n");
        b.append("Content-Transfer-Encoding: base64\r\n\r\n");
        b.append(base64Zeilen(zeilenumbrueche(text).getBytes(StandardCharsets.UTF_8)));

        // Anhänge
        for (Path datei : anhaenge) {
            String name = datei.getFileName().toString();
            b.append("--").append(grenze).append("\r\n");
            b.append("Content-Type: ").append(dateityp(name)).append("; name=\"").append(kopfText(name)).append("\"\r\n");
            b.append("Content-Transfer-Encoding: base64\r\n");
            b.append("Content-Disposition: attachment; filename=\"").append(kopfText(name)).append("\"; filename*=UTF-8''")
                    .append(prozent(name)).append("\r\n\r\n");
            b.append(base64Zeilen(Files.readAllBytes(datei)));
        }
        b.append("--").append(grenze).append("--\r\n");
        return b.toString();
    }

    /** Schreibt den Entwurf als .eml-Datei. */
    public Path speichereEml(Path datei) throws IOException {
        Files.writeString(datei, alsEml(), StandardCharsets.US_ASCII);
        return datei;
    }

    // ------------------------------------------------------------------
    // mailto-Link (letzter Ausweg, kann keine Anhänge)
    // ------------------------------------------------------------------

    /** mailto:-Link mit Empfängern, Kopie, Betreff und Text – ohne Anhänge (das kann mailto nicht). */
    public URI alsMailto() {
        StringBuilder b = new StringBuilder("mailto:");
        List<String> teile = new ArrayList<>();
        for (String a : an) teile.add(prozent(a).replace("%40", "@"));
        b.append(String.join(",", teile));
        List<String> parameter = new ArrayList<>();
        if (!cc.isEmpty()) parameter.add("cc=" + prozent(String.join(",", cc)).replace("%40", "@").replace("%2C", ","));
        if (!betreff.isEmpty()) parameter.add("subject=" + prozent(betreff));
        if (!text.isEmpty()) parameter.add("body=" + prozent(zeilenumbrueche(text)));
        if (!parameter.isEmpty()) b.append('?').append(String.join("&", parameter));
        return URI.create(b.toString());
    }

    // ------------------------------------------------------------------
    // Hilfen
    // ------------------------------------------------------------------

    /** Alle Zeilenenden als \r\n (so verlangt es das E-Mail-Format). */
    static String zeilenumbrueche(String s) {
        return s.replace("\r\n", "\n").replace('\r', '\n').replace("\n", "\r\n");
    }

    /** Text für eine Kopfzeile: ASCII bleibt, sonst UTF-8-codiert (=?UTF-8?B?...?=), in Stücken ≤ 75 Zeichen. */
    static String kopfText(String s) {
        boolean ascii = s.chars().allMatch(c -> c >= 0x20 && c < 0x7f) && !s.contains("=?") && !s.contains("\"");
        if (ascii) return s;
        List<String> woerter = new ArrayList<>();
        StringBuilder stueck = new StringBuilder();
        int bytes = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            String zeichen = new String(Character.toChars(cp));
            int laenge = zeichen.getBytes(StandardCharsets.UTF_8).length;
            // 45 Bytes ergeben 60 Base64-Zeichen; mit "=?UTF-8?B?" und "?=" bleibt jedes Wort unter 75 Zeichen
            if (bytes + laenge > 45) {
                woerter.add(kodiertesWort(stueck.toString()));
                stueck.setLength(0);
                bytes = 0;
            }
            stueck.append(zeichen);
            bytes += laenge;
            i += Character.charCount(cp);
        }
        if (stueck.length() > 0) woerter.add(kodiertesWort(stueck.toString()));
        return String.join("\r\n ", woerter);
    }

    private static String kodiertesWort(String s) {
        return "=?UTF-8?B?" + Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8)) + "?=";
    }

    /** Base64 in Zeilen zu 76 Zeichen, wie es im E-Mail-Format üblich ist. */
    private static String base64Zeilen(byte[] daten) {
        return Base64.getMimeEncoder(76, new byte[]{'\r', '\n'}).encodeToString(daten) + "\r\n";
    }

    /** Prozent-Codierung (UTF-8), Leerzeichen als %20 statt +. */
    static String prozent(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String dateityp(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".tif") || n.endsWith(".tiff")) return "image/tiff";
        return "application/octet-stream";
    }
}
