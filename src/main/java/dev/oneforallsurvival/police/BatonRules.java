package dev.oneforallsurvival.police;

import dev.oneforallsurvival.fence.FenceRules;

/**
 * Les règles chiffrées de la matraque, sans Minecraft : chance d'étourdir qui monte avec les coups récents, et dégâts
 * bornés pour que la matraque ne tue jamais (mêmes contrats que {@link FenceRules}, jamais négatifs).
 */
public final class BatonRules {

    private BatonRules() {}

    /** Chance, en %, d'étourdir selon les coups déjà reçus de la même matraque dans la fenêtre : 25, 50, 75, 90, 90… */
    public static int stunPercent(int recentHits) {
        return stunPercent(recentHits, PoliceConfig.batonStunPercent(), PoliceConfig.batonStunStepPercent(),
                PoliceConfig.batonStunMaxPercent());
    }

    public static int stunPercent(int recentHits, int base, int step, int max) {
        long percent = (long) base + (long) step * Math.max(0, recentHits);
        return (int) Math.max(0, Math.min(max, percent));
    }

    /** Un tirage de 0 à 99 étourdit s'il est strictement sous la chance. */
    public static boolean stuns(int roll, int percent) {
        return roll < percent;
    }

    /** Dégâts du coup : {@code amount}, sans jamais laisser la vie sous {@code safeHealth} ; zéro quand on y est déjà. */
    public static float damageFor(float health, float amount, float safeHealth) {
        return FenceRules.damageFor(health, amount, safeHealth, false);
    }

    /**
     * Dégâts sous First Aid : le plus petit de la règle de la vie vanilla et de celle de la tête ou du torse le plus
     * faible, qui garde {@code limbMargin} point ({@code NaN} : membres illisibles, aucun dégât).
     */
    public static float damageForLimbs(float health, float weakestLimb, float amount, float safeHealth,
            float limbMargin) {
        return FenceRules.damageForLimbs(health, weakestLimb, amount, safeHealth, limbMargin);
    }

    /** Combien de coups de {@code hitTimes} (en tics) tombent dans les {@code windowTicks} qui précèdent {@code now}. */
    public static int recentHits(long[] hitTimes, long now, long windowTicks) {
        int count = 0;
        for (long time : hitTimes) {
            if (time <= now && now - time <= windowTicks) {
                count++;
            }
        }
        return count;
    }
}
