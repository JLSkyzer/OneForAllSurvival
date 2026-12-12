package dev.oneforallsurvival.hospital.surgery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AnesthesiaRulesTest {

    private static final int MAX = 6000;
    private static final int ABANDON = 600;

    @Test
    void leMedecinAbsentCompteEtSonRetourRemetAZero() {
        assertEquals(1, AnesthesiaRules.absentTicks(0, true, false));
        assertEquals(1, AnesthesiaRules.absentTicks(0, false, true));
        assertEquals(42, AnesthesiaRules.absentTicks(41, true, true));
        assertEquals(0, AnesthesiaRules.absentTicks(599, false, false));
    }

    @Test
    void leCourantRemetAZeroEtSaCoupureCompte() {
        assertEquals(0, AnesthesiaRules.unpoweredTicks(5000, true));
        assertEquals(5001, AnesthesiaRules.unpoweredTicks(5000, false));
    }

    @Test
    void reveilAuDelaiDAbandon() {
        assertFalse(AnesthesiaRules.mustWake(0, MAX, ABANDON - 1, ABANDON));
        assertTrue(AnesthesiaRules.mustWake(0, MAX, ABANDON, ABANDON));
    }

    @Test
    void uneCoupureNAbandonnePasMaisLeGardeFouJoueACinqMinutes() {
        assertFalse(AnesthesiaRules.mustWake(ABANDON * 2, MAX, 0, ABANDON));
        assertFalse(AnesthesiaRules.mustWake(MAX - 1, MAX, 0, ABANDON));
        assertTrue(AnesthesiaRules.mustWake(MAX, MAX, 0, ABANDON));
    }
}
