package dev.oneforallsurvival.economy;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.economy.stall.MarketStallBlock;
import dev.oneforallsurvival.economy.stall.MarketStallBlockEntity;
import dev.oneforallsurvival.economy.stall.StallCashMenu;
import dev.oneforallsurvival.economy.stall.StallOwnerMenu;
import dev.oneforallsurvival.economy.town.TownBoardBlock;
import dev.oneforallsurvival.economy.town.TownBoardBlockEntity;
import dev.oneforallsurvival.economy.town.TreasuryBlock;
import dev.oneforallsurvival.economy.town.TreasuryBlockEntity;
import dev.oneforallsurvival.economy.town.TreasuryMenu;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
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
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Ce que l'économie enregistre : les cinq pièces, la pièce au sol, le coffre-fort personnel et la bourse. */
public final class EconomyRegistry {

    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);

    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, OneForAllSurvival.MODID);

    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, OneForAllSurvival.MODID);

    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, OneForAllSurvival.MODID);

    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, OneForAllSurvival.MODID);

    /** La pièce au sol : taille et suivi comme un objet au sol (0,25 bloc, vue à 6 chunks, mise à jour tous les 20 ticks). */
    public static final RegistryObject<EntityType<CoinDropEntity>> COIN_DROP = ENTITIES.register("coin_drop",
            () -> EntityType.Builder.<CoinDropEntity>of(CoinDropEntity::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F).clientTrackingRange(6).updateInterval(20)
                    .build(OneForAllSurvival.MODID + ":coin_drop"));

    /**
     * Le coffre-fort personnel. Dureté -1 et résistance maximale (aucune foreuse, explosion, Wither ni dragon ne
     * l'entame, et le piston ne le pousse pas) ; seuls ceux qui y ont droit le cassent, voir
     * {@link SafeBlock#getDestroyProgress}. Son butin est le seul bloc : le contenu ne tombe jamais.
     */
    public static final RegistryObject<Block> SAFE = BLOCKS.register("safe",
            () -> new SafeBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(-1.0F, 3600000.0F).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK)));
    public static final RegistryObject<Item> SAFE_ITEM = ITEMS.register("safe",
            () -> new BlockItem(SAFE.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<SafeBlockEntity>> SAFE_BE =
            BLOCK_ENTITIES.register("safe", () -> BlockEntityType.Builder.of(SafeBlockEntity::new, SAFE.get()).build(null));
    public static final RegistryObject<MenuType<SafeMenu>> SAFE_MENU =
            MENUS.register("safe", () -> IForgeMenuType.create(SafeMenu::fromNetwork));

    /**
     * L'étal de marché (lot E2) : comme le coffre-fort, dureté -1 et résistance maximale, piston bloqué ; seuls ceux
     * qui le gèrent le cassent, et seulement vide ({@link MarketStallBlock#getDestroyProgress}). {@code noOcclusion} :
     * le modèle n'occupe pas le cube entier.
     */
    public static final RegistryObject<Block> MARKET_STALL = BLOCKS.register("market_stall",
            () -> new MarketStallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
                    .strength(-1.0F, 3600000.0F).sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK).noOcclusion()));
    public static final RegistryObject<Item> MARKET_STALL_ITEM = ITEMS.register("market_stall",
            () -> new BlockItem(MARKET_STALL.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<MarketStallBlockEntity>> MARKET_STALL_BE = BLOCK_ENTITIES
            .register("market_stall", () -> BlockEntityType.Builder.of(MarketStallBlockEntity::new, MARKET_STALL.get()).build(null));
    /** La gestion de l'étal (onglet Stock) : n'est PAS un rangement permis pour l'argent. */
    public static final RegistryObject<MenuType<StallOwnerMenu>> STALL_OWNER_MENU =
            MENUS.register("market_stall", () -> IForgeMenuType.create(StallOwnerMenu::fromNetwork));
    /** La caisse de l'étal : un rangement permis, comme le coffre-fort. */
    public static final RegistryObject<MenuType<StallCashMenu>> STALL_CASH_MENU =
            MENUS.register("market_stall_cash", () -> IForgeMenuType.create(StallCashMenu::fromNetwork));
    /** La vitrine de l'étal : seulement les cases du joueur, donc un rangement permis (aucune case de l'étal). */
    public static final RegistryObject<MenuType<dev.oneforallsurvival.economy.stall.StallShopMenu>> STALL_SHOP_MENU =
            MENUS.register("market_stall_shop",
                    () -> IForgeMenuType.create(dev.oneforallsurvival.economy.stall.StallShopMenu::fromNetwork));

    /**
     * Le bureau du maire (lot E3, redessiné au lot maire M2 sous le même identifiant) : un seul bloc, posé par l'équipe
     * (onglet créatif, aucune recette). Comme le coffre-fort : dureté -1, résistance maximale, piston bloqué ; seuls
     * ceux qui peuvent le déplacer le cassent ({@link TreasuryBlock#getDestroyProgress}). Meuble ajouré :
     * {@code noOcclusion} et forme exacte ({@code TreasuryShape}). Son butin est le seul bloc.
     */
    public static final RegistryObject<Block> TREASURY = BLOCKS.register("treasury",
            () -> new TreasuryBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
                    .strength(-1.0F, 3600000.0F).sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK).noOcclusion()
                    .forceSolidOn()));
    public static final RegistryObject<Item> TREASURY_ITEM = ITEMS.register("treasury",
            () -> new BlockItem(TREASURY.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<TreasuryBlockEntity>> TREASURY_BE = BLOCK_ENTITIES
            .register("treasury", () -> BlockEntityType.Builder.of(TreasuryBlockEntity::new, TREASURY.get()).build(null));
    /** L'écran du trésor : un rangement permis, comme le coffre-fort. */
    public static final RegistryObject<MenuType<TreasuryMenu>> TREASURY_MENU =
            MENUS.register("treasury", () -> IForgeMenuType.create(TreasuryMenu::fromNetwork));

    /**
     * Le tableau de la mairie (lot E3) : posé par le maire (autant qu'il veut) ou l'équipe, déplacé par un ingénieur,
     * le maire ou l'équipe ; mêmes règles de casse que le trésor. Panneau sur pieds : {@code noOcclusion} et forme
     * exacte ({@link TownBoardBlock}). Aucune recette : l'onglet créatif et {@code /treasury board}.
     * {@code forceSolidOn} : un panneau mince n'est pas « solide » pour le jeu, et l'eau ou la lave (seau, source
     * voisine) remplaceraient sa partie maîtresse sans aucun droit (objet lâché pour n'importe qui, ou perdu).
     */
    public static final RegistryObject<Block> TOWN_BOARD = BLOCKS.register("town_board",
            () -> new TownBoardBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
                    .strength(-1.0F, 3600000.0F).sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK).noOcclusion()
                    .forceSolidOn()));
    public static final RegistryObject<Item> TOWN_BOARD_ITEM = ITEMS.register("town_board",
            () -> new BlockItem(TOWN_BOARD.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<TownBoardBlockEntity>> TOWN_BOARD_BE = BLOCK_ENTITIES
            .register("town_board", () -> BlockEntityType.Builder.of(TownBoardBlockEntity::new, TOWN_BOARD.get()).build(null));

    /** La bourse : ne s'empile pas, garde les pièces dans son NBT ({@link Purse}). */
    public static final RegistryObject<Item> PURSE = ITEMS.register("purse", () -> new PurseItem(new Item.Properties()));
    public static final RegistryObject<MenuType<PurseMenu>> PURSE_MENU =
            MENUS.register("purse", () -> IForgeMenuType.create(PurseMenu::fromNetwork));

    /** La fenêtre d'échange de main à main (lot E2) : un rangement permis, sans bloc, qui ne survit pas à l'échange. */
    public static final RegistryObject<MenuType<dev.oneforallsurvival.economy.trade.TradeMenu>> TRADE_MENU =
            MENUS.register("trade", () -> IForgeMenuType.create(dev.oneforallsurvival.economy.trade.TradeMenu::fromNetwork));

    /** Le reçu d'un échange ou d'une facture réglée : un papier, empilable à 1. */
    public static final RegistryObject<Item> RECEIPT = ITEMS.register("receipt", () -> new ReceiptItem(new Item.Properties()));

    /** Le carnet de factures (lot E2) : fabriqué sur la table par n'importe qui, il ne s'use pas. */
    public static final RegistryObject<Item> INVOICE_BOOK = ITEMS.register("invoice_book",
            () -> new dev.oneforallsurvival.economy.invoice.InvoiceBookItem(new Item.Properties()));
    /** La facture : un papier, empilable à 1, vue du registre des factures ; ne se fabrique pas. */
    public static final RegistryObject<Item> INVOICE = ITEMS.register("invoice",
            () -> new dev.oneforallsurvival.economy.invoice.InvoiceItem(new Item.Properties()));

    private static final Map<Coin, RegistryObject<Item>> COINS = new EnumMap<>(Coin.class);

    static {
        for (Coin coin : Coin.values()) {
            COINS.put(coin, ITEMS.register(coin.key() + "_coin", () -> new CoinItem(coin, new Item.Properties())));
        }
    }

    private EconomyRegistry() {}

    public static Item coinItem(Coin coin) {
        return COINS.get(coin).get();
    }

    public static EntityType<CoinDropEntity> coinDropType() {
        return COIN_DROP.get();
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        ENTITIES.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        MENUS.register(modEventBus);
        modEventBus.addListener(EconomyRegistry::onCommonSetup);
    }

    /**
     * Le coffre-fort et l'écran de la bourse sont des rangements permis pour l'argent, et une bourse qui contient au
     * moins une pièce est de l'argent. Déclaré sur les deux côtés (l'évènement tourne aussi sur le client) : le
     * client ne doit pas prévoir un refus que le serveur ne ferait pas.
     */
    private static void onCommonSetup(FMLCommonSetupEvent event) {
        // Les champs privés que la pièce au sol relit d'un objet remplacé : absents, le chargement échoue ici.
        CoinDropEntity.checkFields();
        event.enqueueWork(() -> {
            MoneyStorageRules.register(SAFE_MENU.get());
            MoneyStorageRules.register(PURSE_MENU.get());
            MoneyStorageRules.register(TRADE_MENU.get());
            MoneyStorageRules.register(STALL_CASH_MENU.get());
            MoneyStorageRules.register(STALL_SHOP_MENU.get());
            MoneyStorageRules.register(TREASURY_MENU.get());
            MoneyStorageRules.registerMoneyPredicate(stack -> Purse.isPurse(stack) && Purse.total(stack) > 0L);
        });
    }

    /** Les objets que l'onglet créatif affiche, dans l'ordre. */
    public static List<RegistryObject<? extends Item>> tabItems() {
        List<RegistryObject<? extends Item>> items = new ArrayList<>(COINS.values());
        items.add(SAFE_ITEM);
        items.add(MARKET_STALL_ITEM);
        items.add(TREASURY_ITEM);
        items.add(TOWN_BOARD_ITEM);
        items.add(PURSE);
        items.add(RECEIPT);
        items.add(INVOICE_BOOK);
        return items;
    }
}
