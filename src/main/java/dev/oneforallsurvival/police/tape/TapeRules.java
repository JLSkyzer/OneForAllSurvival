package dev.oneforallsurvival.police.tape;

/** La géométrie de la bande de scène de crime, sans Minecraft (essais JUnit). */
public final class TapeRules {

    /** Longueur la plus grande entre les deux points d'attache. */
    public static final double MAX_LENGTH = 16.0;
    public static final double MIN_LENGTH = 0.5;

    private TapeRules() {}

    public static boolean placeable(double[] a, double[] b) {
        double dx = b[0] - a[0];
        double dy = b[1] - a[1];
        double dz = b[2] - a[2];
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return length >= MIN_LENGTH && length <= MAX_LENGTH;
    }

    /**
     * Le pas de {@code from} à {@code to} (les pieds) franchit-il la bande {@code a}-{@code b} ? Vus du ciel, les deux
     * segments se coupent, et la bande passe là entre les pieds (un peu au-dessous) et la tête du joueur.
     */
    public static boolean crosses(double[] from, double[] to, double[] a, double[] b, double height) {
        double px = to[0] - from[0];
        double pz = to[2] - from[2];
        double tx = b[0] - a[0];
        double tz = b[2] - a[2];
        double cross = px * tz - pz * tx;
        if (Math.abs(cross) < 1.0E-9) {
            return false;
        }
        double qx = a[0] - from[0];
        double qz = a[2] - from[2];
        double onStep = (qx * tz - qz * tx) / cross;
        double onTape = (qx * pz - qz * px) / cross;
        // Borne de départ exclue : un pas qui part de la bande ne la franchit pas une seconde fois.
        if (onStep <= 0.0 || onStep > 1.0 || onTape < 0.0 || onTape > 1.0) {
            return false;
        }
        double tapeY = a[1] + (b[1] - a[1]) * onTape;
        double feet = from[1] + (to[1] - from[1]) * onStep;
        return tapeY >= feet - 0.25 && tapeY <= feet + height;
    }

    /**
     * Où le regard (de {@code eye}, direction unitaire {@code look}, portée {@code reach}) touche la bande, à
     * {@code slack} près : la distance le long du regard, ou -1.
     */
    public static double aim(double[] eye, double[] look, double reach, double[] a, double[] b, double slack) {
        double best = -1;
        for (int i = 0; i <= 160; i++) {
            double s = i / 160.0;
            double x = a[0] + (b[0] - a[0]) * s - eye[0];
            double y = a[1] + (b[1] - a[1]) * s - eye[1];
            double z = a[2] + (b[2] - a[2]) * s - eye[2];
            double along = x * look[0] + y * look[1] + z * look[2];
            if (along < 0 || along > reach) {
                continue;
            }
            double off = x * x + y * y + z * z - along * along;
            if (off <= slack * slack && (best < 0 || along < best)) {
                best = along;
            }
        }
        return best;
    }
}
