package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.FractureGameTests.dossier;
import static dev.oneforallsurvival.dev.FractureGameTests.fracture;
import static dev.oneforallsurvival.dev.FractureGameTests.poser;
import static dev.oneforallsurvival.dev.SaignementGestesGameTests.choisir;
import static dev.oneforallsurvival.dev.SaignementGestesGameTests.ouvrir;
import static dev.oneforallsurvival.dev.SaignementGestesGameTests.soigner;

import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.CapabilityExtendedHealthSystem;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.api.healing.ItemHealing;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le médecin n'est pas plafonné (Killian, 21/12/2026) : avec n'importe quel objet de soin, il ramène une partie au
 * maximum, ferme un saignement léger ou grave, retire une fracture par son plâtre ; un citoyen (bandage de fortune,
 * bandage de First Aid) reste plafonné à 50 % d'une partie et ne ferme toujours pas un saignement grave.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class MedecinSansPlafondGameTests {

    private static final String LOT = "medecin_sans_plafond";
    private static final float EPS = 1e-3f;
    private static final ResourceLocation BANDAGE = new ResourceLocation("firstaid", "bandage");
    private static final ResourceLocation MAKESHIFT = new ResourceLocation("oneforallsurvival", "makeshift_bandage");
    private static final ResourceLocation CAST = new ResourceLocation("oneforallsurvival", "medical_cast");

    private MedecinSansPlafondGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        TreatmentService.clear();
        SoinsGameTests.apres(level);
    }

    private static JoueurDeTest citoyen(SoinsGameTests.Scene s, String nom, double x) {
        return SaignementGestesGameTests.joueur(s, nom, RoleBook.DEFAULT_ROLE_ID, x);
    }

    private static JoueurDeTest medecin(SoinsGameTests.Scene s, String nom, double x) {
        return SaignementGestesGameTests.joueur(s, nom, RoleBook.DOCTOR_ROLE_ID, x);
    }

    private static float vie(JoueurDeTest j, EnumPlayerPart part) {
        return SoinsGameTests.vie(j, part);
    }

    private static boolean saigne(ServerPlayer p, EnumPlayerPart part) {
        return BodyWounds.of(p, part).stream().anyMatch(w -> w.kind().family() == WoundKind.Family.BLEEDING);
    }

    /** Un bandage de First Aid par un médecin : le bras passe de 0,5 à 4 (max) ; par un citoyen, il s'arrête à 2. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unMedecinRamenePartieAuMaximumUnCitoyenALaMoitie(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest patient = citoyen(s, "msp_p", 4.5);
            ServerPlayer p = patient.joueur();
            FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 0.5f);
            FirstAidBody.set(p, EnumPlayerPart.RIGHT_ARM, 0.5f);
            JoueurDeTest citoyen = citoyen(s, "msp_cit", 2.5);
            soigner(helper, citoyen, patient, EnumPlayerPart.RIGHT_ARM, BANDAGE);
            helper.assertTrue(Math.abs(vie(patient, EnumPlayerPart.RIGHT_ARM) - 2f) < EPS,
                    "citoyen : bras à 50 % (2) : " + vie(patient, EnumPlayerPart.RIGHT_ARM));
            ouvrir(helper, citoyen, patient, BANDAGE, 2);
            helper.assertTrue(!choisir(citoyen, patient, EnumPlayerPart.RIGHT_ARM, BANDAGE), "citoyen : plus rien à monter");
            citoyen.quitter();
            JoueurDeTest medecin = medecin(s, "msp_med", 2.5);
            soigner(helper, medecin, patient, EnumPlayerPart.LEFT_ARM, BANDAGE);
            helper.assertTrue(Math.abs(vie(patient, EnumPlayerPart.LEFT_ARM) - 4f) < EPS,
                    "médecin : bras au maximum (4) : " + vie(patient, EnumPlayerPart.LEFT_ARM));
            // Le médecin continue au-dessus de la moitié d'une partie que le citoyen ne dépasse pas.
            soigner(helper, medecin, patient, EnumPlayerPart.RIGHT_ARM, BANDAGE);
            helper.assertTrue(Math.abs(vie(patient, EnumPlayerPart.RIGHT_ARM) - 4f) < EPS,
                    "médecin : le bras du citoyen passe de 2 à 4 : " + vie(patient, EnumPlayerPart.RIGHT_ARM));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Le bandage de fortune : 2 points, un citoyen s'arrête à 2 sur 4 (bras à 0,5 : 2), le médecin monte à 2,5. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leBandageDeFortuneResteALaMoitieSaufPourUnMedecin(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest patient = citoyen(s, "msp_p", 4.5);
            ServerPlayer p = patient.joueur();
            FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 0.5f);
            FirstAidBody.set(p, EnumPlayerPart.RIGHT_ARM, 0.5f);
            JoueurDeTest citoyen = citoyen(s, "msp_cit", 2.5);
            soigner(helper, citoyen, patient, EnumPlayerPart.LEFT_ARM, MAKESHIFT);
            helper.assertTrue(Math.abs(vie(patient, EnumPlayerPart.LEFT_ARM) - 2f) < EPS,
                    "citoyen : 0,5 + 2 plafonné à 2 : " + vie(patient, EnumPlayerPart.LEFT_ARM));
            citoyen.quitter();
            JoueurDeTest medecin = medecin(s, "msp_med", 2.5);
            soigner(helper, medecin, patient, EnumPlayerPart.RIGHT_ARM, MAKESHIFT);
            helper.assertTrue(Math.abs(vie(patient, EnumPlayerPart.RIGHT_ARM) - 2.5f) < EPS,
                    "médecin : 0,5 + 2 = 2,5, sans plafond : " + vie(patient, EnumPlayerPart.RIGHT_ARM));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Les huit parties à 0,5 : le médecin, bandage après bandage, les remet toutes au maximum (tout vert). */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void unMedecinRemetToutesLesPartiesAuVert(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest patient = citoyen(s, "msp_p", 4.5);
            ServerPlayer p = patient.joueur();
            for (PartState part : FirstAidBody.parts(p)) {
                FirstAidBody.set(p, part.part(), 0.5f);
            }
            JoueurDeTest medecin = medecin(s, "msp_med", 2.5);
            for (PartState part : FirstAidBody.parts(p)) {
                for (int i = 0; i < 4 && vie(patient, part.part()) < part.max() - EPS; i++) {
                    soigner(helper, medecin, patient, part.part(), BANDAGE);
                }
            }
            for (PartState part : FirstAidBody.parts(p)) {
                helper.assertTrue(Math.abs(part.max() - vie(patient, part.part())) < EPS,
                        part.part() + " au vert : " + vie(patient, part.part()) + " / " + part.max());
            }
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Saignement léger et grave : un bandage de First Aid ferme les deux entre les mains d'un médecin, le grave jamais chez un citoyen. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unMedecinFermeUnSaignementLegerEtGraveAvecUnBandage(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest patient = citoyen(s, "msp_p", 4.5);
            ServerPlayer p = patient.joueur();
            FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 1f);
            SaignementGameTests.saigne(p, EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE);
            SaignementGameTests.saigne(p, EnumPlayerPart.RIGHT_ARM, WoundKind.BLEED_LIGHT);
            JoueurDeTest citoyen = citoyen(s, "msp_cit", 2.5);
            ouvrir(helper, citoyen, patient, BANDAGE, 2);
            helper.assertTrue(!choisir(citoyen, patient, EnumPlayerPart.LEFT_ARM, BANDAGE),
                    "citoyen : le bandage n'arrête pas un grave");
            helper.assertTrue(saigne(p, EnumPlayerPart.LEFT_ARM), "le saignement grave coule toujours");
            citoyen.quitter();
            JoueurDeTest medecin = medecin(s, "msp_med", 2.5);
            soigner(helper, medecin, patient, EnumPlayerPart.LEFT_ARM, BANDAGE);
            helper.assertTrue(!saigne(p, EnumPlayerPart.LEFT_ARM), "médecin : grave fermé : " + BodyWounds.get(p));
            helper.assertTrue(Math.abs(vie(patient, EnumPlayerPart.LEFT_ARM) - 4f) < EPS,
                    "et le bras remonte au maximum : " + vie(patient, EnumPlayerPart.LEFT_ARM));
            soigner(helper, medecin, patient, EnumPlayerPart.RIGHT_ARM, MAKESHIFT);
            helper.assertTrue(!saigne(p, EnumPlayerPart.RIGHT_ARM), "médecin : léger fermé : " + BodyWounds.get(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Le plâtre d'un médecin retire la fracture aussitôt (signé au dossier, le blessé est prévenu). */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lePlatreDUnMedecinRetireLaFracture(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest medecin = medecin(s, "msp_med", 2.5);
            JoueurDeTest patient = citoyen(s, "msp_p", 4.5);
            ServerPlayer p = patient.joueur();
            poser(p, EnumPlayerPart.LEFT_LEG, 0);
            patient.clesRecues();
            soigner(helper, medecin, patient, EnumPlayerPart.LEFT_LEG, CAST);
            helper.assertTrue(fracture(p, EnumPlayerPart.LEFT_LEG) == null, "fracture retirée : " + BodyWounds.get(p));
            helper.assertTrue(patient.clesRecues().contains("message.oneforallsurvival.fracture.healed"),
                    "le blessé est prévenu");
            helper.assertTrue(dossier(p).stream().anyMatch(l -> l.textKey().endsWith("fracture.cast")
                    && l.author().equals(medecin.uuid())), "plâtre signé du médecin : " + dossier(p));
            helper.assertTrue(dossier(p).stream().anyMatch(l -> l.textKey().endsWith("fracture.healed")),
                    "consolidation au dossier : " + dossier(p));
            helper.assertTrue(SaignementGestesGameTests.enMain(medecin) == 1, "un plâtre consommé");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Le médecin qui se bande avec l'écran de First Aid n'est pas arrêté à la moitié ; un citoyen l'est (50 %). */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unMedecinSeBandeAuDelaDeLaMoitie(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest doc = s.joueur("msp_self", RoleBook.DOCTOR_ROLE_ID, new Vec3(3.5, 1, 3.5));
            ServerPlayer p = doc.joueur();
            AbstractPlayerDamageModel model = p.getCapability(CapabilityExtendedHealthSystem.INSTANCE).orElseThrow(
                    () -> new IllegalStateException("pas de modèle First Aid"));
            ItemStack bandage = SoinsReservesGameTests.pile(BANDAGE, 1);
            ItemHealing objet = (ItemHealing) bandage.getItem();
            FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 1f);
            model.LEFT_ARM.activeHealer = objet.createNewHealer(bandage);
            for (int i = 0; i < 4 * 400 + 40; i++) {
                model.tick(p.level(), p);
                TreatmentService.enforceFirstAidCap(p);
            }
            float bras = FirstAidBody.part(p, EnumPlayerPart.LEFT_ARM).orElseThrow().current();
            helper.assertTrue(bras > 2f + EPS, "médecin : le pansement dépasse la moitié : " + bras);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }
}
