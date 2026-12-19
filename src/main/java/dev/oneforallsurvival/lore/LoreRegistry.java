package dev.oneforallsurvival.lore;

import dev.oneforallsurvival.OneForAllSurvival;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Ce que le lore enregistre : le document posé (bloc, entité, objet) et l'onglet créatif « Lore » du staff. */
public final class LoreRegistry {

    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, OneForAllSurvival.MODID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, OneForAllSurvival.MODID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, OneForAllSurvival.MODID);

    public static final RegistryObject<Block> DOCUMENT = BLOCKS.register("lore_document",
            () -> new LoreDocumentBlock(LoreBlocks.staffProperties(MapColor.COLOR_BROWN, SoundType.WOOL)));
    public static final RegistryObject<Item> DOCUMENT_ITEM = ITEMS.register("lore_document",
            () -> new LoreDocumentItem(DOCUMENT.get(), new Item.Properties().stacksTo(64)));
    public static final RegistryObject<BlockEntityType<LoreDocumentBlockEntity>> DOCUMENT_BE =
            BLOCK_ENTITIES.register("lore_document", () -> BlockEntityType.Builder
                    .of(LoreDocumentBlockEntity::new, DOCUMENT.get()).build(null));

    /** L'onglet du staff : les documents du catalogue, dans l'ordre du manifeste (rien pour qui n'a pas les droits). */
    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("lore",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + OneForAllSurvival.MODID + ".lore"))
                    .icon(() -> LoreCatalog.get().all().isEmpty() ? new ItemStack(DOCUMENT_ITEM.get())
                            : LoreDocumentItem.stackFor(LoreCatalog.get().all().get(0)))
                    .displayItems((parameters, output) -> {
                        if (parameters.hasPermissions()) {
                            LoreCatalog.get().all().forEach(d -> output.accept(LoreDocumentItem.stackFor(d)));
                        }
                    })
                    .build());

    private LoreRegistry() {}

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        TABS.register(modEventBus);
    }
}
