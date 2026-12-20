package dev.oneforallsurvival.mine;

import dev.oneforallsurvival.OneForAllSurvival;
import java.util.List;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Ce que la mine enregistre : le portail (bloc et objet, sans recette : donné par l'équipe, onglet créatif du mod). */
public final class MineRegistry {

    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, OneForAllSurvival.MODID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);

    /** Incassable en survie (dureté -1) ; sans collision : on le traverse. */
    public static final RegistryObject<Block> PORTAL = BLOCKS.register("mine_portal",
            () -> new MinePortalBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE)
                    .strength(-1.0F, 3600000.0F).sound(SoundType.AMETHYST).lightLevel(state -> 11)
                    .noCollission().noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK)
                    .isViewBlocking((s, g, p) -> false).isSuffocating((s, g, p) -> false)));
    public static final RegistryObject<Item> PORTAL_ITEM = ITEMS.register("mine_portal",
            () -> new BlockItem(PORTAL.get(), new Item.Properties()));

    private MineRegistry() {}

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
    }

    public static List<RegistryObject<? extends Item>> tabItems() {
        return List.of(PORTAL_ITEM);
    }
}
