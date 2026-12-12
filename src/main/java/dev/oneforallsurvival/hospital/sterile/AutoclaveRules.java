package dev.oneforallsurvival.hospital.sterile;

/**
 * Les règles chiffrées de l'autoclave (lot M5, tâche 7), sans rien du jeu : quand la machine tourne, ce qui l'arrête,
 * ce qu'un cycle consomme. Un cycle ne démarre que s'il y a au moins un instrument sale et assez d'eau potable ; le
 * courant décide ensuite si le temps avance (une coupure suspend, elle n'efface rien).
 */
public final class AutoclaveRules {

    /** Pourquoi l'autoclave ne tourne pas, dans l'ordre où le joueur peut y remédier. */
    public enum Refusal {
        /** Rien ne l'arrête. */
        NONE,
        /** Aucun instrument sale : rien à stériliser. */
        NOTHING_DIRTY,
        /** Pas assez d'eau potable pour un cycle. */
        NO_WATER,
        /** Pas assez de courant pour ce tick. */
        NO_POWER
    }

    private AutoclaveRules() {}

    public static Refusal canRun(int water, int cost, boolean hasDirty, boolean power) {
        if (!hasDirty) {
            return Refusal.NOTHING_DIRTY;
        }
        if (water < cost) {
            return Refusal.NO_WATER;
        }
        if (!power) {
            return Refusal.NO_POWER;
        }
        return Refusal.NONE;
    }

    /** La machine a du travail (indépendamment du courant : c'est le socle des machines qui juge du courant). */
    public static boolean canWork(int water, int cost, boolean hasDirty) {
        return canRun(water, cost, hasDirty, true) == Refusal.NONE;
    }

    /** L'eau qui reste dans la cuve une fois un cycle payé. */
    public static int waterAfter(int water, int cost) {
        return Math.max(0, water - cost);
    }

    public static boolean cycleDone(int progress, int cycleTicks) {
        return progress >= cycleTicks;
    }

    /** Avancement du cycle en pour cent, borné à 0..100 (durée nulle : 0). */
    public static int percent(int progress, int cycleTicks) {
        if (cycleTicks <= 0 || progress <= 0) {
            return 0;
        }
        return (int) Math.min(100L, 100L * progress / cycleTicks);
    }

    /** Une bouteille d'eau potable se vide dans la cuve si elle y tient en entier et si sa bouteille vide a une place. */
    public static boolean canTakeBottle(int tank, int capacity, int bottleMb, boolean outputFree) {
        return outputFree && capacity - tank >= bottleMb;
    }
}
