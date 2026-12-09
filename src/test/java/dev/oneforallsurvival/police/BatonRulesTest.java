package dev.oneforallsurvival.police;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Les règles chiffrées de la matraque : chance d'étourdir selon les coups récents, plancher de vie, fenêtre du combo. */
class BatonRulesTest {

    @Test
    void laChanceMonteParPalierEtPlafonne() {
        assertEquals(25, BatonRules.stunPercent(0));
        assertEquals(50, BatonRules.stunPercent(1));
        assertEquals(75, BatonRules.stunPercent(2));
        assertEquals(90, BatonRules.stunPercent(3));
        assertEquals(90, BatonRules.stunPercent(10));
        assertEquals(90, BatonRules.stunPercent(1_000_000_000));
    }

    @Test
    void laChanceSuitLesReglages() {
        assertEquals(10, BatonRules.stunPercent(0, 10, 5, 100));
        assertEquals(30, BatonRules.stunPercent(4, 10, 5, 100));
        assertEquals(0, BatonRules.stunPercent(3, 0, 0, 0));
        assertEquals(25, BatonRules.stunPercent(-4, 25, 25, 90), "un nombre de coups négatif compte pour zéro");
    }

    @Test
    void unTirageEtourditSousLaChanceSeulement() {
        assertTrue(BatonRules.stuns(0, 25));
        assertTrue(BatonRules.stuns(24, 25));
        assertFalse(BatonRules.stuns(25, 25));
        assertFalse(BatonRules.stuns(99, 90));
        assertFalse(BatonRules.stuns(0, 0), "chance nulle : jamais");
    }

    @Test
    void lesDegatsNeDescendentJamaisSousLePlancher() {
        assertEquals(2f, BatonRules.damageFor(20f, 2f, 2f), 1e-6);
        assertEquals(1f, BatonRules.damageFor(3f, 2f, 2f), 1e-6, "3 points : il ne reste qu'un point à prendre");
        assertEquals(0f, BatonRules.damageFor(2f, 2f, 2f), 1e-6, "déjà au plancher : zéro");
        assertEquals(0f, BatonRules.damageFor(1f, 2f, 2f), 1e-6, "sous le plancher : zéro, jamais négatif");
        float vie = 20f;
        for (int i = 0; i < 100; i++) {
            vie -= BatonRules.damageFor(vie, 2f, 2f);
        }
        assertEquals(2f, vie, 1e-6);
    }

    @Test
    void sousFirstAidLaTeteEtLeTorseGardentUnPoint() {
        assertEquals(2f, BatonRules.damageForLimbs(20f, 5f, 2f, 2f, 1f), 1e-6);
        assertEquals(1f, BatonRules.damageForLimbs(20f, 2f, 2f, 2f, 1f), 1e-6, "tête à 2 : un point de marge");
        assertEquals(0f, BatonRules.damageForLimbs(20f, 1f, 2f, 2f, 1f), 1e-6, "tête à 1 : plus rien à prendre");
        assertEquals(0f, BatonRules.damageForLimbs(20f, 0.5f, 2f, 2f, 1f), 1e-6, "jamais négatif");
        assertEquals(0.5f, BatonRules.damageForLimbs(2.5f, 9f, 2f, 2f, 1f), 1e-6, "la règle de la vie vanilla joue aussi");
        assertEquals(0f, BatonRules.damageForLimbs(20f, Float.NaN, 2f, 2f, 1f), 1e-6, "membres illisibles : aucun dégât");
    }

    @Test
    void seulsLesCoupsDeLaFenetreCompter() {
        long[] coups = {0, 100, 250, 300};
        assertEquals(0, BatonRules.recentHits(new long[0], 300, 200));
        assertEquals(3, BatonRules.recentHits(coups, 300, 200), "250, 300 et 100 (à 200 tics pile) comptent");
        assertEquals(2, BatonRules.recentHits(coups, 301, 200), "100 sort de la fenêtre");
        assertEquals(4, BatonRules.recentHits(coups, 300, 300));
        assertEquals(0, BatonRules.recentHits(coups, 301, 0));
    }
}
