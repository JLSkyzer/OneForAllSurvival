package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Le plancher des blessés ({@link WoundFloor}) à ses bornes. Corps de First Aid par défaut : tête 4, bras 4, jambes 4,
 * pieds 4, torse 6 (34 points) ; ordre de First Aid : tête, bras gauche, jambe gauche, pied gauche, torse, bras droit,
 * jambe droite, pied droit. Plancher de 2 cœurs = 6,8 points de partie ; tête et torse gardent 1 point (un demi-cœur).
 */
class WoundFloorTest {

    private static final float EPS = 1e-4f;
    private static final int HEAD = 0;
    private static final int BODY = 4;
    private static final int[] MAX = {4, 4, 4, 4, 6, 4, 4, 4};
    private static final float FLOOR = 6.8f;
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

    private static float[] clamp(float[] avant, float[] apres) {
        return WoundFloor.clamp(avant, apres, MAX, HEAD, BODY, FLOOR, LIMB);
    }

    @Test
    void lePlancherVautDeuxCoeursDeLaBarreDeVie() {
        assertEquals(6.8f, WoundFloor.heartsToPoints(2f, 34, 20f), EPS, "2 cœurs = 4 points de vie = 6,8 points");
        assertEquals(10.2f, WoundFloor.heartsToPoints(3f, 34, 20f), EPS);
        assertEquals(8f, WoundFloor.heartsToPoints(2f, 40, 20f), EPS, "corps plus grand : plancher plus grand");
        assertThrows(IllegalArgumentException.class, () -> WoundFloor.heartsToPoints(2f, 34, 0f));
        assertThrows(IllegalArgumentException.class, () -> WoundFloor.heartsToPoints(Float.NaN, 34, 20f));
    }

    @Test
    void unDegatAuDessusDuPlancherPasseEntier() {
        float[] apres = plein();
        apres[1] = 1f; // bras gauche 4 → 1
        apres[6] = 0f; // jambe droite 4 → 0
        apres[HEAD] = 2.5f;
        assertArrayEquals(apres, clamp(plein(), apres), EPS);
    }

    @Test
    void unDegatMortelEstRameneAuPlancher() {
        float[] avant = plein();
        float[] vide = new float[8];
        float[] r = clamp(avant, vide);
        // Chaque partie garde la même part de l'avant (6,8 / 34 = 0,2) ; la tête (0,8) est relevée à 1, et ces 0,2
        // se reprennent sur les six membres (0,8 → 0,8 - 0,2 / 6).
        assertEquals(1f, r[HEAD], EPS, "tête relevée");
        assertEquals(1.2f, r[BODY], EPS, "torse à sa part");
        for (int i : new int[] {1, 2, 3, 5, 6, 7}) {
            assertEquals(0.8f - 0.2f / 6, r[i], EPS, "membre " + i + " à sa part proportionnelle");
        }
        assertEquals(FLOOR, somme(r), EPS, "somme exactement au plancher");
        assertArrayEquals(r, clamp(r, new float[8]), EPS, "le coup suivant ne prend plus rien");
    }

    @Test
    void lesMembresNonCritiquesGardentLeurPartProportionnelle() {
        // Avant : 10 points ; le dégât ne touche que les jambes et les pieds (6 points perdus sur 6).
        float[] avant = {1.5f, 0f, 1.5f, 1.5f, 2.5f, 0f, 1.5f, 1.5f};
        float[] apres = {1.5f, 0f, 0f, 0f, 2.5f, 0f, 0f, 0f};
        float[] r = clamp(avant, apres);
        // Perte permise : 10 - 6,8 = 3,2 sur 6 → chaque membre touché perd 8/15 de sa perte : 1,5 → 0,7.
        for (int i : new int[] {2, 3, 6, 7}) {
            assertEquals(0.7f, r[i], EPS, "membre " + i);
        }
        assertEquals(1.5f, r[HEAD], EPS, "tête intacte");
        assertEquals(2.5f, r[BODY], EPS, "torse intact");
        assertEquals(FLOOR, somme(r), EPS, "somme au plancher");
    }

