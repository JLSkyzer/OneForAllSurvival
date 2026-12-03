package dev.oneforallsurvival.phone.shadow;

import dev.oneforallsurvival.phone.message.MessageRules;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Les règles pures d'Ombre (lot T5, tâche 4), sans monde ni serveur : le pseudo, le nom d'un canal, leur clé de
 * comparaison (toujours en {@link Locale#ROOT}), l'âge d'un message.
 */
public final class ShadowRules {

    public static final int PSEUDO_MIN = 3;
    public static final int PSEUDO_MAX = 16;
    public static final int CHANNEL_MIN = 4;
    public static final int CHANNEL_MAX = 32;
    public static final long MINUTE = 60_000L;
    public static final long HOUR = 3_600_000L;

    private static final Pattern PSEUDO = Pattern.compile("[A-Za-z0-9_.-]{" + PSEUDO_MIN + "," + PSEUDO_MAX + "}");

    private ShadowRules() {}

    /** Le pseudo écrit tel quel, espaces de bord retirés : 3 à 16 caractères {@code [A-Za-z0-9_.-]}, sinon vide. */
    public static Optional<String> pseudo(String raw) {
        if (raw == null || raw.length() > PSEUDO_MAX + 64) {
            return Optional.empty();
        }
        String p = raw.strip();
        return PSEUDO.matcher(p).matches() ? Optional.of(p) : Optional.empty();
    }

    /** La clé de comparaison d'un pseudo : la casse ne compte pas. */
    public static String pseudoKey(String pseudo) {
        return pseudo.toLowerCase(Locale.ROOT);
    }

    /**
     * Le nom d'un canal tel qu'il sera affiché : nettoyé comme tout texte joueur ({@link MessageRules#clean}), espaces
     * de bord retirés, 4 à 32 caractères, sur une seule ligne. Vide si le nom n'est pas permis. Les accents comptent.
     */
    public static Optional<String> channel(String raw) {
        if (raw == null || raw.length() > CHANNEL_MAX * 4 + 64) {
            return Optional.empty();
        }
        Optional<String> cleaned = MessageRules.clean(raw, CHANNEL_MAX);
        if (cleaned.isEmpty()) {
            return Optional.empty();
        }
        String name = cleaned.get();
        int length = name.codePointCount(0, name.length());
        if (length < CHANNEL_MIN || name.indexOf('\n') >= 0) {
            return Optional.empty();
        }
        return Optional.of(name);
    }

    /**
     * La clé d'un canal : forme composée (« é » écrit en une ou deux touches est le même caractère), minuscules en
     * {@link Locale#ROOT}. Deux noms de même clé sont le même canal ; « Quai-Nord » et « quai-nord » aussi, « Quai » et
     * « Qüai » non.
     */
    public static String channelKey(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }

    /** L'instant arrondi à la minute (ce qu'un lecteur voit : jamais d'horodatage plus fin). */
    public static long minute(long at) {
        long a = Math.max(0L, at);
        return a - a % MINUTE;
    }

    /** Un instant lu du disque ou d'une horloge qui a reculé : jamais négatif, jamais dans le futur. */
    public static long clampAt(long at, long now) {
        return Math.max(0L, Math.min(at, Math.max(0L, now)));
    }

    /**
     * Un message de {@code keepHours} heures ou plus est effacé (à 24 h pile, il l'est ; à 24 h moins une milliseconde,
     * non). Né dans le futur (horloge reculée) : ramené à {@code now}, donc pas périmé.
     */
    public static boolean expired(long at, long now, int keepHours) {
        long age = Math.max(0L, now) - clampAt(at, now);
        return age >= Math.max(1, keepHours) * HOUR;
    }
}
