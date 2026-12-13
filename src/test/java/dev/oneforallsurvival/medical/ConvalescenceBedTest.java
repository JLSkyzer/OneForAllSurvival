package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ConvalescenceBedTest {

    @Test
    void deuxTicsAuLitUnSeulAilleurs() {
        assertEquals(598, ConvalescenceRules.afterBedTick(600, true));
        assertEquals(599, ConvalescenceRules.afterBedTick(600, false));
    }

    @Test
    void jamaisSousZeroEtJamaisPlusLong() {
        assertEquals(0, ConvalescenceRules.afterBedTick(1, true));
        assertEquals(0, ConvalescenceRules.afterBedTick(0, true));
        assertEquals(0, ConvalescenceRules.afterBedTick(-1, false));
    }

    @Test
    void raccourcirDeCeQuOnAPasseAuLit() {
        assertEquals(580, ConvalescenceRules.shortenedBy(600, 20));
        assertEquals(0, ConvalescenceRules.shortenedBy(10, 20));
        assertEquals(600, ConvalescenceRules.shortenedBy(600, -5), "ne rallonge jamais");
    }
}
