package dev.oneforallsurvival.hospital;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.hospital.surgery.OperationService;
import dev.oneforallsurvival.hospital.surgery.OperationTypes;
import dev.oneforallsurvival.hospital.lying.AnesthetisedEffect;
import dev.oneforallsurvival.hospital.lying.HospitalEffects;
import dev.oneforallsurvival.hospital.lying.LyingEffect;
import dev.oneforallsurvival.hospital.lying.LyingService;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyRegistry;
import dev.oneforallsurvival.hospital.power.CabinetBlock;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.station.CentrifugeRecipes;
import dev.oneforallsurvival.hospital.station.CentrifugeService;
import dev.oneforallsurvival.hospital.station.StationCatalog;
import dev.oneforallsurvival.hospital.station.StationEvents;
import dev.oneforallsurvival.hospital.station.StationMenu;
import dev.oneforallsurvival.hospital.sterile.AutoclaveBlock;
import dev.oneforallsurvival.hospital.sterile.AutoclaveBlockEntity;
import dev.oneforallsurvival.hospital.sterile.AutoclaveMenu;
import dev.oneforallsurvival.hospital.xray.ClicheFrameEntity;
import dev.oneforallsurvival.hospital.xray.ClicheItem;
import dev.oneforallsurvival.hospital.xray.ClicheService;
import dev.oneforallsurvival.hospital.xray.XrayService;
import java.util.ArrayList;
import dev.oneforallsurvival.hospital.ward.WardEffect;
import dev.oneforallsurvival.hospital.ward.WardEvents;
import java.util.List;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Inscriptions de l'hôpital alimenté (lot M5) : le coffret électrique médical aujourd'hui, puis les stations, le
 * cliché, l'autoclave, les effets et les menus des tâches suivantes (qui s'ajoutent ici).
 */
