package dev.oneforallsurvival.client.web.mcef;

/**
 * Les dernières images peintes par les navigateurs du mod ({@code onPaint} de MCEF) : l'instant, le temps passé dans
 * l'envoi de la texture (sur le fil du rendu, où MCEF pompe CEF) et la surface envoyée. Tampon tournant, lu par les
 * essais de fluidité ; rien n'est écrit au journal. Fil du rendu seulement.
 */
public final class PaintLog {

    /** Nombre d'images gardées. */
    public static final int SIZE = 4096;

    private static final long[] AT = new long[SIZE];
    private static final long[] COST = new long[SIZE];
    private static final long[] AREA = new long[SIZE];
    private static long count;

    private PaintLog() {}

    static void record(long atNanos, long costNanos, long pixels) {
        int i = (int) (count % SIZE);
        AT[i] = atNanos;
        COST[i] = costNanos;
        AREA[i] = pixels;
        count++;
    }

    /** Nombre d'images peintes depuis le démarrage. */
    public static long count() {
        return count;
    }

    /**
     * Les images peintes entre deux instants ({@code System.nanoTime()}, bornes comprises) encore dans le tampon :
     * {@code {instant, coût, surface}} par image, dans l'ordre.
     */
    public static long[][] between(long fromNanos, long toNanos) {
        long first = Math.max(0, count - SIZE);
        int n = 0;
        for (long k = first; k < count; k++) {
            long at = AT[(int) (k % SIZE)];
            if (at >= fromNanos && at <= toNanos) {
                n++;
            }
        }
        long[][] out = new long[n][];
        int j = 0;
        for (long k = first; k < count; k++) {
            int i = (int) (k % SIZE);
            if (AT[i] >= fromNanos && AT[i] <= toNanos) {
                out[j++] = new long[] {AT[i], COST[i], AREA[i]};
            }
        }
        return out;
    }
}
