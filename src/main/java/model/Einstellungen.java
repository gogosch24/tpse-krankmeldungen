package model;

import java.nio.file.Path;

public class Einstellungen {
    private Path Speicherort;
    private String MailVorlage;
    // Erscheint im Formular als "meldende Stelle", z. B. "Dezernat I"
    private String MeldendeStelle;
    // Aufbewahrungsfrist für abgeschlossene Meldungen in Tagen nach der Rückkehr; null = nie automatisch löschen
    private Integer LoeschfristTage;
    // ID der Person im Personaldezernat, die standardmäßig die Meldungen bekommt (je Gruppe genau eine)
    private Integer StandardPdAngestellte;
    private Integer StandardPdBeamte;

    public Integer getLoeschfristTage() {
        return LoeschfristTage;
    }

    public void setLoeschfristTage(Integer loeschfristTage) {
        LoeschfristTage = loeschfristTage;
    }

    public Integer getStandardPdAngestellte() {
        return StandardPdAngestellte;
    }

    public void setStandardPdAngestellte(Integer standardPdAngestellte) {
        StandardPdAngestellte = standardPdAngestellte;
    }

    public Integer getStandardPdBeamte() {
        return StandardPdBeamte;
    }

    public void setStandardPdBeamte(Integer standardPdBeamte) {
        StandardPdBeamte = standardPdBeamte;
    }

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
