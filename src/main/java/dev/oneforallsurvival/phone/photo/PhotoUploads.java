package dev.oneforallsurvival.phone.photo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.IntSupplier;

/**
 * L'assembleur des photos envoyées par morceaux (lot T4, tâche 3) : règle pure, sans serveur ni disque. Un joueur n'a
 * qu'un envoi en cours ; chaque morceau doit être le suivant, à la taille exacte ; au moindre écart l'envoi entier est
 * jeté (rien n'est jamais écrit d'un envoi incomplet). La mémoire tenue est au plus {@code maxBytes} par joueur en
 * train d'envoyer : le tampon se réserve au début, d'après une taille déjà bornée.
 *
 * <p>Fil du serveur seulement. Le temps se compte en tics du serveur ({@code tick}), jamais en horloge murale.
 */
public final class PhotoUploads {

    /** Un envoi sans nouveau morceau depuis ce nombre de tics est abandonné (30 s). */
    public static final long TIMEOUT_TICKS = 600L;

    /** Ce que {@link #chunk} répond ; tout ce qui n'est pas {@link #OK} jette l'envoi. */
    public enum Result {
        OK,
        /** Ce joueur n'a aucun envoi en cours. */
        NO_UPLOAD,
        /** Le morceau porte le numéro d'un autre envoi. */
        WRONG_UPLOAD,
        /** Ni le suivant : doublon, trou ou retour en arrière. */
        OUT_OF_ORDER,
        /** Taille qui n'est pas celle attendue, ou qui dépasse la taille annoncée. */
        BAD_SIZE
    }

    /** Un envoi commencé. {@code received} compte les octets reçus, {@code next} le prochain morceau attendu. */
    public static final class Pending {
        private final int upload;
        private final int bytes;
        private final int total;
        private final boolean selfie;
        private final boolean video;
        private final byte[] buffer;
        private int next;
        private int received;
        private long lastTick;

        private Pending(int upload, int bytes, int total, boolean selfie, boolean video, long tick) {
            this.upload = upload;
            this.bytes = bytes;
            this.total = total;
            this.selfie = selfie;
            this.video = video;
            this.buffer = new byte[bytes];
            this.lastTick = tick;
        }

        public int upload() {
            return upload;
        }

        public int bytes() {
            return bytes;
        }

        public int total() {
            return total;
        }

        public boolean selfie() {
            return selfie;
        }

        /** L'envoi est une vidéo : jugée aux plafonds des vidéos. */
        public boolean video() {
            return video;
        }

        public int received() {
            return received;
        }

        public int nextIndex() {
            return next;
        }

        /** Ni octet ni identifiant : que la progression. */
        @Override
        public String toString() {
            return "Pending[upload=" + upload + ", " + next + "/" + total + ", " + received + "/" + bytes + "]";
        }
    }

    private final IntSupplier maxBytes;
    private final IntSupplier videoMaxBytes;
    private final long timeoutTicks;
    private final Map<UUID, Pending> pending = new HashMap<>();

    public PhotoUploads(IntSupplier maxBytes) {
        this(maxBytes, TIMEOUT_TICKS);
    }

    public PhotoUploads(IntSupplier maxBytes, long timeoutTicks) {
        this(maxBytes, maxBytes, timeoutTicks);
    }

    /** Avec le plafond propre aux vidéos ({@code videoMaxBytes}), plus haut que celui des photos. */
    public PhotoUploads(IntSupplier maxBytes, IntSupplier videoMaxBytes) {
        this(maxBytes, videoMaxBytes, TIMEOUT_TICKS);
    }

    public PhotoUploads(IntSupplier maxBytes, IntSupplier videoMaxBytes, long timeoutTicks) {
        this.maxBytes = maxBytes;
        this.videoMaxBytes = videoMaxBytes;
        this.timeoutTicks = timeoutTicks;
    }

    /** Le nombre de morceaux d'une image de {@code bytes} octets. */
    public static int totalFor(int bytes) {
        return (bytes + PhotoRules.CHUNK_BYTES - 1) / PhotoRules.CHUNK_BYTES;
    }

