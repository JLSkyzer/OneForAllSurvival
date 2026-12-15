package dev.oneforallsurvival.medical.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.oneforallsurvival.medical.Diagnosis;
import dev.oneforallsurvival.medical.Diagnosis.EffectLine;
import dev.oneforallsurvival.medical.Diagnosis.WoundLine;
import dev.oneforallsurvival.medical.DiagnosisPacket;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.medical.client.CareScreenLayout.Box;
import dev.oneforallsurvival.medical.client.CareScreenLayout.Layout;
import dev.oneforallsurvival.medical.client.CareScreenLayout.Row;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * La fiche du stéthoscope (lot M2, tâche 7) : l'écran de soin sans rien à cliquer. Même silhouette des huit parties et
 * mêmes lignes que {@link CareScreen} (nom, vie en cœurs, puis les blessures durables du lot M4 à la place de la barre),
 * avec en haut l'état (à terre et le temps avant de se
 * relever seul, blessé, ou rien) et la convalescence, en bas les effets en cours ; le détail d'une partie au survol. N'affiche que ce que le serveur a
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
        int free = patient.x() + patient.w() - (patient.x() + font.width(label) + font.width(name) + 6);
        if (d.lastBlow().isPresent()) {
            Diagnosis.Blow blow = d.lastBlow().get();
            String text = Component.translatable(DiagnosisLayout.KEY_BLOW,
                    Component.translatable(DiagnosisLayout.NATURE + blow.nature().key()),
                    DiagnosisLayout.clock(blow.ageSeconds())).getString();
            text = CareScreenLayout.cut(text, Math.max(0, free), font::width);
            g.drawString(font, text, patient.x() + patient.w() - font.width(text), patient.y(), AMBER, false);
        } else if (!d.wounds().isEmpty()) {
            Component hover = Component.translatable(DiagnosisLayout.KEY_HOVER);
            int x = patient.x() + patient.w() - font.width(hover);
            if (x > patient.x() + font.width(label) + font.width(name) + 6) {
                g.drawString(font, hover, x, patient.y(), CareScreen.TEXT_DIM, false);
            }
        }

        int stateX = l.itemIcon().x();
        int stateW = l.duration().x() + l.duration().w() - stateX;
        Component state;
        int color;
        if (d.downed()) {
            state = Component.translatable(DiagnosisLayout.KEY_DOWNED, DiagnosisLayout.clock(d.downedSeconds().getAsInt()));
            color = RED;
        } else {
            String key = DiagnosisLayout.stateKey(d.wounded(), !d.wounds().isEmpty());
            state = Component.translatable(key);
            color = key.equals(DiagnosisLayout.KEY_FINE) ? CareScreen.AQUA_DARK : AMBER;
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
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable(CareScreenLayout.KEY_HEALTH,
                    Component.translatable(CareScreenLayout.partKey(hovered)), CareScreenLayout.hearts(s.current(), sep),
                    CareScreenLayout.hearts(s.max(), sep)));
            for (WoundLine w : wounds(hovered)) {
                for (Component c : DiagnosisLayout.longLabels(w)) {
                    lines.add(c.copy().withStyle(ChatFormatting.GRAY));
                }
            }
            g.renderComponentTooltip(font, lines, mx, my);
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
        PartState s = parts.get(p);
        if (s != null) {
            Box h = DiagnosisLayout.hearts(r);
            String hearts = CareScreenLayout.hearts(s.current(), sep) + "/" + CareScreenLayout.hearts(s.max(), sep);
            g.drawString(font, CareScreenLayout.cut(hearts, h.w(), font::width), h.x(), h.y(), CareScreen.TEXT_DIM,
                    false);
        }
        List<WoundLine> wounds = wounds(p);
        if (wounds.isEmpty()) {
            return;
        }
        Box b = DiagnosisLayout.wounds(r);
        List<Component> labels = wounds.stream().map(DiagnosisLayout::shortLabel).toList();
        boolean words = DiagnosisLayout.fits(labels.stream().map(font::width).toList(), CareScreen.ICON, b.w());
        int x = b.x();
        for (int i = 0; i < wounds.size(); i++) {
            WoundKind kind = wounds.get(i).kind();
            CareScreen.icon(g, x, b.y(), kind == WoundKind.FRACTURE ? CareScreen.ICON_FRACTURE
                    : kind == WoundKind.INFECTION ? CareScreen.ICON_INFECTION : CareScreen.ICON_BLEED);
            x += CareScreen.ICON + DiagnosisLayout.ICON_GAP;
            if (words) {
                g.drawString(font, labels.get(i), x, b.y(), CareScreen.TEXT, false);
                x += font.width(labels.get(i));
            }
            x += DiagnosisLayout.WOUND_GAP;
        }
    }

    private List<WoundLine> wounds(EnumPlayerPart p) {
        return packet.diagnosis().wounds().stream().filter(w -> w.part() == p).toList();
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
