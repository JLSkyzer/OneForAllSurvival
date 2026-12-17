package dev.oneforallsurvival.substance;

/**
 * L'ivresse (feature 132), sans Minecraft : le palier se lit dans le temps d'effet restant, un palier par tranche
 * entamée. Ainsi un verre monte d'exactement un palier et l'ivresse redescend d'un palier par tranche écoulée.
 */
public final class IntoxicationRules {

    public static final int MAX_LEVEL = 5;

    private IntoxicationRules() {}

    public static int level(int remaining, int levelTicks) {
        return remaining <= 0 ? 0 : Math.min(MAX_LEVEL, (remaining + levelTicks - 1) / levelTicks);
    }

    /** Le temps restant après un verre de {@code steps} paliers. */
    public static int afterDrink(int remaining, int steps, int levelTicks) {
        return Math.min(MAX_LEVEL * levelTicks, Math.max(0, remaining) + steps * levelTicks);
    }

    /** Le temps restant après un café : un palier de moins. */
    public static int afterCoffee(int remaining, int levelTicks) {
        return Math.max(0, remaining - levelTicks);
    }
}
