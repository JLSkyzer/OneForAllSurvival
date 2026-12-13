package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.quest.Quest;
import dev.oneforallsurvival.economy.quest.QuestBook;
import dev.oneforallsurvival.economy.quest.QuestCategory;
import dev.oneforallsurvival.economy.quest.QuestGenerator;
import dev.oneforallsurvival.economy.quest.QuestService;
import dev.oneforallsurvival.economy.quest.QuestTarget;
import dev.oneforallsurvival.farm.FarmRegistry;
import dev.oneforallsurvival.farm.GranaryStatementItem;
import dev.oneforallsurvival.farm.granary.GranaryActionPacket;
import dev.oneforallsurvival.farm.granary.GranaryBlock;
import dev.oneforallsurvival.farm.granary.GranaryBlockEntity;
import dev.oneforallsurvival.farm.granary.GranaryDataPacket;
import dev.oneforallsurvival.farm.granary.GranaryMarket;
import dev.oneforallsurvival.farm.granary.GranaryMenu;
import dev.oneforallsurvival.farm.granary.GranaryService;
import dev.oneforallsurvival.farm.granary.GranaryTrade;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import dev.oneforallsurvival.townhall.RecordAuthor;
import dev.oneforallsurvival.townhall.RecordSubject;
import dev.oneforallsurvival.townhall.TownRecord;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La ville achète ses réserves (lot A de l'agriculteur, tâches 5 et 6) : paiement par le trésor, quantité voulue,
 * retrait rendu non payé, quête « Livrer », onglets et droits des paquets, relevé.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class MarcheGrenierGameTests {

    private static final String LOT = "agri_marche";
    private static final BlockPos POS = new BlockPos(3, 2, 3);

    private MarcheGrenierGameTests() {}

    private static GranaryBlockEntity grenier(GameTestHelper helper) {
        helper.setBlock(POS.below(), Blocks.STONE);
        helper.setBlock(POS, FarmRegistry.GRANARY.get());
        return (GranaryBlockEntity) helper.getBlockEntity(POS);
    }

    private static JoueurDeTest joueur(GameTestHelper helper, String nom, String role) {
        Vec3 ici = helper.absoluteVec(new Vec3(3.5, 1.0, 5.5));
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, ici);
        j.joueur().teleportTo(ici.x, ici.y, ici.z);
        j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), role);
        j.joueur().getInventory().clearContent();
        return j;
    }

    private static void ranger(GameTestHelper helper, JoueurDeTest j) {
        j.joueur().closeContainer();
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
        j.quitter();
    }

    /** Le trésor à {@code cuivres}, sans rien d'autre ; rend l'ancien solde pour le remettre. */
    private static java.util.EnumMap<Coin, Long> tresor(GameTestHelper helper, long cuivres) {
        TreasuryAccount compte = TreasuryAccount.get(helper.getLevel().getServer());
        var avant = compte.balance();
        avant.forEach((piece, n) -> compte.remove(piece, n));
        compte.add(Coin.COPPER, cuivres);
        return avant;
    }

    private static void rendre(GameTestHelper helper, java.util.EnumMap<Coin, Long> avant) {
        TreasuryAccount compte = TreasuryAccount.get(helper.getLevel().getServer());
        compte.balance().forEach((piece, n) -> compte.remove(piece, n));
        avant.forEach((piece, n) -> compte.add(piece, n));
        GranaryMarket marche = GranaryMarket.get(helper.getLevel().getServer());
        List.copyOf(marche.offers().keySet()).forEach(marche::removeOffer);
        if (helper.getBlockEntity(POS) instanceof GranaryBlockEntity g) {
            for (int i = 0; i < g.items().getSlots(); i++) {
                g.items().setStackInSlot(i, ItemStack.EMPTY);
            }
        }
        helper.setBlock(POS, Blocks.AIR);
    }

    private static boolean offre(GameTestHelper helper, Item item, long prix, int quantite) {
        return GranaryTrade.setOffer(helper.getLevel().getServer(), RecordAuthor.system(), item, prix, quantite, "essai");
    }

    private static int cuivres(JoueurDeTest j) {
        return (int) j.joueur().getInventory().items.stream()
                .filter(s -> s.is(dev.oneforallsurvival.economy.EconomyRegistry.coinItem(Coin.COPPER)))
                .mapToInt(ItemStack::getCount).sum();
    }

    private static void deposer(GameTestHelper helper, JoueurDeTest j, Item item, int n) {
        GranaryBlock.open(j.joueur(), helper.absolutePos(POS));
        GranaryMenu menu = (GranaryMenu) j.joueur().containerMenu;
        j.joueur().getInventory().items.set(0, new ItemStack(item, n));
        menu.clicked(GranaryMenu.PAGE_SLOTS + 27, 0, ClickType.QUICK_MOVE, j.joueur());
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unDepotSePaieDansLaLimiteVoulue(GameTestHelper helper) {
        GranaryBlockEntity g = grenier(helper);
        var avant = tresor(helper, 1000);
        JoueurDeTest j = joueur(helper, "MarcheDepot", RoleBook.DEFAULT_ROLE_ID);
        try {
            helper.assertTrue(offre(helper, Items.WHEAT, 2, 30), "offre fixée");
            helper.assertTrue(TownRecord.get(helper.getLevel().getServer()).latest(1).get(0).subject()
                    .equals(RecordSubject.GRANARY_PRICE.name()), "au registre public");
            deposer(helper, j, Items.WHEAT, 20);
            long reste = TreasuryAccount.get(helper.getLevel().getServer()).total();
            helper.assertTrue(reste == 960, "20 × 2 payés par le trésor : " + reste);
            helper.assertTrue(GranaryMarket.get(helper.getLevel().getServer()).offer("minecraft:wheat").orElseThrow()
                    .remaining() == 10, "encore 10 voulus");
            var ligne = TreasuryAccount.get(helper.getLevel().getServer()).ledger().page(0).get(0);
            helper.assertTrue(ligne.reason().equals("Grenier : 20 × minecraft:wheat") && ligne.amount() == 40,
                    "registre du trésor : " + ligne);
            j.joueur().closeContainer();
            j.joueur().getInventory().clearContent();
            deposer(helper, j, Items.WHEAT, 25);
            helper.assertTrue(TreasuryAccount.get(helper.getLevel().getServer()).total() == 940,
                    "la ville n'en voulait plus que 10");
            helper.assertTrue(g.totals().get(Items.WHEAT) == 45, "tout est bien rangé");
            helper.succeed();
        } finally {
            ranger(helper, j);
            rendre(helper, avant);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unTresorVideNePaieRienEtNeCreeRien(GameTestHelper helper) {
        grenier(helper);
        var avant = tresor(helper, 5);
        JoueurDeTest j = joueur(helper, "MarcheVide", RoleBook.DEFAULT_ROLE_ID);
        try {
            offre(helper, Items.CARROT, 3, 100);
            deposer(helper, j, Items.CARROT, 10);
            helper.assertTrue(TreasuryAccount.get(helper.getLevel().getServer()).total() == 2,
                    "un seul payé : " + TreasuryAccount.get(helper.getLevel().getServer()).total());
            helper.assertTrue(cuivres(j) <= 3, "pièces reçues : " + cuivres(j));
            helper.succeed();
        } finally {
            ranger(helper, j);
            rendre(helper, avant);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void reprendrePuisReposerNEstPasPaye(GameTestHelper helper) {
        GranaryBlockEntity g = grenier(helper);
        var avant = tresor(helper, 1000);
        JoueurDeTest j = joueur(helper, "MarcheBoucle", RoleBook.FARMER_ROLE_ID);
        try {
            offre(helper, Items.WHEAT, 1, 1000);
            g.items().setStackInSlot(0, new ItemStack(Items.WHEAT, 50));
            GranaryBlock.open(j.joueur(), helper.absolutePos(POS));
            ((GranaryMenu) j.joueur().containerMenu).clicked(0, 0, ClickType.QUICK_MOVE, j.joueur());
            helper.assertTrue(j.joueur().getInventory().countItem(Items.WHEAT) == 50, "retiré");
            j.joueur().closeContainer();
            int place = j.joueur().getInventory().findSlotMatchingItem(new ItemStack(Items.WHEAT));
            ItemStack repris = j.joueur().getInventory().removeItemNoUpdate(place);
            deposer(helper, j, Items.WHEAT, repris.getCount());
            helper.assertTrue(TreasuryAccount.get(helper.getLevel().getServer()).total() == 1000, "rien de payé");
            j.joueur().closeContainer();
            deposer(helper, j, Items.WHEAT, 7);
            helper.assertTrue(TreasuryAccount.get(helper.getLevel().getServer()).total() == 993, "le neuf est payé");
            helper.succeed();
        } finally {
            ranger(helper, j);
            rendre(helper, avant);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void changerDeFormeNeFaitPasRepayer(GameTestHelper helper) {
        GranaryBlockEntity g = grenier(helper);
        var avant = tresor(helper, 1000);
        JoueurDeTest j = joueur(helper, "MarcheForme", RoleBook.FARMER_ROLE_ID);
        try {
            offre(helper, Items.WHEAT, 1, 1000);
            g.items().setStackInSlot(0, new ItemStack(Items.HAY_BLOCK, 2));
            GranaryBlock.open(j.joueur(), helper.absolutePos(POS));
            ((GranaryMenu) j.joueur().containerMenu).clicked(0, 0, ClickType.QUICK_MOVE, j.joueur());
            helper.assertTrue(j.joueur().getInventory().countItem(Items.HAY_BLOCK) == 2, "bottes retirées");
            j.joueur().closeContainer();
            j.joueur().getInventory().clearContent();
            deposer(helper, j, Items.WHEAT, 18);
            helper.assertTrue(TreasuryAccount.get(helper.getLevel().getServer()).total() == 1000, "le blé des bottes : rien");
            j.joueur().closeContainer();
            deposer(helper, j, Items.WHEAT, 5);
            helper.assertTrue(TreasuryAccount.get(helper.getLevel().getServer()).total() == 995, "le neuf est payé");
            helper.succeed();
        } finally {
            ranger(helper, j);
            rendre(helper, avant);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laLivraisonAvanceLaQuete(GameTestHelper helper) {
        grenier(helper);
        var avant = tresor(helper, 0);
        JoueurDeTest j = joueur(helper, "MarcheQuete", RoleBook.DEFAULT_ROLE_ID);
        try {
            var maintenant = EconomyClock.now();
            QuestBook book = new QuestBook();
            book.setSeries(QuestGenerator.Series.DAILY, QuestService.today(maintenant), List.of(new Quest("essai_livre",
                    QuestCategory.DELIVER, QuestTarget.parse("minecraft:bread").orElseThrow(), 64, 10L, 0, false, null)));
            book.setSeries(QuestGenerator.Series.WEEKLY, QuestService.week(maintenant), List.of());
            book.saveTo(j.joueur());
            deposer(helper, j, Items.BREAD, 12);
            int progres = QuestBook.of(j.joueur()).daily().get(0).progress();
            helper.assertTrue(progres == 12, "livraison comptée : " + progres);
            helper.succeed();
        } finally {
            ranger(helper, j);
            rendre(helper, avant);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesOngletsRevalidentChaqueDroit(GameTestHelper helper) {
        GranaryBlockEntity g = grenier(helper);
        var avant = tresor(helper, 100);
        JoueurDeTest citoyen = joueur(helper, "MarcheCitoyen", RoleBook.DEFAULT_ROLE_ID);
        JoueurDeTest fermier = joueur(helper, "MarcheFermier", RoleBook.FARMER_ROLE_ID);
        try {
            GranaryBlock.open(citoyen.joueur(), helper.absolutePos(POS));
            citoyen.joueur().getInventory().items.set(citoyen.joueur().getInventory().selected,
                    new ItemStack(Items.WHEAT));
            GranaryService.handle(citoyen.joueur(), action(GranaryActionPacket.Action.ROLE, "citoyen", 1, 0));
            GranaryService.handle(citoyen.joueur(), action(GranaryActionPacket.Action.NAME, "MarcheCitoyen", 0, 0));
            GranaryService.handle(citoyen.joueur(), action(GranaryActionPacket.Action.OFFER, "", 5, 5));
            helper.assertTrue(!g.allowedRoles().contains("citoyen") && g.named().isEmpty(), "rien pour un citoyen");
            helper.assertTrue(GranaryMarket.get(helper.getLevel().getServer()).offers().isEmpty(), "aucune offre");
            GranaryDataPacket vu = GranaryService.data(citoyen.joueur(), g, 0);
            helper.assertTrue(!vu.canSetRoles() && !vu.canName() && !vu.canPrice(), "rien à régler : " + vu);
            GranaryBlock.open(fermier.joueur(), helper.absolutePos(POS));
            GranaryService.handle(fermier.joueur(), action(GranaryActionPacket.Action.ROLE, "citoyen", 1, 0));
            GranaryService.handle(fermier.joueur(), action(GranaryActionPacket.Action.NAME, "MarcheCitoyen", 0, 0));
            GranaryService.handle(fermier.joueur(), action(GranaryActionPacket.Action.OFFER, "", 5, 5));
            helper.assertTrue(g.allowedRoles().contains("citoyen"), "rôle autorisé par l'agriculteur");
            helper.assertTrue(g.named().containsKey(citoyen.uuid()), "joueur nommé : " + g.named());
            helper.assertTrue(GranaryMarket.get(helper.getLevel().getServer()).offers().isEmpty(),
                    "les prix sont au maire, pas à l'agriculteur");
            // Menu fermé : un paquet forgé ne fait rien.
            fermier.joueur().closeContainer();
            GranaryService.handle(fermier.joueur(), action(GranaryActionPacket.Action.ROLE, "citoyen", 0, 0));
            helper.assertTrue(g.allowedRoles().contains("citoyen"), "sans menu, rien");
            RoleSavedData.get(helper.getLevel().getServer()).book().appointMayor(fermier.uuid());
            GranaryBlock.open(fermier.joueur(), helper.absolutePos(POS));
            fermier.joueur().getInventory().items.set(fermier.joueur().getInventory().selected,
                    new ItemStack(Items.WHEAT));
            GranaryService.handle(fermier.joueur(), action(GranaryActionPacket.Action.OFFER, "", 5, 5));
            helper.assertTrue(GranaryMarket.get(helper.getLevel().getServer()).offer("minecraft:wheat").isPresent(),
                    "le maire fixe le prix");
            helper.succeed();
        } finally {
            RoleSavedData.get(helper.getLevel().getServer()).book().removeMayor();
            ranger(helper, citoyen);
            ranger(helper, fermier);
            rendre(helper, avant);
        }
    }

    private static GranaryActionPacket action(GranaryActionPacket.Action action, String texte, long valeur, int n) {
        return new GranaryActionPacket(action, texte, valeur, n);
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leReleveDemandeUnPapierEtRecopieLeRegistre(GameTestHelper helper) {
        GranaryBlockEntity g = grenier(helper);
        var avant = tresor(helper, 0);
        JoueurDeTest j = joueur(helper, "MarcheReleve", RoleBook.DEFAULT_ROLE_ID);
        try {
            deposer(helper, j, Items.WHEAT, 9);
            GranaryService.handle(j.joueur(), action(GranaryActionPacket.Action.STATEMENT, "", 0, 0));
            helper.assertTrue(j.joueur().getInventory().countItem(FarmRegistry.GRANARY_STATEMENT.get()) == 0,
                    "sans papier, pas de relevé");
            j.joueur().getInventory().items.set(3, new ItemStack(Items.PAPER, 2));
            GranaryService.handle(j.joueur(), action(GranaryActionPacket.Action.STATEMENT, "", 0, 0));
            helper.assertTrue(j.joueur().getInventory().countItem(Items.PAPER) == 1, "une feuille prise");
            ItemStack releve = j.joueur().getInventory().items.stream()
                    .filter(s -> s.is(FarmRegistry.GRANARY_STATEMENT.get())).findFirst().orElse(ItemStack.EMPTY);
            String texte = GranaryStatementItem.lines(releve).toString();
            helper.assertTrue(GranaryStatementItem.lines(releve).size() == 1 && texte.contains("MarcheReleve"),
                    "relevé : " + texte);
            helper.assertTrue(g.ledger().size() == 1, "registre inchangé");
            helper.succeed();
        } finally {
            ranger(helper, j);
            rendre(helper, avant);
        }
    }
}
