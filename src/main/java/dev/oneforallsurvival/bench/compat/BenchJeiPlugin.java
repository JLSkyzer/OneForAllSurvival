package dev.oneforallsurvival.bench.compat;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.bench.BenchKind;
import dev.oneforallsurvival.bench.BenchRecipe;
import dev.oneforallsurvival.bench.BenchRegistry;
import dev.oneforallsurvival.bench.client.BenchClientState;
import dev.oneforallsurvival.bench.client.BenchFormat;
import dev.oneforallsurvival.bench.client.BenchTheme;
import dev.oneforallsurvival.farm.cellar.CellarRegistry;
import dev.oneforallsurvival.farm.cellar.FermentingRecipe;
import dev.oneforallsurvival.food.DryingRecipe;
import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.food.FoodTags;
import dev.oneforallsurvival.repair.GalvanicRecipe;
import dev.oneforallsurvival.repair.RepairRegistry;
import dev.oneforallsurvival.substance.ProcessingRecipe;
import dev.oneforallsurvival.substance.ProcessingStation;
import dev.oneforallsurvival.substance.SubstanceRegistry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vectorwing.farmersdelight.integration.jei.FDRecipeTypes;

/**
 * JEI : une catégorie par métier d'établi (« Établi d'ingénieur », « Paillasse de médecin ») bâtie sur le catalogue
 * que le client a reçu, l'établi du métier comme catalyseur, une catégorie « Bain galvanique » bâtie sur les recettes du bain (le bain comme catalyseur) et une catégorie du séchoir,
 * bâtie de même sur ses recettes. Les recettes d'un objet géré ont quitté la table : JEI n'y montre donc plus de recette de
 * table pour lui, seulement celle de l'établi.
 *
 * <p>Toute référence à JEI reste dans cette classe : le mod se charge sans JEI, qui seul instancie le
 * plugin. Le catalogue arrive par paquets, parfois après le démarrage de JEI (serveur dédié, rechargement) :
 * un abonné de {@link BenchClientState} rafraîchit alors les recettes de la catégorie.
 */
@JeiPlugin
public final class BenchJeiPlugin implements IModPlugin {

    /** Une catégorie par métier, nommée comme le bloc de son établi. */
    private static final Map<BenchKind, RecipeType<BenchRecipe>> TYPES = new EnumMap<>(BenchKind.class);

    static {
        for (BenchKind kind : BenchKind.values()) {
            TYPES.put(kind, RecipeType.create(OneForAllSurvival.MODID, kind.blockId().getPath(), BenchRecipe.class));
        }
    }

    public static final RecipeType<GalvanicRecipe> GALVANIC_TYPE =
            RecipeType.create(OneForAllSurvival.MODID, "galvanic_bath", GalvanicRecipe.class);

    public static final RecipeType<DryingRecipe> DRYING_TYPE =
            RecipeType.create(OneForAllSurvival.MODID, "drying", DryingRecipe.class);

    public static final RecipeType<FermentingRecipe> FERMENTING_TYPE =
            RecipeType.create(OneForAllSurvival.MODID, "fermenting", FermentingRecipe.class);

    public static final RecipeType<ProcessingRecipe> STILL_TYPE =
            RecipeType.create(OneForAllSurvival.MODID, "still", ProcessingRecipe.class);

    public static final RecipeType<ProcessingRecipe> LAB_TYPE =
            RecipeType.create(OneForAllSurvival.MODID, "clandestine_lab", ProcessingRecipe.class);

    private static final Logger LOGGER = LoggerFactory.getLogger("oneforallsurvival-jei");
    private static final ResourceLocation UID = new ResourceLocation(OneForAllSurvival.MODID, "jei");
    /** Propriété de développement : journalise ce que JEI montre pour un objet géré. */
    private static final boolean CHECK = System.getProperty("oneforallsurvival.jeicheck") != null;

    private static final int COLUMNS = 4;
    private static final int ROWS = 3;
    private static final int SLOT = 18;
    private static final int WIDTH = COLUMNS * SLOT + 8 + 26 + 4;
    private static final int HEIGHT = ROWS * SLOT + 12;

