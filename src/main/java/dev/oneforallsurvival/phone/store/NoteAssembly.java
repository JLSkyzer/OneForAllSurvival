package dev.oneforallsurvival.phone.store;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;

/**
 * Le recollage d'une note envoyée en morceaux (lot T5, tâche 8) : règle pure. Un envoi au plus par joueur ; un morceau
 * qui ne suit pas (rang, nombre, session ou note différents) le jette. Retient au plus
 * {@link PhoneStoreActionPacket#MAX_NOTE_RAW} unités par joueur. Fil du serveur seulement.
 */
final class NoteAssembly {

    private static final class Pending {
        final int session;
        final UUID note;
        final int parts;
        final StringBuilder text = new StringBuilder();
        int next;

        Pending(int session, UUID note, int parts) {
            this.session = session;
            this.note = note;
            this.parts = parts;
        }
    }

    private final Map<UUID, Pending> pending = new HashMap<>();

    /** Le texte entier quand ce morceau est le dernier ; vide tant qu'il en manque, ou si l'envoi est jeté. */
    Optional<String> add(UUID player, int session, @Nullable UUID note, int part, int parts, String chunk) {
        if (parts < 1 || parts > PhoneStoreActionPacket.MAX_PARTS || chunk.length() > PhoneStoreActionPacket.MAX_PART) {
            pending.remove(player);
            return Optional.empty();
        }
        if (part == 0) {
            pending.put(player, new Pending(session, note, parts));
        }
        Pending p = pending.get(player);
        if (p == null || p.session != session || p.parts != parts || p.next != part || !Objects.equals(p.note, note)) {
            pending.remove(player);
            return Optional.empty();
        }
        p.text.append(chunk);
        p.next++;
        if (p.next < p.parts) {
            return Optional.empty();
        }
        pending.remove(player);
        return Optional.of(p.text.toString());
    }

    void drop(UUID player) {
        pending.remove(player);
    }

    void clear() {
        pending.clear();
    }

    int pending() {
        return pending.size();
    }
}
