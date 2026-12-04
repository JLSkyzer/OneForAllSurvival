package dev.oneforallsurvival.phone.client;

import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.RED;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.SOFT;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.centered;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.row;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.text;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.title;

import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Block;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Btn;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Field;
import dev.oneforallsurvival.phone.store.PhoneStoreActionPacket;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;

/**
 * Les Notes au repli (lot T5, tâche 13), comme la page : la liste des débuts de notes, « Nouvelle », la note entière à
 * l'ouverture, « OK » enregistre, « Supprimer » avec confirmation, « Abandonner ? » quand « Notes » perdrait des
 * changements ; un appel qui passe par-dessus ne perd rien. Sans réseau. Le texte ne va nulle part ailleurs qu'à
 * l'écran et dans le paquet.
 */
public final class PhoneFallbackNotes extends PhoneFallbackApp {

    private static final Set<String> OWN = Set.of("limit", "invalid", "not_found", "server_full");

    private final Consumer<PhoneStoreActionPacket> send;
    private final IntSupplier maxText;
    /** Là où le brouillon se garde quand le téléphone se range. */
    private final NoteDrafts.Slot drafts;
    private List<PhoneStoreStatePacket.Summary> list = List.of();
    private boolean loaded;
    @Nullable private Component error;
    private boolean editing;
    /** La note ouverte ; nulle : une nouvelle. */
    @Nullable private UUID open;
    private boolean loading;
    /** Le texte tel qu'il est gardé, et celui du champ. */
    private String original = "";
    private String typed = "";
    @Nullable private PhoneStoreActionPacket.Action busy;

    PhoneFallbackNotes(Host host, Consumer<PhoneStoreActionPacket> send, IntSupplier maxText) {
        this(host, send, maxText, NoteDrafts.Slot.NONE);
    }

    PhoneFallbackNotes(Host host, Consumer<PhoneStoreActionPacket> send, IntSupplier maxText, NoteDrafts.Slot drafts) {
        super(host);
        this.send = send;
        this.maxText = maxText;
        this.drafts = drafts;
    }

    @Override
    void enter() {
        error = null;
        if (editing) {
            return;
        }
        host.top();
        NoteDrafts.Draft kept = drafts.get().orElse(null);
        if (kept == null) {
            askList();
            return;
        }
        reset(true); // le brouillon laissé quand le téléphone a été rangé
        open = kept.note();
        original = kept.original();
        typed = kept.text();
    }

    @Override
    void leave() {
        super.leave();
        busy = null;
        if (editing && !dirty()) {
            reset(false);
        }
    }

    boolean editing() {
        return editing;
    }

    String typed() {
        return typed;
    }

    boolean dirty() {
        return editing && !loading && !clean(typed).equals(original);
    }

