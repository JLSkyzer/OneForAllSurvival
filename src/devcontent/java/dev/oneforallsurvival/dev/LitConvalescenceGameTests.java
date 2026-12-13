package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.PartState;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.SleepFinishedTimeEvent;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La convalescence au lit et le sommeil ordinaire (lot M6, tâche 2) : au lit d'hôpital la convalescence passe deux fois
 * plus vite, ailleurs rien ne change ; le lait ne l'enlève pas plus qu'avant ; une nuit dans un lit ordinaire soigne
 * moins qu'avec le seul réglage de First Aid.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class LitConvalescenceGameTests {

    static final String VITE = "hopital_lit_conv_vite";
    static final String DEHORS = "hopital_lit_conv_dehors";
    static final String LAIT = "hopital_lit_conv_lait";
    static final String FIN = "hopital_lit_conv_fin";
    static final String SOMMEIL = "hopital_lit_conv_sommeil";

    private LitConvalescenceGameTests() {}

    @AfterBatch(batch = VITE)
    public static void a(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = DEHORS)
    public static void b(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = LAIT)
    public static void c(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = FIN)
    public static void d(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = SOMMEIL)
    public static void e(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    private static void convalescent(ServerPlayer p, int tics) {
        p.addEffect(new MobEffectInstance(MedicalRegistry.CONVALESCENT.get(), tics, 0, false, true, true));
    }

    private static int reste(ServerPlayer p) {
        MobEffectInstance e = p.getEffect(MedicalRegistry.CONVALESCENT.get());
        return e == null ? 0 : e.getDuration();
    }

    /** 600 tics au lit : environ 1 200 de moins (deux fois plus vite). */
    @GameTest(template = "test/plancher", batch = VITE, timeoutTicks = 900)
    public static void auLitLaConvalescencePasseDeuxFoisPlusVite(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.brancher();
        helper.setBlock(SalleOutils.LIT, SalleOutils.lit());
        JoueurDeTest j = SalleOutils.joueur(helper, s, "co_vite", 3.5, 5.5);
        ServerPlayer p = j.joueur();
        convalescent(p, 3000);
        SalleOutils.coucher(helper, j);
        helper.startSequence()
                .thenIdle(600)
                .thenExecute(() -> {
                    int r = reste(p);
                    helper.assertTrue(r >= 1760 && r <= 1840, "deux fois plus vite : reste " + r);
                })
                .thenSucceed();
    }

    /** Debout : un tic par tic, comme avant. */
    @GameTest(template = "test/plancher", batch = DEHORS, timeoutTicks = 900)
    public static void horsDuLitRienNeChange(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.brancher();
        JoueurDeTest j = SalleOutils.joueur(helper, s, "co_debout", 3.5, 5.5);
        ServerPlayer p = j.joueur();
        convalescent(p, 3000);
        helper.startSequence()
                .thenIdle(600)
                .thenExecute(() -> {
                    int r = reste(p);
                    helper.assertTrue(r >= 2370 && r <= 2430, "rythme ordinaire : reste " + r);
                })
                .thenSucceed();
    }

    /** Le lait n'enlève pas la convalescence, au lit non plus (la protection du lot M2 tient après nos remplacements). */
    @GameTest(template = "test/plancher", batch = LAIT, timeoutTicks = 300)
    public static void leLaitNeLEnlevePasAuLit(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.brancher();
        helper.setBlock(SalleOutils.LIT, SalleOutils.lit());
        JoueurDeTest j = SalleOutils.joueur(helper, s, "co_lait", 3.5, 5.5);
        ServerPlayer p = j.joueur();
        convalescent(p, 3000);
        SalleOutils.coucher(helper, j);
        helper.startSequence()
                .thenIdle(50)
                .thenExecute(() -> {
                    p.curePotionEffects(new ItemStack(Items.MILK_BUCKET));
                    p.removeAllEffects();
                    helper.assertTrue(reste(p) > 2800, "toujours convalescent : " + reste(p));
                })
                .thenSucceed();
    }

    /** Ce qu'il reste finit plus vite, et l'effet part bien. */
    @GameTest(template = "test/plancher", batch = FIN, timeoutTicks = 300)
    public static void laConvalescenceFinitAuLit(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.brancher();
        helper.setBlock(SalleOutils.LIT, SalleOutils.lit());
        JoueurDeTest j = SalleOutils.joueur(helper, s, "co_fin", 3.5, 5.5);
        ServerPlayer p = j.joueur();
        convalescent(p, 200);
        SalleOutils.coucher(helper, j);
        helper.startSequence()
                .thenIdle(120)
                .thenExecute(() -> helper.assertTrue(reste(p) == 0, "finie au lit en ~100 tics : " + reste(p)))
                .thenSucceed();
    }

    /** Une nuit : le soin de First Aid est gardé à {@code sleepHealFactor} (réglé à 1 puis à 0 et à 0,5). */
    @GameTest(template = "test/plancher", batch = SOMMEIL, timeoutTicks = 200)
    public static void unSommeilOrdinaireGueritMoins(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        float entier = gainDUneNuit(helper, s, "co_so_un", 1.0);
        float rien = gainDUneNuit(helper, s, "co_so_zero", 0.0);
        float moitie = gainDUneNuit(helper, s, "co_so_demi", 0.5);
        helper.assertTrue(entier > 0.5f, "First Aid soigne au réveil : " + entier);
        helper.assertTrue(Math.abs(rien) < 0.001f, "part 0 : rien : " + rien);
        helper.assertTrue(Math.abs(moitie - entier / 2) < 0.01f, "la moitié : " + moitie + " sur " + entier);
        helper.succeed();
    }

    /** Un joueur blessé endormi depuis assez longtemps, l'événement de fin de nuit, et ce qu'il a gagné en tout. */
    private static float gainDUneNuit(GameTestHelper helper, SoinsGameTests.Scene s, String nom, double part) {
        SalleOutils.regler("sleepHealFactor", part);
        JoueurDeTest j = SalleOutils.joueur(helper, s, nom, 3.5, 5.5);
        ServerPlayer p = j.joueur();
        SalleOutils.blesser(p, 1f);
        float avant = somme(p);
        p.startSleeping(helper.absolutePos(SalleOutils.LIT));
        ObfuscationReflectionHelper.setPrivateValue(Player.class, p, 100, "f_36110_");
        helper.assertTrue(p.isSleepingLongEnough(), "endormi");
        MinecraftForge.EVENT_BUS.post(new SleepFinishedTimeEvent(helper.getLevel(), 1000L, 1000L));
        float gain = somme(p) - avant;
        p.stopSleeping();
        j.quitter();
        return gain;
    }

    private static float somme(ServerPlayer p) {
        float total = 0;
        for (PartState partie : FirstAidBody.parts(p)) {
            total += partie.current();
        }
        return total;
    }
}
