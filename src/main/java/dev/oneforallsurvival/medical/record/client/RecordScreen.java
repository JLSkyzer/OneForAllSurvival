package dev.oneforallsurvival.medical.record.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.bench.client.BenchStyle;
import dev.oneforallsurvival.bench.client.ScrollModel;
import dev.oneforallsurvival.identity.NameVisibility;
import dev.oneforallsurvival.medical.record.RecordLine;
import dev.oneforallsurvival.medical.record.RecordPackets;
import dev.oneforallsurvival.medical.record.RecordSnapshot;
import dev.oneforallsurvival.medical.record.RecordText;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Le dossier à l'écran, dans l'habillage du médecin (lot M3, tâche 7) : le nom du patient et le nombre de lignes, la liste
 * datée (la plus récente d'abord), et pour le médecin le champ de note, « Ajouter la note », « Remettre une copie » et les
 * pages. Une copie se lit dans le même écran, sans rien à écrire. N'affiche que ce que le serveur a envoyé (ou ce que
 * porte la copie).
 */
public final class RecordScreen extends Screen {

    static final String KEY = "screen.oneforallsurvival.record.";

    /** La page du dossier ; nulle pour une copie. */
    @Nullable
    private RecordPackets.Open page;
    /** La copie lue ; nulle chez le médecin. */
    @Nullable
    private final RecordSnapshot copy;

    private final ScrollModel scroll = new ScrollModel();
    private List<RecordLayout.Row> rows = List.of();
    @Nullable
    private RecordLayout.Layout layout;
    @Nullable
    private EditBox field;
    @Nullable
    private Component notice;
    private boolean dragging;

    RecordScreen(RecordPackets.Open page) {
        super(Component.translatable(KEY + "title"));
        this.page = page;
        this.copy = null;
    }

    RecordScreen(RecordSnapshot copy) {
        super(Component.translatable(KEY + "copy_title"));
        this.copy = copy;
    }

    /** La page affichée (essais, captures) ; nulle pour une copie. */
    @Nullable
    public RecordPackets.Open page() {
        return page;
    }

    @Nullable
    public RecordLayout.Layout layout() {
        return layout;
    }

    public List<RecordLayout.Row> rows() {
        return rows;
    }

    @Nullable
    public EditBox field() {
        return field;
    }

    /** Une page neuve du même dossier : la liste se refait, le texte tapé reste. */
    void update(RecordPackets.Open fresh) {
        boolean other = page == null || page.page() != fresh.page() || page.total() != fresh.total();
        page = fresh;
        fill();
        if (other) {
            scroll.scrollTo(0);
        }
    }

    void notice(String key) {
        notice = Component.translatable(key);
        if (field != null && key.endsWith(".note_added")) {
            field.setValue("");
        }
    }

    public boolean shows(java.util.UUID patient) {
        return page != null && page.patient().equals(patient);
    }

    @Override
    protected void init() {
        String typed = field == null ? "" : field.getValue();
        layout = RecordLayout.compute(width, height, copy != null);
        field = null;
        if (layout.field() != null && page != null) {
            RecordLayout.Box f = layout.field();
            field = new EditBox(font, f.x() + 4, f.y() + 4, f.w() - 8, 10, Component.translatable(KEY + "note"));
            field.setBordered(false);
            field.setMaxLength(page.noteMax());
            field.setValue(typed);
            field.setTextColor(BenchStyle.DOCTOR.colors().searchText());
            addRenderableWidget(field);
            setInitialFocus(field);
        }
        fill();
    }

    private void fill() {
        if (layout == null) {
            return;
        }
        List<RecordLine> lines = new ArrayList<>(copy != null ? copy.lines() : page.lines());
        if (copy != null) {
            java.util.Collections.reverse(lines);
        }
        List<RecordLayout.Entry> entries = new ArrayList<>();
        for (RecordLine l : lines) {
            entries.add(new RecordLayout.Entry(header(l), RecordText.text(l).getString()));
        }
        rows = RecordLayout.rows(entries, layout.textWidth(), font::width);
        scroll.setSize(rows.size(), layout.visibleRows());
    }

    private static String header(RecordLine l) {
        String head = Component.translatable(KEY + "line_head", RecordText.day(l.dayTime()),
                RecordText.date(l.epochMillis())).getString();
        return RecordText.author(l).map(a -> head + " · " + a.getString()).orElse(head);
    }

    private Component heading() {
        if (copy != null) {
            Component who = copy.patient().isEmpty() ? NameVisibility.maskedName() : Component.literal(copy.patient());
            return Component.translatable(KEY + "copy_of", who);
        }
        return page.self() ? Component.translatable(KEY + "mine")
                : Component.translatable(KEY + "of", page.name());
    }

    private Component subheading() {
        if (copy != null) {
            Component doctor = copy.doctor().isEmpty() ? NameVisibility.maskedName() : Component.literal(copy.doctor());
            return Component.translatable(KEY + "copy_by", doctor, RecordText.day(copy.dayTime()));
        }
        Component count = Component.translatable(KEY + "lines", page.total());
        return page.pages() > 1
                ? Component.translatable(KEY + "paged", count, page.page() + 1, page.pages()) : count;
    }

    // --- Gestes ------------------------------------------------------------------------------------------------------

    private boolean canAdd() {
        return field != null && !field.getValue().isBlank();
    }

    private void addNote() {
        if (canAdd()) {
            BenchNetwork.CHANNEL.sendToServer(new RecordPackets.AddNote(page.patient(), field.getValue()));
        }
    }

