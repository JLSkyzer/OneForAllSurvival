package dev.oneforallsurvival.phone.client;

import dev.oneforallsurvival.phone.message.MessageRules;
import dev.oneforallsurvival.phone.message.PhoneMessageStatePacket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.ToIntFunction;
import javax.annotation.Nullable;

/**
 * L'application Messages dans l'écran de repli (lot T3, tâche 10), sans Minecraft (testable) : les bulles d'un fil mises
 * à la ligne, leur hauteur et le défilement, et ce que le champ de saisie peut envoyer. Mêmes limites que le serveur
 * ({@link MessageRules}) ; le serveur rejoue tout de toute façon. Rien de ce qui est écrit ne sort dans un journal.
 */
public final class PhoneFallbackMessages {

    /** Marge intérieure d'une bulle, en px d'interface, autour de son texte (haut et bas). */
    static final int BUBBLE_PAD = 1;
    /** Espace entre deux bulles. */
    static final int BUBBLE_GAP = 2;
    /** Une bulle prend au plus cette part de la largeur (un message sortant à droite, un entrant à gauche). */
    static final float BUBBLE_SHARE = 0.86f;

    private PhoneFallbackMessages() {}

    /**
     * Une bulle : son sens, ses lignes déjà passées à la ligne, et si elle est non distribuée (elle porte un mot de plus).
     * Une bulle photo (lot T4, tâche 7) porte l'identifiant de la photo, sa date et si elle est retirée : sa première
     * ligne est « [Photo] » (ou « [Photo retirée] »), suivie de la légende ; un toucher l'ouvre.
     */
    public record Bubble(boolean out, List<String> lines, boolean undelivered, @Nullable UUID photo,
            boolean photoGone, long atMillis) {

        /** Une bulle sans photo. */
        public Bubble(boolean out, List<String> lines, boolean undelivered) {
            this(out, lines, undelivered, null, false, 0L);
        }

        /** Une photo qu'un toucher ouvre : jointe et non retirée. */
        public boolean openable() {
            return photo != null && !photoGone;
        }

        /** Hauteur en px : les lignes de texte, la ligne « Non distribué » si besoin, et la marge. */
        public int height(int lineHeight) {
            return (lines.size() + (undelivered ? 1 : 0)) * lineHeight + 2 * BUBBLE_PAD;
        }
    }

    /** Peut-on envoyer ce texte ? Non vide (hors blancs) et d'au plus {@value MessageRules#MAX_TEXT} unités. */
    public static boolean canSend(String text) {
        return text != null && !text.isBlank() && text.length() <= MessageRules.MAX_TEXT;
    }

    /**
     * Le texte tel que le champ le garde : coupé à {@value MessageRules#MAX_TEXT} unités sans couper une paire de
     * substitution (le champ de Minecraft a le même maximum ; ceci ne sert qu'à tenir la limite sans en dépendre).
     */
    public static String limit(String text) {
        if (text == null) {
            return "";
        }
        if (text.length() <= MessageRules.MAX_TEXT) {
            return text;
        }
        int cut = MessageRules.MAX_TEXT;
        return Character.isHighSurrogate(text.charAt(cut - 1)) ? text.substring(0, cut - 1) : text.substring(0, cut);
    }

    /** Le fil entier en bulles, du plus ancien au plus récent, mis à la ligne pour tenir dans {@code room} px. */
    public static List<Bubble> bubbles(List<PhoneMessageStatePacket.Line> lines, int room,
            ToIntFunction<String> width) {
        return bubbles(lines, room, width, "[Photo]", "[Photo retirée]");
    }

    /**
     * Comme {@link #bubbles(List, int, ToIntFunction)}, avec les mots de la langue pour une photo jointe
     * ({@code photoLabel}) et une photo retirée ({@code goneLabel}) : ils ouvrent la bulle, la légende vient dessous.
     */
    public static List<Bubble> bubbles(List<PhoneMessageStatePacket.Line> lines, int room, ToIntFunction<String> width,
            String photoLabel, String goneLabel) {
        return bubbles(lines, room, width, photoLabel, goneLabel, PhoneFallbackMessages::extraLabel);
    }

