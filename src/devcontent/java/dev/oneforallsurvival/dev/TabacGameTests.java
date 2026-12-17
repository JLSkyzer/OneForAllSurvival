package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.explore.ExploreRegistry;
import dev.oneforallsurvival.substance.PipeItem;
import dev.oneforallsurvival.substance.RollUpItem;
import dev.oneforallsurvival.substance.RuinMushrooms;
import dev.oneforallsurvival.substance.SubstanceRegistry;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Lot S1 des substances : cigarette, cigare, pipe (131) et champignon des ruines (129). */
@GameTestHolder("substances")
@PrefixGameTestTemplate(false)
public final class TabacGameTests {

    private TabacGameTests() {}

    private static ServerPlayer smoker(GameTestHelper helper, String name) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name));
        player.getInventory().clearContent();
        BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return player;
    }

    private static void use(ServerPlayer player) {
        ItemStack stack = player.getItemInHand(InteractionHand.MAIN_HAND);
        stack.getItem().use(player.level(), player, InteractionHand.MAIN_HAND);
    }

    /** Une aspiration de deux secondes, relâchée. */
    private static void puff(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        use(player);
        stack.getItem().releaseUsing(stack, player.level(), player, stack.getUseDuration() - 40);
        player.stopUsingItem();
    }

    private static int count(ServerPlayer player, Item item) {
        return player.getInventory().countItem(item);
    }

    @GameTest(template = "test/plancher", batch = "tabac")
    public static void laCigaretteDonneCinqBoufféesEtUnMegot(GameTestHelper helper) {
        ServerPlayer player = smoker(helper, "s1_cigarette");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SubstanceRegistry.CIGARETTE.get(), 3));
        use(player);
        helper.assertTrue(!RollUpItem.lit(player.getMainHandItem()), "allumée sans briquet ni feu");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        use(player);
        ItemStack held = player.getMainHandItem();
        helper.assertTrue(RollUpItem.lit(held) && held.getCount() == 1, "une seule cigarette allumée : " + held);
        helper.assertTrue(count(player, SubstanceRegistry.CIGARETTE.get()) == 3, "les deux autres restent au sac");
        helper.assertTrue(player.getOffhandItem().getDamageValue() == 1, "le briquet doit s'user");
        for (int i = 0; i < 4; i++) {
            puff(player);
        }
        helper.assertTrue(((RollUpItem) held.getItem()).puffsLeft(held) == 1, "une bouffée doit rester");
        puff(player);
        helper.assertTrue(held.isEmpty(), "consumée à la cinquième bouffée : " + held);
        helper.assertTrue(count(player, SubstanceRegistry.CIGARETTE_BUTT.get()) == 1, "un mégot attendu");
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = "tabac")
    public static void leCigareDonneDouzeBoufféesEtSeConsumeSeul(GameTestHelper helper) {
        ServerPlayer player = smoker(helper, "s1_cigare");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SubstanceRegistry.CIGAR.get()));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        use(player);
        ItemStack held = player.getMainHandItem();
        RollUpItem cigar = (RollUpItem) held.getItem();
        helper.assertTrue(cigar.puffsLeft(held) == 12, "douze bouffées : " + cigar.puffsLeft(held));
        // Seul, allumé et tenu : une bouffée part à l'échéance, pas avant.
        cigar.inventoryTick(held, player.level(), player, player.getInventory().selected, true);
        helper.assertTrue(cigar.puffsLeft(held) == 12, "rien avant l'échéance");
        held.getTag().putLong("burnAt", 0);
        cigar.inventoryTick(held, player.level(), player, player.getInventory().selected, true);
        helper.assertTrue(cigar.puffsLeft(held) == 11, "une bouffée consumée seule");
        held.getTag().putLong("burnAt", 0);
        cigar.inventoryTick(held, player.level(), player, 20, false);
        helper.assertTrue(cigar.puffsLeft(held) == 11, "rangé, il ne se consume pas");
        for (int i = 0; i < 11; i++) {
            puff(player);
        }
        helper.assertTrue(held.isEmpty() && count(player, SubstanceRegistry.CIGARETTE_BUTT.get()) == 0,
                "cigare fini sans mégot");
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = "tabac")
    public static void laPipeSeChargeEtDonneHuitBouffées(GameTestHelper helper) {
        ServerPlayer player = smoker(helper, "s1_pipe");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SubstanceRegistry.PIPE.get()));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(SubstanceRegistry.TOBACCO_LEAF.get(), 2));
        use(player);
        helper.assertTrue(PipeItem.puffsLeft(player.getMainHandItem()) == 0, "une feuille fraîche ne charge pas");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(SubstanceRegistry.DRIED_TOBACCO.get(), 2));
        use(player);
        ItemStack pipe = player.getMainHandItem();
        helper.assertTrue(PipeItem.puffsLeft(pipe) == 8 && !PipeItem.lit(pipe), "chargée, pas allumée");
        helper.assertTrue(player.getOffhandItem().getCount() == 1, "un tabac par charge");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        use(player);
        helper.assertTrue(PipeItem.lit(pipe), "allumée au briquet");
        for (int i = 0; i < 8; i++) {
            helper.assertTrue(PipeItem.puffsLeft(pipe) == 8 - i, "bouffée " + i);
            puff(player);
        }
        helper.assertTrue(PipeItem.puffsLeft(pipe) == 0 && !PipeItem.lit(pipe) && pipe.getCount() == 1,
                "vide, éteinte, et gardée");
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = "tabac")
    public static void lesRecettesDuTabacSontALaTable(GameTestHelper helper) {
        for (String name : new String[] {"cigarette", "cigar", "pipe"}) {
            ResourceLocation id = new ResourceLocation("oneforallsurvival", name);
            var recipe = helper.getLevel().getRecipeManager().byKey(id);
            helper.assertTrue(recipe.isPresent(), "recette absente : " + name);
            ItemStack result = recipe.get().getResultItem(helper.getLevel().registryAccess());
            helper.assertTrue(result.is(net.minecraft.tags.ItemTags.create(
                    new ResourceLocation("oneforallsurvival", "table_only"))), name + " doit rester à la table");
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = "champignon")
    public static void leChampignonNePousseQuALOmbre(GameTestHelper helper) {
        BlockState mushroom = SubstanceRegistry.RUIN_MUSHROOM.get().defaultBlockState();
        // Une salle close : 5 x 5 de vide sous un toit, murs pleins.
        for (int x = 0; x <= 6; x++) {
            for (int z = 0; z <= 6; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                helper.setBlock(new BlockPos(x, 4, z), Blocks.STONE);
                if (x == 0 || x == 6 || z == 0 || z == 6) {
                    helper.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
                    helper.setBlock(new BlockPos(x, 3, z), Blocks.STONE);
                }
            }
        }
        BlockPos inside = new BlockPos(3, 2, 3);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(mushroom.canSurvive(helper.getLevel(),
                        helper.absolutePos(inside)), "doit tenir à l'ombre"))
                .thenExecute(() -> {
                    helper.assertTrue(!mushroom.canSurvive(helper.getLevel(), helper.absolutePos(inside.above(3))),
                            "ne doit pas tenir en plein jour sur le toit");
                    helper.assertTrue(RuinMushrooms.spread(helper.getLevel(), helper.absolutePos(inside),
                            helper.getLevel().random, 2, 5), "doit naître dans la salle");
                    int found = 0;
                    for (int x = 1; x <= 5; x++) {
                        for (int z = 1; z <= 5; z++) {
                            if (helper.getBlockState(new BlockPos(x, 2, z)).is(mushroom.getBlock())) {
                                found++;
                            }
                        }
                    }
                    helper.assertTrue(found == 1, "un champignon attendu, vu " + found);
                    helper.assertTrue(ExploreRegistry.MECHANISM.get().defaultBlockState().isRandomlyTicking(),
                            "le mécanisme doit recevoir des tics au hasard");
                })
                .thenSucceed();
    }
}
