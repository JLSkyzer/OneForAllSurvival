package dev.oneforallsurvival.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class CountdownDrawTest {

    @Test
    void leDelaiResteEntreLesDeuxBornesEtLesAtteint() {
        Random random = new Random(1);
        long min = Long.MAX_VALUE;
        long max = 0;
        for (int i = 0; i < 100_000; i++) {
            long ticks = CountdownDraw.ticks(60, 80, random);
            assertTrue(ticks >= 1200 && ticks <= 1600, "hors bornes : " + ticks);
            min = Math.min(min, ticks);
            max = Math.max(max, ticks);
        }
        assertEquals(1200, min);
        assertEquals(1600, max);
    }

    @Test
    void unMaximumSousLeMinimumVautLeMinimum() {
        assertEquals(1800, CountdownDraw.ticks(90, 30, new Random(2)));
    }
}
