package dev.oneforallsurvival.farm.greenhouse;

/**
 * La croissance en plus, sans rien du monde. Une culture reçoit en vanille, à chaque tick, un tick aléatoire avec la
 * probabilité {@code vitesse / 4096} (règle {@code randomTickingSpeed}) ; la serre en ajoute {@code multiplicateur - 1} fois autant.
 * Les unités entières du crédit sont des ticks aléatoires donnés à une culture, plafonnés par tick.
 */
public final class GreenhouseGrowth {

    /** Cases d'une section de chunk : une case est tirée avec la probabilité {@code vitesse / 4096} à chaque tick. */
    public static final double SECTION = 4096.0;

    private GreenhouseGrowth() {}

    /** Crédit gagné à chaque tick de travail par {@code crops} cultures. */
    public static double perTick(int crops, double multiplier, int tickSpeed) {
        if (crops <= 0 || multiplier <= 1.0 || tickSpeed <= 0) {
            return 0.0;
        }
        return crops * (multiplier - 1.0) * tickSpeed / SECTION;
    }

    /** Ticks aléatoires à donner ce tick-ci. */
    public static int due(double credit, int cap) {
        return (int) Math.min(Math.floor(Math.max(0.0, credit)), Math.max(0, cap));
    }

    /** Crédit gardé pour la suite : jamais plus d'un plafond de retard (aucune rafale après une pause). */
    public static double carry(double credit, int used, int cap) {
        return Math.min(Math.max(0.0, credit - used), Math.max(0, cap));
    }
}
