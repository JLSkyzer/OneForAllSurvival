package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.EtalStockGameTests.clicDroit;
import static dev.oneforallsurvival.dev.EtalStockGameTests.donner;
import static dev.oneforallsurvival.dev.EtalStockGameTests.entite;
import static dev.oneforallsurvival.dev.EtalStockGameTests.poserEtVerifier;
import static dev.oneforallsurvival.dev.EtalStockGameTests.valeurPortee;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.dev.EtalStockGameTests.Essai;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.EconomyCalendar;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.debit.DailyDebit;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry;
import dev.oneforallsurvival.economy.payroll.Payroll;
import dev.oneforallsurvival.economy.stall.MarketStallBlockEntity;
import dev.oneforallsurvival.economy.stall.StallActionPacket;
import dev.oneforallsurvival.economy.stall.StallOffer;
import dev.oneforallsurvival.economy.stall.StallResult;
import dev.oneforallsurvival.economy.stall.StallShopMenu;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import dev.oneforallsurvival.townhall.RecordAuthor;
import dev.oneforallsurvival.townhall.RecordSubject;
import dev.oneforallsurvival.townhall.RecordText;
import dev.oneforallsurvival.townhall.TownHallCommands;
import dev.oneforallsurvival.townhall.TownRecord;
import dev.oneforallsurvival.townhall.TownTaxes;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La taxe sur les ventes fixée par le maire (lot M1, tâche 3) : elle vaut à partir du minuit qui suit, une seule fois,
 * dans les bornes, pour le maire et l'équipe seulement, et chaque décision entre au registre.
 *
 * <p>La taxe des étals est un réglage de la ville entière : deux lots à eux, rendus par {@code @AfterBatch}. Le premier
 * garde la décision en attente pendant des tics et tient donc seul le droit de toucher aux taxes du serveur ; les autres
 * essais de son lot jouent sur des taxes détachées. Les lignes du registre se lisent en tête, jamais par un compte.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class TaxeVentesGameTests {

    private static final String LOT = "maire_taxe_ventes";
    private static final String LOT_B = "maire_taxe_ventes_b";
    private static final String KEY = "command.oneforallsurvival.townhall.";
    private static final BlockPos ETAL = new BlockPos(1, 0, 1);
    private static final long PRIX = 40L;
    private static final long MINUTE = 60_000L;

    private static Optional<UUID> maireAvant = Optional.empty();
    private static Essai essaiAuLong;

    private TaxeVentesGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        preparer(level.getServer());
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        rendre(level.getServer());
    }

    @BeforeBatch(batch = LOT_B)
    public static void avantB(ServerLevel level) {
        preparer(level.getServer());
    }

    @AfterBatch(batch = LOT_B)
    public static void apresB(ServerLevel level) {
        rendre(level.getServer());
    }

    private static void preparer(MinecraftServer serveur) {
        maireAvant = RoleSavedData.get(serveur).book().mayor();
        TownTaxes.get(serveur).resetForTests();
    }

    private static void rendre(MinecraftServer serveur) {
        if (essaiAuLong != null) {
            essaiAuLong.close();
            essaiAuLong = null;
        }
        RoleBook livre = RoleSavedData.get(serveur).book();
        if (maireAvant.isPresent()) {
            livre.appointMayor(maireAvant.get());
        } else {
            livre.removeMayor();
        }
        TownTaxes.get(serveur).resetForTests();
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    private static String suffixe() {
        String s = Long.toString(System.nanoTime(), 36);
        return s.substring(Math.max(0, s.length() - 5));
    }

    private static RoleBook livre(GameTestHelper helper) {
        return RoleSavedData.get(helper.getLevel().getServer()).book();
    }

    private static JoueurDeTest citoyen(GameTestHelper helper, Essai essai, String court) {
        JoueurDeTest j = essai.joueur(court + "_" + suffixe());
        livre(helper).assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
        helper.assertTrue(!j.joueur().hasPermissions(2), "le joueur d'essai ne doit pas être de l'équipe");
        return j;
    }

    private static JoueurDeTest maire(GameTestHelper helper, Essai essai) {
        JoueurDeTest j = citoyen(helper, essai, "tx_m");
        livre(helper).appointMayor(j.uuid());
        return j;
    }

    private static int commande(MinecraftServer serveur, JoueurDeTest j, String commande) {
        return serveur.getCommands().performPrefixedCommand(j.joueur().createCommandSourceStack(), commande);
    }

    private static TownRecord.Entry tete(MinecraftServer serveur) {
        return TownRecord.get(serveur).latest(1).get(0);
    }

    /** Un étal qui vend 4 pains pour {@value #PRIX} cuivres, de quoi servir deux achats. */
    private static MarketStallBlockEntity etal(GameTestHelper helper, Essai essai) {
        JoueurDeTest proprio = citoyen(helper, essai, "tx_p");
        poserEtVerifier(helper, proprio, ETAL);
        MarketStallBlockEntity be = entite(helper, ETAL);
        be.stock().setStackInSlot(0, new ItemStack(Items.BREAD, 8));
        helper.assertTrue(be.setOffer(0, new StallOffer(new ItemStack(Items.BREAD), 4, PRIX)), "l'offre devait s'écrire");
        return be;
    }

    /** Un achat réel à l'étal : ce que le trésor a reçu, après contrôle que la caisse a le reste. */
    private static long achat(GameTestHelper helper, JoueurDeTest client, MarketStallBlockEntity be) {
        TreasuryAccount tresor = TreasuryAccount.get(helper.getLevel().getServer());
        long tresorAvant = tresor.total();
        long caisseAvant = be.cashValue();
        donner(client, Coin.COPPER, (int) PRIX);
        clicDroit(helper, client, ETAL);
        helper.assertTrue(client.joueur().containerMenu instanceof StallShopMenu, "la vitrine devait s'ouvrir");
        StallOffer offre = be.offers().get(0);
        StallResult resultat = StallActionPacket.apply(client.joueur(),
                StallActionPacket.buy(be.getBlockPos(), 0, offre.price(), offre.lot(), be.version()));
        helper.assertTrue(resultat == StallResult.DONE, "achat : " + resultat);
        helper.assertTrue(valeurPortee(client) == 0L, "les " + PRIX + " cuivres sont payés");
        client.joueur().closeContainer();
        long taxe = tresor.total() - tresorAvant;
        helper.assertTrue(be.cashValue() - caisseAvant == PRIX - taxe, "la caisse a le prix moins la taxe");
        return taxe;
    }

    private static LocalDate aujourdhui() {
        return EconomyCalendar.payDay(EconomyClock.now(), EconomyCalendar.configuredZone(), EconomyConfig.payHour());
    }

    private static long apresMinuit(LocalDate jour) {
        return EconomyCalendar.boundaryAfter(jour, EconomyCalendar.configuredZone(), EconomyConfig.payHour()) + MINUTE;
    }

    /** Un registre de factures détaché dont le dernier jour clos est la veille : le prochain minuit clôt aujourd'hui. */
    private static InvoiceRegistry factures() {
        InvoiceRegistry factures = InvoiceRegistry.load(new CompoundTag());
        factures.setLastDebitDay(aujourdhui().minusDays(1));
        return factures;
    }

    private static boolean annonce(Component c, String cle, Object... attendus) {
        if (c.getContents() instanceof TranslatableContents t && t.getKey().equals(cle)) {
            Object[] args = t.getArgs();
            boolean pareil = true;
            for (int i = 0; i < attendus.length; i++) {
                Object arg = args[args.length - attendus.length + i];
                pareil &= String.valueOf(arg).equals(String.valueOf(attendus[i]));
            }
            if (pareil) {
                return true;
            }
        }
        return c.getSiblings().stream().anyMatch(s -> annonce(s, cle, attendus));
    }

    // ---------------------------------------------------------------------------------------------
    // Lot A
    // ---------------------------------------------------------------------------------------------

    /**
     * Le maire fixe 5 % : des tics passent, la vente du jour n'est pas taxée ; au minuit la taxe entre, la vente suivante
     * paie 5 % au trésor ; une seconde clôture au même instant ne fait rien.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void laTaxeVautAuLendemainEtUneSeuleFois(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        Essai essai = new Essai(helper);
        essaiAuLong = essai;
        JoueurDeTest maire = maire(helper, essai);
        MarketStallBlockEntity be = etal(helper, essai);
        JoueurDeTest client = citoyen(helper, essai, "tx_c");
        TownTaxes taxes = TownTaxes.get(serveur);

        maire.composantsRecus();
        helper.assertTrue(commande(serveur, maire, "townhall tax sales 5 financer le port") == 1, "le maire fixe 5 %");
        helper.assertTrue(maire.composantsRecus().stream().anyMatch(c -> annonce(c, KEY + "sales_tax.set", 5)),
                "le maire lit que la taxe vaudra demain");
        helper.assertTrue(commande(serveur, maire, "townhall") == 1, "résumé de la ville");
        helper.assertTrue(maire.composantsRecus().stream().anyMatch(c -> annonce(c, KEY + "tax_next", 0, 5)),
                "le résumé dit « 0 % (demain : 5 %) »");

        helper.runAfterDelay(45, () -> {
            helper.assertTrue(taxes.salesPercent() == 0 && taxes.nextSalesPercent().equals(Optional.of(5)),
                    "rien n'entre avant minuit : " + taxes.salesPercent() + " puis " + taxes.nextSalesPercent());
            helper.assertTrue(achat(helper, client, be) == 0L, "la vente du jour même n'est pas taxée");

            InvoiceRegistry factures = factures();
            Payroll paie = new Payroll();
            long minuit = apresMinuit(aujourdhui());
            helper.assertTrue(DailyDebit.closeDueDays(serveur, factures, paie, minuit) == 1, "minuit clôt le jour");
            helper.assertTrue(taxes.salesPercent() == 5 && taxes.nextSalesPercent().isEmpty(),
                    "5 % en vigueur : " + taxes.salesPercent());
            long taxe = achat(helper, client, be);
            helper.assertTrue(taxe == 2L, "5 % de 40 cuivres au trésor, vu " + taxe);

            taxes.setNextSalesPercent(9);
            helper.assertTrue(DailyDebit.closeDueDays(serveur, factures, paie, minuit) == 0, "déjà clos");
            helper.assertTrue(taxes.salesPercent() == 5 && taxes.nextSalesPercent().equals(Optional.of(9)),
                    "la même nuit n'applique pas deux fois : " + taxes.salesPercent());
            helper.succeed();
        });
    }

    /** Au-delà du maximum (20), sous zéro ou motif invalide : refusé, rien d'écrit ; 20 pile passe. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void horsBorneRefuse(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        try (Essai essai = new Essai(helper)) {
            helper.assertTrue(EconomyConfig.salesTaxMaxPercent() == 20, "maximum par défaut");
            JoueurDeTest maire = maire(helper, essai);
            CommandSourceStack source = maire.joueur().createCommandSourceStack();
            TownTaxes taxes = TownTaxes.detached();
            long dernier = TownRecord.get(serveur).lastSeq();
            helper.assertTrue(TownHallCommands.setSalesTax(source, taxes, 21, "") == TownHallCommands.Result.OUT_OF_RANGE,
                    "21 refusé");
            helper.assertTrue(TownHallCommands.setSalesTax(source, taxes, -1, "") == TownHallCommands.Result.OUT_OF_RANGE,
                    "-1 refusé");
            helper.assertTrue(TownHallCommands.setSalesTax(source, taxes, 5, "§cgratuit")
                    == TownHallCommands.Result.BAD_REASON, "motif à mise en forme refusé");
            helper.assertTrue(commande(serveur, maire, "townhall tax sales 21") == 0, "refusé aussi par la commande");
            helper.assertTrue(TownRecord.get(serveur).lastSeq() == dernier && taxes.nextSalesPercent().isEmpty(),
                    "un refus n'écrit rien");
            helper.assertTrue(TownHallCommands.setSalesTax(source, taxes, 20, "") == TownHallCommands.Result.DONE
                    && taxes.nextSalesPercent().equals(Optional.of(20)), "20 pile passe");
            helper.succeed();
        }
    }

    /** Citoyen, ingénieur, tenant d'étal et faux joueur au nom du maire : refusés ; maire, équipe et console : oui. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void seulsLeMaireEtLEquipeFixentLaTaxeDesVentes(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest maire = maire(helper, essai);
            JoueurDeTest citoyen = citoyen(helper, essai, "tx_c");
            JoueurDeTest ingenieur = citoyen(helper, essai, "tx_i");
            livre(helper).assign(ingenieur.uuid(), RoleBook.ENGINEER_ROLE_ID);
            JoueurDeTest marchand = citoyen(helper, essai, "tx_p");
            poserEtVerifier(helper, marchand, ETAL);
            JoueurDeTest equipe = essai.equipe("tx_e_" + suffixe());
            CommandSourceStack faux = FakePlayerFactory
                    .get(helper.getLevel(), new GameProfile(maire.uuid(), "[Automate]")).createCommandSourceStack();

            TownTaxes taxes = TownTaxes.detached();
            long dernier = TownRecord.get(serveur).lastSeq();
            for (CommandSourceStack source : new CommandSourceStack[] {citoyen.joueur().createCommandSourceStack(),
                    ingenieur.joueur().createCommandSourceStack(), marchand.joueur().createCommandSourceStack(),
                    faux}) {
                helper.assertTrue(TownHallCommands.setSalesTax(source, taxes, 5, "")
                        == TownHallCommands.Result.NOT_ALLOWED, "refusé : " + source.getTextName());
            }
            helper.assertTrue(commande(serveur, citoyen, "townhall tax sales 5") == 0, "refusé par la commande");
            helper.assertTrue(TownRecord.get(serveur).lastSeq() == dernier && taxes.nextSalesPercent().isEmpty(),
                    "un refus n'écrit rien");

            for (CommandSourceStack source : new CommandSourceStack[] {maire.joueur().createCommandSourceStack(),
                    equipe.joueur().createCommandSourceStack(), serveur.createCommandSourceStack()}) {
                helper.assertTrue(TownHallCommands.setSalesTax(source, taxes, 5, "") == TownHallCommands.Result.DONE,
                        "permis : " + source.getTextName());
            }
            helper.assertTrue(tete(serveur).author().kind() == RecordAuthor.Kind.STAFF, "la console est l'équipe");
            helper.succeed();
        }
    }

    /** La décision est au registre : « 0 » vers « 5 », au motif donné, au nom du maire ; puis « 5 » vers « 8 ». */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneDecisionDeTaxeDesVentesEntreAuRegistre(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest maire = maire(helper, essai);
            CommandSourceStack source = maire.joueur().createCommandSourceStack();
            TownTaxes taxes = TownTaxes.detached();
            String motif = "financer le port " + suffixe();
            helper.assertTrue(TownHallCommands.setSalesTax(source, taxes, 5, motif) == TownHallCommands.Result.DONE, "5");
            TownRecord.Entry ligne = tete(serveur);
            helper.assertTrue(ligne.subject().equals(RecordSubject.SALES_TAX.name()) && ligne.before().equals("0")
                    && ligne.after().equals("5") && ligne.reason().equals(motif)
                    && ligne.author().kind() == RecordAuthor.Kind.MAYOR && maire.uuid().equals(ligne.author().id()),
                    "ligne : " + RecordText.line(ligne));
            helper.assertTrue(RecordText.line(ligne).contains("Taxe sur les ventes : 0 % → 5 % (dès demain)"),
                    "en clair : " + RecordText.line(ligne));
            helper.assertTrue(TownHallCommands.setSalesTax(source, taxes, 8, "") == TownHallCommands.Result.DONE, "8");
            helper.assertTrue(tete(serveur).before().equals("5") && tete(serveur).after().equals("8"),
                    "« avant » est la décision en attente : " + RecordText.line(tete(serveur)));
            helper.succeed();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Lot B
    // ---------------------------------------------------------------------------------------------

    /** Trois jours manqués (serveur éteint) : la décision entre une fois, et la vente qui suit la paie. */
    @GameTest(template = "test/plancher", batch = LOT_B)
    public static void rattrapageAppliqueUneFois(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest maire = maire(helper, essai);
            MarketStallBlockEntity be = etal(helper, essai);
            JoueurDeTest client = citoyen(helper, essai, "tx_c");
            TownTaxes taxes = TownTaxes.get(serveur);
            helper.assertTrue(commande(serveur, maire, "townhall tax sales 10") == 1, "10 % demain");

            int clos = DailyDebit.closeDueDays(serveur, factures(), new Payroll(), apresMinuit(aujourdhui().plusDays(2)));
            helper.assertTrue(clos == 3, "trois jours rattrapés, vu " + clos);
            helper.assertTrue(taxes.salesPercent() == 10 && taxes.nextSalesPercent().isEmpty(),
                    "10 % en vigueur : " + taxes.salesPercent());
            long taxe = achat(helper, client, be);
            helper.assertTrue(taxe == 4L, "10 % de 40 cuivres au trésor, vu " + taxe);
            helper.succeed();
        }
    }
}
