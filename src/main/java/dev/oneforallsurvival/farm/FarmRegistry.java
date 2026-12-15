package dev.oneforallsurvival.farm;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.farm.granary.GranaryBlock;
import dev.oneforallsurvival.farm.granary.GranaryBlockEntity;
import dev.oneforallsurvival.farm.granary.GranaryMenu;
import java.util.List;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Ce que le métier d'agriculteur enregistre : la faucille, la faux, le grenier communal, la mangeoire et l'abreuvoir. */
public final class FarmRegistry {

    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, OneForAllSurvival.MODID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, OneForAllSurvival.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, OneForAllSurvival.MODID);

    /** Faucille : 3 × 3, à tous, demi-seconde entre deux coups. */
    public static final RegistryObject<Item> SICKLE = ITEMS.register("sickle",
            () -> new SickleItem(new Item.Properties().durability(128), 1, 10, false));
    /** Faux : 5 × 5, agriculteur seulement, plus lente et plus solide. */
    public static final RegistryObject<Item> SCYTHE = ITEMS.register("scythe",
            () -> new SickleItem(new Item.Properties().durability(384), 2, 30, true));

    // Dureté -1 et poussée bloquée : un grenier plein ne se casse ni ne se déplace ; la progression de casse d'un
    // grenier vide est rendue par GranaryBlock.getDestroyProgress.
    public static final RegistryObject<Block> GRANARY = BLOCKS.register("granary",
            () -> new GranaryBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
                    .strength(-1.0F, 3600000.0F).pushReaction(PushReaction.BLOCK).sound(SoundType.WOOD).noOcclusion()));
    public static final RegistryObject<Item> GRANARY_ITEM = ITEMS.register("granary",
            () -> new BlockItem(GRANARY.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<GranaryBlockEntity>> GRANARY_BE =
            BLOCK_ENTITIES.register("granary",
                    () -> BlockEntityType.Builder.of(GranaryBlockEntity::new, GRANARY.get()).build(null));
    /** Obtenu au grenier seulement, contre une feuille de papier. */
    public static final RegistryObject<Item> GRANARY_STATEMENT = ITEMS.register("granary_statement",
            () -> new GranaryStatementItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<MenuType<GranaryMenu>> GRANARY_MENU =
            MENUS.register("granary", () -> IForgeMenuType.create(GranaryMenu::fromNetwork));

    /** Mangeoire : 27 cases, les animaux d'élevage des alentours y mangent seuls (feature 28). */
    public static final RegistryObject<Block> FEEDER = BLOCKS.register("feeder",
            () -> new FeederBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
                    .strength(2.0F).sound(SoundType.WOOD).noOcclusion()));
    public static final RegistryObject<Item> FEEDER_ITEM = ITEMS.register("feeder",
            () -> new BlockItem(FEEDER.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<FeederBlockEntity>> FEEDER_BE =
            BLOCK_ENTITIES.register("feeder",
                    () -> BlockEntityType.Builder.of(FeederBlockEntity::new, FEEDER.get()).build(null));
    /** Abreuvoir : 8 seaux d'eau, au seau ou par tuyau (feature 28). */
    public static final RegistryObject<Block> TROUGH = BLOCKS.register("trough",
            () -> new TroughBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
                    .strength(2.0F).sound(SoundType.WOOD).noOcclusion()));
    public static final RegistryObject<Item> TROUGH_ITEM = ITEMS.register("trough",
            () -> new BlockItem(TROUGH.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<TroughBlockEntity>> TROUGH_BE =
            BLOCK_ENTITIES.register("trough",
                    () -> BlockEntityType.Builder.of(TroughBlockEntity::new, TROUGH.get()).build(null));

    private FarmRegistry() {}

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        MENUS.register(modEventBus);
    }

    public static List<RegistryObject<Item>> tabItems() {
        return List.of(SICKLE, SCYTHE, GRANARY_ITEM, FEEDER_ITEM, TROUGH_ITEM);
    }
}
