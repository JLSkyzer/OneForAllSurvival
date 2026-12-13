package dev.oneforallsurvival.hospital.lying;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LyingRulesTest {

    private static final double MAX = 2.5;

    @Test
    void sAccroupirLibere() {
        assertTrue(LyingRules.mayLeave(true, false, 0.2, MAX));
    }

    @Test
    void sansAccroupirOnResteAllonge() {
        assertFalse(LyingRules.mayLeave(false, false, 0.0, MAX));
        assertFalse(LyingRules.mayLeave(false, false, 2.4, MAX));
    }

    @Test
    void sousAnesthesieAccroupirNeLiberePas() {
        assertFalse(LyingRules.mayLeave(true, true, 0.2, MAX));
        assertFalse(LyingRules.mayLeave(true, true, MAX, MAX));
    }

    @Test
    void tropLoinDuPointDAncrageLibere() {
        assertTrue(LyingRules.mayLeave(false, false, 2.51, MAX));
        assertTrue(LyingRules.mayLeave(false, true, 9.0, MAX));
        assertTrue(LyingRules.mayLeave(true, true, 2.6, MAX));
    }

    @Test
    void laBorneEstIncluse() {
        assertFalse(LyingRules.mayLeave(false, false, MAX, MAX));
    }

    @Test
    void endormiNiInventaireNiConteneurNiEcranDuMod() {
        assertTrue(LyingRules.hidesScreen(true, true, "net.minecraft.client.gui.screens.inventory.InventoryScreen"));
        assertTrue(LyingRules.hidesScreen(true, false, "dev.oneforallsurvival.phone.client.PhoneFallbackScreen"));
    }

    @Test
    void lesEcransDuJeuRestentEtToutResteOuvertEveille() {
        assertFalse(LyingRules.hidesScreen(true, false, "net.minecraft.client.gui.screens.ChatScreen"));
        assertFalse(LyingRules.hidesScreen(true, false, "net.minecraft.client.gui.screens.PauseScreen"));
        assertFalse(LyingRules.hidesScreen(false, true, "net.minecraft.client.gui.screens.inventory.InventoryScreen"));
        assertFalse(LyingRules.hidesScreen(false, false, "dev.oneforallsurvival.phone.client.PhoneFallbackScreen"));
    }
    @Test
    void laVueDuPatientPartDeLOreiller() {
        // Lit tourné au nord : le patient regarde au nord (les pieds), sa tête est au sud (z croissant).
        double[] north = LyingRules.pillowOffset(180f);
        assertEquals(0.0, north[0], 1e-9);
        assertEquals(-0.1, north[1], 1e-9);
        assertEquals(0.85, north[2], 1e-9);
        // Pieds à l'ouest (cap 90) : la tête est à l'est.
        double[] west = LyingRules.pillowOffset(90f);
        assertEquals(0.85, west[0], 1e-9);
        assertEquals(0.0, west[2], 1e-9);
    }
}
