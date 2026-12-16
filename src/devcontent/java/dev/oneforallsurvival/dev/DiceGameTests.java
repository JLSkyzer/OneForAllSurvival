package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.casino.CasinoAccounts;
import dev.oneforallsurvival.casino.CasinoAlerts;
import dev.oneforallsurvival.casino.CasinoConfig;
import dev.oneforallsurvival.casino.CasinoLedger;
import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.casino.CasinoSelection;
import dev.oneforallsurvival.casino.ChipValue;
import dev.oneforallsurvival.casino.dice.DiceActionPacket;
import dev.oneforallsurvival.casino.dice.DiceDraw;
import dev.oneforallsurvival.casino.dice.DiceFootprint;
import dev.oneforallsurvival.casino.dice.DiceMenu;
import dev.oneforallsurvival.casino.dice.DiceRules;
import dev.oneforallsurvival.casino.dice.DiceStatePacket;
import dev.oneforallsurvival.casino.dice.DiceTable;
import dev.oneforallsurvival.casino.dice.DiceTableBlock;
import dev.oneforallsurvival.casino.dice.DiceTablePartBlock;
import dev.oneforallsurvival.casino.dice.DiceTables;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.function.IntSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le duel de dés, lot C5 (cahier du casino, feature 119, section 8) : pose reliée à un coffre, mise du défi, mise égale du second
 * joueur, deux dés par joueur tirés par le serveur, pot payé au plus grand total moins la commission du casino, égalité relancée,
 * abandon (délai, départ), offre expirée, comptes et registre (aucune pièce créée), réglages réservés aux gérants, paquets
 * menteurs, gains d'un absent, casse de la table, sauvegarde. Chaque essai a son casino et sa table ; les dés sont donnés au
 * lancer et le temps à {@code tickAt} (jamais un état global) parce que les essais d'un même lot tournent en parallèle.
 */
@GameTestHolder("casino")
@PrefixGameTestTemplate(false)
public final class DiceGameTests {

    private static final String LOT_A = "casino_c5a";
    private static final String LOT_B = "casino_c5b";
    private static final String LOT_C = "casino_c5c";
    private static final String LOT_ALERTE = "casino_c5_alerte";
    private static final BlockPos TABLE = new BlockPos(3, 0, 1);

    private DiceGameTests() {}

    private static CasinoGameTests.Essai nouvel(GameTestHelper helper) {
        return new CasinoGameTests.Essai(helper);
    }

    private static BlockPos abs(GameTestHelper helper) {
        return helper.absolutePos(TABLE);
    }

    private static GlobalPos globale(GameTestHelper helper) {
        return GlobalPos.of(helper.getLevel().dimension(), abs(helper));
    }

    private static DiceTables tables(GameTestHelper helper) {
        return DiceTables.get(helper.getLevel().getServer());
    }

    private static DiceTables.Entry entree(GameTestHelper helper) {
        return tables(helper).at(globale(helper)).orElseThrow(() -> new AssertionError("la table n'est pas notée"));
    }

    private static DiceTable table(GameTestHelper helper) {
        return entree(helper).table();
    }

    /** Des faces imposées, dans l'ordre. */
    private static IntSupplier des(int... faces) {
        Deque<Integer> file = new ArrayDeque<>();
        for (int f : faces) {
            file.add(f);
        }
        return file::removeFirst;
    }

