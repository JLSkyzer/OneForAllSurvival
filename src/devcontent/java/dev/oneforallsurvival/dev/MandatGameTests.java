package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinActions;
import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.economy.SafeAccounts;
import dev.oneforallsurvival.economy.SafeActionPacket;
import dev.oneforallsurvival.economy.SafeBlock;
import dev.oneforallsurvival.economy.SafeBlockEntity;
import dev.oneforallsurvival.economy.stall.MarketStallBlockEntity;
import dev.oneforallsurvival.economy.town.TreasuryBlock;
import dev.oneforallsurvival.police.CriminalRecords;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.lock.BurglaryStockMenu;
import dev.oneforallsurvival.police.lock.LockStore;
import dev.oneforallsurvival.police.lock.Locks;
import dev.oneforallsurvival.police.warrant.WarrantStore;
import dev.oneforallsurvival.police.warrant.Warrants;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import dev.oneforallsurvival.townhall.desk.DeskAction;
import dev.oneforallsurvival.townhall.desk.TownDesk;
import java.util.Map;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Le mandat de perquisition (lot P3, feature 62). Chaque essai est synchrone et annule ses mandats. */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class MandatGameTests {

    // Un lot par essai : les mandats sont communs au serveur, le rangement d'un essai annulerait ceux d'un autre.
    private static final String LOT = "police_mandats";

    private MandatGameTests() {}

    private static JoueurDeTest policier(SoinsGameTests.Scene s, String nom, double x, double z) {
        return MenottesGameTests.joueur(s, nom, RoleBook.POLICE_ROLE_ID, x, z);
    }

    private static void annulerTout(MinecraftServer server) {
        for (WarrantStore.Warrant w : Warrants.active(server)) {
            Warrants.revoke(server.createCommandSourceStack(), w.id(), "");
        }
    }

    private static int contre(MinecraftServer server, ServerPlayer cible) {
        return Warrants.issueForPlayer(server.createCommandSourceStack(), cible.getUUID(),
                cible.getGameProfile().getName(), "essai").orElseThrow().id();
    }

    private static long lignes(MinecraftServer server, UUID qui, PoliceAction action) {
        return CriminalRecords.get(server).lines(qui).stream().filter(l -> l.action() == action).count();
    }

    @GameTest(template = "test/plancher", batch = LOT + "_1")
    public static void lePapierOuvreAuSeulPolicierTantQuIlVit(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        try {
            BlockPos pos = SerrureGameTests.coffre(helper, new BlockPos(3, 1, 3));
            JoueurDeTest robin = SerrureGameTests.citoyen(s, "Robin", 4.5, 4.5);
            ServerPlayer agent = policier(s, "Agent", 2.5, 2.5).joueur();
            ServerPlayer passant = SerrureGameTests.citoyen(s, "Passant", 2.5, 4.5).joueur();
            SerrureGameTests.poser(helper, robin.joueur(), pos);
            long casier = lignes(server, robin.uuid(), PoliceAction.WARRANT_EXECUTE);
            helper.assertTrue(!SerrureGameTests.ouvreCoffre(agent, pos), "sans mandat, fermé même au policier");
            int id = contre(server, robin.joueur());
            helper.assertTrue(!SerrureGameTests.ouvreCoffre(agent, pos), "mandat sans le papier : fermé");
            Warrants.give(passant, id);
            helper.assertTrue(!SerrureGameTests.ouvreCoffre(passant, pos), "le papier en poche d'un civil n'ouvre rien");
            Warrants.give(agent, id);
            robin.messagesRecus().clear();
            helper.assertTrue(SerrureGameTests.ouvreCoffre(agent, pos), "le porteur du papier ouvre");
            helper.assertTrue(SerrureGameTests.ouvreCoffre(agent, pos), "et rouvre");
            helper.assertTrue(lignes(server, robin.uuid(), PoliceAction.WARRANT_EXECUTE) == casier + 1,
                    "une seule ligne au casier");
            helper.assertTrue(robin.clesRecues().contains("message.oneforallsurvival.warrant.notice"),
                    "le propriétaire est prévenu : " + robin.clesRecues());
            helper.assertTrue(!agent.gameMode.destroyBlock(pos), "le mandat ne casse rien");
            helper.assertTrue(Locks.isShut(level, pos), "la serrure reste fermée");
            SerrureGameTests.clic(agent, pos);
            helper.assertTrue(agent.containerMenu instanceof ChestMenu, "coffre ouvert");
            Warrants.revoke(server.createCommandSourceStack(), id, "");
            Warrants.closeDead(server);
            helper.assertTrue(!(agent.containerMenu instanceof ChestMenu), "le mandat annulé referme le coffre");
            helper.assertTrue(!SerrureGameTests.ouvreCoffre(agent, pos), "et n'ouvre plus");
            SerrureGameTests.oublier(level, pos);
        } finally {
            annulerTout(server);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT + "_2")
    public static void laZoneNeViseQueSonCercle(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        try {
            BlockPos dedans = SerrureGameTests.coffre(helper, new BlockPos(2, 1, 3));
            BlockPos dehors = SerrureGameTests.coffre(helper, new BlockPos(6, 1, 3));
            ServerPlayer robin = SerrureGameTests.citoyen(s, "Robin", 4.5, 4.5).joueur();
            ServerPlayer agent = policier(s, "Agent", 4.5, 2.5).joueur();
            SerrureGameTests.poser(helper, robin, dedans);
            SerrureGameTests.poser(helper, robin, dehors);
            int id = Warrants.issueForZone(server.createCommandSourceStack().withLevel(level), dedans.getX() - 1,
                    dedans.getZ(), 2, "essai").orElseThrow().id();
            Warrants.give(agent, id);
            helper.assertTrue(SerrureGameTests.ouvreCoffre(agent, dedans), "dans le cercle");
            helper.assertTrue(!SerrureGameTests.ouvreCoffre(agent, dehors), "hors du cercle");
            SerrureGameTests.oublier(level, dedans);
            SerrureGameTests.oublier(level, dehors);
        } finally {
            annulerTout(server);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT + "_3")
    public static void coffreFortEtEtalSOuvrentLeTresorJamais(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos coffreFort = helper.absolutePos(new BlockPos(2, 1, 2));
        BlockPos etalPos = helper.absolutePos(new BlockPos(4, 1, 2));
        UUID proprietaire = null;
        try {
            helper.setBlock(new BlockPos(2, 0, 2), Blocks.STONE);
            helper.setBlock(new BlockPos(4, 0, 2), Blocks.STONE);
            ServerPlayer robin = SerrureGameTests.citoyen(s, "Robin", 4.5, 4.5).joueur();
            ServerPlayer agent = policier(s, "Agent", 3.5, 3.5).joueur();
            proprietaire = robin.getUUID();
            level.setBlock(coffreFort, EconomyRegistry.SAFE.get().defaultBlockState(), 3);
            ((SafeBlockEntity) level.getBlockEntity(coffreFort)).setOwner(proprietaire);
            SafeAccounts.get(server).deposit(proprietaire, Coin.COPPER, 20);
            level.setBlock(etalPos, EconomyRegistry.MARKET_STALL.get().defaultBlockState(), 3);
            MarketStallBlockEntity etal = (MarketStallBlockEntity) level.getBlockEntity(etalPos);
            etal.setOwner(proprietaire, "Robin");
            etal.stock().insertItem(0, new ItemStack(Items.APPLE, 3), false);

            helper.assertTrue(!SafeBlock.mayAccess(agent, proprietaire, coffreFort), "sans mandat");
            Warrants.give(agent, contre(server, robin));
            helper.assertTrue(SafeBlock.mayAccess(agent, proprietaire, coffreFort), "le coffre-fort s'ouvre");
            helper.assertTrue(!SafeBlock.mayBreak(agent, proprietaire, SafeAccounts.get(server)), "sans se casser");
            // Ouvrir ne suffit pas : le retrait passe par un paquet, qui doit reconnaître le mandat lui aussi.
            SerrureGameTests.clic(agent, coffreFort);
            String menu = agent.containerMenu.getClass().getSimpleName();
            CoinActions.Result saisie = SafeActionPacket.apply(agent,
                    SafeActionPacket.withdraw(coffreFort, Coin.COPPER, 1));
            helper.assertTrue(saisie == CoinActions.Result.DONE, "la saisie dans le coffre-fort : " + saisie + ", " + menu);
            agent.closeContainer();
            ItemStack papier = agent.getInventory().items.stream()
                    .filter(i -> i.is(PoliceRegistry.WARRANT.get())).findFirst().orElseThrow().copy();
            agent.getInventory().clearContent();
            MenottesGameTests.enMain(agent, papier);
            SerrureGameTests.clic(agent, etalPos);
            helper.assertTrue(agent.containerMenu instanceof BurglaryStockMenu, "le stock de l'étal, en retrait");
            agent.closeContainer();
            helper.assertTrue(LockStore.get(level).isBreached(etalPos) == false, "une perquisition ne force rien");
            BlockPos tresor = helper.absolutePos(new BlockPos(6, 1, 2));
            helper.assertTrue(!TreasuryBlock.open(agent, tresor), "jamais le trésor");
        } finally {
            if (proprietaire != null) {
                for (Map.Entry<Coin, Long> e : SafeAccounts.get(server).balance(proprietaire).entrySet()) {
                    SafeAccounts.get(server).withdraw(proprietaire, e.getKey(), e.getValue());
                }
            }
            level.removeBlock(coffreFort, false);
            level.removeBlock(etalPos, false);
            annulerTout(server);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT + "_4")
    public static void leMaireDelivreDeSonBureauAvecUnMotif(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        MinecraftServer server = helper.getLevel().getServer();
        RoleBook livre = RoleSavedData.get(server).book();
        Optional<UUID> avant = livre.mayor();
        try {
            ServerPlayer maire = SerrureGameTests.citoyen(s, "Maire", 4.5, 4.5).joueur();
            JoueurDeTest robin = SerrureGameTests.citoyen(s, "Robin", 2.5, 2.5);
            livre.appointMayor(maire.getUUID());
            String nomRobin = robin.joueur().getGameProfile().getName();
            helper.assertTrue(TownDesk.run(maire, DeskAction.WARRANT_PLAYER, nomRobin, 0, "", "")
                    == TownDesk.Result.BAD_REASON, "le motif est obligatoire");
            helper.assertTrue(TownDesk.run(maire, DeskAction.WARRANT_PLAYER, "PersonneDeCeNom", 0, "", "vol")
                    == TownDesk.Result.NOT_FOUND, "nom inconnu");
            helper.assertTrue(TownDesk.run(maire, DeskAction.WARRANT_PLAYER, nomRobin.toLowerCase(Locale.ROOT), 0, "", "vol de bois")
                    == TownDesk.Result.DONE, "délivré");
            helper.assertTrue(Warrants.active(server).size() == 1, "un mandat en cours");
            int id = Warrants.active(server).get(0).id();
            helper.assertTrue(maire.getInventory().countItem(PoliceRegistry.WARRANT.get()) == 1, "le maire a le papier");
            helper.assertTrue(TownDesk.run(maire, DeskAction.WARRANT_COPY, "", id, "", "") == TownDesk.Result.DONE
                    && maire.getInventory().countItem(PoliceRegistry.WARRANT.get()) == 2, "un second papier");
            helper.assertTrue(lignes(server, robin.uuid(), PoliceAction.WARRANT_ISSUE) >= 1, "au casier du visé");
            helper.assertTrue(TownDesk.run(maire, DeskAction.WARRANT_ZONE, "10 -20", 8, "", "trafic")
                    == TownDesk.Result.DONE, "une zone");
            helper.assertTrue(TownDesk.run(maire, DeskAction.WARRANT_ZONE, "10", 8, "", "trafic")
                    == TownDesk.Result.BAD_VALUE && TownDesk.run(maire, DeskAction.WARRANT_ZONE, "1 2", 33, "",
                            "trafic") == TownDesk.Result.BAD_VALUE, "zone mal écrite ou trop large");
            helper.assertTrue(TownDesk.run(maire, DeskAction.WARRANT_REVOKE, "", id, "", "erreur")
                    == TownDesk.Result.DONE && Warrants.active(server).size() == 1, "annulé");
            helper.assertTrue(TownDesk.apply(robin.joueur(), DeskAction.WARRANT_PLAYER, "Maire", 0, "", "non")
                    == TownDesk.Result.NOT_ALLOWED, "un habitant ne délivre rien");
        } finally {
            annulerTout(server);
            if (avant.isPresent()) {
                livre.appointMayor(avant.get());
            } else {
                livre.removeMayor();
            }
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT + "_5")
    public static void leProprietaireAbsentEstPrevenuASaConnexion(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        MinecraftServer server = helper.getLevel().getServer();
        try {
            ServerPlayer agent = policier(s, "Agent", 4.5, 4.5).joueur();
            JoueurDeTest robin = SerrureGameTests.citoyen(s, "Absent", 2.5, 2.5);
            UUID id = robin.uuid();
            int numero = contre(server, robin.joueur());
            String nom = robin.joueur().getGameProfile().getName();
            robin.quitter();
            Warrants.executed(agent, Warrants.active(server).stream().filter(w -> w.id() == numero).findFirst()
                    .orElseThrow(), id, nom);
            // Le même pseudo, donc le même UUID : c'est le propriétaire qui revient.
            JoueurDeTest revenu = JoueurDeTest.rejoindre(helper.getLevel(), nom,
                    helper.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 1, 2.5)));
            helper.assertTrue(revenu.messagesALaConnexion().contains("message.oneforallsurvival.warrant.notice"),
                    "prévenu à la connexion : " + revenu.messagesALaConnexion());
            revenu.quitter();
        } finally {
            annulerTout(server);
            s.ranger();
        }
        helper.succeed();
    }
}
