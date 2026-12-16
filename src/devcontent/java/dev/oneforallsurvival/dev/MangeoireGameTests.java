package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.farm.FarmRegistry;
import dev.oneforallsurvival.farm.FeederBlockEntity;
import dev.oneforallsurvival.farm.TroughBlock;
import dev.oneforallsurvival.farm.TroughBlockEntity;
import dev.oneforallsurvival.farm.care.AnimalCare;
import dev.oneforallsurvival.farm.care.AnimalCareRules;
import dev.oneforallsurvival.farm.care.AnimalCareRules.Hunger;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;

/** La mangeoire et l'abreuvoir (lot B de l'agriculteur, feature 28) : rayon, repas, trémie, seau, tuyau, gorgées. */
@GameTestHolder("agrib")
@PrefixGameTestTemplate(false)
public final class MangeoireGameTests {

    private static final String LOT = "agri_mangeoire";
    private static final long NORMAL = AnimalCareRules.DEFAULTS.satedTicks() + 100;
    private static final BlockPos POS = new BlockPos(3, 3, 3);

    private MangeoireGameTests() {}

    private static <E extends Mob> E animal(GameTestHelper helper, EntityType<E> type, double x, double z) {
        E e = helper.spawn(type, new Vec3(x, 2.0, z));
        e.setNoAi(true);
        return e;
    }

    private static FeederBlockEntity mangeoire(GameTestHelper helper) {
        helper.setBlock(POS.below(), Blocks.STONE);
        helper.setBlock(POS, FarmRegistry.FEEDER.get());
        return (FeederBlockEntity) helper.getBlockEntity(POS);
    }

