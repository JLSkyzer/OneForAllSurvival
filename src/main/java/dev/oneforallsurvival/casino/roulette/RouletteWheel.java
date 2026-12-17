package dev.oneforallsurvival.casino.roulette;

import java.util.SplittableRandom;

/**
 * Le mouvement de la roue et de la bille d'une table de roulette (cahier du casino, feature 115), sans Minecraft : un calcul
 * à rebours depuis la case tirée, donc la bille finit toujours dans la bonne case, quelle que soit la graine. Tous les jeux
 * des joueurs calculent le même mouvement à partir du numéro, de la graine, de l'âge du lancer et de sa durée, envoyés par
 * le serveur ; rien n'est tiré ni décidé chez le joueur.
 *
 * <p>Repère : les angles sont en radians, dans le sens des aiguilles d'une montre vu d'en haut, 0 vers l'avant de la table.
 * Les distances sont en pixels de bloc (1/16), mesurées depuis l'axe de la roue pour le rayon et depuis le sol pour la
 * hauteur. Les rayons et hauteurs suivent le modèle Blender (voir {@code tools/casino/roulette_layout.py}).
 */
public final class RouletteWheel {

    /** L'ordre des cases d'une roulette européenne, dans le sens de la roue, la case 0 devant au repos (feature 116). */
    private static final int[] ORDER = {0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1,
            20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26};

    public static final double TWO_PI = Math.PI * 2.0D;
    public static final double POCKET = TWO_PI / 37.0D;

    /** L'axe de la roue dans le modèle de la table (face au nord), en pixels de bloc depuis le coin du bloc principal. */
    public static final double CENTER_X = 19.2D;
    public static final double CENTER_Z = 16.0D;
    /** Rayon de la piste de la bille, au bord de la cuve. */
    public static final double TRACK_RADIUS = 9.6D;
    /** Rayon des huit déflecteurs, sur la pente de la cuve. */
    public static final double DEFLECTOR_RADIUS = 8.9D;
    /** Rayon du centre des cases. */
    public static final double POCKET_RADIUS = 5.25D;
    /** Hauteur du centre de la bille sur la piste. */
    public static final double TRACK_HEIGHT = 17.35D;
    /** Hauteur du centre de la bille posée dans une case. */
    public static final double POCKET_HEIGHT = 15.0D;
    /** Rayon de la bille. */
    public static final double BALL_RADIUS = 0.6D;
    public static final int DEFLECTORS = 8;

    /** La bille quitte la piste à cette part de la durée, et tombe dans sa case à {@link #LAND}. */
    public static final double DESCEND = 0.55D;
    public static final double LAND = 0.82D;

    private RouletteWheel() {}

    /** La place (0 à 36) de ce numéro sur la roue. */
    public static int slot(int number) {
        for (int i = 0; i < ORDER.length; i++) {
            if (ORDER[i] == number) {
                return i;
            }
        }
        throw new IllegalArgumentException("numéro hors de la roue : " + number);
    }

    /** Le numéro à cette place de la roue. */
    public static int numberAt(int slot) {
        return ORDER[Math.floorMod(slot, ORDER.length)];
    }

    /** L'angle du centre de la case de ce numéro, dans le repère de la roue. */
    public static double pocketAngle(int number) {
        return slot(number) * POCKET;
    }

    /** Le numéro de la case qui contient cet angle (repère du monde) quand la roue est tournée de {@code wheel}. */
    public static int numberUnder(double ball, double wheel) {
        return numberAt((int) Math.round(normalize(ball - wheel) / POCKET));
    }

    /** Ramène un angle entre 0 inclus et 2π exclu. */
    public static double normalize(double angle) {
        double a = angle % TWO_PI;
        return a < 0D ? a + TWO_PI : a;
    }

    /** L'état dessiné à un instant : angle de la roue, angle, rayon et hauteur de la bille, et si la bille est posée. */
    public record Pose(double wheel, double ball, double radius, double height, boolean landed, boolean stopped) {}

    /** Un choc contre un déflecteur : quand, et la correction d'angle qui mène la bille dessus. */
    private record Touch(double tick, double width, double correction) {}

    /**
     * Le lancer d'un numéro donné avec une graine et une durée en tics. Le calcul des chocs est fait une fois ; {@link #at}
     * ne fait ensuite que lire.
     */
    public static final class Spin {

        private final int number;
        private final double duration;
        private final double wheelRest;
        private final double wheelSweep;
        private final double ballSweep;
        private final Touch[] touches;
        private final double[] touchTicks;

