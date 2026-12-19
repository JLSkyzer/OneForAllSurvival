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

    // --- Consolidation naturelle (demande de Killian du 19/12) ---------------------------------------------------

    private static final long CENT_VINGT = 120 * 1200L;

    @Test
    void uneFractureNonPlatreeSeConsolideSeuleAuBoutDeSonDelai() {
        assertEquals(CENT_VINGT, ConsolidationRules.naturalRemaining(1000, 1000, 120));
        assertEquals(1, ConsolidationRules.naturalRemaining(1000, 1000 + CENT_VINGT - 1, 120));
        assertEquals(0, ConsolidationRules.naturalRemaining(1000, 1000 + CENT_VINGT, 120));
        assertEquals(CENT_VINGT, ConsolidationRules.naturalRemaining(5000, 100, 120), "temps reculé : durée entière");
        assertEquals(Long.MAX_VALUE, ConsolidationRules.naturalRemaining(0, 10 * CENT_VINGT, 0), "0 : jamais");
        assertThrows(IllegalArgumentException.class, () -> ConsolidationRules.naturalRemaining(0, 0, -1));
    }

    @Test
    void lePlatreGardeLAvanceDeLaGuerisonNaturelle() {
        long soixante = 60 * 1200L;
        assertEquals(500, ConsolidationRules.castStart(100, 500, 120, 60), "fracture neuve : le plâtre part de maintenant");
        long now = 1_000_000;
        // La fracture a 110 min : il lui reste 10 min naturelles, moins que les 60 min du plâtre.
        long start = ConsolidationRules.castStart(now - 110 * 1200L, now, 120, 60);
        assertEquals(10 * 1200L, ConsolidationRules.remaining(start, now, 60, 0, 6));
        // La fracture a 30 min : il reste 90 min naturelles, plus que le plâtre : le plâtre accélère.
        assertEquals(now, ConsolidationRules.castStart(now - 30 * 1200L, now, 120, 60));
        assertEquals(soixante, ConsolidationRules.remaining(now, now, 60, 0, 6));
        assertEquals(now, ConsolidationRules.castStart(0, now, 0, 60), "guérison naturelle coupée : plâtre seul");
    }

    @Test
    void uneNuitRaccourcitLaConsolidation() {
        assertEquals(1000 - 30 * 1200L, ConsolidationRules.afterSleep(1000, 30));
        assertEquals(1000, ConsolidationRules.afterSleep(1000, 0));
        long now = 5_000_000;
        long since = ConsolidationRules.afterSleep(now, 30);
        assertEquals(90 * 1200L, ConsolidationRules.naturalRemaining(since, now, 120), "une nuit : 30 min de moins");
        assertEquals(30 * 1200L, ConsolidationRules.remaining(since, now, 60, 0, 6), "le plâtre aussi");
        assertThrows(IllegalArgumentException.class, () -> ConsolidationRules.afterSleep(0, -1));
    }
}
