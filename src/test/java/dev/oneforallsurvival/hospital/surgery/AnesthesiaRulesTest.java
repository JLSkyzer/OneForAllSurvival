package dev.oneforallsurvival.hospital.surgery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AnesthesiaRulesTest {

    private static final int MAX = 6000;
    private static final int ABANDON = 600;

    @Test
    void leMedecinAbsentCompteEtSonRetourRemetAZero() {
        assertEquals(1, AnesthesiaRules.absentTicks(0, true, false));
        assertEquals(1, AnesthesiaRules.absentTicks(0, false, true));
        assertEquals(42, AnesthesiaRules.absentTicks(41, true, true));
        assertEquals(0, AnesthesiaRules.absentTicks(599, false, false));
    }

    @Test
    void leCourantRemetAZeroEtSaCoupureCompte() {
        assertEquals(0, AnesthesiaRules.unpoweredTicks(5000, true, AnesthesiaRules.RESUME_TICKS));
        assertEquals(5000, AnesthesiaRules.unpoweredTicks(5000, true, AnesthesiaRules.RESUME_TICKS - 1));
        assertEquals(5001, AnesthesiaRules.unpoweredTicks(5000, false, 0));
        // Une opération qui n'a jamais manqué de courant n'attend rien.
        assertEquals(0, AnesthesiaRules.unpoweredTicks(0, true, 1));
    }

    /**
     * Vu au banc à deux clients : à la coupure, le fil finit de se vider par à-coups ; le courant revenait un tic et le
     * médecin recevait « suspendue », « reprend », « suspendue » en une seconde.
     */
    @Test
    void unCourantQuiTrembleNeFaitPasReprendre() {
        int sansCourant = 0;
        int sousCourant = 0;
        int bascules = 0;
        for (int tic = 0; tic < 60; tic++) {
            boolean avant = sansCourant > 0;
            boolean courant = tic % 3 == 2;
            sousCourant = AnesthesiaRules.poweredTicks(sousCourant, courant);
            sansCourant = AnesthesiaRules.unpoweredTicks(sansCourant, courant, sousCourant);
            if (avant != sansCourant > 0) {
                bascules++;
            }
        }
        assertEquals(1, bascules, "une seule suspension, aucune fausse reprise");
    }

    @Test
    void reveilAuDelaiDAbandon() {
        assertFalse(AnesthesiaRules.mustWake(0, MAX, ABANDON - 1, ABANDON));
        assertTrue(AnesthesiaRules.mustWake(0, MAX, ABANDON, ABANDON));
    }

    @Test
    void uneCoupureNAbandonnePasMaisLeGardeFouJoueACinqMinutes() {
        assertFalse(AnesthesiaRules.mustWake(ABANDON * 2, MAX, 0, ABANDON));
        assertFalse(AnesthesiaRules.mustWake(MAX - 1, MAX, 0, ABANDON));
        assertTrue(AnesthesiaRules.mustWake(MAX, MAX, 0, ABANDON));
    }
}