    /** Le texte sans caractères de commande (le saut de ligne reste, la tabulation devient une espace), comme la page. */
    static String clean(String raw) {
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\t') {
                out.append(' ');
            } else if (c == '\n' || (c >= 32 && c != 127)) {
                out.append(c);
            }
        }
        return out.toString();
    }

    private void askList() {
        send.accept(PhoneStoreActionPacket.notesList(host.session()));
        expect("list", WAIT_MS, () -> error = tr("silent"));
    }

    private void reset(boolean edit) {
        done("wait");
        editing = edit;
        open = null;
        loading = false;
        original = "";
        typed = "";
        busy = null;
    }

    private void type(String value) {
        typed = value;
        drafts.keep(dirty() ? new NoteDrafts.Draft(open, original, typed) : null);
    }

    private void showList() {
        drafts.keep(null); // enregistrée, supprimée, abandonnée ou inchangée
        reset(false);
        host.top();
        askList();
    }

    private void newNote() {
        done("list");
        reset(true);
        host.top();
    }

    private void openNote(UUID id) {
        done("list");
        reset(true);
        open = id;
        loading = true;
        host.top();
        send.accept(PhoneStoreActionPacket.notesOpen(host.session(), id));
        expect("wait", WAIT_MS, () -> {
            showList();
            toast(tr("silent"));
        });
    }

    private void save() {
        if (busy != null || loading) {
            return;
        }
        String words = clean(typed);
        if (words.isBlank()) {
            toast(tr("notes.empty_text"));
            return;
        }
        if (open != null && words.equals(original)) {
            showList(); // rien n'a changé
            return;
        }
        busy = PhoneStoreActionPacket.Action.NOTES_SAVE;
        PhoneStoreActionPacket.notesSave(host.session(), open, words).forEach(send);
        silence();
    }

    private void silence() {
        expect("wait", WAIT_MS, () -> {
            busy = null;
            toast(tr("silent"));
        });
    }

    private void back() {
        if (busy != null) {
            return;
        }
        if (!dirty()) {
            showList();
            return;
        }
        ask(tr("abandon_title"), tr("notes.abandon_text"), new Choice(tr("continue"), null),
                new Choice(tr("abandon"), this::showList));
    }

    private void delete() {
        UUID id = open;
        if (busy != null || loading || id == null) {
            return;
        }
        ask(tr("notes.delete_title"), tr("notes.delete_text"), new Choice(tr("cancel"), null),
                new Choice(tr("delete"), () -> {
                    if (busy == null && id.equals(open)) {
                        busy = PhoneStoreActionPacket.Action.NOTES_DELETE;
                        send.accept(PhoneStoreActionPacket.notesDelete(host.session(), id));
                        silence();
                    }
                }));
    }

    /** Un état du serveur : la liste, une note entière, ou l'issue d'une écriture. */
    void accept(PhoneStoreStatePacket.Body body) {
        if (body instanceof PhoneStoreStatePacket.Notes n) {
            done("list");
            loaded = true;
            error = n.issue() == PhoneStoreStatePacket.Issue.OK ? null : refusal("notes", OWN, n.issue());
            list = n.issue() == PhoneStoreStatePacket.Issue.OK ? n.notes() : List.of();
        } else if (body instanceof PhoneStoreStatePacket.Note n) {
            if (!editing || !loading || open == null || n.id() != null && !n.id().equals(open)) {
                return;
            }
            done("wait");
            loading = false;
            if (n.issue() != PhoneStoreStatePacket.Issue.OK) {
                showList();
                alert(tr("notes.title"), refusal("notes", OWN, n.issue()));
            } else {
                original = n.text();
                typed = n.text();
            }
        } else if (body instanceof PhoneStoreStatePacket.Outcome o) {
            if (busy == null || busy != o.action()) {
                return;
            }
            boolean saved = busy == PhoneStoreActionPacket.Action.NOTES_SAVE;
            done("wait");
            busy = null;
            if (o.issue() == PhoneStoreStatePacket.Issue.OK) {
                showList();
                toast(tr(saved ? "notes.saved" : "notes.deleted"));
            } else {
                alert(tr(saved ? "notes.save_failed" : "notes.delete_failed"), refusal("notes", OWN, o.issue()));
            }
        } else {
            return;
        }
        host.changed();
    }

    @Override
    PhoneFallbackSheet page() {
        return editing ? editor() : listing();
    }

    private PhoneFallbackSheet listing() {
        List<Block> body = new ArrayList<>();
        if (error != null) {
            body.add(centered(error, RED));
        }
        if (!loaded && error == null) {
            body.add(centered(tr("loading"), SOFT));
        }
        int i = 0;
        for (PhoneStoreStatePacket.Summary s : list) {
            Component excerpt = s.excerpt().isEmpty() ? tr("notes.untitled") : Component.literal(s.excerpt());
            UUID id = s.id();
            body.add(row(Btn.data("nt-row-" + ++i, excerpt, () -> openNote(id))));
            body.add(text(tr(s.length() > 1 ? "notes.meta" : "notes.meta_one", when(s.at()), s.length()), SOFT));
        }
        if (loaded && error == null && list.isEmpty()) {
            body.add(centered(tr("notes.none"), SOFT));
        }
        body.add(centered(tr("notes.note"), SOFT));
        return new PhoneFallbackSheet(List.of(title(tr("notes.title"))), body, List.of(List.of(
                Btn.of("nt-close", tr("home"), host::home), Btn.of("nt-add", tr("new_one"), this::newNote))));
    }

    private PhoneFallbackSheet editor() {
        List<Block> body = new ArrayList<>();
        if (loading) {
            body.add(centered(tr("loading"), SOFT));
        } else {
            body.add(new Field("nt-input", typed, Math.max(1, maxText.getAsInt()), tr("notes.hint"), true, true,
                    this::type));
        }
        List<List<Btn>> foot = new ArrayList<>();
        if (open != null) {
            foot.add(List.of(Btn.of("nt-delete", tr("delete"), this::delete).active(!loading && busy == null)));
        }
        foot.add(List.of(Btn.of("nt-back", tr("notes.title"), this::back),
                Btn.of("nt-save", tr("ok"), this::save).active(!loading && busy == null)));
        return new PhoneFallbackSheet(List.of(title(tr(open == null ? "notes.new_title" : "notes.one_title"))), body,
                foot);
    }
}
