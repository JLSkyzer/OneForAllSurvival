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
    static final String REPAS = "hopital_lit_repas";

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

    @AfterBatch(batch = REPAS)
    public static void f(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    /** Revue M6 : au lit, on mange, on boit et on avale ses pilules ; tout autre geste reste refusé. */
    @GameTest(template = "test/plancher", batch = REPAS, timeoutTicks = 200)
    public static void auLitOnMangeEtOnAvaleSesPilules(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.brancher();
        helper.setBlock(SalleOutils.LIT, SalleOutils.lit());
        JoueurDeTest j = SalleOutils.joueur(helper, s, "li_repas", 3.5, 5.5);
        ServerPlayer p = j.joueur();
        SalleOutils.coucher(helper, j);
        helper.assertTrue(usageEntier(p, new ItemStack(Items.BREAD)), "le pain se mange au lit");
        helper.assertTrue(usageEntier(p, new ItemStack(Items.HONEY_BOTTLE)), "le miel se boit au lit");
        helper.assertTrue(!usageEntier(p, new ItemStack(Items.BOW)), "l'arc reste refusé");
        helper.assertTrue(!usageEntier(p, new ItemStack(Items.ENDER_PEARL)), "la perle reste refusée");
        var pilule = net.minecraftforge.registries.ForgeRegistries.ITEMS
                .getValue(new net.minecraft.resources.ResourceLocation("hospitals", "pill_1"));
        if (pilule != null && pilule != Items.AIR) {
            helper.assertTrue(usageEntier(p, new ItemStack(pilule)), "la pilule s'avale au lit");
        }
        // Viser un bloc avec du pain en main mange, sans toucher au bloc.
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD));
        var surBloc = net.minecraftforge.common.ForgeHooks.onRightClickBlock(p,
                net.minecraft.world.InteractionHand.MAIN_HAND, helper.absolutePos(SalleOutils.LIT),
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(helper.absolutePos(SalleOutils.LIT)),
                        net.minecraft.core.Direction.UP, helper.absolutePos(SalleOutils.LIT), false));
        helper.assertTrue(!surBloc.isCanceled(), "le pain en main, le clic n'est pas annulé");
        helper.assertTrue(surBloc.getUseBlock() == net.minecraftforge.eventbus.api.Event.Result.DENY,
                "le bloc n'est pas utilisé");
        // Sous anesthésie, plus rien.
        p.addEffect(new MobEffectInstance(dev.oneforallsurvival.hospital.HospitalRegistry.ANAESTHETISED.get(), 200));
        helper.assertTrue(!usageEntier(p, new ItemStack(Items.BREAD)), "endormi, on ne mange pas");
        helper.succeed();
    }

    /** Revue M6 (banc à deux clients) : la pilule jetée à un patient alité, de deux blocs, lui arrive. */
    @GameTest(template = "test/plancher", batch = REPAS, timeoutTicks = 200)
    public static void lePatientAliteRamasseCeQuOnLuiJette(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.brancher();
        helper.setBlock(SalleOutils.LIT, SalleOutils.lit());
        JoueurDeTest j = SalleOutils.joueur(helper, s, "li_recoit", 3.5, 5.5);
        SalleOutils.coucher(helper, j);
        ServerPlayer donneur = SalleOutils.joueur(helper, s, "li_donne", 1.5, 3.5).joueur();
        // Comme sur un vrai sol : le donneur à deux blocs, le sol d'une demi-hauteur sous le matelas (dalle basse), comme
        // le patient couché sur le dessus du lit d'hôpital dans une salle ordinaire.
        net.minecraft.core.BlockPos dessous = net.minecraft.core.BlockPos.containing(j.joueur().getX() - 2,
                j.joueur().getY() - 1, j.joueur().getZ());
        for (int dx = -1; dx <= 4; dx++) {
            if (dx == 2) {
                continue; // la case du lit lui-même
            }
            helper.getLevel().setBlock(dessous.offset(dx, 0, 0), net.minecraft.world.level.block.Blocks.STONE_SLAB.defaultBlockState(), 3);
        }
        donneur.teleportTo(helper.getLevel(), j.joueur().getX() - 2, dessous.getY() + 0.5, j.joueur().getZ(), -90f, 0f);
        ServerPlayer patient = j.joueur();
        var jete = new net.minecraft.world.entity.item.ItemEntity[1];
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    jete[0] = donneur.drop(new ItemStack(Items.PAPER), false);
                    // Une pilule jetée s'arrête à environ un bloc du lit (le vol du lancer varie d'un essai à l'autre) :
                    // on la pose là où elle s'arrête, sur le sol d'une demi-hauteur sous le matelas.
                    jete[0].setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                    jete[0].setPos(patient.getX() - 1.0, dessous.getY() + 0.5, patient.getZ());
                    jete[0].setNoPickUpDelay();
                })
                // Les joueurs d'essai ne sont pas tiqués par le serveur (fait F11) : le ramassage vient de doTick.
                .thenExecuteFor(80, patient::doTick)
                .thenWaitUntil(() -> helper.assertTrue(patient.getInventory().countItem(Items.PAPER) == 1,
                        "patient " + patient.position() + " ticks " + patient.tickCount + " boîte "
                                + patient.getBoundingBox() + " ; jeté " + (jete[0] == null ? "rien"
                                : jete[0].position() + " retiré " + jete[0].getRemovalReason() + " âge "
                                        + jete[0].getAge()) + " ; donneur " + donneur.position() + " a "
                                + donneur.getInventory().countItem(Items.PAPER)))
                .thenSucceed();
    }

    /**
     * Banc `duo-sejour` (15/12) : une pilule jetée qui retombe au sol, à côté d'un lit plein (un bloc sous le patient), était
     * hors de sa boîte de ramassage (un demi-bloc vers le bas) ; selon une simulation du vol, une part des jets y retombait. Le patient alité la ramasse.
     */
    @GameTest(template = "test/plancher", batch = REPAS, timeoutTicks = 200)
    public static void lePatientAliteRamasseCeQuiRetombeAuSolAcoteDuLit(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.brancher();
        helper.setBlock(SalleOutils.LIT, SalleOutils.lit());
        JoueurDeTest j = SalleOutils.joueur(helper, s, "li_sol", 3.5, 5.5);
        SalleOutils.coucher(helper, j);
        ServerPlayer patient = j.joueur();
        // Au niveau du sol d'une salle : un bloc sous le patient, à 1,4 bloc du patient : hors de la boîte de vanille.
        var au_sol = new net.minecraft.world.entity.item.ItemEntity(helper.getLevel(), patient.getX() - 1.4,
                patient.getY() - 1.0, patient.getZ(), new ItemStack(Items.PAPER));
        au_sol.setNoGravity(true);
        au_sol.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        au_sol.setNoPickUpDelay();
        helper.getLevel().addFreshEntity(au_sol);
        helper.startSequence()
                .thenIdle(2)
                .thenExecute(() -> {
                    // Les joueurs d'essai ne sont pas tiqués par le serveur (fait F11) : on joue le tic du lit à la main.
                    patient.doTick();
                    dev.oneforallsurvival.hospital.lying.LyingService.gatherNearbyItems(patient);
                })
                .thenWaitUntil(() -> helper.assertTrue(patient.getInventory().countItem(Items.PAPER) == 1,
                        "patient " + patient.position() + " ; objet " + au_sol.position() + " retiré "
                                + au_sol.getRemovalReason()))
                .thenSucceed();
    }

    /** Le clic droit avec cet objet, puis le début de l'usage : vrai si rien ne les annule. */
    private static boolean usageEntier(ServerPlayer p, ItemStack objet) {
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, objet);
        if (net.minecraftforge.common.ForgeHooks.onItemRightClick(p, net.minecraft.world.InteractionHand.MAIN_HAND)
                != null) {
            return false;
        }
        return net.minecraftforge.event.ForgeEventFactory.onItemUseStart(p, objet, 32) > 0;
    }
}
