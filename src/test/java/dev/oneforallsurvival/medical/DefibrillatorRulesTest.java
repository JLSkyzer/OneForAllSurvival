package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.oneforallsurvival.medical.DefibrillatorRules.Refusal;
import org.junit.jupiter.api.Test;

/** Le choc de défibrillateur ({@link DefibrillatorRules}) : patient à terre, charge, délai, à leurs bornes. */
class DefibrillatorRulesTest {

    private static final int COST = 1000;

    @Test
    void unChocEstPermisAvecLaChargeJusteSuffisante() {
        assertEquals(Refusal.NONE, DefibrillatorRules.canShock(COST, COST, false, true));
        assertEquals(Refusal.NONE, DefibrillatorRules.canShock(3000, COST, false, true));
    }

    @Test
    void unPointSousLeCoutLeChocEstRefuse() {
        assertEquals(Refusal.EMPTY, DefibrillatorRules.canShock(COST - 1, COST, false, true));
        assertEquals(Refusal.EMPTY, DefibrillatorRules.canShock(0, COST, false, true));
    }

    @Test
    void leDelaiRefuseLeChoc() {
        assertEquals(Refusal.COOLDOWN, DefibrillatorRules.canShock(3000, COST, true, true));
    }

    @Test
    void unPatientDeboutEstRefuseAvantToutLeReste() {
        assertEquals(Refusal.NOT_DOWNED, DefibrillatorRules.canShock(3000, COST, false, false));
        assertEquals(Refusal.NOT_DOWNED, DefibrillatorRules.canShock(0, COST, true, false));
    }

    @Test
    void leVideEstDitAvantLeDelai() {
        assertEquals(Refusal.EMPTY, DefibrillatorRules.canShock(0, COST, true, true));
    }
}
