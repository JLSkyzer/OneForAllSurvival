package dev.oneforallsurvival.smoking;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SmokingRulesTest {

    @Test
    void leNuageGrossitJusquaTroisSecondes() {
        assertFalse(SmokingRules.counts(9));
        assertTrue(SmokingRules.counts(10));
        assertEquals(6, SmokingRules.cloudSize(0));
        assertEquals(23, SmokingRules.cloudSize(30));
        assertEquals(40, SmokingRules.cloudSize(60));
        assertEquals(40, SmokingRules.cloudSize(600));
    }

    @Test
    void huitBouffeesDonnentLaNauseeQuiSallongeJusquaTrenteSecondes() {
        assertEquals(0, SmokingRules.nausea(7, 0));
        assertEquals(0, SmokingRules.nausea(7, 500));
        assertEquals(160, SmokingRules.nausea(8, 0));
        assertEquals(180, SmokingRules.nausea(9, 100));
        assertEquals(600, SmokingRules.nausea(20, 590));
        assertEquals(900, SmokingRules.nausea(9, 900), "une nausée plus longue venue d'ailleurs n'est pas raccourcie");
        assertEquals(160, SmokingRules.nausea(12, 0), "passée, elle repart à 8 s");
    }

    @Test
    void seulesLesBouffeesDesDeuxDernieresMinutesComptent() {
        assertArrayEquals(new long[] {5000}, SmokingExcess.append(new long[] {}, 5000));
        assertArrayEquals(new long[] {2601, 5000}, SmokingExcess.append(new long[] {2600, 2601}, 5000));
        assertArrayEquals(new long[] {100}, SmokingExcess.append(new long[] {99999}, 100), "horloge reculée");
    }
}
