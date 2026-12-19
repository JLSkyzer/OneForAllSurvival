package dev.oneforallsurvival.lore;

import dev.oneforallsurvival.OneForAllSurvival;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Ce que le lore enregistre : UN bloc et UN objet par document du catalogue (en boucle, dans l'ordre du manifeste :
 * {@code lore_mat_001}...) et l'onglet créatif « Lore », qui montre les documents à tout joueur en créatif.
 */
public final class LoreRegistry {

    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, OneForAllSurvival.MODID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, OneForAllSurvival.MODID);

    /** Un document enregistré : son bloc posé et son objet. */
    public record Entry(LoreDocument document, RegistryObject<Block> block, RegistryObject<Item> item) {}

    private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();

    static {
        for (LoreDocument d : LoreCatalog.get().all()) {
            RegistryObject<Block> bloc = BLOCKS.register(d.registryName(), () -> new LoreDocumentBlock(
                    LoreBlocks.staffProperties(MapColor.COLOR_BROWN, SoundType.WOOL), d));
            RegistryObject<Item> objet = ITEMS.register(d.registryName(),
                    () -> new LoreDocumentItem((LoreDocumentBlock) bloc.get(), new Item.Properties().stacksTo(16)));
            ENTRIES.put(d.id(), new Entry(d, bloc, objet));
        }
    }

    /** L'onglet : les documents du catalogue dans l'ordre du manifeste, pour tout joueur en créatif. */
    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("lore",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + OneForAllSurvival.MODID + ".lore"))
                    .icon(() -> new ItemStack(ENTRIES.values().iterator().next().item().get()))
                    .displayItems((parameters, output) -> ENTRIES.values().forEach(e -> output.accept(e.item().get())))
                    .build());

    private LoreRegistry() {}

    /** Les documents enregistrés, dans l'ordre du manifeste. */
    public static Map<String, Entry> entries() {
        return Collections.unmodifiableMap(ENTRIES);
    }

    /** L'entrée du document {@code id} ({@code null} si le catalogue ne le connaît pas). */
    public static Entry entry(String id) {
        return ENTRIES.get(id);
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        TABS.register(modEventBus);
    }
}
