package dev.oneforallsurvival.phone.client;

import dev.oneforallsurvival.townhall.app.PhoneTownActionPacket;
import dev.oneforallsurvival.townhall.app.PhoneTownStatePacket;
import dev.oneforallsurvival.townhall.client.DeskConfirms;
import dev.oneforallsurvival.townhall.desk.DeskAction;
import dev.oneforallsurvival.townhall.desk.DeskTab;
import dev.oneforallsurvival.townhall.desk.TownDesk;
import dev.oneforallsurvival.townhall.desk.TownDeskActionPacket;
import dev.oneforallsurvival.townhall.desk.TownDeskView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.LongFunction;
import javax.annotation.Nullable;

/**
 * L'appli Mairie côté client (lot Maire M4), sans écran : l'onglet, la page, le formulaire et la confirmation en cours ;
 * la même pour la page web et pour le repli. Elle ne décide d'aucun droit : le serveur dit s'il faut lire seulement, et
 * rejuge chaque geste. Les confirmations sont celles du bureau ({@link DeskConfirms}), la suppression d'un réseau se
 * fait en deux temps comme là-bas.
 */
final class TownController {

    /** Les textes du bureau, repris tels quels. */
    static final String DESK = "gui.oneforallsurvival.desk.";
    /** Les textes propres à l'appli. */
    static final String APP = "screen.oneforallsurvival.phone.app.mairie.";

    private final IntSupplier session;
    private final Consumer<PhoneTownActionPacket> send;
    private final BiFunction<String, Object[], String> words;
    private final LongFunction<String> coins;
    private final LongFunction<String> when;
    private final IntSupplier reasonMax;

    private DeskTab tab = DeskTab.TREASURY;
    private int page;
    @Nullable private PhoneTownStatePacket state;
    private final List<Runnable> acts = new ArrayList<>();
    @Nullable private Pending form;
    @Nullable private Asked confirm;
    @Nullable private Removal removal;
    private String formError = "";
    private int serial;
    /** Une annonce envoyée, sa réponse attendue : la saisie reste tant que le serveur ne l’a pas publiée. */
    private boolean awaiting;

    private record Pending(String title, List<TownScreen.Field> fields, String submit,
            java.util.function.Function<Map<String, String>, String> submitted) {}

    private record Asked(String title, List<String> lines, String ok, boolean danger, Runnable yes) {}

    private record Removal(TownDeskView.Network network, String reason) {}

    TownController(IntSupplier session, Consumer<PhoneTownActionPacket> send,
            BiFunction<String, Object[], String> words, LongFunction<String> coins, LongFunction<String> when,
            IntSupplier reasonMax) {
        this.session = session;
        this.send = send;
        this.words = words;
        this.coins = coins;
        this.when = when;
        this.reasonMax = reasonMax;
    }

    // --- Ce que l'on fait ---------------------------------------------------------------------------------------

    /** L'appli s'ouvre : on redemande l'onglet, sans rien de l'état d'avant. */
    void open() {
        state = null;
        cancel();
        ask();
    }

    /** L'appli se quitte ou la session change : tout est oublié. */
    void forget() {
        state = null;
        tab = DeskTab.TREASURY;
        page = 0;
        cancel();
        acts.clear();
    }

    /** Redemande l'onglet montré (réseau revenu, grade changé). */
    void ask() {
        send.accept(new PhoneTownActionPacket(session.getAsInt(), TownDeskActionPacket.ask(tab, page, "")));
    }

    void tab(String id) {
        for (DeskTab candidate : DeskTab.values()) {
            if (candidate.onPhone() && candidate.name().equals(id) && (candidate != tab || state == null)) {
                tab = candidate;
                page = 0;
                state = null;
                cancel();
                ask();
                return;
            }
        }
    }

    void turn(int delta) {
        if (state == null || state.desk() == null) {
            return;
        }
        int wanted = Math.max(0, Math.min(state.desk().pages() - 1, page + delta));
        if (wanted != page) {
            page = wanted;
            cancel();
            ask();
        }
    }

    /** Le geste de rang {@code k} du dernier écran bâti. */
    void press(int k) {
        if (k >= 0 && k < acts.size()) {
            acts.get(k).run();
        }
    }

