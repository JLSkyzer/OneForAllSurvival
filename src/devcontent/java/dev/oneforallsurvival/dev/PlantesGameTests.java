package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.food.DryerBlockEntity;
import dev.oneforallsurvival.food.DryingRecipe;
import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.substance.BoneMealPlants;
import dev.oneforallsurvival.substance.SubstanceRegistry;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Lot S1 des substances : les plantes de l'île (129), le séchage (130) et le tabac à chicha (131). */
@GameTestHolder("substances")
@PrefixGameTestTemplate(false)
public final class PlantesGameTests {

    private static final BlockPos POS = new BlockPos(2, 2, 2);

    private PlantesGameTests() {}

    private static int count(List<ItemStack> drops, Item item) {
        return drops.stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static List<ItemStack> drops(GameTestHelper helper, BlockState state, BlockPos pos, ItemStack tool) {
        return Block.getDrops(state, helper.getLevel(), helper.absolutePos(pos), null, null, tool);
    }

    @GameTest(template = "test/plancher", batch = "plantes")
    public static void uneCultureMureRendFeuillesEtGraines(GameTestHelper helper) {
        helper.setBlock(POS.below(), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
        CropBlock[] crops = {SubstanceRegistry.TOBACCO_CROP.get(), SubstanceRegistry.DREAMHERB_CROP.get()};
        Item[] leaves = {SubstanceRegistry.TOBACCO_LEAF.get(), SubstanceRegistry.DREAMHERB_LEAF.get()};
        Item[] seeds = {SubstanceRegistry.TOBACCO_SEEDS.get(), SubstanceRegistry.DREAMHERB_SEEDS.get()};
        for (int i = 0; i < crops.length; i++) {
            List<ItemStack> mature = drops(helper, crops[i].getStateForAge(7), POS, ItemStack.EMPTY);
            helper.assertTrue(count(mature, leaves[i]) >= 1, "culture mûre sans feuille : " + mature);
            helper.assertTrue(count(mature, seeds[i]) >= 1, "culture mûre sans graine : " + mature);
            List<ItemStack> young = drops(helper, crops[i].getStateForAge(3), POS, ItemStack.EMPTY);
            helper.assertTrue(count(young, leaves[i]) == 0 && count(young, seeds[i]) == 1,
                    "culture jeune : une graine et aucune feuille attendues, vu " + young);
            helper.assertTrue(crops[i].defaultBlockState().is(net.minecraft.tags.BlockTags.CROPS),
                    "la culture doit être au tag minecraft:crops");
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = "plantes")
    public static void unPlantSauvageDonneFeuillesEtGraines(GameTestHelper helper) {
        List<ItemStack> tobacco = drops(helper, SubstanceRegistry.WILD_TOBACCO.get().defaultBlockState(), POS,
                ItemStack.EMPTY);
        helper.assertTrue(count(tobacco, SubstanceRegistry.TOBACCO_LEAF.get()) >= 1
                && count(tobacco, SubstanceRegistry.TOBACCO_SEEDS.get()) >= 1, "tabac sauvage : " + tobacco);
        List<ItemStack> dream = drops(helper, SubstanceRegistry.WILD_DREAMHERB.get().defaultBlockState(), POS,
                ItemStack.EMPTY);
        helper.assertTrue(count(dream, SubstanceRegistry.DREAMHERB_LEAF.get()) >= 1
                && count(dream, SubstanceRegistry.DREAMHERB_SEEDS.get()) >= 1, "herbe-songe sauvage : " + dream);
        List<ItemStack> sheared = drops(helper, SubstanceRegistry.WILD_TOBACCO.get().defaultBlockState(), POS,
                new ItemStack(Items.SHEARS));
        helper.assertTrue(count(sheared, SubstanceRegistry.WILD_TOBACCO_ITEM.get()) == 1,
                "à la cisaille, le plant se ramasse : " + sheared);
        helper.succeed();
    }

    /** 10 000 herbes : 1 sur 20 pour le tabac (500 attendues), 1 sur 50 pour l'herbe-songe (200). */
    @GameTest(template = "test/plancher", batch = "plantes_graines")
    public static void lesGrainesTombentAuxChancesReglees(GameTestHelper helper) {
        BlockState grass = Blocks.GRASS.defaultBlockState();
        int tobacco = 0;
        int dream = 0;
        for (int i = 0; i < 10_000; i++) {
            List<ItemStack> drops = drops(helper, grass, POS, ItemStack.EMPTY);
            tobacco += count(drops, SubstanceRegistry.TOBACCO_SEEDS.get());
            dream += count(drops, SubstanceRegistry.DREAMHERB_SEEDS.get());
        }
        helper.assertTrue(tobacco >= 400 && tobacco <= 600, "graines de tabac sur 10 000 herbes : " + tobacco);
        helper.assertTrue(dream >= 140 && dream <= 260, "graines d'herbe-songe sur 10 000 herbes : " + dream);
        int sheared = 0;
        for (int i = 0; i < 2_000; i++) {
            List<ItemStack> drops = drops(helper, grass, POS, new ItemStack(Items.SHEARS));
            sheared += count(drops, SubstanceRegistry.TOBACCO_SEEDS.get())
                    + count(drops, SubstanceRegistry.DREAMHERB_SEEDS.get());
        }
        helper.assertTrue(sheared == 0, "à la cisaille, aucune graine : " + sheared);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = "plantes_graines")
    public static void laGrandeHerbeNeTireQuUneFois(GameTestHelper helper) {
        helper.setBlock(POS.below(), Blocks.GRASS_BLOCK);
        BlockState lower = Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER);
        int alone = 0;
        helper.setBlock(POS, lower);
        helper.setBlock(POS.above(), Blocks.AIR);
        for (int i = 0; i < 1_000; i++) {
            alone += count(drops(helper, lower, POS, ItemStack.EMPTY), SubstanceRegistry.TOBACCO_SEEDS.get());
        }
        helper.assertTrue(alone == 0, "moitié orpheline : aucun tirage, vu " + alone);
        ServerLevel level = helper.getLevel();
        level.setBlock(helper.absolutePos(POS), lower, 2);
        level.setBlock(helper.absolutePos(POS.above()), lower.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), 2);
        int both = 0;
        for (int i = 0; i < 4_000; i++) {
            both += count(drops(helper, level.getBlockState(helper.absolutePos(POS)), POS, ItemStack.EMPTY),
                    SubstanceRegistry.TOBACCO_SEEDS.get());
        }
        helper.assertTrue(both >= 130 && both <= 280, "grande herbe entière : environ 200 sur 4 000, vu " + both);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = "plantes_os")
    public static void laPoudreDOsFaitParfoisPousserUnPlantSauvage(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos center = new BlockPos(3, 1, 3);
        for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, 6, 1, 6)) {
            helper.setBlock(pos, Blocks.GRASS_BLOCK);
        }
        clear(helper);
        BlockState grass = helper.getBlockState(center);
        BonemealableBlock target = (BonemealableBlock) grass.getBlock();
        for (int i = 0; i < 20; i++) {
            BoneMealPlants.grow(level, helper.absolutePos(center), target, grass, level.random, 0, 0);
        }
        helper.assertTrue(wild(helper) == 0, "à chance nulle, aucun plant sauvage");
        clear(helper);
        // Le vrai geste : la poudre d'os de Minecraft, qui passe par l'évènement du mod.
        int used = 0;
        for (int i = 0; i < 60 && wild(helper) == 0; i++) {
            // L'herbe poussée au-dessus du bloc visé ferait refuser la poudre suivante (Minecraft veut de l'air).
            clear(helper);
            ItemStack meal = new ItemStack(Items.BONE_MEAL);
            var player = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(level);
            boolean applied = net.minecraft.world.item.BoneMealItem.applyBonemeal(meal, level,
                    helper.absolutePos(center), player);
            helper.assertTrue(applied && meal.isEmpty(), "la poudre d'os doit être consommée");
            used++;
        }
        helper.assertTrue(wild(helper) > 0, "aucun plant sauvage après " + used + " poudres d'os");
        clear(helper);
        helper.succeed();
    }

    private static void clear(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(0, 2, 0, 6, 3, 6)) {
            helper.setBlock(pos, Blocks.AIR);
        }
    }

    private static int wild(GameTestHelper helper) {
        int n = 0;
        for (BlockPos pos : BlockPos.betweenClosed(0, 2, 0, 6, 2, 6)) {
            BlockState state = helper.getBlockState(pos);
            if (state.is(SubstanceRegistry.WILD_TOBACCO.get()) || state.is(SubstanceRegistry.WILD_DREAMHERB.get())) {
                n++;
            }
        }
        return n;
    }

    @GameTest(template = "test/plancher", batch = "plantes", timeoutTicks = 900)
    public static void lesFeuillesSeSechentAuFourEtAuSechoir(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Item[][] pairs = {{SubstanceRegistry.TOBACCO_LEAF.get(), SubstanceRegistry.DRIED_TOBACCO.get()},
                {SubstanceRegistry.DREAMHERB_LEAF.get(), SubstanceRegistry.DRIED_DREAMHERB.get()}};
        for (Item[] pair : pairs) {
            SimpleContainer input = new SimpleContainer(new ItemStack(pair[0]));
            var furnace = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level);
            helper.assertTrue(furnace.isPresent()
                    && furnace.get().getResultItem(level.registryAccess()).is(pair[1])
                    && furnace.get().getCookingTime() == 2400, "four : " + pair[0]);
            var dryer = level.getRecipeManager().getRecipeFor(FoodRegistry.DRYING_TYPE.get(), input, level);
            helper.assertTrue(dryer.isPresent(), "séchoir : " + pair[0]);
            DryingRecipe recipe = dryer.get();
            helper.assertTrue(recipe.resultFor(false).is(pair[1]) && !recipe.saltable()
                    && recipe.resultFor(true).is(pair[1]) && recipe.ticks() < 2400, "séchoir : " + recipe.ticks());
        }
        // Au séchoir, le sel reste dans sa case : des feuilles ne se salent pas.
        helper.setBlock(POS, FoodRegistry.DRYER.get());
        DryerBlockEntity be = (DryerBlockEntity) helper.getBlockEntity(POS);
        be.inventory().setStackInSlot(DryerBlockEntity.SLOT_INPUT, new ItemStack(SubstanceRegistry.TOBACCO_LEAF.get()));
        be.inventory().setStackInSlot(DryerBlockEntity.SLOT_SALT, new ItemStack(FoodRegistry.SALT.get()));
        helper.onEachTick(() -> be.energy().receiveEnergy(DryerBlockEntity.MAX_RECEIVE, false));
        helper.succeedWhen(() -> {
            helper.assertTrue(be.inventory().getStackInSlot(DryerBlockEntity.SLOT_OUTPUT)
                    .is(SubstanceRegistry.DRIED_TOBACCO.get()), "pas encore sec : " + be.progress());
            helper.assertTrue(be.inventory().getStackInSlot(DryerBlockEntity.SLOT_SALT).getCount() == 1,
                    "le sel ne doit pas être pris");
        });
    }

    @GameTest(template = "test/plancher", batch = "plantes")
    public static void leTabacAChichaSeFaitALaTableEtPorteSonEtiquette(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ResourceLocation id = new ResourceLocation("oneforallsurvival", "shisha_tobacco");
        var recipe = level.getRecipeManager().byKey(id);
        helper.assertTrue(recipe.isPresent(), "la recette doit rester à la table de craft");
        helper.assertTrue(BenchCatalog.current().kindOf(id).isEmpty(), "aucun établi ne doit la prendre");
        long leaves = recipe.get().getIngredients().stream()
                .filter(i -> i.test(new ItemStack(SubstanceRegistry.DRIED_TOBACCO.get()))).count();
        long sugar = recipe.get().getIngredients().stream()
                .filter(i -> i.test(new ItemStack(Items.SUGAR))).count();
        helper.assertTrue(leaves == 2 && sugar == 1, "2 tabacs + 1 sucre : " + leaves + " + " + sugar);
        helper.assertTrue(new ItemStack(SubstanceRegistry.SHISHA_TOBACCO.get()).is(ItemTags.create(id)),
                "le tabac à chicha porte le tag du même nom");
        helper.assertTrue(!new ItemStack(SubstanceRegistry.TOBACCO_LEAF.get()).is(ItemTags.create(id)),
                "une feuille fraîche ne se fume pas");
        helper.succeed();
    }

    /** Un bloc ou un objet sans fichier de modèle s'affiche en damier violet et noir : aucun du mod ne doit manquer. */
    @GameTest(template = "test/plancher", batch = "plantes")
    public static void aucunBlocNiObjetSansModele(GameTestHelper helper) {
        List<String> manques = new java.util.ArrayList<>();
        net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKeys().stream()
                .filter(id -> id.getNamespace().equals("oneforallsurvival") && !id.getPath().startsWith("test_") && !id.getPath().startsWith("dev_"))
                .filter(id -> absent("blockstates/" + id.getPath()))
                .forEach(id -> manques.add("bloc " + id.getPath()));
        net.minecraftforge.registries.ForgeRegistries.ITEMS.getKeys().stream()
                .filter(id -> id.getNamespace().equals("oneforallsurvival") && !id.getPath().startsWith("test_") && !id.getPath().startsWith("dev_"))
                .filter(id -> absent("models/item/" + id.getPath()))
                .forEach(id -> manques.add("objet " + id.getPath()));
        helper.assertTrue(manques.isEmpty(), "sans modèle : " + manques);
        helper.succeed();
    }

    private static boolean absent(String chemin) {
        return PlantesGameTests.class.getResource("/assets/oneforallsurvival/" + chemin + ".json") == null;
    }

    /** Les plants sauvages sont inscrits dans leurs biomes au démarrage : sans cela le monde n'en ferait jamais. */
    @GameTest(template = "test/plancher", batch = "plantes")
    public static void lesPlantsSauvagesSontInscritsDansLeursBiomes(GameTestHelper helper) {
        porte(helper, net.minecraft.world.level.biome.Biomes.PLAINS, "patch_wild_tobacco");
        porte(helper, net.minecraft.world.level.biome.Biomes.SAVANNA, "patch_wild_tobacco");
        porte(helper, net.minecraft.world.level.biome.Biomes.RIVER, "patch_wild_dreamherb");
        porte(helper, net.minecraft.world.level.biome.Biomes.FOREST, "patch_wild_coffee");
        porte(helper, net.minecraft.world.level.biome.Biomes.JUNGLE, "patch_wild_coffee");
        helper.succeed();
    }

    private static void porte(GameTestHelper helper,
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome> biome, String plant) {
        var cle = new ResourceLocation("oneforallsurvival", plant);
        boolean la = helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                .getOrThrow(biome).getGenerationSettings().features().stream()
                .flatMap(net.minecraft.core.HolderSet::stream)
                .anyMatch(f -> f.unwrapKey().map(k -> k.location().equals(cle)).orElse(false));
        helper.assertTrue(la, plant + " absent de " + biome.location());
    }
}
