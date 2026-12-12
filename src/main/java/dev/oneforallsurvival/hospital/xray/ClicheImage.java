package dev.oneforallsurvival.hospital.xray;

import dev.oneforallsurvival.hospital.xray.XrayRules.Mark;
import java.util.Arrays;

/**
 * L'image d'un cliché (lot M5, tâche 5), tirée de ses seules marques : une plaque de verre rétroéclairée (le
 * négatoscope), un film sombre au milieu, un patient en négatif (silhouette, os) et une marque rouge sur chaque fracture,
 * celle qui était cachée au patient entourée d'un halo rose, la fracture ouverte d'une écharde. Pure et déterministe :
 * ni le nom, ni la date, ni aucun identifiant n'entrent dans les pixels, deux clichés aux mêmes marques sont jumeaux.
 *
 * <p>Sans courant ({@code powered} faux) la plaque est éteinte : un aplat sombre, identique pour tous les clichés, où
 * rien ne se lit. Les pixels sont en ARGB, ligne par ligne, du haut à gauche ; la zone du film est
 * {@code FILM_X..FILM_X+FILM_W-1} sur toute la hauteur, le reste est la plaque lumineuse.
 */
public final class ClicheImage {

    /** Largeur de la plaque du négatoscope (le verre éclairé), en pixels de l'image. */
    public static final int WIDTH = 44;
    /** Hauteur de la plaque et du film, en pixels de l'image. */
    public static final int HEIGHT = 40;
    /** Colonne où commence le film. */
    public static final int FILM_X = 10;
    /** Largeur du film. */
    public static final int FILM_W = 24;

    static final int PANEL = 0xFFCFE6F2;
    static final int PANEL_EDGE = 0xFFAFCBD8;
    static final int FILM = 0xFF16242F;
    static final int FILM_EDGE = 0xFF0C161E;
    static final int FLESH = 0xFF24394C;
    static final int BONE = 0xFFDCE8EE;
    static final int BONE_SHADE = 0xFF9FB4C0;
    static final int SOCKET = 0xFF0C161E;
    static final int RED = 0xFFE0382B;
    static final int RED_DARK = 0xFF8E1A12;
    static final int HALO = 0xFFFFC4BA;
    static final int OFF_PANEL = 0xFF1D2124;
    static final int OFF_FILM = 0xFF14181A;

    private ClicheImage() {}

    /** Une zone de fracture : le centre de l'os et la demi-largeur du trait rouge. */
    private record Zone(int cx, int cy, int half) {}

    private static Zone zone(String part) {
        return switch (part) {
            case "head" -> new Zone(22, 2, 4);
            case "body" -> new Zone(22, 17, 6);
            case "left_arm" -> new Zone(30, 20, 2);
            case "right_arm" -> new Zone(13, 20, 2);
            case "left_leg" -> new Zone(25, 32, 2);
            case "right_leg" -> new Zone(18, 32, 2);
            case "left_foot" -> new Zone(25, 37, 3);
            case "right_foot" -> new Zone(18, 37, 3);
            default -> null;
        };
    }

    /** Les pixels (ARGB) de ce cliché, {@link #WIDTH} sur {@link #HEIGHT}. */
    public static int[] pixels(ClicheData data, boolean powered) {
        int[] image = new int[WIDTH * HEIGHT];
        if (!powered) {
            Arrays.fill(image, OFF_PANEL);
            rect(image, FILM_X, 0, FILM_X + FILM_W - 1, HEIGHT - 1, OFF_FILM);
            return image;
        }
        Arrays.fill(image, PANEL);
        rect(image, 0, 0, WIDTH - 1, 0, PANEL_EDGE);
        rect(image, 0, HEIGHT - 1, WIDTH - 1, HEIGHT - 1, PANEL_EDGE);
        rect(image, 0, 0, 0, HEIGHT - 1, PANEL_EDGE);
        rect(image, WIDTH - 1, 0, WIDTH - 1, HEIGHT - 1, PANEL_EDGE);
        film(image);
        silhouette(image);
        skeleton(image);
        for (Mark mark : data.marks()) {
            Zone zone = zone(mark.part());
            if (zone != null) {
                mark(image, zone, mark);
            }
        }
        return image;
    }

    private static void film(int[] image) {
        int x1 = FILM_X + FILM_W - 1;
        rect(image, FILM_X, 0, x1, HEIGHT - 1, FILM);
        rect(image, FILM_X, 0, x1, 0, FILM_EDGE);
        rect(image, FILM_X, HEIGHT - 1, x1, HEIGHT - 1, FILM_EDGE);
        rect(image, FILM_X, 0, FILM_X, HEIGHT - 1, FILM_EDGE);
        rect(image, x1, 0, x1, HEIGHT - 1, FILM_EDGE);
        // Le coin coupé du film, en haut à droite, rendu à la plaque.
        for (int i = 0; i < 3; i++) {
            rect(image, x1 - 2 + i, 0, x1 - 2 + i, 2 - i, PANEL);
        }
    }

