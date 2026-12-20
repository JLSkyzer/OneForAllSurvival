package dev.oneforallsurvival.mine;

import java.util.LinkedHashMap;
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
 * L'état de la mine, gardé avec le monde principal : génération courante, graine, date du dernier reset (comparée à
 * l'heure de reset prévue à chaque démarrage), plate-forme d'arrivée prête, et les joueurs qui sont dans la mine avec
 * leur point de retour.
 */
public final class MineSavedData extends SavedData {

    public static final String KEY = "oneforallsurvival_mine";

    /** Un joueur dans la mine : la génération où il est entré et le portail d'où il vient. */
    public record Visit(int generation, ResourceLocation dimension, BlockPos portal, float yaw) {}

    private int generation;
    private long seed;
    private long lastResetMillis;
    private boolean arrivalReady;
    private int arrivalY;
    private final Map<UUID, Visit> visits = new LinkedHashMap<>();

    public static MineSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(MineSavedData::load, MineSavedData::new, KEY);
    }

    public int generation() {
        return generation;
    }

    public long seed() {
        return seed;
    }

    public long lastResetMillis() {
        return lastResetMillis;
    }

    public boolean arrivalReady() {
        return arrivalReady;
    }

    public int arrivalY() {
        return arrivalY;
    }

    /** Une nouvelle mine : génération suivante, graine neuve, plate-forme à construire. Les visites d'avant restent (elles périment). */
    public void startGeneration(int generation, long seed, long nowMillis) {
        this.generation = generation;
        this.seed = seed;
        this.lastResetMillis = nowMillis;
        this.arrivalReady = false;
        setDirty();
    }

    public void setArrival(int y) {
        this.arrivalY = y;
        this.arrivalReady = true;
        setDirty();
    }

    public Visit visit(UUID player) {
        return visits.get(player);
    }

    public Map<UUID, Visit> visits() {
        return visits;
    }

    public void putVisit(UUID player, Visit visit) {
        visits.put(player, visit);
        setDirty();
    }

    public Visit removeVisit(UUID player) {
        Visit v = visits.remove(player);
        if (v != null) {
            setDirty();
        }
        return v;
    }

    public static MineSavedData load(CompoundTag tag) {
        MineSavedData d = new MineSavedData();
        d.generation = tag.getInt("generation");
        d.seed = tag.getLong("seed");
        d.lastResetMillis = tag.getLong("lastReset");
        d.arrivalReady = tag.getBoolean("arrivalReady");
        d.arrivalY = tag.getInt("arrivalY");
        for (Tag t : tag.getList("visits", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            ResourceLocation dim = ResourceLocation.tryParse(c.getString("dim"));
            if (dim == null) {
                continue;
            }
            d.visits.put(c.getUUID("player"), new Visit(c.getInt("gen"), dim,
                    new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z")), c.getFloat("yaw")));
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("generation", generation);
        tag.putLong("seed", seed);
        tag.putLong("lastReset", lastResetMillis);
        tag.putBoolean("arrivalReady", arrivalReady);
        tag.putInt("arrivalY", arrivalY);
        ListTag list = new ListTag();
        visits.forEach((id, v) -> {
            CompoundTag c = new CompoundTag();
            c.putUUID("player", id);
            c.putInt("gen", v.generation());
            c.putString("dim", v.dimension().toString());
            c.putInt("x", v.portal().getX());
            c.putInt("y", v.portal().getY());
            c.putInt("z", v.portal().getZ());
            c.putFloat("yaw", v.yaw());
            list.add(c);
        });
        tag.put("visits", list);
        return tag;
    }
}
