package dev.oneforallsurvival.casino.roulette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.SecureRandom;
import java.util.Random;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class RouletteDrawTest {

    private static final int DRAWS = 100_000;

    @AfterEach
    void reset() {
        RouletteDraw.useSource(null);
    }

    private static int[] count(java.util.function.IntUnaryOperator random) {
        int[] seen = new int[37];
        for (int i = 0; i < DRAWS; i++) {
            int n = RouletteDraw.draw(random);
            assertTrue(n >= 0 && n <= 36, "numéro " + n);
            seen[n]++;
        }
        return seen;
    }

    /** 100 000 tirages : chaque numéro sort environ une fois sur 37 (2 702 attendus, à 15 % près : plus de 6 écarts-types). */
    private static void assertUniform(int[] seen) {
        double expected = DRAWS / 37.0;
        for (int n = 0; n <= 36; n++) {
            assertTrue(Math.abs(seen[n] - expected) < expected * 0.15, "numéro " + n + " : " + seen[n] + " sur " + DRAWS);
        }
        double chi = 0;
        for (int n = 0; n <= 36; n++) {
            chi += (seen[n] - expected) * (seen[n] - expected) / expected;
        }
        // 36 degrés de liberté : le seuil à 0,1 % est 67,99.
        assertTrue(chi < 68.0, "khi-deux " + chi);
    }

    @Test
    void cent_mille_lancers_simules_chaqueNumeroSortEnvironUneFoisSurTrenteSept() {
        assertUniform(count(new Random(20261216L)::nextInt));
    }

    @Test
    void leGenerateurSurDonneLaMemeRepartition() {
        SecureRandom secure = new SecureRandom();
        assertUniform(count(secure::nextInt));
    }

    @Test
    void leTirageDeProductionPasseParLeGenerateurInjecte() {
        RouletteDraw.useSource(bound -> 23);
        assertEquals(23, RouletteDraw.next());
        RouletteDraw.useSource(bound -> {
            assertEquals(37, bound, "la roue a 37 cases");
            return 0;
        });
        assertEquals(0, RouletteDraw.next());
        RouletteDraw.useSource(null);
        for (int i = 0; i < 200; i++) {
            int n = RouletteDraw.next();
            assertTrue(n >= 0 && n <= 36);
        }
    }
}
