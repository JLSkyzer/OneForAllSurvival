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
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import dev.oneforallsurvival.police.warrant.WarrantRules;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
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
    private static final List<DeskTab> TABS = List.of(DeskTab.values());
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.ROOT);
    /** Un mouvement tient sur deux lignes : sa nature, puis son montant. */
    private static final int MOVE_H = 20;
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
    @Nullable
    private TownDeskView.Taxes taxes;
    @Nullable
    private TownDeskView.Networks networks;
    @Nullable
    private TownDeskView.Mandates mandates;
    /** La suppression demandée au serveur, dont on attend l'accord pour montrer la confirmation. */
    @Nullable
    private Removal removal;
    private String lastReason = "";
    private String titleDraft = "";
    private String textDraft = "";
    @Nullable
    private EditBox titleBox;
    @Nullable
    private MultiLineEditBox textBox;

    private record Removal(TownDeskView.Network network, String reason) {}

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
        } else if (view instanceof TownDeskView.Taxes x) {
            taxes = x;
        } else if (view instanceof TownDeskView.Networks n) {
            networks = n;
        } else if (view instanceof TownDeskView.Mandates m) {
            mandates = m;
        }
        if (packet.tab() == tab) {
            page = packet.page();
            pages = packet.pages();
        }
        if (packet.last() != null) {
            last = packet.last();
            if (removal != null) {
                Removal asked = removal;
                removal = null;
                if (last == TownDesk.Result.DONE) {
                    confirmRemoval(asked);
                }
            }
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
        removal = null;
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
            case RECORD -> pageButtons(out);
            case WARRANTS -> warrantButtons(out);
            case TAXES -> {
                for (int row = 0; row < DeskLayout.ROWS && taxes != null && scroll + row < taxes.settings().size();
                        row++) {
                    TownDeskView.Setting setting = taxes.settings().get(scroll + row);
                    out.add(new DeskButton("change." + (scroll + row), DeskLayout.changeButton(row).at(leftPos, topPos),
                            Component.translatable(GUI + "change"), true, false, () -> openChange(setting)));
                }
            }
            case NETWORKS -> {
                capButton(out, "cap.power", DeskAction.POWER_CAP);
                capButton(out, "cap.phone", DeskAction.PHONE_CAP);
                pageButtons(out);
                for (int row = 0; networks != null && row < networks.entries().size(); row++) {
                    networkButtons(out, row, networks.entries().get(row));
                }
            }
        }
        return out;
    }

    private void warrantButtons(List<DeskButton> out) {
        out.add(new DeskButton("issue.player", at("issue.player"), Component.translatable(GUI + "warrant.player"),
                true, true, () -> openWarrant(false)));
        out.add(new DeskButton("issue.zone", at("issue.zone"), Component.translatable(GUI + "warrant.zone"),
                true, true, () -> openWarrant(true)));
        for (int row = 0; mandates != null && row < DeskLayout.WARRANT_ROWS
                && scroll + row < mandates.entries().size(); row++) {
            TownDeskView.Mandate mandate = mandates.entries().get(scroll + row);
            out.add(new DeskButton("copy." + (scroll + row), DeskLayout.warrantButton(row, 0).at(leftPos, topPos),
                    Component.translatable(GUI + "warrant.copy"), true, false,
                    () -> act(DeskAction.WARRANT_COPY, "", mandate.id(), "", "")));
            out.add(new DeskButton("revoke." + (scroll + row), DeskLayout.warrantButton(row, 1).at(leftPos, topPos),
                    Component.translatable(GUI + "warrant.revoke"), true, false, () -> openRevoke(mandate)));
        }
    }

    private void openWarrant(boolean zone) {
        Component title = Component.translatable(GUI + (zone ? "warrant.zone" : "warrant.player"));
        List<DeskFormScreen.Field> fields = new ArrayList<>();
        if (zone) {
            BlockPos here = minecraft.player.blockPosition();
            fields.add(new DeskFormScreen.Field("where", Component.translatable(GUI + "warrant.where"),
                    DeskFormScreen.Kind.TEXT, 24, here.getX() + " " + here.getZ()));
            fields.add(new DeskFormScreen.Field("radius", Component.translatable(GUI + "warrant.radius"),
                    DeskFormScreen.Kind.NUMBER, 2, "8"));
        } else {
            fields.add(new DeskFormScreen.Field("name", Component.translatable(GUI + "field.player"),
                    DeskFormScreen.Kind.NAME, 16, ""));
        }
        fields.add(reasonField());
        int minutes = mandates == null ? 0 : mandates.minutes();
        minecraft.setScreen(new DeskFormScreen(this, title, fields,
                v -> Component.translatable(GUI + "warrant.lasts", minutes),
                v -> !v.get("reason").isBlank() && (zone
                        ? v.get("where").strip().matches("-?\\d+\\s+-?\\d+") && number(v.get("radius")) >= 1L
                                && number(v.get("radius")) <= WarrantRules.RADIUS_MAX
                        : !v.get("name").isBlank()),
                v -> act(zone ? DeskAction.WARRANT_ZONE : DeskAction.WARRANT_PLAYER,
                        v.get(zone ? "where" : "name").strip(), zone ? number(v.get("radius")) : 0L, "",
                        v.get("reason").strip())));
    }

    private void openRevoke(TownDeskView.Mandate mandate) {
        minecraft.setScreen(new DeskFormScreen(this, Component.translatable(GUI + "warrant.revoke.title",
                mandate.id()), List.of(reasonField()), null, v -> !v.get("reason").isBlank(),
                v -> act(DeskAction.WARRANT_REVOKE, "", mandate.id(), "", v.get("reason").strip())));
    }

    private void renderWarrants(GuiGraphics g) {
        label(g, "note", Component.translatable(GUI + "warrant.note"), BenchTheme.TEXT_DIM);
        renderStatus(g);
        DeskLayout.Box list = at("list");
        BenchTheme.well(g, list.x(), list.y(), list.w(), list.h());
        List<TownDeskView.Mandate> entries = mandates == null ? List.of() : mandates.entries();
        if (entries.isEmpty()) {
            DeskDraw.fitted(g, font, Component.translatable(GUI + "warrant.none"), list.x() + 4, list.y() + 4,
                    list.w() - 8, BenchTheme.TEXT_DIM);
            return;
        }
        scroll = Math.max(0, Math.min(scroll, entries.size() - DeskLayout.WARRANT_ROWS));
        for (int row = 0; row < DeskLayout.WARRANT_ROWS && scroll + row < entries.size(); row++) {
            TownDeskView.Mandate m = entries.get(scroll + row);
            int y = list.y() + 3 + row * DeskLayout.WARRANT_H;
            DeskDraw.fitted(g, font, Component.translatable(GUI + (m.zone() ? "warrant.line.zone"
                    : "warrant.line.player"), m.id(), m.target()), list.x() + 4, y + 1, 154, BenchTheme.TEXT);
            DeskDraw.fitted(g, font, Component.translatable(GUI + "warrant.left", m.minutesLeft(), m.reason()),
                    list.x() + 4, y + 11, 154, BenchTheme.TEXT_DIM);
        }
        scrollMark(g, list, entries.size(), DeskLayout.WARRANT_ROWS);
    }

    /** « Plafond du courant » ou « Plafond du forfait » : la même saisie qu'à l'onglet Taxes. */
    private void capButton(List<DeskButton> out, String id, DeskAction action) {
        TownDeskView.Setting setting = networks == null ? null : networks.caps().stream()
                .filter(s -> s.action() == action).findFirst().orElse(null);
        out.add(new DeskButton(id, at(id), Component.translatable(GUI + id), setting != null, false, () -> {
            if (setting != null) {
                openChange(setting);
            }
        }));
    }

    private void pageButtons(List<DeskButton> out) {
        out.add(new DeskButton("prev", at("prev"), Component.translatable(GUI + "prev"), page > 0, false,
                () -> turn(-1)));
        out.add(new DeskButton("next", at("next"), Component.translatable(GUI + "next"), page < pages - 1, false,
                () -> turn(1)));
    }

    /** Les gestes d'une ligne de l'onglet Réseaux, chacun à sa colonne (le téléphone n'a pas d'abonnement). */
    private void networkButtons(List<DeskButton> out, int row, TownDeskView.Network network) {
        networkButton(out, row, 0, "price", network.power() ? "price" : "tariff", () -> openTariff(network, true));
        if (network.power()) {
            networkButton(out, row, 1, "subscription", "subscription", () -> openTariff(network, false));
        }
        networkButton(out, row, 2, "owner", "owner", () -> openOwner(network));
        networkButton(out, row, 3, "remove", "remove", () -> openRemoval(network));
    }

    private void networkButton(List<DeskButton> out, int row, int column, String id, String key, Runnable action) {
        out.add(new DeskButton(id + "." + row, DeskLayout.networkButton(row, column).at(leftPos, topPos),
                Component.translatable(GUI + "network." + key), true, false, action));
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

    // --- Taxes et réseaux ------------------------------------------------------------------------------------------

    private static boolean percent(DeskAction action) {
        return action == DeskAction.SALES_TAX || action == DeskAction.POWER_TAX || action == DeskAction.PHONE_TAX
                || action == DeskAction.WEALTH_TAX;
    }

    private static Component value(DeskAction action, long value) {
        return percent(action) ? Component.translatable(GUI + "percent", value) : CoinMath.format(value);
    }

    private static Component name(TownDeskView.Setting setting) {
        if (setting.action() == DeskAction.FINE) {
            return Component.translatable(GUI + "setting.fine", setting.label());
        }
        String key = GUI + "setting." + setting.action().name().toLowerCase(Locale.ROOT);
        return setting.action() == DeskAction.POWER_CAP ? Component.translatable(key, setting.label())
                : Component.translatable(key);
    }

    private DeskFormScreen.Field reasonField() {
        return new DeskFormScreen.Field("reason", Component.translatable(GUI + "field.reason"),
                DeskFormScreen.Kind.TEXT, reasonMax(), "");
    }

    /** « Soit 12 émeraudes » ou « 5 % (maximum 20 %) » sous la saisie d'un nombre. */
    private static Component preview(boolean percent, long max, String typed) {
        long value = number(typed);
        if (value > max) {
            return Component.translatable(GUI + "above_max", percent ? Component.translatable(GUI + "percent", max)
                    : CoinMath.format(max));
        }
        return percent ? Component.translatable(GUI + "percent.preview", value, max)
                : Component.translatable(GUI + "pay.preview", CoinMath.format(value));
    }

    private static boolean typedWithin(Map<String, String> values, long max) {
        return !values.get("value").isEmpty() && number(values.get("value")) <= max && !values.get("reason").isBlank();
    }

    private void openChange(TownDeskView.Setting setting) {
        boolean percent = percent(setting.action());
        Component title = name(setting);
        minecraft.setScreen(new DeskFormScreen(this, title, List.of(
                new DeskFormScreen.Field("value", Component.translatable(GUI + (percent ? "field.percent"
                        : "field.amount")), DeskFormScreen.Kind.NUMBER, 12, ""), reasonField()),
                v -> preview(percent, setting.max(), v.get("value")),
                v -> typedWithin(v, setting.max()),
                v -> {
                    long wanted = number(v.get("value"));
                    String reason = v.get("reason").strip();
                    Runnable send = () -> act(setting.action(), setting.target(), wanted, "", reason);
                    if (!DeskConfirms.needed(setting.action(), setting.effective(), wanted)) {
                        send.run();
                        return;
                    }
                    Component from = value(setting.action(), setting.effective());
                    Component to = value(setting.action(), wanted);
                    minecraft.setScreen(new DeskConfirmScreen(this, title, List.of(
                            Component.translatable(GUI + (percent ? "raise" : "cap.lower"), from, to),
                            Component.translatable(GUI + (percent ? "tomorrow" : "cap.lower.effect")),
                            Component.translatable(GUI + "reason.said", reason)), send));
                }));
    }

    private void openTariff(TownDeskView.Network network, boolean price) {
        if (networks == null) {
            return;
        }
        long max = !network.power() ? networks.tariffMax()
                : price ? networks.priceMax() : networks.subscriptionMax();
        DeskAction action = !network.power() ? DeskAction.OPERATOR_TARIFF
                : price ? DeskAction.SUPPLIER_PRICE : DeskAction.SUPPLIER_SUBSCRIPTION;
        String key = !network.power() ? "tariff" : price ? "price" : "subscription";
        minecraft.setScreen(new DeskFormScreen(this,
                Component.translatable(GUI + "network." + key + ".title", network.name()),
                List.of(new DeskFormScreen.Field("value", Component.translatable(GUI + "field.amount"),
                        DeskFormScreen.Kind.NUMBER, 12, ""), reasonField()),
                v -> preview(false, max, v.get("value")),
                v -> typedWithin(v, max),
                v -> act(action, network.name(), number(v.get("value")), "", v.get("reason").strip())));
    }

    private void openOwner(TownDeskView.Network network) {
        DeskAction action = network.power() ? DeskAction.SUPPLIER_OWNER : DeskAction.OPERATOR_OWNER;
        minecraft.setScreen(new DeskFormScreen(this,
                Component.translatable(GUI + "network.owner.title", network.name()),
                List.of(new DeskFormScreen.Field("name", Component.translatable(GUI + "field.player"),
                        DeskFormScreen.Kind.NAME, 16, ""), reasonField()),
                null,
                v -> !v.get("name").isBlank() && !v.get("reason").isBlank(),
                v -> {
                    String wanted = v.get("name").strip();
                    String reason = v.get("reason").strip();
                    Runnable send = () -> act(action, network.name(), 0L, wanted, reason);
                    if (!DeskConfirms.needed(action, 0L, 0L)) {
                        send.run();
                        return;
                    }
                    minecraft.setScreen(new DeskConfirmScreen(this,
                            Component.translatable(GUI + "network.owner.title", network.name()),
                            List.of(Component.translatable(GUI + "owner.change", network.founder(), wanted),
                                    Component.translatable(GUI + "reason.said", reason),
                                    Component.translatable(GUI + "owner.effect")), send));
                }));
    }

    /** Premier temps : le motif, envoyé au serveur ; la confirmation vient après son accord. */
    private void openRemoval(TownDeskView.Network network) {
        DeskAction action = network.power() ? DeskAction.SUPPLIER_REMOVE_ASK : DeskAction.OPERATOR_REMOVE_ASK;
        minecraft.setScreen(new DeskFormScreen(this,
                Component.translatable(GUI + "network.remove.title", network.name()), List.of(reasonField()), null,
                v -> !v.get("reason").isBlank(),
                v -> {
                    String reason = v.get("reason").strip();
                    act(action, network.name(), 0L, "", reason);
                    removal = new Removal(network, reason);
                }));
    }

    private void confirmRemoval(Removal asked) {
        TownDeskView.Network network = asked.network();
        DeskAction action = network.power() ? DeskAction.SUPPLIER_REMOVE_CONFIRM
                : DeskAction.OPERATOR_REMOVE_CONFIRM;
        Component what = network.power()
                ? Component.translatable(GUI + "remove.power", network.clients(), network.pending(),
                        CoinMath.format(network.till()))
                : Component.translatable(GUI + "remove.phone", network.clients(), network.pending(),
                        network.antennas(), CoinMath.format(network.till()));
        minecraft.setScreen(new DeskConfirmScreen(this,
                Component.translatable(GUI + "network.remove.title", network.name()),
                List.of(what, Component.translatable(GUI + "reason.said", asked.reason()),
                        Component.translatable(GUI + "remove.delay")),
                () -> act(action, network.name(), 0L, "", asked.reason())));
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
        if (tab == DeskTab.WARRANTS && mandates != null && at("list").contains(mx, my)) {
            scroll = Math.max(0, Math.min(scroll - (int) Math.signum(delta),
                    mandates.entries().size() - DeskLayout.WARRANT_ROWS));
            return true;
        }
        if (tab == DeskTab.TAXES && taxes != null && at("list").contains(mx, my)) {
            scroll = Math.max(0, Math.min(scroll - (int) Math.signum(delta), taxes.settings().size() - DeskLayout.ROWS));
            return true;
        }
        if (tab == DeskTab.NETWORKS && at("list").contains(mx, my)) {
            int step = -(int) Math.signum(delta);
            if (page + step >= 0 && page + step < pages) {
                turn(step);
            }
            return true;
        }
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

    /** Le cadre de bois fait partie de l'écran : un clic dessus ne jette pas la pile tenue. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        return super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, mouseButton)
                && (mouseX < guiLeft - DeskDraw.RIM || mouseY < guiTop - DeskDraw.RIM
                        || mouseX >= guiLeft + imageWidth + DeskDraw.RIM
                        || mouseY >= guiTop + imageHeight + DeskDraw.RIM);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        DeskDraw.deskRim(g, leftPos, topPos, DeskLayout.W, DeskLayout.H);
        BenchTheme.plate(g, leftPos, topPos, DeskLayout.W, DeskLayout.H);
        BenchTheme.rule(g, leftPos + PAD, topPos + 17, DeskLayout.W - 2 * PAD);
        switch (tab) {
            case TREASURY -> renderTreasury(g, mx, my);
            case ANNOUNCEMENTS -> renderAnnouncements(g);
            case RECORD -> renderRecord(g);
            case TAXES -> renderTaxes(g);
            case NETWORKS -> renderNetworks(g);
            case WARRANTS -> renderWarrants(g);
        }
        // Après les contenus : les boutons des lignes se posent sur leurs fonds.
        for (DeskButton button : deskButtons()) {
            DeskDraw.button(g, font, button.box(), button.label(),
                    button.enabled() && button.box().contains(mx, my), button.enabled(), button.primary());
        }
    }

    private void renderTaxes(GuiGraphics g) {
        label(g, "note", Component.translatable(GUI + "tomorrow"), BenchTheme.TEXT_DIM);
        renderStatus(g);
        DeskLayout.Box list = at("list");
        BenchTheme.well(g, list.x(), list.y(), list.w(), list.h());
        if (taxes == null) {
            return;
        }
        scroll = Math.max(0, Math.min(scroll, taxes.settings().size() - DeskLayout.ROWS));
        for (int row = 0; row < DeskLayout.ROWS && scroll + row < taxes.settings().size(); row++) {
            TownDeskView.Setting setting = taxes.settings().get(scroll + row);
            int y = list.y() + 6 + row * DeskLayout.ROW_H;
            DeskDraw.fitted(g, font, name(setting), list.x() + 4, y, 134, BenchTheme.TEXT);
            Component amount = value(setting.action(), setting.now());
            if (setting.next() >= 0L) {
                amount = Component.empty().append(amount).append(" -> ")
                        .append(value(setting.action(), setting.next()));
            }
            DeskDraw.fitted(g, font, amount, list.x() + 142, y, 86,
                    setting.next() >= 0L ? BenchTheme.BRASS_LIGHT : BenchTheme.TEXT_DIM);
        }
        scrollMark(g, list, taxes.settings().size(), DeskLayout.ROWS);
    }

    private void renderNetworks(GuiGraphics g) {
        renderStatus(g);
        if (networks == null) {
            return;
        }
        label(g, "note", Component.translatable(networks.capsKey(), CoinMath.format(networks.priceMax()),
                networks.priceUnit(), CoinMath.format(networks.tariffMax())), BenchTheme.TEXT_DIM);
        if (networks.entries().isEmpty()) {
            DeskLayout.Box list = at("list");
            BenchTheme.well(g, list.x(), list.y(), list.w(), list.h());
            DeskDraw.fitted(g, font, Component.translatable(GUI + "networks.none"), list.x() + 4, list.y() + 4,
                    list.w() - 8, BenchTheme.TEXT_DIM);
        }
        for (int row = 0; row < networks.entries().size(); row++) {
            TownDeskView.Network network = networks.entries().get(row);
            DeskLayout.Box line = DeskLayout.network(row).at(leftPos, topPos);
            BenchTheme.well(g, line.x(), line.y(), line.w(), line.h());
            // Les prix et les clients sur la même ligne tant qu'ils y tiennent ; sinon les clients montent à droite du
            // nom (qui, lui, se relit en entier au survol) : aucun nombre n'est coupé.
            int room = line.w() - 8;
            int titleRoom = room;
            Component terms = terms(network);
            if (!DeskDraw.fits(font, terms, room)) {
                terms = prices(network);
                // À côté du nom, « clients : 2 (+1) » : la forme longue reste dans la bulle.
                Component clients = Component.translatable(GUI + "network.clients", network.pending() > 0
                        ? network.clients() + " (+" + network.pending() + ")" : Integer.toString(network.clients()));
                int width = font.width(clients);
                g.drawString(font, clients, line.x() + line.w() - 4 - width, line.y() + 2, BenchTheme.TEXT_DIM, false);
                titleRoom = room - width - 6;
            }
            DeskDraw.fitted(g, font, title(network), line.x() + 4, line.y() + 2, titleRoom, BenchTheme.TEXT);
            DeskDraw.fitted(g, font, terms, line.x() + 4, line.y() + 12, room,
                    network.nextPrice() >= 0L || network.nextSubscription() >= 0L ? BenchTheme.BRASS_LIGHT
                            : BenchTheme.TEXT_DIM);
        }
        DeskLayout.Box box = at("page");
        Component text = Component.translatable(GUI + "page", page + 1, pages);
        g.drawString(font, text, box.x() + (box.w() - font.width(text)) / 2, box.y(), BenchTheme.TEXT, false);
    }

    private static Component title(TownDeskView.Network network) {
        return Component.translatable(GUI + (network.power() ? "network.power" : "network.phone"), network.name(),
                network.founder());
    }

    /** Prix (ou forfait), abonnement et nombre de clients, avec ce qui change demain. */
    private static Component terms(TownDeskView.Network network) {
        Component price = withNext(network.price(), network.nextPrice());
        Component clients = clients(network);
        return network.power()
                ? Component.translatable(GUI + "network.power.terms", price,
                        withNext(network.subscription(), network.nextSubscription()), clients)
                : Component.translatable(GUI + "network.phone.terms", price, clients, network.antennas());
    }

    /** « 12 », ou « 12 (+3 en attente) ». */
    private static Component clients(TownDeskView.Network network) {
        return network.pending() > 0
                ? Component.translatable(GUI + "network.waiting", network.clients(), network.pending())
                : Component.literal(Integer.toString(network.clients()));
    }

    /** La ligne des prix quand les clients sont montés à côté du nom (le téléphone y garde ses antennes). */
    private static Component prices(TownDeskView.Network network) {
        Component price = withNext(network.price(), network.nextPrice());
        return network.power()
                ? Component.translatable(GUI + "network.power.prices", price,
                        withNext(network.subscription(), network.nextSubscription()))
                : Component.translatable(GUI + "network.phone.prices", price, network.antennas());
    }

    private static Component withNext(long now, long next) {
        Component out = CoinMath.format(now);
        return next < 0L ? out : Component.empty().append(out).append(" -> ").append(CoinMath.format(next));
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
            int y = box.y() + 2 + i * MOVE_H;
            DeskDraw.fitted(g, font, kind(move.kind()), box.x() + 3, y, box.w() - 9, BenchTheme.TEXT);
            DeskDraw.fitted(g, font, Component.literal(out ? "-" : "+").append(CoinMath.format(move.amount())),
                    box.x() + 3, y + 9, box.w() - 9, out ? BenchTheme.TEXT_BAD : BenchTheme.TEXT_OK);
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
        // Le total le plus long (cinq coupures, nombres à plusieurs chiffres) rétrécit sans jamais se couper.
        Component total = Component.translatable("gui.oneforallsurvival.coins.total", CoinMath.format(menu.total()));
        float scale = Math.min(1.0F, (MAIN_W - 2 * PAD) / (float) font.width(total));
        g.pose().pushPose();
        g.pose().translate(PAD, TOTAL_Y + (1.0F - scale) * 4.0F, 0);
        g.pose().scale(scale, scale, 1.0F);
        g.drawString(font, total, 0, 0, BenchTheme.BRASS_LIGHT, false);
        g.pose().popPose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        super.render(g, mx, my, partialTick);
        // Un nom ou un montant coupé se relit en entier au survol.
        if (tab == DeskTab.NETWORKS && networks != null) {
            for (int row = 0; row < networks.entries().size(); row++) {
                DeskLayout.Box line = DeskLayout.network(row).at(leftPos, topPos);
                if (line.contains(mx, my) && my < line.y() + 22) {
                    g.renderComponentTooltip(font,
                            List.of(title(networks.entries().get(row)), terms(networks.entries().get(row))), mx, my);
                }
            }
        }
        if (tab == DeskTab.TAXES && taxes != null && at("list").contains(mx, my) && mx < at("list").x() + 140) {
            int index = scroll + (int) ((my - at("list").y() - 2) / DeskLayout.ROW_H);
            if (index >= 0 && index < taxes.settings().size()) {
                g.renderComponentTooltip(font, settingTooltip(taxes.settings().get(index)), mx, my);
            }
        }
        if (tab == DeskTab.TREASURY && treasury != null && at("moves").contains(mx, my)) {
            int line = (int) ((my - at("moves").y() - 2) / MOVE_H);
            int index = line < at("moves").h() / MOVE_H ? scroll + line : -1;
            if (index >= 0 && index < treasury.moves().size()) {
                g.renderComponentTooltip(font, moveTooltip(treasury.moves().get(index)), mx, my);
            }
        }
    }

    /** Le nom entier du réglage ; pour l'impôt, aussi ce qu'il touche et la part exemptée. */
    private static List<Component> settingTooltip(TownDeskView.Setting setting) {
        if (setting.action() != DeskAction.WEALTH_TAX) {
            return List.of(name(setting));
        }
        return List.of(name(setting), Component.translatable(GUI + "wealth.what"),
                Component.translatable(GUI + "wealth.exempt", CoinMath.format(number(setting.label()))));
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
