package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.casino.CasinoAccounts;
import dev.oneforallsurvival.casino.CasinoAlerts;
import dev.oneforallsurvival.casino.CasinoConfig;
import dev.oneforallsurvival.casino.CasinoLedger;
import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.casino.CasinoSelection;
import dev.oneforallsurvival.casino.ChipValue;
import dev.oneforallsurvival.casino.roulette.RouletteActionPacket;
import dev.oneforallsurvival.casino.roulette.RouletteBet;
import dev.oneforallsurvival.casino.roulette.RouletteMenu;
import dev.oneforallsurvival.casino.roulette.RouletteStatePacket;
import dev.oneforallsurvival.casino.roulette.RouletteSpinPacket;
import dev.oneforallsurvival.casino.roulette.RouletteTable;
import dev.oneforallsurvival.casino.roulette.RouletteWheel;
import dev.oneforallsurvival.casino.roulette.RouletteTableBlock;
import dev.oneforallsurvival.casino.roulette.RouletteTablePartBlock;
import dev.oneforallsurvival.casino.roulette.RouletteTables;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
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
 * La roulette, lot C2 (cahier du casino, feature 114, section 8) : pose reliée à un coffre, mises sur jetons, paiement de
 * chaque type de mise, zéro, bornes, mises fermées, tirage du serveur, comptes et registre, alerte de trésorerie, droits,
 * paquets menteurs, gains d'un joueur absent, sauvegarde. Chaque essai a son casino et sa table ; le tirage est donné à
 * {@code tickAt} (jamais un état global) parce que les essais d'un même lot tournent en parallèle.
 */
@GameTestHolder("casino")
@PrefixGameTestTemplate(false)
public final class RouletteGameTests {

    private static final String LOT = "casino_c2";
    private static final String LOT_ALERTE = "casino_c2_alerte";
    private static final BlockPos TABLE = new BlockPos(3, 0, 1);

    private RouletteGameTests() {}

    private static CasinoGameTests.Essai nouvel(GameTestHelper helper) {
        return new CasinoGameTests.Essai(helper);
    }

    private static BlockPos abs(GameTestHelper helper, BlockPos relative) {
        return helper.absolutePos(relative);
    }

    private static GlobalPos globale(GameTestHelper helper) {
        return GlobalPos.of(helper.getLevel().dimension(), abs(helper, TABLE));
    }

    private static RouletteTables tables(GameTestHelper helper) {
        return RouletteTables.get(helper.getLevel().getServer());
    }

    private static RouletteTables.Entry entree(GameTestHelper helper) {
        return tables(helper).at(globale(helper)).orElseThrow(() -> new AssertionError("la table n'est pas notée"));
    }

