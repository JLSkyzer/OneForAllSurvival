package dev.oneforallsurvival.police;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** La charge du taser : un tir coûte {@code taserShotCost} ; sans ce compte, il ne part pas. */
class TaserRulesTest {

    @Test
    void unTirDemandeLaChargeEntiere() {
        assertTrue(TaserRules.canFire(1000, 1000), "juste assez");
        assertFalse(TaserRules.canFire(999, 1000), "il manque un FE");
        assertFalse(TaserRules.canFire(0, 1000), "vide");
    }

    @Test
    void sixTirsParChargePleineAvecLesReglagesDeDepart() {
        int charge = PoliceConfig.taserCapacity();
        int tirs = 0;
        while (TaserRules.canFire(charge, PoliceConfig.taserShotCost()) && tirs < 100) {
            charge -= PoliceConfig.taserShotCost();
            tirs++;
        }
        assertEquals(6, tirs);
    }
}
