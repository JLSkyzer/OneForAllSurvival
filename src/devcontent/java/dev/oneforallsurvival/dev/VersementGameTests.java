package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.townhall.desk.DeskAction.PAY_PLAYER;

import dev.oneforallsurvival.economy.EconomyLedger;
import dev.oneforallsurvival.economy.HeldGoods;
import dev.oneforallsurvival.economy.SafeAccounts;
import dev.oneforallsurvival.economy.town.TreasuryLedger;
import dev.oneforallsurvival.townhall.RecordSubject;
import dev.oneforallsurvival.townhall.TownRecord;
import dev.oneforallsurvival.townhall.desk.TownDesk;
import dev.oneforallsurvival.townhall.desk.TownDesk.Result;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le versement du trésor à un joueur (lot M2, tâche 3) : tout ou rien, rien de créé, présent ou absent, le bénéficiaire
 * nommé aux registres. Le trésor est celui du serveur : un lot à lui, des essais qui tiennent dans leur tic.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class VersementGameTests {

    private static final String LOT = "maire_versement";
    private static final String AVIS = "message.oneforallsurvival.townhall.paid";
    private static final String ALERTE = "message.oneforallsurvival.townhall.spend_alert";

    private VersementGameTests() {}

    private static Result verser(JoueurDeTest maire, String nom, long montant, String motif) {
        return TownDesk.apply(maire.joueur(), PAY_PLAYER, nom, montant, "", motif);
    }

    private static String nom(JoueurDeTest j) {
        return j.joueur().getGameProfile().getName();
    }

    /** La monnaie revient au trésor ; trop cher, nul ou négatif : rien ne bouge. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leVersementEstToutOuRienEtNeCreeRien(GameTestHelper helper) {
        try (BureauEssai e = new BureauEssai(helper)) {
            JoueurDeTest maire = e.maire("ve_m");
            JoueurDeTest b = e.citoyen("ve_b");
            e.tresorEnOr(10L);
            e.ouvrirBureau(maire);
            long ligne = e.dernier();
            helper.assertTrue(verser(maire, nom(b), 1_001, "trop") == Result.INSUFFICIENT, "trésor insuffisant");
            helper.assertTrue(verser(maire, nom(b), 0, "nul") == Result.BAD_VALUE, "montant nul");
            helper.assertTrue(verser(maire, nom(b), -5, "négatif") == Result.BAD_VALUE, "montant négatif");
            helper.assertTrue(e.tresor().total() == 1_000L && BureauEssai.porte(b) == 0L && e.dernier() == ligne,
                    "rien n'a bougé");

            b.clesRecues();
            helper.assertTrue(verser(maire, nom(b), 35, "le port") == Result.DONE, "versé");
            helper.assertTrue(e.tresor().total() == 965L, "trésor débité de 35 exactement : " + e.tresor().total());
            helper.assertTrue(BureauEssai.porte(b) == 35L, "35 reçus : " + BureauEssai.porte(b));
            helper.assertTrue(b.clesRecues().contains(AVIS), "bénéficiaire prévenu");
            helper.succeed();
        }
    }

    /** Un absent reçoit comme un salaire : coffre-fort, sinon en attente ; l'avis l'attend à sa connexion. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unAbsentRecoitSaPrimeCommeUnSalaire(GameTestHelper helper) {
        try (BureauEssai e = new BureauEssai(helper)) {
            JoueurDeTest maire = e.maire("ab_m");
            JoueurDeTest coffre = e.citoyen("ab_c");
            JoueurDeTest sans = e.citoyen("ab_s");
            UUID avecCoffre = coffre.uuid();
            ImpotGameTests.coffre(e.serveur(), avecCoffre, 50L);
            String nomCoffre = nom(coffre);
            String nomSans = nom(sans);
            coffre.quitter();
            sans.quitter();
            e.tresorEnOr(10L);
            e.ouvrirBureau(maire);

            helper.assertTrue(verser(maire, nomCoffre.toUpperCase(Locale.ROOT), 100, "prime") == Result.DONE,
                    "versé à un absent, casse ignorée");
            helper.assertTrue(verser(maire, nomSans, 60, "prime") == Result.DONE, "versé à un absent sans coffre");
            helper.assertTrue(e.tresor().total() == 840L, "trésor " + e.tresor().total());
            helper.assertTrue(SafeAccounts.get(e.serveur()).total(avecCoffre) == 150L, "au coffre-fort");
            long attente = BureauEssai.valeur(HeldGoods.get(e.serveur()).pendingCoins(sans.uuid()));
            helper.assertTrue(attente == 60L, "en attente : " + attente);

            JoueurDeTest retour = e.citoyenNomme(nomCoffre);
            helper.assertTrue(retour.messagesALaConnexion().contains(AVIS), "avis à la connexion : "
                    + retour.messagesALaConnexion());
            retour.quitter();
            JoueurDeTest encore = e.citoyenNomme(nomCoffre);
            helper.assertTrue(!encore.messagesALaConnexion().contains(AVIS), "l'avis n'est dit qu'une fois");
            ImpotGameTests.neuf(e.serveur());
            helper.succeed();
        }
    }

    /** Un nom jamais venu, vide, ou porté par deux absents : refus, trésor intact. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unNomInconnuEstRefuse(GameTestHelper helper) {
        try (BureauEssai e = new BureauEssai(helper)) {
            JoueurDeTest maire = e.maire("in_m");
            JoueurDeTest a = e.citoyenNomme("Amb_" + e.sfx);
            JoueurDeTest b = e.citoyenNomme("amb_" + e.sfx);
            a.quitter();
            b.quitter();
            e.tresorEnOr(10L);
            e.ouvrirBureau(maire);
            long ligne = e.dernier();
            for (String nom : new String[] {"personne_" + e.sfx, "", "   ", "AMB_" + e.sfx}) {
                Result r = verser(maire, nom, 10, "qui ?");
                helper.assertTrue(r == Result.NOT_FOUND, "« " + nom + " » : " + r);
            }
            helper.assertTrue(e.tresor().total() == 1_000L && e.dernier() == ligne, "rien n'a bougé");
            helper.succeed();
        }
    }

    /** Registre public, registre du trésor et journal de l'économie nomment le bénéficiaire. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leRegistreNommeLeBeneficiaire(GameTestHelper helper) {
        try (BureauEssai e = new BureauEssai(helper)) {
            JoueurDeTest maire = e.maire("rn_m");
            JoueurDeTest b = e.citoyen("rn_b");
            e.tresorEnOr(10L);
            e.ouvrirBureau(maire);
            String motif = "halle " + e.sfx;
            long avant = e.dernier();
            helper.assertTrue(verser(maire, nom(b), 40, motif) == Result.DONE, "versé");

            TownRecord.Entry ligne = e.tete();
            helper.assertTrue(ligne.seq() == avant + 1 && ligne.subject().equals(RecordSubject.TREASURY_SPEND.name())
                    && ligne.amount() == 40L && b.uuid().equals(ligne.beneficiary())
                    && nom(b).equals(ligne.beneficiaryName()) && ligne.reason().equals(motif), "registre : " + ligne);
            TreasuryLedger.Line tresor = e.tresor().ledger().page(0).get(0);
            helper.assertTrue(tresor.kind() == TreasuryLedger.Kind.SPEND && tresor.amount() == 40L
                    && maire.uuid().equals(tresor.actor()) && tresor.reason().contains(nom(b))
                    && tresor.reason().contains(motif), "registre du trésor : " + tresor);
            helper.assertTrue(EconomyLedger.get(e.serveur()).entries(0).stream().anyMatch(
                    l -> l.amount() == 40L && l.reason().contains(nom(b)) && l.reason().contains(motif)),
                    "journal de l'économie");
            helper.succeed();
        }
    }

    /** Au seuil d'alerte, l'équipe connectée est prévenue, comme pour un retrait. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unGrosVersementAlerteLEquipe(GameTestHelper helper) {
        try (BureauEssai e = new BureauEssai(helper)) {
            JoueurDeTest maire = e.maire("gr_m");
            JoueurDeTest chef = e.equipe("gr_e");
            JoueurDeTest b = e.citoyen("gr_b");
            e.tresorEnOr(20L);
            e.ouvrirBureau(maire);
            chef.clesRecues();
            helper.assertTrue(verser(maire, nom(b), 1_000, "grande prime") == Result.DONE, "versé");
            helper.assertTrue(chef.clesRecues().contains(ALERTE), "équipe prévenue");
            helper.assertTrue(!b.clesRecues().contains(ALERTE), "le citoyen ne l'est pas");
            helper.succeed();
        }
    }
}
