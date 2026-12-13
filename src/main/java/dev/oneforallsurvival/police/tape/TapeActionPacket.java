package dev.oneforallsurvival.police.tape;

import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** Le clic d'un joueur sur la bande qu'il regarde : {@code strike} pour le clic gauche. */
public record TapeActionPacket(int id, boolean strike) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(id);
        buf.writeBoolean(strike);
    }

    public static TapeActionPacket decode(FriendlyByteBuf buf) {
        return new TapeActionPacket(buf.readVarInt(), buf.readBoolean());
    }

    public static void handle(TapeActionPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            TapeService.act(sender, packet.id(), packet.strike());
        }
    }
}
