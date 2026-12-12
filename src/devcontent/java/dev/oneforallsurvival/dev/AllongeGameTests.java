package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.lying.HospitalEffects;
import dev.oneforallsurvival.hospital.lying.LyingService;
import dev.oneforallsurvival.hospital.lying.LyingState;
import dev.oneforallsurvival.medical.DownedService;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Allongé (lot M5, tâche 3) : un joueur qui clique la table d'opération à main vide s'y couche (état persistant, effet
 * infini « Allongé », pose couchée forcée) ; il se relève en s'accroupissant, sauf sous anesthésie ; un bloc cassé le
 * relève ; une déconnexion le ramène allongé ou libre ; il n'a plus ni objet, ni coup, ni bloc ; le vide et {@code /kill}
 * le tuent ; ni le lait ni {@code removeAllEffects} ne lui enlèvent son effet. La table est celle d'Hospitals quand le
 * pack est là, un bloc d'essai du tag {@code test_stations} sinon.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AllongeGameTests {

    static final String LOT = "hopital_allonge";

    private static final BlockPos TABLE = new BlockPos(3, 1, 3);

    private AllongeGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    /** La table d'opération d'Hospitals quand le pack est là, un bloc d'essai du tag {@code test_stations} sinon. */
    static Block table() {
        Block vraie = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hospitals", "operating_table"));
        return vraie != null && vraie != Blocks.AIR ? vraie : Blocks.BONE_BLOCK;
    }

    /** Pose la table et branche son geste (les essais d'autres classes débranchent tout). */
    private static void poser(GameTestHelper helper) {
        LyingService.bindTable();
        helper.setBlock(TABLE, table());
    }

    /** Un joueur citoyen debout près de la table. */
    private static JoueurDeTest joueur(SoinsGameTests.Scene s, String nom, double x, double z) {
        return BlesseGameTests.joueur(s, nom, x, z);
    }

    /** Le clic droit à main vide, comme le serveur le traite ; le joueur est ensuite tiqué une fois. */
    private static InteractionResult cliquer(GameTestHelper helper, JoueurDeTest j) {
        return StationsGameTests.clic(helper, j, TABLE, ItemStack.EMPTY, false);
    }

    private static void estAllonge(GameTestHelper helper, ServerPlayer p, String cas) {
        helper.assertTrue(LyingService.isLying(p), "état allongé : " + cas);
        helper.assertTrue(LyingState.get(p).isPresent(), "état persistant : " + cas);
        helper.assertTrue(LyingService.anchor(p).orElse(null) != null
                && LyingService.anchor(p).get().equals(helper.absolutePos(TABLE)), "ancre : " + cas + " "
                + LyingService.anchor(p));
        MobEffectInstance effet = p.getEffect(HospitalRegistry.LYING.get());
        helper.assertTrue(effet != null && effet.isInfiniteDuration(), "effet infini : " + cas + " " + effet);
        helper.assertTrue(p.getForcedPose() == Pose.SLEEPING, "pose couchée forcée : " + p.getForcedPose() + " " + cas);
    }

    private static void estLibre(GameTestHelper helper, ServerPlayer p, String cas) {
        helper.assertTrue(!LyingService.isLying(p) && LyingState.get(p).isEmpty(), "plus d'état : " + cas);
        helper.assertTrue(!p.hasEffect(HospitalRegistry.LYING.get()), "plus d'effet : " + cas);
        helper.assertTrue(p.getForcedPose() == null, "pose libre : " + p.getForcedPose() + " " + cas);
    }

    private static BlockHitResult surLeSol(GameTestHelper helper, int x, int z) {
        BlockPos sol = helper.absolutePos(new BlockPos(x, 0, z));
        return new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false);
    }

    /** Le geste de la table : couché sur elle, pose couchée aussi côté serveur (F3), vivant, au-dessus de la table. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void onSAllongeSurLaTable(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        poser(helper);
        JoueurDeTest j = joueur(s, "al_table", 3.5, 5.5);
        ServerPlayer p = j.joueur();
        // Accroupi, le clic garde son sens ordinaire : rien ne se passe.
        StationsGameTests.clic(helper, j, TABLE, ItemStack.EMPTY, true);
        helper.assertTrue(!LyingService.isLying(p), "accroupi : on ne s'allonge pas");
        InteractionResult r = cliquer(helper, j);
        helper.assertTrue(r.consumesAction(), "le clic est pris : " + r);
        estAllonge(helper, p, "après le clic");
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    p.doTick();
                    estAllonge(helper, p, "10 tics après");
                    helper.assertTrue(p.getPose() == Pose.SLEEPING, "pose réelle côté serveur : " + p.getPose());
                    helper.assertTrue(p.getBbHeight() < 0.5f, "boîte couchée : " + p.getBbHeight());
                    BlockPos haut = helper.absolutePos(TABLE);
                    helper.assertTrue(Math.abs(p.getX() - (haut.getX() + 0.5)) < 0.2
                            && Math.abs(p.getZ() - (haut.getZ() + 0.5)) < 0.2 && p.getY() >= haut.getY() + 0.3
                            && p.getY() <= haut.getY() + 1.2, "sur la table : " + p.position() + " table " + haut);
                    helper.assertTrue(p.isAlive(), "vivant");
                    // Une table occupée refuse un second joueur.
                    JoueurDeTest autre = joueur(s, "al_autre", 3.5, 5.5);
                    cliquer(helper, autre);
                    helper.assertTrue(!LyingService.isLying(autre.joueur()), "la table n'a qu'une place");
                })
                .thenSucceed();
    }

    /** S'accroupir relève, debout à côté de la table ; emporté trop loin, le joueur est libéré aussi. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void accroupiLibere(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        poser(helper);
        JoueurDeTest j = joueur(s, "al_accroupi", 3.5, 5.5);
        ServerPlayer p = j.joueur();
        cliquer(helper, j);
        estAllonge(helper, p, "avant de s'accroupir");
        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    estAllonge(helper, p, "debout, rien ne bouge seul");
                    p.setShiftKeyDown(true);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    estLibre(helper, p, "accroupi");
                    p.setShiftKeyDown(false);
                    BlockPos haut = helper.absolutePos(TABLE);
                    helper.assertTrue(p.level().noCollision(p, p.getBoundingBox()), "relevé hors des blocs : " + p.position());
                    helper.assertTrue(p.distanceToSqr(haut.getX() + 0.5, haut.getY(), haut.getZ() + 0.5) <= 6.25,
                            "relevé près de la table : " + p.position());
                    // Retour sur la table, puis emporté à 6 blocs : libéré sans l'avoir demandé.
                    cliquer(helper, j);
                    estAllonge(helper, p, "recouché");
                    p.teleportTo(helper.getLevel(), p.getX() + 6, p.getY(), p.getZ(), 0f, 0f);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    estLibre(helper, p, "trop loin");
                    helper.assertTrue(p.getX() > helper.absolutePos(TABLE).getX() + 4, "resté où il est : " + p.position());
                })
                .thenSucceed();
    }

    /** Sous anesthésie, s'accroupir ne relève pas ; l'anesthésie levée, il se relève. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void sousAnesthesieOnNeSeLevePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        poser(helper);
        JoueurDeTest j = joueur(s, "al_anes", 3.5, 5.5);
        ServerPlayer p = j.joueur();
        cliquer(helper, j);
        p.addEffect(new MobEffectInstance(HospitalRegistry.ANAESTHETISED.get(), 400, 0, false, false, true));
        p.setShiftKeyDown(true);
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    estAllonge(helper, p, "anesthésié et accroupi");
                    helper.assertTrue(p.hasEffect(HospitalRegistry.ANAESTHETISED.get()), "toujours anesthésié");
                    HospitalEffects.remove(p, HospitalRegistry.ANAESTHETISED.get());
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    estLibre(helper, p, "anesthésie levée, toujours accroupi");
                    p.setShiftKeyDown(false);
                })
                .thenSucceed();
    }

    /** Le bloc qui porte disparaît (ou n'est plus une table) : le joueur se relève, sans rester dans le sol. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unBlocCasseReveille(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        poser(helper);
        JoueurDeTest j = joueur(s, "al_casse", 3.5, 5.5);
        ServerPlayer p = j.joueur();
        cliquer(helper, j);
        estAllonge(helper, p, "avant la casse");
        helper.setBlock(TABLE, Blocks.AIR);
        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    estLibre(helper, p, "table cassée");
                    helper.setBlock(TABLE, table());
                    cliquer(helper, j);
                    estAllonge(helper, p, "recouché");
                    helper.setBlock(TABLE, Blocks.STONE);
                })
                .thenIdle(3)
                .thenExecute(() -> estLibre(helper, p, "la table est devenue de la pierre"))
                .thenSucceed();
    }

    /** Déconnecté couché : il revient allongé si la table est là, libre si elle a disparu entre-temps. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void uneDeconnexionRevientAllongeOuLibre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        poser(helper);
        JoueurDeTest j = joueur(s, "al_retour", 3.5, 5.5);
        cliquer(helper, j);
        estAllonge(helper, j.joueur(), "avant de partir");
        String nom = j.joueur().getGameProfile().getName();
        Vec3 table = helper.absoluteVec(new Vec3(3.5, 1.9, 3.5));
        AtomicReference<JoueurDeTest> retour = new AtomicReference<>();
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    j.quitter();
                    retour.set(JoueurDeTest.rejoindre(helper.getLevel(), nom, table));
                    BlesseGameTests.sansProtectionDEntree(retour.get().joueur());
                    estAllonge(helper, retour.get().joueur(), "retour, table en place");
                    retour.get().quitter();
                    helper.setBlock(TABLE, Blocks.AIR);
                    retour.set(JoueurDeTest.rejoindre(helper.getLevel(), nom, table));
                    BlesseGameTests.sansProtectionDEntree(retour.get().joueur());
                    estLibre(helper, retour.get().joueur(), "retour, table disparue");
                    retour.get().quitter();
                    s.ranger();
                })
                .thenSucceed();
    }

    /** Allongé : un objet, un coup, un bloc posé ou cassé, une autre table : rien ne part. Un joueur debout, lui, le peut. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void lesGestesSontCoupesAllonge(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        poser(helper);
        ServerPlayer debout = joueur(s, "al_debout", 5.5, 5.5).joueur();
        SoinsReservesGameTests.enMain(debout, new ItemStack(Items.SNOWBALL, 16));
        helper.assertTrue(SoinsReservesGameTests.utiliser(debout).consumesAction()
                && debout.getMainHandItem().getCount() == 15, "témoin : un joueur debout lance sa boule de neige");
        JoueurDeTest j = joueur(s, "al_gestes", 3.5, 5.5);
        ServerPlayer p = j.joueur();
        cliquer(helper, j);
        estAllonge(helper, p, "avant les gestes");
        // objet
        SoinsReservesGameTests.enMain(p, new ItemStack(Items.SNOWBALL, 16));
        InteractionResult r = SoinsReservesGameTests.utiliser(p);
        helper.assertTrue(!r.consumesAction() && p.getMainHandItem().getCount() == 16, "objet refusé : " + r + " "
                + p.getMainHandItem());
        SoinsReservesGameTests.enMain(p, new ItemStack(Items.GOLDEN_APPLE, 2));
        SoinsReservesGameTests.utiliser(p);
        helper.assertTrue(!p.isUsingItem() && p.getMainHandItem().getCount() == 2, "pomme : ni mangée ni commencée");
        // bloc posé, bloc cassé
        SoinsReservesGameTests.enMain(p, new ItemStack(Items.STONE, 4));
        p.gameMode.useItemOn(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND, surLeSol(helper, 1, 5));
        helper.assertTrue(helper.getBlockState(new BlockPos(1, 1, 5)).isAir() && p.getMainHandItem().getCount() == 4,
                "aucun bloc posé");
        helper.setBlock(new BlockPos(6, 1, 1), Blocks.STONE);
        BlockPos pierre = helper.absolutePos(new BlockPos(6, 1, 1));
        helper.assertTrue(!p.gameMode.destroyBlock(pierre) && helper.getBlockState(new BlockPos(6, 1, 1)).is(Blocks.STONE),
                "aucun bloc cassé");
        helper.assertTrue(p.getDestroySpeed(Blocks.STONE.defaultBlockState()) == 0f, "vitesse de minage nulle : "
                + p.getDestroySpeed(Blocks.STONE.defaultBlockState()));
        // coup
        ServerPlayer cible = joueur(s, "al_cible", 5.5, 4.5).joueur();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        float avant = BlesseGameTests.somme(cible);
        BlesseGameTests.avecJcJ(helper, () -> {
            cible.invulnerableTime = 0;
            p.attack(cible);
            return true;
        });
        helper.assertTrue(BlesseGameTests.somme(cible) == avant, "aucun coup ne porte " + BlesseGameTests.corps(cible));
        estAllonge(helper, p, "après les gestes");
        helper.succeed();
    }

    /** Le vide et {@code /kill} tuent un joueur allongé, et l'état s'efface avec la mort. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leVideEtKillTuent(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        poser(helper);
        JoueurDeTest jv = joueur(s, "al_vide", 3.5, 5.5);
        ServerPlayer vide = jv.joueur();
        JoueurDeTest tue = joueur(s, "al_kill", 5.5, 5.5);
        cliquer(helper, jv);
        estAllonge(helper, vide, "avant le vide");
        BlesseGameTests.frapper(vide, vide.damageSources().fellOutOfWorld(), 1000f);
        helper.assertTrue(vide.isDeadOrDying(), "le vide tue : " + BlesseGameTests.corps(vide));
        helper.assertTrue(LyingState.get(vide).isEmpty() && vide.getForcedPose() == null, "la mort efface l'état");
        helper.setBlock(TABLE, table());
        StationsGameTests.clic(helper, tue, TABLE, ItemStack.EMPTY, false);
        estAllonge(helper, tue.joueur(), "avant /kill");
        tue.joueur().kill();
        helper.assertTrue(tue.joueur().isDeadOrDying(), "/kill tue");
        helper.assertTrue(LyingState.get(tue.joueur()).isEmpty() && tue.joueur().getForcedPose() == null,
                "la mort efface l'état (kill)");
        helper.succeed();
    }

    /** Ni le lait, ni {@code removeAllEffects}, ni un retrait direct n'enlèvent « Allongé » ni « Anesthésié ». */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void lesPilulesNEnlevantRienAllonge(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        poser(helper);
        JoueurDeTest j = joueur(s, "al_pilules", 3.5, 5.5);
        ServerPlayer p = j.joueur();
        cliquer(helper, j);
        p.addEffect(new MobEffectInstance(HospitalRegistry.ANAESTHETISED.get(), 400, 0, false, false, true));
        p.removeAllEffects();
        p.curePotionEffects(new ItemStack(Items.MILK_BUCKET));
        p.removeEffect(HospitalRegistry.LYING.get());
        p.removeEffect(HospitalRegistry.ANAESTHETISED.get());
        helper.assertTrue(p.hasEffect(HospitalRegistry.LYING.get()), "« Allongé » ne s'enlève pas");
        helper.assertTrue(p.hasEffect(HospitalRegistry.ANAESTHETISED.get()), "« Anesthésié » ne s'enlève pas");
        estAllonge(helper, p, "après les retraits");
        helper.succeed();
    }
}