    /**
     * Commence un envoi. Vide, et rien n'est réservé, si ce joueur en a déjà un, si la taille est nulle ou dépasse
     * {@code maxBytes}, ou si {@code total} n'est pas le nombre de morceaux de cette taille.
     */
    public Optional<Pending> begin(UUID player, int upload, int bytes, int total, boolean selfie, long tick) {
        return begin(player, upload, bytes, total, selfie, false, tick);
    }

    /** Comme {@link #begin(UUID, int, int, int, boolean, long)} ; une vidéo se juge au plafond des vidéos. */
    public Optional<Pending> begin(UUID player, int upload, int bytes, int total, boolean selfie, boolean video,
            long tick) {
        int limit = video ? videoMaxBytes.getAsInt() : maxBytes.getAsInt();
        if (pending.containsKey(player) || bytes <= 0 || bytes > limit || total != totalFor(bytes)) {
            return Optional.empty();
        }
        Pending p = new Pending(upload, bytes, total, selfie, video, tick);
        pending.put(player, p);
        return Optional.of(p);
    }

    /**
     * Reçoit un morceau. Il doit être celui qui suit le dernier, de {@link PhotoRules#CHUNK_BYTES} octets (le dernier :
     * le reste exact). Toute autre réponse que {@link Result#OK} jette l'envoi.
     */
    public Result chunk(UUID player, int upload, int index, byte[] data, long tick) {
        Pending p = pending.get(player);
        if (p == null) {
            return Result.NO_UPLOAD;
        }
        if (p.upload != upload) {
            pending.remove(player);
            return Result.WRONG_UPLOAD;
        }
        if (index != p.next || index >= p.total) {
            pending.remove(player);
            return Result.OUT_OF_ORDER;
        }
        int expected = index == p.total - 1 ? p.bytes - index * PhotoRules.CHUNK_BYTES : PhotoRules.CHUNK_BYTES;
        if (data == null || data.length != expected) {
            pending.remove(player);
            return Result.BAD_SIZE;
        }
        System.arraycopy(data, 0, p.buffer, p.received, data.length);
        p.received += data.length;
        p.next++;
        p.lastTick = tick;
        return Result.OK;
    }

    /**
     * Termine l'envoi : l'image entière si tous les morceaux sont arrivés, sinon rien. L'envoi est retiré dans tous
     * les cas (un numéro qui n'est pas le sien le jette aussi).
     */
    public Optional<byte[]> end(UUID player, int upload) {
        Pending p = pending.remove(player);
        if (p == null || p.upload != upload || p.next != p.total || p.received != p.bytes) {
            return Optional.empty();
        }
        return Optional.of(p.buffer);
    }

    /** Jette l'envoi de ce numéro, s'il est en cours (annulation du client). Rend s'il y en avait un. */
    public boolean cancel(UUID player, int upload) {
        Pending p = pending.get(player);
        if (p != null && p.upload == upload) {
            pending.remove(player);
            return true;
        }
        return false;
    }

    /** Jette l'envoi de ce joueur, quel qu'il soit (départ, changement de dimension, geste hors session). */
    public void drop(UUID player) {
        pending.remove(player);
    }

    /** Jette tout (arrêt du serveur). */
    public void clear() {
        pending.clear();
    }

    /** Un envoi jeté : son joueur et son numéro. */
    public record Dropped(UUID player, int upload) {}

    /** Jette et rend les envois qui n'ont pas reçu de morceau depuis {@link #TIMEOUT_TICKS}. */
    public List<Dropped> expired(long tick) {
        List<Dropped> out = new ArrayList<>();
        for (Iterator<Map.Entry<UUID, Pending>> it = pending.entrySet().iterator(); it.hasNext();) {
            Map.Entry<UUID, Pending> e = it.next();
            if (tick - e.getValue().lastTick >= timeoutTicks || tick < e.getValue().lastTick) {
                out.add(new Dropped(e.getKey(), e.getValue().upload));
                it.remove();
            }
        }
        return out;
    }

    public Optional<Pending> pending(UUID player) {
        return Optional.ofNullable(pending.get(player));
    }

    public int inProgress() {
        return pending.size();
    }

    /** Les octets tenus en mémoire pour tous les envois en cours (le tampon réservé de chacun). */
    public long reservedBytes() {
        long sum = 0;
        for (Pending p : pending.values()) {
            sum += p.buffer.length;
        }
        return sum;
    }
}
