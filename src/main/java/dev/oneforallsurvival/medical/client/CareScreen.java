package dev.oneforallsurvival.medical.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.medical.CarePackets;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.WoundSigns;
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
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * L'écran de soin (lot M1, tâche 4), pour soi comme pour autrui : la silhouette des huit parties du patient et une
 * ligne par partie (nom, vie, état), le nom du patient, l'objet et sa durée. Un clic sur une partie demande ce soin au
 * serveur, qui revérifie tout ; la barre suit l'avancement qu'il envoie. Une partie à laquelle le soin n'apporterait
 * rien est grisée (« Déjà stabilisée », « Intacte »). Un objet sans soin chiffré ne fait rien choisir : l'écran ne
 * montre que l'avancement. N'affiche que ce que le serveur envoie ; fermé avant la fin, il renonce au soin.
 *
 * <p>Thème du médecin (cahier, §4) : toile blanche de pansement, ruban vert d'eau cousu, bleu d'Hospitals, croix rouge.
 */
public final class CareScreen extends Screen {

    static final ResourceLocation TEXTURE =
            new ResourceLocation(OneForAllSurvival.MODID, "textures/gui/care.png");
    static final int TEX_W = 64;
    static final int TEX_H = 32;
    static final int CORNER = 5;

    /** Les icônes des blessures, 8 x 8 chacune : goutte, os, germe. */
    static final ResourceLocation WOUNDS =
            new ResourceLocation(OneForAllSurvival.MODID, "textures/gui/care_wounds.png");
    static final int ICON = 8;
    static final int ICON_BLEED = 0;
    static final int ICON_FRACTURE = 8;
    static final int ICON_INFECTION = 16;
    private static final int WOUNDS_W = 32;
    private static final int TOURNIQUET_BAND = 0xFF7A1F17;
    private static final int CAST_BAND = 0xFFF4EEDE;

    public static final int TEXT = 0xFF2E2A26;
    public static final int TEXT_DIM = 0xFF7A736B;
    public static final int BLUE = 0xFF2F6DB5;
    public static final int AQUA = 0xFF5FA89A;
    public static final int AQUA_DARK = 0xFF3A766C;
    public static final int HOVER = 0x4D5FA89A;
    static final int GREYED = 0xFFB4B2AA;
    static final int WELL = 0xFFDCD6C8;

    private final CarePackets.Open open;
    private final CareScreenState state;
    private final Map<EnumPlayerPart, PartState> parts = new EnumMap<>(EnumPlayerPart.class);
    private final ItemStack icon;
    private Layout layout;
    private int ticks;
    private int runStart;
    private int runTotal;

    public CareScreen(CarePackets.Open open) {
        super(Component.translatable(CareScreenLayout.KEY_TITLE));
        this.open = open;
        this.state = new CareScreenState(open.choosePart(), open.blocked());
        for (PartState p : open.parts()) {
            parts.put(p.part(), p);
        }
        Item item = ForgeRegistries.ITEMS.getValue(open.item());
        this.icon = new ItemStack(item == null ? Items.AIR : item);
        this.runTotal = open.useTicks();
    }

    /** Le patient de ce soin (essais, automate des captures). */
    public CarePackets.Open opening() {
        return open;
    }

    /** L'état de l'écran (essais, automate des captures). */
    public CareScreenState state() {
        return state;
    }

    /** La mise en page en service (automate des captures). */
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

    @Override
    public void tick() {
        ticks++;
    }

