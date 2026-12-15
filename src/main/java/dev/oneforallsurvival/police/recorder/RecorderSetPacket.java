package dev.oneforallsurvival.police.recorder;

import dev.oneforallsurvival.police.recorder.RecorderRules.Zone;
import io.netty.handler.codec.DecoderException;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur : régler la zone d'un enregistreur (lot P5, tâche 6). Rien n'est cru : le serveur relit la distance, le
 * droit (propriétaire ou équipe) et ramène les tailles sous les maxima réglés.
 */
public record RecorderSetPacket(BlockPos pos, int x, int y, int z) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeVarInt(x);
        buf.writeVarInt(y);
        buf.writeVarInt(z);
    }

    public static RecorderSetPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int x = buf.readVarInt();
        int y = buf.readVarInt();
        int z = buf.readVarInt();
        if (Math.abs(x) > RecorderOpenPacket.MAX_SIZE * 4 || Math.abs(y) > RecorderOpenPacket.MAX_SIZE * 4
                || Math.abs(z) > RecorderOpenPacket.MAX_SIZE * 4) {
            throw new DecoderException("zone hors bornes");
        }
        return new RecorderSetPacket(pos, x, y, z);
    }

    public static void handle(RecorderSetPacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().setPacketHandled(true);
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            RecorderService.set(sender, packet.pos(), new Zone(packet.x(), packet.y(), packet.z()));
        }
    }
}
