package dev.oneforallsurvival.farm.greenhouse;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GreenhouseGrowthTest {

    @Test
    void doublingAddsTheVanillaRateOnce() {
        // 64 cultures, vitesse 3 : 64 x 3 / 4096 = 0,046875 tick en plus par tick (le double de la vanille, une fois ajoutée)
        assertEquals(0.046875, GreenhouseGrowth.perTick(64, 2.0, 3), 1e-12);
    }

    @Test
    void noBonusWithoutMultiplierCropsOrSpeed() {
        assertEquals(0.0, GreenhouseGrowth.perTick(64, 1.0, 3));
        assertEquals(0.0, GreenhouseGrowth.perTick(0, 2.0, 3));
        assertEquals(0.0, GreenhouseGrowth.perTick(64, 2.0, 0));
    }

    @Test
    void theCapBoundsWhatIsGivenPerTick() {
        assertEquals(0, GreenhouseGrowth.due(0.99, 4));
        assertEquals(3, GreenhouseGrowth.due(3.5, 4));
        assertEquals(4, GreenhouseGrowth.due(40.0, 4));
        assertEquals(0, GreenhouseGrowth.due(40.0, 0));
    }

    @Test
    void theBacklogNeverExceedsOneCap() {
        assertEquals(0.5, GreenhouseGrowth.carry(3.5, 3, 4), 1e-12);
        assertEquals(4.0, GreenhouseGrowth.carry(400.0, 4, 4), 1e-12);
    }
}
