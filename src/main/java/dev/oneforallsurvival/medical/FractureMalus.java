package dev.oneforallsurvival.medical;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.logging.LogUtils;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import org.slf4j.Logger;

/**
 * La gêne d'un membre blessé, par partie ({@code data/<ns>/fracture_malus/*.json}, rechargés avec {@code /reload}) :
 * partagée par le garrot et la fracture. Format : {@code {"parts": {"left_arm": {"break_speed": -0.5,
 * "attack_speed": -0.2}, "left_leg": {"movement_speed": -0.3}}}}, des fractions ôtées dans [-0,95, 0]. La tête et le
 * torse n'en ont pas. {@code max_total} borne la gêne
 * cumulée de plusieurs membres. Un fichier invalide laisse la table précédente en service.
 */
public final class FractureMalus extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().create();
    private static final Set<String> FIELDS = Set.of("movement_speed", "break_speed", "attack_speed");
    static final float MIN = -0.95f;
    private static final String CAP = "max_total";

    /** Fractions ajoutées (négatives ou nulles) à la marche, au minage et à l'attaque. */
    public record Malus(float movement, float breaking, float attack) {
        public static final Malus NONE = new Malus(0f, 0f, 0f);
    }

    private static volatile Map<EnumPlayerPart, Malus> loaded = Map.of();
    private static volatile Malus floor = new Malus(MIN, MIN, MIN);

    public FractureMalus() {
        super(GSON, "fracture_malus");
    }

    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new FractureMalus());
    }

    /** La gêne de ce membre ; aucune s'il n'est pas décrit. */
    public static Malus of(EnumPlayerPart part) {
        return loaded.getOrDefault(part, Malus.NONE);
    }

    /** La gêne totale la plus forte, tous membres confondus ({@code max_total}). */
    public static Malus floor() {
        return floor;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        try {
            Malus cap = parseFloor(files);
            loaded = parse(files);
            floor = cap;
            LOGGER.info("Blessures : {} membres lus dans {} fichiers fracture_malus", loaded.size(), files.size());
        } catch (IllegalArgumentException e) {
            LOGGER.error("Blessures : fracture_malus invalide, table precedente conservee : {}", e.getMessage());
        }
    }

    /** Lit tous les fichiers dans l'ordre de leurs noms ; une partie redite par un fichier suivant est remplacée. */
    static Map<EnumPlayerPart, Malus> parse(Map<ResourceLocation, JsonElement> files) {
        Map<EnumPlayerPart, Malus> out = new EnumMap<>(EnumPlayerPart.class);
        for (Map.Entry<ResourceLocation, JsonElement> file : new TreeMap<>(files).entrySet()) {
            String where = "fracture_malus/" + file.getKey();
            JsonObject root = object(file.getValue(), where);
            if (!root.has("parts") || !Set.of("parts", CAP).containsAll(root.keySet())) {
                throw new IllegalArgumentException(where + " : champs attendus « parts » et « max_total »");
            }
            for (Map.Entry<String, JsonElement> entry : object(root.get("parts"), where + " : parts").entrySet()) {
                String at = where + " : " + entry.getKey();
                JsonObject json = object(entry.getValue(), at);
                out.put(limb(entry.getKey(), at), malus(json, 0f, at));
            }
        }
        return Collections.unmodifiableMap(out);
    }

    /** La borne de la gêne totale : celle du dernier fichier qui la donne ; une valeur absente ne borne pas. */
    static Malus parseFloor(Map<ResourceLocation, JsonElement> files) {
        Malus out = new Malus(MIN, MIN, MIN);
        for (Map.Entry<ResourceLocation, JsonElement> file : new TreeMap<>(files).entrySet()) {
            String where = "fracture_malus/" + file.getKey() + " : " + CAP;
            JsonObject root = object(file.getValue(), where);
            if (root.has(CAP)) {
                out = malus(object(root.get(CAP), where), MIN, where);
            }
        }
        return out;
    }

    private static Malus malus(JsonObject json, float absent, String at) {
        if (!FIELDS.containsAll(json.keySet())) {
            throw new IllegalArgumentException(at + " : champ inconnu parmi " + json.keySet());
        }
        return new Malus(value(json, "movement_speed", absent, at), value(json, "break_speed", absent, at),
                value(json, "attack_speed", absent, at));
    }

    private static EnumPlayerPart limb(String name, String at) {
        for (EnumPlayerPart part : EnumPlayerPart.VALUES) {
            if (part != EnumPlayerPart.HEAD && part != EnumPlayerPart.BODY
                    && part.name().toLowerCase(Locale.ROOT).equals(name)) {
                return part;
            }
        }
        throw new IllegalArgumentException(at + " : membre inconnu");
    }

    private static float value(JsonObject json, String field, float absent, String at) {
        if (!json.has(field)) {
            return absent;
        }
        if (!(json.get(field) instanceof JsonPrimitive p) || !p.isNumber()) {
            throw new IllegalArgumentException(at + " : " + field + " attend un nombre");
        }
        float v = p.getAsFloat();
        if (!(v >= MIN && v <= 0f)) {
            throw new IllegalArgumentException(at + " : " + field + " hors de [" + MIN + ", 0]");
        }
        return v;
    }

    private static JsonObject object(JsonElement e, String at) {
        if (e == null || !e.isJsonObject()) {
            throw new IllegalArgumentException(at + " : objet JSON attendu");
        }
        return e.getAsJsonObject();
    }
}
