package dev.oneforallsurvival.police.lock;

import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client : les serrures d'un morceau, en entier (la liste remplace celle que le client avait). Ni numéro
 * ni propriétaire : le client ne dessine que la présence et le forçage.
 */
public record LockSyncPacket(long chunk, List<Mark> marks) {

    /** Une serrure fermée ({@code forced} faux), ou un bloc forcé. */
    public record Mark(BlockPos pos, boolean forced) {}

    /** Borne d'un morceau : au-delà, le reste n'est pas dessiné. */
    public static final int MAX_MARKS = 4096;

    public LockSyncPacket {
        marks = List.copyOf(marks.size() > MAX_MARKS ? marks.subList(0, MAX_MARKS) : marks);
    }

    public ChunkPos chunkPos() {
        return new ChunkPos(chunk);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeLong(chunk);
        buf.writeVarInt(marks.size());
        for (Mark mark : marks) {
            buf.writeBlockPos(mark.pos());
            buf.writeBoolean(mark.forced());
        }
    }

    public static LockSyncPacket decode(FriendlyByteBuf buf) {
        long chunk = buf.readLong();
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_MARKS) {
            throw new DecoderException("serrures d'un morceau hors bornes : " + size);
        }
        List<Mark> marks = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            marks.add(new Mark(buf.readBlockPos(), buf.readBoolean()));
        }
        return new LockSyncPacket(chunk, marks);
    }

    public static void handle(LockSyncPacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().setPacketHandled(true);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.police.lock.client.ClientLocks.receive(packet));
    }
}
