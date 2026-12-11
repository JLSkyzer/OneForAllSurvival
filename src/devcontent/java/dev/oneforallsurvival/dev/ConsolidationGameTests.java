package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.FractureGameTests.dossier;
import static dev.oneforallsurvival.dev.FractureGameTests.fracture;
import static dev.oneforallsurvival.dev.FractureGameTests.gene;
import static dev.oneforallsurvival.dev.FractureGameTests.poser;

import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.ConsolidationService;
import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.FractureService;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.lang.reflect.Field;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La consolidation d'un plâtre (lot M4, tâche 5), sur le temps du monde. Les durées sont raccourcies le temps de chaque
 * lot : trois minutes (bonus d'une minute) pour les bornes, une minute pour l'absence, qui attend vraiment ses tics.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class ConsolidationGameTests {

    private static final String LOT = "medecin_consolidation";
    private static final String ABSENCE = "medecin_consolidation_absence";
    private static final float EPS = 1e-3f;

    private ConsolidationGameTests() {}

    @SuppressWarnings("unchecked")
    private static void reglage(String champ, int valeur) {
        try {
            Field f = MedicalConfig.class.getDeclaredField(champ);
            f.setAccessible(true);
            ((ForgeConfigSpec.ConfigValue<Integer>) f.get(null)).set(valeur);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        reglage("CONSOLIDATION_MINUTES", 3);
        reglage("CORTICOID_BONUS_MINUTES", 1);
    }

    @BeforeBatch(batch = ABSENCE)
    public static void avantAbsence(ServerLevel level) {
        reglage("CONSOLIDATION_MINUTES", 1);
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        reglage("CONSOLIDATION_MINUTES", 60);
        reglage("CORTICOID_BONUS_MINUTES", 6);
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = ABSENCE)
    public static void apresAbsence(ServerLevel level) {
        reglage("CONSOLIDATION_MINUTES", 60);
        SoinsGameTests.apres(level);
    }

    private static long maintenant(GameTestHelper helper) {
        return helper.getLevel().getServer().overworld().getGameTime();
    }

    /** Un citoyen à la jambe gauche plâtrée par un médecin. */
    private static JoueurDeTest platre(GameTestHelper helper, SoinsGameTests.Scene s, String nom) {
        JoueurDeTest med = SaignementGestesGameTests.joueur(s, "co_med", RoleBook.DOCTOR_ROLE_ID, 2.5);
        JoueurDeTest patient = SaignementGestesGameTests.joueur(s, nom, RoleBook.DEFAULT_ROLE_ID, 4.5);
        poser(patient.joueur(), EnumPlayerPart.LEFT_LEG, 0);
        helper.assertTrue(FractureService.cast(patient.joueur(), EnumPlayerPart.LEFT_LEG, med.joueur())
                == FractureService.Bone.CAST, "plâtrée");
        return patient;
    }

    /** Cahier §8 : la consolidation finit et lève le malus, au tic près. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laConsolidationFinitEtLeveLeMalus(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest patient = platre(helper, s, "co_fin");
            ServerPlayer p = patient.joueur();
            long pose = fracture(p, EnumPlayerPart.LEFT_LEG).sinceGameTime();
            ConsolidationService.check(p, pose + 3 * 1200 - 1);
            helper.assertTrue(fracture(p, EnumPlayerPart.LEFT_LEG) != null, "pas avant l'heure");
            patient.clesRecues();
            ConsolidationService.check(p, pose + 3 * 1200);
            helper.assertTrue(fracture(p, EnumPlayerPart.LEFT_LEG) == null
                    && gene(p, EnumPlayerPart.LEFT_LEG, "speed") == 0
                    && !p.hasEffect(MedicalRegistry.FRACTURE.get()), "guérie : " + BodyWounds.get(p));
            helper.assertTrue(patient.clesRecues().contains("message.oneforallsurvival.fracture.healed"), "dit");
            helper.assertTrue(dossier(p).stream().anyMatch(l -> l.textKey().endsWith("fracture.healed")),
                    "au dossier : " + dossier(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Chaque dose de corticoïde ôte son temps ; au-delà de trois elle ne compte plus. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leCorticoideRaccourcit(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest patient = platre(helper, s, "co_cort");
            ServerPlayer p = patient.joueur();
            long pose = fracture(p, EnumPlayerPart.LEFT_LEG).sinceGameTime();
            helper.assertTrue(FractureService.corticoid(p) == 1, "une dose comptée");
            ConsolidationService.check(p, pose + 2 * 1200 - 1);
            helper.assertTrue(fracture(p, EnumPlayerPart.LEFT_LEG).b() == 1, "deux minutes au lieu de trois");
            ConsolidationService.check(p, pose + 2 * 1200);
            helper.assertTrue(fracture(p, EnumPlayerPart.LEFT_LEG) == null, "guérie une minute plus tôt");
            helper.assertTrue(FractureService.corticoid(p) == 0, "sans plâtre, rien");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** F7 : le plâtre avance sans le blessé ; à son retour, une minute de monde plus tard, il est consolidé. */
    @GameTest(template = "test/plancher", batch = ABSENCE, timeoutTicks = 1600)
    public static void laConsolidationAvanceHorsConnexion(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest patient = platre(helper, s, "co_loin");
        String nom = patient.joueur().getGameProfile().getName();
        long pose = maintenant(helper);
        patient.quitter();
        helper.runAfterDelay(1230, () -> {
            JoueurDeTest retour = JoueurDeTest.rejoindre(helper.getLevel(), nom,
                    helper.absoluteVec(new Vec3(4.5, 1, 3.5)), false, x -> {});
            try {
                ServerPlayer p = retour.joueur();
                helper.assertTrue(maintenant(helper) - pose >= 1200, "le temps du monde a couru");
                helper.assertTrue(fracture(p, EnumPlayerPart.LEFT_LEG) == null
                        && gene(p, EnumPlayerPart.LEFT_LEG, "speed") == 0, "consolidée au retour : " + BodyWounds.get(p));
            } finally {
                BodyWounds.clear(retour.joueur());
                retour.quitter();
                s.ranger();
            }
            helper.succeed();
        });
    }
}