    /** Envoie le formulaire ouvert ; une saisie refusée le garde ouvert et dit pourquoi. */
    void submit(Map<String, String> values) {
        if (form == null || awaiting) {
            return;
        }
        formError = "";
        for (TownScreen.Field field : form.fields()) {
            String value = values.getOrDefault(field.id(), "").strip();
            if (value.isEmpty() || value.length() > field.max()) {
                formError = text(APP + "form.missing", field.label());
                return;
            }
        }
        Pending sent = form;
        String refused = sent.submitted().apply(values);
        if (refused != null) {
            formError = refused;
        } else if (form == sent && !awaiting) {
            form = null;
        }
    }

    void confirm() {
        Asked asked = confirm;
        confirm = null;
        if (asked != null) {
            asked.yes().run();
        }
    }

    void cancel() {
        form = null;
        confirm = null;
        removal = null;
        awaiting = false;
        formError = "";
    }

    void accept(PhoneTownStatePacket next) {
        if (next.session() != session.getAsInt()) {
            return;
        }
        if (next.desk() != null) {
            if (next.desk().tab() != tab) {
                return; // la réponse d'un onglet quitté
            }
            page = next.desk().page();
        }
        state = next;
        if (next.desk() == null) {
            removal = null; // refusé avant le serveur du bureau : rien à confirmer plus tard
        }
        if (awaiting && (next.desk() == null || next.desk().last() != null)) {
            awaiting = false;
            if (next.desk() == null) {
                formError = text(APP + "issue." + lower(next.issue()));
            } else if (next.desk().last() == TownDesk.Result.DONE) {
                form = null;
            } else {
                formError = text(DESK + "result." + lower(next.desk().last()));
            }
        }
        if (removal != null && next.desk() != null && next.desk().last() != null) {
            Removal asked = removal;
            removal = null;
            if (next.desk().last() == TownDesk.Result.DONE) {
                confirmRemoval(asked);
            }
        }
        if (!next.write()) {
            // Un refus passager (réseau, frein) garde la saisie ; le droit perdu la ferme.
            if (next.desk() != null || next.issue() == PhoneTownStatePacket.Issue.NOT_ALLOWED) {
                form = null;
                awaiting = false;
            }
            confirm = null;
        }
        if (next.desk() == null && next.issue() == PhoneTownStatePacket.Issue.NOT_ALLOWED && tab == DeskTab.NETWORKS) {
            tab = DeskTab.TREASURY; // l’onglet n’existe plus pour ce lecteur
            page = 0;
            state = null;
            ask();
        }
    }

    // --- Ce que l'on montre -------------------------------------------------------------------------------------

    TownScreen screen() {
        acts.clear();
        boolean write = state != null && state.write();
        List<TownScreen.Tab> tabs = new ArrayList<>();
        for (DeskTab candidate : DeskTab.values()) {
            if (candidate.onPhone() && (write || candidate != DeskTab.NETWORKS)) {
                tabs.add(new TownScreen.Tab(candidate.name(), text(DESK + "tab." + lower(candidate)),
                        candidate == tab));
            }
        }
        List<String> head = new ArrayList<>();
        List<TownScreen.Item> items = new ArrayList<>();
        List<TownScreen.Act> foot = new ArrayList<>();
        String message = "";
        String status = "";
        boolean bad = false;
        if (state == null) {
            message = text(APP + "wait");
        } else if (state.desk() == null) {
            message = text(APP + "issue." + lower(state.issue()));
            if (state.issue() == PhoneTownStatePacket.Issue.TOO_FAST) {
                foot.add(act(text(APP + "again"), false, this::ask));
            }
        } else {
            TownDesk.Result last = state.desk().last();
            if (last != null) {
                status = text(DESK + "result." + lower(last));
                bad = last != TownDesk.Result.DONE;
            }
            if (!write) {
                head.add(text(APP + "read_only"));
            }
            message = fill(state.desk().view(), write, head, items, foot);
            if (state.desk().pages() > 1) {
                head.add(text(DESK + "page", state.desk().page() + 1, state.desk().pages()));
                foot.add(act(text(DESK + "prev"), false, state.desk().page() > 0, () -> turn(-1)));
                foot.add(act(text(DESK + "next"), false, state.desk().page() < state.desk().pages() - 1,
                        () -> turn(1)));
            }
        }
        TownScreen.Form shownForm = form == null ? null
                : new TownScreen.Form(serial, form.title(), form.fields(), form.submit(), formError);
        TownScreen.Confirm shownConfirm = confirm == null ? null : new TownScreen.Confirm(confirm.title(),
                confirm.lines(), confirm.ok(), text(DESK + "cancel"), confirm.danger());
        return new TownScreen(List.copyOf(tabs), List.copyOf(head), status, bad, message, List.copyOf(items),
                List.copyOf(foot), shownForm, shownConfirm);
    }

