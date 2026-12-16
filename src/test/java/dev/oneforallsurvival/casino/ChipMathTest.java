package dev.oneforallsurvival.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.EnumMap;
import org.junit.jupiter.api.Test;

class ChipMathTest {

    private static EnumMap<ChipValue, Long> chips(long ones, long fives, long twentyFives) {
        EnumMap<ChipValue, Long> out = new EnumMap<>(ChipValue.class);
        out.put(ChipValue.ONE, ones);
        out.put(ChipValue.FIVE, fives);
        out.put(ChipValue.TWENTY_FIVE, twentyFives);
        return out;
    }

    @Test
    void valeurDesTroisJetons() {
        assertEquals(1L, ChipValue.ONE.units());
        assertEquals(5L, ChipValue.FIVE.units());
        assertEquals(25L, ChipValue.TWENTY_FIVE.units());
        assertEquals(3L + 10L + 50L, ChipMath.units(chips(3, 2, 2)));
    }

    @Test
    void lePrixEstLeProduitDesUnitesEtDuPrixUnitaire() {
        assertEquals(630L, ChipMath.price(63L, 10L));
        assertEquals(0L, ChipMath.price(0L, 10L));
        assertEquals(0L, ChipMath.price(-5L, 10L));
    }

    @Test
    void lePrixDepasseSansSilence() {
        assertThrows(ArithmeticException.class, () -> ChipMath.price(Long.MAX_VALUE, 10L));
    }

    @Test
    void lesNombresNegatifsComptentPourZero() {
        assertEquals(5L, ChipMath.units(chips(-3, 1, 0)));
    }

    @Test
    void decompositionAvecLeMoinsDeJetons() {
        // 63 = 2 x 25 + 2 x 5 + 3 x 1
        assertEquals(chips(3, 2, 2), ChipMath.fewest(63L));
        EnumMap<ChipValue, Long> exact = new EnumMap<>(ChipValue.class);
        exact.put(ChipValue.TWENTY_FIVE, 1L);
        assertEquals(exact, ChipMath.fewest(25L));
        assertEquals(new EnumMap<ChipValue, Long>(ChipValue.class), ChipMath.fewest(0L));
    }

    @Test
    void decompositionRetrouveLaValeur() {
        for (long units = 0; units < 300; units++) {
            assertEquals(units, ChipMath.units(ChipMath.fewest(units)));
        }
    }
}
