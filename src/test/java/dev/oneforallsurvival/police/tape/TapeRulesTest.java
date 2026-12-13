package dev.oneforallsurvival.police.tape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TapeRulesTest {

    private static final double[] A = {0, 65, 0};
    private static final double[] B = {4, 65, 0};

    private static double[] p(double x, double y, double z) {
        return new double[] {x, y, z};
    }

    @Test
    void leFranchissementSeVoit() {
        assertTrue(TapeRules.crosses(p(2, 64, -0.2), p(2, 64, 0.2), A, B, 1.8));
        assertTrue(TapeRules.crosses(p(2, 64, 0.2), p(2, 64, -0.2), A, B, 1.8));
        assertFalse(TapeRules.crosses(p(5, 64, -0.2), p(5, 64, 0.2), A, B, 1.8), "à côté du bout");
        assertFalse(TapeRules.crosses(p(1, 64, 1), p(3, 64, 1), A, B, 1.8), "le long");
        assertFalse(TapeRules.crosses(p(2, 62, -0.2), p(2, 62, 0.2), A, B, 1.8), "par-dessous");
        assertFalse(TapeRules.crosses(p(2, 66, -0.2), p(2, 66, 0.2), A, B, 1.8), "par-dessus");
        assertFalse(TapeRules.crosses(p(2, 64, 0), p(2, 64, 0.2), A, B, 1.8), "parti de la ligne");
    }

    @Test
    void laLongueurEstBornee() {
        assertTrue(TapeRules.placeable(A, B));
        assertTrue(TapeRules.placeable(A, p(16, 65, 0)));
        assertFalse(TapeRules.placeable(A, p(16.1, 65, 0)));
        assertFalse(TapeRules.placeable(A, p(0.1, 65, 0)));
    }

    @Test
    void leRegardToucheLaBandeSansLaTraverserAuLoin() {
        assertEquals(2, TapeRules.aim(p(2, 65, -2), p(0, 0, 1), 5, A, B, 0.2), 0.05);
        assertEquals(-1, TapeRules.aim(p(2, 66, -2), p(0, 0, 1), 5, A, B, 0.2), 1e-9);
        assertEquals(-1, TapeRules.aim(p(2, 65, -8), p(0, 0, 1), 5, A, B, 0.2), 1e-9);
    }
}