        public Spin(int number, int seed, int durationTicks) {
            this.number = number;
            this.duration = Math.max(20, durationTicks);
            SplittableRandom random = new SplittableRandom(seed * 0x9E3779B97F4A7C15L + 0x5DEECE66DL);
            this.wheelRest = random.nextDouble() * TWO_PI;
            this.wheelSweep = (2 + random.nextInt(2)) * TWO_PI + random.nextDouble() * TWO_PI;
            this.ballSweep = (8 + random.nextInt(4)) * TWO_PI + random.nextDouble() * TWO_PI;
            int count = 1 + random.nextInt(2);
            this.touches = new Touch[count];
            this.touchTicks = new double[count];
            double start = duration * DESCEND;
            double fall = duration * (LAND - DESCEND);
            // La descente passe au rayon des déflecteurs ; un second choc suit un peu plus loin.
            double first = start + fall * inverseSmooth((TRACK_RADIUS - DEFLECTOR_RADIUS) / (TRACK_RADIUS - POCKET_RADIUS));
            for (int i = 0; i < count; i++) {
                double tick = first + i * fall * 0.16D;
                double width = fall * 0.07D;
                double raw = wheelAt(tick) + rel(tick);
                double step = TWO_PI / DEFLECTORS;
                double target = Math.round(raw / step) * step;
                touches[i] = new Touch(tick, width, target - raw);
                touchTicks[i] = tick;
            }
        }

        public int number() {
            return number;
        }

        public double duration() {
            return duration;
        }

        /** Les instants (tics depuis le départ) où la bille touche un déflecteur. */
        public double[] touchTicks() {
            return touchTicks.clone();
        }

        private double wheelAt(double tick) {
            double left = 1D - clamp(tick / duration);
            return wheelRest - wheelSweep * left * left;
        }

        /** La position de la bille par rapport à la roue, hors chocs : elle finit sur la case tirée, vitesse nulle. */
        private double rel(double tick) {
            double left = 1D - clamp(tick / (duration * LAND));
            // Au carré et non au cube : la bille garde assez de vitesse sur la piste pour rester à contresens de la roue dans la
            // salle, et pas seulement par rapport à elle (au cube, elle semblait arrêtée sur le rebord la moitié du lancer).
            return pocketAngle(number) + ballSweep * left * left;
        }

        /** L'état à cet âge (en tics, avec la fraction). Au-delà de la durée : la roue arrêtée, la bille dans sa case. */
        public Pose at(double age) {
            double t = Math.max(0D, age);
            double wheel = wheelAt(t);
            double angle = wheel + rel(t);
            double landTick = duration * LAND;
            double startTick = duration * DESCEND;
            double radius = TRACK_RADIUS;
            double height = TRACK_HEIGHT;
            if (t >= landTick) {
                radius = POCKET_RADIUS;
                height = POCKET_HEIGHT;
            } else if (t > startTick) {
                double w = (t - startTick) / (landTick - startTick);
                double s = smooth(w);
                radius = TRACK_RADIUS + (POCKET_RADIUS - TRACK_RADIUS) * s;
                height = TRACK_HEIGHT + (POCKET_HEIGHT - TRACK_HEIGHT) * s;
                // Rebonds sur les cases à la fin de la chute : nuls aux deux bouts.
                height += Math.abs(Math.sin(w * Math.PI * 4D)) * w * (1D - w) * 5D;
                angle += Math.sin(w * Math.PI * 6D) * w * (1D - w) * (1D - w) * POCKET * 6D;
            }
            for (Touch touch : touches) {
                double d = Math.abs(t - touch.tick) / touch.width;
                if (d < 1D) {
                    double bump = smooth(1D - d);
                    angle += touch.correction * bump - wobble(t) * bump;
                    height += 0.9D * bump;
                }
            }
            return new Pose(normalize(wheel), normalize(angle), radius, height, t >= landTick, t >= duration);
        }

        /** Le tremblement des cases à cet instant, retiré au moment d'un choc pour toucher pile le déflecteur. */
        private double wobble(double t) {
            double landTick = duration * LAND;
            double startTick = duration * DESCEND;
            if (t <= startTick || t >= landTick) {
                return 0D;
            }
            double w = (t - startTick) / (landTick - startTick);
            return Math.sin(w * Math.PI * 6D) * w * (1D - w) * (1D - w) * POCKET * 6D;
        }
    }

    /** L'état de repos d'une table qui n'a jamais tourné : la case 0 devant, pas de bille. */
    public static final double IDLE_WHEEL = 0D;

    private static double clamp(double v) {
        return v < 0D ? 0D : Math.min(1D, v);
    }

    private static double smooth(double v) {
        double x = clamp(v);
        return x * x * (3D - 2D * x);
    }

    /** L'inverse de {@link #smooth} sur [0, 1], par dichotomie. */
    private static double inverseSmooth(double y) {
        double lo = 0D;
        double hi = 1D;
        for (int i = 0; i < 40; i++) {
            double mid = (lo + hi) / 2D;
            if (smooth(mid) < y) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return (lo + hi) / 2D;
    }
}
