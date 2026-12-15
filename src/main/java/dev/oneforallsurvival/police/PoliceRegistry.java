package dev.oneforallsurvival.police;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.police.alarm.AlarmTransmitterBlock;
import dev.oneforallsurvival.police.alarm.AlarmTransmitterBlockEntity;
import dev.oneforallsurvival.police.alert.RoleAlerts;
import dev.oneforallsurvival.police.alert.WhistleItem;
import dev.oneforallsurvival.police.cell.CellDoorBlock;
import dev.oneforallsurvival.police.cell.CellProtection;
import dev.oneforallsurvival.police.cell.CellService;
import dev.oneforallsurvival.police.evidence.BloodSampleItem;
import dev.oneforallsurvival.police.evidence.SwabItem;
import dev.oneforallsurvival.police.evidence.SwabService;
import dev.oneforallsurvival.police.evidence.UvLampItem;
import dev.oneforallsurvival.police.evidence.UvLampService;
import dev.oneforallsurvival.police.lock.ForcedSignal;
import dev.oneforallsurvival.police.lock.KeyCopyRecipe;
import dev.oneforallsurvival.police.lock.LockpickItem;
import dev.oneforallsurvival.police.lock.LockpickService;
import dev.oneforallsurvival.police.lock.Locks;
import dev.oneforallsurvival.police.poster.PosterItem;
import dev.oneforallsurvival.police.recorder.PassageRecorderBlock;
import dev.oneforallsurvival.police.recorder.PassageRecorderBlockEntity;
import dev.oneforallsurvival.police.poster.PosterService;
import dev.oneforallsurvival.police.poster.WantedPosterBlock;
import dev.oneforallsurvival.police.poster.WantedPosterBlockEntity;
import dev.oneforallsurvival.police.tape.TapeItem;
import dev.oneforallsurvival.police.tape.TapeService;
import dev.oneforallsurvival.police.warrant.WarrantItem;
import dev.oneforallsurvival.police.warrant.Warrants;
import dev.oneforallsurvival.police.lock.LockItem;
import dev.oneforallsurvival.police.lock.LockProtection;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import dev.oneforallsurvival.economy.MoneyStorageRules;
import java.util.List;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Inscriptions du paquet du policier : le matériel (menottes, clé, matraque, taser, sac de preuves,
 * carnet de contraventions) et les commandes.
 * Il se fabrique à l'établi de policier (tag {@code oneforallsurvival:bench/police}), sauf le taser, fait
 * d'électronique et de fer à l'établi d'ingénieur.
 */
