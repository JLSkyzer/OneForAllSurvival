package dev.oneforallsurvival.phone.client;

import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.GOLD;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.RED;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.SOFT;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.WHITE;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.centered;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.row;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.text;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.title;

import dev.oneforallsurvival.phone.apps.AdsBook;
import dev.oneforallsurvival.phone.apps.AdsService;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Block;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Btn;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Field;
import dev.oneforallsurvival.phone.net.SimNumbers;
import dev.oneforallsurvival.phone.store.PhoneStoreActionPacket;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;

/**
 * Les Annonces au repli (lot T5, tâche 13), comme la page : « Toutes » et « Les miennes », « Annonces précédentes », le
 * formulaire (titre, prix libre facultatif, texte, numéro joint au choix), « Contacter » vers Messages, « Retirer » avec
 * confirmation. D'un auteur, rien que son nom ; le numéro n'arrive qu'à « Contacter » et ne reste pas ici.
 */
public final class PhoneFallbackAds extends PhoneFallbackApp {

    private static final Set<String> OWN = Set.of("invalid", "not_found", "no_number", "too_fast", "limit",
            "server_full");
    /** Les annonces gardées à l'écran au plus, comme la page. */
    static final int MAX_SHOWN = 500;

    /** Un geste qui attend sa réponse. */
    private record Busy(PhoneStoreActionPacket.Action action, @Nullable UUID ad) {}

    private final Consumer<PhoneStoreActionPacket> send;
    private final IntSupplier perPlayer;
    private final IntSupplier keepDays;
    private boolean mine;
    private List<PhoneStoreStatePacket.Ad> ads = List.of();
    private boolean loaded;
    private boolean off;
    private boolean more;
    @Nullable private Component error;
    private boolean writing;
    private String titleTyped = "";
    private String priceTyped = "";
    private String textTyped = "";
    private boolean withNumber;
    @Nullable private Busy busy;

    PhoneFallbackAds(Host host, Consumer<PhoneStoreActionPacket> send, IntSupplier perPlayer, IntSupplier keepDays) {
        super(host);
        this.send = send;
        this.perPlayer = perPlayer;
        this.keepDays = keepDays;
    }

    @Override
    void enter() {
        error = null;
        off = false;
        if (!writing) {
            host.top();
            askList(null);
        }
    }

    @Override
    void leave() {
        super.leave();
        busy = null;
    }

    @Override
    void reach() {
        if (!writing) {
            off = false;
            askList(null);
        }
    }

    private void askList(@Nullable UUID after) {
        send.accept(PhoneStoreActionPacket.adsList(host.session(), mine, after));
        expect("list", WAIT_MS, () -> error = tr("silent"));
    }

    private void tab(boolean own) {
        if (mine != own) {
            mine = own;
            ads = List.of();
            loaded = false;
            more = false;
        }
        error = null;
        host.top();
        askList(null);
    }

    private void newAd() {
        done("list");
        writing = true;
        error = null;
        host.top();
    }

    private void closeForm() {
        writing = false;
        titleTyped = "";
        priceTyped = "";
        textTyped = "";
        withNumber = false;
        host.top();
        askList(null);
    }

    private void cancel() {
        if (busy != null) {
            return;
        }
        if (field(titleTyped).isEmpty() && field(priceTyped).isEmpty() && field(textTyped).isEmpty()) {
            closeForm();
            return;
        }
        ask(tr("abandon_title"), tr("ads.abandon_text"), new Choice(tr("continue"), null),
                new Choice(tr("abandon"), this::closeForm));
    }

    private static String field(String raw) {
        return PhoneFallbackNotes.clean(raw).strip();
    }

    private void publish() {
        if (busy != null) {
            return;
        }
        if (field(titleTyped).isEmpty()) {
            toast(tr("ads.need_title"));
            return;
        }
        start(new Busy(PhoneStoreActionPacket.Action.ADS_POST, null), PhoneStoreActionPacket.adsPost(host.session(),
                field(titleTyped), field(textTyped), field(priceTyped), withNumber));
    }

    /** Un seul geste à la fois ; le silence du serveur finit par se dire. */
    private void start(Busy next, PhoneStoreActionPacket packet) {
        busy = next;
        send.accept(packet);
        expect("wait", WAIT_MS, () -> {
            busy = null;
            toast(tr("silent"));
        });
    }

    private void remove(UUID ad) {
        if (busy != null) {
            return;
        }
        ask(tr("ads.remove_title"), tr("ads.remove_text"), new Choice(tr("cancel"), null),
                new Choice(tr("ads.remove"), () -> {
                    if (busy == null) {
                        start(new Busy(PhoneStoreActionPacket.Action.ADS_DELETE, ad),
                                PhoneStoreActionPacket.adsDelete(host.session(), ad));
                    }
                }));
    }

    private void contact(UUID ad) {
        if (busy == null) {
            start(new Busy(PhoneStoreActionPacket.Action.ADS_CONTACT, ad),
                    PhoneStoreActionPacket.adsContact(host.session(), ad));
        }
    }

    private Component refused(PhoneStoreStatePacket.Issue issue) {
        return refusal("ads", OWN, issue, perPlayer.getAsInt());
    }

    private void failed(String title, PhoneStoreStatePacket.Issue issue) {
        if (issue == PhoneStoreStatePacket.Issue.NO_NETWORK) {
            off = true;
        }
        alert(tr(title), refused(issue));
        if (issue == PhoneStoreStatePacket.Issue.NOT_FOUND && !writing) {
            askList(null);
        }
    }

