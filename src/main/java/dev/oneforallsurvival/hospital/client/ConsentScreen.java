package dev.oneforallsurvival.hospital.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.oneforallsurvival.bench.client.BenchStyle;
import dev.oneforallsurvival.hospital.surgery.OperationPackets;
import dev.oneforallsurvival.medical.client.CareScreen;
import dev.oneforallsurvival.medical.client.CareScreenLayout.Box;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * « Le docteur X vous propose une opération : … Accepter ? » (lot M5, tâche 10), chez le patient allongé. Les boutons
 * ne prennent qu'après une demi-seconde (le patient cliquait peut-être déjà) ; Échap refuse. Le serveur revérifie tout.
 */
public final class ConsentScreen extends Screen {

    private static final int ARMED_AFTER = 10;

    private OperationLayout.Consent layout;
    private int ticks;

    public ConsentScreen() {
        super(Component.translatable(OperationLayout.KEY + "consent.title"));
    }

    /** La mise en page en service (automate des captures). */
    @Nullable
    public OperationLayout.Consent layout() {
        return layout;
    }

    private void compose() {
        OperationPackets.Offer offer = OperationClient.offer();
        if (offer != null) {
            layout = OperationLayout.consent(width, height, OperationPaint::tr, offer.doctor(), offer.typeKey(),
                    OperationClient.secondsLeft(), font::width);
        }
    }

    @Override
    protected void init() {
        compose();
    }

    @Override
    public void tick() {
        ticks++;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Échap : un refus, que le médecin apprend aussitôt. */
    @Override
    public void onClose() {
        OperationClient.respond(false);
        super.onClose();
    }

    private void answer(boolean accepted) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
        OperationClient.respond(accepted);
        minecraft.setScreen(null);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && layout != null && ticks >= ARMED_AFTER) {
            if (layout.accept().contains(mx, my)) {
                answer(true);
                return true;
            }
            if (layout.refuse().contains(mx, my)) {
                answer(false);
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        compose();
        if (layout == null) {
            return;
        }
        RenderSystem.enableBlend();
        CareScreen.panel(g, layout.panel());
        if (!layout.lines().isEmpty()) {
            OperationLayout.Line title = layout.lines().get(0);
            OperationPaint.cross(g, title.x() - 13, title.y() - 1);
        }
        for (OperationLayout.Line line : layout.lines()) {
            OperationPaint.line(g, font, line);
        }
        button(g, layout.accept(), "consent.accept", mx, my, true);
        button(g, layout.refuse(), "consent.refuse", mx, my, false);
    }

    private void button(GuiGraphics g, Box box, String key, int mx, int my, boolean primary) {
        boolean armed = ticks >= ARMED_AFTER;
        BenchStyle.DOCTOR.button(g, font, box.x(), box.y(), box.w(), box.h(),
                Component.translatable(OperationLayout.KEY + key).getString(), armed && box.contains(mx, my), armed,
                primary);
    }
}
