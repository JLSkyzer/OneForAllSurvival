package dev.oneforallsurvival.casino.slots;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntUnaryOperator;

/**
 * Les chances de la machine à sous (cahier du casino, feature 120 : « le serveur pondère les symboles pour atteindre le taux
 * de retour »). Chaque rouleau tire son symbole au poids, indépendamment des deux autres. Six symboles ont un poids fixe ; le
 * poids de la prune ({@link SlotSymbol#PLUM}), qui ne paie jamais, est ajusté : plus il est grand, moins la machine rend.
 *
 * <p>Tout est entier : le taux de retour de base est {@code numérateur / dénominateur} exact (somme sur les 343 combinaisons
 * du produit des poids multiplié par le multiple de la table de gains, sur le cube du poids total), jamais une estimation. Le
 * taux total d'une machine est ce taux de base plus la part des mises qui alimente le jackpot, qui est rendue en entier aux
 * gagnants du jackpot (la cagnotte ne se perd pas : voir {@link SlotMachine}).
 */
public final class SlotOdds {

    /** Les poids fixes (unités arbitraires), dans l'ordre de {@link SlotSymbol} ; la prune est réglable. */
    private static final int[] FIXED = {1800, 1000, 700, 500, 350, 250};
    /** Bornes du poids de la prune. */
    public static final int MIN_FILLER = 0;
    public static final int MAX_FILLER = 20_000;

    private static final Map<Integer, SlotOdds> CACHE = new ConcurrentHashMap<>();

    private final int filler;
    private final int[] weights = new int[SlotSymbol.values().length];
    private final long total;
    private final long baseNumerator;

    private SlotOdds(int filler) {
        this.filler = filler;
        long sum = 0L;
        for (int i = 0; i < FIXED.length; i++) {
            weights[i] = FIXED[i];
            sum += FIXED[i];
        }
        weights[SlotSymbol.PLUM.id()] = filler;
        sum += filler;
        this.total = sum;
        long numerator = 0L;
        for (SlotSymbol a : SlotSymbol.values()) {
            for (SlotSymbol b : SlotSymbol.values()) {
                for (SlotSymbol c : SlotSymbol.values()) {
                    SlotPaytable.Win win = SlotPaytable.evaluate(a, b, c);
                    if (win.multiple() > 0) {
                        numerator = Math.addExact(numerator, Math.multiplyExact(
                                Math.multiplyExact((long) weights[a.id()], weights[b.id()]) * weights[c.id()], win.multiple()));
                    }
                }
            }
        }
        this.baseNumerator = numerator;
    }

    /** Les chances avec ce poids de prune (de {@link #MIN_FILLER} à {@link #MAX_FILLER}). */
    public static SlotOdds withFiller(int filler) {
        int clamped = Math.max(MIN_FILLER, Math.min(MAX_FILLER, filler));
        return CACHE.computeIfAbsent(clamped, SlotOdds::new);
    }

    /**
     * Les chances dont le taux de retour de base est le plus proche de {@code targetTenThousandths} dix-millièmes de la mise
     * (9 000 = 90 %). Le taux de base décroît quand le poids de la prune croît : recherche par dichotomie, puis on garde le
     * plus proche des deux poids voisins. Une cible hors de portée donne la borne atteignable.
     */
    public static SlotOdds forBaseReturn(long targetTenThousandths) {
        int low = MIN_FILLER;
        int high = MAX_FILLER;
        // plus petit poids dont le taux de base est <= cible
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (withFiller(mid).baseTenThousandthsAtMost(targetTenThousandths)) {
                high = mid;
            } else {
                low = mid + 1;
            }
        }
        SlotOdds best = withFiller(low);
        if (low > MIN_FILLER) {
            SlotOdds above = withFiller(low - 1);
            // écarts relatifs à leur propre dénominateur : produit en croix
            if (above.distance(targetTenThousandths).multiply(java.math.BigInteger.valueOf(best.denominator()))
                    .compareTo(best.distance(targetTenThousandths).multiply(java.math.BigInteger.valueOf(above.denominator()))) < 0) {
                best = above;
            }
        }
        return best;
    }

    private boolean baseTenThousandthsAtMost(long target) {
        // numerateur / den <= target / 10000  <=>  numerateur * 10000 <= target * den
        return Math.multiplyExact(baseNumerator, 10_000L) <= Math.multiplyExact(target, denominator());
    }

    /** Écart à la cible multiplié par le dénominateur (à comparer par produit en croix). */
    private java.math.BigInteger distance(long target) {
        java.math.BigInteger left = java.math.BigInteger.valueOf(baseNumerator).multiply(java.math.BigInteger.valueOf(10_000L));
        java.math.BigInteger right = java.math.BigInteger.valueOf(target).multiply(java.math.BigInteger.valueOf(denominator()));
        return left.subtract(right).abs();
    }

    public int filler() {
        return filler;
    }

    public int weight(SlotSymbol symbol) {
        return weights[symbol.id()];
    }

    public long totalWeight() {
        return total;
    }

    /** Le dénominateur commun des probabilités : le cube du poids total. */
    public long denominator() {
        return Math.multiplyExact(Math.multiplyExact(total, total), total);
    }

    /** Numérateur exact du taux de retour de base (en multiples de la mise, jackpot exclu). */
    public long baseNumerator() {
        return baseNumerator;
    }

    /** Taux de retour de base, hors jackpot : 0,90 = 90 %. */
    public double baseReturn() {
        return (double) baseNumerator / (double) denominator();
    }

    /** Numérateur de la probabilité du jackpot (trois diamants) sur {@link #denominator()}. */
    public long jackpotNumerator() {
        long d = weights[SlotSymbol.DIAMOND.id()];
        return d * d * d;
    }

    public double jackpotProbability() {
        return (double) jackpotNumerator() / (double) denominator();
    }

    /** Probabilité qu'un tirage gagne quelque chose (jackpot compris). */
    public double hitFrequency() {
        long wins = 0L;
        for (SlotSymbol a : SlotSymbol.values()) {
            for (SlotSymbol b : SlotSymbol.values()) {
                for (SlotSymbol c : SlotSymbol.values()) {
                    if (SlotPaytable.evaluate(a, b, c).wins()) {
                        wins += (long) weights[a.id()] * weights[b.id()] * weights[c.id()];
                    }
                }
            }
        }
        return (double) wins / (double) denominator();
    }

    /** Un symbole selon son poids, pour un jet {@code roll} de 0 inclus à {@link #totalWeight()} exclu. */
    public SlotSymbol pick(int roll) {
        int left = roll;
        for (SlotSymbol symbol : SlotSymbol.values()) {
            left -= weights[symbol.id()];
            if (left < 0) {
                return symbol;
            }
        }
        return SlotSymbol.PLUM;
    }

    /** Tire les trois symboles, rouleau après rouleau, avec ce générateur (une fonction « un entier de 0 à la borne exclue »). */
    public SlotSymbol[] draw(IntUnaryOperator random) {
        return new SlotSymbol[] {pick(random.applyAsInt((int) total)), pick(random.applyAsInt((int) total)),
                pick(random.applyAsInt((int) total))};
    }
}
