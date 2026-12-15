package dev.oneforallsurvival.farm.cellar;

/**
 * Les règles de la cave, sans le monde : l'étage d'une meule, son vieillissement (double dans l'obscurité), le moment où
 * un vin oublié tourne, et l'attribution des piles d'un tonneau aux ingrédients d'une recette. Toutes les durées sont des
 * écarts de temps du monde, jamais un compteur qui avance tout seul : un bloc déchargé les retrouve à son retour.
 */
public final class CellarRules {

    private CellarRules() {}

    /** L'étage d'une meule dont l'âge cumulé est {@code age} : affinée à {@code agedAt}, vieille à {@code oldAt}. */
    public static CheeseStage stage(long age, long agedAt, long oldAt) {
        if (age >= oldAt) {
            return CheeseStage.OLD;
        }
        return age >= agedAt ? CheeseStage.AGED : CheeseStage.YOUNG;
    }

    /**
     * Ce qu'un intervalle de {@code delta} ticks ajoute à l'âge d'une meule : {@code delta} à la lumière, {@code delta ×
     * factor} dans le sombre. Jamais négatif (une horloge qui recule n'enlève rien), jamais au-delà de {@code Long.MAX_VALUE}.
     */
    public static long agingStep(long delta, boolean dark, int factor) {
        if (delta <= 0) {
            return 0;
        }
        if (!dark || factor <= 1) {
            return delta;
        }
        return delta > Long.MAX_VALUE / factor ? Long.MAX_VALUE : delta * factor;
    }

    /** Un endroit sombre et frais : la lumière de bloc et celle du ciel, brutes, sont toutes deux au plus {@code max}. */
    public static boolean isDark(int blockLight, int skyLight, int max) {
        return Math.max(blockLight, skyLight) <= max;
    }

    /**
     * Un produit fini est oublié quand {@code forgetAfter} ticks se sont écoulés depuis {@code finishedAt}. Sans délai
     * ({@code forgetAfter <= 0}) ou sans date de fin ({@code finishedAt == Long.MIN_VALUE}), jamais.
     */
    public static boolean forgotten(long now, long finishedAt, long forgetAfter) {
        return forgetAfter > 0 && finishedAt != Long.MIN_VALUE && now - finishedAt >= forgetAfter;
    }

    /** Il reste combien de ticks avant {@code until} à l'instant {@code now} (0 si c'est fait). */
    public static long remaining(long now, long until) {
        return until == Long.MIN_VALUE ? 0 : Math.max(0, until - now);
    }

    /**
     * Attribue les cases d'un poste aux ingrédients d'une recette : chaque case non vide doit servir un ingrédient
     * distinct qui l'accepte, avec assez d'objets ; chaque ingrédient doit avoir sa case. Une case en trop (un objet
     * que la recette ne demande pas) fait échouer l'attribution : le contenu doit être exactement celui de la recette.
     *
     * @param counts  les objets par case (0 = vide)
     * @param accepts {@code accepts[case][ingredient]} : l'ingrédient accepte-t-il l'objet de la case ?
     * @param need    les objets exigés par ingrédient
     * @return la case de chaque ingrédient, ou {@code null} si rien ne convient
     */
    public static int[] assign(int[] counts, boolean[][] accepts, int[] need) {
        int filled = 0;
        for (int count : counts) {
            if (count > 0) {
                filled++;
            }
        }
        if (filled != need.length) {
            return null;
        }
        int[] slotOf = new int[need.length];
        boolean[] used = new boolean[counts.length];
        return place(0, counts, accepts, need, slotOf, used) ? slotOf : null;
    }

    private static boolean place(int ingredient, int[] counts, boolean[][] accepts, int[] need, int[] slotOf,
            boolean[] used) {
        if (ingredient == need.length) {
            return true;
        }
        for (int slot = 0; slot < counts.length; slot++) {
            if (!used[slot] && counts[slot] >= need[ingredient] && need[ingredient] > 0 && accepts[slot][ingredient]) {
                used[slot] = true;
                slotOf[ingredient] = slot;
                if (place(ingredient + 1, counts, accepts, need, slotOf, used)) {
                    return true;
                }
                used[slot] = false;
            }
        }
        return false;
    }

    /**
     * La forme d'une recette lue dans un JSON : au moins un ingrédient et pas plus que les entrées du poste, une durée
     * positive, un délai d'oubli qui ne va qu'avec un produit de remplacement. Renvoie le défaut, ou {@code null}.
     */
    public static String shapeError(CellarStation station, int ingredients, int ticks, long forgetAfter,
            boolean hasForgottenResult) {
        if (ingredients < 1 || ingredients > station.inputs()) {
            return "de 1 à " + station.inputs() + " ingrédients pour ce poste : " + ingredients;
        }
        if (ticks < 1) {
            return "ticks doit être au moins 1 : " + ticks;
        }
        if (forgetAfter < 0 || (forgetAfter > 0) != hasForgottenResult) {
            return "forgotten_after et forgotten_result vont ensemble (délai positif et produit) : " + forgetAfter;
        }
        return null;
    }
}
