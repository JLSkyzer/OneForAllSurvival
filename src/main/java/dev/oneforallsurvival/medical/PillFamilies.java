package dev.oneforallsurvival.medical;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.bench.BenchNetwork;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
 * Les familles de pilules, d'après les données ({@code data/<ns>/pill_families/*.json}, rechargées avec {@code
 * /reload}). Format : {@code {"family": "antibiotic", "items": ["hospitals:pill_11", {"id": "mod:chose"}]}}. Un objet
 * absent du jeu ne sert simplement jamais. Un fichier mal formé ou d'une famille inconnue est ignoré (au journal) ; un
 * objet nommé dans deux familles garde la première, fichiers pris par ordre de nom.
 */
public final class PillFamilies extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().create();

    private static volatile Map<ResourceLocation, PillRules.Family> loaded = Map.of();

    public PillFamilies() {
        super(GSON, "pill_families");
    }

    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new PillFamilies());
    }

    /** À l'entrée en jeu et à chaque {@code /reload} : la liste part au client, pour les infobulles. */
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        PillFamiliesPacket packet = new PillFamiliesPacket(loaded, MedicalConfig.keepOriginalPillEffects());
        if (event.getPlayer() != null) {
            BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(event::getPlayer), packet);
        } else {
            BenchNetwork.CHANNEL.send(PacketDistributor.ALL.noArg(), packet);
        }
    }

    /** La famille de cet objet ; vide pour une pilule sans effet et pour tout autre objet. */
    public static Optional<PillRules.Family> familyOf(ResourceLocation item) {
        return Optional.ofNullable(loaded.get(item));
    }

    /** La liste envoyée par le serveur, chez le client. */
    static void receive(Map<ResourceLocation, PillRules.Family> families) {
        loaded = families;
    }

    /** La table en service, objet vers famille. */
    public static Map<ResourceLocation, PillRules.Family> all() {
        return loaded;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        List<String> errors = new ArrayList<>();
        loaded = parse(files, errors);
        errors.forEach(e -> LOGGER.error("Familles de pilules : {}", e));
    }

    static Map<ResourceLocation, PillRules.Family> parse(Map<ResourceLocation, JsonElement> files,
            List<String> errors) {
        Map<ResourceLocation, PillRules.Family> out = new LinkedHashMap<>();
        new TreeMap<>(files).forEach((file, json) -> {
            try {
                JsonObject root = json.getAsJsonObject();
                String name = root.get("family").getAsString();
                PillRules.Family family = PillRules.Family.named(name)
                        .orElseThrow(() -> new IllegalArgumentException("famille inconnue : " + name));
                List<ResourceLocation> items = new ArrayList<>();
                for (JsonElement e : root.getAsJsonArray("items")) {
                    String id = e.isJsonObject() ? e.getAsJsonObject().get("id").getAsString() : e.getAsString();
                    items.add(new ResourceLocation(id));
                }
                items.forEach(item -> out.putIfAbsent(item, family));
            } catch (RuntimeException e) {
                errors.add(file + " ignoré : " + e.getMessage());
            }
        });
        return Collections.unmodifiableMap(out);
    }
}
