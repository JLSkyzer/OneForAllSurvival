package dev.oneforallsurvival.hospital.station;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.IntUnaryOperator;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

/**
 * La table de conversion de la centrifugeuse et du purificateur : ce qu'un traitement prend dans les cases et ce qu'il
 * y rend. Données {@code data/<ns>/hospital/centrifuge.json} (et {@code hospital/*_centrifuge.json} pour les extensions
 * et les essais), rechargées avec {@code /reload}. Le fichier du mod reprend, relevées dans le jar d'Hospitals
 * (docs/verifications/lot-m5.md, tâche 0, F7 et tâche 8), les conversions de ses
 * procédures : poche pleine + 4 seringues vides donnent une poche vide + 4 seringues pleines du même groupe, et
 * l'inverse ; le purificateur rend, de deux seringues de sang mêlé ou d'un seau de sang mêlé et d'une poche vide, des
 * produits tirés au hasard.
 *
 * <p>Format : {@code {"pairs": [{"bag": "...", "syringe": "..."}], "recipes": [{"id": "...", "machines": ["CENTRIFUGE"],
 * "inputs": [{"slot": 0, "item" | "tag": "...", "count": 1}], "outputs": [{"slot": 2, "count": 1, "item" |
 * "counterpart_of" | "random_of" | "same_as": ...}]}]}}. Les cases vont de 0 à 3 ; les entrées sont consommées et les
 * sorties posées à la fin du traitement, qui exige les cases de sortie vides. {@code counterpart_of} : l'objet jumeau
 * (par {@code pairs}) de celui de la case d'entrée donnée ; {@code random_of} : un objet du tag, tiré au hasard ;
 * {@code same_as} : le même objet que la sortie déjà décidée de cette case. Une entrée mal formée est ignorée (au
 * journal), les autres servent ; une recette nommée deux fois garde la première (fichiers pris par ordre de nom).
 */
