package dev.oneforallsurvival.phone.apps;

import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.message.MessageRules;
import dev.oneforallsurvival.phone.store.StoreApp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * L'appli Notes côté serveur (lot T5, tâche 7) : les notes du téléphone de la session, <b>sans réseau</b>. Chaque geste
 * passe {@link AppGate} (appli installée). La liste ne porte que des extraits ; une note entière se demande une à la
 * fois ({@link #open}) : la liste complète de notes pleines ferait des centaines de Kio (fait F1 du lot T5). Plafonds
 * {@code notesPerPhone} et {@code noteMaxText}, texte nettoyé par {@link MessageRules#clean}, vérifiés avant d'écrire.
 */
public final class NotesService {

    /** Une note dans la liste : son extrait, la longueur de son texte, sa dernière écriture. */
    public record Summary(UUID id, String excerpt, int length, long at) {

        @Override
        public String toString() {
            return "Summary[" + id.toString().substring(0, 8) + ", " + length + " caractères]";
        }
    }

    public record Listing(AppOutcome outcome, List<Summary> notes) {}

    /** Une note entière ; {@code note} nul hors {@link AppOutcome#OK}. */
    public record Opened(AppOutcome outcome, @Nullable NotesBook.Note note) {}

    public record Saved(AppOutcome outcome, @Nullable UUID id) {}

    private NotesService() {}

    /** Les notes du téléphone, la dernière écrite d'abord, en extraits. */
    public static Listing list(ServerPlayer player, int session) {
        AppGate.Checked gate = AppGate.check(player, session, StoreApp.NOTES, false);
        if (!gate.ok()) {
            return new Listing(gate.outcome(), List.of());
        }
        long now = EconomyClock.now();
        List<Summary> out = new ArrayList<>();
        for (NotesBook.Note note : NotesBook.get(player.server).list(gate.phone())) {
            out.add(new Summary(note.id(), NotesBook.excerpt(note.text()), note.text().length(),
                    Math.min(note.at(), now)));
        }
        return new Listing(AppOutcome.OK, List.copyOf(out));
    }

    /** Une note entière. */
    public static Opened open(ServerPlayer player, int session, @Nullable UUID id) {
        AppGate.Checked gate = AppGate.check(player, session, StoreApp.NOTES, false);
        if (!gate.ok()) {
            return new Opened(gate.outcome(), null);
        }
        Optional<NotesBook.Note> note = id == null ? Optional.empty()
                : NotesBook.get(player.server).get(gate.phone(), id);
        return note.map(n -> new Opened(AppOutcome.OK, n)).orElseGet(() -> new Opened(AppOutcome.NOT_FOUND, null));
    }

    /**
     * Écrit une note : neuve ({@code id} nul, l'identifiant est tiré par le serveur) ou réécrite. Un identifiant inconnu
     * de ce téléphone ne crée rien. Un texte vide ou trop long est refusé, jamais coupé.
     */
    public static Saved save(ServerPlayer player, int session, @Nullable UUID id, @Nullable String raw) {
        AppGate.Checked gate = AppGate.check(player, session, StoreApp.NOTES, false);
        if (!gate.ok()) {
            return new Saved(gate.outcome(), null);
        }
        Optional<String> text = MessageRules.clean(raw, PhoneConfig.noteMaxText()).filter(t -> !t.isEmpty());
        if (text.isEmpty()) {
            return new Saved(AppOutcome.INVALID, null);
        }
        NotesBook book = NotesBook.get(player.server);
        UUID phone = gate.phone();
        if (id != null) {
            Optional<NotesBook.Note> old = book.get(phone, id);
            if (old.isEmpty()) {
                return new Saved(AppOutcome.NOT_FOUND, null);
            }
            if (!old.get().text().equals(text.get())) {
                book.put(phone, new NotesBook.Note(id, text.get(), EconomyClock.now()));
            }
            return new Saved(AppOutcome.OK, id);
        }
        if (book.count(phone) >= PhoneConfig.notesPerPhone()) {
            return new Saved(AppOutcome.LIMIT, null);
        }
        if (book.noRoomFor(phone)) {
            return new Saved(AppOutcome.SERVER_FULL, null);
        }
        UUID fresh = UUID.randomUUID();
        book.put(phone, new NotesBook.Note(fresh, text.get(), EconomyClock.now()));
        return new Saved(AppOutcome.OK, fresh);
    }

    public static AppOutcome delete(ServerPlayer player, int session, @Nullable UUID id) {
        AppGate.Checked gate = AppGate.check(player, session, StoreApp.NOTES, false);
        if (!gate.ok()) {
            return gate.outcome();
        }
        return id != null && NotesBook.get(player.server).remove(gate.phone(), id) ? AppOutcome.OK
                : AppOutcome.NOT_FOUND;
    }

    /** Le téléphone est effacé (équipe ou propriétaire) : ses notes aussi. */
    public static void onPhoneErased(MinecraftServer server, UUID phoneId) {
        NotesBook.get(server).erase(phoneId);
    }
}