    private static void silhouette(int[] image) {
        ellipse(image, 22, 5, 6, 6, FLESH);
        rect(image, 20, 11, 23, 12, FLESH);
        rect(image, 15, 12, 29, 28, FLESH);
        rect(image, 12, 13, 15, 28, FLESH);
        rect(image, 29, 13, 32, 28, FLESH);
        rect(image, 17, 29, 20, 36, FLESH);
        rect(image, 24, 29, 27, 36, FLESH);
        rect(image, 15, 36, 21, 38, FLESH);
        rect(image, 23, 36, 29, 38, FLESH);
    }

    private static void skeleton(int[] image) {
        // Crâne, orbites, mâchoire.
        ellipse(image, 22, 5, 4, 4, BONE);
        rect(image, 20, 5, 20, 6, SOCKET);
        rect(image, 24, 5, 24, 6, SOCKET);
        rect(image, 20, 9, 24, 9, BONE_SHADE);
        // Colonne, côtes, bassin.
        rect(image, 21, 11, 22, 27, BONE);
        rect(image, 22, 11, 22, 27, BONE_SHADE);
        for (int y = 13; y <= 21; y += 2) {
            rect(image, 17, y, 27, y, BONE);
            rect(image, 27, y, 27, y, BONE_SHADE);
        }
        rect(image, 17, 25, 27, 26, BONE);
        rect(image, 18, 27, 26, 28, BONE_SHADE);
        // Épaules et bras.
        rect(image, 14, 13, 30, 13, BONE);
        rect(image, 13, 13, 14, 26, BONE);
        rect(image, 14, 13, 14, 26, BONE_SHADE);
        rect(image, 29, 13, 30, 26, BONE);
        rect(image, 30, 13, 30, 26, BONE_SHADE);
        // Jambes et pieds.
        rect(image, 18, 29, 19, 35, BONE);
        rect(image, 19, 29, 19, 35, BONE_SHADE);
        rect(image, 24, 29, 25, 35, BONE);
        rect(image, 25, 29, 25, 35, BONE_SHADE);
        rect(image, 16, 36, 20, 37, BONE);
        rect(image, 23, 36, 27, 37, BONE);
    }

    /** Le trait d'une fracture : une fissure rouge en zigzag en travers de l'os ; halo si cachée, écharde si ouverte. */
    private static void mark(int[] image, Zone zone, Mark mark) {
        if (mark.hidden()) {
            for (int dx = -zone.half() - 1; dx <= zone.half() + 1; dx++) {
                put(image, zone.cx() + dx, zone.cy() - 2, HALO);
                put(image, zone.cx() + dx, zone.cy() + 3, HALO);
            }
            put(image, zone.cx() - zone.half() - 1, zone.cy() - 1, HALO);
            put(image, zone.cx() + zone.half() + 1, zone.cy() + 2, HALO);
        }
        for (int dx = -zone.half(); dx <= zone.half(); dx++) {
            put(image, zone.cx() + dx, zone.cy() + ((dx & 1) == 0 ? 0 : 1), RED);
        }
        if (mark.kind() == XrayRules.Kind.OPEN_FRACTURE) {
            put(image, zone.cx(), zone.cy() - 1, RED);
            put(image, zone.cx(), zone.cy() - 2, RED);
            put(image, zone.cx() + 1, zone.cy() + 2, RED_DARK);
            put(image, zone.cx() + 1, zone.cy() + 3, RED_DARK);
        }
    }

    private static void put(int[] image, int x, int y, int color) {
        if (x >= 0 && x < WIDTH && y >= 0 && y < HEIGHT) {
            image[y * WIDTH + x] = color;
        }
    }

    private static void rect(int[] image, int x0, int y0, int x1, int y1, int color) {
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                put(image, x, y, color);
            }
        }
    }

    private static void ellipse(int[] image, int cx, int cy, int rx, int ry, int color) {
        for (int y = cy - ry; y <= cy + ry; y++) {
            for (int x = cx - rx; x <= cx + rx; x++) {
                double dx = (x - cx) / (double) rx;
                double dy = (y - cy) / (double) ry;
                if (dx * dx + dy * dy <= 1.0) {
                    put(image, x, y, color);
                }
            }
        }
    }
}
