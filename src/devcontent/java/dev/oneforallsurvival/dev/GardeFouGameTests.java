package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.DownedState;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.MedicalRegistry;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le garde-fou de l'état à terre (lot M2, tâche 1) : sans médecin, le joueur se relève seul au bout de {@code
 * downedTimeSeconds} (réglé à 3 s pour ce lot), au plancher des blessés. Le temps ne se décompte que connecté ; la mort par
 * le vide efface l'état (il serait recopié sur le joueur qui réapparaît) ; ni les pilules ni le lait n'enlèvent l'effet.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class GardeFouGameTests {

    private static final String LOT = "medecin_aterre_temps";
    /** Trois secondes de jeu connecté. */
    private static final int DELAI = 60;
    /** Un relevé retrouve 40 % de ses 34 points (reviveHealthPercent). */
    private static final float RELEVE = 13.6f;
    private static final float EPS = 1e-3f;

    private static Object secondesAvant;

    private GardeFouGameTests() {}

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

    private static ServerPlayer mettreATerre(GameTestHelper helper, SoinsGameTests.Scene s, JoueurDeTest victime,
            String nom) {
        ServerPlayer agresseur = BlesseGameTests.joueur(s, nom + "_agr", 6.5, 6.5).joueur();
        ATerreGameTests.coupMortel(helper, agresseur, victime.joueur());
        ATerreGameTests.estATerre(helper, victime.joueur(), nom);
        return victime.joueur();
    }

    /** Au bout du délai : relevé, effet parti, debout, au plancher des blessés, encore blessé. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void leGardeFouReleveAuDelai(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = BlesseGameTests.joueur(s, "gf_garde", 2.5, 3.5);
        ServerPlayer p = mettreATerre(helper, s, j, "gf_garde");
        helper.assertTrue(MedicalConfig.downedTimeSeconds() == 3, "réglage du lot : 3 secondes");
        helper.assertTrue(DownedState.get(p).orElseThrow().ticksLeft() == DELAI, "temps entier au départ : "
                + DownedState.get(p));
        helper.startSequence()
                .thenIdle(DELAI / 2)
                .thenExecute(() -> {
                    helper.assertTrue(DownedService.isDowned(p), "encore à terre à mi-délai");
                    int reste = DownedState.get(p).orElseThrow().ticksLeft();
                    helper.assertTrue(reste > 0 && reste < DELAI, "le temps descend : " + reste);
                })
                .thenWaitUntil(() -> helper.assertTrue(!DownedService.isDowned(p), "relevé par le garde-fou"))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(p.isAlive() && !p.isDeadOrDying(), "vivant");
                        helper.assertTrue(!p.hasEffect(MedicalRegistry.DOWNED.get()), "effet À terre parti");
                        helper.assertTrue(p.getForcedPose() == null || p.getForcedPose() != Pose.SWIMMING, "plus couché de force");
                        float somme = BlesseGameTests.somme(p);
                        helper.assertTrue(somme >= RELEVE - EPS && somme <= RELEVE + EPS,
                                "relevé à 40 % de sa vie : " + BlesseGameTests.corps(p));
                        BlesseGameTests.releve(helper, p, "relevé", RELEVE);
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Déconnecté 5 s (plus que le délai) : le temps n'a pas bougé, il revient à terre avec le temps restant. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void partirEtRevenirGardeLeTempsRestant(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = BlesseGameTests.joueur(s, "gf_part", 2.5, 3.5);
        ServerPlayer p = mettreATerre(helper, s, j, "gf_part");
        AtomicReference<Integer> reste = new AtomicReference<>();
        AtomicReference<JoueurDeTest> retour = new AtomicReference<>();
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    reste.set(DownedState.get(p).orElseThrow().ticksLeft());
                    helper.assertTrue(reste.get() > 10 && reste.get() < DELAI, "temps entamé avant de partir : " + reste.get());
                    String nom = p.getGameProfile().getName();
                    j.quitter();
                    retour.set(JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(new Vec3(2.5, 1, 3.5))));
                    BlesseGameTests.sansProtectionDEntree(retour.get().joueur());
                    // Revenu dans le tic même : l'état lu est celui qu'il avait en partant.
                    ServerPlayer r = retour.get().joueur();
                    helper.assertTrue(r != p, "nouveau joueur après le retour");
                    helper.assertTrue(DownedService.isDowned(r), "à son retour, toujours à terre");
                    int apres = DownedState.get(r).orElseThrow().ticksLeft();
                    helper.assertTrue(apres <= reste.get() && apres >= reste.get() - 2,
                            "temps gardé au retour : " + reste.get() + " → " + apres);
                    ATerreGameTests.estATerre(helper, r, "retour");
                    helper.assertTrue(r.getEffect(MedicalRegistry.DOWNED.get()) != null, "effet revenu");
                    retour.get().quitter();
                    s.ranger();
                })
                .thenSucceed();
    }

    /**
     * Le temps passé déconnecté ne compte pas : le joueur part 100 tics (plus que les 60 du délai) pendant que le
     * monde avance, revient, et est encore à terre avec le temps qu'il avait.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 500)
    public static void partirLongtempsNeFaitPasPasserLeTemps(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = BlesseGameTests.joueur(s, "gf_long", 2.5, 3.5);
        ServerPlayer p = mettreATerre(helper, s, j, "gf_long");
        AtomicReference<Integer> reste = new AtomicReference<>();
        AtomicReference<JoueurDeTest> retour = new AtomicReference<>();
        String nom = p.getGameProfile().getName();
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    reste.set(DownedState.get(p).orElseThrow().ticksLeft());
                    j.quitter();
                })
                .thenIdle(100)
                .thenExecute(() -> {
                    retour.set(JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(new Vec3(2.5, 1, 3.5))));
                    BlesseGameTests.sansProtectionDEntree(retour.get().joueur());
                })
                .thenExecute(() -> {
                    JoueurDeTest r = retour.get();
                    try {
                        helper.assertTrue(DownedService.isDowned(r.joueur()), "toujours à terre après 5 s hors ligne");
                        int apres = DownedState.get(r.joueur()).orElseThrow().ticksLeft();
                        helper.assertTrue(apres <= reste.get() && apres >= reste.get() - 2,
                                "le temps n'a pas bougé hors ligne : " + reste.get() + " → " + apres);
                        ATerreGameTests.estATerre(helper, r.joueur(), "après 5 s hors ligne");
                    } finally {
                        r.quitter();
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** F6 : la mort par le vide efface l'état ; le joueur qui réapparaît n'est ni à terre ni couché. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void uneMortParLeVideEffaceLEtat(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = BlesseGameTests.joueur(s, "gf_vide", 2.5, 3.5);
        ServerPlayer p = mettreATerre(helper, s, j, "gf_vide");
        BlesseGameTests.frapper(p, p.damageSources().fellOutOfWorld(), 1000f);
        helper.assertTrue(p.isDeadOrDying(), "le vide tue : " + BlesseGameTests.corps(p));
        ServerPlayer neuf = p.server.getPlayerList().respawn(p, false);
        try {
            helper.assertTrue(neuf != p && neuf.isAlive(), "réapparu vivant");
            helper.assertTrue(DownedState.get(neuf).isEmpty(), "l'état n'est pas recopié sur le joueur qui réapparaît");
            helper.assertTrue(!DownedService.isDowned(neuf) && !neuf.hasEffect(MedicalRegistry.DOWNED.get())
                    && neuf.getForcedPose() == null, "debout après la mort");
            for (int i = 0; i < 5; i++) {
                neuf.doTick();
            }
            helper.assertTrue(!DownedService.isDowned(neuf), "toujours debout");
        } finally {
            p.server.getPlayerList().remove(neuf);
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * Ni le lait, ni les pilules, ni {@code removeAllEffects}, ni {@code removeEffect} d'un autre mod n'enlèvent
     * « À terre » ni « Blessé » ; le serveur du mod, lui, les retire quand l'état change.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesPilulesNEnlevantRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = BlesseGameTests.joueur(s, "gf_pilule", 2.5, 3.5);
            JoueurDeTest k = BlesseGameTests.joueur(s, "gf_blesse", 5.5, 3.5);
            ServerPlayer p = mettreATerre(helper, s, j, "gf_pilule");
            ServerPlayer blesse = k.joueur();
            BlesseGameTests.frapper(blesse, BlesseGameTests.type(blesse, net.minecraft.world.damagesource.DamageTypes.FALL),
                    1000f);
            helper.assertTrue(blesse.hasEffect(MedicalRegistry.WOUNDED.get()), "témoin : le blessé porte l'effet");
            p.removeAllEffects();
            blesse.removeAllEffects();
            helper.assertTrue(p.removeEffect(MedicalRegistry.DOWNED.get()) == false, "removeEffect refusé");
            ItemStack lait = new ItemStack(Items.MILK_BUCKET);
            lait.finishUsingItem(p.serverLevel(), p);
            lait.finishUsingItem(blesse.serverLevel(), blesse);
            MobEffectInstance e = p.getEffect(MedicalRegistry.DOWNED.get());
            helper.assertTrue(e != null && DownedService.isDowned(p), "À terre reste : " + e);
            helper.assertTrue(blesse.hasEffect(MedicalRegistry.WOUNDED.get()), "Blessé reste");
            helper.assertTrue(p.getEffect(MedicalRegistry.DOWNED.get()).getDuration() > 0, "durée intacte");
            helper.assertTrue(DownedService.revive(p, DownedService.Revival.GUARD), "le mod, lui, relève");
            helper.assertTrue(!p.hasEffect(MedicalRegistry.DOWNED.get()), "et l'effet part alors");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }
}