    /** Le mot d'une bulle position, vocal ou contact dans le repli (sans langue : pour les essais). */
    static String extraLabel(PhoneMessageStatePacket.Line l) {
        var e = l.extra();
        return switch (e.kind()) {
            case LOCATION -> "[Position " + e.x() + ", " + e.z() + "]";
            case VOICE -> l.extraGone() ? "[Vocal introuvable]" : "[Vocal " + duration(e.n()) + "]";
            case CONTACT -> "[Contact " + e.label() + " " + e.value() + "]";
        };
    }

    /** « m:ss » d'une durée en millisecondes (arrondie à la seconde inférieure). */
    public static String duration(int millis) {
        int s = Math.max(0, millis) / 1000;
        return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
    }

    /** Comme ci-dessus, {@code extraLabel} disant en toutes lettres le mot d'une bulle à extra. */
    public static List<Bubble> bubbles(List<PhoneMessageStatePacket.Line> lines, int room, ToIntFunction<String> width,
            String photoLabel, String goneLabel, java.util.function.Function<PhoneMessageStatePacket.Line, String> extraLabel) {
        int bubbleRoom = Math.max(1, Math.round(room * BUBBLE_SHARE) - 4);
        List<Bubble> out = new ArrayList<>(lines.size());
        for (PhoneMessageStatePacket.Line l : lines) {
            if (l.extra() != null) {
                out.add(new Bubble(l.out(), wrap(extraLabel.apply(l), bubbleRoom, width), l.undelivered()));
                continue;
            }
            if (l.photo() == null) {
                out.add(new Bubble(l.out(), wrap(l.text(), bubbleRoom, width), l.undelivered()));
                continue;
            }
            List<String> shown = new ArrayList<>(wrap(l.photoGone() ? goneLabel : photoLabel, bubbleRoom, width));
            if (!l.text().isEmpty()) {
                shown.addAll(wrap(l.text(), bubbleRoom, width));
            }
            out.add(new Bubble(l.out(), Collections.unmodifiableList(shown), l.undelivered(), l.photo(),
                    l.photoGone(), l.atMillis()));
        }
        return Collections.unmodifiableList(out);
    }

    /**
     * Le texte à la ligne : sauts de ligne respectés, mots gardés entiers, un mot plus long qu'une ligne coupé entre deux
     * caractères. Jamais de ligne plus large que {@code room} (sauf un caractère seul plus large que la place).
     */
    public static List<String> wrap(String text, int room, ToIntFunction<String> width) {
        List<String> lines = new ArrayList<>();
        for (String paragraph : text.split("\n", -1)) {
            wrapParagraph(paragraph, room, width, lines);
        }
        return lines.isEmpty() ? List.of("") : Collections.unmodifiableList(lines);
    }

    private static void wrapParagraph(String paragraph, int room, ToIntFunction<String> width, List<String> lines) {
        StringBuilder line = new StringBuilder();
        for (String word : paragraph.split(" ", -1)) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (width.applyAsInt(candidate) <= room) {
                line.setLength(0);
                line.append(candidate);
                continue;
            }
            if (line.length() > 0) {
                lines.add(line.toString());
                line.setLength(0);
            }
            // Le mot seul : entier s'il tient, sinon coupé entre deux caractères.
            String rest = word;
            while (!rest.isEmpty() && width.applyAsInt(rest) > room) {
                int end = rest.length();
                while (end > 1 && width.applyAsInt(rest.substring(0, end)) > room) {
                    end = rest.offsetByCodePoints(end, -1);
                }
                lines.add(rest.substring(0, end));
                rest = rest.substring(end);
            }
            line.append(rest);
        }
        lines.add(line.toString());
    }

    /** La hauteur de tout le fil, bulles et espaces compris. */
    public static int contentHeight(List<Bubble> bubbles, int lineHeight) {
        int h = 0;
        for (Bubble b : bubbles) {
            h += b.height(lineHeight) + BUBBLE_GAP;
        }
        return Math.max(0, h - BUBBLE_GAP);
    }

    /**
     * Le décalage de défilement permis : 0 montre le bas du fil (les messages les plus récents), le maximum son haut.
     * Ramené dans l'intervalle ; un fil qui tient dans la zone ne défile pas.
     */
    public static int clampScroll(int scroll, int contentHeight, int viewHeight) {
        return Math.max(0, Math.min(scroll, Math.max(0, contentHeight - viewHeight)));
    }

    /** « Message de… » : le nom du carnet, sinon le numéro lisible (comme la page). */
    public static String title(String name, String number) {
        return name.isEmpty() ? PhoneFallbackCall.pairs(number) : name;
    }
}
