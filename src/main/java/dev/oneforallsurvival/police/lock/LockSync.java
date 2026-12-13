package dev.oneforallsurvival.police.lock;

import dev.oneforallsurvival.bench.BenchNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.network.PacketDistributor;

/** L'envoi des serrures aux clients : à l'arrivée d'un morceau sous les yeux d'un joueur, et à chaque changement. */
public final class LockSync {

    private LockSync() {}

    public static LockSyncPacket of(ServerLevel level, ChunkPos chunk) {
        LockStore store = LockStore.get(level);
        List<LockSyncPacket.Mark> marks = new ArrayList<>();
        for (Map.Entry<BlockPos, LockStore.Lock> entry : store.in(chunk)) {
            marks.add(new LockSyncPacket.Mark(entry.getKey(), entry.getValue().forced()));
        }
        for (BlockPos pos : store.breachedIn(chunk)) {
            marks.add(new LockSyncPacket.Mark(pos, true));
        }
        return new LockSyncPacket(chunk.toLong(), marks);
    }

    static void changed(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk != null) {
            LockSyncPacket packet = of(level, chunk.getPos());
            BenchNetwork.CHANNEL.send(PacketDistributor.TRACKING_CHUNK.with(() -> chunk), packet);
        }
    }

    public static void onWatch(ChunkWatchEvent.Watch event) {
        LockSyncPacket packet = of(event.getLevel(), event.getPos());
        if (!packet.marks().isEmpty()) {
            BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(event::getPlayer), packet);
        }
    }
}
