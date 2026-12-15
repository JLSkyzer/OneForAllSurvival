package dev.oneforallsurvival.police.evidence;

/** Les règles pures des taches de sang et des échantillons (lot P4, feature 55). */
public final class StainRules {

    private StainRules() {}

    /** Une tache faite à {@code at} a-t-elle disparu à l'instant {@code now} (temps du monde, en tics) ? */
    public static boolean expired(long at, long now, int minutes) {
        return now - at > minutes * 60L * 20L;
    }

    /** Le point {@code (dx, dy, dz)} est-il dans la boule de ce rayon ? */
    public static boolean within(double dx, double dy, double dz, double radius) {
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    /**
     * L'heure réelle des faits arrondie au multiple de {@code roundMinutes} le plus proche : « approximative » (cahier,
     * 55). Jamais plus précise que ce pas.
     */
    public static long approximate(long epochMillis, int roundMinutes) {
        long step = Math.max(1, roundMinutes) * 60_000L;
        return Math.floorDiv(epochMillis + step / 2, step) * step;
    }
}
