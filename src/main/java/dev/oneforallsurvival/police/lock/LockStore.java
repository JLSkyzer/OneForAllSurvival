package dev.oneforallsurvival.police.lock;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Les serrures d'un monde (une donnée par dimension) : case → serrure. Les deux moitiés d'une porte et d'un double
 * coffre portent la même. Les blocs vanilla et des mods restent tels quels : rien n'entre dans leur état.
 */
public final class LockStore extends SavedData {

    /** Une serrure posée. {@code forced} : crochetée, elle ne ferme plus rien. */
    public record Lock(UUID id, UUID owner, String ownerName, boolean forced) {
        public Lock force() {
            return new Lock(id, owner, ownerName, true);
        }
    }

    static final String KEY = "oneforallsurvival_locks";

    private final Map<BlockPos, Lock> locks = new ConcurrentHashMap<>();

    /** Une effraction : quand, et la valeur emportée. */
    public record BreakIn(long time, long value) {}

    /** Un meuble forcé : ce qui manque au trésor (0 ailleurs) et les dernières effractions. */
    private record Breach(long missing, List<BreakIn> log) {}

    private static final int MAX_BREAK_INS = 10;

    /** Coffres-forts, étals et trésors forcés. */
    private final Map<BlockPos, Breach> breached = new ConcurrentHashMap<>();

    public static LockStore get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(LockStore::load, LockStore::new, KEY);
    }

    public Optional<Lock> at(BlockPos pos) {
        return Optional.ofNullable(locks.get(pos));
    }

    public boolean isEmpty() {
        return locks.isEmpty();
    }

    public void put(BlockPos pos, Lock lock) {
        locks.put(pos.immutable(), lock);
        setDirty();
    }

    public boolean remove(BlockPos pos) {
        if (locks.remove(pos) == null) {
            return false;
        }
        setDirty();
        return true;
    }

    /** Les cases d'un morceau, pour l'envoi au client. */
    public List<Map.Entry<BlockPos, Lock>> in(ChunkPos chunk) {
        List<Map.Entry<BlockPos, Lock>> found = new ArrayList<>();
        for (Map.Entry<BlockPos, Lock> entry : locks.entrySet()) {
            if (new ChunkPos(entry.getKey()).equals(chunk)) {
                found.add(Map.entry(entry.getKey(), entry.getValue()));
            }
        }
        return found;
    }

    public boolean isBreached(BlockPos pos) {
        return breached.containsKey(pos);
    }

    /** Ce qui manque au trésor de cette case forcée. */
    public long missing(BlockPos pos) {
        Breach breach = breached.get(pos);
        return breach == null ? 0L : breach.missing();
    }

    public List<BreakIn> breakIns(BlockPos pos) {
        Breach breach = breached.get(pos);
        return breach == null ? List.of() : breach.log();
    }

    /** Marque la case forcée ; {@code missing} s'ajoute à ce qui manquait déjà. */
    public void breach(BlockPos pos, long missing, long time, long value) {
        Breach before = breached.get(pos);
        List<BreakIn> log = new ArrayList<>(before == null ? List.of() : before.log());
        log.add(new BreakIn(time, value));
        while (log.size() > MAX_BREAK_INS) {
            log.remove(0);
        }
        breached.put(pos.immutable(), new Breach((before == null ? 0L : before.missing()) + missing, List.copyOf(log)));
        setDirty();
    }

    public boolean repair(BlockPos pos) {
        if (breached.remove(pos) == null) {
            return false;
        }
        setDirty();
        return true;
    }

    public List<BlockPos> breachedIn(ChunkPos chunk) {
        return breached.keySet().stream().filter(pos -> new ChunkPos(pos).equals(chunk)).toList();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag forced = new ListTag();
        breached.forEach((pos, breach) -> {
            CompoundTag one = new CompoundTag();
            one.putLong("pos", pos.asLong());
            one.putLong("missing", breach.missing());
            ListTag log = new ListTag();
            for (BreakIn entry : breach.log()) {
                CompoundTag line = new CompoundTag();
                line.putLong("t", entry.time());
                line.putLong("v", entry.value());
                log.add(line);
            }
            one.put("log", log);
            forced.add(one);
        });
        tag.put("breached", forced);
        ListTag list = new ListTag();
        locks.forEach((pos, lock) -> {
            CompoundTag one = new CompoundTag();
            one.putLong("pos", pos.asLong());
            one.putUUID("id", lock.id());
            one.putUUID("owner", lock.owner());
            one.putString("name", lock.ownerName());
            one.putBoolean("forced", lock.forced());
            list.add(one);
        });
        tag.put("locks", list);
        return tag;
    }

    static LockStore load(CompoundTag tag) {
        LockStore store = new LockStore();
        for (Tag raw : tag.getList("breached", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            List<BreakIn> log = new ArrayList<>();
            for (Tag line : one.getList("log", Tag.TAG_COMPOUND)) {
                log.add(new BreakIn(((CompoundTag) line).getLong("t"), ((CompoundTag) line).getLong("v")));
            }
            store.breached.put(BlockPos.of(one.getLong("pos")),
                    new Breach(one.getLong("missing"), List.copyOf(log)));
        }
        for (Tag raw : tag.getList("locks", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            if (one.hasUUID("id") && one.hasUUID("owner")) {
                store.locks.put(BlockPos.of(one.getLong("pos")), new Lock(one.getUUID("id"), one.getUUID("owner"),
                        one.getString("name"), one.getBoolean("forced")));
            }
        }
        return store;
    }
}
