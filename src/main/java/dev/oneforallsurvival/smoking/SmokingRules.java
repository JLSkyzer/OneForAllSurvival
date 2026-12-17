package dev.oneforallsurvival.smoking;

/**
 * Les chiffres communs à tout ce qui se fume (chicha, cigarette, cigare, pipe, drogue douce) : durée d'une aspiration,
 * taille du nuage, et le seuil d'excès (feature 128). Pur, sans Minecraft : éprouvé en JUnit.
 */
public final class SmokingRules {

    /** En dessous, le clic ne compte pas : ni bouffée, ni fumée. */
    public static final int MIN_DRAW_TICKS = 10;
    /** Le nuage cesse de grossir à 3 secondes d'aspiration. */
    public static final int MAX_DRAW_TICKS = 60;
    public static final int MIN_CLOUD = 6;
    public static final int MAX_CLOUD = 40;

    /** « Trop d'un coup » : {@value #EXCESS_PUFFS} bouffées en deux minutes. */
    public static final int EXCESS_PUFFS = 8;
    public static final int EXCESS_WINDOW_TICKS = 2 * 60 * 20;
    public static final int NAUSEA_TICKS = 8 * 20;
    public static final int NAUSEA_STEP_TICKS = 4 * 20;
    public static final int NAUSEA_MAX_TICKS = 30 * 20;

    private SmokingRules() {}

    public static boolean counts(int drawnTicks) {
        return drawnTicks >= MIN_DRAW_TICKS;
    }

    /** Le nombre de particules du nuage soufflé après {@code drawnTicks} d'aspiration. */
    public static int cloudSize(int drawnTicks) {
        int ticks = Math.max(0, Math.min(MAX_DRAW_TICKS, drawnTicks));
        return MIN_CLOUD + Math.round((MAX_CLOUD - MIN_CLOUD) * (ticks / (float) MAX_DRAW_TICKS));
    }

    /**
     * La durée de nausée après une bouffée, ou {@code 0} si elle n'en donne pas.
     *
     * @param puffsInWindow bouffées des deux dernières minutes, celle-ci comprise
     * @param current nausée restante, en ticks
     */
    public static int nausea(int puffsInWindow, int current) {
        if (puffsInWindow < EXCESS_PUFFS) {
            return 0;
        }
        if (current <= 0) {
            return NAUSEA_TICKS;
        }
        // Jamais raccourcir une nausée venue d'ailleurs et déjà plus longue que le plafond.
        return Math.max(current, Math.min(NAUSEA_MAX_TICKS, current + NAUSEA_STEP_TICKS));
    }
}
