package dev.oneforallsurvival.police;

/** Les règles chiffrées du taser, sans Minecraft. */
public final class TaserRules {

    private TaserRules() {}

    /** Un tir part si la batterie contient tout son coût : jamais de tir à moitié payé, jamais de charge négative. */
    public static boolean canFire(int stored, int cost) {
        return cost > 0 && stored >= cost;
    }
}
