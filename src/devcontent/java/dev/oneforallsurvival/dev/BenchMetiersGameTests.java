package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.bench.BenchKind;
import dev.oneforallsurvival.bench.BenchOrders;
import dev.oneforallsurvival.bench.BenchRecipe;
import dev.oneforallsurvival.bench.BenchTimes;
import dev.oneforallsurvival.bench.OrderResult;
import dev.oneforallsurvival.bench.PlayerWorkshop;
import dev.oneforallsurvival.bench.WorkshopEntry;
import dev.oneforallsurvival.bench.WorkshopSavedData;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Un établi par métier, côté serveur (lot M3, tâche 1). Le catalogue d'essai des deux métiers est installé pour tout le
 * lot : les essais n'ont que leur joueur à eux, donc leurs ateliers.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class BenchMetiersGameTests {

    private static final String LOT = "bench_metiers";
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final Vec3 JOUEUR = new Vec3(2.5, 1.0, 2.5);
    private static final ResourceLocation ING = new ResourceLocation("oneforallsurvival", "test_metier_ing");
    private static final ResourceLocation MED = new ResourceLocation("oneforallsurvival", "test_metier_med");

    private static final ResourceLocation PIECE = new ResourceLocation("oneforallsurvival", "test_machine");

    private static BenchCatalog avant;

    private BenchMetiersGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void installer(ServerLevel level) {
        avant = BenchCatalog.install(BenchCatalog.of(Map.of(
                BenchKind.ENGINEER, List.of(new BenchRecipe(ING, new ItemStack(Items.GOLD_INGOT), List.of(
                        Ingredient.of(Items.IRON_INGOT)), "crafting", 1)),
                BenchKind.DOCTOR, List.of(new BenchRecipe(MED, new ItemStack(Items.PAPER), List.of(
                        Ingredient.of(Items.SUGAR_CANE)), "crafting", 1)))));
    }

    @AfterBatch(batch = LOT)
    public static void rendre(ServerLevel level) {
        if (avant != null) {
            BenchCatalog.install(avant);
            avant = null;
        }
    }

    // --- Routage -------------------------------------------------------------------------------

    private static Recipe<?> sansForme(String nom, Item resultat, Item... ingredients) {
        NonNullList<Ingredient> liste = NonNullList.create();
        for (Item item : ingredients) {
            liste.add(Ingredient.of(item));
        }
        return new ShapelessRecipe(new ResourceLocation("oneforallsurvival", nom), "", CraftingBookCategory.MISC,
                new ItemStack(resultat), liste);
    }

    private static Item oneforall(String nom) {
        return BuiltInRegistries.ITEM.get(new ResourceLocation("oneforallsurvival", nom));
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneRecetteVaAuBonCatalogue(GameTestHelper helper) {
        // Le tag test_bench_doctor, que bench/doctor inclut, porte la boule d'argile : le tag passe avant le mod.
        RecipeManager manager = new RecipeManager();
        manager.replaceRecipes(List.of(sansForme("r_ing", Items.COMPASS, Items.IRON_INGOT),
                sansForme("r_med", Items.PAPER, Items.SUGAR_CANE),
                sansForme("r_tag", Items.CLAY_BALL, Items.CLAY),
                sansForme("r_table", Items.BOWL, Items.OAK_PLANKS),
                sansForme("r_personne", oneforall("engineer_bench"), Items.IRON_INGOT)));
        BenchCatalog catalogue = BenchCatalog.extract(manager, helper.getLevel().registryAccess(),
                Map.of(BenchKind.ENGINEER, Set.of("minecraft"), BenchKind.DOCTOR, Set.of("rien")),
                Set.of(new ResourceLocation("bowl")), Set.of(), Map.of(), new BenchTimes.Params(4, 1, 600));
        helper.assertTrue(ids(catalogue, BenchKind.ENGINEER).equals(List.of("oneforallsurvival:r_ing",
                "oneforallsurvival:r_med")), "ingénieur : " + ids(catalogue, BenchKind.ENGINEER));
        helper.assertTrue(ids(catalogue, BenchKind.DOCTOR).equals(List.of("oneforallsurvival:r_tag")),
                "médecin : " + ids(catalogue, BenchKind.DOCTOR));
        helper.assertTrue(manager.getRecipes().size() == 2, "restent à la table : le bol et l'établi, vu "
                + manager.getRecipes().size());
        helper.assertTrue(catalogue.kindOf(new ResourceLocation("oneforallsurvival", "r_tag")).orElse(null)
                == BenchKind.DOCTOR, "métier de la recette taguée");
        helper.succeed();
    }

    private static List<String> ids(BenchCatalog catalogue, BenchKind kind) {
        return catalogue.recipes(kind).stream().map(r -> r.id().toString()).sorted().toList();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lIngenieurGardeSonCatalogueAvantApres(GameTestHelper helper) {
        // La recette du médecin fabrique un ingrédient de celle de l'ingénieur : comptée dans la complexité de
        // l'ingénieur, elle changerait sa durée.
        Item piece = BuiltInRegistries.ITEM.get(PIECE);
        Recipe<?> duMedecin = sansForme("r_piece", piece, Items.SUGAR_CANE, Items.SUGAR_CANE, Items.SUGAR_CANE);
        Recipe<?> deLIngenieur = sansForme("r_outil", Items.COMPASS, piece, Items.IRON_INGOT);
        BenchTimes.Params params = new BenchTimes.Params(4, 1, 600);
        RecipeManager ancien = new RecipeManager();
        ancien.replaceRecipes(List.of(duMedecin, deLIngenieur));
        // L'ancien code : les seuls mods de l'ingénieur.
        BenchCatalog avantLot = BenchCatalog.extract(ancien, helper.getLevel().registryAccess(), Set.of("minecraft"),
                Set.of(), Set.of(), Map.of(), params);
        RecipeManager nouveau = new RecipeManager();
        nouveau.replaceRecipes(List.of(duMedecin, deLIngenieur));
        BenchCatalog apres = BenchCatalog.extract(nouveau, helper.getLevel().registryAccess(), Map.of(
                BenchKind.ENGINEER, Set.of("minecraft"), BenchKind.DOCTOR, Set.of("oneforallsurvival")),
                Set.of(), Set.of(), Map.of(), params);
        helper.assertTrue(apres.recipes(BenchKind.DOCTOR).size() == 1, "la pièce est au médecin");
        helper.assertTrue(durees(avantLot, BenchKind.ENGINEER).equals(durees(apres, BenchKind.ENGINEER)),
                "ingénieur avant " + durees(avantLot, BenchKind.ENGINEER) + ", après "
                        + durees(apres, BenchKind.ENGINEER));
        helper.succeed();
    }

    private static List<String> durees(BenchCatalog catalogue, BenchKind kind) {
        return catalogue.recipes(kind).stream().map(r -> r.id() + "=" + r.seconds()).sorted().toList();
    }

    // --- Commandes -----------------------------------------------------------------------------

    private static JoueurDeTest joueur(GameTestHelper helper, String nom, String role) {
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(JOUEUR));
        role(helper, j, role);
        j.joueur().getInventory().clearContent();
        j.joueur().getInventory().items.set(0, new ItemStack(Items.IRON_INGOT, 4));
        j.joueur().getInventory().items.set(1, new ItemStack(Items.SUGAR_CANE, 4));
        return j;
    }

    private static void role(GameTestHelper helper, JoueurDeTest j, String role) {
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), role);
    }

    private static PlayerWorkshop atelier(GameTestHelper helper, JoueurDeTest j, BenchKind kind) {
        return WorkshopSavedData.get(helper.getLevel().getServer()).of(j.uuid(), kind);
    }

    private static OrderResult commander(GameTestHelper helper, JoueurDeTest j, BenchKind kind, ResourceLocation id) {
        return BenchOrders.order(j.joueur(), kind, id, 1, helper.absolutePos(POS));
    }

    private static int compte(JoueurDeTest j, Item item) {
        return j.joueur().getInventory().countItem(item);
    }

    private static void ranger(GameTestHelper helper, JoueurDeTest j) {
        for (BenchKind kind : BenchKind.values()) {
            PlayerWorkshop w = atelier(helper, j, kind);
            for (WorkshopEntry e : new ArrayList<>(w.queue())) {
                w.cancel(e.id());
            }
            while (!w.stock().isEmpty()) {
                w.takeFromStock(0, 64);
            }
        }
        role(helper, j, RoleBook.DEFAULT_ROLE_ID);
        j.quitter();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unMedecinCommandeSurLaPaillasse(GameTestHelper helper) {
        JoueurDeTest j = joueur(helper, "MetierMedecin", RoleBook.DOCTOR_ROLE_ID);
        try {
            OrderResult r = commander(helper, j, BenchKind.DOCTOR, MED);
            helper.assertTrue(r == OrderResult.OK, "commande : " + r);
            helper.assertTrue(compte(j, Items.SUGAR_CANE) == 3 && compte(j, Items.IRON_INGOT) == 4, "seule la canne payée");
            helper.assertTrue(atelier(helper, j, BenchKind.DOCTOR).queue().size() == 1, "file du médecin");
            helper.assertTrue(atelier(helper, j, BenchKind.ENGINEER).queue().isEmpty(), "file de l'ingénieur vide");
            helper.succeed();
        } finally {
            ranger(helper, j);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unIngenieurNePeutPasCommanderSurLaPaillasse(GameTestHelper helper) {
        JoueurDeTest j = joueur(helper, "MetierIngenieur", RoleBook.ENGINEER_ROLE_ID);
        try {
            OrderResult r = commander(helper, j, BenchKind.DOCTOR, MED);
            helper.assertTrue(r == OrderResult.WRONG_ROLE, "commande : " + r);
            helper.assertTrue(compte(j, Items.SUGAR_CANE) == 4, "rien prélevé");
            helper.assertTrue(atelier(helper, j, BenchKind.DOCTOR).queue().isEmpty(), "file vide");
            helper.succeed();
        } finally {
            ranger(helper, j);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unPaquetCiteUneRecetteDeLAutreMetier(GameTestHelper helper) {
        JoueurDeTest j = joueur(helper, "MetierForgeur", RoleBook.DOCTOR_ROLE_ID);
        try {
            OrderResult r = commander(helper, j, BenchKind.DOCTOR, ING);
            helper.assertTrue(r == OrderResult.UNKNOWN_RECIPE, "recette d'ingénieur à la paillasse : " + r);
            role(helper, j, RoleBook.ENGINEER_ROLE_ID);
            r = commander(helper, j, BenchKind.ENGINEER, MED);
            helper.assertTrue(r == OrderResult.UNKNOWN_RECIPE, "recette de médecin à l'établi : " + r);
            helper.assertTrue(compte(j, Items.SUGAR_CANE) == 4 && compte(j, Items.IRON_INGOT) == 4, "rien prélevé");
            helper.succeed();
        } finally {
            ranger(helper, j);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void lesDeuxFilesAvancent(GameTestHelper helper) {
        JoueurDeTest j = joueur(helper, "MetierDouble", RoleBook.ENGINEER_ROLE_ID);
        helper.assertTrue(commander(helper, j, BenchKind.ENGINEER, ING) == OrderResult.OK, "ingénieur");
        role(helper, j, RoleBook.DOCTOR_ROLE_ID);
        helper.assertTrue(commander(helper, j, BenchKind.DOCTOR, MED) == OrderResult.OK, "médecin");
        // Une seconde chacune, en parallèle : 20 tics, pas 40.
        helper.runAfterDelay(30, () -> {
            try {
                PlayerWorkshop ing = atelier(helper, j, BenchKind.ENGINEER);
                PlayerWorkshop med = atelier(helper, j, BenchKind.DOCTOR);
                helper.assertTrue(ing.queue().isEmpty() && med.queue().isEmpty(), "les deux files sont finies : "
                        + ing.queue().size() + " et " + med.queue().size());
                helper.assertTrue(ing.stock().size() == 1 && ing.stock().get(0).is(Items.GOLD_INGOT), "stock ingénieur");
                helper.assertTrue(med.stock().size() == 1 && med.stock().get(0).is(Items.PAPER), "stock médecin");
                helper.succeed();
            } finally {
                ranger(helper, j);
            }
        });
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void changerDeRoleGardeLaFile(GameTestHelper helper) {
        JoueurDeTest j = joueur(helper, "MetierChange", RoleBook.ENGINEER_ROLE_ID);
        try {
            helper.assertTrue(commander(helper, j, BenchKind.ENGINEER, ING) == OrderResult.OK, "commande");
            UUID entree = atelier(helper, j, BenchKind.ENGINEER).queue().get(0).id();
            role(helper, j, RoleBook.DOCTOR_ROLE_ID);
            helper.assertTrue(!BenchOrders.cancel(j.joueur(), entree), "sans le rôle, pas d'annulation");
            helper.assertTrue(atelier(helper, j, BenchKind.ENGINEER).queue().size() == 1, "la file reste");
            helper.assertTrue(compte(j, Items.IRON_INGOT) == 3, "rien rendu");
            role(helper, j, RoleBook.ENGINEER_ROLE_ID);
            helper.assertTrue(BenchOrders.cancel(j.joueur(), entree), "rôle retrouvé : annulation");
            helper.assertTrue(compte(j, Items.IRON_INGOT) == 4, "rendu");
            helper.succeed();
        } finally {
            ranger(helper, j);
        }
    }

    // --- Sauvegarde ----------------------------------------------------------------------------

    private static WorkshopEntry entree(Item resultat) {
        return new WorkshopEntry(UUID.randomUUID(), ING, new ItemStack(resultat), List.of(new ItemStack(Items.STICK)),
                List.of(), 100, 0, net.minecraft.world.level.Level.OVERWORLD, POS, false);
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unAncienStockSeRetrouve(GameTestHelper helper) {
        UUID joueur = UUID.randomUUID();
        WorkshopSavedData avantLot = new WorkshopSavedData();
        PlayerWorkshop w = avantLot.of(joueur, BenchKind.ENGINEER);
        w.add(entree(Items.GOLD_INGOT));
        w.addToStock(new ItemStack(Items.EMERALD, 3));
        CompoundTag nbt = avantLot.save(new CompoundTag());
        // Une sauvegarde d'avant le lot n'écrit aucun métier.
        ListTag ateliers = nbt.getList("workshops", Tag.TAG_COMPOUND);
        ateliers.getCompound(0).remove("kind");
        WorkshopSavedData relu = WorkshopSavedData.load(nbt);
        PlayerWorkshop ing = relu.of(joueur, BenchKind.ENGINEER);
        helper.assertTrue(ing.queue().size() == 1 && ing.stock().size() == 1 && ing.stock().get(0).getCount() == 3,
                "file et stock d'avant vont à l'ingénieur");
        PlayerWorkshop med = relu.of(joueur, BenchKind.DOCTOR);
        helper.assertTrue(med.queue().isEmpty() && med.stock().isEmpty(), "rien au médecin");
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void deuxMetiersSeRelisentSansSeMelanger(GameTestHelper helper) {
        UUID joueur = UUID.randomUUID();
        WorkshopSavedData data = new WorkshopSavedData();
        data.of(joueur, BenchKind.ENGINEER).addToStock(new ItemStack(Items.EMERALD));
        PlayerWorkshop med = data.of(joueur, BenchKind.DOCTOR);
        med.add(entree(Items.PAPER));
        med.addToStock(new ItemStack(Items.DIAMOND, 2));
        CompoundTag nbt = data.save(new CompoundTag());
        // Une entrée corrompue dans la file du médecin est ignorée sans emporter le reste.
        ListTag ateliers = nbt.getList("workshops", Tag.TAG_COMPOUND);
        for (int i = 0; i < ateliers.size(); i++) {
            if ("doctor".equals(ateliers.getCompound(i).getString("kind"))) {
                ateliers.getCompound(i).getList("queue", Tag.TAG_COMPOUND).add(new CompoundTag());
            }
        }
        WorkshopSavedData relu = WorkshopSavedData.load(nbt);
        PlayerWorkshop ing = relu.of(joueur, BenchKind.ENGINEER);
        PlayerWorkshop m = relu.of(joueur, BenchKind.DOCTOR);
        helper.assertTrue(ing.queue().isEmpty() && ing.stock().size() == 1 && ing.stock().get(0).is(Items.EMERALD),
                "ingénieur");
        helper.assertTrue(m.queue().size() == 1 && m.stock().size() == 1 && m.stock().get(0).is(Items.DIAMOND),
                "médecin");
        helper.succeed();
    }
}
