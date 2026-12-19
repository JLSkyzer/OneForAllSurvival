package dev.oneforallsurvival.medical;

/** La lave tue après un long séjour (règle pure, lue par {@link WoundEvents}). */
public final class LavaRules {

    private LavaRules() {}

    /** Reste-t-on assez longtemps dans la lave pour qu'elle tue ? {@code seconds} à 0 : jamais. */
    public static boolean lethal(int ticksInLava, int seconds) {
        return seconds > 0 && ticksInLava >= seconds * 20;
    }

    /** Les tics d'affilée après un tic de plus : dans la lave on compte, dehors on décompte d'un tic jusqu'à zéro. */
    public static int next(int ticksInLava, boolean inLava) {
        return inLava ? ticksInLava + 1 : Math.max(0, ticksInLava - 1);
    }
}
