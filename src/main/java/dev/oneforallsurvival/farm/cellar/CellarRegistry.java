package dev.oneforallsurvival.farm.cellar;

import dev.oneforallsurvival.OneForAllSurvival;
import java.util.List;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Ce que la cave de l'agriculteur enregistre : le tonneau de fermentation, la presse à fromage, la meule et ses
 * portions, les produits fermentés, le type de recette et son sérialiseur.
 */
public final class CellarRegistry {

    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, OneForAllSurvival.MODID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, OneForAllSurvival.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, OneForAllSurvival.MODID);
    private static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(ForgeRegistries.RECIPE_TYPES, OneForAllSurvival.MODID);
    private static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, OneForAllSurvival.MODID);

    // --- Type de recette ---------------------------------------------------------------------------------------

    public static final RegistryObject<RecipeType<FermentingRecipe>> FERMENTING_TYPE =
            RECIPE_TYPES.register("fermenting", () -> new RecipeType<>() {
                @Override
                public String toString() {
                    return OneForAllSurvival.MODID + ":fermenting";
                }
            });
    public static final RegistryObject<RecipeSerializer<FermentingRecipe>> FERMENTING_SERIALIZER =
            RECIPE_SERIALIZERS.register("fermenting", FermentingRecipe.Serializer::new);

    // --- Postes ------------------------------------------------------------------------------------------------

    public static final RegistryObject<MenuType<CellarMenu>> BARREL_MENU = MENUS.register("fermenting_barrel",
            () -> IForgeMenuType.create((id, inv, buf) ->
                    CellarMenu.fromNetwork(CellarRegistry.BARREL_MENU.get(), CellarStation.BARREL, id, inv, buf)));
    public static final RegistryObject<MenuType<CellarMenu>> PRESS_MENU = MENUS.register("cheese_press",
            () -> IForgeMenuType.create((id, inv, buf) ->
                    CellarMenu.fromNetwork(CellarRegistry.PRESS_MENU.get(), CellarStation.PRESS, id, inv, buf)));

    public static final RegistryObject<Block> FERMENTING_BARREL = BLOCKS.register("fermenting_barrel",
            () -> new CellarBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5F)
                    .sound(SoundType.WOOD).noOcclusion(), CellarStation.BARREL,
                    () -> CellarRegistry.BARREL_BE.get(), () -> CellarRegistry.BARREL_MENU.get()));
    public static final RegistryObject<Item> FERMENTING_BARREL_ITEM = ITEMS.register("fermenting_barrel",
            () -> new BlockItem(FERMENTING_BARREL.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<CellarBlockEntity>> BARREL_BE = BLOCK_ENTITIES.register(
            "fermenting_barrel", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new CellarBlockEntity(CellarRegistry.BARREL_BE.get(), pos, state, CellarStation.BARREL),
                    FERMENTING_BARREL.get()).build(null));

    public static final RegistryObject<Block> CHEESE_PRESS = BLOCKS.register("cheese_press",
            () -> new CellarBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5F)
                    .sound(SoundType.WOOD).noOcclusion(), CellarStation.PRESS,
                    () -> CellarRegistry.PRESS_BE.get(), () -> CellarRegistry.PRESS_MENU.get()));
    public static final RegistryObject<Item> CHEESE_PRESS_ITEM = ITEMS.register("cheese_press",
            () -> new BlockItem(CHEESE_PRESS.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<CellarBlockEntity>> PRESS_BE = BLOCK_ENTITIES.register(
            "cheese_press", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new CellarBlockEntity(CellarRegistry.PRESS_BE.get(), pos, state, CellarStation.PRESS),
                    CHEESE_PRESS.get()).build(null));

    // --- La meule et ses portions ------------------------------------------------------------------------------

    public static final RegistryObject<Block> CHEESE_WHEEL = BLOCKS.register("cheese_wheel",
            () -> new CheeseWheelBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).strength(0.8F)
                    .sound(SoundType.WOOL).noOcclusion()));
    public static final RegistryObject<Item> CHEESE_WHEEL_ITEM = ITEMS.register("cheese_wheel",
            () -> new CheeseWheelItem(CHEESE_WHEEL.get(), new Item.Properties().stacksTo(16)));
    public static final RegistryObject<BlockEntityType<CheeseWheelBlockEntity>> CHEESE_WHEEL_BE = BLOCK_ENTITIES.register(
            "cheese_wheel", () -> BlockEntityType.Builder.of(CheeseWheelBlockEntity::new, CHEESE_WHEEL.get()).build(null));

    public static final RegistryObject<Item> YOUNG_CHEESE = food("young_cheese", 3, 0.4F);
    public static final RegistryObject<Item> AGED_CHEESE = food("aged_cheese", 5, 0.6F);
    public static final RegistryObject<Item> OLD_CHEESE = food("old_cheese", 6, 0.7F);

    // --- Produits fermentés ------------------------------------------------------------------------------------

    public static final RegistryObject<Item> BERRY_WINE = ITEMS.register("berry_wine",
            () -> new Item(new Item.Properties().stacksTo(16).food(
                    new FoodProperties.Builder().nutrition(2).saturationMod(0.3F).alwaysEat().build())) {
                @Override
                public UseAnim getUseAnimation(net.minecraft.world.item.ItemStack stack) {
                    return UseAnim.DRINK;
                }
            });
    public static final RegistryObject<Item> VINEGAR = ITEMS.register("vinegar",
            () -> new Item(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> SAUERKRAUT = food("sauerkraut", 4, 0.5F);
    public static final RegistryObject<Item> BRINED_VEGETABLES = food("brined_vegetables", 4, 0.5F);
    public static final RegistryObject<Item> CURD = food("curd", 2, 0.3F);

    private CellarRegistry() {}

    private static RegistryObject<Item> food(String name, int nutrition, float saturation) {
        return ITEMS.register(name, () -> new Item(new Item.Properties()
                .food(new FoodProperties.Builder().nutrition(nutrition).saturationMod(saturation).build())));
    }

    /** La portion de l'étage donné. */
    public static RegistryObject<Item> slice(CheeseStage stage) {
        return switch (stage) {
            case YOUNG -> YOUNG_CHEESE;
            case AGED -> AGED_CHEESE;
            case OLD -> OLD_CHEESE;
        };
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        MENUS.register(modEventBus);
        RECIPE_TYPES.register(modEventBus);
        RECIPE_SERIALIZERS.register(modEventBus);
    }

    /** Les objets de l'onglet créatif, dans l'ordre. */
    public static List<RegistryObject<? extends Item>> tabItems() {
        return List.of(FERMENTING_BARREL_ITEM, CHEESE_PRESS_ITEM, CHEESE_WHEEL_ITEM, YOUNG_CHEESE, AGED_CHEESE, OLD_CHEESE,
                BERRY_WINE, VINEGAR, SAUERKRAUT, BRINED_VEGETABLES, CURD);
    }
}
