package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.economy.PlayerCoins;
import dev.oneforallsurvival.economy.SafeAccounts;
import dev.oneforallsurvival.economy.SafeBlockEntity;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.stall.MarketStallBlock;
import dev.oneforallsurvival.economy.stall.MarketStallBlockEntity;
import dev.oneforallsurvival.economy.stall.StallLedger;
import dev.oneforallsurvival.economy.town.TreasuryBlock;
import dev.oneforallsurvival.economy.town.TreasuryLedger;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.lock.BurglaryStockMenu;
import dev.oneforallsurvival.police.lock.ForcedSignal;
import dev.oneforallsurvival.police.lock.LockStore;
import dev.oneforallsurvival.police.lock.LockpickService;
import dev.oneforallsurvival.police.lock.Locks;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le crochet et les cambriolages (lot P3) : un joueur d'essai maintient le clic, tick par tick ({@code doTick}), sur
 * une serrure, un coffre-fort, un étal ou le trésor. Les tirages sont choisis. Chaque essai est synchrone.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class CrochetGameTests {

    private static final String LOT = "police_crochet";

    // Un lot par essai : les tirages forcés et le trésor sont communs au serveur, deux essais à la fois se les volent.

    private CrochetGameTests() {}

    /** Un crochet en main, le regard sur la case, puis le clic. */
    private static void crocheter(ServerPlayer p, BlockPos pos) {
        if (!p.getMainHandItem().is(PoliceRegistry.LOCKPICK.get())) {
            MenottesGameTests.enMain(p, new ItemStack(PoliceRegistry.LOCKPICK.get()));
        }
        // Le joueur de test arrive un bloc au-dessus du sol : on le laisse se poser avant de viser.
        attendre(p, 10);
        p.getCooldowns().removeCooldown(PoliceRegistry.LOCKPICK.get());
        p.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(pos));
        SerrureGameTests.clic(p, pos);
    }

    private static void attendre(ServerPlayer p, int ticks) {
        for (int i = 0; i < ticks; i++) {
            p.doTick();
        }
    }

    /** Des tirages dans l'ordre donné, puis le dernier. */
    private static void tirages(double... valeurs) {
        int[] i = {0};
        LockpickService.useRolls(() -> valeurs[Math.min(i[0]++, valeurs.length - 1)]);
    }

    private static long porte(ServerPlayer p) {
        return CoinMath.valueOf(PlayerCoins.held(p));
    }

    @GameTest(template = "test/plancher", batch = LOT + "_1")
    public static void uneSerrureCrocheteeCedeEtSonne(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerLevel level = helper.getLevel();
        try {
            BlockPos pos = SerrureGameTests.coffre(helper, new BlockPos(3, 1, 3));
            ServerPlayer robin = SerrureGameTests.citoyen(s, "Robin", 4.5, 4.5).joueur();
            ServerPlayer voleur = SerrureGameTests.citoyen(s, "Voleur", 2.5, 2.5).joueur();
            SerrureGameTests.poser(helper, robin, pos);
            tirages(0);
            crocheter(voleur, pos);
            helper.assertTrue(voleur.isUsingItem(), "le crochetage doit commencer");
            attendre(voleur, 100);
            helper.assertTrue(Locks.isShut(level, pos), "pas avant le temps : 6 s");
            attendre(voleur, 30);
            helper.assertTrue(!Locks.isShut(level, pos), "la serrure doit céder");
            helper.assertTrue(Locks.lockAt(level, pos).orElseThrow().forced(), "et rester, forcée");
            helper.assertTrue(voleur.containerMenu instanceof ChestMenu, "le coffre s'ouvre");
            helper.assertTrue(ForcedSignal.active(level, pos)
                    && level.getSignal(pos, Direction.NORTH) == 15, "le signal d'alarme part");
            voleur.closeContainer();
            SerrureGameTests.oublier(level, pos);
        } finally {
            LockpickService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT + "_2")
    public static void uneDoubleMoitieDePorteCedeEtResteOuverte(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerLevel level = helper.getLevel();
        try {
            BlockPos pos = SerrureGameTests.porte(helper, new BlockPos(3, 1, 3));
            ServerPlayer robin = SerrureGameTests.citoyen(s, "Robin", 4.5, 4.5).joueur();
            ServerPlayer voleur = SerrureGameTests.citoyen(s, "Voleur", 3.5, 1.8).joueur();
            SerrureGameTests.poser(helper, robin, pos);
            tirages(0);
            crocheter(voleur, pos);
            helper.assertTrue(voleur.isUsingItem(), "le crochetage doit commencer");
            attendre(voleur, 130);
            helper.assertTrue(SerrureGameTests.ouverte(helper, pos), "la porte forcée s'ouvre");
            SerrureGameTests.clic(voleur, pos);
            helper.assertTrue(SerrureGameTests.ouverte(helper, pos), "le clic resté enfoncé ne la referme pas");
        } finally {
            LockpickService.useRolls(null);
        }
        // La fin de l'alarme (une seconde) ne doit pas refermer la porte : il faut laisser passer de vrais ticks.
        BlockPos porte = helper.absolutePos(new BlockPos(3, 1, 3));
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(SerrureGameTests.ouverte(helper, porte), "et l'alarme ne la referme pas");
            SerrureGameTests.oublier(level, porte);
            SerrureGameTests.oublier(level, porte.above());
            s.ranger();
            helper.succeed();
        });
    }

    @GameTest(template = "test/plancher", batch = LOT + "_3")
    public static void rateLeCrochetTientOuCasse(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerLevel level = helper.getLevel();
        try {
            BlockPos pos = SerrureGameTests.coffre(helper, new BlockPos(3, 1, 3));
            ServerPlayer robin = SerrureGameTests.citoyen(s, "Robin", 4.5, 4.5).joueur();
            ServerPlayer voleur = SerrureGameTests.citoyen(s, "Voleur", 2.5, 2.5).joueur();
            SerrureGameTests.poser(helper, robin, pos);
            tirages(99, 99);
            crocheter(voleur, pos);
            attendre(voleur, 130);
            helper.assertTrue(Locks.isShut(level, pos), "raté : la serrure tient");
            helper.assertTrue(voleur.getMainHandItem().is(PoliceRegistry.LOCKPICK.get()), "le crochet tient");
            tirages(99, 0);
            crocheter(voleur, pos);
            attendre(voleur, 130);
            helper.assertTrue(Locks.isShut(level, pos), "raté encore");
            helper.assertTrue(voleur.getMainHandItem().isEmpty(), "le crochet casse");
            SerrureGameTests.oublier(level, pos);
        } finally {
            LockpickService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT + "_4")
    public static void regarderAilleursInterromptEtLeProprietaireNeForceRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerLevel level = helper.getLevel();
        try {
            BlockPos pos = SerrureGameTests.coffre(helper, new BlockPos(3, 1, 3));
            ServerPlayer robin = SerrureGameTests.citoyen(s, "Robin", 4.5, 4.5).joueur();
            ServerPlayer voleur = SerrureGameTests.citoyen(s, "Voleur", 2.5, 2.5).joueur();
            SerrureGameTests.poser(helper, robin, pos);
            tirages(0);
            crocheter(voleur, pos);
            attendre(voleur, 40);
            voleur.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(voleur.getX(), voleur.getY() + 10, voleur.getZ()));
            attendre(voleur, 100);
            helper.assertTrue(!voleur.isUsingItem() && Locks.isShut(level, pos), "détourner le regard interrompt");
            // Sa clé est dans la case tenue : le crochet va dans une autre.
            robin.getInventory().selected = (robin.getInventory().selected + 1) % 9;
            MenottesGameTests.enMain(robin, new ItemStack(PoliceRegistry.LOCKPICK.get()));
            // La clé reste dans son sac : le propriétaire n'a rien à forcer.
            helper.assertTrue(!LockpickService.start(robin, pos, net.minecraft.world.InteractionHand.MAIN_HAND),
                    "le porteur de la clé ne crochète pas");
            SerrureGameTests.oublier(level, pos);
        } finally {
            LockpickService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    // --- Cambriolages ------------------------------------------------------------------------------------------------

    private static BlockPos coffreFort(GameTestHelper helper, ServerPlayer proprietaire, long cuivres) {
        helper.setBlock(new BlockPos(3, 0, 3), Blocks.STONE);
        BlockPos pos = helper.absolutePos(new BlockPos(3, 1, 3));
        LockStore.get(helper.getLevel()).repair(pos);
        helper.getLevel().setBlock(pos, EconomyRegistry.SAFE.get().defaultBlockState(), 3);
        ((SafeBlockEntity) helper.getLevel().getBlockEntity(pos)).setOwner(proprietaire.getUUID());
        SafeAccounts.get(helper.getLevel().getServer()).deposit(proprietaire.getUUID(), Coin.COPPER, cuivres);
        return pos;
    }

    private static void vider(GameTestHelper helper, UUID proprietaire) {
        SafeAccounts comptes = SafeAccounts.get(helper.getLevel().getServer());
        for (Map.Entry<Coin, Long> e : comptes.balance(proprietaire).entrySet()) {
            comptes.withdraw(proprietaire, e.getKey(), e.getValue());
        }
    }

    @GameTest(template = "test/plancher", batch = LOT + "_5")
    public static void leCoffreFortNeDonneQueCeQuOnPorte(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerLevel level = helper.getLevel();
        UUID proprietaire = null;
        BlockPos pos = null;
        try {
            ServerPlayer robin = SerrureGameTests.citoyen(s, "Robin", 4.5, 4.5).joueur();
            ServerPlayer voleur = SerrureGameTests.citoyen(s, "Voleur", 2.5, 2.5).joueur();
            proprietaire = robin.getUUID();
            pos = coffreFort(helper, robin, 200);
            SafeAccounts comptes = SafeAccounts.get(level.getServer());
            // Sac plein sauf la main du crochet : rien ne tient, rien ne bouge.
            for (int i = 0; i < 36; i++) {
                voleur.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
            }
            voleur.getInventory().selected = 0;
            voleur.getInventory().setItem(0, new ItemStack(PoliceRegistry.LOCKPICK.get()));
            voleur.getInventory().setItem(1, ItemStack.EMPTY);
            tirages(0);
            crocheter(voleur, pos);
            helper.assertTrue(voleur.isUsingItem(), "le crochetage du coffre-fort doit commencer");
            attendre(voleur, 280);
            helper.assertTrue(porte(voleur) == 0, "pas avant 15 s");
            attendre(voleur, 30);
            long pris = porte(voleur);
            helper.assertTrue(pris == 64, "une case libre : 64 cuivres, vu " + pris);
            helper.assertTrue(comptes.total(proprietaire) == 136, "le reste ne bouge pas : "
                    + comptes.total(proprietaire));
            helper.assertTrue(LockStore.get(level).isBreached(pos), "la marque d'effraction reste");
            // Le propriétaire lit, puis répare avec une serrure.
            MenottesGameTests.enMain(robin, new ItemStack(PoliceRegistry.LOCK.get()));
            SerrureGameTests.clic(robin, pos);
            helper.assertTrue(!LockStore.get(level).isBreached(pos) && robin.getMainHandItem().isEmpty(),
                    "une serrure neuve répare et est consommée");
        } finally {
            LockpickService.useRolls(null);
            if (proprietaire != null) {
                vider(helper, proprietaire);
                LockStore.get(level).repair(pos);
                level.removeBlock(pos, false);
            }
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT + "_6")
    public static void lEtalForceRendLaCaisseEtLeStockSansLeNom(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerLevel level = helper.getLevel();
        try {
            helper.setBlock(new BlockPos(3, 0, 3), Blocks.STONE);
            BlockPos pos = helper.absolutePos(new BlockPos(3, 1, 3));
            LockStore.get(level).repair(pos);
            level.setBlock(pos, EconomyRegistry.MARKET_STALL.get().defaultBlockState(), 3);
            MarketStallBlockEntity etal = (MarketStallBlockEntity) level.getBlockEntity(pos);
            ServerPlayer robin = SerrureGameTests.citoyen(s, "Robin", 4.5, 4.5).joueur();
            ServerPlayer voleur = SerrureGameTests.citoyen(s, "Voleur", 2.5, 2.5).joueur();
            etal.setOwner(robin.getUUID(), MenottesGameTests.class.getSimpleName());
            etal.stock().insertItem(0, new ItemStack(Items.APPLE, 5), false);
            etal.addCash(Coin.COPPER, 30);
            tirages(0);
            crocheter(voleur, pos);
            helper.assertTrue(voleur.isUsingItem(), "le crochetage de l'étal doit commencer");
            attendre(voleur, 210);
            helper.assertTrue(porte(voleur) == 30 && etal.cashValue() == 0, "la caisse passe au voleur");
            helper.assertTrue(voleur.containerMenu instanceof BurglaryStockMenu, "le stock s'ouvre en retrait");
            helper.assertTrue(!MarketStallBlock.openManage(voleur, pos), "la gestion reste au marchand");
            helper.assertTrue(!voleur.gameMode.destroyBlock(pos), "l'étal ne se casse pas");
            // Rien n'entre : ni par un clic avec une pile, ni par un envoi depuis le sac.
            voleur.containerMenu.setCarried(new ItemStack(Items.DIRT, 3));
            voleur.containerMenu.clicked(1, 0, ClickType.PICKUP, voleur);
            helper.assertTrue(etal.stock().getStackInSlot(1).isEmpty(), "on ne pose rien");
            voleur.containerMenu.setCarried(ItemStack.EMPTY);
            voleur.containerMenu.clicked(0, 0, ClickType.QUICK_MOVE, voleur);
            helper.assertTrue(etal.stock().getStackInSlot(0).isEmpty() && voleur.getInventory().countItem(Items.APPLE) == 5,
                    "les pommes passent au voleur");
            var lignes = etal.ledger().page(0);
            helper.assertTrue(lignes.stream().anyMatch(l -> l.kind() == StallLedger.Kind.BREAK_IN && l.count() == 5),
                    "la marchandise prise est au registre");
            helper.assertTrue(lignes.stream().allMatch(l -> l.actorName().isEmpty()), "sans le nom du voleur");
            voleur.closeContainer();
            LockStore.get(level).repair(pos);
            etal.stock().setStackInSlot(0, ItemStack.EMPTY);
            level.removeBlock(pos, false);
        } finally {
            LockpickService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT + "_7")
    public static void leTresorForceLaisseUnTrouSansOuvrirLeBureau(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerLevel level = helper.getLevel();
        RoleBook livre = RoleSavedData.get(level.getServer()).book();
        Optional<UUID> maireAvant = livre.mayor();
        TreasuryAccount compte = TreasuryAccount.get(level.getServer());
        Optional<GlobalPos> placeAvant = compte.position();
        EnumMap<Coin, Long> avant = compte.balance();
        BlockPos pos = helper.absolutePos(new BlockPos(3, 1, 3));
        try {
            helper.setBlock(new BlockPos(3, 0, 3), Blocks.STONE);
            LockStore.get(level).repair(pos);
            level.setBlock(pos, EconomyRegistry.TREASURY.get().defaultBlockState(), 3);
            compte.setPosition(GlobalPos.of(level.dimension(), pos));
            avant.forEach(compte::remove);
            compte.add(Coin.COPPER, 50);
            int lignes = compte.ledger().size();
            ServerPlayer maire = SerrureGameTests.citoyen(s, "Maire", 4.5, 4.5).joueur();
            ServerPlayer voleur = SerrureGameTests.citoyen(s, "Voleur", 2.5, 2.5).joueur();
            livre.appointMayor(maire.getUUID());
            tirages(0);
            crocheter(voleur, pos);
            helper.assertTrue(voleur.isUsingItem(), "le crochetage du trésor doit commencer");
            attendre(voleur, 130);
            helper.assertTrue(porte(voleur) == 50 && compte.total() == 0, "les pièces passent au voleur : porte "
                    + porte(voleur) + ", trésor " + compte.total() + ", crochète encore " + voleur.isUsingItem()
                    + ", forcé " + LockStore.get(level).isBreached(pos));
            helper.assertTrue(compte.ledger().size() == lignes, "aucune ligne au registre au moment du vol");
            helper.assertTrue(voleur.containerMenu == voleur.inventoryMenu, "le bureau ne s'ouvre pas");
            helper.assertTrue(!TreasuryBlock.open(voleur, pos), "ni ensuite");
            helper.assertTrue(LockStore.get(level).missing(pos) == 50, "le manque est retenu");
            MenottesGameTests.enMain(maire, new ItemStack(PoliceRegistry.LOCK.get()));
            SerrureGameTests.clic(maire, pos);
            helper.assertTrue(!LockStore.get(level).isBreached(pos), "le maire répare");
            helper.assertTrue(compte.ledger().page(0).stream().anyMatch(
                    l -> l.kind() == TreasuryLedger.Kind.SHORTFALL && l.amount() == -50), "le trou entre au registre");
            maire.closeContainer();
        } finally {
            LockpickService.useRolls(null);
            compte.balance().forEach(compte::remove);
            avant.forEach(compte::add);
            compte.clearPosition(GlobalPos.of(level.dimension(), pos));
            placeAvant.ifPresent(compte::setPosition);
            if (maireAvant.isPresent()) {
                livre.appointMayor(maireAvant.get());
            } else {
                livre.removeMayor();
            }
            LockStore.get(level).repair(pos);
            level.removeBlock(pos, false);
            s.ranger();
        }
        helper.succeed();
    }
}
