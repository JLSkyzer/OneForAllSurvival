package dev.oneforallsurvival.hospital.ward;

/**
 * Les règles pures du repos au lit d'hôpital (lot M6, feature 44). Le lit soigne toutes les parties à la fois d'un peu de
 * vie par période ; un moniteur (ou une unité de tête de lit) et une perfusion raccourcissent la période, avec un plafond.
 * Le soin ne dépasse jamais le maximum d'une partie et ne baisse jamais rien. Le sommeil ordinaire de First Aid est
 * réduit d'autant que le serveur le règle ({@link #afterSleep}).
 */
public final class WardRules {

    /** Valeurs de départ (C1) : ×2 avec un moniteur, ×1,5 de plus avec une perfusion, jamais plus de ×3. */
    static final double MONITOR_FACTOR = 2.0;
    static final double IV_FACTOR = 1.5;
    static final double MAX_FACTOR = 3.0;

    private WardRules() {}

    public static double rate(boolean monitorPowered, boolean ivRunning, double base) {
        return rate(monitorPowered, ivRunning, base, MONITOR_FACTOR, IV_FACTOR, MAX_FACTOR);
    }

    /** La vitesse du repos : {@code base} multipliée par les bonus en cours, jamais plus de {@code maxFactor} fois. */
    public static double rate(boolean monitorPowered, boolean ivRunning, double base, double monitorFactor,
            double ivFactor, double maxFactor) {
        double factor = (monitorPowered ? monitorFactor : 1.0) * (ivRunning ? ivFactor : 1.0);
        return base * Math.min(factor, maxFactor);
    }

    /** La vie de chaque partie après {@code points} de soin : jamais au-dessus de son maximum, jamais en dessous d'avant. */
    public static float[] heal(float[] current, int[] max, double points) {
        if (current.length != max.length || Double.isNaN(points) || points < 0) {
            throw new IllegalArgumentException("soin impossible : " + points);
        }
        float[] out = new float[current.length];
        for (int i = 0; i < current.length; i++) {
            if (Float.isNaN(current[i])) {
                throw new IllegalArgumentException("vie de partie invalide");
            }
            out[i] = Math.max(current[i], (float) Math.min(max[i], current[i] + points));
        }
        return out;
    }

    /** Une partie au réveil : le soin du sommeil n'est gardé qu'à {@code kept} ; une perte pendant le réveil reste. */
    public static float afterSleep(float before, float after, double kept) {
        if (after <= before) {
            return after;
        }
        return (float) (before + (after - before) * Math.max(0.0, Math.min(1.0, kept)));
    }
}
