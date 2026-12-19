package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LavaRulesTest {

    @Test
    void laLaveTueApresLeDelaiSeulement() {
        assertFalse(LavaRules.lethal(0, 5));
        assertFalse(LavaRules.lethal(99, 5));
        assertTrue(LavaRules.lethal(100, 5));
        assertTrue(LavaRules.lethal(400, 5));
    }

    @Test
    void zeroSecondeNeTueJamais() {
        assertFalse(LavaRules.lethal(10_000, 0));
    }

    @Test
    void sortirDeLaLaveRamenePeuAPeuAZero() {
        assertEquals(101, LavaRules.next(100, true));
        assertEquals(99, LavaRules.next(100, false));
        assertEquals(0, LavaRules.next(0, false));
        int tics = 100;
        for (int i = 0; i < 100; i++) {
            tics = LavaRules.next(tics, false);
        }
        assertFalse(LavaRules.lethal(tics, 5));
    }
}
