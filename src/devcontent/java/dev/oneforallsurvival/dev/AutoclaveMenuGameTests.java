package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.sterile.AutoclaveBlockEntity;
import dev.oneforallsurvival.hospital.sterile.AutoclaveMenu;
import dev.oneforallsurvival.hospital.sterile.Sterility;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le menu de l'autoclave (lot M5, tâche 7) : libre à tous (réponse de Killian à la question 3), ses cases ne reçoivent
 * que ce qui est pour elles, les clics majuscules rangent au bon endroit, ses nombres viennent de la machine.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AutoclaveMenuGameTests {

    private static final String LOT = "hopital_autoclave_menu";
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final BlockPos JOUEUR = new BlockPos(1, 1, 3);

    private AutoclaveMenuGameTests() {}

    private static AutoclaveBlockEntity poser(GameTestHelper helper) {
        helper.setBlock(POS, HospitalRegistry.AUTOCLAVE.get());
        return (AutoclaveBlockEntity) helper.getBlockEntity(POS);
    }

    private static JoueurDeTest joueur(GameTestHelper helper, String nom, String role) {
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(Vec3.atBottomCenterOf(JOUEUR)));
        j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        if (role != null) {
            RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), role);
        }
        return j;
    }

    private static void quitter(JoueurDeTest j) {
        if (j != null && j.connecte()) {
            j.quitter();
        }
    }

    /** Ouvre le menu comme le fait le clic droit : par le bloc lui-même. */
    private static AutoclaveMenu ouvrir(GameTestHelper helper, ServerPlayer p) {
        BlockPos abs = helper.absolutePos(POS);
        helper.getLevel().getBlockState(abs).use(helper.getLevel(), p, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false));
        helper.assertTrue(p.containerMenu instanceof AutoclaveMenu, "le menu devait s'ouvrir, vu " + p.containerMenu);
        return (AutoclaveMenu) p.containerMenu;
    }

    /** Libre à tous : un citoyen (rôle par défaut), un médecin et un ingénieur ouvrent tous le menu. */
    @GameTest(template = "test/plancher", batch = LOT, setupTicks = 20, timeoutTicks = 200)
    public static void unCitoyenOuvreLAutoclave(GameTestHelper helper) {
        poser(helper);
        String[] roles = {null, RoleBook.DEFAULT_ROLE_ID, RoleBook.DOCTOR_ROLE_ID, RoleBook.ENGINEER_ROLE_ID};
        for (int i = 0; i < roles.length; i++) {
            JoueurDeTest j = null;
            try {
                j = joueur(helper, "Visiteur" + i, roles[i]);
                ServerPlayer p = j.joueur();
                AutoclaveMenu menu = ouvrir(helper, p);
                helper.assertTrue(menu.slots.size() == AutoclaveBlockEntity.SLOTS + 36,
                        "46 cases attendues, vues " + menu.slots.size() + " (rôle " + roles[i] + ")");
                helper.assertTrue(menu.stillValid(p), "le menu doit être valide près de la machine (rôle " + roles[i] + ")");
            } finally {
                quitter(j);
            }
        }
        helper.succeed();
    }

    /** Les cases d'instruments ne reçoivent que des instruments, la case d'entrée que des bouteilles d'eau potable. */
    @GameTest(template = "test/plancher", batch = LOT, setupTicks = 20, timeoutTicks = 200)
    public static void leMenuRangeChaqueChoseASaPlace(GameTestHelper helper) {
        AutoclaveBlockEntity be = poser(helper);
        be.waterTank().setFluid(new FluidStack(FoodRegistry.POTABLE_WATER.get(), 1250));
        be.inventory().setStackInSlot(7, SterilisationGameTests.instruments().get(0).copy());
        JoueurDeTest j = null;
        try {
            j = joueur(helper, "Rangeur", null);
            ServerPlayer p = j.joueur();
            ItemStack instrument = SterilisationGameTests.instruments().get(0).copy();
            ItemStack sale = instrument.copy();
            Sterility.markDirty(sale);
            p.getInventory().setItem(0, instrument.copy());
            p.getInventory().setItem(1, new ItemStack(Items.STICK, 5));
            p.getInventory().setItem(2, new ItemStack(FoodRegistry.POTABLE_WATER_BOTTLE.get(), 4));
            p.getInventory().setItem(3, new ItemStack(Items.GLASS_BOTTLE, 2));
            p.getInventory().setItem(4, sale.copy());
            AutoclaveMenu menu = ouvrir(helper, p);
            for (int i = 0; i < AutoclaveBlockEntity.INSTRUMENT_SLOTS; i++) {
                helper.assertTrue(menu.getSlot(i).mayPlace(sale) && menu.getSlot(i).mayPlace(instrument)
                                && !menu.getSlot(i).mayPlace(new ItemStack(Items.STICK)),
                        "case " + i + " : les instruments seuls");
            }
            helper.assertTrue(menu.getSlot(AutoclaveBlockEntity.SLOT_BOTTLE_IN).mayPlace(new ItemStack(FoodRegistry.POTABLE_WATER_BOTTLE.get()))
                            && !menu.getSlot(AutoclaveBlockEntity.SLOT_BOTTLE_IN).mayPlace(new ItemStack(Items.GLASS_BOTTLE))
                            && !menu.getSlot(AutoclaveBlockEntity.SLOT_BOTTLE_IN).mayPlace(instrument),
                    "la case d'entrée : l'eau potable en bouteille seule");
            helper.assertTrue(!menu.getSlot(AutoclaveBlockEntity.SLOT_BOTTLE_OUT).mayPlace(new ItemStack(Items.GLASS_BOTTLE)),
                    "la case de sortie ne reçoit rien");
            // Clic majuscule depuis la barre d'action du joueur (dernière tranche : 10 cases de la machine + 27).
            int barre = AutoclaveBlockEntity.SLOTS + 27;
            helper.assertTrue(!menu.quickMoveStack(p, barre).isEmpty(), "l'instrument devait passer dans la machine");
            helper.assertTrue(Sterility.isInstrument(be.inventory().getStackInSlot(7)) && be.inventory().getStackInSlot(7).getCount() == 2,
                    "l'instrument neuf doit s'empiler sur son semblable (case 7), vu " + be.inventory().getStackInSlot(7));
            helper.assertTrue(menu.quickMoveStack(p, barre + 1).isEmpty() && p.getInventory().getItem(1).getCount() == 5,
                    "le bâton ne doit pas passer");
            helper.assertTrue(!menu.quickMoveStack(p, barre + 2).isEmpty(), "les bouteilles pleines devaient passer");
            helper.assertTrue(be.inventory().getStackInSlot(AutoclaveBlockEntity.SLOT_BOTTLE_IN).getCount() == 4,
                    "4 bouteilles pleines attendues en entrée, vues " + be.inventory().getStackInSlot(AutoclaveBlockEntity.SLOT_BOTTLE_IN));
            helper.assertTrue(menu.quickMoveStack(p, barre + 3).isEmpty() && p.getInventory().getItem(3).getCount() == 2,
                    "la bouteille de verre ne doit pas entrer");
            // Un instrument sale ne se mêle pas au neuf : il prend une autre case.
            helper.assertTrue(!menu.quickMoveStack(p, barre + 4).isEmpty(), "l'instrument sale devait passer");
            int caseSale = -1;
            for (int i = 0; i < AutoclaveBlockEntity.INSTRUMENT_SLOTS; i++) {
                if (Sterility.isDirty(be.inventory().getStackInSlot(i))) {
                    caseSale = i;
                }
            }
            helper.assertTrue(caseSale >= 0 && caseSale != 7, "l'instrument sale doit avoir sa propre case, vu " + caseSale);
            // Dépôt à la main d'un instrument dans une case vide, et reprise au clic majuscule.
            int vide = caseSale == 5 ? 6 : 5;
            menu.setCarried(instrument.copy());
            menu.clicked(vide, 0, ClickType.PICKUP, p);
            helper.assertTrue(Sterility.isInstrument(be.inventory().getStackInSlot(vide)) && menu.getCarried().isEmpty(),
                    "dépôt à la main d'un instrument");
            helper.assertTrue(!menu.quickMoveStack(p, vide).isEmpty() && be.inventory().getStackInSlot(vide).isEmpty(),
                    "l'instrument doit ressortir au clic majuscule");
            // Les nombres de l'écran viennent de la machine.
            helper.assertTrue(menu.waterAmount() == 1250 && menu.dirtyCount() == 1 && menu.cycleLength() == HospitalConfig.autoclaveCycleTicks()
                            && menu.waterCost() == HospitalConfig.autoclaveWater() && menu.capacity() == be.energy().getMaxEnergyStored(),
                    "nombres du menu : eau " + menu.waterAmount() + ", sales " + menu.dirtyCount() + ", cycle " + menu.cycleLength()
                            + ", coût " + menu.waterCost());
            // La machine cassée ferme le menu ; une machine reposée au même endroit ne le rouvre pas.
            helper.getLevel().destroyBlock(helper.absolutePos(POS), false);
            helper.assertTrue(!menu.stillValid(p), "le menu doit se fermer quand la machine disparaît");
            helper.setBlock(POS, HospitalRegistry.AUTOCLAVE.get());
            helper.assertTrue(!menu.stillValid(p), "l'ancien menu doit rester invalide devant la machine reposée");
        } finally {
            quitter(j);
        }
        helper.succeed();
    }
}
