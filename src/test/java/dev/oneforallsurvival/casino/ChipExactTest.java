package dev.oneforallsurvival.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** {@link ChipMath#exact} : payer une valeur exacte (double, partage) avec les jetons que le joueur tient. */
class ChipExactTest {

    private static EnumMap<ChipValue, Long> held(long un, long cinq, long vingtCinq) {
        EnumMap<ChipValue, Long> out = new EnumMap<>(ChipValue.class);
        out.put(ChipValue.ONE, un);
        out.put(ChipValue.FIVE, cinq);
        out.put(ChipValue.TWENTY_FIVE, vingtCinq);
        return out;
    }

    @Test
    void prendLesPlusGrosJetonsPuisCompleteAvecLesPetits() {
        Optional<EnumMap<ChipValue, Long>> got = ChipMath.exact(32L, held(10, 10, 10));
        assertTrue(got.isPresent());
        assertEquals(32L, ChipMath.units(got.get()));
        assertEquals(1L, got.get().get(ChipValue.TWENTY_FIVE));
        assertEquals(1L, got.get().get(ChipValue.FIVE));
        assertEquals(2L, got.get().get(ChipValue.ONE));
    }

    @Test
    void sansMonnaieLaValeurExacteEstImpossible() {
        assertTrue(ChipMath.exact(10L, held(0, 0, 4)).isEmpty(), "des jetons de 25 ne font pas 10");
        assertTrue(ChipMath.exact(7L, held(0, 5, 0)).isEmpty(), "des jetons de 5 ne font pas 7");
        assertTrue(ChipMath.exact(30L, held(0, 1, 1)).isPresent());
    }

    @Test
    void sait_se_rabattre_sur_les_petits_jetons_quand_les_gros_manquent() {
        Optional<EnumMap<ChipValue, Long>> got = ChipMath.exact(25L, held(0, 5, 0));
        assertTrue(got.isPresent());
        assertEquals(5L, got.get().get(ChipValue.FIVE));
        assertTrue(ChipMath.exact(25L, held(24, 0, 0)).isEmpty());
        assertEquals(25L, ChipMath.units(ChipMath.exact(25L, held(25, 0, 0)).orElseThrow()));
    }

    @Test
    void zeroOuNegatifNeDonneRien() {
        assertTrue(ChipMath.exact(0L, held(5, 5, 5)).isEmpty());
        assertTrue(ChipMath.exact(-3L, held(5, 5, 5)).isEmpty());
    }
}
