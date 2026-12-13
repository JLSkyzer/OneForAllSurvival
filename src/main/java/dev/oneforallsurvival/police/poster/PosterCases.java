package dev.oneforallsurvival.police.poster;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Les affaires des avis de recherche : toutes les affiches d'une même affaire la lisent ici. Fil du serveur. */
public final class PosterCases extends SavedData {

    static final String KEY = "oneforallsurvival_wanted_cases";

    /** Une affaire, sous son numéro {@code AAAA-NNNN}. */
    public record Case(String number, PosterRules.Text text, String officer, boolean closed) {}

    private final Map<String, Case> cases = new LinkedHashMap<>();

    public static PosterCases get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(PosterCases::load, PosterCases::new, KEY);
    }

    public Case byNumber(String number) {
        return cases.get(number);
    }

    void put(Case one) {
        cases.put(one.number(), one);
        setDirty();
    }

    static void write(CompoundTag tag, Case one) {
        tag.putString("number", one.number());
        tag.putString("name", one.text().name());
        tag.putString("reason", one.text().reason());
        tag.putString("description", one.text().description());
        tag.putString("reward", one.text().reward());
        tag.putString("officer", one.officer());
        tag.putBoolean("closed", one.closed());
    }

    static Case read(CompoundTag tag) {
        return new Case(tag.getString("number"), new PosterRules.Text(tag.getString("name"), tag.getString("reason"),
                tag.getString("description"), tag.getString("reward")), tag.getString("officer"),
                tag.getBoolean("closed"));
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Case one : cases.values()) {
            CompoundTag line = new CompoundTag();
            write(line, one);
            list.add(line);
        }
        tag.put("cases", list);
        return tag;
    }

    static PosterCases load(CompoundTag tag) {
        PosterCases store = new PosterCases();
        for (Tag element : tag.getList("cases", Tag.TAG_COMPOUND)) {
            Case one = read((CompoundTag) element);
            store.cases.put(one.number(), one);
        }
        return store;
    }
}
