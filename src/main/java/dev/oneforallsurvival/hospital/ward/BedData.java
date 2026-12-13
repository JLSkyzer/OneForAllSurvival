package dev.oneforallsurvival.hospital.ward;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/**
 * Le séjour en cours au lit, dans les données persistantes du joueur (à côté de l'état « allongé ») : le lit, l'avance du
 * repos vers le prochain soin, les tics passés au lit et les tics de convalescence à ôter. Il ne compte que les tics
 * connectés : la déconnexion fige tout, la relance du serveur aussi.
 */
record BedData(BlockPos bed, double progress, int ticks, int extra) {

    static final String KEY = "oneforallsurvival_bed";

    static BedData start(BlockPos bed) {
        return new BedData(bed.immutable(), 0, 0, 0);
    }

    static Optional<BedData> get(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(KEY, 10)) {
            return Optional.empty();
        }
        CompoundTag tag = persisted.getCompound(KEY);
        return Optional.of(new BedData(BlockPos.of(tag.getLong("bed")), tag.getDouble("progress"), tag.getInt("ticks"),
                tag.getInt("extra")));
    }

    void put(Player player) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("bed", bed.asLong());
        tag.putDouble("progress", progress);
        tag.putInt("ticks", ticks);
        tag.putInt("extra", extra);
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.put(KEY, tag);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    static void clear(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (persisted.contains(KEY)) {
            persisted.remove(KEY);
            player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        }
    }
}
