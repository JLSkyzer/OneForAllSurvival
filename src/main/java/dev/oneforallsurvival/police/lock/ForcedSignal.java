package dev.oneforallsurvival.police.lock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.event.TickEvent;

/** L'alarme : un bloc forcé émet de la redstone pendant une seconde (lue par {@code ForcedSignalMixin}). */
public final class ForcedSignal {

    public static final int TICKS = 20;

    private static final Map<GlobalPos, Long> UNTIL = new HashMap<>();

    private ForcedSignal() {}

    public static boolean idle() {
        return UNTIL.isEmpty();
    }

    public static boolean active(ServerLevel level, BlockPos pos) {
        return !UNTIL.isEmpty() && UNTIL.containsKey(GlobalPos.of(level.dimension(), pos));
    }

    static void pulse(ServerLevel level, List<BlockPos> parts) {
        for (BlockPos pos : parts) {
            UNTIL.put(GlobalPos.of(level.dimension(), pos.immutable()), level.getGameTime() + TICKS);
        }
        parts.forEach(pos -> notifyAround(level, pos));
    }

    static void clear() {
        UNTIL.clear();
    }

    private static void notifyAround(ServerLevel level, BlockPos pos) {
        Block block = level.getBlockState(pos).getBlock();
        level.updateNeighborsAt(pos, block);
        for (Direction side : Direction.values()) {
            level.updateNeighborsAt(pos.relative(side), block);
        }
    }

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || UNTIL.isEmpty()) {
            return;
        }
        List<GlobalPos> done = new ArrayList<>();
        UNTIL.forEach((at, until) -> {
            ServerLevel level = event.getServer().getLevel(at.dimension());
            if (level == null || level.getGameTime() >= until) {
                done.add(at);
            }
        });
        done.forEach(UNTIL::remove);
        for (GlobalPos at : done) {
            ServerLevel level = event.getServer().getLevel(at.dimension());
            if (level != null && level.isLoaded(at.pos())) {
                notifyAround(level, at.pos());
            }
        }
    }
}
