package dev.oneforallsurvival.casino.fairness;

import dev.oneforallsurvival.casino.slots.SlotOdds;
import dev.oneforallsurvival.casino.slots.SlotPaytable;
import dev.oneforallsurvival.casino.slots.SlotSymbol;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;

/**
 * La triche (cahier du casino, feature 122). Chaque fonction reçoit le générateur sûr du jeu (« un entier de 0 à la borne
 * exclue », remplaçable aux essais) : un jeu honnête tire exactement comme avant ; un jeu truqué, avec une probabilité qui
 * dépend de la force, penche d'un côté. Rien ne se voit à l'écran : seule la répartition des résultats change.
 */
public final class Rigging {

    private static final int SCALE = 1_000;

    private Rigging() {}

    private static boolean chance(IntUnaryOperator random, int permille) {
        return random.applyAsInt(SCALE) < permille;
    }

    private static int permille(RigSetting.Strength strength, int light, int medium, int strong) {
        return switch (strength) {
            case LIGHT -> light;
            case MEDIUM -> medium;
            case STRONG -> strong;
        };
    }

    // --- Roulette ----------------------------------------------------------------------------------------------------

    /**
     * Le numéro. {@code all} : ce que rapportent toutes les mises pour chaque numéro ; {@code target} : ce que rapportent
     * les mises du joueur désigné (tableau de zéros s'il n'a rien misé).
     */
    public static int roulette(RigSetting setting, long[] all, long[] target, IntUnaryOperator random) {
        int number = random.applyAsInt(all.length);
        if (setting.mode() == RigSetting.Mode.HOUSE && chance(random, permille(setting.strength(), 150, 400, 900))) {
            int other = random.applyAsInt(all.length);
            return all[other] < all[number] ? other : number;
        }
        if (setting.mode() == RigSetting.Mode.PLAYER && chance(random, permille(setting.strength(), 40, 150, 350))) {
            List<Integer> winning = new ArrayList<>();
            for (int n = 0; n < target.length; n++) {
                if (target[n] > 0L) {
                    winning.add(n);
                }
            }
            if (!winning.isEmpty()) {
                return winning.get(random.applyAsInt(winning.size()));
            }
        }
        return number;
    }

    // --- Machine à sous ----------------------------------------------------------------------------------------------

    /** Le taux de retour total visé quand le casino triche, en pour cent (cahier : jusqu'à 70 % en fort). */
    public static int houseReturnPercent(RigSetting.Strength strength) {
        return switch (strength) {
            case LIGHT -> 86;
            case MEDIUM -> 80;
            case STRONG -> 70;
        };
    }

    private static long multiple(SlotSymbol[] s) {
        SlotPaytable.Win win = SlotPaytable.evaluate(s);
        return win.jackpot() ? Long.MAX_VALUE : win.multiple();
    }

    /**
     * Les trois symboles. {@code jackpotPermille} : la part des mises qui va à la cagnotte, déjà comprise dans le taux de
     * retour total.
     */
    public static SlotSymbol[] slots(RigSetting setting, UUID player, SlotOdds honest, int jackpotPermille,
            IntUnaryOperator random) {
        if (setting.mode() == RigSetting.Mode.HOUSE) {
            long target = Math.max(0L, houseReturnPercent(setting.strength()) * 100L - jackpotPermille * 10L);
            SlotOdds low = SlotOdds.forBaseReturn(target);
            // Jamais plus généreux que le réglage de l'équipe.
            return (low.baseReturn() < honest.baseReturn() ? low : honest).draw(random);
        }
        SlotSymbol[] drawn = honest.draw(random);
        if (setting.favours(player) && chance(random, permille(setting.strength(), 150, 420, 750))) {
            SlotSymbol[] other = honest.draw(random);
            return multiple(other) > multiple(drawn) ? other : drawn;
        }
        return drawn;
    }

    // --- Duel de dés -------------------------------------------------------------------------------------------------

    /** Les deux faces d'un lancer, rendues l'une après l'autre ; le joueur désigné peut garder la meilleure de deux paires. */
    public static IntSupplier dice(RigSetting setting, UUID player, IntSupplier faces, IntUnaryOperator random) {
        if (!setting.favours(player)) {
            return faces;
        }
        int[] pair = new int[2];
        int[] next = {2};
        return () -> {
            if (next[0] >= 2) {
                pair[0] = faces.getAsInt();
                pair[1] = faces.getAsInt();
                if (chance(random, permille(setting.strength(), 200, 450, 900))) {
                    int a = faces.getAsInt();
                    int b = faces.getAsInt();
                    if (a + b > pair[0] + pair[1]) {
                        pair[0] = a;
                        pair[1] = b;
                    }
                }
                next[0] = 0;
            }
            return pair[next[0]++];
        };
    }

    // --- Blackjack ---------------------------------------------------------------------------------------------------

    /**
     * La place, dans le sabot restant, de la carte à donner à {@code owner} (nul : la banque). 0 : la carte du dessus, comme
     * dans un jeu honnête.
     */
    public static int cardOffset(RigSetting setting, UUID owner, List<Integer> hand, int remaining,
            IntUnaryOperator shoeCard, IntUnaryOperator random) {
        boolean favoured = setting.mode() == RigSetting.Mode.HOUSE ? owner == null : setting.favours(owner);
        if (!favoured || remaining < 2 || !chance(random, permille(setting.strength(), 120, 350, 700))) {
            return 0;
        }
        int best = 0;
        int candidates = setting.strength() == RigSetting.Strength.STRONG ? 3 : 2;
        for (int i = 1; i < candidates; i++) {
            int other = random.applyAsInt(remaining);
            if (GameScores.cardQuality(hand, shoeCard.applyAsInt(other))
                    > GameScores.cardQuality(hand, shoeCard.applyAsInt(best))) {
                best = other;
            }
        }
        return best;
    }
}
