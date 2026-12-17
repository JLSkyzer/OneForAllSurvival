package dev.oneforallsurvival.casino.fairness;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Les livres d'équité du monde, un par jeu posé. Un jeu retiré garde son livre (la trace ne s'efface pas en cassant la table),
 * mais il ne sert plus au nouveau jeu posé à la même place.
 */
public final class FairnessData extends SavedData {

    public static final String KEY = "oneforallsurvival_casino_fairness";

    private final Map<GlobalPos, FairBook> live = new LinkedHashMap<>();
    private final List<Map.Entry<GlobalPos, FairBook>> archive = new ArrayList<>();

    public static FairnessData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FairnessData::load, FairnessData::new, KEY);
    }

    /** Le livre de ce jeu, créé au besoin ; un livre d'un autre casino ou d'un autre jeu à cette place est archivé. */
    public FairBook book(GlobalPos pos, String casino, CasinoGame game) {
        FairBook book = live.get(pos);
        if (book != null && (book.game != game || !book.casino.equalsIgnoreCase(casino))) {
            retire(pos);
            book = null;
        }
        if (book == null) {
            book = new FairBook(casino, game);
            live.put(pos, book);
            setDirty();
        }
        return book;
    }

    @Nullable
    public FairBook existing(GlobalPos pos) {
        return live.get(pos);
    }

    /** Le jeu est retiré du monde. */
    public void retire(GlobalPos pos) {
        FairBook book = live.remove(pos);
        if (book == null) {
            return;
        }
        book.retire(System.currentTimeMillis());
        if (!book.changes().isEmpty()) {
            archive.add(Map.entry(pos, book));
        }
        setDirty();
    }

    /** Les jeux retirés de ce casino, du même genre. */
    public List<FairBook> removed(String casino, CasinoGame game) {
        return archive.stream().map(Map.Entry::getValue)
                .filter(b -> b.game == game && b.casino.equalsIgnoreCase(casino)).toList();
    }

    /** Tous les livres, posés puis retirés, avec leur place. */
    public List<Map.Entry<GlobalPos, FairBook>> all() {
        List<Map.Entry<GlobalPos, FairBook>> out = new ArrayList<>(live.entrySet());
        out.addAll(archive);
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Map.Entry<GlobalPos, FairBook> e : all()) {
            CompoundTag one = e.getValue().toTag();
            one.putString("dim", e.getKey().dimension().location().toString());
            one.putLong("at", e.getKey().pos().asLong());
            list.add(one);
        }
        tag.put("books", list);
        return tag;
    }

    public static FairnessData load(CompoundTag tag) {
        FairnessData data = new FairnessData();
        for (Tag raw : tag.getList("books", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            ResourceLocation dim = ResourceLocation.tryParse(one.getString("dim"));
            FairBook book = FairBook.fromTag(one);
            if (dim == null || book == null) {
                continue;
            }
            GlobalPos pos = GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(one.getLong("at")));
            if (book.removed()) {
                data.archive.add(Map.entry(pos, book));
            } else {
                data.live.put(pos, book);
            }
        }
        return data;
    }
}
