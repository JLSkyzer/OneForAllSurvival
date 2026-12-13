package dev.oneforallsurvival.police.lock;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class LockpickRulesTest {

    @Test
    void leTirageSousLeSeuilReussit() {
        assertEquals(LockpickRules.Outcome.SUCCESS, LockpickRules.resolve(49.9, 0, 50, 50));
        assertEquals(LockpickRules.Outcome.BROKEN, LockpickRules.resolve(50, 49.9, 50, 50));
        assertEquals(LockpickRules.Outcome.FAILED, LockpickRules.resolve(50, 50, 50, 50));
    }

    @Test
    void lesBornesDesReglages() {
        assertEquals(LockpickRules.Outcome.FAILED, LockpickRules.resolve(0, 99, 0, 50));
        assertEquals(LockpickRules.Outcome.SUCCESS, LockpickRules.resolve(99.9, 0, 100, 100));
        assertEquals(LockpickRules.Outcome.FAILED, LockpickRules.resolve(99, 0, 50, 0));
    }
}
