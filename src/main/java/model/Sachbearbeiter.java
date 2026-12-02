package model;

public class Sachbearbeiter extends Person {
    // Wird im Formular neben "meldende Stelle" als Telefonnummer ausgegeben ("unbedingt angeben")
    private String Telefonnummer;

    public String getTelefonnummer() {
        return Telefonnummer;
    }

    public void setTelefonnummer(String telefonnummer) {
        Telefonnummer = telefonnummer;
    }
}
