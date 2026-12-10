package dev.oneforallsurvival.townhall;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** L'impôt sur les coffres-forts et les pièces portées : le seuil, le taux, l'arrondi, et la part des pièces portées. */
class WealthTaxTest {

    @Test
    void rienSousLeSeuil() {
        assertEquals(0L, WealthTax.due(0L, 500L, 5));
        assertEquals(0L, WealthTax.due(499L, 500L, 5));
        assertEquals(0L, WealthTax.due(500L, 500L, 5));
    }

    @Test
    void arrondiAuCuivreInferieur() {
        assertEquals(0L, WealthTax.due(519L, 500L, 5));
        assertEquals(1L, WealthTax.due(520L, 500L, 5));
        assertEquals(200L, WealthTax.due(10_500L, 500L, 2));
    }

    @Test
    void unTauxNulOuNegatifNePrendRien() {
        assertEquals(0L, WealthTax.due(10_000L, 500L, 0));
        assertEquals(0L, WealthTax.due(10_000L, 500L, -3));
    }

    @Test
    void lesGrandesSommesNeDebordentPas() {
        long due = WealthTax.due(Long.MAX_VALUE, 500L, 5);
        assertEquals((Long.MAX_VALUE - 500L) / 100L * 5L + (Long.MAX_VALUE - 500L) % 100L * 5L / 100L, due);
        assertTrue(due > 0L);
    }

    @Test
    void lesPiecesPorteesPaientLeResteAvecUnSeulSeuil() {
        // Coffre 300 sous le seuil, 1 000 portés : 2 % de (1 300 - 500).
        assertEquals(16L, WealthTax.carriedDue(300L, 0L, 1_000L, 500L, 2));
        // Coffre 2 000 déjà imposé de 30 : il reste 2 % de (3 000 - 500) moins 30.
        assertEquals(20L, WealthTax.carriedDue(2_000L, 30L, 1_000L, 500L, 2));
    }

    @Test
    void jamaisPlusQueCeQuiEstPorte() {
        assertEquals(3L, WealthTax.carriedDue(100_000L, 0L, 3L, 500L, 5));
        assertEquals(0L, WealthTax.carriedDue(100_000L, 0L, 0L, 500L, 5));
        assertEquals(0L, WealthTax.carriedDue(1_000L, 400L, 100L, 500L, 5), "déjà plus que dû : rien");
        assertEquals(Long.MAX_VALUE / 100L * 5L, WealthTax.carriedDue(Long.MAX_VALUE, 0L, Long.MAX_VALUE, 0L, 5)
                - Long.MAX_VALUE % 100L * 5L / 100L, "la somme des deux sature au lieu de déborder");
    }
}
