package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.machine.ItemBattery;
import dev.oneforallsurvival.medical.CarePackets;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les retours du métier de médecin (revue des lots M1 et M2, 09/12/2026) : l'avis de blessure et de guérison, puis les
 * sons : la chute d'un joueur mis à terre, son
 * relevage, le choc du défibrillateur et la fin d'un soin s'entendent, de tous ceux qui sont à portée (un témoin
 * d'essai reçoit les paquets de son).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class SonsMedecinGameTests {

    private static final String LOT = "medecin_sons";
    private static final String CHUTE = "minecraft:entity.player.big_fall";
    private static final String INSPIRATION = "minecraft:entity.player.breath";
    private static final String CHOC = "minecraft:entity.lightning_bolt.impact";
    private static final String SOIN = "minecraft:item.armor.equip_leather";

    private SonsMedecinGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    private static JoueurDeTest aTerre(GameTestHelper helper, SoinsGameTests.Scene s, String nom, double x, double z) {
        JoueurDeTest victime = BlesseGameTests.joueur(s, nom, x, z);
        ServerPlayer agresseur = BlesseGameTests.joueur(s, nom + "_a", 6.5, 6.5).joueur();
        ATerreGameTests.coupMortel(helper, agresseur, victime.joueur());
        ATerreGameTests.estATerre(helper, victime.joueur(), nom);
        return victime;
    }

    /** Le coup qui met à terre fait entendre la chute au témoin voisin (et rien avant le coup). */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 100)
    public static void laChuteSeFaitEntendre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest temoin = BlesseGameTests.joueur(s, "sn_c_t", 2.5, 3.5);
        JoueurDeTest victime = BlesseGameTests.joueur(s, "sn_c_v", 4.5, 3.5);
        ServerPlayer agresseur = BlesseGameTests.joueur(s, "sn_c_a", 6.5, 6.5).joueur();
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(!temoin.sonsNommesRecus().contains(CHUTE), "pas de chute avant le coup");
                    ATerreGameTests.coupMortel(helper, agresseur, victime.joueur());
                })
                .thenExecute(() -> {
                    try {
                        ATerreGameTests.estATerre(helper, victime.joueur(), "sn_c_v");
                        var sons = temoin.sonsNommesRecus();
                        helper.assertTrue(sons.contains(CHUTE), "le témoin entend la chute : " + sons);
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Un relevage (ici par l'équipe) se fait entendre ; un joueur qui n'était pas à terre ne fait aucun bruit. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 100)
    public static void leRelevageSeFaitEntendre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest temoin = BlesseGameTests.joueur(s, "sn_r_t", 2.5, 3.5);
        JoueurDeTest debout = BlesseGameTests.joueur(s, "sn_r_d", 2.5, 5.5);
        JoueurDeTest victime = aTerre(helper, s, "sn_r_v", 4.5, 3.5);
        helper.startSequence()
                .thenExecute(() -> {
                    temoin.sonsNommesRecus();
                    helper.assertTrue(!DownedService.revive(debout.joueur(), DownedService.Revival.STAFF),
                            "un joueur debout ne se relève pas");
                    helper.assertTrue(!temoin.sonsNommesRecus().contains(INSPIRATION), "rien pour un joueur debout");
                    helper.assertTrue(DownedService.revive(victime.joueur(), DownedService.Revival.STAFF), "relevé");
                })
                .thenExecute(() -> {
                    try {
                        var sons = temoin.sonsNommesRecus();
                        helper.assertTrue(sons.contains(INSPIRATION), "le témoin entend l'inspiration : " + sons);
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Le choc du défibrillateur se fait entendre, en plus de l'inspiration du relevage. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leChocSeFaitEntendre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest temoin = BlesseGameTests.joueur(s, "sn_d_t", 2.5, 5.5);
        JoueurDeTest medecin = s.joueur("sn_d_m", RoleBook.DOCTOR_ROLE_ID, new Vec3(2.5, 1, 3.5));
        BlesseGameTests.sansProtectionDEntree(medecin.joueur());
        BlesseGameTests.soigner(medecin.joueur());
        ItemStack pile = new ItemStack(MedicalRegistry.DEFIBRILLATOR.get());
        ItemBattery.store(pile, 3000, MedicalConfig.defibCapacity());
        medecin.joueur().setItemInHand(InteractionHand.MAIN_HAND, pile);
        JoueurDeTest patient = aTerre(helper, s, "sn_d_p", 4.5, 3.5);
        helper.startSequence()
                .thenExecute(() -> {
                    temoin.sonsNommesRecus();
                    SoinsReservesGameTests.regarder(medecin.joueur(), patient.joueur());
                    medecin.joueur().interactOn(patient.joueur(), InteractionHand.MAIN_HAND);
                    helper.assertTrue(TreatmentService.isReviving(medecin.uuid()), "le geste commence");
                })
                .thenWaitUntil(() -> helper.assertTrue(!DownedService.isDowned(patient.joueur()), "relevé"))
                .thenExecute(() -> {
                    try {
                        var sons = temoin.sonsNommesRecus();
                        helper.assertTrue(sons.contains(CHOC), "le témoin entend le choc : " + sons);
                        helper.assertTrue(sons.contains(INSPIRATION), "et l'inspiration : " + sons);
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** La fin d'un soin se fait entendre ; un soin interrompu n'en fait aucun. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void laFinDUnSoinSeFaitEntendre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest temoin = BlesseGameTests.joueur(s, "sn_s_t", 2.5, 5.5);
        JoueurDeTest soignant = s.joueur("sn_s_s", RoleBook.DEFAULT_ROLE_ID, new Vec3(2.5, 1, 3.5));
        JoueurDeTest patient = s.joueur("sn_s_p", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 3.5));
        helper.startSequence()
                .thenExecute(() -> {
                    FirstAidBodyHelper.blesser(patient.joueur());
                    SoinsGameTests.ouvrir(helper, soignant, patient, 3);
                    temoin.sonsNommesRecus();
                    soignant.envoyer(new CarePackets.Choose(patient.uuid(), EnumPlayerPart.LEFT_ARM,
                            InteractionHand.MAIN_HAND, SoinsGameTests.TEST_FIRST_AID));
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(soignant.uuid()).isPresent(), "soin lancé"))
                .thenExecute(() -> helper.assertTrue(!temoin.sonsNommesRecus().contains(SOIN),
                        "rien avant la fin du soin"))
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(soignant.uuid()).isEmpty(), "soin fini"))
                .thenExecute(() -> {
                    try {
                        var sons = temoin.sonsNommesRecus();
                        helper.assertTrue(sons.contains(SOIN), "le témoin entend la fin du soin : " + sons);
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /**
     * Un joueur que le monde laisse blessé en est prévenu, une fois (pas à chaque coup tant qu'il l'est), et l'est
     * aussi de sa guérison ; l'effet posé et retiré.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 100)
    public static void leBlesseEnEstPreveniUneFois(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = BlesseGameTests.joueur(s, "sn_b_j", 3.5, 3.5);
        helper.startSequence()
                .thenExecute(() -> {
                    j.clesRecues();
                    ServerPlayer p = j.joueur();
                    helper.assertTrue(BlesseGameTests.frapper(p,
                            BlesseGameTests.type(p, net.minecraft.world.damagesource.DamageTypes.FALL), 60f), "coup porté");
                    helper.assertTrue(BlesseGameTests.blesse(p), "blessé : " + BlesseGameTests.corps(p));
                    BlesseGameTests.frapper(p, BlesseGameTests.type(p, net.minecraft.world.damagesource.DamageTypes.FALL),
                            3f);
                    var cles = j.clesRecues();
                    helper.assertTrue(cles.stream().filter("message.oneforallsurvival.wounded.begin"::equals).count() == 1,
                            "prévenu une seule fois : " + cles);
                    BlesseGameTests.soigner(p);
                    dev.oneforallsurvival.medical.WoundEvents.update(p);
                    cles = j.clesRecues();
                    helper.assertTrue(!BlesseGameTests.blesse(p), "plus blessé");
                    helper.assertTrue(cles.stream().filter("message.oneforallsurvival.wounded.end"::equals).count() == 1,
                            "prévenu de la guérison : " + cles);
                    s.ranger();
                })
                .thenSucceed();
    }

    /** Les deux bras du patient d'essai blessés (le soin du bras gauche a de quoi servir). */
    private static final class FirstAidBodyHelper {
        private FirstAidBodyHelper() {}

        static void blesser(ServerPlayer p) {
            dev.oneforallsurvival.medical.FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 0.5f);
        }
    }
}
