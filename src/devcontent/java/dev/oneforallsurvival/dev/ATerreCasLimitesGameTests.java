package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.DownedState;
import dev.oneforallsurvival.medical.MedicalRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les cas limites du joueur à terre trouvés au rejeu à deux clients réels (lot M2, tâche 11) : un planeur mis à terre
 * cesse de planer (et ne peut plus relancer son vol), un dormeur quitte son lit, et le temps restant ramené par le
 * serveur se lit aussitôt à l'effet que le client affiche (un effet plus long n'était jamais raccourci).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class ATerreCasLimitesGameTests {

    private static final String LOT = "medecin_aterre_cas";

    private ATerreCasLimitesGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    /** Un planeur aux élytres, mis à terre en plein vol : il ne plane plus, et un nouveau vol est coupé au tic suivant. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unPlaneurMisATerreCesseDePlaner(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerPlayer p = BlesseGameTests.joueur(s, "cl_vol", 2.5, 3.5).joueur();
        ServerPlayer agresseur = BlesseGameTests.joueur(s, "cl_vol_agr", 6.5, 6.5).joueur();
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
        p.startFallFlying();
        helper.assertTrue(p.isFallFlying(), "témoin : le joueur plane avant le coup");
        helper.startSequence()
                .thenExecute(() -> {
                    ATerreGameTests.coupMortel(helper, agresseur, p);
                    ATerreGameTests.estATerre(helper, p, "en plein vol");
                    helper.assertTrue(!p.isFallFlying(), "mis à terre, il cesse de planer");
                    p.startFallFlying(); // le client relance le vol (saut en l'air)
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(!p.isFallFlying(), "un vol relancé à terre est coupé au tic suivant");
                        helper.assertTrue(DownedService.isDowned(p), "toujours à terre");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Un dormeur mis à terre : il se lève (plus de pose de sommeil), toujours à terre, couché pour ramper. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unDormeurMisATerreQuitteSonLit(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerPlayer p = BlesseGameTests.joueur(s, "cl_lit", 2.5, 3.5).joueur();
        ServerPlayer agresseur = BlesseGameTests.joueur(s, "cl_lit_agr", 6.5, 6.5).joueur();
        BlockPos lit = helper.absolutePos(new BlockPos(2, 1, 3));
        p.startSleeping(lit);
        helper.assertTrue(p.isSleeping(), "témoin : le joueur dort avant le coup");
        helper.startSequence()
                .thenExecute(() -> {
                    ATerreGameTests.coupMortel(helper, agresseur, p);
                    ATerreGameTests.estATerre(helper, p, "dans son lit");
                    helper.assertTrue(!p.isSleeping(), "mis à terre, il ne dort plus");
                    p.startSleeping(lit); // un état de sommeil qui reviendrait : coupé au tic suivant
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(!p.isSleeping(), "un sommeil revenu à terre est coupé au tic suivant");
                        helper.assertTrue(p.getForcedPose() == Pose.SWIMMING, "pose couchée forcée : " + p.getForcedPose());
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /**
     * Le temps restant ramené par le serveur (de 5 minutes à 60 s) se lit à l'effet que le client affiche : un effet
     * plus long n'était pas raccourci par {@code addEffect} (le bandeau montrait encore l'ancienne durée).
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void lEffetSuitUnTempsRestantRamene(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerPlayer p = BlesseGameTests.joueur(s, "cl_reste", 2.5, 3.5).joueur();
        ServerPlayer agresseur = BlesseGameTests.joueur(s, "cl_reste_agr", 6.5, 6.5).joueur();
        ATerreGameTests.coupMortel(helper, agresseur, p);
        ATerreGameTests.estATerre(helper, p, "avant de ramener le temps");
        MobEffectInstance avant = p.getEffect(MedicalRegistry.DOWNED.get());
        helper.assertTrue(avant != null && avant.getDuration() > 1000, "témoin : l'effet porte les cinq minutes : " + avant);
        helper.startSequence()
                .thenExecute(() -> DownedState.put(p, new DownedState(1200, DownedState.get(p).orElseThrow().sinceGameTime())))
                .thenIdle(3)
                .thenExecute(() -> {
                    try {
                        MobEffectInstance effet = p.getEffect(MedicalRegistry.DOWNED.get());
                        int reste = DownedState.get(p).orElseThrow().ticksLeft();
                        helper.assertTrue(effet != null && Math.abs(effet.getDuration() - reste) <= 40,
                                "l'effet suit le temps restant : effet " + (effet == null ? "absent" : effet.getDuration())
                                        + ", état " + reste);
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }
}
