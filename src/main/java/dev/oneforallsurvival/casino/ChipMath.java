package dev.oneforallsurvival.casino;

import java.util.EnumMap;
import java.util.Map;

/** Les calculs purs des jetons (JUnit) : prix, valeur et décomposition « avec le moins de jetons possible ». */
public final class ChipMath {

    private ChipMath() {}

    /** La valeur, en unités, d'un lot de jetons. Les nombres négatifs comptent pour zéro. */
    public static long units(Map<ChipValue, Long> chips) {
        long total = 0L;
        for (Map.Entry<ChipValue, Long> entry : chips.entrySet()) {
            long count = Math.max(0L, entry.getValue());
            total = Math.addExact(total, Math.multiplyExact(count, entry.getKey().units()));
        }
        return total;
    }

    /** Le prix en cuivres de {@code units} unités de jeton, au prix {@code unitPrice} (cuivres par unité). */
    public static long price(long units, long unitPrice) {
        return Math.multiplyExact(Math.max(0L, units), Math.max(1L, unitPrice));
    }

    /** Les jetons, en nombre minimal, qui valent exactement {@code units} unités (25, puis 5, puis 1). */
    public static EnumMap<ChipValue, Long> fewest(long units) {
        EnumMap<ChipValue, Long> out = new EnumMap<>(ChipValue.class);
        long left = Math.max(0L, units);
        ChipValue[] all = ChipValue.values();
        for (int i = all.length - 1; i >= 0; i--) {
            long n = left / all[i].units();
            if (n > 0L) {
                out.put(all[i], n);
                left -= n * all[i].units();
            }
        }
        return out;
    }

    /**
     * Des jetons pris parmi ceux que le joueur tient et qui valent exactement {@code units} (les plus gros d'abord), ou rien si
     * la valeur exacte est impossible (le casino ne rend pas la monnaie à la table).
     */
    public static java.util.Optional<EnumMap<ChipValue, Long>> exact(long units, Map<ChipValue, Long> held) {
        if (units <= 0L) {
            return java.util.Optional.empty();
        }
        long h25 = Math.max(0L, held.getOrDefault(ChipValue.TWENTY_FIVE, 0L));
        long h5 = Math.max(0L, held.getOrDefault(ChipValue.FIVE, 0L));
        long h1 = Math.max(0L, held.getOrDefault(ChipValue.ONE, 0L));
        for (long n25 = Math.min(units / 25L, h25); n25 >= 0L; n25--) {
            long rest = units - n25 * 25L;
            for (long n5 = Math.min(rest / 5L, h5); n5 >= 0L; n5--) {
                long n1 = rest - n5 * 5L;
                if (n1 <= h1) {
                    EnumMap<ChipValue, Long> out = new EnumMap<>(ChipValue.class);
                    if (n25 > 0L) {
                        out.put(ChipValue.TWENTY_FIVE, n25);
                    }
                    if (n5 > 0L) {
                        out.put(ChipValue.FIVE, n5);
                    }
                    if (n1 > 0L) {
                        out.put(ChipValue.ONE, n1);
                    }
                    return java.util.Optional.of(out);
                }
            }
        }
        return java.util.Optional.empty();
    }
}
