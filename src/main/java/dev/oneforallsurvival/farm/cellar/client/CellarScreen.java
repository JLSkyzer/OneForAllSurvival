package dev.oneforallsurvival.farm.cellar.client;

import dev.oneforallsurvival.bench.client.BenchFormat;
import dev.oneforallsurvival.bench.client.BenchStyle;
import dev.oneforallsurvival.bench.client.BenchTheme;
import dev.oneforallsurvival.farm.cellar.CellarBlockEntity;
import dev.oneforallsurvival.farm.cellar.CellarMenu;
import dev.oneforallsurvival.farm.cellar.CellarRegistry;
import dev.oneforallsurvival.farm.cellar.CellarState;
import dev.oneforallsurvival.farm.cellar.CellarStation;
import dev.oneforallsurvival.farm.cellar.FermentingRecipe;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * L'écran d'un poste de la cave, habillé en grange comme l'établi d'agriculteur : les entrées, une flèche de progression,
 * les sorties, l'état en toutes lettres, un aperçu de ce que la recette donnera, et un bouton qui change de rôle selon
 * l'état (fermer ou presser, soulever le couvercle). Les refus s'affichent ici, dans l'écran : la barre d'action est
 * cachée sous un écran de conteneur.
 */
public final class CellarScreen extends AbstractContainerScreen<CellarMenu> {

    private static final String KEY = "gui.oneforallsurvival.cellar.";
    private static final int WIDTH = 176;
    private static final int HEIGHT = 180;
    private static final int RIGHT = WIDTH - 8;
    private static final int REFUSED = 0xFFC0392B;

    private final BenchStyle style = BenchStyle.FARMER;
    private int buttonX;
    private int buttonY;
    private int buttonW;
    private static final int BUTTON_H = 14;

    public CellarScreen(CellarMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = WIDTH;
        imageHeight = HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = 8;
        titleLabelY = 6;
        buttonX = leftPos + 8;
        buttonY = topPos + 68;
        buttonW = WIDTH - 16;
    }

    private boolean barrel() {
        return menu.station() == CellarStation.BARREL;
    }

    private int arrowX() {
        return barrel() ? 86 : 52;
    }

    private int arrowW() {
        return barrel() ? 26 : 66;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        super.render(g, mx, my, partialTick);
        renderTooltip(g, mx, my);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        style.plate(g, leftPos, topPos, imageWidth, imageHeight);
        style.rivets(g, leftPos, topPos, imageWidth, imageHeight);
        for (Slot slot : menu.slots) {
            style.slot(g, leftPos + slot.x - 1, topPos + slot.y - 1);
        }
        CellarState state = menu.state();
        double fraction = state == CellarState.WORKING && menu.total() > 0
                ? 1.0 - (double) menu.remaining() / menu.total()
                : state == CellarState.READY ? 1.0 : 0.0;
        style.progress(g, leftPos + arrowX(), topPos + 29, arrowW(), 8, fraction);
        boolean hover = BenchTheme.inside(mx, my, buttonX, buttonY, buttonW, BUTTON_H);
        style.button(g, font, buttonX, buttonY, buttonW, BUTTON_H, Component.translatable(buttonKey()).getString(), hover,
                buttonEnabled(), state == CellarState.IDLE);
    }

    private String buttonKey() {
        return menu.state() == CellarState.WORKING ? KEY + "interrupt"
                : KEY + "start." + (barrel() ? "barrel" : "press");
    }

    private boolean buttonEnabled() {
        return menu.state() != CellarState.READY;
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, titleLabelX, titleLabelY, style.colors().title(), false);
        label(g, Component.translatable(KEY + "inputs"), CellarMenu.inputX(0), 14, style.colors().textDim());
        int outX = CellarMenu.outputX(menu.station(), 0);
        if (!barrel()) {
            label(g, Component.translatable(KEY + "outputs"), outX, 14, style.colors().textDim());
        }
        CellarState state = menu.state();
        Component status = switch (state) {
            case IDLE -> Component.translatable(KEY + "state.idle");
            case WORKING -> Component.translatable(KEY + "state.working", BenchFormat.duration(menu.remaining() / 20));
            case READY -> Component.translatable(KEY + "state.ready");
        };
        label(g, status, 8, 46, state == CellarState.READY ? style.colors().textOk() : style.colors().text());
        int notice = menu.notice();
        boolean good = notice == CellarBlockEntity.NOTICE_STARTED;
        if (notice != 0 && !(good && state == CellarState.READY)) {
            label(g, Component.translatable(noticeKey(notice)), 8, 57, good ? style.colors().textOk() : REFUSED);
        } else {
            label(g, hint(state), 8, 57, style.colors().textDim());
        }
        g.drawString(font, playerInventoryTitle, 8, 86, style.colors().textDim(), false);
    }

    private static String noticeKey(int notice) {
        return switch (notice) {
            case CellarBlockEntity.NOTICE_FARMER_ONLY -> "message.oneforallsurvival.farmer_only";
            case CellarBlockEntity.NOTICE_NO_RECIPE -> CellarBlockEntity.MSG_NO_RECIPE;
            case CellarBlockEntity.NOTICE_OUTPUT_FULL -> CellarBlockEntity.MSG_OUTPUT_FULL;
            case CellarBlockEntity.NOTICE_BUSY -> CellarBlockEntity.MSG_BUSY;
            default -> CellarBlockEntity.MSG_STARTED;
        };
    }

    /** Ce que la recette donnera, si le contenu en est une ; sinon la consigne de l'état. */
    private Component hint(CellarState state) {
        if (state == CellarState.IDLE) {
            FermentingRecipe recipe = previewRecipe();
            if (recipe != null) {
                ItemStack result = recipe.result();
                return Component.translatable(KEY + "preview", result.getCount(), result.getHoverName(),
                        BenchFormat.duration(recipe.ticks() / 20));
            }
        }
        return Component.translatable(KEY + "hint." + state.getSerializedName());
    }

    private FermentingRecipe previewRecipe() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return null;
        }
        List<ItemStack> inputs = new ArrayList<>();
        for (int i = 0; i < menu.station().inputs(); i++) {
            inputs.add(menu.input(i));
        }
        for (FermentingRecipe recipe : mc.level.getRecipeManager().getAllRecipesFor(CellarRegistry.FERMENTING_TYPE.get())) {
            if (recipe.station() == menu.station() && recipe.assign(inputs) != null) {
                return recipe;
            }
        }
        return null;
    }

    private void label(GuiGraphics g, Component text, int x, int y, int color) {
        g.drawString(font, BenchTheme.ellipsize(font, text.getString(), RIGHT - x), x, y, color, false);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && buttonEnabled() && BenchTheme.inside(mx, my, buttonX, buttonY, buttonW, BUTTON_H)
                && minecraft != null && minecraft.gameMode != null) {
            int id = menu.state() == CellarState.WORKING ? CellarMenu.BUTTON_INTERRUPT : CellarMenu.BUTTON_START;
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }
}
