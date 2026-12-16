package dev.oneforallsurvival.casino.roulette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RouletteLayoutTest {

    private static RouletteBet hit(int x, int y) {
        return RouletteLayout.hit(x, y).orElseThrow(() -> new AssertionError("rien en " + x + "," + y));
    }

    private static int cellX(int street) {
        return RouletteLayout.ZERO_W + street * RouletteLayout.CELL_W;
    }

    @Test
    void auCentreDUneCaseOnMiseSurLeNumero() {
        int mid = RouletteLayout.CELL_W / 2;
        int midY = RouletteLayout.CELL_H / 2;
        assertEquals(RouletteBet.straight(3).get(), hit(cellX(0) + mid, midY));
        assertEquals(RouletteBet.straight(2).get(), hit(cellX(0) + mid, RouletteLayout.CELL_H + midY));
        assertEquals(RouletteBet.straight(1).get(), hit(cellX(0) + mid, 2 * RouletteLayout.CELL_H + midY));
        assertEquals(RouletteBet.straight(36).get(), hit(cellX(11) + mid, midY));
        assertEquals(RouletteBet.straight(0).get(), hit(5, 20));
    }

    @Test
    void toutNumeroDeLaGrilleSeMiseEnPlein() {
        boolean[] seen = new boolean[37];
        for (int street = 0; street < 12; street++) {
            for (int row = 0; row < 3; row++) {
                RouletteBet bet = hit(cellX(street) + 10, row * RouletteLayout.CELL_H + 9);
                assertEquals(RouletteBet.Kind.STRAIGHT, bet.kind());
                seen[bet.numbers()[0]] = true;
                assertEquals(RouletteLayout.numberAt(street, row), bet.numbers()[0]);
            }
        }
        for (int n = 1; n <= 36; n++) {
            assertTrue(seen[n], "numéro " + n);
        }
    }

    @Test
    void pres_d_un_bord_on_mise_a_cheval() {
        // Bord droit du 4 (transversale 1, ligne du bas) : cheval 4 et 7.
        assertEquals(RouletteBet.split(4, 7).get(),
                hit(cellX(1) + RouletteLayout.CELL_W - 1, 2 * RouletteLayout.CELL_H + 9));
        // Bord gauche du 5 : cheval 2 et 5.
        assertEquals(RouletteBet.split(2, 5).get(), hit(cellX(1) + 1, RouletteLayout.CELL_H + 9));
        // Bord haut du 5 : cheval 5 et 6.
        assertEquals(RouletteBet.split(5, 6).get(), hit(cellX(1) + 10, RouletteLayout.CELL_H + 1));
        // Bord bas du 5 : cheval 4 et 5.
        assertEquals(RouletteBet.split(4, 5).get(), hit(cellX(1) + 10, 2 * RouletteLayout.CELL_H - 1));
        // Bord gauche du 1, du 2 et du 3 : cheval avec le 0.
        assertEquals(RouletteBet.split(0, 1).get(), hit(cellX(0) + 1, 2 * RouletteLayout.CELL_H + 9));
        assertEquals(RouletteBet.split(0, 2).get(), hit(cellX(0) + 1, RouletteLayout.CELL_H + 9));
        assertEquals(RouletteBet.split(0, 3).get(), hit(cellX(0) + 1, 9));
    }

    @Test
    void pres_d_un_coin_on_mise_au_carre() {
        // Coin haut droit du 5 (ligne du milieu) : carré 5, 6, 8, 9.
        assertEquals(RouletteBet.corner(5).get(),
                hit(cellX(1) + RouletteLayout.CELL_W - 1, RouletteLayout.CELL_H + 1));
        // Coin bas gauche du 5 : voisins 2 (à gauche) et 4 (en bas) : carré 1, 2, 4, 5.
        assertEquals(RouletteBet.corner(1).get(), hit(cellX(1) + 1, 2 * RouletteLayout.CELL_H - 1));
        // Coin haut gauche du 5 : carré 2, 3, 5, 6.
        assertEquals(RouletteBet.corner(2).get(), hit(cellX(1) + 1, RouletteLayout.CELL_H + 1));
    }

    @Test
    void auBordDuTapisPasDeVoisinAbsent() {
        // Haut du 3 : pas de rangée au-dessus, plein.
        assertEquals(RouletteBet.straight(3).get(), hit(cellX(0) + 10, 0));
        // Bord droit du 36 : pas de transversale suivante, plein.
        assertEquals(RouletteBet.straight(36).get(), hit(cellX(11) + RouletteLayout.CELL_W - 1, 9));
        // Bas du 1 : la transversale est une bande à part, mais une case pleine reste un plein.
        assertEquals(RouletteBet.straight(1).get(), hit(cellX(0) + 10, 3 * RouletteLayout.CELL_H - 1));
    }

    @Test
    void lesBandesEtLesCasesDuBas() {
        int streetY = RouletteLayout.STREET_Y + 2;
        assertEquals(RouletteBet.street(0).get(), hit(cellX(0) + 3, streetY));
        assertEquals(RouletteBet.street(11).get(), hit(cellX(11) + 3, streetY));
        assertEquals(RouletteBet.corner(0).get(), hit(5, streetY));
        int dozenY = RouletteLayout.DOZEN_Y + 3;
        assertEquals(RouletteBet.dozen(1).get(), hit(cellX(0) + 3, dozenY));
        assertEquals(RouletteBet.dozen(2).get(), hit(cellX(4) + 3, dozenY));
        assertEquals(RouletteBet.dozen(3).get(), hit(cellX(11) + 3, dozenY));
        int simpleY = RouletteLayout.SIMPLE_Y + 3;
        for (int i = 0; i < 6; i++) {
            assertEquals(RouletteBet.simple(RouletteLayout.SIMPLE[i]).get(), hit(cellX(i * 2) + 3, simpleY));
        }
        int right = RouletteLayout.ZERO_W + RouletteLayout.GRID_W + 5;
        assertEquals(RouletteBet.column(3).get(), hit(right, 3));
        assertEquals(RouletteBet.column(2).get(), hit(right, RouletteLayout.CELL_H + 3));
        assertEquals(RouletteBet.column(1).get(), hit(right, 2 * RouletteLayout.CELL_H + 3));
    }

    @Test
    void horsDuTapisOuSurUneZoneVide() {
        assertTrue(RouletteLayout.hit(-1, 5).isEmpty());
        assertTrue(RouletteLayout.hit(5, RouletteLayout.HEIGHT).isEmpty());
        assertTrue(RouletteLayout.hit(RouletteLayout.WIDTH, 5).isEmpty());
        assertTrue(RouletteLayout.hit(5, RouletteLayout.DOZEN_Y + 2).isEmpty(), "sous le 0 : rien");
        assertTrue(RouletteLayout.hit(RouletteLayout.WIDTH - 2, RouletteLayout.SIMPLE_Y + 2).isEmpty());
    }

    @Test
    void chaquePointDuTapisDonneUneMiseValide() {
        for (int x = 0; x < RouletteLayout.WIDTH; x++) {
            for (int y = 0; y < RouletteLayout.HEIGHT; y++) {
                RouletteLayout.hit(x, y).ifPresent(bet -> {
                    RouletteBet again = RouletteBet.fromWire(bet.kind().ordinal(), bet.wireP0(), bet.wireP1())
                            .orElseThrow(() -> new AssertionError("mise invalide : " + bet));
                    assertEquals(bet, again);
                });
            }
        }
    }

    @Test
    void lesJetonsSePosentDansLeTapis() {
        for (int x = 0; x < RouletteLayout.WIDTH; x++) {
            for (int y = 0; y < RouletteLayout.HEIGHT; y++) {
                RouletteLayout.hit(x, y).ifPresent(bet -> {
                    int[] c = RouletteLayout.center(bet);
                    assertTrue(c[0] >= 0 && c[0] <= RouletteLayout.WIDTH && c[1] >= 0 && c[1] <= RouletteLayout.HEIGHT,
                            bet + " " + c[0] + "," + c[1]);
                });
            }
        }
        int[] zero = RouletteLayout.center(RouletteBet.straight(0).get());
        assertEquals(RouletteLayout.ZERO_W / 2, zero[0]);
    }
}
