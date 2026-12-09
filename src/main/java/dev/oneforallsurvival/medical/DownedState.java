package dev.oneforallsurvival.medical;

import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/**
 * L'état « à terre » d'un joueur : le temps qu'il lui reste à attendre un médecin (en tics de jeu connecté) et le
 * moment du monde où il est tombé. Il fait foi dans les données persistantes du joueur ({@link
 * Player#PERSISTED_NBT_TAG}, clé {@value #KEY}) : il survit à la déconnexion et à la relance du serveur ; l'effet
 * {@code downed} n'en est que la vue.
 */
public record DownedState(int ticksLeft, long sinceGameTime) {

    public static final String KEY = "oneforallsurvival_downed";
    private static final String TICKS = "ticks";
    private static final String SINCE = "since";

    public static Optional<DownedState> get(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(KEY, 10)) {
            return Optional.empty();
        }
        CompoundTag tag = persisted.getCompound(KEY);
        return Optional.of(new DownedState(Math.max(0, tag.getInt(TICKS)), tag.getLong(SINCE)));
    }

    public static void put(Player player, DownedState state) {
        CompoundTag tag = new CompoundTag();
        tag.putInt(TICKS, state.ticksLeft);
        tag.putLong(SINCE, state.sinceGameTime);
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
