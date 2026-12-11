package dev.oneforallsurvival.medical;

/**
 * La consolidation d'un plâtre, pure (lot M4, tâche 5) : elle se compte sur le temps du monde, patient connecté ou non,
 * et chaque dose de corticoïde en ôte un morceau.
 */
public final class ConsolidationRules {

    static final long TICKS_PER_MINUTE = 1200L;

    private ConsolidationRules() {}

    /**
     * Les tics qui restent, entre 0 et la durée pleine. Un temps du monde qui a reculé (monde restauré) laisse la durée
     * entière.
     */
    public static long remaining(long sinceGameTime, long nowGameTime, int fullMinutes, int corticoidDoses,
            int bonusMinutes) {
        if (fullMinutes < 0 || corticoidDoses < 0 || bonusMinutes < 0) {
            throw new IllegalArgumentException("durées invalides : " + fullMinutes + ", " + corticoidDoses + ", "
                    + bonusMinutes);
        }
        long full = fullMinutes * TICKS_PER_MINUTE;
        long done = Math.max(0L, nowGameTime - sinceGameTime);
        long bonus = (long) corticoidDoses * bonusMinutes * TICKS_PER_MINUTE;
        return Math.max(0L, Math.min(full, full - done - bonus));
    }

    /** Les doses comptées après une de plus. */
    public static int dose(int doses, int max) {
        return Math.min(Math.max(0, max), Math.max(0, doses) + 1);
    }
}
