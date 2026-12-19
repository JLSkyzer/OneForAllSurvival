package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.MedicalEffects;
import dev.oneforallsurvival.medical.MedicalRegistry;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La convalescence (lot M2, tâche 5 ; cahier, 45) : donnée à tout relevage (garde-fou, commande de l'équipe), jamais
 * additionnée, que ni le lait ni un autre mod n'enlèvent, qui ralentit la marche (-10 %) et le minage (-15 %), se
 * multiplie avec « Blessé » et finit toute seule. Le temps à terre est réglé à 3 s pour ce lot.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class ConvalescenceGameTests {

    private static final String LOT = "medecin_convalescence";
    /** Cinq minutes de convalescence, en tics. */
    private static final int PLEINE = 6000;
    /** Trois secondes de temps à terre. */
    private static final int DELAI = 60;

    private static Object secondesAvant;

    private ConvalescenceGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        secondesAvant = BlesseGameTests.<Integer>reglage(MedicalConfig.SPEC, "medical.downedTimeSeconds").get();
        BlesseGameTests.<Integer>reglage(MedicalConfig.SPEC, "medical.downedTimeSeconds").set(3);
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
        if (secondesAvant != null) {
            BlesseGameTests.<Integer>reglage(MedicalConfig.SPEC, "medical.downedTimeSeconds").set((Integer) secondesAvant);
        }
        secondesAvant = null;
    }

    private static int reste(ServerPlayer p) {
        MobEffectInstance e = p.getEffect(MedicalRegistry.CONVALESCENT.get());
        return e == null ? -1 : e.getDuration();
    }

    private static ServerPlayer aTerre(GameTestHelper helper, SoinsGameTests.Scene s, String nom, double x) {
        ServerPlayer victime = BlesseGameTests.joueur(s, nom, x, 2.5).joueur();
        ServerPlayer agresseur = BlesseGameTests.joueur(s, nom + "_a", x, 6.5).joueur();
        ATerreGameTests.coupMortel(helper, agresseur, victime);
        ATerreGameTests.estATerre(helper, victime, nom);
        return victime;
    }

    /** Sans médecin, le garde-fou relève au bout du délai, et laisse la convalescence pleine (le décompte a commencé). */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void leGardeFouDonneLaConvalescence(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerPlayer p = aTerre(helper, s, "cv_g", 2.5);
        helper.startSequence()
                .thenIdle(DELAI + 20)
                .thenExecute(() -> {
                    try {
                        ATerreGameTests.pasATerre(helper, p, "garde-fou");
                        int reste = reste(p);
                        helper.assertTrue(reste > PLEINE - 100 && reste <= PLEINE, "convalescence pleine (≈ 6000) : "
                                + reste);
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** {@code /medical revive} (équipe) relève aussi avec la convalescence ; un joueur debout : rien de donné. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laCommandeDeLEquipeDonneLaConvalescence(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = aTerre(helper, s, "cv_c", 2.5);
            ServerPlayer debout = BlesseGameTests.joueur(s, "cv_c_d", 4.5, 2.5).joueur();
            var serveur = helper.getLevel().getServer();
            var source = serveur.createCommandSourceStack().withSuppressedOutput();
            serveur.getCommands().performPrefixedCommand(source, "medical revive " + p.getGameProfile().getName());
            ATerreGameTests.pasATerre(helper, p, "commande de l'équipe");
            helper.assertTrue(reste(p) == PLEINE, "convalescence pleine : " + reste(p));
            serveur.getCommands().performPrefixedCommand(source, "medical revive " + debout.getGameProfile().getName());
            helper.assertTrue(reste(debout) == -1, "un joueur debout n'en reçoit pas : " + reste(debout));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Deux relevages de suite : la durée est pleine, pas doublée ; un reste plus court est remis à la pleine. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laConvalescenceNeSeCumulePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer agresseur = BlesseGameTests.joueur(s, "cv_n_a", 4.5, 6.5).joueur();
            ServerPlayer p = BlesseGameTests.joueur(s, "cv_n", 2.5, 2.5).joueur();
            ATerreGameTests.coupMortel(helper, agresseur, p);
            DownedService.revive(p, DownedService.Revival.STAFF);
            helper.assertTrue(reste(p) == PLEINE, "premier relevage : " + reste(p));
            ATerreGameTests.coupMortel(helper, agresseur, p);
            ATerreGameTests.estATerre(helper, p, "tombé de nouveau");
            DownedService.revive(p, DownedService.Revival.STAFF);
            helper.assertTrue(reste(p) == PLEINE, "deuxième relevage : pleine, pas doublée : " + reste(p));
            // Un reste de 2 000 tics : remis à la durée pleine, pas à 8 000.
            MedicalEffects.remove(p, MedicalRegistry.CONVALESCENT.get());
            p.addEffect(new MobEffectInstance(MedicalRegistry.CONVALESCENT.get(), 2000));
            ATerreGameTests.coupMortel(helper, agresseur, p);
            DownedService.revive(p, DownedService.Revival.GUARD);
            helper.assertTrue(reste(p) == PLEINE, "reste de 2 000 : remis à la pleine : " + reste(p));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Ni le lait ni {@code removeAllEffects} (pilules, {@code /effect clear}) n'enlèvent la convalescence. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leLaitNeLEnlevePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "cv_l", 2.5, 2.5).joueur();
            p.addEffect(new MobEffectInstance(MedicalRegistry.CONVALESCENT.get(), PLEINE));
            new ItemStack(Items.MILK_BUCKET).finishUsingItem(helper.getLevel(), p);
            helper.assertTrue(p.hasEffect(MedicalRegistry.CONVALESCENT.get()), "le lait la laisse");
            p.removeAllEffects();
            helper.assertTrue(p.hasEffect(MedicalRegistry.CONVALESCENT.get()), "removeAllEffects la laisse");
            var serveur = helper.getLevel().getServer();
            serveur.getCommands().performPrefixedCommand(serveur.createCommandSourceStack().withSuppressedOutput(),
                    "effect clear " + p.getGameProfile().getName());
            helper.assertTrue(p.hasEffect(MedicalRegistry.CONVALESCENT.get()), "/effect clear la laisse");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** La convalescence prévient et ne gêne plus (19/12) : marche et minage inchangés, seule, ou avec « Blessé ». */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void elleNeRalentitNiMarcheNiMinage(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "cv_r", 2.5, 2.5).joueur();
            ServerPlayer sain = BlesseGameTests.joueur(s, "cv_r_s", 4.5, 2.5).joueur();
            double marcheAvant = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
            float pierre = sain.getDestroySpeed(Blocks.STONE.defaultBlockState());
            p.addEffect(new MobEffectInstance(MedicalRegistry.CONVALESCENT.get(), PLEINE));
            helper.assertTrue(p.hasEffect(MedicalRegistry.CONVALESCENT.get()), "l'effet est posé");
            helper.assertTrue(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED) - marcheAvant) < 1e-6,
                    "marche inchangée : " + marcheAvant + " → " + p.getAttributeValue(Attributes.MOVEMENT_SPEED));
            float lent = p.getDestroySpeed(Blocks.STONE.defaultBlockState());
            helper.assertTrue(Math.abs(lent / pierre - 1f) < 1e-4, "minage inchangé : " + pierre + " → " + lent);
            BlesseGameTests.frapper(p, BlesseGameTests.type(p, DamageTypes.FALL), 1000f);
            BlesseGameTests.auPlancher(helper, p, "chute", 6.8f);
            BlesseGameTests.sansFractures(p);
            helper.assertTrue(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED) - marcheAvant) < 1e-6,
                    "blessé et convalescent : marche inchangée : " + p.getAttributeValue(Attributes.MOVEMENT_SPEED));
            float les2 = p.getDestroySpeed(Blocks.STONE.defaultBlockState());
            helper.assertTrue(Math.abs(les2 / pierre - 1f) < 1e-4, "minage inchangé : " + pierre + " → " + les2);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Elle finit toute seule (l'expiration ne passe pas par la garde) et rend la marche ; le tic du joueur est joué à la main. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void ellePrendFinToutSeule(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "cv_f", 2.5, 2.5).joueur();
            double marcheAvant = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
            p.addEffect(new MobEffectInstance(MedicalRegistry.CONVALESCENT.get(), 20));
            helper.assertTrue(p.hasEffect(MedicalRegistry.CONVALESCENT.get()), "posée");
            for (int i = 0; i < 25; i++) {
                p.doTick();
            }
            helper.assertTrue(!p.hasEffect(MedicalRegistry.CONVALESCENT.get()), "expirée : " + p.getActiveEffects());
            helper.assertTrue(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED) - marcheAvant) < 1e-6,
                    "marche rendue");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }
}
