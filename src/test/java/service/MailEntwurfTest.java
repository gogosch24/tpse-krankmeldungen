package service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests für den E-Mail-Entwurf (.eml und mailto). Fiktive Adressen; es wird nichts verschickt
 * und kein Mailprogramm geöffnet.
 */
class MailEntwurfTest {

    private Path ordner;

    @BeforeEach
    void vorbereiten() throws IOException {
        ordner = Files.createTempDirectory("mail-test-");
    }

    @AfterEach
    void aufraeumen() throws IOException {
        try (var s = Files.list(ordner)) {
            for (Path p : s.toList()) Files.deleteIfExists(p);
        }
        Files.deleteIfExists(ordner);
    }

    private static String dekodiereKopf(String s) {
        Matcher m = Pattern.compile("=\\?UTF-8\\?B\\?([^?]*)\\?=").matcher(s);
        StringBuilder b = new StringBuilder();
        while (m.find()) b.append(new String(Base64.getDecoder().decode(m.group(1)), StandardCharsets.UTF_8));
        return b.length() == 0 ? s : b.toString();
    }

    @Test
    void emlEnthaeltKopfTextUndAnhang() throws IOException {
        Path pdf = ordner.resolve("2026-12-09_Krankmeldung_Müller_Jürgen.pdf");
        byte[] inhalt = new byte[3000];
        for (int i = 0; i < inhalt.length; i++) inhalt[i] = (byte) i;
        Files.write(pdf, inhalt);

        MailEntwurf e = new MailEntwurf(List.of("pd.test@example.org", " "), List.of("zweit@example.org"),
                "Krankmeldung für Müller, Jürgen", "Guten Tag Frau Probe,\n\nanbei die Meldung.\n\nMit freundlichen Grüßen",
                List.of(pdf));
        String eml = e.alsEml();

        assertTrue(eml.startsWith("X-Unsent: 1\r\n"), "Outlook braucht X-Unsent, sonst ist es kein Entwurf");
        assertTrue(eml.contains("\r\nTo: pd.test@example.org\r\n"));
        assertTrue(eml.contains("\r\nCc: zweit@example.org\r\n"));
        assertTrue(eml.chars().allMatch(c -> c < 128), "Die Datei muss reines ASCII sein");

        // Betreff: codiert, aber wieder lesbar
        Matcher betreff = Pattern.compile("Subject: (.*?)\r\nMIME", Pattern.DOTALL).matcher(eml);
        assertTrue(betreff.find());
        assertEquals("Krankmeldung für Müller, Jürgen", dekodiereKopf(betreff.group(1)));
        for (String zeile : eml.split("\r\n")) assertTrue(zeile.length() <= 998, "Zeile zu lang");

        // Text: base64 in UTF-8 mit \r\n
        String[] teile = eml.split("--" + Pattern.quote(eml.replaceAll("(?s).*boundary=\"([^\"]+)\".*", "$1")));
        String textTeil = teile[1];
        String textB64 = textTeil.substring(textTeil.indexOf("\r\n\r\n") + 4).replace("\r\n", "");
        assertEquals("Guten Tag Frau Probe,\r\n\r\nanbei die Meldung.\r\n\r\nMit freundlichen Grüßen",
                new String(Base64.getDecoder().decode(textB64), StandardCharsets.UTF_8));

        // Anhang: Name und Inhalt unverändert
        String anhang = teile[2];
        assertTrue(anhang.contains("Content-Type: application/pdf"));
        assertTrue(anhang.contains("filename*=UTF-8''2026-12-09_Krankmeldung_M%C3%BCller_J%C3%BCrgen.pdf"));
        String daten = anhang.substring(anhang.indexOf("\r\n\r\n") + 4).replace("\r\n", "");
        assertArrayEquals(inhalt, Base64.getDecoder().decode(daten));
        assertTrue(eml.endsWith("--\r\n"));
    }

    @Test
    void langerBetreffWirdUmgebrochen() {
        String lang = "Krank- und Gesundmeldung für Müller-Lüdenscheidt-Großkopf, Jürgen-Bärbel Ömer Ünal";
        String kopf = MailEntwurf.kopfText(lang);
        for (String zeile : kopf.split("\r\n")) assertTrue(zeile.length() <= 76, zeile);
        assertEquals(lang, dekodiereKopf(kopf));
        assertEquals("Krankmeldung", MailEntwurf.kopfText("Krankmeldung"));
    }

    @Test
    void mailtoOhneAnhang() {
        MailEntwurf e = new MailEntwurf(List.of("a@example.org", "b@example.org"), List.of("c@example.org"),
                "Gesundmeldung für Ärger, Ute", "Zeile 1\nZeile 2 & mehr", List.of());
        String uri = e.alsMailto().toString();
        assertTrue(uri.startsWith("mailto:a@example.org,b@example.org?cc=c@example.org&subject="), uri);
        assertFalse(uri.contains("+"), "Leerzeichen müssen %20 sein, sonst zeigt Outlook +");
        String body = uri.substring(uri.indexOf("body=") + 5);
        assertEquals("Zeile 1\r\nZeile 2 & mehr", URLDecoder.decode(body, StandardCharsets.UTF_8));
    }

    @Test
    void zeilenumbruchInAdresseWirdAbgelehnt() {
        assertThrows(IllegalArgumentException.class,
                () -> new MailEntwurf(List.of("a@example.org\r\nBcc: x@example.org"), List.of(), "x", "y", List.of()));
    }

    @Test
    void betreffBleibtEinzeilig() {
        MailEntwurf e = new MailEntwurf(List.of("a@example.org"), null, "Zeile1\r\nBcc: x@example.org", "", null);
        assertEquals("Zeile1 Bcc: x@example.org", e.betreff());
        assertEquals(List.of(), e.cc());
    }

    @Test
    void htmlTextIstMaskiert() {
        assertEquals("<p style=\"font-family:Calibri,Arial,sans-serif;font-size:11pt\">a &lt;b&gt; &amp; c<br>d</p><p>&nbsp;</p>",
                MailProgramm.alsHtml("a <b> & c\nd\n"));
    }

    @Test
    void fehlenderAnhangWirdGemeldet() {
        MailEntwurf e = new MailEntwurf(List.of("a@example.org"), List.of(), "x", "y", List.of(ordner.resolve("gibt-es-nicht.pdf")));
        IOException ex = assertThrows(IOException.class, () -> MailProgramm.oeffne(e));
        assertTrue(ex.getMessage().startsWith("Anhang nicht gefunden"));
    }
}
