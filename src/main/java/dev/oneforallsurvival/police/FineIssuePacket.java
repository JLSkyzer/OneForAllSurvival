package dev.oneforallsurvival.police;

import dev.oneforallsurvival.phone.social.PacketBounds;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur (lot P2, tâche 7) : dresser une contravention. {@code motif} vide : motif libre {@code label} /
 * {@code amount}. Le serveur n'en croit rien : le carnet doit être en main, et {@link FineService#issue} revérifie tout.
 */
public record FineIssuePacket(int target, String motif, String label, long amount) {

    public FineIssuePacket {
        motif = PacketBounds.cut(motif, FineOpenPacket.MAX_ID);
        label = PacketBounds.cut(label, FineRules.LABEL_MAX);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(target);
        buf.writeUtf(motif, FineOpenPacket.MAX_ID);
        buf.writeUtf(label, FineRules.LABEL_MAX);
        buf.writeVarLong(amount);
    }

    public static FineIssuePacket decode(FriendlyByteBuf buf) {
        return new FineIssuePacket(buf.readVarInt(), buf.readUtf(FineOpenPacket.MAX_ID),
                buf.readUtf(FineRules.LABEL_MAX), buf.readVarLong());
    }

    public static void handle(FineIssuePacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().setPacketHandled(true);
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            FineService.receive(sender, packet);
        }
    }
}
