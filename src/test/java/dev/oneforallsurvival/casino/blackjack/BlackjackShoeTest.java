package dev.oneforallsurvival.casino.blackjack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.SecureRandom;
import java.util.Random;
import org.junit.jupiter.api.Test;

class BlackjackShoeTest {

    @Test
    void leSabotAContientSixJeuxComplets() {
        BlackjackShoe shoe = BlackjackShoe.shuffled(new Random(7)::nextInt);
        int[] seen = new int[52];
        for (int i = 0; i < BlackjackShoe.SIZE; i++) {
            seen[shoe.draw()]++;
        }
        for (int card = 0; card < 52; card++) {
            assertEquals(6, seen[card], "carte " + card + " : six exemplaires dans six jeux");
        }
        assertEquals(312, BlackjackShoe.SIZE);
    }

    @Test
    void leSabotEstRemelangeAuxTroisQuarts() {
        BlackjackShoe shoe = BlackjackShoe.shuffled(new Random(1)::nextInt);
        assertEquals(234, BlackjackShoe.RESHUFFLE_AT);
        for (int i = 0; i < 233; i++) {
            shoe.draw();
        }
        assertFalse(shoe.needsShuffle(), "233 cartes sorties : pas encore");
        shoe.draw();
        assertTrue(shoe.needsShuffle(), "234 cartes sorties : les trois quarts");
        shoe.shuffle(new Random(2)::nextInt);
        assertFalse(shoe.needsShuffle());
        assertEquals(312, shoe.remaining());
    }

    @Test
    void deuxMelangesDifferentEtLeGenerateurSurFonctionne() {
        BlackjackShoe a = BlackjackShoe.shuffled(new Random(3)::nextInt);
        BlackjackShoe b = BlackjackShoe.shuffled(new Random(4)::nextInt);
        assertFalse(java.util.Arrays.equals(a.remainingCards(), b.remainingCards()));
        BlackjackShoe secure = BlackjackShoe.shuffled(new SecureRandom()::nextInt);
        assertEquals(312, secure.remaining());
        // Un mélange sans hasard (toujours la borne - 1) reste une permutation.
        BlackjackShoe fixed = BlackjackShoe.shuffled(bound -> bound - 1);
        int[] seen = new int[52];
        for (int card : fixed.remainingCards()) {
            seen[card]++;
        }
        for (int count : seen) {
            assertEquals(6, count);
        }
    }

    @Test
    void laPremiereCarteEstRepartieEquitablementSurBeaucoupDeMelanges() {
        // Chaque rang (13) doit ouvrir le sabot une fois sur 13 : khi-deux à 12 degrés de liberté, seuil à 0,1 % = 32,9.
        Random random = new Random(20261216L);
        int shuffles = 26_000;
        int[] first = new int[13];
        BlackjackShoe shoe = new BlackjackShoe();
        for (int i = 0; i < shuffles; i++) {
            shoe.shuffle(random::nextInt);
            first[BlackjackRules.rank(shoe.draw())]++;
        }
        double expected = shuffles / 13.0;
        double chi = 0;
        for (int count : first) {
            chi += (count - expected) * (count - expected) / expected;
        }
        assertTrue(chi < 32.9, "khi-deux " + chi);
    }

    @Test
    void stackMetLesProchainesCartesEnTete() {
        BlackjackShoe shoe = BlackjackShoe.shuffled(new Random(5)::nextInt);
        int after = shoe.remainingCards()[0];
        shoe.stack(9, 8, 7);
        assertEquals(9, shoe.draw());
        assertEquals(8, shoe.draw());
        assertEquals(7, shoe.draw());
        assertEquals(after, shoe.draw(), "le reste du sabot suit");
    }

    @Test
    void leSabotSauvegardeSeRelitIdentique() {
        BlackjackShoe shoe = BlackjackShoe.shuffled(new Random(6)::nextInt);
        for (int i = 0; i < 50; i++) {
            shoe.draw();
        }
        BlackjackShoe copy = new BlackjackShoe();
        copy.restore(shoe.remainingCards(), shoe.dealt());
        assertEquals(shoe.remaining(), copy.remaining());
        assertEquals(50, copy.dealt());
        assertEquals(shoe.draw(), copy.draw());
    }
}
