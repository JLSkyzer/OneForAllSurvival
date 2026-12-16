package dev.oneforallsurvival.casino.roulette;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * L'emprise d'une table de roulette (cahier du casino, feature 114) : 3 blocs de large sur 2 de profondeur. Le bloc
 * principal est au milieu de la rangée avant (celle qui fait face au joueur qui pose) ; les cinq autres blocs sont des
 * blocs de collision invisibles. Les décalages sont donnés dans le repère de la table : {@code side} de 0 (à gauche) à 2
 * (à droite), {@code depth} de 0 (devant) à 1 (derrière), vus de face. Le bloc principal est (1, 0).
 */
public final class RouletteFootprint {

    public static final int MAIN_SIDE = 1;
    public static final int MAIN_DEPTH = 0;

    private RouletteFootprint() {}

    /** Le bloc de coordonnées de table (side, depth) quand le bloc principal est en {@code main} et fait face à {@code facing}. */
    public static BlockPos at(BlockPos main, Direction facing, int side, int depth) {
        Direction right = facing.getClockWise();
        Direction back = facing.getOpposite();
        return main.relative(right, side - MAIN_SIDE).relative(back, depth - MAIN_DEPTH);
    }

    /** Le bloc principal d'après un bloc de collision. */
    public static BlockPos mainOf(BlockPos part, Direction facing, int side, int depth) {
        Direction right = facing.getClockWise();
        Direction back = facing.getOpposite();
        return part.relative(right, MAIN_SIDE - side).relative(back, MAIN_DEPTH - depth);
    }

    /** Les six emplacements de la table, le bloc principal en premier. */
    public static List<BlockPos> all(BlockPos main, Direction facing) {
        List<BlockPos> out = new ArrayList<>();
        out.add(main);
        for (int depth = 0; depth < 2; depth++) {
            for (int side = 0; side < 3; side++) {
                if (side != MAIN_SIDE || depth != MAIN_DEPTH) {
                    out.add(at(main, facing, side, depth));
                }
            }
        }
        return out;
    }
}
