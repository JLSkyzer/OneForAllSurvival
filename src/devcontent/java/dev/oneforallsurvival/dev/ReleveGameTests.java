package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.DownedState;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleGate;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le médecin relève un joueur à terre (lot M2, tâche 5 ; cahier, 38 B et 45) : accroupi, main vide, clic droit sur lui ;
 * {@code doctorReviveSeconds} (10 s) d'attente, interrompue comme un soin ; puis relevé au plancher des blessés, avec la
 * convalescence. Un soin médical ou un premier secours sur un joueur à terre soigne la partie sans le relever, et un
 * citoyen main vide ne le relève pas.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class ReleveGameTests {

    private static final String LOT = "medecin_releve";
    private static final ResourceLocation TEST_MEDICAL = new ResourceLocation("oneforallsurvival", "test_medical");
    private static final float PLANCHER = 6.8f;
    /** Un relevé retrouve 40 % de ses 34 points (reviveHealthPercent). */
    private static final float RELEVE = 13.6f;
    private static final float EPS = 1e-3f;
    /** Dix secondes de relevage. */
    private static final int DIX_SECONDES = 200;

    private ReleveGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    // --- Aides -----------------------------------------------------------------------------------------------------

    private static JoueurDeTest medecin(SoinsGameTests.Scene s, String nom, double x, double z) {
        JoueurDeTest j = s.joueur(nom, RoleBook.DOCTOR_ROLE_ID, new Vec3(x, 1, z));
        BlesseGameTests.sansProtectionDEntree(j.joueur());
        BlesseGameTests.soigner(j.joueur());
        return j;
    }

    /** Un patient mis à terre par un agresseur posé dans un coin. */
    private static JoueurDeTest aTerre(GameTestHelper helper, SoinsGameTests.Scene s, String nom, double x, double z) {
        JoueurDeTest victime = BlesseGameTests.joueur(s, nom, x, z);
        ServerPlayer agresseur = BlesseGameTests.joueur(s, nom + "_a", 6.5, 6.5).joueur();
        ATerreGameTests.coupMortel(helper, agresseur, victime.joueur());
        ATerreGameTests.estATerre(helper, victime.joueur(), nom);
        return victime;
    }

    /** Le geste : accroupi, regardant le patient, clic droit sur lui (le chemin du paquet du client). */
    private static void geste(ServerPlayer soignant, ServerPlayer patient) {
        soignant.setShiftKeyDown(true);
        SoinsReservesGameTests.regarder(soignant, patient);
        soignant.interactOn(patient, InteractionHand.MAIN_HAND);
    }

    private static boolean relevage(JoueurDeTest soignant) {
        return TreatmentService.isReviving(soignant.uuid());
    }

    private static long refus(JoueurDeTest j) {
        return j.clesRecues().stream().filter(RoleGate.DOCTOR_ONLY_KEY::equals).count();
    }

    // --- Le relevage -----------------------------------------------------------------------------------------------

    /**
     * Le médecin relève, main vide : à la fin, plus à terre, au plancher des blessés (« Blessé » posé), en
     * convalescence, plus de relevage en cours.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void leMedecinReleveMainVide(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "rl_m", 2.5, 3.5);
        JoueurDeTest patient = aTerre(helper, s, "rl_p", 4.5, 3.5);
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(medecin.joueur().getMainHandItem().isEmpty()
                            && medecin.joueur().getOffhandItem().isEmpty(), "mains vides");
                    geste(medecin.joueur(), patient.joueur());
                    helper.assertTrue(relevage(medecin), "le relevage commence");
                    helper.assertTrue(DownedService.isDowned(patient.joueur()), "toujours à terre au début");
                })
                .thenWaitUntil(() -> helper.assertTrue(!DownedService.isDowned(patient.joueur()), "relevé"))
                .thenExecute(() -> {
                    try {
                        ServerPlayer p = patient.joueur();
                        ATerreGameTests.pasATerre(helper, p, "relevé par le médecin");
                        BlesseGameTests.releve(helper, p, "relevé par le médecin", RELEVE);
                        helper.assertTrue(p.hasEffect(MedicalRegistry.CONVALESCENT.get()),
                                "en convalescence : " + p.getActiveEffects());
                        helper.assertTrue(!relevage(medecin), "plus de relevage en cours");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Dix secondes : à 9,5 s encore à terre, relevé peu après 10 s ; la durée est de 200 tics. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void leRelevageDureDixSecondes(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "rl_d_m", 2.5, 3.5);
        JoueurDeTest patient = aTerre(helper, s, "rl_d_p", 4.5, 3.5);
        helper.startSequence()
                .thenExecute(() -> {
                    geste(medecin.joueur(), patient.joueur());
                    var vue = TreatmentService.running(medecin.uuid());
                    helper.assertTrue(vue.isPresent() && vue.get().total() == DIX_SECONDES,
                            "durée de 200 tics : " + vue);
                })
                .thenIdle(DIX_SECONDES - 10)
                .thenExecute(() -> helper.assertTrue(DownedService.isDowned(patient.joueur()) && relevage(medecin),
                        "à 9,5 s : toujours à terre, relevage en cours"))
                .thenIdle(20)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(!DownedService.isDowned(patient.joueur()), "relevé après 10 s : "
                                + BlesseGameTests.corps(patient.joueur()));
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Un soin médical sur un joueur à terre soigne la partie choisie, sans le relever (et sans convalescence). */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unSoinMedicalNeRelevePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "rl_s_m", 2.5, 3.5);
        JoueurDeTest patient = aTerre(helper, s, "rl_s_p", 4.5, 3.5);
        float[] avant = new float[1];
        helper.startSequence()
                .thenExecute(() -> {
                    FirstAidBody.set(patient.joueur(), EnumPlayerPart.LEFT_ARM, 0.5f);
                    avant[0] = SoinsGameTests.vie(patient, EnumPlayerPart.LEFT_ARM);
                    ServerPlayer p = medecin.joueur();
                    SoinsReservesGameTests.enMain(p, SoinsReservesGameTests.pile(TEST_MEDICAL, 3));
                    p.setShiftKeyDown(true);
                    SoinsReservesGameTests.regarder(p, patient.joueur());
                    helper.assertTrue(TreatmentService.open(p, patient.joueur(), InteractionHand.MAIN_HAND),
                            "le soin s'ouvre sur un joueur à terre");
                    helper.assertTrue(TreatmentService.choose(p, patient.uuid(), EnumPlayerPart.LEFT_ARM,
                            InteractionHand.MAIN_HAND, TEST_MEDICAL), "le soin part");
                    helper.assertTrue(!relevage(medecin), "un soin n'est pas un relevage");
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(medecin.uuid()).isEmpty(), "soin fini"))
                .thenExecute(() -> {
                    try {
                        ServerPlayer p = patient.joueur();
                        float apres = SoinsGameTests.vie(patient, EnumPlayerPart.LEFT_ARM);
                        helper.assertTrue(apres > avant[0] + 1f, "la partie monte : " + avant[0] + " → " + apres);
                        helper.assertTrue(DownedService.isDowned(p), "toujours à terre : " + BlesseGameTests.corps(p));
                        helper.assertTrue(!p.hasEffect(MedicalRegistry.CONVALESCENT.get()), "pas de convalescence");
                        helper.assertTrue(medecin.joueur().getMainHandItem().getCount() == 2, "un exemplaire consommé");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Un citoyen main vide ne relève pas : le message « seul un médecin », rien en cours, toujours à terre. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unCitoyenMainVideNeRelevePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest citoyen = BlesseGameTests.joueur(s, "rl_c", 2.5, 3.5);
        JoueurDeTest patient = aTerre(helper, s, "rl_c_p", 4.5, 3.5);
        helper.startSequence()
                .thenExecute(() -> {
                    citoyen.clesRecues();
                    geste(citoyen.joueur(), patient.joueur());
                    helper.assertTrue(!relevage(citoyen), "aucun relevage");
                    helper.assertTrue(refus(citoyen) == 1, "un message « seul un médecin »");
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(DownedService.isDowned(patient.joueur()) && !relevage(citoyen),
                                "toujours à terre, aucun relevage");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Un premier secours (pansement de citoyen) soigne la partie d'un joueur à terre, ne le relève pas. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unPremierSecoursNeRelevePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest citoyen = BlesseGameTests.joueur(s, "rl_f", 2.5, 3.5);
        JoueurDeTest patient = aTerre(helper, s, "rl_f_p", 4.5, 3.5);
        float[] avant = new float[1];
        helper.startSequence()
                .thenExecute(() -> {
                    FirstAidBody.set(patient.joueur(), EnumPlayerPart.LEFT_ARM, 0.5f);
                    avant[0] = SoinsGameTests.vie(patient, EnumPlayerPart.LEFT_ARM);
                    SoinsGameTests.ouvrir(helper, citoyen, patient, 3);
                    helper.assertTrue(SoinsGameTests.choisir(citoyen, patient, EnumPlayerPart.LEFT_ARM), "le soin part");
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(citoyen.uuid()).isEmpty(), "soin fini"))
                .thenExecute(() -> {
                    try {
                        float apres = SoinsGameTests.vie(patient, EnumPlayerPart.LEFT_ARM);
                        helper.assertTrue(apres > avant[0] + 1f, "la partie monte : " + avant[0] + " → " + apres);
                        helper.assertTrue(DownedService.isDowned(patient.joueur()), "toujours à terre");
                        helper.assertTrue(!patient.joueur().hasEffect(MedicalRegistry.CONVALESCENT.get()),
                                "pas de convalescence");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Le soignant bouge de plus d'un demi-bloc : interrompu, le patient reste à terre, sans convalescence. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void bougerInterromptLeRelevage(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "rl_b_m", 2.5, 3.5);
        JoueurDeTest patient = aTerre(helper, s, "rl_b_p", 4.5, 3.5);
        helper.startSequence()
                .thenExecute(() -> {
                    geste(medecin.joueur(), patient.joueur());
                    helper.assertTrue(relevage(medecin), "le relevage commence");
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    ServerPlayer p = medecin.joueur();
                    p.setPos(p.getX(), p.getY(), p.getZ() + 0.4);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(relevage(medecin), "0,4 bloc : toléré");
                    ServerPlayer p = medecin.joueur();
                    p.setPos(p.getX(), p.getY(), p.getZ() + 0.3);
                })
                .thenIdle(DIX_SECONDES + 20 - 8)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(!relevage(medecin), "relevage arrêté");
                        helper.assertTrue(DownedService.isDowned(patient.joueur()), "toujours à terre, même après 10 s");
                        helper.assertTrue(!patient.joueur().hasEffect(MedicalRegistry.CONVALESCENT.get()),
                                "pas de convalescence");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Un coup d'un joueur sur le patient interrompt le relevage (il l'achève : il reste à terre). */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void unCoupInterromptLeRelevage(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "rl_k_m", 2.5, 3.5);
        JoueurDeTest patient = aTerre(helper, s, "rl_k_p", 4.5, 3.5);
        ServerPlayer agresseur = BlesseGameTests.joueur(s, "rl_k_a", 5.5, 5.5).joueur();
        helper.startSequence()
                .thenExecute(() -> {
                    geste(medecin.joueur(), patient.joueur());
                    helper.assertTrue(relevage(medecin), "le relevage commence");
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertTrue(relevage(medecin), "toujours en cours avant le coup");
                    helper.assertTrue(BlesseGameTests.avecJcJ(helper, () -> BlesseGameTests.frapper(patient.joueur(),
                            patient.joueur().damageSources().playerAttack(agresseur), 1000f)), "le coup doit porter");
                    helper.assertTrue(!relevage(medecin), "le coup interrompt le relevage");
                })
                .thenIdle(DIX_SECONDES)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(DownedService.isDowned(patient.joueur()), "toujours à terre");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /**
     * Rien d'autre ne relève : un joueur debout, un joueur à terre à plus de 3 blocs, un médecin qui n'est pas accroupi,
     * ou qui tient quelque chose (main principale ou secondaire).
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void pasDeRelevageHorsDesConditions(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "rl_h_m", 1.5, 1.5);
        JoueurDeTest debout = BlesseGameTests.joueur(s, "rl_h_d", 3.5, 1.5);
        JoueurDeTest loin = aTerre(helper, s, "rl_h_l", 5.5, 5.5);
        JoueurDeTest proche = aTerre(helper, s, "rl_h_pr", 2.5, 3.5);
        ServerPlayer p = medecin.joueur();
        helper.startSequence()
                .thenExecute(() -> {
                    geste(p, debout.joueur());
                    helper.assertTrue(!relevage(medecin), "un joueur debout ne se relève pas");
                    helper.assertTrue(!DownedService.isDowned(debout.joueur()), "il n'est pas à terre");
                    geste(p, loin.joueur());
                    helper.assertTrue(!relevage(medecin), "à plus de 3 blocs : rien");
                    p.setShiftKeyDown(false);
                    SoinsReservesGameTests.regarder(p, proche.joueur());
                    p.interactOn(proche.joueur(), InteractionHand.MAIN_HAND);
                    helper.assertTrue(!relevage(medecin), "pas accroupi : rien");
                    p.setShiftKeyDown(true);
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.APPLE));
                    p.interactOn(proche.joueur(), InteractionHand.MAIN_HAND);
                    helper.assertTrue(!relevage(medecin), "objet en main : rien");
                    p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.APPLE));
                    p.interactOn(proche.joueur(), InteractionHand.MAIN_HAND);
                    helper.assertTrue(!relevage(medecin), "objet dans l'autre main : rien");
                    p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(!DownedService.isDowned(debout.joueur())
                                && DownedState.get(proche.joueur()).isPresent()
                                && DownedState.get(loin.joueur()).isPresent(), "états inchangés");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }
}
