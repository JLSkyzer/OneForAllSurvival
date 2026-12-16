package dev.oneforallsurvival.casino.blackjack;

import java.util.List;

/**
 * Les règles du blackjack (cahier du casino, feature 118), sans Minecraft : la valeur des cartes et des mains, le blackjack, la
 * paire, le gain d'une main. Une carte est un entier de 0 à 51 : {@code rang = carte % 13} (0 = as, 1 à 9 = deux à dix,
 * 10 = valet, 11 = dame, 12 = roi) et {@code couleur = carte / 13} (0 = pique, 1 = cœur, 2 = carreau, 3 = trèfle).
 */
public final class BlackjackRules {

    public static final int CARDS = 52;
    public static final int ACE = 0;
    /** La banque tire tant qu'elle a moins que cela, puis reste (un 17 souple compris). */
    public static final int DEALER_STANDS_ON = 17;
    public static final int TARGET = 21;

    /** Ce qu'une main rapporte une fois la banque jouée. */
    public enum Outcome { WIN, BLACKJACK, PUSH, LOSE }

    private BlackjackRules() {}

    public static int rank(int card) {
        return card % 13;
    }

    public static int suit(int card) {
        return card / 13;
    }

    public static boolean valid(int card) {
        return card >= 0 && card < CARDS;
    }

    /** Valeur d'une carte : l'as vaut 11 ici (la main le ramène à 1 au besoin), les figures et le dix valent 10. */
    public static int points(int card) {
        int rank = rank(card);
        if (rank == ACE) {
            return 11;
        }
        return Math.min(rank + 1, 10);
    }

    /** Le meilleur total d'une main : le plus grand qui ne dépasse pas 21, sinon le plus petit. */
    public static int total(List<Integer> cards) {
        int sum = 0;
        int aces = 0;
        for (int card : cards) {
            sum += points(card);
            if (rank(card) == ACE) {
                aces++;
            }
        }
        while (sum > TARGET && aces > 0) {
            sum -= 10;
            aces--;
        }
        return sum;
    }

    /** Une main « souple » compte encore un as pour 11. */
    public static boolean soft(List<Integer> cards) {
        int sum = 0;
        int aces = 0;
        for (int card : cards) {
            sum += points(card);
            if (rank(card) == ACE) {
                aces++;
            }
        }
        while (sum > TARGET && aces > 0) {
            sum -= 10;
            aces--;
        }
        return aces > 0 && sum <= TARGET;
    }

    public static boolean bust(List<Integer> cards) {
        return total(cards) > TARGET;
    }

    /** Un blackjack : 21 en deux cartes (as et carte à 10). Le partage l'exclut : c'est l'appelant qui le sait. */
    public static boolean blackjack(List<Integer> cards) {
        return cards.size() == 2 && total(cards) == TARGET;
    }

    /** Deux cartes du même rang peuvent être partagées. */
    public static boolean pair(List<Integer> cards) {
        return cards.size() == 2 && rank(cards.get(0)) == rank(cards.get(1));
    }

    /** La carte visible de la banque est un as ou une carte à 10 : elle regarde sa carte cachée. */
    public static boolean dealerPeeks(int upCard) {
        return points(upCard) >= 10;
    }

    /** Le résultat d'une main contre la banque. {@code natural} : la main est un blackjack d'entrée (hors partage). */
    public static Outcome outcome(List<Integer> hand, boolean natural, List<Integer> dealer) {
        boolean dealerNatural = blackjack(dealer);
        if (natural) {
            return dealerNatural ? Outcome.PUSH : Outcome.BLACKJACK;
        }
        int mine = total(hand);
        if (mine > TARGET) {
            return Outcome.LOSE;
        }
        if (dealerNatural) {
            return Outcome.LOSE;
        }
        int theirs = total(dealer);
        if (theirs > TARGET || mine > theirs) {
            return Outcome.WIN;
        }
        return mine == theirs ? Outcome.PUSH : Outcome.LOSE;
    }

    /** Ce que le casino verse pour une mise de {@code stake} unités (mise rendue comprise). */
    public static long payout(Outcome outcome, long stake) {
        return switch (outcome) {
            case WIN -> stake * 2L;
            case BLACKJACK -> stake + stake * 3L / 2L;
            case PUSH -> stake;
            case LOSE -> 0L;
        };
    }
}
