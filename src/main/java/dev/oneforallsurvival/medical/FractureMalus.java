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
 * partagée par le garrot et, ensuite, par la fracture. Format : {@code {"parts": {"left_arm": {"break_speed": -0.5,
 * "attack_speed": -0.2}, "left_leg": {"movement_speed": -0.3}}}}, des fractions ôtées dans [-0,95, 0]. La tête et le
 * torse n'en ont pas. Un fichier invalide laisse la table précédente en service.
 */
public final class FractureMalus extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().create();
    private static final Set<String> FIELDS = Set.of("movement_speed", "break_speed", "attack_speed");
    static final float MIN = -0.95f;

    /** Fractions ajoutées (négatives ou nulles) à la marche, au minage et à l'attaque. */
    public record Malus(float movement, float breaking, float attack) {
        public static final Malus NONE = new Malus(0f, 0f, 0f);
    }

    private static volatile Map<EnumPlayerPart, Malus> loaded = Map.of();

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

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        try {
            loaded = parse(files);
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
            if (!root.keySet().equals(Set.of("parts"))) {
                throw new IllegalArgumentException(where + " : seul le champ « parts » est attendu");
            }
            for (Map.Entry<String, JsonElement> entry : object(root.get("parts"), where + " : parts").entrySet()) {
                String at = where + " : " + entry.getKey();
                JsonObject json = object(entry.getValue(), at);
                if (!FIELDS.containsAll(json.keySet())) {
                    throw new IllegalArgumentException(at + " : champ inconnu parmi " + json.keySet());
                }
                out.put(limb(entry.getKey(), at), new Malus(value(json, "movement_speed", at),
                        value(json, "break_speed", at), value(json, "attack_speed", at)));
            }
        }
        return Collections.unmodifiableMap(out);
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

    private static float value(JsonObject json, String field, String at) {
        if (!json.has(field)) {
            return 0f;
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
