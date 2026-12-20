package dev.oneforallsurvival.mine;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Où poser un joueur à côté d'un portail : une case libre au sol, jamais le portail lui-même quand on peut l'éviter. */
public final class MinePortalSpot {

    private static final int[][] OFFSETS = {
            {0, 2}, {2, 0}, {0, -2}, {-2, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}};

    private MinePortalSpot() {}

    public static BlockPos find(ServerLevel level, BlockPos portal) {
        level.getChunk(portal.getX() >> 4, portal.getZ() >> 4);
        for (int dy : new int[] {0, 1, -1}) {
            for (int[] o : OFFSETS) {
                BlockPos feet = portal.offset(o[0], dy, o[1]);
                if (standable(level, feet)) {
                    return feet;
                }
            }
        }
        return portal;
    }

    private static boolean standable(ServerLevel level, BlockPos feet) {
        BlockState below = level.getBlockState(feet.below());
        return below.isFaceSturdy(level, feet.below(), net.minecraft.core.Direction.UP)
                && level.getBlockState(feet).getCollisionShape(level, feet, CollisionContext.empty()).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above(), CollisionContext.empty()).isEmpty()
                && level.getFluidState(feet).isEmpty()
                && !(level.getBlockState(feet).getBlock() instanceof MinePortalBlock);
    }
}
