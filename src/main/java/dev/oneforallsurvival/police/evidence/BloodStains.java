package dev.oneforallsurvival.police.evidence;

import dev.oneforallsurvival.police.PoliceConfig;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Les taches de sang laissées par les blessés qui saignent (lot P4, feature 55) : invisibles, notées par bloc du sol avec
 * l'heure du monde et la date réelle. <b>Aucune ne porte un identifiant ni un nom de joueur</b> : le registre ne peut pas
 * livrer le coupable, ni même le blessé. Plafonné ({@code bloodStainMax}), les plus anciennes partent ; une tache périmée
 * ({@code bloodStainMinutes}, temps du monde) n'est plus rendue et part à la prochaine écriture.
 */
public final class BloodStains extends SavedData {

    /** Une tache. {@code sampled} : un policier l'a déjà prélevée. */
    public record Stain(ResourceLocation dimension, BlockPos pos, long gameTime, long epochMillis, boolean sampled) {}

    static final String KEY = "oneforallsurvival_blood_stains";
    private final Map<String, Stain> stains = new LinkedHashMap<>();

    public BloodStains() {}

    public static BloodStains get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(BloodStains::load, BloodStains::new, KEY);
    }

    private static String key(ResourceLocation dimension, BlockPos pos) {
        return dimension + "|" + pos.asLong();
    }

    /** Une goutte tombée sur ce bloc du sol : la tache existe déjà, elle est rafraîchie (et de nouveau à prélever). */
    public void add(ResourceLocation dimension, BlockPos floor, long gameTime, long epochMillis, long now) {
        add(dimension, floor, gameTime, epochMillis, now, PoliceConfig.bloodStainMax(), PoliceConfig.bloodStainMinutes());
    }

    void add(ResourceLocation dimension, BlockPos floor, long gameTime, long epochMillis, long now, int max,
            int minutes) {
        String k = key(dimension, floor);
        stains.remove(k);
        stains.put(k, new Stain(dimension, floor.immutable(), gameTime, epochMillis, false));
        stains.values().removeIf(s -> StainRules.expired(s.gameTime(), now, minutes));
        while (stains.size() > Math.max(1, max)) {
            stains.remove(stains.keySet().iterator().next());
        }
        setDirty();
    }

    /** La tache de ce bloc, si elle est encore là à l'instant {@code now}. */
    public Optional<Stain> at(ResourceLocation dimension, BlockPos floor, long now) {
        Stain s = stains.get(key(dimension, floor));
        return s == null || StainRules.expired(s.gameTime(), now, PoliceConfig.bloodStainMinutes())
                ? Optional.empty() : Optional.of(s);
    }

    /** Les taches vivantes à moins de {@code radius} blocs de ce point. */
    public List<Stain> near(ResourceLocation dimension, double x, double y, double z, double radius, long now) {
        List<Stain> out = new ArrayList<>();
        int minutes = PoliceConfig.bloodStainMinutes();
        for (Stain s : stains.values()) {
            if (s.dimension().equals(dimension) && !StainRules.expired(s.gameTime(), now, minutes)
                    && StainRules.within(s.pos().getX() + 0.5 - x, s.pos().getY() + 1 - y, s.pos().getZ() + 0.5 - z,
                            radius)) {
                out.add(s);
            }
        }
        return out;
    }

    /** Marque la tache prélevée. Faux si elle n'existe plus ou l'était déjà. */
    public boolean markSampled(ResourceLocation dimension, BlockPos floor, long now) {
        Optional<Stain> s = at(dimension, floor, now);
        if (s.isEmpty() || s.get().sampled()) {
            return false;
        }
        Stain old = s.get();
        stains.put(key(dimension, floor), new Stain(old.dimension(), old.pos(), old.gameTime(), old.epochMillis(), true));
        setDirty();
        return true;
    }

    /** Pour les essais : efface tout le registre. */
    public void clear() {
        stains.clear();
        setDirty();
    }

    public int size() {
        return stains.size();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Stain s : stains.values()) {
            CompoundTag line = new CompoundTag();
            line.putString("w", s.dimension().toString());
            line.putLong("p", s.pos().asLong());
            line.putLong("g", s.gameTime());
            line.putLong("e", s.epochMillis());
            line.putBoolean("s", s.sampled());
            list.add(line);
        }
        tag.put("stains", list);
        return tag;
    }

    public static BloodStains load(CompoundTag tag) {
        BloodStains out = new BloodStains();
        for (Tag raw : tag.getList("stains", Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) raw;
            ResourceLocation dimension = ResourceLocation.tryParse(line.getString("w"));
            if (dimension == null) {
                continue;
            }
            BlockPos pos = BlockPos.of(line.getLong("p"));
            out.stains.put(key(dimension, pos),
                    new Stain(dimension, pos, line.getLong("g"), line.getLong("e"), line.getBoolean("s")));
        }
        return out;
    }
}
