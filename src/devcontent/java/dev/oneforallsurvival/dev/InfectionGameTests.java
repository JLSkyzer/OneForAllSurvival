package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.SaignementGestesGameTests.choisir;
import static dev.oneforallsurvival.dev.SaignementGestesGameTests.joueur;
import static dev.oneforallsurvival.dev.SaignementGestesGameTests.ouvrir;
import static dev.oneforallsurvival.dev.SaignementGestesGameTests.soigner;

import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.InfectionRules;
import dev.oneforallsurvival.medical.InfectionService;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'infection des plaies (lot M4, tâche 6) : comment une plaie ouverte s'infecte, ce que font les stades, ce qu'un
 * antibiotique y peut, et qu'une infection ne tue jamais. Le serveur d'essai ne laisse rien au hasard
 * ({@link InfectionDEssai}) : chaque essai impose son jet puis le rend.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class InfectionGameTests {

    private static final String LOT = "medecin_infection";
    private static final String SUITE = "medecin_infection_suite";
    private static final float EPS = 1e-3f;
    private static final ResourceLocation MAKESHIFT = new ResourceLocation("oneforallsurvival", "makeshift_bandage");

    private InfectionGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        InfectionDEssai.jamais();
        TreatmentService.clear();
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = SUITE)
    public static void apresSuite(ServerLevel level) {
        InfectionDEssai.jamais();
        TreatmentService.clear();
        SoinsGameTests.apres(level);
    }

    // --- Aides -----------------------------------------------------------------------------------------------------

    private static long maintenant(ServerPlayer p) {
        return p.server.overworld().getGameTime();
    }

    static InfectionRules.State etat(ServerPlayer p, EnumPlayerPart part) {
        return InfectionService.find(p, part).map(w -> InfectionRules.State.decode(w.a(), w.b())).orElse(null);
    }

    static void poserStade(ServerPlayer p, EnumPlayerPart part, InfectionRules.Stage stade, int tics) {
        if (!InfectionService.infected(p, part)) {
            InfectionService.infect(p, part);
        }
        InfectionRules.State s = new InfectionRules.State(stade, tics, 0, 0);
        Wound w = InfectionService.find(p, part).orElseThrow();
        BodyWounds.replace(p, new Wound(part, WoundKind.INFECTION, w.sinceGameTime(), s.a(), s.b()));
    }

    static void tics(ServerPlayer p, int n) {
        for (int i = 0; i < n; i++) {
            InfectionService.tick(p, maintenant(p));
        }
    }

    private static List<String> dossier(ServerPlayer p) {
        return MedicalRecords.get(p.server).lines(p.getUUID()).stream().map(l -> l.textKey())
                .filter(k -> k.contains(".infection.")).map(k -> k.substring(k.lastIndexOf('.') + 1)).toList();
    }

    // --- Comment une plaie s'infecte -------------------------------------------------------------------------------

    /** Laissée sans soin, une plaie ouverte est contrôlée à chaque intervalle ; garrottée, elle ne coule plus. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unePlaieLaisseeSansSoinSInfecte(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "in_plaie", RoleBook.DEFAULT_ROLE_ID, 3.5);
            ServerPlayer p = j.joueur();
            long depart = maintenant(p);
            BodyWounds.add(p, Wound.of(EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_LIGHT, depart));
            BodyWounds.add(p, new Wound(EnumPlayerPart.RIGHT_ARM, WoundKind.BLEED_SEVERE, depart, 0, 2));
            long controle = MedicalConfig.infectionCheckSeconds() * 20L;
            InfectionService.useRolls(() -> 0.0);
            InfectionService.tick(p, depart);
            InfectionService.tick(p, depart + controle - 1);
            helper.assertTrue(!InfectionService.infected(p, EnumPlayerPart.LEFT_ARM), "pas avant le contrôle");
            InfectionService.useRolls(() -> 0.021);
            InfectionService.tick(p, depart + controle);
            helper.assertTrue(!InfectionService.infected(p, EnumPlayerPart.LEFT_ARM), "jet au-dessus de la chance");
            InfectionService.useRolls(() -> 0.019);
            j.clesRecues();
            InfectionService.tick(p, depart + 2 * controle);
            helper.assertTrue(InfectionService.infected(p, EnumPlayerPart.LEFT_ARM), "jet sous la chance");
            helper.assertTrue(!InfectionService.infected(p, EnumPlayerPart.RIGHT_ARM), "sous garrot : rien");
            helper.assertTrue(p.hasEffect(MedicalRegistry.INFECTED.get()), "l'icône Infecté");
            helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.infection.local"), "le blessé le sait");
            helper.assertTrue(dossier(p).equals(List.of("local")), "au dossier : " + dossier(p));
        } finally {
            InfectionDEssai.jamais();
            s.ranger();
        }
        helper.succeed();
    }

    // --- Une infection ne tue pas ----------------------------------------------------------------------------------

    /** Cahier §8 : dix minutes de stade grave sur trois parties, le plancher tient, ni mort ni à terre. */
    @GameTest(template = "test/plancher", batch = SUITE)
    public static void uneInfectionNeTuePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "in_grave", RoleBook.DEFAULT_ROLE_ID, 3.5);
            ServerPlayer p = j.joueur();
            for (EnumPlayerPart part : new EnumPlayerPart[] {EnumPlayerPart.LEFT_ARM, EnumPlayerPart.BODY,
                    EnumPlayerPart.RIGHT_LEG}) {
                poserStade(p, part, InfectionRules.Stage.SEVERE, 0);
            }
            float torse = BlesseGameTests.vie(p, EnumPlayerPart.BODY);
            tics(p, 200);
            helper.assertTrue(Math.abs(torse - BlesseGameTests.vie(p, EnumPlayerPart.BODY) - 1.5f) < EPS,
                    "une perte par infection et par intervalle : " + BlesseGameTests.corps(p));
            tics(p, 12000);
            p.doTick();
            helper.assertTrue(p.isAlive() && !DownedService.isDowned(p), "vivant et debout");
            helper.assertTrue(BlesseGameTests.vie(p, EnumPlayerPart.BODY) >= MedicalConfig.criticalLimbFloor() - EPS
                    && BlesseGameTests.vie(p, EnumPlayerPart.HEAD) >= MedicalConfig.criticalLimbFloor() - EPS,
                    "tête et torse au plancher : " + BlesseGameTests.corps(p));
            helper.assertTrue(p.getHealth() > 0f, "vie : " + p.getHealth());
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    // --- Les stades ------------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laFievreDonneFaimSansFaiblesse(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "in_fievre", RoleBook.DEFAULT_ROLE_ID, 3.5);
            ServerPlayer p = j.joueur();
            int local = MedicalConfig.infectionLocalMinutes() * 1200;
            poserStade(p, EnumPlayerPart.LEFT_LEG, InfectionRules.Stage.LOCAL, local - 2);
            tics(p, 1);
            helper.assertTrue(!p.hasEffect(MobEffects.WEAKNESS) && !p.hasEffect(MobEffects.HUNGER),
                    "pas de fièvre avant l'heure");
            j.clesRecues();
            tics(p, 1);
            helper.assertTrue(etat(p, EnumPlayerPart.LEFT_LEG).stage() == InfectionRules.Stage.FEVER,
                    "fièvre : " + etat(p, EnumPlayerPart.LEFT_LEG));
            MobEffectInstance faim = p.getEffect(MobEffects.HUNGER);
            helper.assertTrue(faim != null && faim.isAmbient() && !faim.isVisible(), "faim discrète : " + faim);
            helper.assertTrue(!p.hasEffect(MobEffects.WEAKNESS), "plus de faiblesse : " + p.getActiveEffects());
            helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.infection.fever"), "dit");
            helper.assertTrue(dossier(p).equals(List.of("local", "fever")), "au dossier : " + dossier(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Le stade grave : la faim seule, jamais la faiblesse (demande de Killian du 19/12). */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lInfectionGraveDonneFaimSansFaiblesse(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "in_grave_faim", RoleBook.DEFAULT_ROLE_ID, 3.5);
            ServerPlayer p = j.joueur();
            poserStade(p, EnumPlayerPart.LEFT_LEG, InfectionRules.Stage.SEVERE, 100);
            tics(p, 3);
            helper.assertTrue(etat(p, EnumPlayerPart.LEFT_LEG).stage() == InfectionRules.Stage.SEVERE, "stade grave");
            helper.assertTrue(p.hasEffect(MobEffects.HUNGER), "la faim reste : " + p.getActiveEffects());
            helper.assertTrue(!p.hasEffect(MobEffects.WEAKNESS), "aucune faiblesse : " + p.getActiveEffects());
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** La partie ne guérit plus : soin de vie refusé, et un soin qui arrête le sang n'en rend pas. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lInfectionLocaleEmpecheLeSoinDeVie(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest soignant = joueur(s, "in_cit", RoleBook.DEFAULT_ROLE_ID, 2.5);
            JoueurDeTest patient = joueur(s, "in_pat", RoleBook.DEFAULT_ROLE_ID, 4.5);
            ServerPlayer p = patient.joueur();
            FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 1f);
            InfectionService.infect(p, EnumPlayerPart.LEFT_ARM);
            ouvrir(helper, soignant, patient, MAKESHIFT, 3);
            soignant.clesRecues();
            helper.assertTrue(!choisir(soignant, patient, EnumPlayerPart.LEFT_ARM, MAKESHIFT), "refusé");
            List<String> cles = soignant.clesRecues();
            helper.assertTrue(cles.contains("message.oneforallsurvival.care.wound_unhealthy")
                    && !cles.contains("message.oneforallsurvival.care.infected"), "un autre citoyen : " + cles);
            ouvrir(helper, patient, patient, MAKESHIFT, 3);
            patient.clesRecues();
            helper.assertTrue(!choisir(patient, patient, EnumPlayerPart.LEFT_ARM, MAKESHIFT), "refusé sur soi");
            helper.assertTrue(patient.clesRecues().contains("message.oneforallsurvival.care.infected"), "sur soi, dit");

            BodyWounds.add(p, Wound.of(EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_LIGHT, maintenant(p)));
            soigner(helper, soignant, patient, EnumPlayerPart.LEFT_ARM, MAKESHIFT);
            helper.assertTrue(BodyWounds.of(p, EnumPlayerPart.LEFT_ARM).stream()
                    .noneMatch(w -> w.kind() == WoundKind.BLEED_LIGHT), "le sang s'arrête quand même");
            helper.assertTrue(Math.abs(BlesseGameTests.vie(p, EnumPlayerPart.LEFT_ARM) - 1f) < EPS,
                    "la vie n'a pas monté : " + BlesseGameTests.corps(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Trois doses espacées guérissent une infection locale ou fiévreuse ; le stade grave demande l'opération. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unAntibiotiqueNeGueritPasLeStadeGrave(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "in_dose", RoleBook.DEFAULT_ROLE_ID, 3.5);
            ServerPlayer p = j.joueur();
            poserStade(p, EnumPlayerPart.BODY, InfectionRules.Stage.SEVERE, 0);
            j.clesRecues();
            helper.assertTrue(InfectionService.dose(p) == 0, "rien au stade grave");
            helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.infection.surgery"), "opération");
            BodyWounds.clear(p);

            InfectionService.infect(p, EnumPlayerPart.RIGHT_ARM);
            int ecart = MedicalConfig.doseGapSeconds() * 20;
            helper.assertTrue(InfectionService.dose(p) == 1, "première dose");
            helper.assertTrue(InfectionService.dose(p) == 0, "trop tôt");
            tics(p, ecart);
            helper.assertTrue(InfectionService.dose(p) == 1 && etat(p, EnumPlayerPart.RIGHT_ARM).doses() == 2,
                    "deuxième dose");
            tics(p, ecart);
            j.clesRecues();
            helper.assertTrue(InfectionService.dose(p) == 1, "troisième dose");
            helper.assertTrue(BodyWounds.get(p).isEmpty() && !p.hasEffect(MedicalRegistry.INFECTED.get()),
                    "guérie : " + BodyWounds.get(p));
            helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.infection.healed"), "dit");
            helper.assertTrue(dossier(p).get(dossier(p).size() - 1).equals("healed"), "au dossier : " + dossier(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Parti, le blessé ne s'aggrave pas ; revenu, l'infection et son icône sont là. */
    @GameTest(template = "test/plancher", batch = SUITE, timeoutTicks = 200)
    public static void lInfectionNeProgresseQueConnecte(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = joueur(s, "in_loin", RoleBook.DEFAULT_ROLE_ID, 5.5);
        ServerPlayer p = j.joueur();
        String nom = p.getGameProfile().getName();
        InfectionService.infect(p, EnumPlayerPart.LEFT_FOOT);
        tics(p, 10);
        InfectionRules.State avant = etat(p, EnumPlayerPart.LEFT_FOOT);
        j.quitter();
        helper.runAfterDelay(80, () -> {
            JoueurDeTest retour = JoueurDeTest.rejoindre(helper.getLevel(), nom,
                    helper.absoluteVec(new Vec3(5.5, 1, 3.5)), false, x -> {});
            try {
                ServerPlayer r = retour.joueur();
                helper.assertTrue(avant.equals(etat(r, EnumPlayerPart.LEFT_FOOT)),
                        "figée : " + avant + " puis " + etat(r, EnumPlayerPart.LEFT_FOOT));
                helper.assertTrue(r.hasEffect(MedicalRegistry.INFECTED.get()), "l'icône au retour");
                tics(r, 1);
                helper.assertTrue(etat(r, EnumPlayerPart.LEFT_FOOT).ticks() == avant.ticks() + 1,
                        "elle repart d'où elle était : " + etat(r, EnumPlayerPart.LEFT_FOOT));
            } finally {
                BodyWounds.clear(retour.joueur());
                retour.quitter();
                s.ranger();
            }
            helper.succeed();
        });
    }

    /** Un témoin citoyen n'apprend rien d'une infection qui se déclare à côté de lui. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lInfectionSeVoitChezLeMedecinSeulement(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest temoin = joueur(s, "in_tem", RoleBook.DEFAULT_ROLE_ID, 2.5);
            JoueurDeTest patient = joueur(s, "in_voit", RoleBook.DEFAULT_ROLE_ID, 4.5);
            temoin.clesRecues();
            InfectionService.infect(patient.joueur(), EnumPlayerPart.HEAD);
            poserStade(patient.joueur(), EnumPlayerPart.HEAD, InfectionRules.Stage.FEVER, 0);
            tics(patient.joueur(), 1);
            helper.assertTrue(temoin.clesRecues().stream().noneMatch(k -> k.contains("infect")), "rien au témoin");
            helper.assertTrue(!temoin.joueur().hasEffect(MedicalRegistry.INFECTED.get()), "ni icône");
            helper.assertTrue(dossier(patient.joueur()).contains("local"), "le dossier, que lit le médecin");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }
}
