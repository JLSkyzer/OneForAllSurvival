package dev.oneforallsurvival.dev;

import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.common.brewing.BrewingRecipe;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.TreeMap;
import java.util.Set;
import java.util.Map;
import java.util.ArrayList;
import java.io.UncheckedIOException;
import java.io.Reader;
import java.io.IOException;
import dev.oneforallsurvival.bench.BenchKind;
import com.google.gson.JsonParser;
import com.google.gson.JsonObject;
import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.bench.BenchRecipe;
import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.repair.GalvanicRecipe;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Garde-fous du pack de développement. Ces essais ne prouvent quelque chose que lancés avec le
 * pack complet (`-PwithPack`) : sans lui, aucun mod tiers n'est chargé et ils passent trivialement.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PackGameTests {

    private PackGameTests() {}

    /**
     * Le mixin d'ESL (embarqué dans New Age) s'applique à tout `getCapability(ENERGY, ...)`. Il
     * appelle des méthodes de BlockEntity sous leurs noms de développement : si l'ESL chargé est
     * resté en noms SRG, la requête plante en NoSuchMethodError, même sur un coffre vanilla.
     */
    @GameTest(template = "test/plancher", batch = "pack_esl")
    public static void leMixinEslSAppliqueSansPlanter(GameTestHelper helper) {
        ModList mods = ModList.get();
        // Sans le pack (pas de New Age, donc pas d'ESL), il n'y a rien à prouver : on passe.
        if (!mods.isLoaded("createaddition")) {
            helper.succeed();
            return;
        }
        // Avec le pack, ESL doit être chargé : sinon un coffre sans plantage ne prouverait rien.
        helper.assertTrue(mods.isLoaded("esl"), "le pack est chargé mais pas ESL : le mixin n'est pas testé");
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, Blocks.CHEST);
        BlockEntity be = helper.getBlockEntity(pos);
        helper.assertTrue(be != null, "pas de block entity pour le coffre");
        // Un coffre n'expose pas d'énergie : une réponse vide est la bonne issue, un plantage non.
        boolean present = be.getCapability(ForgeCapabilities.ENERGY, null).isPresent();
        helper.assertTrue(!present, "un coffre ne doit pas exposer d'énergie");
        helper.succeed();
    }

    /**
     * Les quatre recettes du bain galvanique livrées avec le mod se chargent, chacune vers sa pièce
     * traitée. Avec Create, l'étiquette du zinc n'est pas vide : sans lui, le bain n'a rien à traiter
     * (ce que le pack, lui, doit prouver).
     */
    @GameTest(template = "test/plancher", batch = "pack_bain")
    public static void lesQuatreRecettesDuBainSontChargees(GameTestHelper helper) {
        boolean create = ModList.get().isLoaded("create");
        for (String nom : new String[] {"fuse", "coil", "bearing", "cleaning_kit"}) {
            ResourceLocation id = new ResourceLocation("oneforallsurvival", "galvanic/" + nom);
            var recette = helper.getLevel().getRecipeManager().byKey(id).orElse(null);
            helper.assertTrue(recette instanceof GalvanicRecipe, "recette absente ou d'un autre type : " + id);
            GalvanicRecipe bain = (GalvanicRecipe) recette;
            helper.assertTrue(ForgeRegistries.ITEMS.getKey(bain.result().getItem())
                    .equals(new ResourceLocation("oneforallsurvival", "treated_" + nom)),
                    id + " devait donner treated_" + nom + ", vu " + bain.result());
            helper.assertTrue(bain.acceptsPiece(new ItemStack(ForgeRegistries.ITEMS.getValue(
                    new ResourceLocation("oneforallsurvival", nom)))), id + " devait accepter la pièce " + nom);
            // Forge renvoie une barrière pour une étiquette vide : un vrai zinc n'en est pas une.
            helper.assertTrue(!create || !GalvanicRecipe.realStacks(bain.zinc()).isEmpty(),
                    "Create est chargé mais l'étiquette du zinc est vide : " + id);
            helper.assertTrue(!create || bain.acceptsZinc(new ItemStack(ForgeRegistries.ITEMS.getValue(
                    new ResourceLocation("create", "zinc_ingot")))), "le lingot de zinc de Create devait convenir : " + id);
        }
        helper.succeed();
    }

    private static Item objet(String mod, String nom) {
        return ForgeRegistries.ITEMS.getValue(new ResourceLocation(mod, nom));
    }

    private static boolean porte(Item item, String etiquette) {
        return new ItemStack(item).is(ItemTags.create(new ResourceLocation("oneforallsurvival", etiquette)));
    }

    /**
     * Les identifiants de toutes les recettes, de tous les types (table, four, tailleur de pierre, assemblage de
     * Create...), dont le résultat est cet objet. La règle du propriétaire vaut pour toutes les voies de fabrication,
     * pas seulement la table : une machine ne se fabrique qu'à l'établi.
     */
    private static List<ResourceLocation> recettesDonnant(GameTestHelper helper, Item item) {
        var access = helper.getLevel().registryAccess();
        return helper.getLevel().getRecipeManager().getRecipes().stream()
                .filter(r -> r.getResultItem(access).is(item)).map(Recipe::getId).toList();
    }

    private static final List<String> LOT7 = List.of("metal_detector", "headlamp", "signal_receiver");

    /**
     * Un objet du matériel du métier : son nombre d'ingrédients, le nombre fabriqué et les mods qu'il lui faut.
     * La plaque de zinc vient de Crafts &amp; Additions, le reste de Create ; fusible et bobinage restent vanilla.
     */
    private record Materiel(String nom, int ingredients, int resultat, boolean create, boolean additions) {}

    /**
     * Toute recette de table au résultat du mod part à l'établi : le catalogue la porte, avec de vrais objets
     * dans chaque ingrédient (ni étiquette vide, ni identifiant mal écrit), et la table ne la voit plus. Une
     * recette dont le mod manque n'existe nulle part : ni au catalogue, ni sur la table.
     */
    @GameTest(template = "test/plancher", batch = "pack_materiel")
    public static void leMaterielDuMetierEstALEtabliSeulement(GameTestHelper helper) {
        boolean create = ModList.get().isLoaded("create");
        boolean additions = ModList.get().isLoaded("createaddition");
        for (Materiel m : List.of(
                new Materiel("fuse", 4, 2, false, false),
                new Materiel("coil", 5, 1, false, false),
                new Materiel("bearing", 6, 1, true, false),
                new Materiel("cleaning_kit", 3, 1, true, false),
                new Materiel("tester", 4, 1, true, false),
                new Materiel("welder", 5, 1, true, false),
                // Lot T2 : l'outil de maintenance de l'ingénieur, sans Create (comme l'antenne qu'il entretient) :
                // 2 lingots de fer, 1 redstone, 1 lingot de cuivre, 1 bâton (recette du plan).
                new Materiel("maintenance_tool", 5, 1, false, false),
                new Materiel("galvanic_bath", 6, 1, true, true),
                new Materiel("fridge", 6, 1, true, false),
                new Materiel("desalinator", 6, 1, true, false),
                new Materiel("dryer", 6, 1, true, false),
                // Lot 4 : la gestion du réseau. Le scellé, un consommable, reste à la portée d'une île sans Create.
                new Materiel("load_shedder", 7, 1, true, false),
                new Materiel("meter", 6, 1, true, false),
                new Materiel("breaker", 5, 1, true, false),
                new Materiel("seal", 3, 4, false, false),
                new Materiel("surge_arrester", 6, 1, true, false),
                new Materiel("weather_station", 6, 1, true, false),
                // Lot 5 : vivres et protection. La clôture demande le fil barbelé de Crafts & Additions et en donne huit.
                new Materiel("incubator", 7, 1, true, false),
                new Materiel("hot_plate", 5, 1, true, false),
                new Materiel("canteen_pot", 6, 1, true, false),
                new Materiel("electrifier", 6, 1, true, false),
                new Materiel("electric_fence", 5, 8, true, true),
                // Lot 6 : vie de la ville. Le chauffe-eau et le phare demandent des pièces du lot 2 en plus de Create.
                new Materiel("water_heater", 7, 1, true, false),
                new Materiel("shower_head", 3, 1, true, false),
                new Materiel("lighthouse", 7, 1, true, false),
                // Lot 7 : l'exploration. Le détecteur, la lampe frontale et le récepteur se fabriquent à l'établi.
                new Materiel("metal_detector", 6, 1, true, false),
                new Materiel("headlamp", 6, 1, true, false),
                new Materiel("signal_receiver", 7, 1, true, false))) {
            Item item = objet("oneforallsurvival", m.nom());
            // Aucune recette d'aucun type : l'établi (le catalogue) est la seule voie.
            List<ResourceLocation> autres = recettesDonnant(helper, item);
            helper.assertTrue(autres.isEmpty(), m.nom() + " a encore des recettes hors établi : " + autres);
            ResourceLocation id = new ResourceLocation("oneforallsurvival", m.nom());
            BenchRecipe recette = BenchCatalog.current().byId(id).orElse(null);
            if (LOT7.contains(m.nom())) {
                // Le matériel du lot 7 n'a qu'une seule recette au catalogue, la sienne, sous quelque identifiant que ce soit.
                long auCatalogue = BenchCatalog.current().recipes().stream().filter(r -> r.result().is(item)).count();
                helper.assertTrue(auCatalogue == ((m.create() && !create) ? 0 : 1),
                        m.nom() + " : " + auCatalogue + " recettes au catalogue de l'établi");
            }
            if ((m.create() && !create) || (m.additions() && !additions)) {
                helper.assertTrue(recette == null, m.nom() + " ne devrait pas exister sans son mod");
                continue;
            }
            helper.assertTrue(recette != null, m.nom() + " absent du catalogue de l'établi");
            helper.assertTrue(recette.result().is(item) && recette.result().getCount() == m.resultat(),
                    id + " donne " + recette.result());
            helper.assertTrue(recette.ingredients().size() == m.ingredients(),
                    id + " : " + m.ingredients() + " ingrédients attendus, vu " + recette.ingredients().size());
            for (Ingredient ingredient : recette.ingredients()) {
                // Forge renvoie une barrière pour une étiquette vide.
                helper.assertTrue(!GalvanicRecipe.realStacks(ingredient).isEmpty(),
                        id + " a un ingrédient sans objet : " + ingredient.toJson());
            }
        }
        // Lot 6 : le chauffe-eau demande du fil (étiquette wire), le phare du verre ; le phare n'a pas besoin de fil.
        if (create) {
            var catalogue = BenchCatalog.current();
            helper.assertTrue(accepte(catalogue, "water_heater", new ItemStack(objet("oneforallsurvival", "aviation_wire"))),
                    "le chauffe-eau n'a aucun ingrédient qui accepte l'étiquette wire");
            helper.assertTrue(accepte(catalogue, "lighthouse", new ItemStack(net.minecraft.world.item.Items.GLASS)),
                    "le phare n'a aucun ingrédient qui accepte le verre");
        }
        // Lot T2 : l'outil de maintenance exige une redstone, deux lingots de fer, un lingot de cuivre et un bâton.
        var catalogueT2 = BenchCatalog.current();
        helper.assertTrue(nombreAcceptant(catalogueT2, "maintenance_tool", new ItemStack(net.minecraft.world.item.Items.REDSTONE)) == 1
                && nombreAcceptant(catalogueT2, "maintenance_tool", new ItemStack(net.minecraft.world.item.Items.IRON_INGOT)) == 2
                && nombreAcceptant(catalogueT2, "maintenance_tool", new ItemStack(net.minecraft.world.item.Items.COPPER_INGOT)) == 1
                && nombreAcceptant(catalogueT2, "maintenance_tool", new ItemStack(net.minecraft.world.item.Items.STICK)) == 1,
                "l'outil de maintenance : 1 redstone, 2 lingots de fer, 1 lingot de cuivre, 1 bâton");
        // Lot 7 : chaque ingrédient clé est exigé, et en bon nombre (échanger un ingrédient doit faire échouer).
        if (create) {
            var catalogue = BenchCatalog.current();
            ItemStack bobine = new ItemStack(objet("oneforallsurvival", "coil"));
            ItemStack fusible = new ItemStack(objet("oneforallsurvival", "fuse"));
            ItemStack fil = new ItemStack(objet("oneforallsurvival", "aviation_wire"));
            ItemStack plaqueFer = new ItemStack(objet("create", "iron_sheet"));
            ItemStack plaqueLaiton = new ItemStack(objet("create", "brass_sheet"));
            for (String nom : LOT7) {
                helper.assertTrue(nombreAcceptant(catalogue, nom, fusible) >= 1, nom + " : le fusible n'est pas exigé");
                helper.assertTrue(nombreAcceptant(catalogue, nom, fil) >= 1, nom + " : l'étiquette wire n'est pas exigée");
                helper.assertTrue(nombreAcceptant(catalogue, nom, plaqueFer) >= 1,
                        nom + " : la plaque de fer n'est pas exigée");
            }
            helper.assertTrue(nombreAcceptant(catalogue, "signal_receiver", plaqueLaiton) >= 1,
                    "le récepteur n'exige pas de plaque de laiton");
            helper.assertTrue(nombreAcceptant(catalogue, "metal_detector", bobine) == 2,
                    "le détecteur demande deux bobines");
            helper.assertTrue(nombreAcceptant(catalogue, "headlamp", bobine) == 1, "la lampe demande une bobine");
            helper.assertTrue(nombreAcceptant(catalogue, "signal_receiver", bobine) == 2,
                    "le récepteur demande deux bobines");
            helper.assertTrue(accepte(catalogue, "metal_detector", new ItemStack(objet("create", "fluid_pipe"))),
                    "le détecteur n'a aucun ingrédient qui accepte le tuyau de Create");
            helper.assertTrue(accepte(catalogue, "headlamp", new ItemStack(net.minecraft.world.item.Items.LEATHER)),
                    "la lampe n'a aucun ingrédient qui accepte le cuir");
            helper.assertTrue(accepte(catalogue, "headlamp", new ItemStack(net.minecraft.world.item.Items.GLASS)),
                    "la lampe n'a aucun ingrédient qui accepte le verre");
            helper.assertTrue(accepte(catalogue, "signal_receiver", new ItemStack(net.minecraft.world.item.Items.IRON_BARS)),
                    "le récepteur n'a aucun ingrédient qui accepte les barreaux de fer");
        }
        // Les étiquettes s'élargissent aux objets du pack.
        helper.assertTrue(porte(objet("oneforallsurvival", "aviation_wire"), "wire"),
                "le fil d'aviation doit porter l'étiquette wire");
        if (additions) {
            helper.assertTrue(porte(objet("createaddition", "copper_wire"), "wire"),
                    "le fil de cuivre doit porter l'étiquette wire");
        }
        String ampoules = "light_bulb_addon_create_crafts_and__addions";
        if (ModList.get().isLoaded(ampoules)) {
            helper.assertTrue(porte(objet(ampoules, "fuse_16a"), "parts/fuse"), "le fusible 16 A doit servir de fusible");
        }
        helper.succeed();
    }

    /**
     * Le sel et les rations ne se fabriquent qu'aux machines : le dessalinisateur donne le sel, le séchoir et
     * le sel donnent les rations. Ni la table de craft ni l'établi n'en portent une recette, une fois le pack chargé.
     */
    @GameTest(template = "test/plancher", batch = "pack_materiel")
    public static void selEtRationsNeSeFabriquentQuAuxMachines(GameTestHelper helper) {
        var etabli = BenchCatalog.current().recipes();
        for (String nom : new String[] {"salt", "salted_meat", "salted_fish", "salted_fruit", "dried_meat",
                "dried_fish", "dried_fruit", "potable_water_bottle", "spoiled_food"}) {
            Item item = objet("oneforallsurvival", nom);
            helper.assertTrue(item != null && item != net.minecraft.world.item.Items.AIR, "objet absent : " + nom);
            // Seul le séchoir en fait, et seulement des six rations (recettes oneforallsurvival:drying) : le sel,
            // la bouteille d'eau potable et le déchet n'ont droit à aucune recette.
            boolean ration = nom.startsWith("dried_") || nom.startsWith("salted_");
            List<ResourceLocation> autres = recettesDonnant(helper, item).stream()
                    .filter(id -> !(ration && helper.getLevel().getRecipeManager().byKey(id).orElseThrow().getType()
                            .equals(FoodRegistry.DRYING_TYPE.get())))
                    .toList();
            helper.assertTrue(autres.isEmpty(), nom + " se fabrique par d'autres recettes que le séchoir : " + autres);
            helper.assertTrue(etabli.stream().noneMatch(r -> r.result().is(item)),
                    "l'établi propose " + nom);
        }
        helper.succeed();
    }

    /**
     * Le relevé de compteur ne naît que du testeur de l'ingénieur posé sur un compteur : aucune recette d'aucun type,
     * ni à la table ni à l'établi, une fois le pack chargé.
     */
    @GameTest(template = "test/plancher", batch = "pack_materiel")
    public static void leReleveNeSeFabriquePas(GameTestHelper helper) {
        Item releve = objet("oneforallsurvival", "meter_reading");
        helper.assertTrue(releve != null && releve != net.minecraft.world.item.Items.AIR, "objet absent : meter_reading");
        List<ResourceLocation> recettes = recettesDonnant(helper, releve);
        helper.assertTrue(recettes.isEmpty(), "le relevé a des recettes : " + recettes);
        helper.assertTrue(BenchCatalog.current().recipes().stream().noneMatch(r -> r.result().is(releve)),
                "l'établi propose le relevé");
        helper.succeed();
    }

    /**
     * Les pièces rares se refabriquent par assemblage séquencé. L'objet de transition est un objet simple du mod,
     * pas un {@code SequencedAssemblyItem} : on déroule toute la séquence par la méthode privée de Create (le mod
     * ne dépend pas de Create à la compilation), trois boucles de trois étapes, jusqu'à la pièce finie.
     */
    @GameTest(template = "test/plancher", batch = "pack_materiel")
    public static void lesPiecesRaresSeRefabriquent(GameTestHelper helper) throws ReflectiveOperationException {
        boolean create = ModList.get().isLoaded("create");
        boolean additions = ModList.get().isLoaded("createaddition");
        for (String nom : new String[] {"instrument_core", "battery_cell"}) {
            ResourceLocation id = new ResourceLocation("oneforallsurvival", "sequenced/" + nom);
            Recipe<?> recette = helper.getLevel().getRecipeManager().byKey(id).orElse(null);
            if (!create || (!additions && nom.equals("battery_cell"))) {
                helper.assertTrue(recette == null, id + " ne devrait pas exister sans son mod");
                continue;
            }
            helper.assertTrue(recette != null, "recette absente : " + id);
            helper.assertTrue(new ResourceLocation("create", "sequenced_assembly")
                    .equals(ForgeRegistries.RECIPE_TYPES.getKey(recette.getType())), id + " : mauvais type");
            Item fini = objet("oneforallsurvival", nom);
            Item transition = objet("oneforallsurvival", "incomplete_" + nom);
            helper.assertTrue(recette.getResultItem(helper.getLevel().registryAccess()).is(fini), id + " : mauvais résultat");
            Ingredient base = (Ingredient) recette.getClass().getMethod("getIngredient").invoke(recette);
            helper.assertTrue(!GalvanicRecipe.realStacks(base).isEmpty(), id + " : la base n'a aucun objet");
            Method avancer = recette.getClass().getDeclaredMethod("advance", ItemStack.class);
            avancer.setAccessible(true);
            ItemStack pile = base.getItems()[0].copy();
            for (int etape = 1; etape < 9; etape++) {
                pile = (ItemStack) avancer.invoke(recette, pile);
                helper.assertTrue(pile.is(transition), id + " étape " + etape + " : vu " + pile);
            }
            pile = (ItemStack) avancer.invoke(recette, pile);
            helper.assertTrue(pile.is(fini), id + " : la neuvième étape doit finir la pièce, vu " + pile);
        }
        helper.succeed();
    }

    /**
     * Un tuyau de Create posé contre le dessalinisateur le voit : sa propre logique de réseau (appelée par
     * réflexion, le mod ne dépend pas de Create à la compilation) reconnaît la capability de fluides sur la face
     * du tuyau, puis le raccord du tuyau avec la machine. Ce n'est PAS une pompe qui tourne : le montage d'une pompe
     * demande une force cinétique que les GameTests ne fournissent pas. Le transfert lui-même passe par la
     * capability, que {@code DessalinisateurGameTests} éprouve face par face.
     */
    @GameTest(template = "test/plancher", batch = "pack_tuyau")
    public static void leTuyauCreateVoitLeFluide(GameTestHelper helper) throws ReflectiveOperationException {
        if (!ModList.get().isLoaded("create")) {
            helper.succeed();
            return;
        }
        BlockPos machine = new BlockPos(1, 1, 1);
        BlockPos tuyau = machine.east();
        helper.setBlock(machine, FoodRegistry.DESALINATOR.get());
        Block pipe = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "fluid_pipe"));
        helper.assertTrue(pipe != null && pipe != Blocks.AIR, "le tuyau de Create (create:fluid_pipe) est introuvable");
        helper.setBlock(tuyau, pipe);
        var level = helper.getLevel();
        BlockPos machineAbs = helper.absolutePos(machine);
        BlockPos tuyauAbs = helper.absolutePos(tuyau);
        Class<?> propagateur = Class.forName("com.simibubi.create.content.fluids.FluidPropagator");
        Method aCapability = propagateur.getMethod("hasFluidCapability", BlockGetter.class, BlockPos.class, Direction.class);
        helper.assertTrue((boolean) aCapability.invoke(null, level, machineAbs, Direction.EAST),
                "Create ne voit pas de capability de fluides sur la face est du dessalinisateur");
        Class<?> bloc = Class.forName("com.simibubi.create.content.fluids.pipes.FluidPipeBlock");
        Method raccord = bloc.getMethod("canConnectTo", BlockAndTintGetter.class, BlockPos.class, BlockState.class,
                Direction.class);
        helper.assertTrue((boolean) raccord.invoke(null, level, tuyauAbs, level.getBlockState(tuyauAbs), Direction.WEST),
                "le tuyau de Create ne se raccorde pas au dessalinisateur");
        // Et ce que Create y verserait entre bien : l'eau seulement, par la face du tuyau.
        BlockEntity be = helper.getBlockEntity(machine);
        helper.assertTrue(be != null, "pas de block entity du dessalinisateur");
        var cuve = be.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.EAST).orElse(null);
        helper.assertTrue(cuve != null, "pas de capability de fluides sur la face est");
        helper.assertTrue(cuve.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE) == 1000,
                "1000 mB d'eau devaient entrer");
        helper.assertTrue(cuve.fill(new FluidStack(Fluids.LAVA, 1000), IFluidHandler.FluidAction.EXECUTE) == 0,
                "la lave ne doit pas entrer");
        helper.succeed();
    }

    /**
     * Le courant d'un vrai réseau de Create Crafts &amp; Additions traverse le tableau de délestage, au motif de la
     * preuve des réseaux du lot 0 ({@link ReseauxGameTests}) : la créative, un connecteur, un fil de cuivre tiré à la
     * bobine, un connecteur contre l'arrière du tableau, et la machine d'essai devant lui. Critère : la machine tourne
     * et a travaillé 20 ticks, et le tableau affiche sa sortie avant alimentée, avec des FE.
     */
    @GameTest(template = "test/plancher", batch = "pack_delesteur", timeoutTicks = 300, setupTicks = 20)
    public static void leCourantDeCraftsAdditionsTraverseLeDelesteur(GameTestHelper helper) {
        if (!ReseauxDev.Reseau.CREATE_ADDITION.disponible()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        BlockPos source = helper.absolutePos(new BlockPos(0, 2, 1));
        BlockPos tableau = source.east(5);
        BlockPos machine = source.east(6);
        java.util.List<String> journal = new java.util.ArrayList<>();
        // Sortie avant à l'est, vers la machine ; entrée à l'ouest, du côté du connecteur.
        level.setBlock(machine, DevBlocks.testMachine().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(tableau, dev.oneforallsurvival.grid.GridRegistry.LOAD_SHEDDER.get().defaultBlockState()
                .setValue(dev.oneforallsurvival.grid.LoadShedderBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
        level.setBlock(source, ForgeRegistries.BLOCKS.getValue(new ResourceLocation("createaddition", "creative_energy"))
                .defaultBlockState(), Block.UPDATE_ALL);
        ReseauxDev.cliquer(level, "createaddition:connector", source, Direction.EAST, Direction.WEST, 1, journal);
        ReseauxDev.cliquer(level, "createaddition:connector", tableau, Direction.WEST, Direction.EAST, 1, journal);
        ReseauxDev.Scene scene = new ReseauxDev.Scene(ReseauxDev.Reseau.CREATE_ADDITION, true, source, machine, tableau,
                source.east(1), source.east(4), journal);
        // Le fil vient 5 ticks plus tard, comme dans la preuve du lot 0 : les connecteurs ont eu leur premier tick.
        helper.runAfterDelay(5, () -> ReseauxDev.cabler(level, scene));
        helper.succeedWhen(() -> {
            helper.assertTrue(level.getBlockEntity(machine) instanceof TestMachineBlockEntity, "machine d'essai absente");
            helper.assertTrue(level.getBlockEntity(tableau) instanceof dev.oneforallsurvival.grid.LoadShedderBlockEntity,
                    "tableau absent");
            TestMachineBlockEntity m = (TestMachineBlockEntity) level.getBlockEntity(machine);
            var t = (dev.oneforallsurvival.grid.LoadShedderBlockEntity) level.getBlockEntity(tableau);
            int devant = dev.oneforallsurvival.grid.LoadShedderBlockEntity.OUTPUT_FRONT;
            helper.assertTrue(m.state() == dev.oneforallsurvival.machine.MachineState.RUNNING && m.progress() >= 20,
                    "machine : " + m.state() + ", progression " + m.progress() + ", journal " + journal);
            // Alimentée, ou partielle si le fil apporte moins que la machine ne prend : jamais coupée.
            var etat = t.status(devant);
            helper.assertTrue((etat == dev.oneforallsurvival.grid.OutputStatus.FED
                    || etat == dev.oneforallsurvival.grid.OutputStatus.PARTIAL) && t.lastDelivered(devant) > 0,
                    "sortie avant : " + etat + ", " + t.lastDelivered(devant) + " FE");
            org.apache.logging.log4j.LogManager.getLogger("oneforallsurvival-reseaux").info(
                    "[reseau] delesteur | RESULTAT OK au tick {} : progression {}, sortie avant {} a {} FE, journal {}",
                    helper.getTick(), m.progress(), etat, t.lastDelivered(devant), journal);
        });
    }

    /** Combien d'ingrédients de la recette de l'établi de ce nom acceptent cet objet. */
    private static long nombreAcceptant(BenchCatalog catalogue, String nom, ItemStack pile) {
        BenchRecipe recette = catalogue.byId(new ResourceLocation("oneforallsurvival", nom)).orElse(null);
        return recette == null ? 0 : recette.ingredients().stream().filter(ingredient -> ingredient.test(pile)).count();
    }

    /** Vrai si un ingrédient de la recette de l'établi de ce nom accepte cet objet. */
    private static boolean accepte(BenchCatalog catalogue, String nom, ItemStack pile) {
        BenchRecipe recette = catalogue.byId(new ResourceLocation("oneforallsurvival", nom)).orElse(null);
        return recette != null && recette.ingredients().stream().anyMatch(ingredient -> ingredient.test(pile));
    }

    /**
     * Les cinq blocs du lot 5 se cassent à la pioche et rendent leur objet : un butin et l'étiquette de pioche pour
     * chacun. Sans eux la machine ne tomberait pas, ou resterait indestructible avec un pic. Aucun mod tiers requis.
     */
    @GameTest(template = "test/plancher", batch = "pack_materiel")
    public static void lesCinqBlocsDuLot5TombentALaPioche(GameTestHelper helper) {
        tombentALaPioche(helper, "incubator", "hot_plate", "canteen_pot", "electrifier", "electric_fence");
        helper.succeed();
    }

    /** Les trois blocs du lot 6 (chauffe-eau, pomme de douche, phare) : même garde-fou que le lot 5. */
    @GameTest(template = "test/plancher", batch = "pack_materiel")
    public static void lesTroisBlocsDuLot6TombentALaPioche(GameTestHelper helper) {
        tombentALaPioche(helper, "water_heater", "shower_head", "lighthouse");
        helper.succeed();
    }

    /** Chaque bloc nommé porte l'étiquette mineable/pickaxe et, cassé à la pioche de fer, rend un exemplaire de lui-même. */
    private static void tombentALaPioche(GameTestHelper helper, String... noms) {
        var level = helper.getLevel();
        BlockPos absolue = helper.absolutePos(new BlockPos(1, 1, 1));
        ItemStack pioche = new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE);
        var lootContext = new net.minecraft.world.level.storage.loot.LootParams.Builder(level);
        for (String nom : noms) {
            Block bloc = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("oneforallsurvival", nom));
            helper.assertTrue(bloc != null && bloc != Blocks.AIR, "bloc absent : " + nom);
            BlockState etat = bloc.defaultBlockState();
            helper.assertTrue(etat.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE),
                    nom + " ne porte pas l'étiquette mineable/pickaxe");
            var drops = etat.getDrops(lootContext
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                            net.minecraft.world.phys.Vec3.atCenterOf(absolue))
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, pioche));
            helper.assertTrue(drops.size() == 1 && drops.get(0).is(objet("oneforallsurvival", nom))
                    && drops.get(0).getCount() == 1, nom + " devait rendre un exemplaire de lui-même, vu " + drops);
        }
    }

    /**
     * Lot 7 : la cache enfouie et le mécanisme ancien ne s'obtiennent que par l'équipe. Aucune recette d'aucun type
     * ne les donne, ni à la table ni à l'établi ; seul le matériel (détecteur, lampe, récepteur) se fabrique.
     */
    @GameTest(template = "test/plancher", batch = "pack_materiel")
    public static void cacheEtMecanismeSontSansRecette(GameTestHelper helper) {
        for (String nom : List.of("buried_cache", "ancient_mechanism")) {
            Item item = objet("oneforallsurvival", nom);
            helper.assertTrue(item != null && item != net.minecraft.world.item.Items.AIR, "objet absent : " + nom);
            List<ResourceLocation> recettes = recettesDonnant(helper, item);
            helper.assertTrue(recettes.isEmpty(), nom + " ne devrait avoir aucune recette, vu " + recettes);
            helper.assertTrue(BenchCatalog.current().byId(new ResourceLocation("oneforallsurvival", nom)).isEmpty(),
                    nom + " ne devrait pas figurer au catalogue de l'établi");
            // Quel que soit l'identifiant : aucune recette de l'établi ne les donne.
            List<ResourceLocation> aLEtabli = BenchCatalog.current().recipes().stream()
                    .filter(r -> r.result().is(item)).map(BenchRecipe::id).toList();
            helper.assertTrue(aLEtabli.isEmpty(), nom + " ne devrait avoir aucune recette d'établi, vu " + aLEtabli);
        }
        helper.succeed();
    }

    /**
     * Lot 7 : le récepteur tombe à la pioche et rend son objet ; la cache se casse à la hache (étiquette mineable/axe,
     * butin tiré de sa table) ; le mécanisme ne se mine pas et ne rend rien.
     */
    @GameTest(template = "test/plancher", batch = "pack_materiel")
    public static void lesBlocsDuLot7SeCassentCommeVoulu(GameTestHelper helper) {
        tombentALaPioche(helper, "signal_receiver");
        Block cache = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("oneforallsurvival", "buried_cache"));
        helper.assertTrue(cache.defaultBlockState().is(net.minecraft.tags.BlockTags.MINEABLE_WITH_AXE),
                "la cache ne porte pas l'étiquette mineable/axe");
        Block mecanisme = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("oneforallsurvival", "ancient_mechanism"));
        BlockState etat = mecanisme.defaultBlockState();
        helper.assertTrue(!etat.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE)
                && !etat.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_AXE), "le mécanisme ne devrait pas se miner");
        helper.assertTrue(etat.getDestroySpeed(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1))) < 0,
                "le mécanisme devrait être incassable (dureté -1)");
        helper.succeed();
    }

    /**
     * Lot E1 : les pièces, la bourse et le coffre-fort ne se fabriquent jamais à l'établi, quelle que soit sa
     * configuration ni les mods chargés. Seules la bourse et le coffre-fort ont une recette de table (les pièces
     * n'ont que le change) : elles sont sans condition de mod, d'ingrédients vanilla, et la bourse comme les pièces
     * ne sont l'ingrédient d'aucune recette (le livre de recettes remplit la grille sans passer par
     * {@code Slot.mayPlace}).
     */
    @GameTest(template = "test/plancher", batch = "pack_monnaie")
    public static void laBourseEtLeCoffreSeFabriquentSurLaTableSeulement(GameTestHelper helper) throws java.io.IOException {
        var manager = helper.getLevel().getRecipeManager();
        var access = helper.getLevel().registryAccess();
        List<Item> argent = List.of(objet("oneforallsurvival", "copper_coin"), objet("oneforallsurvival", "silver_coin"),
                objet("oneforallsurvival", "gold_coin"), objet("oneforallsurvival", "emerald_coin"),
                objet("oneforallsurvival", "ruby_coin"), objet("oneforallsurvival", "purse"),
                objet("oneforallsurvival", "safe"));
        for (Item item : argent) {
            helper.assertTrue(item != null && item != net.minecraft.world.item.Items.AIR, "objet absent : " + item);
            List<ResourceLocation> aLEtabli = BenchCatalog.current().recipes().stream()
                    .filter(r -> r.result().is(item)).map(BenchRecipe::id).toList();
            helper.assertTrue(aLEtabli.isEmpty(), item + " ne devrait avoir aucune recette d'établi, vu " + aLEtabli);
            helper.assertTrue(BenchCatalog.isTableOnly(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item)),
                    item + " devrait porter l'étiquette table_only");
        }
        for (String nom : List.of("purse", "safe")) {
            ResourceLocation id = new ResourceLocation("oneforallsurvival", nom);
            Item item = objet("oneforallsurvival", nom);
            // Une seule recette, de table, formée, qui donne un exemplaire.
            List<ResourceLocation> recettes = recettesDonnant(helper, item);
            helper.assertTrue(recettes.equals(List.of(id)), nom + " : recettes vues " + recettes);
            Recipe<?> recette = manager.byKey(id).orElseThrow();
            helper.assertTrue(recette.getType() == net.minecraft.world.item.crafting.RecipeType.CRAFTING
                    && recette instanceof net.minecraft.world.item.crafting.ShapedRecipe,
                    nom + " devrait être une recette de table formée");
            helper.assertTrue(recette.getResultItem(access).is(item) && recette.getResultItem(access).getCount() == 1,
                    nom + " devrait donner un exemplaire");
            // Aucune condition : le fichier de données ne porte pas de « conditions ».
            try (var in = PackGameTests.class.getResourceAsStream("/data/oneforallsurvival/recipes/" + nom + ".json")) {
                helper.assertTrue(in != null, "fichier de recette absent : " + nom);
                String json = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                helper.assertTrue(!json.contains("conditions") && !json.contains("mod_loaded"),
                        nom + " ne devrait porter aucune condition de mod");
            }
            // Ingrédients vanilla, jamais de pièce ni de bourse.
            for (Ingredient ingredient : recette.getIngredients()) {
                // Une recette formée porte aussi les cases vides de sa grille : seuls les vrais ingrédients comptent.
                for (ItemStack pile : ingredient.getItems()) {
                    helper.assertTrue(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(pile.getItem())
                            .getNamespace().equals("minecraft"), nom + " : ingrédient non vanilla " + pile);
                }
            }
        }
        // Le coffre-fort se mine à la pioche (plus vite qu'à la main) et rend son objet ; qui le casse reste réglé par le bloc.
        tombentALaPioche(helper, "safe");
        // La bourse et les pièces ne sont l'ingrédient d'aucune recette, d'aucun type.
        for (Recipe<?> recette : manager.getRecipes()) {
            for (Ingredient ingredient : recette.getIngredients()) {
                for (ItemStack pile : ingredient.getItems()) {
                    helper.assertTrue(!pile.is(objet("oneforallsurvival", "purse")) && !argent.subList(0, 5).contains(pile.getItem())
                            || recette.getId().getPath().startsWith("coin_change/"),
                            "la monnaie est un ingrédient de " + recette.getId());
                }
            }
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot E2 : l'étal et le carnet de factures
    // ---------------------------------------------------------------------------------------------

    /** Une grille de table 3 x 3 garnie de ces objets (de gauche à droite, de haut en bas ; {@code null} = vide). */
    private static net.minecraft.world.inventory.CraftingContainer grille(Item... cases) {
        net.minecraft.world.inventory.AbstractContainerMenu menu = new net.minecraft.world.inventory.AbstractContainerMenu(null, 0) {
            @Override
            public ItemStack quickMoveStack(net.minecraft.world.entity.player.Player joueur, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(net.minecraft.world.entity.player.Player joueur) {
                return true;
            }
        };
        net.minecraft.world.inventory.TransientCraftingContainer grille =
                new net.minecraft.world.inventory.TransientCraftingContainer(menu, 3, 3);
        for (int i = 0; i < cases.length; i++) {
            grille.setItem(i, cases[i] == null ? ItemStack.EMPTY : new ItemStack(cases[i]));
        }
        return grille;
    }

    /** La recette de table que la grille déclenche, ou rien. */
    private static java.util.Optional<net.minecraft.world.item.crafting.CraftingRecipe> fabrique(GameTestHelper helper,
            net.minecraft.world.inventory.CraftingContainer grille) {
        return helper.getLevel().getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, grille,
                helper.getLevel());
    }

    private static boolean donne(java.util.Optional<net.minecraft.world.item.crafting.CraftingRecipe> trouvee, ResourceLocation id) {
        return trouvee.map(r -> r.getId().equals(id)).orElse(false);
    }

    private static String fichierDeRecette(GameTestHelper helper, String nom) throws java.io.IOException {
        try (var in = PackGameTests.class.getResourceAsStream("/data/oneforallsurvival/recipes/" + nom + ".json")) {
            helper.assertTrue(in != null, "fichier de recette absent : " + nom);
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    /**
     * L'étal : trois laines, deux bâtons, trois planches (forme {@code WWW / S S / PPP}), n'importe quelle laine et
     * n'importe quelles planches, sans condition de mod, un exemplaire. La forme est exigée.
     */
    @GameTest(template = "test/plancher", batch = "pack_commerce")
    public static void lEtalSeFabriqueALaTable(GameTestHelper helper) throws java.io.IOException {
        Item etal = objet("oneforallsurvival", "market_stall");
        ResourceLocation id = new ResourceLocation("oneforallsurvival", "market_stall");
        helper.assertTrue(etal != null && etal != net.minecraft.world.item.Items.AIR, "étal absent");
        helper.assertTrue(recettesDonnant(helper, etal).equals(List.of(id)), "recettes vues : " + recettesDonnant(helper, etal));
        Recipe<?> recette = helper.getLevel().getRecipeManager().byKey(id).orElseThrow();
        helper.assertTrue(recette instanceof net.minecraft.world.item.crafting.ShapedRecipe forme
                && forme.getWidth() == 3 && forme.getHeight() == 3, "recette formée 3 x 3 attendue");
        helper.assertTrue(recette.getResultItem(helper.getLevel().registryAccess()).is(etal)
                && recette.getResultItem(helper.getLevel().registryAccess()).getCount() == 1, "un exemplaire attendu");
        String json = fichierDeRecette(helper, "market_stall");
        helper.assertTrue(!json.contains("conditions") && !json.contains("mod_loaded"), "aucune condition de mod");
        helper.assertTrue(json.contains("minecraft:wool") && json.contains("minecraft:stick") && json.contains("minecraft:planks"),
                "laine, bâton, planches attendus");

        Item s = net.minecraft.world.item.Items.STICK;
        // Des laines et des planches de toutes sortes, la forme exacte : la recette se déclenche.
        for (Item[] pieces : new Item[][] {
                {net.minecraft.world.item.Items.WHITE_WOOL, net.minecraft.world.item.Items.OAK_PLANKS},
                {net.minecraft.world.item.Items.RED_WOOL, net.minecraft.world.item.Items.CRIMSON_PLANKS},
                {net.minecraft.world.item.Items.BLACK_WOOL, net.minecraft.world.item.Items.BAMBOO_PLANKS}}) {
            Item w = pieces[0];
            Item p = pieces[1];
            var trouvee = fabrique(helper, grille(w, w, w, s, null, s, p, p, p));
            helper.assertTrue(donne(trouvee, id), "la forme exacte devait donner l'étal : " + trouvee);
        }
        // Des laines et des planches mêlées : toujours l'étal (l'étiquette, pas une couleur).
        helper.assertTrue(donne(fabrique(helper, grille(net.minecraft.world.item.Items.RED_WOOL, net.minecraft.world.item.Items.WHITE_WOOL,
                net.minecraft.world.item.Items.BLUE_WOOL, s, null, s, net.minecraft.world.item.Items.OAK_PLANKS,
                net.minecraft.world.item.Items.SPRUCE_PLANKS, net.minecraft.world.item.Items.BIRCH_PLANKS)), id),
                "des laines et des planches mêlées devaient convenir");
        // Hors forme, rien : la forme est exigée.
        Item w = net.minecraft.world.item.Items.WHITE_WOOL;
        Item p = net.minecraft.world.item.Items.OAK_PLANKS;
        helper.assertTrue(!donne(fabrique(helper, grille(w, w, w, s, s, null, p, p, p)), id), "un bâton déplacé ne devait pas donner l'étal");
        helper.assertTrue(!donne(fabrique(helper, grille(p, p, p, s, null, s, w, w, w)), id), "la forme renversée ne devait pas donner l'étal");
        helper.succeed();
    }

    /**
     * Le carnet de factures : sans forme, un livre, une poche d'encre et du papier, sans condition de mod, un
     * exemplaire. Le livre, l'encre et la plume sont la recette du livre et de la plume vanilla ({@code writable_book}) :
     * elle reste intacte, et le carnet ne la recouvre pas (l'un des deux serait sinon infabricable).
     */
    @GameTest(template = "test/plancher", batch = "pack_commerce")
    public static void leCarnetSeFabriqueALaTable(GameTestHelper helper) throws java.io.IOException {
        Item carnet = objet("oneforallsurvival", "invoice_book");
        ResourceLocation id = new ResourceLocation("oneforallsurvival", "invoice_book");
        helper.assertTrue(carnet != null && carnet != net.minecraft.world.item.Items.AIR, "carnet absent");
        helper.assertTrue(recettesDonnant(helper, carnet).equals(List.of(id)), "recettes vues : " + recettesDonnant(helper, carnet));
        Recipe<?> recette = helper.getLevel().getRecipeManager().byKey(id).orElseThrow();
        helper.assertTrue(recette instanceof net.minecraft.world.item.crafting.ShapelessRecipe,
                "une recette sans forme attendue : " + recette.getClass());
        helper.assertTrue(recette.getResultItem(helper.getLevel().registryAccess()).is(carnet)
                && recette.getResultItem(helper.getLevel().registryAccess()).getCount() == 1, "un exemplaire attendu");
        String json = fichierDeRecette(helper, "invoice_book");
        helper.assertTrue(!json.contains("conditions") && !json.contains("mod_loaded"), "aucune condition de mod");
        for (Ingredient ingredient : recette.getIngredients()) {
            for (ItemStack pile : ingredient.getItems()) {
                helper.assertTrue(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(pile.getItem()).getNamespace()
                        .equals("minecraft"), "ingrédient non vanilla " + pile);
            }
        }
        Item livre = net.minecraft.world.item.Items.BOOK;
        Item encre = net.minecraft.world.item.Items.INK_SAC;
        Item papier = net.minecraft.world.item.Items.PAPER;
        // Dans n'importe quel ordre, dans n'importe quelles cases.
        var a = fabrique(helper, grille(livre, encre, papier, papier));
        var b = fabrique(helper, grille(null, papier, null, encre, null, papier, null, livre, null));
        helper.assertTrue(donne(a, id), "livre, encre, papiers (en haut) : " + a);
        helper.assertTrue(donne(b, id), "livre, encre, papiers (en vrac) : " + b);
        // Il manque un ingrédient : rien.
        helper.assertTrue(!donne(fabrique(helper, grille(livre, encre, papier)), id), "un papier de moins ne devait pas donner le carnet");
        // Le livre, l'encre et la plume : toujours la recette vanilla, pas le carnet.
        var plume = fabrique(helper, grille(livre, encre, net.minecraft.world.item.Items.FEATHER));
        helper.assertTrue(plume.isPresent() && plume.get().getResultItem(helper.getLevel().registryAccess())
                .is(net.minecraft.world.item.Items.WRITABLE_BOOK), "livre, encre, plume devait rester le livre et la plume : " + plume);
        helper.succeed();
    }

    /**
     * Ni l'étal, ni le carnet, ni la facture, ni le reçu ne se fabriquent à l'établi : aucune recette de l'établi ne
     * les donne ; l'étal et le carnet portent l'étiquette {@code table_only} (l'établi ne les prend jamais), la
     * facture et le reçu n'ont aucune recette, de quelque type que ce soit.
     */
    @GameTest(template = "test/plancher", batch = "pack_commerce")
    public static void niLEtalNiLeCarnetNiLaFactureALEtabli(GameTestHelper helper) {
        for (String nom : List.of("market_stall", "invoice_book", "invoice", "receipt")) {
            Item item = objet("oneforallsurvival", nom);
            helper.assertTrue(item != null && item != net.minecraft.world.item.Items.AIR, "objet absent : " + nom);
            List<ResourceLocation> aLEtabli = BenchCatalog.current().recipes().stream()
                    .filter(r -> r.result().is(item)).map(BenchRecipe::id).toList();
            helper.assertTrue(aLEtabli.isEmpty(), nom + " ne devrait avoir aucune recette d'établi, vu " + aLEtabli);
        }
        for (String nom : List.of("market_stall", "invoice_book")) {
            helper.assertTrue(BenchCatalog.isTableOnly(new ResourceLocation("oneforallsurvival", nom)), nom + " : étiquette table_only");
        }
        for (String nom : List.of("invoice", "receipt")) {
            List<ResourceLocation> recettes = recettesDonnant(helper, objet("oneforallsurvival", nom));
            helper.assertTrue(recettes.isEmpty(), nom + " ne devrait avoir aucune recette, vu " + recettes);
        }
        helper.succeed();
    }

    /**
     * Ni le trésor ni le tableau de la mairie ne se fabriquent : aucune recette chargée ne les donne, ni à la table ni à
     * l'établi, et l'établi ne les prend pas non plus par l'étiquette (objets de l'onglet créatif, posés par l'équipe
     * ou le maire).
     */
    @GameTest(template = "test/plancher", batch = "pack_tresor")
    public static void niLeTresorNiLeTableauNeSeFabriquent(GameTestHelper helper) {
        for (String nom : List.of("treasury", "town_board")) {
            Item item = objet("oneforallsurvival", nom);
            helper.assertTrue(item != null && item != net.minecraft.world.item.Items.AIR, "objet absent : " + nom);
            List<ResourceLocation> aLaTable = recettesDonnant(helper, item);
            helper.assertTrue(aLaTable.isEmpty(), nom + " ne devrait avoir aucune recette de table, vu " + aLaTable);
            List<ResourceLocation> aLEtabli = BenchCatalog.current().recipes().stream()
                    .filter(r -> r.result().is(item)).map(BenchRecipe::id).toList();
            helper.assertTrue(aLEtabli.isEmpty(), nom + " ne devrait avoir aucune recette d'établi, vu " + aLEtabli);
        }
        helper.succeed();
    }

    /** Un reçu d'échange à {@code donne} et {@code recu} piles : les clés de l'infobulle, avec l'argument des lignes « et N autres ». */
    private static List<String> infobulle(GameTestHelper helper, int donne, int recu) {
        var joueur = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(helper.getLevel());
        List<ItemStack> a = new java.util.ArrayList<>();
        List<ItemStack> b = new java.util.ArrayList<>();
        for (int i = 0; i < donne; i++) {
            a.add(new ItemStack(net.minecraft.world.item.Items.BREAD, i + 1));
        }
        for (int i = 0; i < recu; i++) {
            b.add(new ItemStack(net.minecraft.world.item.Items.APPLE, i + 1));
        }
        ItemStack recuPile = dev.oneforallsurvival.economy.Receipt.forTrade(joueur, joueur, a, b, 1L);
        List<String> out = new java.util.ArrayList<>();
        for (net.minecraft.network.chat.Component c : dev.oneforallsurvival.economy.Receipt.tooltip(recuPile)) {
            if (c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) {
                String cle = t.getKey().substring(t.getKey().lastIndexOf('.') + 1);
                out.add(t.getKey().endsWith(".more") ? "more:" + t.getArgs()[0] : cle);
            }
        }
        return out;
    }

    /** Chaque côté du reçu d'échange compte ses propres lignes cachées. */
    @GameTest(template = "test/plancher", batch = "pack_commerce")
    public static void chaqueCoteDuRecuCompteSesLignesCachees(GameTestHelper helper) {
        List<String> plein = infobulle(helper, 12, 12);
        int d = plein.indexOf("given");
        int r = plein.indexOf("received");
        helper.assertTrue(d >= 0 && r > d, "en-têtes : " + plein);
        helper.assertTrue(plein.subList(d, r).equals(List.of("given", "line", "line", "more:10")), "donné 12 : " + plein.subList(d, r));
        helper.assertTrue(plein.subList(r, plein.size()).equals(List.of("received", "line", "line", "more:10")),
                "reçu 12 : " + plein.subList(r, plein.size()));
        List<String> mixte = infobulle(helper, 1, 12);
        int d2 = mixte.indexOf("given");
        int r2 = mixte.indexOf("received");
        helper.assertTrue(mixte.subList(d2, r2).equals(List.of("given", "line")), "donné 1 : " + mixte.subList(d2, r2));
        helper.assertTrue(mixte.subList(r2, mixte.size()).equals(List.of("received", "line", "line", "more:10")),
                "reçu 12 (1 + 12) : " + mixte.subList(r2, mixte.size()));
        helper.succeed();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot E4 : le butin des mobs
    // ---------------------------------------------------------------------------------------------

    /** La table livrée se charge avec tout le pack : paliers, boss par le tag de Forge, marchand ambulant à rien. */
    @GameTest(template = "test/plancher", batch = "pack_butin")
    public static void laTableLivreeSeChargeAvecLePack(GameTestHelper helper) {
        dev.oneforallsurvival.economy.loot.MobCoinTables.setForTest(null);
        var table = dev.oneforallsurvival.economy.loot.MobCoinTables.current();
        helper.assertTrue(table.tierCount() == 4, "paliers : " + table.tierCount());
        java.util.function.Function<net.minecraft.world.entity.EntityType<?>, String> palier = type -> {
            var t = table.tierFor(ForgeRegistries.ENTITY_TYPES.getKey(type),
                    type.builtInRegistryHolder().tags().map(net.minecraft.tags.TagKey::location)
                            .collect(java.util.stream.Collectors.toSet()), type.getCategory(), false);
            return t == null ? "none" : t.id();
        };
        helper.assertTrue(palier.apply(net.minecraft.world.entity.EntityType.ZOMBIE).equals("common"), "zombie");
        helper.assertTrue(palier.apply(net.minecraft.world.entity.EntityType.WITHER).equals("boss"), "Wither");
        helper.assertTrue(palier.apply(net.minecraft.world.entity.EntityType.ENDER_DRAGON).equals("boss"), "dragon");
        helper.assertTrue(palier.apply(net.minecraft.world.entity.EntityType.COW).equals("wild_animal"), "vache");
        helper.assertTrue(palier.apply(net.minecraft.world.entity.EntityType.WANDERING_TRADER).equals("none"),
                "marchand ambulant");
        helper.assertTrue(palier.apply(net.minecraft.world.entity.EntityType.TRADER_LLAMA).equals("none"),
                "lama du marchand");
        helper.assertTrue(palier.apply(net.minecraft.world.entity.EntityType.VILLAGER).equals("none"), "villageois");
        helper.succeed();
    }

    /**
     * Un déployeur de Create (faux joueur) qui tue un zombie sauvage d'une épée ne fait naître aucune pièce et ne
     * touche pas au registre, même avec une table qui paie à coup sûr. Moteur créatif au nord, déployeur tourné vers
     * l'est en mode frappe, zombie deux blocs devant lui.
     */
    @GameTest(template = "test/plancher", batch = "pack_butin", setupTicks = 20, timeoutTicks = 900)
    public static void unDeployeurDeCreateNeDonneRien(GameTestHelper helper) {
        if (!ModList.get().isLoaded("create")) {
            helper.succeed();
            return;
        }
        ButinGameTests.degager(helper);
        var level = helper.getLevel();
        var registre = dev.oneforallsurvival.economy.EconomyLedger.get(level.getServer());
        long avant = registre.totalCreated(dev.oneforallsurvival.economy.MoneySource.MOB_LOOT);
        long mortsAvant = registre.lootKills();
        dev.oneforallsurvival.economy.loot.MobCoinTables.setForTest(ButinGameTests.tableCertaine());
        BlockPos deployeur = new BlockPos(1, 1, 3);
        BlockPos moteur = deployeur.north();
        Block blocDeployeur = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "deployer"));
        Block blocMoteur = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "creative_motor"));
        helper.assertTrue(blocDeployeur != null && blocDeployeur != Blocks.AIR, "déployeur introuvable");
        helper.assertTrue(blocMoteur != null && blocMoteur != Blocks.AIR, "moteur créatif introuvable");
        helper.setBlock(deployeur, avec(avec(blocDeployeur.defaultBlockState(), "facing", "east"),
                "axis_along_first", "false"));
        helper.setBlock(moteur, avec(blocMoteur.defaultBlockState(), "facing", "south"));
        net.minecraft.world.entity.monster.Zombie zombie =
                ButinGameTests.creer(helper, net.minecraft.world.entity.EntityType.ZOMBIE, deployeur.east(2), true);
        zombie.setNoAi(true);
        // Un joueur d'essai à plus de 128 blocs ferait disparaître le zombie au tick suivant (checkDespawn).
        zombie.setPersistenceRequired();
        zombie.setHealth(1f);
        // Qui a tué, lu à la mort même (la dernière source de dégâts s'efface au bout de 40 ticks).
        java.util.List<String> morts = new java.util.concurrent.CopyOnWriteArrayList<>();
        java.util.function.Consumer<net.minecraftforge.event.entity.living.LivingDeathEvent> temoin = event -> {
            if (event.getEntity() == zombie) {
                var tueur = event.getSource().getEntity();
                morts.add((tueur instanceof net.minecraftforge.common.util.FakePlayer ? "faux:" : "autre:")
                        + event.getSource().getMsgId() + ":" + (tueur == null ? "personne" : tueur.getClass().getName()));
            }
        };
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST,
                false, net.minecraftforge.event.entity.living.LivingDeathEvent.class, temoin);
        Runnable rendre = () -> {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(temoin);
            dev.oneforallsurvival.economy.loot.MobCoinTables.setForTest(null);
            helper.setBlock(deployeur, Blocks.AIR);
            helper.setBlock(moteur, Blocks.AIR);
            ButinGameTests.ranger(helper);
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(fauxJoueur(helper.getBlockEntity(deployeur)) != null,
                        "le faux joueur du déployeur n'est pas prêt"))
                .thenExecute(() -> {
                    BlockEntity be = helper.getBlockEntity(deployeur);
                    net.minecraft.world.entity.player.Player joueur = fauxJoueur(be);
                    if (!(joueur instanceof net.minecraftforge.common.util.FakePlayer)) {
                        rendre.run();
                        helper.fail("le joueur du déployeur n'est pas un faux joueur : " + joueur);
                    }
                    joueur.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                            new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
                    try {
                        be.getClass().getMethod("changeMode").invoke(be);
                    } catch (ReflectiveOperationException e) {
                        rendre.run();
                        throw new IllegalStateException(e);
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(!zombie.isAlive(), "le déployeur n'a pas tué le zombie"))
                .thenIdle(3)
                .thenExecute(() -> {
                    long pieces = ButinGameTests.valeur(helper);
                    long apres = registre.totalCreated(dev.oneforallsurvival.economy.MoneySource.MOB_LOOT);
                    long mortsApres = registre.lootKills();
                    rendre.run();
                    helper.assertTrue(morts.size() == 1 && morts.get(0).startsWith("faux:"),
                            "le zombie n'a pas été tué par le faux joueur : " + morts + ", retiré " + zombie.getRemovalReason()
                                    + ", vie " + zombie.getHealth());
                    helper.assertTrue(pieces == 0, "pièces au sol : " + pieces);
                    helper.assertTrue(apres == avant && mortsApres == mortsAvant,
                            "registre : " + avant + " puis " + apres + ", morts " + mortsAvant + " puis " + mortsApres);
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot E5 : les quêtes
    // ---------------------------------------------------------------------------------------------

    /**
     * Deux déployeurs de Create (faux joueurs) devant un vrai joueur qui a une quête de pose de planches et une quête
     * de casse de pierre : l'un pose des planches, l'autre casse une pierre née du gabarit (non marquée). Aucune
     * progression ; les planches posées par le déployeur sont marquées « posé ». Clés de série au 18 novembre 2026,
     * jamais dépassées par l'horloge réelle du passage : aucun renouvellement pendant l'essai.
     */
    @GameTest(template = "test/plancher", batch = "pack_quetes", setupTicks = 20, timeoutTicks = 900)
    public static void unDeployeurDeCreateNAvanceRien(GameTestHelper helper) {
        if (!ModList.get().isLoaded("create")) {
            helper.succeed();
            return;
        }
        ButinGameTests.degager(helper);
        var level = helper.getLevel();
        Block blocDeployeur = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "deployer"));
        Block blocMoteur = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "creative_motor"));
        helper.assertTrue(blocDeployeur != null && blocDeployeur != Blocks.AIR, "déployeur introuvable");
        helper.assertTrue(blocMoteur != null && blocMoteur != Blocks.AIR, "moteur créatif introuvable");
        BlockPos poseur = new BlockPos(1, 1, 2);
        BlockPos casseur = new BlockPos(1, 1, 5);
        BlockPos planche = poseur.east(2);
        BlockPos pierre = casseur.east(2);
        helper.setBlock(pierre, Blocks.STONE);
        for (BlockPos deployeur : List.of(poseur, casseur)) {
            helper.setBlock(deployeur, avec(avec(blocDeployeur.defaultBlockState(), "facing", "east"),
                    "axis_along_first", "false"));
            helper.setBlock(deployeur.north(), avec(blocMoteur.defaultBlockState(), "facing", "south"));
        }
        // Le jour des quêtes du carnet est celui de l'horloge de l'économie : une date figée périme le carnet dès le
        // lendemain (6 h), et le service le remplace avant le geste.
        var maintenant = dev.oneforallsurvival.economy.EconomyClock.now();
        JoueurDeTest simule = JoueurDeTest.rejoindre(level, "QueteDeployeur",
                helper.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 1, 7.5)));
        var joueur = simule.joueur();
        var coin = helper.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 1, 7.5));
        joueur.teleportTo(coin.x, coin.y, coin.z);
        joueur.gameMode.changeGameModeForPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var book = new dev.oneforallsurvival.economy.quest.QuestBook();
        var pose = new dev.oneforallsurvival.economy.quest.Quest("essai_planches",
                dev.oneforallsurvival.economy.quest.QuestCategory.PLACE,
                dev.oneforallsurvival.economy.quest.QuestTarget.parse("#minecraft:planks").orElseThrow(), 4, 10L, 0,
                false, null);
        var casse = new dev.oneforallsurvival.economy.quest.Quest("essai_pierre",
                dev.oneforallsurvival.economy.quest.QuestCategory.BREAK,
                dev.oneforallsurvival.economy.quest.QuestTarget.parse("#minecraft:base_stone_overworld").orElseThrow(), 4,
                10L, 0, false, null);
        book.setSeries(dev.oneforallsurvival.economy.quest.QuestGenerator.Series.DAILY,
                dev.oneforallsurvival.economy.quest.QuestService.today(maintenant), List.of(pose, casse));
        book.setSeries(dev.oneforallsurvival.economy.quest.QuestGenerator.Series.WEEKLY,
                dev.oneforallsurvival.economy.quest.QuestService.week(maintenant), List.of());
        book.saveTo(joueur);
        Runnable rendre = () -> {
            for (BlockPos deployeur : List.of(poseur, casseur)) {
                helper.setBlock(deployeur, Blocks.AIR);
                helper.setBlock(deployeur.north(), Blocks.AIR);
            }
            if (simule.connecte()) {
                simule.quitter();
            }
            ButinGameTests.ranger(helper);
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(fauxJoueur(helper.getBlockEntity(poseur)) != null
                        && fauxJoueur(helper.getBlockEntity(casseur)) != null, "faux joueurs des déployeurs pas prêts"))
                .thenExecute(() -> {
                    net.minecraft.world.entity.player.Player a = fauxJoueur(helper.getBlockEntity(poseur));
                    net.minecraft.world.entity.player.Player b = fauxJoueur(helper.getBlockEntity(casseur));
                    if (!(a instanceof net.minecraftforge.common.util.FakePlayer)
                            || !(b instanceof net.minecraftforge.common.util.FakePlayer)) {
                        rendre.run();
                        helper.fail("un déployeur n'a pas de faux joueur : " + a + ", " + b);
                    }
                    a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                            new ItemStack(net.minecraft.world.item.Items.OAK_PLANKS, 16));
                    b.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                            new ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE));
                    try {
                        BlockEntity be = helper.getBlockEntity(casseur);
                        be.getClass().getMethod("changeMode").invoke(be);
                    } catch (ReflectiveOperationException e) {
                        rendre.run();
                        throw new IllegalStateException(e);
                    }
                })
                .thenWaitUntil(() -> {
                    helper.assertBlockPresent(Blocks.OAK_PLANKS, planche);
                    helper.assertBlockPresent(Blocks.AIR, pierre);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    var relu = dev.oneforallsurvival.economy.quest.QuestBook.of(joueur).daily();
                    boolean marquee = dev.oneforallsurvival.economy.quest.PlacedBlocks.isPlaced(level,
                            helper.absolutePos(planche));
                    rendre.run();
                    helper.assertTrue(relu.get(0).progress() == 0, "pose : " + relu.get(0).progress());
                    helper.assertTrue(relu.get(1).progress() == 0, "casse : " + relu.get(1).progress());
                    helper.assertTrue(marquee, "planche du déployeur non marquée");
                })
                .thenSucceed();
    }

    /**
     * Un piston mécanique de Create (une rallonge, moteur créatif au sud) pousse du granite d'une case ; à l'arrêt du
     * moteur, la contraption se démonte et repose le granite par {@code Contraption.addBlocksToWorld} : la case est
     * marquée « posé », et sa casse par un vrai joueur n'avance pas sa quête de pierre. Témoin : un granite du gabarit
     * compte.
     */
    @GameTest(template = "test/plancher", batch = "pack_quetes", setupTicks = 20, timeoutTicks = 900)
    public static void unBlocDeplaceParUnPistonMecaniqueNeComptePas(GameTestHelper helper) {
        if (!ModList.get().isLoaded("create")) {
            helper.succeed();
            return;
        }
        ButinGameTests.degager(helper);
        var level = helper.getLevel();
        Block piston = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "mechanical_piston"));
        Block rallonge = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "piston_extension_pole"));
        Block blocMoteur = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "creative_motor"));
        helper.assertTrue(piston != null && piston != Blocks.AIR && rallonge != null && rallonge != Blocks.AIR
                && blocMoteur != null && blocMoteur != Blocks.AIR, "blocs de Create introuvables");
        BlockPos posPiston = new BlockPos(2, 1, 3);
        // Au sud, tourné vers le nord : le sens de rotation qui fait sortir le piston (au nord, il voulait rentrer).
        BlockPos moteur = posPiston.south();
        BlockPos depart = posPiston.east();
        BlockPos arrivee = depart.east();
        helper.setBlock(posPiston.west(), avec(rallonge.defaultBlockState(), "facing", "east"));
        helper.setBlock(depart, Blocks.GRANITE);
        helper.setBlock(posPiston, avec(avec(piston.defaultBlockState(), "facing", "east"), "axis_along_first", "false"));
        // Le jour des quêtes du carnet est celui de l'horloge de l'économie : une date figée périme le carnet dès le
        // lendemain (6 h), et le service le remplace avant le geste.
        var maintenant = dev.oneforallsurvival.economy.EconomyClock.now();
        JoueurDeTest simule = JoueurDeTest.rejoindre(level, "QuetePistonMeca",
                helper.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 1, 7.5)));
        var joueur = simule.joueur();
        var coin = helper.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 1, 7.5));
        joueur.teleportTo(coin.x, coin.y, coin.z);
        joueur.gameMode.changeGameModeForPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var book = new dev.oneforallsurvival.economy.quest.QuestBook();
        book.setSeries(dev.oneforallsurvival.economy.quest.QuestGenerator.Series.DAILY,
                dev.oneforallsurvival.economy.quest.QuestService.today(maintenant),
                List.of(new dev.oneforallsurvival.economy.quest.Quest("essai_pierre",
                        dev.oneforallsurvival.economy.quest.QuestCategory.BREAK,
                        dev.oneforallsurvival.economy.quest.QuestTarget.parse("#minecraft:base_stone_overworld")
                                .orElseThrow(), 4, 10L, 0, false, null)));
        book.setSeries(dev.oneforallsurvival.economy.quest.QuestGenerator.Series.WEEKLY,
                dev.oneforallsurvival.economy.quest.QuestService.week(maintenant), List.of());
        book.saveTo(joueur);
        java.util.function.IntSupplier progres = () ->
                dev.oneforallsurvival.economy.quest.QuestBook.of(joueur).daily().get(0).progress();
        Runnable rendre = () -> {
            for (int x = 0; x <= 7; x++) {
                helper.setBlock(new BlockPos(x, 1, 3), Blocks.AIR);
            }
            helper.setBlock(moteur, Blocks.AIR);
            if (simule.connecte()) {
                simule.quitter();
            }
            ButinGameTests.ranger(helper);
        };
        helper.setBlock(moteur, avec(blocMoteur.defaultBlockState(), "facing", "north"));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(helper.getBlockState(depart).getBlock() != Blocks.GRANITE,
                        "le piston n'a pas bougé, vitesse " + vitesse(helper.getBlockEntity(posPiston))))
                .thenIdle(40)
                .thenExecute(() -> helper.setBlock(moteur, Blocks.AIR))
                .thenWaitUntil(() -> helper.assertBlockPresent(Blocks.GRANITE, arrivee))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(dev.oneforallsurvival.economy.quest.PlacedBlocks.isPlaced(level,
                                helper.absolutePos(arrivee)), "granite reposé par la contraption non marqué");
                        joueur.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                                new ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE));
                        joueur.gameMode.destroyBlock(helper.absolutePos(arrivee));
                        helper.assertBlockPresent(Blocks.AIR, arrivee);
                        helper.assertTrue(progres.getAsInt() == 0, "casse du granite déplacé : " + progres.getAsInt());
                        BlockPos temoin = new BlockPos(2, 1, 6);
                        helper.setBlock(temoin, Blocks.GRANITE);
                        joueur.gameMode.destroyBlock(helper.absolutePos(temoin));
                        helper.assertTrue(progres.getAsInt() == 1, "témoin : " + progres.getAsInt());
                    } finally {
                        rendre.run();
                    }
                })
                .thenSucceed();
    }

    /**
     * Les poses de Create sans événement de Forge sont marquées : deux chemins réels appelés par réflexion, un tuyau
     * de lave qui se vide dans de l'eau ({@code FluidReactions.handlePipeSpillCollision}, réaction de repli de Create : pierre) et le pavage
     * d'une voie ({@code TrackPaver.placeBlockIfFree}, granite). Les deux blocs sont marqués, leur casse par un vrai
     * joueur n'avance pas sa quête de pierre ; témoin du gabarit : 1. Le rouleau mécanique
     * ({@code RollerMovementBehaviour.tryFill}) n'est pas monté ici (il faut une contraption en marche et son
     * {@code MovementContext}) : son mixin n'est vérifié qu'au bytecode et à la refmap.
     */
    @GameTest(template = "test/plancher", batch = "pack_quetes")
    public static void lesPosesSansEvenementDeCreateSontMarquees(GameTestHelper helper) throws Exception {
        if (!ModList.get().isLoaded("create")) {
            helper.succeed();
            return;
        }
        ButinGameTests.degager(helper);
        var level = helper.getLevel();
        // Le jour des quêtes du carnet est celui de l'horloge de l'économie : une date figée périme le carnet dès le
        // lendemain (6 h), et le service le remplace avant le geste.
        var maintenant = dev.oneforallsurvival.economy.EconomyClock.now();
        JoueurDeTest simule = JoueurDeTest.rejoindre(level, "QueteCreatePoses",
                helper.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 1, 7.5)));
        try {
            var joueur = simule.joueur();
            var coin = helper.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 1, 7.5));
            joueur.teleportTo(coin.x, coin.y, coin.z);
            joueur.gameMode.changeGameModeForPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            var book = new dev.oneforallsurvival.economy.quest.QuestBook();
            book.setSeries(dev.oneforallsurvival.economy.quest.QuestGenerator.Series.DAILY,
                    dev.oneforallsurvival.economy.quest.QuestService.today(maintenant),
                    List.of(new dev.oneforallsurvival.economy.quest.Quest("essai_pierre",
                            dev.oneforallsurvival.economy.quest.QuestCategory.BREAK,
                            dev.oneforallsurvival.economy.quest.QuestTarget.parse("#minecraft:base_stone_overworld")
                                    .orElseThrow(), 4, 10L, 0, false, null)));
            book.setSeries(dev.oneforallsurvival.economy.quest.QuestGenerator.Series.WEEKLY,
                    dev.oneforallsurvival.economy.quest.QuestService.week(maintenant), List.of());
            book.saveTo(joueur);
            java.util.function.IntSupplier progres = () ->
                    dev.oneforallsurvival.economy.quest.QuestBook.of(joueur).daily().get(0).progress();
            joueur.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                    new ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE));

            BlockPos tuyau = new BlockPos(2, 1, 2);
            helper.setBlock(tuyau, Blocks.WATER);
            Class.forName("com.simibubi.create.content.fluids.FluidReactions")
                    .getMethod("handlePipeSpillCollision", net.minecraft.world.level.Level.class, BlockPos.class,
                            net.minecraft.world.level.material.Fluid.class,
                            net.minecraft.world.level.material.FluidState.class)
                    .invoke(null, level, helper.absolutePos(tuyau), Fluids.LAVA, Fluids.WATER.getSource(false));
            helper.assertBlockPresent(Blocks.STONE, tuyau);
            helper.assertTrue(dev.oneforallsurvival.economy.quest.PlacedBlocks.isPlaced(level, helper.absolutePos(tuyau)),
                    "pierre du tuyau non marquée");
            joueur.gameMode.destroyBlock(helper.absolutePos(tuyau));
            helper.assertBlockPresent(Blocks.AIR, tuyau);
            helper.assertTrue(progres.getAsInt() == 0, "casse de la pierre du tuyau : " + progres.getAsInt());

            BlockPos voie = new BlockPos(4, 1, 2);
            Method paver = Class.forName("com.simibubi.create.content.trains.track.TrackPaver")
                    .getDeclaredMethod("placeBlockIfFree", net.minecraft.world.level.Level.class, BlockPos.class,
                            BlockState.class, boolean.class);
            paver.setAccessible(true);
            paver.invoke(null, level, helper.absolutePos(voie), Blocks.GRANITE.defaultBlockState(), false);
            helper.assertBlockPresent(Blocks.GRANITE, voie);
            helper.assertTrue(dev.oneforallsurvival.economy.quest.PlacedBlocks.isPlaced(level, helper.absolutePos(voie)),
                    "granite du pavage non marqué");
            joueur.gameMode.destroyBlock(helper.absolutePos(voie));
            helper.assertTrue(progres.getAsInt() == 0, "casse du granite pavé : " + progres.getAsInt());

            BlockPos temoin = new BlockPos(2, 1, 5);
            helper.setBlock(temoin, Blocks.GRANITE);
            joueur.gameMode.destroyBlock(helper.absolutePos(temoin));
            helper.assertTrue(progres.getAsInt() == 1, "témoin : " + progres.getAsInt());
        } finally {
            if (simule.connecte()) {
                simule.quitter();
            }
            ButinGameTests.ranger(helper);
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot E6 : le poste de fournisseur
    // ---------------------------------------------------------------------------------------------

    /**
     * Deux déployeurs de Create (faux joueurs) en mode frappe, pioche de diamant en main : l'un devant une pierre
     * (témoin : elle tombe), l'autre devant un poste de fournisseur, qui ne se casse jamais (aucune progression pour un
     * faux joueur, bris annulé). Le témoin cassé, on laisse encore 100 ticks au second.
     */
    @GameTest(template = "test/plancher", batch = "pack_poste", setupTicks = 20, timeoutTicks = 1200)
    public static void unDeployeurNeCassePasLePoste(GameTestHelper helper) {
        if (!ModList.get().isLoaded("create")) {
            helper.succeed();
            return;
        }
        ButinGameTests.degager(helper);
        Block blocDeployeur = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "deployer"));
        Block blocMoteur = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "creative_motor"));
        helper.assertTrue(blocDeployeur != null && blocDeployeur != Blocks.AIR, "déployeur introuvable");
        helper.assertTrue(blocMoteur != null && blocMoteur != Blocks.AIR, "moteur créatif introuvable");
        BlockPos temoin = new BlockPos(1, 1, 2);
        BlockPos casseur = new BlockPos(1, 1, 5);
        BlockPos pierre = temoin.east(2);
        BlockPos poste = casseur.east(2);
        helper.setBlock(pierre, Blocks.STONE);
        helper.setBlock(poste, dev.oneforallsurvival.grid.GridRegistry.POWER_STATION.get().defaultBlockState());
        for (BlockPos deployeur : List.of(temoin, casseur)) {
            helper.setBlock(deployeur, avec(avec(blocDeployeur.defaultBlockState(), "facing", "east"),
                    "axis_along_first", "false"));
            helper.setBlock(deployeur.north(), avec(blocMoteur.defaultBlockState(), "facing", "south"));
        }
        Runnable rendre = () -> {
            for (BlockPos deployeur : List.of(temoin, casseur)) {
                helper.setBlock(deployeur, Blocks.AIR);
                helper.setBlock(deployeur.north(), Blocks.AIR);
            }
            helper.setBlock(poste, Blocks.AIR);
            ButinGameTests.ranger(helper);
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(fauxJoueur(helper.getBlockEntity(temoin)) != null
                        && fauxJoueur(helper.getBlockEntity(casseur)) != null, "faux joueurs des déployeurs pas prêts"))
                .thenExecute(() -> {
                    for (BlockPos deployeur : List.of(temoin, casseur)) {
                        BlockEntity be = helper.getBlockEntity(deployeur);
                        net.minecraft.world.entity.player.Player joueur = fauxJoueur(be);
                        if (!(joueur instanceof net.minecraftforge.common.util.FakePlayer)) {
                            rendre.run();
                            helper.fail("le joueur du déployeur n'est pas un faux joueur : " + joueur);
                        }
                        joueur.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                                new ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE));
                        try {
                            be.getClass().getMethod("changeMode").invoke(be);
                        } catch (ReflectiveOperationException e) {
                            rendre.run();
                            throw new IllegalStateException(e);
                        }
                    }
                })
                .thenWaitUntil(() -> helper.assertBlockPresent(Blocks.AIR, pierre))
                .thenIdle(100)
                .thenExecute(() -> {
                    boolean present = helper.getBlockState(poste).is(dev.oneforallsurvival.grid.GridRegistry.POWER_STATION.get());
                    rendre.run();
                    helper.assertTrue(present, "le déployeur ne devait pas casser le poste");
                })
                .thenSucceed();
    }

    /** La vitesse d'un bloc cinétique de Create ({@code getSpeed}, lue par réflexion), pour les messages d'échec. */
    private static String vitesse(BlockEntity be) {
        if (be == null) {
            return "sans block entity";
        }
        try {
            return String.valueOf(be.getClass().getMethod("getSpeed").invoke(be));
        } catch (ReflectiveOperationException e) {
            return e.toString();
        }
    }

    /** Le faux joueur d'un déployeur de Create ({@code getPlayer}, lu par réflexion), ou {@code null}. */
    static net.minecraft.world.entity.player.Player fauxJoueur(BlockEntity be) {
        if (be == null) {
            return null;
        }
        try {
            return (net.minecraft.world.entity.player.Player) be.getClass().getMethod("getPlayer").invoke(be);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** L'état avec cette propriété (lue par son nom) à cette valeur. */
    static BlockState avec(BlockState etat, String nom, String valeur) {
        var propriete = etat.getBlock().getStateDefinition().getProperty(nom);
        if (propriete == null) {
            throw new IllegalStateException("propriété absente : " + nom + " sur " + etat);
        }
        return regler(etat, propriete, valeur);
    }

    private static <T extends Comparable<T>> BlockState regler(BlockState etat,
            net.minecraft.world.level.block.state.properties.Property<T> propriete, String valeur) {
        return etat.setValue(propriete, propriete.getValue(valeur)
                .orElseThrow(() -> new IllegalStateException("valeur " + valeur + " pour " + propriete.getName())));
    }

    // ---------------------------------------------------------------------------------------------
    // Lot E6, tâche 3 : la mesure du compteur jumelé, quel que soit le câble
    // ---------------------------------------------------------------------------------------------

    /** Une chaîne « source → poste → câble → compteur → disjoncteur → charge » le long de +X, sur une rangée. */
    private record Chaine(String nom, ReseauxDev.Reseau reseau, BlockPos poste, BlockPos compteur, BlockPos disjoncteur,
            BlockPos charge, BlockPos pointA, BlockPos pointB) {}

    /**
     * Même source (la créative de Crafts &amp; Additions, collée à l'arrière du poste), même charge d'essai, même durée
     * (200 ticks après le câblage) : poste → câble → compteur jumelé → disjoncteur → charge, une fois en liaison directe
     * et une fois par câble (fil de Crafts &amp; Additions, câble de New Age, fil de Crafts &amp; Additions jusqu'à la
     * boîte d'Advanced Electricity, comme {@link ReseauxDev}).
     *
     * <p>La charge ne sature jamais : c'est une machine en panne (elle ne consomme rien) que l'essai vide à chaque tic ;
     * ce qu'elle a reçu est la somme des vidanges et de son reste. Pour chaque chaîne : consommation du jour du client =
     * index du compteur = ce que la charge a reçu, non nul et différent de sa réserve (1 000 FE). Les chaînes ne livrent
     * pas la même quantité (débits des câbles) : l'essai ne compare pas les chaînes entre elles, il prouve que la mesure
     * est exacte sur chacune. Un mod absent : sa chaîne est écartée (journal), sans échec.
     */
    @GameTest(template = "test/plancher", batch = "pack_mesure_cable", setupTicks = 20, timeoutTicks = 400)
    public static void laMesureNeDependPasDuCable(GameTestHelper helper) {
        if (!ReseauxDev.Reseau.TEMOIN.disponible()) {
            helper.succeed();
            return;
        }
        var log = org.apache.logging.log4j.LogManager.getLogger("oneforallsurvival-reseaux");
        var level = helper.getLevel();
        var serveur = level.getServer();
        Block creative = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("createaddition", "creative_energy"));
        java.util.List<Chaine> chaines = new java.util.ArrayList<>();
        int z = 1;
        for (ReseauxDev.Reseau r : new ReseauxDev.Reseau[] {ReseauxDev.Reseau.TEMOIN, ReseauxDev.Reseau.CREATE_ADDITION,
                ReseauxDev.Reseau.NEW_AGE, ReseauxDev.Reseau.ADVANCED_ELECTRICITY}) {
            String nom = r == ReseauxDev.Reseau.TEMOIN ? "direct" : r.name().toLowerCase(java.util.Locale.ROOT);
            if (!r.disponible()) {
                log.info("[reseau] mesure_{} | IGNORE, mod {} absent", nom, r.modId);
                continue;
            }
            BlockPos source = helper.absolutePos(new BlockPos(0, 2, z));
            BlockPos poste = source.east(1);
            int premier = r == ReseauxDev.Reseau.TEMOIN ? 2 : 5;
            chaines.add(new Chaine(nom, r, poste, source.east(premier), source.east(premier + 1), source.east(premier + 2),
                    source.east(2), source.east(4)));
            z += 2;
        }
        java.util.List<String> journal = new java.util.ArrayList<>();
        java.util.Map<String, dev.oneforallsurvival.grid.supplier.PowerSupplier> fournisseurs = new java.util.HashMap<>();
        dev.oneforallsurvival.grid.supplier.PowerSuppliers registre =
                dev.oneforallsurvival.grid.supplier.PowerSuppliers.get(serveur);
        for (Chaine c : chaines) {
            BlockPos source = c.poste().west();
            // La charge, puis le disjoncteur et le compteur (sorties à l'est), le poste fondé, la source.
            level.setBlock(c.charge(), DevBlocks.testMachine().defaultBlockState(), Block.UPDATE_ALL);
            ((TestMachineBlockEntity) level.getBlockEntity(c.charge())).panne(true);
            level.setBlock(c.disjoncteur(), dev.oneforallsurvival.grid.GridRegistry.BREAKER.get().defaultBlockState()
                    .setValue(dev.oneforallsurvival.machine.InlineEnergyBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
            level.setBlock(c.compteur(), dev.oneforallsurvival.grid.GridRegistry.METER.get().defaultBlockState()
                    .setValue(dev.oneforallsurvival.machine.InlineEnergyBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
            var compteur = (dev.oneforallsurvival.grid.MeterBlockEntity) level.getBlockEntity(c.compteur());
            compteur.setSubscriber("Mesure " + c.nom());
            FournisseurDEssai.raccorder(serveur, compteur, java.util.UUID.randomUUID(), "Mesure " + c.nom());
            level.setBlock(c.poste(), dev.oneforallsurvival.grid.GridRegistry.POWER_STATION.get().defaultBlockState()
                    .setValue(dev.oneforallsurvival.machine.InlineEnergyBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
            var fonde = registre.found(java.util.UUID.randomUUID(), FournisseurDEssai.FONDATEUR,
                    "Mesure " + java.util.UUID.randomUUID().toString().substring(0, 8));
            registre.setStation(fonde.supplier().id(), net.minecraft.core.GlobalPos.of(level.dimension(), c.poste()));
            net.minecraft.nbt.CompoundTag donnees = new net.minecraft.nbt.CompoundTag();
            donnees.putString("supplier", fonde.supplier().id());
            level.getBlockEntity(c.poste()).load(donnees);
            fournisseurs.put(c.nom(), fonde.supplier());
            level.setBlock(source, creative.defaultBlockState(), Block.UPDATE_ALL);
            switch (c.reseau()) {
                case CREATE_ADDITION -> {
                    ReseauxDev.cliquer(level, "createaddition:connector", c.poste(), Direction.EAST, Direction.WEST, 1, journal);
                    ReseauxDev.cliquer(level, "createaddition:connector", c.compteur(), Direction.WEST, Direction.EAST, 1,
                            journal);
                }
                case NEW_AGE -> {
                    ReseauxDev.cliquer(level, "create_new_age:electrical_connector", c.poste(), Direction.EAST,
                            Direction.WEST, 1, journal);
                    ReseauxDev.cliquer(level, "create_new_age:electrical_connector", c.compteur(), Direction.WEST,
                            Direction.EAST, 1, journal);
                }
                case ADVANCED_ELECTRICITY -> {
                    ReseauxDev.cliquer(level, "createaddition:connector", c.poste(), Direction.EAST, Direction.WEST, 1, journal);
                    ReseauxDev.cliquer(level, "light_bulb_addon_create_crafts_and__addions:power_box", c.compteur(),
                            Direction.WEST, Direction.EAST, 1, journal);
                }
                default -> {
                }
            }
        }
        // La vidange des charges à chaque tic, posée au début du test (jamais depuis un rappel : leçon du 2026-11-10).
        java.util.Map<String, long[]> vidange = new java.util.HashMap<>();
        for (Chaine c : chaines) {
            vidange.put(c.nom(), new long[1]);
        }
        helper.onEachTick(() -> {
            for (Chaine c : chaines) {
                if (level.getBlockEntity(c.charge()) instanceof TestMachineBlockEntity m
                        && m.energy() instanceof dev.oneforallsurvival.machine.MachineEnergyStorage reserve) {
                    vidange.get(c.nom())[0] += reserve.consume(reserve.getEnergyStored());
                }
            }
        });
        // Le câblage 5 ticks plus tard (les connecteurs ont eu leur premier tic), comme la preuve du lot 0.
        helper.runAfterDelay(5, () -> {
            for (Chaine c : chaines) {
                switch (c.reseau()) {
                    case CREATE_ADDITION, ADVANCED_ELECTRICITY -> {
                        // Le connecteur du poste reçoit en passif (mode « pull ») ; celui du compteur pousse.
                        level.setBlock(c.pointA(), ReseauxDev.avec(level.getBlockState(c.pointA()), "mode", "pull"),
                                Block.UPDATE_ALL);
                        if (c.reseau() == ReseauxDev.Reseau.CREATE_ADDITION) {
                            level.setBlock(c.pointB(), ReseauxDev.avec(level.getBlockState(c.pointB()), "mode", "push"),
                                    Block.UPDATE_ALL);
                        }
                        ReseauxDev.tirerFil(level, "createaddition:copper_spool", c.pointA(), c.pointB(), journal);
                    }
                    case NEW_AGE -> ReseauxDev.tirerFil(level, "create_new_age:copper_wire", c.pointA(), c.pointB(), journal);
                    default -> {
                    }
                }
            }
        });
        helper.runAfterDelay(205, () -> {
            StringBuilder bilan = new StringBuilder();
            for (Chaine c : chaines) {
                var compteur = (dev.oneforallsurvival.grid.MeterBlockEntity) level.getBlockEntity(c.compteur());
                var charge = (TestMachineBlockEntity) level.getBlockEntity(c.charge());
                long jour = registre.clientOf(compteur.serial()).map(dev.oneforallsurvival.grid.supplier.PowerClient::feToday)
                        .orElse(-1L);
                long recu = vidange.get(c.nom())[0] + charge.energy().getEnergyStored();
                long sorti = registre.byId(fournisseurs.get(c.nom()).id()).map(
                        dev.oneforallsurvival.grid.supplier.PowerSupplier::outToday).orElse(-1L);
                String ligne = c.nom() + " : consommation du jour " + jour + ", index " + compteur.totalTransferred()
                        + ", reçu par la charge " + recu + ", sortie du poste " + sorti;
                log.info("[reseau] mesure_{} | {}", c.nom(), ligne);
                bilan.append(ligne).append(" ; ");
                helper.assertTrue(recu > 0, ligne + " : rien n'est arrivé, journal " + journal);
                helper.assertTrue(recu != 1000, ligne + " : la mesure ne doit pas venir de la réserve pleine");
                helper.assertTrue(jour == recu && compteur.totalTransferred() == recu, ligne);
            }
            log.info("[reseau] mesure | {}", bilan);
            for (Chaine c : chaines) {
                for (BlockPos p : List.of(c.poste().west(), c.poste(), c.pointA(), c.pointB(), c.compteur(), c.disjoncteur(),
                        c.charge())) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
            helper.succeed();
        });
    }

    /**
     * Une perceuse mécanique de Create devant un compteur jumelé : elle ne le casse pas (dureté -1, la perceuse ne passe
     * par aucun joueur). Un témoin, la même perceuse devant une pierre, prouve qu'elle perce. 100 ticks de plus au second.
     */
    @GameTest(template = "test/plancher", batch = "pack_compteur_perceuse", setupTicks = 20, timeoutTicks = 1200)
    public static void unePerceuseNeCassePasUnCompteurJumele(GameTestHelper helper) {
        if (!ModList.get().isLoaded("create")) {
            helper.succeed();
            return;
        }
        ButinGameTests.degager(helper);
        Block perceuse = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "mechanical_drill"));
        Block moteur = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "creative_motor"));
        helper.assertTrue(perceuse != null && perceuse != Blocks.AIR, "perceuse introuvable");
        BlockPos temoin = new BlockPos(2, 1, 2);
        BlockPos casseur = new BlockPos(2, 1, 5);
        BlockPos pierre = temoin.east();
        BlockPos compteur = casseur.east();
        helper.setBlock(pierre, Blocks.STONE);
        var be = poserCompteurJumele(helper, compteur);
        java.util.UUID numero = be.serial();
        for (BlockPos p : List.of(temoin, casseur)) {
            helper.setBlock(p, avec(perceuse.defaultBlockState(), "facing", "east"));
            helper.setBlock(p.west(), avec(moteur.defaultBlockState(), "facing", "east"));
        }
        Runnable rendre = () -> {
            for (BlockPos p : List.of(temoin, casseur)) {
                helper.setBlock(p, Blocks.AIR);
                helper.setBlock(p.west(), Blocks.AIR);
            }
            helper.setBlock(compteur, Blocks.AIR);
            ButinGameTests.ranger(helper);
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertBlockPresent(Blocks.AIR, pierre))
                .thenIdle(100)
                .thenExecute(() -> {
                    boolean present = helper.getBlockState(compteur).is(dev.oneforallsurvival.grid.GridRegistry.METER.get());
                    boolean jumele = jumele(helper, numero, compteur);
                    rendre.run();
                    helper.assertTrue(present && jumele, "la perceuse ne devait ni casser ni détacher le compteur jumelé");
                })
                .thenSucceed();
    }

    /**
     * Un engin de Create (un roulement mécanique, qui prend dans son engin le bloc collé devant lui dès qu'il tourne)
     * contre un compteur jumelé : il ne l'emporte pas, le compteur reste en place et jumelé. Un témoin, le même roulement
     * devant une pierre, prouve qu'il assemble (la pierre quitte le monde pour l'engin).
     */
    @GameTest(template = "test/plancher", batch = "pack_compteur_engin", setupTicks = 20, timeoutTicks = 1200)
    public static void unEnginNEmportePasUnCompteurJumele(GameTestHelper helper) {
        if (!ModList.get().isLoaded("create")) {
            helper.succeed();
            return;
        }
        ButinGameTests.degager(helper);
        Block roulement = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "mechanical_bearing"));
        Block moteur = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "creative_motor"));
        helper.assertTrue(roulement != null && roulement != Blocks.AIR, "roulement mécanique introuvable");
        BlockPos temoin = new BlockPos(2, 1, 2);
        BlockPos tourneur = new BlockPos(2, 1, 5);
        BlockPos pierre = temoin.east();
        BlockPos compteur = tourneur.east();
        helper.setBlock(pierre, Blocks.STONE);
        var be = poserCompteurJumele(helper, compteur);
        java.util.UUID numero = be.serial();
        for (BlockPos p : List.of(temoin, tourneur)) {
            helper.setBlock(p, avec(roulement.defaultBlockState(), "facing", "east"));
            helper.setBlock(p.west(), avec(moteur.defaultBlockState(), "facing", "east"));
        }
        Runnable rendre = () -> {
            for (BlockPos p : List.of(temoin, tourneur)) {
                helper.setBlock(p.west(), Blocks.AIR);
                helper.setBlock(p, Blocks.AIR);
            }
            helper.setBlock(compteur, Blocks.AIR);
            helper.setBlock(pierre, Blocks.AIR);
            ButinGameTests.ranger(helper);
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!helper.getBlockState(pierre).is(Blocks.STONE),
                        "le roulement témoin n'a pas encore pris sa pierre dans son engin"))
                .thenIdle(100)
                .thenExecute(() -> {
                    boolean present = helper.getBlockState(compteur).is(dev.oneforallsurvival.grid.GridRegistry.METER.get());
                    boolean jumele = jumele(helper, numero, compteur);
                    rendre.run();
                    helper.assertTrue(present && jumele, "l'engin ne devait ni emporter ni détacher le compteur jumelé");
                })
                .thenSucceed();
    }

    /** Un compteur posé en {@code pos} (sortie à l'est) et raccordé par un fournisseur d'essai. */
    private static dev.oneforallsurvival.grid.MeterBlockEntity poserCompteurJumele(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, dev.oneforallsurvival.grid.GridRegistry.METER.get().defaultBlockState()
                .setValue(dev.oneforallsurvival.machine.InlineEnergyBlock.FACING, Direction.EAST));
        var be = (dev.oneforallsurvival.grid.MeterBlockEntity) helper.getBlockEntity(pos);
        be.setSubscriber("Automate");
        FournisseurDEssai.raccorder(helper, be);
        return be;
    }

    /** Ce compteur est-il encore jumelé, à cet endroit ? */
    private static boolean jumele(GameTestHelper helper, java.util.UUID numero, BlockPos pos) {
        var registre = dev.oneforallsurvival.grid.supplier.PowerSuppliers.get(helper.getLevel().getServer());
        return registre.clientOf(numero).isPresent() && registre.isPairedAt(numero,
                net.minecraft.core.GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(pos)));
    }

    /**
     * Un déployeur de Create (faux joueur) en mode frappe, pioche de diamant en main, devant un compteur jumelé : il ne
     * le casse pas (aucune progression pour un faux joueur, bris annulé) et le compteur reste raccordé. Un témoin devant
     * une pierre prouve qu'il casse ; on laisse encore 100 ticks au second.
     */
    @GameTest(template = "test/plancher", batch = "pack_compteur_jumele", setupTicks = 20, timeoutTicks = 1200)
    public static void unDeployeurNeCasseNiNOuvreUnCompteurJumele(GameTestHelper helper) {
        if (!ModList.get().isLoaded("create")) {
            helper.succeed();
            return;
        }
        ButinGameTests.degager(helper);
        Block blocDeployeur = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "deployer"));
        Block blocMoteur = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "creative_motor"));
        BlockPos temoin = new BlockPos(1, 1, 2);
        BlockPos casseur = new BlockPos(1, 1, 5);
        BlockPos pierre = temoin.east(2);
        BlockPos compteur = casseur.east(2);
        helper.setBlock(pierre, Blocks.STONE);
        helper.setBlock(compteur, dev.oneforallsurvival.grid.GridRegistry.METER.get().defaultBlockState());
        var be = (dev.oneforallsurvival.grid.MeterBlockEntity) helper.getBlockEntity(compteur);
        be.setSubscriber("Deployeur");
        FournisseurDEssai.raccorder(helper, be);
        java.util.UUID numero = be.serial();
        var registre = dev.oneforallsurvival.grid.supplier.PowerSuppliers.get(helper.getLevel().getServer());
        for (BlockPos deployeur : List.of(temoin, casseur)) {
            helper.setBlock(deployeur, avec(avec(blocDeployeur.defaultBlockState(), "facing", "east"),
                    "axis_along_first", "false"));
            helper.setBlock(deployeur.north(), avec(blocMoteur.defaultBlockState(), "facing", "south"));
        }
        Runnable rendre = () -> {
            for (BlockPos deployeur : List.of(temoin, casseur)) {
                helper.setBlock(deployeur, Blocks.AIR);
                helper.setBlock(deployeur.north(), Blocks.AIR);
            }
            helper.setBlock(compteur, Blocks.AIR);
            ButinGameTests.ranger(helper);
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(fauxJoueur(helper.getBlockEntity(temoin)) != null
                        && fauxJoueur(helper.getBlockEntity(casseur)) != null, "faux joueurs des déployeurs pas prêts"))
                .thenExecute(() -> {
                    for (BlockPos deployeur : List.of(temoin, casseur)) {
                        BlockEntity d = helper.getBlockEntity(deployeur);
                        net.minecraft.world.entity.player.Player joueur = fauxJoueur(d);
                        if (!(joueur instanceof net.minecraftforge.common.util.FakePlayer)) {
                            rendre.run();
                            helper.fail("le joueur du déployeur n'est pas un faux joueur : " + joueur);
                        }
                        joueur.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                                new ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE));
                        try {
                            d.getClass().getMethod("changeMode").invoke(d);
                        } catch (ReflectiveOperationException e) {
                            rendre.run();
                            throw new IllegalStateException(e);
                        }
                    }
                })
                .thenWaitUntil(() -> helper.assertBlockPresent(Blocks.AIR, pierre))
                .thenIdle(100)
                .thenExecute(() -> {
                    boolean present = helper.getBlockState(compteur).is(dev.oneforallsurvival.grid.GridRegistry.METER.get());
                    boolean jumele = registre.clientOf(numero).isPresent();
                    rendre.run();
                    helper.assertTrue(present, "le déployeur ne devait pas casser le compteur jumelé");
                    helper.assertTrue(jumele, "le compteur devait rester raccordé");
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Lot T2, tâche 4 : l'antenne d'un opérateur face à Create
    // ---------------------------------------------------------------------------------------------

    private static boolean estAntenne(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockState(pos).is(dev.oneforallsurvival.phone.PhoneRegistry.ANTENNA.get());
    }

    /**
     * Deux déployeurs de Create (faux joueurs) en mode frappe, pioche de diamant en main : l'un devant une pierre
     * (témoin : elle tombe), l'autre devant une antenne, qui ne se casse jamais (aucune progression pour un faux joueur,
     * bris annulé, dureté réservée). Le témoin cassé, on laisse encore 100 ticks au second.
     */
    @GameTest(template = "test/plancher", batch = "pack_antenne_deployeur", setupTicks = 20, timeoutTicks = 1200)
    public static void unDeployeurNeCassePasLAntenne(GameTestHelper helper) {
        if (!ModList.get().isLoaded("create")) {
            helper.succeed();
            return;
        }
        ButinGameTests.degager(helper);
        Block blocDeployeur = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "deployer"));
        Block blocMoteur = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "creative_motor"));
        helper.assertTrue(blocDeployeur != null && blocDeployeur != Blocks.AIR, "déployeur introuvable");
        helper.assertTrue(blocMoteur != null && blocMoteur != Blocks.AIR, "moteur créatif introuvable");
        BlockPos temoin = new BlockPos(1, 1, 2);
        BlockPos casseur = new BlockPos(1, 1, 5);
        BlockPos pierre = temoin.east(2);
        BlockPos antenne = casseur.east(2);
        helper.setBlock(pierre, Blocks.STONE);
        helper.setBlock(antenne, dev.oneforallsurvival.phone.PhoneRegistry.ANTENNA.get());
        for (BlockPos deployeur : List.of(temoin, casseur)) {
            helper.setBlock(deployeur, avec(avec(blocDeployeur.defaultBlockState(), "facing", "east"),
                    "axis_along_first", "false"));
            helper.setBlock(deployeur.north(), avec(blocMoteur.defaultBlockState(), "facing", "south"));
        }
        // Le faux joueur du déployeur de Create rend l'UUID du joueur qui l'a posé (DeployerFakePlayer.getUUID, champ
        // owner) : celui du casseur porte l'UUID d'un ingénieur et l'outil de maintenance. Seule l'exclusion des faux
        // joueurs (AntennaRules) l'empêche alors de casser l'antenne (mutation M4 du tour 1 : rouge avec le pack).
        java.util.UUID ingenieur = java.util.UUID.nameUUIDFromBytes("pack_antenne_deployeur".getBytes(
                java.nio.charset.StandardCharsets.UTF_8));
        var livre = dev.oneforallsurvival.role.RoleSavedData.get(helper.getLevel().getServer()).book();
        livre.assign(ingenieur, dev.oneforallsurvival.role.RoleBook.ENGINEER_ROLE_ID);
        Runnable rendre = () -> {
            livre.assign(ingenieur, dev.oneforallsurvival.role.RoleBook.DEFAULT_ROLE_ID);
            for (BlockPos deployeur : List.of(temoin, casseur)) {
                helper.setBlock(deployeur, Blocks.AIR);
                helper.setBlock(deployeur.north(), Blocks.AIR);
            }
            helper.setBlock(antenne, Blocks.AIR);
            ButinGameTests.ranger(helper);
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(fauxJoueur(helper.getBlockEntity(temoin)) != null
                        && fauxJoueur(helper.getBlockEntity(casseur)) != null, "faux joueurs des déployeurs pas prêts"))
                .thenExecute(() -> {
                    for (BlockPos deployeur : List.of(temoin, casseur)) {
                        BlockEntity be = helper.getBlockEntity(deployeur);
                        net.minecraft.world.entity.player.Player joueur = fauxJoueur(be);
                        if (!(joueur instanceof net.minecraftforge.common.util.FakePlayer)) {
                            rendre.run();
                            helper.fail("le joueur du déployeur n'est pas un faux joueur : " + joueur);
                        }
                        joueur.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                                new ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE));
                        try {
                            if (deployeur.equals(casseur)) {
                                java.lang.reflect.Field proprietaire = null;
                                for (Class<?> c = joueur.getClass(); c != null && proprietaire == null; c = c.getSuperclass()) {
                                    for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                                        if (f.getName().equals("owner") && f.getType() == java.util.UUID.class) {
                                            proprietaire = f;
                                        }
                                    }
                                }
                                if (proprietaire == null) {
                                    rendre.run();
                                    helper.fail("champ owner introuvable sur " + joueur.getClass());
                                }
                                proprietaire.setAccessible(true);
                                proprietaire.set(joueur, ingenieur);
                                // L'outil frappe en main principale (la main secondaire du déployeur n'est pas gardée).
                                joueur.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                                        new ItemStack(dev.oneforallsurvival.repair.RepairRegistry.MAINTENANCE_TOOL.get()));
                                if (!ingenieur.equals(joueur.getUUID())) {
                                    rendre.run();
                                    helper.fail("le faux joueur du déployeur ne porte pas l'UUID de l'ingénieur : "
                                            + joueur.getUUID());
                                }
                            }
                            be.getClass().getMethod("changeMode").invoke(be);
                        } catch (ReflectiveOperationException e) {
                            rendre.run();
                            throw new IllegalStateException(e);
                        }
                    }
                })
                .thenWaitUntil(() -> helper.assertBlockPresent(Blocks.AIR, pierre))
                .thenIdle(100)
                .thenExecute(() -> {
                    boolean present = estAntenne(helper, antenne);
                    // Le vrai faux joueur du déployeur, à l'UUID de l'ingénieur et outil en main : aucun droit, aucune
                    // progression. Avec des droits, sa progression (0,0013 par tic, il est « en l'air ») ne ferait tomber
                    // l'antenne qu'après bien plus que l'attente : c'est la progression qui fait mordre l'essai (M4).
                    net.minecraft.world.entity.player.Player faux = fauxJoueur(helper.getBlockEntity(casseur));
                    boolean droit = faux != null && dev.oneforallsurvival.phone.net.AntennaRules.mayManage(faux, null);
                    float progression = faux == null || !present ? -1F : helper.getBlockState(antenne).getDestroyProgress(
                            faux, helper.getLevel(), helper.absolutePos(antenne));
                    rendre.run();
                    helper.assertTrue(present, "le déployeur ne devait pas casser l'antenne");
                    helper.assertTrue(faux != null && !droit && progression == 0.0F,
                            "le faux joueur du déployeur (UUID d'un ingénieur, outil en main) n'a ni droit ni progression : "
                                    + droit + ", " + progression);
                })
                .thenSucceed();
    }

    /**
     * Une perceuse mécanique de Create devant une antenne : elle ne la casse pas (dureté -1, la perceuse ne passe par
     * aucun joueur). Un témoin, la même perceuse devant une pierre, prouve qu'elle perce. Le second a ensuite trois fois
     * le temps du témoin (au moins 100 ticks) : la pierre a une dureté de 1,5, une antenne de dureté ordinaire (3,5) en
     * demanderait 2,3 fois plus, et 100 ticks fixes ne suffisaient pas à la percer (mutation de la tâche 4).
     */
    @GameTest(template = "test/plancher", batch = "pack_antenne_perceuse", setupTicks = 20, timeoutTicks = 1200)
    public static void unePerceuseNeCassePasLAntenne(GameTestHelper helper) {
        if (!ModList.get().isLoaded("create")) {
            helper.succeed();
            return;
        }
        ButinGameTests.degager(helper);
        Block perceuse = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "mechanical_drill"));
        Block moteur = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "creative_motor"));
        helper.assertTrue(perceuse != null && perceuse != Blocks.AIR, "perceuse introuvable");
        BlockPos temoin = new BlockPos(2, 1, 2);
        BlockPos casseur = new BlockPos(2, 1, 5);
        BlockPos pierre = temoin.east();
        BlockPos antenne = casseur.east();
        helper.setBlock(pierre, Blocks.STONE);
        helper.setBlock(antenne, dev.oneforallsurvival.phone.PhoneRegistry.ANTENNA.get());
        for (BlockPos p : List.of(temoin, casseur)) {
            helper.setBlock(p, avec(perceuse.defaultBlockState(), "facing", "east"));
            helper.setBlock(p.west(), avec(moteur.defaultBlockState(), "facing", "east"));
        }
        Runnable rendre = () -> {
            for (BlockPos p : List.of(temoin, casseur)) {
                helper.setBlock(p, Blocks.AIR);
                helper.setBlock(p.west(), Blocks.AIR);
            }
            helper.setBlock(antenne, Blocks.AIR);
            ButinGameTests.ranger(helper);
        };
        long[] fin = new long[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertBlockPresent(Blocks.AIR, pierre))
                .thenExecute(() -> {
                    long percee = helper.getTick();
                    fin[0] = percee + Math.max(100, 3 * percee);
                    org.apache.logging.log4j.LogManager.getLogger("oneforallsurvival-antenne").info(
                            "[antenne] perceuse : pierre percée au tick {}, antenne regardée jusqu'au tick {}", percee, fin[0]);
                })
                .thenWaitUntil(() -> helper.assertTrue(helper.getTick() >= fin[0], "attente de la perceuse"))
                .thenExecute(() -> {
                    boolean present = estAntenne(helper, antenne);
                    rendre.run();
                    helper.assertTrue(present, "la perceuse ne devait pas casser l'antenne");
                })
                .thenSucceed();
    }

    /**
     * Un engin de Create (un roulement mécanique, qui prend dans son engin le bloc collé devant lui dès qu'il tourne)
     * contre une antenne : il ne l'emporte pas. Un témoin, le même roulement devant une pierre, prouve qu'il assemble.
     */
    @GameTest(template = "test/plancher", batch = "pack_antenne_engin", setupTicks = 20, timeoutTicks = 1200)
    public static void unEnginNEmportePasLAntenne(GameTestHelper helper) {
        if (!ModList.get().isLoaded("create")) {
            helper.succeed();
            return;
        }
        ButinGameTests.degager(helper);
        Block roulement = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "mechanical_bearing"));
        Block moteur = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", "creative_motor"));
        helper.assertTrue(roulement != null && roulement != Blocks.AIR, "roulement mécanique introuvable");
        BlockPos temoin = new BlockPos(2, 1, 2);
        BlockPos tourneur = new BlockPos(2, 1, 5);
        BlockPos pierre = temoin.east();
        BlockPos antenne = tourneur.east();
        helper.setBlock(pierre, Blocks.STONE);
        helper.setBlock(antenne, dev.oneforallsurvival.phone.PhoneRegistry.ANTENNA.get());
        for (BlockPos p : List.of(temoin, tourneur)) {
            helper.setBlock(p, avec(roulement.defaultBlockState(), "facing", "east"));
            helper.setBlock(p.west(), avec(moteur.defaultBlockState(), "facing", "east"));
        }
        Runnable rendre = () -> {
            for (BlockPos p : List.of(temoin, tourneur)) {
                helper.setBlock(p.west(), Blocks.AIR);
                helper.setBlock(p, Blocks.AIR);
            }
            helper.setBlock(antenne, Blocks.AIR);
            helper.setBlock(pierre, Blocks.AIR);
            ButinGameTests.ranger(helper);
        };
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!helper.getBlockState(pierre).is(Blocks.STONE),
                        "le roulement témoin n'a pas encore pris sa pierre dans son engin"))
                .thenIdle(100)
                .thenExecute(() -> {
                    boolean present = estAntenne(helper, antenne);
                    rendre.run();
                    helper.assertTrue(present, "l'engin ne devait pas emporter l'antenne");
                })
                .thenSucceed();
    }

    /**
     * L'antenne est dans {@code create:non_movable} (notre fichier, {@code replace: false}), et la pierre témoin n'y est
     * pas : le tag est bien chargé et ne dit pas oui à tout. Lu aussi sans le pack (le tag est une donnée du mod).
     */
    @GameTest(template = "test/plancher", batch = "pack_antenne_tag")
    public static void lAntenneEstDansLeTagNonMovable(GameTestHelper helper) {
        var nonMovable = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
                new ResourceLocation("create", "non_movable"));
        helper.assertTrue(dev.oneforallsurvival.phone.PhoneRegistry.ANTENNA.get().defaultBlockState().is(nonMovable),
                "l'antenne doit être dans create:non_movable");
        helper.assertTrue(dev.oneforallsurvival.phone.PhoneRegistry.WALL_SOCKET.get().defaultBlockState().is(nonMovable),
                "la prise (témoin du fichier) doit y être");
        helper.assertTrue(!Blocks.STONE.defaultBlockState().is(nonMovable), "la pierre n'y est pas");
        helper.succeed();
    }

    /**
     * Lot M1, tâche 2 : une vraie seringue de Medical Remedies (morphine) et un vrai kit de perfusion d'Hospitals sont
     * refusés au citoyen (rien ne commence, pile intacte) ; le médecin, lui, ouvre le soin ciblé (témoin, tâche 3).
     */
    @GameTest(template = "test/plancher", batch = "pack_medecin")
    public static void uneVraieSeringueEstRefuseeAuCitoyen(GameTestHelper helper) {
        if (!ModList.get().isLoaded("marbledsfirstaid")) {
            helper.succeed();
            return;
        }
        try {
            var citoyen = SoinsReservesGameTests.joueur(helper, "pm_c", dev.oneforallsurvival.role.RoleBook.DEFAULT_ROLE_ID,
                    new net.minecraft.world.phys.Vec3(1.5, 1, 1.5));
            var medecin = SoinsReservesGameTests.joueur(helper, "pm_m", dev.oneforallsurvival.role.RoleBook.DOCTOR_ROLE_ID,
                    new net.minecraft.world.phys.Vec3(3.5, 1, 1.5));
            var c = citoyen.joueur();
            List<String> objets = new java.util.ArrayList<>(List.of("marbledsfirstaid:morphine_syringe",
                    "marbledsfirstaid:medkit"));
            if (ModList.get().isLoaded("hospitals")) {
                objets.add("hospitals:iv_kit");
            }
            for (String id : objets) {
                SoinsReservesGameTests.enMain(c, SoinsReservesGameTests.pile(new ResourceLocation(id), 1));
                var r = SoinsReservesGameTests.utiliser(c);
                helper.assertTrue(r == net.minecraft.world.InteractionResult.FAIL, id + " : refusé au citoyen (" + r + ")");
                helper.assertTrue(!c.isUsingItem() && c.getMainHandItem().getCount() == 1
                        && c.getMainHandItem().getDamageValue() == 0, id + " : rien ne commence, pile intacte");
            }
            var m = medecin.joueur();
            SoinsReservesGameTests.enMain(m, SoinsReservesGameTests.pile(
                    new ResourceLocation("marbledsfirstaid", "morphine_syringe"), 1));
            medecin.soinsOuvertsRecus();
            SoinsReservesGameTests.utiliser(m);
            // Tâche 3 : sur un joueur, le mod prend le soin de Medical Remedies (soin ciblé ouvert, objet inactif).
            helper.assertTrue(!m.isUsingItem() && medecin.soinsOuvertsRecus().size() == 1,
                    "le médecin ouvre le soin ciblé, Medical Remedies n'agit pas");
            helper.succeed();
        } finally {
            SoinsReservesGameTests.ranger();
        }
    }

    /** Lot M1, tâche 2 : la morphine de First Aid est un soin médical, refusée au citoyen, prise par le médecin. */
    @GameTest(template = "test/plancher", batch = "pack_medecin")
    public static void uneVraieMorphineDeFirstAidAussi(GameTestHelper helper) {
        try {
            var citoyen = SoinsReservesGameTests.joueur(helper, "pm_c", dev.oneforallsurvival.role.RoleBook.DEFAULT_ROLE_ID,
                    new net.minecraft.world.phys.Vec3(1.5, 1, 1.5));
            var medecin = SoinsReservesGameTests.joueur(helper, "pm_m", dev.oneforallsurvival.role.RoleBook.DOCTOR_ROLE_ID,
                    new net.minecraft.world.phys.Vec3(3.5, 1, 1.5));
            ResourceLocation morphine = new ResourceLocation("firstaid", "morphine");
            var c = citoyen.joueur();
            SoinsReservesGameTests.enMain(c, SoinsReservesGameTests.pile(morphine, 1));
            var r = SoinsReservesGameTests.utiliser(c);
            helper.assertTrue(r == net.minecraft.world.InteractionResult.FAIL && !c.isUsingItem()
                    && c.getMainHandItem().getCount() == 1, "morphine refusée au citoyen (" + r + ")");
            var m = medecin.joueur();
            SoinsReservesGameTests.enMain(m, SoinsReservesGameTests.pile(morphine, 1));
            SoinsReservesGameTests.utiliser(m);
            helper.assertTrue(m.isUsingItem(), "le médecin prend la morphine");
            m.stopUsingItem();
            helper.succeed();
        } finally {
            SoinsReservesGameTests.ranger();
        }
    }

    /**
     * Lot M2, tâche 7 : le vrai stéthoscope d'Hospitals sert. Plus dans la réserve des soins, rangé dans le tag des
     * stéthoscopes : le médecin reçoit la fiche (huit parties), le citoyen une ligne seule et aucun refus.
     */
    @GameTest(template = "test/plancher", batch = "pack_medecin")
    public static void unVraiStethoscope(GameTestHelper helper) {
        if (!ModList.get().isLoaded("hospitals")) {
            helper.succeed();
            return;
        }
        try {
            ResourceLocation id = new ResourceLocation("hospitals", "stethoscope");
            var pile = SoinsReservesGameTests.pile(id, 1);
            helper.assertTrue(pile.is(dev.oneforallsurvival.medical.StethoscopeService.STETHOSCOPES),
                    "dans le tag des stéthoscopes");
            helper.assertTrue(dev.oneforallsurvival.medical.CareItems.get(pile).isEmpty()
                    && dev.oneforallsurvival.medical.CareItems.levelOf(pile).isEmpty(), "sorti de la réserve des soins");
            var citoyen = SoinsReservesGameTests.joueur(helper, "pm_sc", dev.oneforallsurvival.role.RoleBook.DEFAULT_ROLE_ID,
                    new net.minecraft.world.phys.Vec3(1.5, 1, 1.5));
            var medecin = SoinsReservesGameTests.joueur(helper, "pm_sm", dev.oneforallsurvival.role.RoleBook.DOCTOR_ROLE_ID,
                    new net.minecraft.world.phys.Vec3(3.5, 1, 1.5));
            var c = citoyen.joueur();
            var m = medecin.joueur();
            SoinsReservesGameTests.enMain(c, SoinsReservesGameTests.pile(id, 1));
            SoinsReservesGameTests.enMain(m, SoinsReservesGameTests.pile(id, 1));
            citoyen.composantsRecus();
            medecin.diagnosticsRecus();
            SoinsReservesGameTests.regarder(c, m);
            var rc = c.interactOn(m, net.minecraft.world.InteractionHand.MAIN_HAND);
            helper.assertTrue(rc == net.minecraft.world.InteractionResult.CONSUME, "le citoyen écoute (" + rc + ")");
            helper.assertTrue(citoyen.clesRecues().stream().noneMatch(dev.oneforallsurvival.role.RoleGate.DOCTOR_ONLY_KEY::equals),
                    "aucun refus « Seul un médecin… »");
            dev.oneforallsurvival.medical.StethoscopeService.forget(m.getUUID());
            SoinsReservesGameTests.regarder(m, c);
            var rm = m.interactOn(c, net.minecraft.world.InteractionHand.MAIN_HAND);
            var fiches = medecin.diagnosticsRecus();
            helper.assertTrue(rm == net.minecraft.world.InteractionResult.CONSUME && fiches.size() == 1
                    && fiches.get(0).diagnosis().parts().size() == 8, "le médecin lit la fiche : " + rm + " " + fiches.size());
            helper.assertTrue(citoyen.diagnosticsRecus().isEmpty(), "le citoyen ne reçoit aucune fiche");
            helper.succeed();
        } finally {
            SoinsReservesGameTests.ranger();
        }
    }

    // --- Le médecin (lot M3, tâche 4) ------------------------------------------------------------

    private static final Set<String> MODS_DU_MEDECIN = Set.of("hospitals", "marbledsfirstaid", "firstaid");
    private static final Set<String> RETIRES = Set.of("hospitals:phone", "hospitals:tablet", "hospitals:computer",
            "hospitals:computer_chip", "hospitals:doctor_spawn_egg", "hospitals:nurse_spawn_egg",
            "hospitals:blood_type_tester");
    /**
     * Relevé de la tâche 4, par recette et par mod, avec le pack. Depuis le 19/12/2026 les premiers secours (bandage et
     * pansement de First Aid, tissu, sparadrap, bandages et attelle de Medical Remedies, garrot de Hospitals) restent à
     * la table de craft, sans ficelle : ils sont classés « décor » (restés à la table), non plus à la paillasse.
     */
    private static final Map<String, Integer> ATTENDUS = Map.of(
            "hospitals paillasse", 101, "hospitals décor", 128, "hospitals retirée", 7,
            "hospitals autre minecraft:smelting", 1,
            "marbledsfirstaid paillasse", 12, "marbledsfirstaid décor", 4, "marbledsfirstaid retirée", 1,
            "firstaid paillasse", 1, "firstaid décor", 2);

    private static boolean packDuMedecin() {
        return MODS_DU_MEDECIN.stream().allMatch(ModList.get()::isLoaded);
    }

    private static String cle(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    /**
     * Chaque recette de table, de tailleur ou de forgeron livrée par les trois mods : au catalogue de la paillasse, ou
     * restée à la table parce que c'est du décor, ou retirée. Rien d'autre, et les effectifs sont ceux du classement.
     */
    @GameTest(template = "test/plancher", batch = "pack_medecin")
    public static void aucuneRecetteDuMedecinNeResteSurLaTable(GameTestHelper helper) {
        if (!packDuMedecin()) {
            helper.succeed();
            return;
        }
        var server = helper.getLevel().getServer();
        var access = helper.getLevel().registryAccess();
        var table = helper.getLevel().getRecipeManager();
        Map<String, Integer> effectifs = new TreeMap<>();
        List<String> fautes = new ArrayList<>();
        server.getResourceManager().listResources("recipes", f -> MODS_DU_MEDECIN.contains(f.getNamespace())
                && f.getPath().endsWith(".json")).forEach((fichier, ressource) -> {
            JsonObject json;
            try (Reader lecture = ressource.openAsReader()) {
                json = JsonParser.parseReader(lecture).getAsJsonObject();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            String chemin = fichier.getPath();
            ResourceLocation id = new ResourceLocation(fichier.getNamespace(),
                    chemin.substring("recipes/".length(), chemin.length() - ".json".length()));
            String mod = id.getNamespace();
            var surTable = table.byKey(id).orElse(null);
            var auCatalogue = BenchCatalog.current().byId(id).orElse(null);
            if (!json.has("result")) {
                // Le fichier du mod est remplacé par une condition toujours fausse.
                effectifs.merge(mod + " retirée", 1, Integer::sum);
                if (surTable != null || auCatalogue != null) {
                    fautes.add(id + " devait ne plus exister");
                }
                return;
            }
            String type = json.get("type").getAsString();
            if (!Set.of("minecraft:crafting_shaped", "minecraft:crafting_shapeless", "minecraft:stonecutting",
                    "minecraft:smithing_transform").contains(type)) {
                effectifs.merge(mod + " autre " + type, 1, Integer::sum);
                return;
            }
            var brut = json.get("result");
            String resultat = brut.isJsonObject() ? brut.getAsJsonObject().get("item").getAsString()
                    : brut.getAsString();
            Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(resultat));
            if (RETIRES.contains(resultat)) {
                effectifs.merge(mod + " retirée", 1, Integer::sum);
                if (surTable != null || auCatalogue != null) {
                    fautes.add(id + " (" + resultat + ") devait être retirée");
                }
            } else if (porte(item, "table_decor") || porte(item, "table_only")) {
                effectifs.merge(mod + " décor", 1, Integer::sum);
                if (surTable == null || auCatalogue != null) {
                    fautes.add(id + " (" + resultat + ") devait rester à la table seule");
                }
            } else {
                effectifs.merge(mod + " paillasse", 1, Integer::sum);
                if (surTable != null || auCatalogue == null
                        || BenchCatalog.current().kindOf(id).orElse(null) != BenchKind.DOCTOR) {
                    fautes.add(id + " (" + resultat + ") devait être à la paillasse seule");
                }
            }
        });
        // Aucune recette d'un autre mod, ni ajoutée par script, ne fabrique sur la table un objet de la paillasse.
        for (Recipe<?> recette : table.getRecipes()) {
            var type = recette.getType();
            Item item = recette.getResultItem(access).getItem();
            if ((type == RecipeType.CRAFTING || type == RecipeType.STONECUTTING || type == RecipeType.SMITHING)
                    && MODS_DU_MEDECIN.contains(BuiltInRegistries.ITEM.getKey(item).getNamespace())
                    && !porte(item, "table_decor") && !porte(item, "table_only")) {
                fautes.add("encore à la table : " + recette.getId() + " (" + cle(item) + ")");
            }
        }
        helper.assertTrue(fautes.isEmpty(), fautes.size() + " fautes, dont " + fautes.stream().limit(8).toList()
                + " ; effectifs " + effectifs);
        com.mojang.logging.LogUtils.getLogger().info("Pack du medecin : effectifs {}, paillasse {} recettes",
                effectifs, BenchCatalog.current().recipes(BenchKind.DOCTOR).size());
        helper.assertTrue(effectifs.equals(ATTENDUS), "effectifs " + effectifs);
        helper.succeed();
    }

    /** Un objet retiré n'est plus l'ingrédient obligé d'aucune recette, et chaque ingrédient a un objet réel. */
    @GameTest(template = "test/plancher", batch = "pack_medecin")
    public static void aucuneRecetteNeDemandeUnObjetRetire(GameTestHelper helper) {
        if (!packDuMedecin()) {
            helper.succeed();
            return;
        }
        List<String> fautes = new ArrayList<>();
        for (BenchRecipe recette : BenchCatalog.current().recipes(BenchKind.DOCTOR)) {
            recette.ingredients().forEach(i -> juger(fautes, recette.id(), i));
        }
        for (Recipe<?> recette : helper.getLevel().getRecipeManager().getRecipes()) {
            if (MODS_DU_MEDECIN.contains(recette.getId().getNamespace())) {
                recette.getIngredients().stream().filter(i -> !i.isEmpty())
                        .forEach(i -> juger(fautes, recette.getId(), i));
            }
        }
        helper.assertTrue(fautes.isEmpty(), "recettes infaisables : " + fautes);
        helper.succeed();
    }

    private static void juger(List<String> fautes, ResourceLocation id, Ingredient ingredient) {
        var objets = GalvanicRecipe.realStacks(ingredient);
        if (objets.isEmpty() || objets.stream().allMatch(s -> RETIRES.contains(cle(s.getItem())))) {
            fautes.add(id + " " + ingredient.toJson());
        }
    }

    /** Chaque bloc de décor se fabrique vraiment : la table, devant les ingrédients d'une recette, le propose. */
    @GameTest(template = "test/plancher", batch = "pack_medecin")
    public static void chaqueDecorSeFabrique(GameTestHelper helper) {
        if (!packDuMedecin()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var table = level.getRecipeManager();
        List<String> manquants = new ArrayList<>();
        int decor = 0;
        for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(BenchCatalog.TABLE_DECOR)) {
            Item item = holder.value();
            if (!BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("hospitals")) {
                continue;
            }
            decor++;
            boolean faisable = table.getRecipes().stream()
                    .filter(r -> r.getResultItem(level.registryAccess()).is(item)).anyMatch(r -> {
                        if (r instanceof AbstractCookingRecipe) {
                            return true;
                        }
                        CraftingContainer grille = PaillasseCatalogueGameTests.grille();
                        int largeur = r instanceof ShapedRecipe forme ? forme.getWidth() : 3;
                        for (int i = 0; i < r.getIngredients().size(); i++) {
                            var objets = r.getIngredients().get(i).getItems();
                            if (objets.length > 0) {
                                grille.setItem(i / largeur * 3 + i % largeur, objets[0].copy());
                            }
                        }
                        // La table rend la première recette qui correspond : deux recettes jumelles se masquent.
                        return table.getRecipeFor(RecipeType.CRAFTING, grille, level)
                                .map(trouvee -> trouvee.assemble(grille, level.registryAccess()).is(item))
                                .orElse(false);
                    });
            if (!faisable) {
                manquants.add(cle(item));
            }
        }
        helper.assertTrue(manquants.isEmpty(), "décor infabricable : " + manquants + " sur " + decor);
        helper.assertTrue(decor == 123, "123 blocs de décor attendus, vu " + decor);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = "pack_medecin")
    public static void laPaillasseListeLesPremiersSecours(GameTestHelper helper) {
        // Le bandage de fortune reste à la portée d'un citoyen, avec ou sans le pack. Depuis le 19/12/2026 les autres
        // premiers secours aussi (table de craft, sans ficelle) ; la paillasse garde le reste (morphine...).
        Item fortune = objet("oneforallsurvival", "makeshift_bandage");
        helper.assertTrue(!recettesDonnant(helper, fortune).isEmpty(), "le bandage de fortune a quitté la table");
        if (!packDuMedecin()) {
            helper.succeed();
            return;
        }
        var paillasse = BenchCatalog.current().recipes(BenchKind.DOCTOR);
        for (String nom : List.of("firstaid:bandage", "firstaid:plaster", "marbledsfirstaid:bandages",
                "marbledsfirstaid:splint", "hospitals:tourniquet")) {
            Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(nom));
            helper.assertTrue(paillasse.stream().noneMatch(r -> r.result().is(item)), nom + " est passé à la paillasse");
            helper.assertTrue(!recettesDonnant(helper, item).isEmpty(), nom + " a quitté la table de craft");
        }
        Item morphine = ForgeRegistries.ITEMS.getValue(new ResourceLocation("firstaid:morphine"));
        helper.assertTrue(paillasse.stream().anyMatch(r -> r.result().is(morphine)), "la morphine reste à la paillasse");
        helper.assertTrue(recettesDonnant(helper, morphine).isEmpty(), "la morphine se fabrique encore hors paillasse");
        helper.succeed();
    }

    /** Medical Remedies 1.3.0.0 n'a aucune recette de mélangeur (relevé en tâche 0) : garde pour une mise à jour. */
    @GameTest(template = "test/plancher", batch = "pack_medecin")
    public static void aucuneRecetteDeMelangeurNeFabriqueUnSoin(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        List<ResourceLocation> melanges = helper.getLevel().getRecipeManager().getRecipes().stream()
                .filter(r -> String.valueOf(BuiltInRegistries.RECIPE_TYPE.getKey(r.getType())).equals("create:mixing"))
                .filter(r -> MODS_DU_MEDECIN.contains(
                        BuiltInRegistries.ITEM.getKey(r.getResultItem(access).getItem()).getNamespace()))
                .map(Recipe::getId).toList();
        helper.assertTrue(melanges.isEmpty(), "recettes de mélangeur : " + melanges);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = "pack_medecin")
    public static void laPharmacieEtSonPharmacienOntDisparu(GameTestHelper helper) {
        if (!ModList.get().isLoaded("hospitals")) {
            helper.succeed();
            return;
        }
        ResourceLocation nom = new ResourceLocation("hospitals", "pharmacist");
        helper.assertTrue(ForgeRegistries.VILLAGER_PROFESSIONS.containsKey(nom), "métier introuvable");
        var echanges = VillagerTrades.TRADES.get(ForgeRegistries.VILLAGER_PROFESSIONS.getValue(nom));
        int offres = echanges == null ? 0 : echanges.values().stream().mapToInt(a -> a.length).sum();
        helper.assertTrue(offres == 0, "le pharmacien vend encore " + offres + " offres");
        var ensemble = helper.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE_SET)
                .get(new ResourceLocation("hospitals", "pharmacy"));
        helper.assertTrue(ensemble != null && ensemble.structures().isEmpty(),
                "la pharmacie se génère encore : " + ensemble);
        helper.succeed();
    }

    /** La vraie recette d'alambic d'un soin de Medical Remedies : un support que personne n'a ouvert ne la fait pas. */
    @GameTest(template = "test/plancher", batch = "pack_medecin")
    public static void laMorphineNeSeDistillePasSansMedecin(GameTestHelper helper) {
        if (!packDuMedecin()) {
            helper.succeed();
            return;
        }
        Item morphine = ForgeRegistries.ITEMS.getValue(new ResourceLocation("marbledsfirstaid", "morphine"));
        BrewingRecipe recette = BrewingRecipeRegistry.getRecipes().stream()
                .filter(BrewingRecipe.class::isInstance).map(BrewingRecipe.class::cast)
                .filter(r -> r.getOutput().is(morphine)).findFirst().orElse(null);
        helper.assertTrue(recette != null, "pas de recette d'alambic pour la morphine");
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, Blocks.BREWING_STAND);
        BrewingStandBlockEntity support = (BrewingStandBlockEntity) helper.getBlockEntity(pos);
        support.setItem(0, recette.getInput().getItems()[0].copyWithCount(1));
        support.setItem(3, recette.getIngredient().getItems()[0].copyWithCount(1));
        support.setItem(4, new ItemStack(net.minecraft.world.item.Items.BLAZE_POWDER));
        helper.assertTrue(BrewingRecipeRegistry.hasOutput(support.getItem(0), support.getItem(3)),
                "témoin : le support sait distiller " + support.getItem(0));
        BlockPos absolu = helper.absolutePos(pos);
        for (int i = 0; i < 1000; i++) {
            BrewingStandBlockEntity.serverTick(helper.getLevel(), absolu, helper.getLevel().getBlockState(absolu),
                    support);
        }
        helper.assertTrue(!support.getItem(0).is(morphine) && !support.getItem(3).isEmpty(),
                "la morphine est sortie : " + support.getItem(0));
        helper.succeed();
    }

    /**
     * Lot M6 : Hospitals ne donne aucune recette au kit de perfusion ; le mod en ajoute une, à la paillasse du médecin
     * seule, en ingrédients que tout le monde trouve sans métier. Sans Hospitals, elle ne se charge pas.
     */
    @GameTest(template = "test/plancher", batch = "pack_medecin")
    public static void leKitDePerfusionSeCommandeALaPaillasse(GameTestHelper helper) {
        ResourceLocation id = new ResourceLocation("oneforallsurvival", "iv_kit");
        var recette = BenchCatalog.current().byId(id).orElse(null);
        helper.assertTrue(helper.getLevel().getRecipeManager().byKey(id).isEmpty(), "la recette du kit est à la table");
        if (!ModList.get().isLoaded("hospitals")) {
            helper.assertTrue(recette == null, "sans Hospitals, la recette du kit est chargée");
            helper.succeed();
            return;
        }
        Item kit = ForgeRegistries.ITEMS.getValue(new ResourceLocation("hospitals", "iv_kit"));
        helper.assertTrue(recette != null && recette.result().is(kit) && recette.result().getCount() == 1,
                "recette du kit absente du catalogue : " + recette);
        helper.assertTrue(BenchCatalog.current().kindOf(id).orElse(null) == BenchKind.DOCTOR,
                "le kit n'est pas à la paillasse du médecin : " + BenchCatalog.current().kindOf(id));
        helper.assertTrue(recettesDonnant(helper, kit).isEmpty(), "le kit se fabrique aussi hors paillasse");
        List<String> ingredients = recette.ingredients().stream()
                .flatMap(i -> GalvanicRecipe.realStacks(i).stream()).map(s -> cle(s.getItem())).sorted().toList();
        helper.assertTrue(ingredients.equals(List.of("minecraft:glass_bottle", "minecraft:iron_nugget",
                "minecraft:string", "minecraft:sugar")), "ingrédients du kit : " + ingredients);
        helper.succeed();
    }

    /** Lot M3, tâche 5 : le kit de perfusion d'Hospitals prend chacune des huit poches, sans aucun malus. */
    @GameTest(template = "test/plancher", batch = "pack_sang")
    public static void laTransfusionEstUniverselle(GameTestHelper helper) {
        if (!ModList.get().isLoaded("hospitals")) {
            helper.succeed();
            return;
        }
        try {
            JoueurDeTest joueur = SoinsReservesGameTests.joueur(helper, "pk_sang",
                    dev.oneforallsurvival.role.RoleBook.DOCTOR_ROLE_ID, new net.minecraft.world.phys.Vec3(1.5, 1, 1.5));
            net.minecraft.server.level.ServerPlayer p = joueur.joueur();
            Item usagee = ForgeRegistries.ITEMS.getValue(new ResourceLocation("hospitals", "bloodbagused"));
            for (String type : dev.oneforallsurvival.medical.BloodNeutralRules.TYPES) {
                Item poche = ForgeRegistries.ITEMS.getValue(
                        new ResourceLocation(dev.oneforallsurvival.medical.BloodNeutralRules.bagId(type)));
                p.getInventory().clearContent();
                p.removeAllEffects();
                p.getCooldowns().removeCooldown(ForgeRegistries.ITEMS.getValue(
                        new ResourceLocation("hospitals", "iv_kit")));
                SoinsReservesGameTests.enMain(p, SoinsReservesGameTests.pile(
                        new ResourceLocation("hospitals", "iv_kit"), 1));
                p.getInventory().setItem(5, new ItemStack(poche));
                dev.oneforallsurvival.medical.FirstAidBody.set(p,
                        ichttt.mods.firstaid.api.enums.EnumPlayerPart.LEFT_ARM, 1f);
                dev.oneforallsurvival.medical.FirstAidBody.set(p,
                        ichttt.mods.firstaid.api.enums.EnumPlayerPart.RIGHT_LEG, 1f);
                for (int i = 0; i < 40 && p.getHealth() >= p.getMaxHealth(); i++) {
                    p.doTick();
                }
                helper.assertTrue(p.getHealth() < p.getMaxHealth(), type + " : vie encore pleine");
                SoinsReservesGameTests.utiliser(p);
                helper.assertTrue(p.getInventory().countItem(poche) == 0 && p.getInventory().countItem(usagee) == 1,
                        type + " : poche non consommée " + p.getInventory().items);
                helper.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION)
                                && !p.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN)
                                && !p.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS),
                        type + " : " + p.getActiveEffects());
            }
            helper.succeed();
        } finally {
            SoinsReservesGameTests.ranger();
        }
    }
}
