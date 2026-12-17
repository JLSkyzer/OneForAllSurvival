package dev.oneforallsurvival.smoking.hookah;

import dev.oneforallsurvival.OneForAllSurvival;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Les trois chichas et leur tuyau. */
public final class HookahRegistry {

    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, OneForAllSurvival.MODID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, OneForAllSurvival.MODID);

    private static final ResourceLocation TOBACCO_ID =
            new ResourceLocation(OneForAllSurvival.MODID, "shisha_tobacco");
    /** La charge : le tabac à chicha du cahier des substances (feature 131). */
    public static final TagKey<Item> TOBACCO = ItemTags.create(TOBACCO_ID);

    public static final RegistryObject<HookahBlock> SINGLE = block("hookah", HookahBlock.Single::new);
    public static final RegistryObject<HookahBlock> DOUBLE = block("double_hookah", HookahBlock.Double::new);
    public static final RegistryObject<HookahBlock> GRAND = block("grand_hookah", HookahBlock.Grand::new);

    public static final RegistryObject<Item> SINGLE_ITEM = item("hookah", SINGLE);
    public static final RegistryObject<Item> DOUBLE_ITEM = item("double_hookah", DOUBLE);
    public static final RegistryObject<Item> GRAND_ITEM = item("grand_hookah", GRAND);
    public static final RegistryObject<HookahHoseItem> HOSE =
            ITEMS.register("hookah_hose", () -> new HookahHoseItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<BlockEntityType<HookahBlockEntity>> BLOCK_ENTITY = BLOCK_ENTITIES.register("hookah",
            () -> BlockEntityType.Builder.of(HookahBlockEntity::new, SINGLE.get(), DOUBLE.get(), GRAND.get()).build(null));

    private HookahRegistry() {}

    private static RegistryObject<HookahBlock> block(String name,
            Function<BlockBehaviour.Properties, HookahBlock> factory) {
        return BLOCKS.register(name, () -> factory.apply(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_GREEN).strength(0.8F).sound(SoundType.COPPER).noOcclusion()
                .pushReaction(PushReaction.DESTROY)));
    }

    private static RegistryObject<Item> item(String name, Supplier<HookahBlock> block) {
        return ITEMS.register(name, () -> new HookahItem(block.get(), new Item.Properties().stacksTo(16)));
    }

    /** Le tabac à chicha à rendre quand on vide une chicha. */
    public static Optional<Item> tobaccoItem() {
        return Optional.ofNullable(ForgeRegistries.ITEMS.containsKey(TOBACCO_ID)
                ? ForgeRegistries.ITEMS.getValue(TOBACCO_ID) : null);
    }

    public static List<Supplier<Item>> tabItems() {
        return List.of(SINGLE_ITEM::get, DOUBLE_ITEM::get, GRAND_ITEM::get);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
    }
}
