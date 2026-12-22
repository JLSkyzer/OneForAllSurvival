package dev.oneforallsurvival.dev;

import static dev.oneforallsurvival.dev.FractureGameTests.gene;
import static dev.oneforallsurvival.dev.FractureGameTests.poser;
import static dev.oneforallsurvival.dev.SaignementGestesGameTests.absent;
import static dev.oneforallsurvival.dev.SaignementGestesGameTests.joueur;

import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.bench.BenchKind;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.FractureService;
import dev.oneforallsurvival.medical.InfectionService;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.MedicalEffects;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.PillFamilies;
import dev.oneforallsurvival.medical.PillRules;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Les pilules (lot M4, tâche 7) : avalées pour de bon, par un citoyen. Les pilules d'essai sont des objets du jeu
 * classés par les données de {@code devcontent} ; avec le pack, les vraies pilules d'Hospitals.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PilulesGameTests {

    private static final String LOT = "medecin_pilules";
    private static final String DOSES = "medecin_pilules_doses";
    private static final String REEL = "medecin_pilules_reel";
    private static final String ANTALGIQUE = "minecraft:poisonous_potato";
    private static final String OPIOIDE = "minecraft:rotten_flesh";
    private static final String ANTIBIOTIQUE = "minecraft:spider_eye";
    private static final String CORTICOIDE = "minecraft:pufferfish";

    private PilulesGameTests() {}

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

    @BeforeBatch(batch = DOSES)
    public static void avantDoses(ServerLevel level) {
        reglage("PILL_REPEAT_SECONDS", 0);
        reglage("DOSE_GAP_SECONDS", 0);
    }

    @AfterBatch(batch = DOSES)
    public static void apresDoses(ServerLevel level) {
        reglage("PILL_REPEAT_SECONDS", 120);
        reglage("DOSE_GAP_SECONDS", 120);
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = REEL)
    public static void apresReel(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    /** Le joueur avale un exemplaire, par le même chemin qu'un vrai client : usage tenu jusqu'au bout. */
    private static void avaler(GameTestHelper helper, ServerPlayer p, String objet) {
        ItemStack pile = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation(objet)), 2);
        p.setItemInHand(InteractionHand.MAIN_HAND, pile);
        p.startUsingItem(InteractionHand.MAIN_HAND);
        for (int i = 0; i < 80 && p.isUsingItem(); i++) {
            p.doTick();
        }
        helper.assertTrue(!p.isUsingItem() && p.getMainHandItem().getCount() == 1, objet + " avalé");
    }

    private static boolean antalgique(ServerPlayer p) {
        return p.hasEffect(MedicalRegistry.PAINKILLER.get());
    }

    private static int reste(ServerPlayer p) {
        return p.getEffect(MedicalRegistry.PAINKILLER.get()).getDuration();
    }

    /**
     * L'antalgique lève ce que First Aid pose encore (lenteur d'une chute) et laisse la fracture en place ; celle-ci ne
     * gêne plus (19/12), avant, pendant et après l'antalgique.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unAntalgiqueSuspendLesMalusEtLaFractureNeGenePlus(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerPlayer p = joueur(s, "pi_mal", RoleBook.DEFAULT_ROLE_ID, 3.5).joueur();
        // First Aid ne pose ses malus qu'à la suite de vrais dégâts : une chute.
        BlesseGameTests.sansProtectionDEntree(p);
        p.hurt(p.damageSources().fall(), 10f);
        poser(p, EnumPlayerPart.LEFT_LEG, 0);
        for (int i = 0; i < 20; i++) {
            p.doTick();
        }
        helper.assertTrue(gene(p, EnumPlayerPart.LEFT_LEG, "speed") == 0, "avant : aucune gêne de fracture");
        avaler(helper, p, ANTALGIQUE);
        p.removeEffect(MobEffects.POISON);
        p.removeEffect(MobEffects.HUNGER);
        helper.assertTrue(antalgique(p) && !p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)
                && gene(p, EnumPlayerPart.LEFT_LEG, "speed") == 0, "levés");
        for (int i = 0; i < 200; i++) {
            p.doTick();
        }
        helper.assertTrue(!p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "First Aid ne la repose pas");
        helper.assertTrue(p.hasEffect(MedicalRegistry.FRACTURE.get())
                && FractureService.find(p, EnumPlayerPart.LEFT_LEG).isPresent(), "la fracture reste");
        helper.assertTrue(p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60)),
                "une vraie potion passe");
        p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        MedicalEffects.remove(p, MedicalRegistry.PAINKILLER.get());
        helper.runAfterDelay(3, () -> {
            try {
                for (int i = 0; i < 100; i++) {
                    p.doTick();
                }
                helper.assertTrue(gene(p, EnumPlayerPart.LEFT_LEG, "speed") == 0, "toujours aucune gêne de fracture");
                helper.assertTrue(p.hasEffect(MedicalRegistry.FRACTURE.get()), "l'icône reste");
            } finally {
                s.ranger();
            }
            helper.succeed();
        });
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unOpioideSuspendPlusLongtempsEtDonneUneNausee(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer a = joueur(s, "pi_ant", RoleBook.DEFAULT_ROLE_ID, 2.5).joueur();
            ServerPlayer o = joueur(s, "pi_opi", RoleBook.DEFAULT_ROLE_ID, 4.5).joueur();
            avaler(helper, a, ANTALGIQUE);
            avaler(helper, o, OPIOIDE);
            int court = MedicalConfig.painkillerSeconds() * 20;
            int longue = MedicalConfig.opioidSeconds() * 20;
            helper.assertTrue(reste(a) <= court && reste(a) > court - 100 && reste(o) <= longue
                    && reste(o) > longue - 100, "durées : " + reste(a) + " et " + reste(o));
            helper.assertTrue(o.hasEffect(MobEffects.CONFUSION) && !a.hasEffect(MobEffects.CONFUSION),
                    "nausée de l'opioïde seul");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Reprise trop vite : une nausée, rien de plus ; deux familles ne s'additionnent pas. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laMemeFamilleTropViteEtPasDeCumul(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "pi_vite", RoleBook.DEFAULT_ROLE_ID, 3.5);
            ServerPlayer p = j.joueur();
            avaler(helper, p, ANTALGIQUE);
            int apres = reste(p);
            p.removeEffect(MobEffects.CONFUSION);
            j.clesRecues();
            avaler(helper, p, ANTALGIQUE);
            helper.assertTrue(reste(p) < apres, "pas prolongé : " + reste(p));
            helper.assertTrue(p.hasEffect(MobEffects.CONFUSION), "nausée");
            helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.pill.too_soon"), "dit");
            avaler(helper, p, OPIOIDE);
            int longue = MedicalConfig.opioidSeconds() * 20;
            helper.assertTrue(reste(p) <= longue && reste(p) > longue - 100,
                    "la plus longue, jamais la somme : " + reste(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = DOSES)
    public static void unAntibiotiqueEstUneDose(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = joueur(s, "pi_dose", RoleBook.DEFAULT_ROLE_ID, 3.5).joueur();
            avaler(helper, p, ANTIBIOTIQUE);
            helper.assertTrue(BodyWounds.get(p).isEmpty(), "hors infection : rien");
            InfectionService.infect(p, EnumPlayerPart.LEFT_ARM);
            for (int i = 1; i < MedicalConfig.antibioticDoses(); i++) {
                avaler(helper, p, ANTIBIOTIQUE);
                helper.assertTrue(InfectionGameTests.etat(p, EnumPlayerPart.LEFT_ARM).doses() == i,
                        "dose " + i + " (la prise hors infection n'a pas compté)");
            }
            avaler(helper, p, ANTIBIOTIQUE);
            helper.assertTrue(!InfectionService.infected(p, EnumPlayerPart.LEFT_ARM), "guérie");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * Les délais réels (120 s entre deux pilules d'une famille et entre deux doses), des pilules prises une à une
     * comme au jeu : la troisième dose guérit, et la progression se lit à chaque prise.
     */
    @GameTest(template = "test/plancher", batch = REEL, timeoutTicks = 600)
    public static void troisAntibiotiquesAuxDelaisReels(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = joueur(s, "pi_reel", RoleBook.DEFAULT_ROLE_ID, 3.5).joueur();
            InfectionService.infect(p, EnumPlayerPart.LEFT_ARM);
            ServerLevel monde = p.server.overworld();
            for (int i = 1; i <= MedicalConfig.antibioticDoses(); i++) {
                ItemStack une = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation(ANTIBIOTIQUE)), 1);
                p.setItemInHand(InteractionHand.MAIN_HAND, une);
                p.startUsingItem(InteractionHand.MAIN_HAND);
                for (int t = 0; t < 80 && p.isUsingItem(); t++) {
                    p.doTick();
                }
                boolean guerie = !InfectionService.infected(p, EnumPlayerPart.LEFT_ARM);
                String bilan = "prise " + i + " : " + BodyWounds.get(p);
                if (i < MedicalConfig.antibioticDoses()) {
                    helper.assertTrue(!guerie && InfectionGameTests.etat(p, EnumPlayerPart.LEFT_ARM).doses() == i, bilan);
                    ((net.minecraft.world.level.storage.ServerLevelData) monde.getLevelData())
                            .setGameTime(monde.getGameTime() + MedicalConfig.doseGapSeconds() * 20L);
                    InfectionGameTests.tics(p, MedicalConfig.doseGapSeconds() * 20);
                } else {
                    helper.assertTrue(guerie, bilan);
                }
            }
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = DOSES)
    public static void unCorticoideAccelereLaConsolidation(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer med = joueur(s, "pi_med", RoleBook.DOCTOR_ROLE_ID, 2.5).joueur();
            ServerPlayer p = joueur(s, "pi_cort", RoleBook.DEFAULT_ROLE_ID, 4.5).joueur();
            poser(p, EnumPlayerPart.RIGHT_LEG, 0);
            FractureService.cast(p, EnumPlayerPart.RIGHT_LEG, med);
            avaler(helper, p, CORTICOIDE);
            helper.assertTrue(FractureService.find(p, EnumPlayerPart.RIGHT_LEG).orElseThrow().b() == 1,
                    "une dose comptée");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Une vitamine, et les pilules de Medical Remedies (lot M1), ne passent par aucune famille. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneVitamineNeFaitRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = joueur(s, "pi_vit", RoleBook.DEFAULT_ROLE_ID, 3.5).joueur();
            poser(p, EnumPlayerPart.LEFT_LEG, 0);
            double avant = gene(p, EnumPlayerPart.LEFT_LEG, "speed");
            avaler(helper, p, "minecraft:dried_kelp");
            if (!absent("hospitals")) {
                avaler(helper, p, "hospitals:pill_3");
            }
            helper.assertTrue(!antalgique(p) && gene(p, EnumPlayerPart.LEFT_LEG, "speed") == avant, "rien");
            for (String autre : new String[] {"pain_pills", "antibiotic_pills", "vitamin_pills"}) {
                helper.assertTrue(PillFamilies.familyOf(new ResourceLocation("marbledsfirstaid", autre)).isEmpty(),
                        autre + " sans famille");
            }
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Avec le pack : les neuf pilules ont leur famille, une vraie pilule agit. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesPilulesDHospitalsSontReconnues(GameTestHelper helper) {
        if (absent("hospitals")) {
            helper.succeed();
            return;
        }
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            Map<Integer, PillRules.Family> attendues = Map.of(1, PillRules.Family.ANTALGIC, 2,
                    PillRules.Family.ANTALGIC, 11, PillRules.Family.ANTIBIOTIC, 12, PillRules.Family.ANTIBIOTIC, 13,
                    PillRules.Family.ANTIBIOTIC, 18, PillRules.Family.CORTICOID, 19, PillRules.Family.CORTICOID, 22,
                    PillRules.Family.OPIOID, 23, PillRules.Family.OPIOID);
            for (int n = 1; n <= 45; n++) {
                PillRules.Family vue = PillFamilies.familyOf(new ResourceLocation("hospitals", "pill_" + n))
                        .orElse(null);
                helper.assertTrue(vue == attendues.get(n), "pill_" + n + " : " + vue);
            }
            ServerPlayer p = joueur(s, "pi_hosp", RoleBook.DEFAULT_ROLE_ID, 3.5).joueur();
            avaler(helper, p, "hospitals:pill_1");
            helper.assertTrue(antalgique(p), "un paracétamol soulage");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Les recettes provisoires du lot M4 sont retirées (lot M6) : les pilules sortent des machines, pas de la paillasse. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesRecettesProvisoiresSontRetirees(GameTestHelper helper) {
        for (int n : new int[] {1, 2, 11, 12, 13, 18, 19, 22, 23}) {
            ResourceLocation id = new ResourceLocation("oneforallsurvival", "interim/pill_" + n);
            helper.assertTrue(helper.getLevel().getRecipeManager().byKey(id).isEmpty(), "encore là : " + id);
        }
        helper.assertTrue(BenchCatalog.current().recipes(BenchKind.DOCTOR).stream()
                .noneMatch(r -> r.id().getPath().startsWith("interim/")), "aucune au catalogue du médecin");
        helper.succeed();
    }

    // --- Les effets d'origine (décision du 11/12 : une pilule utile ne fait que ce que le mod lui fait faire) --------

    private static final String ORIGINE = "medecin_pilules_origine";
    private static final String ORIGINE_RENDUE = "medecin_pilules_origine_rendue";

    private static void garderOrigine(boolean garder) {
        try {
            Field f = MedicalConfig.class.getDeclaredField("KEEP_ORIGINAL_PILL_EFFECTS");
            f.setAccessible(true);
            ((ForgeConfigSpec.BooleanValue) f.get(null)).set(garder);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @AfterBatch(batch = ORIGINE)
    public static void apresOrigine(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    @BeforeBatch(batch = ORIGINE_RENDUE)
    public static void avantRendue(ServerLevel level) {
        garderOrigine(true);
    }

    @AfterBatch(batch = ORIGINE_RENDUE)
    public static void apresRendue(ServerLevel level) {
        garderOrigine(false);
        SoinsGameTests.apres(level);
    }

    /** Ce que le joueur porte après la prise, en dehors de nos propres effets d'état. */
    private static List<MobEffectInstance> effetsRecus(ServerPlayer p) {
        return p.getActiveEffects().stream().filter(e -> e.getEffect() != MedicalRegistry.PAINKILLER.get()).toList();
    }

    /** Chaque pilule classée (les pilules d'essai, et les neuf d'Hospitals avec le pack), avalée une à une. */
    @GameTest(template = "test/plancher", batch = ORIGINE, timeoutTicks = 200)
    public static void unePiluleUtileNeFaitQueCeQueLeModLuiFaitFaire(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = joueur(s, "pi_origine", RoleBook.DEFAULT_ROLE_ID, 3.5).joueur();
            BlesseGameTests.sansProtectionDEntree(p);
            int avalees = 0;
            for (Map.Entry<ResourceLocation, PillRules.Family> pilule : PillFamilies.all().entrySet()) {
                if (!ForgeRegistries.ITEMS.containsKey(pilule.getKey())) {
                    continue;
                }
                p.getPersistentData().remove(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
                MedicalEffects.remove(p, MedicalRegistry.PAINKILLER.get());
                p.removeAllEffects();
                avaler(helper, p, pilule.getKey().toString());
                avalees++;
                List<MobEffectInstance> recus = effetsRecus(p);
                if (pilule.getValue() == PillRules.Family.OPIOID) {
                    helper.assertTrue(recus.size() == 1 && recus.get(0).getEffect() == MobEffects.CONFUSION
                            && recus.get(0).getAmplifier() == 0 && recus.get(0).getDuration() <= 100,
                            pilule.getKey() + " : la seule nausée du mod, vu " + recus);
                } else {
                    helper.assertTrue(recus.isEmpty(), pilule.getKey() + " : aucun effet d'origine, vu " + recus);
                }
                boolean antalgie = pilule.getValue() == PillRules.Family.ANTALGIC
                        || pilule.getValue() == PillRules.Family.OPIOID;
                helper.assertTrue(antalgique(p) == antalgie, pilule.getKey() + " : l'effet du mod, lui, reste");
            }
            int attendues = ModList.get().isLoaded("hospitals") ? 13 : 4;
            helper.assertTrue(avalees == attendues, "pilules avalées : " + avalees + " sur " + attendues);
            // Hors d'une prise, rien n'est retenu : une potion passe, même une pilule en main.
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SPIDER_EYE));
            helper.assertTrue(p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 40)), "une potion passe");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /** Le réglage remet les effets du mod d'origine. */
    @GameTest(template = "test/plancher", batch = ORIGINE_RENDUE, timeoutTicks = 200)
    public static void leReglageRendLesEffetsDOrigine(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = joueur(s, "pi_rendue", RoleBook.DEFAULT_ROLE_ID, 3.5).joueur();
            BlesseGameTests.sansProtectionDEntree(p);
            avaler(helper, p, ANTIBIOTIQUE);
            helper.assertTrue(p.hasEffect(MobEffects.POISON), "l'effet d'origine de l'objet revient");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }
}
