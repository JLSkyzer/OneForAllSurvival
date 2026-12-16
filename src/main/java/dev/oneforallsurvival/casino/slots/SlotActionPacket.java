package dev.oneforallsurvival.casino.slots;

import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur : un geste à la machine à sous dont le joueur a l'écran ouvert. Le serveur ne croit rien : joueur en ligne,
 * menu de cette machine ouvert et à portée, jetons pris dans l'inventaire du serveur, mise relue entre les bornes.
 *
 * <p>Actions : {@code PULL} (tirer le levier avec {@code p0} jetons de 1, {@code p1} de 5 et {@code p2} de 25) et
 * {@code LIMITS} (un gérant règle {@code p0} = minimum, {@code p1} = maximum, dans les bornes de l'équipe).
 */
public record SlotActionPacket(BlockPos pos, int action, int p0, int p1, int p2) {

    public static final int PULL = 0;
    public static final int LIMITS = 1;

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeByte(action);
        buf.writeInt(p0);
        buf.writeInt(p1);
        buf.writeInt(p2);
    }

    public static SlotActionPacket decode(FriendlyByteBuf buf) {
        return new SlotActionPacket(buf.readBlockPos(), buf.readByte(), buf.readInt(), buf.readInt(), buf.readInt());
    }

    public static void handle(SlotActionPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            apply(sender, packet);
        }
        context.get().setPacketHandled(true);
    }

    /** Le contrôle et le geste, sans le réseau ; vide si le paquet n'a rien à faire (client menteur, parti, trop loin). */
    public static Optional<SlotMachines.Outcome> apply(ServerPlayer player, SlotActionPacket packet) {
        MinecraftServer server = player.server;
        if (player.connection == null || !player.connection.isAcceptingMessages()
                || server.getPlayerList().getPlayer(player.getUUID()) != player) {
            return Optional.empty();
        }
        if (!(player.containerMenu instanceof SlotMenu menu) || !menu.pos().equals(packet.pos) || !menu.stillValid(player)) {
            return Optional.empty();
        }
        GlobalPos pos = GlobalPos.of(player.level().dimension(), packet.pos);
        SlotMachines machines = SlotMachines.get(server);
        SlotMachines.Outcome outcome;
        switch (packet.action) {
            case PULL -> outcome = machines.pull(player, pos, packet.p0, packet.p1, packet.p2);
            case LIMITS -> outcome = machines.setLimits(player, pos, packet.p0, packet.p1);
            default -> {
                return Optional.empty();
            }
        }
        machines.send(player, pos, outcome.ordinal() + 1);
        menu.broadcastChanges();
        return Optional.of(outcome);
    }
}
