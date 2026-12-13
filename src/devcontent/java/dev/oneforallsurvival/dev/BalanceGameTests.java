package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.PharmacieEssais.*;

import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.role.RoleBook;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La balance analytique (lot M6) : les bons ingrédients, pesés sous courant, donnent la préparation d'une famille ; une
 * mauvaise composition ne part pas et rien ne se perd ; une coupure suspend ; un citoyen est refusé.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class BalanceGameTests {

    static final String LOT_PESEE = "hopital_balance_pesee";
    static final String LOT_REFUS = "hopital_balance_refus";
    static final String LOT_COUPURE = "hopital_balance_coupure";
    static final String LOT_PERTE = "hopital_balance_perte";

    private BalanceGameTests() {}

    @AfterBatch(batch = LOT_PESEE)
    public static void apresPesee(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_REFUS)
    public static void apresRefus(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_COUPURE)
    public static void apresCoupure(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_PERTE)
    public static void apresPerte(ServerLevel level) {
        ranger(level);
    }

    /** Cinq secondes sous courant : la préparation, la bouteille du miel, le surplus qui reste ; puis une seconde famille. */
    @GameTest(template = "test/plancher", batch = LOT_PESEE, timeoutTicks = 600)
    public static void laBalancePeseUnePreparation(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, StationKind.BALANCE, true);
        JoueurDeTest med = medecin(scene, "BalMed");
        long[] debut = new long[1];
        helper.startSequence()
                .thenWaitUntil(() -> enMarche(helper, coffret))
                .thenExecute(() -> {
                    antalgiques(etat(helper));
                    helper.assertTrue(lancer(helper, med), "la pesée part");
                    StationData d = etat(helper);
                    helper.assertTrue(d.total() == 100 && d.running(), "cinq secondes : " + d.total());
                    helper.assertTrue(d.get(3).isEmpty() && d.get(0).getCount() == 2, "rien avant la fin : " + contenu(d));
                    helper.assertTrue(!lancer(helper, med), "une pesée en cours ne repart pas");
                    debut[0] = helper.getLevel().getGameTime();
                })
                .thenWaitUntil(() -> helper.assertTrue(!etat(helper).running(), "pesée en cours"))
                .thenExecute(() -> {
                    long ecoule = helper.getLevel().getGameTime() - debut[0];
                    StationData d = etat(helper);
                    helper.assertTrue(ecoule >= 99 && ecoule <= 104, "cent ticks : " + ecoule);
                    helper.assertTrue(est(d.get(3), preparation("antalgic", 1)), "préparation : " + contenu(d));
                    helper.assertTrue(est(d.get(4), new ItemStack(Items.GLASS_BOTTLE)), "bouteille rendue : " + contenu(d));
                    helper.assertTrue(d.get(0).isEmpty() && d.get(1).isEmpty() && d.get(2).getCount() == 4,
                            "deux fleurs, le miel et un sel pris : " + contenu(d));
                    // Antibiotiques : la sortie garde les antalgiques, deux familles ne s'empilent pas.
                    d.set(0, new ItemStack(Items.RED_MUSHROOM, 2));
                    d.set(1, new ItemStack(Items.HONEY_BOTTLE));
                    d.set(2, new ItemStack(Items.BONE_MEAL, 1));
                    helper.assertTrue(!lancer(helper, med), "sortie occupée par une autre famille : pas de pesée");
                    d.set(3, ItemStack.EMPTY);
                    helper.assertTrue(lancer(helper, med), "sortie libre : la pesée part");
                })
                .thenWaitUntil(() -> helper.assertTrue(!etat(helper).running(), "pesée en cours"))
                .thenExecute(() -> {
                    StationData d = etat(helper);
                    helper.assertTrue(est(d.get(3), preparation("antibiotic", 1)), "antibiotiques : " + contenu(d));
                    helper.assertTrue(d.get(4).getCount() == 2, "les bouteilles s'empilent : " + contenu(d));
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** Composition fausse ou incomplète, citoyen, coffret à sec : rien ne part et rien n'est pris. */
    @GameTest(template = "test/plancher", batch = LOT_REFUS, timeoutTicks = 400)
    public static void uneMauvaiseCompositionOuUnCitoyenNeLancentRien(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, StationKind.BALANCE, true);
        JoueurDeTest med = medecin(scene, "RefMed");
        JoueurDeTest citoyen = StationsGameTests.joueur(scene, "RefCit", RoleBook.DEFAULT_ROLE_ID, PRES);
        helper.startSequence()
                .thenWaitUntil(() -> enMarche(helper, coffret))
                .thenExecute(() -> {
                    StationData d = etat(helper);
                    d.set(0, new ItemStack(Items.DIRT, 3));
                    d.set(2, new ItemStack(FoodRegistry.SALT.get()));
                    helper.assertTrue(!lancer(helper, med) && !d.running(), "de la terre : refusé");
                    d.set(0, new ItemStack(Items.SUGAR, 1));
                    helper.assertTrue(!lancer(helper, med) && !d.running(), "un sucre sur deux : refusé");
                    helper.assertTrue(d.get(0).getCount() == 1 && d.get(2).getCount() == 1, "rien pris : " + contenu(d));
                    antalgiques(d);
                    citoyen.clesRecues();
                    helper.assertTrue(!lancer(helper, citoyen) && !d.running(), "un citoyen ne pèse pas");
                    helper.assertTrue(citoyen.clesRecues().contains("message.oneforallsurvival.hospital.doctor_only"),
                            "le refus est dit");
                    coffret.drainEnergy(Integer.MAX_VALUE);
                })
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.NO_POWER, "coupure constatée"))
                .thenExecute(() -> {
                    helper.assertTrue(!lancer(helper, med) && !etat(helper).running(), "sans courant : rien");
                    helper.assertTrue(etat(helper).get(0).getCount() == 2, "rien pris");
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** Une coupure suspend : ni avancée ni perte ; le courant revenu la pesée finit et la pause s'ajoute. */
    @GameTest(template = "test/plancher", batch = LOT_COUPURE, timeoutTicks = 600)
    public static void uneCoupureSuspendEtReprend(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, StationKind.BALANCE, true);
        JoueurDeTest med = medecin(scene, "CoupMed");
        int[] arret = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> enMarche(helper, coffret))
                .thenExecute(() -> {
                    antalgiques(etat(helper));
                    helper.assertTrue(lancer(helper, med), "la pesée part");
                })
                .thenExecuteAfter(40, () -> coffret.drainEnergy(Integer.MAX_VALUE))
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.NO_POWER, "coupure constatée"))
                .thenExecuteAfter(2, () -> arret[0] = etat(helper).progress())
                .thenExecuteAfter(120, () -> {
                    StationData d = etat(helper);
                    helper.assertTrue(arret[0] > 30 && arret[0] < 100 && d.progress() == arret[0] && d.running(),
                            "rien n'avance : " + d.progress() + " pour " + arret[0]);
                    helper.assertTrue(d.get(0).getCount() == 2 && d.get(3).isEmpty(), "rien ne se perd : " + contenu(d));
                    for (int i = 0; i < 40; i++) {
                        coffret.energy().receiveEnergy(200, false);
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(!etat(helper).running(), "la pesée reprend et finit"))
                .thenExecute(() -> {
                    helper.assertTrue(est(etat(helper).get(3), preparation("antalgic", 1)), contenu(etat(helper)));
                    scene.ranger();
                })
                .thenSucceed();
    }

    /** Casser la balance en pleine pesée rend les ingrédients, sans rien fabriquer. */
    @GameTest(template = "test/plancher", batch = LOT_PERTE, timeoutTicks = 400)
    public static void lesIngredientsNeSePerdentPas(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, StationKind.BALANCE, true);
        JoueurDeTest med = medecin(scene, "PerteMed");
        helper.startSequence()
                .thenWaitUntil(() -> enMarche(helper, coffret))
                .thenExecute(() -> {
                    antalgiques(etat(helper));
                    helper.assertTrue(lancer(helper, med), "la pesée part");
                })
                .thenExecuteAfter(20, () -> helper.setBlock(S, Blocks.AIR))
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(StationsGameTests.compter(helper, S, Items.DANDELION) == 2, "les fleurs");
                    helper.assertTrue(StationsGameTests.compter(helper, S, Items.HONEY_BOTTLE) == 1, "le miel");
                    helper.assertTrue(StationsGameTests.compter(helper, S, FoodRegistry.SALT.get()) == 5, "le sel");
                    scene.ranger();
                })
                .thenSucceed();
    }
}
