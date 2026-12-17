package dev.oneforallsurvival.substance;

import com.mojang.serialization.Codec;
import dev.oneforallsurvival.OneForAllSurvival;
import java.util.List;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Ce que les substances enregistrent : les plantes de l'île et ce qu'on en tire (features 129 à 131). */
public final class SubstanceRegistry {

    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, OneForAllSurvival.MODID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);
    private static final DeferredRegister<Codec<? extends IGlobalLootModifier>> LOOT_MODIFIERS =
            DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, OneForAllSurvival.MODID);

    static {
        LOOT_MODIFIERS.register("grass_seeds", () -> GrassSeedsModifier.CODEC);
    }

    // --- Plantes (129) ------------------------------------------------------------------------------------------

    public static final RegistryObject<IslandCropBlock> TOBACCO_CROP = BLOCKS.register("tobacco_crop",
            () -> new IslandCropBlock(crop(), () -> SubstanceRegistry.TOBACCO_SEEDS.get(),
                    new int[] {3, 5, 8, 10, 13, 15, 16, 16}));
    public static final RegistryObject<IslandCropBlock> DREAMHERB_CROP = BLOCKS.register("dreamherb_crop",
            () -> new IslandCropBlock(crop(), () -> SubstanceRegistry.DREAMHERB_SEEDS.get(),
                    new int[] {2, 3, 5, 6, 8, 9, 11, 12}));
    public static final RegistryObject<Block> WILD_TOBACCO =
            BLOCKS.register("wild_tobacco", () -> new WildPlantBlock(wild()));
    public static final RegistryObject<Block> WILD_DREAMHERB =
            BLOCKS.register("wild_dreamherb", () -> new WildPlantBlock(wild()));

    public static final RegistryObject<Item> TOBACCO_SEEDS = ITEMS.register("tobacco_seeds",
            () -> new ItemNameBlockItem(TOBACCO_CROP.get(), new Item.Properties()));
    public static final RegistryObject<Item> DREAMHERB_SEEDS = ITEMS.register("dreamherb_seeds",
            () -> new ItemNameBlockItem(DREAMHERB_CROP.get(), new Item.Properties()));
    public static final RegistryObject<Item> WILD_TOBACCO_ITEM = ITEMS.register("wild_tobacco",
            () -> new BlockItem(WILD_TOBACCO.get(), new Item.Properties()));
    public static final RegistryObject<Item> WILD_DREAMHERB_ITEM = ITEMS.register("wild_dreamherb",
            () -> new BlockItem(WILD_DREAMHERB.get(), new Item.Properties()));

    // --- Récoltes et séchage (130) ------------------------------------------------------------------------------

    public static final RegistryObject<Item> TOBACCO_LEAF = simple("tobacco_leaf");
    public static final RegistryObject<Item> DREAMHERB_LEAF = simple("dreamherb_leaf");
    public static final RegistryObject<Item> DRIED_TOBACCO = simple("dried_tobacco");
    public static final RegistryObject<Item> DRIED_DREAMHERB = simple("dried_dreamherb");

    // --- Tabac (131) --------------------------------------------------------------------------------------------

    public static final RegistryObject<Item> SHISHA_TOBACCO = simple("shisha_tobacco");

    public static final RegistryObject<Item> CIGARETTE_BUTT = simple("cigarette_butt");
    public static final RegistryObject<Item> CIGARETTE = ITEMS.register("cigarette",
            () -> new RollUpItem(new Item.Properties().stacksTo(16), 5, 600,
                    () -> SubstanceRegistry.CIGARETTE_BUTT.get(), player -> {}));
    public static final RegistryObject<Item> CIGAR = ITEMS.register("cigar",
            () -> new RollUpItem(new Item.Properties().stacksTo(16), 12, 600, () -> null, player -> {}));
    public static final RegistryObject<Item> PIPE =
            ITEMS.register("pipe", () -> new PipeItem(new Item.Properties().stacksTo(1)));

    // --- Champignon des ruines (129) ----------------------------------------------------------------------------

    public static final RegistryObject<Block> RUIN_MUSHROOM = BLOCKS.register("ruin_mushroom",
            () -> new RuinMushroomBlock(wild().offsetType(BlockBehaviour.OffsetType.XZ).lightLevel(s -> 3)));
    public static final RegistryObject<Item> RUIN_MUSHROOM_ITEM = ITEMS.register("ruin_mushroom",
            () -> new BlockItem(RUIN_MUSHROOM.get(), new Item.Properties()));
    public static final RegistryObject<Item> DRIED_RUIN_MUSHROOM = simple("dried_ruin_mushroom");

    private SubstanceRegistry() {}

    private static RegistryObject<Item> simple(String name) {
        return ITEMS.register(name, () -> new Item(new Item.Properties()));
    }

    private static BlockBehaviour.Properties crop() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().randomTicks().instabreak()
                .sound(SoundType.CROP).pushReaction(PushReaction.DESTROY);
    }

    private static BlockBehaviour.Properties wild() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().instabreak()
                .sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY);
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        LOOT_MODIFIERS.register(modEventBus);
        MinecraftForge.EVENT_BUS.register(new BoneMealPlants());
    }

    public static List<RegistryObject<Item>> tabItems() {
        return List.of(TOBACCO_SEEDS, WILD_TOBACCO_ITEM, TOBACCO_LEAF, DRIED_TOBACCO, SHISHA_TOBACCO,
                CIGARETTE, CIGAR, PIPE, CIGARETTE_BUTT,
                DREAMHERB_SEEDS, WILD_DREAMHERB_ITEM, DREAMHERB_LEAF, DRIED_DREAMHERB,
                RUIN_MUSHROOM_ITEM, DRIED_RUIN_MUSHROOM);
    }
}
