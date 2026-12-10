package dev.oneforallsurvival.townhall;

import dev.oneforallsurvival.phone.message.MessageRules;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import javax.annotation.Nullable;

/**
 * Les règles d'une annonce de la mairie (lot M1, tâche 4) : « titre | texte », nettoyage d'un texte libre (une seule
 * ligne, sans « § » ni caractère de contrôle ou invisible, {@link MessageRules#clean}), jour du plafond. Règle pure.
 */
public final class AnnouncementRules {

    /** Ce qui sépare le titre du texte dans {@code /townhall announce}. */
    private static final char SEPARATOR = '|';
    private static final String CUT = "…";

    private AnnouncementRules() {}

    /** {@code {titre, texte}}, coupé au <b>premier</b> « | » (bruts, non nettoyés) ; vide s'il n'y en a pas. */
    public static Optional<String[]> split(@Nullable String raw) {
        int at = raw == null ? -1 : raw.indexOf(SEPARATOR);
        return at < 0 ? Optional.empty() : Optional.of(new String[] {raw.substring(0, at), raw.substring(at + 1)});
    }

    /**
     * Le titre propre : vide s'il ne reste rien, {@code Optional.empty()} au-delà de {@code max} (jamais coupé).
     */
    public static Optional<String> cleanTitle(@Nullable String raw, int max) {
        return MessageRules.clean(oneLine(raw), max);
    }

    /** Le texte propre, aux mêmes règles que {@link #cleanTitle}. */
    public static Optional<String> cleanText(@Nullable String raw, int max) {
        return MessageRules.clean(oneLine(raw), max);
    }

    /** Les sauts de ligne et tabulations deviennent des espaces : une annonce n'a pas de mise en page. */
    private static String oneLine(@Nullable String raw) {
        return raw == null ? "" : raw.replaceAll("[\\r\\n\\t\\u2028\\u2029]+", " ");
    }

    /**
     * {@code text} tenu dans {@code max} unités UTF-16, « … » en fin s'il a fallu couper (jamais au milieu d'une paire de
     * substitution). Pour les textes que le mod compose, jamais pour la saisie d'un joueur, qui est refusée.
     */
    public static String shorten(String text, int max) {
        if (text.length() <= max) {
            return text;
        }
        int end = Math.max(0, max - CUT.length());
        if (end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(0, end).stripTrailing() + CUT;
    }

    /** Le jour calendaire de {@code now} dans ce fuseau : celui du plafond du jour. */
    public static long dayOf(long now, ZoneId zone) {
        return Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay();
    }
}
