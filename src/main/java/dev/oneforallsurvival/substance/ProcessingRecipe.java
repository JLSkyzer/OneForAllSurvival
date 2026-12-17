package dev.oneforallsurvival.substance;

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
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

/**
 * Une recette de l'alambic ou du labo (données JSON) : {@code station} ({@code still} ou {@code lab}),
 * {@code ingredients} ({@code [{"ingredient": ..., "count": n}]}), {@code result} et {@code ticks}. Une bouteille
 * entamée n'entre pas : seule une boisson pleine se distille.
 */
public final class ProcessingRecipe implements Recipe<Container> {

    public record Entry(Ingredient ingredient, int count) {

        public boolean accepts(ItemStack stack) {
            if (stack.isEmpty() || !ingredient.test(stack)) {
                return false;
            }
            return !(stack.getItem() instanceof DrinkItem) || DrinkItem.glasses(stack) == DrinkItem.GLASSES;
        }
    }

    private final ResourceLocation id;
    private final ProcessingStation station;
    private final List<Entry> entries;
    private final ItemStack result;
    private final int ticks;

    public ProcessingRecipe(ResourceLocation id, ProcessingStation station, List<Entry> entries, ItemStack result,
            int ticks) {
        this.id = id;
        this.station = station;
        this.entries = List.copyOf(entries);
        this.result = result;
        this.ticks = ticks;
    }

    public ProcessingStation station() {
        return station;
    }

    public List<Entry> entries() {
        return entries;
    }

    public ItemStack result() {
        return result.copy();
    }

    public int ticks() {
        return ticks;
    }

    @Override
    public boolean matches(Container container, Level level) {
        return false;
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
        return SubstanceRegistry.PROCESSING_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return SubstanceRegistry.PROCESSING_TYPE.get();
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    public static final class Serializer implements RecipeSerializer<ProcessingRecipe> {

        @Override
        public ProcessingRecipe fromJson(ResourceLocation id, JsonObject json) {
            ProcessingStation station = ProcessingStation.byKey(GsonHelper.getAsString(json, "station"));
            JsonArray array = GsonHelper.getAsJsonArray(json, "ingredients");
            List<Entry> entries = new ArrayList<>();
            for (JsonElement element : array) {
                JsonObject object = GsonHelper.convertToJsonObject(element, "ingredient");
                int count = GsonHelper.getAsInt(object, "count", 1);
                if (count < 1 || count > 64) {
                    throw new JsonSyntaxException("count de 1 à 64 : " + count);
                }
                entries.add(new Entry(Ingredient.fromJson(GsonHelper.getNonNull(object, "ingredient")), count));
            }
            int ticks = GsonHelper.getAsInt(json, "ticks");
            if (entries.isEmpty() || ticks < 1) {
                throw new JsonSyntaxException("au moins un ingrédient et un tick : " + id);
            }
            return new ProcessingRecipe(id, station, entries,
                    ShapedRecipe.itemStackFromJson(GsonHelper.getAsJsonObject(json, "result")), ticks);
        }

        @Override
        public ProcessingRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            ProcessingStation station = buf.readEnum(ProcessingStation.class);
            int size = buf.readVarInt();
            List<Entry> entries = new ArrayList<>();
            for (int i = 0; i < size; i++) {
                entries.add(new Entry(Ingredient.fromNetwork(buf), buf.readVarInt()));
            }
            return new ProcessingRecipe(id, station, entries, buf.readItem(), buf.readVarInt());
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, ProcessingRecipe recipe) {
            buf.writeEnum(recipe.station);
            buf.writeVarInt(recipe.entries.size());
            for (Entry entry : recipe.entries) {
                entry.ingredient().toNetwork(buf);
                buf.writeVarInt(entry.count());
            }
            buf.writeItem(recipe.result);
            buf.writeVarInt(recipe.ticks);
        }
    }
}
