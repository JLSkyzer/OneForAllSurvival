package dev.oneforallsurvival.medical.client;

/**
 * Où dessiner le repère d'un blessé à l'écran (lot M2, tâche 4), pur : la position du blessé en coordonnées de découpage
 * (le point passé par les matrices de la vue et de la projection du dernier rendu du monde) devient un point de
 * l'interface. Dans le champ : le point lui-même, ramené dans les marges. Hors du champ (sur les côtés, au-dessus,
 * au-dessous ou derrière soi) : le point du bord de l'écran qui est dans sa direction, avec l'angle de la flèche qui y
 * mène, à la manière d'une mini-carte. Testé sans le jeu ({@code MarkerProjectionTest}).
 */
public final class MarkerProjection {

    /** Où mettre l'icône : {@code onScreen} vrai, le blessé est dans le champ ; {@code angle} : sens de la flèche (radians, 0 = droite, vers le bas positif). */
    public record Placement(boolean onScreen, int x, int y, double angle) {}

    private MarkerProjection() {}

    /**
     * @param clipX abscisse en coordonnées de découpage (avant la division par {@code clipW})
     * @param clipY ordonnée (vers le haut)
     * @param clipW profondeur : positive devant la caméra, négative ou nulle derrière
     * @param margin distance gardée entre l'icône et le bord de l'écran
     */
    public static Placement place(double clipX, double clipY, double clipW, int width, int height, int margin) {
        return place(clipX, clipY, clipW, width, height, margin, margin);
    }

    /**
     * Comme {@link #place(double, double, double, int, int, int)}, avec un bas plus haut que les autres marges : sous
     * {@code bottomMargin} se trouvent la barre d'objets, les cœurs et la faim, que l'icône ne doit pas couvrir (revue
     * du 2026-12-09 : un repère « derrière soi » se posait sur la barre d'objets).
     */
    public static Placement place(double clipX, double clipY, double clipW, int width, int height, int margin,
            int bottomMargin) {
        double halfW = width / 2.0;
        double halfH = height / 2.0;
        if (clipW > 1e-6) {
            double nx = clipX / clipW;
            double ny = clipY / clipW;
            if (Math.abs(nx) <= 1.0 && Math.abs(ny) <= 1.0) {
                int px = (int) Math.round(halfW + nx * halfW);
                int py = (int) Math.round(halfH - ny * halfH);
                return new Placement(true, clamp(px, margin, width - margin),
                        clamp(py, margin, height - bottomMargin), 0);
            }
        }
        // Hors du champ : la direction vers le blessé sur l'écran, celle de son décalage latéral (droite, haut) vu de la
        // caméra, devant comme derrière soi (on se retourne du côté où il se trouve).
        double dx = clipX;
        double dy = -clipY;
        // Les coordonnées de découpage ne sont pas des pixels : on les met à l'échelle de l'écran.
        double px = dx * halfW;
        double py = dy * halfH;
        if (Math.abs(px) < 1e-9 && Math.abs(py) < 1e-9) {
            // Pile derrière soi : le bas de l'écran, au milieu.
            px = 0;
            py = 1;
        }
        // Le rectangle utile va des marges au bas réservé ; le centre de l'écran n'en est pas le milieu.
        double reachX = Math.max(1.0, halfW - margin);
        double reachY = Math.max(1.0, py < 0 ? halfH - margin : height - bottomMargin - halfH);
        double t = Math.min(Math.abs(px) < 1e-9 ? Double.MAX_VALUE : reachX / Math.abs(px),
                Math.abs(py) < 1e-9 ? Double.MAX_VALUE : reachY / Math.abs(py));
        int x = (int) Math.round(halfW + px * t);
        int y = (int) Math.round(halfH + py * t);
        return new Placement(false, clamp(x, margin, width - margin), clamp(y, margin, height - bottomMargin),
                Math.atan2(py, px));
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(Math.max(min, max), value));
    }
}
