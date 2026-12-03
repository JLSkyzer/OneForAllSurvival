package dev.oneforallsurvival.phone.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;

/**
 * Les numéros que la page d'Écho voit à la place des identifiants (lot T5, tâche 10), règle pure : chaque publication
 * reçue du serveur a un numéro (à partir de 1) qui ne change pas tant que l'écran est ouvert ; sa photo se retrouve par
 * ce numéro. Aucun UUID de publication ni de photo d'autrui n'entre dans la page. Fil principal du client seulement.
 */
public final class EchoRefs {

    private final Map<UUID, Integer> numbers = new HashMap<>();
    private final List<UUID> posts = new ArrayList<>();
    private final Map<Integer, UUID> photos = new HashMap<>();

    /** Le numéro de cette publication (attribué à la première fois), et la photo qu'elle porte maintenant. */
    public int post(UUID post, @Nullable UUID photo) {
        int k = numbers.computeIfAbsent(post, id -> {
            posts.add(id);
            return posts.size();
        });
        if (photo == null) {
            photos.remove(k);
        } else {
            photos.put(k, photo);
        }
        return k;
    }

    /** Le numéro d'une publication déjà vue ; 0 si elle ne l'a jamais été (ou pour nul). */
    public int known(@Nullable UUID post) {
        Integer k = post == null ? null : numbers.get(post);
        return k == null ? 0 : k;
    }

    public Optional<UUID> postOf(int number) {
        return number >= 1 && number <= posts.size() ? Optional.of(posts.get(number - 1)) : Optional.empty();
    }

    public Optional<UUID> photoOf(int number) {
        return Optional.ofNullable(photos.get(number));
    }

    /** Les publications vues qui portent cette photo. */
    public List<Integer> postsShowing(UUID photo) {
        return photos.entrySet().stream().filter(e -> e.getValue().equals(photo)).map(Map.Entry::getKey).sorted()
                .toList();
    }

    /** Cette publication n'a plus de photo (retirée par l'équipe, ou publication disparue). */
    public void dropPhoto(UUID post) {
        photos.remove(known(post));
    }
}
