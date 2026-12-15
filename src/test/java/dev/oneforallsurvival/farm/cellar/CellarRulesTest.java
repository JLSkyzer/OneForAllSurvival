package dev.oneforallsurvival.farm.cellar;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CellarRulesTest {

    @Test
    void lesTroisEtages() {
        assertEquals(CheeseStage.YOUNG, CellarRules.stage(0, 24000, 96000));
        assertEquals(CheeseStage.YOUNG, CellarRules.stage(23999, 24000, 96000));
        assertEquals(CheeseStage.AGED, CellarRules.stage(24000, 24000, 96000));
        assertEquals(CheeseStage.AGED, CellarRules.stage(95999, 24000, 96000));
        assertEquals(CheeseStage.OLD, CellarRules.stage(96000, 24000, 96000));
        assertEquals(CheeseStage.OLD, CellarRules.stage(Long.MAX_VALUE, 24000, 96000));
    }

    @Test
    void lAgeDoubleDansLeSombre() {
        assertEquals(1000, CellarRules.agingStep(1000, false, 2));
        assertEquals(2000, CellarRules.agingStep(1000, true, 2));
        assertEquals(1000, CellarRules.agingStep(1000, true, 1));
    }

    @Test
    void uneHorlogeQuiReculeNEnleveRienEtRienNeDeborde() {
        assertEquals(0, CellarRules.agingStep(-5, true, 2));
        assertEquals(0, CellarRules.agingStep(0, false, 2));
        assertEquals(Long.MAX_VALUE, CellarRules.agingStep(Long.MAX_VALUE / 2 + 1, true, 2));
    }

    @Test
    void sombreSeulementSiBlocEtCielSontBas() {
        assertTrue(CellarRules.isDark(0, 0, 7));
        assertTrue(CellarRules.isDark(7, 7, 7));
        assertFalse(CellarRules.isDark(8, 0, 7));
        assertFalse(CellarRules.isDark(0, 15, 7));
        assertFalse(CellarRules.isDark(0, 8, 7));
    }

    @Test
    void leVinOublieAuSeuil() {
        assertFalse(CellarRules.forgotten(1000 + 71999, 1000, 72000));
        assertTrue(CellarRules.forgotten(1000 + 72000, 1000, 72000));
        assertFalse(CellarRules.forgotten(10_000_000, 1000, 0));
        assertFalse(CellarRules.forgotten(10_000_000, Long.MIN_VALUE, 72000));
        assertTrue(CellarRules.forgotten(10_000_000, -1, 72000));
    }

    @Test
    void ceQuIlResteSeBorneAZero() {
        assertEquals(40, CellarRules.remaining(60, 100));
        assertEquals(0, CellarRules.remaining(100, 100));
        assertEquals(0, CellarRules.remaining(500, 100));
    }

    @Test
    void uneRecetteAAssezEtExactementCeQuIlFaut() {
        // baies (8) + eau (1) ; cases : eau, vide, baies
        boolean[][] accepts = {{false, true}, {false, false}, {true, false}};
        int[] slots = CellarRules.assign(new int[] {1, 0, 8}, accepts, new int[] {8, 1});
        assertArrayEquals(new int[] {2, 0}, slots);
    }

    @Test
    void uneCaseEnTropOuUnePileTropPetiteRefuse() {
        boolean[][] accepts = {{true, false}, {false, true}, {false, false}};
        assertNull(CellarRules.assign(new int[] {8, 1, 3}, accepts, new int[] {8, 1}), "un objet que la recette ne demande pas");
        assertNull(CellarRules.assign(new int[] {7, 1, 0}, accepts, new int[] {8, 1}), "pile trop petite");
        assertNull(CellarRules.assign(new int[] {8, 0, 0}, accepts, new int[] {8, 1}), "un ingrédient sans case");
        assertNotNull(CellarRules.assign(new int[] {20, 5, 0}, accepts, new int[] {8, 1}), "piles plus grosses : le reste demeure");
    }

    @Test
    void deuxIngredientsNePartagentPasUneCase() {
        // un seul objet qui conviendrait aux deux ingrédients : il ne peut en servir qu'un
        boolean[][] accepts = {{true, true}};
        assertNull(CellarRules.assign(new int[] {4}, accepts, new int[] {2, 2}));
        boolean[][] deux = {{true, true}, {true, true}};
        assertNotNull(CellarRules.assign(new int[] {2, 2}, deux, new int[] {2, 2}));
    }

    @Test
    void laFormeDUneRecetteSeVerifie() {
        assertNull(CellarRules.shapeError(CellarStation.BARREL, 2, 1200, 0, false));
        assertNull(CellarRules.shapeError(CellarStation.BARREL, 2, 1200, 72000, true));
        assertNotNull(CellarRules.shapeError(CellarStation.BARREL, 0, 1200, 0, false));
        assertNotNull(CellarRules.shapeError(CellarStation.BARREL, 4, 1200, 0, false));
        assertNotNull(CellarRules.shapeError(CellarStation.PRESS, 2, 1200, 0, false));
        assertNotNull(CellarRules.shapeError(CellarStation.BARREL, 1, 0, 0, false));
        assertNotNull(CellarRules.shapeError(CellarStation.BARREL, 1, 10, 72000, false));
        assertNotNull(CellarRules.shapeError(CellarStation.BARREL, 1, 10, 0, true));
        assertNotNull(CellarRules.shapeError(CellarStation.BARREL, 1, 10, -1, false));
    }
}
