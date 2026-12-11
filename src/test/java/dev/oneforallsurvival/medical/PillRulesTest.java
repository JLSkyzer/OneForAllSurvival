package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.oneforallsurvival.medical.PillRules.Outcome;
import org.junit.jupiter.api.Test;

class PillRulesTest {

    @Test
    void laPremierePriseAgit() {
        assertEquals(Outcome.EFFECT, PillRules.apply(-1, 0, 120));
        assertEquals(Outcome.EFFECT, PillRules.apply(-1, 5, 3600));
    }

    @Test
    void laMemeFamilleAttendSonEcartAuTicPres() {
        assertEquals(Outcome.NOTHING_NAUSEA, PillRules.apply(1000, 1000, 120));
        assertEquals(Outcome.NOTHING_NAUSEA, PillRules.apply(1000, 1000 + 2399, 120));
        assertEquals(Outcome.EFFECT, PillRules.apply(1000, 1000 + 2400, 120));
        assertEquals(Outcome.EFFECT, PillRules.apply(1000, 1000, 0));
        assertEquals(Outcome.EFFECT, PillRules.apply(1000, 10, 120), "temps reculé : la pilule agit");
        assertThrows(IllegalArgumentException.class, () -> PillRules.apply(0, 0, -1));
    }
}
