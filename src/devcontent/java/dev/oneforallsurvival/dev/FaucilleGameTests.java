package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.quest.Quest;
import dev.oneforallsurvival.economy.quest.QuestBook;
import dev.oneforallsurvival.economy.quest.QuestCategory;
import dev.oneforallsurvival.economy.quest.QuestGenerator;
import dev.oneforallsurvival.economy.quest.QuestService;
import dev.oneforallsurvival.economy.quest.QuestTarget;
import dev.oneforallsurvival.farm.FarmConfig;
import dev.oneforallsurvival.farm.FarmRegistry;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * La faucille et la faux (lot A de l'agriculteur, tâche 3), par le vrai clic droit sur un bloc : cultures mûres
 * seulement, replantées, butin réel, faux réservée, protections et déployeur.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class FaucilleGameTests {

    private static final String LOT = "agri_recolte";

    private FaucilleGameTests() {}

    // --- Le champ --------------------------------------------------------------------------------

    private static BlockState etat(Block bloc, String propriete, int valeur) {
        BlockState state = bloc.defaultBlockState();
        for (Property<?> p : state.getProperties()) {
            if (p instanceof IntegerProperty i && p.getName().equals(propriete)) {
                return state.setValue(i, valeur);
            }
        }
        throw new IllegalStateException("pas de propriété " + propriete + " sur " + bloc);
    }

    private static int age(GameTestHelper helper, BlockPos pos) {
        BlockState state = helper.getBlockState(pos);
        for (Property<?> p : state.getProperties()) {
            if (p instanceof IntegerProperty i && p.getName().equals("age")) {
                return state.getValue(i);
            }
        }
        return -1;
    }

    private static Block mod(String id) {
        return ForgeRegistries.BLOCKS.getValue(new ResourceLocation(id));
    }

    /** Pose sans mise à jour des voisins : la culture ne doit pas sauter avant le geste. */
    private static void poser(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.getLevel().setBlock(helper.absolutePos(pos), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private static void ble(GameTestHelper helper, int x, int z, int age) {
        poser(helper, new BlockPos(x, 1, z), etat(Blocks.FARMLAND, "moisture", 7));
        poser(helper, new BlockPos(x, 2, z), etat(Blocks.WHEAT, "age", age));
    }

    private static void vider(GameTestHelper helper) {
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) {
                for (int y = 3; y >= 1; y--) {
                    helper.getLevel().setBlock(helper.absolutePos(new BlockPos(x, y, z)), Blocks.AIR.defaultBlockState(),
                            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
        butin(helper).forEach(ItemEntity::discard);
    }

    private static List<ItemEntity> butin(GameTestHelper helper) {
        AABB boite = new AABB(helper.absolutePos(BlockPos.ZERO), helper.absolutePos(new BlockPos(8, 6, 8)));
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, boite);
    }

    private static int compte(GameTestHelper helper, Item item) {
        return butin(helper).stream().map(ItemEntity::getItem).filter(s -> s.is(item)).mapToInt(ItemStack::getCount)
                .sum();
    }

    private static Item objet(String id) {
        return BuiltInRegistries.ITEM.get(new ResourceLocation(id));
    }

    // --- Les joueurs ------------------------------------------------------------------------------

    private static JoueurDeTest joueur(GameTestHelper helper, String nom, String role, Item outil) {
        Vec3 ici = helper.absoluteVec(new Vec3(3.5, 3.0, 3.5));
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, ici);
        j.joueur().teleportTo(ici.x, ici.y, ici.z);
        j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        j.joueur().getAbilities().flying = true;
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), role);
        j.joueur().getInventory().clearContent();
        j.joueur().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(outil));
        return j;
    }

    private static void ranger(GameTestHelper helper, JoueurDeTest j) {
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
        j.quitter();
    }

    /** Le vrai clic droit sur la face du dessus, par le chemin du serveur. */
    private static void clic(GameTestHelper helper, ServerPlayer joueur, BlockPos cible) {
        joueur.getCooldowns().removeCooldown(joueur.getMainHandItem().getItem());
        BlockPos abs = helper.absolutePos(cible);
        joueur.gameMode.useItemOn(joueur, helper.getLevel(), joueur.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false));
    }

    // --- Les essais -------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT)
    public static void seulesLesCulturesMuresSontRecolteesEtReplantees(GameTestHelper helper) {
        vider(helper);
        for (int x = 2; x <= 4; x++) {
            for (int z = 2; z <= 4; z++) {
                ble(helper, x, z, 7);
            }
        }
        ble(helper, 2, 2, 5);
        ble(helper, 5, 3, 7);
        JoueurDeTest j = joueur(helper, "FaucilleCitoyen", RoleBook.DEFAULT_ROLE_ID, FarmRegistry.SICKLE.get());
        var maintenant = EconomyClock.now();
        QuestBook book = new QuestBook();
        book.setSeries(QuestGenerator.Series.DAILY, QuestService.today(maintenant), List.of(new Quest("essai_recolte",
                QuestCategory.HARVEST, QuestTarget.parse("minecraft:wheat").orElseThrow(), 64, 10L, 0, false, null)));
        book.setSeries(QuestGenerator.Series.WEEKLY, QuestService.week(maintenant), List.of());
        book.saveTo(j.joueur());
        try {
            clic(helper, j.joueur(), new BlockPos(3, 2, 3));
            helper.assertTrue(age(helper, new BlockPos(2, 2, 2)) == 5, "la culture verte reste : " + age(helper, new BlockPos(2, 2, 2)));
            helper.assertTrue(age(helper, new BlockPos(5, 2, 3)) == 7, "hors de la zone : intacte");
            helper.assertTrue(age(helper, new BlockPos(3, 2, 3)) == 0 && age(helper, new BlockPos(4, 2, 4)) == 0,
                    "replantées");
            helper.assertTrue(compte(helper, Items.WHEAT) == 8, "8 blés : " + compte(helper, Items.WHEAT));
            helper.assertTrue(j.joueur().getMainHandItem().getDamageValue() == 1,
                    "un point d'usure par coup : " + j.joueur().getMainHandItem().getDamageValue());
            helper.assertTrue(j.joueur().getCooldowns().isOnCooldown(FarmRegistry.SICKLE.get()), "répit après le coup");
            int progres = QuestBook.of(j.joueur()).daily().get(0).progress();
            helper.assertTrue(progres == 8, "quête de récolte : " + progres);
            helper.succeed();
        } finally {
            ranger(helper, j);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laFauxEstReserveeAUnAgriculteur(GameTestHelper helper) {
        vider(helper);
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) {
                ble(helper, x, z, 7);
            }
        }
        BlockPos centre = new BlockPos(3, 2, 3);
        BlockPos coin = new BlockPos(1, 2, 5);
        JoueurDeTest citoyen = joueur(helper, "FauxCitoyen", RoleBook.DEFAULT_ROLE_ID, FarmRegistry.SCYTHE.get());
        try {
            citoyen.composantsRecus();
            clic(helper, citoyen.joueur(), centre);
            helper.assertTrue(age(helper, centre) == 7, "un citoyen ne fauche pas");
            helper.assertTrue(citoyen.composantsRecus().toString().contains("message.oneforallsurvival.farmer_only"),
                    "refus annoncé");
        } finally {
            ranger(helper, citoyen);
        }
        FakePlayer faux = FakePlayerFactory.get(helper.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("FauxAutomate".getBytes()),
                        "[AutomateFaux]"));
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(faux.getUUID(), RoleBook.FARMER_ROLE_ID);
        faux.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FarmRegistry.SCYTHE.get()));
        clic(helper, faux, centre);
        helper.assertTrue(age(helper, centre) == 7, "un automate ne fauche pas");
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(faux.getUUID(), RoleBook.DEFAULT_ROLE_ID);
        JoueurDeTest fermier = joueur(helper, "FauxFermier", RoleBook.FARMER_ROLE_ID, FarmRegistry.SCYTHE.get());
        try {
            clic(helper, fermier.joueur(), centre);
            helper.assertTrue(age(helper, centre) == 0 && age(helper, coin) == 0, "5 × 5 fauché");
            helper.succeed();
        } finally {
            ranger(helper, fermier);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesBaiesLeCacaoEtLesVerruesSeRecoltent(GameTestHelper helper) {
        vider(helper);
        BlockPos baies = new BlockPos(2, 2, 3);
        BlockPos cacao = new BlockPos(3, 2, 3);
        BlockPos verrue = new BlockPos(4, 2, 3);
        poser(helper, baies.below(), Blocks.DIRT.defaultBlockState());
        poser(helper, baies, etat(Blocks.SWEET_BERRY_BUSH, "age", 3));
        poser(helper, cacao.north(), Blocks.JUNGLE_LOG.defaultBlockState());
        poser(helper, cacao, etat(Blocks.COCOA, "age", 2).setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
        poser(helper, verrue.below(), Blocks.SOUL_SAND.defaultBlockState());
        poser(helper, verrue, etat(Blocks.NETHER_WART, "age", 3));
        helper.assertTrue(helper.getBlockState(cacao).getBlock() instanceof CocoaBlock, "cacao posé");
        JoueurDeTest j = joueur(helper, "FaucilleVivaces", RoleBook.DEFAULT_ROLE_ID, FarmRegistry.SICKLE.get());
        try {
            clic(helper, j.joueur(), cacao);
            helper.assertBlockPresent(Blocks.SWEET_BERRY_BUSH, baies);
            helper.assertTrue(age(helper, baies) == 1, "le buisson garde ses feuilles : " + age(helper, baies));
            helper.assertBlockPresent(Blocks.COCOA, cacao);
            helper.assertTrue(age(helper, cacao) == 0, "cacao replanté : " + age(helper, cacao));
            helper.assertBlockPresent(Blocks.NETHER_WART, verrue);
            helper.assertTrue(age(helper, verrue) == 0, "verrue replantée : " + age(helper, verrue));
            helper.assertTrue(compte(helper, Items.SWEET_BERRIES) >= 2, "baies : " + compte(helper, Items.SWEET_BERRIES));
            // Une fève et une verrue servent à replanter : il en reste une de moins que la table de butin n'en donne.
            helper.assertTrue(compte(helper, Items.COCOA_BEANS) == 2, "3 fèves moins la semée : " + compte(helper, Items.COCOA_BEANS));
            helper.assertTrue(compte(helper, Items.NETHER_WART) >= 1, "verrues : " + compte(helper, Items.NETHER_WART));
            helper.succeed();
        } finally {
            ranger(helper, j);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leRizEtLaTomateDeFarmersDelight(GameTestHelper helper) {
        vider(helper);
        BlockPos pied = new BlockPos(2, 2, 3);
        BlockPos grappe = pied.above();
        BlockPos tomate = new BlockPos(3, 2, 3);
        poser(helper, pied.below(), Blocks.DIRT.defaultBlockState());
        poser(helper, pied, etat(mod("farmersdelight:rice"), "age", 3));
        poser(helper, grappe, etat(mod("farmersdelight:rice_panicles"), "age", 3));
        poser(helper, tomate.below(), etat(Blocks.FARMLAND, "moisture", 7));
        poser(helper, tomate, etat(mod("farmersdelight:tomatoes"), "age", 3));
        JoueurDeTest j = joueur(helper, "FaucilleDelight", RoleBook.DEFAULT_ROLE_ID, FarmRegistry.SICKLE.get());
        try {
            clic(helper, j.joueur(), pied);
            helper.assertTrue(helper.getBlockState(grappe).isAir(), "la grappe est coupée : " + helper.getBlockState(grappe));
            helper.assertBlockPresent(mod("farmersdelight:rice"), pied);
            helper.assertBlockPresent(mod("farmersdelight:tomatoes"), tomate);
            helper.assertTrue(age(helper, tomate) == 0, "le plant de tomate reste : " + age(helper, tomate));
            helper.assertTrue(compte(helper, objet("farmersdelight:rice_panicle")) >= 1, "panicule de riz");
            helper.assertTrue(compte(helper, objet("farmersdelight:tomato")) >= 1, "tomate");
            helper.succeed();
        } finally {
            ranger(helper, j);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneProtectionGardeSaCulture(GameTestHelper helper) {
        vider(helper);
        ble(helper, 3, 3, 7);
        ble(helper, 4, 3, 7);
        BlockPos garde = helper.absolutePos(new BlockPos(4, 2, 3));
        java.util.function.Consumer<BlockEvent.BreakEvent> protection = e -> {
            if (e.getPos().equals(garde)) {
                e.setCanceled(true);
            }
        };
        MinecraftForge.EVENT_BUS.addListener(protection);
        JoueurDeTest j = joueur(helper, "FaucilleGarde", RoleBook.DEFAULT_ROLE_ID, FarmRegistry.SICKLE.get());
        try {
            clic(helper, j.joueur(), new BlockPos(3, 2, 3));
            helper.assertTrue(age(helper, new BlockPos(3, 2, 3)) == 0, "la case libre est récoltée");
            helper.assertTrue(age(helper, new BlockPos(4, 2, 3)) == 7, "la case protégée ne bouge pas");
            helper.succeed();
        } finally {
            MinecraftForge.EVENT_BUS.unregister(protection);
            ranger(helper, j);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lAgriculteurRecolteUnProduitDePlusEtLaFortuneSApplique(GameTestHelper helper) {
        vider(helper);
        ble(helper, 3, 3, 7);
        FarmConfig.setBonusForTest(1.0D);
        JoueurDeTest citoyen = joueur(helper, "BonusCitoyen", RoleBook.DEFAULT_ROLE_ID, FarmRegistry.SICKLE.get());
        JoueurDeTest fermier = null;
        try {
            clic(helper, citoyen.joueur(), new BlockPos(3, 2, 3));
            helper.assertTrue(compte(helper, Items.WHEAT) == 1, "citoyen : 1 blé : " + compte(helper, Items.WHEAT));
            butin(helper).forEach(ItemEntity::discard);
            ble(helper, 3, 3, 7);
            fermier = joueur(helper, "BonusFermier", RoleBook.FARMER_ROLE_ID, FarmRegistry.SICKLE.get());
            clic(helper, fermier.joueur(), new BlockPos(3, 2, 3));
            helper.assertTrue(compte(helper, Items.WHEAT) == 2, "agriculteur : 2 blés : " + compte(helper, Items.WHEAT));
            ItemStack outil = new ItemStack(FarmRegistry.SICKLE.get());
            helper.assertTrue(Enchantments.BLOCK_FORTUNE.canEnchant(outil), "fortune à l'enclume");
            helper.assertTrue(outil.canApplyAtEnchantingTable(Enchantments.BLOCK_FORTUNE), "fortune à la table");
            helper.assertTrue(!outil.canApplyAtEnchantingTable(Enchantments.SHARPNESS), "pas de tranchant");
            helper.succeed();
        } finally {
            FarmConfig.setBonusForTest(null);
            ranger(helper, citoyen);
            if (fermier != null) {
                ranger(helper, fermier);
            }
            vider(helper);
        }
    }

    /** Avec le pack : un déployeur de Create agit comme un citoyen, la faucille récolte et la faux reste refusée. */
    @GameTest(template = "test/plancher", batch = "agri_deployeur", setupTicks = 20, timeoutTicks = 600)
    public static void unDeployeurAgitCommeUnCitoyen(GameTestHelper helper) {
        if (!ModList.get().isLoaded("create")) {
            helper.succeed();
            return;
        }
        vider(helper);
        Block deployeur = mod("create:deployer");
        Block moteur = mod("create:creative_motor");
        helper.assertTrue(deployeur != null && deployeur != Blocks.AIR && moteur != null && moteur != Blocks.AIR,
                "Create présent");
        BlockPos faucheur = new BlockPos(1, 2, 2);
        BlockPos fauxFaucheur = new BlockPos(1, 2, 5);
        BlockPos ble = faucheur.east(2);
        BlockPos refuse = fauxFaucheur.east(2);
        for (BlockPos pos : List.of(ble, refuse)) {
            ble(helper, pos.getX(), pos.getZ(), 7);
        }
        for (BlockPos pos : List.of(faucheur, fauxFaucheur)) {
            helper.setBlock(pos, PackGameTests.avec(PackGameTests.avec(deployeur.defaultBlockState(), "facing", "east"),
                    "axis_along_first", "false"));
            helper.setBlock(pos.north(), PackGameTests.avec(moteur.defaultBlockState(), "facing", "south"));
        }
        Runnable rendre = () -> {
            for (BlockPos pos : List.of(faucheur, fauxFaucheur)) {
                helper.setBlock(pos, Blocks.AIR);
                helper.setBlock(pos.north(), Blocks.AIR);
            }
            vider(helper);
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(PackGameTests.fauxJoueur(helper.getBlockEntity(faucheur)) != null
                        && PackGameTests.fauxJoueur(helper.getBlockEntity(fauxFaucheur)) != null, "déployeurs pas prêts"))
                .thenExecute(() -> {
                    PackGameTests.fauxJoueur(helper.getBlockEntity(faucheur)).setItemInHand(InteractionHand.MAIN_HAND,
                            new ItemStack(FarmRegistry.SICKLE.get()));
                    PackGameTests.fauxJoueur(helper.getBlockEntity(fauxFaucheur)).setItemInHand(InteractionHand.MAIN_HAND,
                            new ItemStack(FarmRegistry.SCYTHE.get()));
                })
                .thenWaitUntil(() -> helper.assertTrue(age(helper, ble) == 0, "le déployeur à faucille récolte"))
                .thenIdle(60)
                .thenExecute(() -> {
                    int reste = age(helper, refuse);
                    rendre.run();
                    helper.assertTrue(reste == 7, "le déployeur à faux ne récolte pas : " + reste);
                })
                .thenSucceed();
    }
}
