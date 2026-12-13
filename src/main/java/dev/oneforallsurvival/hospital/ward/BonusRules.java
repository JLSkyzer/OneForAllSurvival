package dev.oneforallsurvival.hospital.ward;

import java.util.List;
import net.minecraft.core.BlockPos;

/**
 * Les règles pures du bonus du lit (lot M6) : un moniteur cardiaque ou une unité de tête de lit alimentés à portée d'une
 * des deux cases du lit (son bloc et sa tête, que le modèle d'Hospitals dépasse). Plusieurs ne s'ajoutent pas.
 */
public final class BonusRules {

    private BonusRules() {}

    public static boolean monitorActive(BlockPos bed, List<BlockPos> poweredMonitors, double range) {
        return monitorActive(List.of(bed), poweredMonitors, range);
    }

    public static boolean monitorActive(List<BlockPos> bedCells, List<BlockPos> poweredMonitors, double range) {
        for (BlockPos monitor : poweredMonitors) {
            if (within(bedCells, monitor, range)) {
                return true;
            }
        }
        return false;
    }

    /** Ce bloc est-il à {@code range} blocs au plus (entre centres, borne comprise) d'une des cases ? */
    static boolean within(List<BlockPos> cells, BlockPos pos, double range) {
        for (BlockPos cell : cells) {
            if (cell.distSqr(pos) <= range * range + 1e-9) {
                return true;
            }
        }
        return false;
    }
}
