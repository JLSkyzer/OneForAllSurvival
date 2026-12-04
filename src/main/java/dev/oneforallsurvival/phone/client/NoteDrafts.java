package dev.oneforallsurvival.phone.client;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;

/**
 * Les brouillons de notes gardés quand le téléphone se range (lot T5), règle pure. En mémoire du client seulement, tant
 * que le jeu tourne : un par joueur et par téléphone, jamais montré sur un autre téléphone ni à un autre joueur ; effacé
 * avec le téléphone, et jeté si le téléphone a changé de mains entre-temps (effacé puis repris ailleurs). Aucun texte ne
 * s'écrit au journal. Fil principal du client seulement.
 */
public final class NoteDrafts {

    /** Les brouillons gardés au plus ; au-delà, le plus ancien tombe. */
    static final int MAX = 64;

    /**
     * Une note commencée et pas enregistrée.
     *
     * @param note la note modifiée ; nulle : une nouvelle
     * @param original le texte tel que le serveur le garde ({@code ""} pour une nouvelle)
     * @param text le texte du champ
     */
    public record Draft(@Nullable UUID note, String original, String text) {

        @Override
        public String toString() {
            return "Draft[***]";
        }
    }

    /**
     * Qui écrit, sur quel téléphone, et à qui ce téléphone se dit (propriétaire et son nom, tels que l'écran
     * déverrouillé les montre).
     */
    public record Key(UUID player, UUID phone, String whose) {}

    /** La case d'un écran de téléphone ; sans clé (téléphone inconnu, écran verrouillé), rien ne se garde ni ne sort. */
    public interface Slot {
        Slot NONE = new Slot() {
            @Override
            public Optional<Draft> get() {
                return Optional.empty();
            }

            @Override
            public void keep(@Nullable Draft draft) {}
        };

        Optional<Draft> get();

        /** Garde ce brouillon à la place du précédent ; nul : plus de brouillon. */
        void keep(@Nullable Draft draft);
    }

    private record Owner(UUID player, UUID phone) {}

    private record Kept(String whose, Draft draft) {}

    private final Map<Owner, Kept> kept = new LinkedHashMap<>();
    /** Le téléphone de la dernière session reconnue (0 : aucune). */
    private final Map<Integer, UUID> sessions = new HashMap<>();

    public Optional<Draft> get(Key key) {
        Owner owner = new Owner(key.player(), key.phone());
        Kept found = kept.get(owner);
        if (found == null) {
            return Optional.empty();
        }
        if (!found.whose().equals(key.whose())) {
            kept.remove(owner);
            return Optional.empty();
        }
        return Optional.of(found.draft());
    }

    public void keep(Key key, @Nullable Draft draft) {
        Owner owner = new Owner(key.player(), key.phone());
        kept.remove(owner);
        if (draft != null) {
            if (kept.size() >= MAX) {
                kept.remove(kept.keySet().iterator().next());
            }
            kept.put(owner, new Kept(key.whose(), draft));
        }
    }

    /** Ce téléphone est effacé : ses brouillons aussi, quel qu'en soit l'auteur. */
    public void erase(UUID phone) {
        kept.keySet().removeIf(o -> o.phone().equals(phone));
    }

    /**
     * Le téléphone de cette session : reconnu à la première fois où {@code held} le trouve, puis retenu (un téléphone
     * rangé ou changé de main ensuite ne fait pas passer le brouillon à un autre).
     */
    public Optional<UUID> phoneOf(int session, Supplier<Optional<UUID>> held) {
        UUID known = sessions.get(session);
        if (known != null) {
            return Optional.of(known);
        }
        Optional<UUID> found = held.get();
        found.ifPresent(phone -> {
            sessions.clear(); // un seul écran à la fois
            sessions.put(session, phone);
        });
        return found;
    }

    /** Une nouvelle session, ou le monde quitté : les numéros de session repartent. Les brouillons restent. */
    public void forgetSessions() {
        sessions.clear();
    }
}
