package dev.oneforallsurvival.medical.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.oneforallsurvival.medical.Diagnosis;
import dev.oneforallsurvival.medical.Diagnosis.EffectLine;
import dev.oneforallsurvival.medical.DiagnosisPacket;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.client.CareScreenLayout.Box;
import dev.oneforallsurvival.medical.client.CareScreenLayout.Layout;
import dev.oneforallsurvival.medical.client.CareScreenLayout.Row;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * La fiche du stéthoscope (lot M2, tâche 7) : l'écran de soin sans rien à cliquer. Même silhouette des huit parties et
 * mêmes lignes (nom, barre, vie en cœurs) que {@link CareScreen}, avec en haut l'état (à terre et le temps avant de se
 * relever seul, blessé, ou rien) et la convalescence, en bas les effets en cours. N'affiche que ce que le serveur a
 * envoyé, une seule fois : la fiche est celle de l'instant de l'écoute.
 */
public final class DiagnosisScreen extends Screen {

    private static final int RED = 0xFFB03A2E;
    private static final int AMBER = 0xFF9A5B13;

    private final DiagnosisPacket packet;
    private final Map<EnumPlayerPart, PartState> parts = new EnumMap<>(EnumPlayerPart.class);
    private Layout layout;

    public DiagnosisScreen(DiagnosisPacket packet) {
        super(Component.translatable(DiagnosisLayout.KEY_TITLE));
        this.packet = packet;
        for (PartState p : packet.diagnosis().parts()) {
            parts.put(p.part(), p);
        }
    }

    /** La fiche affichée (essais, automate des captures). */
    public DiagnosisPacket packet() {
        return packet;
    }

    @Nullable
    public Layout layout() {
        return layout;
    }

    @Override
    protected void init() {
        layout = CareScreenLayout.compute(width, height);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private boolean self() {
        return minecraft != null && minecraft.player != null && minecraft.player.getUUID().equals(packet.patient());
    }

    private static char separator() {
        String lang = Minecraft.getInstance().getLanguageManager().getSelected();
        return lang != null && lang.startsWith("fr") ? ',' : '.';
    }

    private float fraction(EnumPlayerPart p) {
        PartState s = parts.get(p);
        return s == null || s.max() <= 0 ? 0f : s.current() / s.max();
    }

    // --- Dessin ----------------------------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        if (layout == null) {
            return;
        }
        Layout l = layout;
        Diagnosis d = packet.diagnosis();
        RenderSystem.enableBlend();
        CareScreen.panel(g, l.panel());
        char sep = separator();

        Box title = l.title();
        g.blit(CareScreen.TEXTURE, title.x() - 12, title.y() - 1, 32, 0, 10, 10, CareScreen.TEX_W, CareScreen.TEX_H);
        g.drawString(font, getTitle(), title.x(), title.y(), CareScreen.BLUE, false);
        Component close = Component.translatable(DiagnosisLayout.KEY_CLOSE);
        g.drawString(font, close, title.x() + title.w() - font.width(close), title.y(), CareScreen.TEXT_DIM, false);

        Box patient = l.patient();
        String label = Component.translatable(DiagnosisLayout.KEY_PATIENT, "").getString();
        String name = self() ? Component.translatable(DiagnosisLayout.KEY_SELF).getString()
                : CareScreenLayout.cut(packet.name(), patient.w() - font.width(label), font::width);
        g.drawString(font, label, patient.x(), patient.y(), CareScreen.TEXT_DIM, false);
        g.drawString(font, name, patient.x() + font.width(label), patient.y(), CareScreen.TEXT, false);

        int stateX = l.itemIcon().x();
        int stateW = l.duration().x() + l.duration().w() - stateX;
        Component state;
        int color;
        if (d.downed()) {
            state = Component.translatable(DiagnosisLayout.KEY_DOWNED, DiagnosisLayout.clock(d.downedSeconds().getAsInt()));
            color = RED;
        } else if (d.wounded()) {
            state = Component.translatable(DiagnosisLayout.KEY_WOUNDED);
            color = AMBER;
        } else {
            state = Component.translatable(DiagnosisLayout.KEY_FINE);
            color = CareScreen.AQUA_DARK;
        }
        g.drawString(font, CareScreenLayout.cut(state.getString(), stateW, font::width), stateX, l.itemIcon().y(), color,
                false);
        Component convalescence = d.convalescenceSeconds().isPresent()
                ? Component.translatable(DiagnosisLayout.KEY_CONVALESCENCE,
                        DiagnosisLayout.clock(d.convalescenceSeconds().getAsInt()))
                : Component.translatable(DiagnosisLayout.KEY_NO_CONVALESCENCE);
        g.drawString(font, CareScreenLayout.cut(convalescence.getString(), stateW, font::width), stateX,
                l.itemIcon().y() + 9, d.convalescenceSeconds().isPresent() ? CareScreen.BLUE : CareScreen.TEXT_DIM, false);
        g.fill(l.panel().x() + 6, l.panel().y() + 50, l.panel().x() + l.panel().w() - 6, l.panel().y() + 51,
                CareScreen.AQUA);

