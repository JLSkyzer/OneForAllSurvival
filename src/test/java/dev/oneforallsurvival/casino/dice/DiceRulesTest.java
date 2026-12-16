package dev.oneforallsurvival.casino.dice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** Les règles pures du duel de dés : total, commission du casino, comparaison, tirage. */
class DiceRulesTest {

    @Test
    void totalOfTwoDice() {
        assertEquals(2, DiceRules.total(1, 1));
        assertEquals(12, DiceRules.total(6, 6));
        assertEquals(7, DiceRules.total(3, 4));
    }

    @Test
    void commissionIsFivePercentRoundedDownToAChip() {
        assertEquals(1L, DiceRules.commission(20L, 5), "5 % de 20 = 1");
        assertEquals(0L, DiceRules.commission(19L, 5), "5 % de 19 = 0,95, arrondi à 0");
        assertEquals(5L, DiceRules.commission(100L, 5));
        assertEquals(10L, DiceRules.commission(200L, 5));
        assertEquals(0L, DiceRules.commission(100L, 0), "commission à 0 %");
        assertEquals(100L, DiceRules.commission(100L, 100), "100 % garde tout le pot");
    }

    @Test
    void prizeIsPotMinusCommissionAndNothingIsCreated() {
        for (long pot = 2L; pot <= 400L; pot += 2L) {
            for (int percent = 0; percent <= 20; percent++) {
                long commission = DiceRules.commission(pot, percent);
                long prize = DiceRules.prize(pot, percent);
                assertEquals(pot, prize + commission, "le pot se partage sans reste ni création, pot=" + pot + " %=" + percent);
                assertTrue(prize >= 0L && commission >= 0L && commission <= pot);
            }
        }
    }

    @Test
    void percentIsClamped() {
        assertEquals(0, DiceRules.clampPercent(-5));
        assertEquals(100, DiceRules.clampPercent(250));
        assertEquals(5, DiceRules.clampPercent(5));
        assertEquals(0L, DiceRules.commission(100L, -3));
        assertEquals(100L, DiceRules.commission(100L, 900));
    }

    @Test
    void noPotNoCommission() {
        assertEquals(0L, DiceRules.commission(0L, 5));
        assertEquals(0L, DiceRules.commission(-10L, 5));
    }

    @Test
    void compareGivesTheHigherTotal() {
        assertEquals(1, DiceRules.compare(9, 7));
        assertEquals(-1, DiceRules.compare(5, 8));
        assertEquals(0, DiceRules.compare(6, 6));
    }

    @Test
    void validFaces() {
        assertFalse(DiceRules.validFace(0));
        assertTrue(DiceRules.validFace(1));
        assertTrue(DiceRules.validFace(6));
        assertFalse(DiceRules.validFace(7));
    }

    @Test
    void drawGivesFacesOneToSixAndAllOfThem() {
        Random random = new Random(42);
        int[] seen = new int[7];
        for (int i = 0; i < 6000; i++) {
            int face = DiceDraw.draw(random::nextInt);
            assertTrue(DiceRules.validFace(face), "face " + face);
            seen[face]++;
        }
        for (int face = 1; face <= 6; face++) {
            assertTrue(seen[face] > 800 && seen[face] < 1200, "la face " + face + " sort " + seen[face] + " fois sur 6000");
        }
    }

    @Test
    void drawMapsTheBoundsOfTheGenerator() {
        assertEquals(1, DiceDraw.draw(bound -> 0));
        assertEquals(6, DiceDraw.draw(bound -> bound - 1));
    }

    @Test
    void injectedSourceIsUsedThenRestored() {
        DiceDraw.useSource(bound -> 2);
        try {
            assertEquals(3, DiceDraw.nextFace());
        } finally {
            DiceDraw.useSource(null);
        }
        int face = DiceDraw.nextFace();
        assertTrue(DiceRules.validFace(face));
    }
}
