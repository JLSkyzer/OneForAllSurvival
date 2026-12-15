package dev.oneforallsurvival.police.evidence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StainRulesTest {

    @Test
    void perime() {
        assertFalse(StainRules.expired(0, 120 * 60 * 20, 120));
        assertTrue(StainRules.expired(0, 120 * 60 * 20 + 1, 120));
    }

    @Test
    void rayon() {
        assertTrue(StainRules.within(12, 0, 0, 12));
        assertFalse(StainRules.within(12, 1, 0, 12));
        assertTrue(StainRules.within(6, 6, 6, 12));
    }

    @Test
    void heureApproximative() {
        long five = 5 * 60_000L;
        assertEquals(0, StainRules.approximate(1_000, 5));
        assertEquals(five, StainRules.approximate(five - 1_000, 5));
        assertEquals(2 * five, StainRules.approximate(2 * five + 149_000, 5));
        assertEquals(3 * five, StainRules.approximate(2 * five + 150_000, 5));
    }
}
