package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LastBlowTest {

    @Test
    void unCoupSeLitJusqu_AuDelai() {
        assertTrue(LastBlow.fresh(1000, 1000, 30));
        assertTrue(LastBlow.fresh(0, 30 * 60 * 20, 30));
        assertFalse(LastBlow.fresh(0, 30 * 60 * 20 + 1, 30));
    }

    @Test
    void unCoupDuFuturNeSeLitPas() {
        assertFalse(LastBlow.fresh(500, 400, 30));
    }
}
