package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** La convalescence ne se cumule pas ({@link ConvalescenceRules}) : le plus grand, jamais la somme. */
class ConvalescenceRulesTest {

    private static final int FULL = 6000;

    @Test
    void sansConvalescenceEnCoursLaDureeEstPleine() {
        assertEquals(FULL, ConvalescenceRules.durationAfter(0, FULL));
    }

    @Test
    void uneConvalescenceEnCoursEstRemiseAuPleinPasAdditionnee() {
        assertEquals(FULL, ConvalescenceRules.durationAfter(2000, FULL));
        assertEquals(FULL, ConvalescenceRules.durationAfter(FULL - 1, FULL));
    }

    @Test
    void uneConvalescenceDejaPleineResteLaMeme() {
        assertEquals(FULL, ConvalescenceRules.durationAfter(FULL, FULL));
    }

    @Test
    void unReglageRaccourciNeCoupePasLeResteEnCours() {
        assertEquals(9000, ConvalescenceRules.durationAfter(9000, FULL));
    }

    @Test
    void unResteNegatifCompteCommeAucun() {
        assertEquals(FULL, ConvalescenceRules.durationAfter(-5, FULL));
    }

    @Test
    void uneDureePleineNegativeEstRefusee() {
        assertThrows(IllegalArgumentException.class, () -> ConvalescenceRules.durationAfter(0, -1));
    }
}
