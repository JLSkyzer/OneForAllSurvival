package dev.oneforallsurvival.phone.photo;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Les règles pures des photos du téléphone (lot T4) : ce qu'est un JPEG acceptable et le frein à l'envoi. Rien ici ne
 * touche au monde ni au disque, et rien ne décode l'image : le serveur ne lit que les marqueurs de début et de fin et
 * les dimensions de l'en-tête.
 */
public final class PhotoRules {

    /**
     * Octets d'image par morceau envoyé au serveur. La limite d'un paquet client vers serveur est de 32 767 octets de
     * charge, discriminateur du canal compris (mesuré au lot T4, tâche 0, F1) : il reste plus de 2 700 octets pour les
     * champs du paquet.
     */
    public static final int CHUNK_BYTES = 30_000;


    /** Une photo toute neuve n'est jamais balayée : le temps de la ranger dans une galerie ou un message. */
    public static final long SWEEP_GRACE_MILLIS = 5L * 60_000L;

    /** Fenêtre du frein d'envoi. */
    public static final long THROTTLE_WINDOW_MILLIS = 60_000L;

    private PhotoRules() {}

    /** Le verdict sur un JPEG reçu. */
    public enum Check {
        OK,
        EMPTY,
        TOO_BIG,
        /** Les marqueurs de début (FF D8) ou de fin (FF D9) manquent : pas un JPEG, ou un fichier tronqué. */
        NOT_JPEG,
        /** Largeur ou hauteur nulle, ou au-delà des plafonds réglables (lus dans l'en-tête, jamais crus sur parole). */
        BAD_SIZE,
        /** L'en-tête ne se lit pas (pas de cadre de taille avant les données, segment qui dépasse). */
        UNREADABLE
    }

    /**
     * Juge un JPEG sans le décoder : taille ({@code maxBytes}), marqueurs de début et de fin, dimensions lues dans
     * l'en-tête (au plus {@code maxWidth} x {@code maxHeight}). Ne lève jamais, quel que soit le contenu.
     */
    public static Check check(byte[] jpeg, int maxBytes, int maxWidth, int maxHeight) {
        if (jpeg == null || jpeg.length == 0) {
            return Check.EMPTY;
        }
        if (jpeg.length > maxBytes) {
            return Check.TOO_BIG;
        }
        int n = jpeg.length;
        if (n < 4 || (jpeg[0] & 0xFF) != 0xFF || (jpeg[1] & 0xFF) != 0xD8
                || (jpeg[n - 2] & 0xFF) != 0xFF || (jpeg[n - 1] & 0xFF) != 0xD9) {
            return Check.NOT_JPEG;
        }
        int[] size = frameSize(jpeg);
        if (size == null) {
            return Check.UNREADABLE;
        }
        if (size[0] <= 0 || size[1] <= 0 || size[0] > maxWidth || size[1] > maxHeight) {
            return Check.BAD_SIZE;
        }
        return Check.OK;
    }

    /** {largeur, hauteur} du premier cadre de taille (SOF), ou nul si l'en-tête ne s'y rend pas. */
    static int[] frameSize(byte[] jpeg) {
        int n = jpeg.length;
        int i = 2;
        while (i + 1 < n) {
            if ((jpeg[i] & 0xFF) != 0xFF) {
                return null;
            }
            int marker = jpeg[i + 1] & 0xFF;
            if (marker == 0xFF) {
                i++;
                continue;
            }
            i += 2;
            // Marqueurs sans longueur : TEM, RSTn, SOI.
            if (marker == 0x01 || (marker >= 0xD0 && marker <= 0xD8)) {
                continue;
            }
            if (marker == 0xD9 || marker == 0xDA) {
                // Fin ou début des données avant tout cadre de taille.
                return null;
            }
            if (i + 2 > n) {
                return null;
            }
            int length = ((jpeg[i] & 0xFF) << 8) | (jpeg[i + 1] & 0xFF);
            if (length < 2 || i + length > n) {
                return null;
            }
            boolean sof = marker >= 0xC0 && marker <= 0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC;
            if (sof) {
                // Longueur(2) précision(1) hauteur(2) largeur(2) composantes(1) au moins.
                if (length < 8) {
                    return null;
                }
                int height = ((jpeg[i + 3] & 0xFF) << 8) | (jpeg[i + 4] & 0xFF);
                int width = ((jpeg[i + 5] & 0xFF) << 8) | (jpeg[i + 6] & 0xFF);
                return new int[] {width, height};
            }
            i += length;
        }
        return null;
    }

    /**
     * Le frein des envois (règle pure) : {@code limit} photos au plus par fenêtre glissante de
     * {@link #THROTTLE_WINDOW_MILLIS}, par joueur. Une horloge qui recule (nouveau monde) oublie tout. Fil du serveur
     * seulement.
     */
    public static final class Throttle {

        private final Map<UUID, Deque<Long>> recent = new HashMap<>();

        /** Vrai, et l'envoi est compté, s'il reste moins de {@code limit} envois dans la fenêtre qui finit à {@code now}. */
        public boolean allow(UUID player, long now, int limit) {
            Deque<Long> times = recent.computeIfAbsent(player, id -> new ArrayDeque<>());
            drop(times, now);
            if (times.size() >= limit) {
                return false;
            }
            times.addLast(now);
            return true;
        }

        /** Oublie ce qui est sorti de la fenêtre, et les joueurs qui n'ont plus rien dedans. */
        public void purge(long now) {
            for (Iterator<Deque<Long>> it = recent.values().iterator(); it.hasNext();) {
                Deque<Long> times = it.next();
                drop(times, now);
                if (times.isEmpty()) {
                    it.remove();
                }
            }
        }

        public int tracked() {
            return recent.size();
        }

        private static void drop(Deque<Long> times, long now) {
            while (!times.isEmpty() && (now - times.peekFirst() >= THROTTLE_WINDOW_MILLIS || now < times.peekFirst())) {
                times.pollFirst();
            }
        }
    }
}