    /** Le serveur dit où en est le soin de ce patient ; à la fin, à l'interruption ou au refus, l'écran se ferme. */
    void progress(CarePackets.Progress p) {
        if (!p.patient().equals(open.patient())) {
            return;
        }
        state.progress(p.status(), p.part());
        if (p.status() == CarePackets.Status.RUNNING) {
            runStart = ticks - p.elapsed();
            runTotal = p.total();
        }
        if (state.ended() && minecraft != null) {
            minecraft.setScreen(null);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && layout != null) {
            EnumPlayerPart part = layout.partAt(mx, my);
            if (part != null && state.request(part)) {
                BenchNetwork.CHANNEL.sendToServer(
                        new CarePackets.Choose(open.patient(), part, open.hand(), open.item()));
                Minecraft.getInstance().getSoundManager()
                        .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void removed() {
        if (state.closeSendsGiveUp()) {
            BenchNetwork.CHANNEL.sendToServer(CarePackets.Choose.giveUp(open.patient(), open.hand(), open.item()));
        }
        super.removed();
    }

    // --- Dessin ----------------------------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        if (layout == null) {
            return;
        }
        Layout l = layout;
        RenderSystem.enableBlend();
        panel(g, l.panel());
        char sep = separator();

        Box title = l.title();
        g.blit(TEXTURE, title.x() - 12, title.y() - 1, 32, 0, 10, 10, TEX_W, TEX_H);
        g.drawString(font, getTitle(), title.x(), title.y(), BLUE, false);

        Box patient = l.patient();
        String label = Component.translatable(CareScreenLayout.KEY_PATIENT, "").getString();
        String name = self() ? Component.translatable(CareScreenLayout.KEY_SELF).getString()
                : CareScreenLayout.cut(open.patientName(), patient.w() - font.width(label), font::width);
        g.drawString(font, label, patient.x(), patient.y(), TEXT_DIM, false);
        g.drawString(font, name, patient.x() + font.width(label), patient.y(), TEXT, false);

        Box iconBox = l.itemIcon();
        g.renderItem(icon, iconBox.x(), iconBox.y());
        itemName(g, l.itemName());
        Component duration = Component.translatable(CareScreenLayout.KEY_DURATION,
                CareScreenLayout.seconds(open.useTicks(), sep));
        g.drawString(font, duration, l.duration().x() + l.duration().w() - font.width(duration), l.duration().y(),
                TEXT_DIM, false);
        g.fill(l.panel().x() + 6, l.panel().y() + 50, l.panel().x() + l.panel().w() - 6, l.panel().y() + 51, AQUA);

        EnumPlayerPart hovered = state.choosing() ? l.partAt(mx, my) : null;
        for (EnumPlayerPart p : CareScreenLayout.ORDER) {
            figure(g, l, p, p == hovered);
            row(g, l.rows().get(p), p, p == hovered);
        }

        hint(g, l.hint());
        progressBar(g, l.bar(), partial);

        // Les signes par-dessus les huit parties : ils ne doivent rien à la couleur de la vie.
        for (EnumPlayerPart p : CareScreenLayout.ORDER) {
            signs(g, l.figure().get(p), WoundSigns.at(open.signs(), p));
        }

        EnumPlayerPart under = l.partAt(mx, my);
        if (under != null && parts.containsKey(under)) {
            PartState s = parts.get(under);
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable(CareScreenLayout.KEY_HEALTH,
                    Component.translatable(CareScreenLayout.partKey(under)), CareScreenLayout.hearts(s.current(), sep),
                    CareScreenLayout.hearts(s.max(), sep)));
            for (String key : CareScreenLayout.signKeys(WoundSigns.at(open.signs(), under))) {
                lines.add(Component.translatable(key).withStyle(ChatFormatting.GRAY));
            }
            g.renderComponentTooltip(font, lines, mx, my);
        }
        super.render(g, mx, my, partial);
    }

    private boolean self() {
        return minecraft != null && minecraft.player != null && minecraft.player.getUUID().equals(open.patient());
    }

    private static char separator() {
        String lang = Minecraft.getInstance().getLanguageManager().getSelected();
        return lang != null && lang.startsWith("fr") ? ',' : '.';
    }

    /** Le panneau : toile répétée, ruban vert d'eau cousu tout autour (coins de 5 pixels). */
    public static void panel(GuiGraphics g, Box b) {
        for (int y = b.y(); y < b.y() + b.h(); y += 16) {
            for (int x = b.x(); x < b.x() + b.w(); x += 16) {
                g.blit(TEXTURE, x, y, 16, 0, Math.min(16, b.x() + b.w() - x), Math.min(16, b.y() + b.h() - y), TEX_W,
                        TEX_H);
            }
        }
        int right = b.x() + b.w() - CORNER;
        int bottom = b.y() + b.h() - CORNER;
        int edge = 16 - 2 * CORNER;
        for (int x = b.x() + CORNER; x < right; x += edge) {
            int len = Math.min(edge, right - x);
            g.blit(TEXTURE, x, b.y(), CORNER, 0, len, CORNER, TEX_W, TEX_H);
            g.blit(TEXTURE, x, bottom, CORNER, 16 - CORNER, len, CORNER, TEX_W, TEX_H);
        }
        for (int y = b.y() + CORNER; y < bottom; y += edge) {
            int len = Math.min(edge, bottom - y);
            g.blit(TEXTURE, b.x(), y, 0, CORNER, CORNER, len, TEX_W, TEX_H);
            g.blit(TEXTURE, right, y, 16 - CORNER, CORNER, CORNER, len, TEX_W, TEX_H);
        }
        g.blit(TEXTURE, b.x(), b.y(), 0, 0, CORNER, CORNER, TEX_W, TEX_H);
        g.blit(TEXTURE, right, b.y(), 16 - CORNER, 0, CORNER, CORNER, TEX_W, TEX_H);
        g.blit(TEXTURE, b.x(), bottom, 0, 16 - CORNER, CORNER, CORNER, TEX_W, TEX_H);
        g.blit(TEXTURE, right, bottom, 16 - CORNER, 16 - CORNER, CORNER, CORNER, TEX_W, TEX_H);
    }

