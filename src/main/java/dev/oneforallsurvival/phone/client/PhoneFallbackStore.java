package dev.oneforallsurvival.phone.client;

import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.GOLD;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.RED;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.SOFT;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.WHITE;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.centered;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.row;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.text;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.title;

import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Block;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Btn;
import dev.oneforallsurvival.phone.store.PhoneStoreActionPacket;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket;
import dev.oneforallsurvival.phone.store.StoreApp;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongFunction;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;

/**
 * L'App Store au repli (lot T5, tâche 13), comme la page : le catalogue publié par l'équipe, les prix en coupures,
 * « Obtenir », « Installer » (gratuit), « Ouvrir », « Désinstaller » avec confirmation ; une appli installée retirée de
 * la vente reste montrée. Un achat à la fois : un second toucher ne part pas. Le serveur juge prix, pièces et réseau.
 */
public final class PhoneFallbackStore extends PhoneFallbackApp {

    /** La durée montrée d'un téléchargement, comme la barre de la page ; rien d'autre n'en dépend. */
    static final long BAR_MS = 1000L;
    private static final Set<String> OWN = Set.of();

    /** Une ligne du magasin ; {@code retired} : installée mais plus au catalogue. */
    record Item(StoreApp app, long price, boolean installed, boolean owned, boolean retired) {}

    /** Un achat ou une désinstallation en route. */
    private static final class Busy {
        final StoreApp app;
        final boolean buy;
        final long since;
        boolean answered;
        boolean finished;

        Busy(StoreApp app, boolean buy, long since) {
            this.app = app;
            this.buy = buy;
            this.since = since;
        }
    }

    private final Consumer<PhoneStoreActionPacket> send;
    private final LongFunction<String> coins;
    private List<PhoneStoreStatePacket.App> catalogue = List.of();
    private boolean loaded;
    private boolean off;
    @Nullable private Component error;
    @Nullable private Busy busy;

    PhoneFallbackStore(Host host, Consumer<PhoneStoreActionPacket> send, LongFunction<String> coins) {
        super(host);
        this.send = send;
        this.coins = coins;
    }

    @Override
    void enter() {
        error = null;
        host.top();
        ask();
    }

    @Override
    void leave() {
        super.leave();
        busy = null;
    }

    @Override
    void reach() {
        ask();
    }

    private void ask() {
        send.accept(PhoneStoreActionPacket.catalogue(host.session()));
        expect("catalogue", WAIT_MS, () -> {
            if (busy != null && busy.finished) {
                busy = null;
            }
            error = tr("silent");
        });
    }

    /**
     * Ce que le magasin montre : le catalogue, puis les applis installées qu'il ne liste pas (on peut les ôter). Sans
     * catalogue frais (pas de réseau, silence du serveur, pas encore reçu), ce qui est installé vient de l'état du
     * téléphone, et rien n'est dit retiré de la vente.
     */
    List<Item> items() {
        boolean fresh = loaded && !off && error == null;
        List<Item> out = new ArrayList<>();
        for (PhoneStoreStatePacket.App a : catalogue) {
            boolean installed = fresh ? a.installed() : host.installed().contains(a.app().id());
            out.add(new Item(a.app(), a.price(), installed, a.owned() || a.installed(), false));
        }
        for (StoreApp app : StoreApp.values()) {
            if (host.installed().contains(app.id()) && out.stream().noneMatch(i -> i.app() == app)) {
                // Celle du maire, jamais mise en vente, n’est pas « retirée ».
                out.add(new Item(app, 0L, true, true, fresh && !(app == StoreApp.MAIRIE && host.mayorApp())));
            }
        }
        return out;
    }

    /** Le nom de page de l'appli ({@code ads}, {@code map}, {@code notes}). */
    static String page(StoreApp app) {
        return app.name().toLowerCase(Locale.ROOT);
    }

    static Component name(StoreApp app) {
        return Component.translatable(app.langKey());
    }

    private void buy(Item item) {
        if (busy != null || item.installed()) {
            return; // un achat est en route : le second toucher ne part pas
        }
        start(item.app(), true, PhoneStoreActionPacket.buy(host.session(), item.app().id(), item.price()));
    }

    private void remove(StoreApp app) {
        if (busy != null) {
            return;
        }
        ask(tr("store.remove_title", name(app)), tr("store.remove_text"), new Choice(tr("cancel"), null),
                new Choice(tr("store.remove"), () -> {
                    if (busy == null) {
                        start(app, false, PhoneStoreActionPacket.uninstall(host.session(), app.id()));
                    }
                }));
    }

