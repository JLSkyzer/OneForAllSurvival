package dev.oneforallsurvival.police;

import java.util.ArrayList;
import java.util.List;

/**
 * La mise en page d'un extrait de casier (règle pure). Une page de livre montre 14 lignes de 114 pixels et coupe le reste
 * sans rien dire ; le serveur n'a pas la table de la police de caractères, il compte au plus large (6 pixels).
 */
final class ExtractLayout {

    static final int LINES_PER_PAGE = 14;
    static final int MAX_PAGES = 50;
    /** Caractères qui tiennent à coup sûr sur une ligne. */
    static final int WIDTH = 19;

    /** Un morceau qui ne se coupe pas entre deux pages, et les lignes qu'il prend. */
    record Piece<T>(T content, int lines) {}

    /** Les pages, et vrai si des entrées (les dernières données, les plus anciennes) n'y ont pas tenu. */
    record Pages<T>(List<List<Piece<T>>> pages, boolean cut) {}

    private ExtractLayout() {}

    /** Largeur d'un caractère : 1 pour l'alphabet latin, 2 pour ce qui peut dépasser 6 pixels. */
    private static int units(char c) {
        return c == '@' || c == '~' || c >= 0x250 ? 2 : 1;
    }

    /** Coupe aux espaces en lignes d'au plus {@code width} ; un mot plus long est coupé. */
    static List<String> wrap(String text, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        int used = 0;
        for (String word : text.split(" ")) {
            if (word.isEmpty()) {
                continue;
            }
            int length = 0;
            for (int i = 0; i < word.length(); i++) {
                length += units(word.charAt(i));
            }
            if (used > 0 && used + 1 + length > width) {
                out.add(line.toString());
                line.setLength(0);
                used = 0;
            }
            if (used > 0) {
                line.append(' ');
                used++;
            }
            for (int i = 0; i < word.length(); i++) {
                char c = word.charAt(i);
                if (used + units(c) > width) {
                    out.add(line.toString());
                    line.setLength(0);
                    used = 0;
                }
                line.append(c);
                used += units(c);
            }
        }
        if (used > 0) {
            out.add(line.toString());
        }
        return out;
    }

    /**
     * Range les entrées en pages, une ligne vide ({@code blank}) entre deux. Une entrée qui tient sur une page n'est pas
     * coupée ; une plus longue coule d'une page à l'autre.
     */
    static <T> Pages<T> paginate(List<List<Piece<T>>> entries, T blank) {
        List<List<Piece<T>>> pages = new ArrayList<>();
        List<Piece<T>> page = new ArrayList<>();
        int used = 0;
        for (List<Piece<T>> entry : entries) {
            int total = entry.stream().mapToInt(Piece::lines).sum();
            if (used > 0 && total <= LINES_PER_PAGE && used + 1 + total > LINES_PER_PAGE) {
                pages.add(page);
                page = new ArrayList<>();
                used = 0;
            }
            if (used > 0 && used < LINES_PER_PAGE) {
                page.add(new Piece<>(blank, 1));
                used++;
            }
            for (Piece<T> piece : entry) {
                if (used > 0 && used + piece.lines() > LINES_PER_PAGE) {
                    pages.add(page);
                    page = new ArrayList<>();
                    used = 0;
                }
                page.add(piece);
                used += piece.lines();
            }
            if (pages.size() >= MAX_PAGES) {
                return new Pages<>(List.copyOf(pages.subList(0, MAX_PAGES)), true);
            }
        }
        if (!page.isEmpty()) {
            pages.add(page);
        }
        return new Pages<>(pages, false);
    }
}
