package dev.oneforallsurvival.phone.message;

import java.util.Optional;

/** Les règles des messages d'une carte SIM ({@link PhoneMessages}) : plafonds et nettoyage d'un texte. Règle pure. */
public final class MessageRules {

    /** Longueur d'un message, en unités UTF-16 ({@link String#length()}, ce que bornent les paquets). */
    public static final int MAX_TEXT = 280;

    /** Conversations gardées par carte. */
    public static final int MAX_CONVERSATIONS = 50;

    /** Messages gardés par conversation ; au-delà, le plus ancien tombe. */
    public static final int MAX_MESSAGES = 200;

    /**
     * Cartes qui gardent des conversations sur le serveur, toutes confondues (même règle que les carnets,
     * {@code ContactRules.MAX_BOOKS}). Au-delà, celles des cartes désactivées ou inconnues sont oubliées pour faire
     * place ; celles des cartes vivantes, jamais.
     */
    public static final int MAX_BOOKS = 2048;

    private static final int SECTION_SIGN = 0xA7;

    private MessageRules() {}

    /**
     * Nettoie un message saisi par un joueur. Sont retirés : le signe des codes de couleur (U+00A7), les caractères de
     * contrôle (tabulation et retour chariot compris, mais pas le saut de ligne, gardé) et les demi-paires de
     * substitution isolées (un texte qui ne s'écrit pas en UTF-8). Les espaces et sauts de ligne des bouts sont rognés.
     *
     * @return le texte propre, ou vide s'il ne reste rien, s'il dépasse {@value #MAX_TEXT} après nettoyage (jamais
     *         coupé) ou si {@code raw} est nul
     */
    public static Optional<String> cleanText(String raw) {
        return strip(raw).filter(text -> !text.isEmpty());
    }

    /**
     * Nettoie la légende d'un message qui porte une photo (lot T4, tâche 7) : comme {@link #cleanText}, mais une légende
     * vide est permise (la photo seule).
     *
     * @return le texte propre, vide s'il ne reste rien (ou si {@code raw} est nul), ou {@code Optional.empty()} s'il
     *         dépasse {@value #MAX_TEXT} après nettoyage
     */
    public static Optional<String> cleanCaption(String raw) {
        return raw == null ? Optional.of("") : strip(raw);
    }

    private static Optional<String> strip(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        StringBuilder text = new StringBuilder(Math.min(raw.length(), MAX_TEXT + 1));
        for (int i = 0; i < raw.length(); ) {
            int c = raw.codePointAt(i);
            i += Character.charCount(c);
            if (!removed(c)) {
                text.appendCodePoint(c);
            }
        }
        int start = 0;
        int end = text.length();
        while (start < end && blank(text.charAt(start))) {
            start++;
        }
        while (end > start && blank(text.charAt(end - 1))) {
            end--;
        }
        if (end - start > MAX_TEXT) {
            return Optional.empty();
        }
        return Optional.of(text.substring(start, end));
    }

    private static boolean removed(int c) {
        int type = Character.getType(c);
        return c == SECTION_SIGN || (type == Character.CONTROL && c != '\n') || type == Character.SURROGATE;
    }

    private static boolean blank(char c) {
        return Character.isSpaceChar(c) || Character.isWhitespace(c);
    }
}
