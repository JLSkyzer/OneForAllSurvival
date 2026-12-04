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
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Field;
import dev.oneforallsurvival.phone.shadow.PhoneShadowActionPacket;
import dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket;
import dev.oneforallsurvival.phone.shadow.ShadowService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;

/**
 * Ombre au repli (lot T5, tâche 13), comme la page : choix du pseudo, canaux rejoints par leur nom (pastille sur ceux qui
 * ont du neuf), fil d'un canal (le plus récent en bas), envoi, départ confirmé, canal fermé par l'équipe.
 *
 * <p>Anonymat : d'un auteur, l'écran ne sait et ne montre que son pseudo. Aucun identifiant ne paraît dans un libellé ni
 * au nom d'un bouton, et rien d'ici ne s'écrit dans un journal. Le serveur fait foi : ni pseudo, ni nom de canal, ni
 * message, ni réseau n'est jugé ici. Fil principal du client seulement.
 */
public final class PhoneFallbackShadow extends PhoneFallbackApp {

    static final int MAX_LINES = 500;
    static final int PSEUDO_MAX = 16;
    static final int CHANNEL_MAX = 32;
    private static final Set<String> OWN = Set.of("unavailable", "invalid", "already_set", "server_full", "too_fast",
            "too_many", "empty", "too_long", "not_member", "no_network", "no_pseudo", "no_session", "locked",
            "no_battery", "banned");

    enum View { WAIT, FIRST, HOME, CHANNEL }

    private final Consumer<PhoneShadowActionPacket> send;
    private final IntSupplier maxText;
    private final IntSupplier keepHours;

    private View view = View.WAIT;
    private String pseudo = "";
    private final List<PhoneShadowStatePacket.Entry> channels = new ArrayList<>();
    private String name = "";
    private String key = "";
    private final List<PhoneShadowStatePacket.Line> lines = new ArrayList<>();
    private boolean loaded;
    private boolean more;
    private boolean off;
    private boolean silent;
    private boolean busy;
    private String wantedPseudo = "";
    private String wantedChannel = "";
    private String message = "";
    @Nullable private Component pseudoError;
    @Nullable private Component joinError;

    PhoneFallbackShadow(Host host, Consumer<PhoneShadowActionPacket> send, IntSupplier maxText, IntSupplier keepHours) {
        super(host);
        this.send = send;
        this.maxText = maxText;
        this.keepHours = keepHours;
    }

    View view() {
        return view;
    }

    // --- Ouverture ----------------------------------------------------------------------------------------------

    @Override
    void enter() {
        view = View.WAIT;
        forgetChannel();
        off = false;
        host.top();
        askHome();
    }

    @Override
    void leave() {
        super.leave();
        busy = false;
        view = View.WAIT;
        forgetChannel();
    }

    @Override
    void reach() {
        if (view == View.CHANNEL) {
            askChannel(null);
        } else {
            askHome();
        }
    }

    private void forgetChannel() {
        name = "";
        key = "";
        lines.clear();
        loaded = false;
        more = false;
    }

    private void askHome() {
        silent = false;
        send.accept(PhoneShadowActionPacket.home(host.session()));
        expect("answer", WAIT_MS, () -> silent = true);
    }

    private void askChannel(@Nullable UUID before) {
        silent = false;
        send.accept(PhoneShadowActionPacket.open(host.session(), name, before));
        expect("answer", WAIT_MS, () -> silent = true);
    }

    private void showHome() {
        forgetChannel();
        off = false;
        silent = false;
        view = pseudo.isEmpty() ? View.FIRST : View.HOME;
        host.top();
    }

    private void openChannel(String channel, String channelKey) {
        forgetChannel();
        name = channel;
        key = channelKey;
        off = false;
        view = View.CHANNEL;
        message = "";
        host.top();
        askChannel(null);
    }

    // --- Réponses du serveur ------------------------------------------------------------------------------------