    private void giveCopy() {
        BenchNetwork.CHANNEL.sendToServer(new RecordPackets.GiveCopy(page.patient()));
    }

    private void giveReport() {
        BenchNetwork.CHANNEL.sendToServer(new RecordPackets.GiveReport(page.patient()));
    }

    private void turn(int step) {
        int next = page.page() + step;
        if (next >= 0 && next < page.pages()) {
            BenchNetwork.CHANNEL.sendToServer(new RecordPackets.AskPage(page.patient(), next));
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (layout != null && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (layout.add() != null && layout.add().contains(mx, my)) {
                addNote();
                return true;
            }
            if (layout.copy() != null && layout.copy().contains(mx, my)) {
                giveCopy();
                return true;
            }
            if (layout.report() != null && layout.report().contains(mx, my)) {
                giveReport();
                return true;
            }
            if (layout.newer() != null && layout.newer().contains(mx, my)) {
                turn(-1);
                return true;
            }
            if (layout.older() != null && layout.older().contains(mx, my)) {
                turn(1);
                return true;
            }
            if (layout.bar().contains(mx, my) && scroll.scrollable()) {
                dragging = true;
                drag(my);
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private void drag(double my) {
        RecordLayout.Box b = layout.bar();
        scroll.dragThumbTo(my - b.y() - scroll.thumbHeight(b.h()) / 2.0, b.h());
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging) {
            drag(my);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        scroll.scrollBy(-delta * 3);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (field != null && field.isFocused() && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
            addNote();
            return true;
        }
        if (super.keyPressed(key, scan, mods)) {
            return true;
        }
        // La touche de l'inventaire referme la copie ; chez le médecin, elle s'écrit dans le champ.
        if (field == null && minecraft != null && minecraft.options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return false;
    }

    @Override
    public void tick() {
        if (field != null) {
            field.tick();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // --- Dessin ------------------------------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        if (layout == null) {
            return;
        }
        BenchStyle style = BenchStyle.DOCTOR;
        BenchStyle.Colors c = style.colors();
        RecordLayout.Layout l = layout;
        style.plate(g, l.panel().x(), l.panel().y(), l.panel().w(), l.panel().h());
        style.rivets(g, l.panel().x(), l.panel().y(), l.panel().w(), l.panel().h());
        fitted(g, heading(), l.title(), c.title());
        fitted(g, subheading(), l.subtitle(), c.textDim());

        RecordLayout.Box list = l.list();
        style.well(g, list.x(), list.y(), list.w(), list.h());
        if (rows.isEmpty()) {
            g.drawString(font, Component.translatable(KEY + "empty"), list.x() + 4, list.y() + 4, c.textDim(), false);
        }
        int first = scroll.first();
        for (int i = 0; i < l.visibleRows() && first + i < rows.size(); i++) {
            RecordLayout.Row r = rows.get(first + i);
            int y = list.y() + 3 + i * RecordLayout.ROW;
            g.drawString(font, r.text(), list.x() + 4 + (r.header() ? 0 : RecordLayout.INDENT), y,
                    r.header() ? c.heading() : c.text(), false);
        }
        style.scrollBar(g, l.bar().x(), l.bar().y(), l.bar().w(), l.bar().h(), scroll,
                dragging || l.bar().contains(mx, my));
        if (notice != null) {
            g.drawString(font, notice, l.notice().x(), l.notice().y(), c.heading(), false);
        }
        if (field != null) {
            RecordLayout.Box f = l.field();
            style.well(g, f.x(), f.y(), f.w(), f.h());
            g.fill(f.x() + 1, f.y() + 1, f.x() + f.w() - 1, f.y() + f.h() - 1, c.searchFill());
            if (field.getValue().isEmpty()) {
                // Après le curseur, qui clignote au début du champ.
                g.drawString(font, Component.translatable(KEY + "note"), f.x() + 12, f.y() + 4, c.searchHint(), false);
            }
            button(g, l.add(), KEY + "add", mx, my, canAdd(), true);
            button(g, l.copy(), KEY + "give", mx, my, page.total() > 0, false);
            button(g, l.report(), KEY + "report", mx, my, page.total() > 0, false);
            button(g, l.newer(), KEY + "newer", mx, my, page.page() > 0, false);
            button(g, l.older(), KEY + "older", mx, my, page.page() + 1 < page.pages(), false);
        }
        super.render(g, mx, my, partial);
        if (l.newer() != null && page.page() > 0 && l.newer().contains(mx, my)) {
            g.renderTooltip(font, Component.translatable(KEY + "newer_tip"), mx, my);
        } else if (l.older() != null && page.page() + 1 < page.pages() && l.older().contains(mx, my)) {
            g.renderTooltip(font, Component.translatable(KEY + "older_tip"), mx, my);
        }
    }

    /** Un titre plus large que sa place (préfixe de métier très long) rétrécit au lieu d'être coupé. */
    private void fitted(GuiGraphics g, Component text, RecordLayout.Box box, int color) {
        float scale = Math.min(1f, box.w() / (float) Math.max(1, font.width(text)));
        g.pose().pushPose();
        g.pose().translate(box.x(), box.y(), 0);
        g.pose().scale(scale, scale, 1f);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    private void button(GuiGraphics g, RecordLayout.Box b, String key, int mx, int my, boolean enabled,
            boolean primary) {
        BenchStyle.DOCTOR.button(g, font, b.x(), b.y(), b.w(), b.h(), Component.translatable(key).getString(),
                b.contains(mx, my), enabled, primary);
    }
}
