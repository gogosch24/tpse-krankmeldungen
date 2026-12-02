package service;

import java.util.List;

/**
 * Wird geworfen, wenn Eingaben vor dem Speichern nicht gültig sind.
 * Enthält alle gefundenen Probleme, damit die Oberfläche sie gemeinsam anzeigen kann.
 */
public class ValidierungException extends Exception {

    private static final long serialVersionUID = 1L;

    private final transient List<String> fehler;

    public ValidierungException(List<String> fehler) {
        super(String.join("\n", fehler));
        this.fehler = List.copyOf(fehler);
    }

    public List<String> getFehler() {
        return fehler;
    }
}
