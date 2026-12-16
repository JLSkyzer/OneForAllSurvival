package dev.oneforallsurvival.casino.blackjack;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * L'emprise d'une table de blackjack (cahier du casino, feature 118) : 2 blocs de large sur 1 de profondeur. Le bloc principal est
 * celui de droite, vu du joueur qui pose ; le second (à sa gauche) est un bloc de collision invisible. {@code side} vaut 0 (principal) ou 1.
 */
public final class BlackjackFootprint {

    public static final int WIDTH = 2;

    private BlackjackFootprint() {}

    /** Le bloc de collision, quand le bloc principal est en {@code main} et fait face à {@code facing} (à gauche du joueur qui pose). */
    public static BlockPos partOf(BlockPos main, Direction facing) {
        return main.relative(facing.getClockWise());
    }

    /** Le bloc principal d'après le bloc de collision. */
    public static BlockPos mainOf(BlockPos part, Direction facing) {
        return part.relative(facing.getCounterClockWise());
    }

    /** Les deux emplacements de la table, le bloc principal en premier. */
    public static List<BlockPos> all(BlockPos main, Direction facing) {
        return List.of(main, partOf(main, facing));
    }
}