    /** Ce que JEI montre actuellement dans la catégorie ; remplacé quand un autre catalogue arrive. */
    private static final Map<BenchKind, List<BenchRecipe>> SHOWN = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile IJeiRuntime runtime;
    /** Recettes déjà signalées comme tronquées : un seul avertissement chacune. */
    private static final java.util.Set<ResourceLocation> TRUNCATED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Runnable listener = this::onCatalogChanged;

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        for (BenchKind kind : BenchKind.values()) {
            registration.addRecipeCategories(new Category(registration.getJeiHelpers().getGuiHelper(), kind));
        }
        registration.addRecipeCategories(new GalvanicCategory(registration.getJeiHelpers().getGuiHelper()),
                new DryingCategory(registration.getJeiHelpers().getGuiHelper()),
                new FermentingCategory(registration.getJeiHelpers().getGuiHelper()),
                new ProcessingCategory(registration.getJeiHelpers().getGuiHelper(), ProcessingStation.STILL),
                new ProcessingCategory(registration.getJeiHelpers().getGuiHelper(), ProcessingStation.LAB));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        for (BenchKind kind : BenchKind.values()) {
            List<BenchRecipe> catalog = BenchClientState.catalog(kind);
            SHOWN.put(kind, catalog);
            registration.addRecipes(TYPES.get(kind), catalog);
        }
        // Les recettes du bain sont des données ordinaires, déjà synchronisées avec le client.
        var level = Minecraft.getInstance().level;
        if (level != null) {
            registration.addRecipes(GALVANIC_TYPE,
                    level.getRecipeManager().getAllRecipesFor(RepairRegistry.GALVANIC_TYPE.get()));
            registration.addRecipes(DRYING_TYPE,
                    level.getRecipeManager().getAllRecipesFor(FoodRegistry.DRYING_TYPE.get()));
            registration.addRecipes(FERMENTING_TYPE,
                    level.getRecipeManager().getAllRecipesFor(CellarRegistry.FERMENTING_TYPE.get()));
            List<ProcessingRecipe> processing =
                    level.getRecipeManager().getAllRecipesFor(SubstanceRegistry.PROCESSING_TYPE.get());
            registration.addRecipes(STILL_TYPE,
                    processing.stream().filter(r -> r.station() == ProcessingStation.STILL).toList());
            registration.addRecipes(LAB_TYPE,
                    processing.stream().filter(r -> r.station() == ProcessingStation.LAB).toList());
        }
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        for (BenchKind kind : BenchKind.values()) {
            registration.addRecipeCatalyst(new ItemStack(BenchRegistry.item(kind)), TYPES.get(kind));
        }
        registration.addRecipeCatalyst(new ItemStack(RepairRegistry.GALVANIC_BATH_ITEM.get()), GALVANIC_TYPE);
        registration.addRecipeCatalyst(new ItemStack(FoodRegistry.DRYER_ITEM.get()), DRYING_TYPE);
        registration.addRecipeCatalyst(new ItemStack(CellarRegistry.FERMENTING_BARREL_ITEM.get()), FERMENTING_TYPE);
        registration.addRecipeCatalyst(new ItemStack(CellarRegistry.CHEESE_PRESS_ITEM.get()), FERMENTING_TYPE);
        registration.addRecipeCatalyst(new ItemStack(SubstanceRegistry.STILL_ITEM.get()), STILL_TYPE);
        registration.addRecipeCatalyst(new ItemStack(SubstanceRegistry.LAB_ITEM.get()), LAB_TYPE);
        // La marmite de cantine cuit les recettes du Cooking Pot : elle s'ajoute à sa catégorie, sans en créer une.
        registration.addRecipeCatalyst(new ItemStack(FoodRegistry.CANTEEN_POT_ITEM.get()), FDRecipeTypes.COOKING);
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
        BenchClientState.addCatalogListener(listener);
        // Un catalogue a pu arriver entre l'enregistrement des recettes et maintenant.
        if (Arrays.stream(BenchKind.values()).anyMatch(kind -> BenchClientState.catalog(kind) != SHOWN.get(kind))) {
            onCatalogChanged();
        } else {
            check("démarrage de JEI");
        }
    }

    @Override
    public void onRuntimeUnavailable() {
        BenchClientState.removeCatalogListener(listener);
        runtime = null;
    }

    /** Un autre catalogue est arrivé : on retire les anciennes recettes de JEI et on ajoute les nouvelles. */
    private void onCatalogChanged() {
        Minecraft.getInstance().execute(() -> {
            IJeiRuntime jei = runtime;
            if (jei == null) {
                return;
            }
            var manager = jei.getRecipeManager();
            boolean changed = false;
            for (BenchKind kind : BenchKind.values()) {
                List<BenchRecipe> next = BenchClientState.catalog(kind);
                List<BenchRecipe> old = SHOWN.getOrDefault(kind, List.of());
                if (next == old) {
                    continue;
                }
                if (!old.isEmpty()) {
                    manager.hideRecipes(TYPES.get(kind), old);
                }
                manager.addRecipes(TYPES.get(kind), next);
                SHOWN.put(kind, next);
                changed = true;
                LOGGER.info("JEI: catalogue {} rafraichi, {} recettes", kind.id(), next.size());
            }
            if (changed) {
                check("nouveau catalogue");
            }
        });
    }

    /**
     * Dev : pour chaque objet fabriqué par une recette de l'établi, combien de recettes de table et d'établi
     * JEI montre-t-il ? Une violation est un objet géré pour lequel JEI montre encore une recette de table.
     */
    private static void check(String moment) {
        IJeiRuntime jei = runtime;
        if (!CHECK || jei == null) {
            return;
        }
        for (BenchKind kind : BenchKind.values()) {
            check(jei, moment, kind, SHOWN.getOrDefault(kind, List.of()));
        }
    }

    private static void check(IJeiRuntime jei, String moment, BenchKind kind, List<BenchRecipe> shown) {
        if (shown.isEmpty()) {
            return;
        }
        java.util.Set<Item> seen = new java.util.LinkedHashSet<>();
        int violations = 0;
        int missing = 0;
        List<String> examples = new ArrayList<>();
        for (BenchRecipe recipe : shown) {
            ItemStack result = recipe.result();
            if (!seen.add(result.getItem())) {
                continue;
            }
            IFocus<ItemStack> focus = jei.getJeiHelpers().getFocusFactory()
                    .createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, result);
            long table = jei.getRecipeManager().createRecipeLookup(RecipeTypes.CRAFTING).limitFocus(List.of(focus))
                    .get().count();
            long bench = jei.getRecipeManager().createRecipeLookup(TYPES.get(kind)).limitFocus(List.of(focus)).get().count();
            if (table > 0) {
                violations++;
                if (examples.size() < 5) {
                    examples.add(result.getItem() + " (" + table + " table)");
                }
            }
            if (bench == 0) {
                missing++;
            }
        }
        LOGGER.info("JEI-CHECK ({}, {}) {} objets distincts sur {} recettes d'etabli : {} avec une recette de table"
                + " (violations), {} sans recette d'etabli {}", moment, kind.id(), seen.size(), shown.size(), violations,
                missing, examples);
    }

    /** Les ingrédients d'une recette regroupés par ensemble d'objets acceptés, avec leur nombre. */
    private static Map<List<Item>, List<ItemStack>> grouped(BenchRecipe recipe) {
        Map<List<Item>, int[]> counts = new LinkedHashMap<>();
        Map<List<Item>, Ingredient> first = new LinkedHashMap<>();
        for (Ingredient ingredient : recipe.ingredients()) {
            if (ingredient.isEmpty()) {
                continue;
            }
            List<Item> key = new ArrayList<>();
            for (ItemStack s : ingredient.getItems()) {
                key.add(s.getItem());
            }
            counts.computeIfAbsent(key, k -> new int[1])[0]++;
            first.putIfAbsent(key, ingredient);
        }
        Map<List<Item>, List<ItemStack>> out = new LinkedHashMap<>();
        for (Map.Entry<List<Item>, int[]> e : counts.entrySet()) {
            List<ItemStack> choices = new ArrayList<>();
            for (ItemStack s : first.get(e.getKey()).getItems()) {
                choices.add(s.copyWithCount(e.getValue()[0]));
            }
            out.put(e.getKey(), choices);
        }
        return out;
    }

    private static final class Category implements IRecipeCategory<BenchRecipe> {
        private final IDrawable icon;
        private final BenchKind kind;

        Category(IGuiHelper gui, BenchKind kind) {
            this.kind = kind;
            this.icon = gui.createDrawableItemStack(new ItemStack(BenchRegistry.item(kind)));
        }

        @Override
        public RecipeType<BenchRecipe> getRecipeType() {
            return TYPES.get(kind);
        }

        @Override
        public Component getTitle() {
            return Component.translatable(BenchRegistry.block(kind).getDescriptionId());
        }

        @Override
        public int getWidth() {
            return WIDTH;
        }

        @Override
        public int getHeight() {
            return HEIGHT;
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, BenchRecipe recipe, IFocusGroup focuses) {
            int i = 0;
            Map<List<Item>, List<ItemStack>> groups = grouped(recipe);
            if (groups.size() > COLUMNS * ROWS && TRUNCATED.add(recipe.id())) {
                LOGGER.warn("JEI: la recette {} a {} groupes d'ingredients, seuls {} sont montres", recipe.id(),
                        groups.size(), COLUMNS * ROWS);
            }
            for (List<ItemStack> choices : groups.values()) {
                if (i >= COLUMNS * ROWS) {
                    break;
                }
                builder.addSlot(RecipeIngredientRole.INPUT, 1 + (i % COLUMNS) * SLOT, 1 + (i / COLUMNS) * SLOT)
                        .addItemStacks(choices);
                i++;
            }
            builder.addSlot(RecipeIngredientRole.OUTPUT, COLUMNS * SLOT + 12, (ROWS * SLOT - SLOT) / 2 + 1)
                    .addItemStack(recipe.result());
        }

        @Override
        public void draw(BenchRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX,
                double mouseY) {
            var font = Minecraft.getInstance().font;
            graphics.drawString(font, Component.translatable("gui.oneforallsurvival.bench.time",
                    BenchFormat.duration(recipe.seconds())), 1, ROWS * SLOT + 3, 0xFF555555, false);
        }
    }

    /** La catégorie du bain : la pièce et le zinc à gauche, la pièce traitée à droite, durée et courant dessous. */
    private static final class GalvanicCategory implements IRecipeCategory<GalvanicRecipe> {
        private static final int G_WIDTH = 130;
        private static final int G_HEIGHT = 46;
        private final IDrawable icon;

        GalvanicCategory(IGuiHelper gui) {
            this.icon = gui.createDrawableItemStack(new ItemStack(RepairRegistry.GALVANIC_BATH_ITEM.get()));
        }

        @Override
        public RecipeType<GalvanicRecipe> getRecipeType() {
            return GALVANIC_TYPE;
        }

        @Override
        public Component getTitle() {
            return Component.translatable(RepairRegistry.GALVANIC_BATH.get().getDescriptionId());
        }

        @Override
        public int getWidth() {
            return G_WIDTH;
        }

        @Override
        public int getHeight() {
            return G_HEIGHT;
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, GalvanicRecipe recipe, IFocusGroup focuses) {
            builder.addSlot(RecipeIngredientRole.INPUT, 1, 1).addItemStacks(GalvanicRecipe.realStacks(recipe.ingredient()));
            List<ItemStack> zinc = new ArrayList<>();
            // Étiquette vide : Forge met une barrière, qu'on ne montre pas.
            for (ItemStack stack : GalvanicRecipe.realStacks(recipe.zinc())) {
                zinc.add(stack.copyWithCount(recipe.zincCount()));
            }
            builder.addSlot(RecipeIngredientRole.INPUT, 1, 19).addItemStacks(zinc);
            builder.addSlot(RecipeIngredientRole.OUTPUT, G_WIDTH - 19, 10).addItemStack(recipe.result());
        }

        @Override
        public void draw(GalvanicRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX,
                double mouseY) {
            var font = Minecraft.getInstance().font;
            // Les textes restent dans les marges : le temps sous les cases, le courant entre les cases et le résultat.
            graphics.drawString(font, BenchTheme.ellipsize(font, Component.translatable(
                    "gui.oneforallsurvival.galvanic.jei.time", BenchFormat.duration(Math.max(1, recipe.ticks() / 20)))
                    .getString(), G_WIDTH - 2), 1, G_HEIGHT - 9, 0xFF555555, false);
            graphics.drawString(font, BenchTheme.ellipsize(font, Component.translatable(
                    "gui.oneforallsurvival.galvanic.jei.energy", recipe.energyPerTick()).getString(),
                    G_WIDTH - 19 - 4 - 24), 24, 14, 0xFF555555, false);
        }
    }

    /** La catégorie du séchoir : l'aliment et le sel à gauche, la ration sèche et la ration salée à droite. */
    private static final class DryingCategory implements IRecipeCategory<DryingRecipe> {
        private static final int D_WIDTH = 170;
        private static final int D_HEIGHT = 56;
        private final IDrawable icon;

        DryingCategory(IGuiHelper gui) {
            this.icon = gui.createDrawableItemStack(new ItemStack(FoodRegistry.DRYER_ITEM.get()));
        }

        @Override
        public RecipeType<DryingRecipe> getRecipeType() {
            return DRYING_TYPE;
        }

        @Override
        public Component getTitle() {
            return Component.translatable(FoodRegistry.DRYER.get().getDescriptionId());
        }

        @Override
        public int getWidth() {
            return D_WIDTH;
        }

        @Override
        public int getHeight() {
            return D_HEIGHT;
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, DryingRecipe recipe, IFocusGroup focuses) {
            builder.addSlot(RecipeIngredientRole.INPUT, 1, 1).addItemStacks(GalvanicRecipe.realStacks(recipe.ingredient()));
            builder.addSlot(RecipeIngredientRole.OUTPUT, D_WIDTH - 19, 1).addItemStack(recipe.resultFor(false));
            if (recipe.saltable()) {
                // Étiquette vide : Forge met une barrière, qu'on ne montre pas.
                builder.addSlot(RecipeIngredientRole.INPUT, 1, 19)
                        .addItemStacks(GalvanicRecipe.realStacks(Ingredient.of(FoodTags.SALT)));
                builder.addSlot(RecipeIngredientRole.OUTPUT, D_WIDTH - 19, 19).addItemStack(recipe.resultFor(true));
            }
        }

        @Override
        public void draw(DryingRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX,
                double mouseY) {
            var font = Minecraft.getInstance().font;
            int right = D_WIDTH - 19 - 4;
            rightAligned(graphics, font, Component.translatable("gui.oneforallsurvival.dryer.jei.plain").getString(), right, 5);
            if (recipe.saltable()) {
                rightAligned(graphics, font, Component.translatable("gui.oneforallsurvival.dryer.jei.salted").getString(), right, 23);
            }
            graphics.drawString(font, BenchTheme.ellipsize(font, Component.translatable(
                    "gui.oneforallsurvival.dryer.jei.time", BenchFormat.duration(Math.max(1, recipe.ticks() / 20)))
                    .getString(), D_WIDTH - 2), 1, D_HEIGHT - 19, 0xFF555555, false);
            graphics.drawString(font, BenchTheme.ellipsize(font, Component.translatable(
                    "gui.oneforallsurvival.dryer.jei.energy", dev.oneforallsurvival.food.FoodConfig.dryerEnergy())
                    .getString(), D_WIDTH - 2), 1, D_HEIGHT - 9, 0xFF555555, false);
        }

        private static void rightAligned(GuiGraphics graphics, net.minecraft.client.gui.Font font, String text, int right,
                int y) {
            String shown = BenchTheme.ellipsize(font, text, right - 24);
            graphics.drawString(font, shown, right - font.width(shown), y, 0xFF555555, false);
        }
    }

    /** La catégorie de la cave : les ingrédients (avec leur nombre) à gauche, le produit à droite, la durée dessous. */
    private static final class FermentingCategory implements IRecipeCategory<FermentingRecipe> {
        private static final int F_WIDTH = 170;
        private static final int F_HEIGHT = 44;
        private final IDrawable icon;

        FermentingCategory(IGuiHelper gui) {
            this.icon = gui.createDrawableItemStack(new ItemStack(CellarRegistry.FERMENTING_BARREL_ITEM.get()));
        }

        @Override
        public RecipeType<FermentingRecipe> getRecipeType() {
            return FERMENTING_TYPE;
        }

        @Override
        public Component getTitle() {
            return Component.translatable("gui.oneforallsurvival.cellar.jei.title");
        }

        @Override
        public int getWidth() {
            return F_WIDTH;
        }

        @Override
        public int getHeight() {
            return F_HEIGHT;
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, FermentingRecipe recipe, IFocusGroup focuses) {
            int x = 1;
            for (FermentingRecipe.Entry entry : recipe.entries()) {
                List<ItemStack> shown = new ArrayList<>();
                for (ItemStack stack : GalvanicRecipe.realStacks(entry.ingredient())) {
                    ItemStack copy = stack.copy();
                    copy.setCount(entry.count());
                    shown.add(copy);
                }
                builder.addSlot(RecipeIngredientRole.INPUT, x, 1).addItemStacks(shown);
                x += SLOT;
            }
            builder.addSlot(RecipeIngredientRole.OUTPUT, F_WIDTH - 19, 1).addItemStack(recipe.result());
        }

        @Override
        public void draw(FermentingRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX,
                double mouseY) {
            var font = Minecraft.getInstance().font;
            graphics.drawString(font, BenchTheme.ellipsize(font, Component.translatable(
                    "gui.oneforallsurvival.cellar.jei.time", BenchFormat.duration(Math.max(1, recipe.ticks() / 20)))
                    .getString(), F_WIDTH - 2), 1, F_HEIGHT - 19, 0xFF555555, false);
            if (recipe.forgottenAfter() > 0) {
                graphics.drawString(font, BenchTheme.ellipsize(font, Component.translatable(
                        "gui.oneforallsurvival.cellar.jei.forgotten", BenchFormat.duration(recipe.forgottenAfter() / 20),
                        recipe.forgottenResult().getHoverName()).getString(), F_WIDTH - 2), 1, F_HEIGHT - 9, 0xFF555555,
                        false);
            }
        }
    }

    /** L'alambic et le labo : les ingrédients à gauche, le produit à droite, la durée et la chaleur dessous. */
    private static final class ProcessingCategory implements IRecipeCategory<ProcessingRecipe> {
        private static final int P_WIDTH = 170;
        private static final int P_HEIGHT = 44;
        private final ProcessingStation station;
        private final ItemStack block;
        private final IDrawable icon;

        ProcessingCategory(IGuiHelper gui, ProcessingStation station) {
            this.station = station;
            this.block = new ItemStack(station == ProcessingStation.STILL
                    ? SubstanceRegistry.STILL_ITEM.get() : SubstanceRegistry.LAB_ITEM.get());
            this.icon = gui.createDrawableItemStack(block);
        }

        @Override
        public RecipeType<ProcessingRecipe> getRecipeType() {
            return station == ProcessingStation.STILL ? STILL_TYPE : LAB_TYPE;
        }

        @Override
        public Component getTitle() {
            return block.getHoverName();
        }

        @Override
        public int getWidth() {
            return P_WIDTH;
        }

        @Override
        public int getHeight() {
            return P_HEIGHT;
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, ProcessingRecipe recipe, IFocusGroup focuses) {
            int x = 1;
            for (ProcessingRecipe.Entry entry : recipe.entries()) {
                List<ItemStack> shown = new ArrayList<>();
                for (ItemStack stack : GalvanicRecipe.realStacks(entry.ingredient())) {
                    ItemStack copy = stack.copy();
                    copy.setCount(entry.count());
                    shown.add(copy);
                }
                builder.addSlot(RecipeIngredientRole.INPUT, x, 1).addItemStacks(shown);
                x += SLOT;
            }
            builder.addSlot(RecipeIngredientRole.OUTPUT, P_WIDTH - 19, 1).addItemStack(recipe.result());
        }

        @Override
        public void draw(ProcessingRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX,
                double mouseY) {
            var font = Minecraft.getInstance().font;
            graphics.drawString(font, BenchTheme.ellipsize(font, Component.translatable(
                    "gui.oneforallsurvival.cellar.jei.time", BenchFormat.duration(Math.max(1, recipe.ticks() / 20)))
                    .getString(), P_WIDTH - 2), 1, P_HEIGHT - 19, 0xFF555555, false);
            graphics.drawString(font, BenchTheme.ellipsize(font, Component.translatable(station == ProcessingStation.STILL
                    ? "gui.oneforallsurvival.substance.jei.still" : "gui.oneforallsurvival.substance.jei.lab")
                    .getString(), P_WIDTH - 2), 1, P_HEIGHT - 9, 0xFF555555, false);
        }
    }
}