    private static JoueurDeTest joueur(GameTestHelper helper, String nom) {
        Vec3 ici = helper.absoluteVec(new Vec3(5.5, 2.0, 5.5));
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, ici);
        j.joueur().teleportTo(ici.x, ici.y, ici.z);
        j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
        j.joueur().getInventory().clearContent();
        return j;
    }

    private static int total(net.minecraft.world.Container c, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            if (c.getItem(i).is(item)) {
                n += c.getItem(i).getCount();
            }
        }
        return n;
    }

    @GameTest(template = "test/plancher", batch = LOT + "_1", timeoutTicks = 200)
    public static void laMangeoireNourritLesAnimauxDeSonRayon(GameTestHelper helper) {
        FeederBlockEntity m = mangeoire(helper);
        m.setItem(0, new ItemStack(Items.WHEAT, 8));
        m.setItem(1, new ItemStack(Items.WHEAT_SEEDS, 2));
        Cow vache = animal(helper, EntityType.COW, 1.5, 1.5);
        Cow rassasiee = animal(helper, EntityType.COW, 2.5, 5.5);
        Chicken poule = animal(helper, EntityType.CHICKEN, 5.5, 1.5);
        Cow loin = animal(helper, EntityType.COW, 3.5, 3.5);
        loin.teleportTo(helper.absoluteVec(new Vec3(3.5, 2.0, 3.5)).x + 14, helper.absoluteVec(new Vec3(3.5, 2.0, 3.5)).y,
                helper.absoluteVec(new Vec3(3.5, 2.0, 3.5)).z);
        loin.setNoGravity(true);
        AnimalCare.setSinceMeal(vache, NORMAL);
        AnimalCare.setSinceMeal(rassasiee, 100L);
        AnimalCare.setSinceMeal(poule, NORMAL);
        AnimalCare.setSinceMeal(loin, NORMAL);
        int servis = m.serve(helper.getLevel(), helper.absolutePos(POS));
        helper.assertTrue(servis == 2, "deux animaux servis : " + servis);
        helper.assertTrue(AnimalCare.sinceMeal(vache) == 0L, "la vache a mangé du blé");
        helper.assertTrue(AnimalCare.sinceMeal(poule) == 0L, "la poule a mangé des graines");
        helper.assertTrue(AnimalCare.sinceMeal(rassasiee) == 100L, "une rassasiée ne mange pas");
        helper.assertTrue(AnimalCare.sinceMeal(loin) == NORMAL, "hors du rayon de 8 blocs : rien");
        helper.assertTrue(total(m, Items.WHEAT) == 7 && total(m, Items.WHEAT_SEEDS) == 1,
                "un objet par repas, accepté à la main : " + total(m, Items.WHEAT) + " blé, " + total(m, Items.WHEAT_SEEDS) + " graines");
        // Plafond de la mangeoire : au plus 3 animaux toutes les 5 secondes.
        for (int i = 0; i < 5; i++) {
            Cow c = animal(helper, EntityType.COW, 1.5 + i, 6.5);
            AnimalCare.setSinceMeal(c, NORMAL);
        }
        AnimalCare.setSinceMeal(vache, NORMAL);
        m.setItem(2, new ItemStack(Items.WHEAT, 64));
        int dixieme = m.serve(helper.getLevel(), helper.absolutePos(POS));
        helper.assertTrue(dixieme == 3, "trois repas au plus par cycle : " + dixieme);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT + "_2", timeoutTicks = 200)
    public static void unCitoyenRemplitLaMangeoireEtElleResteVivante(GameTestHelper helper) {
        FeederBlockEntity m = mangeoire(helper);
        JoueurDeTest j = joueur(helper, "MangeoireCitoyen");
        try {
            j.joueur().getInventory().items.set(0, new ItemStack(Items.WHEAT, 40));
            j.joueur().getInventory().items.set(1, new ItemStack(Items.STICK, 5));
            j.joueur().openMenu(m);
            var menu = j.joueur().containerMenu;
            helper.assertTrue(menu != j.joueur().inventoryMenu, "la mangeoire s'ouvre à un citoyen");
            // Barre d'action : les cases 54 à 62 du menu à trois rangées (27 de mangeoire, 27 d'inventaire, 9 de barre).
            menu.clicked(27 + 27, 0, ClickType.QUICK_MOVE, j.joueur());
            menu.clicked(27 + 27 + 1, 0, ClickType.QUICK_MOVE, j.joueur());
            helper.assertTrue(total(m, Items.WHEAT) == 40, "le blé est dedans : " + total(m, Items.WHEAT));
            helper.assertTrue(total(m, Items.STICK) == 0, "pas de bâton dans une mangeoire");
            helper.assertTrue(j.joueur().getInventory().items.get(1).getCount() == 5, "le bâton est resté dans la barre");
            j.joueur().closeContainer();
            helper.succeed();
        } finally {
            j.quitter();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT + "_5", timeoutTicks = 100)
    public static void casserLaMangeoireRendToutLeStock(GameTestHelper helper) {
        FeederBlockEntity m = mangeoire(helper);
        m.setItem(0, new ItemStack(Items.WHEAT, 20));
        m.setItem(5, new ItemStack(Items.CARROT, 7));
        helper.setBlock(POS, Blocks.AIR);
        int ble = 0;
        int carotte = 0;
        for (net.minecraft.world.entity.item.ItemEntity e : helper.getLevel().getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(helper.absolutePos(POS)).inflate(3))) {
            if (e.getItem().is(Items.WHEAT)) {
                ble += e.getItem().getCount();
            } else if (e.getItem().is(Items.CARROT)) {
                carotte += e.getItem().getCount();
            }
        }
        helper.assertTrue(ble == 20 && carotte == 7, "rien ne disparait : " + ble + " blé, " + carotte + " carottes");
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT + "_3", timeoutTicks = 300)
    public static void laTremieEtLEntonnoirRemplissentLaMangeoire(GameTestHelper helper) {
        FeederBlockEntity m = mangeoire(helper);
        helper.setBlock(POS.above(), Blocks.HOPPER);
        HopperBlockEntity haut = (HopperBlockEntity) helper.getBlockEntity(POS.above());
        haut.setItem(0, new ItemStack(Items.WHEAT, 4));
        haut.setItem(1, new ItemStack(Items.STICK, 2));
        // Une capacité d'objets, toutes faces (c'est ce que voit l'entonnoir de Create) : dépôt oui, reprise non.
        for (Direction face : Direction.values()) {
            IItemHandler capacite = m.getCapability(ForgeCapabilities.ITEM_HANDLER, face).orElseThrow(
                    () -> new IllegalStateException("pas de capacité d'objets"));
            helper.assertTrue(capacite.isItemValid(0, new ItemStack(Items.WHEAT)), "blé valide, face " + face);
            helper.assertTrue(!capacite.isItemValid(0, new ItemStack(Items.STICK)), "bâton refusé, face " + face);
        }
        IItemHandler capacite = m.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.NORTH).orElseThrow(() -> new IllegalStateException("capacité absente"));
        ItemStack reste = capacite.insertItem(5, new ItemStack(Items.CARROT, 3), false);
        helper.assertTrue(reste.isEmpty() && total(m, Items.CARROT) == 3, "dépôt par la capacité (entonnoir) : " + reste);
        helper.assertTrue(capacite.extractItem(5, 3, false).isEmpty() && total(m, Items.CARROT) == 3, "aucune reprise par la capacité");
        helper.runAfterDelay(70, () -> {
            helper.assertTrue(total(m, Items.WHEAT) == 4, "la trémie a tout déposé : " + total(m, Items.WHEAT));
            helper.assertTrue(haut.getItem(1).getCount() == 2, "le bâton est resté dans la trémie");
            // Une trémie dessous ne reprend rien.
            helper.setBlock(POS.above(), Blocks.AIR);
            helper.setBlock(POS.below(), Blocks.HOPPER);
            helper.runAfterDelay(40, () -> {
                HopperBlockEntity bas = (HopperBlockEntity) helper.getBlockEntity(POS.below());
                helper.assertTrue(bas.isEmpty(), "la trémie du dessous n'a rien repris");
                helper.assertTrue(total(m, Items.WHEAT) == 4, "tout est resté dans la mangeoire");
                helper.succeed();
            });
        });
    }

    @GameTest(template = "test/plancher", batch = LOT + "_4", timeoutTicks = 200)
    public static void lAbreuvoirSeRempliAuSeauEtParTuyauEtLesAnimauxBoivent(GameTestHelper helper) {
        helper.setBlock(POS.below(), Blocks.STONE);
        helper.setBlock(POS, FarmRegistry.TROUGH.get());
        TroughBlockEntity be = (TroughBlockEntity) helper.getBlockEntity(POS);
        JoueurDeTest j = joueur(helper, "AbreuvoirCitoyen");
        try {
            for (int i = 0; i < 8; i++) {
                j.joueur().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
                helper.useBlock(POS, j.joueur());
                helper.assertTrue(j.joueur().getMainHandItem().is(Items.BUCKET), "le seau revient vide, au geste " + i);
            }
            helper.assertTrue(be.tank().getFluidAmount() == TroughBlockEntity.CAPACITY, "huit seaux : " + be.tank().getFluidAmount());
            helper.assertTrue(helper.getBlockState(POS).getValue(TroughBlock.FILL) == 4, "niveau plein affiché");
            // Par tuyau : la capacité de fluide accepte l'eau, jamais la lave, et rien de plus quand c'est plein.
            IFluidHandler tuyau = be.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.UP).orElseThrow(() -> new IllegalStateException("capacité absente"));
            helper.assertTrue(tuyau.fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1000),
                    IFluidHandler.FluidAction.SIMULATE) == 0, "plein : plus rien");
            tuyau.drain(8000, IFluidHandler.FluidAction.EXECUTE);
            helper.assertTrue(helper.getBlockState(POS).getValue(TroughBlock.FILL) == 0, "vide : niveau 0");
            helper.assertTrue(tuyau.fill(new FluidStack(net.minecraft.world.level.material.Fluids.LAVA, 1000),
                    IFluidHandler.FluidAction.EXECUTE) == 0, "pas de lave");
            helper.assertTrue(tuyau.fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 2000),
                    IFluidHandler.FluidAction.EXECUTE) == 2000, "de l'eau par le tuyau");
            // Les animaux d'élevage à portée ont de l'eau, et boivent leur gorgée.
            Chicken a = animal(helper, EntityType.CHICKEN, 1.5, 1.5);
            Chicken b = animal(helper, EntityType.CHICKEN, 5.5, 1.5);
            AnimalCare.setSinceMeal(a, 0L);
            AnimalCare.refresh(helper.getLevel(), a);
            helper.assertTrue(AnimalCare.watered(a) && AnimalCare.hunger(a) == Hunger.SATED, "eau de l'abreuvoir : rassasiée possible");
            int bu = be.drink(helper.getLevel(), helper.absolutePos(POS));
            helper.assertTrue(bu == 40 && be.tank().getFluidAmount() == 1960, "deux animaux, 20 mB chacun : " + bu);
            // Vidé : plus d'eau, jamais pire que normal ; on reprend un seau vide pour le vider à la main.
            be.tank().drain(8000, IFluidHandler.FluidAction.EXECUTE);
            AnimalCare.refresh(helper.getLevel(), a);
            helper.assertTrue(!AnimalCare.watered(a) && AnimalCare.hunger(a) == Hunger.NORMAL, "sans eau : normale, jamais morte");
            helper.assertTrue(a.isAlive() && b.isAlive(), "personne n'est mort de soif");
            helper.succeed();
        } finally {
            j.quitter();
        }
    }
}