        EnumPlayerPart hovered = l.partAt(mx, my);
        for (EnumPlayerPart p : CareScreenLayout.ORDER) {
            figure(g, l, p, p == hovered);
            row(g, l.rows().get(p), p, p == hovered, sep);
        }
        effects(g, l, d);

        if (hovered != null && parts.containsKey(hovered)) {
            PartState s = parts.get(hovered);
            g.renderTooltip(font, Component.translatable(CareScreenLayout.KEY_HEALTH,
                    Component.translatable(CareScreenLayout.partKey(hovered)), CareScreenLayout.hearts(s.current(), sep),
                    CareScreenLayout.hearts(s.max(), sep)), mx, my);
        }
        super.render(g, mx, my, partial);
    }

    private void figure(GuiGraphics g, Layout l, EnumPlayerPart p, boolean hover) {
        Box b = l.figure().get(p);
        g.fill(b.x(), b.y(), b.x() + b.w(), b.y() + b.h(), CareScreen.AQUA_DARK);
        g.fill(b.x() + 1, b.y() + 1, b.x() + b.w() - 1, b.y() + b.h() - 1, CareScreen.healthColor(fraction(p)));
        if (hover) {
            g.fill(b.x() + 1, b.y() + 1, b.x() + b.w() - 1, b.y() + b.h() - 1, 0x40FFFFFF);
            g.renderOutline(b.x() - 1, b.y() - 1, b.w() + 2, b.h() + 2, CareScreen.BLUE);
        }
    }

    private void row(GuiGraphics g, Row r, EnumPlayerPart p, boolean hover, char sep) {
        Box z = r.zone();
        if (hover) {
            g.fill(z.x(), z.y(), z.x() + z.w(), z.y() + z.h(), CareScreen.HOVER);
        }
        g.drawString(font, Component.translatable(CareScreenLayout.partKey(p)), r.name().x(), r.name().y(),
                CareScreen.TEXT, false);
        Box bar = r.bar();
        g.fill(bar.x(), bar.y(), bar.x() + bar.w(), bar.y() + bar.h(), CareScreen.AQUA_DARK);
        g.fill(bar.x() + 1, bar.y() + 1, bar.x() + bar.w() - 1, bar.y() + bar.h() - 1, CareScreen.WELL);
        int filled = Math.round((bar.w() - 2) * Math.max(0f, Math.min(1f, fraction(p))));
        if (filled > 0) {
            g.fill(bar.x() + 1, bar.y() + 1, bar.x() + 1 + filled, bar.y() + bar.h() - 1,
                    CareScreen.healthColor(fraction(p)));
        }
        PartState s = parts.get(p);
        if (s != null) {
            String hearts = CareScreenLayout.hearts(s.current(), sep) + "/" + CareScreenLayout.hearts(s.max(), sep);
            g.drawString(font, CareScreenLayout.cut(hearts, r.status().w(), font::width), r.status().x(), r.status().y(),
                    CareScreen.TEXT_DIM, false);
        }
    }

    /** Les effets en cours, en deux lignes au pied de la fiche (le reste est compté, « +N »). */
    private void effects(GuiGraphics g, Layout l, Diagnosis d) {
        Box hint = l.hint();
        int y = hint.y();
        if (d.effects().isEmpty()) {
            g.drawString(font, Component.translatable(DiagnosisLayout.KEY_NO_EFFECTS), hint.x(), y, CareScreen.TEXT_DIM,
                    false);
            return;
        }
        List<String> entries = new ArrayList<>();
        for (EffectLine e : d.effects()) {
            entries.add(DiagnosisLayout.effect(Component.translatable(e.key()).getString(), e));
        }
        String prefix = Component.translatable(DiagnosisLayout.KEY_EFFECTS).getString();
        for (String line : DiagnosisLayout.effectLines(prefix, entries, hint.w(), 2, font::width)) {
            g.drawString(font, CareScreenLayout.cut(line, hint.w(), font::width), hint.x(), y, CareScreen.TEXT, false);
            y += 10;
        }
    }
}
