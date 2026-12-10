package dev.oneforallsurvival.police;

import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur (lot P1, tâche 5) : la touche « se débattre » est maintenue (redite toutes les demi-secondes) ou vient
 * d'être relâchée. Le serveur n'en croit que cela : il l'ignore d'un joueur libre et la tient pour relâchée s'il n'a rien
 * reçu depuis {@link RestraintService#STRUGGLE_TIMEOUT_TICKS} tics.
 */
public record StrugglePacket(boolean held) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(held);
    }

    public static StrugglePacket decode(FriendlyByteBuf buf) {
        return new StrugglePacket(buf.readBoolean());
    }

    public static void handle(StrugglePacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().setPacketHandled(true);
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            RestraintService.struggle(sender, packet.held());
        }
    }
}