    private static InteractionResult poserTable(GameTestHelper helper, JoueurDeTest poseur) {
        ServerPlayer p = poseur.joueur();
        ItemStack pile = new ItemStack(CasinoRegistry.DICE_TABLE_ITEM.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, pile);
        BlockPos sol = helper.absolutePos(TABLE.below());
        BlockHitResult tir = new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false);
        return pile.useOn(new UseOnContext(p.serverLevel(), p, InteractionHand.MAIN_HAND, pile, tir));
    }

    private static void tablePosee(GameTestHelper helper, JoueurDeTest chef) {
        InteractionResult r = poserTable(helper, chef);
        helper.assertTrue(r.consumesAction() && helper.getBlockState(TABLE).is(CasinoRegistry.DICE_TABLE.get()),
                "la table devait se poser : " + r);
    }

    private static BlockPos collision(GameTestHelper helper) {
        BlockState etat = helper.getLevel().getBlockState(abs(helper));
        return DiceFootprint.partOf(abs(helper), etat.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING));
    }

    private static void retirerTable(GameTestHelper helper) {
        helper.setBlock(TABLE, Blocks.AIR);
    }

    private static DiceTables.Outcome miser(GameTestHelper helper, JoueurDeTest j, ChipValue jeton, int nombre) {
        return tables(helper).bet(j.joueur(), globale(helper), jeton, nombre);
    }

    private static DiceTables.Outcome lancer(GameTestHelper helper, JoueurDeTest j, int... faces) {
        return tables(helper).throwDice(j.joueur(), globale(helper), des(faces));
    }

    private static void tic(GameTestHelper helper, long heure) {
        tables(helper).tickAt(helper.getLevel().getServer(), globale(helper), heure);
    }

    /** Un défi de 20 (4 jetons de 5) accepté par le second : le duel est lancé. */
    private static void duelAccepte(GameTestHelper helper, CasinoGameTests.Essai e, JoueurDeTest a, JoueurDeTest b) {
        e.donnerJetons(a, 0, 4, 0);
        e.donnerJetons(b, 0, 4, 0);
        helper.assertTrue(miser(helper, a, ChipValue.FIVE, 4) == DiceTables.Outcome.DONE, "le défi de 20");
        helper.assertTrue(table(helper).phase() == DiceTable.Phase.OFFER && table(helper).offered() == 20L, "offre de 20 ouverte");
        helper.assertTrue(miser(helper, b, ChipValue.FIVE, 4) == DiceTables.Outcome.DONE, "la mise égale");
        helper.assertTrue(table(helper).phase() == DiceTable.Phase.ROLLING, "le duel est lancé : " + table(helper).phase());
    }

    /** Fait payer le résultat affiché, à l'heure de l'échéance. */
    private static void payer(GameTestHelper helper) {
        helper.assertTrue(table(helper).phase() == DiceTable.Phase.RESULT, "résultat attendu : " + table(helper).phase());
        tic(helper, table(helper).deadline());
        helper.assertTrue(table(helper).phase() == DiceTable.Phase.IDLE, "la table repart au repos après le paiement");
    }

    // --- Pose et liaison ----------------------------------------------------------------------------

    /** Cahier : une table donnée par l'équipe se pose reliée au coffre du gérant ; 2 x 1 blocs. */
    @GameTest(template = "test/plancher", batch = LOT_A)
    public static void uneTablePoseeParUnGerantEstRelieeSurDeuxBlocs(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("dp_gerant");
            tablePosee(helper, gerant);
            helper.assertTrue(entree(helper).casino().equals(e.casino), "table reliée au casino du gérant : " + entree(helper).casino());
            BlockPos part = collision(helper);
            BlockState etat = helper.getLevel().getBlockState(part);
            helper.assertTrue(etat.is(CasinoRegistry.DICE_TABLE_PART.get()), "bloc de collision attendu en " + part);
            helper.assertTrue(DiceTablePartBlock.mainOf(part, etat).equals(abs(helper)), "la collision retrouve le bloc principal");
            helper.assertTrue(table(helper).percent() == CasinoConfig.defaultDiceCommission()
                    && table(helper).min() == CasinoConfig.defaultMinBet() && table(helper).max() == CasinoConfig.defaultMaxBet(),
                    "réglages d'une table neuve");
            retirerTable(helper);
            helper.assertTrue(helper.getLevel().getBlockState(part).isAir(), "la collision part avec le bloc principal");
            helper.succeed();
        }
    }

    /** Cahier : liée au coffre à la pose ; un opérateur sans statut doit retenir un coffre ; un citoyen ne pose pas. */
    @GameTest(template = "test/plancher", batch = LOT_A)
    public static void laPoseSuitLesReglesDeLiaison(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest chef = e.equipe("dl_chef");
            JoueurDeTest citoyen = e.citoyen("dl_citoyen");
            helper.assertTrue(!poserTable(helper, citoyen).consumesAction()
                    && !helper.getBlockState(TABLE).is(CasinoRegistry.DICE_TABLE.get()), "un citoyen sans statut ne pose pas");
            helper.assertTrue(!poserTable(helper, chef).consumesAction()
                    && !helper.getBlockState(TABLE).is(CasinoRegistry.DICE_TABLE.get()), "l'équipe sans coffre retenu : refusé");
            CasinoSelection.select(chef.uuid(), e.casino);
            helper.assertTrue(poserTable(helper, chef).consumesAction() && entree(helper).casino().equals(e.casino),
                    "avec le coffre retenu, la table est reliée à ce casino");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Une table ne se pose pas sans ses deux blocs libres. */
    @GameTest(template = "test/plancher", batch = LOT_A)
    public static void laTableExigeSonEmplacement(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("de_gerant");
            // Le bloc voisin, de chaque côté possible (la table s'étend d'un côté ou de l'autre), est plein : la pose est refusée.
            for (BlockPos voisin : List.of(TABLE.east(), TABLE.west())) {
                helper.setBlock(voisin, Blocks.STONE);
            }
            helper.assertTrue(!poserTable(helper, gerant).consumesAction()
                    && !helper.getBlockState(TABLE).is(CasinoRegistry.DICE_TABLE.get()), "un obstacle dans l'emprise refuse la pose");
            for (BlockPos voisin : List.of(TABLE.east(), TABLE.west())) {
                helper.setBlock(voisin, Blocks.AIR);
            }
            tablePosee(helper, gerant);
            retirerTable(helper);
            helper.succeed();
        }
    }

    // --- Le duel : mise, lancers, paiement -----------------------------------------------------------

    /**
     * Cahier : le plus grand total gagne le pot, la commission va au casino, le gagnant reçoit le reste ; aucune pièce n'est créée :
     * les jetons misés sortent de la circulation, le gain y entre, la différence est la commission restée au coffre.
     */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 200)
    public static void leGagnantRecoitLePotMoinsLaCommission(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("dw_gerant");
            tablePosee(helper, gerant);
            e.comptes().recordSale(e.casino, 100L);
            JoueurDeTest a = e.citoyen("dw_a");
            JoueurDeTest b = e.citoyen("dw_b");
            duelAccepte(helper, e, a, b);
            helper.assertTrue(e.jetons(a) == 0L && e.jetons(b) == 0L, "les jetons misés quittent les inventaires");
            long coffreAvant = e.comptes().total(e.casino);
            helper.assertTrue(lancer(helper, a, 6, 5) == DiceTables.Outcome.DONE, "a lance");
            helper.assertTrue(table(helper).phase() == DiceTable.Phase.ROLLING, "b n'a pas lancé");
            helper.assertTrue(lancer(helper, a, 1, 1) == DiceTables.Outcome.CANNOT_THROW, "pas de second lancer");
            helper.assertTrue(lancer(helper, b, 2, 3) == DiceTables.Outcome.DONE, "b lance");
            helper.assertTrue(table(helper).phase() == DiceTable.Phase.RESULT && table(helper).winner() == 0, "a gagne avec 11 contre 5");
            helper.assertTrue(e.jetons(a) == 0L, "rien n'est payé avant la fin du résultat");
            payer(helper);
            helper.assertTrue(e.jetons(a) == 38L && e.jetons(b) == 0L, "a reçoit 40 - 2 = 38, b perd : " + e.jetons(a) + " / " + e.jetons(b));
            CasinoAccounts c = e.comptes();
            helper.assertTrue(c.rounds(e.casino) == 1L && c.staked(e.casino) == 40L && c.paid(e.casino) == 38L,
                    "totaux : " + c.rounds(e.casino) + " / " + c.staked(e.casino) + " / " + c.paid(e.casino));
            helper.assertTrue(c.circulationUnits(e.casino) == 100L - 40L + 38L, "circulation = vendus - misés + payés : " + c.circulationUnits(e.casino));
            helper.assertTrue(c.total(e.casino) == coffreAvant, "le coffre ne gagne ni ne perd aucune pièce : " + c.total(e.casino));
            CasinoLedger.Line ligne = c.ledger(e.casino).latest(CasinoLedger.Kind.ROUND, 1).get(0);
            helper.assertTrue(ligne.detail().contains("pot 40") && ligne.detail().contains("commission 2")
                    && ligne.detail().contains("place 1"), "ligne du registre : " + ligne);
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Le second joueur peut gagner, et la commission suit le réglage du gérant (10 %). */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 200)
    public static void leSecondJoueurGagneAvecLaCommissionDuGerant(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("d2_gerant");
            tablePosee(helper, gerant);
            helper.assertTrue(tables(helper).setCommission(gerant.joueur(), globale(helper), 10) == DiceTables.Outcome.DONE,
                    "le gérant règle la commission à 10 %");
            JoueurDeTest a = e.citoyen("d2_a");
            JoueurDeTest b = e.citoyen("d2_b");
            duelAccepte(helper, e, a, b);
            lancer(helper, b, 6, 6);
            lancer(helper, a, 1, 2);
            payer(helper);
            helper.assertTrue(e.jetons(b) == 36L && e.jetons(a) == 0L, "b reçoit 40 - 4 = 36 : " + e.jetons(b));
            helper.assertTrue(e.comptes().paid(e.casino) == 36L && e.comptes().staked(e.casino) == 40L, "comptes");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : une égalité relance les deux joueurs, sans rien payer, avec un nouveau délai complet. */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 200)
    public static void uneEgaliteRelanceLeDuel(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("dt_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest a = e.citoyen("dt_a");
            JoueurDeTest b = e.citoyen("dt_b");
            duelAccepte(helper, e, a, b);
            lancer(helper, a, 3, 4);
            lancer(helper, b, 6, 1);
            helper.assertTrue(table(helper).phase() == DiceTable.Phase.TIE, "7 contre 7 : égalité");
            helper.assertTrue(e.comptes().rounds(e.casino) == 0L && e.jetons(a) == 0L && e.jetons(b) == 0L, "rien n'est payé");
            tic(helper, table(helper).deadline());
            helper.assertTrue(table(helper).phase() == DiceTable.Phase.ROLLING && table(helper).ties() == 1
                    && !table(helper).seat(0).thrown() && !table(helper).seat(1).thrown(), "les deux relancent");
            lancer(helper, b, 4, 4);
            lancer(helper, a, 2, 1);
            helper.assertTrue(table(helper).winner() == 1, "b gagne la relance");
            payer(helper);
            helper.assertTrue(e.jetons(b) == 38L, "b reçoit 38 : " + e.jetons(b));
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : le second doit mettre exactement la même mise ; le défi ne se change plus une fois accepté. */
    @GameTest(template = "test/plancher", batch = LOT_A, timeoutTicks = 200)
    public static void leSecondEgaleExactementLaMise(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("dm_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest a = e.citoyen("dm_a");
            JoueurDeTest b = e.citoyen("dm_b");
            JoueurDeTest c = e.citoyen("dm_c");
            e.donnerJetons(a, 0, 4, 0);
            e.donnerJetons(b, 30, 0, 2);
            e.donnerJetons(c, 5, 0, 0);
            helper.assertTrue(miser(helper, a, ChipValue.FIVE, 4) == DiceTables.Outcome.DONE, "défi de 20");
            helper.assertTrue(miser(helper, b, ChipValue.TWENTY_FIVE, 1) == DiceTables.Outcome.OVER_STAKE, "25 dépasse 20");
            helper.assertTrue(e.jetons(b) == 80L, "les jetons refusés ne sont pas pris");
            helper.assertTrue(miser(helper, b, ChipValue.ONE, 12) == DiceTables.Outcome.DONE
                    && table(helper).phase() == DiceTable.Phase.OFFER, "12 sur 20 : pas encore accepté");
            helper.assertTrue(miser(helper, b, ChipValue.ONE, 9) == DiceTables.Outcome.OVER_STAKE, "12 + 9 dépasse 20");
            helper.assertTrue(miser(helper, a, ChipValue.FIVE, 1) == DiceTables.Outcome.LOCKED, "le défi est verrouillé");
            helper.assertTrue(tables(helper).clear(a.joueur(), globale(helper)) == DiceTables.Outcome.LOCKED, "le défi ne se reprend plus");
            helper.assertTrue(miser(helper, c, ChipValue.ONE, 5) == DiceTables.Outcome.FULL, "une troisième personne est refusée");
            helper.assertTrue(tables(helper).clear(b.joueur(), globale(helper)) == DiceTables.Outcome.DONE && e.jetons(b) == 80L,
                    "le second reprend ses 12");
            helper.assertTrue(miser(helper, b, ChipValue.ONE, 20) == DiceTables.Outcome.DONE
                    && table(helper).phase() == DiceTable.Phase.ROLLING, "20 d'un coup : duel lancé");
            helper.assertTrue(miser(helper, c, ChipValue.ONE, 5) == DiceTables.Outcome.CLOSED, "mises fermées pendant le duel");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : le défi est dans les bornes de la table (réglées par un gérant) ; mise refusée = jetons non pris. */
    @GameTest(template = "test/plancher", batch = LOT_A)
    public static void leDefiRespecteLesBornes(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("db_gerant");
            tablePosee(helper, gerant);
            helper.assertTrue(tables(helper).setLimits(gerant.joueur(), globale(helper), 5, 20) == DiceTables.Outcome.DONE, "bornes de 5 à 20");
            JoueurDeTest a = e.citoyen("db_a");
            e.donnerJetons(a, 4, 0, 1);
            helper.assertTrue(miser(helper, a, ChipValue.ONE, 4) == DiceTables.Outcome.BELOW_MIN, "4 est sous le minimum de 5");
            helper.assertTrue(miser(helper, a, ChipValue.TWENTY_FIVE, 1) == DiceTables.Outcome.ABOVE_MAX, "25 dépasse le maximum de 20");
            helper.assertTrue(e.jetons(a) == 29L && !table(helper).hasBets() && table(helper).phase() == DiceTable.Phase.IDLE,
                    "rien n'est pris, aucune offre ouverte");
            retirerTable(helper);
            helper.succeed();
        }
    }

    // --- Abandon, délais, remboursements --------------------------------------------------------------

    /** Cahier : un duel accepté puis abandonné est perdu par celui qui n'a pas lancé (60 s sans lancer). */
    @GameTest(template = "test/plancher", batch = LOT_B, timeoutTicks = 200)
    public static void celuiQuiNeLancePasDansLeDelaiPerd(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("dd_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest a = e.citoyen("dd_a");
            JoueurDeTest b = e.citoyen("dd_b");
            duelAccepte(helper, e, a, b);
            helper.assertTrue(table(helper).deadline() - DiceTables.now(helper.getLevel().getServer()) <= CasinoConfig.diceRollSeconds() * 20L,
                    "le délai de lancer est celui de la configuration");
            lancer(helper, b, 1, 1);
            tic(helper, table(helper).deadline() - 1);
            helper.assertTrue(table(helper).phase() == DiceTable.Phase.ROLLING, "pas encore échu");
            tic(helper, table(helper).deadline());
            helper.assertTrue(table(helper).phase() == DiceTable.Phase.RESULT && table(helper).forfeited() && table(helper).winner() == 1,
                    "b a lancé, a perd par abandon");
            payer(helper);
            helper.assertTrue(e.jetons(b) == 38L && e.jetons(a) == 0L, "b reçoit le pot moins la commission : " + e.jetons(b));
            helper.assertTrue(e.comptes().paid(e.casino) == 38L, "la partie est notée");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Personne ne lance : les deux mises sont rendues, sans commission ni partie notée. */
    @GameTest(template = "test/plancher", batch = LOT_B, timeoutTicks = 200)
    public static void siPersonneNeLanceLesMisesSontRendues(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("dn_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest a = e.citoyen("dn_a");
            JoueurDeTest b = e.citoyen("dn_b");
            duelAccepte(helper, e, a, b);
            tic(helper, table(helper).deadline());
            helper.assertTrue(table(helper).phase() == DiceTable.Phase.IDLE && !table(helper).hasBets(), "table au repos");
            helper.assertTrue(e.jetons(a) == 20L && e.jetons(b) == 20L, "les deux reprennent 20 : " + e.jetons(a) + " / " + e.jetons(b));
            helper.assertTrue(e.comptes().rounds(e.casino) == 0L && e.comptes().paid(e.casino) == 0L, "aucune partie notée");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Une offre sans adversaire expire : la mise est rendue. */
    @GameTest(template = "test/plancher", batch = LOT_B, timeoutTicks = 200)
    public static void uneOffreSansAdversaireExpireEtEstRendue(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("dx_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest a = e.citoyen("dx_a");
            e.donnerJetons(a, 0, 2, 0);
            helper.assertTrue(miser(helper, a, ChipValue.FIVE, 2) == DiceTables.Outcome.DONE && e.jetons(a) == 0L, "défi de 10");
            tic(helper, table(helper).deadline() - 1);
            helper.assertTrue(table(helper).phase() == DiceTable.Phase.OFFER, "pas encore expirée");
            tic(helper, table(helper).deadline());
            helper.assertTrue(table(helper).phase() == DiceTable.Phase.IDLE && e.jetons(a) == 10L, "mise rendue : " + e.jetons(a));
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Un joueur qui se déconnecte avant de lancer perd à l'instant ; son adversaire reçoit le gain, la table se libère. */
    @GameTest(template = "test/plancher", batch = LOT_B, timeoutTicks = 200)
    public static void uneDeconnexionAvantDeLancerFaitPerdre(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("dq_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest a = e.citoyen("dq_a");
            JoueurDeTest b = e.citoyen("dq_b");
            duelAccepte(helper, e, a, b);
            b.quitter();
            tic(helper, DiceTables.now(helper.getLevel().getServer()) + 1);
            helper.assertTrue(table(helper).phase() == DiceTable.Phase.RESULT && table(helper).forfeited() && table(helper).winner() == 0,
                    "a gagne par abandon : " + table(helper).phase());
            payer(helper);
            helper.assertTrue(e.jetons(a) == 38L, "a reçoit 38 : " + e.jetons(a));
            helper.assertTrue(tables(helper).pendingUnits(b.uuid()) == 0L, "b n'a rien en attente");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : un gagnant déconnecté retrouve ses gains à sa prochaine connexion. */
    @GameTest(template = "test/plancher", batch = LOT_B, timeoutTicks = 200)
    public static void unGagnantPartiRetrouveSesGainsALaConnexion(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("dg_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest a = e.citoyen("dg_a");
            JoueurDeTest b = e.citoyen("dg_b");
            String nom = a.joueur().getGameProfile().getName();
            UUID id = a.uuid();
            duelAccepte(helper, e, a, b);
            lancer(helper, a, 6, 6);
            lancer(helper, b, 1, 1);
            a.quitter();
            payer(helper);
            helper.assertTrue(tables(helper).pendingUnits(id) == 38L, "38 unités gardées pour l'absent : " + tables(helper).pendingUnits(id));
            JoueurDeTest revenu = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(CasinoGameTests.JOUEUR), false, p -> {});
            try {
                helper.assertTrue(e.jetons(revenu) == 38L && tables(helper).pendingUnits(id) == 0L,
                        "il retrouve 38 unités à la connexion : " + e.jetons(revenu));
            } finally {
                revenu.quitter();
            }
            retirerTable(helper);
            helper.succeed();
        }
    }

    // --- Table cassée, droits, paquets ------------------------------------------------------------------

    /** Cahier : seule l'équipe casse la table ; casser la table rend ce qui était misé (aucune commission). */
    @GameTest(template = "test/plancher", batch = LOT_C)
    public static void seuleLEquipeCasseLaTableEtLesMisesSontRendues(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest chef = e.equipe("dk_chef");
            JoueurDeTest gerant = e.gerant("dk_gerant");
            JoueurDeTest a = e.citoyen("dk_a");
            JoueurDeTest b = e.citoyen("dk_b");
            tablePosee(helper, gerant);
            BlockPos principal = abs(helper);
            BlockPos part = collision(helper);
            BlockState etat = helper.getLevel().getBlockState(principal);
            BlockState etatPart = helper.getLevel().getBlockState(part);
            for (JoueurDeTest sansDroit : List.of(a, gerant)) {
                helper.assertTrue(etat.getDestroyProgress(sansDroit.joueur(), helper.getLevel(), principal) == 0.0F
                        && etatPart.getDestroyProgress(sansDroit.joueur(), helper.getLevel(), part) == 0.0F, "dureté infinie");
                BlockEvent.BreakEvent b1 = new BlockEvent.BreakEvent(helper.getLevel(), principal, etat, sansDroit.joueur());
                BlockEvent.BreakEvent b2 = new BlockEvent.BreakEvent(helper.getLevel(), part, etatPart, sansDroit.joueur());
                DiceTableBlock.onBreak(b1);
                DiceTableBlock.onBreak(b2);
                helper.assertTrue(b1.isCanceled() && b2.isCanceled(), "le bris est annulé pour un non-équipe");
            }
            helper.assertTrue(etat.getDestroyProgress(chef.joueur(), helper.getLevel(), principal) > 0.0F, "l'équipe casse");
            duelAccepte(helper, e, a, b);
            lancer(helper, a, 5, 5);
            helper.getLevel().destroyBlock(part, true, chef.joueur());
            helper.assertTrue(helper.getBlockState(TABLE).isAir() && helper.getLevel().getBlockState(part).isAir(), "toute l'emprise est libérée");
            helper.assertTrue(tables(helper).at(globale(helper)).isEmpty(), "la table n'est plus notée");
            helper.assertTrue(e.jetons(a) == 20L && e.jetons(b) == 20L, "les mises sont rendues : " + e.jetons(a) + " / " + e.jetons(b));
            helper.assertTrue(e.comptes().rounds(e.casino) == 0L, "aucune partie notée");
            helper.succeed();
        }
    }

    /** Table cassée pendant l'affichage du résultat : le gain dû est payé, pas la mise brute rendue. */
    @GameTest(template = "test/plancher", batch = LOT_C, timeoutTicks = 200)
    public static void casserLaTablePendantLeResultatPaieLeGain(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("dr_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest a = e.citoyen("dr_a");
            JoueurDeTest b = e.citoyen("dr_b");
            duelAccepte(helper, e, a, b);
            lancer(helper, a, 2, 2);
            lancer(helper, b, 3, 3);
            helper.assertTrue(table(helper).phase() == DiceTable.Phase.RESULT, "résultat affiché");
            tables(helper).remove(helper.getLevel().getServer(), globale(helper));
            helper.assertTrue(e.jetons(b) == 38L && e.jetons(a) == 0L, "b reçoit le gain : " + e.jetons(b) + " / " + e.jetons(a));
            helper.assertTrue(e.comptes().rounds(e.casino) == 1L, "la partie est notée");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : seul un gérant du casino (ou l'équipe) règle les bornes et la commission, dans les bornes de l'équipe. */
    @GameTest(template = "test/plancher", batch = LOT_C)
    public static void seulUnGerantReglesCommissionEtBornes(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("dr2_gerant");
            JoueurDeTest citoyen = e.citoyen("dr2_citoyen");
            JoueurDeTest chef = e.equipe("dr2_chef");
            tablePosee(helper, gerant);
            GlobalPos pos = globale(helper);
            helper.assertTrue(tables(helper).setCommission(citoyen.joueur(), pos, 8) == DiceTables.Outcome.DENIED, "un citoyen ne règle pas la commission");
            helper.assertTrue(tables(helper).setLimits(citoyen.joueur(), pos, 2, 20) == DiceTables.Outcome.DENIED, "un citoyen ne règle pas les bornes");
            helper.assertTrue(tables(helper).setCommission(gerant.joueur(), pos, CasinoConfig.diceCommissionCeiling() + 1)
                    == DiceTables.Outcome.BAD_COMMISSION, "au-dessus du plafond de l'équipe");
            helper.assertTrue(tables(helper).setCommission(gerant.joueur(), pos, CasinoConfig.diceCommissionFloor() - 1)
                    == DiceTables.Outcome.BAD_COMMISSION, "sous le plancher de l'équipe");
            helper.assertTrue(tables(helper).setCommission(gerant.joueur(), pos, 8) == DiceTables.Outcome.DONE && table(helper).percent() == 8,
                    "le gérant règle la commission");
            helper.assertTrue(tables(helper).setLimits(gerant.joueur(), pos, 30, 20) == DiceTables.Outcome.BAD_LIMITS, "minimum au-dessus du maximum");
            helper.assertTrue(tables(helper).setCommission(chef.joueur(), pos, 3) == DiceTables.Outcome.DONE && table(helper).percent() == 3,
                    "l'équipe règle aussi");
            DiceStatePacket pourCitoyen = tables(helper).stateFor(citoyen.joueur(), pos, 0);
            DiceStatePacket pourGerant = tables(helper).stateFor(gerant.joueur(), pos, 0);
            helper.assertTrue(pourCitoyen != null && !pourCitoyen.manage() && pourGerant != null && pourGerant.manage(),
                    "seul le gérant voit les réglages");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** L'écran s'ouvre par un clic (sur le bloc principal comme sur la collision) ; les gestes passent par les paquets. */
    @GameTest(template = "test/plancher", batch = LOT_C, timeoutTicks = 200)
    public static void lEcranSOuvreEtLesPaquetsJouent(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("dz_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest a = e.citoyen("dz_a");
            JoueurDeTest b = e.citoyen("dz_b");
            e.donnerJetons(a, 0, 4, 0);
            e.donnerJetons(b, 0, 4, 0);
            BlockPos principal = abs(helper);
            BlockPos part = collision(helper);
            helper.assertTrue(DiceTableBlock.open(a.joueur(), principal) && a.joueur().containerMenu instanceof DiceMenu, "l'écran s'ouvre");
            a.joueur().closeContainer();
            BlockState etatPart = helper.getLevel().getBlockState(part);
            BlockHitResult tir = new BlockHitResult(Vec3.atCenterOf(part), Direction.UP, part, false);
            InteractionResult r = etatPart.use(helper.getLevel(), a.joueur(), InteractionHand.MAIN_HAND, tir);
            helper.assertTrue(r.consumesAction() && a.joueur().containerMenu instanceof DiceMenu, "un clic sur la collision ouvre l'écran : " + r);
            DiceTableBlock.open(b.joueur(), principal);
            // Défi par paquet : jetons de 5 (indice 1), quatre jetons.
            var sortie = DiceActionPacket.apply(a.joueur(), new DiceActionPacket(principal, DiceActionPacket.BET, ChipValue.FIVE.ordinal(), 4, 0, 0));
            helper.assertTrue(sortie.isPresent() && sortie.get() == DiceTables.Outcome.DONE && e.jetons(a) == 0L, "défi par paquet : " + sortie);
            sortie = DiceActionPacket.apply(b.joueur(), new DiceActionPacket(principal, DiceActionPacket.BET, ChipValue.FIVE.ordinal(), 4, 0, 0));
            helper.assertTrue(sortie.isPresent() && table(helper).phase() == DiceTable.Phase.ROLLING, "mise égale par paquet : " + sortie);
            // L'état envoyé : place du joueur, droit de lancer, rien des dés à venir.
            DiceStatePacket etatA = tables(helper).stateFor(a.joueur(), globale(helper), 0);
            helper.assertTrue(etatA != null && etatA.mySeat() == 0 && etatA.canThrow() && etatA.seats().size() == 2
                    && etatA.seats().stream().allMatch(s -> !s.thrown() && s.throwAge() < 0) && etatA.lockedPercent() == table(helper).percent(),
                    "état envoyé : " + etatA);
            sortie = DiceActionPacket.apply(a.joueur(), new DiceActionPacket(principal, DiceActionPacket.THROW, 0, 0, 0, 0));
            helper.assertTrue(sortie.isPresent() && sortie.get() == DiceTables.Outcome.DONE && table(helper).seat(0).thrown(), "lancer par paquet");
            DiceTable.Seat siege = table(helper).seat(0);
            helper.assertTrue(DiceRules.validFace(siege.first()) && DiceRules.validFace(siege.second()), "faces tirées par le serveur : "
                    + siege.first() + "," + siege.second());
            DiceStatePacket etatB = tables(helper).stateFor(b.joueur(), globale(helper), 0);
            helper.assertTrue(etatB != null && etatB.mySeat() == 1 && etatB.seats().get(0).thrown() && etatB.seats().get(0).throwAge() >= 0
                    && etatB.seats().get(0).first() == siege.first() && !etatB.seats().get(1).thrown(), "b voit le lancer de a : " + etatB);
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Un client qui ment ne joue pas : écran non ouvert, autre table, jeton absurde, lancer d'un tiers, réglage d'un citoyen. */
    @GameTest(template = "test/plancher", batch = LOT_C)
    public static void unClientQuiMentNeJouePas(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("dv_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest a = e.citoyen("dv_a");
            JoueurDeTest tiers = e.citoyen("dv_tiers");
            e.donnerJetons(a, 50, 0, 0);
            e.donnerJetons(tiers, 50, 0, 0);
            BlockPos principal = abs(helper);
            helper.assertTrue(DiceActionPacket.apply(a.joueur(), new DiceActionPacket(principal, DiceActionPacket.BET, 0, 5, 0, 0)).isEmpty(),
                    "écran non ouvert : paquet ignoré");
            DiceTableBlock.open(a.joueur(), principal);
            for (int[] faux : new int[][] {{9, 1}, {-1, 1}, {0, 100}, {0, 0}, {0, -3}}) {
                var s = DiceActionPacket.apply(a.joueur(), new DiceActionPacket(principal, DiceActionPacket.BET, faux[0], faux[1], 0, 0));
                helper.assertTrue(s.isPresent() && s.get() == DiceTables.Outcome.INVALID, "jeton " + faux[0] + " x" + faux[1] + " : " + s);
            }
            helper.assertTrue(DiceActionPacket.apply(a.joueur(), new DiceActionPacket(principal, 99, 0, 0, 0, 0)).isEmpty(), "action inconnue");
            var lancerSeul = DiceActionPacket.apply(a.joueur(), new DiceActionPacket(principal, DiceActionPacket.THROW, 0, 0, 0, 0));
            helper.assertTrue(lancerSeul.isPresent() && lancerSeul.get() == DiceTables.Outcome.CANNOT_THROW, "lancer sans duel : " + lancerSeul);
            var reglage = DiceActionPacket.apply(a.joueur(), new DiceActionPacket(principal, DiceActionPacket.COMMISSION, 0, 0, 0, 0));
            helper.assertTrue(reglage.isPresent() && reglage.get() == DiceTables.Outcome.DENIED, "commission d'un citoyen : " + reglage);
            helper.assertTrue(DiceActionPacket.apply(a.joueur(), new DiceActionPacket(principal.east(8), DiceActionPacket.BET, 0, 1, 0, 0)).isEmpty(),
                    "autre emplacement que l'écran : paquet ignoré");
            helper.assertTrue(DiceActionPacket.apply(tiers.joueur(), new DiceActionPacket(principal, DiceActionPacket.THROW, 0, 0, 0, 0)).isEmpty(),
                    "un joueur sans écran ouvert ne lance pas");
            helper.assertTrue(e.jetons(a) == 50L && e.jetons(tiers) == 50L && !table(helper).hasBets(), "aucun jeton n'a bougé");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : un duel payé qui fait dépasser les jetons en circulation du coffre déclenche l'alerte de trésorerie. */
    @GameTest(template = "test/plancher", batch = LOT_ALERTE, timeoutTicks = 200)
    public static void uneAlerteSuitUnDuelQuiDepasseLeCoffre(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("da_gerant");
            tablePosee(helper, gerant);
            e.comptes().add(e.casino, dev.oneforallsurvival.economy.Coin.SILVER, 20); // 200 cuivres dans le coffre
            e.comptes().recordSale(e.casino, 300L); // 300 jetons vendus : bien plus que le coffre ne couvre
            JoueurDeTest a = e.citoyen("da_a");
            JoueurDeTest b = e.citoyen("da_b");
            duelAccepte(helper, e, a, b);
            List<CasinoAlerts.AlertEvent> recus = new ArrayList<>();
            CasinoAlerts.Listener ecoute = (serveur, evenement) -> {
                if (e.casino.equals(evenement.casino())) {
                    recus.add(evenement);
                }
            };
            CasinoAlerts.addListener(ecoute);
            try {
                lancer(helper, a, 6, 6);
                lancer(helper, b, 1, 1);
                payer(helper);
            } finally {
                CasinoAlerts.removeListener(ecoute);
            }
            helper.assertTrue(recus.size() == 1 && recus.get(0).circulation() > recus.get(0).vault(),
                    "une alerte de trésorerie doit partir : " + recus);
            retirerTable(helper);
            helper.succeed();
        }
    }

    // --- Sauvegarde et tirage ------------------------------------------------------------------------

    /** La table survit à un redémarrage : mises, lancer et échéance relus, puis le duel se termine et se paie. */
    @GameTest(template = "test/plancher", batch = LOT_C, timeoutTicks = 200)
    public static void leDuelSurvitALaSauvegarde(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("ds_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest a = e.citoyen("ds_a");
            JoueurDeTest b = e.citoyen("ds_b");
            duelAccepte(helper, e, a, b);
            lancer(helper, a, 4, 6);
            DiceTable avant = table(helper);
            CompoundTag sauvee = tables(helper).save(new CompoundTag());
            DiceTables relue = DiceTables.load(sauvee);
            DiceTable apres = relue.at(globale(helper)).orElseThrow().table();
            helper.assertTrue(apres.phase() == DiceTable.Phase.ROLLING && apres.deadline() == avant.deadline() && apres.pot() == 40L
                    && apres.seat(0).total() == 10 && !apres.seat(1).thrown() && apres.percent() == avant.percent(), "état relu identique");
            lancer(helper, b, 1, 2);
            payer(helper);
            helper.assertTrue(e.jetons(a) == 38L, "le duel se termine : " + e.jetons(a));
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Le tirage de production (générateur sûr) donne des faces de 1 à 6 ; un duel complet se joue et se paie sans rien injecter. */
    @GameTest(template = "test/plancher", batch = LOT_C, timeoutTicks = 200)
    public static void leTirageDeProductionDonneDesFacesDeDe(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("dy_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest a = e.citoyen("dy_a");
            JoueurDeTest b = e.citoyen("dy_b");
            duelAccepte(helper, e, a, b);
            helper.assertTrue(tables(helper).throwDice(a.joueur(), globale(helper)) == DiceTables.Outcome.DONE, "a lance");
            helper.assertTrue(tables(helper).throwDice(b.joueur(), globale(helper)) == DiceTables.Outcome.DONE, "b lance");
            DiceTable t = table(helper);
            for (int s = 0; s < 2; s++) {
                helper.assertTrue(DiceRules.validFace(t.seat(s).first()) && DiceRules.validFace(t.seat(s).second()),
                        "faces de la place " + s + " : " + t.seat(s).first() + "," + t.seat(s).second());
            }
            if (t.phase() == DiceTable.Phase.TIE) {
                helper.assertTrue(t.seat(0).total() == t.seat(1).total(), "égalité cohérente");
                tables(helper).remove(helper.getLevel().getServer(), globale(helper));
                helper.assertTrue(e.jetons(a) == 20L && e.jetons(b) == 20L, "égalité par hasard : mises rendues à la casse");
            } else {
                boolean premier = t.seat(0).total() > t.seat(1).total();
                payer(helper);
                long gagnant = premier ? e.jetons(a) : e.jetons(b);
                helper.assertTrue(gagnant == 38L && e.jetons(a) + e.jetons(b) == 38L, "le gagnant reçoit 38 : " + e.jetons(a) + " / " + e.jetons(b));
            }
            helper.assertTrue(DiceDraw.draw(bound -> bound - 1) == 6, "le tirage de 1 à 6");
            retirerTable(helper);
            helper.succeed();
        }
    }
}