public final class PoliceRegistry {

    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);

    public static final RegistryObject<Item> HANDCUFFS =
            ITEMS.register("handcuffs", () -> new HandcuffsItem(new Item.Properties().stacksTo(16)));

    /** La clé ouvre toutes les menottes, dans toutes les mains. */
    public static final RegistryObject<Item> HANDCUFFS_KEY =
            ITEMS.register("handcuffs_key", () -> new HandcuffKeyItem(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<Item> POLICE_BATON =
            ITEMS.register("police_baton", () -> new BatonItem(new Item.Properties().stacksTo(1)));

    /** Le sac de preuves vide ; scellé, il devient un objet à part qui ne s'empile pas. */
    public static final RegistryObject<Item> EVIDENCE_BAG =
            ITEMS.register("evidence_bag", () -> new EvidenceBagItem(new Item.Properties().stacksTo(16)));

    /** Le taser bricolé : une batterie, un tir à courte portée qui étourdit ({@link TaserItem}). */
    public static final RegistryObject<Item> TASER =
            ITEMS.register("taser", () -> new TaserItem(new Item.Properties().stacksTo(1)));

    /** Le carnet de contraventions ({@link FineService}). */
    public static final RegistryObject<Item> FINE_BOOK =
            ITEMS.register("fine_book", () -> new FineBookItem(new Item.Properties().stacksTo(1)));

    /** La serrure, posée sur une porte, une trappe, un portillon, un coffre ou un tonneau ({@link LockProtection}). */
    public static final RegistryObject<Item> LOCK = ITEMS.register("lock",
            () -> new LockItem(new Item.Properties().stacksTo(16), "tooltip.oneforallsurvival.lock.use"));

    public static final RegistryObject<Item> KEY = ITEMS.register("key",
            () -> new LockItem(new Item.Properties().stacksTo(16), "tooltip.oneforallsurvival.key.use"));

    /** Le crochet du cambrioleur : la police ne le vend pas, il se fait sur la table ({@link LockpickItem}). */
    public static final RegistryObject<Item> LOCKPICK = ITEMS.register("lockpick",
            () -> new LockpickItem(new Item.Properties().stacksTo(16)));

    /** Le papier d'un mandat de perquisition ({@link dev.oneforallsurvival.police.warrant.Warrants}). */
    public static final RegistryObject<Item> WARRANT = ITEMS.register("warrant",
            () -> new WarrantItem(new Item.Properties().stacksTo(1)));

    /** Le rouleau de bande de scène de crime ({@link dev.oneforallsurvival.police.tape.TapeService}). */
    public static final RegistryObject<Item> CRIME_TAPE = ITEMS.register("crime_tape",
            () -> new TapeItem(new Item.Properties().stacksTo(16)));

    /** Le sifflet : un coup donne l'alerte avec repère aux policiers connectés ({@link WhistleItem}). */
    public static final RegistryObject<Item> WHISTLE = ITEMS.register("whistle",
            () -> new WhistleItem(new Item.Properties().stacksTo(1)));

    /** La lampe UV : batterie FE, révèle les taches de sang à son porteur ({@link UvLampService}). */
    public static final RegistryObject<Item> UV_LAMP = ITEMS.register("uv_lamp",
            () -> new UvLampItem(new Item.Properties().stacksTo(1)));

    /** L'écouvillon, consommé par un prélèvement ({@link SwabService}). */
    public static final RegistryObject<Item> SWAB = ITEMS.register("swab",
            () -> new SwabItem(new Item.Properties().stacksTo(16)));

    /** L'échantillon de sang : l'heure approximative des faits, jamais un nom. */
    public static final RegistryObject<Item> BLOOD_SAMPLE = ITEMS.register("blood_sample",
            () -> new BloodSampleItem(new Item.Properties().stacksTo(16)));

    private static final DeferredRegister<RecipeSerializer<?>> RECIPES =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, OneForAllSurvival.MODID);

    public static final RegistryObject<RecipeSerializer<KeyCopyRecipe>> KEY_COPY =
            RECIPES.register("key_copy", () -> new SimpleCraftingRecipeSerializer<>(KeyCopyRecipe::new));

    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, OneForAllSurvival.MODID);

    /** La porte de cellule : comme une porte de fer, que la redstone n'ouvre pas et qu'un piston ne déplace pas. */
    public static final RegistryObject<Block> CELL_DOOR = BLOCKS.register("cell_door", () -> new CellDoorBlock(
            BlockBehaviour.Properties.copy(Blocks.IRON_DOOR).pushReaction(PushReaction.BLOCK)));

    public static final RegistryObject<Item> CELL_DOOR_ITEM =
            ITEMS.register("cell_door", () -> new DoubleHighBlockItem(CELL_DOOR.get(), new Item.Properties()));

    /** L'affiche d'un avis de recherche ({@link dev.oneforallsurvival.police.poster.PosterService}). */
    public static final RegistryObject<Block> WANTED_POSTER = BLOCKS.register("wanted_poster",
            () -> new WantedPosterBlock(BlockBehaviour.Properties.of().strength(0.3F).noOcclusion()
                    .sound(SoundType.WOOD).pushReaction(PushReaction.DESTROY)));

    public static final RegistryObject<Item> WANTED_POSTER_ITEM = ITEMS.register("wanted_poster",
            () -> new PosterItem(WANTED_POSTER.get(), new Item.Properties()));

    /** Le transmetteur d'alarme : machine électrique sans usure, alerte les policiers sous courant ({@link AlarmTransmitterBlock}). */
    public static final RegistryObject<Block> ALARM_TRANSMITTER = BLOCKS.register("alarm_transmitter",
            () -> new AlarmTransmitterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops()));

    public static final RegistryObject<Item> ALARM_TRANSMITTER_ITEM = ITEMS.register("alarm_transmitter",
            () -> new BlockItem(ALARM_TRANSMITTER.get(), new Item.Properties()));

    /** L'enregistreur de passage : machine électrique qui note qui entre dans sa zone ({@link PassageRecorderBlock}). */
    public static final RegistryObject<Block> PASSAGE_RECORDER = BLOCKS.register("passage_recorder",
            () -> new PassageRecorderBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops()));

    public static final RegistryObject<Item> PASSAGE_RECORDER_ITEM = ITEMS.register("passage_recorder",
            () -> new BlockItem(PASSAGE_RECORDER.get(), new Item.Properties()));

    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, OneForAllSurvival.MODID);

    public static final RegistryObject<BlockEntityType<WantedPosterBlockEntity>> WANTED_POSTER_BE =
            BLOCK_ENTITIES.register("wanted_poster", () -> BlockEntityType.Builder
                    .of(WantedPosterBlockEntity::new, WANTED_POSTER.get()).build(null));

    public static final RegistryObject<BlockEntityType<AlarmTransmitterBlockEntity>> ALARM_TRANSMITTER_BE =
            BLOCK_ENTITIES.register("alarm_transmitter", () -> BlockEntityType.Builder
                    .of(AlarmTransmitterBlockEntity::new, ALARM_TRANSMITTER.get()).build(null));

    public static final RegistryObject<BlockEntityType<PassageRecorderBlockEntity>> PASSAGE_RECORDER_BE =
            BLOCK_ENTITIES.register("passage_recorder", () -> BlockEntityType.Builder
                    .of(PassageRecorderBlockEntity::new, PASSAGE_RECORDER.get()).build(null));

    private static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, OneForAllSurvival.MODID);

    /** « Étourdi » : posé par la matraque, retiré par le temps ou par le mod seulement ({@link PoliceRestraints}). */
    public static final RegistryObject<MobEffect> STUNNED = EFFECTS.register("stunned", StunEffect::new);

    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, OneForAllSurvival.MODID);

    /** La fouille : une copie en lecture seule de l'inventaire d'un menotté. */
    public static final RegistryObject<MenuType<SearchMenu>> SEARCH_MENU = MENUS.register("police_search",
            () -> IForgeMenuType.create((id, inventory, buf) -> SearchMenu.client(id, inventory)));

    private PoliceRegistry() {}

    /** Les objets que l'onglet créatif affiche, dans l'ordre. */
    public static List<RegistryObject<? extends Item>> tabItems() {
        return List.of(HANDCUFFS, HANDCUFFS_KEY, POLICE_BATON, TASER, EVIDENCE_BAG, FINE_BOOK, CELL_DOOR_ITEM, LOCK, KEY, LOCKPICK, CRIME_TAPE,
                WANTED_POSTER_ITEM, WHISTLE, ALARM_TRANSMITTER_ITEM, PASSAGE_RECORDER_ITEM, UV_LAMP, SWAB, BLOOD_SAMPLE);
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        ITEMS.register(modEventBus);
        EFFECTS.register(modEventBus);
        MENUS.register(modEventBus);
        RECIPES.register(modEventBus);
        // La copie montre les pièces du fouillé : rien n'y entre, le balayage de l'économie n'a rien à y signaler.
        modEventBus.addListener((FMLCommonSetupEvent event) ->
                event.enqueueWork(() -> MoneyStorageRules.register(SEARCH_MENU.get())));
        IEventBus forge = MinecraftForge.EVENT_BUS;
        forge.addListener(PoliceCommands::onRegisterCommands);
        forge.addListener(UvLampService::onPlayerTick);
        forge.addListener(PoliceRestraints::onServerTick);
        forge.addListener(PoliceRestraints::onLoggedOut);
        forge.addListener(RestraintService::onServerTick);
        forge.addListener(RestraintService::onLoggedIn);
        forge.addListener(RestraintService::onLoggedOut);
        // En dernier : un coup mortel qui met à terre est annulé avant d'arriver ici, les menottes tombent alors par la règle à terre.
        forge.addListener(EventPriority.LOWEST, RestraintService::onDeath);
        forge.addListener(RestraintService::onServerStopped);
        forge.addListener(EscortService::onServerTick);
        forge.addListener(EscortService::onLoggedOut);
        forge.addListener(EventPriority.LOWEST, EscortService::onDeath);
        forge.addListener(PoliceRestraints::onRightClickItem);
        forge.addListener(PoliceRestraints::onRightClickBlock);
        // Avant les autres : accroupi, main vide, sur un joueur propose sinon un échange.
        forge.addListener(EventPriority.HIGH, SearchService::onEntityInteract);
        forge.addListener(PoliceRestraints::onEntityInteract);
        forge.addListener(PoliceRestraints::onEntityInteractSpecific);
        forge.addListener(PoliceRestraints::onLeftClickBlock);
        forge.addListener(PoliceRestraints::onAttackEntity);
        // Après la règle des contraintes : un étourdi ou un menotté, dont le coup est annulé, ne frappe pas à la matraque.
        forge.addListener(EventPriority.LOW, BatonItem::onAttackEntity);
        forge.addListener(BatonItem::onLoggedOut);
        // Après la règle des contraintes aussi : un étourdi ou un menotté ne scelle ni ne descelle rien.
        forge.addListener(EventPriority.LOW, EvidenceBagItem::onRightClickItem);
        forge.addListener(PoliceRestraints::onBlockBreak);
        forge.addListener(CellDoorBlock::onBreak);
        forge.addListener(TaserItem::onKnockBack);
        forge.addListener(CellService::onServerTick);
        forge.addListener(CellService::onLoggedIn);
        forge.addListener(CellService::onLoggedOut);
        forge.addListener(EventPriority.LOWEST, CellService::onDeath);
        forge.addListener(CellService::onServerStopped);
        forge.addListener(CellProtection::onBreak);
        forge.addListener(CellProtection::onDetonate);
        forge.addListener(CellProtection::onEnderPearl);
        forge.addListener(CellProtection::onChorusFruit);
        forge.addListener(CellProtection::onMount);
        forge.addListener(CellProtection::onPlace);
        forge.addListener(CellProtection::onRightClickBlock);
        forge.addListener(CellProtection::onRightClickItem);
        forge.addListener(PoliceRestraints::onBlockPlace);
        // Après les contraintes et la cellule : un geste déjà refusé ne pose ni n'ouvre rien.
        forge.addListener(EventPriority.LOW, LockProtection::onRightClickBlock);
        forge.addListener(EventPriority.LOW, LockProtection::onBreak);
        forge.addListener(LockProtection::onBreakSpeed);
        forge.addListener(EventPriority.LOW, LockProtection::onPlace);
        forge.addListener(LockProtection::onPiston);
        forge.addListener(dev.oneforallsurvival.police.lock.LockSync::onWatch);
        forge.addListener(LockpickService::onLoggedOut);
        forge.addListener(LockpickService::onServerStopped);
        forge.addListener(ForcedSignal::onServerTick);
        forge.addListener(Warrants::onLoggedIn);
        forge.addListener(Warrants::onServerTick);
        Locks.useWarrant(Warrants::coversLock);
        forge.addListener(TapeService::onPlayerTick);
        forge.addListener(TapeService::onLoggedIn);
        forge.addListener(TapeService::onChangedDimension);
        forge.addListener(TapeService::onRespawn);
        forge.addListener(TapeService::onLoggedOut);
        forge.addListener(PosterService::onServerStopped);
        forge.addListener(LockProtection::onDetonate);
        forge.addListener(LockProtection::onLivingDestroy);
        forge.addListener(PoliceRestraints::onUseItemStart);
        forge.addListener(PoliceRestraints::onSwapHands);
        forge.addListener(RoleAlerts::onServerTick);
        forge.addListener(RoleAlerts::onLoggedIn);
        forge.addListener(RoleAlerts::onLoggedOut);
        forge.addListener(RoleAlerts::onChangedDimension);
        forge.addListener(RoleAlerts::onServerStopped);
        forge.addListener(WhistleItem::onLoggedOut);
        forge.addListener(PoliceRestraints::onItemToss);
        forge.addListener(EventPriority.HIGHEST, PoliceRestraints::onEffectRemove);
    }
}
