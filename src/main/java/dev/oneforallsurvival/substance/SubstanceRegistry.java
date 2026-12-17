package dev.oneforallsurvival.substance;

import com.mojang.serialization.Codec;
import dev.oneforallsurvival.OneForAllSurvival;
import java.util.List;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.event.entity.EntityAttributeModificationEvent;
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

    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, OneForAllSurvival.MODID);
    private static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, OneForAllSurvival.MODID);
    private static final DeferredRegister<Attribute> ATTRIBUTES =
            DeferredRegister.create(ForgeRegistries.ATTRIBUTES, OneForAllSurvival.MODID);
    private static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, OneForAllSurvival.MODID);
    private static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(ForgeRegistries.RECIPE_TYPES, OneForAllSurvival.MODID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, OneForAllSurvival.MODID);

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

    // --- Café (132) ---------------------------------------------------------------------------------------------

    public static final RegistryObject<IslandCropBlock> COFFEE_CROP = BLOCKS.register("coffee_crop",
            () -> new IslandCropBlock(crop(), () -> SubstanceRegistry.COFFEE_CHERRIES.get(),
                    new int[] {4, 4, 7, 7, 11, 11, 11, 11}));
    public static final RegistryObject<Block> WILD_COFFEE =
            BLOCKS.register("wild_coffee", () -> new WildPlantBlock(wild()));
    public static final RegistryObject<Item> WILD_COFFEE_ITEM = ITEMS.register("wild_coffee",
            () -> new BlockItem(WILD_COFFEE.get(), new Item.Properties()));
    /** Les cerises se plantent. */
    public static final RegistryObject<Item> COFFEE_CHERRIES = ITEMS.register("coffee_cherries",
            () -> new ItemNameBlockItem(COFFEE_CROP.get(), new Item.Properties()));
    public static final RegistryObject<Item> COFFEE_BEANS = simple("coffee_beans");
    public static final RegistryObject<Item> ROASTED_COFFEE_BEANS = simple("roasted_coffee_beans");
    public static final RegistryObject<Item> COFFEE =
            ITEMS.register("coffee", () -> new CoffeeItem(new Item.Properties().stacksTo(16)));

    // --- Boissons (133) : la bouteille de vin de baies est déclarée avec la cave ---------------------------------

    public static final RegistryObject<Item> BEER = drink("beer", 1);
    public static final RegistryObject<Item> CIDER = drink("cider", 1);
    public static final RegistryObject<Item> CANE_MUST = simple("cane_must");
    public static final RegistryObject<Item> RUM = drink("rum", 2);
    public static final RegistryObject<Item> APPLE_BRANDY = drink("apple_brandy", 2);

    // --- Drogues (134, 135) -------------------------------------------------------------------------------------

    public static final RegistryObject<Item> DREAM_ROLL = ITEMS.register("dream_roll",
            () -> new RollUpItem(new Item.Properties().stacksTo(16), 4, 600, () -> null,
                    player -> Substances.dream(player, Substances.ROLL_TICKS / 4)));
    public static final RegistryObject<Item> DREAMHERB_CAKE = ITEMS.register("dreamherb_cake",
            () -> new CakeItem(new Item.Properties().stacksTo(16).food(
                    new FoodProperties.Builder().nutrition(4).saturationMod(0.3F).alwaysEat().build())));
    public static final RegistryObject<Item> WRECK_DUST =
            ITEMS.register("wreck_dust", () -> new DustItem(new Item.Properties().stacksTo(16)));

    // --- Alambic et labo (133, 135) -----------------------------------------------------------------------------

    public static final RegistryObject<ProcessorBlock> STILL = BLOCKS.register("still",
            () -> new ProcessorBlock(station(), ProcessingStation.STILL));
    public static final RegistryObject<ProcessorBlock> LAB = BLOCKS.register("clandestine_lab",
            () -> new ProcessorBlock(station(), ProcessingStation.LAB));
    public static final RegistryObject<Item> STILL_ITEM = ITEMS.register("still",
            () -> new BlockItem(STILL.get(), new Item.Properties()));
    public static final RegistryObject<Item> LAB_ITEM = ITEMS.register("clandestine_lab",
            () -> new BlockItem(LAB.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<ProcessorBlockEntity>> PROCESSOR_BE =
            BLOCK_ENTITIES.register("processor", () -> BlockEntityType.Builder
                    .of(ProcessorBlockEntity::new, STILL.get(), LAB.get()).build(null));
    public static final RegistryObject<RecipeType<ProcessingRecipe>> PROCESSING_TYPE =
            RECIPE_TYPES.register("processing", () -> RecipeType.simple(
                    new ResourceLocation(OneForAllSurvival.MODID, "processing")));
    public static final RegistryObject<RecipeSerializer<ProcessingRecipe>> PROCESSING_SERIALIZER =
            SERIALIZERS.register("processing", ProcessingRecipe.Serializer::new);
    public static final RegistryObject<SimpleParticleType> GREEN_SMOKE =
            PARTICLES.register("green_smoke", () -> new SimpleParticleType(true));

    // --- Effets et attribut (132, 134, 135) ---------------------------------------------------------------------

    public static final RegistryObject<MobEffect> DRUNK = EFFECTS.register("drunk",
            () -> new SubstanceEffect(MobEffectCategory.NEUTRAL, 0xD9A52B, true));
    public static final RegistryObject<MobEffect> BLACKOUT = EFFECTS.register("blackout",
            () -> new SubstanceEffect(MobEffectCategory.HARMFUL, 0x282830, true));
    public static final RegistryObject<MobEffect> DREAM = EFFECTS.register("dream", DreamEffect::new);
    public static final RegistryObject<MobEffect> DUST_RUSH = EFFECTS.register("wreck_rush",
            () -> new SubstanceEffect(MobEffectCategory.BENEFICIAL, 0x78D25A, false)
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED, "b0a7a2d4-5a0e-4b7e-9d0c-6f3f3c1f9a01", 0.4,
                            AttributeModifier.Operation.MULTIPLY_TOTAL)
                    .addAttributeModifier(Attributes.ATTACK_DAMAGE, "b0a7a2d4-5a0e-4b7e-9d0c-6f3f3c1f9a02", 3.0,
                            AttributeModifier.Operation.ADDITION));
    public static final RegistryObject<MobEffect> DUST_CRASH = EFFECTS.register("wreck_crash",
            () -> new SubstanceEffect(MobEffectCategory.HARMFUL, 0x5A6E50, false)
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED, "b0a7a2d4-5a0e-4b7e-9d0c-6f3f3c1f9a03", -0.3,
                            AttributeModifier.Operation.MULTIPLY_TOTAL)
                    .addAttributeModifier(Attributes.ATTACK_DAMAGE, "b0a7a2d4-5a0e-4b7e-9d0c-6f3f3c1f9a04", -4.0,
                            AttributeModifier.Operation.ADDITION));
    /** Le palier d'ivresse, synchronisé avec tous les clients : c'est lui qui fait tanguer le personnage. */
    public static final RegistryObject<Attribute> DRUNKENNESS = ATTRIBUTES.register("drunkenness",
            () -> new RangedAttribute("attribute.name.oneforallsurvival.drunkenness", 0.0, 0.0,
                    IntoxicationRules.MAX_LEVEL).setSyncable(true));

    // --- Police et médecin (137, 138) ---------------------------------------------------------------------------

    public static final RegistryObject<Item> BREATHALYZER = ITEMS.register("breathalyzer",
            () -> new DrugTestItem(new Item.Properties().stacksTo(1), DrugTestKind.BREATH));
    public static final RegistryObject<Item> SALIVA_TEST = ITEMS.register("saliva_test",
            () -> new DrugTestItem(new Item.Properties().stacksTo(1), DrugTestKind.SALIVA));
    public static final RegistryObject<Item> ACTIVATED_CHARCOAL =
            ITEMS.register("activated_charcoal", () -> new CharcoalItem(new Item.Properties().stacksTo(16)));

    private SubstanceRegistry() {}

    private static RegistryObject<Item> drink(String name, int steps) {
        return ITEMS.register(name, () -> new DrinkItem(new Item.Properties().stacksTo(16), steps));
    }

    private static BlockBehaviour.Properties station() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0F).sound(SoundType.METAL)
                .noOcclusion().lightLevel(state -> state.getValue(ProcessorBlock.LIT) ? 7 : 0);
    }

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
        BLOCK_ENTITIES.register(modEventBus);
        EFFECTS.register(modEventBus);
        ATTRIBUTES.register(modEventBus);
        PARTICLES.register(modEventBus);
        RECIPE_TYPES.register(modEventBus);
        SERIALIZERS.register(modEventBus);
        modEventBus.addListener((EntityAttributeModificationEvent event) ->
                event.add(EntityType.PLAYER, DRUNKENNESS.get()));
        MinecraftForge.EVENT_BUS.register(new BoneMealPlants());
        MinecraftForge.EVENT_BUS.register(new SubstanceEvents());
        MinecraftForge.EVENT_BUS.register(new DrugTests());
    }

    public static List<RegistryObject<Item>> tabItems() {
        return List.of(TOBACCO_SEEDS, WILD_TOBACCO_ITEM, TOBACCO_LEAF, DRIED_TOBACCO, SHISHA_TOBACCO,
                CIGARETTE, CIGAR, PIPE, CIGARETTE_BUTT,
                DREAMHERB_SEEDS, WILD_DREAMHERB_ITEM, DREAMHERB_LEAF, DRIED_DREAMHERB,
                RUIN_MUSHROOM_ITEM, DRIED_RUIN_MUSHROOM, DREAM_ROLL, DREAMHERB_CAKE, WRECK_DUST, LAB_ITEM,
                WILD_COFFEE_ITEM, COFFEE_CHERRIES, COFFEE_BEANS, ROASTED_COFFEE_BEANS, COFFEE, BEER, CIDER, CANE_MUST,
                RUM, APPLE_BRANDY, STILL_ITEM, BREATHALYZER, SALIVA_TEST, ACTIVATED_CHARCOAL);
    }
}
