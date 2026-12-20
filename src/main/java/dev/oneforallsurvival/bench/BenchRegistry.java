package dev.oneforallsurvival.bench;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.fence.FenceRegistry;
import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.grid.GridRegistry;
import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.explore.ExploreRegistry;
import dev.oneforallsurvival.light.LightRegistry;
import dev.oneforallsurvival.machine.ElectricMachineBlock;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.repair.RepairRegistry;
import dev.oneforallsurvival.salvage.SalvageRegistry;
import dev.oneforallsurvival.town.TownRegistry;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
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

/** Ce que les établis de métier enregistrent : bloc, objet, block entity et menu par métier, stock et onglet créatif. */
public final class BenchRegistry {

    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, OneForAllSurvival.MODID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, OneForAllSurvival.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, OneForAllSurvival.MODID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, OneForAllSurvival.MODID);

    /** Un bloc, son objet, son block entity et son menu : ce que chaque métier enregistre pour son établi. */
    private record Bench(RegistryObject<Block> block, RegistryObject<Item> item,
            RegistryObject<BlockEntityType<JobBenchBlockEntity>> blockEntity,
            RegistryObject<MenuType<BenchMenu>> menu) {}

    private static final Map<BenchKind, Bench> BENCHES = new EnumMap<>(BenchKind.class);

    static {
        for (BenchKind kind : BenchKind.values()) {
            BENCHES.put(kind, bench(kind));
        }
    }

    public static final RegistryObject<Block> ENGINEER_BENCH = BENCHES.get(BenchKind.ENGINEER).block();
    public static final RegistryObject<Item> ENGINEER_BENCH_ITEM = BENCHES.get(BenchKind.ENGINEER).item();
    public static final RegistryObject<BlockEntityType<JobBenchBlockEntity>> ENGINEER_BENCH_BE =
            BENCHES.get(BenchKind.ENGINEER).blockEntity();
    public static final RegistryObject<MenuType<BenchMenu>> ENGINEER_BENCH_MENU =
            BENCHES.get(BenchKind.ENGINEER).menu();

    private static Bench bench(BenchKind kind) {
        String name = kind.blockId().getPath();
        RegistryObject<Block> block = BLOCKS.register(name, () -> new JobBenchBlock(properties(kind), kind));
        RegistryObject<Item> item = ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
        RegistryObject<BlockEntityType<JobBenchBlockEntity>> blockEntity = BLOCK_ENTITIES.register(name,
                () -> BlockEntityType.Builder
                        .of((pos, state) -> new JobBenchBlockEntity(kind, pos, state), block.get()).build(null));
        RegistryObject<MenuType<BenchMenu>> menu = MENUS.register(name, () -> IForgeMenuType.create(
                (id, inventory, buf) -> new BenchMenu(id, inventory, buf.readBlockPos(), kind)));
        return new Bench(block, item, blockEntity, menu);
    }

    private static BlockBehaviour.Properties properties(BenchKind kind) {
        BlockBehaviour.Properties base = BlockBehaviour.Properties.of().strength(2.5F).noOcclusion()
                // Seule la lampe allumée éclaire : une machine au travail se voit de nuit.
                .lightLevel(state -> state.getValue(ElectricMachineBlock.STATE) == MachineState.RUNNING ? 10 : 0);
        return switch (kind) {
            case ENGINEER, POLICE, FARMER -> base.mapColor(MapColor.WOOD).sound(SoundType.WOOD);
            case DOCTOR -> base.mapColor(MapColor.SNOW).sound(SoundType.METAL);
        };
    }

    /** Le bloc de l'établi de ce métier. */
    public static Block block(BenchKind kind) {
        return BENCHES.get(kind).block().get();
    }

    /** L'objet de l'établi de ce métier. */
    public static Item item(BenchKind kind) {
        return BENCHES.get(kind).item().get();
    }

    static BlockEntityType<JobBenchBlockEntity> blockEntityType(BenchKind kind) {
        return BENCHES.get(kind).blockEntity().get();
    }

    /** Le menu de l'établi de ce métier. */
    public static MenuType<BenchMenu> menu(BenchKind kind) {
        return BENCHES.get(kind).menu().get();
    }

    public static final RegistryObject<MenuType<BenchStockMenu>> BENCH_STOCK_MENU =
            MENUS.register("bench_stock", () -> IForgeMenuType.create(BenchStockMenu::fromNetwork));

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + OneForAllSurvival.MODID))
                    .icon(() -> new ItemStack(ENGINEER_BENCH_ITEM.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(ENGINEER_BENCH_ITEM.get());
                        output.accept(item(BenchKind.DOCTOR));
                        output.accept(item(BenchKind.POLICE));
                        output.accept(item(BenchKind.FARMER));
                        RepairRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        SalvageRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        FoodRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        GridRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        FenceRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        TownRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        LightRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        ExploreRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        EconomyRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        dev.oneforallsurvival.casino.CasinoRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        dev.oneforallsurvival.phone.PhoneRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        dev.oneforallsurvival.identity.IdentityRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        dev.oneforallsurvival.medical.MedicalRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        dev.oneforallsurvival.police.PoliceRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        dev.oneforallsurvival.hospital.HospitalRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        dev.oneforallsurvival.farm.FarmRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        dev.oneforallsurvival.farm.greenhouse.GreenhouseRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        dev.oneforallsurvival.farm.cellar.CellarRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        dev.oneforallsurvival.substance.SubstanceRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        dev.oneforallsurvival.smoking.hookah.HookahRegistry.tabItems().forEach(item -> output.accept(item.get()));
                        dev.oneforallsurvival.mine.MineRegistry.tabItems().forEach(item -> output.accept(item.get()));
                    })
                    .build());

    private BenchRegistry() {}

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        MENUS.register(modEventBus);
        TABS.register(modEventBus);
    }
}
