package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.bench.BenchKind;
import dev.oneforallsurvival.farm.FarmConfig;
import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.food.FoodStamp;
import dev.oneforallsurvival.food.SmokerBlock;
import dev.oneforallsurvival.food.SmokerBlockEntity;
import dev.oneforallsurvival.food.SmokerMenu;
import dev.oneforallsurvival.machine.ElectricMachineBlock;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;

/** Le fumoir à bois (lot B de l'agriculteur, feature 30) : sans courant, quatre emplacements, sel, péremption, établi. */
@GameTestHolder("agrib")
@PrefixGameTestTemplate(false)
public final class FumoirGameTests {

    private static final String LOT = "agri_fumoir";
    private static final BlockPos POS = new BlockPos(3, 2, 3);

    private FumoirGameTests() {}

    private static SmokerBlockEntity fumoir(GameTestHelper helper) {
        helper.setBlock(POS.below(), Blocks.STONE);
        helper.setBlock(POS, FoodRegistry.SMOKER.get());
        return (SmokerBlockEntity) helper.getBlockEntity(POS);
    }

    private static void tics(SmokerBlockEntity be, int n) {
        for (int i = 0; i < n; i++) {
            be.tick();
        }
    }

    private static JoueurDeTest joueur(GameTestHelper helper, String nom) {
        Vec3 ici = helper.absoluteVec(new Vec3(3.5, 2.0, 5.5));
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, ici);
        j.joueur().teleportTo(ici.x, ici.y, ici.z);
        j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
        j.joueur().getInventory().clearContent();
        return j;
    }

    @GameTest(template = "test/plancher", batch = LOT + "_1", timeoutTicks = 200)
    public static void leFumoirBruleDuBoisEtFumeSansCourantPourTous(GameTestHelper helper) {
        SmokerBlockEntity be = fumoir(helper);
        helper.assertTrue(!(helper.getBlockState(POS).getBlock() instanceof ElectricMachineBlock), "aucune machine électrique");
        be.inventory().setStackInSlot(0, new ItemStack(Items.BEEF));
        be.inventory().setStackInSlot(1, new ItemStack(Items.COD));
        be.inventory().setStackInSlot(2, new ItemStack(Items.COOKED_SALMON));
        be.inventory().setStackInSlot(3, new ItemStack(Items.COOKED_CHICKEN));
        // Sans bois : rien ne bouge, et rien n'est éteint ni perdu.
        tics(be, 100);
        helper.assertTrue(be.progress(0) == 0 && !helper.getBlockState(POS).getValue(SmokerBlock.LIT), "sans bois : à l'arrêt");
        be.inventory().setStackInSlot(SmokerBlockEntity.SLOT_FUEL, new ItemStack(Items.OAK_LOG, 2));
        tics(be, 10);
        helper.assertTrue(helper.getBlockState(POS).getValue(SmokerBlock.LIT), "allumé : il dégage sa fumée");
        helper.assertTrue(be.inventory().getStackInSlot(SmokerBlockEntity.SLOT_FUEL).getCount() == 1, "une bûche brûlée");
        int duree = FarmConfig.smokeTicks();
        helper.assertTrue(duree >= 3600, "plusieurs minutes (réglable) : " + duree);
        tics(be, duree - 20);
        helper.assertTrue(be.inventory().getStackInSlot(SmokerBlockEntity.SLOT_OUT0).isEmpty(), "lent : rien avant la fin");
        tics(be, 30);
        var sortie = be.inventory();
        helper.assertTrue(sortie.getStackInSlot(4).is(FoodRegistry.SMOKED_MEAT.get()), "bœuf cru : viande fumée " + sortie.getStackInSlot(4));
        helper.assertTrue(sortie.getStackInSlot(5).is(FoodRegistry.SMOKED_FISH.get()), "cabillaud cru : poisson fumé");
        helper.assertTrue(sortie.getStackInSlot(6).is(FoodRegistry.SMOKED_FISH.get()), "saumon cuit : poisson fumé");
        helper.assertTrue(sortie.getStackInSlot(7).is(FoodRegistry.SMOKED_MEAT.get()), "poulet cuit : viande fumée");
        helper.assertTrue(sortie.getStackInSlot(0).isEmpty() && sortie.getStackInSlot(3).isEmpty(), "les aliments sont payés");
        // Plus nourrissant que le séché, et il périme lentement ; les rations n'ont pas de date avant d'être prises.
        int fumee = FoodRegistry.SMOKED_MEAT.get().getFoodProperties().getNutrition();
        int sechee = FoodRegistry.DRIED_MEAT.get().getFoodProperties().getNutrition();
        helper.assertTrue(fumee > sechee, "viande fumée " + fumee + " > séchée " + sechee);
        helper.assertTrue(FoodRegistry.SMOKED_FISH.get().getFoodProperties().getNutrition()
                > FoodRegistry.DRIED_FISH.get().getFoodProperties().getNutrition(), "poisson fumé plus nourrissant");
        helper.assertTrue(FoodStamp.isPerishable(new ItemStack(FoodRegistry.SMOKED_MEAT.get())), "le fumé périme (lentement)");
        helper.assertTrue(new ItemStack(FoodRegistry.SMOKED_MEAT.get()).is(net.minecraft.tags.ItemTags.create(
                new net.minecraft.resources.ResourceLocation("oneforallsurvival", "slow_perishable"))),
                "la viande fumée est dans le tag slow_perishable");
        // Plus rien à fumer : il s'éteint ; le bois restant n'est pas gaspillé.
        tics(be, 5);
        helper.assertTrue(!helper.getBlockState(POS).getValue(SmokerBlock.LIT), "éteint quand il n'y a plus rien à fumer");
        helper.assertTrue(be.inventory().getStackInSlot(SmokerBlockEntity.SLOT_FUEL).getCount() == 1, "bûche gardée");
        // Ouvert à tous : un citoyen l'ouvre.
        JoueurDeTest citoyen = joueur(helper, "FumoirCitoyen");
        try {
            helper.useBlock(POS, citoyen.joueur());
            helper.assertTrue(citoyen.joueur().containerMenu instanceof SmokerMenu, "un citoyen ouvre le fumoir : "
                    + citoyen.joueur().containerMenu);
            citoyen.joueur().closeContainer();
        } finally {
            citoyen.quitter();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT + "_2", timeoutTicks = 200)
    public static void leFumeSaleNePerimeJamaisEtUnAlimentAvarieNEntrePas(GameTestHelper helper) {
        SmokerBlockEntity be = fumoir(helper);
        be.inventory().setStackInSlot(0, new ItemStack(Items.PORKCHOP));
        be.inventory().setStackInSlot(1, new ItemStack(Items.SALMON));
        be.inventory().setStackInSlot(SmokerBlockEntity.SLOT_SALT, new ItemStack(FoodRegistry.SALT.get(), 5));
        be.inventory().setStackInSlot(SmokerBlockEntity.SLOT_FUEL, new ItemStack(Items.OAK_PLANKS, 4));
        tics(be, FarmConfig.smokeTicks() + 5);
        ItemStack viande = be.inventory().getStackInSlot(4);
        ItemStack poisson = be.inventory().getStackInSlot(5);
        helper.assertTrue(viande.is(FoodRegistry.SALTED_SMOKED_MEAT.get()), "viande fumée salée : " + viande);
        helper.assertTrue(poisson.is(FoodRegistry.SALTED_SMOKED_FISH.get()), "poisson fumé salé : " + poisson);
        helper.assertTrue(!FoodStamp.isPerishable(viande) && !FoodStamp.isPerishable(poisson), "le fumé-salé ne périme jamais");
        helper.assertTrue(be.inventory().getStackInSlot(SmokerBlockEntity.SLOT_SALT).getCount() == 3, "un sel par aliment : "
                + be.inventory().getStackInSlot(SmokerBlockEntity.SLOT_SALT));
        // Un aliment avarié n'entre ni par les menus ni par une trémie (face du dessus), et un objet quelconque non plus.
        ItemStack avarie = new ItemStack(Items.BEEF);
        FoodStamp.setStamp(avarie, FoodStamp.now(helper.getLevel()) - 24_000L * 400L);
        IItemHandler dessus = be.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(() -> new IllegalStateException("capacité absente"));
        helper.assertTrue(!dessus.insertItem(0, new ItemStack(Items.STICK), true).isEmpty(), "un bâton n'entre pas");
        helper.assertTrue(dessus.insertItem(0, new ItemStack(Items.BEEF), true).isEmpty(), "un aliment sain entre par le dessus");
        IItemHandler dessous = be.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.DOWN).orElseThrow(() -> new IllegalStateException("capacité absente"));
        helper.assertTrue(dessus.insertItem(0, avarie, true).getCount() == 1, "un aliment avarié n'entre pas : sa date effacée le ferait passer pour frais");
        helper.assertTrue(dessous.getSlots() == 4, "le dessous voit les quatre sorties");
        helper.assertTrue(dessous.extractItem(0, 1, true).is(FoodRegistry.SALTED_SMOKED_MEAT.get()), "le dessous extrait la ration");
        helper.assertTrue(dessous.insertItem(0, new ItemStack(Items.BEEF), true).getCount() == 1, "le dessous ne reçoit rien");
        // Casser le fumoir rend tout : le contenu tombe au sol, rien ne disparaît.
        be.inventory().setStackInSlot(2, new ItemStack(Items.MUTTON, 3));
        helper.setBlock(POS, Blocks.AIR);
        int au_sol = 0;
        for (net.minecraft.world.entity.item.ItemEntity e : helper.getLevel().getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(
                        helper.absolutePos(POS)).inflate(3))) {
            if (e.getItem().is(Items.MUTTON)) {
                au_sol += e.getItem().getCount();
            }
        }
        helper.assertTrue(au_sol == 3, "le mouton cru est tombé au sol : " + au_sol);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT + "_3", timeoutTicks = 100)
    public static void lesRecettesDuLotBPassentParLEtabli(GameTestHelper helper) {
        List<String> resultats = BenchCatalog.current().recipes(BenchKind.byId("farmer")).stream()
                .map(r -> BuiltInRegistries.ITEM.getKey(r.result().getItem()).toString()).toList();
        for (String objet : List.of("feeder", "trough", "wood_smoker")) {
            helper.assertTrue(resultats.contains("oneforallsurvival:" + objet), "à l'établi d'agriculteur : " + objet + " dans " + resultats);
        }
        helper.succeed();
    }
}
