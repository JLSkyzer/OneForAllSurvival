package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.FractureService;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.medical.WoundViews;
import dev.oneforallsurvival.medical.WoundsService;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordLine;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les fractures (lot M4, tâche 4) : ce qui casse un membre, la gêne qui reste même membre soigné, la fracture ouverte et
 * la fracture cachée. Les coups précis passent par les coupures d'essai {@code test_cut_<partie>}.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class FractureGameTests {

    private static final String LOT = "medecin_fracture";
    private static final String SUITE = "medecin_fracture_suite";
    private static final float EPS = 1e-3f;

    private FractureGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        FractureService.useRolls(null);
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = SUITE)
    public static void apresSuite(ServerLevel level) {
        FractureService.useRolls(null);
        SoinsGameTests.apres(level);
    }

    // --- Aides -----------------------------------------------------------------------------------------------------

    /** Impose les jets : « ouverte » puis « cachée », pour chaque partie. */
    static void jets(double ouverte, double cachee) {
        boolean[] second = {false};
        FractureService.useRolls(() -> {
            second[0] = !second[0];
            return second[0] ? ouverte : cachee;
        });
    }

    /** Une fracture fermée et connue pour chaque jet. */
    static void jetsSimples() {
        jets(0.99, 0.99);
    }

    static Wound fracture(ServerPlayer p, EnumPlayerPart part) {
        return FractureService.find(p, part).orElse(null);
    }

    static List<Wound> fractures(ServerPlayer p) {
        return BodyWounds.get(p).stream().filter(w -> w.kind() == WoundKind.FRACTURE).toList();
    }

    /** La gêne posée sur cette partie ({@code speed} ou {@code attack}), 0 sans modificateur. */
    static double gene(ServerPlayer p, EnumPlayerPart part, String quoi) {
        var attribut = p.getAttribute(quoi.equals("speed") ? Attributes.MOVEMENT_SPEED : Attributes.ATTACK_SPEED);
        AttributeModifier m = attribut.getModifier(WoundViews.modifierId(part, quoi));
        return m == null ? 0 : m.getAmount();
    }

    static float minage(ServerPlayer p) {
        return p.getDigSpeed(Blocks.STONE.defaultBlockState(), null);
    }

    static JoueurDeTest joueur(SoinsGameTests.Scene s, String nom, double x) {
        JoueurDeTest j = SaignementGestesGameTests.joueur(s, nom, RoleBook.DEFAULT_ROLE_ID, x);
        jetsSimples();
        return j;
    }

    static void poser(ServerPlayer p, EnumPlayerPart part, int drapeaux) {
        BodyWounds.add(p, new Wound(part, WoundKind.FRACTURE, p.server.overworld().getGameTime(), drapeaux, 0));
        rafraichir(p);
    }

    static void rafraichir(ServerPlayer p) {
        WoundsService.onChangedDimension(new PlayerEvent.PlayerChangedDimensionEvent(p, p.level().dimension(),
                p.level().dimension()));
    }

    static List<RecordLine> dossier(ServerPlayer p) {
        return MedicalRecords.get(p.server).lines(p.getUUID()).stream()
                .filter(l -> l.textKey().contains(".fracture.")).toList();
    }

    // --- Ce qui casse ----------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneChuteDeHauteurFracture(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "fr_chute", 3.5);
            ServerPlayer p = j.joueur();
            j.clesRecues();
            p.invulnerableTime = 0;
            helper.assertTrue(p.hurt(p.damageSources().fall(), 9f), "la chute porte");
            List<Wound> cassees = fractures(p);
            helper.assertTrue(!cassees.isEmpty() && cassees.stream().allMatch(w -> w.part() != EnumPlayerPart.HEAD
                    && w.part() != EnumPlayerPart.BODY && w.part() != EnumPlayerPart.LEFT_ARM
                    && w.part() != EnumPlayerPart.RIGHT_ARM), "jambes ou pieds seulement : " + cassees);
            helper.assertTrue(gene(p, cassees.get(0).part(), "speed") == 0, "la marche n'est plus gênée (19/12)");
            helper.assertTrue(p.hasEffect(MedicalRegistry.FRACTURE.get()), "l'icône Fracture");
            helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.fracture.begin"), "le blessé le sait");
            helper.assertTrue(dossier(p).size() == cassees.size(), "au dossier : " + dossier(p));
        } finally {
            FractureService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unePetiteChuteNeFracturePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "fr_petite", 3.5);
            ServerPlayer p = j.joueur();
            p.invulnerableTime = 0;
            helper.assertTrue(p.hurt(p.damageSources().fall(), 1f), "la chute porte");
            helper.assertTrue(fractures(p).isEmpty(), "rien de cassé : " + fractures(p));
        } finally {
            FractureService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCoupViolentSurUnMembreFracture(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "fr_coup", 3.5);
            ServerPlayer p = j.joueur();
            float avant = minage(p);
            SaignementGameTests.couper(helper, p, EnumPlayerPart.LEFT_ARM, 3.9f);
            helper.assertTrue(fractures(p).isEmpty(), "sous le seuil : " + fractures(p));
            BodyWounds.clear(p);
            BlesseGameTests.soigner(p);
            SaignementGameTests.couper(helper, p, EnumPlayerPart.LEFT_ARM, 4f);
            helper.assertTrue(fracture(p, EnumPlayerPart.LEFT_ARM) != null && fractures(p).size() == 1,
                    "le bras casse : " + fractures(p));
            helper.assertTrue(Math.abs(minage(p) - avant) < EPS, "minage inchangé : " + avant + " → " + minage(p));
            helper.assertTrue(gene(p, EnumPlayerPart.LEFT_ARM, "attack") == 0, "attaque inchangée");
            helper.assertTrue(p.hasEffect(MedicalRegistry.FRACTURE.get()), "l'icône Fracture reste");
        } finally {
            FractureService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laTeteEtLeTorseNeSeFracturentPas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "fr_tronc", 3.5);
            ServerPlayer p = j.joueur();
            j.clesRecues();
            SaignementGameTests.couper(helper, p, EnumPlayerPart.HEAD, 4f);
            SaignementGameTests.couper(helper, p, EnumPlayerPart.BODY, 5.9f);
            helper.assertTrue(fractures(p).isEmpty(), "rien de cassé : " + fractures(p));
            var cles = j.clesRecues();
            helper.assertTrue(cles.stream().noneMatch(c -> c.contains(".fracture.")), "rien d'annoncé : " + cles);
        } finally {
            FractureService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    /** La fracture reste (icône, dossier) jusqu'à la consolidation, partie soignée, lait ou pas ; elle ne gêne plus rien. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unePartieSoigneeGardeSaFracture(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "fr_soin", 3.5);
            ServerPlayer p = j.joueur();
            SaignementGameTests.couper(helper, p, EnumPlayerPart.LEFT_LEG, 4f);
            BlesseGameTests.soigner(p);
            rafraichir(p);
            helper.assertTrue(gene(p, EnumPlayerPart.LEFT_LEG, "speed") == 0 && fracture(p, EnumPlayerPart.LEFT_LEG) != null,
                    "toujours cassée, jamais gênée");
            p.curePotionEffects(new ItemStack(Items.MILK_BUCKET));
            p.removeAllEffects();
            rafraichir(p);
            helper.assertTrue(fracture(p, EnumPlayerPart.LEFT_LEG) != null
                    && p.hasEffect(MedicalRegistry.FRACTURE.get())
                    && gene(p, EnumPlayerPart.LEFT_LEG, "speed") == 0, "le lait n'enlève rien");
            WoundsService.cure(p, w -> true);
            helper.assertTrue(gene(p, EnumPlayerPart.LEFT_LEG, "speed") == 0
                    && !p.hasEffect(MedicalRegistry.FRACTURE.get())
                    && !p.hasEffect(MedicalRegistry.LIMB_STRAIN.get()), "la commande de l'équipe rend tout");
        } finally {
            FractureService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneFractureOuverteRemplaceUneFermeeEtSeVoit(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "fr_ouverte", 3.5);
            ServerPlayer p = j.joueur();
            SaignementGameTests.couper(helper, p, EnumPlayerPart.RIGHT_LEG, 4f);
            helper.assertTrue((fracture(p, EnumPlayerPart.RIGHT_LEG).a() & FractureRules.OPEN) == 0, "fermée d'abord");
            BlesseGameTests.soigner(p);
            j.clesRecues();
            jets(0.0, 0.0);
            SaignementGameTests.couper(helper, p, EnumPlayerPart.RIGHT_LEG, 4f);
            int drapeaux = fracture(p, EnumPlayerPart.RIGHT_LEG).a();
            helper.assertTrue(drapeaux == FractureRules.OPEN, "ouverte, jamais cachée : " + drapeaux);
            helper.assertTrue(p.hasEffect(MedicalRegistry.FRACTURE.get())
                    && j.clesRecues().contains("message.oneforallsurvival.fracture.open"), "elle se voit");
        } finally {
            FractureService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneFractureCacheeNeSeVoitPas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "fr_cachee", 2.5);
            JoueurDeTest temoin = joueur(s, "fr_temoin", 4.5);
            ServerPlayer p = j.joueur();
            jets(0.99, 0.0);
            float avant = minage(p);
            j.clesRecues();
            temoin.clesRecues();
            SaignementGameTests.couper(helper, p, EnumPlayerPart.LEFT_ARM, 4f);
            Wound w = fracture(p, EnumPlayerPart.LEFT_ARM);
            helper.assertTrue(w != null && w.a() == FractureRules.HIDDEN, "cachée : " + w);
            helper.assertTrue(!p.hasEffect(MedicalRegistry.FRACTURE.get()), "aucune icône Fracture");
            helper.assertTrue(!p.hasEffect(MedicalRegistry.LIMB_STRAIN.get())
                    && Math.abs(minage(p) - avant) < EPS, "et le bras n'est gêné en rien");
            var cles = j.clesRecues();
            helper.assertTrue(cles.contains("message.oneforallsurvival.fracture.pain")
                    && !cles.contains("message.oneforallsurvival.fracture.begin"), "une douleur, sans nom : " + cles);
            helper.assertTrue(temoin.clesRecues().stream().noneMatch(c -> c.contains("fracture")),
                    "le témoin n'apprend rien");
            helper.assertTrue(dossier(p).isEmpty(), "rien au dossier : " + dossier(p));
        } finally {
            FractureService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    /** Tous les membres cassés : le blessé marche, mine et frappe comme avant (plus aucune gêne par défaut). */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leMalusEstJouable(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "fr_tout", 3.5);
            ServerPlayer p = j.joueur();
            var vitesse = p.getAttribute(Attributes.MOVEMENT_SPEED);
            double marche = vitesse.getValue();
            double frappe = p.getAttribute(Attributes.ATTACK_SPEED).getValue();
            float creuse = minage(p);
            for (EnumPlayerPart part : EnumPlayerPart.VALUES) {
                if (FractureRules.isLimb(part)) {
                    poser(p, part, 0);
                }
            }
            double part = vitesse.getValue() / marche;
            helper.assertTrue(Math.abs(part - 1.0) < 1e-6, "marche inchangée : " + part);
            double coups = p.getAttribute(Attributes.ATTACK_SPEED).getValue() / frappe;
            helper.assertTrue(Math.abs(coups - 1.0) < 1e-6, "attaque inchangée : " + coups);
            helper.assertTrue(Math.abs(minage(p) / creuse - 1f) < 1e-4, "minage inchangé : " + minage(p) / creuse);
            helper.assertTrue(p.hasEffect(MedicalRegistry.FRACTURE.get()), "mais l'icône Fracture est là");
        } finally {
            FractureService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = SUITE)
    public static void uneFractureSurvitALaRelance(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "fr_relance", 3.5);
            ServerPlayer p = j.joueur();
            poser(p, EnumPlayerPart.RIGHT_FOOT, 0);
            Wound avant = fracture(p, EnumPlayerPart.RIGHT_FOOT);
            String nom = p.getGameProfile().getName();
            j.quitter();
            JoueurDeTest retour = JoueurDeTest.rejoindre(helper.getLevel(), nom,
                    helper.absoluteVec(new Vec3(3.5, 1, 3.5)), false, x -> {});
            try {
                ServerPlayer revenu = retour.joueur();
                helper.assertTrue(avant.equals(fracture(revenu, EnumPlayerPart.RIGHT_FOOT)), "relue");
                helper.assertTrue(gene(revenu, EnumPlayerPart.RIGHT_FOOT, "speed") == 0
                        && revenu.hasEffect(MedicalRegistry.FRACTURE.get()), "icône reposée, aucune gêne");
            } finally {
                BodyWounds.clear(retour.joueur());
                retour.quitter();
            }
        } finally {
            FractureService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = SUITE)
    public static void laMortEffaceLesFractures(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "fr_mort", 3.5);
            ServerPlayer p = j.joueur();
            poser(p, EnumPlayerPart.LEFT_LEG, 0);
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
            helper.assertTrue(BodyWounds.get(p).isEmpty(), "effacées : " + BodyWounds.get(p));
        } finally {
            FractureService.useRolls(null);
            s.ranger();
        }
        helper.succeed();
    }
}
