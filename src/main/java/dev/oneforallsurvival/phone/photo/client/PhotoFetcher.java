package dev.oneforallsurvival.phone.photo.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Qui demander, et quand (lot T4, tâche 6), règle pure : la galerie ne demande au serveur que les images qu'on voit, au
 * plus {@value #MAX_IN_FLIGHT} à la fois (le serveur garde une file de 4 par joueur et répond « introuvable » au-delà :
 * une demande de trop passerait pour une photo disparue). Une demande restée sans réponse {@value #TIMEOUT_MILLIS} ms est
 * oubliée et pourra être refaite. Fil principal du client seulement.
 */
public final class PhotoFetcher {

    public static final int MAX_IN_FLIGHT = 3;
    public static final long TIMEOUT_MILLIS = 10_000L;

    private final int maxInFlight;
    private final Map<UUID, Long> inFlight = new HashMap<>();
    private final Set<UUID> wanted = new LinkedHashSet<>();

    public PhotoFetcher() {
        this(MAX_IN_FLIGHT);
    }

    public PhotoFetcher(int maxInFlight) {
        this.maxInFlight = Math.max(1, maxInFlight);
    }

    /** Les photos visibles, la plus importante d'abord : elles remplacent la liste précédente. */
    public void want(List<UUID> visible) {
        wanted.clear();
        wanted.addAll(visible);
    }

    /**
     * Les photos à demander maintenant : voulues, pas déjà en route, que {@code satisfied} ne dit pas déjà reçues,
     * introuvables ou retirées, dans la limite des places libres. Elles sont comptées en route.
     */
    public List<UUID> next(Predicate<UUID> satisfied, long nowMillis) {
        return next(satisfied, nowMillis, 0);
    }

    /**
     * Comme {@link #next(Predicate, long)}, quand {@code taken} places de la même file du serveur sont déjà occupées par
     * un autre demandeur (les vignettes d'Écho et les images passent par la même file, lot T5).
     */
    public List<UUID> next(Predicate<UUID> satisfied, long nowMillis, int taken) {
        inFlight.values().removeIf(since -> nowMillis - since >= TIMEOUT_MILLIS);
        List<UUID> out = new ArrayList<>();
        for (UUID photo : wanted) {
            if (inFlight.size() + Math.max(0, taken) >= maxInFlight) {
                break;
            }
            if (!inFlight.containsKey(photo) && !satisfied.test(photo)) {
                inFlight.put(photo, nowMillis);
                out.add(photo);
            }
        }
        return out;
    }

    /** Une réponse (image reçue ou « introuvable ») : la place se libère. */
    public void done(UUID photo) {
        inFlight.remove(photo);
    }

    public int inFlight() {
        return inFlight.size();
    }

    public boolean isWanted(UUID photo) {
        return wanted.contains(photo);
    }

    /** Oublie tout (écran fermé). */
    public void reset() {
        inFlight.clear();
        wanted.clear();
    }
}
