package dev.oneforallsurvival.farm.cellar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

/**
 * Une recette de la cave : des ingrédients (avec leur nombre), un produit, une durée en ticks du monde, et pour le
 * tonneau un produit de remplacement quand on oublie le produit fini trop longtemps (le vin tourne en vinaigre).
 *
 * <p>JSON : {@code station} ({@code barrel} par défaut, ou {@code press}), {@code ingredients} (liste de
 * {@code {"ingredient": ..., "count": n}}), {@code result}, {@code ticks}, et facultativement {@code forgotten_result} et
 * {@code forgotten_after} (ticks après la fin, toujours ensemble). Les restes des récipients (seau, bouteille) sont rendus
 * par l'objet lui-même, jamais par la recette. {@code open_to_all} (facultatif) : tout le monde peut la lancer (les
 * boissons) ; sans lui, le geste reste à l'agriculteur.
 */
public final class FermentingRecipe implements Recipe<Container> {

    /** Un ingrédient et le nombre d'objets qu'il consomme. */
    public record Entry(Ingredient ingredient, int count) {

        public boolean accepts(ItemStack stack) {
            return !stack.isEmpty() && !stack.is(Items.BARRIER) && ingredient.test(stack);
        }
    }

    private final ResourceLocation id;
    private final CellarStation station;
    private final List<Entry> entries;
    private final ItemStack result;
    private final ItemStack forgottenResult;
    private final int ticks;
    private final long forgottenAfter;
    /** Vrai pour les boissons : tout le monde peut les lancer (feature 133). */
    private boolean openToAll;

    public boolean openToAll() {
        return openToAll;
    }

    public FermentingRecipe(ResourceLocation id, CellarStation station, List<Entry> entries, ItemStack result, int ticks,
            ItemStack forgottenResult, long forgottenAfter) {
        this.id = id;
        this.station = station;
        this.entries = List.copyOf(entries);
        this.result = result;
        this.ticks = ticks;
        this.forgottenResult = forgottenResult;
        this.forgottenAfter = forgottenAfter;
    }

    public CellarStation station() {
        return station;
    }

    public List<Entry> entries() {
        return entries;
    }

    public int ticks() {
        return ticks;
    }

    /** Le produit, une copie neuve à chaque appel. */
    public ItemStack result() {
        return result.copy();
    }

    /** Le produit de remplacement d'un produit oublié, ou une pile vide si la recette n'en a pas. */
    public ItemStack forgottenResult() {
        return forgottenResult.copy();
    }

    /** Ticks après la fin au bout desquels le produit est remplacé ; 0 si jamais. */
    public long forgottenAfter() {
        return forgottenAfter;
    }

    /** Cet objet sert-il d'ingrédient à cette recette (avant de savoir où il se pose) ? */
    public boolean usesItem(ItemStack stack) {
        for (Entry entry : entries) {
            if (entry.accepts(stack)) {
                return true;
            }
        }
        return false;
    }

    /**
     * La case de chaque ingrédient pour ces piles (une par case d'entrée), ou {@code null} si le contenu n'est pas
     * exactement celui de la recette.
     */
    public int[] assign(List<ItemStack> stacks) {
        int[] counts = new int[stacks.size()];
        boolean[][] accepts = new boolean[stacks.size()][entries.size()];
        for (int slot = 0; slot < stacks.size(); slot++) {
            counts[slot] = stacks.get(slot).isEmpty() ? 0 : stacks.get(slot).getCount();
            for (int i = 0; i < entries.size(); i++) {
                accepts[slot][i] = entries.get(i).accepts(stacks.get(slot));
            }
        }
        int[] need = new int[entries.size()];
        for (int i = 0; i < need.length; i++) {
            need[i] = entries.get(i).count();
        }
        return CellarRules.assign(counts, accepts, need);
    }

    @Override
    public boolean matches(Container container, Level level) {
        List<ItemStack> stacks = new ArrayList<>();
        for (int i = 0; i < container.getContainerSize(); i++) {
            stacks.add(container.getItem(i));
        }
        return assign(stacks) != null;
    }

    @Override
    public ItemStack assemble(Container container, RegistryAccess access) {
        return result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(RegistryAccess access) {
        return result;
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return CellarRegistry.FERMENTING_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return CellarRegistry.FERMENTING_TYPE.get();
    }

    /** Hors du livre de recettes : la cave a sa propre catégorie JEI. */
    @Override
    public boolean isSpecial() {
        return true;
    }

    public static final class Serializer implements RecipeSerializer<FermentingRecipe> {

        @Override
        public FermentingRecipe fromJson(ResourceLocation id, JsonObject json) {
            CellarStation station = CellarStation.byKey(GsonHelper.getAsString(json, "station", "barrel"));
            JsonArray array = GsonHelper.getAsJsonArray(json, "ingredients");
            List<Entry> entries = new ArrayList<>();
            for (JsonElement element : array) {
                JsonObject object = GsonHelper.convertToJsonObject(element, "ingredient");
                entries.add(new Entry(Ingredient.fromJson(GsonHelper.getNonNull(object, "ingredient")),
                        GsonHelper.getAsInt(object, "count", 1)));
            }
            ItemStack result = ShapedRecipe.itemStackFromJson(GsonHelper.getAsJsonObject(json, "result"));
            int ticks = GsonHelper.getAsInt(json, "ticks");
            ItemStack forgotten = json.has("forgotten_result")
                    ? ShapedRecipe.itemStackFromJson(GsonHelper.getAsJsonObject(json, "forgotten_result"))
                    : ItemStack.EMPTY;
            long after = json.has("forgotten_after") ? GsonHelper.getAsLong(json, "forgotten_after") : 0L;
            String error = CellarRules.shapeError(station, entries.size(), ticks, after, !forgotten.isEmpty());
            if (error == null) {
                for (Entry entry : entries) {
                    if (entry.count() < 1 || entry.count() > 64) {
                        error = "count de 1 à 64 : " + entry.count();
                    }
                }
            }
            if (error != null) {
                throw new JsonSyntaxException(id + " : " + error);
            }
            FermentingRecipe recipe =
                    new FermentingRecipe(id, station, entries, result, ticks, forgotten, after);
            recipe.openToAll = GsonHelper.getAsBoolean(json, "open_to_all", false);
            return recipe;
        }

        @Override
        public FermentingRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            CellarStation station = buf.readEnum(CellarStation.class);
            int n = buf.readVarInt();
            List<Entry> entries = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                entries.add(new Entry(Ingredient.fromNetwork(buf), buf.readVarInt()));
            }
            ItemStack result = buf.readItem();
            int ticks = buf.readVarInt();
            ItemStack forgotten = buf.readItem();
            long after = buf.readVarLong();
            FermentingRecipe recipe =
                    new FermentingRecipe(id, station, entries, result, ticks, forgotten, after);
            recipe.openToAll = buf.readBoolean();
            return recipe;
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, FermentingRecipe recipe) {
            buf.writeEnum(recipe.station);
            buf.writeVarInt(recipe.entries.size());
            for (Entry entry : recipe.entries) {
                entry.ingredient().toNetwork(buf);
                buf.writeVarInt(entry.count());
            }
            buf.writeItem(recipe.result);
            buf.writeVarInt(recipe.ticks);
            buf.writeItem(recipe.forgottenResult);
            buf.writeVarLong(recipe.forgottenAfter);
            buf.writeBoolean(recipe.openToAll);
        }
    }
}