    void accept(PhoneShadowStatePacket.Body body) {
        if (body instanceof PhoneShadowStatePacket.Home h) {
            home(h);
        } else if (body instanceof PhoneShadowStatePacket.Channel c) {
            channel(c);
        } else if (body instanceof PhoneShadowStatePacket.Outcome o) {
            outcome(o);
        } else if (body instanceof PhoneShadowStatePacket.New n) {
            if (view == View.CHANNEL && n.key().equals(key)) {
                askChannel(null); // le message arrive sous les yeux : montré, donc lu
            } else {
                mark(n.key(), true);
            }
        } else if (body instanceof PhoneShadowStatePacket.Removed r) {
            if (view == View.CHANNEL && r.key().equals(key)) {
                lines.removeIf(l -> l.id().equals(r.message()));
            }
        } else if (body instanceof PhoneShadowStatePacket.Closed c) {
            channels.removeIf(e -> e.key().equals(c.key()));
            if (view == View.CHANNEL && c.key().equals(key)) {
                toast(tr("shadow.closed"));
                showHome();
            }
        }
        host.changed();
    }

    private void home(PhoneShadowStatePacket.Home h) {
        if (view != View.CHANNEL) {
            done("answer");
            silent = false;
        }
        if (h.issue() != PhoneShadowStatePacket.Issue.OK) {
            if (h.issue() == PhoneShadowStatePacket.Issue.NO_NETWORK) {
                off = true;
            } else {
                toast(refused(h.issue()));
            }
            return;
        }
        pseudo = h.pseudo();
        channels.clear();
        channels.addAll(h.channels());
        if (view != View.CHANNEL) {
            off = false;
            view = pseudo.isEmpty() ? View.FIRST : View.HOME;
        }
    }

    private void channel(PhoneShadowStatePacket.Channel c) {
        if (view != View.CHANNEL) {
            return; // la réponse d'un canal quitté
        }
        if (c.issue() != PhoneShadowStatePacket.Issue.OK) {
            done("answer");
            silent = false;
            loaded = true;
            if (c.issue() == PhoneShadowStatePacket.Issue.NO_NETWORK) {
                off = true; // les derniers messages reçus restent, grisés
            } else {
                toast(refused(c.issue()));
                if (c.issue() == PhoneShadowStatePacket.Issue.NOT_MEMBER) {
                    showHome();
                    askHome();
                }
            }
            return;
        }
        if (!c.key().equals(key)) {
            return;
        }
        done("answer");
        silent = false;
        if (!c.name().isEmpty()) {
            name = c.name();
        }
        boolean follow = !loaded || host.atBottom();
        boolean full = c.messages().size() >= ShadowService.PAGE_MAX;
        if (c.before() != null) {
            List<PhoneShadowStatePacket.Line> older = c.messages().stream()
                    .filter(l -> lines.stream().noneMatch(k -> k.id().equals(l.id()))).toList();
            host.keepFromEnd(); // ce qu'on lisait ne bouge pas, comme à la page
            lines.addAll(0, older);
            more = full && lines.size() < MAX_LINES;
        } else {
            lines.clear();
            lines.addAll(c.messages());
            more = full;
            if (follow) {
                host.bottom();
            }
        }
        loaded = true;
        off = false;
        mark(key, false);
    }

