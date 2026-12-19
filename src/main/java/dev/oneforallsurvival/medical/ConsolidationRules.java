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

    /**
     * Les tics qui restent à une fracture qui se consolide seule (demande de Killian du 19/12 : plus personne n'attend
     * un médecin). Même temps du monde que le plâtre ; 0 minute : la guérison naturelle est coupée
     * ({@link Long#MAX_VALUE}).
     */
    public static long naturalRemaining(long sinceGameTime, long nowGameTime, int naturalMinutes) {
        if (naturalMinutes < 0) {
            throw new IllegalArgumentException("durée invalide : " + naturalMinutes);
        }
        if (naturalMinutes == 0) {
            return Long.MAX_VALUE;
        }
        long full = naturalMinutes * TICKS_PER_MINUTE;
        long done = Math.max(0L, nowGameTime - sinceGameTime);
        return Math.max(0L, full - done);
    }

    /**
     * L'instant de départ à donner au plâtre : le compte du plâtre garde l'avance de la guérison naturelle (une
     * fracture qui allait guérir dans 10 minutes ne repart pas pour 60), sans jamais attendre plus que le plâtre.
     */
    public static long castStart(long fractureSince, long nowGameTime, int naturalMinutes, int castMinutes) {
        long natural = naturalRemaining(fractureSince, nowGameTime, naturalMinutes);
        long full = castMinutes * TICKS_PER_MINUTE;
        return natural >= full ? nowGameTime : nowGameTime - (full - natural);
    }

    /** L'instant de départ après une nuit dormie : la fracture a {@code bonusMinutes} de plus derrière elle. */
    public static long afterSleep(long sinceGameTime, int bonusMinutes) {
        if (bonusMinutes < 0) {
            throw new IllegalArgumentException("bonus invalide : " + bonusMinutes);
        }
        return sinceGameTime - bonusMinutes * TICKS_PER_MINUTE;
    }

    /** Les doses comptées après une de plus. */
    public static int dose(int doses, int max) {
        return Math.min(Math.max(0, max), Math.max(0, doses) + 1);
    }
}
