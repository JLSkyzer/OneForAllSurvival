package dev.oneforallsurvival.phone.photo;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Le format des vidéos du téléphone, règle pure (Java sans Minecraft, ni côté client ni côté serveur) : <b>une suite de
 * JPEG collés bout à bout</b> (MJPEG), à cadence fixe. Aucun encodeur vidéo, aucun outil externe : le client encode chaque
 * image avec {@code javax.imageio} (comme les photos) et la page lit la suite image par image.
 *
 * <p>Le fichier commence par la première image, un JPEG ordinaire, dans lequel un segment de commentaire ({@code FF FE})
 * posé juste après {@code FF D8} porte l'en-tête {@value #MAGIC} {@code fps=6 n=90 w=480 h=270}. Tout lecteur de JPEG ignore ce
 * segment : le fichier entier s'ouvre comme <b>une photo</b> (la première image sert d'affiche) et passe donc par toute la
 * chaîne des photos (envoi par morceaux, stockage, galerie, messages, quota) sans changement. Le serveur ne décode rien :
 * {@link #check} relit l'en-tête, la structure de chaque image (segments, données, {@code FF D9}) et leurs dimensions.
 *
 * <p>Limite assumée : pas de son, cadence faible (réglable, 6 images par seconde par défaut), pas de compression entre les
 * images (chaque image pèse son poids de JPEG) ; c'est le prix d'un encodage en Java pur.
 */
public final class VideoContainer {

    public static final String MAGIC = "OFAV1";
    /** Images au plus d'une vidéo, quel que soit le réglage (garde-fou de lecture). */
    public static final int MAX_FRAMES = 1_800;
    public static final int MAX_FPS = 30;
    /** Le segment de commentaire d'en-tête ne dépasse pas cette taille. */
    private static final int MAX_HEADER = 96;

    private VideoContainer() {}

    /** Ce que dit l'en-tête. */
    public record Header(int fps, int frames, int width, int height) {
        /** Durée en millisecondes. */
        public long durationMillis() {
            return fps <= 0 ? 0L : frames * 1000L / fps;
        }
    }

    /** Le verdict sur une vidéo reçue. */
    public enum Check { OK, EMPTY, TOO_BIG, NOT_VIDEO, BAD_SIZE, BAD_FRAMES, TOO_LONG }

    /**
     * Colle les images (des JPEG complets de {@code width} x {@code height}) en une vidéo à {@code fps} images par
     * seconde. Lève {@link IllegalArgumentException} si une image n'est pas un JPEG ou si la liste est vide.
     */
    public static byte[] build(List<byte[]> frames, int fps, int width, int height) {
        if (frames == null || frames.isEmpty() || fps < 1 || fps > MAX_FPS || width < 1 || height < 1) {
            throw new IllegalArgumentException("vidéo sans image ou réglages hors bornes");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        boolean first = true;
        for (byte[] f : frames) {
            if (f == null || f.length < 4 || (f[0] & 0xFF) != 0xFF || (f[1] & 0xFF) != 0xD8) {
                throw new IllegalArgumentException("image qui n'est pas un JPEG");
            }
            if (first) {
                byte[] text = (MAGIC + " fps=" + fps + " n=" + frames.size() + " w=" + width + " h=" + height)
                        .getBytes(StandardCharsets.US_ASCII);
                out.write(0xFF);
                out.write(0xD8);
                out.write(0xFF);
                out.write(0xFE);
                int length = text.length + 2;
                out.write(length >> 8);
                out.write(length & 0xFF);
                out.write(text, 0, text.length);
                out.write(f, 2, f.length - 2);
                first = false;
            } else {
                out.write(f, 0, f.length);
            }
        }
        return out.toByteArray();
    }

    /** L'en-tête de cette vidéo ; vide si ce n'est pas une vidéo de ce format. */
    public static Optional<Header> header(byte[] data) {
        int n = data == null ? 0 : data.length;
        if (n < 10 || (data[0] & 0xFF) != 0xFF || (data[1] & 0xFF) != 0xD8 || (data[2] & 0xFF) != 0xFF
                || (data[3] & 0xFF) != 0xFE) {
            return Optional.empty();
        }
        int length = ((data[4] & 0xFF) << 8) | (data[5] & 0xFF);
        if (length < 4 || length - 2 > MAX_HEADER || 4 + length > n) {
            return Optional.empty();
        }
        String text = new String(data, 6, length - 2, StandardCharsets.US_ASCII);
        String[] parts = text.split(" ");
        if (parts.length != 5 || !parts[0].equals(MAGIC)) {
            return Optional.empty();
        }
        int fps = number(parts[1], "fps=");
        int frames = number(parts[2], "n=");
        int width = number(parts[3], "w=");
        int height = number(parts[4], "h=");
        if (fps < 1 || fps > MAX_FPS || frames < 1 || frames > MAX_FRAMES || width < 1 || height < 1) {
            return Optional.empty();
        }
        return Optional.of(new Header(fps, frames, width, height));
    }

    private static int number(String part, String prefix) {
        if (!part.startsWith(prefix) || part.length() == prefix.length() || part.length() > prefix.length() + 6) {
            return -1;
        }
        int value = 0;
        for (int i = prefix.length(); i < part.length(); i++) {
            char c = part.charAt(i);
            if (c < '0' || c > '9') {
                return -1;
            }
            value = value * 10 + (c - '0');
        }
        return value;
    }

    /** Est-ce une vidéo de ce format (l'en-tête se lit) ? */
    public static boolean isVideo(byte[] data) {
        return header(data).isPresent();
    }

    /**
     * Le rang de fin (exclu) de l'image JPEG qui commence à {@code start}, ou {@code -1} si sa structure est fausse : les
     * segments à longueur sont suivis, les données de balayage sont lues jusqu'à leur prochain marqueur, et l'image finit
     * à {@code FF D9}. Aucun octet n'est interprété au-delà.
     */
    static int frameEnd(byte[] d, int start) {
        int n = d.length;
        if (start + 4 > n || (d[start] & 0xFF) != 0xFF || (d[start + 1] & 0xFF) != 0xD8) {
            return -1;
        }
        int i = start + 2;
        while (i + 1 < n) {
            if ((d[i] & 0xFF) != 0xFF) {
                return -1;
            }
            int marker = d[i + 1] & 0xFF;
            if (marker == 0xFF) {
                i++;
                continue;
            }
            i += 2;
            if (marker == 0xD9) {
                return i;
            }
            if (marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) {
                continue;
            }
            if (i + 2 > n) {
                return -1;
            }
            int length = ((d[i] & 0xFF) << 8) | (d[i + 1] & 0xFF);
            if (length < 2 || i + length > n) {
                return -1;
            }
            i += length;
            if (marker == 0xDA) {
                // Données de balayage : jusqu'au prochain marqueur qui n'est ni un octet bourré ni un redémarrage.
                while (i + 1 < n) {
                    if ((d[i] & 0xFF) == 0xFF) {
                        int next = d[i + 1] & 0xFF;
                        if (next == 0x00 || (next >= 0xD0 && next <= 0xD7)) {
                            i += 2;
                            continue;
                        }
                        break;
                    }
                    i++;
                }
            }
        }
        return -1;
    }

    /** Les rangs {@code [début, fin[} de chaque image ; vide si la suite n'est pas faite d'images JPEG bout à bout. */
    public static List<int[]> frameRanges(byte[] data) {
        List<int[]> ranges = new ArrayList<>();
        int at = 0;
        while (data != null && at < data.length && ranges.size() <= MAX_FRAMES) {
            int end = frameEnd(data, at);
            if (end < 0) {
                return List.of();
            }
            ranges.add(new int[] {at, end});
            at = end;
        }
        return ranges;
    }

    /** Les images de la vidéo, chacune un JPEG complet (la première sans le segment d'en-tête) ; vide si elle est fausse. */
    public static List<byte[]> frames(byte[] data) {
        Optional<Header> header = header(data);
        if (header.isEmpty()) {
            return List.of();
        }
        List<int[]> ranges = frameRanges(data);
        if (ranges.size() != header.get().frames()) {
            return List.of();
        }
        List<byte[]> out = new ArrayList<>(ranges.size());
        for (int k = 0; k < ranges.size(); k++) {
            int[] r = ranges.get(k);
            if (k == 0) {
                int headerLength = ((data[4] & 0xFF) << 8) | (data[5] & 0xFF);
                int rest = r[1] - (4 + headerLength);
                byte[] first = new byte[2 + rest];
                first[0] = data[0];
                first[1] = data[1];
                System.arraycopy(data, 4 + headerLength, first, 2, rest);
                out.add(first);
            } else {
                byte[] one = new byte[r[1] - r[0]];
                System.arraycopy(data, r[0], one, 0, one.length);
                out.add(one);
            }
        }
        return out;
    }

    /**
     * Juge une vidéo reçue sans la décoder : taille, en-tête, nombre d'images (celui de l'en-tête), structure et dimensions de
     * chaque image (celles de l'en-tête, au plus {@code maxWidth} x {@code maxHeight}), durée au plus {@code maxSeconds}.
     * Ne lève jamais.
     */
    public static Check check(byte[] data, int maxBytes, int maxWidth, int maxHeight, int maxSeconds) {
        if (data == null || data.length == 0) {
            return Check.EMPTY;
        }
        if (data.length > maxBytes) {
            return Check.TOO_BIG;
        }
        Optional<Header> found = header(data);
        if (found.isEmpty()) {
            return Check.NOT_VIDEO;
        }
        Header h = found.get();
        if (h.width() > maxWidth || h.height() > maxHeight) {
            return Check.BAD_SIZE;
        }
        // Une seconde de tolérance : l'arrondi de la cadence et la dernière image.
        if (h.durationMillis() > (maxSeconds + 1L) * 1000L) {
            return Check.TOO_LONG;
        }
        List<int[]> ranges = frameRanges(data);
        if (ranges.size() != h.frames()) {
            return Check.BAD_FRAMES;
        }
        for (int[] r : ranges) {
            byte[] one = new byte[r[1] - r[0]];
            System.arraycopy(data, r[0], one, 0, one.length);
            int[] size = PhotoRules.frameSize(one);
            if (size == null || size[0] != h.width() || size[1] != h.height()) {
                return Check.BAD_SIZE;
            }
        }
        return Check.OK;
    }
}
