package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.CarePackets;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneRegistry;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Ce qu'un joueur à terre ne fait plus (lot M2, tâche 1) : se servir d'un objet, frapper, poser ou casser un bloc,
 * interagir avec une entité, continuer un usage commencé, soigner. Le téléphone du mod reste permis (Q4). Les mobs
 * perdent leur cible et ne la reprennent pas. Chaque geste passe par le vrai chemin du serveur (mode de jeu, joueur),
 * avec un témoin debout pour ceux qui le permettent.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class ATerreGestesGameTests {

    private static final String LOT = "medecin_aterre_gestes";

    private ATerreGestesGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    /** Un joueur d'essai mis à terre par le coup d'un autre. */
    private static ServerPlayer aTerre(GameTestHelper helper, SoinsGameTests.Scene s, String nom, double x, double z) {
        ServerPlayer victime = BlesseGameTests.joueur(s, nom, x, z).joueur();
        ServerPlayer agresseur = BlesseGameTests.joueur(s, nom + "_agr", 6.5, 6.5).joueur();
        ATerreGameTests.coupMortel(helper, agresseur, victime);
        ATerreGameTests.estATerre(helper, victime, nom);
        return victime;
    }

    private static BlockHitResult surLeSol(GameTestHelper helper, int x, int z) {
        BlockPos sol = helper.absolutePos(new BlockPos(x, 0, z));
        return new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false);
    }

    /** Clic droit avec un objet : refusé, la pile reste entière ; un joueur debout, lui, lance sa boule de neige. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unObjetEnMainEstRefuse(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer debout = BlesseGameTests.joueur(s, "ge_debout", 5.5, 2.5).joueur();
            SoinsReservesGameTests.enMain(debout, new ItemStack(Items.SNOWBALL, 16));
            helper.assertTrue(SoinsReservesGameTests.utiliser(debout).consumesAction()
                    && debout.getMainHandItem().getCount() == 15, "témoin : un joueur debout lance sa boule de neige");
            ServerPlayer p = aTerre(helper, s, "ge_obj", 2.5, 3.5);
            SoinsReservesGameTests.enMain(p, new ItemStack(Items.SNOWBALL, 16));
            InteractionResult r = SoinsReservesGameTests.utiliser(p);
            helper.assertTrue(!r.consumesAction() && p.getMainHandItem().getCount() == 16, "à terre : pile intacte, geste refusé "
                    + r + " " + p.getMainHandItem());
            SoinsReservesGameTests.enMain(p, new ItemStack(Items.GOLDEN_APPLE, 2));
            SoinsReservesGameTests.utiliser(p);
            helper.assertTrue(!p.isUsingItem() && p.getMainHandItem().getCount() == 2, "pomme : ni mangée ni commencée");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un coup d'un joueur à terre sur un autre joueur n'arrive pas ; le même coup debout arrive. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCoupEstRefuse(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer cible = BlesseGameTests.joueur(s, "ge_cible", 3.5, 2.5).joueur();
            ServerPlayer debout = BlesseGameTests.joueur(s, "ge_cogneur", 4.5, 2.5).joueur();
            debout.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            float avant = BlesseGameTests.somme(cible);
            BlesseGameTests.avecJcJ(helper, () -> {
                cible.invulnerableTime = 0;
                debout.attack(cible);
                return true;
            });
            helper.assertTrue(BlesseGameTests.somme(cible) < avant - 0.01f, "témoin : un joueur debout frappe "
                    + BlesseGameTests.corps(cible));
            BlesseGameTests.soigner(cible);
            ServerPlayer p = aTerre(helper, s, "ge_coup", 2.5, 3.5);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            float intact = BlesseGameTests.somme(cible);
            BlesseGameTests.avecJcJ(helper, () -> {
                cible.invulnerableTime = 0;
                p.attack(cible);
                return true;
            });
            helper.assertTrue(BlesseGameTests.somme(cible) == intact, "à terre : aucun coup ne porte "
                    + BlesseGameTests.corps(cible));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Ni bloc posé (clic droit sur le sol), ni bloc cassé (début et fin du minage) ; un joueur debout, si. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unBlocNiPoseNiCasse(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer debout = BlesseGameTests.joueur(s, "ge_maitre", 5.5, 2.5).joueur();
            SoinsReservesGameTests.enMain(debout, new ItemStack(Items.STONE, 4));
            InteractionResult pose = debout.gameMode.useItemOn(debout, debout.serverLevel(), debout.getMainHandItem(),
                    InteractionHand.MAIN_HAND, surLeSol(helper, 5, 5));
            // Le sol du gabarit n'est pas à la hauteur qu'on croit : la pierre est cherchée sous et sur le sol.
            BlockPos pierre = helper.getBlockState(new BlockPos(5, 1, 5)).is(Blocks.STONE) ? new BlockPos(5, 1, 5)
                    : new BlockPos(5, 0, 5);
            helper.assertTrue(helper.getBlockState(pierre).is(Blocks.STONE), "témoin : un joueur debout pose : " + pose);
            ServerPlayer p = aTerre(helper, s, "ge_bloc", 2.5, 3.5);
            SoinsReservesGameTests.enMain(p, new ItemStack(Items.STONE, 4));
            p.gameMode.useItemOn(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND, surLeSol(helper, 3, 5));
            helper.assertTrue(helper.getBlockState(new BlockPos(3, 1, 5)).isAir()
                    && helper.getBlockState(new BlockPos(3, 0, 5)).isAir() && p.getMainHandItem().getCount() == 4,
                    "à terre : aucun bloc posé");
            BlockPos absolu = helper.absolutePos(pierre);
            helper.assertTrue(!p.gameMode.destroyBlock(absolu) && helper.getBlockState(pierre).is(Blocks.STONE),
                    "à terre : aucun bloc cassé");
            p.gameMode.handleBlockBreakAction(absolu, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK,
                    Direction.UP, p.level().getMaxBuildHeight(), 1);
            helper.assertTrue(helper.getBlockState(pierre).is(Blocks.STONE), "à terre : le minage ne commence pas");
            helper.assertTrue(p.getDestroySpeed(Blocks.STONE.defaultBlockState()) == 0f, "vitesse de minage nulle : "
                    + p.getDestroySpeed(Blocks.STONE.defaultBlockState()));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un villageois : le joueur debout l'interroge (il hoche la tête), le joueur à terre n'a aucune réponse. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneInteractionAvecUnVillageoisEstRefusee(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            Villager villageois = EntityType.VILLAGER.create(helper.getLevel());
            helper.assertTrue(villageois != null, "villageois non créé");
            villageois.moveTo(helper.absoluteVec(new Vec3(4.5, 1, 3.5)));
            helper.getLevel().addFreshEntity(villageois);
            ServerPlayer debout = BlesseGameTests.joueur(s, "ge_cause", 5.5, 2.5).joueur();
            helper.assertTrue(debout.interactOn(villageois, InteractionHand.MAIN_HAND).consumesAction(),
                    "témoin : un joueur debout interagit");
            ServerPlayer p = aTerre(helper, s, "ge_vill", 2.5, 3.5);
            InteractionResult r = p.interactOn(villageois, InteractionHand.MAIN_HAND);
            helper.assertTrue(!r.consumesAction() && p.containerMenu == p.inventoryMenu, "à terre : aucune interaction " + r);
            villageois.discard();
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un usage commencé (nourriture en main) est arrêté à la chute. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unUsageEnCoursEstArreteALaChute(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = BlesseGameTests.joueur(s, "ge_usage", 2.5, 3.5).joueur();
            ServerPlayer agresseur = BlesseGameTests.joueur(s, "ge_usage_agr", 5.5, 3.5).joueur();
            SoinsReservesGameTests.enMain(p, new ItemStack(Items.GOLDEN_APPLE, 2));
            p.startUsingItem(InteractionHand.MAIN_HAND);
            helper.assertTrue(p.isUsingItem(), "témoin : l'usage a commencé");
            ATerreGameTests.coupMortel(helper, agresseur, p);
            ATerreGameTests.estATerre(helper, p, "usage en cours");
            helper.assertTrue(!p.isUsingItem(), "l'usage est arrêté à la chute");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Q4 : le téléphone du mod reste permis à terre (le clic droit n'est pas refusé), et rien d'autre. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leTelephonePeutServirATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = aTerre(helper, s, "ge_tel", 2.5, 3.5);
            ItemStack telephone = new ItemStack(PhoneRegistry.PHONE.get());
            PhoneItem.store(telephone, 1000);
            PhoneItem.ensurePhoneId(telephone);
            SoinsReservesGameTests.enMain(p, telephone);
            InteractionResult r = SoinsReservesGameTests.utiliser(p);
            helper.assertTrue(r.consumesAction(), "le téléphone s'ouvre à terre : " + r);
            helper.assertTrue(DownedService.isDowned(p), "toujours à terre");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * Un soignant à terre ne soigne pas (ni par le clic, ni par le service) ; puis les mobs : un zombie qui visait le
     * joueur perd sa cible à la chute et ne la reprend plus pendant dix secondes, sans le toucher.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 500)
    public static void unSoignantATerreNeSoignePasEtLesMobsOublient(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest victime = BlesseGameTests.joueur(s, "ge_oubli", 2.5, 3.5);
        ServerPlayer p = victime.joueur();
        ServerPlayer agresseur = BlesseGameTests.joueur(s, "ge_oubli_agr", 6.5, 6.5).joueur();
        JoueurDeTest blesse = BlesseGameTests.joueur(s, "ge_blesse", 5.5, 1.5);
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        zombie.moveTo(helper.absoluteVec(new Vec3(5.5, 1, 4.5)));
        zombie.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0.0);
        zombie.setPersistenceRequired();
        helper.getLevel().addFreshEntity(zombie);
        helper.startSequence()
                .thenExecute(() -> zombie.setTarget(p))
                .thenExecute(() -> {
                    helper.assertTrue(zombie.getTarget() == p, "témoin : le zombie vise le joueur debout");
                    ATerreGameTests.coupMortel(helper, agresseur, p);
                    ATerreGameTests.estATerre(helper, p, "zombie à côté");
                    helper.assertTrue(zombie.getTarget() == null, "le zombie perd sa cible à la chute : " + zombie.getTarget());
                    zombie.setTarget(p);
                    helper.assertTrue(zombie.getTarget() == null, "il ne la reprend pas à la demande : " + zombie.getTarget());
                    zombie.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(1000.0);
                    p.invulnerableTime = 0;
                    helper.assertTrue(!zombie.doHurtTarget(p), "son coup est annulé");
                    // Le soignant à terre : un blessé à côté, un soin de premiers secours en main.
                    List<PartState> avant = FirstAidBody.parts(blesse.joueur());
                    FirstAidBody.set(blesse.joueur(), EnumPlayerPart.LEFT_ARM, 1f);
                    SoinsReservesGameTests.enMain(p, SoinsReservesGameTests.pile(SoinsGameTests.TEST_FIRST_AID, 3));
                    p.setShiftKeyDown(true);
                    SoinsReservesGameTests.regarder(p, blesse.joueur());
                    victime.soinsOuvertsRecus();
                    SoinsReservesGameTests.utiliser(p);
                    List<CarePackets.Open> ouverts = victime.soinsOuvertsRecus();
                    helper.assertTrue(ouverts.isEmpty() && !TreatmentService.open(p, blesse.joueur(),
                            InteractionHand.MAIN_HAND) && TreatmentService.running(victime.uuid()).isEmpty(),
                            "un soignant à terre ne soigne pas : " + ouverts + " " + avant.size());
                    p.setShiftKeyDown(false);
                })
                .thenIdle(200)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(zombie.getTarget() != p, "dix secondes plus tard : jamais le joueur à terre : "
                                + zombie.getTarget());
                        helper.assertTrue(DownedService.isDowned(p), "toujours à terre : " + BlesseGameTests.corps(p));
                        helper.assertTrue(BlesseGameTests.vie(p, EnumPlayerPart.HEAD) >= 0.99f, "intact : " + BlesseGameTests.corps(p));
                    } finally {
                        zombie.discard();
                        s.ranger();
                    }
                })
                .thenSucceed();
    }
}
