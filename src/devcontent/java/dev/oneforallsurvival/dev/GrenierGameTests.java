package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.farm.FarmRegistry;
import dev.oneforallsurvival.food.FoodStamp;
import dev.oneforallsurvival.farm.granary.GranaryBlock;
import dev.oneforallsurvival.farm.granary.GranaryBlockEntity;
import dev.oneforallsurvival.farm.granary.GranaryLedger;
import dev.oneforallsurvival.farm.granary.GranaryMenu;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Le grenier communal, côté serveur (lot A de l'agriculteur, tâche 4). */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class GrenierGameTests {

    private static final String LOT = "agri_grenier";
    private static final BlockPos POS = new BlockPos(3, 2, 3);

    private GrenierGameTests() {}

    private static GranaryBlockEntity grenier(GameTestHelper helper) {
        helper.setBlock(POS.below(), Blocks.STONE);
        helper.setBlock(POS, FarmRegistry.GRANARY.get());
        return (GranaryBlockEntity) helper.getBlockEntity(POS);
    }

    private static JoueurDeTest joueur(GameTestHelper helper, String nom, String role) {
        Vec3 ici = helper.absoluteVec(new Vec3(3.5, 1.0, 5.5));
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, ici);
        j.joueur().teleportTo(ici.x, ici.y, ici.z);
        j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), role);
        j.joueur().getInventory().clearContent();
        return j;
    }

    private static void ranger(GameTestHelper helper, JoueurDeTest j) {
        j.joueur().closeContainer();
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
        j.quitter();
    }

    private static void vider(GameTestHelper helper) {
        if (helper.getBlockEntity(POS) instanceof GranaryBlockEntity g) {
            for (int i = 0; i < g.items().getSlots(); i++) {
                g.items().setStackInSlot(i, ItemStack.EMPTY);
            }
        }
        helper.setBlock(POS, Blocks.AIR);
        AABB boite = new AABB(helper.absolutePos(BlockPos.ZERO), helper.absolutePos(new BlockPos(8, 6, 8)));
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, boite).forEach(ItemEntity::discard);
    }

    private static GranaryMenu ouvrir(GameTestHelper helper, ServerPlayer joueur) {
        helper.assertTrue(GranaryBlock.open(joueur, helper.absolutePos(POS)), "grenier ouvert");
        helper.assertTrue(joueur.containerMenu instanceof GranaryMenu, "menu : " + joueur.containerMenu);
        return (GranaryMenu) joueur.containerMenu;
    }

    private static int total(GranaryBlockEntity g, net.minecraft.world.item.Item item) {
        return g.totals().getOrDefault(item, 0);
    }

    private static List<String> lignes(GranaryBlockEntity g) {
        return g.ledger().newest(0, 100).stream()
                .map(l -> l.actorName() + " " + l.kind() + " " + l.count() + " " + l.itemId()).toList();
    }

    /** La case d'inventaire 0 du menu (la barre d'action). */
    private static int barre(int colonne) {
        return GranaryMenu.PAGE_SLOTS + 27 + colonne;
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void toutLeMondeDeposeDesProduitsDeLaTerreEtRienDAutre(GameTestHelper helper) {
        GranaryBlockEntity g = grenier(helper);
        JoueurDeTest j = joueur(helper, "GrenierDepot", RoleBook.DEFAULT_ROLE_ID);
        try {
            var inv = j.joueur().getInventory();
            inv.items.set(0, new ItemStack(Items.WHEAT, 40));
            inv.items.set(1, new ItemStack(Items.BREAD, 5));
            inv.items.set(2, new ItemStack(Items.STICK, 5));
            inv.items.set(3, new ItemStack(Items.ROTTEN_FLESH, 5));
            GranaryMenu menu = ouvrir(helper, j.joueur());
            for (int i = 0; i < 4; i++) {
                menu.clicked(barre(i), 0, ClickType.QUICK_MOVE, j.joueur());
            }
            helper.assertTrue(total(g, Items.WHEAT) == 40 && total(g, Items.BREAD) == 5, "dépôts : " + g.totals());
            helper.assertTrue(total(g, Items.STICK) == 0 && total(g, Items.ROTTEN_FLESH) == 0, "refusés : " + g.totals());
            helper.assertTrue(lignes(g).equals(List.of("GrenierDepot DEPOSIT 5 minecraft:bread",
                    "GrenierDepot DEPOSIT 40 minecraft:wheat")), "registre : " + lignes(g));
            helper.succeed();
        } finally {
            ranger(helper, j);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void sansDroitAucunGesteNeRetire(GameTestHelper helper) {
        GranaryBlockEntity g = grenier(helper);
        g.items().setStackInSlot(0, new ItemStack(Items.WHEAT, 40));
        g.items().setStackInSlot(1, new ItemStack(Items.WHEAT, 10));
        JoueurDeTest j = joueur(helper, "GrenierSansDroit", RoleBook.DEFAULT_ROLE_ID);
        try {
            GranaryMenu menu = ouvrir(helper, j.joueur());
            j.textesRecus();
            menu.clicked(0, 0, ClickType.PICKUP, j.joueur());
            menu.clicked(0, 1, ClickType.PICKUP, j.joueur());
            menu.clicked(0, 0, ClickType.QUICK_MOVE, j.joueur());
            menu.clicked(0, 2, ClickType.SWAP, j.joueur());
            menu.clicked(0, 40, ClickType.SWAP, j.joueur());
            menu.clicked(0, 0, ClickType.THROW, j.joueur());
            menu.clicked(0, 1, ClickType.THROW, j.joueur());
            // Double clic : un blé en main, sur une case vide du grenier.
            j.joueur().containerMenu.setCarried(new ItemStack(Items.WHEAT, 1));
            menu.clicked(5, 0, ClickType.PICKUP_ALL, j.joueur());
            j.joueur().containerMenu.setCarried(ItemStack.EMPTY);
            // Glisser une pile d'une autre sorte sur la case pleine : un échange, refusé.
            menu.setCarried(new ItemStack(Items.BREAD, 3));
            menu.clicked(0, 0, ClickType.PICKUP, j.joueur());
            helper.assertTrue(menu.getCarried().is(Items.BREAD) && menu.getCarried().getCount() == 3,
                    "l'échange est refusé : " + menu.getCarried());
            menu.setCarried(ItemStack.EMPTY);
            helper.assertTrue(total(g, Items.WHEAT) == 50, "rien n'est sorti : " + g.totals());
            helper.assertTrue(j.joueur().getInventory().countItem(Items.WHEAT) == 0, "rien dans les poches");
            helper.assertTrue(lignes(g).isEmpty(), "registre : " + lignes(g));
            helper.assertTrue(j.textesRecus().toString().contains("message.oneforallsurvival.granary.no_withdraw")
                    || j.composantsRecus().toString().contains("message.oneforallsurvival.granary.no_withdraw"),
                    "le refus se dit");
            helper.succeed();
        } finally {
            ranger(helper, j);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lAgriculteurLeRoleAutoriseEtLeNommeRetirent(GameTestHelper helper) {
        GranaryBlockEntity g = grenier(helper);
        g.items().setStackInSlot(0, new ItemStack(Items.WHEAT, 30));
        JoueurDeTest fermier = joueur(helper, "GrenierFermier", RoleBook.FARMER_ROLE_ID);
        JoueurDeTest autre = joueur(helper, "GrenierAutre", RoleBook.ENGINEER_ROLE_ID);
        try {
            ouvrir(helper, fermier.joueur()).clicked(0, 0, ClickType.QUICK_MOVE, fermier.joueur());
            helper.assertTrue(fermier.joueur().getInventory().countItem(Items.WHEAT) == 30, "le fermier retire");
            helper.assertTrue(lignes(g).equals(List.of("GrenierFermier WITHDRAW 30 minecraft:wheat")), "registre : " + lignes(g));
            fermier.joueur().closeContainer();
            g.items().setStackInSlot(0, new ItemStack(Items.WHEAT, 8));
            GranaryMenu menu = ouvrir(helper, autre.joueur());
            menu.clicked(0, 0, ClickType.QUICK_MOVE, autre.joueur());
            helper.assertTrue(total(g, Items.WHEAT) == 8, "l'ingénieur non autorisé");
            g.allowRole(RoleBook.ENGINEER_ROLE_ID, true);
            menu.broadcastChanges();
            menu.clicked(0, 0, ClickType.QUICK_MOVE, autre.joueur());
            helper.assertTrue(total(g, Items.WHEAT) == 0, "son rôle autorisé, il retire");
            g.allowRole(RoleBook.ENGINEER_ROLE_ID, false);
            g.name(autre.uuid(), "GrenierAutre");
            g.items().setStackInSlot(0, new ItemStack(Items.WHEAT, 4));
            menu.clicked(0, 0, ClickType.QUICK_MOVE, autre.joueur());
            helper.assertTrue(total(g, Items.WHEAT) == 0, "nommé, il retire");
            helper.succeed();
        } finally {
            ranger(helper, fermier);
            ranger(helper, autre);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = "agri_grenier_tremie", timeoutTicks = 200)
    public static void laTremieDeposeEtNeReprendRien(GameTestHelper helper) {
        GranaryBlockEntity g = grenier(helper);
        BlockPos dessus = POS.above();
        BlockPos dessous = POS.below();
        helper.setBlock(dessous, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        helper.setBlock(dessus, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        HopperBlockEntity haut = (HopperBlockEntity) helper.getBlockEntity(dessus);
        haut.setItem(0, new ItemStack(Items.CARROT, 6));
        haut.setItem(1, new ItemStack(Items.STICK, 2));
        helper.runAfterDelay(120, () -> {
            try {
                HopperBlockEntity bas = (HopperBlockEntity) helper.getBlockEntity(dessous);
                helper.assertTrue(total(g, Items.CARROT) == 6, "déposées : " + g.totals());
                helper.assertTrue(haut.getItem(1).getCount() == 2, "le bâton reste dans l'entonnoir");
                helper.assertTrue(bas.isEmpty(), "rien ne sort par le bas");
                helper.assertTrue(lignes(g).equals(List.of(" DEPOSIT 6 minecraft:carrot")), "registre : " + lignes(g));
                helper.assertTrue(g.ledger().newest(0, 1).get(0).automatic(), "noté automatique");
                helper.succeed();
            } finally {
                helper.setBlock(dessus, Blocks.AIR);
                vider(helper);
                helper.setBlock(dessous, Blocks.STONE);
            }
        });
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void ilNeSeCasseQueVide(GameTestHelper helper) {
        GranaryBlockEntity g = grenier(helper);
        g.items().setStackInSlot(70, new ItemStack(Items.WHEAT, 3));
        JoueurDeTest j = joueur(helper, "GrenierCasse", RoleBook.FARMER_ROLE_ID);
        try {
            BlockPos abs = helper.absolutePos(POS);
            j.joueur().gameMode.destroyBlock(abs);
            helper.assertBlockPresent(FarmRegistry.GRANARY.get(), POS);
            j.joueur().gameMode.changeGameModeForPlayer(GameType.CREATIVE);
            j.joueur().gameMode.destroyBlock(abs);
            helper.assertBlockPresent(FarmRegistry.GRANARY.get(), POS);
            helper.assertTrue(helper.getBlockState(POS).getDestroyProgress(j.joueur(), helper.getLevel(), abs) == 0.0F,
                    "aucune progression");
            j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            g.items().setStackInSlot(70, ItemStack.EMPTY);
            helper.assertTrue(helper.getBlockState(POS).getDestroyProgress(j.joueur(), helper.getLevel(), abs) > 0.0F,
                    "vide, il se casse");
            j.joueur().gameMode.destroyBlock(abs);
            helper.assertBlockPresent(Blocks.AIR, POS);
            helper.assertItemEntityPresent(FarmRegistry.GRANARY_ITEM.get(), POS, 2.0D);
            // Retiré par une commande : le contenu tombe.
            GranaryBlockEntity neuf = grenier(helper);
            neuf.items().setStackInSlot(0, new ItemStack(Items.BEETROOT, 7));
            helper.setBlock(POS, Blocks.AIR);
            helper.assertItemEntityPresent(Items.BEETROOT, POS, 2.0D);
            helper.succeed();
        } finally {
            ranger(helper, j);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void toutSeRelit(GameTestHelper helper) {
        GranaryBlockEntity g = grenier(helper);
        g.items().setStackInSlot(100, new ItemStack(Items.WHEAT, 12));
        g.allowRole(RoleBook.DOCTOR_ROLE_ID, true);
        g.allowRole(RoleBook.FARMER_ROLE_ID, false);
        java.util.UUID id = java.util.UUID.nameUUIDFromBytes("GrenierRelu".getBytes());
        g.name(id, "Relu");
        g.record(id, "Relu", GranaryLedger.Kind.DEPOSIT, Items.WHEAT, 12);
        try {
            CompoundTag tag = g.saveWithoutMetadata();
            GranaryBlockEntity relu = new GranaryBlockEntity(g.getBlockPos(), g.getBlockState());
            relu.setLevel(helper.getLevel());
            relu.load(tag);
            helper.assertTrue(relu.items().getStackInSlot(100).getCount() == 12 && relu.items().getSlots() == 108, "cases");
            helper.assertTrue(relu.allowedRoles().equals(java.util.Set.of(RoleBook.DOCTOR_ROLE_ID)), "rôles : " + relu.allowedRoles());
            helper.assertTrue("Relu".equals(relu.named().get(id)), "nommés");
            helper.assertTrue(relu.ledger().size() == 1, "registre");
            helper.succeed();
        } finally {
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void sansDroitOnCompleteQuandMemeUnePile(GameTestHelper helper) {
        GranaryBlockEntity g = grenier(helper);
        g.items().setStackInSlot(0, new ItemStack(Items.WHEAT, 32));
        JoueurDeTest j = joueur(helper, "GrenierComplete", RoleBook.DEFAULT_ROLE_ID);
        try {
            GranaryMenu menu = ouvrir(helper, j.joueur());
            menu.setCarried(new ItemStack(Items.WHEAT, 32));
            menu.clicked(0, 1, ClickType.PICKUP, j.joueur());
            helper.assertTrue(total(g, Items.WHEAT) == 33, "clic droit : un seul, " + g.totals());
            menu.clicked(0, 0, ClickType.PICKUP, j.joueur());
            helper.assertTrue(total(g, Items.WHEAT) == 64 && menu.getCarried().isEmpty(), "complétée : " + g.totals());
            helper.succeed();
        } finally {
            ranger(helper, j);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void onNEchangePasDuRassisContreDuFrais(GameTestHelper helper) {
        GranaryBlockEntity g = grenier(helper);
        ItemStack frais = new ItemStack(Items.BREAD, 20);
        frais.getOrCreateTag().putInt("essai", 2);
        ItemStack rassis = new ItemStack(Items.BREAD, 20);
        rassis.getOrCreateTag().putInt("essai", 1);
        g.items().setStackInSlot(0, frais.copy());
        JoueurDeTest j = joueur(helper, "GrenierEchange", RoleBook.FARMER_ROLE_ID);
        try {
            GranaryMenu menu = ouvrir(helper, j.joueur());
            menu.setCarried(rassis.copy());
            menu.clicked(0, 0, ClickType.PICKUP, j.joueur());
            j.joueur().getInventory().items.set(0, rassis.copy());
            menu.clicked(0, 0, ClickType.SWAP, j.joueur());
            helper.assertTrue(ItemStack.matches(g.items().getStackInSlot(0), frais), "le frais reste : "
                    + g.items().getStackInSlot(0).getTag());
            helper.assertTrue(ItemStack.matches(menu.getCarried(), rassis), "le rassis reste en main");
            helper.assertTrue(ItemStack.matches(j.joueur().getInventory().items.get(0), rassis), "et dans la barre");
            menu.setCarried(ItemStack.EMPTY);
            helper.succeed();
        } finally {
            ranger(helper, j);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laDenreeDUnAutomateEstDateeEtUneCommandeNeDoublePas(GameTestHelper helper) {
        GranaryBlockEntity g = grenier(helper);
        g.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(IllegalStateException::new)
                .insertItem(0, new ItemStack(Items.COOKED_BEEF, 3), false);
        helper.assertTrue(FoodStamp.isStamped(g.items().getStackInSlot(0)), "datée : " + g.items().getStackInSlot(0).getTag());
        Clearable.tryClear(g);
        helper.assertTrue(g.isEmpty(), "vidé avant d'être déplacé");
        vider(helper);
        helper.succeed();
    }
}
