package dev.oneforallsurvival.phone.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;

/**
 * Les numéros que la page d'Ombre voit à la place des identifiants de messages (lot T5, tâche 11), règle pure : chaque
 * message reçu du serveur a un numéro (à partir de 1) qui ne change pas tant que l'écran est ouvert. Aucun UUID n'entre
 * dans la page. Fil principal du client seulement.
 */
public final class ShadowRefs {

    private final Map<UUID, Integer> numbers = new HashMap<>();
    private final List<UUID> messages = new ArrayList<>();

    /** Le numéro de ce message, attribué à la première fois. */
    public int message(UUID id) {
        return numbers.computeIfAbsent(id, key -> {
            messages.add(key);
            return messages.size();
        });
    }

    /** Le numéro d'un message déjà vu ; 0 s'il ne l'a jamais été (ou pour nul). */
    public int known(@Nullable UUID id) {
        Integer k = id == null ? null : numbers.get(id);
        return k == null ? 0 : k;
    }

    public Optional<UUID> messageOf(int number) {
        return number >= 1 && number <= messages.size() ? Optional.of(messages.get(number - 1)) : Optional.empty();
    }
}
