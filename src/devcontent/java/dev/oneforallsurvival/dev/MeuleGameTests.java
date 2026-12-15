package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.farm.cellar.CellarRegistry;
import dev.oneforallsurvival.farm.cellar.CheeseStage;
import dev.oneforallsurvival.farm.cellar.CheeseWheelBlock;
import dev.oneforallsurvival.farm.cellar.CheeseWheelBlockEntity;
import dev.oneforallsurvival.farm.cellar.CheeseWheelItem;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** La meule de fromage posée : âge, étages, obscurité, découpe, casse (lot C de l'agriculteur, tâche 3). */
@GameTestHolder("agric")
@PrefixGameTestTemplate(false)
public final class MeuleGameTests {

    private static final String LOT = "agri_meule";
    private static final BlockPos POS = new BlockPos(3, 2, 3);

    private MeuleGameTests() {}

    private static CheeseWheelBlockEntity meule(GameTestHelper helper) {
        helper.setBlock(POS.below(), Blocks.STONE);
        helper.setBlock(POS, CellarRegistry.CHEESE_WHEEL.get());
        CheeseWheelBlockEntity be = (CheeseWheelBlockEntity) helper.getBlockEntity(POS);
        be.settle();
        return be;
    }

    private static void ranger(GameTestHelper helper) {
        helper.setBlock(POS, Blocks.AIR);
        for (Direction d : new Direction[] {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            helper.setBlock(POS.relative(d), Blocks.AIR);
        }
        AABB boite = new AABB(helper.absolutePos(BlockPos.ZERO), helper.absolutePos(new BlockPos(8, 6, 8)));
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, boite).forEach(ItemEntity::discard);
    }

    private static int compte(GameTestHelper helper, net.minecraft.world.item.Item item) {
        AABB boite = new AABB(helper.absolutePos(BlockPos.ZERO), helper.absolutePos(new BlockPos(8, 6, 8)));
        int total = 0;
        for (ItemEntity e : helper.getLevel().getEntitiesOfClass(ItemEntity.class, boite)) {
            if (e.getItem().is(item)) {
                total += e.getItem().getCount();
            }
        }
        return total;
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laMeuleVieillitEtChangeDEtage(GameTestHelper helper) {
        CheeseWheelBlockEntity be = meule(helper);
        try {
            helper.assertTrue(be.stage() == CheeseStage.YOUNG, "jeune à la pose");
            // En plein air : la lumière du ciel est vive, l'âge court à la vitesse normale.
            be.rewind(1000);
            be.settle();
            helper.assertTrue(be.age() >= 1000 && be.age() < 1100, "au jour : âge " + be.age());
            be.rewind(23_000);
            be.settle();
            helper.assertTrue(be.stage() == CheeseStage.AGED, "affinée après un jour : " + be.age());
            helper.assertTrue(helper.getBlockState(POS).getValue(CheeseWheelBlock.STAGE) == CheeseStage.AGED, "le bloc le montre");
            be.rewind(72_000);
            be.settle();
            helper.assertTrue(be.stage() == CheeseStage.OLD, "vieille après quatre jours : " + be.age());
            helper.assertTrue(helper.getBlockState(POS).getValue(CheeseWheelBlock.STAGE) == CheeseStage.OLD, "le bloc le montre");
            helper.succeed();
        } finally {
            ranger(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laCaveVieillitDeuxFoisPlusVite(GameTestHelper helper) {
        helper.setBlock(POS.below(), Blocks.STONE);
        // Une cave : le toit et les quatre côtés en pierre, rien d'autre (aucun bloc spécial).
        for (Direction d : new Direction[] {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            helper.setBlock(POS.relative(d), Blocks.STONE);
        }
        helper.setBlock(POS, CellarRegistry.CHEESE_WHEEL.get());
        CheeseWheelBlockEntity be = (CheeseWheelBlockEntity) helper.getBlockEntity(POS);
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            be.settle();
            long avant = be.age();
            be.rewind(1000);
            be.settle();
            long gagne = be.age() - avant;
            helper.assertTrue(gagne >= 2000 && gagne < 2100, "au sombre : +" + gagne + " pour 1000 ticks");
            ranger(helper);
        }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneMeuleLumineuseNeVieillitPasPlusVite(GameTestHelper helper) {
        helper.setBlock(POS.below(), Blocks.STONE);
        for (Direction d : new Direction[] {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            helper.setBlock(POS.relative(d), Blocks.STONE);
        }
        // Une torche à l'intérieur ne suffit pas : on pose une lampe qui éclaire la cave au-dessus du seuil.
        helper.setBlock(POS, CellarRegistry.CHEESE_WHEEL.get());
        helper.setBlock(POS.north(), Blocks.GLOWSTONE);
        CheeseWheelBlockEntity be = (CheeseWheelBlockEntity) helper.getBlockEntity(POS);
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            be.settle();
            long avant = be.age();
            be.rewind(1000);
            be.settle();
            long gagne = be.age() - avant;
            helper.assertTrue(gagne >= 1000 && gagne < 1100, "éclairée (lumière 15) : +" + gagne + " pour 1000 ticks");
            ranger(helper);
        }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laMeuleSeDecoupeAuCouteauParToutLeMonde(GameTestHelper helper) {
        if (!ModList.get().isLoaded("farmersdelight")) {
            helper.succeed();
            return;
        }
        CheeseWheelBlockEntity be = meule(helper);
        Vec3 ici = helper.absoluteVec(new Vec3(3.5, 1.0, 5.5));
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), "MeuleCitoyen", ici);
        try {
            j.joueur().teleportTo(ici.x, ici.y, ici.z);
            j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
            j.joueur().getInventory().clearContent();
            // Sans couteau : rien ne se détache.
            helper.useBlock(POS, j.joueur());
            helper.assertTrue(helper.getBlockState(POS).getValue(CheeseWheelBlock.CUT) == 0, "sans couteau : intacte");
            ItemStack couteau = new ItemStack(BuiltInRegistries.ITEM.get(new ResourceLocation("farmersdelight:iron_knife")));
            j.joueur().setItemInHand(InteractionHand.MAIN_HAND, couteau);
            for (int i = 1; i <= 3; i++) {
                helper.useBlock(POS, j.joueur());
                helper.assertTrue(helper.getBlockState(POS).getValue(CheeseWheelBlock.CUT) == i, "portion " + i);
            }
            helper.useBlock(POS, j.joueur());
            helper.assertBlockPresent(Blocks.AIR, POS);
            int portions = 0;
            for (ItemStack s : j.joueur().getInventory().items) {
                if (s.is(CellarRegistry.YOUNG_CHEESE.get())) {
                    portions += s.getCount();
                }
            }
            helper.assertTrue(portions == 4, "4 portions jeunes : " + portions);
            helper.assertTrue(couteau.getDamageValue() == 4, "le couteau s'use : " + couteau.getDamageValue());
            // Un citoyen mange sa portion : ouvert à tous.
            j.joueur().getFoodData().setFoodLevel(6);
            ItemStack part = new ItemStack(CellarRegistry.YOUNG_CHEESE.get());
            j.joueur().eat(helper.getLevel(), part);
            helper.assertTrue(j.joueur().getFoodData().getFoodLevel() > 6, "la portion nourrit : " + j.joueur().getFoodData().getFoodLevel());
            helper.succeed();
        } finally {
            j.joueur().closeContainer();
            j.quitter();
            ranger(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void casserUneMeuleNeDupliqueRien(GameTestHelper helper) {
        CheeseWheelBlockEntity be = meule(helper);
        try {
            be.addAge(30_000);
            helper.getLevel().destroyBlock(helper.absolutePos(POS), true);
            AABB boite = new AABB(helper.absolutePos(BlockPos.ZERO), helper.absolutePos(new BlockPos(8, 6, 8)));
            ItemStack rendue = ItemStack.EMPTY;
            for (ItemEntity e : helper.getLevel().getEntitiesOfClass(ItemEntity.class, boite)) {
                if (e.getItem().is(CellarRegistry.CHEESE_WHEEL_ITEM.get())) {
                    rendue = e.getItem();
                }
            }
            helper.assertTrue(!rendue.isEmpty() && CheeseWheelItem.age(rendue) == 30_000, "la meule entière avec son âge");
            helper.assertTrue(compte(helper, CellarRegistry.AGED_CHEESE.get()) == 0, "pas de portions en plus");
            ranger(helper);
            // Entamée : les portions restantes seulement, de l'étage du moment, jamais une meule entière.
            CheeseWheelBlockEntity autre = meule(helper);
            autre.addAge(30_000);
            helper.setBlock(POS, helper.getBlockState(POS).setValue(CheeseWheelBlock.CUT, 1));
            helper.getLevel().destroyBlock(helper.absolutePos(POS), true);
            helper.assertTrue(compte(helper, CellarRegistry.CHEESE_WHEEL_ITEM.get()) == 0, "aucune meule entière rendue");
            helper.assertTrue(compte(helper, CellarRegistry.AGED_CHEESE.get()) == 3, "3 portions affinées restantes : "
                    + compte(helper, CellarRegistry.AGED_CHEESE.get()));
            helper.succeed();
        } finally {
            ranger(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lAgeTraverseUnDechargementEtLObjet(GameTestHelper helper) {
        CheeseWheelBlockEntity be = meule(helper);
        try {
            be.addAge(5000);
            be.rewind(2000);
            CompoundTag etat = be.saveWithFullMetadata();
            helper.setBlock(POS, CellarRegistry.CHEESE_WHEEL.get());
            CheeseWheelBlockEntity revenue = (CheeseWheelBlockEntity) helper.getBlockEntity(POS);
            revenue.load(etat);
            revenue.settle();
            helper.assertTrue(revenue.age() >= 7000 && revenue.age() < 7100, "l'âge et le temps écoulé : " + revenue.age());
            // La meule en objet garde son âge et le rend à la pose.
            ranger(helper);
            helper.setBlock(POS.below(), Blocks.STONE);
            ItemStack objet = new ItemStack(CellarRegistry.CHEESE_WHEEL_ITEM.get());
            CheeseWheelItem.setAge(objet, 50_000);
            Vec3 ici = helper.absoluteVec(new Vec3(3.5, 1.0, 5.5));
            JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), "MeulePose", ici);
            try {
                j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
                BlockPos sol = helper.absolutePos(POS.below());
                BlockHitResult visee = new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false);
                objet.useOn(new UseOnContext(helper.getLevel(), j.joueur(), InteractionHand.MAIN_HAND, objet, visee));
            } finally {
                j.quitter();
            }
            CheeseWheelBlockEntity posee = (CheeseWheelBlockEntity) helper.getBlockEntity(POS);
            helper.assertTrue(posee.age() == 50_000 && posee.stage() == CheeseStage.AGED, "âge de l'objet : " + posee.age());
            helper.succeed();
        } finally {
            ranger(helper);
        }
    }
}
