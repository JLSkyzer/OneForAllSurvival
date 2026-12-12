package dev.oneforallsurvival.hospital.surgery;

/** Les règles pures de l'anesthésie (lot M5, tâche 9) : quand le patient se réveille sans que l'opération soit finie. */
public final class AnesthesiaRules {

    private AnesthesiaRules() {}

    /**
     * Les tics pendant lesquels le médecin a manqué : un de plus s'il est parti (trop loin, déconnecté, mort, à terre) ou
     * a perdu son rôle, zéro dès qu'il est là de nouveau.
     */
    public static int absentTicks(int previous, boolean doctorGone, boolean doctorRoleLost) {
        return doctorGone || doctorRoleLost ? previous + 1 : 0;
    }

    /** Les tics de courant d'affilée après lesquels une opération suspendue reprend (une seconde). */
    public static final int RESUME_TICKS = 20;

    /** Les tics de courant d'affilée : zéro dès qu'il manque. */
    public static int poweredTicks(int previous, boolean powered) {
        return powered ? Math.min(previous + 1, RESUME_TICKS) : 0;
    }

    /**
     * Les tics sans courant d'une opération (au-dessus de zéro : elle est suspendue). La suspension est immédiate ; la
     * reprise attend {@link #RESUME_TICKS} de courant d'affilée, sinon un fil qui finit de se vider ou une source trop
     * faible la ferait suspendre et reprendre plusieurs fois par seconde.
     */
    public static int unpoweredTicks(int previous, boolean powered, int poweredTicks) {
        if (!powered) {
            return previous + 1;
        }
        return poweredTicks >= RESUME_TICKS ? 0 : previous;
    }

    /**
     * Faut-il réveiller le patient ? Oui quand le médecin a manqué {@code abandonTicks}, ou quand l'anesthésie a duré
     * {@code maxTicksWithoutPower} d'affilée sans courant (garde-fou : une coupure seule n'abandonne pas l'opération).
     */
    public static boolean mustWake(int ticksWithoutPower, int maxTicksWithoutPower, int doctorAbsentTicks,
            int abandonTicks) {
        return doctorAbsentTicks >= abandonTicks || ticksWithoutPower >= maxTicksWithoutPower;
    }
}
