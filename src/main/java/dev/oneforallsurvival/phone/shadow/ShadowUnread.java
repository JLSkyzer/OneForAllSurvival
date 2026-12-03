package dev.oneforallsurvival.phone.shadow;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;

/**
 * La pastille d'Ombre (lot T5, tâche 8) : par téléphone, les canaux où un message est arrivé depuis la dernière
 * ouverture. Règle pure, en mémoire seulement (les messages eux-mêmes s'effacent au bout d'un jour ; une relance du
 * serveur oublie les pastilles). Bornée par les adhésions : seuls les membres d'un canal y entrent. Fil du serveur.
 */
final class ShadowUnread {

    private final Map<UUID, Set<String>> phones = new HashMap<>();

    /** Un message dans ce canal : tous ses membres, sauf le téléphone qui l'a écrit. */
    void posted(String key, Set<UUID> members, @Nullable UUID author) {
        for (UUID phone : members) {
            if (!phone.equals(author)) {
                phones.computeIfAbsent(phone, p -> new HashSet<>()).add(key);
            }
        }
    }

    /** Ce téléphone ouvre ce canal, ou le quitte. */
    void opened(UUID phone, String key) {
        Set<String> keys = phones.get(phone);
        if (keys != null && keys.remove(key) && keys.isEmpty()) {
            phones.remove(phone);
        }
    }

    /** Le canal est fermé : personne n'y a plus rien à lire. */
    void closed(String key) {
        phones.values().forEach(keys -> keys.remove(key));
        phones.values().removeIf(Set::isEmpty);
    }

    void erased(UUID phone) {
        phones.remove(phone);
    }

    void clear() {
        phones.clear();
    }

    boolean any(UUID phone) {
        return phones.containsKey(phone);
    }

    boolean has(UUID phone, String key) {
        Set<String> keys = phones.get(phone);
        return keys != null && keys.contains(key);
    }
}
