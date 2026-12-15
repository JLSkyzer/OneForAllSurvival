package dev.oneforallsurvival.farm.greenhouse;

import dev.oneforallsurvival.OneForAllSurvival;
import java.util.List;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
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

/** Ce que le lot D de l'agriculteur enregistre : le contrôleur de serre (bloc, entité, menu, objet). */
public final class GreenhouseRegistry {

    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, OneForAllSurvival.MODID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, OneForAllSurvival.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, OneForAllSurvival.MODID);

    public static final RegistryObject<Block> CONTROLLER = BLOCKS.register("greenhouse_controller",
            () -> new GreenhouseControllerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN)
                    .strength(3.0F).sound(SoundType.METAL).requiresCorrectToolForDrops()));
    public static final RegistryObject<Item> CONTROLLER_ITEM = ITEMS.register("greenhouse_controller",
            () -> new BlockItem(CONTROLLER.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<GreenhouseControllerBlockEntity>> CONTROLLER_BE =
            BLOCK_ENTITIES.register("greenhouse_controller", () -> BlockEntityType.Builder
                    .of(GreenhouseControllerBlockEntity::new, CONTROLLER.get()).build(null));
    public static final RegistryObject<MenuType<GreenhouseControllerMenu>> CONTROLLER_MENU =
            MENUS.register("greenhouse_controller", () -> IForgeMenuType.create(GreenhouseControllerMenu::fromNetwork));

    private GreenhouseRegistry() {}

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        MENUS.register(modEventBus);
    }

    public static List<RegistryObject<Item>> tabItems() {
        return List.of(CONTROLLER_ITEM);
    }
}
