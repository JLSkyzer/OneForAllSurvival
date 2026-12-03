package dev.oneforallsurvival.nickname;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Sauvegarde des {@link NicknameData} dans le monde principal ({@code data/oneforallsurvival_nicknames.dat}). */
public final class NicknameSavedData extends SavedData {

    public static final String KEY = "oneforallsurvival_nicknames";

    private final NicknameData data;

    private NicknameSavedData(NicknameData data) {
        this.data = data;
    }

    /** Relit des données sauvées (le chargeur du stockage du monde). */
    public static NicknameSavedData load(CompoundTag tag) {
        return new NicknameSavedData(NicknameData.load(tag));
    }

    public static NicknameSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                NicknameSavedData::load,
                () -> new NicknameSavedData(new NicknameData()),
                KEY);
    }

    /** Les données ; après chaque modification, appeler {@link #changed()}. */
    public NicknameData data() {
        return data;
    }

    /** Marque le monde à sauver. */
    public void changed() {
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.merge(data.save());
        return tag;
    }
}