    private void outcome(PhoneShadowStatePacket.Outcome o) {
        busy = false;
        done("gesture");
        PhoneShadowStatePacket.Issue issue = o.issue();
        boolean ok = issue == PhoneShadowStatePacket.Issue.OK;
        switch (o.action()) {
            case PSEUDO -> {
                if (ok) {
                    wantedPseudo = "";
                    pseudoError = null;
                } else {
                    pseudoError = issue == PhoneShadowStatePacket.Issue.INVALID ? tr("shadow.bad_pseudo")
                            : refused(issue);
                }
            }
            case JOIN -> {
                if (ok) {
                    wantedChannel = "";
                    joinError = null;
                    openChannel(o.name(), o.key());
                } else {
                    joinError = issue == PhoneShadowStatePacket.Issue.INVALID ? tr("shadow.bad_channel")
                            : refused(issue);
                }
            }
            case SEND -> {
                if (ok) {
                    message = "";
                    if (view == View.CHANNEL) {
                        host.bottom();
                        askChannel(null);
                    }
                } else {
                    // Le message reste dans le champ : rien n'est perdu.
                    if (issue == PhoneShadowStatePacket.Issue.NO_NETWORK) {
                        off = true;
                    }
                    toast(refused(issue));
                }
            }
            case LEAVE -> {
                if (ok) {
                    channels.removeIf(e -> e.key().equals(o.key()));
                    toast(tr("shadow.left"));
                    showHome();
                } else {
                    toast(refused(issue));
                }
            }
            default -> {
            }
        }
    }

    private static Component refused(PhoneShadowStatePacket.Issue issue) {
        return OWN.contains(issue.name().toLowerCase(Locale.ROOT)) ? refusal("shadow", OWN, issue)
                : tr("shadow.invalid");
    }

    private void mark(String channelKey, boolean fresh) {
        for (int i = 0; i < channels.size(); i++) {
            PhoneShadowStatePacket.Entry e = channels.get(i);
            if (e.key().equals(channelKey)) {
                channels.set(i, new PhoneShadowStatePacket.Entry(e.name(), e.key(), fresh));
            }
        }
    }

    // --- Gestes qui écrivent ------------------------------------------------------------------------------------

    /** Un geste est en route : un seul à la fois, et le silence du serveur se dit. */
    private void gesture(PhoneShadowActionPacket packet) {
        busy = true;
        send.accept(packet);
        expect("gesture", WAIT_MS, () -> {
            busy = false;
            toast(tr("shadow.no_reply"));
        });
    }

    private void choosePseudo() {
        String wanted = wantedPseudo.strip();
        if (busy || wanted.isEmpty()) {
            return;
        }
        pseudoError = null;
        gesture(PhoneShadowActionPacket.pseudo(host.session(), wanted));
    }

    private void join() {
        String wanted = wantedChannel.strip();
        if (busy || wanted.isEmpty()) {
            return;
        }
        joinError = null;
        gesture(PhoneShadowActionPacket.join(host.session(), wanted));
    }

    private void sendMessage() {
        if (busy || view != View.CHANNEL || off || message.isBlank()) {
            return;
        }
        gesture(PhoneShadowActionPacket.send(host.session(), name, message));
    }

    private void askLeave() {
        String channel = name;
        ask(tr("shadow.leave_title"), tr("shadow.leave_text"), new Choice(tr("cancel"), null),
                new Choice(tr("shadow.leave"), () -> {
                    if (!busy) {
                        gesture(PhoneShadowActionPacket.leave(host.session(), channel));
                    }
                }));
    }

    @Override
    boolean submit(String field) {
        switch (field) {
            case "om-pseudo" -> choosePseudo();
            case "om-channel" -> join();
            case "om-input" -> sendMessage();
            default -> {
                return false;
            }
        }
        return true;
    }

    // --- Pages --------------------------------------------------------------------------------------------------

    private Component kept() {
        int hours = Math.max(1, keepHours.getAsInt());
        return hours == 1 ? tr("shadow.hour") : tr("shadow.hours", hours);
    }

