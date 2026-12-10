package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.BleedingRules;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.medical.WoundViews;
import dev.oneforallsurvival.medical.WoundsService;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.CapabilityExtendedHealthSystem;
import ichttt.mods.firstaid.api.damagesystem.AbstractPartHealer;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.api.healing.ItemHealing;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les gestes de l'hémorragie (lot M4, tâche 3) : ce qui arrête, ralentit ou garrotte un saignement, qui en a le droit, et
 * qu'un geste refusé ne consomme rien.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class SaignementGestesGameTests {

    private static final String LOT = "medecin_saignement_gestes";
    private static final String SUITE = "medecin_saignement_gestes_suite";
    private static final float EPS = 1e-3f;
    private static final ResourceLocation MAKESHIFT = new ResourceLocation("oneforallsurvival", "makeshift_bandage");
    private static final ResourceLocation PLASTER = new ResourceLocation("firstaid", "plaster");
    private static final ResourceLocation TOURNIQUET = new ResourceLocation("hospitals", "tourniquet");
    private static final ResourceLocation MEDKIT = new ResourceLocation("marbledsfirstaid", "medkit");
    private static final ResourceLocation KIT = new ResourceLocation("marbledsfirstaid", "first_aid_kit");

    private SaignementGestesGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        TreatmentService.clear();
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = SUITE)
    public static void apresSuite(ServerLevel level) {
        TreatmentService.clear();
        SoinsGameTests.apres(level);
    }

    // --- Aides -----------------------------------------------------------------------------------------------------

    private static JoueurDeTest joueur(SoinsGameTests.Scene s, String nom, String role, double x) {
        JoueurDeTest j = s.joueur(nom, role, new Vec3(x, 1, 3.5));
        BlesseGameTests.sansProtectionDEntree(j.joueur());
        BlesseGameTests.soigner(j.joueur());
        return j;
    }

    /** Le soignant prend {@code n} objets et ouvre le soin du patient (accroupi, tourné vers lui, ou sur soi). */
    private static void ouvrir(GameTestHelper helper, JoueurDeTest soignant, JoueurDeTest patient,
            ResourceLocation objet, int n) {
        TreatmentService.clear();
        ServerPlayer p = soignant.joueur();
        p.setShiftKeyDown(false);
        SoinsReservesGameTests.enMain(p, SoinsReservesGameTests.pile(objet, n));
        if (patient != soignant) {
            p.setShiftKeyDown(true);
            SoinsReservesGameTests.regarder(p, patient.joueur());
        }
        soignant.soinsOuvertsRecus();
        SoinsReservesGameTests.utiliser(p);
        var ouverts = soignant.soinsOuvertsRecus();
        helper.assertTrue(ouverts.size() == 1 && ouverts.get(0).patient().equals(patient.uuid()),
                "soin ouvert avec " + objet + " : " + ouverts);
    }

    private static boolean choisir(JoueurDeTest soignant, JoueurDeTest patient, EnumPlayerPart part,
            ResourceLocation objet) {
        return TreatmentService.choose(soignant.joueur(), patient.uuid(), part, InteractionHand.MAIN_HAND, objet);
    }

    /** Le soin choisi va à son terme (le serveur le tique ; ici, sans attendre). */
    private static void finir(GameTestHelper helper, JoueurDeTest soignant) {
        for (int i = 0; i < 1300 && TreatmentService.running(soignant.uuid()).isPresent(); i++) {
            TreatmentService.onServerTick(new net.minecraftforge.event.TickEvent.ServerTickEvent(
                    net.minecraftforge.event.TickEvent.Phase.END, () -> true,
                    helper.getLevel().getServer()));
        }
        helper.assertTrue(TreatmentService.running(soignant.uuid()).isEmpty(), "soin fini");
    }

    private static void soigner(GameTestHelper helper, JoueurDeTest soignant, JoueurDeTest patient,
            EnumPlayerPart part, ResourceLocation objet) {
        ouvrir(helper, soignant, patient, objet, 2);
        helper.assertTrue(choisir(soignant, patient, part, objet), objet + " sur " + part + " : le soin part");
        finir(helper, soignant);
    }

    private static Wound saignement(ServerPlayer p, EnumPlayerPart part) {
        return BodyWounds.of(p, part).stream().filter(w -> w.kind().family() == WoundKind.Family.BLEEDING).findFirst()
                .orElse(null);
    }

    private static int enMain(JoueurDeTest j) {
        return j.joueur().getMainHandItem().getCount();
    }

    private static float vie(JoueurDeTest j, EnumPlayerPart part) {
        return SoinsGameTests.vie(j, part);
    }

    private static boolean garrot(ServerPlayer p, EnumPlayerPart part) {
        Wound w = saignement(p, part);
        return w != null && (w.b() & BleedingRules.TOURNIQUET) != 0;
    }

    private static boolean absent(String... mods) {
        for (String mod : mods) {
            if (!ModList.get().isLoaded(mod)) {
                return true;
            }
        }
        return false;
    }

    // --- Les gestes ------------------------------------------------------------------------------------------------

    /** Cahier §8 : un saignement léger s'arrête au pansement. La partie est pleine : le bandage sert quand même. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leBandageDeFortuneArreteUnSaignementLeger(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "gs_fort", RoleBook.DEFAULT_ROLE_ID, 3.5);
            ServerPlayer p = j.joueur();
            SaignementGameTests.saigne(p, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_LIGHT);
            WoundsService.onChangedDimension(new PlayerEvent.PlayerChangedDimensionEvent(p, p.level().dimension(),
                    p.level().dimension()));
            helper.assertTrue(p.hasEffect(MedicalRegistry.BLEEDING.get()), "l'icône Saignement");
            soigner(helper, j, j, EnumPlayerPart.LEFT_ARM, MAKESHIFT);
            helper.assertTrue(saignement(p, EnumPlayerPart.LEFT_ARM) == null, "arrêté : " + BodyWounds.get(p));
            helper.assertTrue(enMain(j) == 1, "un bandage consommé : " + enMain(j));
            helper.assertTrue(!p.hasEffect(MedicalRegistry.BLEEDING.get()), "l'icône part");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCitoyenArreteLeSaignementLegerDUnAutre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest soignant = joueur(s, "gs_s", RoleBook.DEFAULT_ROLE_ID, 2.5);
            JoueurDeTest patient = joueur(s, "gs_p", RoleBook.DEFAULT_ROLE_ID, 4.5);
            SaignementGameTests.saigne(patient.joueur(), EnumPlayerPart.HEAD, WoundKind.BLEED_LIGHT);
            patient.clesRecues();
            soigner(helper, soignant, patient, EnumPlayerPart.HEAD, PLASTER);
            helper.assertTrue(saignement(patient.joueur(), EnumPlayerPart.HEAD) == null,
                    "arrêté : " + BodyWounds.get(patient.joueur()));
            helper.assertTrue(enMain(soignant) == 1, "un pansement consommé");
            helper.assertTrue(patient.clesRecues().contains("message.oneforallsurvival.bleeding.stopped"),
                    "le patient l'apprend");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unPremierSecoursNArretePasUnSaignementGrave(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest soignant = joueur(s, "gs_s", RoleBook.DEFAULT_ROLE_ID, 2.5);
            JoueurDeTest patient = joueur(s, "gs_p", RoleBook.DEFAULT_ROLE_ID, 4.5);
            ServerPlayer p = patient.joueur();
            FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 1f);
            SaignementGameTests.saigne(p, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE);
            for (ResourceLocation objet : new ResourceLocation[] {MAKESHIFT, PLASTER}) {
                soignant.clesRecues();
                ouvrir(helper, soignant, patient, objet, 2);
                helper.assertTrue(soignant.clesRecues().contains("message.oneforallsurvival.care.severe_bleeding"),
                        "dit à l'ouverture, avec " + objet);
                helper.assertTrue(!choisir(soignant, patient, EnumPlayerPart.LEFT_ARM, objet), "refusé : " + objet);
                helper.assertTrue(enMain(soignant) == 2 && Math.abs(vie(patient, EnumPlayerPart.LEFT_ARM) - 1f) < EPS
                        && saignement(p, EnumPlayerPart.LEFT_ARM) != null, "rien consommé, rien soigné : " + objet);
            }
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leGarrotArreteUnSaignementGraveDeMembre(GameTestHelper helper) {
        if (absent("hospitals")) {
            helper.succeed();
            return;
        }
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "gs_gar", RoleBook.DEFAULT_ROLE_ID, 3.5);
            ServerPlayer p = j.joueur();
            var vitesse = p.getAttribute(Attributes.MOVEMENT_SPEED);
            double avant = vitesse.getValue();
            SaignementGameTests.saigne(p, EnumPlayerPart.LEFT_LEG, WoundKind.BLEED_SEVERE);
            soigner(helper, j, j, EnumPlayerPart.LEFT_LEG, TOURNIQUET);
            helper.assertTrue(garrot(p, EnumPlayerPart.LEFT_LEG), "garrot posé : " + BodyWounds.get(p));
            helper.assertTrue(enMain(j) == 1, "un garrot consommé : " + enMain(j));
            helper.assertTrue(p.hasEffect(MedicalRegistry.TOURNIQUET.get())
                    && !p.hasEffect(MedicalRegistry.BLEEDING.get()), "icône Garrot seule : " + p.getActiveEffects());
            helper.assertTrue(vitesse.getModifier(WoundViews.modifierId(EnumPlayerPart.LEFT_LEG, "speed")) != null
                    && Math.abs(vitesse.getValue() - avant * 0.7) < 1e-4, "marche 30 % plus lente : " + avant + " → "
                    + vitesse.getValue());
            float jambe = vie(j, EnumPlayerPart.LEFT_LEG);
            SaignementGameTests.tics(p, 2000);
            helper.assertTrue(Math.abs(vie(j, EnumPlayerPart.LEFT_LEG) - jambe) < EPS, "plus de perte");
            p.removeAllEffects();
            helper.assertTrue(p.hasEffect(MedicalRegistry.TOURNIQUET.get()), "ni lait ni commande ne l'ôtent");

            // Le bras : minage plus lent.
            float minage = p.getDigSpeed(Blocks.STONE.defaultBlockState(), null);
            SaignementGameTests.saigne(p, EnumPlayerPart.RIGHT_ARM, WoundKind.BLEED_SEVERE);
            soigner(helper, j, j, EnumPlayerPart.RIGHT_ARM, TOURNIQUET);
            float gene = p.getDigSpeed(Blocks.STONE.defaultBlockState(), null);
            helper.assertTrue(Math.abs(gene - minage * 0.5f) < EPS, "minage divisé par deux : " + minage + " → " + gene);
            WoundsService.cure(p, w -> true);
            helper.assertTrue(!p.hasEffect(MedicalRegistry.TOURNIQUET.get())
                    && Math.abs(vitesse.getValue() - avant) < 1e-6, "la commande de l'équipe rend tout");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leGarrotSurLaTeteOuLeTorseEstRefuse(GameTestHelper helper) {
        if (absent("hospitals")) {
            helper.succeed();
            return;
        }
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "gs_tete", RoleBook.DEFAULT_ROLE_ID, 3.5);
            ServerPlayer p = j.joueur();
            SaignementGameTests.saigne(p, EnumPlayerPart.HEAD, WoundKind.BLEED_LIGHT);
            SaignementGameTests.saigne(p, EnumPlayerPart.BODY, WoundKind.BLEED_INTERNAL);
            for (EnumPlayerPart part : new EnumPlayerPart[] {EnumPlayerPart.HEAD, EnumPlayerPart.BODY}) {
                ouvrir(helper, j, j, TOURNIQUET, 2);
                j.clesRecues();
                helper.assertTrue(!choisir(j, j, part, TOURNIQUET), "refusé sur " + part);
                helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.care.tourniquet_limb"),
                        "et dit pourquoi");
                helper.assertTrue(enMain(j) == 2 && !garrot(p, part), "rien consommé");
            }
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unSoinDeMedecinArreteToutEtRetireLeGarrot(GameTestHelper helper) {
        if (absent("hospitals", "marbledsfirstaid")) {
            helper.succeed();
            return;
        }
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest medecin = joueur(s, "gs_med", RoleBook.DOCTOR_ROLE_ID, 2.5);
            JoueurDeTest patient = joueur(s, "gs_p", RoleBook.DEFAULT_ROLE_ID, 4.5);
            ServerPlayer p = patient.joueur();
            SaignementGameTests.saigne(p, EnumPlayerPart.LEFT_LEG, WoundKind.BLEED_SEVERE);
            soigner(helper, medecin, patient, EnumPlayerPart.LEFT_LEG, TOURNIQUET);
            helper.assertTrue(garrot(p, EnumPlayerPart.LEFT_LEG), "garrot : " + BodyWounds.get(p));
            soigner(helper, medecin, patient, EnumPlayerPart.LEFT_LEG, MEDKIT);
            helper.assertTrue(saignement(p, EnumPlayerPart.LEFT_LEG) == null
                    && !p.hasEffect(MedicalRegistry.TOURNIQUET.get())
                    && p.getAttribute(Attributes.MOVEMENT_SPEED)
                            .getModifier(WoundViews.modifierId(EnumPlayerPart.LEFT_LEG, "speed")) == null,
                    "garrot et gêne retirés : " + BodyWounds.get(p) + " " + p.getActiveEffects());
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** La trousse de premiers secours n'arrête un saignement grave qu'entre les mains d'un médecin. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laTrousseNArreteUnGraveQuEntreLesMainsDUnMedecin(GameTestHelper helper) {
        if (absent("marbledsfirstaid")) {
            helper.succeed();
            return;
        }
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest citoyen = joueur(s, "gs_cit", RoleBook.DEFAULT_ROLE_ID, 2.5);
            JoueurDeTest patient = joueur(s, "gs_p", RoleBook.DEFAULT_ROLE_ID, 4.5);
            ServerPlayer p = patient.joueur();
            SaignementGameTests.saigne(p, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE);
            ouvrir(helper, citoyen, patient, KIT, 1);
            helper.assertTrue(!choisir(citoyen, patient, EnumPlayerPart.LEFT_ARM, KIT), "citoyen : refusé");
            citoyen.quitter();
            JoueurDeTest medecin = joueur(s, "gs_med", RoleBook.DOCTOR_ROLE_ID, 2.5);
            soigner(helper, medecin, patient, EnumPlayerPart.LEFT_ARM, KIT);
            helper.assertTrue(saignement(p, EnumPlayerPart.LEFT_ARM) == null, "médecin : arrêté " + BodyWounds.get(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = SUITE)
    public static void lHemorragieInterneEstSeulementRalentie(GameTestHelper helper) {
        if (absent("marbledsfirstaid")) {
            helper.succeed();
            return;
        }
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest medecin = joueur(s, "gs_med", RoleBook.DOCTOR_ROLE_ID, 2.5);
            JoueurDeTest patient = joueur(s, "gs_p", RoleBook.DEFAULT_ROLE_ID, 4.5);
            ServerPlayer p = patient.joueur();
            SaignementGameTests.saigne(p, EnumPlayerPart.BODY, WoundKind.BLEED_INTERNAL);
            soigner(helper, medecin, patient, EnumPlayerPart.BODY, MEDKIT);
            Wound w = saignement(p, EnumPlayerPart.BODY);
            helper.assertTrue(w != null && (w.b() & BleedingRules.SLOWED) != 0, "ralentie : " + BodyWounds.get(p));
            BlesseGameTests.soigner(p);
            // Le compteur reprend où il en est : 360 tics d'intervalle au lieu de 120.
            SaignementGameTests.tics(p, 359 - w.a());
            helper.assertTrue(Math.abs(vie(patient, EnumPlayerPart.BODY) - 6f) < EPS, "rien avant 18 s");
            SaignementGameTests.tics(p, 1);
            helper.assertTrue(Math.abs(vie(patient, EnumPlayerPart.BODY) - 5.5f) < EPS, "0,5 à 18 s : "
                    + vie(patient, EnumPlayerPart.BODY));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Le soin médical reste au médecin (lot M1), saignement ou pas. */
    @GameTest(template = "test/plancher", batch = SUITE)
    public static void unSoinMedicalResteReserve(GameTestHelper helper) {
        if (absent("marbledsfirstaid")) {
            helper.succeed();
            return;
        }
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "gs_res", RoleBook.DEFAULT_ROLE_ID, 3.5);
            ServerPlayer p = j.joueur();
            SaignementGameTests.saigne(p, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE);
            TreatmentService.clear();
            SoinsReservesGameTests.enMain(p, SoinsReservesGameTests.pile(MEDKIT, 1));
            j.soinsOuvertsRecus();
            SoinsReservesGameTests.utiliser(p);
            helper.assertTrue(j.soinsOuvertsRecus().isEmpty() && saignement(p, EnumPlayerPart.LEFT_ARM) != null
                    && enMain(j) == 1, "refusé au citoyen : " + BodyWounds.get(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * Le pansement posé par l'écran de First Aid, dernier exemplaire compris (la pile en main est alors vide) : il arrête
     * un saignement léger ; sur un grave il est retiré et rendu ; le plafond des premiers secours tient.
     */
    @GameTest(template = "test/plancher", batch = SUITE)
    public static void lePansementDeLEcranDeFirstAidTraiteAussi(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "gs_ecran", RoleBook.DEFAULT_ROLE_ID, 3.5);
            ServerPlayer p = j.joueur();
            AbstractPlayerDamageModel model = p.getCapability(CapabilityExtendedHealthSystem.INSTANCE)
                    .orElseThrow(IllegalStateException::new);
            FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 1f);
            FirstAidBody.set(p, EnumPlayerPart.RIGHT_ARM, 1f);
            SaignementGameTests.saigne(p, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_LIGHT);
            SaignementGameTests.saigne(p, EnumPlayerPart.RIGHT_ARM, WoundKind.BLEED_SEVERE);
            p.getInventory().clearContent();
            model.LEFT_ARM.activeHealer = poser(p);
            TreatmentService.enforceFirstAidCap(p);
            helper.assertTrue(saignement(p, EnumPlayerPart.LEFT_ARM) == null, "léger arrêté : " + BodyWounds.get(p));
            for (int i = 0; i < 4 * 400 + 40; i++) {
                model.tick(p.level(), p);
                TreatmentService.enforceFirstAidCap(p);
            }
            helper.assertTrue(vie(j, EnumPlayerPart.LEFT_ARM) <= 3f + EPS, "plafond tenu : "
                    + vie(j, EnumPlayerPart.LEFT_ARM));
            p.getInventory().clearContent();
            model.RIGHT_ARM.activeHealer = poser(p);
            TreatmentService.enforceFirstAidCap(p);
            helper.assertTrue(model.RIGHT_ARM.activeHealer == null && saignement(p, EnumPlayerPart.RIGHT_ARM) != null,
                    "grave : pansement retiré, saignement toujours là");
            helper.assertTrue(p.getInventory().countItem(SoinsReservesGameTests.pile(
                    new ResourceLocation("firstaid", "bandage"), 1).getItem()) == 1, "le bandage est rendu");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Ce que fait le paquet de l'écran de First Aid : le pansement garde la pile en main, qui perd un exemplaire. */
    private static AbstractPartHealer poser(ServerPlayer p) {
        SoinsReservesGameTests.enMain(p, SoinsReservesGameTests.pile(new ResourceLocation("firstaid", "bandage"), 1));
        ItemStack enMain = p.getMainHandItem();
        var healer = ((ItemHealing) enMain.getItem()).createNewHealer(enMain);
        enMain.shrink(1);
        return healer;
    }
}
