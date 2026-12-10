package dev.oneforallsurvival.townhall.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.bench.client.BenchTheme;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.CoinRequest;
import dev.oneforallsurvival.economy.client.CoinAccountScreen;
import dev.oneforallsurvival.economy.client.TreasuryReasonScreen;
import dev.oneforallsurvival.economy.town.TreasuryActionPacket;
import dev.oneforallsurvival.economy.town.TreasuryMenu;
import dev.oneforallsurvival.townhall.desk.DeskAction;
import dev.oneforallsurvival.townhall.desk.DeskTab;
import dev.oneforallsurvival.townhall.desk.TownDesk;
import dev.oneforallsurvival.townhall.desk.TownDeskActionPacket;
import dev.oneforallsurvival.townhall.desk.TownDeskStatePacket;
import dev.oneforallsurvival.townhall.desk.TownDeskView;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;

/**
 * Le bureau du maire : l'écran du trésor devenu un écran à onglets. L'onglet Trésor est celui d'avant (pièces et
 * inventaire, un retrait demande son motif), avec les salaires dus, les derniers mouvements et « Verser à un joueur ».
 * Les autres onglets n'ont pas d'inventaire : ses cases sont éteintes au client ({@code Slot#isActive}).
 *
 * <p>L'écran ne décide de rien : il demande un instantané ({@link TownDeskActionPacket}) et envoie des gestes que le
 * serveur revérifie. La mise en page est celle de {@link DeskLayout}.
 */
public final class TownHallScreen extends CoinAccountScreen<TreasuryMenu> {

