package dev.oneforallsurvival.hospital.lying;

import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/**
 * L'état « allongé » d'un joueur : le bloc qui le porte (ancre), sa dimension, son cap, le point exact où il est couché
 * et ce qui l'a couché. Il fait foi dans les données persistantes du joueur ({@link Player#PERSISTED_NBT_TAG}, clé
 * {@value #KEY}) : il survit à la déconnexion et à la relance du serveur ; l'effet {@code lying} n'en est que la vue.
 */
public record LyingState(BlockPos anchor, String dimension, float yaw, LyingService.Cause cause, double x, double y,
        double z) {

    public static final String KEY = "oneforallsurvival_lying";
    private static final String ANCHOR = "anchor";
    private static final String DIMENSION = "dim";
    private static final String YAW = "yaw";
    private static final String CAUSE = "cause";
    private static final String X = "x";
    private static final String Y = "y";
    private static final String Z = "z";

    public static Optional<LyingState> get(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(KEY, 10)) {
            return Optional.empty();
        }
        CompoundTag tag = persisted.getCompound(KEY);
        int[] a = tag.getIntArray(ANCHOR);
        if (a.length != 3) {
            return Optional.empty();
        }
        LyingService.Cause cause;
        try {
            cause = LyingService.Cause.valueOf(tag.getString(CAUSE).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            cause = LyingService.Cause.TABLE;
        }
        return Optional.of(new LyingState(new BlockPos(a[0], a[1], a[2]), tag.getString(DIMENSION), tag.getFloat(YAW),
                cause, tag.getDouble(X), tag.getDouble(Y), tag.getDouble(Z)));
    }

    public static void put(Player player, LyingState state) {
        CompoundTag tag = new CompoundTag();
        tag.putIntArray(ANCHOR, new int[] {state.anchor.getX(), state.anchor.getY(), state.anchor.getZ()});
        tag.putString(DIMENSION, state.dimension);
        tag.putFloat(YAW, state.yaw);
        tag.putString(CAUSE, state.cause.name());
        tag.putDouble(X, state.x);
        tag.putDouble(Y, state.y);
        tag.putDouble(Z, state.z);
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.put(KEY, tag);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    public static void clear(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (persisted.contains(KEY)) {
            persisted.remove(KEY);
            player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        }
    }
}
