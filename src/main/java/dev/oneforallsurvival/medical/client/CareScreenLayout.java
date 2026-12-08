package dev.oneforallsurvival.medical.client;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToIntFunction;
import javax.annotation.Nullable;

/**
 * La mise en page de l'écran de soin (lot M1, tâche 4), pure : panneau, en-tête (titre, patient, objet, durée),
 * silhouette des huit parties à gauche, une ligne par partie à droite (nom, vie, état), consigne et barre d'avancement
 * en bas. Testée sans le jeu ({@code CareScreenLayoutTest}) : zones cliquables disjointes, libellés tenus à 320 x 240.
 */
public final class CareScreenLayout {

    public static final String KEY_TITLE = "screen.oneforallsurvival.care.title";
    public static final String KEY_PATIENT = "screen.oneforallsurvival.care.patient";
    public static final String KEY_SELF = "screen.oneforallsurvival.care.self";
    public static final String KEY_DURATION = "screen.oneforallsurvival.care.duration";
    public static final String KEY_STABILIZED = "screen.oneforallsurvival.care.stabilized";
    public static final String KEY_INTACT = "screen.oneforallsurvival.care.intact";
    public static final String KEY_HEALTH = "screen.oneforallsurvival.care.health";
    public static final String KEY_HINT_CHOOSE = "screen.oneforallsurvival.care.hint.choose";
    public static final String KEY_HINT_WAIT = "screen.oneforallsurvival.care.hint.wait";
    public static final String KEY_HINT_RUNNING = "screen.oneforallsurvival.care.hint.running";
    public static final String KEY_HINT_WHOLE = "screen.oneforallsurvival.care.hint.whole";
    public static final String KEY_HINT_CANCEL = "screen.oneforallsurvival.care.hint.cancel";

    /** L'ordre des lignes : de la tête aux pieds, gauche avant droite. */
    public static final List<EnumPlayerPart> ORDER = List.of(EnumPlayerPart.HEAD, EnumPlayerPart.BODY,
            EnumPlayerPart.LEFT_ARM, EnumPlayerPart.RIGHT_ARM, EnumPlayerPart.LEFT_LEG, EnumPlayerPart.RIGHT_LEG,
            EnumPlayerPart.LEFT_FOOT, EnumPlayerPart.RIGHT_FOOT);

    /** Écart entre la consigne et « Échap : renoncer », sur la même ligne. */
    public static final int HINT_GAP = 8;
    /** Plancher de lisibilité d'un texte rétréci (leçon du 2026-11-24). */
    public static final float MIN_SCALE = 0.75f;

    static final int MARGIN = 4;
    static final int MAX_WIDTH = 320;
    static final int PAD = 7;
    /** Haut de la zone du corps sous le bord du panneau : titre, patient, objet, filet. */
    static final int BODY_TOP = 55;
    /** Bas du panneau sous la zone du corps : consigne, barre, marge. */
    static final int FOOTER = 32;
    static final int NAME_WIDTH = 76;
    static final int BAR_WIDTH = 40;
    static final int DURATION_WIDTH = 72;

    private CareScreenLayout() {}

    /** Un rectangle demi-ouvert : {@code [x, x + w[ × [y, y + h[}. */
    public record Box(int x, int y, int w, int h) {

        public boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }

        public boolean intersects(Box o) {
            return x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h;
        }

