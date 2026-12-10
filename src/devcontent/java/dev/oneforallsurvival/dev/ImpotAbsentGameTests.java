package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.EtalStockGameTests.valeurPortee;
import static dev.oneforallsurvival.dev.ImpotGameTests.apresMinuit;
import static dev.oneforallsurvival.dev.ImpotGameTests.auCoffre;
import static dev.oneforallsurvival.dev.ImpotGameTests.aujourdhui;
import static dev.oneforallsurvival.dev.ImpotGameTests.clore;
import static dev.oneforallsurvival.dev.ImpotGameTests.coffre;
import static dev.oneforallsurvival.dev.ImpotGameTests.factures;
import static dev.oneforallsurvival.dev.ImpotGameTests.neuf;
import static dev.oneforallsurvival.dev.ImpotGameTests.pieces;
import static dev.oneforallsurvival.dev.ImpotGameTests.preleves;
import static dev.oneforallsurvival.dev.ImpotGameTests.suffixe;
import static dev.oneforallsurvival.dev.ImpotGameTests.tresor;

import dev.oneforallsurvival.dev.EtalStockGameTests.Essai;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.HeldGoods;
import dev.oneforallsurvival.economy.debit.DailyDebit;
import dev.oneforallsurvival.economy.payroll.Payroll;
import dev.oneforallsurvival.townhall.TownTaxes;
import java.util.List;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'impôt et les absents (lot M2, tâche 1), par de vrais départs et de vrais retours : le coffre et l'attente à minuit,
 * les pièces portées à la connexion, un prélèvement par jour manqué, le seuil compté une fois, rien pour un nouveau venu.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class ImpotAbsentGameTests {

    private static final String LOT = "maire_impot_absent";
    private static final String AVIS = "message.oneforallsurvival.townhall.levy";
    private static final Vec3 ICI = new Vec3(4.5, 0, 4.5);

    private ImpotAbsentGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        neuf(level.getServer());
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        neuf(level.getServer());
    }

    /** Le retour d'un joueur parti : son inventaire est celui de son départ. */
    private static JoueurDeTest revenir(GameTestHelper helper, String nom) {
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(ICI), false, p -> {});
        j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        return j;
    }

    /** Coffre à minuit, pièces portées au retour : le seuil n'est compté qu'une fois. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unAbsentPaieSonCoffreAMinuitSesPiecesALaConnexion(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        neuf(serveur);
        try (Essai essai = new Essai(helper)) {
            String petit = "ab_a_" + suffixe();
            String grand = "ab_b_" + suffixe();
            JoueurDeTest a = essai.joueur(petit);
            JoueurDeTest b = essai.joueur(grand);
            pieces(a, 1_000L);
            pieces(b, 1_000L);
            coffre(serveur, a.uuid(), 300L);
            coffre(serveur, b.uuid(), 2_000L);
            a.quitter();
            b.quitter();
            long avant = tresor(serveur);
            TownTaxes.get(serveur).setNextWealthPercent(2);
            clore(helper);
            helper.assertTrue(auCoffre(serveur, a) == 300L && auCoffre(serveur, b) == 1_970L,
                    "à minuit, les coffres : " + auCoffre(serveur, a) + ", " + auCoffre(serveur, b));
            helper.assertTrue(tresor(serveur) - avant == 30L, "30 au trésor à minuit");

            JoueurDeTest a2 = revenir(helper, petit);
            JoueurDeTest b2 = revenir(helper, grand);
            try {
                helper.assertTrue(valeurPortee(a2) == 984L, "2 % de (1 300 - 500) : 16 ; porté " + valeurPortee(a2));
                helper.assertTrue(valeurPortee(b2) == 980L, "2 % de (3 000 - 500) - 30 : 20 ; porté " + valeurPortee(b2));
                helper.assertTrue(tresor(serveur) - avant == 66L, "trésor " + (tresor(serveur) - avant));
                helper.assertTrue(preleves(serveur, b2.uuid()).equals(List.of(20L, 30L)),
                        "lignes " + preleves(serveur, b2.uuid()));
            } finally {
                a2.quitter();
                b2.quitter();
            }
            helper.succeed();
        }
    }

    /** L'attente imposée à minuit puis livrée à la connexion n'est pas reprise. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lAttenteDejaImposeeNEstPasRetaxeeALaLivraison(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        neuf(serveur);
        try (Essai essai = new Essai(helper)) {
            String nom = "ab_c_" + suffixe();
            JoueurDeTest j = essai.joueur(nom);
            j.quitter();
            HeldGoods.get(serveur).addPending(j.uuid(), List.<ItemStack>of(), CoinMath.decompose(3_000L));
            long avant = tresor(serveur);
            TownTaxes.get(serveur).setNextWealthPercent(2);
            clore(helper);
            helper.assertTrue(tresor(serveur) - avant == 50L, "50 sur l'attente");

            JoueurDeTest retour = revenir(helper, nom);
            try {
                helper.assertTrue(valeurPortee(retour) == 2_950L, "livré entier, porté " + valeurPortee(retour));
                helper.assertTrue(tresor(serveur) - avant == 50L, "rien de plus : " + (tresor(serveur) - avant));
            } finally {
                retour.quitter();
            }
            helper.succeed();
        }
    }

    /** Trois nuits passées au loin : trois prélèvements au retour, le plus ancien d'abord, une seule fois. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void troisJoursManquesTroisPrelevements(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        neuf(serveur);
        helper.assertTrue(EconomyConfig.payMaxMissedDays() >= 3, "au moins trois jours rattrapés");
        try (Essai essai = new Essai(helper)) {
            String nom = "ab_d_" + suffixe();
            JoueurDeTest j = essai.joueur(nom);
            pieces(j, 10_000L);
            j.quitter();
            long avant = tresor(serveur);
            TownTaxes.get(serveur).setNextWealthPercent(2);
            int clos = DailyDebit.closeDueDays(serveur, factures(), new Payroll(),
                    apresMinuit(aujourdhui().plusDays(2)));
            helper.assertTrue(clos == 3, "trois jours, vu " + clos);

            JoueurDeTest retour = revenir(helper, nom);
            try {
                // 190, puis 186, puis 182.
                helper.assertTrue(valeurPortee(retour) == 9_442L, "porté " + valeurPortee(retour));
                helper.assertTrue(preleves(serveur, retour.uuid()).equals(List.of(182L, 186L, 190L)),
                        "lignes " + preleves(serveur, retour.uuid()));
                helper.assertTrue(tresor(serveur) - avant == 558L, "trésor " + (tresor(serveur) - avant));
            } finally {
                retour.quitter();
            }
            // Un second retour le même jour ne reprend rien.
            JoueurDeTest encore = revenir(helper, nom);
            try {
                helper.assertTrue(valeurPortee(encore) == 9_442L, "une seule fois : " + valeurPortee(encore));
            } finally {
                encore.quitter();
            }
            helper.succeed();
        }
    }

    /** Arrivé après les prélèvements : il ne paie rien du passé. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unNouveauVenuNePaiePasLePasse(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        neuf(serveur);
        TownTaxes.get(serveur).setNextWealthPercent(2);
        int clos = DailyDebit.closeDueDays(serveur, factures(), new Payroll(), apresMinuit(aujourdhui().plusDays(2)));
        helper.assertTrue(clos == 3, "trois jours passés avant son arrivée");
        try (Essai essai = new Essai(helper)) {
            long avant = tresor(serveur);
            JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), "ab_e_" + suffixe(), helper.absoluteVec(ICI),
                    false, p -> p.getInventory().add(new ItemStack(Coin.GOLD.item(), 50)));
            try {
                helper.assertTrue(valeurPortee(j) >= 5_000L, "rien de pris, porté " + valeurPortee(j));
                helper.assertTrue(tresor(serveur) == avant && preleves(serveur, j.uuid()).isEmpty(),
                        "aucune ligne : " + preleves(serveur, j.uuid()));
            } finally {
                j.quitter();
            }
            helper.succeed();
        }
    }

    /** Ce qui a été pris à minuit s'annonce à la connexion ; rien de pris, rien à dire. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lAvisArriveALaConnexion(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        neuf(serveur);
        try (Essai essai = new Essai(helper)) {
            String riche = "ab_f_" + suffixe();
            String pauvre = "ab_g_" + suffixe();
            JoueurDeTest r = essai.joueur(riche);
            JoueurDeTest p = essai.joueur(pauvre);
            coffre(serveur, r.uuid(), 3_000L);
            coffre(serveur, p.uuid(), 100L);
            r.quitter();
            p.quitter();
            TownTaxes.get(serveur).setNextWealthPercent(2);
            clore(helper);
            JoueurDeTest r2 = revenir(helper, riche);
            JoueurDeTest p2 = revenir(helper, pauvre);
            try {
                helper.assertTrue(r2.messagesALaConnexion().contains(AVIS), "avis : " + r2.messagesALaConnexion());
                helper.assertTrue(!p2.messagesALaConnexion().contains(AVIS), "rien à qui n'a rien payé");
            } finally {
                r2.quitter();
                p2.quitter();
            }
            helper.succeed();
        }
    }
}
