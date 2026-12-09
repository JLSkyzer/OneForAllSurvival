package dev.oneforallsurvival.medical.client;

import java.util.List;

/**
 * Écarte les repères d'écran qui se recouvrent (revue des lots M1 et M2, 09/12/2026) : à vingt blessés, les icônes
 * et les noms collés au même bord s'empilaient jusqu'à ne plus se lire. Chaque repère est une boîte (l'icône et son
 * texte) ; une boîte qui touche une boîte déjà placée est décalée au plus près, sans sortir de la zone permise. Pur, testé sans le jeu ({@code MarkerSpacingTest}).
 */
public final class MarkerSpacing {

    /** Le nombre de repères dessinés : les plus proches ; au-delà, l'écran ne s'y retrouverait plus. */
    public static final int MAX_DRAWN = 8;

    private static final int STEP = 3;
    private static final int MAX_RADIUS = 330;

    private MarkerSpacing() {}

    /** Une boîte : coin haut gauche, largeur et hauteur ; {@code dx} et {@code dy} : le déplacement que l'écart lui a donné. */
    public static final class Box {
        public final int x;
        public final int y;
        public final int w;
        public final int h;
        private int dx;
        private int dy;

        public Box(int x, int y, int w, int h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        public int dx() {
            return dx;
        }

        public int dy() {
            return dy;
        }

        int left() {
            return x + dx;
        }

        int top() {
            return y + dy;
        }

        int right() {
            return x + dx + w;
        }

        int bottom() {
            return y + dy + h;
        }
    }

    /**
     * Place les boîtes l'une après l'autre, dans l'ordre (les plus importantes d'abord : les plus proches) : une boîte
     * qui touche une boîte déjà placée prend le plus petit décalage libre, cherché en anneaux de plus en plus larges
     * autour de sa place, dans le rectangle {@code [minX, maxX] x [minY, maxY]}. Rend vrai si toutes ont trouvé une
     * place libre (faux quand la zone est trop petite ; celles qui n'en ont pas gardent leur place).
     */
    public static boolean separate(List<Box> boxes, int minX, int minY, int maxX, int maxY) {
        boolean all = true;
        for (int i = 0; i < boxes.size(); i++) {
            Box box = boxes.get(i);
            keep(box, minX, minY, maxX, maxY);
            if (free(box, boxes, i)) {
                continue;
            }
            int baseX = box.dx;
            int baseY = box.dy;
            boolean found = false;
            for (int r = STEP; r <= MAX_RADIUS && !found; r += STEP) {
                for (int k = -r; k <= r && !found; k += STEP) {
                    // Les deux côtés verticaux de l'anneau d'abord (la pile au bord s'étale en hauteur), puis les autres.
                    found = tryAt(box, boxes, i, baseX + k, baseY - r, minX, minY, maxX, maxY)
                            || tryAt(box, boxes, i, baseX + k, baseY + r, minX, minY, maxX, maxY)
                            || tryAt(box, boxes, i, baseX - r, baseY + k, minX, minY, maxX, maxY)
                            || tryAt(box, boxes, i, baseX + r, baseY + k, minX, minY, maxX, maxY);
                }
            }
            if (!found) {
                box.dx = baseX;
                box.dy = baseY;
                all = false;
            }
        }
        return all;
    }

    private static boolean tryAt(Box box, List<Box> boxes, int index, int dx, int dy, int minX, int minY, int maxX,
            int maxY) {
        box.dx = dx;
        box.dy = dy;
        return box.left() >= minX && box.right() <= maxX && box.top() >= minY && box.bottom() <= maxY
                && free(box, boxes, index);
    }

    /** Vrai si cette boîte ne touche aucune des boîtes déjà placées (celles qui la précèdent). */
    private static boolean free(Box box, List<Box> boxes, int index) {
        for (int j = 0; j < index; j++) {
            Box other = boxes.get(j);
            if (Math.min(box.right(), other.right()) > Math.max(box.left(), other.left())
                    && Math.min(box.bottom(), other.bottom()) > Math.max(box.top(), other.top())) {
                return false;
            }
        }
        return true;
    }

    private static void keep(Box b, int minX, int minY, int maxX, int maxY) {
        if (b.left() < minX) {
            b.dx += minX - b.left();
        }
        if (b.right() > maxX) {
            b.dx -= b.right() - maxX;
        }
        if (b.top() < minY) {
            b.dy += minY - b.top();
        }
        if (b.bottom() > maxY) {
            b.dy -= b.bottom() - maxY;
        }
    }
}
