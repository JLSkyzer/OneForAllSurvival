package dev.oneforallsurvival.casino.fairness;

import java.util.Arrays;
import java.util.Comparator;
import java.util.stream.IntStream;

/**
 * La preuve d'équité (cahier du casino, feature 123). Pour chaque partie, on place le résultat obtenu dans la loi des résultats
 * d'un jeu honnête <b>sachant les mises et l'état du jeu au moment du tirage</b> : {@code F(x) = P(X &lt; x) + P(X = x) / 2}.
 * L'écart {@code F(x) - 1/2} a une moyenne nulle et une variance connue exactement si le jeu est honnête, quelles que soient la
 * façon de miser et la hauteur des gains (l'écart reste entre -1/2 et +1/2 : un jackpot ne fait pas basculer le verdict). La
 * somme {@code S} des écarts, de variance {@code V}, est jugée par la borne de Bernstein : {@code z = S / racine(V + |S| / 6)}.
 * Contrairement à l'approximation normale, elle reste vraie pour des gains rares (numéros pleins) : un jeu honnête dépasse
 * {@code |z| >= 4,5} moins d'une fois sur dix mille, quelles que soient les mises.
 */
public final class FairMath {

    /** À partir de cet écart, « écart suspect ». */
    public static final double SUSPECT_Z = 3.0D;
    /** À partir de cet écart, « écart anormal ». */
    public static final double ABNORMAL_Z = 4.5D;
    /** Un joueur gagne « trop » à partir de cet écart (dans son sens seulement). */
    public static final double WINNER_Z = 4.0D;
    /** En dessous, pas de verdict : trop peu de parties. */
    public static final int MIN_ROUNDS = 30;
    public static final int MIN_PLAYER_ROUNDS = 20;

    public enum Verdict { TOO_FEW, NORMAL, SUSPECT, ABNORMAL }

    /** La somme des écarts et de leurs variances. */
    public record Score(double dev, double var) {
        public static final Score ZERO = new Score(0.0D, 0.0D);

        public Score plus(Score other) {
            return new Score(dev + other.dev, var + other.var);
        }

        public Score minus(Score other) {
            return new Score(dev - other.dev, var + other.var);
        }

        /** Chaque écart centré reste sous 1/2 : d'où le terme {@code |S| / 6} de la borne de Bernstein. */
        public double z() {
            return var < 1.0E-9D ? 0.0D : dev / Math.sqrt(var + Math.abs(dev) / 6.0D);
        }
    }

    private FairMath() {}

    /**
     * Le score du résultat {@code observed} dans la loi donnée : la valeur {@code values[i]} a le poids {@code weights[i]}.
     */
    public static Score score(long[] values, long[] weights, long observed) {
        int[] order = IntStream.range(0, values.length).boxed()
                .sorted(Comparator.comparingLong((Integer i) -> values[i])).mapToInt(Integer::intValue).toArray();
        double total = Arrays.stream(weights).sum();
        if (total <= 0.0D) {
            return Score.ZERO;
        }
        double below = 0.0D;
        double dev = 0.0D;
        double var = 0.0D;
        boolean found = false;
        int i = 0;
        while (i < order.length) {
            long value = values[order[i]];
            double weight = 0.0D;
            while (i < order.length && values[order[i]] == value) {
                weight += weights[order[i++]];
            }
            if (weight <= 0.0D) {
                continue;
            }
            double mid = (below + weight / 2.0D) / total - 0.5D;
            var += weight / total * mid * mid;
            if (value == observed) {
                dev = mid;
                found = true;
            }
            below += weight;
        }
        return found ? new Score(dev, var) : Score.ZERO;
    }

    /** Des deux mesures d'un même jeu, celle qui s'écarte le plus d'un jeu honnête. */
    public static Score strongest(Score a, Score b) {
        return Math.abs(b.z()) > Math.abs(a.z()) ? b : a;
    }

    public static Verdict verdict(Score score, int rounds) {
        if (rounds < MIN_ROUNDS) {
            return Verdict.TOO_FEW;
        }
        double z = Math.abs(score.z());
        return z >= ABNORMAL_Z ? Verdict.ABNORMAL : z >= SUSPECT_Z ? Verdict.SUSPECT : Verdict.NORMAL;
    }
}
