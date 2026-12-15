package dev.oneforallsurvival.farm.greenhouse;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GreenhouseWaterTest {

    @Test
    void dryFarmlandTakesSevenPoints() {
        assertEquals(7, GreenhouseWater.points(0, 4000));
        assertEquals(3, GreenhouseWater.points(4, 4000));
        assertEquals(0, GreenhouseWater.points(7, 4000));
    }

    @Test
    void anEmptyOrShortTankGivesWhatItHas() {
        assertEquals(0, GreenhouseWater.points(0, 0));
        assertEquals(2, GreenhouseWater.points(0, 2));
    }
}
