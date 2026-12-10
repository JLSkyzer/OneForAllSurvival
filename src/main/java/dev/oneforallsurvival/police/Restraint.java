package dev.oneforallsurvival.police;

import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * L'état de menottes d'un joueur : qui les a posées, depuis quand, combien de temps connecté elles ont déjà tenu, et la
 * pile d'objet elle-même (gardée telle quelle : nom, étiquette). Il vit dans les données persistantes du joueur
 * ({@code ForgeData/PlayerPersisted/oneforallsurvival_restraint}) : Minecraft l'écrit avec son inventaire, au même
 * instant, et le recopie à la réapparition ; le mod n'écrit rien lui-même sur le disque. Fil du serveur seulement.
 *
 * @param by le policier qui les a posées
 * @param byName son nom au moment du geste
 * @param connectedMillis le temps connecté déjà passé sous menottes (rien ne compte hors ligne)
 * @param cuffs la pile posée (un exemplaire)
 * @param since l'heure de l'économie de la pose
 */
public record Restraint(UUID by, String byName, long connectedMillis, ItemStack cuffs, long since) {

    /** Clé sous {@code PlayerPersisted}. */
    public static final String KEY = "oneforallsurvival_restraint";

    private static final String BY = "by";
    private static final String BY_NAME = "byName";
    private static final String CONNECTED = "connected";
    private static final String CUFFS = "cuffs";
    private static final String SINCE = "since";

    @Override
    public String toString() {
        return "Restraint[" + connectedMillis + " ms]";
    }

    /** Vrai si ce joueur porte des menottes (lecture sans décoder la pile : appelé à chaque événement). */
    public static boolean isCuffed(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).contains(KEY, 10);
    }

    public static Optional<Restraint> read(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(KEY, 10)) {
            return Optional.empty();
        }
        return Optional.of(fromTag(persisted.getCompound(KEY)));
    }

    /** Écrit l'état ; {@code null} le retire. */
    public static void write(Player player, @Nullable Restraint restraint) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (restraint == null) {
            persisted.remove(KEY);
        } else {
            persisted.put(KEY, restraint.toTag());
        }
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    public Restraint withConnectedMillis(long millis) {
        return new Restraint(by, byName, millis, cuffs, since);
    }

    CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID(BY, by);
        tag.putString(BY_NAME, byName);
        tag.putLong(CONNECTED, connectedMillis);
        tag.put(CUFFS, cuffs.save(new CompoundTag()));
        tag.putLong(SINCE, since);
        return tag;
    }

    static Restraint fromTag(CompoundTag tag) {
        return new Restraint(tag.hasUUID(BY) ? tag.getUUID(BY) : new UUID(0L, 0L), tag.getString(BY_NAME),
                Math.max(0L, tag.getLong(CONNECTED)), ItemStack.of(tag.getCompound(CUFFS)), tag.getLong(SINCE));
    }
}
