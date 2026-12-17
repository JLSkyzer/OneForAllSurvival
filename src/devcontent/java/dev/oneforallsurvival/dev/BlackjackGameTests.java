package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.casino.CasinoAccounts;
import dev.oneforallsurvival.casino.CasinoAlerts;
import dev.oneforallsurvival.casino.CasinoLedger;
import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.casino.CasinoSelection;
import dev.oneforallsurvival.casino.ChipValue;
import dev.oneforallsurvival.casino.blackjack.BlackjackActionPacket;
import dev.oneforallsurvival.casino.blackjack.BlackjackMenu;
import dev.oneforallsurvival.casino.blackjack.BlackjackStatePacket;
import dev.oneforallsurvival.casino.blackjack.BlackjackTable;
import dev.oneforallsurvival.casino.blackjack.BlackjackTableBlock;
import dev.oneforallsurvival.casino.blackjack.BlackjackTablePartBlock;
import dev.oneforallsurvival.casino.blackjack.BlackjackTables;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le blackjack, lot C4 (cahier du casino, feature 118) : pose reliée à un coffre, table de 2 blocs, mises bornées, gestes
 * (tirer, rester, doubler, partager), paiements (1 contre 1, blackjack 3 contre 2, égalité rendue), jetons de la valeur exacte
 * pour doubler et partager, comptes et registre, alerte de trésorerie, droits, paquets menteurs, gains d'un joueur absent,
 * sauvegarde, table cassée en pleine manche. Les cartes sont imposées au sabot de la table de l'essai ({@code stack}) et le temps
 * est donné à {@code tickAt} : jamais d'état global, parce que les essais d'un même lot tournent en parallèle.
 *
 * <p>Cartes : de 0 à 51, rang = carte % 13 (0 = as, 1 à 9 = de 2 à 10, 10 à 12 = valet, dame, roi).
 */
@GameTestHolder("casino")
@PrefixGameTestTemplate(false)
public final class BlackjackGameTests {

    private static final String LOT = "casino_c4";
    private static final String LOT_ALERTE = "casino_c4_alerte";
    private static final BlockPos TABLE = new BlockPos(3, 0, 1);
    /** Le bloc de collision : à gauche du joueur qui pose, face au sud donc à l'est du bloc principal. */
    private static final BlockPos COLLISION = TABLE.east();

    private static final int AS = 0;
    private static final int DEUX = 1;
    private static final int TROIS = 2;
    private static final int CINQ = 4;
    private static final int SIX = 5;
    private static final int SEPT = 6;
    private static final int HUIT = 7;
    private static final int NEUF = 8;
    private static final int DIX = 9;
    private static final int ROI = 12;

    private BlackjackGameTests() {}

    private static CasinoGameTests.Essai nouvel(GameTestHelper helper) {
        return new CasinoGameTests.Essai(helper);
    }

    private static BlockPos abs(GameTestHelper helper, BlockPos relative) {
        return helper.absolutePos(relative);
    }

    private static GlobalPos globale(GameTestHelper helper) {
        return GlobalPos.of(helper.getLevel().dimension(), abs(helper, TABLE));
    }

    private static BlackjackTables tables(GameTestHelper helper) {
        return BlackjackTables.get(helper.getLevel().getServer());
    }

    private static BlackjackTables.Entry entree(GameTestHelper helper) {
        return tables(helper).at(globale(helper)).orElseThrow(() -> new AssertionError("la table n'est pas notée"));
    }

    private static BlackjackTable table(GameTestHelper helper) {
        return entree(helper).table();
    }

