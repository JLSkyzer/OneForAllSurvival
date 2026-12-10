package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.EtalStockGameTests.clicDroit;
import static dev.oneforallsurvival.dev.EtalStockGameTests.donner;
import static dev.oneforallsurvival.dev.EtalStockGameTests.entite;
import static dev.oneforallsurvival.dev.EtalStockGameTests.poserEtVerifier;
import static dev.oneforallsurvival.dev.EtalStockGameTests.valeurPortee;

import dev.oneforallsurvival.dev.EtalStockGameTests.Essai;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyCalendar;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.economy.HeldGoods;
import dev.oneforallsurvival.economy.Purse;
import dev.oneforallsurvival.economy.SafeAccounts;
import dev.oneforallsurvival.economy.SafeMenu;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.debit.DailyDebit;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry;
import dev.oneforallsurvival.economy.payroll.Payroll;
import dev.oneforallsurvival.economy.stall.MarketStallBlockEntity;
import dev.oneforallsurvival.economy.trade.TradeMenu;
import dev.oneforallsurvival.economy.trade.TradeService;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import dev.oneforallsurvival.townhall.AnnouncementTexts;
import dev.oneforallsurvival.townhall.Announcements;
import dev.oneforallsurvival.townhall.RecordSubject;
import dev.oneforallsurvival.townhall.RecordText;
import dev.oneforallsurvival.townhall.TownHallCommands;
import dev.oneforallsurvival.townhall.TownLevyData;
import dev.oneforallsurvival.townhall.TownRecord;
import dev.oneforallsurvival.townhall.TownTaxes;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'impôt sur les coffres-forts et les pièces portées (lot M2, tâche 1), joueurs connectés : la somme prise, d'où elle
 * sort et où elle entre, ce qui n'est pas imposé, les pièces posées ailleurs, la décision du maire et le registre.
 *
 * <p>Le taux, le trésor et la levée sont ceux du serveur, et la levée touche tous les comptes : un lot à lui, des essais
 * qui tiennent dans leur tic, et chacun vide d'abord les comptes laissés par d'autres.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class ImpotGameTests {

    private static final String LOT = "maire_impot";
    private static final String AVIS = "message.oneforallsurvival.townhall.levy";
    private static final long MINUTE = 60_000L;
    private static final BlockPos BLOC = new BlockPos(1, 0, 1);

    private static Optional<UUID> maireAvant = Optional.empty();
    private static int coffres;

    private ImpotGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        maireAvant = RoleSavedData.get(level.getServer()).book().mayor();
        neuf(level.getServer());
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        RoleBook livre = RoleSavedData.get(level.getServer()).book();
        if (maireAvant.isPresent()) {
            livre.appointMayor(maireAvant.get());
        } else {
            livre.removeMayor();
        }
        neuf(level.getServer());
    }

    // ---------------------------------------------------------------------------------------------
    // Aides (partagées avec ImpotAbsentGameTests)
    // ---------------------------------------------------------------------------------------------

    /** Plus aucun compte garni, aucune pièce en attente, aucun taux ni jour d'impôt. */
    static void neuf(MinecraftServer serveur) {
        SafeAccounts comptes = SafeAccounts.get(serveur);
        for (UUID owner : comptes.owners()) {
            for (Coin coin : Coin.values()) {
                comptes.withdraw(owner, coin, comptes.count(owner, coin));
            }
            comptes.forgetSafePos(owner);
        }
        HeldGoods attente = HeldGoods.get(serveur);
        for (UUID owner : attente.pendingOwners()) {
            attente.takePending(owner);
        }
        TownTaxes.get(serveur).resetForTests();
        TownLevyData.get(serveur).resetForTests();
    }

    static String suffixe() {
        String s = Long.toString(System.nanoTime(), 36);
        return s.substring(Math.max(0, s.length() - 5));
    }

    static LocalDate aujourdhui() {
        return EconomyCalendar.payDay(EconomyClock.now(), EconomyCalendar.configuredZone(), EconomyConfig.payHour());
    }

    static long apresMinuit(LocalDate jour) {
        return EconomyCalendar.boundaryAfter(jour, EconomyCalendar.configuredZone(), EconomyConfig.payHour()) + MINUTE;
    }

    /** Un registre de factures détaché dont le dernier jour clos est la veille : le prochain minuit clôt aujourd'hui. */
    static InvoiceRegistry factures() {
        InvoiceRegistry factures = InvoiceRegistry.load(new CompoundTag());
        factures.setLastDebitDay(aujourdhui().minusDays(1));
        return factures;
    }

    /** La clôture de ce soir, par le vrai chemin de minuit. */
    static void clore(GameTestHelper helper) {
        int clos = DailyDebit.closeDueDays(helper.getLevel().getServer(), factures(), new Payroll(),
                apresMinuit(aujourdhui()));
        helper.assertTrue(clos == 1, "minuit clôt le jour, vu " + clos);
    }

    /** Un coffre-fort noté loin de tout (le compte vit sans bloc ni chunk chargé), garni de {@code valeur} cuivres. */
    static void coffre(MinecraftServer serveur, UUID joueur, long valeur) {
        SafeAccounts comptes = SafeAccounts.get(serveur);
        comptes.setSafePos(joueur, GlobalPos.of(Level.OVERWORLD,
                new BlockPos(1_200_000 + 16 * coffres++, 64, 1_000_015)));
        CoinMath.decompose(valeur).forEach((coin, n) -> comptes.deposit(joueur, coin, n));
    }

    static void pieces(JoueurDeTest j, long valeur) {
        CoinMath.decompose(valeur).forEach((coin, n) -> donner(j, coin, Math.toIntExact(n)));
    }

    private static ItemStack pile(Coin coin, int nombre) {
        return new ItemStack(coin.item(), nombre);
    }

    static long auCoffre(MinecraftServer serveur, JoueurDeTest j) {
        return SafeAccounts.get(serveur).total(j.uuid());
    }

    static long tresor(MinecraftServer serveur) {
        return TreasuryAccount.get(serveur).total();
    }

    static List<Long> preleves(MinecraftServer serveur, UUID joueur) {
        return TownLevyData.get(serveur).lines(joueur).stream().map(TownLevyData.Line::amount).toList();
    }

    private static JoueurDeTest citoyen(GameTestHelper helper, Essai essai, String court) {
        JoueurDeTest j = essai.joueur(court + "_" + suffixe());
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
        return j;
    }

    // ---------------------------------------------------------------------------------------------
    // Essais
    // ---------------------------------------------------------------------------------------------

    /** Coffre 3 000, bourse 1 000, 500 en vrac, 2 % : 80 au trésor, monnaie juste, rien de créé ni de détruit. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leTauxPreleveCoffreEtPiecesPortees(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        neuf(serveur);
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest j = citoyen(helper, essai, "im_a");
            coffre(serveur, j.uuid(), 3_000L);
            ItemStack bourse = new ItemStack(EconomyRegistry.PURSE.get());
            CoinMath.decompose(1_000L).forEach((coin, n) -> Purse.add(bourse, coin, n));
            j.joueur().getInventory().add(bourse);
            pieces(j, 500L);
            helper.assertTrue(valeurPortee(j) == 1_500L, "1 500 portés, vu " + valeurPortee(j));
            long avant = tresor(serveur);
            j.clesRecues();

            TownTaxes.get(serveur).setNextWealthPercent(2);
            clore(helper);

            long pris = tresor(serveur) - avant;
            helper.assertTrue(pris == 80L, "2 % de (4 500 - 500) au trésor, vu " + pris);
            helper.assertTrue(valeurPortee(j) + auCoffre(serveur, j) == 4_420L,
                    "le joueur a le reste : " + valeurPortee(j) + " portés, " + auCoffre(serveur, j) + " au coffre");
            helper.assertTrue(preleves(serveur, j.uuid()).equals(List.of(80L)), "lignes " + preleves(serveur, j.uuid()));
            helper.assertTrue(j.clesRecues().contains(AVIS), "le joueur est prévenu");
            TownLevyData.Day jour = TownLevyData.get(serveur).day(aujourdhui()).orElseThrow();
            helper.assertTrue(jour.percent() == 2 && jour.taken() == 80L, "jour " + jour.percent() + " " + jour.taken());
            helper.succeed();
        }
    }

    /** 500 tout compris : rien ; 519 à 5 % : moins d'un cuivre, rien non plus ; 520 : un. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void sousLeSeuilRien(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        neuf(serveur);
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest a = citoyen(helper, essai, "im_s");
            JoueurDeTest b = citoyen(helper, essai, "im_t");
            JoueurDeTest c = citoyen(helper, essai, "im_u");
            coffre(serveur, a.uuid(), 300L);
            pieces(a, 200L);
            coffre(serveur, b.uuid(), 300L);
            pieces(b, 219L);
            coffre(serveur, c.uuid(), 300L);
            pieces(c, 220L);
            long avant = tresor(serveur);
            TownTaxes.get(serveur).setNextWealthPercent(5);
            clore(helper);
            helper.assertTrue(valeurPortee(a) + auCoffre(serveur, a) == 500L, "500 : rien");
            helper.assertTrue(valeurPortee(b) + auCoffre(serveur, b) == 519L, "519 : rien (arrondi au cuivre inférieur)");
            helper.assertTrue(valeurPortee(c) + auCoffre(serveur, c) == 519L, "520 : un cuivre");
            helper.assertTrue(tresor(serveur) - avant == 1L, "trésor " + (tresor(serveur) - avant));
            helper.succeed();
        }
    }

    /** La caisse d'un étal et le trésor ne sont pas imposés. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void etalTresorEtCaissesExempts(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        neuf(serveur);
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest proprio = citoyen(helper, essai, "im_p");
            poserEtVerifier(helper, proprio, BLOC);
            MarketStallBlockEntity etal = entite(helper, BLOC);
            etal.addCash(Coin.GOLD, 50L);
            long caisse = etal.cashValue();
            TreasuryAccount.get(serveur).add(Coin.GOLD, 100L);
            long avant = tresor(serveur);
            TownTaxes.get(serveur).setNextWealthPercent(5);
            clore(helper);
            helper.assertTrue(etal.cashValue() == caisse && caisse > 500L, "la caisse ne bouge pas : " + etal.cashValue());
            helper.assertTrue(tresor(serveur) == avant, "le trésor ne se prélève pas : " + (tresor(serveur) - avant));
            etal.removeCash(Coin.GOLD, 50L);
            TreasuryAccount.get(serveur).remove(Coin.GOLD, 100L);
            helper.succeed();
        }
    }

    /**
     * Des pièces au curseur, dans la grille 2 x 2 et dans un échange en cours : tout revient avant le calcul, l'échange
     * s'annule, et chaque cuivre est imposé une fois.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leCurseurEtLEchangeComptent(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        neuf(serveur);
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest a = citoyen(helper, essai, "im_c");
            JoueurDeTest b = citoyen(helper, essai, "im_d");
            JoueurDeTest c = citoyen(helper, essai, "im_e");
            // A : 500 en vrac, 1 000 dans l'échange, puis 500 au curseur et 500 dans la grille (2 500).
            ServerPlayer pa = a.joueur();
            pa.getInventory().setItem(0, pile(Coin.GOLD, 10));
            pa.getInventory().setItem(1, pile(Coin.GOLD, 5));
            b.joueur().getInventory().setItem(0, pile(Coin.GOLD, 6));
            helper.assertTrue(TradeService.request(pa, b.joueur()) == TradeService.RequestResult.SENT, "demande");
            helper.assertTrue(TradeService.accept(b.joueur(), pa) == TradeService.RequestResult.ACCEPTED, "accord");
            helper.assertTrue(pa.containerMenu instanceof TradeMenu, "la fenêtre d'échange");
            pa.containerMenu.clicked(TradeMenu.slotOfInventory(0), 0, ClickType.QUICK_MOVE, pa);
            b.joueur().containerMenu.clicked(TradeMenu.slotOfInventory(0), 0, ClickType.QUICK_MOVE, b.joueur());
            helper.assertTrue(valeurPortee(a) == 500L && valeurPortee(b) == 0L,
                    "posés dans l'échange : " + valeurPortee(a) + ", " + valeurPortee(b));
            pa.containerMenu.setCarried(pile(Coin.GOLD, 5));
            pa.inventoryMenu.getSlot(1).set(pile(Coin.GOLD, 5));
            // C : sans autre écran, 1 000 au curseur de l'inventaire et 1 000 dans sa grille.
            ServerPlayer pc = c.joueur();
            pc.inventoryMenu.setCarried(pile(Coin.GOLD, 10));
            pc.inventoryMenu.getSlot(2).set(pile(Coin.GOLD, 10));
            long avant = tresor(serveur);

            TownTaxes.get(serveur).setNextWealthPercent(2);
            clore(helper);

            helper.assertTrue(TradeService.sessionOf(a.uuid()) == null && TradeService.sessionOf(b.uuid()) == null,
                    "l'échange est annulé");
            helper.assertTrue(pa.containerMenu == pa.inventoryMenu, "la fenêtre est fermée");
            helper.assertTrue(pa.inventoryMenu.getCarried().isEmpty() && !pa.inventoryMenu.getSlot(1).hasItem()
                    && !pc.inventoryMenu.getSlot(2).hasItem(), "curseur et grille vidés dans l'inventaire");
            helper.assertTrue(valeurPortee(a) == 2_460L, "A : 2 500 - 40, vu " + valeurPortee(a));
            helper.assertTrue(valeurPortee(b) == 598L, "B : 600 - 2, vu " + valeurPortee(b));
            helper.assertTrue(valeurPortee(c) == 1_970L, "C : 2 000 - 30, vu " + valeurPortee(c));
            helper.assertTrue(tresor(serveur) - avant == 72L, "trésor " + (tresor(serveur) - avant));
            helper.succeed();
        }
    }

    /** 0 vers 2 : rien avant minuit, une ligne au registre, une annonce, le prélèvement à la clôture. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leChangementAttendMinuitPuisSAnnonce(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        neuf(serveur);
        Announcements.get(serveur).resetForTests();
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest maire = citoyen(helper, essai, "im_m");
            RoleSavedData.get(serveur).book().appointMayor(maire.uuid());
            JoueurDeTest j = citoyen(helper, essai, "im_n");
            coffre(serveur, j.uuid(), 3_000L);
            TownTaxes taxes = TownTaxes.get(serveur);
            long dernier = TownRecord.get(serveur).lastSeq();
            long avant = tresor(serveur);

            helper.assertTrue(TownHallCommands.setWealthTax(j.joueur().createCommandSourceStack(), taxes, 2, "")
                    == TownHallCommands.Result.NOT_ALLOWED, "un citoyen est refusé");
            helper.assertTrue(TownHallCommands.setWealthTax(maire.joueur().createCommandSourceStack(), taxes, 6, "")
                    == TownHallCommands.Result.OUT_OF_RANGE, "6 % dépasse le maximum de l'équipe");
            helper.assertTrue(TownRecord.get(serveur).lastSeq() == dernier, "un refus n'écrit rien");
            helper.assertTrue(serveur.getCommands().performPrefixedCommand(maire.joueur().createCommandSourceStack(),
                    "townhall tax wealth 2 pour le port") == 1, "le maire fixe 2 %");

            helper.assertTrue(taxes.wealthPercent() == 0 && auCoffre(serveur, j) == 3_000L && tresor(serveur) == avant,
                    "rien avant minuit");
            TownRecord.Entry ligne = TownRecord.get(serveur).latest(1).get(0);
            helper.assertTrue(ligne.subject().equals(RecordSubject.WEALTH_TAX.name())
                    && RecordText.line(ligne).contains("Impôt sur les coffres-forts : 0 % → 2 % (dès demain)")
                    && ligne.reason().equals("pour le port"), "ligne : " + RecordText.line(ligne));
            helper.assertTrue(AnnouncementTexts.forDecision(ligne).isPresent(), "la décision s'annonce");
            helper.assertTrue(Announcements.get(serveur).latest()
                    .map(a -> a.title().equals("Impôt sur les coffres-forts")).orElse(false), "annonce publiée");

            clore(helper);
            helper.assertTrue(taxes.wealthPercent() == 2 && auCoffre(serveur, j) == 2_950L
                    && tresor(serveur) - avant == 50L, "2 % de 2 500 à la clôture : " + auCoffre(serveur, j));
            helper.succeed();
        }
    }

    /** Sans maire, le taux fixé continue de s'appliquer. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void sansMaireLImpotContinue(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        neuf(serveur);
        RoleSavedData.get(serveur).book().removeMayor();
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest j = citoyen(helper, essai, "im_v");
            coffre(serveur, j.uuid(), 1_500L);
            TownTaxes.get(serveur).setNextWealthPercent(3);
            clore(helper);
            helper.assertTrue(auCoffre(serveur, j) == 1_470L, "3 % de 1 000, vu " + auCoffre(serveur, j));
            helper.succeed();
        }
    }

    /** La même nuit ne prélève pas deux fois. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneSecondeClotureNeReprendRien(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        neuf(serveur);
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest j = citoyen(helper, essai, "im_w");
            coffre(serveur, j.uuid(), 10_500L);
            TownTaxes.get(serveur).setNextWealthPercent(2);
            InvoiceRegistry factures = factures();
            long minuit = apresMinuit(aujourdhui());
            helper.assertTrue(DailyDebit.closeDueDays(serveur, factures, new Payroll(), minuit) == 1, "clôture");
            helper.assertTrue(auCoffre(serveur, j) == 10_300L, "200 pris : " + auCoffre(serveur, j));
            helper.assertTrue(DailyDebit.closeDueDays(serveur, factures, new Payroll(), minuit) == 0, "déjà clos");
            helper.assertTrue(auCoffre(serveur, j) == 10_300L && preleves(serveur, j.uuid()).equals(List.of(200L)),
                    "une seule fois : " + preleves(serveur, j.uuid()));
            helper.succeed();
        }
    }

    /** Le bouton « Prélèvements » du coffre-fort dit l'historique dans le tchat. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leBoutonPrelevementsDitLHistorique(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        neuf(serveur);
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest j = citoyen(helper, essai, "im_b");
            ServerPlayer p = j.joueur();
            ItemStack objet = new ItemStack(EconomyRegistry.SAFE_ITEM.get());
            p.setItemInHand(InteractionHand.MAIN_HAND, objet);
            BlockPos sol = helper.absolutePos(BLOC.below());
            objet.useOn(new UseOnContext(p.serverLevel(), p, InteractionHand.MAIN_HAND, objet,
                    new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false)));
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            CoinMath.decompose(3_000L).forEach((coin, n) -> SafeAccounts.get(serveur).deposit(j.uuid(), coin, n));
            clicDroit(helper, j, BLOC);
            helper.assertTrue(p.containerMenu instanceof SafeMenu, "le coffre-fort devait s'ouvrir");
            j.clesRecues();
            p.containerMenu.clickMenuButton(p, SafeMenu.LEVIES_BUTTON);
            helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.safe.levies.none"), "rien encore");

            TownTaxes.get(serveur).setNextWealthPercent(2);
            clore(helper);
            // La levée ferme l'écran ouvert : on le rouvre.
            clicDroit(helper, j, BLOC);
            helper.assertTrue(p.containerMenu instanceof SafeMenu, "rouvert");
            j.clesRecues();
            p.containerMenu.clickMenuButton(p, SafeMenu.LEVIES_BUTTON);
            List<String> cles = j.clesRecues();
            helper.assertTrue(cles.contains("message.oneforallsurvival.safe.levies.title")
                    && cles.contains("message.oneforallsurvival.safe.levies.line"), "historique : " + cles);
            p.closeContainer();
            // Le bloc d'abord (son retrait efface l'emplacement noté), puis le compte.
            helper.setBlock(BLOC, net.minecraft.world.level.block.Blocks.AIR);
            neuf(serveur);
            helper.succeed();
        }
    }
}
