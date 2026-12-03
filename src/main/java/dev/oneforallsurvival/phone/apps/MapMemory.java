package dev.oneforallsurvival.phone.apps;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Les antennes que chaque téléphone a déjà captées (lot T5, tâche 7, appli Carte), liées au {@code phone_id}. Ce que le
 * téléphone a vu y est gardé (opérateur, nom, place) : la Carte se lit sans réseau, sans rien apprendre de neuf. Une
 * antenne déjà connue ne réécrit rien. Au plus {@code mapAntennasPerPhone} antennes par téléphone (la plus anciennement
 * notée tombe) et {@value #HARD_MAX_PHONES} téléphones (le plus ancien tombe). Aucun identifiant entier ni nom dans un
 * {@code toString}. Fil du serveur seulement.
 */
public final class MapMemory extends SavedData {

    public static final String KEY = "oneforallsurvival_map_memory";

    static final int HARD_MAX_PER_PHONE = 4_096;
    static final int HARD_MAX_PHONES = 20_000;
    private static final int MAX_OPERATOR = 64;

    /** Une antenne captée, telle qu'elle était alors. */
    public record Seen(UUID antenna, String operatorId, String operatorName, String dimension, BlockPos pos) {

        public Seen {
            operatorId = AdsBook.cut(operatorId, MAX_OPERATOR);
            operatorName = AdsBook.cut(operatorName, MAX_OPERATOR);
            dimension = AdsBook.cut(dimension, 256);
            pos = pos.immutable();
        }

        @Override
        public String toString() {
            return "Seen[" + antenna.toString().substring(0, 8) + "]";
        }
    }

    private final Map<UUID, Map<UUID, Seen>> phones = new LinkedHashMap<>();
    private final int maxPhones;

    public MapMemory() {
        this(HARD_MAX_PHONES);
    }

    MapMemory(int maxPhones) {
        this.maxPhones = Math.max(1, maxPhones);
    }

    public static MapMemory get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(MapMemory::load, MapMemory::new, KEY);
    }

    public int phones() {
        return phones.size();
    }

    /** Ce téléphone connaît-il cette antenne, sous cet opérateur ? Lecture seule, à chaque relevé du signal. */
    public boolean knows(UUID phone, UUID antenna, String operatorId) {
        Map<UUID, Seen> seen = phones.get(phone);
        Seen s = seen == null ? null : seen.get(antenna);
        return s != null && s.operatorId().equals(operatorId);
    }

    /** Note une antenne captée. Faux (rien d'écrit) si elle l'était déjà sous le même opérateur. */
    public boolean note(UUID phone, Seen antenna, int max) {
        if (knows(phone, antenna.antenna(), antenna.operatorId())) {
            return false;
        }
        Map<UUID, Seen> seen = phones.get(phone);
        if (seen == null) {
            while (phones.size() >= maxPhones) {
                phones.remove(phones.keySet().iterator().next());
            }
            seen = new LinkedHashMap<>();
            phones.put(phone, seen);
        }
        seen.put(antenna.antenna(), antenna);
        int cap = Math.max(1, Math.min(max, HARD_MAX_PER_PHONE));
        while (seen.size() > cap) {
            seen.remove(seen.keySet().iterator().next());
        }
        setDirty();
        return true;
    }

    /** Les antennes connues de ce téléphone, dans l'ordre où il les a notées (copie). */
    public List<Seen> of(UUID phone) {
        Map<UUID, Seen> seen = phones.get(phone);
        return seen == null ? List.of() : new ArrayList<>(seen.values());
    }

    /** Oublie une antenne (elle n'existe plus). */
    public boolean forget(UUID phone, UUID antenna) {
        Map<UUID, Seen> seen = phones.get(phone);
        if (seen == null || seen.remove(antenna) == null) {
            return false;
        }
        if (seen.isEmpty()) {
            phones.remove(phone);
        }
        setDirty();
        return true;
    }

    public void erase(UUID phone) {
        if (phones.remove(phone) != null) {
            setDirty();
        }
    }

    @Override
    public String toString() {
        return "MapMemory[" + phones.size() + " téléphones]";
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Map<UUID, Seen>> entry : phones.entrySet()) {
            ListTag antennas = new ListTag();
            for (Seen s : entry.getValue().values()) {
                CompoundTag t = new CompoundTag();
                t.putUUID("antenna", s.antenna());
                t.putString("operator", s.operatorId());
                t.putString("name", s.operatorName());
                t.putString("dimension", s.dimension());
                t.putInt("x", s.pos().getX());
                t.putInt("y", s.pos().getY());
                t.putInt("z", s.pos().getZ());
                antennas.add(t);
            }
            CompoundTag phone = new CompoundTag();
            phone.putUUID("phone", entry.getKey());
            phone.put("antennas", antennas);
            list.add(phone);
        }
        tag.put("phones", list);
        return tag;
    }

    public static MapMemory load(CompoundTag tag) {
        MapMemory memory = new MapMemory();
        if (!tag.contains("phones", Tag.TAG_LIST)) {
            return memory;
        }
        ListTag list = tag.getList("phones", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size() && memory.phones.size() < HARD_MAX_PHONES; i++) {
            CompoundTag phone = list.getCompound(i);
            if (!phone.hasUUID("phone")) {
                continue;
            }
            Map<UUID, Seen> into = new LinkedHashMap<>();
            ListTag antennas = phone.getList("antennas", Tag.TAG_COMPOUND);
            for (int j = 0; j < antennas.size() && into.size() < HARD_MAX_PER_PHONE; j++) {
                CompoundTag t = antennas.getCompound(j);
                String operator = t.getString("operator");
                String dimension = t.getString("dimension");
                if (!t.hasUUID("antenna") || operator.isEmpty() || dimension.isEmpty()
                        || ResourceLocation.tryParse(dimension) == null || !t.contains("x", 99)
                        || !t.contains("y", 99) || !t.contains("z", 99)) {
                    continue;
                }
                into.put(t.getUUID("antenna"), new Seen(t.getUUID("antenna"), operator, t.getString("name"), dimension,
                        new BlockPos(t.getInt("x"), t.getInt("y"), t.getInt("z"))));
            }
            if (!into.isEmpty()) {
                memory.phones.put(phone.getUUID("phone"), into);
            }
        }
        return memory;
    }
}
