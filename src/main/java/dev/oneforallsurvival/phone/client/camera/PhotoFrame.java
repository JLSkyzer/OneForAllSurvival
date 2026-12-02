package dev.oneforallsurvival.phone.client.camera;

/**
 * La taille et la réduction d'une capture (lot T4, tâche 12), règle pure : la photo a <b>la résolution de l'écran du
 * joueur</b> (le tampon du monde, sans recadrage : le viseur cadre toute la fenêtre) ; seul un écran plus grand que les
 * plafonds réglables ({@code photoMaxWidth} x {@code photoMaxHeight}) est réduit, proportionnellement, par moyenne de
 * zone. Une image plus petite que les plafonds n'est jamais agrandie. Aucune classe du jeu ici : tourne sur un fil à
 * part.
 */
public final class PhotoFrame {

    private PhotoFrame() {}

    /** Une image source : des pixels RVB, lus un à un (le tampon du jeu, ou un tableau d'essai). */
    public interface Pixels {
        int width();

        int height();

        /** Le pixel (x, y) en {@code 0xRRGGBB}. */
        int rgb(int x, int y);
    }

    /** Une taille en pixels. */
    public record Size(int width, int height) {
        public boolean empty() {
            return width <= 0 || height <= 0;
        }
    }

    /**
     * La taille de la photo d'un écran de {@code width} x {@code height} : la même s'il tient dans les plafonds, sinon
     * réduite à l'échelle commune la plus forte (rapport conservé, arrondi, au moins 1 pixel). Vide si l'écran n'a pas
     * de surface ou si un plafond est nul.
     */
    public static Size fit(int width, int height, int maxWidth, int maxHeight) {
        if (width <= 0 || height <= 0 || maxWidth <= 0 || maxHeight <= 0) {
            return new Size(0, 0);
        }
        if (width <= maxWidth && height <= maxHeight) {
            return new Size(width, height);
        }
        // Échelle = min(maxW / w, maxH / h), en entiers : on garde le côté qui contraint, l'autre suit.
        if ((long) maxWidth * height <= (long) maxHeight * width) {
            int h = (int) Math.max(1, Math.round((double) height * maxWidth / width));
            return new Size(maxWidth, Math.min(h, maxHeight));
        }
        int w = (int) Math.max(1, Math.round((double) width * maxHeight / height));
        return new Size(Math.min(w, maxWidth), maxHeight);
    }

    /**
     * Rend l'image à la taille {@code target} : copie telle quelle si la taille est celle de la source, sinon chaque
     * pixel de sortie est la moyenne des pixels source qu'il couvre (au moins un). {@code 0xRRGGBB}, ligne après ligne ;
     * {@code null} si la source ou la cible n'a pas de surface.
     */
    public static int[] reduce(Pixels source, Size target) {
        int sw = source.width();
        int sh = source.height();
        if (sw <= 0 || sh <= 0 || target.empty() || target.width() > sw || target.height() > sh) {
            return null;
        }
        int tw = target.width();
        int th = target.height();
        int[] out = new int[tw * th];
        for (int y = 0; y < th; y++) {
            int y0 = (int) ((long) y * sh / th);
            int y1 = Math.max(y0 + 1, (int) ((long) (y + 1) * sh / th));
            for (int x = 0; x < tw; x++) {
                int x0 = (int) ((long) x * sw / tw);
                int x1 = Math.max(x0 + 1, (int) ((long) (x + 1) * sw / tw));
                long r = 0;
                long g = 0;
                long b = 0;
                int n = 0;
                for (int sy = y0; sy < y1; sy++) {
                    for (int sx = x0; sx < x1; sx++) {
                        int p = source.rgb(Math.min(sx, sw - 1), Math.min(sy, sh - 1));
                        r += (p >> 16) & 0xFF;
                        g += (p >> 8) & 0xFF;
                        b += p & 0xFF;
                        n++;
                    }
                }
                out[y * tw + x] = ((int) (r / n) << 16) | ((int) (g / n) << 8) | (int) (b / n);
            }
        }
        return out;
    }

    /** Un tableau de pixels {@code 0xRRGGBB} comme source (essais). */
    public static Pixels of(int[] rgb, int width, int height) {
        if (rgb == null || width <= 0 || height <= 0 || (long) width * height != rgb.length) {
            throw new IllegalArgumentException("tableau de pixels incohérent");
        }
        return new Pixels() {
            @Override
            public int width() {
                return width;
            }

            @Override
            public int height() {
                return height;
            }

            @Override
            public int rgb(int x, int y) {
                return rgb[y * width + x] & 0xFFFFFF;
            }
        };
    }
}
