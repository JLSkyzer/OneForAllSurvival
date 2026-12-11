package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ConsolidationRulesTest {

    private static final long PLEIN = 60 * 1200L;

    @Test
    void leTempsDuMondeCompteConnecteOuNon() {
        assertEquals(PLEIN, ConsolidationRules.remaining(1000, 1000, 60, 0, 6));
        assertEquals(1, ConsolidationRules.remaining(1000, 1000 + PLEIN - 1, 60, 0, 6));
        assertEquals(0, ConsolidationRules.remaining(1000, 1000 + PLEIN, 60, 0, 6));
        assertEquals(0, ConsolidationRules.remaining(1000, 1000 + 10 * PLEIN, 60, 0, 6), "jamais négatif");
        assertEquals(PLEIN, ConsolidationRules.remaining(5000, 100, 60, 0, 6), "temps reculé : jamais plus que plein");
    }

    @Test
    void chaqueDoseOteSonMorceauSansPasserSousZero() {
        assertEquals(PLEIN - 6 * 1200L, ConsolidationRules.remaining(0, 0, 60, 1, 6));
        assertEquals(PLEIN - 18 * 1200L - 100, ConsolidationRules.remaining(0, 100, 60, 3, 6));
        assertEquals(0, ConsolidationRules.remaining(0, 0, 10, 3, 6));
        assertThrows(IllegalArgumentException.class, () -> ConsolidationRules.remaining(0, 0, 60, -1, 6));
        assertThrows(IllegalArgumentException.class, () -> ConsolidationRules.remaining(0, 0, 60, 0, -6));
    }

    @Test
    void lesDosesSontPlafonnees() {
        assertEquals(1, ConsolidationRules.dose(0, 3));
        assertEquals(3, ConsolidationRules.dose(2, 3));
        assertEquals(3, ConsolidationRules.dose(3, 3));
        assertEquals(0, ConsolidationRules.dose(0, 0));
    }
}
