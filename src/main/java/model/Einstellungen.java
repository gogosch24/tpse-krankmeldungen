package model;

import java.nio.file.Path;

public class Einstellungen {
    private Path Speicherort;
    private String MailVorlage;
    // Erscheint im Formular als "meldende Stelle", z. B. "Dezernat I"
    private String MeldendeStelle;

    public String getMeldendeStelle() {
        return MeldendeStelle;
    }

    public void setMeldendeStelle(String meldendeStelle) {
        MeldendeStelle = meldendeStelle;
    }

    public String getMailVorlage() {
        return MailVorlage;
    }

    public void setMailVorlage(String mailVorlage) {
        MailVorlage = mailVorlage;
    }

    public Path getSpeicherort() {
        return Speicherort;
    }

    public void setSpeicherort(Path speicherort) {
        Speicherort = speicherort;
    }


}
