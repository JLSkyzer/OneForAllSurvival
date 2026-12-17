package dev.oneforallsurvival.casino;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.casino.blackjack.BlackjackMenu;
import dev.oneforallsurvival.casino.blackjack.BlackjackTableBlock;
import dev.oneforallsurvival.casino.blackjack.BlackjackTableItem;
import dev.oneforallsurvival.casino.blackjack.BlackjackTablePartBlock;
import dev.oneforallsurvival.casino.dice.DiceMenu;
import dev.oneforallsurvival.casino.dice.DiceTableBlock;
import dev.oneforallsurvival.casino.dice.DiceTableItem;
import dev.oneforallsurvival.casino.dice.DiceTablePartBlock;
import dev.oneforallsurvival.casino.roulette.RouletteMenu;
import dev.oneforallsurvival.casino.roulette.RouletteTableBlock;
import dev.oneforallsurvival.casino.roulette.RouletteTableItem;
import dev.oneforallsurvival.casino.roulette.RouletteTablePartBlock;
import dev.oneforallsurvival.casino.slots.SlotMachineBlock;
import dev.oneforallsurvival.casino.slots.SlotMachineItem;
import dev.oneforallsurvival.casino.slots.SlotMachinePartBlock;
import dev.oneforallsurvival.casino.slots.SlotMenu;
import dev.oneforallsurvival.economy.MoneyStorageRules;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import dev.oneforallsurvival.casino.roulette.RouletteTableBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Ce que le casino enregistre : trois jetons, le coffre, le PNJ, la table de roulette et les écrans. */
public final class CasinoRegistry {

    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);
    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, OneForAllSurvival.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, OneForAllSurvival.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, OneForAllSurvival.MODID);
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, OneForAllSurvival.MODID);

    private static final Map<ChipValue, RegistryObject<Item>> CHIPS = new EnumMap<>(ChipValue.class);

    static {
        for (ChipValue value : ChipValue.values()) {
            CHIPS.put(value, ITEMS.register(value.id(), () -> new Item(new Item.Properties().stacksTo(64))));
        }
    }

    /**
     * Le coffre du casino : comme le coffre-fort, dureté -1 et résistance maximale, piston bloqué ; seule l'équipe le
     * déplace ({@link CasinoVaultBlock#getDestroyProgress}). Son butin est le seul bloc, jamais le contenu.
     */
    public static final RegistryObject<Block> VAULT = BLOCKS.register("casino_vault",
            () -> new CasinoVaultBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(-1.0F, 3600000.0F).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK)));
    public static final RegistryObject<Item> VAULT_ITEM = ITEMS.register("casino_vault",
            () -> new CasinoVaultItem(VAULT.get(), new Item.Properties().stacksTo(1)));
    public static final RegistryObject<BlockEntityType<CasinoVaultBlockEntity>> VAULT_BE = BLOCK_ENTITIES
            .register("casino_vault", () -> BlockEntityType.Builder.of(CasinoVaultBlockEntity::new, VAULT.get()).build(null));
    /** L'écran du coffre : un rangement permis pour l'argent, comme le coffre-fort. */
    public static final RegistryObject<MenuType<CasinoVaultMenu>> VAULT_MENU =
            MENUS.register("casino_vault", () -> IForgeMenuType.create(CasinoVaultMenu::fromNetwork));
    /** L'écran d'échange des PNJ : seulement les cases du joueur, donc un rangement permis. */
    public static final RegistryObject<MenuType<CasinoShopMenu>> SHOP_MENU =
            MENUS.register("casino_shop", () -> IForgeMenuType.create(CasinoShopMenu::fromNetwork));

    public static final RegistryObject<BlockEntityType<RouletteTableBlockEntity>> ROULETTE_TABLE_BE = BLOCK_ENTITIES
            .register("roulette_table", () -> BlockEntityType.Builder.of(RouletteTableBlockEntity::new,
                    CasinoRegistry.ROULETTE_TABLE.get()).build(null));

    /** La table de roulette : un bloc principal (modèle débordant) et cinq blocs de collision invisibles ; seule l'équipe la casse. */
    public static final RegistryObject<Block> ROULETTE_TABLE = BLOCKS.register("roulette_table",
            () -> new RouletteTableBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).noOcclusion()
                    .strength(-1.0F, 3600000.0F).sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK)));
    public static final RegistryObject<Block> ROULETTE_TABLE_PART = BLOCKS.register("roulette_table_part",
            () -> new RouletteTablePartBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).noOcclusion()
                    .strength(-1.0F, 3600000.0F).sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK).noLootTable()));
    public static final RegistryObject<Item> ROULETTE_TABLE_ITEM = ITEMS.register("roulette_table",
            () -> new RouletteTableItem(ROULETTE_TABLE.get(), new Item.Properties().stacksTo(1)));
    /** Le tapis de mise de la roulette : seulement les cases du joueur, donc un rangement permis. */
    public static final RegistryObject<MenuType<RouletteMenu>> ROULETTE_MENU =
            MENUS.register("roulette", () -> IForgeMenuType.create(RouletteMenu::fromNetwork));

    /** La table de blackjack : un bloc principal (modèle débordant sur sa voisine) et un bloc de collision invisible ; seule l'équipe la casse. */
    public static final RegistryObject<Block> BLACKJACK_TABLE = BLOCKS.register("blackjack_table",
            () -> new BlackjackTableBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).noOcclusion()
                    .strength(-1.0F, 3600000.0F).sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK)));
    public static final RegistryObject<Block> BLACKJACK_TABLE_PART = BLOCKS.register("blackjack_table_part",
            () -> new BlackjackTablePartBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).noOcclusion()
                    .strength(-1.0F, 3600000.0F).sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK).noLootTable()));
    public static final RegistryObject<Item> BLACKJACK_TABLE_ITEM = ITEMS.register("blackjack_table",
            () -> new BlackjackTableItem(BLACKJACK_TABLE.get(), new Item.Properties().stacksTo(1)));
    /** L'écran de la table de blackjack : seulement les cases du joueur, donc un rangement permis. */
    public static final RegistryObject<MenuType<BlackjackMenu>> BLACKJACK_MENU =
            MENUS.register("blackjack", () -> IForgeMenuType.create(BlackjackMenu::fromNetwork));

    /** La machine à sous : un bloc principal (modèle de deux blocs de haut) et un bloc de collision invisible au-dessus ; seule l'équipe la casse. */
    public static final RegistryObject<Block> SLOT_MACHINE = BLOCKS.register("slot_machine",
            () -> new SlotMachineBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).noOcclusion()
                    .strength(-1.0F, 3600000.0F).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK)));
    public static final RegistryObject<Block> SLOT_MACHINE_PART = BLOCKS.register("slot_machine_part",
            () -> new SlotMachinePartBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).noOcclusion()
                    .strength(-1.0F, 3600000.0F).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK).noLootTable()));
    public static final RegistryObject<Item> SLOT_MACHINE_ITEM = ITEMS.register("slot_machine",
            () -> new SlotMachineItem(SLOT_MACHINE.get(), new Item.Properties().stacksTo(1)));
    /** L'écran de la machine à sous : seulement les cases du joueur, donc un rangement permis. */
    public static final RegistryObject<MenuType<SlotMenu>> SLOT_MENU =
            MENUS.register("slot_machine", () -> IForgeMenuType.create(SlotMenu::fromNetwork));
    /** La table de dés : un bloc principal (2 x 1) et un bloc de collision invisible ; seule l'équipe la casse. */
    public static final RegistryObject<Block> DICE_TABLE = BLOCKS.register("dice_table",
            () -> new DiceTableBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).noOcclusion()
                    .strength(-1.0F, 3600000.0F).sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK)));
    public static final RegistryObject<Block> DICE_TABLE_PART = BLOCKS.register("dice_table_part",
            () -> new DiceTablePartBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).noOcclusion()
                    .strength(-1.0F, 3600000.0F).sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK).noLootTable()));
    public static final RegistryObject<Item> DICE_TABLE_ITEM = ITEMS.register("dice_table",
            () -> new DiceTableItem(DICE_TABLE.get(), new Item.Properties().stacksTo(1)));
    /** L'écran de la table de dés : seulement les cases du joueur, donc un rangement permis. */
    public static final RegistryObject<MenuType<DiceMenu>> DICE_MENU =
            MENUS.register("dice", () -> IForgeMenuType.create(DiceMenu::fromNetwork));

    /** Le contrôleur d'équité du policier et le procès-verbal qu'il dresse (lot C8, features 122 et 123). */
    public static final RegistryObject<Item> FAIRNESS_TESTER = ITEMS.register("fairness_tester",
            () -> new dev.oneforallsurvival.casino.fairness.FairnessTesterItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> FAIRNESS_REPORT = ITEMS.register("fairness_report",
            () -> new dev.oneforallsurvival.casino.fairness.FairnessReportItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<EntityType<CasinoNpcEntity>> NPC = ENTITIES.register("casino_npc",
            () -> EntityType.Builder.<CasinoNpcEntity>of(CasinoNpcEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.95F).clientTrackingRange(10).updateInterval(3).fireImmune()
                    .build(OneForAllSurvival.MODID + ":casino_npc"));

    private CasinoRegistry() {}

    public static Item chipItem(ChipValue value) {
        return CHIPS.get(value).get();
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        MENUS.register(modEventBus);
        ENTITIES.register(modEventBus);
        modEventBus.addListener(CasinoRegistry::onCommonSetup);
        modEventBus.addListener(CasinoRegistry::onAttributes);
    }

    private static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(NPC.get(), CasinoNpcEntity.createAttributes().build());
    }

    private static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            MoneyStorageRules.register(VAULT_MENU.get());
            MoneyStorageRules.register(SHOP_MENU.get());
            MoneyStorageRules.register(ROULETTE_MENU.get());
            MoneyStorageRules.register(BLACKJACK_MENU.get());
            MoneyStorageRules.register(SLOT_MENU.get());
            MoneyStorageRules.register(DICE_MENU.get());
        });
    }

    /** Les objets de l'onglet créatif : le coffre sans casino (l'équipe se sert de {@code /casino coffre}) n'y figure pas. */
    public static List<RegistryObject<? extends Item>> tabItems() {
        List<RegistryObject<? extends Item>> items = new ArrayList<>(CHIPS.values());
        items.add(ROULETTE_TABLE_ITEM);
        items.add(BLACKJACK_TABLE_ITEM);
        items.add(SLOT_MACHINE_ITEM);
        items.add(DICE_TABLE_ITEM);
        items.add(FAIRNESS_TESTER);
        return items;
    }
}
