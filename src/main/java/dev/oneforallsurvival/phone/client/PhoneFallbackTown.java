package dev.oneforallsurvival.phone.client;

import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.RED;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.SOFT;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.WHITE;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.centered;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.row;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.text;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.title;

import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Block;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Btn;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Field;
import dev.oneforallsurvival.townhall.app.PhoneTownActionPacket;
import dev.oneforallsurvival.townhall.app.PhoneTownStatePacket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.LongFunction;
import net.minecraft.network.chat.Component;

/**
 * L'appli Mairie du repli (lot Maire M4) : les mêmes onglets, gestes, formulaires et confirmations que la page, tous
 * dits par {@link TownController} ; ce fichier ne fait que les poser dans une feuille.
 */
final class PhoneFallbackTown extends PhoneFallbackApp {

    /** Vert d'un geste fait. */
    private static final int GREEN = 0xFF7EE08A;
    /** Gestes côte à côte au plus : au-delà, ils passent à la ligne. */
    private static final int PER_ROW = 2;

    private final TownController town;
    private final Map<String, String> typed = new HashMap<>();
    private int serial;

    PhoneFallbackTown(Host host, Consumer<PhoneTownActionPacket> send, BiFunction<String, Object[], String> words,
            LongFunction<String> coins, IntSupplier reasonMax) {
        super(host);
        this.town = new TownController(host::session, send, words, coins,
                millis -> TownTimes.when(millis, host.zoneOffsetSeconds()), reasonMax);
    }

    @Override
    void enter() {
        town.open();
    }

    @Override
    void leave() {
        super.leave();
        town.cancel();
    }

    @Override
    void reach() {
        town.ask();
    }

    void accept(PhoneTownStatePacket state) {
        town.accept(state);
        host.changed();
    }

    @Override
    PhoneFallbackSheet page() {
        TownScreen screen = town.screen();
        if (screen.confirm() != null) {
            return confirm(screen.confirm());
        }
        if (screen.form() != null) {
            return form(screen.form());
        }
        List<Block> head = new ArrayList<>();
        head.add(title(tr("mairie.title")));
        List<Btn> tabs = new ArrayList<>();
        for (TownScreen.Tab tab : screen.tabs()) {
            tabs.add(Btn.of("tw-tab-" + tab.id().toLowerCase(Locale.ROOT), Component.literal(tab.label()), () -> {
                town.tab(tab.id());
                host.top();
            }).lit(tab.on()));
        }
        // Deux par ligne : à trois, les libellés sont coupés aux petites tailles d’écran (vu au banc).
        for (int i = 0; i < tabs.size(); i += 2) {
            head.add(new PhoneFallbackSheet.Buttons(List.copyOf(tabs.subList(i, Math.min(i + 2, tabs.size())))));
        }

        List<Block> body = new ArrayList<>();
        if (!screen.status().isEmpty()) {
            body.add(centered(Component.literal(screen.status()), screen.statusBad() ? RED : GREEN));
        }
        for (String line : screen.head()) {
            body.add(text(Component.literal(line), SOFT));
        }
        if (!screen.message().isEmpty()) {
            body.add(centered(Component.literal(screen.message()), SOFT));
        }
        for (TownScreen.Item item : screen.items()) {
            if (!item.title().isEmpty()) {
                body.add(text(Component.literal(item.title()), WHITE));
            }
            if (!item.detail().isEmpty()) {
                body.add(text(Component.literal(item.detail()), SOFT));
            }
            rows(body, item.acts());
        }
        rows(body, screen.foot());
        return new PhoneFallbackSheet(head, body,
                List.of(List.of(Btn.of("tw-close", tr("home"), host::home))));
    }

    private void rows(List<Block> out, List<TownScreen.Act> acts) {
        List<Btn> line = new ArrayList<>();
        for (TownScreen.Act act : acts) {
            line.add(Btn.of("tw-act-" + act.k(), Component.literal(act.label()), () -> {
                town.press(act.k());
                host.top();
            }).active(act.active()));
            if (line.size() == PER_ROW) {
                out.add(row(line.toArray(Btn[]::new)));
                line.clear();
            }
        }
        if (!line.isEmpty()) {
            out.add(row(line.toArray(Btn[]::new)));
        }
    }

    private PhoneFallbackSheet form(TownScreen.Form form) {
        if (serial != form.serial()) {
            serial = form.serial();
            typed.clear();
        }
        List<Block> body = new ArrayList<>();
        boolean first = true;
        for (TownScreen.Field field : form.fields()) {
            Component label = Component.literal(field.label());
            body.add(text(label, SOFT));
            body.add(new Field("tw-f-" + field.id(), typed.getOrDefault(field.id(), ""), field.max(), label,
                    field.kind().equals("area"), first, value -> typed.put(field.id(), value)));
            first = false;
        }
        if (!form.error().isEmpty()) {
            body.add(centered(Component.literal(form.error()), RED));
        }
        return new PhoneFallbackSheet(List.of(title(Component.literal(form.title()))), body, List.of(
                List.of(Btn.of("tw-submit", Component.literal(form.submit()), () -> {
                    town.submit(typed);
                    host.top();
                })),
                List.of(Btn.of("tw-cancel", tr("mairie.cancel"), () -> {
                    town.cancel();
                    host.top();
                }))));
    }

    private PhoneFallbackSheet confirm(TownScreen.Confirm confirm) {
        List<Block> body = new ArrayList<>();
        for (String line : confirm.lines()) {
            body.add(centered(Component.literal(line), SOFT));
        }
        return new PhoneFallbackSheet(List.of(title(Component.literal(confirm.title()))), body, List.of(
                List.of(Btn.of("tw-ok", Component.literal(confirm.ok()), () -> {
                    town.confirm();
                    host.top();
                })),
                List.of(Btn.of("tw-no", Component.literal(confirm.cancel()), () -> {
                    town.cancel();
                    host.top();
                }))));
    }
}
