package dev.oneforallsurvival.police.alarm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Les règles pures du transmetteur d'alarme (lot P5, tâche 4). */
class AlarmRulesTest {

    @Test
    void seulLeFrontMontantDeclenche() {
        assertTrue(AlarmRules.risingEdge(false, true));
        assertFalse(AlarmRules.risingEdge(true, true));
        assertFalse(AlarmRules.risingEdge(false, false));
        assertFalse(AlarmRules.risingEdge(true, false));
    }

    @Test
    void sansCourantIlEstMuet() {
        assertFalse(AlarmRules.mayRing(false, -1, 1000, 400));
        assertTrue(AlarmRules.mayRing(true, -1, 1000, 400));
    }

    @Test
    void ledelaiSeparedeuxAlertes() {
        assertFalse(AlarmRules.mayRing(true, 800, 1000, 400));
        assertTrue(AlarmRules.mayRing(true, 500, 1000, 400));
    }

    @Test
    void leNomEstLEtiquetteSinonLeProprietaire() {
        assertEquals("Bijouterie", AlarmRules.displayName(" Bijouterie ", "Marc"));
        assertEquals("Marc", AlarmRules.displayName("", "Marc"));
        assertEquals("Marc", AlarmRules.displayName(null, "Marc"));
        assertEquals("?", AlarmRules.displayName(null, null));
    }
}