    private static InteractionResult poserTable(GameTestHelper helper, JoueurDeTest poseur) {
        ServerPlayer p = poseur.joueur();
        ItemStack pile = new ItemStack(CasinoRegistry.BLACKJACK_TABLE_ITEM.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, pile);
        BlockPos sol = abs(helper, TABLE.below());
        BlockHitResult tir = new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false);
        return pile.useOn(new UseOnContext(p.serverLevel(), p, InteractionHand.MAIN_HAND, pile, tir));
    }

    private static void tablePosee(GameTestHelper helper, JoueurDeTest chef) {
        InteractionResult r = poserTable(helper, chef);
        helper.assertTrue(r.consumesAction() && helper.getBlockState(TABLE).is(CasinoRegistry.BLACKJACK_TABLE.get()),
                "la table devait se poser : " + r);
    }

    private static void retirerTable(GameTestHelper helper) {
        helper.setBlock(TABLE, Blocks.AIR);
        helper.setBlock(TABLE.east(), Blocks.AIR);
    }

    private static BlackjackTables.Outcome miser(GameTestHelper helper, JoueurDeTest j, ChipValue jeton, int nombre) {
        return tables(helper).bet(j.joueur(), globale(helper), jeton, nombre);
    }

    private static BlackjackTables.Outcome geste(GameTestHelper helper, JoueurDeTest j, BlackjackTable.Action action) {
        return tables(helper).act(j.joueur(), globale(helper), action);
    }

    /** Impose les prochaines cartes du sabot de cette table, dans l'ordre : place 1, banque (visible), place 1 (2e), banque (cachée). */
    private static void cartes(GameTestHelper helper, int... suite) {
        table(helper).shoe().stack(suite);
    }

    /** Fait avancer la table, à ses échéances, jusqu'à cette phase (sans jamais jouer à la place d'un joueur : le temps du tour compte). */
    private static void jusqua(GameTestHelper helper, BlackjackTable.Phase phase) {
        MinecraftServer serveur = helper.getLevel().getServer();
        BlackjackTable t = table(helper);
        for (int i = 0; i < 60 && t.phase() != phase; i++) {
            tables(helper).tickAt(serveur, globale(helper), t.deadline());
        }
        helper.assertTrue(t.phase() == phase, "phase " + phase + " attendue, vue " + t.phase());
    }

    /** Joue jusqu'au résultat puis le paiement : rend le bilan de la manche. */
    private static BlackjackTable.Round jusquAuPaiement(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        BlackjackTable t = table(helper);
        jusqua(helper, BlackjackTable.Phase.RESULT);
        BlackjackTable.Round bilan = t.round();
        tables(helper).tickAt(serveur, globale(helper), t.deadline());
        helper.assertTrue(t.phase() == BlackjackTable.Phase.IDLE, "la table repart au repos après le paiement : " + t.phase());
        return bilan;
    }

    /** Jusqu'au tour du joueur, ou jusqu'au résultat si la distribution l'a déjà tranchée (blackjack, banque à 21). */
    private static void jusquAuTour(GameTestHelper helper) {
        MinecraftServer serveur = helper.getLevel().getServer();
        BlackjackTable t = table(helper);
        for (int i = 0; i < 60 && t.phase() != BlackjackTable.Phase.PLAYING && t.phase() != BlackjackTable.Phase.RESULT; i++) {
            tables(helper).tickAt(serveur, globale(helper), t.deadline());
        }
    }

    /** Un joueur seul mise, la manche se distribue : prêt à jouer son tour. */
    private static void distribuer(GameTestHelper helper) {
        jusqua(helper, BlackjackTable.Phase.PLAYING);
    }

    // --- Pose et liaison ----------------------------------------------------------------------------

    /** Cahier : une table posée par un gérant est reliée à son coffre ; 2 x 1 blocs ; la collision retrouve son bloc principal. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneTablePoseeParUnGerantEstReliee(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bp_gerant");
            tablePosee(helper, gerant);
            helper.assertTrue(entree(helper).casino().equals(e.casino),
                    "la table doit être reliée au casino du gérant : " + entree(helper).casino());
            BlockPos collision = abs(helper, COLLISION);
            var etat = helper.getLevel().getBlockState(collision);
            helper.assertTrue(etat.is(CasinoRegistry.BLACKJACK_TABLE_PART.get()), "bloc de collision attendu à côté");
            helper.assertTrue(BlackjackTablePartBlock.mainOf(collision, etat).equals(abs(helper, TABLE)),
                    "la collision retrouve son bloc principal");
            helper.assertTrue(helper.getBlockState(TABLE.south()).isAir() && helper.getBlockState(TABLE.west()).isAir(),
                    "la table ne tient que deux blocs");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : un citoyen sans statut ne pose pas la table ; l'équipe doit retenir un coffre d'abord. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laPoseDeLaTableSuitLesReglesDeLiaison(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest chef = e.equipe("bl_chef");
            JoueurDeTest citoyen = e.citoyen("bl_citoyen");
            helper.assertTrue(!poserTable(helper, citoyen).consumesAction()
                    && !helper.getBlockState(TABLE).is(CasinoRegistry.BLACKJACK_TABLE.get()),
                    "un citoyen sans statut ne pose pas la table");
            helper.assertTrue(!poserTable(helper, chef).consumesAction()
                    && !helper.getBlockState(TABLE).is(CasinoRegistry.BLACKJACK_TABLE.get()),
                    "l'équipe sans statut ni coffre retenu : pose refusée");
            CasinoSelection.select(chef.uuid(), e.casino);
            helper.assertTrue(poserTable(helper, chef).consumesAction() && entree(helper).casino().equals(e.casino),
                    "l'équipe avec un coffre retenu pose la table, reliée à ce coffre");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** La table exige ses deux emplacements libres. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laTableExigeSonEmplacement(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bq_gerant");
            helper.setBlock(COLLISION, Blocks.STONE);
            helper.assertTrue(!poserTable(helper, gerant).consumesAction()
                    && !helper.getBlockState(TABLE).is(CasinoRegistry.BLACKJACK_TABLE.get()),
                    "un obstacle sur le second emplacement : pose refusée");
            helper.setBlock(COLLISION, Blocks.AIR);
            tablePosee(helper, gerant);
            retirerTable(helper);
            helper.succeed();
        }
    }

    // --- Paiements ------------------------------------------------------------------------------------

    /** Cahier : un blackjack d'entrée (as + figure) paie 3 contre 2 : 10 misés, 25 rendus ; aucun tour n'est joué. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unBlackjackDEntreePaieTroisContreDeux(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bb_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("bb_joueur");
            e.donnerJetons(joueur, 0, 2, 0);
            helper.assertTrue(miser(helper, joueur, ChipValue.FIVE, 2) == BlackjackTables.Outcome.DONE, "mise de 10");
            cartes(helper, AS, NEUF, ROI, SEPT);
            BlackjackTable.Round bilan = jusquAuPaiement(helper);
            helper.assertTrue(bilan.shares().size() == 1 && bilan.shares().get(0).staked() == 10L
                    && bilan.shares().get(0).paid() == 25L, "bilan : " + bilan);
            helper.assertTrue(e.jetons(joueur) == 25L, "25 unités de jeton rendues : " + e.jetons(joueur));
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : une main gagnée paie 1 contre 1 ; la banque reste sur 17. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void uneMainGagneePaieUnContreUnEtLaBanqueResteSurDixSept(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bw_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("bw_joueur");
            e.donnerJetons(joueur, 0, 2, 0);
            helper.assertTrue(miser(helper, joueur, ChipValue.FIVE, 2) == BlackjackTables.Outcome.DONE, "mise de 10");
            cartes(helper, DIX, SEPT, ROI, DIX); // joueur 20, banque 17
            distribuer(helper);
            helper.assertTrue(geste(helper, joueur, BlackjackTable.Action.STAND) == BlackjackTables.Outcome.DONE, "reste");
            BlackjackTable.Round bilan = jusquAuPaiement(helper);
            helper.assertTrue(bilan.dealerTotal() == 17 && bilan.shares().get(0).paid() == 20L, "bilan : " + bilan);
            helper.assertTrue(e.jetons(joueur) == 20L, "20 unités rendues : " + e.jetons(joueur));
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : une égalité est rendue, une main perdue ne rend rien. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void uneEgaliteEstRendueEtUneMainPerdueNeRendRien(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("be_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest a = e.citoyen("be_a");
            JoueurDeTest b = e.citoyen("be_b");
            e.donnerJetons(a, 7, 0, 0);
            e.donnerJetons(b, 6, 0, 0);
            helper.assertTrue(miser(helper, a, ChipValue.ONE, 7) == BlackjackTables.Outcome.DONE, "a mise 7");
            helper.assertTrue(miser(helper, b, ChipValue.ONE, 6) == BlackjackTables.Outcome.DONE, "b mise 6");
            // Ordre : a, b, banque (visible), a, b, banque (cachée). a = 10 + 7 = 17, b = 10 + 6 = 16, banque = 9 + 8 = 17.
            cartes(helper, DIX, DIX, NEUF, SEPT, SIX, HUIT);
            distribuer(helper);
            helper.assertTrue(geste(helper, a, BlackjackTable.Action.STAND) == BlackjackTables.Outcome.DONE, "a reste");
            helper.assertTrue(geste(helper, b, BlackjackTable.Action.STAND) == BlackjackTables.Outcome.DONE, "b reste");
            BlackjackTable.Round bilan = jusquAuPaiement(helper);
            helper.assertTrue(bilan.staked() == 13L && bilan.paid() == 7L, "bilan : " + bilan);
            helper.assertTrue(e.jetons(a) == 7L && e.jetons(b) == 0L, "a retrouve sa mise, b la perd");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : la banque qui a un blackjack arrête la manche, sans que les joueurs jouent ; la mise est perdue. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void laBanqueQuiAUnBlackjackArreteLaManche(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bk_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("bk_joueur");
            e.donnerJetons(joueur, 0, 1, 0);
            helper.assertTrue(miser(helper, joueur, ChipValue.FIVE, 1) == BlackjackTables.Outcome.DONE, "mise");
            cartes(helper, DIX, AS, NEUF, ROI); // joueur 19, banque as + roi
            BlackjackTable.Round bilan = jusquAuPaiement(helper);
            helper.assertTrue(bilan.shares().get(0).paid() == 0L && bilan.dealerTotal() == 21, "bilan : " + bilan);
            helper.assertTrue(e.jetons(joueur) == 0L, "la mise est perdue");
            retirerTable(helper);
            helper.succeed();
        }
    }

    // --- Doubler et partager ----------------------------------------------------------------------------

    /** Cahier : doubler prend une mise de plus, donne une seule carte et fait rester la main. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void doublerPrendLaMiseExacteEtDonneUneCarte(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bd_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("bd_joueur");
            e.donnerJetons(joueur, 0, 2, 0);
            helper.assertTrue(miser(helper, joueur, ChipValue.FIVE, 1) == BlackjackTables.Outcome.DONE, "mise de 5");
            cartes(helper, CINQ, DIX, SIX, SEPT, ROI); // joueur 5 + 6 = 11, banque 10 + 7 = 17, carte du double : roi
            distribuer(helper);
            helper.assertTrue(geste(helper, joueur, BlackjackTable.Action.DOUBLE) == BlackjackTables.Outcome.DONE, "double");
            helper.assertTrue(e.jetons(joueur) == 0L, "le second jeton de 5 est sur la table : " + e.jetons(joueur));
            BlackjackTable.Round bilan = jusquAuPaiement(helper);
            helper.assertTrue(bilan.shares().get(0).staked() == 10L && bilan.shares().get(0).paid() == 20L, "bilan : " + bilan);
            helper.assertTrue(e.jetons(joueur) == 20L, "20 unités rendues : " + e.jetons(joueur));
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Doubler sans les jetons de la valeur exacte est refusé et ne change rien ; on peut toujours rester. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void doublerSansLesJetonsEstRefuseEtNeChangeRien(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bn_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("bn_joueur");
            e.donnerJetons(joueur, 0, 1, 0);
            helper.assertTrue(miser(helper, joueur, ChipValue.FIVE, 1) == BlackjackTables.Outcome.DONE, "mise de 5");
            cartes(helper, CINQ, DIX, SIX, SEPT);
            distribuer(helper);
            helper.assertTrue(geste(helper, joueur, BlackjackTable.Action.DOUBLE) == BlackjackTables.Outcome.NO_CHIPS,
                    "pas de jeton pour doubler");
            BlackjackTable t = table(helper);
            helper.assertTrue(t.phase() == BlackjackTable.Phase.PLAYING && t.seat(0).hands().get(0).stake() == 5L
                    && t.seat(0).hands().get(0).cards().size() == 2, "la main n'a pas bougé");
            BlackjackStatePacket etat = tables(helper).stateFor(joueur.joueur(), globale(helper), 0);
            helper.assertTrue(etat != null && (etat.mask() & (1 << BlackjackTable.Action.DOUBLE.ordinal())) == 0
                    && (etat.mask() & (1 << BlackjackTable.Action.STAND.ordinal())) != 0,
                    "le bouton Doubler est grisé, Rester reste permis : " + (etat == null ? null : etat.mask()));
            helper.assertTrue(geste(helper, joueur, BlackjackTable.Action.STAND) == BlackjackTables.Outcome.DONE, "reste");
            jusquAuPaiement(helper);
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : une paire se partage en deux mains, chacune avec sa mise ; chaque main est payée seule. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void partagerUnePaireDonneDeuxMainsEtDeuxMises(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bs_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("bs_joueur");
            e.donnerJetons(joueur, 0, 2, 0);
            helper.assertTrue(miser(helper, joueur, ChipValue.FIVE, 1) == BlackjackTables.Outcome.DONE, "mise de 5");
            // Joueur 8 + 8, banque 10 + 7 = 17. Partage : la 1re main reçoit un 3, la 2e un roi. La 1re tire un 10 (21).
            cartes(helper, HUIT, DIX, HUIT, SEPT, TROIS, ROI, DIX);
            distribuer(helper);
            helper.assertTrue(geste(helper, joueur, BlackjackTable.Action.SPLIT) == BlackjackTables.Outcome.DONE, "partage");
            BlackjackTable t = table(helper);
            helper.assertTrue(t.seat(0).hands().size() == 2 && t.seat(0).hands().get(0).stake() == 5L
                    && t.seat(0).hands().get(1).stake() == 5L && e.jetons(joueur) == 0L, "deux mains de 5 chacune");
            helper.assertTrue(geste(helper, joueur, BlackjackTable.Action.HIT) == BlackjackTables.Outcome.DONE, "tire sur la 1re");
            helper.assertTrue(geste(helper, joueur, BlackjackTable.Action.STAND) == BlackjackTables.Outcome.DONE, "reste sur la 2e");
            BlackjackTable.Round bilan = jusquAuPaiement(helper);
            helper.assertTrue(bilan.shares().get(0).staked() == 10L && bilan.shares().get(0).paid() == 20L, "bilan : " + bilan);
            helper.assertTrue(e.jetons(joueur) == 20L, "20 unités rendues : " + e.jetons(joueur));
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Deux cartes de rangs différents ne se partagent pas ; hors de son tour, aucun geste ne passe. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void onNePartagePasUneMainSansPaireEtOnNeJoueQueSurSonTour(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bh_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest a = e.citoyen("bh_a");
            JoueurDeTest b = e.citoyen("bh_b");
            e.donnerJetons(a, 0, 2, 0);
            e.donnerJetons(b, 0, 2, 0);
            helper.assertTrue(geste(helper, a, BlackjackTable.Action.HIT) == BlackjackTables.Outcome.NOT_YOUR_TURN,
                    "avant la distribution : pas de tour");
            helper.assertTrue(miser(helper, a, ChipValue.FIVE, 1) == BlackjackTables.Outcome.DONE
                    && miser(helper, b, ChipValue.FIVE, 1) == BlackjackTables.Outcome.DONE, "deux mises");
            cartes(helper, DIX, DIX, SIX, NEUF, SEPT, SEPT); // a : 10 + 9, b : 10 + 7 ; banque 6 + 7
            distribuer(helper);
            helper.assertTrue(geste(helper, b, BlackjackTable.Action.HIT) == BlackjackTables.Outcome.NOT_YOUR_TURN,
                    "b ne joue pas sur le tour de a");
            helper.assertTrue(geste(helper, a, BlackjackTable.Action.SPLIT) == BlackjackTables.Outcome.ILLEGAL,
                    "10 et 7 ne se partagent pas");
            helper.assertTrue(geste(helper, a, BlackjackTable.Action.STAND) == BlackjackTables.Outcome.DONE
                    && geste(helper, b, BlackjackTable.Action.STAND) == BlackjackTables.Outcome.DONE, "chacun reste à son tour");
            jusquAuPaiement(helper);
            retirerTable(helper);
            helper.succeed();
        }
    }

    // --- Mises, bornes, places ----------------------------------------------------------------------------

    /** Cahier : une mise hors des bornes est refusée et rien ne bouge ; on ne mise pas des jetons qu'on n'a pas. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneMiseHorsBornesOuSansJetonsEstRefusee(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bm_gerant");
            tablePosee(helper, gerant);
            table(helper).setLimits(5L, 20L);
            JoueurDeTest joueur = e.citoyen("bm_joueur");
            e.donnerJetons(joueur, 40, 0, 0);
            helper.assertTrue(miser(helper, joueur, ChipValue.ONE, 3) == BlackjackTables.Outcome.BELOW_MIN, "3 < 5");
            helper.assertTrue(miser(helper, joueur, ChipValue.ONE, 21) == BlackjackTables.Outcome.ABOVE_MAX, "21 > 20");
            helper.assertTrue(miser(helper, joueur, ChipValue.FIVE, 1) == BlackjackTables.Outcome.NO_CHIPS,
                    "aucun jeton de 5 en main");
            helper.assertTrue(e.jetons(joueur) == 40L && !table(helper).hasBets(), "rien n'a bougé : " + e.jetons(joueur));
            helper.assertTrue(miser(helper, joueur, ChipValue.ONE, 20) == BlackjackTables.Outcome.DONE, "20 passe");
            helper.assertTrue(miser(helper, joueur, ChipValue.ONE, 1) == BlackjackTables.Outcome.ABOVE_MAX,
                    "un jeton de plus dépasserait le maximum de la mise");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : cinq joueurs au plus ; la sixième mise est refusée ; les mises sont fermées une fois les cartes données. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void cinqPlacesSeulementEtMisesFermeesApresLaDistribution(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bf_gerant");
            tablePosee(helper, gerant);
            List<JoueurDeTest> joueurs = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                JoueurDeTest j = e.citoyen("bf_j" + i);
                e.donnerJetons(j, 3, 0, 0);
                joueurs.add(j);
            }
            for (int i = 0; i < 5; i++) {
                helper.assertTrue(miser(helper, joueurs.get(i), ChipValue.ONE, 1) == BlackjackTables.Outcome.DONE, "place " + i);
            }
            helper.assertTrue(miser(helper, joueurs.get(5), ChipValue.ONE, 1) == BlackjackTables.Outcome.FULL, "table pleine");
            helper.assertTrue(e.jetons(joueurs.get(5)) == 3L, "la sixième garde ses jetons");
            cartes(helper, DIX, DIX, DIX, DIX, DIX, SIX, SEPT, SEPT, SEPT, SEPT, SEPT, SEPT); // cinq mains à 17, banque 6 + 7
            distribuer(helper);
            helper.assertTrue(miser(helper, joueurs.get(0), ChipValue.ONE, 1) == BlackjackTables.Outcome.CLOSED,
                    "mises fermées en cours de manche");
            helper.assertTrue(tables(helper).clear(joueurs.get(0).joueur(), globale(helper)) == BlackjackTables.Outcome.CLOSED,
                    "reprendre sa mise est fermé aussi");
            jusquAuPaiement(helper);
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Reprendre sa mise rend les jetons, et le compte à rebours s'annule quand plus personne ne mise. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void reprendreSaMiseRendLesJetons(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bc_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("bc_joueur");
            e.donnerJetons(joueur, 0, 0, 1);
            helper.assertTrue(tables(helper).clear(joueur.joueur(), globale(helper)) == BlackjackTables.Outcome.NOTHING,
                    "rien à reprendre sans mise");
            helper.assertTrue(miser(helper, joueur, ChipValue.TWENTY_FIVE, 1) == BlackjackTables.Outcome.DONE
                    && table(helper).phase() == BlackjackTable.Phase.BETTING, "la mise ouvre le compte à rebours");
            long reste = table(helper).deadline() - helper.getLevel().getServer().overworld().getGameTime();
            helper.assertTrue(reste >= 60 * 20L && reste <= 80 * 20L, "la donne part seule dans 60 à 80 s : " + reste);
            helper.assertTrue(tables(helper).clear(joueur.joueur(), globale(helper)) == BlackjackTables.Outcome.DONE
                    && e.jetons(joueur) == 25L && table(helper).phase() == BlackjackTable.Phase.IDLE,
                    "le jeton revient et la table se rendort");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : un gérant du casino règle les bornes dans celles de l'équipe ; un citoyen ne le peut pas. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void seulUnGerantReglesLesBornesDansCellesDeLEquipe(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bg_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest citoyen = e.citoyen("bg_citoyen");
            helper.assertTrue(tables(helper).setLimits(citoyen.joueur(), globale(helper), 2L, 50L)
                    == BlackjackTables.Outcome.DENIED, "un citoyen ne règle rien");
            helper.assertTrue(tables(helper).setLimits(gerant.joueur(), globale(helper), 2L, 50L)
                    == BlackjackTables.Outcome.DONE && table(helper).min() == 2L && table(helper).max() == 50L,
                    "le gérant règle de 2 à 50");
            helper.assertTrue(tables(helper).setLimits(gerant.joueur(), globale(helper), 0L, 50L)
                    == BlackjackTables.Outcome.BAD_LIMITS, "sous le plancher de l'équipe");
            helper.assertTrue(tables(helper).setLimits(gerant.joueur(), globale(helper), 10L, 5L)
                    == BlackjackTables.Outcome.BAD_LIMITS, "minimum au-dessus du maximum");
            retirerTable(helper);
            helper.succeed();
        }
    }

    // --- Comptes, registre, alerte --------------------------------------------------------------------------

    /** Chaque manche est notée au registre ; circulation = vendus - misés + payés ; aucun jeton n'apparaît ni ne disparaît. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void chaqueMancheEstNoteEtLesComptesTombentJuste(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("br_gerant");
            tablePosee(helper, gerant);
            e.comptes().recordSale(e.casino, 100L);
            JoueurDeTest a = e.citoyen("br_a");
            JoueurDeTest b = e.citoyen("br_b");
            e.donnerJetons(a, 0, 2, 0);
            e.donnerJetons(b, 6, 0, 0);
            helper.assertTrue(miser(helper, a, ChipValue.FIVE, 2) == BlackjackTables.Outcome.DONE, "a mise 10");
            helper.assertTrue(miser(helper, b, ChipValue.ONE, 6) == BlackjackTables.Outcome.DONE, "b mise 6");
            // a : as + roi (blackjack, 25), b : 10 + 6 = 16 qui reste ; banque 9 + 7 = 16 qui tire un 10 (26) : b gagne.
            cartes(helper, AS, DIX, NEUF, ROI, SIX, SEPT, DIX);
            distribuer(helper);
            helper.assertTrue(geste(helper, b, BlackjackTable.Action.STAND) == BlackjackTables.Outcome.DONE, "b reste");
            BlackjackTable.Round bilan = jusquAuPaiement(helper);
            helper.assertTrue(bilan.staked() == 16L && bilan.paid() == 25L + 12L, "bilan : " + bilan);
            CasinoAccounts comptes = e.comptes();
            helper.assertTrue(comptes.rounds(e.casino) == 1L && comptes.staked(e.casino) == 16L && comptes.paid(e.casino) == 37L,
                    "totaux : " + comptes.rounds(e.casino) + " / " + comptes.staked(e.casino) + " / " + comptes.paid(e.casino));
            helper.assertTrue(comptes.circulationUnits(e.casino) == 100L - 16L + 37L, "circulation = vendus - misés + payés");
            CasinoLedger.Line ligne = comptes.ledger(e.casino).latest(CasinoLedger.Kind.ROUND, 1).get(0);
            helper.assertTrue(ligne.kind() == CasinoLedger.Kind.ROUND && ligne.detail().contains("blackjack")
                    && ligne.detail().contains("misé 16") && ligne.detail().contains("payé 37"), "ligne du registre : " + ligne);
            helper.assertTrue(e.jetons(a) == 25L && e.jetons(b) == 12L, "a 25, b 12 : " + e.jetons(a) + " / " + e.jetons(b));
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : un gain qui fait dépasser les jetons en circulation du coffre déclenche l'alerte de trésorerie. */
    @GameTest(template = "test/plancher", batch = LOT_ALERTE, timeoutTicks = 200)
    public static void unGainAuDessusDuCoffrePrevientLesGerants(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("ba_gerant");
            tablePosee(helper, gerant);
            e.comptes().add(e.casino, dev.oneforallsurvival.economy.Coin.SILVER, 20); // 200 cuivres dans le coffre
            e.comptes().recordSale(e.casino, 20L); // 20 jetons vendus = 200 cuivres : tout juste couverts
            JoueurDeTest joueur = e.citoyen("ba_joueur");
            e.donnerJetons(joueur, 10, 0, 0);
            List<CasinoAlerts.AlertEvent> recus = new ArrayList<>();
            CasinoAlerts.Listener ecoute = (serveur, evenement) -> {
                if (e.casino.equals(evenement.casino())) {
                    recus.add(evenement);
                }
            };
            CasinoAlerts.addListener(ecoute);
            try {
                helper.assertTrue(miser(helper, joueur, ChipValue.ONE, 10) == BlackjackTables.Outcome.DONE, "mise");
                cartes(helper, AS, NEUF, ROI, SEPT);
                jusquAuPaiement(helper); // blackjack : 25 payés, 35 jetons en circulation pour 200 cuivres au coffre
            } finally {
                CasinoAlerts.removeListener(ecoute);
            }
            helper.assertTrue(recus.size() == 1 && recus.get(0).circulation() > recus.get(0).vault(),
                    "une alerte de trésorerie doit partir : " + recus);
            retirerTable(helper);
            helper.succeed();
        }
    }

    // --- Écran, paquets, droits -------------------------------------------------------------------------------

    /** Un clic droit sur la table, ou sur sa collision, ouvre l'écran ; les gestes passent par les paquets et l'état ne montre pas la carte cachée. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void lEcranSOuvreEtLesPaquetsJouentUneMain(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bt_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("bt_joueur");
            e.donnerJetons(joueur, 0, 4, 0);
            BlockPos principal = abs(helper, TABLE);
            helper.assertTrue(BlackjackTableBlock.open(joueur.joueur(), principal)
                    && joueur.joueur().containerMenu instanceof BlackjackMenu, "l'écran s'ouvre");
            joueur.joueur().closeContainer();
            BlockPos collision = abs(helper, COLLISION);
            var etat = helper.getLevel().getBlockState(collision);
            BlockHitResult tir = new BlockHitResult(Vec3.atCenterOf(collision), Direction.UP, collision, false);
            InteractionResult r = etat.use(helper.getLevel(), joueur.joueur(), InteractionHand.MAIN_HAND, tir);
            helper.assertTrue(r.consumesAction() && joueur.joueur().containerMenu instanceof BlackjackMenu,
                    "un clic sur la collision ouvre l'écran : " + r);
            var sortie = BlackjackActionPacket.apply(joueur.joueur(), new BlackjackActionPacket(principal,
                    BlackjackActionPacket.BET, ChipValue.FIVE.ordinal(), 2, 0, 0));
            helper.assertTrue(sortie.isPresent() && sortie.get() == BlackjackTables.Outcome.DONE, "mise par paquet : " + sortie);
            helper.assertTrue(e.jetons(joueur) == 10L && table(helper).stakedBy(joueur.uuid()) == 10L,
                    "10 sur la table, 10 en main : " + e.jetons(joueur));
            cartes(helper, DIX, NEUF, SEPT, HUIT); // joueur 17, banque 9 + 8 = 17
            distribuer(helper);
            BlackjackStatePacket envoye = tables(helper).stateFor(joueur.joueur(), globale(helper), 0);
            helper.assertTrue(envoye != null && envoye.mySeat() == 0 && envoye.dealer().size() == 2
                    && envoye.dealer().get(0).card() == NEUF && envoye.dealer().get(1).card() == -1
                    && envoye.seats().get(0).hands().get(0).cards().size() == 2 && !envoye.manage()
                    && envoye.phase() == BlackjackTable.Phase.PLAYING.ordinal(), "état envoyé : " + envoye);
            // L'état traverse le réseau : relu identique, la carte cachée ne s'y trouve nulle part.
            FriendlyByteBuf tampon = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            envoye.encode(tampon);
            helper.assertTrue(BlackjackStatePacket.decode(tampon).equals(envoye), "l'état relu est identique");
            BlackjackStatePacket etatGerant = tables(helper).stateFor(gerant.joueur(), globale(helper), 0);
            helper.assertTrue(etatGerant != null && etatGerant.manage() && etatGerant.mySeat() == -1 && etatGerant.mask() == 0,
                    "le gérant voit le réglage et aucun geste : " + etatGerant);
            sortie = BlackjackActionPacket.apply(joueur.joueur(), new BlackjackActionPacket(principal,
                    BlackjackActionPacket.STAND, 0, 0, 0, 0));
            helper.assertTrue(sortie.isPresent() && sortie.get() == BlackjackTables.Outcome.DONE, "reste par paquet : " + sortie);
            jusquAuPaiement(helper);
            helper.assertTrue(e.jetons(joueur) == 20L, "égalité rendue : 10 + 10 : " + e.jetons(joueur));
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Un client qui ment ne gagne rien : écran non ouvert, geste inconnu, jeton absurde, bornes, mauvaise table. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unClientQuiMentNeJoueRien(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bv_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("bv_joueur");
            e.donnerJetons(joueur, 50, 0, 0);
            BlockPos principal = abs(helper, TABLE);
            helper.assertTrue(BlackjackActionPacket.apply(joueur.joueur(), new BlackjackActionPacket(principal,
                    BlackjackActionPacket.BET, 0, 1, 0, 0)).isEmpty(), "écran non ouvert : paquet ignoré");
            BlackjackTableBlock.open(joueur.joueur(), principal);
            var faux = BlackjackActionPacket.apply(joueur.joueur(), new BlackjackActionPacket(principal,
                    BlackjackActionPacket.BET, 9, 1, 0, 0));
            helper.assertTrue(faux.isPresent() && faux.get() == BlackjackTables.Outcome.INVALID, "jeton 9 : " + faux);
            faux = BlackjackActionPacket.apply(joueur.joueur(), new BlackjackActionPacket(principal,
                    BlackjackActionPacket.BET, 0, 100, 0, 0));
            helper.assertTrue(faux.isPresent() && faux.get() == BlackjackTables.Outcome.INVALID, "100 jetons d'un geste : " + faux);
            faux = BlackjackActionPacket.apply(joueur.joueur(), new BlackjackActionPacket(principal,
                    BlackjackActionPacket.BET, 0, -5, 0, 0));
            helper.assertTrue(faux.isPresent() && faux.get() == BlackjackTables.Outcome.INVALID, "nombre négatif : " + faux);
            helper.assertTrue(BlackjackActionPacket.apply(joueur.joueur(), new BlackjackActionPacket(principal,
                    99, 0, 0, 0, 0)).isEmpty(), "geste inconnu : ignoré");
            faux = BlackjackActionPacket.apply(joueur.joueur(), new BlackjackActionPacket(principal,
                    BlackjackActionPacket.LIMITS, 0, 0, 1, 1));
            helper.assertTrue(faux.isPresent() && faux.get() == BlackjackTables.Outcome.DENIED,
                    "un citoyen ne règle pas les bornes par paquet : " + faux);
            faux = BlackjackActionPacket.apply(joueur.joueur(), new BlackjackActionPacket(principal,
                    BlackjackActionPacket.DOUBLE, 0, 0, 0, 0));
            helper.assertTrue(faux.isPresent() && faux.get() == BlackjackTables.Outcome.NOT_YOUR_TURN,
                    "doubler sans main : pas son tour : " + faux);
            helper.assertTrue(BlackjackActionPacket.apply(joueur.joueur(), new BlackjackActionPacket(principal.east(8),
                    BlackjackActionPacket.BET, 0, 1, 0, 0)).isEmpty(),
                    "table d'un autre emplacement que celle de l'écran : paquet ignoré");
            helper.assertTrue(e.jetons(joueur) == 50L && !table(helper).hasBets(), "aucun jeton n'a bougé : " + e.jetons(joueur));
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : seule l'équipe casse la table ; casser en pleine manche rend tout, doubles et partages compris. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void seuleLEquipeCasseLaTableEtTouteMiseEstRendue(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest chef = e.equipe("bd2_chef");
            JoueurDeTest gerant = e.gerant("bd2_gerant");
            JoueurDeTest joueur = e.citoyen("bd2_joueur");
            tablePosee(helper, gerant);
            BlockPos principal = abs(helper, TABLE);
            BlockPos collision = abs(helper, COLLISION);
            var etat = helper.getLevel().getBlockState(principal);
            var etatCollision = helper.getLevel().getBlockState(collision);
            for (JoueurDeTest sansDroit : List.of(joueur, gerant)) {
                helper.assertTrue(etat.getDestroyProgress(sansDroit.joueur(), helper.getLevel(), principal) == 0.0F
                        && etatCollision.getDestroyProgress(sansDroit.joueur(), helper.getLevel(), collision) == 0.0F,
                        "dureté infinie pour " + sansDroit.joueur().getName().getString());
                BlockEvent.BreakEvent b1 = new BlockEvent.BreakEvent(helper.getLevel(), principal, etat, sansDroit.joueur());
                BlockEvent.BreakEvent b2 = new BlockEvent.BreakEvent(helper.getLevel(), collision, etatCollision, sansDroit.joueur());
                BlackjackTableBlock.onBreak(b1);
                BlackjackTableBlock.onBreak(b2);
                helper.assertTrue(b1.isCanceled() && b2.isCanceled(), "le bris est annulé pour un non-équipe");
            }
            helper.assertTrue(etat.getDestroyProgress(chef.joueur(), helper.getLevel(), principal) > 0.0F, "l'équipe casse");
            BlockEvent.BreakEvent permis = new BlockEvent.BreakEvent(helper.getLevel(), principal, etat, chef.joueur());
            BlackjackTableBlock.onBreak(permis);
            helper.assertTrue(!permis.isCanceled(), "le bris de l'équipe passe");
            // Une manche en cours : mise de 5, doublée. On casse la collision : tout revient, 10 jetons.
            e.donnerJetons(joueur, 0, 2, 0);
            helper.assertTrue(miser(helper, joueur, ChipValue.FIVE, 1) == BlackjackTables.Outcome.DONE, "mise");
            cartes(helper, CINQ, DIX, SIX, SEPT, DEUX);
            distribuer(helper);
            helper.assertTrue(geste(helper, joueur, BlackjackTable.Action.DOUBLE) == BlackjackTables.Outcome.DONE, "double");
            helper.assertTrue(e.jetons(joueur) == 0L, "tout est sur la table");
            helper.getLevel().destroyBlock(collision, true, chef.joueur());
            helper.assertTrue(helper.getBlockState(TABLE).isAir() && helper.getBlockState(TABLE.east()).isAir(),
                    "casser la collision casse toute la table");
            helper.assertTrue(tables(helper).at(globale(helper)).isEmpty(), "la table n'est plus notée");
            helper.assertTrue(e.jetons(joueur) == 10L, "la mise doublée est rendue en entier : " + e.jetons(joueur));
            helper.succeed();
        }
    }

    // --- Absent, sauvegarde ------------------------------------------------------------------------------------

    /** Cahier : un joueur parti avant la fin retrouve ses gains à sa prochaine connexion. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unJoueurPartiRetrouveSesGainsALaConnexion(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bx_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("bx_joueur");
            String nom = joueur.joueur().getGameProfile().getName();
            java.util.UUID id = joueur.uuid();
            e.donnerJetons(joueur, 4, 0, 0);
            helper.assertTrue(miser(helper, joueur, ChipValue.ONE, 4) == BlackjackTables.Outcome.DONE, "mise");
            cartes(helper, AS, NEUF, ROI, SEPT); // blackjack : 4 + 6 = 10
            joueur.quitter();
            helper.assertTrue(tables(helper).pendingUnits(id) == 0L, "rien d'en attente avant la fin de la manche");
            jusquAuPaiement(helper);
            helper.assertTrue(tables(helper).pendingUnits(id) == 10L,
                    "10 unités gardées pour l'absent : " + tables(helper).pendingUnits(id));
            JoueurDeTest revenu = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(CasinoGameTests.JOUEUR),
                    false, p -> {});
            try {
                helper.assertTrue(e.jetons(revenu) == 10L, "il retrouve 10 unités à la connexion : " + e.jetons(revenu));
                helper.assertTrue(tables(helper).pendingUnits(id) == 0L, "plus rien d'en attente");
            } finally {
                revenu.quitter();
            }
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** La table survit à un redémarrage : manche en cours, mises, cartes et sabot identiques après relecture des données. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void uneMancheSurvitALaSauvegardeEtSeJoueApres(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bz_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("bz_joueur");
            e.donnerJetons(joueur, 0, 3, 0);
            helper.assertTrue(miser(helper, joueur, ChipValue.FIVE, 2) == BlackjackTables.Outcome.DONE, "mise de 10");
            cartes(helper, DIX, DIX, NEUF, SEPT); // joueur 19, banque 17
            distribuer(helper);
            BlackjackTable avant = table(helper);
            CompoundTag sauvee = tables(helper).save(new CompoundTag());
            BlackjackTables relue = BlackjackTables.load(sauvee);
            BlackjackTable apres = relue.at(globale(helper)).orElseThrow().table();
            helper.assertTrue(apres.phase() == BlackjackTable.Phase.PLAYING && apres.deadline() == avant.deadline()
                    && apres.min() == avant.min() && apres.max() == avant.max()
                    && apres.stakedBy(joueur.uuid()) == 10L
                    && apres.seat(0).hands().get(0).cards().equals(avant.seat(0).hands().get(0).cards())
                    && apres.dealer().cards().equals(avant.dealer().cards())
                    && apres.shoe().remaining() == avant.shoe().remaining(), "manche relue identique");
            helper.assertTrue(geste(helper, joueur, BlackjackTable.Action.STAND) == BlackjackTables.Outcome.DONE, "reste");
            BlackjackTable.Round bilan = jusquAuPaiement(helper);
            helper.assertTrue(bilan.shares().get(0).paid() == 20L && e.jetons(joueur) == 25L, "19 contre 17 : 20 rendus, 5 gardés");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Table retirée pendant l'affichage du résultat : le gain dû est payé, pas la mise brute rendue. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void casserLaTablePendantLeResultatPaieLeGain(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bq2_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("bq2_joueur");
            e.donnerJetons(joueur, 2, 0, 0);
            helper.assertTrue(miser(helper, joueur, ChipValue.ONE, 2) == BlackjackTables.Outcome.DONE, "mise");
            cartes(helper, AS, NEUF, ROI, SEPT);
            jusqua(helper, BlackjackTable.Phase.RESULT);
            tables(helper).remove(helper.getLevel().getServer(), globale(helper));
            helper.assertTrue(e.jetons(joueur) == 5L, "le blackjack est payé : 2 + 3 = 5, vu " + e.jetons(joueur));
            helper.assertTrue(e.comptes().rounds(e.casino) == 1L, "la manche est notée");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Le tirage de production (générateur sûr) distribue de vraies cartes : plusieurs manches de suite se paient sans créer de jetons. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void leSabotDeProductionJoueDesManchesQuiSePaientJuste(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("bs2_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("bs2_joueur");
            e.donnerJetons(joueur, 10, 0, 0);
            long depart = e.jetons(joueur);
            long misesTotal = 0L;
            long payesTotal = 0L;
            for (int tour = 0; tour < 6; tour++) {
                long avant = e.jetons(joueur);
                helper.assertTrue(avant >= 1L, "il reste un jeton au tour " + tour);
                helper.assertTrue(miser(helper, joueur, ChipValue.ONE, 1) == BlackjackTables.Outcome.DONE, "mise du tour " + tour);
                BlackjackTable t = table(helper);
                jusquAuTour(helper);
                // Le joueur reste toujours, sans tricher sur les cartes : la table joue au hasard du serveur.
                if (t.phase() == BlackjackTable.Phase.PLAYING) {
                    geste(helper, joueur, BlackjackTable.Action.STAND);
                }
                BlackjackTable.Round bilan = jusquAuPaiement(helper);
                misesTotal += bilan.staked();
                payesTotal += bilan.paid();
                helper.assertTrue(bilan.staked() == 1L && bilan.paid() <= 2L, "bilan du tour " + tour + " : " + bilan);
                helper.assertTrue(e.jetons(joueur) == avant - 1L + bilan.paid(), "jetons du tour " + tour + " : " + e.jetons(joueur));
            }
            helper.assertTrue(e.jetons(joueur) == depart - misesTotal + payesTotal, "aucun jeton créé ni perdu sur six manches");
            helper.assertTrue(e.comptes().rounds(e.casino) == 6L && e.comptes().staked(e.casino) == misesTotal
                    && e.comptes().paid(e.casino) == payesTotal, "six manches notées");
            retirerTable(helper);
            helper.succeed();
        }
    }
}
