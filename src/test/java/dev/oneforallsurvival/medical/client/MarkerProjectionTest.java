package dev.oneforallsurvival.medical.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.medical.client.MarkerProjection.Placement;
import org.junit.jupiter.api.Test;

class MarkerProjectionTest {

    private static final int W = 320;
    private static final int H = 240;
    private static final int M = 20;

    @Test
    void unBlesseAuCentreDuChampEstAuCentreDeLEcran() {
        Placement p = MarkerProjection.place(0, 0, 10, W, H, M);
        assertTrue(p.onScreen());
        assertEquals(160, p.x());
        assertEquals(120, p.y());
    }

    @Test
    void unBlesseAuCoinDuChampResteDansLesMarges() {
        Placement p = MarkerProjection.place(10, 10, 10, W, H, M);
        assertTrue(p.onScreen());
        assertEquals(W - M, p.x());
        assertEquals(M, p.y());
    }

    @Test
    void surLaDroiteHorsDuChampLaFlecheVaAuBordDroit() {
        Placement p = MarkerProjection.place(3, 0, 1, W, H, M);
        assertFalse(p.onScreen());
        assertEquals(W - M, p.x());
        assertEquals(120, p.y());
        assertEquals(0.0, p.angle(), 1e-9);
    }

    @Test
    void surLaGaucheHorsDuChampLaFlecheVaAuBordGauche() {
        Placement p = MarkerProjection.place(-3, 0, 1, W, H, M);
        assertFalse(p.onScreen());
        assertEquals(M, p.x());
        assertEquals(Math.PI, Math.abs(p.angle()), 1e-9);
    }

    @Test
    void auDessusHorsDuChampLaFlecheVaEnHaut() {
        Placement p = MarkerProjection.place(0, 3, 1, W, H, M);
        assertFalse(p.onScreen());
        assertEquals(160, p.x());
        assertEquals(M, p.y());
        assertEquals(-Math.PI / 2, p.angle(), 1e-9);
    }

    @Test
    void derriereSoiOnVaVersLeCoteOuIlEst() {
        // Derrière et un peu à droite : le bord droit, à la hauteur des yeux (on se retourne par la droite).
        Placement droite = MarkerProjection.place(0.3, 0.0, -1, W, H, M);
        assertFalse(droite.onScreen());
        assertEquals(W - M, droite.x());
        assertEquals(120, droite.y());
        Placement gauche = MarkerProjection.place(-0.3, 0.0, -1, W, H, M);
        assertFalse(gauche.onScreen());
        assertEquals(M, gauche.x());
    }

    @Test
    void pileDerriereSoiLeBasDeLEcran() {
        Placement p = MarkerProjection.place(0, 0, -5, W, H, M);
        assertFalse(p.onScreen());
        assertEquals(160, p.x());
        assertEquals(H - M, p.y());
        assertEquals(Math.PI / 2, p.angle(), 1e-9);
    }

    @Test
    void uneDiagonaleTouchePremierLeBordQuiLuiEstLePlusProche() {
        // Large et peu haut : le bord droit est touché avant le bas.
        Placement p = MarkerProjection.place(4, -1, 1, W, H, M);
        assertFalse(p.onScreen());
        assertEquals(W - M, p.x());
        assertTrue(p.y() > 120 && p.y() < H - M);
    }

    @Test
    void derriereSoiLIconeResteAuDessusDeLaBarreDObjets() {
        Placement p = MarkerProjection.place(0, 0, -5, W, H, M, 72);
        assertFalse(p.onScreen());
        assertEquals(160, p.x());
        assertEquals(H - 72, p.y());
        // Un blessé à ses pieds, dans le champ : même bas réservé.
        Placement pieds = MarkerProjection.place(0, -0.99, 1, W, H, M, 72);
        assertTrue(pieds.onScreen());
        assertEquals(H - 72, pieds.y());
        // Les autres bords ne bougent pas.
        Placement haut = MarkerProjection.place(0, 3, 1, W, H, M, 72);
        assertEquals(M, haut.y());
        Placement droite = MarkerProjection.place(3, 0, 1, W, H, M, 72);
        assertEquals(W - M, droite.x());
        assertEquals(120, droite.y());
    }

    @Test
    void uneDiagonaleVersLeBasToucheLeBasReserve() {
        Placement p = MarkerProjection.place(0.5, -3, 1, W, H, M, 72);
        assertFalse(p.onScreen());
        assertEquals(H - 72, p.y());
        assertTrue(p.x() > 160 && p.x() < W - M);
    }
}
