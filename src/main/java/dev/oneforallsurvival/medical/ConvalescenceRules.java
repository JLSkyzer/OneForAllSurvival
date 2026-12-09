package dev.oneforallsurvival.medical;

/**
 * La règle chiffrée de la convalescence (cahier, 45 ; lot M2, tâche 5) : elle ne se cumule pas. Un relevage qui arrive
 * pendant une convalescence en cours la remet à la durée pleine au plus, jamais à la somme des deux.
 */
public final class ConvalescenceRules {

    private ConvalescenceRules() {}

    /**
     * Durée de la convalescence après un relevage.
     *
     * @param remaining tics qu'il reste de la convalescence en cours (0 ou moins : aucune)
     * @param full tics d'une convalescence pleine (réglage {@code convalescenceSeconds})
     * @return le plus grand des deux, jamais leur somme
     */
    public static int durationAfter(int remaining, int full) {
        if (full < 0) {
            throw new IllegalArgumentException("durée pleine négative : " + full);
        }
        return Math.max(Math.max(remaining, 0), full);
    }
}