    @Override
    PhoneFallbackSheet page() {
        List<Block> head = new ArrayList<>();
        head.add(title(view == View.CHANNEL ? Component.literal(name) : tr("shadow.title")));
        if (view == View.HOME || view == View.CHANNEL) {
            head.add(centered(tr("shadow.me", pseudo), SOFT));
        }
        if (off) {
            head.add(centered(tr("issue.no_network"), RED));
        }
        List<Block> body = new ArrayList<>();
        if (silent) {
            body.add(centered(tr("silent"), RED));
        }
        return switch (view) {
            case WAIT -> {
                if (!silent && !off) {
                    body.add(centered(tr("loading"), SOFT));
                }
                yield new PhoneFallbackSheet(head, body, home());
            }
            case FIRST -> first(head, body);
            case HOME -> channelList(head, body);
            case CHANNEL -> thread(head, body);
        };
    }

    private List<List<Btn>> home() {
        return List.of(List.of(Btn.of("om-close", tr("home"), host::home)));
    }

    private PhoneFallbackSheet first(List<Block> head, List<Block> body) {
        body.add(centered(tr("shadow.first"), WHITE));
        body.add(new Field("om-pseudo", wantedPseudo, PSEUDO_MAX, tr("shadow.pseudo"), false, true, v -> {
            wantedPseudo = v;
            pseudoError = null;
        }));
        if (pseudoError != null) {
            body.add(centered(pseudoError, RED));
        }
        body.add(row(Btn.of("om-pseudo-ok", tr("shadow.ok"), this::choosePseudo).active(!busy)));
        body.add(centered(tr("shadow.first_note"), SOFT));
        body.add(centered(tr("shadow.rules"), SOFT));
        return new PhoneFallbackSheet(head, body, home());
    }

    private PhoneFallbackSheet channelList(List<Block> head, List<Block> body) {
        body.add(new Field("om-channel", wantedChannel, CHANNEL_MAX, tr("shadow.channel"), false, false, v -> {
            wantedChannel = v;
            joinError = null;
        }));
        body.add(row(Btn.of("om-join", tr("shadow.join"), this::join).active(!busy)));
        if (joinError != null) {
            body.add(centered(joinError, RED));
        }
        if (channels.isEmpty()) {
            body.add(centered(tr("shadow.none"), SOFT));
        }
        for (int i = 0; i < channels.size(); i++) {
            PhoneShadowStatePacket.Entry e = channels.get(i);
            Component label = e.fresh() ? tr("shadow.fresh", e.name()) : Component.literal(e.name());
            body.add(row(Btn.data("om-row-" + i, label, () -> openChannel(e.name(), e.key())).lit(e.fresh())));
        }
        body.add(centered(tr("shadow.hint", kept()), SOFT));
        return new PhoneFallbackSheet(head, body, home());
    }

    private PhoneFallbackSheet thread(List<Block> head, List<Block> body) {
        if (!loaded && !silent) {
            body.add(centered(tr("loading"), SOFT));
        }
        if (more) {
            body.add(row(Btn.of("om-more", tr("shadow.more"), () -> {
                if (!lines.isEmpty()) {
                    askChannel(lines.get(0).id());
                }
            })));
        }
        if (loaded && !off && lines.isEmpty()) {
            body.add(centered(tr("shadow.silence", kept()), SOFT));
        }
        for (PhoneShadowStatePacket.Line l : lines) {
            body.add(text(Component.empty().append(Component.literal(l.pseudo())).append(" · ")
                    .append(when(l.atMinute())), l.mine() ? GOLD : SOFT));
            body.add(text(Component.literal(l.text()), off ? SOFT : WHITE));
        }
        int max = Math.max(Math.max(1, maxText.getAsInt()), message.length());
        Field input = new Field("om-input", message, max, tr("shadow.hint_message"), false, true, v -> message = v);
        List<List<Btn>> foot = List.of(
                List.of(Btn.of("om-send", tr("shadow.send"), this::sendMessage).active(!busy && !off)),
                List.of(Btn.of("om-back", tr("shadow.channels"), () -> {
                    showHome();
                    askHome();
                }), Btn.of("om-leave", tr("shadow.leave"), this::askLeave)));
        return new PhoneFallbackSheet(head, body, foot, input);
    }
}
