package dev.oneforallsurvival.police.warrant;

import java.util.UUID;
import javax.annotation.Nullable;

/** Les règles du mandat de perquisition, sans Minecraft (essais JUnit). */
public final class WarrantRules {

    public static final int RADIUS_MIN = 1;
    public static final int RADIUS_MAX = 32;
    /** Mandats en cours au plus : le bureau les montre tous. */
    public static final int MAX_ACTIVE = 16;

    private WarrantRules() {}

    public static boolean valid(long expires, long now) {
        return now < expires;
    }

    /** Minutes restantes, arrondies au-dessus ; 0 une fois le mandat mort. */
    public static int minutesLeft(long expires, long now) {
        return expires <= now ? 0 : (int) Math.min(Integer.MAX_VALUE, (expires - now + 1199) / 1200);
    }

    /** Une zone est un cercle vu du ciel, à toute hauteur : une cave ou un étage en font partie. */
    public static boolean inZone(int centreX, int centreZ, int radius, int x, int z) {
        long dx = x - centreX;
        long dz = z - centreZ;
        return dx * dx + dz * dz <= (long) radius * radius;
    }

    /** Un mandat sur une personne vise ce qui est à elle, où que ce soit. */
    public static boolean onOwner(UUID target, @Nullable UUID owner) {
        return owner != null && owner.equals(target);
    }
}
