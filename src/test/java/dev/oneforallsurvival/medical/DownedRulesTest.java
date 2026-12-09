package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Les règles chiffrées de l'état à terre ({@link DownedRules}) à leurs bornes (corps de First Aid par défaut, 34 points). */
class DownedRulesTest {

    private static final float EPS = 1e-4f;
    private static final int HEAD = 0;
    private static final int BODY = 4;
    private static final int[] MAX = {4, 4, 4, 4, 6, 4, 4, 4};
    private static final float LIMB = 1f;

    private static float[] plein() {
        return new float[] {4, 4, 4, 4, 6, 4, 4, 4};
    }

    private static float somme(float[] v) {
        float s = 0f;
        for (float f : v) {
            s += f;
        }
        return s;
    }

    @Test
    void uneTeteQuiTomberaitAZeroRestePourUnPoint() {
        float[] apres = plein();
        apres[HEAD] = 0f;
        apres[1] = 1f;
        assertTrue(DownedRules.wouldKill(apres, HEAD, BODY));
        float[] out = DownedRules.keepAlive(plein(), apres, HEAD, BODY, LIMB);
        assertEquals(1f, out[HEAD], EPS);
        assertEquals(1f, out[1], EPS, "les membres gardent leur dégât");
    }

    @Test
    void unTorseQuiTomberaitAZeroRestePourUnPoint() {
        float[] apres = plein();
        apres[BODY] = 0f;
        float[] out = DownedRules.keepAlive(plein(), apres, HEAD, BODY, LIMB);
        assertEquals(1f, out[BODY], EPS);
        assertEquals(4f, out[HEAD], EPS);
    }

    @Test
    void unDegatQuiNeVidePasLaTeteNiLeTorseNeTuePas() {
        float[] apres = plein();
        apres[HEAD] = 0.01f;
        apres[BODY] = 0.5f;
        assertFalse(DownedRules.wouldKill(apres, HEAD, BODY));
        assertArrayEquals(apres, DownedRules.keepAlive(plein(), apres, HEAD, BODY, LIMB), EPS);
    }

    @Test
    void lesMembresIntactsGardentLeurDegat() {
        float[] avant = plein();
        float[] apres = plein();
        apres[HEAD] = 0f;
        apres[BODY] = 0f;
        apres[2] = 0f;
        apres[7] = 0.5f;
        float[] out = DownedRules.keepAlive(avant, apres, HEAD, BODY, LIMB);
        assertEquals(0f, out[2], EPS);
        assertEquals(0.5f, out[7], EPS);
        assertEquals(1f, out[HEAD], EPS);
        assertEquals(1f, out[BODY], EPS);
    }

    @Test
    void uneParticDejaSousLePlancherNEstPasRelevéAuDessusDeSonAvant() {
        float[] avant = plein();
        avant[HEAD] = 0.4f;
        float[] apres = avant.clone();
        apres[HEAD] = 0f;
        float[] out = DownedRules.keepAlive(avant, apres, HEAD, BODY, LIMB);
        assertEquals(0.4f, out[HEAD], EPS);
    }

    @Test
    void uneParticDejaAZeroAvantEstRelevéAuPlancherDeLaPartie() {
        float[] avant = plein();
        avant[HEAD] = 0f;
        float[] apres = avant.clone();
        float[] out = DownedRules.keepAlive(avant, apres, HEAD, BODY, LIMB);
        assertEquals(LIMB, out[HEAD], EPS);
    }

    @Test
    void raiseToNeChangeRienQuandLeCorpsEstDejaAuNiveau() {
        float[] avant = plein();
        assertArrayEquals(avant, DownedRules.raiseTo(avant, MAX, HEAD, BODY, 6.8f, LIMB), EPS);
        float[] juste = new float[] {1, 1, 1, 1, 1.8f, 1, 0, 0};
        assertEquals(6.8f, somme(juste), EPS);
        assertArrayEquals(juste, DownedRules.raiseTo(juste, MAX, HEAD, BODY, 6.8f, LIMB), EPS);
    }

