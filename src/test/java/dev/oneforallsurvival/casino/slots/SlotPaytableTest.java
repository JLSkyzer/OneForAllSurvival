package dev.oneforallsurvival.casino.slots;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** La table de gains de la machine à sous : chaque ligne, leur ordre et la couverture des 343 combinaisons. */
class SlotPaytableTest {

    private static SlotPaytable.Win win(SlotSymbol a, SlotSymbol b, SlotSymbol c) {
        return SlotPaytable.evaluate(a, b, c);
    }

    @Test
    void chaqueTripleGagneSonMultiple() {
        assertEquals(200, win(SlotSymbol.SEVEN, SlotSymbol.SEVEN, SlotSymbol.SEVEN).multiple());
        assertEquals(80, win(SlotSymbol.BAR, SlotSymbol.BAR, SlotSymbol.BAR).multiple());
        assertEquals(40, win(SlotSymbol.BELL, SlotSymbol.BELL, SlotSymbol.BELL).multiple());
        assertEquals(20, win(SlotSymbol.LEMON, SlotSymbol.LEMON, SlotSymbol.LEMON).multiple());
        assertEquals(10, win(SlotSymbol.CHERRY, SlotSymbol.CHERRY, SlotSymbol.CHERRY).multiple());
    }

    @Test
    void troisDiamantsGagnentLeJackpotEtNonUnMultiple() {
        SlotPaytable.Win jackpot = win(SlotSymbol.DIAMOND, SlotSymbol.DIAMOND, SlotSymbol.DIAMOND);
        assertTrue(jackpot.jackpot());
        assertEquals(0, jackpot.multiple());
        assertTrue(jackpot.wins());
        assertEquals("jackpot", jackpot.rule().id());
    }

    @Test
    void lesCerisesPaientSelonLeurNombreAGauche() {
        assertEquals(3, win(SlotSymbol.CHERRY, SlotSymbol.CHERRY, SlotSymbol.PLUM).multiple());
        assertEquals(3, win(SlotSymbol.CHERRY, SlotSymbol.CHERRY, SlotSymbol.SEVEN).multiple());
        assertEquals(1, win(SlotSymbol.CHERRY, SlotSymbol.PLUM, SlotSymbol.PLUM).multiple());
        assertEquals(1, win(SlotSymbol.CHERRY, SlotSymbol.LEMON, SlotSymbol.CHERRY).multiple(),
                "la cerise du deuxième rouleau manque : une seule cerise à gauche");
        assertEquals(0, win(SlotSymbol.PLUM, SlotSymbol.CHERRY, SlotSymbol.CHERRY).multiple(),
                "les cerises comptent depuis le premier rouleau");
    }

    @Test
    void lePlusRareGagneEnPremier() {
        // Trois cerises ne paient pas 3 ni 1 : la ligne des trois cerises passe avant celles des deux et d'une.
        assertEquals("cherry3", win(SlotSymbol.CHERRY, SlotSymbol.CHERRY, SlotSymbol.CHERRY).rule().id());
        assertEquals("cherry2", win(SlotSymbol.CHERRY, SlotSymbol.CHERRY, SlotSymbol.BAR).rule().id());
        assertEquals("cherry1", win(SlotSymbol.CHERRY, SlotSymbol.BAR, SlotSymbol.CHERRY).rule().id());
    }

    @Test
    void laPruneNeGagneJamais() {
        assertFalse(win(SlotSymbol.PLUM, SlotSymbol.PLUM, SlotSymbol.PLUM).wins());
        assertNull(win(SlotSymbol.PLUM, SlotSymbol.PLUM, SlotSymbol.PLUM).rule());
        assertFalse(win(SlotSymbol.LEMON, SlotSymbol.LEMON, SlotSymbol.BELL).wins());
        assertFalse(win(SlotSymbol.DIAMOND, SlotSymbol.DIAMOND, SlotSymbol.SEVEN).wins());
        assertFalse(win(SlotSymbol.SEVEN, SlotSymbol.BAR, SlotSymbol.SEVEN).wins());
    }

    @Test
    void lesTrois_cent_quarante_trois_combinaisonsSontToutesDecidees() {
        int wins = 0;
        int jackpots = 0;
        int total = 0;
        for (SlotSymbol a : SlotSymbol.values()) {
            for (SlotSymbol b : SlotSymbol.values()) {
                for (SlotSymbol c : SlotSymbol.values()) {
                    SlotPaytable.Win result = win(a, b, c);
                    total++;
                    if (result.wins()) {
                        wins++;
                    }
                    if (result.jackpot()) {
                        jackpots++;
                    }
                    assertTrue(result.multiple() >= 0);
                }
            }
        }
        assertEquals(343, total);
        assertEquals(1, jackpots, "une seule combinaison gagne le jackpot");
        // jackpot + 5 triples (cerises comprises) + 6 "deux cerises" + 42 "une cerise" (7 x 6 : deuxième rouleau sans cerise)
        assertEquals(1 + 5 + 6 + 42, wins, "combinaisons gagnantes : jackpot, 5 triples, 2 cerises (6), 1 cerise (42)");
    }

    @Test
    void lePlusGrosMultipleFixeEstDeuxCents() {
        assertEquals(200, SlotPaytable.topMultiple());
    }
}
