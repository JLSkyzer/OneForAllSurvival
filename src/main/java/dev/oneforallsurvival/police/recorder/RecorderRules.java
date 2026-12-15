package dev.oneforallsurvival.police.recorder;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

/**
 * Les règles pures de l'enregistreur de passage (cahier du policier, feature 66 ; lot P5, tâche 5) : la zone surveillée
 * (trois tailles bornées, centrée sur le bloc), qui lit et qui règle, la forme d'une heure. Aucun monde ici.
 */
public final class RecorderRules {

    /** Taille de départ de la zone : de quoi couvrir une porte et le couloir derrière, sous les maxima de départ. */
    public static final Zone DEFAULT_ZONE = new Zone(5, 3, 5);

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm:ss", Locale.ROOT);

    private RecorderRules() {}

    /** Les trois tailles de la zone, en blocs : est-ouest, hauteur, nord-sud. */
    public record Zone(int x, int y, int z) {}

    /** Les tailles ramenées entre 1 et leur maximum (une zone n'est jamais vide, jamais plus grande que le réglage). */
    public static Zone clamp(int x, int y, int z, int maxX, int maxY, int maxZ) {
        return new Zone(Math.max(1, Math.min(maxX, x)), Math.max(1, Math.min(maxY, y)), Math.max(1, Math.min(maxZ, z)));
    }

    /** La boîte surveillée : centrée sur le bloc, dans les trois directions. */
    public static AABB box(BlockPos pos, Zone zone) {
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.5;
        double cz = pos.getZ() + 0.5;
        return new AABB(cx - zone.x() / 2.0, cy - zone.y() / 2.0, cz - zone.z() / 2.0, cx + zone.x() / 2.0,
                cy + zone.y() / 2.0, cz + zone.z() / 2.0);
    }

    /** Qui lit : le propriétaire, un policier, l'équipe du serveur (cahier : « le propriétaire et les policiers »). */
    public static boolean mayRead(boolean owner, boolean police, boolean staff) {
        return owner || police || staff;
    }

    /** Qui règle la zone : le propriétaire et l'équipe seulement (un policier lit, il ne reconfigure pas). */
    public static boolean mayConfigure(boolean owner, boolean staff) {
        return owner || staff;
    }

    /** Une lecture est notée au journal quand un policier lit un enregistreur qui n'est pas le sien (cahier, §4). */
    public static boolean journalsRead(boolean owner, boolean police) {
        return police && !owner;
    }

    /** Une heure de l'horloge du serveur, au format « 16/12 22:13:04 ». */
    public static String format(long epochMillis, ZoneId zone) {
        return TIME.format(Instant.ofEpochMilli(epochMillis).atZone(zone));
    }
}
