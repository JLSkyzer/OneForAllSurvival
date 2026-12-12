package dev.oneforallsurvival.hospital.xray;

import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Les règles pures de la radiographie (lot M5, tâche 4) : où se tient le patient, jusqu'où le support peut être de la
 * machine, et ce que le cliché marque. Rien du monde ici.
 */
public final class XrayRules {

    /** Écart latéral maximal, en blocs, entre le patient et l'axe du support (un bloc de large, un peu de marge). */
    public static final double LATERAL_MAX = 0.75;
    /** Écart de hauteur maximal, en blocs, entre les pieds du patient et la base du support. */
    public static final double HEIGHT_MAX = 1.0;

    /** Ce que le cliché montre d'une partie. */
    public enum Kind { FRACTURE, OPEN_FRACTURE }

    /**
     * Une marque du cliché : la partie du corps (nom de {@code EnumPlayerPart} en minuscules), le genre, et si la
     * fracture était cachée au blessé au moment du cliché.
     */
    public record Mark(String part, Kind kind, boolean hidden) {}

    private XrayRules() {}

    /**
     * Le patient est-il devant le support : du côté où il regarde ({@code facing}), à {@code range} blocs ou moins du
     * centre du support (bornes comprises), dans l'axe à {@link #LATERAL_MAX} près et à sa hauteur. Dans le bloc ou
     * derrière lui : non.
     *
     * @param patient la position des pieds du patient
     */
    public static boolean patientFront(BlockPos stand, Direction facing, Vec3 patient, double range) {
        if (facing.getAxis().isVertical() || Double.isNaN(range)) {
            return false;
        }
        double dx = patient.x - (stand.getX() + 0.5);
        double dz = patient.z - (stand.getZ() + 0.5);
        double along = dx * facing.getStepX() + dz * facing.getStepZ();
        // L'axe perpendiculaire : on retient la composante qui n'est pas celle du regard.
        double side = facing.getAxis() == Direction.Axis.X ? dz : dx;
        double dy = patient.y - stand.getY();
        return along > 0 && along <= range && Math.abs(side) <= LATERAL_MAX && Math.abs(dy) <= HEIGHT_MAX;
    }

    /** Le support est-il à {@code range} blocs ou moins de la machine (distance euclidienne, bornes comprises) ? */
    public static boolean standInReach(BlockPos machine, BlockPos stand, double range) {
        if (Double.isNaN(range) || range < 0) {
            return false;
        }
        double dx = stand.getX() - machine.getX();
        double dy = stand.getY() - machine.getY();
        double dz = stand.getZ() - machine.getZ();
        return dx * dx + dy * dy + dz * dz <= range * range;
    }

    /**
     * Les marques du cliché d'après les blessures du patient : toutes les fractures, cachées comprises (c'est le but
     * de la radiographie). Rangées par partie du corps, jamais dans l'ordre où les blessures sont venues.
     */
    public static List<Mark> marks(List<Wound> wounds) {
        List<Wound> fractures = new ArrayList<>();
        for (Wound wound : wounds) {
            if (wound.kind() == WoundKind.FRACTURE) {
                fractures.add(wound);
            }
        }
        fractures.sort(Comparator.comparingInt(w -> w.part().ordinal()));
        List<Mark> marks = new ArrayList<>(fractures.size());
        for (Wound wound : fractures) {
            Kind kind = (wound.a() & FractureRules.OPEN) != 0 ? Kind.OPEN_FRACTURE : Kind.FRACTURE;
            marks.add(new Mark(wound.part().name().toLowerCase(Locale.ROOT), kind,
                    (wound.a() & FractureRules.HIDDEN) != 0));
        }
        return marks;
    }
}
