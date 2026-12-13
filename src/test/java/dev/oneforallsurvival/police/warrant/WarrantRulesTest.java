package dev.oneforallsurvival.police.warrant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class WarrantRulesTest {

    @Test
    void leMandatMeurtALEcheance() {
        assertTrue(WarrantRules.valid(1200, 1199));
        assertFalse(WarrantRules.valid(1200, 1200));
        assertEquals(1, WarrantRules.minutesLeft(1200, 1));
        assertEquals(2, WarrantRules.minutesLeft(1201, 0));
        assertEquals(0, WarrantRules.minutesLeft(1200, 5000));
    }

    @Test
    void laZoneEstUnCercleVuDuCiel() {
        assertTrue(WarrantRules.inZone(0, 0, 8, 8, 0));
        assertTrue(WarrantRules.inZone(0, 0, 8, -5, -5));
        assertFalse(WarrantRules.inZone(0, 0, 8, 6, 6));
    }

    @Test
    void unMandatSurQuelquUnNeViseQueSesBiens() {
        UUID target = UUID.randomUUID();
        assertTrue(WarrantRules.onOwner(target, target));
        assertFalse(WarrantRules.onOwner(target, UUID.randomUUID()));
        assertFalse(WarrantRules.onOwner(target, null));
    }
}