        public boolean inside(Box o) {
            return x >= o.x && y >= o.y && x + w <= o.x + o.w && y + h <= o.y + o.h;
        }
    }

    /** La ligne d'une partie : toute la ligne (cliquable), son nom, sa barre de vie, son état (grisée). */
    public record Row(Box zone, Box name, Box bar, Box status) {
    }

    /**
     * Tout l'écran.
     *
     * @param scale pixels d'interface par unité de la silhouette (un corps de joueur fait 16 x 32 unités)
     */
    public record Layout(Box panel, Box title, Box patient, Box itemIcon, Box itemName, Box duration,
            Map<EnumPlayerPart, Box> figure, Map<EnumPlayerPart, Row> rows, Box hint, Box bar, int scale) {

        /** La partie sous ce point (silhouette ou ligne), ou nulle. */
        @Nullable
        public EnumPlayerPart partAt(double x, double y) {
            for (EnumPlayerPart p : ORDER) {
                if (figure.get(p).contains(x, y) || rows.get(p).zone().contains(x, y)) {
                    return p;
                }
            }
            return null;
        }
    }

    /** La mise en page pour une interface de {@code width} x {@code height} pixels (à l'échelle). */
    public static Layout compute(int width, int height) {
        int pw = Math.min(width - 2 * MARGIN, MAX_WIDTH);
        int maxHeight = height - 2 * MARGIN;
        int scale = 3;
        for (int s = 5; s > 3; s--) {
            if (BODY_TOP + 32 * s + FOOTER <= maxHeight) {
                scale = s;
                break;
            }
        }
        int rowH = 4 * scale;
        int bodyH = 32 * scale;
        int ph = BODY_TOP + bodyH + FOOTER;
        int px = (width - pw) / 2;
        int py = Math.max(MARGIN, (height - ph) / 2);
        Box panel = new Box(px, py, pw, ph);
        int inner = pw - 2 * PAD;
        int left = px + PAD;

        Box title = new Box(left + 12, py + PAD, inner - 12, 10);
        Box patient = new Box(left, py + 19, inner, 10);
        Box itemIcon = new Box(left, py + 31, 16, 16);
        Box duration = new Box(px + pw - PAD - DURATION_WIDTH, py + 35, DURATION_WIDTH, 10);
        Box itemName = new Box(left + 20, py + 35, duration.x() - 4 - (left + 20), 10);

        int top = py + BODY_TOP;
        Map<EnumPlayerPart, Box> figure = new EnumMap<>(EnumPlayerPart.class);
        // Vu de dos, comme soi-même : le bras gauche à gauche. Unités d'un corps de joueur ; un pixel d'écart.
        unit(figure, EnumPlayerPart.HEAD, left, top, scale, 4, 0, 8, 8);
        unit(figure, EnumPlayerPart.LEFT_ARM, left, top, scale, 0, 8, 4, 12);
        unit(figure, EnumPlayerPart.BODY, left, top, scale, 4, 8, 8, 12);
        unit(figure, EnumPlayerPart.RIGHT_ARM, left, top, scale, 12, 8, 4, 12);
        unit(figure, EnumPlayerPart.LEFT_LEG, left, top, scale, 4, 20, 4, 8);
        unit(figure, EnumPlayerPart.RIGHT_LEG, left, top, scale, 8, 20, 4, 8);
        unit(figure, EnumPlayerPart.LEFT_FOOT, left, top, scale, 4, 28, 4, 4);
        unit(figure, EnumPlayerPart.RIGHT_FOOT, left, top, scale, 8, 28, 4, 4);

        int listX = left + 16 * scale + 12;
        int listW = px + pw - PAD - listX;
        Map<EnumPlayerPart, Row> rows = new EnumMap<>(EnumPlayerPart.class);
        for (int i = 0; i < ORDER.size(); i++) {
            int y = top + i * rowH;
            Box zone = new Box(listX, y, listW, rowH - 1);
            int ty = y + (rowH - 1 - 9) / 2;
            Box name = new Box(listX + 3, ty, NAME_WIDTH, 9);
            Box bar = new Box(name.x() + NAME_WIDTH + 4, y + (rowH - 1 - 5) / 2, BAR_WIDTH, 5);
            int statusX = bar.x() + BAR_WIDTH + 5;
            Box status = new Box(statusX, ty, listX + listW - 2 - statusX, 9);
            rows.put(ORDER.get(i), new Row(zone, name, bar, status));
        }

        int bottom = py + ph;
        Box bar = new Box(left, bottom - PAD - 8, inner, 8);
        Box hint = new Box(left, bar.y() - 3 - 10, inner, 10);
        return new Layout(panel, title, patient, itemIcon, itemName, duration, Map.copyOf(figure), Map.copyOf(rows),
                hint, bar, scale);
    }

    private static void unit(Map<EnumPlayerPart, Box> out, EnumPlayerPart part, int left, int top, int s, int ux,
            int uy, int uw, int uh) {
        out.put(part, new Box(left + ux * s, top + uy * s, uw * s - 1, uh * s - 1));
    }

    /** Le texte coupé par « … » pour tenir en {@code width} pixels ; entier s'il tient ; vide sans place. */
    public static String cut(String text, int width, ToIntFunction<String> font) {
        if (width <= 0) {
            return "";
        }
        if (font.applyAsInt(text) <= width) {
            return text;
        }
        String dots = "…";
        for (int n = text.length() - 1; n > 0; n--) {
            String shown = text.substring(0, n) + dots;
            if (font.applyAsInt(shown) <= width) {
                return shown;
            }
        }
        return font.applyAsInt(dots) <= width ? dots : "";
    }

    /** L'échelle d'un texte de {@code textWidth} pixels pour tenir en {@code width}, entre 0,75 et 1. */
    public static float itemScale(int textWidth, int width) {
        if (textWidth <= width || textWidth <= 0) {
            return 1f;
        }
        return Math.max(MIN_SCALE, (float) width / textWidth);
    }

    /** Une durée en tics, en secondes à une décimale au plus, avec ce séparateur. */
    public static String seconds(int ticks, char separator) {
        return decimal(ticks / 20f, separator);
    }

    /** Des points de partie en cœurs (deux points par cœur), à une décimale au plus. */
    public static String hearts(float points, char separator) {
        return decimal(points / 2f, separator);
    }

    private static String decimal(float value, char separator) {
        float rounded = Math.round(value * 10f) / 10f;
        if (rounded == Math.rint(rounded)) {
            return Integer.toString((int) rounded);
        }
        return String.format(Locale.ROOT, "%.1f", rounded).replace('.', separator);
    }

    /** La clé du nom d'une partie. */
    public static String partKey(EnumPlayerPart part) {
        return "oneforallsurvival.care.part." + part.name().toLowerCase(Locale.ROOT);
    }
}
