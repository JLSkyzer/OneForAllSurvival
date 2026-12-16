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
}
