package dev.oneforallsurvival.farm.greenhouse;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Le parcours d'une serre, sans rien du monde : ce qu'on atteint depuis le contrôleur par les six faces sans traverser un
 * mur, et ce que ça dit (complète, ouverte et où, trop grande, toit non vitré, pas de place).
 *
 * <p>Un mur est un bloc plein opaque, une vitre ou une porte fermée ({@link World#wall}). Le toit doit être de verre
 * ({@link World#glass}) : la case au-dessus de la plus haute case de chaque colonne. Le sol est ce qu'on veut.
 */
public final class GreenhouseScan {

    /** Ce que le parcours lit du monde. */
    public interface World {
        /** Bloque le passage : bloc plein, vitre, porte fermée, contrôleur. */
        boolean wall(BlockPos pos);

        /** Vitre du tag {@code greenhouse_glass}. */
        boolean glass(BlockPos pos);

        /** Case qui voit le ciel. */
        boolean exposed(BlockPos pos);
    }

    public enum Status {
        COMPLETE("complete"), OPEN("open"), TOO_BIG("too_big"), ROOF_NOT_GLASS("roof_not_glass"), NO_SPACE("no_space");

        private final String key;

        Status(String key) {
            this.key = key;
        }

        /** Suffixe des clés de langue. */
        public String key() {
            return key;
        }

        public static Status byOrdinal(int ordinal) {
            Status[] all = values();
            return all[Math.floorMod(ordinal, all.length)];
        }
    }

    /** {@code at} : l'ouverture (OPEN) ou la case de toit non vitrée (ROOF_NOT_GLASS), sinon {@code null}. */
    public record Result(Status status, Set<BlockPos> cells, @Nullable BlockPos at) {
        public boolean complete() {
            return status == Status.COMPLETE;
        }
    }

    private static final Direction[] START_ORDER = {Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH,
            Direction.WEST, Direction.DOWN};

    private GreenhouseScan() {}

    public static Result scan(BlockPos controller, World world, int maxWidth, int maxHeight) {
        BlockPos start = null;
        for (Direction side : START_ORDER) {
            BlockPos next = controller.relative(side);
            if (!world.wall(next)) {
                start = next;
                break;
            }
        }
        if (start == null) {
            return new Result(Status.NO_SPACE, Set.of(), null);
        }
        int limit = maxWidth * maxWidth * maxHeight;
        Set<BlockPos> seen = new HashSet<>();
        List<BlockPos> order = new ArrayList<>();
        Deque<BlockPos> todo = new ArrayDeque<>();
        seen.add(start);
        order.add(start);
        todo.add(start);
        while (!todo.isEmpty()) {
            BlockPos at = todo.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = at.relative(side);
                if (seen.contains(next) || world.wall(next)) {
                    continue;
                }
                if (seen.size() >= limit) {
                    return leak(order, world);
                }
                seen.add(next);
                order.add(next);
                todo.add(next);
            }
        }
        return closed(seen, world, maxWidth, maxHeight);
    }

    /** Le parcours a débordé : l'ouverture est le premier goulot, à défaut la première case au ciel libre. */
    private static Result leak(List<BlockPos> order, World world) {
        for (BlockPos cell : order) {
            if (isThroat(cell, world)) {
                return new Result(Status.OPEN, Set.of(), cell);
            }
        }
        for (BlockPos cell : order) {
            if (world.exposed(cell)) {
                return new Result(Status.OPEN, Set.of(), cell);
            }
        }
        return new Result(Status.TOO_BIG, Set.of(), null);
    }

    /** Une case entourée de murs sauf deux faces opposées : un trou dans une paroi ou dans le toit. */
    static boolean isThroat(BlockPos cell, World world) {
        List<Direction> free = new ArrayList<>(2);
        for (Direction side : Direction.values()) {
            if (!world.wall(cell.relative(side))) {
                free.add(side);
                if (free.size() > 2) {
                    return false;
                }
            }
        }
        return free.size() == 2 && free.get(0).getOpposite() == free.get(1);
    }

    private static Result closed(Set<BlockPos> cells, World world, int maxWidth, int maxHeight) {
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;
        Map<Long, BlockPos> tops = new HashMap<>();
        for (BlockPos cell : cells) {
            minX = Math.min(minX, cell.getX());
            maxX = Math.max(maxX, cell.getX());
            minY = Math.min(minY, cell.getY());
            maxY = Math.max(maxY, cell.getY());
            minZ = Math.min(minZ, cell.getZ());
            maxZ = Math.max(maxZ, cell.getZ());
            tops.merge(((long) cell.getX() << 32) ^ (cell.getZ() & 0xffffffffL), cell,
                    (a, b) -> a.getY() >= b.getY() ? a : b);
        }
        if (maxX - minX + 1 > maxWidth || maxZ - minZ + 1 > maxWidth || maxY - minY + 1 > maxHeight) {
            return new Result(Status.TOO_BIG, cells, null);
        }
        BlockPos worst = null;
        for (BlockPos top : tops.values()) {
            BlockPos roof = top.above();
            if (!world.glass(roof) && (worst == null || roof.asLong() < worst.asLong())) {
                worst = roof;
            }
        }
        if (worst != null) {
            return new Result(Status.ROOF_NOT_GLASS, cells, worst);
        }
        return new Result(Status.COMPLETE, cells, null);
    }
}
