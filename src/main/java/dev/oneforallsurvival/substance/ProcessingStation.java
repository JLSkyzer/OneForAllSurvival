package dev.oneforallsurvival.substance;

/** Les deux postes à clic droit : l'alambic (chauffé) et le labo clandestin (qui fume). */
public enum ProcessingStation {
    STILL("still"),
    LAB("lab");

    private final String key;

    ProcessingStation(String key) {
        this.key = key;
    }

    /** Le champ {@code station} des recettes. */
    public String key() {
        return key;
    }

    public static ProcessingStation byKey(String key) {
        for (ProcessingStation station : values()) {
            if (station.key.equals(key)) {
                return station;
            }
        }
        throw new IllegalArgumentException("poste inconnu : " + key);
    }
}
