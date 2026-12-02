package dev.oneforallsurvival.phone.client;

import dev.oneforallsurvival.client.web.WebScreen.Rect;

/**
 * Les règles pures de l'appli « Photos » du repli (lot T4, tâche 6) : quelle photo on regarde, où elle se dessine. Le repli
 * montre une photo à la fois (la plus récente d'abord) avec « Précédente » et « Suivante », au lieu de la grille de la
 * page : un écran Minecraft de 320 x 240 n'a pas la place de vignettes lisibles.
 */
final class PhoneFallbackPhotos {

    private PhoneFallbackPhotos() {}

    /** Le rang visé : {@code index} déplacé de {@code delta} dans une liste de {@code size}, sans boucler. */
    static int step(int index, int delta, int size) {
        if (size <= 0) {
            return 0;
        }
        return Math.max(0, Math.min(size - 1, index + delta));
    }

    /** Le rang ramené dans la liste (après un retrait, une galerie plus courte). */
    static int clamp(int index, int size) {
        return step(index, 0, size);
    }

    /** « Suivante » existe-t-elle ? « Précédente » ? */
    static boolean hasNext(int index, int size) {
        return index + 1 < size;
    }

    static boolean hasPrevious(int index, int size) {
        return index > 0 && size > 0;
    }

    /**
     * Le plus grand rectangle de la forme de l'image ({@code imageWidth} x {@code imageHeight}) qui tient dans {@code area},
     * centré, sans agrandir au-delà de l'entier inférieur ; un rectangle vide si rien ne tient.
     */
    static Rect fit(Rect area, int imageWidth, int imageHeight) {
        if (area.width() <= 0 || area.height() <= 0 || imageWidth <= 0 || imageHeight <= 0) {
            return new Rect(area.x(), area.y(), 0, 0);
        }
        double scale = Math.min(area.width() / (double) imageWidth, area.height() / (double) imageHeight);
        int w = Math.max(1, (int) Math.floor(imageWidth * scale));
        int h = Math.max(1, (int) Math.floor(imageHeight * scale));
        return new Rect(area.x() + (area.width() - w) / 2, area.y() + (area.height() - h) / 2, w, h);
    }
}
