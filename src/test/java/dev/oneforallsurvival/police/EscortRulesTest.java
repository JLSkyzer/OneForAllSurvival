package dev.oneforallsurvival.police;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.police.EscortRules.Move;
import org.junit.jupiter.api.Test;

class EscortRulesTest {

    @Test
    void presDuPolicierRienNeBouge() {
        assertEquals(Move.NONE, EscortRules.step(2.4, 0));
        assertEquals(Move.NONE, EscortRules.step(2.5, 0));
        assertEquals(Move.NONE, EscortRules.step(0.0, 0));
    }

    @Test
    void auDelaDeDeuxBlocsEtDemiIlEstTire() {
        assertEquals(Move.PULL, EscortRules.step(2.6, 0));
        assertEquals(Move.PULL, EscortRules.step(9.9, 200));
        assertEquals(Move.PULL, EscortRules.step(10.0, 200));
    }

    @Test
    void aPlusDeDixBlocsPendantDeuxSecondesIlEstReplace() {
        assertEquals(Move.PULL, EscortRules.step(10.5, 39));
        assertEquals(Move.SNAP, EscortRules.step(10.5, 40));
        assertEquals(Move.SNAP, EscortRules.step(60.0, 400));
        // Revenu à moins de dix blocs : le temps passé loin ne compte plus.
        assertEquals(Move.PULL, EscortRules.step(9.0, 40));
    }

    @Test
    void laTractionGranditAvecLaDistanceEtResteBornee() {
        assertEquals(0.0, EscortRules.pullSpeed(2.0, 3.0), 1e-9);
        assertTrue(EscortRules.pullSpeed(3.1, 3.0) >= 0.2, "au moins le pas d'un policier qui marche");
        assertTrue(EscortRules.pullSpeed(6.0, 3.0) > EscortRules.pullSpeed(3.1, 3.0));
        assertEquals(EscortRules.MAX_PULL_SPEED, EscortRules.pullSpeed(50.0, 3.0), 1e-9);
    }
}
