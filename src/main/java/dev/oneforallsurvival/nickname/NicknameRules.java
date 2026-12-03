package dev.oneforallsurvival.nickname;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;

/**
 * Les règles de forme d'un surnom et la clé de comparaison. Du Java pur : aucun accès au jeu, tout se teste sans lancer
 * Minecraft.
 *
 * <p>Un surnom compte entre {@code min} et {@code max} caractères (points de code, après composition Unicode NFC), et
 * n'est fait que de lettres <b>latines</b> (accents compris), de chiffres ASCII, d'espaces simples, de {@code _} et de
 * {@code -}. L'alphabet latin seul ferme la porte aux lettres d'un autre alphabet qui ressemblent à s'y méprendre à
 * des lettres latines (un « а » cyrillique pour un « a »). Aucun caractère invisible ou de contrôle n'est toléré.
 */
public final class NicknameRules {

    /** Les raisons d'un refus de forme. */
    public enum Refusal {
        /** Trop court ; l'argument est le minimum. */
        TOO_SHORT,
        /** Trop long ; l'argument est le maximum. */
        TOO_LONG,
        /** Un caractère invisible ou de contrôle (espace insécable, largeur nulle, sélecteur de variante, etc.). */
        INVISIBLE,
        /** Un caractère visible mais non permis ; l'argument est ce caractère. */
        BAD_CHAR,
        /** Commence ou finit par une espace. */
        EDGE_SPACE,
        /** Deux espaces de suite. */
        DOUBLE_SPACE,
        /** Un mot de sous-commande (reset, set, whois) en premier mot ; l'argument est ce mot. */
        RESERVED,
        /** Le joueur porte déjà ce surnom, à l'identique. */
        SAME,
        /** Ressemble au vrai nom d'un joueur connu. */
        REAL_NAME,
        /** Déjà porté par un autre. */
        TAKEN,
        /** Trop tôt depuis le dernier changement ; l'argument est le temps restant en millisecondes. */
        COOLDOWN
    }

    /** Le verdict : accepté (avec le surnom composé en NFC) ou refusé. */
    public record Verdict(Refusal refusal, String argument, String nickname) {
        public boolean ok() {
            return refusal == null;
        }

        static Verdict accepted(String nickname) {
            return new Verdict(null, "", nickname);
        }

        static Verdict refused(Refusal refusal, String argument) {
            return new Verdict(refusal, argument, "");
        }
    }

    /** Premiers mots qu'un surnom ne peut pas porter : ils sont des sous-commandes de {@code /nickname}. */
    public static final Set<String> RESERVED_WORDS = Set.of("reset", "set", "whois");

    /** Caractères invisibles que les catégories Unicode ne signalent pas toutes. */
    private static boolean explicitlyInvisible(int cp) {
        return (cp >= 0xFE00 && cp <= 0xFE0F)       // sélecteurs de variante (U+FE0F : présentation emoji)
                || (cp >= 0xE0100 && cp <= 0xE01EF) // sélecteurs de variante étendus
                || cp == 0x034F                     // jointure de graphèmes combinante
                || cp == 0x115F || cp == 0x1160     // remplissages hangul
                || cp == 0x3164 || cp == 0xFFA0     // remplissages hangul (demi-largeur comprise)
                || cp == 0x17B4 || cp == 0x17B5     // voyelles inhérentes khmères invisibles
                || cp == 0x2800;                    // motif braille vide
    }

    private NicknameRules() {}

    /** Ce caractère est-il invisible ou de contrôle ? L'espace simple U+0020 ne l'est pas. */
    public static boolean invisible(int cp) {
        if (cp == ' ') {
            return false;
        }
        if (explicitlyInvisible(cp)) {
            return true;
        }
        return switch (Character.getType(cp)) {
            case Character.CONTROL, Character.FORMAT, Character.SURROGATE, Character.PRIVATE_USE, Character.UNASSIGNED,
                    Character.SPACE_SEPARATOR, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR -> true;
            default -> false;
        };
    }

    private static boolean allowed(int cp) {
        if (cp == ' ' || cp == '_' || cp == '-') {
            return true;
        }
        if (cp >= '0' && cp <= '9') {
            return true;
        }
        return Character.isLetter(cp) && Character.UnicodeScript.of(cp) == Character.UnicodeScript.LATIN;
    }

    /**
     * Contrôle la forme de {@code raw} (rien de ce qui touche aux autres joueurs : doublons, ressemblance, délai).
     * L'entrée n'est jamais « nettoyée » : un caractère invisible est refusé, pas retiré.
     */
    public static Verdict checkShape(String raw, int min, int max) {
        String text = Normalizer.normalize(raw, Normalizer.Form.NFC);
        int[] cps = text.codePoints().toArray();
        for (int cp : cps) {
            if (invisible(cp)) {
                return Verdict.refused(Refusal.INVISIBLE, "");
            }
        }
        for (int cp : cps) {
            if (!allowed(cp)) {
                return Verdict.refused(Refusal.BAD_CHAR, new String(Character.toChars(cp)));
            }
        }
        if (cps.length > 0 && (cps[0] == ' ' || cps[cps.length - 1] == ' ')) {
            return Verdict.refused(Refusal.EDGE_SPACE, "");
        }
        for (int i = 1; i < cps.length; i++) {
            if (cps[i] == ' ' && cps[i - 1] == ' ') {
                return Verdict.refused(Refusal.DOUBLE_SPACE, "");
            }
        }
        if (cps.length < min) {
            return Verdict.refused(Refusal.TOO_SHORT, Integer.toString(min));
        }
        if (cps.length > max) {
            return Verdict.refused(Refusal.TOO_LONG, Integer.toString(max));
        }
        String first = text.split(" ", 2)[0];
        if (RESERVED_WORDS.contains(first.toLowerCase(Locale.ROOT))) {
            return Verdict.refused(Refusal.RESERVED, first);
        }
        return Verdict.accepted(text);
    }

    /**
     * La clé de comparaison : décomposée (NFKD, qui ramène aussi les lettres pleine chasse et les ligatures à leurs
     * lettres), accents retirés, minuscules, sans espace, {@code _} ni {@code -}. « Maëlle », « maelle », « Mae lle » et
     * « Mae_lle » ont la même clé.
     */
    public static String key(String name) {
        String decomposed = Normalizer.normalize(name, Normalizer.Form.NFKD);
        StringBuilder out = new StringBuilder(decomposed.length());
        decomposed.codePoints().forEach(cp -> {
            int type = Character.getType(cp);
            if (type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
                    || type == Character.ENCLOSING_MARK || Character.isWhitespace(cp) || cp == '_' || cp == '-') {
                return;
            }
            out.appendCodePoint(Character.toLowerCase(cp));
        });
        return out.toString();
    }
}
