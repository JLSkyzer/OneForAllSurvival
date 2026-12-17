package dev.oneforallsurvival.casino.fairness;

import dev.oneforallsurvival.casino.blackjack.BlackjackRules;
import dev.oneforallsurvival.casino.roulette.RouletteBet;
import dev.oneforallsurvival.casino.slots.SlotOdds;
import dev.oneforallsurvival.casino.slots.SlotPaytable;
import dev.oneforallsurvival.casino.slots.SlotSymbol;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Le score d'une partie de chaque jeu, contre la loi d'un jeu honnête (voir {@link FairMath}). */
public final class GameScores {

    /** Valeur de rang du jackpot, au-dessus de tout multiple. */
    private static final long JACKPOT_RANK = 1_000_000L;

    private GameScores() {}

    // --- Roulette ----------------------------------------------------------------------------------------------------

    /** Ce que ces mises rapportent (mise rendue comprise) pour chacun des 37 numéros. */
    public static long[] roulettePayouts(Map<RouletteBet, Long> bets) {
        long[] payouts = new long[RouletteBet.NUMBERS];
        bets.forEach((bet, units) -> {
            for (int n = 0; n < payouts.length; n++) {
                if (bet.covers(n)) {
                    payouts[n] += units * (bet.multiplier() + 1L);
                }
            }
        });
        return payouts;
    }

    public static FairMath.Score roulette(long[] payouts, int number) {
        long[] one = new long[payouts.length];
        java.util.Arrays.fill(one, 1L);
        return FairMath.score(payouts, one, payouts[number]);
    }

    public static double mean(long[] payouts) {
        return java.util.Arrays.stream(payouts).average().orElse(0.0D);
    }

    // --- Machine à sous ----------------------------------------------------------------------------------------------

    private static long rank(SlotSymbol a, SlotSymbol b, SlotSymbol c) {
        SlotPaytable.Win win = SlotPaytable.evaluate(a, b, c);
        return win.jackpot() ? JACKPOT_RANK : win.multiple();
    }

    private static int blanks(SlotSymbol a, SlotSymbol b, SlotSymbol c) {
        return (a == SlotSymbol.PLUM ? 1 : 0) + (b == SlotSymbol.PLUM ? 1 : 0) + (c == SlotSymbol.PLUM ? 1 : 0);
    }

    /** La mesure des gains : où le gain obtenu se place parmi les gains d'une machine honnête. */
    public static FairMath.Score slots(SlotOdds odds, SlotSymbol[] symbols) {
        return slotScore(odds, symbols, false);
    }

    /**
     * La mesure des rouleaux : d'abord le nombre de symboles vides (moins il y en a, mieux c'est), puis le gain. Une machine
     * réglée pour le casino sort plus de vides, ce que les seuls gains, trop dispersés, montrent mal sur 500 parties.
     */
    public static FairMath.Score slotReels(SlotOdds odds, SlotSymbol[] symbols) {
        return slotScore(odds, symbols, true);
    }

    private static long slotValue(SlotSymbol a, SlotSymbol b, SlotSymbol c, boolean reels) {
        return reels ? rank(a, b, c) - blanks(a, b, c) * 10L * JACKPOT_RANK : rank(a, b, c);
    }

    private static FairMath.Score slotScore(SlotOdds odds, SlotSymbol[] symbols, boolean reels) {
        SlotSymbol[] all = SlotSymbol.values();
        long[] values = new long[all.length * all.length * all.length];
        long[] weights = new long[values.length];
        int i = 0;
        for (SlotSymbol a : all) {
            for (SlotSymbol b : all) {
                for (SlotSymbol c : all) {
                    values[i] = slotValue(a, b, c, reels);
                    weights[i++] = (long) odds.weight(a) * odds.weight(b) * odds.weight(c);
                }
            }
        }
        return FairMath.score(values, weights, slotValue(symbols[0], symbols[1], symbols[2], reels));
    }

    // --- Duel de dés -------------------------------------------------------------------------------------------------

    private static final long[] SUMS = {2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12};
    private static final long[] SUM_WEIGHTS = {1, 2, 3, 4, 5, 6, 5, 4, 3, 2, 1};

    private static double sumDev(int sum) {
        return FairMath.score(SUMS, SUM_WEIGHTS, sum).dev();
    }

    /** Les scores d'un duel décidé : la partie entière (les deux lancers), puis chacun des deux. */
    public record Duel(FairMath.Score game, FairMath.Score first, FairMath.Score second) {}

    /**
     * Un duel n'est payé qu'une fois les totaux différents (les égalités se relancent) : la loi est celle des deux totaux
     * sachant qu'ils diffèrent. Les moyennes restent nulles (la loi de deux dés est symétrique).
     */
    public static Duel dice(int first, int second) {
        double total = 0.0D;
        double var = 0.0D;
        double own = 0.0D;
        for (int x = 0; x < SUMS.length; x++) {
            for (int y = 0; y < SUMS.length; y++) {
                if (x == y) {
                    continue;
                }
                double weight = SUM_WEIGHTS[x] * SUM_WEIGHTS[y];
                double a = sumDev((int) SUMS[x]);
                double b = sumDev((int) SUMS[y]);
                total += weight;
                var += weight * (a + b) * (a + b);
                own += weight * a * a;
            }
        }
        double a = sumDev(first);
        double b = sumDev(second);
        return new Duel(new FairMath.Score(a + b, var / total), new FairMath.Score(a, own / total),
                new FairMath.Score(b, own / total));
    }

    // --- Blackjack ---------------------------------------------------------------------------------------------------

    /** La qualité d'une carte pour la main qui la reçoit : le total obtenu, 0 si la main saute. */
    public static int cardQuality(List<Integer> hand, int card) {
        List<Integer> after = new ArrayList<>(hand);
        after.add(card);
        int total = BlackjackRules.total(after);
        return total > BlackjackRules.TARGET ? 0 : total;
    }

    /** {@code counts[c]} : le nombre de cartes {@code c} restant au sabot avant le tirage, la carte tirée comprise. */
    public static FairMath.Score card(int[] counts, List<Integer> hand, int card) {
        long[] values = new long[counts.length];
        long[] weights = new long[counts.length];
        for (int c = 0; c < counts.length; c++) {
            values[c] = counts[c] > 0 ? cardQuality(hand, c) : 0L;
            weights[c] = counts[c];
        }
        return FairMath.score(values, weights, cardQuality(hand, card));
    }
}
