package dev.oneforallsurvival.phone.call;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Le frein de la caméra d'appel : octets et images par seconde, par joueur. */
class CallFrameRulesTest {

    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();

    @Test
    void lesOctetsDeLaSecondeSontPlafonnes() {
        CallFrameRules r = new CallFrameRules();
        assertTrue(r.allow(A, 0L, 12_000, 40_000, 10));
        assertTrue(r.allow(A, 100L, 12_000, 40_000, 10));
        assertTrue(r.allow(A, 200L, 12_000, 40_000, 10));
        assertFalse(r.allow(A, 300L, 12_000, 40_000, 10), "36 000 + 12 000 > 40 000");
        assertTrue(r.allow(A, 1_000L, 12_000, 40_000, 10), "la première image est sortie de la fenêtre");
    }

    @Test
    void lesImagesDeLaSecondeSontPlafonnees() {
        CallFrameRules r = new CallFrameRules();
        for (int i = 0; i < 5; i++) {
            assertTrue(r.allow(A, i * 10L, 100, 1_000_000, 5));
        }
        assertFalse(r.allow(A, 60L, 100, 1_000_000, 5));
    }

    @Test
    void uneImageRefuseeNEstPasComptee() {
        CallFrameRules r = new CallFrameRules();
        assertTrue(r.allow(A, 0L, 30_000, 40_000, 10));
        assertFalse(r.allow(A, 10L, 30_000, 40_000, 10));
        assertFalse(r.allow(A, 20L, 30_000, 40_000, 10));
        assertTrue(r.allow(A, 30L, 10_000, 40_000, 10), "40 000 au total, pas 70 000");
    }

    @Test
    void chaqueJoueurALeSienEtUneImageVideEstRefusee() {
        CallFrameRules r = new CallFrameRules();
        assertTrue(r.allow(A, 0L, 40_000, 40_000, 10));
        assertTrue(r.allow(B, 0L, 40_000, 40_000, 10));
        assertFalse(r.allow(A, 1L, 0, 40_000, 10));
        assertFalse(r.allow(A, 1L, -5, 40_000, 10));
    }

    @Test
    void uneHorlogeQuiReculeOublieEtLeMenageVideLesJoueursInactifs() {
        CallFrameRules r = new CallFrameRules();
        assertTrue(r.allow(A, 5_000L, 40_000, 40_000, 10));
        assertTrue(r.allow(A, 10L, 40_000, 40_000, 10), "horloge reculée : tout oublié");
        assertEquals(1, r.tracked());
        r.purge(100_000L);
        assertEquals(0, r.tracked());
        r.allow(B, 1L, 10, 100, 10);
        r.forget(B);
        assertEquals(0, r.tracked());
    }
}
