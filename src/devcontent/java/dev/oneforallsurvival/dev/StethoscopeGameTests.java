package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.medical.Diagnosis;
import dev.oneforallsurvival.medical.Diagnosis.EffectLine;
import dev.oneforallsurvival.medical.DiagnosisPacket;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.StethoscopeService;
import dev.oneforallsurvival.medical.WoundEvents;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleGate;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le stéthoscope qui sert (lot M2, tâche 7 ; cahier, 40) : le médecin lit la fiche complète (huit parties, blessé, temps à
 * terre, convalescence, effets) par un paquet que personne d'autre ne reçoit ; un citoyen lit une seule ligne en barre
 * d'action (« respire », ou « respire faiblement, à terre, a besoin d'un médecin ») et n'est plus refusé ; trop loin,
 * derrière un mur ou par un faux joueur, rien ne part ; sur soi-même, clic dans le vide. L'objet est
 * {@code oneforallsurvival:test_stethoscope} (même tag que le vrai, vu avec le pack par {@code PackGameTests}).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class StethoscopeGameTests {

    private static final String LOT = "medecin_stethoscope";
    private static final ResourceLocation TEST_STETHOSCOPE = new ResourceLocation("oneforallsurvival", "test_stethoscope");
    private static final String CITOYEN = "message.oneforallsurvival.stethoscope.citizen";
    private static final String RESPIRE = "message.oneforallsurvival.stethoscope.breathes";
    private static final String RESPIRE_FAIBLEMENT = "message.oneforallsurvival.stethoscope.breathes_faintly";

    private StethoscopeGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    // --- Aides -----------------------------------------------------------------------------------------------------

    static ItemStack stethoscope() {
        return SoinsReservesGameTests.pile(TEST_STETHOSCOPE, 1);
    }

    private static JoueurDeTest avec(SoinsGameTests.Scene s, String nom, String role, double x, double z) {
        JoueurDeTest j = s.joueur(nom, role, new Vec3(x, 1, z));
        BlesseGameTests.sansProtectionDEntree(j.joueur());
        BlesseGameTests.soigner(j.joueur());
        j.joueur().removeEffect(MedicalRegistry.WOUNDED.get());
        j.joueur().setItemInHand(InteractionHand.MAIN_HAND, stethoscope());
        return j;
    }

    private static JoueurDeTest medecin(SoinsGameTests.Scene s, String nom, double x, double z) {
        return avec(s, nom, RoleBook.DOCTOR_ROLE_ID, x, z);
    }

    private static JoueurDeTest citoyen(SoinsGameTests.Scene s, String nom, double x, double z) {
        return avec(s, nom, RoleBook.DEFAULT_ROLE_ID, x, z);
    }

    private static JoueurDeTest aTerre(GameTestHelper helper, SoinsGameTests.Scene s, String nom, double x, double z) {
        JoueurDeTest victime = BlesseGameTests.joueur(s, nom, x, z);
        ServerPlayer agresseur = BlesseGameTests.joueur(s, nom + "_a", 6.5, 6.5).joueur();
        ATerreGameTests.coupMortel(helper, agresseur, victime.joueur());
        ATerreGameTests.estATerre(helper, victime.joueur(), nom);
        return victime;
    }

    /** Le clic droit sur le patient, le stéthoscope en main : le chemin du paquet d'interaction. */
    private static InteractionResult ecouter(JoueurDeTest soignant, ServerPlayer patient) {
        StethoscopeService.forget(soignant.uuid());
        SoinsReservesGameTests.regarder(soignant.joueur(), patient);
        return soignant.joueur().interactOn(patient, InteractionHand.MAIN_HAND);
    }

    /** Les lignes d'un message de stéthoscope pour un citoyen : (nom, texte). */
    private static TranslatableContents ligne(List<Component> messages) {
        for (Component c : messages) {
            if (c.getContents() instanceof TranslatableContents t && CITOYEN.equals(t.getKey())) {
                return t;
            }
        }
        return null;
    }

    private static String cleDe(TranslatableContents ligne) {
        return ((TranslatableContents) ((Component) ligne.getArgs()[1]).getContents()).getKey();
    }

    private static boolean ditCle(List<Component> messages, String cle) {
        return messages.stream().anyMatch(c -> c.getContents() instanceof TranslatableContents t && cle.equals(t.getKey()));
    }

    // --- Le médecin lit tout ---------------------------------------------------------------------------------------

    /** Les huit parties telles qu'elles sont (blessé au plancher), le nom du patient, ni temps à terre ni convalescence. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leMedecinLitToutesLesParties(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "st_m1", 2.5, 3.5);
        JoueurDeTest patient = BlesseGameTests.joueur(s, "st_p1", 4.5, 3.5);
        try {
            BlesseGameTests.poserAuPlancher(patient.joueur());
            WoundEvents.update(patient.joueur());
            medecin.diagnosticsRecus();
            InteractionResult r = ecouter(medecin, patient.joueur());
            List<DiagnosisPacket> recus = medecin.diagnosticsRecus();
            helper.assertTrue(r == InteractionResult.CONSUME, "le geste est pris : " + r);
            helper.assertTrue(recus.size() == 1, "une fiche : " + recus.size());
            DiagnosisPacket p = recus.get(0);
            helper.assertTrue(p.patient().equals(patient.uuid()) && p.name().equals(patient.joueur().getGameProfile().getName()),
                    "le patient et son nom : " + p.name());
            List<PartState> attendues = FirstAidBody.parts(patient.joueur());
            helper.assertTrue(p.diagnosis().parts().size() == 8 && p.diagnosis().parts().equals(attendues),
                    "les huit parties : " + p.diagnosis().parts() + " attendues " + attendues);
            helper.assertTrue(p.diagnosis().wounded(), "blessé");
            helper.assertTrue(p.diagnosis().downedSeconds().isEmpty() && p.diagnosis().convalescenceSeconds().isEmpty(),
                    "ni à terre ni convalescent : " + p.diagnosis());
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /** À terre : le temps restant ; convalescent : le temps de l'effet ; les autres effets en liste, les nôtres à part. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leMedecinLitLeTempsATerreEtLaConvalescence(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "st_m2", 2.5, 3.5);
        JoueurDeTest patient = aTerre(helper, s, "st_p2", 4.5, 3.5);
        try {
            ServerPlayer p = patient.joueur();
            p.addEffect(new MobEffectInstance(MedicalRegistry.CONVALESCENT.get(), 1200, 0));
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 1800, 1));
            medecin.diagnosticsRecus();
            ecouter(medecin, p);
            List<DiagnosisPacket> recus = medecin.diagnosticsRecus();
            helper.assertTrue(recus.size() == 1, "une fiche : " + recus.size());
            Diagnosis d = recus.get(0).diagnosis();
            helper.assertTrue(d.downedSeconds().isPresent() && d.downedSeconds().getAsInt() > 290
                    && d.downedSeconds().getAsInt() <= 300, "temps à terre ~300 s : " + d.downedSeconds());
            helper.assertTrue(d.convalescenceSeconds().isPresent() && d.convalescenceSeconds().getAsInt() > 55
                    && d.convalescenceSeconds().getAsInt() <= 60, "convalescence ~60 s : " + d.convalescenceSeconds());
            EffectLine vitesse = d.effects().stream().filter(e -> e.key().equals(MobEffects.MOVEMENT_SPEED.getDescriptionId()))
                    .findFirst().orElse(null);
            helper.assertTrue(vitesse != null && vitesse.amplifier() == 1 && vitesse.seconds() > 85 && vitesse.seconds() <= 90,
                    "vitesse II ~90 s : " + d.effects());
            helper.assertTrue(d.effects().stream().noneMatch(e -> e.key().startsWith("effect.oneforallsurvival.")),
                    "nos effets d'état sont en lignes à part, pas dans la liste : " + d.effects());
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    // --- Les autres lisent une ligne -------------------------------------------------------------------------------

    /** Un citoyen ne reçoit aucune fiche : une ligne en barre d'action, « respire » debout, « respire faiblement » à terre. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCitoyenNeLitQueRespire(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest citoyen = citoyen(s, "st_c3", 2.5, 3.5);
        JoueurDeTest debout = BlesseGameTests.joueur(s, "st_d3", 4.5, 3.5);
        JoueurDeTest atterre = aTerre(helper, s, "st_t3", 4.5, 5.5);
        try {
            citoyen.diagnosticsRecus();
            citoyen.composantsRecus();
            InteractionResult r = ecouter(citoyen, debout.joueur());
            helper.assertTrue(r == InteractionResult.CONSUME, "le geste est pris : " + r);
            List<Component> lues = citoyen.composantsRecus();
            TranslatableContents l = ligne(lues);
            helper.assertTrue(l != null && RESPIRE.equals(cleDe(l)), "debout : « respire » : " + lues);
            helper.assertTrue(((Component) l.getArgs()[0]).getString().equals(debout.joueur().getGameProfile().getName()),
                    "le nom du patient : " + l.getArgs()[0]);
            ecouter(citoyen, atterre.joueur());
            lues = citoyen.composantsRecus();
            l = ligne(lues);
            helper.assertTrue(l != null && RESPIRE_FAIBLEMENT.equals(cleDe(l)), "à terre : « respire faiblement » : " + lues);
            helper.assertTrue(citoyen.diagnosticsRecus().isEmpty(), "aucune fiche de diagnostic reçue");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /** Le stéthoscope n'est plus dans la réserve des soins : aucun « Seul un médecin… », le geste est pris. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCitoyenNEstPlusRefuse(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest citoyen = citoyen(s, "st_c4", 2.5, 3.5);
        JoueurDeTest patient = BlesseGameTests.joueur(s, "st_p4", 4.5, 3.5);
        try {
            citoyen.composantsRecus();
            InteractionResult sur = ecouter(citoyen, patient.joueur());
            StethoscopeService.forget(citoyen.uuid());
            InteractionResult vide = SoinsReservesGameTests.utiliser(citoyen.joueur());
            helper.assertTrue(sur == InteractionResult.CONSUME, "sur un joueur : pris (" + sur + ")");
            helper.assertTrue(vide != InteractionResult.FAIL, "dans le vide : pas refusé (" + vide + ")");
            helper.assertTrue(!ditCle(citoyen.composantsRecus(), RoleGate.DOCTOR_ONLY_KEY),
                    "aucun message « Seul un médecin… »");
            helper.assertTrue(dev.oneforallsurvival.medical.CareItems.get(stethoscope()).isEmpty(),
                    "pas dans la réserve des soins");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    // --- Portée, mur, faux joueur, soi-même ------------------------------------------------------------------------

    /** À 5 blocs, ou derrière un mur : un message, aucune fiche, rien n'est dit sur le patient. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void horsDePorteeOuDerriereUnMurRefuse(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "st_m5", 1.5, 3.5);
        JoueurDeTest loin = BlesseGameTests.joueur(s, "st_l5", 6.5, 3.5);
        JoueurDeTest derriere = BlesseGameTests.joueur(s, "st_w5", 3.6, 5.5);
        try {
            for (int y = 1; y <= 3; y++) {
                for (int z = 4; z <= 6; z++) {
                    helper.setBlock(new BlockPos(2, y, z), Blocks.STONE);
                }
            }
            medecin.diagnosticsRecus();
            medecin.composantsRecus();
            InteractionResult r = ecouter(medecin, loin.joueur());
            helper.assertTrue(r == InteractionResult.FAIL, "trop loin : refusé (" + r + ")");
            helper.assertTrue(ditCle(medecin.composantsRecus(), "message.oneforallsurvival.stethoscope.too_far"),
                    "message « trop loin »");
            helper.assertTrue(medecin.diagnosticsRecus().isEmpty(), "aucune fiche à 5 blocs");
            helper.assertTrue(!medecin.joueur().hasLineOfSight(derriere.joueur()), "le mur masque bien le patient");
            r = ecouter(medecin, derriere.joueur());
            helper.assertTrue(r == InteractionResult.FAIL, "derrière un mur : refusé (" + r + ")");
            helper.assertTrue(ditCle(medecin.composantsRecus(), "message.oneforallsurvival.stethoscope.not_visible"),
                    "message « pas en vue »");
            helper.assertTrue(medecin.diagnosticsRecus().isEmpty(), "aucune fiche derrière un mur");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /** Dans le vide, le médecin s'ausculte (fiche à son propre nom) et le citoyen lit « Vous : respire ». */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void surSoiMeme(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "st_m6", 2.5, 2.5);
        JoueurDeTest citoyen = citoyen(s, "st_c6", 5.5, 5.5);
        try {
            medecin.diagnosticsRecus();
            citoyen.composantsRecus();
            StethoscopeService.forget(medecin.uuid());
            InteractionResult r = SoinsReservesGameTests.utiliser(medecin.joueur());
            List<DiagnosisPacket> recus = medecin.diagnosticsRecus();
            helper.assertTrue(r == InteractionResult.CONSUME || r == InteractionResult.SUCCESS, "le geste est pris : " + r);
            helper.assertTrue(recus.size() == 1 && recus.get(0).patient().equals(medecin.uuid()),
                    "sa propre fiche : " + recus.size());
            StethoscopeService.forget(citoyen.uuid());
            SoinsReservesGameTests.utiliser(citoyen.joueur());
            TranslatableContents l = ligne(citoyen.composantsRecus());
            helper.assertTrue(l != null && RESPIRE.equals(cleDe(l)), "citoyen sur lui-même : « respire »");
            helper.assertTrue(citoyen.diagnosticsRecus().isEmpty(), "aucune fiche pour le citoyen");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /** Un faux joueur (déployeur) au nom du médecin n'ausculte personne. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unDeployeurNAuscultePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "st_m7", 1.5, 1.5);
        JoueurDeTest patient = BlesseGameTests.joueur(s, "st_p7", 3.5, 2.5);
        FakePlayer faux = FakePlayerFactory.get(helper.getLevel(), new GameProfile(medecin.uuid(), "[Deployeur]"));
        ItemStack avant = faux.getMainHandItem();
        try {
            faux.setPos(helper.absoluteVec(new Vec3(1.5, 1, 2.5)));
            faux.setItemInHand(InteractionHand.MAIN_HAND, stethoscope());
            StethoscopeService.forget(faux.getUUID());
            SoinsReservesGameTests.regarder(faux, patient.joueur());
            InteractionResult r = faux.interactOn(patient.joueur(), InteractionHand.MAIN_HAND);
            helper.assertTrue(r == InteractionResult.FAIL, "déployeur sur un joueur : refusé (" + r + ")");
            medecin.diagnosticsRecus();
            StethoscopeService.forget(faux.getUUID());
            r = SoinsReservesGameTests.utiliser(faux);
            helper.assertTrue(r == InteractionResult.FAIL, "déployeur sur lui-même : refusé (" + r + ")");
            helper.assertTrue(medecin.diagnosticsRecus().isEmpty() && patient.diagnosticsRecus().isEmpty(),
                    "aucune fiche envoyée");
            helper.succeed();
        } finally {
            faux.setItemInHand(InteractionHand.MAIN_HAND, avant);
            s.ranger();
        }
    }
}
