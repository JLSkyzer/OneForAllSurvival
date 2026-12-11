package dev.oneforallsurvival.police.cell;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Une peine en cours. Elle vit dans les données persistantes du détenu, comme les menottes
 * ({@code ForgeData/PlayerPersisted/oneforallsurvival_detention}) : écrite avec son inventaire, au même instant. Seul le
 * temps <b>connecté</b> compte. Fil du serveur seulement.
 *
 * @param by le policier qui a incarcéré
 * @param byName son nom au moment du geste
 * @param durationMillis la peine
 * @param servedMillis le temps connecté déjà purgé
 * @param dimension le monde de la cellule
 * @param door la moitié basse de la porte
 * @param inside les cases de la cellule, relevées à l'incarcération
 * @param since l'heure de l'économie de l'incarcération
 */
public record Detention(UUID by, String byName, long durationMillis, long servedMillis, ResourceKey<Level> dimension,
        BlockPos door, List<BlockPos> inside, long since) {

    /** Clé sous {@code PlayerPersisted}. */
    public static final String KEY = "oneforallsurvival_detention";

    public Detention {
        inside = List.copyOf(inside);
    }

    @Override
    public String toString() {
        return "Detention[" + servedMillis + "/" + durationMillis + " ms]";
    }

    public boolean served() {
        return servedMillis >= durationMillis;
    }

    /** Le temps restant, jamais négatif. */
    public long remainingMillis() {
        return Math.max(0L, durationMillis - servedMillis);
    }

    public Detention withServed(long millis) {
        return new Detention(by, byName, durationMillis, millis, dimension, door, inside, since);
    }

    /** Vrai si ce joueur purge une peine (lecture sans décoder : appelé à chaque événement). */
    public static boolean isJailed(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).contains(KEY, 10);
    }

    public static Optional<Detention> read(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        return persisted.contains(KEY, 10) ? Optional.of(fromTag(persisted.getCompound(KEY))) : Optional.empty();
    }

    /** Écrit la peine ; {@code null} la retire. */
    public static void write(Player player, @Nullable Detention detention) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (detention == null) {
            persisted.remove(KEY);
        } else {
            persisted.put(KEY, detention.toTag());
        }
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("by", by);
        tag.putString("byName", byName);
        tag.putLong("duration", durationMillis);
        tag.putLong("served", servedMillis);
        tag.putString("dimension", dimension.location().toString());
        tag.putLong("door", door.asLong());
        tag.putLongArray("inside", inside.stream().mapToLong(BlockPos::asLong).toArray());
        tag.putLong("since", since);
        return tag;
    }

    static Detention fromTag(CompoundTag tag) {
        ResourceLocation dimension = ResourceLocation.tryParse(tag.getString("dimension"));
        List<BlockPos> inside = new ArrayList<>();
        for (long pos : tag.getLongArray("inside")) {
            inside.add(BlockPos.of(pos));
        }
        return new Detention(tag.hasUUID("by") ? tag.getUUID("by") : new UUID(0L, 0L), tag.getString("byName"),
                Math.max(0L, tag.getLong("duration")), Math.max(0L, tag.getLong("served")),
                dimension == null ? Level.OVERWORLD : ResourceKey.create(Registries.DIMENSION, dimension),
                BlockPos.of(tag.getLong("door")), inside, tag.getLong("since"));
    }
}