    private void start(StoreApp app, boolean buying, PhoneStoreActionPacket packet) {
        busy = new Busy(app, buying, host.millis());
        error = null;
        send.accept(packet);
        expect("catalogue", WAIT_MS, () -> {
            busy = null;
            toast(tr("silent"));
            ask();
        });
    }

    /** Un état du serveur : le catalogue, ou l'issue d'un achat ou d'une désinstallation. */
    void accept(PhoneStoreStatePacket.Body body) {
        if (body instanceof PhoneStoreStatePacket.Catalogue c) {
            done("catalogue");
            loaded = true;
            off = c.issue() == PhoneStoreStatePacket.Issue.NO_NETWORK;
            error = c.issue() == PhoneStoreStatePacket.Issue.OK || off ? null : refusal("store", OWN, c.issue());
            if (c.issue() == PhoneStoreStatePacket.Issue.OK) {
                catalogue = c.apps(); // hors réseau, la dernière liste reste, grisée
            }
            if (busy != null && busy.finished) {
                busy = null;
            }
            host.changed();
        } else if (body instanceof PhoneStoreStatePacket.Outcome o) {
            outcome(o);
            host.changed();
        }
    }

    private void outcome(PhoneStoreStatePacket.Outcome o) {
        Busy b = busy;
        if (b == null || b.answered || !b.app.id().equals(o.app())) {
            return;
        }
        b.answered = true;
        done("catalogue");
        if (o.issue() == PhoneStoreStatePacket.Issue.OK || o.issue() == PhoneStoreStatePacket.Issue.ALREADY) {
            // Le téléchargement finit sa seconde, puis le serveur redit ce qui est installé.
            long rest = b.buy ? Math.max(0L, BAR_MS - (host.millis() - b.since)) : 0L;
            expect("bar", rest, () -> {
                b.finished = true;
                ask();
            });
            return;
        }
        busy = null;
        if (o.issue() == PhoneStoreStatePacket.Issue.NO_NETWORK) {
            off = true;
        }
        alert(tr(b.buy ? "store.buy_failed" : "store.remove_failed"), refusal("store", OWN, o.issue()));
        if (o.issue() == PhoneStoreStatePacket.Issue.PRICE_CHANGED
                || o.issue() == PhoneStoreStatePacket.Issue.UNKNOWN) {
            ask();
        }
    }

    @Override
    PhoneFallbackSheet page() {
        List<Block> head = new ArrayList<>();
        head.add(title(tr("store.title")));
        if (off) {
            head.add(centered(tr("issue.no_network"), RED));
        }
        List<Block> body = new ArrayList<>();
        if (error != null) {
            body.add(centered(error, RED));
        }
        if (!loaded && error == null) {
            body.add(centered(tr("loading"), SOFT));
        }
        List<Item> items = items();
        if (loaded && !off && error == null && items.isEmpty()) {
            body.add(centered(tr("store.empty"), SOFT));
        }
        for (Item item : items) {
            StoreApp app = item.app();
            String id = page(app);
            body.add(text(name(app), WHITE));
            body.add(text(tr("store.desc." + app.id()), SOFT));
            body.add(text(item.retired() ? tr("store.retired") : item.installed() ? tr("store.installed")
                    : item.owned() ? tr("store.owned") : item.price() == 0L ? tr("store.free")
                    : Component.literal(coins.apply(item.price())), GOLD));
            boolean running = busy != null && busy.app == app;
            if (running && busy.buy) {
                // La place reste : un second toucher ne fait rien.
                body.add(row(Btn.of("store-get-" + id, tr("store.downloading"), () -> {}).active(false)));
            } else if (item.installed()) {
                body.add(row(Btn.of("store-open-" + id, tr("store.open"), () -> host.open(id))));
                if (app == StoreApp.MAIRIE && host.mayorApp()) {
                    body.add(centered(tr("store.grade"), SOFT)); // posée d'office : elle ne s'ôte pas
                } else {
                    body.add(row(Btn.of("store-del-" + id, tr("store.remove"), () -> remove(app)).active(!running)));
                }
            } else {
                body.add(row(Btn.of("store-get-" + id, tr(item.owned() ? "store.install" : "store.get"),
                        () -> buy(item)).active(!off)));
            }
        }
        body.add(centered(tr("store.note"), SOFT));
        return new PhoneFallbackSheet(head, body, List.of(List.of(Btn.of("store-close", tr("home"), host::home))));
    }
}
