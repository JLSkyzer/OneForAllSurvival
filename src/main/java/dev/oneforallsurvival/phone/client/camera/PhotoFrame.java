package dev.oneforallsurvival.phone.client.camera;

/**
 * Le cadrage et la réduction d'une capture (lot T4, tâche 5), règle pure : le monde lu dans le tampon du jeu est recadré
 * en 16:9 au centre, puis réduit à {@value #WIDTH} x {@value #HEIGHT} par moyenne de zone. Le viseur dessine le même
 * cadrage ({@link #crop}) : ce que le joueur voit dans le cadre est ce qui part. Aucune classe du jeu ici : tourne sur un
 * fil à part.
 */
public final class PhotoFrame {

    public static final int WIDTH = 640;
    public static final int HEIGHT = 360;

    private PhotoFrame() {}

    /** Une image source : des pixels RVB, lus un à un (le tampon du jeu, ou un tableau d'essai). */
    public interface Pixels {
        int width();

        int height();

        /** Le pixel (x, y) en {@code 0xRRGGBB}. */
        int rgb(int x, int y);
    }

    /** Un rectangle de pixels. */
    public record Crop(int x, int y, int width, int height) {}

    /**
     * Le plus grand rectangle 16:9 centré dans une image de {@code width} x {@code height} : on rogne les côtés d'une
     * image trop large, le haut et le bas d'une image trop haute. Une image sans surface rend un rectangle vide.
     */
    public static Crop crop(int width, int height) {
        if (width <= 0 || height <= 0) {
            return new Crop(0, 0, 0, 0);
        }
        int w = width;
        int h = height;
        if ((long) width * HEIGHT > (long) height * WIDTH) {
            w = (int) ((long) height * WIDTH / HEIGHT);
        } else {
            h = (int) ((long) width * HEIGHT / WIDTH);
        }
        w = Math.max(1, w);
        h = Math.max(1, h);
        return new Crop((width - w) / 2, (height - h) / 2, w, h);
    }

    /**
     * Recadre puis réduit à 640 x 360 : chaque pixel de sortie est la moyenne des pixels source qu'il couvre (au moins
     * un). Rend {@code WIDTH * HEIGHT} entiers {@code 0xRRGGBB}, ou {@code null} si l'image n'a pas de surface.
     */
    public static int[] reduce(Pixels source) {
        Crop c = crop(source.width(), source.height());
        if (c.width() <= 0) {
            return null;
        }
        int[] out = new int[WIDTH * HEIGHT];
        for (int y = 0; y < HEIGHT; y++) {
            int y0 = c.y() + (int) ((long) y * c.height() / HEIGHT);
            int y1 = Math.max(y0 + 1, c.y() + (int) ((long) (y + 1) * c.height() / HEIGHT));
            for (int x = 0; x < WIDTH; x++) {
                int x0 = c.x() + (int) ((long) x * c.width() / WIDTH);
                int x1 = Math.max(x0 + 1, c.x() + (int) ((long) (x + 1) * c.width() / WIDTH));
                long r = 0;
                long g = 0;
                long b = 0;
                int n = 0;
                for (int sy = y0; sy < y1; sy++) {
                    for (int sx = x0; sx < x1; sx++) {
                        int p = source.rgb(Math.min(sx, source.width() - 1), Math.min(sy, source.height() - 1));
                        r += (p >> 16) & 0xFF;
                        g += (p >> 8) & 0xFF;
                        b += p & 0xFF;
                        n++;
                    }
                }
                out[y * WIDTH + x] = ((int) (r / n) << 16) | ((int) (g / n) << 8) | (int) (b / n);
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
