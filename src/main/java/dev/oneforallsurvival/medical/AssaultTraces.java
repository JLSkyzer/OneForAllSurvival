package dev.oneforallsurvival.medical;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Le registre caché des mises à terre et des achèvements (cahier, 38 B ; feature 57 de la police). Une ligne par mise à
 * terre ({@link Kind#DOWNED}) et, par agresseur et par mise à terre, une seule ligne {@link Kind#FINISHED} dont le compte
 * de coups grossit : un joueur qui frappe en boucle ne remplit pas le registre. Plafonné ({@code assaultTraceMax}) : les
 * plus anciennes lignes partent. Lu par {@code /medical traces} (niveau 2) ; aucun joueur n'y voit un nom d'agresseur.
 */
public final class AssaultTraces extends SavedData {

    public enum Kind { DOWNED, FINISHED }

    /**
     * Une ligne. {@code episode} est l'instant du monde où la victime est tombée : il distingue deux mises à terre de la
     * même victime. {@code toString} masque les identifiants de joueurs.
     */
    public record Trace(long gameTime, long epochMillis, UUID victim, UUID aggressor, Kind kind, int hits,
            ResourceLocation item, ResourceLocation damageType, ResourceLocation dimension, BlockPos pos,
            long episode) {

        @Override
        public String toString() {
            return "Trace[" + kind + " x" + hits + " " + damageType + " @" + dimension + " " + pos.toShortString() + "]";
        }
    }

    static final String KEY = "oneforallsurvival_assault_traces";
    private static final String LINES = "lines";

    private final List<Trace> lines = new ArrayList<>();

    public AssaultTraces() {}

    public static AssaultTraces get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(AssaultTraces::load, AssaultTraces::new, KEY);
    }

    // --- Écriture --------------------------------------------------------------------------------------------------

    /** Ajoute une ligne ; les plus anciennes partent au-delà du plafond des réglages. */
    public void record(Trace trace) {
        record(trace, MedicalConfig.assaultTraceMax());
    }

    public void record(Trace trace, int max) {
        lines.add(trace);
        while (lines.size() > Math.max(1, max)) {
            lines.remove(0);
        }
        setDirty();
    }

    /**
     * Un coup d'achèvement : ajoute la ligne {@link Kind#FINISHED} de cet agresseur pour cette mise à terre, ou en
     * incrémente le compte si elle existe déjà.
     */
    public void finish(Trace first) {
        finish(first, MedicalConfig.assaultTraceMax());
    }

    public void finish(Trace first, int max) {
        for (int i = lines.size() - 1; i >= 0; i--) {
            Trace t = lines.get(i);
            if (t.kind == Kind.FINISHED && t.victim.equals(first.victim) && t.aggressor.equals(first.aggressor)
                    && t.episode == first.episode) {
                lines.set(i, new Trace(t.gameTime, t.epochMillis, t.victim, t.aggressor, t.kind, t.hits + 1, t.item,
                        t.damageType, t.dimension, t.pos, t.episode));
                setDirty();
                return;
            }
        }
        record(first, max);
    }

    // --- Lecture ---------------------------------------------------------------------------------------------------

    /** Toutes les lignes, la plus ancienne d'abord. */
    public List<Trace> all() {
        return List.copyOf(lines);
    }

    /** Les lignes dont cette personne est la victime, la plus ancienne d'abord. */
    public List<Trace> of(UUID victim) {
        return lines.stream().filter(t -> t.victim.equals(victim)).toList();
    }

    // --- Sauvegarde ------------------------------------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Trace t : lines) {
            CompoundTag line = new CompoundTag();
            line.putLong("g", t.gameTime);
            line.putLong("e", t.epochMillis);
            line.putUUID("v", t.victim);
            line.putUUID("a", t.aggressor);
            line.putString("k", t.kind.name());
            line.putInt("h", t.hits);
            line.putString("i", t.item.toString());
            line.putString("d", t.damageType.toString());
            line.putString("w", t.dimension.toString());
            line.putLong("p", t.pos.asLong());
            line.putLong("x", t.episode);
            list.add(line);
        }
        tag.put(LINES, list);
        return tag;
    }

    public static AssaultTraces load(CompoundTag tag) {
        AssaultTraces traces = new AssaultTraces();
        for (Tag raw : tag.getList(LINES, Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) raw;
            ResourceLocation item = ResourceLocation.tryParse(line.getString("i"));
            ResourceLocation damage = ResourceLocation.tryParse(line.getString("d"));
            ResourceLocation dimension = ResourceLocation.tryParse(line.getString("w"));
            Kind kind = kindOf(line.getString("k"));
            if (!line.hasUUID("v") || !line.hasUUID("a") || item == null || damage == null || dimension == null
                    || kind == null) {
                continue;
            }
            traces.lines.add(new Trace(line.getLong("g"), line.getLong("e"), line.getUUID("v"), line.getUUID("a"), kind,
                    Math.max(1, line.getInt("h")), item, damage,
                    dimension, BlockPos.of(line.getLong("p")), line.getLong("x")));
        }
        return traces;
    }

    private static Kind kindOf(String name) {
        for (Kind k : Kind.values()) {
            if (k.name().equals(name)) {
                return k;
            }
        }
        return null;
    }
}
