package dev.oneforallsurvival.hospital.station;

import java.util.Map;
import net.minecraft.core.Direction;

/**
 * La place des LED et des tracés sur les blocs d'Hospitals (revue M6). Un voyant se pose à fleur de la face avant du
 * modèle, à un endroit relevé sur le modèle (pixels, bloc tourné au nord), puis tourne avec le bloc : il fait partie de
 * l'appareil au lieu de flotter à l'angle de sa case. Hospitals n'est ni modifié ni lié à la compilation.
 */
public final class StationLights {

    /** Côté d'une LED et son épaisseur, en pixels. */
    private static final float SIZE = 1.0F;
    private static final float DEPTH = 0.3F;

    /** Un écran sur lequel tracer le pouls : {x0, y0, x1, y1, z de la face}, en pixels. */
    public record Screen(float x0, float y0, float x1, float y1, float z) {}

    /**
     * {@code power} et {@code drip} : {x, y, z de la face avant} du coin bas de la LED, en pixels ; {@code drip} seulement
     * sur la perche, {@code screen} seulement sur les appareils à écran de surveillance.
     */
    public record Spot(float[] power, float[] drip, Screen screen) {}

    private static final Map<String, Spot> SPOTS = Map.ofEntries(
            spot("x_ray_machine", 7.5F, 21.9F, 4.875F),
            spot("xray_bucky_stand", 11.3F, 15.2F, 9.375F),
            spot("xray_light_box_blank", 14.6F, 0.2F, 14.0F),
            spot("operating_table", 12.5F, 14.6F, 0.0F),
            spot("anaesthetic_machine", 9.0F, 26.5F, 8.25F),
            spot("centrifuge", 12.8F, 11.5F, 0.0F),
            spot("refridgerated_centrifuge", 12.0F, 2.6F, 2.875F),
            spot("purifier", 13.0F, 13.0F, 0.0F),
            spot("analytical_balance", 10.2F, 0.6F, 2.125F),
            spot("compounding_isolator", 0.5F, 28.6F, 0.0F),
            spot("capsule_filling_machine", 12.8F, 1.4F, 1.625F),
            spot("bottle_filling_machine", 9.4F, 1.0F, 9.125F),
            Map.entry("hospitals:heart_rate_monitor", new Spot(new float[] {10.4F, 21.55F, 6.625F}, null,
                    new Screen(5.3F, 22.3F, 10.7F, 25.2F, 6.75F))),
            Map.entry("hospitals:bedside_head_unit", new Spot(new float[] {7.5F, 2.2F, 15.0F}, null,
                    new Screen(-13.9F, 6.9F, -8.1F, 10.7F, 11.5F))),
            Map.entry("hospitals:iv_stand", new Spot(new float[] {8.4F, 19.1F, 6.75F},
                    new float[] {9.6F, 19.1F, 6.75F}, null)));

    /** Un bloc qu'un pack ajouterait à l'étiquette : la LED au milieu du haut de sa face avant. */
    private static final Spot FALLBACK = new Spot(new float[] {7.5F, 14.0F, 0.0F}, new float[] {9.5F, 14.0F, 0.0F}, null);

    private StationLights() {}

    private static Map.Entry<String, Spot> spot(String path, float x, float y, float z) {
        return Map.entry("hospitals:" + path, new Spot(new float[] {x, y, z}, null, null));
    }

    public static boolean hasSpot(String blockId) {
        return SPOTS.containsKey(blockId);
    }

    public static Spot spot(String blockId) {
        return SPOTS.getOrDefault(blockId, FALLBACK);
    }

    /** La boîte {x0, y0, z0, x1, y1, z1}, en blocs, d'une LED posée sur la face avant en {@code at}. */
    public static float[] box(float[] at, Direction facing) {
        float[] north = {at[0] / 16.0F, at[1] / 16.0F, (at[2] - DEPTH) / 16.0F, (at[0] + SIZE) / 16.0F,
                (at[1] + SIZE) / 16.0F, at[2] / 16.0F};
        return rotate(north, facing);
    }

    /** Tourne une boîte du bloc « au nord » vers {@code facing}, comme le {@code y} de l'état de bloc. */
    public static float[] rotate(float[] b, Direction facing) {
        float[] a = point(b[0], b[2], facing);
        float[] c = point(b[3], b[5], facing);
        return new float[] {Math.min(a[0], c[0]), b[1], Math.min(a[1], c[1]), Math.max(a[0], c[0]), b[4],
                Math.max(a[1], c[1])};
    }

    /** Un point {x, z} du bloc « au nord », une fois le bloc tourné vers {@code facing}. */
    public static float[] point(float x, float z, Direction facing) {
        return switch (facing) {
            case EAST -> new float[] {1.0F - z, x};
            case SOUTH -> new float[] {1.0F - x, 1.0F - z};
            case WEST -> new float[] {z, 1.0F - x};
            default -> new float[] {x, z};
        };
    }
}
