package dev.oneforallsurvival.medical.record.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * La mise en page de l'écran du dossier (lot M3, tâche 7), sans Minecraft : les boîtes selon la taille de l'interface, et
 * les lignes du dossier coupées à la largeur de la liste. Rien n'est abrégé : un texte trop long passe à la ligne.
 */
public final class RecordLayout {

    /** Hauteur d'une rangée de la liste. */
    public static final int ROW = 10;
    /** Retrait du texte d'une ligne sous son en-tête (jour, date, auteur). */
    public static final int INDENT = 6;

    private RecordLayout() {}

    public record Box(int x, int y, int w, int h) {
        public boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    /**
     * @param list    la cuvette des lignes ; le texte y tient dans {@link #textWidth()}
     * @param bar     la barre de défilement
     * @param field   le champ de note ; nul pour une copie
     * @param add     « Ajouter la note » ; nul pour une copie
     * @param copy    « Remettre une copie » ; nul pour une copie
     * @param report  « Constat » (lot P4) ; nul pour une copie
     * @param newer   page précédente (plus récentes) ; nul pour une copie
     * @param older   page suivante (plus anciennes) ; nul pour une copie
     */
    public record Layout(Box panel, Box title, Box subtitle, Box list, Box bar, Box notice, Box field, Box add,
            Box copy, Box report, Box newer, Box older) {

        /** Largeur offerte au texte d'une rangée (marges de la cuvette ôtées). */
        public int textWidth() {
            return list.w() - 8;
        }

        public int visibleRows() {
            return (list.h() - 4) / ROW;
        }
    }

    /** Une rangée affichée : un en-tête, ou un morceau du texte d'une ligne. */
    public record Row(boolean header, String text) {}

    /** Une ligne du dossier avant coupe : son en-tête et son texte. */
    public record Entry(String header, String text) {}

    public static Layout compute(int width, int height, boolean readOnly) {
        int w = Math.min(width - 8, 360);
        int h = Math.min(height - 8, 240);
        int x = (width - w) / 2;
        int y = (height - h) / 2;
        int inner = w - 16;
        Box title = new Box(x + 8, y + 7, inner, 9);
        Box subtitle = new Box(x + 8, y + 18, inner, 9);
        int bottom = y + h - 7;
        Box field = null;
        Box add = null;
        Box copy = null;
        Box report = null;
        Box newer = null;
        Box older = null;
        int listBottom;
        if (readOnly) {
            listBottom = bottom - 13;
        } else {
            int buttons = bottom - 16;
            int pager = 18;
            older = new Box(x + 8 + inner - pager, buttons, pager, 16);
            newer = new Box(older.x() - pager - 2, buttons, pager, 16);
            int room = newer.x() - 6 - (x + 8);
            int half = (room - 4) / 2;
            add = new Box(x + 8, buttons, half, 16);
            copy = new Box(x + 8 + half + 4, buttons, room - half - 4, 16);
            // Le constat d'agression (lot P4) : à droite du champ de note, pour ne pas serrer les trois boutons du bas.
            int reportW = 50;
            field = new Box(x + 8, buttons - 19, inner - reportW - 4, 16);
            report = new Box(x + 8 + inner - reportW, buttons - 19, reportW, 16);
            listBottom = field.y() - 13;
        }
        Box list = new Box(x + 8, y + 31, inner - 7, listBottom - (y + 31));
        Box bar = new Box(list.x() + list.w() + 2, list.y(), 5, list.h());
        Box notice = new Box(x + 8, listBottom + 2, inner, 9);
        return new Layout(new Box(x, y, w, h), title, subtitle, list, bar, notice, field, add, copy, report, newer, older);
    }

    /** Les rangées de ces lignes à cette largeur : en-tête, puis texte en retrait, sans rien abréger. */
    public static List<Row> rows(List<Entry> entries, int width, ToIntFunction<String> measure) {
        List<Row> rows = new ArrayList<>();
        for (Entry e : entries) {
            wrap(e.header(), width, measure).forEach(t -> rows.add(new Row(true, t)));
            wrap(e.text(), width - INDENT, measure).forEach(t -> rows.add(new Row(false, t)));
        }
        return rows;
    }

    /** Coupe aux espaces ; un mot plus large que la ligne se coupe entre deux caractères. */
    public static List<String> wrap(String text, int width, ToIntFunction<String> measure) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (word.isEmpty()) {
                continue;
            }
            String longer = line.isEmpty() ? word : line + " " + word;
            if (measure.applyAsInt(longer) <= width) {
                line.setLength(0);
                line.append(longer);
                continue;
            }
            if (!line.isEmpty()) {
                out.add(line.toString());
                line.setLength(0);
            }
            String rest = word;
            while (measure.applyAsInt(rest) > width && rest.length() > 1) {
                int cut = 1;
                while (cut < rest.length() && measure.applyAsInt(rest.substring(0, cut + 1)) <= width) {
                    cut++;
                }
                if (cut > 1 && Character.isHighSurrogate(rest.charAt(cut - 1))) {
                    cut--;
                }
                out.add(rest.substring(0, cut));
                rest = rest.substring(cut);
            }
            line.append(rest);
        }
        if (!line.isEmpty()) {
            out.add(line.toString());
        }
        return out;
    }
}
