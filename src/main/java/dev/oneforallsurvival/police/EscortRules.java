package dev.oneforallsurvival.police;

/**
 * Les règles de l'escorte, sans le jeu (lot P1, tâche 6) : à quelle distance l'escorté est tiré vers le policier, à
 * partir de quand il est replacé près de lui, et à quelle vitesse il est tiré. {@link EscortService} les applique.
 */
public final class EscortRules {

    /** Ce que l'escorte fait à ce tic. */
    public enum Move { NONE, PULL, SNAP }

    /** Tics passés au-delà de la distance de replacement avant de replacer (2 s). */
    public static final int SNAP_AFTER_TICKS = 40;
    /** Vitesse tirée juste au-delà de la distance (blocs par tic) : un peu moins qu'un policier qui marche. */
    private static final double BASE_PULL_SPEED = 0.2;
    private static final double PULL_SPEED_PER_BLOCK = 0.08;
    /** Vitesse de traction maximale, en blocs par tic. */
    public static final double MAX_PULL_SPEED = 0.45;

    private EscortRules() {}

    /**
     * @param distance distance entre le policier et l'escorté, en blocs
     * @param farTicks tics consécutifs passés au-delà de {@code snapDistance}
     */
    public static Move step(double distance, int farTicks, double pullDistance, double snapDistance) {
        if (distance > snapDistance && farTicks >= SNAP_AFTER_TICKS) {
            return Move.SNAP;
        }
        return distance > pullDistance ? Move.PULL : Move.NONE;
    }

    /** {@link #step(double, int, double, double)} avec les réglages du serveur. */
    public static Move step(double distance, int farTicks) {
        return step(distance, farTicks, PoliceConfig.escortPullDistance(), PoliceConfig.escortSnapDistance());
    }

    /** La vitesse horizontale donnée à l'escorté : nulle à portée, croissante avec l'écart, bornée. */
    public static double pullSpeed(double distance, double pullDistance) {
        if (distance <= pullDistance) {
            return 0.0;
        }
        return Math.min(MAX_PULL_SPEED, BASE_PULL_SPEED + PULL_SPEED_PER_BLOCK * (distance - pullDistance));
    }
}