public final class CentrifugeRecipes extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().create();
    static final String FILE_NAME = "centrifuge";
    private static final int SLOTS = 4;

    /** Une case d'entrée : un objet précis ou un objet d'un tag, en quantité minimale. */
    public record Input(int slot, ResourceLocation item, ResourceLocation tag, int count) {}

    /**
     * Une case de sortie. Exactement une source : {@code item}, {@code counterpartOf} (case d'entrée, sinon -1),
     * {@code randomOf} (tag) ou {@code sameAs} (case de sortie, sinon -1).
     */
    public record Output(int slot, int count, ResourceLocation item, int counterpartOf, ResourceLocation randomOf,
            int sameAs) {}

    /** Un jumeau : la poche pleine et la seringue pleine du même groupe. */
    public record Pair(ResourceLocation bag, ResourceLocation syringe) {}

    public record Recipe(String id, Set<StationKind> machines, List<Input> inputs, List<Output> outputs) {}

    public record Table(List<Recipe> recipes, List<Pair> pairs) {
        public static final Table EMPTY = new Table(List.of(), List.of());
    }

    private static volatile Table loaded = Table.EMPTY;

    public CentrifugeRecipes() {
        super(GSON, "hospital");
    }

    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new CentrifugeRecipes());
    }

    /** La table en service. */
    public static Table table() {
        return loaded;
    }

    /** Remplace la table en service (essais). */
    public static void set(Table table) {
        loaded = table;
    }

    static boolean isRecipesFile(ResourceLocation file) {
        return FILE_NAME.equals(file.getPath()) || file.getPath().endsWith("_" + FILE_NAME);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        List<String> errors = new ArrayList<>();
        loaded = parse(files, errors);
        errors.forEach(e -> LOGGER.error("Centrifugeuse : {}", e));
    }

    // --- la lecture (pure) ------------------------------------------------------------------------------------------

    /** Lit les fichiers {@code centrifuge} : les erreurs sont ajoutées à {@code errors}, le reste sert. */
    static Table parse(Map<ResourceLocation, JsonElement> files, List<String> errors) {
        Map<String, Recipe> recipes = new LinkedHashMap<>();
        List<Pair> pairs = new ArrayList<>();
        new TreeMap<>(files).forEach((file, json) -> {
            if (!isRecipesFile(file)) {
                return;
            }
            try {
                JsonObject root = json.getAsJsonObject();
                if (root.has("pairs")) {
                    for (JsonElement element : root.getAsJsonArray("pairs")) {
                        try {
                            JsonObject o = element.getAsJsonObject();
                            Pair pair = new Pair(new ResourceLocation(o.get("bag").getAsString()),
                                    new ResourceLocation(o.get("syringe").getAsString()));
                            if (!pairs.contains(pair)) {
                                pairs.add(pair);
                            }
                        } catch (RuntimeException e) {
                            errors.add(file + " : jumeau ignoré : " + e.getMessage());
                        }
                    }
                }
                if (root.has("recipes")) {
                    for (JsonElement element : root.getAsJsonArray("recipes")) {
                        try {
                            Recipe recipe = parseRecipe(element.getAsJsonObject());
                            recipes.putIfAbsent(recipe.id(), recipe);
                        } catch (RuntimeException e) {
                            errors.add(file + " : recette ignorée : " + e.getMessage());
                        }
                    }
                }
            } catch (RuntimeException e) {
                errors.add(file + " ignoré : " + e.getMessage());
            }
        });
        return new Table(List.copyOf(recipes.values()), List.copyOf(pairs));
    }

    private static Recipe parseRecipe(JsonObject object) {
        String id = object.get("id").getAsString();
        Set<StationKind> machines = EnumSet.noneOf(StationKind.class);
        if (object.has("machines")) {
            for (JsonElement name : object.getAsJsonArray("machines")) {
                machines.add(StationKind.named(name.getAsString())
                        .filter(StationKind::centrifugation)
                        .orElseThrow(() -> new IllegalArgumentException(id + " : machine inconnue " + name)));
            }
        } else {
            machines.add(StationKind.CENTRIFUGE);
        }
        if (machines.isEmpty()) {
            throw new IllegalArgumentException(id + " : aucune machine");
        }
        List<Input> inputs = new ArrayList<>();
        Set<Integer> inputSlots = new HashSet<>();
        for (JsonElement element : object.getAsJsonArray("inputs")) {
            JsonObject o = element.getAsJsonObject();
            int slot = slot(id, o);
            int count = count(id, o);
            boolean hasItem = o.has("item");
            boolean hasTag = o.has("tag");
            if (hasItem == hasTag) {
                throw new IllegalArgumentException(id + " : une entrée porte « item » ou « tag », pas les deux ni aucun");
            }
            if (!inputSlots.add(slot)) {
                throw new IllegalArgumentException(id + " : deux entrées dans la case " + slot);
            }
            inputs.add(new Input(slot, hasItem ? new ResourceLocation(o.get("item").getAsString()) : null,
                    hasTag ? new ResourceLocation(o.get("tag").getAsString()) : null, count));
        }
        if (inputs.isEmpty()) {
            throw new IllegalArgumentException(id + " : aucune entrée");
        }
        List<Output> outputs = new ArrayList<>();
        Set<Integer> outputSlots = new HashSet<>();
        for (JsonElement element : object.getAsJsonArray("outputs")) {
            JsonObject o = element.getAsJsonObject();
            int slot = slot(id, o);
            int count = count(id, o);
            int sources = (o.has("item") ? 1 : 0) + (o.has("counterpart_of") ? 1 : 0) + (o.has("random_of") ? 1 : 0)
                    + (o.has("same_as") ? 1 : 0);
            if (sources != 1) {
                throw new IllegalArgumentException(id + " : une sortie a une seule source");
            }
            if (inputSlots.contains(slot) || !outputSlots.add(slot)) {
                throw new IllegalArgumentException(id + " : la case " + slot + " sert déjà");
            }
            int counterpart = o.has("counterpart_of") ? o.get("counterpart_of").getAsInt() : -1;
            if (o.has("counterpart_of") && !inputSlots.contains(counterpart)) {
                throw new IllegalArgumentException(id + " : le jumeau d'une case d'entrée vide (" + counterpart + ")");
            }
            int sameAs = o.has("same_as") ? o.get("same_as").getAsInt() : -1;
            if (o.has("same_as") && outputs.stream().noneMatch(out -> out.slot() == o.get("same_as").getAsInt())) {
                throw new IllegalArgumentException(id + " : « same_as » vise une sortie pas encore décidée (" + sameAs + ")");
            }
            outputs.add(new Output(slot, count, o.has("item") ? new ResourceLocation(o.get("item").getAsString()) : null,
                    counterpart, o.has("random_of") ? new ResourceLocation(o.get("random_of").getAsString()) : null,
                    sameAs));
        }
        if (outputs.isEmpty()) {
            throw new IllegalArgumentException(id + " : aucune sortie");
        }
        return new Recipe(id, Collections.unmodifiableSet(machines), List.copyOf(inputs), List.copyOf(outputs));
    }

    private static int slot(String id, JsonObject o) {
        int slot = o.get("slot").getAsInt();
        if (slot < 0 || slot >= SLOTS) {
            throw new IllegalArgumentException(id + " : case " + slot + " hors de 0 à " + (SLOTS - 1));
        }
        return slot;
    }

    private static int count(String id, JsonObject o) {
        int count = o.has("count") ? o.get("count").getAsInt() : 1;
        if (count < 1 || count > 64) {
            throw new IllegalArgumentException(id + " : quantité " + count + " hors de 1 à 64");
        }
        return count;
    }

    // --- l'usage (objets du jeu) ------------------------------------------------------------------------------------

    /**
     * La première recette de cette machine dont les entrées sont dans les cases (la bonne quantité d'un bon objet) et
     * dont les cases de sortie sont vides.
     */
    public static Optional<Recipe> find(StationKind kind, StationData data) {
        return find(loaded, kind, data);
    }

    static Optional<Recipe> find(Table table, StationKind kind, StationData data) {
        if (data.slots() < SLOTS) {
            return Optional.empty();
        }
        for (Recipe recipe : table.recipes()) {
            if (recipe.machines().contains(kind) && fits(recipe, data)) {
                return Optional.of(recipe);
            }
        }
        return Optional.empty();
    }

    private static boolean fits(Recipe recipe, StationData data) {
        for (Input input : recipe.inputs()) {
            if (!matches(input, data.get(input.slot()))) {
                return false;
            }
        }
        for (Output output : recipe.outputs()) {
            if (!data.get(output.slot()).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static boolean matches(Input input, ItemStack stack) {
        if (stack.isEmpty() || stack.getCount() < input.count()) {
            return false;
        }
        if (input.item() != null) {
            return input.item().equals(ForgeRegistries.ITEMS.getKey(stack.getItem()));
        }
        return stack.is(TagKey.create(Registries.ITEM, input.tag()));
    }

    /**
     * Consomme les entrées et pose les sorties. Rien ne change (et rend faux) quand une sortie n'a pas pu être décidée
     * (objet inconnu, tag vide, jumeau introuvable) ou que les cases ne vont plus à la recette.
     *
     * @param pick tire un entier dans {@code [0, bound)} : le hasard du purificateur, fourni par l'appelant
     */
    public static boolean apply(Recipe recipe, StationData data, IntUnaryOperator pick) {
        return apply(loaded, recipe, data, pick);
    }

    static boolean apply(Table table, Recipe recipe, StationData data, IntUnaryOperator pick) {
        if (!fits(recipe, data)) {
            return false;
        }
        Map<Integer, ItemStack> made = new LinkedHashMap<>();
        for (Output output : recipe.outputs()) {
            Item item = resolve(table, output, data, made, pick);
            if (item == null || item == Items.AIR) {
                return false;
            }
            made.put(output.slot(), new ItemStack(item, output.count()));
        }
        for (Input input : recipe.inputs()) {
            ItemStack stack = data.get(input.slot()).copy();
            stack.shrink(input.count());
            data.set(input.slot(), stack.isEmpty() ? ItemStack.EMPTY : stack);
        }
        made.forEach(data::set);
        return true;
    }

    private static Item resolve(Table table, Output output, StationData data, Map<Integer, ItemStack> made,
            IntUnaryOperator pick) {
        if (output.item() != null) {
            return ForgeRegistries.ITEMS.getValue(output.item());
        }
        if (output.sameAs() >= 0) {
            ItemStack decided = made.get(output.sameAs());
            return decided == null ? null : decided.getItem();
        }
        if (output.counterpartOf() >= 0) {
            ResourceLocation key = ForgeRegistries.ITEMS.getKey(data.get(output.counterpartOf()).getItem());
            for (Pair pair : table.pairs()) {
                if (pair.bag().equals(key)) {
                    return ForgeRegistries.ITEMS.getValue(pair.syringe());
                }
                if (pair.syringe().equals(key)) {
                    return ForgeRegistries.ITEMS.getValue(pair.bag());
                }
            }
            return null;
        }
        var tag = ForgeRegistries.ITEMS.tags();
        if (tag == null) {
            return null;
        }
        // L'ordre d'un tag n'est pas stable d'un lancement à l'autre : trié par nom, le tirage reste reproductible.
        List<Item> candidates = new ArrayList<>();
        tag.getTag(TagKey.create(Registries.ITEM, output.randomOf())).forEach(candidates::add);
        candidates.sort((a, b) -> String.valueOf(ForgeRegistries.ITEMS.getKey(a))
                .compareTo(String.valueOf(ForgeRegistries.ITEMS.getKey(b))));
        return candidates.isEmpty() ? null : candidates.get(Math.floorMod(pick.applyAsInt(candidates.size()), candidates.size()));
    }
}
