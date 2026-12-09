package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.DownedState;
import dev.oneforallsurvival.medical.MedicalEffects;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRestraints;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.RestraintRules;
import dev.oneforallsurvival.police.StunEffect;
import dev.oneforallsurvival.role.RoleBook;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'état étourdi et la règle commune des contraintes (lot P1, tâche 2). L'étourdi ne frappe pas, ne se sert d'aucun objet,
 * ne court pas, marche à 20 % ; ni le lait ni {@code /effect clear} ne le retirent ; il finit seul. Le menotté (source
 * simulée : les menottes arrivent à la tâche 4) ne fait rien de ses mains, et un jet refusé rend l'objet. Un menotté mis à
 * terre est libéré, et la police n'a aucun geste sur un joueur à terre.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class EtourdiGameTests {

    private static final String LOT = "police_etourdi";

    /** Une source de menottes simulée : les essais d'un lot partagent la même, chacun avec ses joueurs. */
    private static final class FausseSource implements PoliceRestraints.Cuffs {
        final Set<UUID> menottes = ConcurrentHashMap.newKeySet();
        final Map<UUID, Integer> ouvertures = new ConcurrentHashMap<>();

        @Override
        public boolean isCuffed(Player player) {
            return menottes.contains(player.getUUID());
        }

        @Override
        public boolean release(ServerPlayer player) {
            ouvertures.merge(player.getUUID(), 1, Integer::sum);
            return menottes.remove(player.getUUID());
        }
    }

    private static final FausseSource MENOTTES = new FausseSource();

    private EtourdiGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        PoliceRestraints.useCuffs(null);
        MENOTTES.menottes.clear();
        MENOTTES.ouvertures.clear();
        SoinsGameTests.apres(level);
    }

    private static JoueurDeTest joueur(SoinsGameTests.Scene s, String nom, String role, double x, double z) {
        return s.joueur(nom, role, new Vec3(x, 1, z));
    }

    private static ServerPlayer citoyen(SoinsGameTests.Scene s, String nom, double x, double z) {
        return joueur(s, nom, RoleBook.DEFAULT_ROLE_ID, x, z).joueur();
    }

    private static void menotter(ServerPlayer p) {
        PoliceRestraints.useCuffs(MENOTTES);
        MENOTTES.menottes.add(p.getUUID());
    }

    private static Zombie zombie(GameTestHelper helper, double x, double z) {
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        zombie.moveTo(helper.absoluteVec(new Vec3(x, 1, z)));
        zombie.setPersistenceRequired();
        helper.getLevel().addFreshEntity(zombie);
        return zombie;
    }

    private static void enMain(ServerPlayer p, ItemStack pile) {
        SoinsReservesGameTests.enMain(p, pile);
    }

    /** Un coup d'épée par le vrai chemin du serveur ; vrai si la cible a perdu de la vie. */
    private static boolean frappe(ServerPlayer p, Zombie cible) {
        enMain(p, new ItemStack(Items.IRON_SWORD));
        float avant = cible.getHealth();
        cible.invulnerableTime = 0;
        p.attack(cible);
        return cible.getHealth() < avant;
    }

    private static BlockHitResult surLeSol(GameTestHelper helper, int x, int z) {
        BlockPos sol = helper.absolutePos(new BlockPos(x, 0, z));
        return new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false);
    }

    /** La boîte du gabarit (leçon du 15/11 : jamais un rayon, les essais d'un lot tournent côte à côte). */
    private static net.minecraft.world.phys.AABB boite(GameTestHelper helper) {
        BlockPos a = helper.absolutePos(new BlockPos(0, 0, 0));
        BlockPos b = helper.absolutePos(new BlockPos(8, 6, 8));
        return new net.minecraft.world.phys.AABB(a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ());
    }

    private static List<ItemEntity> auSol(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, boite(helper));
    }

    /** Épée sur un zombie : aucun dégât ; pomme dorée : ni mangée ni commencée ; le même geste libre, lui, passe. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unEtourdiNAttaquePasEtNUtiliseRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer libre = citoyen(s, "et_libre", 2.5, 2.5);
            helper.assertTrue(frappe(libre, zombie(helper, 3.5, 2.5)), "témoin : un joueur libre blesse le zombie");
            enMain(libre, new ItemStack(Items.GOLDEN_APPLE, 2));
            SoinsReservesGameTests.utiliser(libre);
            helper.assertTrue(libre.isUsingItem(), "témoin : un joueur libre commence à manger");

            ServerPlayer p = citoyen(s, "et_etourdi", 5.5, 5.5);
            StunEffect.apply(p, 200);
            helper.assertTrue(StunEffect.isStunned(p), "étourdi");
            helper.assertTrue(!frappe(p, zombie(helper, 6.5, 5.5)), "étourdi : le coup n'arrive pas");
            enMain(p, new ItemStack(Items.GOLDEN_APPLE, 2));
            InteractionResult r = SoinsReservesGameTests.utiliser(p);
            helper.assertTrue(!r.consumesAction() && !p.isUsingItem() && p.getMainHandItem().getCount() == 2,
                    "étourdi : la pomme n'est ni mangée ni commencée : " + r + " " + p.getMainHandItem());
            p.startUsingItem(InteractionHand.MAIN_HAND);
            helper.assertTrue(!p.isUsingItem(), "étourdi : un usage ne commence pas non plus");
            enMain(p, new ItemStack(Items.SNOWBALL, 16));
            SoinsReservesGameTests.utiliser(p);
            helper.assertTrue(p.getMainHandItem().getCount() == 16, "étourdi : la boule de neige reste en main");
            p.removeEffect(PoliceRegistry.STUNNED.get());
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Quatre secondes de marche à 20 % puis plus rien : l'effet expire de lui-même (le tic est joué à la main). */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lEtourdiFinitApresSaDuree(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer p = citoyen(s, "et_duree", 2.5, 2.5);
            double marche = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
            StunEffect.apply(p, 80);
            double lent = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
            helper.assertTrue(Math.abs(lent - marche * (1 - RestraintRules.STUNNED_SLOWNESS)) < 1e-6,
                    "marche à 20 % : " + marche + " -> " + lent);
            for (int i = 0; i < 70; i++) {
                p.doTick();
            }
            helper.assertTrue(StunEffect.isStunned(p), "toujours étourdi au tic 70 : " + p.getActiveEffects());
            for (int i = 0; i < 20; i++) {
                p.doTick();
            }
            helper.assertTrue(!StunEffect.isStunned(p), "fini après 90 tics : " + p.getActiveEffects());
            helper.assertTrue(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED) - marche) < 1e-6,
                    "marche rendue : " + p.getAttributeValue(Attributes.MOVEMENT_SPEED));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Le lait, {@code /effect clear} et {@code removeEffect} n'enlèvent pas l'étourdi ; la porte du mod, si. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lEtourdiNeSeRetirePasParLeLaitNiParEffectClear(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = joueur(s, "et_lait", RoleBook.DEFAULT_ROLE_ID, 2.5, 2.5);
            ServerPlayer p = j.joueur();
            StunEffect.apply(p, 400);
            p.addEffect(new MobEffectInstance(MobEffects.LUCK, 400));
            new ItemStack(Items.MILK_BUCKET).finishUsingItem(helper.getLevel(), p);
            helper.assertTrue(StunEffect.isStunned(p) && !p.hasEffect(MobEffects.LUCK),
                    "le lait retire la chance (témoin) mais pas l'étourdi : " + p.getActiveEffects());
            p.addEffect(new MobEffectInstance(MobEffects.LUCK, 400));
            helper.getLevel().getServer().getCommands().performPrefixedCommand(
                    p.createCommandSourceStack().withPermission(2),
                    "effect clear @a[name=" + p.getGameProfile().getName() + "]");
            helper.assertTrue(StunEffect.isStunned(p) && !p.hasEffect(MobEffects.LUCK),
                    "/effect clear retire la chance (témoin) mais pas l'étourdi : " + p.getActiveEffects());
            helper.assertTrue(!p.removeEffect(PoliceRegistry.STUNNED.get()) && StunEffect.isStunned(p),
                    "removeEffect ne le retire pas");
            p.removeAllEffects();
            helper.assertTrue(StunEffect.isStunned(p), "removeAllEffects non plus");
            helper.assertTrue(StunEffect.remove(p) && !StunEffect.isStunned(p), "la porte du mod le retire");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * Un menotté (source simulée) ne fait rien de ses mains : ni coup, ni objet, ni bloc posé ou cassé, ni échange de
     * mains, ni usage commencé, ni jet. Le témoin libre fait chacun de ces gestes.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unMenotteNeFaitRienDeSesMains(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            PoliceRestraints.useCuffs(MENOTTES);
            ServerPlayer libre = citoyen(s, "et_m_libre", 5.5, 2.5);
            ServerPlayer p = citoyen(s, "et_m_menotte", 2.5, 5.5);
            menotter(p);
            helper.assertTrue(PoliceRestraints.level(p) == RestraintRules.Level.CUFFED, "niveau menotté");
            helper.assertTrue(PoliceRestraints.level(libre) == RestraintRules.Level.FREE, "niveau libre du témoin");

            helper.assertTrue(frappe(libre, zombie(helper, 6.5, 2.5)), "témoin : coup");
            helper.assertTrue(!frappe(p, zombie(helper, 3.5, 5.5)), "menotté : aucun coup");

            enMain(libre, new ItemStack(Items.STONE, 4));
            InteractionResult pose = libre.gameMode.useItemOn(libre, libre.serverLevel(), libre.getMainHandItem(),
                    InteractionHand.MAIN_HAND, surLeSol(helper, 5, 5));
            helper.assertTrue(pose.consumesAction() && libre.getMainHandItem().getCount() == 3, "témoin : pose "
                    + pose + " " + libre.getMainHandItem());
            enMain(p, new ItemStack(Items.STONE, 4));
            InteractionResult refuse = p.gameMode.useItemOn(p, p.serverLevel(), p.getMainHandItem(),
                    InteractionHand.MAIN_HAND, surLeSol(helper, 3, 5));
            helper.assertTrue(!refuse.consumesAction() && p.getMainHandItem().getCount() == 4,
                    "menotté : aucun bloc posé " + refuse + " " + p.getMainHandItem());

            BlockPos cible = new BlockPos(4, 2, 1);
            helper.setBlock(cible, Blocks.STONE);
            helper.assertTrue(!p.gameMode.destroyBlock(helper.absolutePos(cible))
                    && helper.getBlockState(cible).is(Blocks.STONE), "menotté : aucun bloc cassé");
            helper.assertTrue(libre.gameMode.destroyBlock(helper.absolutePos(cible))
                    && helper.getBlockState(cible).isAir(), "témoin : le bloc se casse");

            enMain(p, new ItemStack(Items.SNOWBALL, 16));
            SoinsReservesGameTests.utiliser(p);
            helper.assertTrue(p.getMainHandItem().getCount() == 16, "menotté : la boule de neige reste en main");
            enMain(p, new ItemStack(Items.GOLDEN_APPLE, 2));
            p.startUsingItem(InteractionHand.MAIN_HAND);
            helper.assertTrue(!p.isUsingItem(), "menotté : aucun usage ne commence");

            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND));
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.EMERALD));
            p.connection.handlePlayerAction(new ServerboundPlayerActionPacket(
                    ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN));
            helper.assertTrue(p.getMainHandItem().is(Items.DIAMOND) && p.getOffhandItem().is(Items.EMERALD),
                    "menotté : les mains ne s'échangent pas");
            libre.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND));
            libre.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.EMERALD));
            libre.connection.handlePlayerAction(new ServerboundPlayerActionPacket(
                    ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN));
            helper.assertTrue(libre.getMainHandItem().is(Items.EMERALD), "témoin : les mains s'échangent");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * Un jet refusé rend l'objet (E1 : annuler l'événement seul le perdrait) : touche Q (un objet, puis la pile),
     * Ctrl+Q, glisser hors de l'écran. Aucune entité au sol, la pile revient entière dans sa case. Le témoin libre jette.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unJetRefuseRendLObjet(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            ServerPlayer libre = citoyen(s, "et_j_libre", 5.5, 2.5);
            libre.getInventory().selected = 0;
            libre.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 5));
            libre.drop(false);
            helper.assertTrue(auSol(helper).size() == 1 && libre.getInventory().getItem(0).getCount() == 4,
                    "témoin : un joueur libre jette un objet : " + auSol(helper).size());
            auSol(helper).forEach(ItemEntity::discard);

            ServerPlayer p = citoyen(s, "et_j_menotte", 2.5, 5.5);
            menotter(p);
            p.getInventory().selected = 0;
            p.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 5));
            p.drop(false);
            helper.assertTrue(auSol(helper).isEmpty() && p.getInventory().getItem(0).is(Items.DIAMOND)
                    && p.getInventory().getItem(0).getCount() == 5, "Q : un objet revient dans sa case : "
                    + p.getInventory().getItem(0) + " au sol " + auSol(helper).size());
            p.drop(true);
            helper.assertTrue(auSol(helper).isEmpty() && p.getInventory().getItem(0).getCount() == 5,
                    "Ctrl+Q : la pile revient entière : " + p.getInventory().getItem(0) + " au sol "
                            + auSol(helper).size());
            // Hors de l'écran : le clic THROW du menu d'inventaire (case 36 = première case de la barre).
            p.inventoryMenu.clicked(36, 0, ClickType.THROW, p);
            p.inventoryMenu.clicked(36, 1, ClickType.THROW, p);
            helper.assertTrue(auSol(helper).isEmpty() && total(p, Items.DIAMOND) == 5,
                    "glisser hors de l'écran : rien au sol, 5 diamants gardés : " + total(p, Items.DIAMOND) + " au sol "
                            + auSol(helper).size());
            helper.assertTrue(p.getInventory().getItem(0).getCount() == 5, "et dans sa case : "
                    + p.getInventory().getItem(0));
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    private static int total(ServerPlayer p, net.minecraft.world.item.Item objet) {
        int n = 0;
        for (ItemStack pile : p.getInventory().items) {
            if (pile.is(objet)) {
                n += pile.getCount();
            }
        }
        return n;
    }

    /**
     * Le menotté garde ses menottes debout (témoin), mais tombé à terre elles s'ouvrent seules : une ligne
     * {@code UNCUFF_DOWNED} au journal (une seule), un message, et un écran ouvert à ce moment-là est fermé.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void unMenotteMisATerreEstLibere(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = joueur(s, "et_terre", RoleBook.DEFAULT_ROLE_ID, 3.5, 3.5);
        ServerPlayer p = j.joueur();
        menotter(p);
        j.clesRecues();
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> ChestMenu.threeRows(id, inv), Component.literal("coffre")));
        helper.assertTrue(p.containerMenu != p.inventoryMenu, "un écran est ouvert");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(p.containerMenu == p.inventoryMenu,
                        "menotté debout : l'écran est refermé au tic suivant"))
                .thenExecute(() -> {
                    helper.assertTrue(MENOTTES.isCuffed(p) && !MENOTTES.ouvertures.containsKey(p.getUUID()),
                            "debout : les menottes sont gardées");
                    DownedState.put(p, new DownedState(6000, helper.getLevel().getGameTime()));
                    helper.assertTrue(DownedService.isDowned(p), "à terre");
                })
                .thenWaitUntil(() -> helper.assertTrue(!MENOTTES.isCuffed(p), "menottes ouvertes à la mise à terre"))
                .thenIdle(5)
                .thenExecute(() -> {
                    try {
                        List<PoliceJournal.Entry> lignes = PoliceJournal.get(helper.getLevel().getServer()).all().stream()
                                .filter(e -> e.action() == PoliceAction.UNCUFF_DOWNED && p.getUUID().equals(e.target()))
                                .toList();
                        helper.assertTrue(lignes.size() == 1, "une ligne UNCUFF_DOWNED au journal : " + lignes);
                        helper.assertTrue(MENOTTES.ouvertures.get(p.getUUID()) == 1, "ouvertes une seule fois : "
                                + MENOTTES.ouvertures);
                        helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.police.released_downed"),
                                "le joueur est prévenu");
                    } finally {
                        DownedState.clear(p);
                        MedicalEffects.remove(p, MedicalRegistry.DOWNED.get());
                        p.setForcedPose(null);
                        MENOTTES.menottes.remove(p.getUUID());
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /**
     * La police n'a aucun geste sur un joueur à terre : refusé avec un message au policier, rien au journal. Debout, le
     * même joueur est permis (témoin).
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laPoliceNAgitPasSurUnJoueurATerre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest police = joueur(s, "et_pol", RoleBook.POLICE_ROLE_ID, 2.5, 2.5);
            ServerPlayer cible = citoyen(s, "et_cible", 3.5, 2.5);
            int lignes = PoliceJournal.get(helper.getLevel().getServer()).entryCount();
            police.clesRecues();
            helper.assertTrue(PoliceRestraints.mayAct(police.joueur(), cible), "témoin : debout, le geste est permis");
            helper.assertTrue(police.clesRecues().isEmpty(), "témoin : aucun message");
            DownedState.put(cible, new DownedState(6000, helper.getLevel().getGameTime()));
            try {
                helper.assertTrue(!PoliceRestraints.mayAct(police.joueur(), cible), "à terre : aucun geste");
                helper.assertTrue(police.clesRecues().contains("message.oneforallsurvival.police.target_downed"),
                        "le policier est prévenu");
                helper.assertTrue(PoliceJournal.get(helper.getLevel().getServer()).entryCount() == lignes,
                        "rien n'est écrit au journal");
            } finally {
                DownedState.clear(cible);
            }
            helper.assertTrue(PoliceRestraints.mayAct(police.joueur(), cible), "relevé : permis de nouveau");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un étourdi ne court pas et lâche l'objet qu'il utilisait ; un joueur libre garde les deux (témoin). */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void unEtourdiNeCourtPasEtLacheCeQuIlUtilise(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerPlayer libre = citoyen(s, "et_c_libre", 2.5, 2.5);
        ServerPlayer p = citoyen(s, "et_c_etourdi", 5.5, 5.5);
        for (ServerPlayer j : List.of(libre, p)) {
            enMain(j, new ItemStack(Items.GOLDEN_APPLE, 2));
            j.startUsingItem(InteractionHand.MAIN_HAND);
            j.setSprinting(true);
            helper.assertTrue(j.isUsingItem() && j.isSprinting(), "départ : mange et court " + j.getGameProfile().getName());
        }
        StunEffect.apply(p, 200);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!p.isUsingItem() && !p.isSprinting(),
                        "l'étourdi ne mange plus et ne court plus : " + p.isUsingItem() + " " + p.isSprinting()))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(libre.isUsingItem() && libre.isSprinting(), "témoin : le joueur libre continue");
                        StunEffect.remove(p);
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }
}