    @Test
    void teteEtTorseNeDescendentJamaisSousLeurPlancher() {
        // Coup à la tête seule, loin du plancher total : la tête vide serait mortelle sous First Aid.
        float[] apres = plein();
        apres[HEAD] = 0f;
        float[] r = clamp(plein(), apres);
        assertEquals(1f, r[HEAD], EPS, "tête relevée à 1");
        apres = plein();
        apres[BODY] = 0.3f;
        r = clamp(plein(), apres);
        assertEquals(1f, r[BODY], EPS, "torse relevé à 1");
        // Une tête déjà sous 1 (coup d'un joueur) ne remonte pas, et ne baisse plus.
        float[] avant = plein();
        avant[HEAD] = 0.5f;
        apres = avant.clone();
        apres[HEAD] = 0f;
        r = clamp(avant, apres);
        assertEquals(0.5f, r[HEAD], EPS, "tête déjà à 0,5 : ni gain ni perte");
    }

    @Test
    void unJoueurDejaSousLePlancherNeChangePas() {
        float[] avant = {1f, 0.5f, 0.5f, 0.5f, 1f, 0.5f, 0.5f, 0.5f}; // 5 points, sous 6,8
        float[] apres = new float[8];
        assertArrayEquals(avant, clamp(avant, apres), EPS, "ne perd plus rien");
        float[] auPlancher = {2f, 0.4f, 0.4f, 0.4f, 2f, 0.4f, 0.6f, 0.6f}; // 6,8
        assertArrayEquals(auPlancher, clamp(auPlancher, new float[8]), EPS, "au plancher exact : rien de plus");
    }

    @Test
    void unePartieQuiMonteGardeSonGain() {
        float[] avant = plein();
        float[] apres = new float[8];
        apres[1] = 4f; // le bras gauche ne bouge pas
        float[] r = clamp(avant, apres);
        assertEquals(4f, r[1], EPS, "bras gauche intact");
        assertTrue(somme(r) >= FLOOR - EPS, "somme au moins au plancher : " + somme(r));
        for (int i = 0; i < 8; i++) {
            assertTrue(r[i] <= avant[i] + EPS, "jamais au-dessus de l'avant : " + i);
        }
    }

    @Test
    void lesValeursInvalidesSontRefusees() {
        float[] nan = plein();
        nan[2] = Float.NaN;
        assertThrows(IllegalArgumentException.class, () -> clamp(nan, plein()));
        assertThrows(IllegalArgumentException.class, () -> clamp(plein(), nan));
        assertThrows(IllegalArgumentException.class, () -> clamp(plein(), new float[7]));
        assertThrows(IllegalArgumentException.class,
                () -> WoundFloor.clamp(plein(), plein(), MAX, HEAD, BODY, Float.NaN, LIMB));
        assertThrows(IllegalArgumentException.class,
                () -> WoundFloor.clamp(plein(), plein(), MAX, 8, BODY, FLOOR, LIMB));
        assertThrows(IllegalArgumentException.class,
                () -> WoundFloor.isWounded(nan, HEAD, BODY, FLOOR, LIMB));
    }

    @Test
    void blesseAuxBornes() {
        float[] auPlancher = {2f, 0.4f, 0.4f, 0.4f, 2f, 0.4f, 0.6f, 0.6f}; // 6,8
        assertTrue(WoundFloor.isWounded(auPlancher, HEAD, BODY, FLOOR, LIMB), "égal au plancher : blessé");
        float[] dessus = auPlancher.clone();
        dessus[1] += 0.1f; // 6,9
        assertFalse(WoundFloor.isWounded(dessus, HEAD, BODY, FLOOR, LIMB), "un dixième au-dessus : non");
        float[] tete = plein();
        tete[HEAD] = 1f;
        assertTrue(WoundFloor.isWounded(tete, HEAD, BODY, FLOOR, LIMB), "tête à son plancher : blessé");
        tete[HEAD] = 1.1f;
        assertFalse(WoundFloor.isWounded(tete, HEAD, BODY, FLOOR, LIMB), "tête au-dessus : non");
        float[] torse = plein();
        torse[BODY] = 0.9f;
        assertTrue(WoundFloor.isWounded(torse, HEAD, BODY, FLOOR, LIMB), "torse sous son plancher : blessé");
        assertFalse(WoundFloor.isWounded(plein(), HEAD, BODY, FLOOR, LIMB), "corps plein : non");
    }
}
