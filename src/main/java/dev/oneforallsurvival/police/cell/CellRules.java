package dev.oneforallsurvival.police.cell;

import dev.oneforallsurvival.police.PoliceConfig;
import dev.oneforallsurvival.volume.EnclosedVolume;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ce qui fait une cellule : le volume clos autour du détenu, dont la porte de cellule fermée est une paroi, sans autre
 * porte, trappe ni portillon sur son pourtour. Une case est traversable quand sa forme de collision est vide : tout bloc
 * plein ou partiel est une paroi.
 */
public final class CellRules {

    /** Au-delà, on ne cherche plus à savoir si le lieu est fermé : il est dit ouvert. */
    private static final int CLOSED_SEARCH_LIMIT = 4096;

    public enum Result { OK, OPEN, TOO_BIG, DOOR_OPEN, OTHER_OPENING, DOOR_NOT_IN_WALL }

    /** {@code inside} est vide sauf quand le résultat est {@code OK}. */
    public record Cell(Result result, Set<BlockPos> inside) {}

    private CellRules() {}

    /** La cellule autour de {@code feet}, fermée par la porte dont {@code door} est une moitié. */
    public static Cell scan(ServerLevel level, BlockPos feet, BlockPos door) {
        BlockState state = level.getBlockState(door);
        if (!(state.getBlock() instanceof CellDoorBlock)) {
            return refused(Result.DOOR_NOT_IN_WALL);
        }
        BlockPos base = CellDoorBlock.lower(state, door);
        state = level.getBlockState(base);
        if (state.getValue(DoorBlock.OPEN)) {
            return refused(Result.DOOR_OPEN);
        }
        Direction facing = state.getValue(DoorBlock.FACING);
        Predicate<BlockPos> passable = pos -> {
            BlockState at = level.getBlockState(pos);
            return !opening(at.getBlock()) && at.getCollisionShape(level, pos).isEmpty();
        };
        BlockPos start = feet;
        if (start.equals(base) || start.equals(base.above())) {
            // Dans l'embrasure : le battant fermé est du côté opposé à « facing ».
            start = start.relative(facing);
        } else if (!passable.test(start)) {
            // Un tapis, une dalle sous les pieds.
            start = start.above();
        }
        int max = PoliceConfig.cellMaxVolume();
        Set<BlockPos> inside = EnclosedVolume.scan(start, max, passable).orElse(null);
        if (inside == null) {
            return refused(EnclosedVolume.scan(start, CLOSED_SEARCH_LIMIT, passable).isPresent()
                    ? Result.TOO_BIG : Result.OPEN);
        }
        for (BlockPos pos : inside) {
            for (Direction side : Direction.values()) {
                BlockPos next = pos.relative(side);
                if (!next.equals(base) && !next.equals(base.above())
                        && opening(level.getBlockState(next).getBlock())) {
                    return refused(Result.OTHER_OPENING);
                }
            }
        }
        // La porte ferme la cellule quand un seul de ses deux côtés est dedans.
        boolean front = inside.contains(base.relative(facing)) || inside.contains(base.above().relative(facing));
        Direction back = facing.getOpposite();
        boolean behind = inside.contains(base.relative(back)) || inside.contains(base.above().relative(back));
        return front == behind ? refused(Result.DOOR_NOT_IN_WALL) : new Cell(Result.OK, Set.copyOf(inside));
    }

    private static boolean opening(Block block) {
        return block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock;
    }

    private static Cell refused(Result result) {
        return new Cell(result, Set.of());
    }
}
