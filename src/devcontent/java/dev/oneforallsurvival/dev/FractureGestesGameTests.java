package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.MedicalConfig;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.chat.Component;
import static dev.oneforallsurvival.dev.FractureGameTests.dossier;
import static dev.oneforallsurvival.dev.FractureGameTests.fracture;
import static dev.oneforallsurvival.dev.FractureGameTests.gene;
import static dev.oneforallsurvival.dev.FractureGameTests.poser;
import static dev.oneforallsurvival.dev.SaignementGestesGameTests.absent;
import static dev.oneforallsurvival.dev.SaignementGestesGameTests.choisir;
import static dev.oneforallsurvival.dev.SaignementGestesGameTests.enMain;
import static dev.oneforallsurvival.dev.SaignementGestesGameTests.ouvrir;
import static dev.oneforallsurvival.dev.SaignementGestesGameTests.soigner;

import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.bench.BenchKind;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'attelle et le plâtre (lot M4, tâche 5) : qui peut quoi, ce que chacun fait à la gêne, et qu'un geste refusé ne
 * consomme rien.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class FractureGestesGameTests {

    private static final String LOT = "medecin_fracture_gestes";
    private static final String SUITE = "medecin_fracture_gestes_suite";
    private static final float EPS = 1e-3f;
    private static final ResourceLocation SPLINT = new ResourceLocation("marbledsfirstaid", "splint");
    private static final ResourceLocation CAST = new ResourceLocation("oneforallsurvival", "medical_cast");

    private FractureGestesGameTests() {}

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

    private static JoueurDeTest citoyen(SoinsGameTests.Scene s, String nom, double x) {
        return SaignementGestesGameTests.joueur(s, nom, RoleBook.DEFAULT_ROLE_ID, x);
    }

    private static JoueurDeTest medecin(SoinsGameTests.Scene s, double x) {
        return SaignementGestesGameTests.joueur(s, "fg_med", RoleBook.DOCTOR_ROLE_ID, x);
    }

    /** L'attelle (deux usages) : neuve, ou entamée. */
    private static int usure(JoueurDeTest j) {
        return j.joueur().getMainHandItem().getDamageValue();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lAttelleAttenueLeMalus(GameTestHelper helper) {
        if (absent("marbledsfirstaid")) {
            helper.succeed();
            return;
        }
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = citoyen(s, "fg_att", 3.5);
            ServerPlayer p = j.joueur();
            poser(p, EnumPlayerPart.LEFT_LEG, 0);
            j.clesRecues();
            ouvrir(helper, j, j, SPLINT, 1);
            helper.assertTrue(choisir(j, j, EnumPlayerPart.LEFT_LEG, SPLINT), "partie pleine mais cassée : le soin part");
            SaignementGestesGameTests.finir(helper, j);
            Wound w = fracture(p, EnumPlayerPart.LEFT_LEG);
            helper.assertTrue(w != null && w.a() == FractureRules.SPLINTED, "attelée, toujours cassée : " + w);
            helper.assertTrue(Math.abs(gene(p, EnumPlayerPart.LEFT_LEG, "speed") + 0.15) < EPS, "gêne de moitié : "
                    + gene(p, EnumPlayerPart.LEFT_LEG, "speed"));
            helper.assertTrue(usure(j) == 1, "un usage : " + usure(j));
            helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.fracture.splinted"), "dit");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lAttelleEstOuverteATous(GameTestHelper helper) {
        if (absent("marbledsfirstaid")) {
            helper.succeed();
            return;
        }
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest soignant = citoyen(s, "fg_s", 2.5);
            JoueurDeTest patient = citoyen(s, "fg_p", 4.5);
            ServerPlayer p = patient.joueur();
            poser(p, EnumPlayerPart.RIGHT_ARM, FractureRules.OPEN);
            soigner(helper, soignant, patient, EnumPlayerPart.RIGHT_ARM, SPLINT);
            helper.assertTrue(fracture(p, EnumPlayerPart.RIGHT_ARM).a()
                    == (FractureRules.OPEN | FractureRules.SPLINTED), "même ouverte, elle s'immobilise");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lAttelleSurUnMembreIntactEstRefusee(GameTestHelper helper) {
        if (absent("marbledsfirstaid")) {
            helper.succeed();
            return;
        }
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = citoyen(s, "fg_intact", 3.5);
            ouvrir(helper, j, j, SPLINT, 1);
            j.clesRecues();
            helper.assertTrue(!choisir(j, j, EnumPlayerPart.LEFT_LEG, SPLINT), "refusé");
            helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.care.no_need") && usure(j) == 0,
                    "rien consommé");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Une fracture cachée ne change rien à ce que l'attelle accepte ; posée pour soigner, elle immobilise sans le dire. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lAttelleNeReveleRienDUneFractureCachee(GameTestHelper helper) {
        if (absent("marbledsfirstaid")) {
            helper.succeed();
            return;
        }
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = citoyen(s, "fg_secret", 3.5);
            ServerPlayer p = j.joueur();
            poser(p, EnumPlayerPart.LEFT_LEG, FractureRules.HIDDEN);
            ouvrir(helper, j, j, SPLINT, 1);
            helper.assertTrue(!choisir(j, j, EnumPlayerPart.LEFT_LEG, SPLINT), "pleine : refusée comme intacte");
            FirstAidBody.set(p, EnumPlayerPart.LEFT_LEG, 2f);
            j.clesRecues();
            soigner(helper, j, j, EnumPlayerPart.LEFT_LEG, SPLINT);
            helper.assertTrue(fracture(p, EnumPlayerPart.LEFT_LEG).a()
                    == (FractureRules.HIDDEN | FractureRules.SPLINTED), "immobilisée");
            helper.assertTrue(j.clesRecues().stream().noneMatch(c -> c.contains("fracture") || c.contains("splinted")),
                    "sans le dire");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lePlatreEstReserveAuMedecin(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = citoyen(s, "fg_cit", 3.5);
            ServerPlayer p = j.joueur();
            poser(p, EnumPlayerPart.LEFT_LEG, 0);
            TreatmentService.clear();
            SoinsReservesGameTests.enMain(p, SoinsReservesGameTests.pile(CAST, 2));
            j.soinsOuvertsRecus();
            SoinsReservesGameTests.utiliser(p);
            helper.assertTrue(j.soinsOuvertsRecus().isEmpty() && enMain(j) == 2
                    && fracture(p, EnumPlayerPart.LEFT_LEG).a() == 0, "refusé au citoyen");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = SUITE)
    public static void lePlatreLanceLaConsolidation(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest med = medecin(s, 2.5);
            JoueurDeTest patient = citoyen(s, "fg_p", 4.5);
            ServerPlayer p = patient.joueur();
            poser(p, EnumPlayerPart.LEFT_LEG, 0);
            patient.clesRecues();
            long avant = helper.getLevel().getServer().overworld().getGameTime();
            soigner(helper, med, patient, EnumPlayerPart.LEFT_LEG, CAST);
            Wound w = fracture(p, EnumPlayerPart.LEFT_LEG);
            helper.assertTrue(w.a() == (FractureRules.CAST | FractureRules.SPLINTED) && w.sinceGameTime() >= avant,
                    "plâtrée : " + w);
            helper.assertTrue(Math.abs(gene(p, EnumPlayerPart.LEFT_LEG, "speed") + 0.15) < EPS, "immobilisée");
            helper.assertTrue(enMain(med) == 1, "un plâtre consommé : " + enMain(med));
            // Le blessé lit combien de temps le plâtre demande : seul le médecin voit le compte ensuite.
            var dit = patient.composantsRecus().stream().map(Component::getContents)
                    .filter(c -> c instanceof TranslatableContents t
                            && t.getKey().equals("message.oneforallsurvival.fracture.cast"))
                    .map(c -> (TranslatableContents) c).findFirst();
            helper.assertTrue(dit.isPresent() && dit.get().getArgs().length == 2
                    && dit.get().getArgs()[1].equals(MedicalConfig.consolidationMinutes()), "dit avec la durée : " + dit);
            helper.assertTrue(dossier(p).stream().anyMatch(l -> l.textKey().endsWith("fracture.cast")
                    && l.author().equals(med.uuid())), "au dossier, signé : " + dossier(p));
            ouvrir(helper, med, patient, CAST, 2);
            med.clesRecues();
            helper.assertTrue(!choisir(med, patient, EnumPlayerPart.LEFT_LEG, CAST), "déjà plâtrée");
            helper.assertTrue(med.clesRecues().contains("message.oneforallsurvival.care.fracture_cast_already")
                    && enMain(med) == 2, "rien consommé");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = SUITE)
    public static void uneFractureCacheeOuOuverteRefuseLePlatre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest med = medecin(s, 2.5);
            JoueurDeTest patient = citoyen(s, "fg_p", 4.5);
            ServerPlayer p = patient.joueur();
            poser(p, EnumPlayerPart.LEFT_LEG, FractureRules.HIDDEN);
            poser(p, EnumPlayerPart.RIGHT_LEG, FractureRules.OPEN);
            med.clesRecues();
            ouvrir(helper, med, patient, CAST, 2);
            var cles = med.clesRecues();
            helper.assertTrue(cles.contains("message.oneforallsurvival.care.fracture_hidden")
                    && cles.contains("message.oneforallsurvival.care.fracture_open"), "dit à l'ouverture : " + cles);
            helper.assertTrue(!choisir(med, patient, EnumPlayerPart.LEFT_LEG, CAST), "cachée : refusée");
            ouvrir(helper, med, patient, CAST, 2);
            helper.assertTrue(!choisir(med, patient, EnumPlayerPart.RIGHT_LEG, CAST), "ouverte : refusée");
            helper.assertTrue(enMain(med) == 2 && fracture(p, EnumPlayerPart.LEFT_LEG).a() == FractureRules.HIDDEN
                    && fracture(p, EnumPlayerPart.RIGHT_LEG).a() == FractureRules.OPEN, "rien changé");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = SUITE)
    public static void unPlatreSurUnePartieIntacteEstRefuse(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest med = medecin(s, 2.5);
            JoueurDeTest patient = citoyen(s, "fg_p", 4.5);
            ouvrir(helper, med, patient, CAST, 2);
            med.clesRecues();
            helper.assertTrue(!choisir(med, patient, EnumPlayerPart.LEFT_ARM, CAST), "refusé");
            helper.assertTrue(med.clesRecues().contains("message.oneforallsurvival.care.fracture_none")
                    && enMain(med) == 2, "rien consommé");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Avec le pack, le plâtre se fabrique à la paillasse du médecin, plus à la table ni à l'établi d'ingénieur. */
    @GameTest(template = "test/plancher", batch = SUITE)
    public static void lePlatreSeFabriqueALaPaillasseDuMedecin(GameTestHelper helper) {
        if (!ModList.get().isLoaded("create") || !ModList.get().isLoaded("createaddition")) {
            helper.succeed();
            return;
        }
        BenchCatalog catalogue = BenchCatalog.current();
        helper.assertTrue(catalogue.recipes(BenchKind.DOCTOR).stream().anyMatch(r -> r.id().equals(CAST)),
                "au catalogue du médecin");
        helper.assertTrue(catalogue.recipes(BenchKind.ENGINEER).stream().noneMatch(r -> r.id().equals(CAST)),
                "pas chez l'ingénieur");
        helper.assertTrue(helper.getLevel().getServer().getRecipeManager().byKey(CAST).isEmpty(), "plus à la table");
        helper.succeed();
    }
}