    private String fill(TownDeskView view, boolean write, List<String> head, List<TownScreen.Item> items,
            List<TownScreen.Act> foot) {
        if (view instanceof TownDeskView.Treasury treasury) {
            head.add(text(APP + "balance", coins.apply(state.balance())));
            head.add(text(DESK + "owed", coins.apply(treasury.owed())));
            if (!write) {
                return "";
            }
            head.add(text(DESK + "moves"));
            for (TownDeskView.Move move : treasury.moves()) {
                boolean out = move.kind().equals("SPEND") || move.kind().equals("STAFF_TAKE")
                        || move.kind().equals("SALARY_PAID");
                items.add(new TownScreen.Item(
                        text(DESK + "kind." + move.kind().toLowerCase(Locale.ROOT)) + " · " + (out ? "-" : "+")
                                + coins.apply(move.amount()),
                        join(when.apply(move.epochMillis()), move.actor(), move.reason()), List.of()));
            }
            return treasury.moves().isEmpty() ? text(DESK + "moves.none") : "";
        }
        if (view instanceof TownDeskView.Taxes taxes) {
            head.add(text(DESK + "tomorrow"));
            for (TownDeskView.Setting setting : taxes.settings()) {
                items.add(setting(setting, write));
            }
            return "";
        }
        if (view instanceof TownDeskView.Networks networks) {
            head.add(text(networks.capsKey(), coins.apply(networks.priceMax()), networks.priceUnit(),
                    coins.apply(networks.tariffMax())));
            for (TownDeskView.Setting cap : networks.caps()) {
                items.add(setting(cap, write));
            }
            for (TownDeskView.Network network : networks.entries()) {
                items.add(network(networks, network, write));
            }
            return networks.entries().isEmpty() ? text(DESK + "networks.none") : "";
        }
        if (view instanceof TownDeskView.Announcements announcements) {
            if (write) {
                head.add(text(DESK + "left", announcements.left(), announcements.perDay()));
                foot.add(act(text(APP + "announce"), false, announcements.left() > 0,
                        () -> openAnnouncement(announcements)));
            }
            for (TownDeskView.Note note : announcements.notes()) {
                items.add(new TownScreen.Item(note.title(),
                        join(when.apply(note.epochMillis()), note.author()) + "\n" + note.text(), List.of()));
            }
            return announcements.notes().isEmpty() ? text(DESK + "notes.none") : "";
        }
        TownDeskView.Record record = (TownDeskView.Record) view;
        for (String line : record.lines()) {
            items.add(new TownScreen.Item("", line, List.of()));
        }
        return record.lines().isEmpty() ? text(DESK + "record.none") : "";
    }

    private TownScreen.Item setting(TownDeskView.Setting setting, boolean write) {
        String name = name(setting);
        String detail = value(setting.action(), setting.now());
        if (setting.next() >= 0L) {
            detail += " -> " + value(setting.action(), setting.next());
        }
        if (setting.action() == DeskAction.WEALTH_TAX && !setting.label().isEmpty()) {
            detail += "\n" + text(DESK + "wealth.exempt", coins.apply(number(setting.label())));
        }
        List<TownScreen.Act> list = write
                ? List.of(act(text(DESK + "change"), false, () -> openChange(setting))) : List.of();
        return new TownScreen.Item(name, detail, list);
    }

