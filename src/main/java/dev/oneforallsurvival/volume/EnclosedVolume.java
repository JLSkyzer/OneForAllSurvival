package dev.oneforallsurvival.volume;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Le volume clos autour d'une case : ce qu'on atteint de proche en proche par les six faces. Rien d'autre. */
public final class EnclosedVolume {

    private EnclosedVolume() {}

    /**
     * Les cases traversables reliées à {@code start}. Vide si {@code start} ne l'est pas, ou si elles sont plus de
     * {@code max} : le volume n'est pas clos, ou il est trop grand.
     */
    public static Optional<Set<BlockPos>> scan(BlockPos start, int max, Predicate<BlockPos> passable) {
        if (max < 1 || !passable.test(start)) {
            return Optional.empty();
        }
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> todo = new ArrayDeque<>();
        BlockPos first = start.immutable();
        seen.add(first);
        todo.add(first);
        while (!todo.isEmpty()) {
            BlockPos at = todo.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = at.relative(side);
                if (seen.contains(next) || !passable.test(next)) {
                    continue;
                }
                if (seen.size() >= max) {
                    return Optional.empty();
                }
                seen.add(next);
                todo.add(next);
            }
        }
        return Optional.of(seen);
    }
}
