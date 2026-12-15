package dev.oneforallsurvival.police.alert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Les règles pures de l'alerte avec repère (lot P5, tâche 1). */
class AlertRulesTest {

    @Test
    void jamaisAppeleOnPeutAppeler() {
        assertTrue(AlertRules.mayCall(-1, 5, 600));
    }

    @Test
    void ledelaiEstRespecteEtSeCompteEnSecondes() {
        assertFalse(AlertRules.mayCall(100, 400, 600));
        assertEquals(15, AlertRules.secondsToWait(100, 400, 600));
        assertTrue(AlertRules.mayCall(100, 700, 600));
        assertEquals(0, AlertRules.secondsToWait(100, 700, 600));
    }

    @Test
    void uneHorlogeQuiReculeNeBloquePas() {
        assertTrue(AlertRules.mayCall(1000, 10, 600));
    }

    @Test
    void uneAlerteExpireApresSaDuree() {
        assertFalse(AlertRules.expired(0, 5999, 6000));
        assertTrue(AlertRules.expired(0, 6000, 6000));
        assertEquals(1, AlertRules.secondsLeft(0, 5981, 6000));
        assertEquals(0, AlertRules.secondsLeft(0, 9000, 6000));
    }

    @Test
    void arriveSeJugeAuRayon() {
        assertTrue(AlertRules.arrived(36.0, 6));
        assertFalse(AlertRules.arrived(36.1, 6));
    }

    @Test
    void uneEtiquetteEstNettoyeeEtCoupee() {
        assertEquals("", AlertRules.cleanLabel(null, 32));
        assertEquals("Bijouterie Nord", AlertRules.cleanLabel("  Bijouterie \t\n  Nord  ", 32));
        assertEquals("abcde", AlertRules.cleanLabel("abcdefgh", 5));
        assertEquals("a b", AlertRules.cleanLabel("a\u0007b", 32));
    }
}
