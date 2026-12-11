package dev.oneforallsurvival.police;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class FineRulesTest {

    @Test
    void leLibelleLibreEstNettoye() {
        assertEquals(Optional.of("cVol"), FineRules.cleanLabel("  §cVol\n "));
        assertEquals(Optional.empty(), FineRules.cleanLabel(" § \t "));
        assertEquals(Optional.empty(), FineRules.cleanLabel(null));
        assertTrue(FineRules.cleanLabel("a".repeat(FineRules.LABEL_MAX)).isPresent());
        assertEquals(Optional.empty(), FineRules.cleanLabel("a".repeat(FineRules.LABEL_MAX + 1)));
    }

    @Test
    void leMontantLibreEstBorne() {
        assertFalse(FineRules.freeAmountOk(0L, 1000L));
        assertTrue(FineRules.freeAmountOk(1L, 1000L));
        assertTrue(FineRules.freeAmountOk(1000L, 1000L));
        assertFalse(FineRules.freeAmountOk(1001L, 1000L));
    }

    @Test
    void leMotifEnregistreRendSonLibelle() {
        assertEquals("Contravention : Vol", FineRules.reason("Vol"));
        assertEquals("Vol", FineRules.label("Contravention : Vol"));
        assertEquals("autre chose", FineRules.label("autre chose"));
    }
}
