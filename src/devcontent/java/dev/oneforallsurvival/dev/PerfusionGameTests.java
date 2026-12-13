package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.lying.LyingService;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.ward.PerfusionService;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La perfusion (lot M6, tâche 4) : un médecin pose un kit sur la perche, qui s'épuise en cinq minutes de présence d'un
 * patient (ici réglées à quelques secondes), se suspend quand le courant manque, se reprend avec son temps restant, et
 * accélère le repos d'une fois et demie. Le clic sur la perche est pris : le kit d'Hospitals ne transfuse personne.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PerfusionGameTests {

    static final String POSE = "hopital_perfusion_pose";
    static final String EPUISE = "hopital_perfusion_epuise";
    static final String COUPE = "hopital_perfusion_coupe";
    static final String REPRISE = "hopital_perfusion_reprise";
    static final String VITESSE = "hopital_perfusion_vitesse";
    static final String CASSE = "hopital_perfusion_casse";

    private PerfusionGameTests() {}

    @AfterBatch(batch = POSE)
    public static void a(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = EPUISE)
    public static void b(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = COUPE)
    public static void c(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = REPRISE)
    public static void d(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = VITESSE)
    public static void e(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = CASSE)
    public static void f(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    private static CabinetBlockEntity salle(GameTestHelper helper, AtomicBoolean coupe) {
        CabinetBlockEntity coffret = SalleOutils.salle(helper, coupe);
        helper.setBlock(SalleOutils.PERCHE, SalleOutils.perche());
        return coffret;
    }

    private static int reste(GameTestHelper helper) {
        ItemStack kit = PerfusionService.kit(helper.getLevel(), helper.absolutePos(SalleOutils.PERCHE));
        return kit.isEmpty() ? 0 : PerfusionService.remaining(kit);
    }

    private static InteractionResult poser(GameTestHelper helper, JoueurDeTest medecin) {
        return SalleOutils.cliquer(helper, medecin, SalleOutils.PERCHE, new ItemStack(SalleOutils.kit()), false);
    }

    /** Le médecin pose, la pile est prise, un second kit refusé, l'état se lit ; un citoyen ne pose ni ne reprend. */
    @GameTest(template = "test/plancher", batch = POSE, timeoutTicks = 300)
    public static void leMedecinPoseUnKitEtPasUnCitoyen(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        salle(helper, new AtomicBoolean());
        JoueurDeTest medecin = SalleOutils.medecin(helper, s, "pe_med", 3.5, 2.5);
        JoueurDeTest citoyen = SalleOutils.joueur(helper, s, "pe_cit", 2.5, 2.5);
        helper.startSequence()
                .thenIdle(45)
                .thenExecute(() -> {
                    citoyen.messagesRecus();
                    InteractionResult r = poser(helper, citoyen);
                    helper.assertTrue(r.consumesAction(), "le clic est pris : " + r);
                    helper.assertTrue(reste(helper) == 0, "un citoyen ne pose pas de kit");
                    helper.assertTrue(citoyen.joueur().getMainHandItem().getCount() == 1, "il garde son kit");

                    medecin.messagesRecus();
                    InteractionResult pose = poser(helper, medecin);
                    helper.assertTrue(pose.consumesAction(), "le clic est pris : " + pose);
                    helper.assertTrue(reste(helper) == 6000, "kit plein : " + reste(helper));
                    helper.assertTrue(medecin.joueur().getMainHandItem().isEmpty(), "le kit a quitté la main");
                    helper.assertTrue(medecin.messagesRecus().contains("message.oneforallsurvival.iv.placed"), "dit");

                    poser(helper, medecin);
                    helper.assertTrue(medecin.messagesRecus().contains("message.oneforallsurvival.iv.already"),
                            "deux kits refusés");
                    helper.assertTrue(medecin.joueur().getMainHandItem().getCount() == 1, "le second reste en main");

                    SalleOutils.cliquer(helper, medecin, SalleOutils.PERCHE, ItemStack.EMPTY, false);
                    helper.assertTrue(medecin.messagesRecus().contains("message.oneforallsurvival.iv.status"), "l'état");
                    SalleOutils.cliquer(helper, citoyen, SalleOutils.PERCHE, ItemStack.EMPTY, true);
                    helper.assertTrue(reste(helper) > 0, "un citoyen ne reprend pas le kit");
                })
                .thenIdle(40)
                .thenExecute(() -> helper.assertTrue(reste(helper) == 6000, "sans patient elle ne baisse pas : "
                        + reste(helper)))
                .thenSucceed();
    }

    /** Elle baisse d'un tic par tic de présence, et se termine au bout de sa durée (réglée à 3 s), avec un mot. */
    @GameTest(template = "test/plancher", batch = EPUISE, timeoutTicks = 400)
    public static void elleSEpuiseAvecLaPresenceDUnPatient(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.regler("ivSeconds", 3);
        salle(helper, new AtomicBoolean());
        JoueurDeTest medecin = SalleOutils.medecin(helper, s, "pe_med2", 3.5, 2.5);
        JoueurDeTest patient = SalleOutils.joueur(helper, s, "pe_pat", 3.5, 5.5);
        helper.startSequence()
                .thenIdle(45)
                .thenExecute(() -> poser(helper, medecin))
                .thenExecute(() -> {
                    patient.messagesRecus();
                    SalleOutils.coucher(helper, patient);
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    int r = reste(helper);
                    helper.assertTrue(r >= 27 && r <= 33, "30 tics de présence sur 60 : reste " + r);
                    helper.assertTrue(SalleOutils.perfuse(patient.joueur()), "sous perfusion");
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(reste(helper) == 0, "terminée : " + reste(helper));
                    helper.assertTrue(!SalleOutils.perfuse(patient.joueur()), "l'icône part avec elle");
                    helper.assertTrue(patient.messagesRecus().contains("message.oneforallsurvival.iv.finished"), "dit");
                })
                .thenSucceed();
    }

    /** Sans courant : suspendue (rien ne baisse, plus de bonus) ; on ne pose pas de kit ; le courant revenu, elle reprend. */
    @GameTest(template = "test/plancher", batch = COUPE, timeoutTicks = 500)
    public static void uneCoupureSuspendEtRetireLeBonus(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        AtomicBoolean coupe = new AtomicBoolean();
        salle(helper, coupe);
        JoueurDeTest medecin = SalleOutils.medecin(helper, s, "pe_med3", 3.5, 2.5);
        JoueurDeTest patient = SalleOutils.joueur(helper, s, "pe_pat3", 3.5, 5.5);
        int[] garde = new int[1];
        helper.startSequence()
                .thenIdle(45)
                .thenExecute(() -> {
                    poser(helper, medecin);
                    SalleOutils.coucher(helper, patient);
                })
                .thenIdle(10)
                .thenExecute(() -> coupe.set(true))
                .thenIdle(10)
                .thenExecute(() -> garde[0] = reste(helper))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(reste(helper) == garde[0], "suspendue : " + reste(helper) + " / " + garde[0]);
                    helper.assertTrue(!SalleOutils.perfuse(patient.joueur()), "plus de bonus");
                    helper.assertTrue(LyingService.isLying(patient.joueur()), "le repos continue");
                    medecin.messagesRecus();
                    SalleOutils.cliquer(helper, medecin, SalleOutils.PERCHE, ItemStack.EMPTY, false);
                    helper.assertTrue(medecin.messagesRecus().contains("message.oneforallsurvival.iv.status_off"),
                            "l'état dit la coupure");
                    helper.setBlock(SalleOutils.PERCHE.east(), SalleOutils.perche());
                    poser(helper, medecin);
                    SalleOutils.cliquer(helper, medecin, SalleOutils.PERCHE.east(),
                            new ItemStack(SalleOutils.kit()), false);
                    helper.assertTrue(medecin.messagesRecus().contains("message.oneforallsurvival.hospital.no_power"),
                            "pas de kit sans courant");
                    helper.assertTrue(medecin.joueur().getMainHandItem().getCount() == 1, "il reste en main");
                    coupe.set(false);
                })
                .thenIdle(20)
                .thenExecute(() -> helper.assertTrue(reste(helper) < garde[0], "elle reprend"))
                .thenSucceed();
    }

    /** Accroupi, mains vides : le médecin reprend le kit avec son temps restant, qui le garde en le reposant. */
    @GameTest(template = "test/plancher", batch = REPRISE, timeoutTicks = 500)
    public static void leMedecinReprendLeKitAvecLeTempsRestant(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        salle(helper, new AtomicBoolean());
        JoueurDeTest medecin = SalleOutils.medecin(helper, s, "pe_med4", 3.5, 2.5);
        JoueurDeTest patient = SalleOutils.joueur(helper, s, "pe_pat4", 3.5, 5.5);
        int[] garde = new int[1];
        helper.startSequence()
                .thenIdle(45)
                .thenExecute(() -> {
                    poser(helper, medecin);
                    SalleOutils.coucher(helper, patient);
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    garde[0] = reste(helper);
                    helper.assertTrue(garde[0] < 5960 && garde[0] > 5900, "entamé : " + garde[0]);
                    medecin.joueur().getInventory().clearContent();
                    medecin.messagesRecus();
                    SalleOutils.cliquer(helper, medecin, SalleOutils.PERCHE, ItemStack.EMPTY, true);
                    helper.assertTrue(medecin.messagesRecus().contains("message.oneforallsurvival.iv.taken"), "dit");
                    ItemStack repris = medecin.joueur().getInventory().items.stream()
                            .filter(PerfusionService::isKit).findFirst().orElse(ItemStack.EMPTY);
                    helper.assertTrue(!repris.isEmpty(), "le kit est dans l'inventaire");
                    helper.assertTrue(PerfusionService.remaining(repris) == garde[0],
                            "son temps avec lui : " + PerfusionService.remaining(repris));
                    helper.assertTrue(reste(helper) == 0, "la perche est vide");
                    medecin.joueur().getInventory().clearContent();
                    SalleOutils.cliquer(helper, medecin, SalleOutils.PERCHE, repris, false);
                    helper.assertTrue(reste(helper) == garde[0], "reposé sans recharge : " + reste(helper));
                })
                .thenSucceed();
    }

    /** Une fois et demie : un point en 134 tics au lieu de 200. */
    @GameTest(template = "test/plancher", batch = VITESSE, timeoutTicks = 500)
    public static void lePatientGuerit1Virgule5FoisPlusVite(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.regler("bedHealSeconds", 10);
        salle(helper, new AtomicBoolean());
        JoueurDeTest medecin = SalleOutils.medecin(helper, s, "pe_med5", 3.5, 2.5);
        JoueurDeTest patient = SalleOutils.joueur(helper, s, "pe_pat5", 3.5, 5.5);
        helper.startSequence()
                .thenIdle(45)
                .thenExecute(() -> {
                    poser(helper, medecin);
                    SalleOutils.blesser(patient.joueur(), 1f);
                    SalleOutils.coucher(helper, patient);
                })
                .thenIdle(120)
                .thenExecute(() -> SalleOutils.toutesLesParties(helper, patient.joueur(), 1f, "avant 134 tics"))
                .thenIdle(25)
                .thenExecute(() -> SalleOutils.toutesLesParties(helper, patient.joueur(), 2f, "après 134 tics"))
                .thenSucceed();
    }

    /** La perche cassée rend le kit au sol, avec son temps restant. */
    @GameTest(template = "test/plancher", batch = CASSE, timeoutTicks = 500)
    public static void laPercheCasseeRendLeKit(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        salle(helper, new AtomicBoolean());
        JoueurDeTest medecin = SalleOutils.medecin(helper, s, "pe_med6", 3.5, 2.5);
        helper.startSequence()
                .thenIdle(45)
                .thenExecute(() -> {
                    poser(helper, medecin);
                    helper.setBlock(SalleOutils.PERCHE, Blocks.AIR);
                })
                .thenIdle(45)
                .thenExecute(() -> {
                    // Tombé à côté du médecin, qui peut l'avoir déjà ramassé.
                    int rendus = StationsGameTests.compter(helper, SalleOutils.PERCHE, SalleOutils.kit())
                            + medecin.joueur().getInventory().countItem(SalleOutils.kit());
                    helper.assertTrue(rendus == 1, "le kit rendu au monde : " + rendus);
                })
                .thenSucceed();
    }
}
