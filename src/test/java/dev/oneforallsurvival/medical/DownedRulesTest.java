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

    // --- Le plancher d'un coup de mob : au plancher = à terre -------------------------------------------------------

    private static final float PLANCHER = 6.8f;

    @Test
    void unCoupDeMobQuiVideLaTeteLaRelevePourUnPointEtMetATerre() {
        float[] apres = plein();
        apres[HEAD] = 0f;
        DownedRules.FloorOutcome r = DownedRules.mobFloor(plein(), apres, MAX, HEAD, BODY, PLANCHER, LIMB);
        assertTrue(r.reached());
        assertEquals(1f, r.parts()[HEAD], EPS);
    }

    @Test
    void unCoupDeMobQuiFaitPasserSousLePlancherLaisseLaSommeAuPlancherEtMetATerre() {
        float[] apres = {0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f};
        DownedRules.FloorOutcome r = DownedRules.mobFloor(plein(), apres, MAX, HEAD, BODY, PLANCHER, LIMB);
        assertTrue(r.reached());
        assertEquals(PLANCHER, somme(r.parts()), 1e-3f);
        assertTrue(r.parts()[HEAD] >= LIMB - EPS && r.parts()[BODY] >= LIMB - EPS);
    }

    @Test
    void unCoupDeMobSurUnBlesseDejaAuPlancherLeMetATerre() {
        float[] avant = {1, 1, 1, 1, 1.8f, 1, 0, 0};
        assertEquals(PLANCHER, somme(avant), EPS);
        float[] apres = avant.clone();
        apres[1] = 0f;
        DownedRules.FloorOutcome r = DownedRules.mobFloor(avant, apres, MAX, HEAD, BODY, PLANCHER, LIMB);
        assertTrue(r.reached());
        assertArrayEquals(avant, r.parts(), EPS, "un joueur au plancher ne perd plus rien");
    }

    @Test
    void unCoupDeMobQuiNAtteintPasLePlancherPasseEntierSansMettreATerre() {
        float[] apres = plein();
        apres[2] = 1f;
        apres[1] = 0f;
        DownedRules.FloorOutcome r = DownedRules.mobFloor(plein(), apres, MAX, HEAD, BODY, PLANCHER, LIMB);
        assertFalse(r.reached());
        assertArrayEquals(apres, r.parts(), EPS);
    }

    @Test
    void unDegatNulSurUnBlesseAuPlancherNeMetPasATerre() {
        float[] avant = {1, 1, 1, 1, 1.8f, 1, 0, 0};
        DownedRules.FloorOutcome r = DownedRules.mobFloor(avant, avant.clone(), MAX, HEAD, BODY, PLANCHER, LIMB);
        assertFalse(r.reached());
        assertArrayEquals(avant, r.parts(), EPS);
    }

    // --- La fuite des monstres devant un joueur à terre ------------------------------------------------------------

    @Test
    void unMonstreProcheDUnJoueurATerreFuit() {
        assertTrue(DownedRules.shouldFlee(true, true, 4.0 * 4.0, DownedRules.FLEE_RADIUS));
        assertTrue(DownedRules.shouldFlee(true, true, 64.0, 8.0), "juste à huit blocs : encore");
    }

    @Test
    void unMonstreLoinNeFuitPas() {
        assertFalse(DownedRules.shouldFlee(true, true, 8.1 * 8.1, 8.0));
    }

    @Test
    void personneNeFuitUnJoueurDeboutNiQuandLeReglageEstCoupe() {
        assertFalse(DownedRules.shouldFlee(true, false, 1.0, 8.0));
        assertFalse(DownedRules.shouldFlee(false, true, 1.0, 8.0));
    }

    @Test
    void unRayonOuUneDistanceInvalidesSontRefuses() {
        assertThrows(IllegalArgumentException.class, () -> DownedRules.shouldFlee(true, true, 1.0, 0.0));
        assertThrows(IllegalArgumentException.class, () -> DownedRules.shouldFlee(true, true, -1.0, 8.0));
        assertThrows(IllegalArgumentException.class, () -> DownedRules.shouldFlee(true, true, Double.NaN, 8.0));
    }

    @Test
    void leDelaiParDefautDuTempsATerreEstDeQuatreVingtDixSecondes() {
        assertEquals(90, MedicalConfig.DEFAULT_DOWNED_TIME_SECONDS);
        assertEquals(90, MedicalConfig.downedTimeSeconds(), "même sans fichier de réglages chargé");
        assertTrue(MedicalConfig.mobKnockout(), "le KO par les mobs est actif par défaut");
        assertTrue(MedicalConfig.downedMobsFlee(), "la fuite des monstres est active par défaut");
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

    @Test
    void lesPremieresSecondesApresUnRelevageSontALAbri() {
        int full = 300 * 20;
        assertTrue(DownedRules.reviveGrace(full, full, 60), "à l'instant du relevage");
        assertTrue(DownedRules.reviveGrace(full - 60 * 20 + 1, full, 60), "juste avant la fin de la grâce");
        assertFalse(DownedRules.reviveGrace(full - 60 * 20, full, 60), "la grâce est finie");
        assertFalse(DownedRules.reviveGrace(0, full, 60), "plus de convalescence");
        assertFalse(DownedRules.reviveGrace(full, full, 0), "réglage à zéro : aucune grâce");
    }
}
