package dev.oneforallsurvival.medical;

/**
 * Le genre d'une blessure durable (lot M4). Les noms sont écrits tels quels dans les données du joueur : ne jamais les
 * renommer. Chaque genre appartient à une {@link Family} ; une partie du corps porte au plus un état par famille.
 */
public enum WoundKind {
    BLEED_LIGHT(Family.BLEEDING),
    BLEED_SEVERE(Family.BLEEDING),
    BLEED_INTERNAL(Family.BLEEDING),
    FRACTURE(Family.FRACTURE),
    INFECTION(Family.INFECTION);

    /** Saignement, fracture, infection. */
    public enum Family { BLEEDING, FRACTURE, INFECTION }

    private final Family family;

    WoundKind(Family family) {
        this.family = family;
    }

    public Family family() {
        return family;
    }
}
