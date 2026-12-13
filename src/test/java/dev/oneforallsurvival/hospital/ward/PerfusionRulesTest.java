package dev.oneforallsurvival.hospital.ward;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PerfusionRulesTest {

    @Test
    void elleNeBaisseQuAvecUnPatientEtDuCourant() {
        assertEquals(99, PerfusionRules.tick(100, true, true));
        assertEquals(100, PerfusionRules.tick(100, false, true));
        assertEquals(100, PerfusionRules.tick(100, true, false));
        assertEquals(100, PerfusionRules.tick(100, false, false));
    }

    @Test
    void jamaisSousZero() {
        assertEquals(0, PerfusionRules.tick(1, true, true));
        assertEquals(0, PerfusionRules.tick(0, true, true));
        assertEquals(0, PerfusionRules.tick(-5, false, false));
    }
}
