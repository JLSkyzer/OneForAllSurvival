package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.farm.cellar.CellarBlock;
import dev.oneforallsurvival.farm.cellar.CellarBlockEntity;
import dev.oneforallsurvival.farm.cellar.CellarMenu;
import dev.oneforallsurvival.farm.cellar.CellarRegistry;
import dev.oneforallsurvival.farm.cellar.CellarState;
import dev.oneforallsurvival.farm.cellar.CellarStation;
import dev.oneforallsurvival.farm.cellar.FermentingRecipe;
import dev.oneforallsurvival.food.FoodStamp;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;

/** Le tonneau de fermentation et la presse à fromage, côté serveur (lot C de l'agriculteur, tâches 2 et 4). */
@GameTestHolder("agric")
@PrefixGameTestTemplate(false)
public final class CaveGameTests {

    private static final String LOT = "agri_cave";
    private static final BlockPos POS = new BlockPos(3, 2, 3);

    private CaveGameTests() {}

    private static CellarBlockEntity poste(GameTestHelper helper, CellarStation station) {
        helper.setBlock(POS.below(), Blocks.STONE);
        helper.setBlock(POS, (station == CellarStation.BARREL ? CellarRegistry.FERMENTING_BARREL : CellarRegistry.CHEESE_PRESS).get());
        return (CellarBlockEntity) helper.getBlockEntity(POS);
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
        helper.setBlock(POS, Blocks.AIR);
        AABB boite = new AABB(helper.absolutePos(BlockPos.ZERO), helper.absolutePos(new BlockPos(8, 6, 8)));
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, boite).forEach(ItemEntity::discard);
    }

    private static CellarMenu ouvrir(GameTestHelper helper, CellarBlockEntity be, JoueurDeTest j) {
        CellarMenu menu = new CellarMenu(be.station() == CellarStation.BARREL ? CellarRegistry.BARREL_MENU.get()
                : CellarRegistry.PRESS_MENU.get(), 7, j.joueur().getInventory(), be, helper.absolutePos(POS));
        j.joueur().containerMenu = menu;
        return menu;
    }

    private static Item objet(String id) {
        return BuiltInRegistries.ITEM.get(new ResourceLocation(id));
    }

    private static void vin(CellarBlockEntity be) {
        be.inventory().setStackInSlot(0, new ItemStack(Items.SWEET_BERRIES, 8));
        be.inventory().setStackInSlot(1, new ItemStack(Items.WATER_BUCKET));
    }

    private static int compte(IItemHandler h, Item item) {
        int total = 0;
        for (int i = 0; i < h.getSlots(); i++) {
            if (h.getStackInSlot(i).is(item)) {
                total += h.getStackInSlot(i).getCount();
            }
        }
        return total;
    }

    private static int compte(JoueurDeTest j, Item item) {
        int total = 0;
        for (ItemStack s : j.joueur().getInventory().items) {
            if (s.is(item)) {
                total += s.getCount();
            }
        }
        return total;
    }

    private static boolean fermente(GameTestHelper helper, CellarBlockEntity be, JoueurDeTest j) {
        return ouvrir(helper, be, j).clickMenuButton(j.joueur(), CellarMenu.BUTTON_START);
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneFermentationVaJusquAuBout(GameTestHelper helper) {
        CellarBlockEntity be = poste(helper, CellarStation.BARREL);
        vin(be);
        JoueurDeTest agriculteur = joueur(helper, "CaveAgri", RoleBook.FARMER_ROLE_ID);
        JoueurDeTest citoyen = joueur(helper, "CaveCitoyen", RoleBook.DEFAULT_ROLE_ID);
        try {
            long depart = helper.getLevel().getGameTime();
            helper.assertTrue(fermente(helper, be, agriculteur), "l'agriculteur lance");
            helper.assertTrue(be.state() == CellarState.WORKING, "travaille : " + be.state());
            helper.assertTrue(helper.getBlockState(POS).getValue(CellarBlock.STATE) == CellarState.WORKING, "le bloc le montre");
            helper.assertTrue(be.inventory().getStackInSlot(0).isEmpty() && be.inventory().getStackInSlot(1).isEmpty(),
                    "les ingrédients sont pris");
            helper.assertTrue(be.workUntil() - depart == 48000, "durée de la recette (temps du monde) : " + (be.workUntil() - depart));
            // Aucun courant, aucune boucle : seule la date du monde compte.
            be.rewind(47_999);
            be.settle();
            helper.assertTrue(be.state() == CellarState.WORKING, "pas encore fini");
            be.rewind(2);
            be.settle();
            helper.assertTrue(be.state() == CellarState.READY, "fini : " + be.state());
            helper.assertTrue(helper.getBlockState(POS).getValue(CellarBlock.STATE) == CellarState.READY, "le bloc le montre");
            helper.assertTrue(compte(be.inventory(), objet("oneforallsurvival:berry_wine")) == 1, "une bouteille de vin");
            helper.assertTrue(compte(be.inventory(), Items.BUCKET) == 1, "le seau est rendu");
            // Un citoyen retire le produit fini : ouvert à tous.
            CellarMenu menu = ouvrir(helper, be, citoyen);
            menu.clicked(3, 0, ClickType.QUICK_MOVE, citoyen.joueur());
            menu.clicked(4, 0, ClickType.QUICK_MOVE, citoyen.joueur());
            helper.assertTrue(compte(citoyen, objet("oneforallsurvival:berry_wine")) == 1, "le citoyen a la bouteille");
            helper.assertTrue(compte(citoyen, Items.BUCKET) == 1, "et le seau");
            helper.assertTrue(be.state() == CellarState.IDLE, "au repos : " + be.state());
            helper.assertTrue(helper.getBlockState(POS).getValue(CellarBlock.STATE) == CellarState.IDLE, "le bloc le montre");
            helper.succeed();
        } finally {
            ranger(helper, agriculteur);
            ranger(helper, citoyen);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCitoyenNeLanceRienEtLEquipeContourne(GameTestHelper helper) {
        CellarBlockEntity be = poste(helper, CellarStation.BARREL);
        be.inventory().setStackInSlot(0, new ItemStack(Items.CARROT, 4));
        be.inventory().setStackInSlot(1, new ItemStack(objet("oneforallsurvival:vinegar")));
        be.inventory().setStackInSlot(2, new ItemStack(objet("oneforallsurvival:salt")));
        JoueurDeTest citoyen = joueur(helper, "CaveRefus", RoleBook.DEFAULT_ROLE_ID);
        try {
            helper.assertTrue(!fermente(helper, be, citoyen), "un citoyen ne lance pas");
            helper.assertTrue(be.state() == CellarState.IDLE && be.inventory().getStackInSlot(0).getCount() == 4,
                    "rien n'a bougé");
            helper.assertTrue(be.data().get(CellarBlockEntity.DATA_NOTICE) == CellarBlockEntity.NOTICE_FARMER_ONLY,
                    "le refus se montre dans l'écran");
            // La presse aussi : la mise en affinage est réservée.
            helper.assertTrue(helper.getBlockState(POS).getBlock() == CellarRegistry.FERMENTING_BARREL.get(), "tonneau");
            helper.setBlock(POS, CellarRegistry.CHEESE_PRESS.get());
            CellarBlockEntity presse = (CellarBlockEntity) helper.getBlockEntity(POS);
            presse.inventory().setStackInSlot(0, new ItemStack(objet("oneforallsurvival:curd"), 4));
            helper.assertTrue(!fermente(helper, presse, citoyen), "un citoyen ne presse pas");
            helper.assertTrue(presse.state() == CellarState.IDLE && presse.inventory().getStackInSlot(0).getCount() == 4,
                    "rien n'a bougé à la presse");
            // L'équipe du serveur contourne.
            var ops = helper.getLevel().getServer().getPlayerList().getOps();
            ops.add(new net.minecraft.server.players.ServerOpListEntry(citoyen.joueur().getGameProfile(), 4, false));
            try {
                helper.assertTrue(citoyen.joueur().hasPermissions(2), "témoin : opérateur");
                helper.assertTrue(fermente(helper, presse, citoyen), "l'équipe lance");
            } finally {
                ops.remove(citoyen.joueur().getGameProfile());
            }
            helper.succeed();
        } finally {
            ranger(helper, citoyen);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unClicNInterrompPasMaisSouleverLeCouvercleRendTout(GameTestHelper helper) {
        CellarBlockEntity be = poste(helper, CellarStation.BARREL);
        vin(be);
        JoueurDeTest agriculteur = joueur(helper, "CaveStop", RoleBook.FARMER_ROLE_ID);
        JoueurDeTest passant = joueur(helper, "CavePassant", RoleBook.DEFAULT_ROLE_ID);
        try {
            helper.assertTrue(fermente(helper, be, agriculteur), "lancé");
            // Ouvrir l'écran n'interrompt rien (menu construit comme le fait le bloc).
            CellarMenu menu = ouvrir(helper, be, passant);
            helper.assertTrue(menu.state() == CellarState.WORKING && be.state() == CellarState.WORKING, "toujours en cours");
            helper.assertTrue(menu.remaining() > 0 && menu.total() == 48000, "l'écran lit le temps : " + menu.remaining());
            // Interrompre rend le lot à qui soulève le couvercle (ouvert à tous).
            helper.assertTrue(menu.clickMenuButton(passant.joueur(), CellarMenu.BUTTON_INTERRUPT), "couvercle soulevé");
            helper.assertTrue(be.state() == CellarState.IDLE, "au repos");
            helper.assertTrue(compte(passant, Items.SWEET_BERRIES) == 8 && compte(passant, Items.WATER_BUCKET) == 1,
                    "les ingrédients sont rendus");
            helper.assertTrue(compte(be.inventory(), objet("oneforallsurvival:berry_wine")) == 0, "aucun produit");
            helper.succeed();
        } finally {
            ranger(helper, agriculteur);
            ranger(helper, passant);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unVinOublieDevientDuVinaigre(GameTestHelper helper) {
        CellarBlockEntity be = poste(helper, CellarStation.BARREL);
        vin(be);
        JoueurDeTest agriculteur = joueur(helper, "CaveOubli", RoleBook.FARMER_ROLE_ID);
        try {
            helper.assertTrue(fermente(helper, be, agriculteur), "lancé");
            be.rewind(48000);
            be.settle();
            helper.assertTrue(compte(be.inventory(), objet("oneforallsurvival:berry_wine")) == 1, "du vin d'abord");
            be.rewind(71_999);
            be.settle();
            helper.assertTrue(compte(be.inventory(), objet("oneforallsurvival:berry_wine")) == 1, "pas encore oublié");
            be.rewind(1);
            be.settle();
            helper.assertTrue(compte(be.inventory(), objet("oneforallsurvival:berry_wine")) == 0, "plus de vin");
            helper.assertTrue(compte(be.inventory(), objet("oneforallsurvival:vinegar")) == 1,
                    "rien n'est perdu : un vinaigre pour la bouteille, vu : " + compte(be.inventory(), objet("oneforallsurvival:vinegar")));
            helper.assertTrue(be.state() == CellarState.READY, "le produit attend toujours");
            helper.succeed();
        } finally {
            ranger(helper, agriculteur);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void laFermentationAvanceHorsChargementEtSeTermineSeule(GameTestHelper helper) {
        CellarBlockEntity be = poste(helper, CellarStation.BARREL);
        vin(be);
        JoueurDeTest agriculteur = joueur(helper, "CaveHors", RoleBook.FARMER_ROLE_ID);
        try {
            helper.assertTrue(fermente(helper, be, agriculteur), "lancé");
            be.rewind(30_000);
            // Le bloc quitte la mémoire puis revient : sauvegarde, nouveau bloc-entité, rechargement.
            net.minecraft.nbt.CompoundTag etat = be.saveWithFullMetadata();
            helper.setBlock(POS, CellarRegistry.FERMENTING_BARREL.get());
            CellarBlockEntity revenu = (CellarBlockEntity) helper.getBlockEntity(POS);
            revenu.load(etat);
            helper.assertTrue(revenu.state() == CellarState.WORKING, "retrouvé en cours : " + revenu.state());
            long reste = revenu.workUntil() - helper.getLevel().getGameTime();
            helper.assertTrue(reste == 18_000, "le temps du monde a couru : reste " + reste);
            revenu.rewind(17_990);
            // Sans aucun geste : le bloc se règle seul dans la seconde de jeu qui suit.
            helper.startSequence().thenWaitUntil(() -> helper.assertTrue(revenu.state() == CellarState.READY, "pas fini seul"))
                    .thenExecute(() -> {
                        helper.assertTrue(compte(revenu.inventory(), objet("oneforallsurvival:berry_wine")) == 1, "la bouteille");
                        ranger(helper, agriculteur);
                        vider(helper);
                    }).thenSucceed();
        } catch (RuntimeException e) {
            ranger(helper, agriculteur);
            vider(helper);
            throw e;
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void toutesLesRecettesDeDepartVontJusquAuProduit(GameTestHelper helper) {
        JoueurDeTest agriculteur = joueur(helper, "CaveRecettes", RoleBook.FARMER_ROLE_ID);
        try {
            List<FermentingRecipe> recettes = helper.getLevel().getRecipeManager()
                    .getAllRecipesFor(CellarRegistry.FERMENTING_TYPE.get());
            List<String> ids = new ArrayList<>();
            recettes.forEach(r -> ids.add(r.getId().getPath().substring(r.getId().getPath().lastIndexOf('/') + 1)));
            helper.assertTrue(ids.containsAll(List.of("wine", "brined_vegetables", "curd_bucket", "cheese_wheel")),
                    "recettes de base : " + ids);
            if (ModList.get().isLoaded("farmersdelight")) {
                helper.assertTrue(ids.containsAll(List.of("vinegar", "sauerkraut", "curd_bottle")), "recettes FD : " + ids);
            }
            for (FermentingRecipe recette : recettes) {
                CellarBlockEntity be = poste(helper, recette.station());
                int slot = 0;
                for (FermentingRecipe.Entry entree : recette.entries()) {
                    ItemStack pile = entree.ingredient().getItems()[0].copy();
                    pile.setCount(entree.count());
                    be.inventory().setStackInSlot(slot++, pile);
                }
                helper.assertTrue(fermente(helper, be, agriculteur), "lancé : " + recette.getId());
                be.rewind(recette.ticks());
                be.settle();
                helper.assertTrue(be.state() == CellarState.READY, "fini : " + recette.getId());
                ItemStack produit = recette.result();
                helper.assertTrue(compte(be.inventory(), produit.getItem()) == produit.getCount(),
                        "produit de " + recette.getId() + " : " + compte(be.inventory(), produit.getItem()));
                helper.setBlock(POS, Blocks.AIR);
            }
            helper.succeed();
        } finally {
            ranger(helper, agriculteur);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laPresseDonneUneMeuleJeune(GameTestHelper helper) {
        CellarBlockEntity presse = poste(helper, CellarStation.PRESS);
        presse.inventory().setStackInSlot(0, new ItemStack(objet("oneforallsurvival:curd"), 4));
        JoueurDeTest agriculteur = joueur(helper, "CavePresse", RoleBook.FARMER_ROLE_ID);
        try {
            helper.assertTrue(fermente(helper, presse, agriculteur), "pressage lancé");
            presse.rewind(6000);
            presse.settle();
            ItemStack meule = presse.inventory().getStackInSlot(1);
            helper.assertTrue(meule.is(CellarRegistry.CHEESE_WHEEL_ITEM.get()) && meule.getCount() == 1, "une meule : " + meule);
            helper.succeed();
        } finally {
            ranger(helper, agriculteur);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void casserUnTonneauQuiTravailleRendTout(GameTestHelper helper) {
        CellarBlockEntity be = poste(helper, CellarStation.BARREL);
        vin(be);
        JoueurDeTest agriculteur = joueur(helper, "CaveCasse", RoleBook.FARMER_ROLE_ID);
        try {
            helper.assertTrue(fermente(helper, be, agriculteur), "lancé");
            be.inventory().setStackInSlot(2, new ItemStack(Items.SWEET_BERRIES, 3));
            helper.setBlock(POS, Blocks.AIR);
            AABB boite = new AABB(helper.absolutePos(BlockPos.ZERO), helper.absolutePos(new BlockPos(8, 6, 8)));
            int baies = 0;
            int seaux = 0;
            for (ItemEntity e : helper.getLevel().getEntitiesOfClass(ItemEntity.class, boite)) {
                if (e.getItem().is(Items.SWEET_BERRIES)) {
                    baies += e.getItem().getCount();
                }
                if (e.getItem().is(Items.WATER_BUCKET)) {
                    seaux += e.getItem().getCount();
                }
            }
            helper.assertTrue(baies == 11 && seaux == 1, "tout tombe (lot en cours et surplus) : " + baies + " baies, " + seaux + " seau");
            helper.succeed();
        } finally {
            ranger(helper, agriculteur);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesFacesDeLaCaveEtLesRefusDeDonnees(GameTestHelper helper) {
        CellarBlockEntity be = poste(helper, CellarStation.BARREL);
        JoueurDeTest agriculteur = joueur(helper, "CaveFaces", RoleBook.FARMER_ROLE_ID);
        try {
            IItemHandler dessus = be.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(AssertionError::new);
            IItemHandler dessous = be.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.DOWN).orElseThrow(AssertionError::new);
            ItemStack rejet = dessus.insertItem(0, new ItemStack(Items.STICK, 5), false);
            helper.assertTrue(rejet.getCount() == 5, "un bâton n'entre dans aucune recette");
            helper.assertTrue(dessus.insertItem(0, new ItemStack(Items.SWEET_BERRIES, 8), false).isEmpty(), "des baies entrent");
            helper.assertTrue(dessus.insertItem(1, new ItemStack(Items.WATER_BUCKET), false).isEmpty(), "l'eau entre");
            helper.assertTrue(dessous.extractItem(0, 8, false).isEmpty(), "le dessous ne reprend pas les entrées");
            helper.assertTrue(fermente(helper, be, agriculteur), "lancé");
            helper.assertTrue(dessus.insertItem(2, new ItemStack(Items.SWEET_BERRIES, 8), false).getCount() == 8,
                    "plus rien ne se verse pendant le travail");
            be.rewind(48000);
            helper.assertTrue(dessous.extractItem(0, 64, false).getCount() == 1, "le dessous livre le vin (et règle le temps)");
            // Une denrée avariée n'entre pas.
            ItemStack gate = new ItemStack(Items.SWEET_BERRIES, 8);
            FoodStamp.setStamp(gate, -10_000_000L);
            helper.assertTrue(!be.accepts(gate), "une denrée avariée est refusée");
            helper.succeed();
        } finally {
            ranger(helper, agriculteur);
            vider(helper);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesDonneesDeLaCaveSontCoherentes(GameTestHelper helper) {
        var level = helper.getLevel();
        for (String nom : List.of("fermenting_barrel", "cheese_press")) {
            ResourceLocation id = new ResourceLocation("oneforallsurvival", nom);
            boolean surLaTable = level.getRecipeManager().getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING)
                    .stream().anyMatch(r -> BuiltInRegistries.ITEM.getKey(r.getResultItem(level.registryAccess()).getItem()).equals(id));
            helper.assertTrue(!surLaTable, nom + " encore fabricable sur la table");
            helper.assertTrue(dev.oneforallsurvival.bench.BenchCatalog.current().recipes(dev.oneforallsurvival.bench.BenchKind.byId("farmer"))
                    .stream().anyMatch(r -> BuiltInRegistries.ITEM.getKey(r.result().getItem()).equals(id)), nom + " pas à l'établi d'agriculteur");
        }
        // Les clés de traduction attendues existent dans le fichier de repli (le français est vérifié à l'export du wiki).
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void laTremieDeposeEtRetire(GameTestHelper helper) {
        CellarBlockEntity be = poste(helper, CellarStation.BARREL);
        BlockPos dessus = POS.above();
        BlockPos dessous = POS.below();
        helper.setBlock(dessous, Blocks.HOPPER.defaultBlockState().setValue(net.minecraft.world.level.block.HopperBlock.FACING,
                Direction.DOWN));
        helper.setBlock(dessus, Blocks.HOPPER.defaultBlockState().setValue(net.minecraft.world.level.block.HopperBlock.FACING,
                Direction.DOWN));
        var haut = (net.minecraft.world.level.block.entity.HopperBlockEntity) helper.getBlockEntity(dessus);
        haut.setItem(0, new ItemStack(Items.SWEET_BERRIES, 8));
        haut.setItem(1, new ItemStack(Items.WATER_BUCKET));
        haut.setItem(2, new ItemStack(Items.STICK, 2));
        JoueurDeTest agriculteur = joueur(helper, "CaveTremie", RoleBook.FARMER_ROLE_ID);
        helper.startSequence().thenIdle(120).thenExecute(() -> {
            helper.assertTrue(compte(be.inventory(), Items.SWEET_BERRIES) == 8 && compte(be.inventory(), Items.WATER_BUCKET) == 1,
                    "la trémie dépose les ingrédients de la recette");
            helper.assertTrue(haut.getItem(2).getCount() == 2, "le bâton reste dans la trémie");
            helper.assertTrue(fermente(helper, be, agriculteur), "lancé");
            helper.assertTrue(!(helper.getBlockEntity(dessous) instanceof net.minecraft.world.level.block.entity.HopperBlockEntity h)
                    || h.isEmpty(), "rien ne sort pendant le travail");
            be.rewind(48000);
            be.settle();
        }).thenIdle(120).thenExecute(() -> {
            var bas = (net.minecraft.world.level.block.entity.HopperBlockEntity) helper.getBlockEntity(dessous);
            int vins = 0;
            for (int i = 0; i < bas.getContainerSize(); i++) {
                if (bas.getItem(i).is(objet("oneforallsurvival:berry_wine"))) {
                    vins += bas.getItem(i).getCount();
                }
            }
            helper.assertTrue(vins == 1, "la trémie du dessous reprend le vin : " + vins);
            ranger(helper, agriculteur);
            helper.setBlock(dessus, Blocks.AIR);
            vider(helper);
            helper.setBlock(dessous, Blocks.STONE);
        }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesProduitsSuiventLesTagsDePeremption(GameTestHelper helper) {
        long maintenant = helper.getLevel().getGameTime();
        for (String lent : List.of("berry_wine", "young_cheese", "aged_cheese", "old_cheese")) {
            ItemStack pile = new ItemStack(objet("oneforallsurvival:" + lent));
            helper.assertTrue(FoodStamp.isPerishable(pile) && pile.is(dev.oneforallsurvival.food.FoodTags.SLOW_PERISHABLE),
                    lent + " : péremption lente");
        }
        for (String eternel : List.of("vinegar", "sauerkraut", "brined_vegetables", "cheese_wheel")) {
            helper.assertTrue(!FoodStamp.isPerishable(new ItemStack(objet("oneforallsurvival:" + eternel))),
                    eternel + " : aucune péremption");
        }
        ItemStack caille = new ItemStack(objet("oneforallsurvival:curd"));
        helper.assertTrue(FoodStamp.isPerishable(caille) && !caille.is(dev.oneforallsurvival.food.FoodTags.SLOW_PERISHABLE),
                "le caillé périme normalement");
        // Le vin garde sa fraîcheur plus longtemps que le caillé, à date égale.
        FoodStamp.setStamp(caille, maintenant - 30L * 24000L);
        ItemStack vin = new ItemStack(objet("oneforallsurvival:berry_wine"));
        FoodStamp.setStamp(vin, maintenant - 30L * 24000L);
        helper.assertTrue(FoodStamp.remainingFraction(vin, maintenant) > FoodStamp.remainingFraction(caille, maintenant),
                "le vin vieillit moins vite que le caillé");
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leSelEtLaCaveSontCommunsEtLesRecettesOrdinairesIntactes(GameTestHelper helper) {
        var tag = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, new ResourceLocation("forge", "salt"));
        helper.assertTrue(new ItemStack(objet("oneforallsurvival:salt")).is(tag), "le sel du mod porte forge:salt");
        for (FermentingRecipe r : helper.getLevel().getRecipeManager().getAllRecipesFor(CellarRegistry.FERMENTING_TYPE.get())) {
            if (r.getId().getPath().endsWith("curd_bucket")) {
                helper.assertTrue(r.entries().stream().anyMatch(e -> e.ingredient().test(new ItemStack(objet("oneforallsurvival:salt")))),
                        "la recette de caillé accepte le sel du mod (et donc tout objet de forge:salt)");
            }
        }
        // Rien n'est retiré à la table de craft ordinaire.
        List<String> table = new ArrayList<>();
        for (var r : helper.getLevel().getRecipeManager().getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING)) {
            table.add(BuiltInRegistries.ITEM.getKey(r.getResultItem(helper.getLevel().registryAccess()).getItem()).toString());
        }
        helper.assertTrue(table.contains("minecraft:barrel") && table.contains("minecraft:bread") && table.contains("minecraft:cake"),
                "le baril, le pain et le gâteau restent à la table");
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void chaqueCleDeLaCavePorteSaTraduction(GameTestHelper helper) throws java.io.IOException {
        List<String> cles = new ArrayList<>(List.of("block.oneforallsurvival.fermenting_barrel", "block.oneforallsurvival.cheese_press",
                "block.oneforallsurvival.cheese_wheel", "item.oneforallsurvival.berry_wine", "item.oneforallsurvival.vinegar",
                "item.oneforallsurvival.sauerkraut", "item.oneforallsurvival.brined_vegetables", "item.oneforallsurvival.curd",
                "item.oneforallsurvival.young_cheese", "item.oneforallsurvival.aged_cheese", "item.oneforallsurvival.old_cheese",
                CellarBlockEntity.MSG_NO_RECIPE, CellarBlockEntity.MSG_BUSY, CellarBlockEntity.MSG_OUTPUT_FULL,
                CellarBlockEntity.MSG_STARTED, CellarBlockEntity.MSG_INTERRUPTED, "message.oneforallsurvival.farmer_only",
                "gui.oneforallsurvival.cellar.start.barrel", "gui.oneforallsurvival.cellar.start.press",
                "gui.oneforallsurvival.cellar.interrupt", "gui.oneforallsurvival.cellar.inputs", "gui.oneforallsurvival.cellar.outputs",
                "gui.oneforallsurvival.cellar.state.idle", "gui.oneforallsurvival.cellar.state.working",
                "gui.oneforallsurvival.cellar.state.ready", "gui.oneforallsurvival.cellar.hint.idle",
                "gui.oneforallsurvival.cellar.hint.working", "gui.oneforallsurvival.cellar.hint.ready",
                "gui.oneforallsurvival.cellar.preview"));
        for (String langue : List.of("fr_fr", "en_us")) {
            try (var in = CaveGameTests.class.getResourceAsStream("/assets/oneforallsurvival/lang/" + langue + ".json")) {
                helper.assertTrue(in != null, "fichier de langue absent : " + langue);
                var json = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
                        .getAsJsonObject();
                for (String cle : cles) {
                    helper.assertTrue(json.has(cle) && !json.get(cle).getAsString().isBlank(), langue + " : clé sans texte : " + cle);
                }
            }
        }
        helper.succeed();
    }
}
