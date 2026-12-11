package dev.oneforallsurvival.police.cell;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Qui est détenu derrière quelle porte, connecté ou non : la porte ne se déverrouille que quand le dernier a fini. Le
 * registre ne sert qu'à cela et à l'écran de la porte ; la peine elle-même est au playerdata ({@link Detention}).
 */
final class CellBook extends SavedData {

    private static final String KEY = "oneforallsurvival_cells";

    private final Map<GlobalPos, Set<UUID>> held = new HashMap<>();

    static CellBook get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(CellBook::read, CellBook::new, KEY);
    }

    void add(GlobalPos door, UUID detainee) {
        held.computeIfAbsent(door, d -> new HashSet<>()).add(detainee);
        setDirty();
    }

    void remove(GlobalPos door, UUID detainee) {
        Set<UUID> set = held.get(door);
        if (set != null && set.remove(detainee)) {
            if (set.isEmpty()) {
                held.remove(door);
            }
            setDirty();
        }
    }

    Set<UUID> occupants(GlobalPos door) {
        return Set.copyOf(held.getOrDefault(door, Set.of()));
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag doors = new ListTag();
        held.forEach((door, ids) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("dimension", door.dimension().location().toString());
            entry.putLong("door", door.pos().asLong());
            ListTag list = new ListTag();
            ids.forEach(id -> list.add(NbtUtils.createUUID(id)));
            entry.put("detainees", list);
            doors.add(entry);
        });
        tag.put("doors", doors);
        return tag;
    }

    private static CellBook read(CompoundTag tag) {
        CellBook book = new CellBook();
        ListTag doors = tag.getList("doors", Tag.TAG_COMPOUND);
        for (int i = 0; i < doors.size(); i++) {
            CompoundTag entry = doors.getCompound(i);
            ResourceLocation dimension = ResourceLocation.tryParse(entry.getString("dimension"));
            if (dimension == null) {
                continue;
            }
            Set<UUID> ids = new HashSet<>();
            for (Tag id : entry.getList("detainees", Tag.TAG_INT_ARRAY)) {
                ids.add(NbtUtils.loadUUID(id));
            }
            if (!ids.isEmpty()) {
                book.held.put(GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension),
                        BlockPos.of(entry.getLong("door"))), ids);
            }
        }
        return book;
    }
}
