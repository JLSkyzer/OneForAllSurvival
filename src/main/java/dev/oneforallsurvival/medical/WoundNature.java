package dev.oneforallsurvival.medical;

/**
 * La nature d'une blessure, telle que le stéthoscope du médecin et le constat d'agression la disent (lot P4, feature 57).
 * Les noms sont écrits dans les données du joueur et sur les constats : ne jamais les renommer, ajouter à la fin.
 */
public enum WoundNature {
    SLASHING, BLUNT, PROJECTILE, FALL, BURN, ELECTRIC, UNKNOWN;

    /** Le nom du genre, pour les clés de traduction. */
    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** La nature de ce nom, ou {@link #UNKNOWN}. */
    public static WoundNature byName(String name) {
        for (WoundNature n : values()) {
            if (n.name().equals(name)) {
                return n;
            }
        }
        return UNKNOWN;
    }
}
