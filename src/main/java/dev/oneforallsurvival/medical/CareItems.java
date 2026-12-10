package dev.oneforallsurvival.medical;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.bench.BenchNetwork;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

/**
 * Objets de soin en service : le niveau vient des tags {@link Tags#FIRST_AID} et {@link Tags#MEDICAL} (connus aussi du
 * client), ce que fait l'objet des fichiers {@code data/<ns>/medical_items/*.json}, rechargés avec {@code /reload}.
 *
 * <p>Format d'un fichier : {@code {"items": {"<objet>": {"heal": 12, "use_ticks": 30, "cap": 0.5, "own_flow": true,
 * "effects": [{"effect": "minecraft:speed", "ticks": 1200, "amplifier": 0}], "clears": ["minecraft:slowness"],
 * "returns": "marbledsfirstaid:syringe", "treats": ["bleed_light"]}}}}} ({@code returns} : objet rendu après usage, tâche
 * 4 ; {@code treats} : blessures durables traitées, {@link CareTreat}, lot M4).
 * Tous les champs sont facultatifs ; un champ inconnu, une valeur hors bornes ou un objet nommé dans deux fichiers rend
 * le chargement invalide, et la table précédente reste en service (vide au premier chargement).
 */
public final class CareItems extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().create();

    /** Les deux tags de niveau, à part pour que la lecture des fichiers se teste sans les registres du jeu. */
    public static final class Tags {
        public static final TagKey<Item> FIRST_AID =
                TagKey.create(Registries.ITEM, new ResourceLocation("oneforallsurvival", "first_aid"));
        public static final TagKey<Item> MEDICAL =
                TagKey.create(Registries.ITEM, new ResourceLocation("oneforallsurvival", "medical_care"));

        private Tags() {}
    }

    static final int DEFAULT_USE_TICKS = 20;
    static final float MAX_HEAL = 40f;
    static final int MAX_USE_TICKS = 1200;
    static final int MAX_EFFECT_TICKS = 72_000;
    static final int MAX_AMPLIFIER = 9;

    private static final Set<String> ITEM_FIELDS = Set.of("heal", "use_ticks", "cap", "own_flow", "effects", "clears",
            "returns", "treats");
    private static final Set<String> EFFECT_FIELDS = Set.of("effect", "ticks", "amplifier");

    /**
     * Valeurs lues pour un objet. {@code cap} vaut {@code NaN} quand le fichier n'en donne pas : le plafond des premiers
     * secours vient alors du réglage {@link MedicalConfig#firstAidCap()}.
     */
    record Values(float heal, int useTicks, float cap, List<CareItem.EffectGrant> effects,
            List<ResourceLocation> clears, boolean ownFlow, @Nullable ResourceLocation returns, Set<CareTreat> treats) {

        static final Values NONE = new Values(0f, DEFAULT_USE_TICKS, Float.NaN, List.of(), List.of(), false, null,
                Set.of());
    }

    private static volatile Map<ResourceLocation, Values> loaded = Map.of();

    public CareItems() {
        super(GSON, "medical_items");
    }

    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new CareItems());
    }

    /** Le niveau de soin d'un objet, par ses tags (le soin médical l'emporte si l'objet est dans les deux). */
    public static Optional<CareLevel> levelOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return Optional.empty();
        }
        if (stack.is(Tags.MEDICAL)) {
            return Optional.of(CareLevel.MEDICAL);
        }
        if (stack.is(Tags.FIRST_AID)) {
            return Optional.of(CareLevel.FIRST_AID);
        }
        return Optional.empty();
    }

    /** L'objet de soin que porte cette pile, ou rien si elle n'a aucun niveau de soin (côté serveur). */
    public static Optional<CareItem> get(ItemStack stack) {
        Optional<CareLevel> level = levelOf(stack);
        if (level.isEmpty()) {
            return Optional.empty();
        }
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        Values v = loaded.getOrDefault(id, Values.NONE);
        float cap = level.get() == CareLevel.MEDICAL ? 1f
                : Float.isNaN(v.cap()) ? MedicalConfig.firstAidCap() : v.cap();
        return Optional.of(new CareItem(id, level.get(), v.heal(), v.useTicks(), cap, v.effects(), v.clears(),
                v.ownFlow(), v.returns(), v.treats()));
    }

    /**
     * Les objets dont le mod prend le soin sur un joueur (tâche 4), d'après la table en service et les tags : sur soi,
     * puis sur un autre ({@link CareGate#takesOver}). Triés, pour un paquet stable.
     */
    public static CarePackets.Takeover takeover() {
        List<ResourceLocation> self = new ArrayList<>();
        List<ResourceLocation> others = new ArrayList<>();
        for (ResourceLocation id : new java.util.TreeSet<>(loaded.keySet())) {
            Item item = ForgeRegistries.ITEMS.getValue(id);
            if (item == null || !id.equals(ForgeRegistries.ITEMS.getKey(item))) {
                continue;
            }
            Optional<CareItem> care = get(new ItemStack(item));
            if (care.isEmpty()) {
                continue;
            }
            if (CareGate.takesOver(care.get(), true)) {
                self.add(id);
            }
            if (CareGate.takesOver(care.get(), false)) {
                others.add(id);
            }
        }
        return new CarePackets.Takeover(self, others);
    }

    /** À l'entrée en jeu d'un joueur et à chaque {@code /reload} : la liste des objets repris, au client. */
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        CarePackets.Takeover packet = takeover();
        if (event.getPlayer() != null) {
            BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(event::getPlayer), packet);
        } else {
            BenchNetwork.CHANNEL.send(PacketDistributor.ALL.noArg(), packet);
        }
    }

    /** La table en service (essais). */
    static Map<ResourceLocation, Values> table() {
        return loaded;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        load(files);
    }

    /** Lit les fichiers et met la table en service ; faux (table précédente gardée) si l'un d'eux est invalide. */
    static boolean load(Map<ResourceLocation, JsonElement> files) {
        try {
            loaded = parse(files);
            LOGGER.info("Soins : {} objets lus dans {} fichiers medical_items", loaded.size(), files.size());
            return true;
        } catch (IllegalArgumentException e) {
            LOGGER.error("Soins : medical_items invalide, table precedente conservee : {}", e.getMessage());
            return false;
        }
    }

    /** Lit tous les fichiers ; une erreur nomme le fichier et l'objet en cause. */
    static Map<ResourceLocation, Values> parse(Map<ResourceLocation, JsonElement> files) {
        Map<ResourceLocation, Values> out = new LinkedHashMap<>();
        Map<ResourceLocation, ResourceLocation> source = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> file : new TreeMap<>(files).entrySet()) {
            String where = "medical_items/" + file.getKey();
            JsonObject root = object(file.getValue(), where);
            for (String key : root.keySet()) {
                if (!key.equals("items")) {
                    throw new IllegalArgumentException(where + " : champ inconnu « " + key + " »");
                }
            }
            JsonObject items = object(root.get("items"), where + " : items");
            for (Map.Entry<String, JsonElement> entry : items.entrySet()) {
                ResourceLocation item = id(entry.getKey(), where);
                String at = where + " : " + item;
                ResourceLocation before = source.put(item, file.getKey());
                if (before != null) {
                    throw new IllegalArgumentException(at + " : déjà dans medical_items/" + before);
                }
                out.put(item, values(object(entry.getValue(), at), at));
            }
        }
        return Collections.unmodifiableMap(out);
    }

    private static Values values(JsonObject json, String at) {
        for (String key : json.keySet()) {
            if (!ITEM_FIELDS.contains(key)) {
                throw new IllegalArgumentException(at + " : champ inconnu « " + key + " »");
            }
        }
        float heal = json.has("heal") ? number(json.get("heal"), at + " : heal").floatValue() : 0f;
        if (!(heal >= 0f && heal <= MAX_HEAL)) {
            throw new IllegalArgumentException(at + " : heal hors de [0, " + MAX_HEAL + "]");
        }
        int useTicks = json.has("use_ticks") ? integer(json.get("use_ticks"), at + " : use_ticks") : DEFAULT_USE_TICKS;
        if (useTicks < 1 || useTicks > MAX_USE_TICKS) {
            throw new IllegalArgumentException(at + " : use_ticks hors de [1, " + MAX_USE_TICKS + "]");
        }
        float cap = Float.NaN;
        if (json.has("cap")) {
            cap = number(json.get("cap"), at + " : cap").floatValue();
            if (!(cap > 0f && cap <= 1f)) {
                throw new IllegalArgumentException(at + " : cap hors de ]0, 1]");
            }
        }
        boolean ownFlow = false;
        if (json.has("own_flow")) {
            JsonElement e = json.get("own_flow");
            if (!(e instanceof JsonPrimitive p) || !p.isBoolean()) {
                throw new IllegalArgumentException(at + " : own_flow doit valoir true ou false");
            }
            ownFlow = p.getAsBoolean();
        }
        List<CareItem.EffectGrant> effects = new ArrayList<>();
        for (JsonElement e : array(json, "effects", at)) {
            effects.add(effect(object(e, at + " : effects"), at + " : effects"));
        }
        List<ResourceLocation> clears = new ArrayList<>();
        for (JsonElement e : array(json, "clears", at)) {
            if (!(e instanceof JsonPrimitive p) || !p.isString()) {
                throw new IllegalArgumentException(at + " : clears attend des identifiants d'effets");
            }
            clears.add(id(p.getAsString(), at + " : clears"));
        }
        ResourceLocation returns = null;
        if (json.has("returns")) {
            if (!(json.get("returns") instanceof JsonPrimitive p) || !p.isString()) {
                throw new IllegalArgumentException(at + " : returns attend un identifiant d'objet");
            }
            returns = id(p.getAsString(), at + " : returns");
        }
        Set<CareTreat> treats = java.util.EnumSet.noneOf(CareTreat.class);
        for (JsonElement e : array(json, "treats", at)) {
            if (!(e instanceof JsonPrimitive p) || !p.isString() || CareTreat.named(p.getAsString()).isEmpty()) {
                throw new IllegalArgumentException(at + " : treats attend des soins de blessures connus, reçu " + e);
            }
            treats.add(CareTreat.named(p.getAsString()).orElseThrow());
        }
        return new Values(heal, useTicks, cap, List.copyOf(effects), List.copyOf(clears), ownFlow, returns,
                Set.copyOf(treats));
    }

    private static CareItem.EffectGrant effect(JsonObject json, String at) {
        for (String key : json.keySet()) {
            if (!EFFECT_FIELDS.contains(key)) {
                throw new IllegalArgumentException(at + " : champ inconnu « " + key + " »");
            }
        }
        if (!(json.get("effect") instanceof JsonPrimitive p) || !p.isString()) {
            throw new IllegalArgumentException(at + " : effect manquant");
        }
        ResourceLocation effect = id(p.getAsString(), at);
        int ticks = json.has("ticks") ? integer(json.get("ticks"), at + " : ticks") : 0;
        if (ticks < 1 || ticks > MAX_EFFECT_TICKS) {
            throw new IllegalArgumentException(at + " : ticks de " + effect + " hors de [1, " + MAX_EFFECT_TICKS + "]");
        }
        int amplifier = json.has("amplifier") ? integer(json.get("amplifier"), at + " : amplifier") : 0;
        if (amplifier < 0 || amplifier > MAX_AMPLIFIER) {
            throw new IllegalArgumentException(at + " : amplifier de " + effect + " hors de [0, " + MAX_AMPLIFIER + "]");
        }
        return new CareItem.EffectGrant(effect, ticks, amplifier);
    }

    private static JsonObject object(@Nullable JsonElement e, String at) {
        if (e == null || !e.isJsonObject()) {
            throw new IllegalArgumentException(at + " : objet JSON attendu");
        }
        return e.getAsJsonObject();
    }

    private static JsonArray array(JsonObject json, String field, String at) {
        if (!json.has(field)) {
            return new JsonArray();
        }
        if (!json.get(field).isJsonArray()) {
            throw new IllegalArgumentException(at + " : " + field + " doit être une liste");
        }
        return json.getAsJsonArray(field);
    }

    private static Number number(JsonElement e, String at) {
        if (!(e instanceof JsonPrimitive p) || !p.isNumber()) {
            throw new IllegalArgumentException(at + " : nombre attendu");
        }
        return p.getAsNumber();
    }

    private static int integer(JsonElement e, String at) {
        double d = number(e, at).doubleValue();
        if (d != Math.rint(d) || Math.abs(d) > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(at + " : nombre entier attendu");
        }
        return (int) d;
    }

    private static ResourceLocation id(String raw, String at) {
        ResourceLocation id = ResourceLocation.tryParse(raw);
        if (id == null || !raw.contains(":")) {
            throw new IllegalArgumentException(at + " : identifiant invalide « " + raw + " »");
        }
        return id;
    }

    /**
     * Après chaque chargement des données (tags liés), une ligne d'avertissement par incohérence : objet ou effet
     * inconnu d'un mod chargé (un mod absent est un cas normal), objet décrit sans niveau, objet dans les deux tags.
     */
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        if (event.getUpdateCause() != TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) {
            return;
        }
        for (Map.Entry<ResourceLocation, Values> e : loaded.entrySet()) {
            ResourceLocation id = e.getKey();
            if (!ModList.get().isLoaded(id.getNamespace())) {
                continue;
            }
            Item item = ForgeRegistries.ITEMS.getValue(id);
            if (item == null || !id.equals(ForgeRegistries.ITEMS.getKey(item))) {
                LOGGER.warn("Soins : objet inconnu dans medical_items : {}", id);
                continue;
            }
            if (levelOf(new ItemStack(item)).isEmpty()) {
                LOGGER.warn("Soins : {} est decrit dans medical_items mais n'a aucun niveau (tags first_aid, "
                        + "medical_care)", id);
            }
            ResourceLocation returns = e.getValue().returns();
            if (returns != null && ModList.get().isLoaded(returns.getNamespace())
                    && !ForgeRegistries.ITEMS.containsKey(returns)) {
                LOGGER.warn("Soins : objet rendu inconnu {} pour {}", returns, id);
            }
            List<ResourceLocation> effects = new ArrayList<>(e.getValue().clears());
            e.getValue().effects().forEach(g -> effects.add(g.effect()));
            for (ResourceLocation effect : effects) {
                if (ModList.get().isLoaded(effect.getNamespace()) && !ForgeRegistries.MOB_EFFECTS.containsKey(effect)) {
                    LOGGER.warn("Soins : effet inconnu {} pour {}", effect, id);
                }
            }
        }
        ForgeRegistries.ITEMS.tags().getTag(Tags.MEDICAL).stream()
                .filter(item -> item.builtInRegistryHolder().is(Tags.FIRST_AID))
                .forEach(item -> LOGGER.warn("Soins : {} est dans les deux tags, compte comme soin medical",
                        ForgeRegistries.ITEMS.getKey(item)));
    }
}
