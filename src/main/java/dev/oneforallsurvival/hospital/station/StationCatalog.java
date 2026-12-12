package dev.oneforallsurvival.hospital.station;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.hospital.HospitalPackets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

/**
 * Les stations reconnues : bloc vers genre. Données {@code data/<ns>/hospital/stations.json}, rechargées avec
 * {@code /reload} et envoyées au client (qui doit savoir quels clics écarter). Format :
 * {@code {"stations": [{"block": "hospitals:centrifuge", "kind": "CENTRIFUGE", "required": false}]}} ; {@code required}
 * (vrai par défaut) : un bloc absent du jeu est une erreur au journal, sinon il est ignoré sans bruit (mod absent) ;
 * {@code refrigerated} : variante plus rapide de la centrifugeuse. Un bloc nommé deux fois garde la première entrée,
 * fichiers pris par ordre de nom ; une entrée mal formée est ignorée (au journal), les autres servent.
 */
public final class StationCatalog extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().create();

    /** Les fichiers lus : {@code hospital/stations.json} et {@code hospital/*_stations.json} (extensions, essais) ; les autres fichiers du dossier sont à d'autres lecteurs. */
    static final String FILE_NAME = "stations";

    static boolean isStationsFile(ResourceLocation file) {
        return FILE_NAME.equals(file.getPath()) || file.getPath().endsWith("_" + FILE_NAME);
    }

    /** Une station : son bloc, son genre, et si c'est la variante réfrigérée. */
    public record Entry(ResourceLocation block, StationKind kind, boolean refrigerated) {}

    private static volatile Map<ResourceLocation, Entry> loaded = Map.of();

    public StationCatalog() {
        super(GSON, "hospital");
    }

    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new StationCatalog());
    }

    /** À l'entrée en jeu et à chaque {@code /reload} : la liste part au client. */
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        HospitalPackets.Catalog packet = new HospitalPackets.Catalog(new ArrayList<>(loaded.values()));
        if (event.getPlayer() != null) {
            BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(event::getPlayer), packet);
        } else {
            BenchNetwork.CHANNEL.send(PacketDistributor.ALL.noArg(), packet);
        }
    }

    /** Côté client : la liste reçue du serveur remplace celle en service. */
    public static void receive(List<Entry> entries) {
        Map<ResourceLocation, Entry> map = new LinkedHashMap<>();
        entries.forEach(e -> map.putIfAbsent(e.block(), e));
        loaded = Collections.unmodifiableMap(map);
    }

    /** L'entrée de ce bloc ; vide pour un bloc qui n'est pas une station. */
    public static Optional<Entry> entryOf(BlockState state) {
        if (loaded.isEmpty()) {
            return Optional.empty();
        }
        return entryOf(state.getBlock());
    }

    public static Optional<Entry> entryOf(Block block) {
        if (loaded.isEmpty()) {
            return Optional.empty();
        }
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(block);
        return id == null ? Optional.empty() : Optional.ofNullable(loaded.get(id));
    }

    /** Le genre de station de ce bloc ; vide pour un bloc qui n'en est pas une. */
    public static Optional<StationKind> kindOf(BlockState state) {
        return entryOf(state).map(Entry::kind);
    }

    /** La table en service. */
    public static Map<ResourceLocation, Entry> all() {
        return loaded;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        List<String> errors = new ArrayList<>();
        loaded = parse(files, id -> ForgeRegistries.BLOCKS.containsKey(id), errors);
        errors.forEach(e -> LOGGER.error("Stations d'hôpital : {}", e));
    }

    /**
     * Lit les fichiers {@code stations}. {@code blockExists} dit si un bloc est connu du jeu ; un bloc inconnu et
     * {@code required} est une erreur (dans {@code errors}), sinon l'entrée est ignorée sans bruit.
     */
    static Map<ResourceLocation, Entry> parse(Map<ResourceLocation, JsonElement> files,
            Predicate<ResourceLocation> blockExists, List<String> errors) {
        Map<ResourceLocation, Entry> out = new LinkedHashMap<>();
        new TreeMap<>(files).forEach((file, json) -> {
            if (!isStationsFile(file)) {
                return;
            }
            try {
                for (JsonElement element : json.getAsJsonObject().getAsJsonArray("stations")) {
                    parseEntry(file, element, blockExists, errors, out);
                }
            } catch (RuntimeException e) {
                errors.add(file + " ignoré : " + e.getMessage());
            }
        });
        return Collections.unmodifiableMap(out);
    }

    private static void parseEntry(ResourceLocation file, JsonElement element, Predicate<ResourceLocation> blockExists,
            List<String> errors, Map<ResourceLocation, Entry> out) {
        try {
            JsonObject object = element.getAsJsonObject();
            ResourceLocation block = new ResourceLocation(object.get("block").getAsString());
            String kindName = object.get("kind").getAsString();
            StationKind kind = StationKind.named(kindName)
                    .orElseThrow(() -> new IllegalArgumentException("genre inconnu : " + kindName));
            boolean required = !object.has("required") || object.get("required").getAsBoolean();
            boolean refrigerated = object.has("refrigerated") && object.get("refrigerated").getAsBoolean();
            if (!blockExists.test(block)) {
                if (required) {
                    errors.add(file + " : bloc inconnu " + block);
                }
                return;
            }
            out.putIfAbsent(block, new Entry(block, kind, refrigerated));
        } catch (RuntimeException e) {
            errors.add(file + " : entrée ignorée : " + e.getMessage());
        }
    }
}
