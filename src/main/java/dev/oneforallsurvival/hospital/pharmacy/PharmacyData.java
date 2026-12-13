package dev.oneforallsurvival.hospital.pharmacy;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.medical.PillFamilies;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.network.PacketDistributor;
import org.slf4j.Logger;

/**
 * Les données de la pharmacie (lot M6) : {@code data/<ns>/hospital/pharmacy/families.json} (les compositions à peser, les
 * quantités et les durées) et {@code pills.json} (les pilules que la machine à gélules sait produire). Un fichier
 * {@code pharmacy/*_families.json} ou {@code pharmacy/*_pills.json} s'ajoute (extensions, essais). La famille d'une
 * pilule est celle des données de M4 ({@link PillFamilies}) ; une pilule sans famille est « other » (autres, placebo).
 * Rechargé avec {@code /reload} et envoyé aux clients, pour les écrans.
 */
public final class PharmacyData extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().create();

    /** La famille des pilules sans famille. */
    public static final String OTHER = "other";

    /** Un ingrédient : un objet précis ou un objet d'un tag, en quantité. Un seul de {@code item} et {@code tag}. */
    public record Ingredient(ResourceLocation item, ResourceLocation tag, int count) {}

    /** La composition à peser d'une famille. */
    public record Family(String id, List<Ingredient> ingredients) {}

    /** Les quantités et les durées (en secondes) de la chaîne. */
    public record Amounts(int flaskPills, int substancePerPreparation, int pillsPerSubstance, int weighSeconds,
            int isolateSeconds, int capsuleSeconds, int fillSeconds) {
        public static final Amounts DEFAULTS = new Amounts(16, 1, 8, 5, 20, 15, 10);
    }

    public record Table(List<Family> families, List<ResourceLocation> pills, Amounts amounts) {
        public static final Table EMPTY = new Table(List.of(), List.of(), Amounts.DEFAULTS);

        public Optional<Family> family(String id) {
            return families.stream().filter(f -> f.id().equals(id)).findFirst();
        }
    }

    private static volatile Table loaded = Table.EMPTY;

    public PharmacyData() {
        super(GSON, "hospital");
    }

    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new PharmacyData());
    }

    public static void onDatapackSync(OnDatapackSyncEvent event) {
        PharmacyDataPacket packet = new PharmacyDataPacket(loaded);
        if (event.getPlayer() != null) {
            BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(event::getPlayer), packet);
        } else {
            BenchNetwork.CHANNEL.send(PacketDistributor.ALL.noArg(), packet);
        }
    }

    public static Table table() {
        return loaded;
    }

    /** Remplace la table en service (réception chez le client, essais). */
    public static void set(Table table) {
        loaded = table;
    }

    /** La famille d'une pilule d'après les données de M4 ; « other » pour une pilule sans famille. */
    public static String familyOf(ResourceLocation pill) {
        return PillFamilies.familyOf(pill).map(f -> f.name().toLowerCase(Locale.ROOT)).orElse(OTHER);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        List<String> errors = new ArrayList<>();
        loaded = parse(files, errors);
        errors.forEach(e -> LOGGER.error("Pharmacie : {}", e));
    }

    private static boolean isFile(ResourceLocation file, String name) {
        String path = file.getPath();
        return path.equals("pharmacy/" + name) || (path.startsWith("pharmacy/") && path.endsWith("_" + name));
    }

    static Table parse(Map<ResourceLocation, JsonElement> files, List<String> errors) {
        Map<String, Family> families = new LinkedHashMap<>();
        Set<ResourceLocation> pills = new LinkedHashSet<>();
        Amounts[] amounts = {Amounts.DEFAULTS};
        new TreeMap<>(files).forEach((file, json) -> {
            boolean isFamilies = isFile(file, "families");
            boolean isPills = isFile(file, "pills");
            if (!isFamilies && !isPills) {
                return;
            }
            try {
                JsonObject root = json.getAsJsonObject();
                if (isPills) {
                    for (JsonElement element : root.getAsJsonArray("pills")) {
                        try {
                            String id = element.isJsonObject() ? element.getAsJsonObject().get("id").getAsString()
                                    : element.getAsString();
                            pills.add(new ResourceLocation(id));
                        } catch (RuntimeException e) {
                            errors.add(file + " : pilule ignorée : " + e.getMessage());
                        }
                    }
                    return;
                }
                if (root.has("flask_pills")) {
                    Amounts d = Amounts.DEFAULTS;
                    amounts[0] = new Amounts(number(root, "flask_pills", d.flaskPills(), 64),
                            number(root, "substance_per_preparation", d.substancePerPreparation(), 16),
                            number(root, "pills_per_substance", d.pillsPerSubstance(), 64),
                            number(root, "weigh_seconds", d.weighSeconds(), 3600),
                            number(root, "isolate_seconds", d.isolateSeconds(), 3600),
                            number(root, "capsule_seconds", d.capsuleSeconds(), 3600),
                            number(root, "fill_seconds", d.fillSeconds(), 3600));
                }
                for (JsonElement element : root.getAsJsonArray("families")) {
                    try {
                        Family family = family(element.getAsJsonObject());
                        families.putIfAbsent(family.id(), family);
                    } catch (RuntimeException e) {
                        errors.add(file + " : famille ignorée : " + e.getMessage());
                    }
                }
            } catch (RuntimeException e) {
                errors.add(file + " ignoré : " + e.getMessage());
            }
        });
        return new Table(List.copyOf(families.values()), List.copyOf(pills), amounts[0]);
    }

    private static int number(JsonObject o, String key, int fallback, int max) {
        int value = o.has(key) ? o.get(key).getAsInt() : fallback;
        return Math.max(1, Math.min(max, value));
    }

    private static Family family(JsonObject object) {
        String id = object.get("id").getAsString();
        List<Ingredient> ingredients = new ArrayList<>();
        for (JsonElement element : object.getAsJsonArray("ingredients")) {
            JsonObject o = element.getAsJsonObject();
            if (o.has("item") == o.has("tag")) {
                throw new IllegalArgumentException(id + " : un ingrédient porte « item » ou « tag », un seul des deux");
            }
            ingredients.add(new Ingredient(o.has("item") ? new ResourceLocation(o.get("item").getAsString()) : null,
                    o.has("tag") ? new ResourceLocation(o.get("tag").getAsString()) : null,
                    number(o, "count", 1, 64)));
        }
        if (ingredients.isEmpty()) {
            throw new IllegalArgumentException(id + " : aucun ingrédient");
        }
        return new Family(id, List.copyOf(ingredients));
    }
}
