package dev.oneforallsurvival.phone.photo;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;

/**
 * La file des images servies aux clients (lot T4, tâche 4) : règle pure, sans serveur ni disque. Chaque joueur a au plus
 * {@link #MAX_QUEUE} demandes en attente, et <b>une seule image est servie à la fois</b> : ses morceaux de
 * {@link PhotoRules#CHUNK_BYTES} octets partent un par appel de {@link #next} (un par tic du serveur), dans l'ordre. La
 * lecture du fichier se fait ailleurs, sur le fil des entrées-sorties : une demande dont l'image n'est pas encore lue
 * attend sa lecture sans en faire passer une autre devant (l'ordre des demandes est l'ordre des réponses).
 *
 * <p>Une vignette d'Écho (lot T5) passe par la même file, à part de l'image entière de la même photo.
 *
 * <p>La file retient aussi, pour chaque joueur, les photos que son client a reçues en entier (bornées à
 * {@link #MAX_SERVED}, la plus ancienne oubliée) : un retrait par l'équipe les lui annonce. Fil du serveur seulement.
 */
public final class PhotoServing {

    /** Demandes en attente (lues ou non) au plus par joueur. */
    public static final int MAX_QUEUE = 4;
    /** Photos reçues en entier retenues au plus par joueur (au-delà : la plus ancienne est oubliée). */
    public static final int MAX_SERVED = 512;

    /** Un pas du service : un morceau d'image, ou « introuvable » pour une demande sans image. */
    public record Step(UUID photo, int index, int total, byte[] data, boolean missing, boolean thumb) {

        /** Aucun octet dans un journal : que la progression. */
        @Override
        public String toString() {
            return missing ? "Step[missing]" : "Step[" + (index + 1) + "/" + total + ", " + data.length + " octets]";
        }
    }

    private static final class Job {
        final UUID photo;
        final boolean thumb;
        byte[] data;
        boolean ready;
        boolean missing;
        int next;

        Job(UUID photo, boolean thumb) {
            this.photo = photo;
            this.thumb = thumb;
        }
    }

    private final Map<UUID, Deque<Job>> queues = new HashMap<>();
    private final Map<UUID, Set<UUID>> served = new HashMap<>();

    /**
     * Enregistre une demande. Faux, et rien n'est enregistré, si la file de ce joueur est pleine ; une demande déjà en
     * attente pour cette photo est acceptée sans être doublée.
     */
    public boolean request(UUID player, UUID photo) {
        return request(player, photo, false);
    }

    /** La même demande, de l'image entière ou ({@code thumb}) de sa vignette. */
    public boolean request(UUID player, UUID photo, boolean thumb) {
        Deque<Job> queue = queues.computeIfAbsent(player, p -> new ArrayDeque<>());
        for (Job job : queue) {
            if (job.photo.equals(photo) && job.thumb == thumb) {
                return true;
            }
        }
        if (queue.size() >= MAX_QUEUE) {
            return false;
        }
        queue.addLast(new Job(photo, thumb));
        return true;
    }

    /**
     * La lecture de l'image est finie : {@code bytes} nul (ou vide) veut dire introuvable. Sans demande en attente (le
     * joueur est parti, la photo a été retirée), rien ne se passe.
     */
    public void deliver(UUID player, UUID photo, @Nullable byte[] bytes) {
        deliver(player, photo, false, bytes);
    }

    public void deliver(UUID player, UUID photo, boolean thumb, @Nullable byte[] bytes) {
        Deque<Job> queue = queues.get(player);
        if (queue == null) {
            return;
        }
        for (Job job : queue) {
            if (job.photo.equals(photo) && job.thumb == thumb && !job.ready) {
                job.ready = true;
                job.missing = bytes == null || bytes.length == 0;
                job.data = job.missing ? null : bytes;
                return;
            }
        }
    }

    /**
     * Le pas suivant pour ce joueur, ou vide si rien n'est prêt. Une image envoyée jusqu'au bout est notée « reçue ».
     */
    public Optional<Step> next(UUID player) {
        Deque<Job> queue = queues.get(player);
        if (queue == null || queue.isEmpty()) {
            return Optional.empty();
        }
        Job job = queue.peekFirst();
        if (!job.ready) {
            return Optional.empty();
        }
        if (job.missing) {
            queue.pollFirst();
            tidy(player, queue);
            return Optional.of(new Step(job.photo, 0, 0, new byte[0], true, job.thumb));
        }
        int total = PhotoUploads.totalFor(job.data.length);
        int from = job.next * PhotoRules.CHUNK_BYTES;
        byte[] chunk = Arrays.copyOfRange(job.data, from, Math.min(job.data.length, from + PhotoRules.CHUNK_BYTES));
        Step step = new Step(job.photo, job.next, total, chunk, false, job.thumb);
        job.next++;
        if (job.next >= total) {
            queue.pollFirst();
            markServed(player, job.photo);
            tidy(player, queue);
        }
        return Optional.of(step);
    }

    private void tidy(UUID player, Deque<Job> queue) {
        if (queue.isEmpty()) {
            queues.remove(player);
        }
    }

    private void markServed(UUID player, UUID photo) {
        Set<UUID> set = served.computeIfAbsent(player, p -> new LinkedHashSet<>());
        set.remove(photo);
        set.add(photo);
        if (set.size() > MAX_SERVED) {
            Iterator<UUID> oldest = set.iterator();
            oldest.next();
            oldest.remove();
        }
    }

    /** Ce client a-t-il reçu cette photo en entier (dans la limite de {@link #MAX_SERVED}) ? */
    public boolean servedTo(UUID player, UUID photo) {
        Set<UUID> set = served.get(player);
        return set != null && set.contains(photo);
    }

    /** La photo n'existe plus : toute demande ou envoi en cours qui la concerne est jeté, chez tous les joueurs. */
    public void cancel(UUID photo) {
        for (Iterator<Map.Entry<UUID, Deque<Job>>> it = queues.entrySet().iterator(); it.hasNext();) {
            Deque<Job> queue = it.next().getValue();
            queue.removeIf(job -> job.photo.equals(photo));
            if (queue.isEmpty()) {
                it.remove();
            }
        }
        for (Set<UUID> set : served.values()) {
            set.remove(photo);
        }
    }

    /** Oublie tout ce qui concerne ce joueur (départ). */
    public void drop(UUID player) {
        queues.remove(player);
        served.remove(player);
    }

    public void clear() {
        queues.clear();
        served.clear();
    }

    /** Les joueurs qui ont des demandes en attente. */
    public Set<UUID> players() {
        return Set.copyOf(queues.keySet());
    }

    public int queued(UUID player) {
        Deque<Job> queue = queues.get(player);
        return queue == null ? 0 : queue.size();
    }

    /** Les octets d'image tenus en mémoire par les demandes en cours (images lues, pas encore finies d'envoyer). */
    public long heldBytes() {
        long sum = 0;
        for (Deque<Job> queue : queues.values()) {
            for (Job job : queue) {
                sum += job.data == null ? 0 : job.data.length;
            }
        }
        return sum;
    }
}
