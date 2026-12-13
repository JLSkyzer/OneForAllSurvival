package dev.oneforallsurvival.police.warrant;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Les mandats délivrés et les avis qui attendent leur destinataire. Fil du serveur. */
public final class WarrantStore extends SavedData {

    static final String KEY = "oneforallsurvival_warrants";

    /**
     * Un mandat. {@code zone} : un cercle autour de ({@code x}, {@code z}) dans {@code dimension} ; sinon les serrures
     * de {@code target}. {@code executed} : les propriétaires chez qui il a déjà servi.
     */
    public record Warrant(int id, boolean zone, UUID target, String targetName, String dimension, int x, int z,
            int radius, long expires, String reason, String issuer, Set<UUID> executed) {

        /** Ce qu'il vise, pour le registre, le bureau et le papier. */
        public String label() {
            return zone ? x + " / " + z + " (rayon " + radius + ")" : targetName;
        }
    }

    private final Map<Integer, Warrant> warrants = new LinkedHashMap<>();
    private final Map<UUID, List<String>> notices = new LinkedHashMap<>();
    private int nextId = 1;

    public static WarrantStore get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(WarrantStore::load, WarrantStore::new, KEY);
    }

    int newId() {
        setDirty();
        return nextId++;
    }

    void put(Warrant warrant) {
        warrants.put(warrant.id(), warrant);
        setDirty();
    }

    public Warrant byId(int id) {
        return warrants.get(id);
    }

    public boolean remove(int id) {
        boolean removed = warrants.remove(id) != null;
        if (removed) {
            setDirty();
        }
        return removed;
    }

    /** Les mandats en cours à cet instant ; les morts sont oubliés au passage. */
    public List<Warrant> active(long now) {
        if (warrants.values().removeIf(w -> !WarrantRules.valid(w.expires(), now))) {
            setDirty();
        }
        return List.copyOf(warrants.values());
    }

    void notice(UUID person, String text) {
        notices.computeIfAbsent(person, k -> new ArrayList<>()).add(text);
        setDirty();
    }

    /** Les avis de cette personne, retirés d'ici. */
    List<String> takeNotices(UUID person) {
        List<String> out = notices.remove(person);
        if (out != null) {
            setDirty();
        }
        return out == null ? List.of() : out;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Warrant w : warrants.values()) {
            CompoundTag one = new CompoundTag();
            one.putInt("id", w.id());
            one.putBoolean("zone", w.zone());
            one.putUUID("target", w.target());
            one.putString("name", w.targetName());
            one.putString("dim", w.dimension());
            one.putInt("x", w.x());
            one.putInt("z", w.z());
            one.putInt("radius", w.radius());
            one.putLong("expires", w.expires());
            one.putString("reason", w.reason());
            one.putString("issuer", w.issuer());
            ListTag executed = new ListTag();
            w.executed().forEach(id -> executed.add(NbtUtils.createUUID(id)));
            one.put("executed", executed);
            list.add(one);
        }
        tag.put("warrants", list);
        ListTag waiting = new ListTag();
        notices.forEach((person, texts) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("id", person);
            ListTag lines = new ListTag();
            texts.forEach(t -> lines.add(StringTag.valueOf(t)));
            one.put("lines", lines);
            waiting.add(one);
        });
        tag.put("notices", waiting);
        tag.putInt("next", nextId);
        return tag;
    }

    static WarrantStore load(CompoundTag tag) {
        WarrantStore store = new WarrantStore();
        for (Tag element : tag.getList("warrants", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) element;
            Set<UUID> executed = new LinkedHashSet<>();
            one.getList("executed", Tag.TAG_INT_ARRAY).forEach(id -> executed.add(NbtUtils.loadUUID(id)));
            store.warrants.put(one.getInt("id"), new Warrant(one.getInt("id"), one.getBoolean("zone"),
                    one.getUUID("target"), one.getString("name"), one.getString("dim"), one.getInt("x"),
                    one.getInt("z"), one.getInt("radius"), one.getLong("expires"), one.getString("reason"),
                    one.getString("issuer"), executed));
        }
        for (Tag element : tag.getList("notices", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) element;
            List<String> lines = new ArrayList<>();
            one.getList("lines", Tag.TAG_STRING).forEach(t -> lines.add(t.getAsString()));
            store.notices.put(one.getUUID("id"), lines);
        }
        store.nextId = Math.max(1, tag.getInt("next"));
        return store;
    }
}
