package dev.oneforallsurvival.police.poster;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** Le formulaire d'un avis de recherche, client vers serveur, qui revalide tout. */
public record PosterSubmitPacket(BlockPos pos, String name, String reason, String description, String reward) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(name, PosterRules.NAME);
        buf.writeUtf(reason, PosterRules.REASON);
        buf.writeUtf(description, PosterRules.DESCRIPTION);
        buf.writeUtf(reward, PosterRules.REWARD);
    }

    public static PosterSubmitPacket decode(FriendlyByteBuf buf) {
        return new PosterSubmitPacket(buf.readBlockPos(), buf.readUtf(PosterRules.NAME),
                buf.readUtf(PosterRules.REASON), buf.readUtf(PosterRules.DESCRIPTION),
                buf.readUtf(PosterRules.REWARD));
    }

    public static void handle(PosterSubmitPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            PosterService.submit(sender, packet.pos(),
                    new PosterRules.Text(packet.name(), packet.reason(), packet.description(), packet.reward()));
        }
    }
}
