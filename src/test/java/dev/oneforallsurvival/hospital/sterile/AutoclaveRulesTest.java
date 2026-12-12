package dev.oneforallsurvival.hospital.sterile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.hospital.sterile.AutoclaveRules.Refusal;
import org.junit.jupiter.api.Test;

/** Les règles chiffrées de l'autoclave (lot M5, tâche 7) : quand il tourne, quand il refuse, ce que coûte un cycle. */
class AutoclaveRulesTest {

    @Test
    void ilTourneAvecDeLEauDuCourantEtUnInstrumentSale() {
        assertEquals(Refusal.NONE, AutoclaveRules.canRun(250, 250, true, true));
        assertEquals(Refusal.NONE, AutoclaveRules.canRun(2000, 250, true, true));
    }

    @Test
    void sansInstrumentSaleIlNeFaitRien() {
        assertEquals(Refusal.NOTHING_DIRTY, AutoclaveRules.canRun(2000, 250, false, true));
        // Même sans eau ni courant : le premier motif est qu'il n'y a rien à faire.
        assertEquals(Refusal.NOTHING_DIRTY, AutoclaveRules.canRun(0, 250, false, false));
    }

    @Test
    void sansAssezDEauIlRefuse() {
        assertEquals(Refusal.NO_WATER, AutoclaveRules.canRun(249, 250, true, true));
        assertEquals(Refusal.NO_WATER, AutoclaveRules.canRun(0, 250, true, true));
        assertEquals(Refusal.NO_WATER, AutoclaveRules.canRun(0, 250, true, false));
    }

    @Test
    void sansCourantIlRefuseEnDernier() {
        assertEquals(Refusal.NO_POWER, AutoclaveRules.canRun(250, 250, true, false));
    }

    @Test
    void seulLeCasSansRefusPermetDeTravailler() {
        assertTrue(AutoclaveRules.canWork(250, 250, true));
        assertFalse(AutoclaveRules.canWork(249, 250, true));
        assertFalse(AutoclaveRules.canWork(250, 250, false));
    }

    @Test
    void lEauRestanteApresUnCycleNeDescendJamaisSousZero() {
        assertEquals(1750, AutoclaveRules.waterAfter(2000, 250));
        assertEquals(0, AutoclaveRules.waterAfter(250, 250));
        assertEquals(0, AutoclaveRules.waterAfter(100, 250));
    }

    @Test
    void unCycleSAcheveALaDuree() {
        assertFalse(AutoclaveRules.cycleDone(399, 400));
        assertTrue(AutoclaveRules.cycleDone(400, 400));
        assertTrue(AutoclaveRules.cycleDone(401, 400));
    }

    @Test
    void lePourcentageResteEntreZeroEtCent() {
        assertEquals(0, AutoclaveRules.percent(0, 400));
        assertEquals(50, AutoclaveRules.percent(200, 400));
        assertEquals(100, AutoclaveRules.percent(400, 400));
        assertEquals(100, AutoclaveRules.percent(900, 400));
        assertEquals(0, AutoclaveRules.percent(10, 0));
        assertEquals(0, AutoclaveRules.percent(-5, 400));
    }

    @Test
    void uneBouteilleSeVideSeulementSiLaCuveEtLaCaseDeSortieSuivent() {
        assertTrue(AutoclaveRules.canTakeBottle(1750, 2000, 250, true));
        assertFalse(AutoclaveRules.canTakeBottle(1751, 2000, 250, true), "la cuve déborderait");
        assertFalse(AutoclaveRules.canTakeBottle(0, 2000, 250, false), "la bouteille vide n'aurait pas de place");
    }
}
