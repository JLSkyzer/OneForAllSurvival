package dev.oneforallsurvival.police.poster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PosterRulesTest {

    @Test
    void leTexteEstNettoyeEtBorne() {
        PosterRules.Text text = new PosterRules.Text("  Ro§cbin\n ", "v".repeat(200), "", null).clean();
        assertEquals("Rocbin", text.name());
        assertEquals(PosterRules.REASON, text.reason().length());
        assertEquals("", text.reward());
        assertTrue(text.complete());
        assertFalse(new PosterRules.Text(" ", "vol", "", "").clean().complete());
    }
}
