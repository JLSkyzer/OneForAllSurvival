package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.casino.ChipValue;
import dev.oneforallsurvival.casino.blackjack.BlackjackTable;
import dev.oneforallsurvival.casino.blackjack.BlackjackTableBlock;
import dev.oneforallsurvival.casino.blackjack.BlackjackTables;
import dev.oneforallsurvival.casino.dice.DiceTable;
import dev.oneforallsurvival.casino.dice.DiceTableBlock;
import dev.oneforallsurvival.casino.dice.DiceTables;
import dev.oneforallsurvival.casino.fairness.CasinoGame;
import dev.oneforallsurvival.casino.fairness.FairBook;
import dev.oneforallsurvival.casino.fairness.FairMath;
import dev.oneforallsurvival.casino.fairness.FairReport;
import dev.oneforallsurvival.casino.fairness.FairnessControl;
import dev.oneforallsurvival.casino.fairness.FairnessData;
import dev.oneforallsurvival.casino.fairness.FairnessReportItem;
import dev.oneforallsurvival.casino.fairness.FairnessService;
import dev.oneforallsurvival.casino.fairness.RigSetting;
import dev.oneforallsurvival.casino.fairness.RiggingPackets;
import dev.oneforallsurvival.casino.roulette.RouletteBet;
import dev.oneforallsurvival.casino.roulette.RouletteDraw;
import dev.oneforallsurvival.casino.roulette.RouletteTable;
import dev.oneforallsurvival.casino.roulette.RouletteTableBlock;
import dev.oneforallsurvival.casino.roulette.RouletteTables;
import dev.oneforallsurvival.casino.slots.SlotMachineBlock;
import dev.oneforallsurvival.casino.slots.SlotMachines;
import dev.oneforallsurvival.police.CriminalRecords;
import dev.oneforallsurvival.police.EvidenceBag;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.role.RoleBook;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La triche et le contrôle d'équité, lot C8 (cahier du casino, features 122 et 123) : droits, réglage secret, trace, tirages
 * truqués et livre d'équité des quatre jeux, contrôle par la police, procès-verbal. Les essais qui fixent un générateur
 * aléatoire global sont seuls dans leur lot.
 */
@GameTestHolder("casino")
@PrefixGameTestTemplate(false)
public final class FairnessGameTests {

    private static final String LOT = "casino_c8";
    private static final String LOT_ROULETTE = "casino_c8_roulette";
    private static final String LOT_HONNETE = "casino_c8_honnete";
    private static final String LOT_AUTRES = "casino_c8_autres";
    private static final BlockPos TABLE = new BlockPos(3, 0, 2);

    private FairnessGameTests() {}

