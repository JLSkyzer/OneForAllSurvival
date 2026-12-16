package dev.oneforallsurvival.casino.slots;

import java.util.List;
import javax.annotation.Nullable;

/**
 * La table de gains de la machine à sous (cahier du casino, feature 120 : « une table de gains en données associe chaque
 * combinaison de symboles à un multiple de la mise »). Une seule ligne ne gagne : la première de la liste qui correspond,
 * de haut en bas ; une case nulle accepte n'importe quel symbole. Les trois diamants ne paient pas de multiple : ils gagnent le
 * jackpot progressif. La même table sert au calcul exact du taux de retour ({@link SlotOdds}) et au paiement : il n'y a
 * pas d'autre endroit où un gain est décidé.
 */
public final class SlotPaytable {

    /** @param multiple fois la mise (0 pour le jackpot) ; @param jackpot vrai si la ligne gagne la cagnotte */
    public record Rule(String id, @Nullable SlotSymbol first, @Nullable SlotSymbol second, @Nullable SlotSymbol third,
            int multiple, boolean jackpot) {

        boolean matches(SlotSymbol a, SlotSymbol b, SlotSymbol c) {
            return (first == null || first == a) && (second == null || second == b) && (third == null || third == c);
        }
    }

    /** Ce que rapporte une combinaison : un multiple de la mise, ou le jackpot. */
    public record Win(Rule rule, int multiple, boolean jackpot) {
        public boolean wins() {
            return jackpot || multiple > 0;
        }
    }

    private static final Win LOSS = new Win(null, 0, false);

    /** La table, de la combinaison la plus rare à la plus commune. */
    public static final List<Rule> RULES = List.of(
            new Rule("jackpot", SlotSymbol.DIAMOND, SlotSymbol.DIAMOND, SlotSymbol.DIAMOND, 0, true),
            new Rule("seven", SlotSymbol.SEVEN, SlotSymbol.SEVEN, SlotSymbol.SEVEN, 200, false),
            new Rule("bar", SlotSymbol.BAR, SlotSymbol.BAR, SlotSymbol.BAR, 80, false),
            new Rule("bell", SlotSymbol.BELL, SlotSymbol.BELL, SlotSymbol.BELL, 40, false),
            new Rule("lemon", SlotSymbol.LEMON, SlotSymbol.LEMON, SlotSymbol.LEMON, 20, false),
            new Rule("cherry3", SlotSymbol.CHERRY, SlotSymbol.CHERRY, SlotSymbol.CHERRY, 10, false),
            new Rule("cherry2", SlotSymbol.CHERRY, SlotSymbol.CHERRY, null, 3, false),
            new Rule("cherry1", SlotSymbol.CHERRY, null, null, 1, false));

    private SlotPaytable() {}

    public static Win evaluate(SlotSymbol a, SlotSymbol b, SlotSymbol c) {
        for (Rule rule : RULES) {
            if (rule.matches(a, b, c)) {
                return new Win(rule, rule.multiple(), rule.jackpot());
            }
        }
        return LOSS;
    }

    public static Win evaluate(SlotSymbol[] symbols) {
        return evaluate(symbols[0], symbols[1], symbols[2]);
    }

    /** Le plus gros multiple fixe de la table (hors jackpot). */
    public static int topMultiple() {
        return RULES.stream().filter(r -> !r.jackpot()).mapToInt(Rule::multiple).max().orElse(0);
    }
}