public final class HospitalRegistry {

    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, OneForAllSurvival.MODID);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, OneForAllSurvival.MODID);

    /** Le coffret électrique médical : alimente, dans son rayon, les blocs d'Hospitals du tag {@code powered_medical}. */
    public static final RegistryObject<Block> CABINET = BLOCKS.register("medical_cabinet",
            () -> new CabinetBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.0F).sound(SoundType.METAL).requiresCorrectToolForDrops()));
    public static final RegistryObject<Item> CABINET_ITEM = ITEMS.register("medical_cabinet",
            () -> new BlockItem(CABINET.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<CabinetBlockEntity>> CABINET_BE =
            BLOCK_ENTITIES.register("medical_cabinet", () -> BlockEntityType.Builder
                    .of(CabinetBlockEntity::new, CABINET.get()).build(null));

    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, OneForAllSurvival.MODID);

    /** L'autoclave (tâche 7) : rend stériles les instruments sales. Libre à tous ; sa recette est celle de l'établi d'ingénieur. */
    public static final RegistryObject<Block> AUTOCLAVE = BLOCKS.register("autoclave",
            () -> new AutoclaveBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion()));
    public static final RegistryObject<Item> AUTOCLAVE_ITEM = ITEMS.register("autoclave",
            () -> new BlockItem(AUTOCLAVE.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<AutoclaveBlockEntity>> AUTOCLAVE_BE =
            BLOCK_ENTITIES.register("autoclave", () -> BlockEntityType.Builder
                    .of(AutoclaveBlockEntity::new, AUTOCLAVE.get()).build(null));
    public static final RegistryObject<MenuType<AutoclaveMenu>> AUTOCLAVE_MENU =
            MENUS.register("autoclave", () -> IForgeMenuType.create(AutoclaveMenu::fromNetwork));

    /** Le menu à quatre cases de la centrifugeuse (réfrigérée comprise) et du purificateur (tâche 8). */
    public static final RegistryObject<MenuType<StationMenu>> STATION_MENU =
            MENUS.register("station", () -> IForgeMenuType.create(StationMenu::fromNetwork));

    /** Le cliché d'une radiographie : un par pose, pile de 1, il garde ce qu'il montre (tâche 4). Hors de l'onglet créatif. */
    public static final RegistryObject<Item> CLICHE = ITEMS.register("cliche",
            () -> new ClicheItem(new Item.Properties().stacksTo(1)));

    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, OneForAllSurvival.MODID);

    /**
     * Le cadre du cliché sur un négatoscope vide (tâche 5) : une entité accrochée, suivie de loin (10 chunks, comme un
     * tableau), mise à jour par ses données synchronisées plutôt que par son déplacement (jamais).
     */
    public static final RegistryObject<EntityType<ClicheFrameEntity>> CLICHE_FRAME = ENTITIES.register("cliche_frame",
            () -> EntityType.Builder.<ClicheFrameEntity>of(ClicheFrameEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(10).updateInterval(Integer.MAX_VALUE)
                    .build(OneForAllSurvival.MODID + ":cliche_frame"));

    private static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, OneForAllSurvival.MODID);

    /** « Allongé » : la vue de l'état posé par {@link LyingService} (table d'opération, puis lit au lot M6). */
    public static final RegistryObject<MobEffect> LYING = EFFECTS.register("lying", LyingEffect::new);
    /** « Anesthésié » : posé par l'opération (tâche 9) ; le patient ne se relève pas sous son effet. */
    public static final RegistryObject<MobEffect> ANAESTHETISED = EFFECTS.register("anesthetised", AnesthetisedEffect::new);

    /** « Sous surveillance » : un moniteur alimenté accélère le repos au lit (lot M6). */
    public static final RegistryObject<MobEffect> MONITORED = EFFECTS.register("monitored", WardEffect::new);
    /** « Sous perfusion » : une perfusion coule près du lit (lot M6). */
    public static final RegistryObject<MobEffect> PERFUSED = EFFECTS.register("perfused", WardEffect::new);

    private HospitalRegistry() {}

    /** Les objets que l'onglet créatif affiche, dans l'ordre. */
    public static List<RegistryObject<? extends Item>> tabItems() {
        List<RegistryObject<? extends Item>> items = new ArrayList<>(List.of(CABINET_ITEM, AUTOCLAVE_ITEM));
        items.addAll(PharmacyRegistry.tabItems());
        return List.copyOf(items);
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        MENUS.register(modEventBus);
        EFFECTS.register(modEventBus);
        ENTITIES.register(modEventBus);
        IEventBus forge = MinecraftForge.EVENT_BUS;
        forge.addListener(PoweredRooms::onBlockPlaced);
        forge.addListener(PoweredRooms::onBlockBroken);
        forge.addListener(PoweredRooms::onExplosion);
        forge.addListener(StationCatalog::onAddReloadListener);
        forge.addListener(StationCatalog::onDatapackSync);
        forge.addListener(CentrifugeRecipes::onAddReloadListener);
        forge.addListener(EventPriority.HIGH, StationEvents::onRightClickBlock);
        // Allongé (tâche 3) : le geste de la table, l'état, ses gestes coupés.
        LyingService.bindTable();
        forge.addListener(EventPriority.HIGHEST, HospitalEffects::onEffectRemove);
        forge.addListener(LyingService::onServerTick);
        forge.addListener(LyingService::onLoggedIn);
        forge.addListener(LyingService::onLoggedOut);
        forge.addListener(LyingService::onStartTracking);
        forge.addListener(LyingService::onLivingDeath);
        forge.addListener(LyingService::onRightClickItem);
        forge.addListener(LyingService::onRightClickBlock);
        forge.addListener(LyingService::onEntityInteract);
        forge.addListener(LyingService::onEntityInteractSpecific);
        forge.addListener(LyingService::onLeftClickBlock);
        forge.addListener(LyingService::onAttackEntity);
        forge.addListener(LyingService::onBlockBreak);
        forge.addListener(LyingService::onBlockPlace);
        forge.addListener(LyingService::onUseItemStart);
        forge.addListener(LyingService::onBreakSpeed);
        forge.addListener(LyingService::onSwapHands);
        forge.addListener(LyingService::onItemToss);
        // Radiographie (tâche 4) : le geste de la machine et le déroulé de la pose.
        XrayService.bindMachine();
        ClicheService.bindLightBox();
        forge.addListener(XrayService::onServerTick);
        // Centrifugeuse et purificateur (tâche 8) : le geste, le menu ; le temps est celui du coffret.
        CentrifugeService.bind();
        // Pharmacie (lot M6) : balance, isolateur, gélules, flacons.
        PharmacyRegistry.register(modEventBus);
        // Opérations (tâche 9) : la machine d'anesthésie, les instruments (avant les stations), le temps et les réveils.
        OperationService.bindMachine();
        forge.addListener(OperationTypes::onAddReloadListener);
        forge.addListener(EventPriority.HIGHEST, OperationService::onRightClickBlock);
        forge.addListener(EventPriority.HIGHEST, OperationService::onRightClickItem);
        forge.addListener(EventPriority.HIGHEST, OperationService::onEntityInteract);
        forge.addListener(OperationService::onServerTick);
        forge.addListener(OperationService::onLoggedIn);
        forge.addListener(OperationService::onServerStopped);
        // Salle (lot M6) : le lit, les moniteurs, la perfusion. Après les écouteurs de « Allongé ».
        WardEvents.register();
    }
}
