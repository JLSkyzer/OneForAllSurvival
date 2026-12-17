package dev.oneforallsurvival.substance;

/** Les deux dépistages de la police (feature 137). */
public enum DrugTestKind {
    /** L'éthylotest : le palier d'ivresse actuel. */
    BREATH("breath"),
    /** Le test salivaire : herbe-songe ou poussière d'épave dans la dernière heure, sans dire combien. */
    SALIVA("saliva");

    private final String key;

    DrugTestKind(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }
}
