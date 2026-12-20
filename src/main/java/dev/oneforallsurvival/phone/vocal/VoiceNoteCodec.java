package dev.oneforallsurvival.phone.vocal;

import java.util.Optional;

/**
 * Le format des messages vocaux, règle pure sans dépendance : de la parole mono 16 bits comprimée en ADPCM IMA à 4 bits
 * (le client la capture avec {@code javax.sound}, aucune bibliothèque de plus). À {@value #SAMPLE_RATE} Hz, environ
 * 5,5 Ko par seconde : 60 s tiennent dans 330 Ko.
 *
 * <p>Un fichier : 4 octets « OFVN », la fréquence (2 octets), le nombre d'échantillons (4 octets), le prédicteur
 * initial (2 octets), l'indice de pas initial (1 octet), puis un demi-octet par échantillon (poids faible d'abord).
 * {@link #check} juge un fichier reçu sans le décoder : jamais cru sur parole (taille exacte, durée, fréquence).
 */
public final class VoiceNoteCodec {

    public static final int SAMPLE_RATE = 11_025;
    public static final int MIN_RATE = 4_000;
    public static final int MAX_RATE = 16_000;
    public static final int HEADER_BYTES = 13;

    private static final byte[] MAGIC = {'O', 'F', 'V', 'N'};
    private static final int[] INDEX_DELTA = {-1, -1, -1, -1, 2, 4, 6, 8};
    private static final int[] STEP = {7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50,
        55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494,
        544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327,
        3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818,
        18500, 20350, 22385, 24623, 27086, 29794, 32767};

    private VoiceNoteCodec() {}

    /** Le verdict sur un fichier reçu. */
    public enum Check { OK, EMPTY, TOO_BIG, BAD_FORMAT, TOO_LONG }

    /** Des échantillons décodés et leur fréquence. */
    public record Pcm(short[] samples, int rate) {
        public int millis() {
            return (int) (samples.length * 1000L / rate);
        }
    }

    /** Le fichier d'un enregistrement ; la fréquence doit être dans {@code [MIN_RATE, MAX_RATE]}. */
    public static byte[] encode(short[] pcm, int rate) {
        if (rate < MIN_RATE || rate > MAX_RATE) {
            throw new IllegalArgumentException("fréquence " + rate);
        }
        int count = pcm.length;
        byte[] out = new byte[HEADER_BYTES + (count + 1) / 2];
        System.arraycopy(MAGIC, 0, out, 0, 4);
        out[4] = (byte) (rate >>> 8);
        out[5] = (byte) rate;
        out[6] = (byte) (count >>> 24);
        out[7] = (byte) (count >>> 16);
        out[8] = (byte) (count >>> 8);
        out[9] = (byte) count;
        // prédicteur 0 (octets 10 et 11), indice 0 (octet 12) : déjà à zéro.
        int predictor = 0;
        int index = 0;
        for (int i = 0; i < count; i++) {
            int step = STEP[index];
            int diff = pcm[i] - predictor;
            int code = 0;
            if (diff < 0) {
                code = 8;
                diff = -diff;
            }
            if (diff >= step) {
                code |= 4;
                diff -= step;
            }
            step >>= 1;
            if (diff >= step) {
                code |= 2;
                diff -= step;
            }
            step >>= 1;
            if (diff >= step) {
                code |= 1;
            }
            predictor = reconstruct(predictor, index, code);
            index = nextIndex(index, code);
            int at = HEADER_BYTES + i / 2;
            out[at] |= (byte) ((i & 1) == 0 ? code : code << 4);
        }
        return out;
    }

    private static int reconstruct(int predictor, int index, int code) {
        int step = STEP[index];
        int delta = step >> 3;
        if ((code & 4) != 0) {
            delta += step;
        }
        if ((code & 2) != 0) {
            delta += step >> 1;
        }
        if ((code & 1) != 0) {
            delta += step >> 2;
        }
        int next = (code & 8) != 0 ? predictor - delta : predictor + delta;
        return Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, next));
    }

    private static int nextIndex(int index, int code) {
        return Math.max(0, Math.min(STEP.length - 1, index + INDEX_DELTA[code & 7]));
    }

    /** Le fichier décodé ; vide s'il ne passe pas {@link #check} (taille et durée sans limite ici, bornes du format). */
    public static Optional<Pcm> decode(byte[] blob) {
        if (header(blob) == null) {
            return Optional.empty();
        }
        int rate = rateOf(blob);
        int count = countOf(blob);
        short[] out = new short[count];
        int predictor = (short) (((blob[10] & 0xFF) << 8) | (blob[11] & 0xFF));
        int index = Math.max(0, Math.min(STEP.length - 1, blob[12] & 0xFF));
        for (int i = 0; i < count; i++) {
            int b = blob[HEADER_BYTES + i / 2] & 0xFF;
            int code = (i & 1) == 0 ? b & 0x0F : b >>> 4;
            predictor = reconstruct(predictor, index, code);
            index = nextIndex(index, code);
            out[i] = (short) predictor;
        }
        return Optional.of(new Pcm(out, rate));
    }

    /** Vrai (le tableau) si l'en-tête est celui d'un fichier de la bonne taille exacte ; nul sinon. */
    private static byte[] header(byte[] blob) {
        if (blob == null || blob.length < HEADER_BYTES) {
            return null;
        }
        for (int i = 0; i < 4; i++) {
            if (blob[i] != MAGIC[i]) {
                return null;
            }
        }
        int rate = rateOf(blob);
        long count = countOf(blob) & 0xFFFFFFFFL;
        if (rate < MIN_RATE || rate > MAX_RATE || countOf(blob) <= 0
                || blob.length != HEADER_BYTES + (count + 1) / 2) {
            return null;
        }
        return blob;
    }

    private static int rateOf(byte[] blob) {
        return ((blob[4] & 0xFF) << 8) | (blob[5] & 0xFF);
    }

    private static int countOf(byte[] blob) {
        return ((blob[6] & 0xFF) << 24) | ((blob[7] & 0xFF) << 16) | ((blob[8] & 0xFF) << 8) | (blob[9] & 0xFF);
    }

    /** La durée écrite dans l'en-tête (millisecondes) ; {@code -1} si le fichier n'est pas valide. */
    public static int durationMillis(byte[] blob) {
        if (header(blob) == null) {
            return -1;
        }
        return (int) Math.min(Integer.MAX_VALUE, countOf(blob) * 1000L / rateOf(blob));
    }

    /** Juge un fichier reçu : taille, forme exacte, durée. Ne lève jamais. */
    public static Check check(byte[] blob, int maxBytes, int maxSeconds) {
        if (blob == null || blob.length == 0) {
            return Check.EMPTY;
        }
        if (blob.length > maxBytes) {
            return Check.TOO_BIG;
        }
        if (header(blob) == null) {
            return Check.BAD_FORMAT;
        }
        long millis = durationMillis(blob);
        return millis > maxSeconds * 1000L ? Check.TOO_LONG : Check.OK;
    }
}
