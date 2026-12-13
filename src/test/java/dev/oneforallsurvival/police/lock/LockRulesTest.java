package dev.oneforallsurvival.police.lock;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LockRulesTest {

    @Test
    void uneSerrureForceeNeFermeRien() {
        assertTrue(LockRules.shut(true, false));
        assertFalse(LockRules.shut(true, true));
        assertFalse(LockRules.shut(false, false));
    }

    @Test
    void ouvreLaCleLEquipeOuLeMandat() {
        assertTrue(LockRules.mayOpen(false, false, false, false));
        assertFalse(LockRules.mayOpen(true, false, false, false));
        assertTrue(LockRules.mayOpen(true, true, false, false));
        assertTrue(LockRules.mayOpen(true, false, true, false));
        assertTrue(LockRules.mayOpen(true, false, false, true));
    }

    @Test
    void leMandatNeCassePas() {
        assertFalse(LockRules.mayBreak(true, false, false));
        assertTrue(LockRules.mayBreak(true, true, false));
        assertTrue(LockRules.mayBreak(true, false, true));
        assertTrue(LockRules.mayBreak(false, false, false));
    }
}
