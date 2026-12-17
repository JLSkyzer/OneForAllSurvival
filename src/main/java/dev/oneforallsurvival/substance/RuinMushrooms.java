package dev.oneforallsurvival.substance;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Où poussent les champignons des ruines : un essai au hasard dans un rayon donné, seulement à l'ombre, et jamais plus
 * d'une poignée au même endroit.
 */
public final class RuinMushrooms {

    static final int MAX_LIGHT = 13;
    private static final int MAX_AROUND = 5;

    private RuinMushrooms() {}

    /** Tente de faire naître un champignon à {@code radius} blocs au plus de {@code origin}. */
    public static boolean spread(ServerLevel level, BlockPos origin, RandomSource random, int radius, int cap) {
        Block mushroom = SubstanceRegistry.RUIN_MUSHROOM.get();
        int present = 0;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-radius, -2, -radius),
                origin.offset(radius, 2, radius))) {
            if (level.getBlockState(pos).is(mushroom) && ++present >= cap) {
                return false;
            }
        }
        for (int attempt = 0; attempt < 8; attempt++) {
            BlockPos pos = origin.offset(random.nextInt(radius * 2 + 1) - radius, random.nextInt(3) - 1,
                    random.nextInt(radius * 2 + 1) - radius);
            BlockState state = mushroom.defaultBlockState();
            if (level.isEmptyBlock(pos) && state.canSurvive(level, pos)) {
                level.setBlock(pos, state, 3);
                return true;
            }
        }
        return false;
    }

    /** Autour d'un mécanisme ancien : la « ruine » du cahier. */
    public static void nearRuin(ServerLevel level, BlockPos mechanism, RandomSource random) {
        if (random.nextInt(8) == 0) {
            spread(level, mechanism, random, 6, MAX_AROUND);
        }
    }
}