    private TownScreen.Item network(TownDeskView.Networks all, TownDeskView.Network network, boolean write) {
        String price = withNext(network.price(), network.nextPrice());
        String clients = network.pending() > 0
                ? text(DESK + "network.waiting", network.clients(), network.pending())
                : Integer.toString(network.clients());
        String detail = network.power()
                ? text(DESK + "network.power.terms", price,
                        withNext(network.subscription(), network.nextSubscription()), clients)
                : text(DESK + "network.phone.terms", price, clients, network.antennas());
        List<TownScreen.Act> list = new ArrayList<>();
        if (write) {
            list.add(act(text(DESK + "network." + (network.power() ? "price" : "tariff")), false,
                    () -> openTariff(all, network, true)));
            if (network.power()) {
                list.add(act(text(DESK + "network.subscription"), false, () -> openTariff(all, network, false)));
            }
            list.add(act(text(DESK + "network.owner"), false, () -> openOwner(network)));
            list.add(act(text(DESK + "network.remove"), true, () -> openRemoval(network)));
        }
        return new TownScreen.Item(text(DESK + (network.power() ? "network.power" : "network.phone"), network.name(),
                network.founder()), detail, List.copyOf(list));
    }

    // --- Les formulaires ----------------------------------------------------------------------------------------

    private void openForm(String title, List<TownScreen.Field> fields, String submit,
            java.util.function.Function<Map<String, String>, String> submitted) {
        confirm = null;
        removal = null;
        awaiting = false;
        formError = "";
        serial++;
        form = new Pending(title, fields, submit, submitted);
    }

    private TownScreen.Field reasonField() {
        return new TownScreen.Field("reason", text(DESK + "field.reason"), "line", reasonMax.getAsInt());
    }

    private TownScreen.Field numberField(boolean percent, long max) {
        return new TownScreen.Field("value", text(APP + (percent ? "field.percent" : "field.amount"),
                percent ? Long.toString(max) : coins.apply(max)), "number", 12);
    }

    /** La valeur saisie si c'est un entier de 0 à {@code max}, sinon -1. */
    private static long typed(Map<String, String> values, long max) {
        String raw = values.getOrDefault("value", "").strip();
        if (!raw.matches("[0-9]{1,12}")) {
            return -1L;
        }
        long value = Long.parseLong(raw);
        return value > max ? -1L : value;
    }

    private String aboveMax(boolean percent, long max) {
        return text(DESK + "above_max", percent ? text(DESK + "percent", max) : coins.apply(max));
    }

    private void openChange(TownDeskView.Setting setting) {
        boolean percent = percent(setting.action());
        String title = name(setting);
        openForm(title, List.of(numberField(percent, setting.max()), reasonField()), text(DESK + "change"), v -> {
            long wanted = typed(v, setting.max());
            if (wanted < 0L) {
                return aboveMax(percent, setting.max());
            }
            String reason = v.get("reason").strip();
            Runnable act = () -> act(setting.action(), setting.target(), wanted, "", reason);
            if (!DeskConfirms.needed(setting.action(), setting.effective(), wanted)) {
                act.run();
                return null;
            }
            String from = value(setting.action(), setting.effective());
            String to = value(setting.action(), wanted);
            ask(title, List.of(text(DESK + (percent ? "raise" : "cap.lower"), from, to),
                    text(DESK + (percent ? "tomorrow" : "cap.lower.effect")),
                    text(DESK + "reason.said", reason)), false, act);
            return null;
        });
    }

    private void openTariff(TownDeskView.Networks all, TownDeskView.Network network, boolean price) {
        long max = !network.power() ? all.tariffMax() : price ? all.priceMax() : all.subscriptionMax();
        DeskAction action = !network.power() ? DeskAction.OPERATOR_TARIFF
                : price ? DeskAction.SUPPLIER_PRICE : DeskAction.SUPPLIER_SUBSCRIPTION;
        String key = !network.power() ? "tariff" : price ? "price" : "subscription";
        openForm(text(DESK + "network." + key + ".title", network.name()),
                List.of(numberField(false, max), reasonField()), text(DESK + "change"), v -> {
                    long wanted = typed(v, max);
                    if (wanted < 0L) {
                        return aboveMax(false, max);
                    }
                    act(action, network.name(), wanted, "", v.get("reason").strip());
                    return null;
                });
    }

