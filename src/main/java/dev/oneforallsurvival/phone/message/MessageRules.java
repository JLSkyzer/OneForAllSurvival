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
        return clean(raw, MAX_TEXT).filter(text -> !text.isEmpty());
    }

    /**
     * Nettoie la légende d'un message qui porte une photo (lot T4, tâche 7) : comme {@link #cleanText}, mais une légende
     * vide est permise (la photo seule).
     *
     * @return le texte propre, vide s'il ne reste rien (ou si {@code raw} est nul), ou {@code Optional.empty()} s'il
     *         dépasse {@value #MAX_TEXT} après nettoyage
     */
    public static Optional<String> cleanCaption(String raw) {
        return raw == null ? Optional.of("") : clean(raw, MAX_TEXT);
    }

    /**
     * Le même nettoyage à une autre longueur (lot T5 : publications d'Écho, messages d'Ombre, notes, annonces). Sont
     * retirés, en plus de ce que dit {@link #cleanText} : les caractères invisibles ou qui renversent le sens du texte
     * (largeur nulle, liaison, marques et isolats de sens, U+202E compris, séparateurs de ligne, sélecteurs de variante,
     * marque d'ordre des octets), que le repli de Minecraft dessine en carrés. La longueur se mesure après nettoyage.
     *
     * @param max la longueur au plus, en unités UTF-16
     * @return le texte propre, <b>vide s'il ne reste rien</b> (l'appelant décide si c'est permis), ou
     *         {@code Optional.empty()} si {@code raw} est nul ou si le texte dépasse {@code max} (jamais coupé)
     */
    public static Optional<String> clean(String raw, int max) {
        if (raw == null) {
            return Optional.empty();
        }
        StringBuilder text = new StringBuilder(Math.min(raw.length(), Math.max(0, max) + 1));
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
        if (end - start > max) {
            return Optional.empty();
        }
        return Optional.of(text.substring(start, end));
    }

    private static boolean removed(int c) {
        int type = Character.getType(c);
        return c == SECTION_SIGN || (type == Character.CONTROL && c != '\n') || type == Character.SURROGATE
                || invisible(c);
    }

    /**
     * Les caractères que le repli dessine en carré ou qui renversent le sens du texte (tâche 0 du lot T5, F8) : tous
     * retirés, y compris la liaison U+200D et le sélecteur U+FE0F des émojis composés (qui s'écrivent alors sans eux).
     */
    private static boolean invisible(int c) {
        return (c >= 0x200B && c <= 0x200F) // largeur nulle, liaison, marques de sens
                || c == 0x2028 || c == 0x2029 // séparateurs de ligne et de paragraphe
                || (c >= 0x202A && c <= 0x202E) // LRE, RLE, PDF, LRO, RLO
                || (c >= 0x2060 && c <= 0x2064) // joint de mots, opérateurs invisibles
                || (c >= 0x2066 && c <= 0x2069) // isolats de sens
                || (c >= 0xFE00 && c <= 0xFE0F) // sélecteurs de variante
                || c == 0xFEFF; // marque d'ordre des octets
    }

    private static boolean blank(char c) {
        return Character.isSpaceChar(c) || Character.isWhitespace(c);
    }
}