    /** Pose la table avec l'objet de la table, comme le ferait un joueur : face au sud, elle s'étend vers le sud. */
    private static InteractionResult poserTable(GameTestHelper helper, JoueurDeTest poseur) {
        ServerPlayer p = poseur.joueur();
        ItemStack pile = new ItemStack(CasinoRegistry.ROULETTE_TABLE_ITEM.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, pile);
        BlockPos sol = abs(helper, TABLE.below());
        BlockHitResult tir = new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false);
        return pile.useOn(new UseOnContext(p.serverLevel(), p, InteractionHand.MAIN_HAND, pile, tir));
    }

    /** Un gérant pose la table : elle est reliée à son casino. */
    private static void tablePosee(GameTestHelper helper, JoueurDeTest chef) {
        InteractionResult r = poserTable(helper, chef);
        helper.assertTrue(r.consumesAction() && helper.getBlockState(TABLE).is(CasinoRegistry.ROULETTE_TABLE.get()),
                "la table devait se poser : " + r);
    }

    private static RouletteBet plein(int n) {
        return RouletteBet.straight(n).orElseThrow();
    }

    private static RouletteBet simple(RouletteBet.Kind genre) {
        return RouletteBet.simple(genre).orElseThrow();
    }

    /** Mise ces jetons ; rend le résultat du serveur. */
    private static RouletteTables.Outcome miser(GameTestHelper helper, JoueurDeTest j, RouletteBet bet, ChipValue jeton, int nombre) {
        return tables(helper).place(j.joueur(), globale(helper), bet, jeton, nombre);
    }

    /** Fait tirer ce numéro puis payer, à l'heure des échéances de la table. */
    private static RouletteTable.Round tirerEtPayer(GameTestHelper helper, int numero) {
        MinecraftServer serveur = helper.getLevel().getServer();
        RouletteTables t = tables(helper);
        RouletteTable table = entree(helper).table();
        long echeance = table.deadline();
        t.tickAt(serveur, globale(helper), echeance, () -> numero);
        helper.assertTrue(table.phase() == RouletteTable.Phase.RESULT && table.winning() == numero,
                "le numéro " + numero + " devait être tiré, phase " + table.phase() + " numéro " + table.winning());
        RouletteTable.Round bilan = table.round();
        t.tickAt(serveur, globale(helper), table.deadline(), null);
        helper.assertTrue(table.phase() == RouletteTable.Phase.IDLE, "la table repart au repos après le paiement");
        return bilan;
    }

    private static void retirerTable(GameTestHelper helper) {
        helper.setBlock(TABLE, Blocks.AIR);
    }

    // --- Pose et liaison ----------------------------------------------------------------------------

    /** Cahier : une table posée par un gérant est reliée à son coffre ; 3 x 2 blocs ; seul l'équipe la casse. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneTablePoseeParUnGerantEstReliee(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("rp_gerant");
            tablePosee(helper, gerant);
            helper.assertTrue(entree(helper).casino().equals(e.casino),
                    "la table doit être reliée au casino du gérant : " + entree(helper).casino());
            int collisions = 0;
            for (int cote = 0; cote < 3; cote++) {
                for (int prof = 0; prof < 2; prof++) {
                    BlockPos pos = abs(helper, TABLE.east(cote - 1).south(prof));
                    var etat = helper.getLevel().getBlockState(pos);
                    if (cote == 1 && prof == 0) {
                        helper.assertTrue(etat.is(CasinoRegistry.ROULETTE_TABLE.get()), "le bloc principal est au milieu devant");
                    } else {
                        helper.assertTrue(etat.is(CasinoRegistry.ROULETTE_TABLE_PART.get()),
                                "bloc de collision attendu en " + cote + "," + prof);
                        helper.assertTrue(RouletteTablePartBlock.mainOf(pos, etat).equals(abs(helper, TABLE)),
                                "chaque collision retrouve son bloc principal");
                        collisions++;
                    }
                }
            }
            helper.assertTrue(collisions == 5, "cinq blocs de collision autour du bloc principal");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : un opérateur sans statut doit d'abord retenir un coffre ; sans coffre ni statut, la pose est refusée. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laPoseDeLaTableSuitLesReglesDeLiaison(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest chef = e.equipe("rl_chef");
            JoueurDeTest citoyen = e.citoyen("rl_citoyen");
            helper.assertTrue(!poserTable(helper, citoyen).consumesAction()
                    && !helper.getBlockState(TABLE).is(CasinoRegistry.ROULETTE_TABLE.get()),
                    "un citoyen sans statut ne pose pas la table");
            helper.assertTrue(!poserTable(helper, chef).consumesAction()
                    && !helper.getBlockState(TABLE).is(CasinoRegistry.ROULETTE_TABLE.get()),
                    "l'équipe sans statut ni coffre retenu : pose refusée");
            CasinoSelection.select(chef.uuid(), e.casino);
            helper.assertTrue(poserTable(helper, chef).consumesAction() && entree(helper).casino().equals(e.casino),
                    "avec le coffre retenu, la table est reliée à ce casino");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Une table ne se pose pas sans les six blocs libres. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laTableExigeSonEmplacement(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("re_gerant");
            helper.setBlock(TABLE.east().south(), Blocks.STONE);
            helper.assertTrue(!poserTable(helper, gerant).consumesAction()
                    && !helper.getBlockState(TABLE).is(CasinoRegistry.ROULETTE_TABLE.get()),
                    "un obstacle dans l'emprise refuse la pose");
            helper.setBlock(TABLE.east().south(), Blocks.AIR);
            tablePosee(helper, gerant);
            retirerTable(helper);
            helper.succeed();
        }
    }

    // --- Mises et paiements ---------------------------------------------------------------------------

    /** Cahier : chaque type de mise paie le bon multiple ; les jetons misés quittent l'inventaire tout de suite. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void chaqueTypeDeMisePaieLeBonMultiple(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("rm_gerant");
            tablePosee(helper, gerant);
            // Un joueur par type de mise, tous à la même table, le 17 sort.
            record Cas(String nom, RouletteBet mise, long attendu) {}
            List<Cas> cas = List.of(
                    new Cas("plein", plein(17), 10 * 36L),
                    new Cas("cheval", RouletteBet.split(17, 20).orElseThrow(), 10 * 18L),
                    new Cas("transversale", RouletteBet.street(5).orElseThrow(), 10 * 12L),
                    new Cas("carre", RouletteBet.corner(14).orElseThrow(), 10 * 9L),
                    new Cas("douzaine", RouletteBet.dozen(2).orElseThrow(), 10 * 3L),
                    new Cas("colonne", RouletteBet.column(2).orElseThrow(), 10 * 3L),
                    new Cas("noir", simple(RouletteBet.Kind.BLACK), 10 * 2L),
                    new Cas("impair", simple(RouletteBet.Kind.ODD), 10 * 2L),
                    new Cas("passe", simple(RouletteBet.Kind.HIGH), 0L),
                    new Cas("rouge", simple(RouletteBet.Kind.RED), 0L));
            List<JoueurDeTest> joueurs = new ArrayList<>();
            for (int i = 0; i < cas.size(); i++) {
                JoueurDeTest j = e.citoyen("rm" + i);
                e.donnerJetons(j, 0, 2, 0); // 10 unités
                helper.assertTrue(miser(helper, j, cas.get(i).mise(), ChipValue.FIVE, 2) == RouletteTables.Outcome.DONE,
                        "mise " + cas.get(i).nom());
                helper.assertTrue(e.jetons(j) == 0L, "les jetons misés quittent l'inventaire tout de suite : " + e.jetons(j));
                joueurs.add(j);
            }
            tirerEtPayer(helper, 17);
            for (int i = 0; i < cas.size(); i++) {
                helper.assertTrue(e.jetons(joueurs.get(i)) == cas.get(i).attendu(),
                        cas.get(i).nom() + " : " + cas.get(i).attendu() + " unités attendues, vu " + e.jetons(joueurs.get(i)));
            }
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : sur le 0, les mises simples sont perdues (comme douzaines et colonnes) ; le plein 0 paie. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leZeroFaitPerdreLesMisesSimples(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("rz_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest perdant = e.citoyen("rz_perdant");
            JoueurDeTest gagnant = e.citoyen("rz_gagnant");
            e.donnerJetons(perdant, 30, 0, 0);
            e.donnerJetons(gagnant, 2, 0, 0);
            for (RouletteBet.Kind genre : List.of(RouletteBet.Kind.RED, RouletteBet.Kind.BLACK, RouletteBet.Kind.EVEN,
                    RouletteBet.Kind.ODD, RouletteBet.Kind.LOW, RouletteBet.Kind.HIGH)) {
                helper.assertTrue(miser(helper, perdant, simple(genre), ChipValue.ONE, 5) == RouletteTables.Outcome.DONE, "mise " + genre);
            }
            helper.assertTrue(miser(helper, gagnant, plein(0), ChipValue.ONE, 2) == RouletteTables.Outcome.DONE, "plein 0");
            tirerEtPayer(helper, 0);
            helper.assertTrue(e.jetons(perdant) == 0L, "les six mises simples sont perdues sur le 0 : " + e.jetons(perdant));
            helper.assertTrue(e.jetons(gagnant) == 72L, "le plein 0 paie 35 contre 1 : 72 attendus, vu " + e.jetons(gagnant));
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : une mise hors bornes est refusée et ses jetons sont rendus (jamais pris). */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneMiseHorsBornesEstRefuseeEtRendue(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("rb_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("rb_joueur");
            e.donnerJetons(joueur, 0, 0, 10);
            // Bornes du gérant : de 5 à 50 par case.
            helper.assertTrue(tables(helper).setLimits(gerant.joueur(), globale(helper), 5, 50) == RouletteTables.Outcome.DONE,
                    "le gérant règle les bornes");
            long avant = e.jetons(joueur);
            helper.assertTrue(miser(helper, joueur, plein(3), ChipValue.TWENTY_FIVE, 3) == RouletteTables.Outcome.ABOVE_MAX,
                    "75 dépasse le maximum de 50");
            helper.assertTrue(e.jetons(joueur) == avant, "les jetons sont rendus : jamais pris");
            e.donnerJetons(joueur, 4, 0, 0);
            long avant2 = e.jetons(joueur);
            helper.assertTrue(miser(helper, joueur, plein(3), ChipValue.ONE, 4) == RouletteTables.Outcome.BELOW_MIN,
                    "4 est sous le minimum de 5");
            helper.assertTrue(e.jetons(joueur) == avant2 && !entree(helper).table().hasBets(),
                    "rien n'est pris et aucun compte à rebours ne s'ouvre");
            helper.assertTrue(entree(helper).table().phase() == RouletteTable.Phase.IDLE, "table au repos");
            helper.assertTrue(miser(helper, joueur, plein(3), ChipValue.TWENTY_FIVE, 2) == RouletteTables.Outcome.DONE,
                    "50 est permis (le maximum)");
            helper.assertTrue(miser(helper, joueur, plein(3), ChipValue.ONE, 1) == RouletteTables.Outcome.ABOVE_MAX,
                    "51 dépasse");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : les bornes sont réglées par le statut casino, dans les bornes de l'équipe ; personne d'autre ne les règle. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void seulUnGerantReglesLesBornesDansCellesDeLEquipe(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("rg_gerant");
            JoueurDeTest citoyen = e.citoyen("rg_citoyen");
            JoueurDeTest chef = e.equipe("rg_chef");
            tablePosee(helper, gerant);
            GlobalPos table = globale(helper);
            helper.assertTrue(tables(helper).setLimits(citoyen.joueur(), table, 2, 20) == RouletteTables.Outcome.DENIED,
                    "un citoyen ne règle pas les bornes");
            helper.assertTrue(tables(helper).setLimits(gerant.joueur(), table, 0, 20) == RouletteTables.Outcome.BAD_LIMITS,
                    "sous le plancher de l'équipe");
            helper.assertTrue(tables(helper).setLimits(gerant.joueur(), table, 2, CasinoConfig.betCeiling() + 1)
                    == RouletteTables.Outcome.BAD_LIMITS, "au-dessus du plafond de l'équipe");
            helper.assertTrue(tables(helper).setLimits(gerant.joueur(), table, 30, 20) == RouletteTables.Outcome.BAD_LIMITS,
                    "minimum au-dessus du maximum");
            helper.assertTrue(tables(helper).setLimits(gerant.joueur(), table, 2, 20) == RouletteTables.Outcome.DONE,
                    "le gérant règle");
            helper.assertTrue(entree(helper).table().min() == 2 && entree(helper).table().max() == 20, "bornes notées");
            helper.assertTrue(tables(helper).setLimits(chef.joueur(), table, 3, 30) == RouletteTables.Outcome.DONE,
                    "l'équipe règle aussi");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /**
     * Deux joueurs misent sur le même tour, le second après le premier : le départ ne bouge pas, chacun a sa couleur, les
     * jetons annoncés au monde sont ceux des deux ; après le paiement la table n'en porte plus. Sans mise, elle ne part pas.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void deuxJoueursMisentSurLeMemeTourEtLeursJetonsSontAnnonces(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            MinecraftServer serveur = helper.getLevel().getServer();
            JoueurDeTest gerant = e.gerant("rm_gerant");
            tablePosee(helper, gerant);
            RouletteTables tables = tables(helper);
            RouletteTable table = entree(helper).table();
            tables.tickAt(serveur, globale(helper), RouletteTables.now(serveur) + 100_000L, () -> 4);
            helper.assertTrue(table.phase() == RouletteTable.Phase.IDLE && table.winning() == -1, "sans mise, rien ne part");
            JoueurDeTest a = e.citoyen("rm_a");
            JoueurDeTest b = e.citoyen("rm_b");
            e.donnerJetons(a, 20, 0, 0);
            e.donnerJetons(b, 20, 0, 0);
            helper.assertTrue(miser(helper, a, plein(17), ChipValue.ONE, 3) == RouletteTables.Outcome.DONE, "mise de a");
            long depart = table.deadline();
            helper.assertTrue(miser(helper, b, plein(17), ChipValue.ONE, 2) == RouletteTables.Outcome.DONE, "mise de b");
            helper.assertTrue(table.deadline() == depart, "le second joueur ne repousse pas le départ");
            var vuParB = tables.boardPacket(serveur, globale(helper), b.uuid());
            var vuParAutre = tables.boardPacket(serveur, globale(helper), gerant.uuid());
            helper.assertTrue(vuParB != null && vuParB.chips().size() == 2 && vuParB.myColor() == 1 && vuParB.remaining() > 0,
                    "les jetons des deux joueurs, et ma couleur : " + vuParB);
            helper.assertTrue(vuParAutre != null && vuParAutre.chips().equals(vuParB.chips()) && vuParAutre.myColor() == -1,
                    "un passant voit les mêmes jetons : " + vuParAutre);
            tirerEtPayer(helper, 17);
            var apres = tables.boardPacket(serveur, globale(helper), b.uuid());
            helper.assertTrue(apres != null && apres.chips().isEmpty() && apres.remaining() == 0,
                    "après le paiement, plus de jetons : " + apres);
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : les mises se ferment au lancer ; rien ne se pose ni ne se reprend après. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void lesMisesSontFermeesAuLancer(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("rf_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("rf_joueur");
            e.donnerJetons(joueur, 10, 0, 0);
            helper.assertTrue(miser(helper, joueur, plein(8), ChipValue.ONE, 3) == RouletteTables.Outcome.DONE, "mise");
            RouletteTable table = entree(helper).table();
            long reste = table.deadline() - RouletteTables.now(helper.getLevel().getServer());
            helper.assertTrue(table.phase() == RouletteTable.Phase.BETTING && reste >= 60 * 20L && reste <= 80 * 20L,
                    "le départ automatique est dans 60 à 80 s : " + reste + " tics");
            tables(helper).tickAt(helper.getLevel().getServer(), globale(helper), table.deadline(), () -> 1);
            helper.assertTrue(table.phase() == RouletteTable.Phase.RESULT, "les mises sont fermées");
            long avant = e.jetons(joueur);
            helper.assertTrue(miser(helper, joueur, plein(9), ChipValue.ONE, 1) == RouletteTables.Outcome.CLOSED,
                    "mise refusée une fois fermé");
            helper.assertTrue(tables(helper).clear(joueur.joueur(), globale(helper), null) == RouletteTables.Outcome.CLOSED,
                    "retrait refusé une fois fermé");
            helper.assertTrue(e.jetons(joueur) == avant, "aucun jeton ne bouge");
            tables(helper).tickAt(helper.getLevel().getServer(), globale(helper), table.deadline(), null);
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Reprendre sa mise avant le lancer rend les jetons ; sans mise restante le compte à rebours s'annule. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void reprendreSaMiseRendLesJetons(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("rr_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("rr_joueur");
            e.donnerJetons(joueur, 0, 0, 2); // 50 unités
            helper.assertTrue(miser(helper, joueur, plein(5), ChipValue.TWENTY_FIVE, 1) == RouletteTables.Outcome.DONE, "mise 1");
            helper.assertTrue(miser(helper, joueur, plein(6), ChipValue.TWENTY_FIVE, 1) == RouletteTables.Outcome.DONE, "mise 2");
            helper.assertTrue(e.jetons(joueur) == 0L, "tout est sur le tapis");
            helper.assertTrue(tables(helper).clear(joueur.joueur(), globale(helper), plein(5)) == RouletteTables.Outcome.DONE,
                    "reprendre une case");
            helper.assertTrue(e.jetons(joueur) == 25L, "25 unités rendues");
            helper.assertTrue(tables(helper).clear(joueur.joueur(), globale(helper), plein(5)) == RouletteTables.Outcome.NOTHING,
                    "rien à reprendre deux fois");
            helper.assertTrue(tables(helper).clear(joueur.joueur(), globale(helper), null) == RouletteTables.Outcome.DONE,
                    "tout reprendre");
            helper.assertTrue(e.jetons(joueur) == 50L, "50 unités en tout");
            helper.assertTrue(entree(helper).table().phase() == RouletteTable.Phase.IDLE,
                    "sans mise, le compte à rebours est annulé");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : un joueur sans le jeton ne mise pas (rien d'inventé). */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void onNeMisePasDesJetonsQueLOnNaPas(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("rj_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("rj_joueur");
            e.donnerJetons(joueur, 3, 0, 0);
            helper.assertTrue(miser(helper, joueur, plein(5), ChipValue.ONE, 4) == RouletteTables.Outcome.NO_CHIPS, "4 jetons pour 3");
            helper.assertTrue(miser(helper, joueur, plein(5), ChipValue.FIVE, 1) == RouletteTables.Outcome.NO_CHIPS, "pas de jeton de 5");
            helper.assertTrue(e.jetons(joueur) == 3L && !entree(helper).table().hasBets(), "rien ne bouge");
            retirerTable(helper);
            helper.succeed();
        }
    }

    // --- Comptes, registre, alerte ------------------------------------------------------------------

    /** Cahier : chaque lancer est noté au registre (table, numéro, misé, payé) et les totaux du casino suivent. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void chaqueLancerEstNoteEtLesComptesTombentJuste(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("rc_gerant");
            tablePosee(helper, gerant);
            e.comptes().recordSale(e.casino, 100L); // 100 unités vendues plus tôt
            JoueurDeTest a = e.citoyen("rc_a");
            JoueurDeTest b = e.citoyen("rc_b");
            e.donnerJetons(a, 0, 2, 0);
            e.donnerJetons(b, 6, 0, 0);
            helper.assertTrue(miser(helper, a, plein(11), ChipValue.FIVE, 2) == RouletteTables.Outcome.DONE, "a mise 10");
            helper.assertTrue(miser(helper, b, simple(RouletteBet.Kind.EVEN), ChipValue.ONE, 6) == RouletteTables.Outcome.DONE,
                    "b mise 6");
            RouletteTable.Round bilan = tirerEtPayer(helper, 11); // a gagne 360, b perd 6
            helper.assertTrue(bilan.staked() == 16L && bilan.paid() == 360L, "bilan : " + bilan);
            CasinoAccounts comptes = e.comptes();
            helper.assertTrue(comptes.rounds(e.casino) == 1L && comptes.staked(e.casino) == 16L && comptes.paid(e.casino) == 360L,
                    "totaux du casino : " + comptes.rounds(e.casino) + " / " + comptes.staked(e.casino) + " / " + comptes.paid(e.casino));
            helper.assertTrue(comptes.circulationUnits(e.casino) == 100L - 16L + 360L, "circulation = vendus - misés + payés");
            CasinoLedger.Line ligne = e.comptes().ledger(e.casino).latest(CasinoLedger.Kind.ROUND, 1).get(0);
            helper.assertTrue(ligne.kind() == CasinoLedger.Kind.ROUND && ligne.detail().contains("n°11")
                    && ligne.detail().contains("misé 16") && ligne.detail().contains("payé 360"), "ligne du registre : " + ligne);
            helper.assertTrue(e.jetons(a) == 360L && e.jetons(b) == 0L, "a reçoit 360, b perd sa mise");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : un gain qui fait dépasser les jetons en circulation du coffre déclenche l'alerte de trésorerie. */
    @GameTest(template = "test/plancher", batch = LOT_ALERTE, timeoutTicks = 200)
    public static void unGrosGainAuDessusDuCoffrePrevientLesGerants(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("ra_gerant");
            tablePosee(helper, gerant);
            e.comptes().add(e.casino, dev.oneforallsurvival.economy.Coin.SILVER, 20); // 200 cuivres dans le coffre
            e.comptes().recordSale(e.casino, 20L); // 20 jetons vendus = 200 cuivres : tout juste couverts
            JoueurDeTest joueur = e.citoyen("ra_joueur");
            e.donnerJetons(joueur, 10, 0, 0);
            List<CasinoAlerts.AlertEvent> recus = new ArrayList<>();
            CasinoAlerts.Listener ecoute = (serveur, evenement) -> {
                if (e.casino.equals(evenement.casino())) {
                    recus.add(evenement);
                }
            };
            CasinoAlerts.addListener(ecoute);
            try {
                helper.assertTrue(miser(helper, joueur, plein(7), ChipValue.ONE, 10) == RouletteTables.Outcome.DONE, "mise");
                tirerEtPayer(helper, 7); // 360 jetons payés : 3 600 cuivres en circulation pour 200 dans le coffre
            } finally {
                CasinoAlerts.removeListener(ecoute);
            }
            helper.assertTrue(recus.size() == 1 && recus.get(0).circulation() > recus.get(0).vault(),
                    "une alerte de trésorerie doit partir : " + recus);
            retirerTable(helper);
            helper.succeed();
        }
    }

    // --- La roue et la bille (lot C3) ----------------------------------------------------------------

    /** Pendant que la roue tourne, le tapis ne dit pas le numéro ; une fois la bille posée, il le dit. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leTapisTaitLeNumeroTantQueLaRoueTourne(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("sp_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("sp_joueur");
            e.donnerJetons(joueur, 3, 0, 0);
            helper.assertTrue(miser(helper, joueur, plein(9), ChipValue.ONE, 1) == RouletteTables.Outcome.DONE, "mise");
            MinecraftServer serveur = helper.getLevel().getServer();
            RouletteTable table = entree(helper).table();
            long depart = table.deadline();
            tables(helper).tickAt(serveur, globale(helper), depart, () -> 9);
            helper.assertTrue(table.spinTicks() == RouletteTables.spinTicks() && table.spinStart() == depart
                    && table.deadline() == depart + RouletteTables.spinTicks() + RouletteTables.resultTicks(),
                    "le lancer dure la roue puis l'affichage : " + table.spinTicks() + " / " + (table.deadline() - depart));
            helper.assertTrue(table.spinning(depart) && !table.spinning(depart + table.spinTicks()), "la roue tourne");
            // L'heure du monde n'a pas encore atteint la fin de la roue : le tapis dit seulement que ça tourne.
            long maintenant = RouletteTables.now(serveur);
            RouletteStatePacket vu = tables(helper).stateFor(joueur.joueur(), globale(helper), 0);
            if (maintenant < depart + table.spinTicks()) {
                helper.assertTrue(vu.phase() == RouletteTable.Phase.RESULT.ordinal() && vu.winning() == -1
                        && !vu.history().contains(9), "le numéro ne se lit pas pendant que la roue tourne : " + vu);
            } else {
                helper.fail("l'essai arrive trop tard : " + maintenant);
            }
            RouletteSpinPacket lancer = tables(helper).spinPacket(serveur, globale(helper));
            helper.assertTrue(lancer.winning() == 9 && lancer.spinTicks() == table.spinTicks() && lancer.seed() == table.spinSeed()
                    && lancer.holdTicks() == RouletteTables.resultTicks(), "le paquet du lancer : " + lancer);
            // Ce que dessine chaque jeu à la fin tombe sur la case du numéro tiré.
            RouletteWheel.Pose fin = new RouletteWheel.Spin(lancer.winning(), lancer.seed(), lancer.spinTicks()).at(lancer.spinTicks());
            helper.assertTrue(RouletteWheel.numberUnder(fin.ball(), fin.wheel()) == 9, "la bille finit sur le 9 : " + fin);
            // Un joueur qui arrive en cours reçoit l'âge du lancer : il le reprend là où il en est.
            table.restoreSpin(maintenant - 100L, table.spinSeed(), table.spinTicks());
            helper.assertTrue(tables(helper).spinPacket(serveur, globale(helper)).age() == 100, "arrivée en cours : âge 100");
            // Une fois la bille posée (l'heure du monde passée), le tapis lit le numéro.
            table.restoreSpin(maintenant - table.spinTicks(), table.spinSeed(), table.spinTicks());
            vu = tables(helper).stateFor(joueur.joueur(), globale(helper), 0);
            helper.assertTrue(vu.winning() == 9 && vu.history().get(0) == 9, "la bille posée, le numéro se lit : " + vu);
            tables(helper).tickAt(serveur, globale(helper), table.deadline(), null);
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Un joueur proche reçoit la roue sans avoir ouvert le tapis ; un joueur parti loin ne la reçoit pas. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void lesJoueursProchesRecoiventLaRoueSansOuvrirLeTapis(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("sq_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest proche = e.citoyen("sq_proche");
            JoueurDeTest loin = e.citoyen("sq_loin");
            BlockPos principal = abs(helper, TABLE);
            proche.joueur().teleportTo(principal.getX() + 0.5D, principal.getY() + 1D, principal.getZ() + 3.5D);
            loin.joueur().teleportTo(principal.getX() + RouletteTables.NEAR_RANGE + 20D, principal.getY() + 1D, principal.getZ());
            e.donnerJetons(gerant, 3, 0, 0);
            helper.assertTrue(miser(helper, gerant, plein(5), ChipValue.ONE, 1) == RouletteTables.Outcome.DONE, "mise");
            proche.lancersRouletteRecus();
            loin.lancersRouletteRecus();
            MinecraftServer serveur = helper.getLevel().getServer();
            RouletteTable table = entree(helper).table();
            tables(helper).tickAt(serveur, globale(helper), table.deadline(), () -> 5);
            var recus = proche.lancersRouletteRecus();
            helper.assertTrue(recus.size() >= 1 && recus.get(0).winning() == 5 && recus.get(0).pos().equals(principal)
                    && recus.get(0).age() == 0, "le proche reçoit le lancer au départ : " + recus);
            helper.assertTrue(loin.lancersRouletteRecus().isEmpty(), "trop loin pour voir la roue");
            tables(helper).tickAt(serveur, globale(helper), table.deadline(), null);
            retirerTable(helper);
            helper.succeed();
        }
    }

    // --- Droits et paquets menteurs -------------------------------------------------------------------

    /** Un clic droit sur la table, ou sur l'un de ses blocs de collision, ouvre le tapis ; les gestes passent par les paquets. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leTapisSOuvreEtLesPaquetsMisent(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("rt_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("rt_joueur");
            e.donnerJetons(joueur, 0, 4, 0);
            BlockPos principal = abs(helper, TABLE);
            helper.assertTrue(RouletteTableBlock.open(joueur.joueur(), principal)
                    && joueur.joueur().containerMenu instanceof RouletteMenu, "le tapis s'ouvre");
            joueur.joueur().closeContainer();
            // Clic droit sur un bloc de collision : il renvoie au bloc principal.
            BlockPos collision = abs(helper, TABLE.east().south());
            var etat = helper.getLevel().getBlockState(collision);
            BlockHitResult tir = new BlockHitResult(Vec3.atCenterOf(collision), Direction.UP, collision, false);
            InteractionResult r = etat.use(helper.getLevel(), joueur.joueur(), InteractionHand.MAIN_HAND, tir);
            helper.assertTrue(r.consumesAction() && joueur.joueur().containerMenu instanceof RouletteMenu,
                    "un clic sur la collision ouvre le tapis : " + r);
            // Mise par paquet : jeton de 5 (indice 1), deux jetons, plein 12.
            var sortie = RouletteActionPacket.apply(joueur.joueur(), new RouletteActionPacket(principal,
                    RouletteActionPacket.PLACE, RouletteBet.Kind.STRAIGHT.ordinal(), 12, 0, ChipValue.FIVE.ordinal(), 2));
            helper.assertTrue(sortie.isPresent() && sortie.get() == RouletteTables.Outcome.DONE, "mise par paquet : " + sortie);
            helper.assertTrue(e.jetons(joueur) == 10L, "10 unités sur le tapis, 10 en main : " + e.jetons(joueur));
            helper.assertTrue(entree(helper).table().betsOf(joueur.uuid()).get(plein(12)) == 10L, "mise notée");
            // L'état envoyé au client décrit la mise et les bornes, sans rien du tirage à venir.
            RouletteStatePacket etatEnvoye = tables(helper).stateFor(joueur.joueur(), globale(helper), 0);
            helper.assertTrue(etatEnvoye != null && etatEnvoye.mine().size() == 1 && etatEnvoye.mine().get(0).units() == 10L
                    && etatEnvoye.phase() == RouletteTable.Phase.BETTING.ordinal() && etatEnvoye.winning() == -1
                    && etatEnvoye.min() == entree(helper).table().min() && !etatEnvoye.manage(), "état envoyé : " + etatEnvoye);
            RouletteStatePacket etatGerant = tables(helper).stateFor(gerant.joueur(), globale(helper), 0);
            helper.assertTrue(etatGerant != null && etatGerant.manage() && etatGerant.mine().isEmpty(),
                    "le gérant voit le réglage, pas les mises des autres");
            // Reprise par paquet.
            sortie = RouletteActionPacket.apply(joueur.joueur(), new RouletteActionPacket(principal, RouletteActionPacket.CLEAR_ALL,
                    0, 0, 0, 0, 0));
            helper.assertTrue(sortie.isPresent() && sortie.get() == RouletteTables.Outcome.DONE && e.jetons(joueur) == 20L,
                    "reprise : " + sortie);
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Un client qui ment ne gagne rien : mise inexistante, écran non ouvert, table lointaine, valeur de jeton absurde. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unClientQuiMentNeMisePas(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("rv_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("rv_joueur");
            e.donnerJetons(joueur, 50, 0, 0);
            BlockPos principal = abs(helper, TABLE);
            helper.assertTrue(RouletteActionPacket.apply(joueur.joueur(), new RouletteActionPacket(principal,
                    RouletteActionPacket.PLACE, RouletteBet.Kind.STRAIGHT.ordinal(), 5, 0, 0, 1)).isEmpty(),
                    "écran non ouvert : paquet ignoré");
            RouletteTableBlock.open(joueur.joueur(), principal);
            // Un cheval de deux numéros qui ne se touchent pas (3 et 4) paierait 17 contre 1 sans y avoir droit.
            var faux = RouletteActionPacket.apply(joueur.joueur(), new RouletteActionPacket(principal,
                    RouletteActionPacket.PLACE, RouletteBet.Kind.SPLIT.ordinal(), 3, 4, 0, 1));
            helper.assertTrue(faux.isPresent() && faux.get() == RouletteTables.Outcome.INVALID, "cheval impossible : " + faux);
            faux = RouletteActionPacket.apply(joueur.joueur(), new RouletteActionPacket(principal,
                    RouletteActionPacket.PLACE, RouletteBet.Kind.STRAIGHT.ordinal(), 37, 0, 0, 1));
            helper.assertTrue(faux.isPresent() && faux.get() == RouletteTables.Outcome.INVALID, "numéro 37 : " + faux);
            faux = RouletteActionPacket.apply(joueur.joueur(), new RouletteActionPacket(principal,
                    RouletteActionPacket.PLACE, 99, 0, 0, 0, 1));
            helper.assertTrue(faux.isPresent() && faux.get() == RouletteTables.Outcome.INVALID, "genre 99 : " + faux);
            faux = RouletteActionPacket.apply(joueur.joueur(), new RouletteActionPacket(principal,
                    RouletteActionPacket.PLACE, RouletteBet.Kind.STRAIGHT.ordinal(), 5, 0, 9, 1));
            helper.assertTrue(faux.isPresent() && faux.get() == RouletteTables.Outcome.INVALID, "jeton 9 : " + faux);
            faux = RouletteActionPacket.apply(joueur.joueur(), new RouletteActionPacket(principal,
                    RouletteActionPacket.PLACE, RouletteBet.Kind.STRAIGHT.ordinal(), 5, 0, 0, 100));
            helper.assertTrue(faux.isPresent() && faux.get() == RouletteTables.Outcome.INVALID, "100 jetons d'un geste : " + faux);
            faux = RouletteActionPacket.apply(joueur.joueur(), new RouletteActionPacket(principal,
                    RouletteActionPacket.LIMITS, 0, 1, 1, 0, 0));
            helper.assertTrue(faux.isPresent() && faux.get() == RouletteTables.Outcome.DENIED,
                    "un citoyen ne règle pas les bornes par paquet : " + faux);
            helper.assertTrue(RouletteActionPacket.apply(joueur.joueur(), new RouletteActionPacket(principal.east(8),
                    RouletteActionPacket.PLACE, RouletteBet.Kind.STRAIGHT.ordinal(), 5, 0, 0, 1)).isEmpty(),
                    "table d'un autre emplacement que celle de l'écran : paquet ignoré");
            helper.assertTrue(e.jetons(joueur) == 50L && !entree(helper).table().hasBets(),
                    "aucun jeton n'a bougé : " + e.jetons(joueur));
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Cahier : seule l'équipe casse la table, et casser la table rend ce qui était misé. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void seuleLEquipeCasseLaTableEtLesMisesSontRendues(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest chef = e.equipe("rd_chef");
            JoueurDeTest gerant = e.gerant("rd_gerant");
            JoueurDeTest joueur = e.citoyen("rd_joueur");
            tablePosee(helper, gerant);
            BlockPos principal = abs(helper, TABLE);
            BlockPos collision = abs(helper, TABLE.west().south());
            var etat = helper.getLevel().getBlockState(principal);
            var etatCollision = helper.getLevel().getBlockState(collision);
            for (JoueurDeTest sansDroit : List.of(joueur, gerant)) {
                helper.assertTrue(etat.getDestroyProgress(sansDroit.joueur(), helper.getLevel(), principal) == 0.0F
                        && etatCollision.getDestroyProgress(sansDroit.joueur(), helper.getLevel(), collision) == 0.0F,
                        "dureté infinie pour " + sansDroit.joueur().getName().getString());
                BlockEvent.BreakEvent b1 = new BlockEvent.BreakEvent(helper.getLevel(), principal, etat, sansDroit.joueur());
                BlockEvent.BreakEvent b2 = new BlockEvent.BreakEvent(helper.getLevel(), collision, etatCollision, sansDroit.joueur());
                RouletteTableBlock.onBreak(b1);
                RouletteTableBlock.onBreak(b2);
                helper.assertTrue(b1.isCanceled() && b2.isCanceled(), "le bris est annulé pour un non-équipe");
            }
            helper.assertTrue(etat.getDestroyProgress(chef.joueur(), helper.getLevel(), principal) > 0.0F, "l'équipe casse");
            BlockEvent.BreakEvent permis = new BlockEvent.BreakEvent(helper.getLevel(), principal, etat, chef.joueur());
            RouletteTableBlock.onBreak(permis);
            helper.assertTrue(!permis.isCanceled(), "le bris de l'équipe passe");
            // Une mise est sur la table : on casse un bloc de collision, toute la table disparaît et la mise revient.
            e.donnerJetons(joueur, 0, 1, 0);
            helper.assertTrue(miser(helper, joueur, plein(1), ChipValue.FIVE, 1) == RouletteTables.Outcome.DONE, "mise");
            helper.assertTrue(e.jetons(joueur) == 0L, "jeton sur le tapis");
            helper.getLevel().destroyBlock(collision, true, chef.joueur());
            helper.assertTrue(helper.getBlockState(TABLE).isAir(), "casser une collision casse le bloc principal");
            for (int cote = 0; cote < 3; cote++) {
                for (int prof = 0; prof < 2; prof++) {
                    helper.assertTrue(helper.getBlockState(TABLE.east(cote - 1).south(prof)).isAir(),
                            "toute l'emprise est libérée : " + cote + "," + prof);
                }
            }
            helper.assertTrue(tables(helper).at(globale(helper)).isEmpty(), "la table n'est plus notée");
            helper.assertTrue(e.jetons(joueur) == 5L, "la mise est rendue : " + e.jetons(joueur));
            helper.succeed();
        }
    }

    // --- Absent, sauvegarde, tirage ---------------------------------------------------------------------

    /** Cahier : un joueur parti avant la fin retrouve ses gains à sa prochaine connexion. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unJoueurParti_RetrouveSesGainsALaConnexion(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("rx_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("rx_joueur");
            String nom = joueur.joueur().getGameProfile().getName();
            java.util.UUID id = joueur.uuid();
            e.donnerJetons(joueur, 4, 0, 0);
            helper.assertTrue(miser(helper, joueur, plein(21), ChipValue.ONE, 4) == RouletteTables.Outcome.DONE, "mise");
            joueur.quitter();
            helper.assertTrue(tables(helper).pendingUnits(id) == 0L, "rien d'en attente avant le lancer");
            tirerEtPayer(helper, 21); // 4 x 36 = 144 unités
            helper.assertTrue(tables(helper).pendingUnits(id) == 144L,
                    "144 unités gardées pour l'absent : " + tables(helper).pendingUnits(id));
            JoueurDeTest revenu = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(CasinoGameTests.JOUEUR),
                    false, p -> {});
            try {
                helper.assertTrue(e.jetons(revenu) == 144L, "il retrouve 144 unités à la connexion : " + e.jetons(revenu));
                helper.assertTrue(tables(helper).pendingUnits(id) == 0L, "plus rien d'en attente");
            } finally {
                revenu.quitter();
            }
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** La table survit à un redémarrage : mises, phase et gains identiques après relecture des données du monde. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void lesMisesSurviventALaSauvegarde(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("rs_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("rs_joueur");
            e.donnerJetons(joueur, 0, 3, 0);
            helper.assertTrue(miser(helper, joueur, RouletteBet.split(17, 20).orElseThrow(), ChipValue.FIVE, 3)
                    == RouletteTables.Outcome.DONE, "mise");
            RouletteTable avant = entree(helper).table();
            tables(helper).tickAt(helper.getLevel().getServer(), globale(helper), avant.deadline(), () -> 20);
            helper.assertTrue(avant.phase() == RouletteTable.Phase.RESULT, "résultat affiché");
            CompoundTag sauvee = tables(helper).save(new CompoundTag());
            RouletteTables relue = RouletteTables.load(sauvee);
            RouletteTable apres = relue.at(globale(helper)).orElseThrow().table();
            helper.assertTrue(apres.phase() == RouletteTable.Phase.RESULT && apres.winning() == 20
                    && apres.deadline() == avant.deadline() && apres.min() == avant.min() && apres.max() == avant.max()
                    && apres.history().equals(avant.history()), "phase, numéro, échéance et bornes relus");
            helper.assertTrue(apres.spinStart() == avant.spinStart() && apres.spinSeed() == avant.spinSeed()
                    && apres.spinTicks() == avant.spinTicks() && apres.spinTicks() > 0, "le lancer relu : départ, graine, durée");
            helper.assertTrue(apres.round().paid() == 15L * 18L && apres.betsOf(joueur.uuid()).equals(avant.betsOf(joueur.uuid())),
                    "les mises et leur gain sont identiques : " + apres.round());
            tables(helper).tickAt(helper.getLevel().getServer(), globale(helper), avant.deadline(), null);
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Table retirée pendant l'affichage du résultat : le gain dû est payé (pas la mise brute rendue). */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void casserLaTablePendantLeResultatPaieLeGain(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("rq_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("rq_joueur");
            e.donnerJetons(joueur, 2, 0, 0);
            helper.assertTrue(miser(helper, joueur, plein(9), ChipValue.ONE, 2) == RouletteTables.Outcome.DONE, "mise");
            RouletteTable table = entree(helper).table();
            tables(helper).tickAt(helper.getLevel().getServer(), globale(helper), table.deadline(), () -> 9);
            helper.assertTrue(table.phase() == RouletteTable.Phase.RESULT, "résultat affiché");
            tables(helper).remove(helper.getLevel().getServer(), globale(helper));
            helper.assertTrue(e.jetons(joueur) == 72L, "le plein gagné est payé : 72 attendus, vu " + e.jetons(joueur));
            helper.assertTrue(e.comptes().rounds(e.casino) == 1L, "le lancer est noté");
            retirerTable(helper);
            helper.succeed();
        }
    }

    /** Le tirage de production (générateur sûr) donne un numéro de la roue, et la table se paie sans injection. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leTirageDeProductionDonneUnNumeroDeLaRoue(GameTestHelper helper) {
        try (CasinoGameTests.Essai e = nouvel(helper)) {
            JoueurDeTest gerant = e.gerant("rt2_gerant");
            tablePosee(helper, gerant);
            JoueurDeTest joueur = e.citoyen("rt2_joueur");
            e.donnerJetons(joueur, 3, 0, 0);
            for (int tour = 0; tour < 3; tour++) {
                helper.assertTrue(miser(helper, joueur, simple(RouletteBet.Kind.RED), ChipValue.ONE, 1) == RouletteTables.Outcome.DONE,
                        "mise du tour " + tour);
                RouletteTable table = entree(helper).table();
                tables(helper).tickAt(helper.getLevel().getServer(), globale(helper), table.deadline(), null);
                helper.assertTrue(table.phase() == RouletteTable.Phase.RESULT && table.winning() >= 0 && table.winning() <= 36,
                        "numéro de la roue : " + table.winning());
                tables(helper).tickAt(helper.getLevel().getServer(), globale(helper), table.deadline(), null);
            }
            helper.assertTrue(e.comptes().rounds(e.casino) == 3L, "trois lancers notés");
            retirerTable(helper);
            helper.succeed();
        }
    }
}
