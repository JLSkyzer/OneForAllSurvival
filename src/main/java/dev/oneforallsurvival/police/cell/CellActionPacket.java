package dev.oneforallsurvival.police.cell;

import dev.oneforallsurvival.phone.social.PacketBounds;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur (lot P2, tâche 7) : un geste de l'écran de la porte de cellule. Le serveur revérifie tout
 * ({@link CellService#receive}) : le porteur de clé, la porte, la distance, la personne et la durée.
 */
public record CellActionPacket(BlockPos door, Action action, int target, int minutes) {

    public enum Action { JAIL, RELEASE, OPEN }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(door);
        buf.writeByte(action.ordinal());
        buf.writeVarInt(target);
        buf.writeVarInt(minutes);
    }

    public static CellActionPacket decode(FriendlyByteBuf buf) {
        return new CellActionPacket(buf.readBlockPos(),
                PacketBounds.pick(Action.values(), buf.readUnsignedByte(), "geste"), buf.readVarInt(),
                buf.readVarInt());
    }

    public static void handle(CellActionPacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().setPacketHandled(true);
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            CellService.receive(sender, packet);
        }
    }
}