    /** Le nom de l'objet : jamais coupé, il rétrécit jusqu'à 0,75. */
    private void itemName(GuiGraphics g, Box b) {
        Component name = icon.isEmpty() ? Component.literal(open.item().toString()) : icon.getHoverName();
        float scale = CareScreenLayout.itemScale(font.width(name), b.w());
        g.pose().pushPose();
        g.pose().translate(b.x(), b.y() + (1f - scale) * 4f, 0);
        g.pose().scale(scale, scale, 1f);
        g.drawString(font, name, 0, 0, TEXT, false);
        g.pose().popPose();
    }

    /** Couleur d'une partie selon sa vie : rouge vide, ambre à moitié, vert pleine. */
    static int healthColor(float fraction) {
        float f = Math.max(0f, Math.min(1f, fraction));
        int[] red = {200, 60, 50};
        int[] amber = {226, 166, 60};
        int[] green = {88, 164, 96};
        int[] a = f < 0.5f ? red : amber;
        int[] c = f < 0.5f ? amber : green;
        float t = f < 0.5f ? f * 2f : (f - 0.5f) * 2f;
        int r = Math.round(a[0] + (c[0] - a[0]) * t);
        int gr = Math.round(a[1] + (c[1] - a[1]) * t);
        int bl = Math.round(a[2] + (c[2] - a[2]) * t);
        return 0xFF000000 | r << 16 | gr << 8 | bl;
    }

    private float fraction(EnumPlayerPart p) {
        PartState s = parts.get(p);
        return s == null || s.max() <= 0 ? 0f : s.current() / s.max();
    }

    private boolean active(EnumPlayerPart p) {
        return (state.running() || state.waiting()) && state.choosePart() && state.part() == p;
    }

    private void figure(GuiGraphics g, Layout l, EnumPlayerPart p, boolean hover) {
        Box b = l.figure().get(p);
        boolean greyed = state.choosePart() && state.blocked(p);
        int fill = greyed ? GREYED : healthColor(fraction(p));
        g.fill(b.x(), b.y(), b.x() + b.w(), b.y() + b.h(), AQUA_DARK);
        g.fill(b.x() + 1, b.y() + 1, b.x() + b.w() - 1, b.y() + b.h() - 1, fill);
        if (greyed) {
            // Hachures : la partie est déjà stabilisée.
            for (int d = 2; d < b.w() + b.h(); d += 4) {
                for (int i = 0; i <= d; i++) {
                    int x = b.x() + 1 + i;
                    int y = b.y() + 1 + d - i;
                    if (x < b.x() + b.w() - 1 && y < b.y() + b.h() - 1) {
                        g.fill(x, y, x + 1, y + 1, 0xFF9C9A92);
                    }
                }
            }
        }
        if (hover && !greyed) {
            g.fill(b.x() + 1, b.y() + 1, b.x() + b.w() - 1, b.y() + b.h() - 1, 0x40FFFFFF);
        }
        if (hover || active(p) || (!state.choosePart() && state.running())) {
            g.renderOutline(b.x() - 1, b.y() - 1, b.w() + 2, b.h() + 2, BLUE);
        }
    }

