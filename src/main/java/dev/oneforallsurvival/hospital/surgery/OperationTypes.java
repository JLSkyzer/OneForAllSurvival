package dev.oneforallsurvival.hospital.surgery;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import org.slf4j.Logger;

/**
 * Les types d'opérations en service, lus dans {@code data/<ns>/hospital/operations/*.json} et rechargés avec
 * {@code /reload}. Format : {@code {"treats": "internal_bleeding", "steps": ["hospitals:scalpel", ...],
 * "wrong_cost": 1.0}} ({@code wrong_cost} facultatif). Un fichier mal formé est ignoré (au journal), les autres servent.
 */
public final class OperationTypes extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().create();

    private static volatile List<OperationType> loaded = List.of();

    public OperationTypes() {
        super(GSON, "hospital/operations");
    }

    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new OperationTypes());
    }

    /** Les types en service, de la plus urgente à la moins urgente. */
    public static List<OperationType> all() {
        return loaded;
    }

    public static Optional<OperationType> byId(ResourceLocation id) {
        return loaded.stream().filter(type -> type.id().equals(id)).findFirst();
    }

    /** Cet objet sert-il à une étape d'un des types ? (le garrot n'est pas un instrument chirurgical du tag) */
    public static boolean usesItem(ResourceLocation item) {
        return loaded.stream().anyMatch(type -> type.steps().contains(item));
    }

    /** Remplace les types en service (essais). */
    public static void set(List<OperationType> types) {
        loaded = ordered(types);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        List<String> errors = new ArrayList<>();
        loaded = parse(files, errors);
        errors.forEach(e -> LOGGER.error("Opérations : {}", e));
    }

    /** Lit les fichiers : les erreurs sont ajoutées à {@code errors}, le reste sert. Pur. */
    static List<OperationType> parse(Map<ResourceLocation, JsonElement> files, List<String> errors) {
        List<OperationType> out = new ArrayList<>();
        new TreeMap<>(files).forEach((file, json) -> {
            try {
                JsonObject o = json.getAsJsonObject();
                String treats = o.get("treats").getAsString();
                List<ResourceLocation> steps = new ArrayList<>();
                for (JsonElement step : o.getAsJsonArray("steps")) {
                    steps.add(new ResourceLocation(step.getAsString()));
                }
                out.add(new OperationType(file, OperationType.Treats.named(treats)
                        .orElseThrow(() -> new IllegalArgumentException("mal inconnu : " + treats)), steps,
                        o.has("wrong_cost") ? o.get("wrong_cost").getAsFloat() : null));
            } catch (RuntimeException e) {
                errors.add(file + " ignoré : " + e.getMessage());
            }
        });
        return ordered(out);
    }

    private static List<OperationType> ordered(List<OperationType> types) {
        return types.stream().sorted(Comparator.comparing((OperationType t) -> t.treats())
                .thenComparing(t -> t.id().toString())).toList();
    }
}
