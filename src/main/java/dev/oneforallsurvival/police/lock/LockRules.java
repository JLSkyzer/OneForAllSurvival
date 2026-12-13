package dev.oneforallsurvival.police.lock;

/** Les règles d'une serrure, sans Minecraft (essais JUnit). */
public final class LockRules {

    private LockRules() {}

    /** Une serrure forcée ne ferme plus rien, jusqu'à ce qu'on la remplace. */
    public static boolean shut(boolean present, boolean forced) {
        return present && !forced;
    }

    /**
     * Ouvrir, ou vider : pas de serrure fermée, ou la clé, ou l'équipe en créatif, ou un mandat valide.
     * Casser ne passe jamais par le mandat ({@link #mayBreak}).
     */
    public static boolean mayOpen(boolean shut, boolean hasKey, boolean staff, boolean warrant) {
        return !shut || hasKey || staff || warrant;
    }

    public static boolean mayBreak(boolean shut, boolean hasKey, boolean staff) {
        return !shut || hasKey || staff;
    }
}
