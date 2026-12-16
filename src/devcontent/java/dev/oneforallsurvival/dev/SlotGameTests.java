package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.casino.CasinoAccounts;
import dev.oneforallsurvival.casino.CasinoConfig;
import dev.oneforallsurvival.casino.CasinoLedger;
import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.casino.CasinoSelection;
import dev.oneforallsurvival.casino.slots.SlotActionPacket;
import dev.oneforallsurvival.casino.slots.SlotMachine;
import dev.oneforallsurvival.casino.slots.SlotMachineBlock;
import dev.oneforallsurvival.casino.slots.SlotMachines;
import dev.oneforallsurvival.casino.slots.SlotMenu;
import dev.oneforallsurvival.casino.slots.SlotOdds;
import dev.oneforallsurvival.casino.slots.SlotReels;
import dev.oneforallsurvival.casino.slots.SlotStatePacket;
import dev.oneforallsurvival.casino.slots.SlotSymbol;
import java.util.List;
import java.util.UUID;
import java.util.function.IntUnaryOperator;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La machine à sous, lot C6 (cahier du casino, feature 120, section 8) : pose reliée à un coffre, levier et mise, paiement, jackpot,
 * comptes et registre, droits, paquets menteurs, joueur absent, sauvegarde. Le tirage est imposé par {@code useSource} (état global
 * du serveur) : les essais qui le font sont dans le lot {@link #LOT_TIRAGE} (un seul à la fois) et le rendent dans {@code finally}.
 */
@GameTestHolder("casino")
@PrefixGameTestTemplate(false)
public final class SlotGameTests {

    private static final String LOT = "casino_c6";
    private static final String LOT_TIRAGE = "casino_c6_tirage";
    private static final BlockPos MACHINE = new BlockPos(3, 0, 3);

    private SlotGameTests() {}

    private static CasinoGameTests.Essai nouvel(GameTestHelper helper) {
        return new CasinoGameTests.Essai(helper);
    }

    private static GlobalPos globale(GameTestHelper helper) {
        return GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(MACHINE));
    }

    private static SlotMachines machines(GameTestHelper helper) {
        return SlotMachines.get(helper.getLevel().getServer());
    }

    private static SlotMachines.Entry entree(GameTestHelper helper) {
        return machines(helper).at(globale(helper)).orElseThrow(() -> new AssertionError("la machine n'est pas notée"));
    }

    private static InteractionResult poser(GameTestHelper helper, JoueurDeTest poseur) {
        ServerPlayer p = poseur.joueur();
        ItemStack pile = new ItemStack(CasinoRegistry.SLOT_MACHINE_ITEM.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, pile);
        BlockPos sol = helper.absolutePos(MACHINE.below());
        BlockHitResult tir = new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false);
        return pile.useOn(new UseOnContext(p.serverLevel(), p, InteractionHand.MAIN_HAND, pile, tir));
    }

    private static void posee(GameTestHelper helper, JoueurDeTest chef) {
        InteractionResult r = poser(helper, chef);
        helper.assertTrue(r.consumesAction() && helper.getBlockState(MACHINE).is(CasinoRegistry.SLOT_MACHINE.get()),
                "la machine devait se poser : " + r);
    }

    private static void retirer(GameTestHelper helper) {
        helper.setBlock(MACHINE, Blocks.AIR);
        helper.setBlock(MACHINE.above(), Blocks.AIR);
    }

    /** Le jet qui fait tomber ce symbole sur un rouleau, selon les chances réellement en vigueur. */
    private static int jet(SlotSymbol symbole) {
        SlotOdds odds = SlotMachines.currentOdds();
        int cursor = 0;
        for (SlotSymbol s : SlotSymbol.values()) {
            if (s == symbole) {
                return cursor;
            }
            cursor += odds.weight(s);
        }
        throw new IllegalStateException();
    }

    /** Impose le tirage : ces trois symboles, puis la première case de la bande pour chacun. */
    private static void tirage(SlotSymbol a, SlotSymbol b, SlotSymbol c) {
        int[] rolls = {jet(a), jet(b), jet(c), 0, 0, 0};
        int[] i = {0};
        IntUnaryOperator source = bound -> i[0] < rolls.length ? rolls[i[0]++] % bound : 0;
        SlotMachines.useSource(source);
    }

    /** Fait finir le tour : le paiement est dû à l'échéance de la machine. */
    private static void payer(GameTestHelper helper) {
        SlotMachine machine = entree(helper).machine();
        helper.assertTrue(machine.phase() == SlotMachine.Phase.SPINNING, "un tour doit tourner");
        long echeance = machine.spin().settleAt();
        machines(helper).tickAt(helper.getLevel().getServer(), globale(helper), echeance + 1L);
        helper.assertTrue(machine.phase() == SlotMachine.Phase.IDLE, "le tour est payé et la machine libre");
    }

    // --- Pose et droits ------------------------------------------------------------------------------

    /** Cahier : posée par un gérant, la machine est reliée à son coffre ; deux blocs de haut ; elle exige sa place. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneMachinePoseeParUnGerantEstReliee(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("sp_gerant");
            helper.setBlock(MACHINE.above(), Blocks.STONE);
            helper.assertTrue(!poser(helper, gerant).consumesAction()
                    && !helper.getBlockState(MACHINE).is(CasinoRegistry.SLOT_MACHINE.get()),
                    "sans le bloc du dessus libre, pas de machine");
            helper.setBlock(MACHINE.above(), Blocks.AIR);
            posee(helper, gerant);
            helper.assertTrue(entree(helper).casino().equals(e.casino), "reliée au casino du gérant");
            helper.assertTrue(helper.getBlockState(MACHINE.above()).is(CasinoRegistry.SLOT_MACHINE_PART.get()),
                    "le bloc du dessus est la collision");
            helper.assertTrue(entree(helper).machine().poolUnits() == CasinoConfig.slotsJackpotSeed(),
                    "la cagnotte part du montant de départ");
            helper.assertTrue(SlotMachines.count(helper.getLevel().getServer(), e.casino) == 1, "une machine pour ce casino");
            retirer(helper);
            helper.succeed();
        }
    }

    /** Cahier : un citoyen sans statut ne pose pas ; l'équipe sans coffre retenu non plus ; avec le coffre retenu, oui. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laPoseSuitLesReglesDeLiaison(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest chef = e.equipe("sl_chef");
            JoueurDeTest citoyen = e.citoyen("sl_citoyen");
            helper.assertTrue(!poser(helper, citoyen).consumesAction(), "un citoyen ne pose pas");
            helper.assertTrue(!poser(helper, chef).consumesAction(), "l'équipe sans statut ni coffre retenu : refusé");
            CasinoSelection.select(chef.uuid(), e.casino);
            helper.assertTrue(poser(helper, chef).consumesAction() && entree(helper).casino().equals(e.casino),
                    "avec le coffre retenu, la machine est reliée");
            retirer(helper);
            helper.succeed();
        }
    }

    /** Cahier : seule l'équipe casse la machine ; casser la collision retire tout et note la cagnotte perdue. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void seuleLEquipeCasseLaMachine(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest chef = e.equipe("sd_chef");
            JoueurDeTest gerant = e.gerant("sd_gerant");
            JoueurDeTest citoyen = e.citoyen("sd_citoyen");
            posee(helper, gerant);
            BlockPos principal = helper.absolutePos(MACHINE);
            BlockPos collision = helper.absolutePos(MACHINE.above());
            var etat = helper.getLevel().getBlockState(principal);
            var etatCollision = helper.getLevel().getBlockState(collision);
            for (JoueurDeTest sansDroit : List.of(gerant, citoyen)) {
                helper.assertTrue(etat.getDestroyProgress(sansDroit.joueur(), helper.getLevel(), principal) == 0.0F,
                        "dureté infinie pour qui n'est pas de l'équipe");
                BlockEvent.BreakEvent b1 = new BlockEvent.BreakEvent(helper.getLevel(), principal, etat, sansDroit.joueur());
                BlockEvent.BreakEvent b2 = new BlockEvent.BreakEvent(helper.getLevel(), collision, etatCollision,
                        sansDroit.joueur());
                SlotMachineBlock.onBreak(b1);
                SlotMachineBlock.onBreak(b2);
                helper.assertTrue(b1.isCanceled() && b2.isCanceled(), "le bris est annulé");
            }
            helper.assertTrue(etat.getDestroyProgress(chef.joueur(), helper.getLevel(), principal) > 0.0F, "l'équipe casse");
            helper.getLevel().destroyBlock(collision, true, chef.joueur());
            helper.assertTrue(helper.getBlockState(MACHINE).isAir() && helper.getBlockState(MACHINE.above()).isAir(),
                    "casser la collision retire les deux blocs");
            helper.assertTrue(machines(helper).at(globale(helper)).isEmpty(), "la machine n'est plus notée");
            CasinoLedger.Line ligne = e.comptes().ledger(e.casino).latest(CasinoLedger.Kind.REMOVED, 1).get(0);
            helper.assertTrue(ligne.detail().contains("cagnotte de " + CasinoConfig.slotsJackpotSeed()),
                    "le registre note la cagnotte perdue : " + ligne.detail());
            helper.succeed();
        }
    }

    // --- Levier, mise, paiement ----------------------------------------------------------------------

    /** Cahier : la mise quitte l'inventaire au levier ; refusée hors bornes, sans jetons, ou pendant un tour. */
    @GameTest(template = "test/plancher", batch = LOT_TIRAGE, timeoutTicks = 200)
    public static void leLevierPrendLaMiseEtRefuseLesMisesFausses(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("sm_gerant");
            posee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("sm_joueur");
            e.donnerJetons(joueur, 20, 2, 0);
            GlobalPos pos = globale(helper);
            SlotMachines m = machines(helper);
            helper.assertTrue(m.setLimits(gerant.joueur(), pos, 2, 29) == SlotMachines.Outcome.DONE, "bornes 2 à 29");
            helper.assertTrue(m.pull(joueur.joueur(), pos, 1, 0, 0) == SlotMachines.Outcome.BELOW_MIN, "1 : trop bas");
            helper.assertTrue(m.pull(joueur.joueur(), pos, 20, 2, 0) == SlotMachines.Outcome.ABOVE_MAX, "30 : trop haut");
            helper.assertTrue(m.pull(joueur.joueur(), pos, 0, 0, 0) == SlotMachines.Outcome.INVALID, "mise vide");
            helper.assertTrue(m.pull(joueur.joueur(), pos, 100, 0, 0) == SlotMachines.Outcome.INVALID, "100 jetons d'un geste");
            helper.assertTrue(m.pull(joueur.joueur(), pos, 0, 0, 1) == SlotMachines.Outcome.NO_CHIPS, "jeton de 25 absent");
            helper.assertTrue(e.jetons(joueur) == 30L, "rien n'a bougé : " + e.jetons(joueur));
            try {
                tirage(SlotSymbol.PLUM, SlotSymbol.PLUM, SlotSymbol.PLUM);
                helper.assertTrue(m.pull(joueur.joueur(), pos, 5, 0, 0) == SlotMachines.Outcome.DONE, "mise de 5");
                helper.assertTrue(e.jetons(joueur) == 25L, "5 jetons pris : " + e.jetons(joueur));
                helper.assertTrue(m.pull(joueur.joueur(), pos, 5, 0, 0) == SlotMachines.Outcome.BUSY, "un tour à la fois");
                helper.assertTrue(e.jetons(joueur) == 25L, "la mise refusée n'est pas prise");
                payer(helper);
            } finally {
                SlotMachines.useSource(null);
            }
            helper.assertTrue(e.jetons(joueur) == 25L, "tour perdu : rien n'est rendu");
            retirer(helper);
            helper.succeed();
        }
    }

    /** Cahier : un tour gagnant est payé à la fin des rouleaux, pas avant ; les comptes et le registre le notent. */
    @GameTest(template = "test/plancher", batch = LOT_TIRAGE, timeoutTicks = 200)
    public static void unTourGagnantEstPayeALaFinEtNote(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("sg_gerant");
            posee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("sg_joueur");
            e.comptes().recordSale(e.casino, 100L);
            e.donnerJetons(joueur, 10, 0, 0);
            GlobalPos pos = globale(helper);
            try {
                tirage(SlotSymbol.BAR, SlotSymbol.BAR, SlotSymbol.BAR);
                helper.assertTrue(machines(helper).pull(joueur.joueur(), pos, 10, 0, 0) == SlotMachines.Outcome.DONE, "mise");
                SlotMachine machine = entree(helper).machine();
                machines(helper).tickAt(helper.getLevel().getServer(), pos, machine.spin().settleAt() - 1L);
                helper.assertTrue(e.jetons(joueur) == 0L && machine.phase() == SlotMachine.Phase.SPINNING,
                        "avant l'échéance rien n'est payé");
                payer(helper);
            } finally {
                SlotMachines.useSource(null);
            }
            helper.assertTrue(e.jetons(joueur) == 800L, "BAR BAR BAR : 80 x 10 jetons : " + e.jetons(joueur));
            CasinoAccounts comptes = e.comptes();
            helper.assertTrue(comptes.rounds(e.casino) == 1L && comptes.staked(e.casino) == 10L && comptes.paid(e.casino) == 800L,
                    "totaux : " + comptes.rounds(e.casino) + "/" + comptes.staked(e.casino) + "/" + comptes.paid(e.casino));
            helper.assertTrue(comptes.circulationUnits(e.casino) == 100L - 10L + 800L, "circulation = vendus - misés + payés");
            CasinoLedger.Line ligne = comptes.ledger(e.casino).latest(CasinoLedger.Kind.ROUND, 1).get(0);
            helper.assertTrue(ligne.detail().contains("misé 10") && ligne.detail().contains("payé 800"),
                    "ligne du registre : " + ligne.detail());
            long[] dernier = entree(helper).lastOf(joueur.uuid());
            helper.assertTrue(dernier != null && dernier[1] == 800L, "le dernier gain est affiché");
            retirer(helper);
            helper.succeed();
        }
    }

    /** Cahier : chaque mise nourrit la cagnotte (2 %) ; trois diamants la gagnent, elle repart du montant de départ. */
    @GameTest(template = "test/plancher", batch = LOT_TIRAGE, timeoutTicks = 200)
    public static void laCagnotteGrossitPuisSeGagne(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("sj_gerant");
            posee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("sj_joueur");
            e.comptes().recordSale(e.casino, 1000L);
            e.donnerJetons(joueur, 0, 0, 8);
            GlobalPos pos = globale(helper);
            long depart = CasinoConfig.slotsJackpotSeed();
            helper.assertTrue(machines(helper).setLimits(gerant.joueur(), pos, 1, 200) == SlotMachines.Outcome.DONE, "bornes");
            try {
                // premier tour perdu : 100 jetons misés (4 jetons de 25), 2 % = 2 jetons de plus dans la cagnotte
                tirage(SlotSymbol.PLUM, SlotSymbol.PLUM, SlotSymbol.PLUM);
                helper.assertTrue(machines(helper).pull(joueur.joueur(), pos, 0, 0, 4) == SlotMachines.Outcome.DONE, "mise 100");
                payer(helper);
                helper.assertTrue(entree(helper).machine().poolMilli() == depart * 1000L + 2_000L,
                        "cagnotte : " + entree(helper).machine().poolMilli());
                // second tour : trois diamants, mise pleine : toute la cagnotte, avec les 2 jetons de ce tour
                tirage(SlotSymbol.DIAMOND, SlotSymbol.DIAMOND, SlotSymbol.DIAMOND);
                helper.assertTrue(machines(helper).pull(joueur.joueur(), pos, 0, 0, 4) == SlotMachines.Outcome.DONE, "mise 100");
                long attendu = depart + 4L;
                payer(helper);
                helper.assertTrue(e.jetons(joueur) == attendu, "jackpot payé : " + e.jetons(joueur) + " attendu " + attendu);
                helper.assertTrue(entree(helper).machine().poolUnits() == depart, "la cagnotte repart du montant de départ");
                CasinoLedger.Line ligne = e.comptes().ledger(e.casino).latest(CasinoLedger.Kind.ROUND, 1).get(0);
                helper.assertTrue(ligne.detail().contains("JACKPOT"), "le registre le dit : " + ligne.detail());
            } finally {
                SlotMachines.useSource(null);
            }
            retirer(helper);
            helper.succeed();
        }
    }

    /** Retirer la machine pendant les rouleaux paie le tirage déjà fait. */
    @GameTest(template = "test/plancher", batch = LOT_TIRAGE, timeoutTicks = 200)
    public static void retirerPendantLesRouleauxPaieLeTirage(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("sq_gerant");
            posee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("sq_joueur");
            e.donnerJetons(joueur, 4, 0, 0);
            try {
                tirage(SlotSymbol.SEVEN, SlotSymbol.SEVEN, SlotSymbol.SEVEN);
                helper.assertTrue(machines(helper).pull(joueur.joueur(), globale(helper), 4, 0, 0) == SlotMachines.Outcome.DONE,
                        "mise");
            } finally {
                SlotMachines.useSource(null);
            }
            machines(helper).remove(helper.getLevel().getServer(), globale(helper));
            retirer(helper);
            helper.assertTrue(e.jetons(joueur) == 800L, "777 : 200 x 4 jetons payés : " + e.jetons(joueur));
            helper.assertTrue(e.comptes().rounds(e.casino) == 1L, "le tour est noté");
            helper.succeed();
        }
    }

    // --- Absent, sauvegarde -------------------------------------------------------------------------

    /** Cahier : un joueur parti avant la fin retrouve ses gains à sa prochaine connexion. */
    @GameTest(template = "test/plancher", batch = LOT_TIRAGE, timeoutTicks = 200)
    public static void unJoueurPartiRetrouveSesGains(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("sx_gerant");
            posee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("sx_joueur");
            String nom = joueur.joueur().getGameProfile().getName();
            UUID id = joueur.uuid();
            e.donnerJetons(joueur, 5, 0, 0);
            try {
                tirage(SlotSymbol.LEMON, SlotSymbol.LEMON, SlotSymbol.LEMON);
                helper.assertTrue(machines(helper).pull(joueur.joueur(), globale(helper), 5, 0, 0) == SlotMachines.Outcome.DONE,
                        "mise");
                joueur.quitter();
                payer(helper);
            } finally {
                SlotMachines.useSource(null);
            }
            helper.assertTrue(machines(helper).pendingUnits(id) == 100L,
                    "100 jetons gardés : " + machines(helper).pendingUnits(id));
            JoueurDeTest revenu = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(CasinoGameTests.JOUEUR),
                    false, p -> {});
            try {
                helper.assertTrue(e.jetons(revenu) == 100L, "il retrouve 100 jetons : " + e.jetons(revenu));
                helper.assertTrue(machines(helper).pendingUnits(id) == 0L, "plus rien en attente");
            } finally {
                revenu.quitter();
            }
            retirer(helper);
            helper.succeed();
        }
    }

    /** Cahier : la machine, sa cagnotte et un tour en cours survivent à un redémarrage (relecture des données du monde). */
    @GameTest(template = "test/plancher", batch = LOT_TIRAGE, timeoutTicks = 200)
    public static void unTourEtLaCagnotteSurviventALaSauvegarde(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("ss_gerant");
            posee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("ss_joueur");
            e.donnerJetons(joueur, 20, 0, 0);
            try {
                tirage(SlotSymbol.CHERRY, SlotSymbol.CHERRY, SlotSymbol.PLUM);
                helper.assertTrue(machines(helper).setLimits(gerant.joueur(), globale(helper), 1, 50) == SlotMachines.Outcome.DONE,
                        "bornes");
                helper.assertTrue(machines(helper).pull(joueur.joueur(), globale(helper), 20, 0, 0) == SlotMachines.Outcome.DONE,
                        "mise");
            } finally {
                SlotMachines.useSource(null);
            }
            SlotMachine avant = entree(helper).machine();
            CompoundTag sauvee = machines(helper).save(new CompoundTag());
            SlotMachines relue = SlotMachines.load(sauvee);
            SlotMachines.Entry apres = relue.at(globale(helper)).orElseThrow();
            helper.assertTrue(apres.casino().equals(e.casino), "casino relu");
            helper.assertTrue(apres.machine().phase() == SlotMachine.Phase.SPINNING
                    && apres.machine().poolMilli() == avant.poolMilli() && apres.machine().min() == 1L
                    && apres.machine().max() == 50L, "tour en cours, cagnotte et bornes relus");
            helper.assertTrue(apres.machine().spin().paid() == avant.spin().paid() && apres.machine().spin().paid() == 60L
                    && apres.machine().spin().settleAt() == avant.spin().settleAt(),
                    "le tirage déjà fait est identique : deux cerises x3 sur 20 = 60 : " + apres.machine().spin().paid());
            payer(helper);
            retirer(helper);
            helper.succeed();
        }
    }

    // --- Bornes, paquets menteurs, suivi -------------------------------------------------------------

    /** Cahier : les bornes sont réglées par un gérant ou l'équipe, dans les bornes de l'équipe ; personne d'autre. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void seulUnGerantReglesLesBornes(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("sb_gerant");
            JoueurDeTest citoyen = e.citoyen("sb_citoyen");
            JoueurDeTest chef = e.equipe("sb_chef");
            posee(helper, gerant);
            GlobalPos pos = globale(helper);
            SlotMachines m = machines(helper);
            helper.assertTrue(m.setLimits(citoyen.joueur(), pos, 2, 20) == SlotMachines.Outcome.DENIED, "citoyen refusé");
            helper.assertTrue(m.setLimits(gerant.joueur(), pos, 0, 20) == SlotMachines.Outcome.BAD_LIMITS, "sous le plancher");
            helper.assertTrue(m.setLimits(gerant.joueur(), pos, 2, CasinoConfig.betCeiling() + 1)
                    == SlotMachines.Outcome.BAD_LIMITS, "au-dessus du plafond");
            helper.assertTrue(m.setLimits(gerant.joueur(), pos, 30, 20) == SlotMachines.Outcome.BAD_LIMITS, "min > max");
            helper.assertTrue(m.setLimits(gerant.joueur(), pos, 2, 20) == SlotMachines.Outcome.DONE, "le gérant règle");
            helper.assertTrue(entree(helper).machine().min() == 2L && entree(helper).machine().max() == 20L, "bornes notées");
            helper.assertTrue(m.setLimits(chef.joueur(), pos, 3, 30) == SlotMachines.Outcome.DONE, "l'équipe règle aussi");
            retirer(helper);
            helper.succeed();
        }
    }

    /** Un client qui ment ne gagne rien : écran non ouvert, autre emplacement, mise absurde, réglage sans droit. */
    @GameTest(template = "test/plancher", batch = LOT_TIRAGE, timeoutTicks = 200)
    public static void unClientQuiMentNeJoueRien(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("sv_gerant");
            posee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("sv_joueur");
            e.donnerJetons(joueur, 50, 0, 0);
            BlockPos principal = helper.absolutePos(MACHINE);
            helper.assertTrue(SlotActionPacket.apply(joueur.joueur(), new SlotActionPacket(principal, SlotActionPacket.PULL,
                    5, 0, 0)).isEmpty(), "écran non ouvert : paquet ignoré");
            helper.assertTrue(SlotMachineBlock.open(joueur.joueur(), principal) && joueur.joueur().containerMenu instanceof SlotMenu,
                    "l'écran s'ouvre");
            helper.assertTrue(SlotActionPacket.apply(joueur.joueur(), new SlotActionPacket(principal, 99, 5, 0, 0)).isEmpty(),
                    "action inconnue : ignorée");
            var faux = SlotActionPacket.apply(joueur.joueur(), new SlotActionPacket(principal, SlotActionPacket.PULL, -5, 0, 0));
            helper.assertTrue(faux.isPresent() && faux.get() == SlotMachines.Outcome.INVALID, "mise négative : " + faux);
            faux = SlotActionPacket.apply(joueur.joueur(), new SlotActionPacket(principal, SlotActionPacket.PULL, 1000, 0, 0));
            helper.assertTrue(faux.isPresent() && faux.get() == SlotMachines.Outcome.INVALID, "1000 jetons : " + faux);
            faux = SlotActionPacket.apply(joueur.joueur(), new SlotActionPacket(principal, SlotActionPacket.LIMITS, 1, 1, 0));
            helper.assertTrue(faux.isPresent() && faux.get() == SlotMachines.Outcome.DENIED, "un citoyen ne règle pas : " + faux);
            helper.assertTrue(SlotActionPacket.apply(joueur.joueur(), new SlotActionPacket(principal.east(8),
                    SlotActionPacket.PULL, 5, 0, 0)).isEmpty(), "autre emplacement que celui de l'écran : ignoré");
            helper.assertTrue(e.jetons(joueur) == 50L && entree(helper).machine().phase() == SlotMachine.Phase.IDLE,
                    "aucun jeton n'a bougé : " + e.jetons(joueur));
            try {
                tirage(SlotSymbol.PLUM, SlotSymbol.PLUM, SlotSymbol.PLUM);
                var bon = SlotActionPacket.apply(joueur.joueur(), new SlotActionPacket(principal, SlotActionPacket.PULL, 5, 0, 0));
                helper.assertTrue(bon.isPresent() && bon.get() == SlotMachines.Outcome.DONE, "tour par paquet : " + bon);
                SlotStatePacket etat = machines(helper).stateFor(joueur.joueur(), globale(helper), 0);
                helper.assertTrue(etat != null && etat.spinning() && etat.mine() && !etat.manage() && etat.stops().length == 3
                        && etat.stake() == 5L, "état envoyé : " + etat);
                payer(helper);
            } finally {
                SlotMachines.useSource(null);
            }
            retirer(helper);
            helper.succeed();
        }
    }

    /** Le suivi du casino compte les machines et leur cagnotte. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leSuiviCompteLesMachines(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("sf_gerant");
            MinecraftServer serveur = helper.getLevel().getServer();
            helper.assertTrue(SlotMachines.count(serveur, e.casino) == 0 && SlotMachines.jackpotUnits(serveur, e.casino) == 0L,
                    "aucune machine au départ");
            posee(helper, gerant);
            helper.assertTrue(SlotMachines.count(serveur, e.casino) == 1
                    && SlotMachines.jackpotUnits(serveur, e.casino) == CasinoConfig.slotsJackpotSeed(),
                    "une machine, sa cagnotte de départ");
            retirer(helper);
            helper.succeed();
        }
    }

    /** Le tirage de production (générateur sûr) donne trois rouleaux cohérents et le tour se paie sans injection. */
    @GameTest(template = "test/plancher", batch = LOT_TIRAGE, timeoutTicks = 200)
    public static void leTirageDeProductionPaieSansInjection(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("sr_gerant");
            posee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("sr_joueur");
            e.donnerJetons(joueur, 3, 0, 0);
            SlotMachines.useSource(null);
            helper.assertTrue(machines(helper).pull(joueur.joueur(), globale(helper), 3, 0, 0) == SlotMachines.Outcome.DONE, "mise");
            SlotMachine.Spin tour = entree(helper).machine().spin();
            helper.assertTrue(tour.symbols().length == 3 && tour.stops().length == 3, "trois rouleaux tirés");
            for (int r = 0; r < 3; r++) {
                helper.assertTrue(SlotReels.symbolAt(tour.stops()[r]) == tour.symbols()[r],
                        "la case d'arrêt du rouleau " + r + " montre le symbole tiré");
            }
            payer(helper);
            helper.assertTrue(e.comptes().rounds(e.casino) == 1L && e.jetons(joueur) == tour.paid(),
                    "tour noté et payé : " + e.jetons(joueur) + " / " + tour.paid());
            retirer(helper);
            helper.succeed();
        }
    }
}
