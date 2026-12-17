package dev.oneforallsurvival.casino.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.bench.client.BenchTheme;
import dev.oneforallsurvival.casino.fairness.CasinoGame;
import dev.oneforallsurvival.casino.fairness.FairnessService;
import dev.oneforallsurvival.casino.fairness.RigSetting;
import dev.oneforallsurvival.casino.fairness.RiggingPackets;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** L'onglet secret d'un jeu : le gérant choisit qui le jeu favorise, avec quelle force (feature 122). */
public final class RiggingScreen extends Screen {

    private static final String K = "gui.oneforallsurvival.casino.fair.";
    private static final int W = 250;
    private static final int H = 176;

    private final Screen parent;
    private final CasinoGame game;
    private final net.minecraft.core.BlockPos pos;
    private RiggingPackets.State server;
    private RigSetting.Mode mode;
    private RigSetting.Strength strength;
    private EditBox target;
    private Button strengthButton;
    private int left;
    private int top;

    public RiggingScreen(Screen parent, RiggingPackets.State state) {
        super(Component.translatable(K + "rig.title"));
        this.parent = parent;
        this.server = state;
        this.pos = state.pos();
        CasinoGame found = CasinoGame.byId(state.game());
        this.game = found == null ? CasinoGame.ROULETTE : found;
        this.mode = RigSetting.Mode.values()[state.mode()];
        this.strength = RigSetting.Strength.values()[state.strength()];
    }

    private static Component modeName(RigSetting.Mode mode) {
        return Component.translatable(K + "mode." + mode.name().toLowerCase(Locale.ROOT));
    }

    private static Component strengthName(RigSetting.Strength strength) {
        return Component.translatable(K + "strength." + strength.name().toLowerCase(Locale.ROOT));
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        String typed = target == null ? server.target() : target.getValue();
        addRenderableWidget(Button.builder(modeName(mode), b -> {
            do {
                mode = RigSetting.Mode.values()[(mode.ordinal() + 1) % RigSetting.Mode.values().length];
            } while (!game.allows(mode));
            b.setMessage(modeName(mode));
            refresh();
        }).bounds(left + 80, top + 42, 160, 18).build());
        strengthButton = addRenderableWidget(Button.builder(strengthName(strength), b -> {
            strength = RigSetting.Strength.values()[(strength.ordinal() + 1) % RigSetting.Strength.values().length];
            b.setMessage(strengthName(strength));
        }).bounds(left + 80, top + 64, 160, 18).build());
        target = addRenderableWidget(new EditBox(font, left + 80, top + 87, 160, 16, Component.translatable(K + "rig.player")));
        target.setMaxLength(16);
        target.setValue(typed);
        addRenderableWidget(Button.builder(Component.translatable(K + "rig.apply"), b ->
                BenchNetwork.CHANNEL.sendToServer(new RiggingPackets.Set(pos, mode.ordinal(), strength.ordinal(),
                        target.getValue().strip()))).bounds(left + 80, top + 150, 76, 18).build());
        addRenderableWidget(Button.builder(Component.translatable(K + "rig.back"), b -> onClose())
                .bounds(left + 164, top + 150, 76, 18).build());
        refresh();
    }

    private void refresh() {
        strengthButton.active = mode != RigSetting.Mode.NONE;
        target.setEditable(mode == RigSetting.Mode.PLAYER);
        target.active = mode == RigSetting.Mode.PLAYER;
    }

    void update(RiggingPackets.State state) {
        if (state.pos().equals(pos)) {
            server = state;
        }
    }

    /** Ce que le serveur dit du réglage en place. */
    private Component current() {
        RigSetting.Mode on = RigSetting.Mode.values()[server.mode()];
        if (on == RigSetting.Mode.NONE) {
            return Component.translatable(K + "rig.current_none");
        }
        Component force = strengthName(RigSetting.Strength.values()[server.strength()]);
        return on == RigSetting.Mode.HOUSE ? Component.translatable(K + "rig.current_house", force)
                : Component.translatable(K + "rig.current_player", server.target(), force);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        BenchTheme.plate(g, left, top, W, H);
        g.drawString(font, title, left + 10, top + 9, BenchTheme.TEXT, false);
        g.drawString(font, Component.translatable(game.nameKey()), left + W - 10
                - font.width(Component.translatable(game.nameKey())), top + 9, BenchTheme.TEXT_DIM, false);
        g.drawString(font, current(), left + 10, top + 26, BenchTheme.BRASS_LIGHT, false);
        g.drawString(font, Component.translatable(K + "rig.mode"), left + 10, top + 47, BenchTheme.TEXT_DIM, false);
        g.drawString(font, Component.translatable(K + "rig.strength"), left + 10, top + 69, BenchTheme.TEXT_DIM, false);
        g.drawString(font, Component.translatable(K + "rig.player"), left + 10, top + 91, BenchTheme.TEXT_DIM, false);
        int y = top + 110;
        Component note = server.code() > 0 && server.code() <= FairnessService.Result.values().length
                ? Component.translatable(K + "rig.result."
                        + FairnessService.Result.values()[server.code() - 1].name().toLowerCase(Locale.ROOT))
                : Component.translatable(K + "rig.trace");
        for (FormattedCharSequence line : font.split(note, W - 20)) {
            g.drawString(font, line, left + 10, y, BenchTheme.TEXT_DIM, false);
            y += 10;
        }
        super.render(g, mx, my, partialTick);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
