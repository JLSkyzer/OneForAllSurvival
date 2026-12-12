package dev.oneforallsurvival.hospital.power;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;

/**
 * Les règles chiffrées du coffret électrique médical, sans rien du monde : ce que la salle consomme, ce que couvre le
 * rayon, et lequel de deux coffrets qui se recouvrent sert un bloc.
 */
public final class CabinetRules {

    /** Plafond d'une charge totale (FE par tick) : la somme ne déborde jamais et ne dépasse pas ce que le jeu sait payer. */
    public static final int MAX_LOAD = 1_000_000;

    private CabinetRules() {}

    /** Un coffret qui peut servir une station : où il est et jusqu'où il porte. */
    public record Candidate(BlockPos pos, double radius) {}

    /**
     * La charge d'un tick : la veille plus la somme des charges déclarées, jamais négative, bornée à {@link #MAX_LOAD}.
     * Une charge négative est ignorée (elle ne retranche rien à la veille).
     */
    public static int load(int standby, List<Integer> activeLoads) {
        long total = Math.max(0, standby);
        for (Integer load : activeLoads) {
            if (load != null && load > 0) {
                total += load;
            }
            if (total >= MAX_LOAD) {
                return MAX_LOAD;
            }
        }
        return (int) Math.min(total, MAX_LOAD);
    }

    /** {@code pos} est-il à {@code radius} blocs ou moins de {@code center} (distance euclidienne, bornes comprises) ? */
    public static boolean inRange(BlockPos center, BlockPos pos, double radius) {
        if (Double.isNaN(radius) || radius < 0) {
            return false;
        }
        double dx = pos.getX() - center.getX();
        double dy = pos.getY() - center.getY();
        double dz = pos.getZ() - center.getZ();
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    /**
     * Le coffret qui sert la station : parmi ceux qui la couvrent, le plus proche ; à distance égale, celui dont la
     * position (x, puis y, puis z) est la plus petite. Deux coffrets ne servent jamais la même station.
     */
    public static Optional<Candidate> pickOwner(List<Candidate> cabinets, BlockPos station) {
        return cabinets.stream()
                .filter(c -> inRange(c.pos(), station, c.radius()))
                .min(Comparator.<Candidate>comparingDouble(c -> c.pos().distSqr(station))
                        .thenComparingInt(c -> c.pos().getX())
                        .thenComparingInt(c -> c.pos().getY())
                        .thenComparingInt(c -> c.pos().getZ()));
    }
}
