package dev.oneforallsurvival.substance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SubstanceRulesTest {

    private static final int STEP = 2400;

    @Test
    void chaqueVerreMonteDExactementSonNombreDePaliers() {
        int ticks = 0;
        for (int level = 1; level <= 4; level++) {
            ticks = IntoxicationRules.afterDrink(ticks, 1, STEP);
            assertEquals(level, IntoxicationRules.level(ticks, STEP));
        }
        assertEquals(2, IntoxicationRules.level(IntoxicationRules.afterDrink(0, 2, STEP), STEP));
        assertEquals(5, IntoxicationRules.level(IntoxicationRules.afterDrink(5 * STEP, 2, STEP), STEP), "plafond");
    }

    @Test
    void unPalierTombeTousLesDeuxMinutes() {
        int ticks = IntoxicationRules.afterDrink(IntoxicationRules.afterDrink(0, 2, STEP), 1, STEP);
        assertEquals(3, IntoxicationRules.level(ticks - STEP + 1, STEP));
        assertEquals(2, IntoxicationRules.level(ticks - STEP, STEP));
        assertEquals(1, IntoxicationRules.level(ticks - 2 * STEP, STEP));
        assertEquals(0, IntoxicationRules.level(ticks - 3 * STEP, STEP));
    }

    @Test
    void leCafeOteUnPalier() {
        assertEquals(1, IntoxicationRules.level(IntoxicationRules.afterCoffee(2 * STEP, STEP), STEP));
        assertEquals(0, IntoxicationRules.afterCoffee(10, STEP));
    }

    @Test
    void uneDoseSurUneMonteeNAjouteRien() {
        assertFalse(DustRules.dose(true, false, 0).starts());
    }

    @Test
    void uneDosePendantLaDescenteAllongeLaSuivanteDeTroisMinutes() {
        DustRules.Dose first = DustRules.dose(false, false, 0);
        assertTrue(first.starts());
        assertEquals(3600, first.nextCrash());
        DustRules.Dose second = DustRules.dose(false, true, first.nextCrash());
        assertEquals(7200, second.nextCrash());
        assertEquals(10800, DustRules.dose(false, true, second.nextCrash()).nextCrash(), "cumulatif");
    }
}
