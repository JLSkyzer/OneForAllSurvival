package dev.oneforallsurvival.casino.roulette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class RouletteBetTest {

    private static RouletteBet bet(Optional<RouletteBet> bet) {
        return bet.orElseThrow();
    }

    @Test
    void chaqueGenreDeMisePaieLeBonMultiple() {
        assertEquals(35, bet(RouletteBet.straight(17)).multiplier());
        assertEquals(17, bet(RouletteBet.split(17, 20)).multiplier());
        assertEquals(11, bet(RouletteBet.street(4)).multiplier());
        assertEquals(8, bet(RouletteBet.corner(14)).multiplier());
        assertEquals(2, bet(RouletteBet.dozen(2)).multiplier());
        assertEquals(2, bet(RouletteBet.column(3)).multiplier());
        for (RouletteBet.Kind kind : RouletteLayout.SIMPLE) {
            assertEquals(1, bet(RouletteBet.simple(kind)).multiplier(), kind.name());
        }
    }

    @Test
    void lesMisesCouvrentLesBonsNumeros() {
        assertTrue(bet(RouletteBet.straight(0)).covers(0));
        assertFalse(bet(RouletteBet.straight(0)).covers(1));
        assertEquals(3, bet(RouletteBet.street(0)).numbers().length);
        assertTrue(bet(RouletteBet.street(11)).covers(34) && bet(RouletteBet.street(11)).covers(36));
        assertTrue(bet(RouletteBet.dozen(1)).covers(12) && !bet(RouletteBet.dozen(1)).covers(13));
        assertTrue(bet(RouletteBet.dozen(3)).covers(36) && !bet(RouletteBet.dozen(3)).covers(24));
        assertTrue(bet(RouletteBet.column(1)).covers(34) && !bet(RouletteBet.column(1)).covers(35));
        assertTrue(bet(RouletteBet.column(3)).covers(3) && bet(RouletteBet.column(3)).covers(36));
        assertEquals(4, bet(RouletteBet.corner(0)).numbers().length);
        assertTrue(bet(RouletteBet.corner(0)).covers(0) && bet(RouletteBet.corner(0)).covers(3));
        assertTrue(bet(RouletteBet.corner(14)).covers(14) && bet(RouletteBet.corner(14)).covers(15)
                && bet(RouletteBet.corner(14)).covers(17) && bet(RouletteBet.corner(14)).covers(18));
    }

    @Test
    void lesMisesSimplesCouvrentDixHuitNumerosEtJamaisLeZero() {
        for (RouletteBet.Kind kind : RouletteLayout.SIMPLE) {
            RouletteBet simple = bet(RouletteBet.simple(kind));
            assertEquals(18, simple.numbers().length, kind.name());
            assertFalse(simple.covers(0), kind.name() + " perdue sur le 0");
        }
        assertTrue(bet(RouletteBet.simple(RouletteBet.Kind.RED)).covers(1));
        assertTrue(bet(RouletteBet.simple(RouletteBet.Kind.BLACK)).covers(2));
        assertTrue(bet(RouletteBet.simple(RouletteBet.Kind.EVEN)).covers(36));
        assertTrue(bet(RouletteBet.simple(RouletteBet.Kind.ODD)).covers(35));
        assertTrue(bet(RouletteBet.simple(RouletteBet.Kind.LOW)).covers(18));
        assertTrue(bet(RouletteBet.simple(RouletteBet.Kind.HIGH)).covers(19));
    }

    @Test
    void dixHuitRougesEtDixHuitNoirs() {
        int red = 0;
        int black = 0;
        for (int n = 1; n <= 36; n++) {
            if (RouletteBet.isRed(n)) {
                red++;
            }
            if (RouletteBet.isBlack(n)) {
                black++;
            }
            assertFalse(RouletteBet.isRed(n) && RouletteBet.isBlack(n));
        }
        assertEquals(18, red);
        assertEquals(18, black);
        assertFalse(RouletteBet.isRed(0) || RouletteBet.isBlack(0));
    }

    @Test
    void unChevalNeDoitCouvrirQueDesVoisins() {
        assertTrue(RouletteBet.split(0, 1).isPresent() && RouletteBet.split(0, 2).isPresent()
                && RouletteBet.split(3, 0).isPresent());
        assertTrue(RouletteBet.split(1, 2).isPresent());
        assertTrue(RouletteBet.split(5, 8).isPresent());
        assertFalse(RouletteBet.split(3, 4).isPresent(), "3 est en haut d'une transversale, 4 en bas de la suivante");
        assertFalse(RouletteBet.split(1, 5).isPresent());
        assertFalse(RouletteBet.split(0, 4).isPresent());
        assertFalse(RouletteBet.split(7, 7).isPresent());
        assertFalse(RouletteBet.split(35, 38).isPresent());
        assertEquals(bet(RouletteBet.split(8, 5)), bet(RouletteBet.split(5, 8)));
    }

    @Test
    void unCarreEstUnBlocDeDeuxParDeux() {
        assertFalse(RouletteBet.corner(3).isPresent(), "3 est en haut du tapis : pas de carré vers le haut");
        assertFalse(RouletteBet.corner(33).isPresent(), "33 est en haut de la dernière transversale");
        assertTrue(RouletteBet.corner(32).isPresent());
        assertFalse(RouletteBet.corner(35).isPresent());
        assertFalse(RouletteBet.corner(36).isPresent());
        assertFalse(RouletteBet.corner(-1).isPresent());
        assertTrue(RouletteBet.corner(1).isPresent() && RouletteBet.corner(2).isPresent());
    }

    @Test
    void lesIndicesHorsTapisSontRefuses() {
        assertFalse(RouletteBet.straight(37).isPresent());
        assertFalse(RouletteBet.straight(-1).isPresent());
        assertFalse(RouletteBet.street(12).isPresent());
        assertFalse(RouletteBet.dozen(0).isPresent());
        assertFalse(RouletteBet.dozen(4).isPresent());
        assertFalse(RouletteBet.column(0).isPresent());
        assertFalse(RouletteBet.simple(RouletteBet.Kind.STRAIGHT).isPresent());
        assertFalse(RouletteBet.fromWire(99, 0, 0).isPresent());
        assertFalse(RouletteBet.fromWire(-1, 0, 0).isPresent());
    }

    @Test
    void leFilRedonneLaMemeMise() {
        java.util.List<RouletteBet> all = new java.util.ArrayList<>();
        for (int n = 0; n <= 36; n++) {
            all.add(bet(RouletteBet.straight(n)));
        }
        for (int a = 0; a <= 36; a++) {
            for (int b = a + 1; b <= 36; b++) {
                RouletteBet.split(a, b).ifPresent(all::add);
            }
        }
        for (int s = 0; s < 12; s++) {
            all.add(bet(RouletteBet.street(s)));
        }
        for (int a = 0; a <= 36; a++) {
            RouletteBet.corner(a).ifPresent(all::add);
        }
        for (int i = 1; i <= 3; i++) {
            all.add(bet(RouletteBet.dozen(i)));
            all.add(bet(RouletteBet.column(i)));
        }
        for (RouletteBet.Kind kind : RouletteLayout.SIMPLE) {
            all.add(bet(RouletteBet.simple(kind)));
        }
        // 37 pleins, 3 + 33 + 24 = 60 chevaux (dont 3 avec le 0), 12 transversales, 1 + 22 carrés, 3 + 3, 6.
        assertEquals(37 + 60 + 12 + 23 + 6 + 6, all.size());
        for (RouletteBet original : all) {
            RouletteBet again = bet(RouletteBet.fromWire(original.kind().ordinal(), original.wireP0(), original.wireP1()));
            assertEquals(original, again, original.toString());
        }
    }

    @Test
    void ParTypeLesChevauxEtCarresCompteBon() {
        int splits = 0;
        for (int a = 0; a <= 36; a++) {
            for (int b = a + 1; b <= 36; b++) {
                if (RouletteBet.split(a, b).isPresent()) {
                    splits++;
                }
            }
        }
        assertEquals(60, splits, "3 avec le 0, 24 verticaux (12 x 2), 33 horizontaux (11 x 3)");
        int corners = 0;
        for (int a = 0; a <= 36; a++) {
            if (RouletteBet.corner(a).isPresent()) {
                corners++;
            }
        }
        assertEquals(23, corners, "22 carrés (11 x 2) et 0-1-2-3");
    }
}
