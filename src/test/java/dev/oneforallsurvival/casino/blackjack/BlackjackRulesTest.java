package dev.oneforallsurvival.casino.blackjack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class BlackjackRulesTest {

    static final int A = 0;
    static final int J = 10;
    static final int Q = 11;
    static final int K = 12;

    /** Le rang « n » du jeu (2 à 10) comme numéro de carte. */
    static int n(int value) {
        return value - 1;
    }

    @Test
    void laValeurDesCartes() {
        assertEquals(11, BlackjackRules.points(A));
        assertEquals(2, BlackjackRules.points(n(2)));
        assertEquals(9, BlackjackRules.points(n(9)));
        assertEquals(10, BlackjackRules.points(n(10)));
        assertEquals(10, BlackjackRules.points(J));
        assertEquals(10, BlackjackRules.points(Q));
        assertEquals(10, BlackjackRules.points(K));
    }

    @Test
    void lAsVautOnzeOuUnSelonLeBesoin() {
        assertEquals(21, BlackjackRules.total(List.of(A, K)));
        assertEquals(12, BlackjackRules.total(List.of(A, A)));
        assertEquals(13, BlackjackRules.total(List.of(A, A, A)));
        assertEquals(12, BlackjackRules.total(List.of(A, n(5), n(6))));
        assertEquals(19, BlackjackRules.total(List.of(A, n(8))));
        assertEquals(17, BlackjackRules.total(List.of(A, n(6))));
        assertTrue(BlackjackRules.soft(List.of(A, n(6))));
        assertFalse(BlackjackRules.soft(List.of(A, n(6), K)));
        assertEquals(17, BlackjackRules.total(List.of(A, n(6), K)));
    }

    @Test
    void unBlackjackEstUn21EnDeuxCartes() {
        assertTrue(BlackjackRules.blackjack(List.of(A, K)));
        assertTrue(BlackjackRules.blackjack(List.of(J, A)));
        assertFalse(BlackjackRules.blackjack(List.of(n(7), n(7), n(7))), "trois cartes à 21 : pas un blackjack");
        assertFalse(BlackjackRules.blackjack(List.of(K, Q)));
    }

    @Test
    void uneMainQuiDepasse21EstPerdue() {
        assertTrue(BlackjackRules.bust(List.of(K, Q, n(2))));
        assertFalse(BlackjackRules.bust(List.of(K, Q, A)));
    }

    @Test
    void unePaireEstDeuxCartesDuMemeRang() {
        assertTrue(BlackjackRules.pair(List.of(K, K)));
        assertTrue(BlackjackRules.pair(List.of(n(8), n(8) + 13)));
        assertFalse(BlackjackRules.pair(List.of(K, Q)), "roi et dame : pas le même rang");
        assertFalse(BlackjackRules.pair(List.of(K, K, K)));
    }

    @Test
    void laCouleurEtLeRangVientDuNumero() {
        assertEquals(0, BlackjackRules.rank(13));
        assertEquals(1, BlackjackRules.suit(13));
        assertEquals(12, BlackjackRules.rank(51));
        assertEquals(3, BlackjackRules.suit(51));
        assertTrue(BlackjackRules.valid(0));
        assertTrue(BlackjackRules.valid(51));
        assertFalse(BlackjackRules.valid(52));
        assertFalse(BlackjackRules.valid(-1));
    }

    @Test
    void lesGainsDuCahier() {
        // main gagnante 1 contre 1, blackjack 3 contre 2, égalité rendue.
        assertEquals(20L, BlackjackRules.payout(BlackjackRules.Outcome.WIN, 10L));
        assertEquals(25L, BlackjackRules.payout(BlackjackRules.Outcome.BLACKJACK, 10L));
        assertEquals(10L, BlackjackRules.payout(BlackjackRules.Outcome.PUSH, 10L));
        assertEquals(0L, BlackjackRules.payout(BlackjackRules.Outcome.LOSE, 10L));
        assertEquals(12L, BlackjackRules.payout(BlackjackRules.Outcome.BLACKJACK, 5L), "mise impaire : la demi-unité reste au casino");
    }

    @Test
    void lesResultatsContreLaBanque() {
        List<Integer> d17 = List.of(K, n(7));
        List<Integer> dBust = List.of(K, n(6), n(8));
        assertEquals(BlackjackRules.Outcome.WIN, BlackjackRules.outcome(List.of(K, n(8)), false, d17));
        assertEquals(BlackjackRules.Outcome.PUSH, BlackjackRules.outcome(List.of(K, n(7)), false, d17));
        assertEquals(BlackjackRules.Outcome.LOSE, BlackjackRules.outcome(List.of(K, n(6)), false, d17));
        assertEquals(BlackjackRules.Outcome.LOSE, BlackjackRules.outcome(List.of(K, Q, n(2)), false, dBust), "la main qui saute perd même si la banque saute");
        assertEquals(BlackjackRules.Outcome.WIN, BlackjackRules.outcome(List.of(n(2), n(3)), false, dBust));
        assertEquals(BlackjackRules.Outcome.BLACKJACK, BlackjackRules.outcome(List.of(A, K), true, d17));
        assertEquals(BlackjackRules.Outcome.PUSH, BlackjackRules.outcome(List.of(A, K), true, List.of(A, Q)));
        assertEquals(BlackjackRules.Outcome.LOSE, BlackjackRules.outcome(List.of(K, n(5), n(6)), false, List.of(A, K)),
                "un 21 en trois cartes perd contre le blackjack de la banque");
    }

    @Test
    void laBanqueRegardeSaCarteSurUnAsOuUneCarteADix() {
        assertTrue(BlackjackRules.dealerPeeks(A));
        assertTrue(BlackjackRules.dealerPeeks(K));
        assertTrue(BlackjackRules.dealerPeeks(n(10)));
        assertFalse(BlackjackRules.dealerPeeks(n(9)));
    }
}
