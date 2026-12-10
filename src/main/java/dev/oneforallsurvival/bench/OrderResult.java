package dev.oneforallsurvival.bench;

import java.util.Locale;

/** Issue d'une commande à l'établi. {@link #OK} est la seule qui a prélevé quelque chose. */
public enum OrderResult {
    OK,
    WRONG_ROLE,
    UNKNOWN_RECIPE,
    MISSING_INGREDIENTS,
    QUEUE_FULL,
    TOO_FAR,
    BAD_COUNT;

    /** Le début de la clé de traduction d'un refus. */
    public static final String REFUSED_KEY = "message.oneforallsurvival.bench.refused.";

    /**
     * La clé du refus à l'établi de ce métier. Les refus qui nomment l'établi ont une variante par métier
     * (suffixe {@code .<métier>}) ; ceux de l'ingénieur gardent leurs clés d'avant, sauf le refus de rôle, qui
     * dit toujours quel métier il faut.
     */
    public String refusalKey(BenchKind kind) {
        boolean namesTheBench = this == UNKNOWN_RECIPE || this == QUEUE_FULL || this == TOO_FAR;
        String suffix = this == WRONG_ROLE || namesTheBench && kind != BenchKind.ENGINEER ? "." + kind.id() : "";
        return REFUSED_KEY + name().toLowerCase(Locale.ROOT) + suffix;
    }
}