    @Test
    void raiseToRelevéLaTeteEtLeTorseDAbordPuisLeResteEnProportion() {
        float[] zero = new float[8];
        float[] out = DownedRules.raiseTo(zero, MAX, HEAD, BODY, 6.8f, LIMB);
        assertEquals(6.8f, somme(out), 1e-3f, "somme exacte au point près");
        assertTrue(out[HEAD] >= LIMB - EPS && out[BODY] >= LIMB - EPS, "tête et torse au moins à un point");
        // En proportion de ce qui manque : un membre de 4 reçoit moins que... le même manque, la même part.
        assertEquals(out[1], out[2], EPS);
        assertEquals(out[2], out[3], EPS);
        assertEquals(out[5], out[7], EPS);
        for (int i = 0; i < out.length; i++) {
            assertTrue(out[i] <= MAX[i] + EPS && out[i] >= 0f);
        }
    }

    @Test
    void raiseToNeSurpasseJamaisLeMaximumNiLaSommeDesMaximums() {
        float[] out = DownedRules.raiseTo(new float[8], MAX, HEAD, BODY, 1000f, LIMB);
        assertArrayEquals(new float[] {4, 4, 4, 4, 6, 4, 4, 4}, out, EPS);
    }

    @Test
    void raiseToNeBaisseJamais() {
        float[] avant = {4, 0, 0, 0, 6, 0, 0, 0}; // 10 points, au-dessus de 6,8
        assertArrayEquals(avant, DownedRules.raiseTo(avant, MAX, HEAD, BODY, 6.8f, LIMB), EPS);
        float[] bas = {0.2f, 3, 0, 0, 0.5f, 0, 0, 0};
        float[] out = DownedRules.raiseTo(bas, MAX, HEAD, BODY, 6.8f, LIMB);
        for (int i = 0; i < bas.length; i++) {
            assertTrue(out[i] >= bas[i] - EPS, "partie " + i);
        }
        assertEquals(6.8f, somme(out), 1e-3f);
    }

    @Test
    void raiseToParTeteEtTorseSeulementQuandLeBesoinEstPetit() {
        float[] zero = new float[8];
        float[] out = DownedRules.raiseTo(zero, MAX, HEAD, BODY, 1.5f, LIMB);
        assertEquals(1f, out[HEAD], EPS);
        assertEquals(0.5f, out[BODY], EPS);
        assertEquals(0f, out[1], EPS);
    }

    @Test
    void remainingAfterNeDescendJamaisSousZero() {
        assertEquals(90, DownedRules.remainingAfter(100, 10));
        assertEquals(0, DownedRules.remainingAfter(100, 100));
        assertEquals(0, DownedRules.remainingAfter(5, 100));
        assertThrows(IllegalArgumentException.class, () -> DownedRules.remainingAfter(-1, 0));
        assertThrows(IllegalArgumentException.class, () -> DownedRules.remainingAfter(1, -1));
    }

    @Test
    void lesNombresInvalidesSontRefuses() {
        float[] nan = plein();
        nan[2] = Float.NaN;
        assertThrows(IllegalArgumentException.class, () -> DownedRules.keepAlive(plein(), nan, HEAD, BODY, LIMB));
        assertThrows(IllegalArgumentException.class, () -> DownedRules.keepAlive(nan, plein(), HEAD, BODY, LIMB));
        assertThrows(IllegalArgumentException.class, () -> DownedRules.wouldKill(nan, HEAD, BODY));
        assertThrows(IllegalArgumentException.class, () -> DownedRules.raiseTo(nan, MAX, HEAD, BODY, 6.8f, LIMB));
        assertThrows(IllegalArgumentException.class,
                () -> DownedRules.raiseTo(plein(), MAX, HEAD, BODY, Float.NaN, LIMB));
        assertThrows(IllegalArgumentException.class, () -> DownedRules.keepAlive(plein(), plein(), HEAD, BODY, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> DownedRules.keepAlive(plein(), plein(), 9, BODY, LIMB));
    }
}