    private static GlobalPos globale(GameTestHelper helper) {
        return GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(TABLE));
    }

    /** {@code build} ne pose que les parties annexes : le bloc principal se pose à part, comme à la main. */
    private static void poserPrincipal(GameTestHelper helper, Block bloc) {
        helper.getLevel().setBlock(helper.absolutePos(TABLE),
                bloc.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH), 3);
    }

    private static void roulette(GameTestHelper helper, String casino) {
        poserPrincipal(helper, CasinoRegistry.ROULETTE_TABLE.get());
        RouletteTableBlock.build(helper.getLevel(), helper.absolutePos(TABLE), Direction.SOUTH, casino);
    }

    private static FairnessService.GameRef jeu(GameTestHelper helper) {
        return FairnessService.resolve(helper.getLevel(), helper.absolutePos(TABLE))
                .orElseThrow(() -> new AssertionError("le jeu n'est pas reconnu"));
    }

    private static JoueurDeTest policier(CasinoGameTests.Essai e, String court) {
        JoueurDeTest j = e.citoyen(court);
        e.livre().assign(j.uuid(), RoleBook.POLICE_ROLE_ID);
        return j;
    }

    private static FairnessService.Result regler(JoueurDeTest j, GameTestHelper helper, RigSetting.Mode mode,
            RigSetting.Strength force, String cible) {
        return FairnessService.rig(j.joueur(), jeu(helper), mode, force, cible);
    }

    /** Fait jouer {@code tours} lancers de roulette à ce joueur (un plein et une chance simple). */
    private static void jouerRoulette(GameTestHelper helper, CasinoGameTests.Essai e, JoueurDeTest j, int tours,
            Random hasard) {
        RouletteTables tables = RouletteTables.get(e.serveur());
        GlobalPos pos = globale(helper);
        for (int i = 0; i < tours; i++) {
            j.joueur().getInventory().clearContent();
            e.donnerJetons(j, 20, 0, 0);
            helper.assertTrue(tables.place(j.joueur(), pos, RouletteBet.straight(hasard.nextInt(37)).orElseThrow(),
                    ChipValue.ONE, 2) == RouletteTables.Outcome.DONE, "mise sur un plein refusée au tour " + i);
            helper.assertTrue(tables.place(j.joueur(), pos, RouletteBet.simple(RouletteBet.Kind.RED).orElseThrow(),
                    ChipValue.ONE, 10) == RouletteTables.Outcome.DONE, "mise sur rouge refusée au tour " + i);
            RouletteTable table = tables.at(pos).orElseThrow().table();
            tables.tickAt(e.serveur(), pos, table.deadline(), null);
            tables.tickAt(e.serveur(), pos, table.deadline(), null);
            helper.assertTrue(table.phase() == RouletteTable.Phase.IDLE, "le tour " + i + " devait être payé");
        }
    }

    // --- Droits, réglage secret et trace ------------------------------------------------------------------------------

    /** Cahier : seul un gérant du casino du jeu truque ; les autres n'apprennent rien ; chaque changement est tracé. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void seulUnGerantDuCasinoTruqueEtLaTraceReste(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = new CasinoGameTests.Essai(helper)) {
            JoueurDeTest gerant = e.gerant("c8_gerant");
            JoueurDeTest citoyen = e.citoyen("c8_citoyen");
            JoueurDeTest equipe = e.equipe("c8_equipe");
            String autre = "Autre " + e.sfx;
            e.comptes().create(autre);
            JoueurDeTest ailleurs = e.citoyen("c8_ailleurs");
            e.comptes().addManager(ailleurs.uuid(), autre);
            roulette(helper, e.casino);
            for (JoueurDeTest refus : new JoueurDeTest[] {citoyen, equipe, ailleurs}) {
                helper.assertTrue(regler(refus, helper, RigSetting.Mode.HOUSE, RigSetting.Strength.STRONG, "")
                        == FairnessService.Result.DENIED, "seul le gérant de ce casino truque");
                helper.assertTrue(RiggingPackets.stateFor(refus.joueur(), helper.absolutePos(TABLE), 0).isEmpty(),
                        "le réglage secret ne part chez personne d'autre");
                helper.assertTrue(RiggingPackets.Set.apply(refus.joueur(), new RiggingPackets.Set(
                        helper.absolutePos(TABLE), 1, 2, "")).isEmpty(), "le paquet d'un autre est ignoré");
            }
            helper.assertTrue(RiggingPackets.stateFor(gerant.joueur(), helper.absolutePos(TABLE), 0).isPresent(),
                    "le gérant voit son onglet");
            helper.assertTrue(regler(gerant, helper, RigSetting.Mode.PLAYER, RigSetting.Strength.LIGHT, "Personne_xyz")
                    == FairnessService.Result.UNKNOWN_PLAYER, "un joueur inconnu est refusé");
            helper.assertTrue(regler(gerant, helper, RigSetting.Mode.PLAYER, RigSetting.Strength.LIGHT,
                    citoyen.joueur().getGameProfile().getName()) == FairnessService.Result.OK, "complice désigné");
            helper.assertTrue(regler(gerant, helper, RigSetting.Mode.HOUSE, RigSetting.Strength.STRONG, "")
                    == FairnessService.Result.OK, "réglage casino");
            helper.assertTrue(regler(gerant, helper, RigSetting.Mode.HOUSE, RigSetting.Strength.STRONG, "")
                    == FairnessService.Result.NO_CHANGE, "le même réglage ne note rien");
            helper.assertTrue(regler(gerant, helper, RigSetting.Mode.NONE, RigSetting.Strength.LIGHT, "")
                    == FairnessService.Result.OK, "retour à la normale");
            helper.assertTrue(regler(gerant, helper, RigSetting.Mode.HOUSE, RigSetting.Strength.MEDIUM, "")
                    == FairnessService.Result.OK, "réglage casino à nouveau");
            helper.assertTrue(FairnessService.cancel(e.serveur(), e.casino, equipe.uuid(), "Equipe") == 1,
                    "l'équipe annule le jeu truqué");
            FairBook book = FairnessData.get(e.serveur()).existing(globale(helper));
            helper.assertTrue(book != null && !book.setting().rigged() && book.changes().size() == 5,
                    "cinq changements tracés, dont l'annulation : " + (book == null ? "-" : book.changes().size()));
            helper.assertTrue(book.changes().get(4).note().equals("staff"), "l'annulation est signée de l'équipe");
            // Casser la table n'efface pas la trace.
            helper.setBlock(TABLE, Blocks.AIR);
            RouletteTables.get(e.serveur()).remove(e.serveur(), globale(helper));
            helper.assertTrue(FairnessData.get(e.serveur()).existing(globale(helper)) == null
                    && FairnessData.get(e.serveur()).removed(e.casino, CasinoGame.ROULETTE).stream()
                            .anyMatch(b -> b.changes().size() == 5), "la trace du jeu retiré reste");
            roulette(helper, e.casino);
            FairReport report = FairnessControl.report(e.serveur(), jeu(helper), "Agent");
            helper.assertTrue(report.history().size() == 5 && report.history().get(0).removedGame(),
                    "le rapport liste les changements de la table retirée : " + report.history().size());
            helper.setBlock(TABLE, Blocks.AIR);
            helper.succeed();
        }
    }

    /** Cahier : « sans objet : le casino ne joue pas » au duel de dés. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void auDuelDeDesLeCasinoNeSeFavorisePas(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = new CasinoGameTests.Essai(helper)) {
            JoueurDeTest gerant = e.gerant("c8d_gerant");
            poserPrincipal(helper, CasinoRegistry.DICE_TABLE.get());
            DiceTableBlock.build(helper.getLevel(), helper.absolutePos(TABLE), Direction.SOUTH, e.casino);
            helper.assertTrue(regler(gerant, helper, RigSetting.Mode.HOUSE, RigSetting.Strength.STRONG, "")
                    == FairnessService.Result.NOT_FOR_THIS_GAME, "le casino ne joue pas aux dés");
            helper.setBlock(TABLE, Blocks.AIR);
            helper.succeed();
        }
    }

    // --- Roulette jouée pour de vrai -----------------------------------------------------------------------------------

    /** Cahier : un jeu truqué fort se voit dans les chiffres, avec des parties réellement jouées et payées. */
    @GameTest(template = "test/plancher", batch = LOT_ROULETTE, timeoutTicks = 400)
    public static void uneRouletteTruqueeFortEstDeclareeAnormale(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = new CasinoGameTests.Essai(helper)) {
            JoueurDeTest gerant = e.gerant("c8r_gerant");
            JoueurDeTest complice = e.citoyen("c8r_ami");
            roulette(helper, e.casino);
            helper.assertTrue(regler(gerant, helper, RigSetting.Mode.PLAYER, RigSetting.Strength.STRONG,
                    complice.joueur().getGameProfile().getName()) == FairnessService.Result.OK, "réglage posé");
            RouletteDraw.useSource(new Random(5)::nextInt);
            try {
                jouerRoulette(helper, e, complice, 500, new Random(6));
            } finally {
                RouletteDraw.useSource(null);
            }
            FairReport report = FairnessControl.report(e.serveur(), jeu(helper), "Agent");
            helper.assertTrue(report.rounds() == 500 && report.verdict() == FairMath.Verdict.ABNORMAL,
                    "500 parties truquées : " + report.rounds() + " " + report.verdict() + " z " + report.z());
            helper.assertTrue(report.winners().size() == 1 && report.winners().get(0).id().equals(complice.uuid()),
                    "le complice est désigné : " + report.winners());
            helper.assertTrue(report.setting().favours(complice.uuid()) && report.history().size() == 1
                    && report.setBy().equals(gerant.joueur().getGameProfile().getName()),
                    "le réglage, son auteur et sa trace sont au rapport");
            helper.assertTrue(report.returnPercent() > 110 && Math.abs(report.normalPercent() - 97.3) < 0.1,
                    "taux réel " + report.returnPercent() + " normal " + report.normalPercent());
            helper.assertTrue(FairReport.fromTag(report.toTag()).equals(report), "le rapport survit au NBT");
            FairnessData relu = FairnessData.load(FairnessData.get(e.serveur()).save(new net.minecraft.nbt.CompoundTag()));
            helper.assertTrue(relu.existing(globale(helper)).rounds().size() == 500, "le livre survit à la sauvegarde");
            helper.setBlock(TABLE, Blocks.AIR);
            helper.succeed();
        }
    }

    /** Cahier : un jeu honnête n'est pas déclaré anormal, même avec des mises sur des pleins. */
    @GameTest(template = "test/plancher", batch = LOT_HONNETE, timeoutTicks = 400)
    public static void uneRouletteHonneteResteDansLaNormale(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = new CasinoGameTests.Essai(helper)) {
            JoueurDeTest joueur = e.citoyen("c8h_joueur");
            roulette(helper, e.casino);
            RouletteDraw.useSource(new Random(7)::nextInt);
            try {
                jouerRoulette(helper, e, joueur, 200, new Random(8));
            } finally {
                RouletteDraw.useSource(null);
            }
            FairReport report = FairnessControl.report(e.serveur(), jeu(helper), "Agent");
            helper.assertTrue(report.verdict() == FairMath.Verdict.NORMAL && report.winners().isEmpty()
                    && !report.setting().rigged(), "honnête : " + report.verdict() + " z " + report.z());
            helper.setBlock(TABLE, Blocks.AIR);
            helper.succeed();
        }
    }

    // --- Les autres jeux ----------------------------------------------------------------------------------------------

    /** La machine à sous truquée pour le casino rend bien moins, et chaque tour est au livre. */
    @GameTest(template = "test/plancher", batch = LOT_AUTRES, timeoutTicks = 800)
    public static void laMachineASousTruqueeEstRevelee(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = new CasinoGameTests.Essai(helper)) {
            JoueurDeTest gerant = e.gerant("c8s_gerant");
            JoueurDeTest joueur = e.citoyen("c8s_joueur");
            poserPrincipal(helper, CasinoRegistry.SLOT_MACHINE.get());
            SlotMachineBlock.build(helper.getLevel(), helper.absolutePos(TABLE), Direction.SOUTH, e.casino);
            helper.assertTrue(regler(gerant, helper, RigSetting.Mode.HOUSE, RigSetting.Strength.STRONG, "")
                    == FairnessService.Result.OK, "réglage posé");
            SlotMachines machines = SlotMachines.get(e.serveur());
            GlobalPos pos = globale(helper);
            SlotMachines.useSource(new Random(9)::nextInt);
            try {
                for (int i = 0; i < FairBook.MAX_ROUNDS + 20; i++) {
                    joueur.joueur().getInventory().clearContent();
                    e.donnerJetons(joueur, 5, 0, 0);
                    helper.assertTrue(machines.pull(joueur.joueur(), pos, 1, 0, 0) == SlotMachines.Outcome.DONE,
                            "tour refusé " + i);
                    machines.tickAt(e.serveur(), pos, SlotMachines.now(e.serveur()) + 100_000L + i * 2L + 1L);
                }
            } finally {
                SlotMachines.useSource(null);
            }
            FairReport report = FairnessControl.report(e.serveur(), jeu(helper), "Agent");
            helper.assertTrue(report.rounds() == FairBook.MAX_ROUNDS, "les 500 dernières parties : " + report.rounds());
            helper.assertTrue(report.normalPercent() > 85 && report.normalPercent() < 100,
                    "taux normal annoncé : " + report.normalPercent());
            // Le retour observé n'est pas exigé sous le normal : un seul gros gain le fait passer au-dessus ; le
            // verdict vient alors de la répartition des rouleaux.
            helper.assertTrue(report.verdict() == FairMath.Verdict.ABNORMAL && report.z() < 0,
                    "machine truquée : " + report.verdict() + " z " + report.z() + " retour " + report.returnPercent());
            helper.setBlock(TABLE, Blocks.AIR);
            helper.succeed();
        }
    }

    /** Au blackjack, chaque carte passe par le livre ; truqué pour le casino, la banque reçoit de meilleures cartes. */
    @GameTest(template = "test/plancher", batch = LOT_AUTRES, timeoutTicks = 800)
    public static void leBlackjackTruqueSeVoitAuxCartes(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = new CasinoGameTests.Essai(helper)) {
            JoueurDeTest gerant = e.gerant("c8b_gerant");
            JoueurDeTest joueur = e.citoyen("c8b_joueur");
            poserPrincipal(helper, CasinoRegistry.BLACKJACK_TABLE.get());
            BlackjackTableBlock.build(helper.getLevel(), helper.absolutePos(TABLE), Direction.SOUTH, e.casino);
            helper.assertTrue(regler(gerant, helper, RigSetting.Mode.HOUSE, RigSetting.Strength.STRONG, "")
                    == FairnessService.Result.OK, "réglage posé");
            BlackjackTables tables = BlackjackTables.get(e.serveur());
            GlobalPos pos = globale(helper);
            Random hasard = new Random(10);
            FairnessService.useSource(hasard::nextInt);
            try {
                BlackjackTable table = tables.at(pos).orElseThrow().table();
                table.useShuffleSource(hasard::nextInt);
                for (int i = 0; i < 300; i++) {
                    joueur.joueur().getInventory().clearContent();
                    e.donnerJetons(joueur, 5, 0, 0);
                    helper.assertTrue(tables.bet(joueur.joueur(), pos, ChipValue.ONE, 1) == BlackjackTables.Outcome.DONE,
                            "mise refusée " + i);
                    int garde = 0;
                    while (table.phase() != BlackjackTable.Phase.IDLE && garde++ < 100) {
                        if (table.phase() == BlackjackTable.Phase.PLAYING) {
                            tables.act(joueur.joueur(), pos, BlackjackTable.Action.STAND);
                        } else {
                            tables.tickAt(e.serveur(), pos, table.deadline());
                        }
                    }
                    helper.assertTrue(table.phase() == BlackjackTable.Phase.IDLE, "manche non payée " + i);
                }
            } finally {
                FairnessService.useSource(null);
            }
            FairReport report = FairnessControl.report(e.serveur(), jeu(helper), "Agent");
            helper.assertTrue(report.rounds() == 300 && report.verdict() == FairMath.Verdict.ABNORMAL && report.z() < 0
                    && report.normalPercent() < 0,
                    "blackjack truqué : " + report.rounds() + " " + report.verdict() + " z " + report.z());
            helper.setBlock(TABLE, Blocks.AIR);
            helper.succeed();
        }
    }

    /** Au duel de dés, le complice fait de plus gros totaux ; le livre note les deux lanceurs. */
    @GameTest(template = "test/plancher", batch = LOT_AUTRES, timeoutTicks = 800)
    public static void leDuelDeDesTruqueDesigneLeComplice(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = new CasinoGameTests.Essai(helper)) {
            JoueurDeTest gerant = e.gerant("c8x_gerant");
            JoueurDeTest complice = e.citoyen("c8x_ami");
            JoueurDeTest autre = e.citoyen("c8x_autre");
            poserPrincipal(helper, CasinoRegistry.DICE_TABLE.get());
            DiceTableBlock.build(helper.getLevel(), helper.absolutePos(TABLE), Direction.SOUTH, e.casino);
            helper.assertTrue(regler(gerant, helper, RigSetting.Mode.PLAYER, RigSetting.Strength.STRONG,
                    complice.joueur().getGameProfile().getName()) == FairnessService.Result.OK, "réglage posé");
            DiceTables tables = DiceTables.get(e.serveur());
            GlobalPos pos = globale(helper);
            Random hasard = new Random(12);
            FairnessService.useSource(hasard::nextInt);
            try {
                DiceTable table = tables.at(pos).orElseThrow().table();
                for (int i = 0; i < 100; i++) {
                    complice.joueur().getInventory().clearContent();
                    autre.joueur().getInventory().clearContent();
                    e.donnerJetons(complice, 5, 0, 0);
                    e.donnerJetons(autre, 5, 0, 0);
                    tables.bet(complice.joueur(), pos, ChipValue.ONE, 2);
                    tables.bet(autre.joueur(), pos, ChipValue.ONE, 2);
                    int garde = 0;
                    while (table.phase() != DiceTable.Phase.IDLE && garde++ < 200) {
                        if (table.phase() == DiceTable.Phase.ROLLING) {
                            tables.throwDice(complice.joueur(), pos, () -> 1 + hasard.nextInt(6));
                            tables.throwDice(autre.joueur(), pos, () -> 1 + hasard.nextInt(6));
                        }
                        if (table.phase() != DiceTable.Phase.ROLLING) {
                            tables.tickAt(e.serveur(), pos, table.deadline());
                        }
                    }
                    helper.assertTrue(table.phase() == DiceTable.Phase.IDLE, "duel non payé " + i);
                }
            } finally {
                FairnessService.useSource(null);
            }
            FairReport report = FairnessControl.report(e.serveur(), jeu(helper), "Agent");
            helper.assertTrue(report.rounds() == 100 && report.verdict() == FairMath.Verdict.ABNORMAL && report.z() > 0,
                    "dés truqués : " + report.rounds() + " " + report.verdict() + " z " + report.z());
            helper.assertTrue(report.winners().size() == 1 && report.winners().get(0).id().equals(complice.uuid()),
                    "le complice est désigné : " + report.winners());
            helper.setBlock(TABLE, Blocks.AIR);
            helper.succeed();
        }
    }

    // --- Le contrôle et le procès-verbal ------------------------------------------------------------------------------

    private static InteractionResult controler(GameTestHelper helper, JoueurDeTest agent, BlockPos bloc) {
        ServerPlayer p = agent.joueur();
        ItemStack outil = new ItemStack(CasinoRegistry.FAIRNESS_TESTER.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, outil);
        BlockHitResult tir = new BlockHitResult(Vec3.atCenterOf(bloc), Direction.UP, bloc, false);
        return outil.getItem().onItemUseFirst(p.getMainHandItem(),
                new UseOnContext(p.serverLevel(), p, InteractionHand.MAIN_HAND, p.getMainHandItem(), tir));
    }

    private static void attendre(JoueurDeTest agent) {
        for (int i = 0; i < FairnessControl.DURATION_TICKS; i++) {
            FairnessControl.tick(agent.joueur());
        }
    }

    /**
     * Cahier : seul un policier contrôle ; quelques secondes ; le rapport ; le journal ; les gérants prévenus sans le
     * rapport ; le jeu n'est pas remis à la normale ; le procès-verbal se range au dossier et se joint au casier.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lePolicierControleEtDresseLeProcesVerbal(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = new CasinoGameTests.Essai(helper)) {
            JoueurDeTest gerant = e.gerant("c8p_gerant");
            JoueurDeTest citoyen = e.citoyen("c8p_citoyen");
            JoueurDeTest agent = policier(e, "c8p_agent");
            roulette(helper, e.casino);
            regler(gerant, helper, RigSetting.Mode.HOUSE, RigSetting.Strength.LIGHT, "");
            // Sur un bloc de collision de la table, comme sur le bloc principal.
            BlockPos bord = helper.absolutePos(TABLE.east());
            helper.assertTrue(controler(helper, citoyen, bord).consumesAction()
                    && !FairnessControl.running(citoyen.uuid()), "un citoyen ne contrôle rien");
            helper.assertTrue(controler(helper, agent, bord).consumesAction()
                    && FairnessControl.running(agent.uuid()), "le contrôle commence");
            agent.joueur().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            FairnessControl.tick(agent.joueur());
            helper.assertTrue(!FairnessControl.running(agent.uuid()), "outil rangé : contrôle interrompu");
            helper.assertTrue(FairnessControl.seal(agent.joueur()).isEmpty(), "rien à dresser après une interruption");
            controler(helper, agent, bord);
            for (int i = 0; i < FairnessControl.DURATION_TICKS - 1; i++) {
                FairnessControl.tick(agent.joueur());
            }
            helper.assertTrue(FairnessControl.running(agent.uuid()), "le contrôle dure quatre secondes");
            FairnessControl.tick(agent.joueur());
            helper.assertTrue(!FairnessControl.running(agent.uuid())
                    && !FairnessControl.lastOf(agent.uuid()).isEmpty(), "le rapport est prêt");
            helper.assertTrue(FairnessService.setting(e.serveur(), globale(helper)).rigged(),
                    "le contrôle ne change rien au jeu");
            PoliceJournal journal = PoliceJournal.get(e.serveur());
            helper.assertTrue(journal.all().stream().anyMatch(x -> x.action() == PoliceAction.FAIRNESS_CHECK
                    && x.author().equals(agent.uuid()) && x.detail().contains(e.casino)), "le contrôle est au journal");

            ItemStack pv = FairnessControl.seal(agent.joueur()).orElseThrow(() -> new AssertionError("pas de PV"));
            FairReport dresse = FairnessReportItem.read(pv);
            helper.assertTrue(dresse != null && dresse.caseNumber().matches("\\d{4}-\\d{4}")
                    && dresse.setting().mode() == RigSetting.Mode.HOUSE, "PV numéroté avec le réglage");
            helper.assertTrue(agent.joueur().getInventory().items.stream()
                    .anyMatch(s -> s.is(CasinoRegistry.FAIRNESS_REPORT.get())), "le PV est remis au policier");
            helper.assertTrue(FairnessControl.seal(agent.joueur()).isEmpty(), "un seul PV par contrôle");
            helper.assertTrue(EvidenceBag.refusal(new ItemStack(PoliceRegistry.EVIDENCE_BAG.get()), pv)
                    == EvidenceBag.Refusal.NONE, "le PV se range dans un sac de preuves");
            helper.assertTrue(!FairnessReportItem.join(citoyen.joueur(), gerant.joueur(), pv),
                    "un citoyen ne joint rien à un casier");
            helper.assertTrue(FairnessReportItem.join(agent.joueur(), gerant.joueur(), pv), "joint au casier");
            helper.assertTrue(CriminalRecords.get(e.serveur()).lines(gerant.uuid()).stream()
                    .filter(l -> l.action() == PoliceAction.FAIRNESS_NOTE && l.text().contains(dresse.caseNumber()))
                    .count() == 1, "une ligne du PV au casier, une seule");
            helper.setBlock(TABLE, Blocks.AIR);
            helper.succeed();
        }
    }
}
