package dev.oneforallsurvival.police.evidence;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Pose une tache de sang sur le sol sous un joueur qui saigne (lot P4, feature 55). Appelée par le saignement
 * ({@code BleedingService}) à chaque série de gouttes ; rien n'est posé en l'air, dans l'eau, ni pour un joueur sans sol à
 * moins de trois blocs sous les pieds.
 */
public final class BloodTrail {

    /** Plus bas que ceci sous les pieds, la goutte ne tache plus rien : elle tombe. */
    static final int MAX_FALL = 3;

    private BloodTrail() {}

    /** Le bloc du sol sous ce point (face du haut tachée), ou nul. */
    static BlockPos floorUnder(ServerLevel level, BlockPos feet) {
        for (int i = 0; i <= MAX_FALL; i++) {
            BlockPos below = feet.below(i);
            BlockState state = level.getBlockState(below);
            if (!state.getCollisionShape(level, below).isEmpty() && state.getFluidState().isEmpty()) {
                return below;
            }
            if (!state.getFluidState().isEmpty()) {
                return null;
            }
        }
        return null;
    }

    public static void drop(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos floor = floorUnder(level, player.blockPosition());
        if (floor == null) {
            return;
        }
        BloodStains.get(player.server).add(level.dimension().location(), floor, level.getGameTime(),
                System.currentTimeMillis(), level.getGameTime());
    }
}