    /** Ce qui se voit sur cette partie : la bande du garrot ou du plâtre, puis la goutte et l'os, au milieu. */
    private static void signs(GuiGraphics g, Box b, int signs) {
        if (signs == 0) {
            return;
        }
        if ((signs & WoundSigns.TOURNIQUET) != 0) {
            g.fill(b.x(), b.y() + 2, b.x() + b.w(), b.y() + 4, TOURNIQUET_BAND);
        }
        if ((signs & WoundSigns.CAST) != 0) {
            g.fill(b.x(), b.y() + b.h() - 5, b.x() + b.w(), b.y() + b.h() - 2, CAST_BAND);
        }
        List<Integer> icons = new ArrayList<>();
        if ((signs & (WoundSigns.BLEEDING | WoundSigns.TOURNIQUET)) != 0) {
            icons.add(ICON_BLEED);
        }
        if ((signs & WoundSigns.FRACTURE) != 0) {
            icons.add(ICON_FRACTURE);
        }
        List<Box> places = CareScreenLayout.icons(b, icons.size());
        for (int i = 0; i < icons.size(); i++) {
            icon(g, places.get(i).x(), places.get(i).y(), icons.get(i));
        }
    }

    static void icon(GuiGraphics g, int x, int y, int u) {
        g.blit(WOUNDS, x, y, u, 0, ICON, ICON, WOUNDS_W, ICON);
    }

    private void row(GuiGraphics g, Row r, EnumPlayerPart p, boolean hover) {
        boolean greyed = state.choosePart() && state.blocked(p);
        Box z = r.zone();
        if (hover && !greyed) {
            g.fill(z.x(), z.y(), z.x() + z.w(), z.y() + z.h(), HOVER);
        }
        if (active(p)) {
            g.renderOutline(z.x(), z.y(), z.w(), z.h(), BLUE);
        }
        int text = greyed ? TEXT_DIM : TEXT;
        g.drawString(font, Component.translatable(CareScreenLayout.partKey(p)), r.name().x(), r.name().y(), text,
                false);
        Box bar = r.bar();
        g.fill(bar.x(), bar.y(), bar.x() + bar.w(), bar.y() + bar.h(), AQUA_DARK);
        g.fill(bar.x() + 1, bar.y() + 1, bar.x() + bar.w() - 1, bar.y() + bar.h() - 1, WELL);
        int inner = bar.w() - 2;
        int filled = Math.round(inner * Math.max(0f, Math.min(1f, fraction(p))));
        if (filled > 0) {
            g.fill(bar.x() + 1, bar.y() + 1, bar.x() + 1 + filled, bar.y() + bar.h() - 1,
                    greyed ? GREYED : healthColor(fraction(p)));
        }
        if (greyed) {
            PartState s = parts.get(p);
            String key = CareScreenLayout.statusKey(s != null && s.current() >= s.max(),
                    WoundSigns.at(open.signs(), p));
            g.drawString(font, Component.translatable(key), r.status().x(), r.status().y(), AQUA_DARK, false);
        }
    }

    private void hint(GuiGraphics g, Box b) {
        String key;
        if (!state.choosePart()) {
            key = CareScreenLayout.KEY_HINT_WHOLE;
        } else if (state.running()) {
            key = CareScreenLayout.KEY_HINT_RUNNING;
        } else if (state.waiting()) {
            key = CareScreenLayout.KEY_HINT_WAIT;
        } else {
            key = CareScreenLayout.KEY_HINT_CHOOSE;
        }
        g.drawString(font, Component.translatable(key), b.x(), b.y(), state.running() ? BLUE : TEXT, false);
        Component cancel = Component.translatable(CareScreenLayout.KEY_HINT_CANCEL);
        g.drawString(font, cancel, b.x() + b.w() - font.width(cancel), b.y(), TEXT_DIM, false);
    }

    /** La barre d'avancement : cadre vert d'eau, bande bleue rayée qui avance avec le soin. */
    private void progressBar(GuiGraphics g, Box b, float partial) {
        g.fill(b.x(), b.y(), b.x() + b.w(), b.y() + b.h(), AQUA_DARK);
        g.fill(b.x() + 1, b.y() + 1, b.x() + b.w() - 1, b.y() + b.h() - 1, WELL);
        if (!state.running() || runTotal <= 0) {
            return;
        }
        float f = Math.max(0f, Math.min(1f, (ticks - runStart + partial) / runTotal));
        int inner = b.w() - 2;
        int filled = Math.round(inner * f);
        for (int x = 0; x < filled; x += 16) {
            g.blit(TEXTURE, b.x() + 1 + x, b.y() + 1, 0, 16, Math.min(16, filled - x), b.h() - 2, TEX_W, TEX_H);
        }
    }
}
