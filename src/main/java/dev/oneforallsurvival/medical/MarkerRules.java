package dev.oneforallsurvival.medical;

import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/**
 * Ce que l'alerte dit d'un blessé à terre à un médecin (lot M2, tâche 4) : la distance arrondie au bloc, la direction en
 * huit secteurs de 45 degrés (nord au milieu du secteur nord, frontières à 22,5 degrés), « dans un autre monde » quand
 * le blessé n'est pas dans la même dimension. Règles pures : le serveur et le repère du client s'en servent.
 */
public final class MarkerRules {

    /** Les huit secteurs, dans le sens des aiguilles d'une montre depuis le nord (Minecraft : nord = -z, est = +x). */
    public enum Direction {
        NORTH("n"), NORTH_EAST("ne"), EAST("e"), SOUTH_EAST("se"), SOUTH("s"), SOUTH_WEST("sw"), WEST("w"), NORTH_WEST("nw");

        private final String key;

        Direction(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }
    }

    public static final String KEY = "message.oneforallsurvival.downed.";

    private MarkerRules() {}

    /** Distance entre deux points, arrondie au bloc le plus proche. */
    public static int distance(Vec3 from, Vec3 to) {
        return (int) Math.round(from.distanceTo(to));
    }

    /**
     * Le secteur où se trouve {@code to} vu de {@code from} (le plan horizontal seul). Pile au-dessus ou au-dessous :
     * nord (aucune direction ne vaut mieux).
     */
    public static Direction direction(Vec3 from, Vec3 to) {
        return sector(to.x - from.x, to.z - from.z);
    }

    /** Le secteur d'un décalage (est, sud) ; les bornes à 22,5, 67,5... degrés tombent dans le secteur suivant. */
    public static Direction sector(double dx, double dz) {
        if (dx == 0 && dz == 0) {
            return Direction.NORTH;
        }
        // Angle depuis le nord (-z), croissant vers l'est (+x), entre 0 et 360.
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        if (angle < 0) {
            angle += 360.0;
        }
        int index = (int) Math.floor((angle + 22.5) / 45.0) % 8;
        return Direction.values()[index];
    }

    /**
     * La position dite à un médecin : « à 42 blocs (nord-est) » ou « dans un autre monde ». À placer après « est à
     * terre » dans l'alerte.
     */
    public static Component describe(Vec3 from, Vec3 to, boolean sameLevel) {
        if (!sameLevel) {
            return Component.translatable(KEY + "where.other_world");
        }
        int blocks = distance(from, to);
        Component direction = Component.translatable(KEY + "dir." + direction(from, to).key());
        return Component.translatable(KEY + (blocks <= 1 ? "where.one" : "where.many"), blocks, direction);
    }
}