    private static final String GUI = "gui.oneforallsurvival.desk.";
    /** Les onglets montrés, dans l'ordre de la barre. */
    private static final List<DeskTab> TABS = List.of(DeskTab.TREASURY, DeskTab.ANNOUNCEMENTS, DeskTab.RECORD);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.ROOT);
    private static final int MOVE_H = 10;
    private static final int LINE_H = 10;

    /** Un bouton du bureau : sa boîte à l'écran, son libellé, et ce qu'il fait. */
    private record DeskButton(String id, DeskLayout.Box box, Component label, boolean enabled, boolean primary,
            Runnable action) {}

    /** Une ligne d'une liste défilante. */
    private record Row(FormattedCharSequence text, int color) {}

    private DeskTab tab = DeskTab.TREASURY;
    private int page;
    private int pages = 1;
    private int scroll;
    private boolean asked;
    private long seenTotal = -1L;
    @Nullable
    private TownDesk.Result last;
    @Nullable
    private TownDeskView.Treasury treasury;
    @Nullable
    private TownDeskView.Announcements announcements;
    @Nullable
    private TownDeskView.Record record;
    private String lastReason = "";
    private String titleDraft = "";
    private String textDraft = "";
    @Nullable
    private EditBox titleBox;
    @Nullable
    private MultiLineEditBox textBox;

    public TownHallScreen(TreasuryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    // --- Réseau ----------------------------------------------------------------------------------------------------

    /** Un instantané reçu : il revient à l'écran du bureau, même caché derrière une de ses fenêtres. */
    public static void accept(TownDeskStatePacket packet) {
        Screen screen = Minecraft.getInstance().screen;
        if (screen instanceof DeskDialog dialog) {
            screen = dialog.parent();
        }
        if (screen instanceof TownHallScreen desk) {
            desk.apply(packet);
        }
    }

    private void apply(TownDeskStatePacket packet) {
        TownDeskView view = packet.view();
        if (view instanceof TownDeskView.Treasury t) {
            treasury = t;
        } else if (view instanceof TownDeskView.Announcements a) {
            announcements = a;
        } else if (view instanceof TownDeskView.Record r) {
            record = r;
        }
        if (packet.tab() == tab) {
            page = packet.page();
            pages = packet.pages();
        }
        if (packet.last() != null) {
            last = packet.last();
            if (last == TownDesk.Result.DONE && packet.tab() == DeskTab.ANNOUNCEMENTS) {
                titleDraft = "";
                textDraft = "";
                if (titleBox != null && textBox != null) {
                    titleBox.setValue("");
                    textBox.setValue("");
                }
            }
        }
    }

    private void request() {
        BenchNetwork.CHANNEL.sendToServer(TownDeskActionPacket.ask(tab, page, ""));
    }

    /** Les noms qui commencent par {@code typed}, pour les propositions d'une fenêtre du bureau. */
    void askNames(String typed) {
        BenchNetwork.CHANNEL.sendToServer(TownDeskActionPacket.ask(DeskTab.TREASURY, 0, typed.strip()));
    }

    List<String> knownNames() {
        return treasury == null ? List.of() : treasury.names();
    }

    /** Envoie un geste ; le serveur répond avec l'instantané de l'onglet affiché et l'issue. */
    void act(DeskAction action, String target, long value, String text, String reason) {
        last = null;
        BenchNetwork.CHANNEL.sendToServer(new TownDeskActionPacket(tab.ordinal(), page, action, target, value, text,
                reason));
    }

    @Override
    protected void send(CoinRequest request) {
        if (request.action() == CoinRequest.WITHDRAW && minecraft != null) {
            minecraft.setScreen(new TreasuryReasonScreen(menu, this, this::sendWithReason, request, lastReason));
            return;
        }
        sendWithReason(request, "");
    }

    private void sendWithReason(CoinRequest request, String reason) {
        if (!reason.isEmpty()) {
            lastReason = reason;
        }
        BenchNetwork.CHANNEL.sendToServer(new TreasuryActionPacket(menu.pos(), request, reason));
    }

    // --- Vie de l'écran --------------------------------------------------------------------------------------------

    @Override
    protected void init() {
        super.init();
        titleBox = null;
        textBox = null;
        menu.showInventory(tab == DeskTab.TREASURY);
        if (tab == DeskTab.ANNOUNCEMENTS) {
            addAnnouncementFields();
        }
        if (!asked) {
            asked = true;
            request();
        }
    }

    private void addAnnouncementFields() {
        DeskLayout.Box t = at("title.field");
        titleBox = new EditBox(font, t.x() + 4, t.y() + 3, t.w() - 8, t.h() - 5, Component.translatable(GUI + "title"));
        titleBox.setBordered(false);
        titleBox.setTextColor(BenchTheme.TEXT);
        titleBox.setMaxLength(announcements == null ? 48 : announcements.titleMax());
        titleBox.setFilter(s -> s.chars().noneMatch(c -> Character.isISOControl(c) || c == '§'));
        titleBox.setValue(titleDraft);
        titleBox.setResponder(s -> titleDraft = s);
        addRenderableWidget(titleBox);
        DeskLayout.Box b = at("text.field");
        textBox = new MultiLineEditBox(font, b.x(), b.y(), b.w(), b.h(), Component.translatable(GUI + "text.hint"),
                Component.translatable(GUI + "text"));
        textBox.setCharacterLimit(announcements == null ? 280 : announcements.textMax());
        textBox.setValue(textDraft);
        textBox.setValueListener(s -> textDraft = s);
        addRenderableWidget(textBox);
    }

    /** Change d'onglet : les cases d'inventaire et les champs suivent. */
    private void show(DeskTab wanted) {
        if (tab == wanted) {
            return;
        }
        tab = wanted;
        page = 0;
        pages = 1;
        scroll = 0;
        last = null;
        setFocused(null);
        rebuildWidgets();
        request();
    }

    /** L'onglet affiché, pour les essais. */
    public DeskTab tab() {
        return tab;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (titleBox != null) {
            titleBox.tick();
        }
        if (textBox != null) {
            textBox.tick();
            // Les bornes du serveur arrivent après le premier affichage.
            if (announcements != null) {
                titleBox.setMaxLength(announcements.titleMax());
                textBox.setCharacterLimit(announcements.textMax());
            }
        }
        // Un dépôt ou un retrait a changé le solde : les mouvements se redemandent.
        if (tab == DeskTab.TREASURY && menu.total() != seenTotal) {
            if (seenTotal >= 0L) {
                request();
            }
            seenTotal = menu.total();
        }
    }

    // --- Boutons ---------------------------------------------------------------------------------------------------

    private DeskLayout.Box at(String id) {
        return DeskLayout.box(tab, id).at(leftPos, topPos);
    }

    private List<DeskButton> deskButtons() {
        List<DeskButton> out = new ArrayList<>();
        for (int i = 0; i < TABS.size(); i++) {
            DeskTab other = TABS.get(i);
            String name = other.name().toLowerCase(Locale.ROOT);
            out.add(new DeskButton("tab." + name, DeskLayout.tab(i, TABS.size()).at(leftPos, topPos),
                    Component.translatable(GUI + "tab." + name), true, other == tab, () -> show(other)));
        }
        switch (tab) {
            case TREASURY -> out.add(new DeskButton("pay", at("pay"), Component.translatable(GUI + "pay"), true, false,
                    this::openPayment));
            case ANNOUNCEMENTS -> {
                boolean ready = !titleDraft.isBlank() && !textDraft.isBlank()
                        && (announcements == null || announcements.left() > 0);
                out.add(new DeskButton("publish", at("publish"), Component.translatable(GUI + "publish"), ready, true,
                        () -> act(DeskAction.ANNOUNCE, titleDraft, 0L, textDraft, "")));
            }
            case RECORD -> {
                out.add(new DeskButton("prev", at("prev"), Component.translatable(GUI + "prev"), page > 0, false,
                        () -> turn(-1)));
                out.add(new DeskButton("next", at("next"), Component.translatable(GUI + "next"), page < pages - 1,
                        false, () -> turn(1)));
            }
            default -> {
            }
        }
        return out;
    }

    private void turn(int step) {
        page = Math.max(0, Math.min(page + step, pages - 1));
        scroll = 0;
        request();
    }

    private void openPayment() {
        Component amountLabel = Component.translatable(GUI + "field.amount");
        minecraft.setScreen(new DeskFormScreen(this, Component.translatable(GUI + "pay"),
                List.of(new DeskFormScreen.Field("name", Component.translatable(GUI + "field.player"),
                                DeskFormScreen.Kind.NAME, 16, ""),
                        new DeskFormScreen.Field("amount", amountLabel, DeskFormScreen.Kind.NUMBER, 12, ""),
                        new DeskFormScreen.Field("reason", Component.translatable(GUI + "field.reason"),
                                DeskFormScreen.Kind.TEXT, reasonMax(), "")),
                v -> Component.translatable(GUI + "pay.preview", CoinMath.format(number(v.get("amount")))),
                v -> !v.get("name").isBlank() && number(v.get("amount")) > 0L && !v.get("reason").isBlank(),
                v -> {
                    String name = v.get("name").strip();
                    long amount = number(v.get("amount"));
                    String reason = v.get("reason").strip();
                    minecraft.setScreen(new DeskConfirmScreen(this, Component.translatable(GUI + "pay"),
                            List.of(Component.translatable(GUI + "pay.confirm", CoinMath.format(amount), name),
                                    Component.translatable(GUI + "reason.said", reason)),
                            () -> act(DeskAction.PAY_PLAYER, name, amount, "", reason)));
                }));
    }

    static int reasonMax() {
        return dev.oneforallsurvival.economy.EconomyConfig.treasuryReasonMax();
    }

    /** Le nombre saisi, 0 s'il est vide ou illisible. */
    static long number(String text) {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    // --- Pièces : seulement à l'onglet Trésor ----------------------------------------------------------------------

    @Override
    protected int changeShift() {
        return 18;
    }

    @Override
    protected List<Element> elements() {
        return tab == DeskTab.TREASURY ? super.elements() : List.of();
    }

    @Override
    public Optional<int[]> elementCenter(String id) {
        for (DeskButton button : deskButtons()) {
            if (button.id().equals(id)) {
                DeskLayout.Box box = button.box();
                return Optional.of(new int[] {box.x() + box.w() / 2, box.y() + box.h() / 2});
            }
        }
        return super.elementCenter(id);
    }

    // --- Saisie ----------------------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            for (DeskButton desk : deskButtons()) {
                if (desk.box().contains(mx, my)) {
                    if (desk.enabled()) {
                        Minecraft.getInstance().getSoundManager()
                                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        desk.action().run();
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (textBox != null && getFocused() == textBox && textBox.mouseDragged(mx, my, button, dx, dy)) {
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        String list = listBox();
        if (list != null && at(list).contains(mx, my)) {
            int room = at(list).h() / (tab == DeskTab.TREASURY ? MOVE_H : LINE_H);
            int size = tab == DeskTab.TREASURY ? (treasury == null ? 0 : treasury.moves().size()) : rows().size();
            scroll = Math.max(0, Math.min(scroll - (int) Math.signum(delta), size - room));
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    /** La boîte de la liste défilante de l'onglet, ou nulle. */
    @Nullable
    private String listBox() {
        return switch (tab) {
            case TREASURY -> "moves";
            case ANNOUNCEMENTS -> "notes";
            case RECORD -> "lines";
            default -> null;
        };
    }

    /** Un champ qui a le clavier le garde : la touche d'inventaire ne ferme pas le bureau en pleine saisie. */
    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key != GLFW.GLFW_KEY_ESCAPE && getFocused() != null
                && (getFocused() == titleBox || getFocused() == textBox)) {
            getFocused().keyPressed(key, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    // --- Dessin ----------------------------------------------------------------------------------------------------

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        BenchTheme.plate(g, leftPos, topPos, DeskLayout.W, DeskLayout.H);
        for (DeskButton button : deskButtons()) {
            DeskDraw.button(g, font, button.box(), button.label(),
                    button.enabled() && button.box().contains(mx, my), button.enabled(), button.primary());
        }
        BenchTheme.rule(g, leftPos + PAD, topPos + 17, DeskLayout.W - 2 * PAD);
        switch (tab) {
            case TREASURY -> renderTreasury(g, mx, my);
            case ANNOUNCEMENTS -> renderAnnouncements(g);
            case RECORD -> renderRecord(g);
            default -> {
            }
        }
    }

    private void renderTreasury(GuiGraphics g, int mx, int my) {
        renderContents(g, mx, my);
        g.fill(leftPos + MAIN_W, topPos + 19, leftPos + MAIN_W + 1, topPos + DeskLayout.H - 6, BenchTheme.WELL_EDGE);
        DeskDraw.fitted(g, font, Component.translatable("gui.oneforallsurvival.coins.change"), leftPos + PANEL_X + 6,
                topPos + 22, PANEL_W - 12, BenchTheme.TEXT);
        renderStatus(g);
        if (treasury == null) {
            return;
        }
        DeskLayout.Box owed = at("owed");
        DeskDraw.fitted(g, font, Component.translatable(GUI + "owed", CoinMath.format(treasury.owed())), owed.x(),
                owed.y(), owed.w(), BenchTheme.TEXT);
        DeskLayout.Box head = at("moves.title");
        DeskDraw.fitted(g, font, Component.translatable(GUI + "moves"), head.x(), head.y(), head.w(),
                BenchTheme.BRASS_LIGHT);
        DeskLayout.Box box = at("moves");
        BenchTheme.well(g, box.x(), box.y(), box.w(), box.h());
        if (treasury.moves().isEmpty()) {
            DeskDraw.fitted(g, font, Component.translatable(GUI + "moves.none"), box.x() + 3, box.y() + 3,
                    box.w() - 6, BenchTheme.TEXT_DIM);
            return;
        }
        int room = box.h() / MOVE_H;
        scroll = Math.max(0, Math.min(scroll, treasury.moves().size() - room));
        for (int i = 0; i < room && scroll + i < treasury.moves().size(); i++) {
            TownDeskView.Move move = treasury.moves().get(scroll + i);
            boolean out = out(move.kind());
            Component text = Component.literal(out ? "-" : "+").append(CoinMath.format(move.amount()))
                    .append(" ").append(kind(move.kind()));
            DeskDraw.fitted(g, font, text, box.x() + 3, box.y() + 2 + i * MOVE_H, box.w() - 9,
                    out ? BenchTheme.TEXT_BAD : BenchTheme.TEXT_OK);
        }
        scrollMark(g, box, treasury.moves().size(), room);
    }

    private static boolean out(String kind) {
        return kind.equals("SPEND") || kind.equals("STAFF_TAKE") || kind.equals("SALARY_PAID");
    }

    private static Component kind(String kind) {
        return Component.translatable(GUI + "kind." + kind.toLowerCase(Locale.ROOT));
    }

    private void renderAnnouncements(GuiGraphics g) {
        label(g, "title.label", Component.translatable(GUI + "title"), BenchTheme.TEXT_DIM);
        DeskLayout.Box field = at("title.field");
        BenchTheme.well(g, field.x(), field.y(), field.w(), field.h());
        label(g, "text.label", Component.translatable(GUI + "text"), BenchTheme.TEXT_DIM);
        if (announcements != null) {
            label(g, "left", Component.translatable(GUI + "left", announcements.left(), announcements.perDay()),
                    announcements.left() > 0 ? BenchTheme.TEXT : BenchTheme.TEXT_BAD);
        }
        renderStatus(g);
        label(g, "notes.title", Component.translatable(GUI + "notes"), BenchTheme.BRASS_LIGHT);
        renderRows(g, at("notes"), Component.translatable(GUI + "notes.none"));
    }

    private void renderRecord(GuiGraphics g) {
        renderRows(g, at("lines"), Component.translatable(GUI + "record.none"));
        DeskLayout.Box box = at("page");
        Component text = Component.translatable(GUI + "page", page + 1, pages);
        g.drawString(font, text, box.x() + (box.w() - font.width(text)) / 2, box.y(), BenchTheme.TEXT, false);
    }

    private void label(GuiGraphics g, String id, Component text, int color) {
        DeskLayout.Box box = at(id);
        DeskDraw.fitted(g, font, text, box.x(), box.y(), box.w(), color);
    }

    private void renderStatus(GuiGraphics g) {
        if (last == null) {
            return;
        }
        label(g, "status", Component.translatable(GUI + "result." + last.name().toLowerCase(Locale.ROOT)),
                last == TownDesk.Result.DONE ? BenchTheme.TEXT_OK : BenchTheme.TEXT_BAD);
    }

    /** Les lignes de la liste de l'onglet, découpées à la largeur. */
    private List<Row> rows() {
        List<Row> out = new ArrayList<>();
        if (tab == DeskTab.RECORD && record != null) {
            int width = at("lines").w() - 12;
            boolean dim = false;
            for (String line : record.lines()) {
                wrap(out, line, width, dim ? BenchTheme.TEXT_DIM : BenchTheme.TEXT);
                dim = !dim;
            }
        } else if (tab == DeskTab.ANNOUNCEMENTS && announcements != null) {
            int width = at("notes").w() - 12;
            for (TownDeskView.Note note : announcements.notes()) {
                wrap(out, time(note.epochMillis()) + " · " + note.author() + " · " + note.title(), width,
                        BenchTheme.TEXT);
                wrap(out, note.text(), width, BenchTheme.TEXT_DIM);
            }
        }
        return out;
    }

    private void wrap(List<Row> out, String text, int width, int color) {
        font.split(FormattedText.of(text), width).forEach(line -> out.add(new Row(line, color)));
    }

    private static String time(long epochMillis) {
        return TIME.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()));
    }

    private void renderRows(GuiGraphics g, DeskLayout.Box box, Component empty) {
        BenchTheme.well(g, box.x(), box.y(), box.w(), box.h());
        List<Row> rows = rows();
        if (rows.isEmpty()) {
            DeskDraw.fitted(g, font, empty, box.x() + 4, box.y() + 4, box.w() - 8, BenchTheme.TEXT_DIM);
            return;
        }
        int room = box.h() / LINE_H;
        scroll = Math.max(0, Math.min(scroll, rows.size() - room));
        for (int i = 0; i < room && scroll + i < rows.size(); i++) {
            Row row = rows.get(scroll + i);
            g.drawString(font, row.text(), box.x() + 4, box.y() + 2 + i * LINE_H, row.color(), false);
        }
        scrollMark(g, box, rows.size(), room);
    }

    /** Un trait à droite dit qu'il reste à lire, et où l'on est. */
    private void scrollMark(GuiGraphics g, DeskLayout.Box box, int size, int room) {
        if (size <= room) {
            return;
        }
        int track = box.h() - 4;
        int height = Math.max(8, track * room / size);
        int scrollY = box.y() + 2;
        int offset = (track - height) * scroll / Math.max(1, size - room);
        g.fill(box.x() + box.w() - 4, scrollY + offset, box.x() + box.w() - 2, scrollY + offset + height,
                BenchTheme.BRASS);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        if (tab != DeskTab.TREASURY) {
            return;
        }
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, BenchTheme.TEXT_DIM, false);
        DeskDraw.fitted(g, font, Component.translatable("gui.oneforallsurvival.coins.total",
                CoinMath.format(menu.total())), PAD, TOTAL_Y + 1, MAIN_W - 2 * PAD, BenchTheme.BRASS_LIGHT);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        super.render(g, mx, my, partialTick);
        if (tab == DeskTab.TREASURY && treasury != null && at("moves").contains(mx, my)) {
            int index = scroll + (int) ((my - at("moves").y() - 2) / MOVE_H);
            if (index >= 0 && index < treasury.moves().size()) {
                g.renderComponentTooltip(font, moveTooltip(treasury.moves().get(index)), mx, my);
            }
        }
    }

    private List<Component> moveTooltip(TownDeskView.Move move) {
        List<Component> out = new ArrayList<>();
        out.add(Component.literal(time(move.epochMillis()) + " · ").append(kind(move.kind())));
        out.add(Component.literal(out(move.kind()) ? "-" : "+").append(CoinMath.format(move.amount())));
        if (!move.actor().isEmpty()) {
            out.add(Component.literal(move.actor()));
        }
        if (!move.reason().isEmpty()) {
            font.getSplitter().splitLines(move.reason(), 180, net.minecraft.network.chat.Style.EMPTY)
                    .forEach(line -> out.add(Component.literal(line.getString())));
        }
        return out;
    }
}