    private void openOwner(TownDeskView.Network network) {
        DeskAction action = network.power() ? DeskAction.SUPPLIER_OWNER : DeskAction.OPERATOR_OWNER;
        String title = text(DESK + "network.owner.title", network.name());
        openForm(title, List.of(new TownScreen.Field("name", text(DESK + "field.player"), "line", 16), reasonField()),
                text(DESK + "change"), v -> {
                    String wanted = v.get("name").strip();
                    String reason = v.get("reason").strip();
                    ask(title, List.of(text(DESK + "owner.change", network.founder(), wanted),
                            text(DESK + "reason.said", reason), text(DESK + "owner.effect")), false,
                            () -> act(action, network.name(), 0L, wanted, reason));
                    return null;
                });
    }

    /** Premier temps : le motif, envoyé au serveur ; la confirmation vient après son accord. */
    private void openRemoval(TownDeskView.Network network) {
        DeskAction action = network.power() ? DeskAction.SUPPLIER_REMOVE_ASK : DeskAction.OPERATOR_REMOVE_ASK;
        openForm(text(DESK + "network.remove.title", network.name()), List.of(reasonField()),
                text(DESK + "network.remove"), v -> {
                    String reason = v.get("reason").strip();
                    act(action, network.name(), 0L, "", reason);
                    removal = new Removal(network, reason);
                    return null;
                });
    }

    private void confirmRemoval(Removal asked) {
        TownDeskView.Network network = asked.network();
        DeskAction action = network.power() ? DeskAction.SUPPLIER_REMOVE_CONFIRM
                : DeskAction.OPERATOR_REMOVE_CONFIRM;
        String what = network.power()
                ? text(DESK + "remove.power", network.clients(), network.pending(), coins.apply(network.till()))
                : text(DESK + "remove.phone", network.clients(), network.pending(), network.antennas(),
                        coins.apply(network.till()));
        ask(text(DESK + "network.remove.title", network.name()),
                List.of(what, text(DESK + "reason.said", asked.reason()), text(DESK + "remove.delay")), true,
                () -> act(action, network.name(), 0L, "", asked.reason()));
    }

    private void openAnnouncement(TownDeskView.Announcements view) {
        openForm(text(APP + "announce"), List.of(
                new TownScreen.Field("title", text(DESK + "title"), "line", view.titleMax()),
                new TownScreen.Field("text", text(DESK + "text"), "area", view.textMax())), text(DESK + "publish"),
                v -> {
                    awaiting = true;
                    act(DeskAction.ANNOUNCE, v.get("title").strip(), 0L, v.get("text").strip(), "");
                    return null;
                });
    }

    // --- Outils -------------------------------------------------------------------------------------------------

    private void act(DeskAction action, String target, long value, String text, String reason) {
        send.accept(new PhoneTownActionPacket(session.getAsInt(),
                new TownDeskActionPacket(tab.ordinal(), page, action, target, value, text, reason)));
    }

    private void ask(String title, List<String> lines, boolean danger, Runnable yes) {
        form = null;
        confirm = new Asked(title, lines, text(DESK + "confirm"), danger, yes);
    }

    private TownScreen.Act act(String label, boolean danger, Runnable run) {
        return act(label, danger, true, run);
    }

    private TownScreen.Act act(String label, boolean danger, boolean active, Runnable run) {
        acts.add(active ? run : () -> {});
        return new TownScreen.Act(acts.size() - 1, label, danger, active);
    }

    private static boolean percent(DeskAction action) {
        return action == DeskAction.SALES_TAX || action == DeskAction.POWER_TAX || action == DeskAction.PHONE_TAX
                || action == DeskAction.WEALTH_TAX;
    }

    private String value(DeskAction action, long value) {
        return percent(action) ? text(DESK + "percent", value) : coins.apply(value);
    }

    private String name(TownDeskView.Setting setting) {
        if (setting.action() == DeskAction.FINE) {
            return text(DESK + "setting.fine", setting.label());
        }
        String key = DESK + "setting." + lower(setting.action());
        return setting.action() == DeskAction.POWER_CAP ? text(key, setting.label()) : text(key);
    }

    private String withNext(long now, long next) {
        return next < 0L ? coins.apply(now) : coins.apply(now) + " -> " + coins.apply(next);
    }

    private static long number(String text) {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static String join(String... parts) {
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            if (part != null && !part.isEmpty()) {
                out.append(out.length() == 0 ? "" : " · ").append(part);
            }
        }
        return out.toString();
    }

    private static String lower(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    private String text(String key, Object... args) {
        return words.apply(key, args);
    }
}