    /** Un état du serveur : une page d'annonces, l'issue d'une écriture, un numéro. */
    void accept(PhoneStoreStatePacket.Body body) {
        if (body instanceof PhoneStoreStatePacket.Ads a) {
            if (!page(a)) {
                return;
            }
        } else if (body instanceof PhoneStoreStatePacket.Outcome o) {
            if (busy == null || busy.action() != o.action()) {
                return;
            }
            boolean posting = o.action() == PhoneStoreActionPacket.Action.ADS_POST;
            done("wait");
            busy = null;
            if (o.issue() != PhoneStoreStatePacket.Issue.OK) {
                failed(posting ? "ads.post_failed" : "ads.remove_failed", o.issue());
            } else if (posting) {
                closeForm();
                toast(tr("ads.posted"));
            } else {
                askList(null);
                toast(tr("ads.removed"));
            }
        } else if (body instanceof PhoneStoreStatePacket.Contact c) {
            if (busy == null || busy.action() != PhoneStoreActionPacket.Action.ADS_CONTACT
                    || !Objects.equals(busy.ad(), c.ad())) {
                return;
            }
            done("wait");
            busy = null;
            String number = SimNumbers.parse(c.number()).orElse(null);
            if (c.issue() != PhoneStoreStatePacket.Issue.OK || number == null) {
                failed("ads.contact_failed", c.issue() == PhoneStoreStatePacket.Issue.OK
                        ? PhoneStoreStatePacket.Issue.NO_NUMBER : c.issue());
            } else {
                host.write(number);
                return;
            }
        } else {
            return;
        }
        host.changed();
    }

    private boolean page(PhoneStoreStatePacket.Ads a) {
        if (a.mineOnly() != mine) {
            return false; // la réponse d'un onglet quitté
        }
        done("list");
        loaded = true;
        off = a.issue() == PhoneStoreStatePacket.Issue.NO_NETWORK;
        error = a.issue() == PhoneStoreStatePacket.Issue.OK || off ? null : refused(a.issue());
        if (a.issue() == PhoneStoreStatePacket.Issue.OK) {
            if (a.after() == null) {
                ads = a.ads();
            } else if (!ads.isEmpty() && ads.get(ads.size() - 1).id().equals(a.after())) {
                List<PhoneStoreStatePacket.Ad> all = new ArrayList<>(ads);
                all.addAll(a.ads());
                ads = List.copyOf(all.subList(0, Math.min(MAX_SHOWN, all.size())));
            } else {
                return false;
            }
            more = a.ads().size() >= AdsService.PAGE_MAX && ads.size() < MAX_SHOWN;
        }
        return true;
    }

    @Override
    PhoneFallbackSheet page() {
        return writing ? form() : board();
    }

    private PhoneFallbackSheet board() {
        List<Block> head = new ArrayList<>();
        head.add(title(tr("ads.title")));
        // Un onglet par rang : à 320 x 240, « Les miennes » ne tient pas sur une moitié.
        head.add(row(Btn.of("ad-tab-all", tr("ads.all"), () -> tab(false)).lit(!mine)));
        head.add(row(Btn.of("ad-tab-mine", tr("ads.mine"), () -> tab(true)).lit(mine)));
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
        int i = 0;
        for (PhoneStoreStatePacket.Ad ad : ads) {
            i++;
            body.add(text(Component.literal(ad.title()), WHITE));
            if (!ad.price().isEmpty()) {
                body.add(text(Component.literal(ad.price()), GOLD));
            }
            if (!ad.text().isEmpty()) {
                body.add(text(Component.literal(ad.text()), WHITE));
            }
            Component who = ad.mine() ? tr("ads.you") : Component.literal(ad.author());
            body.add(text(Component.empty().append(who).append(" · " + when(ad.at())), SOFT));
            UUID id = ad.id();
            if (ad.mine()) {
                body.add(row(Btn.of("ad-del-" + i, tr("ads.remove"), () -> remove(id)).active(busy == null)));
            } else if (ad.hasNumber()) {
                body.add(row(Btn.of("ad-contact-" + i, tr("ads.contact"), () -> contact(id)).active(busy == null)));
            }
        }
        if (loaded && !off && error == null && ads.isEmpty()) {
            body.add(centered(tr("ads.none"), SOFT));
        }
        if (more && !off) {
            UUID last = ads.get(ads.size() - 1).id();
            body.add(row(Btn.of("ad-more", tr("ads.more"), () -> askList(last))));
        }
        body.add(centered(tr("ads.note", keepDays.getAsInt(), perPlayer.getAsInt()), SOFT));
        return new PhoneFallbackSheet(head, body, List.of(List.of(Btn.of("ad-close", tr("home"), host::home),
                Btn.of("ad-add", tr("new_one"), this::newAd).active(!off))));
    }

    private PhoneFallbackSheet form() {
        List<Block> body = new ArrayList<>();
        body.add(text(tr("ads.field_title"), SOFT));
        body.add(new Field("ad-title", titleTyped, AdsBook.MAX_TITLE, tr("ads.field_title"), false, false,
                v -> titleTyped = v));
        body.add(text(tr("ads.field_price"), SOFT));
        body.add(new Field("ad-price", priceTyped, AdsBook.MAX_PRICE, tr("ads.field_price"), false, false,
                v -> priceTyped = v));
        body.add(text(tr("ads.field_text"), SOFT));
        body.add(new Field("ad-text", textTyped, AdsBook.MAX_TEXT, tr("ads.field_text"), true, false,
                v -> textTyped = v));
        body.add(text(tr("ads.with_number"), SOFT));
        body.add(row(Btn.of("ad-number", tr(withNumber ? "yes" : "no"), () -> withNumber = !withNumber)
                .lit(withNumber)));
        return new PhoneFallbackSheet(List.of(title(tr("ads.new_title"))), body, List.of(List.of(
                Btn.of("ad-cancel", tr("cancel"), this::cancel),
                Btn.of("ad-post", tr("publish"), this::publish).active(busy == null))));
    }
}
