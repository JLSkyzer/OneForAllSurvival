package dev.oneforallsurvival.casino.roulette;

import dev.oneforallsurvival.casino.ChipValue;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur : un geste à la table de roulette dont le joueur a l'écran ouvert. Le serveur ne croit rien : joueur
 * en ligne, menu de cette table ouvert et à portée, mise reconstruite par {@link RouletteBet#fromWire} (une mise qui
 * n'existe pas sur le tapis est refusée), jetons pris dans l'inventaire du serveur, bornes relues.
 *
 * <p>Actions : {@code PLACE} (poser {@code count} jetons de la valeur {@code chip}), {@code CLEAR} (reprendre sa mise sur
 * cette case), {@code CLEAR_ALL} (reprendre toutes ses mises), {@code LIMITS} (un gérant règle {@code p0} = minimum,
 * {@code p1} = maximum, dans les bornes de l'équipe).
 */
public record RouletteActionPacket(net.minecraft.core.BlockPos pos, int action, int kind, int p0, int p1, int chip, int count) {

    public static final int PLACE = 0;
    public static final int CLEAR = 1;
    public static final int CLEAR_ALL = 2;
    public static final int LIMITS = 3;

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeByte(action);
        buf.writeByte(kind);
        buf.writeInt(p0);
        buf.writeInt(p1);
        buf.writeByte(chip);
        buf.writeByte(count);
    }

    public static RouletteActionPacket decode(FriendlyByteBuf buf) {
        return new RouletteActionPacket(buf.readBlockPos(), buf.readByte(), buf.readByte(), buf.readInt(), buf.readInt(),
                buf.readByte(), buf.readByte());
    }

    public static void handle(RouletteActionPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            apply(sender, packet);
        }
        context.get().setPacketHandled(true);
    }

    /** Le contrôle et le geste, sans le réseau ; vide si le paquet n'a rien à faire (client menteur, parti, trop loin). */
    public static Optional<RouletteTables.Outcome> apply(ServerPlayer player, RouletteActionPacket packet) {
        MinecraftServer server = player.server;
        if (player.connection == null || !player.connection.isAcceptingMessages()
                || server.getPlayerList().getPlayer(player.getUUID()) != player) {
            return Optional.empty();
        }
        if (!(player.containerMenu instanceof RouletteMenu menu) || !menu.pos().equals(packet.pos)
                || !menu.stillValid(player)) {
            return Optional.empty();
        }
        GlobalPos pos = GlobalPos.of(player.level().dimension(), packet.pos);
        RouletteTables tables = RouletteTables.get(server);
        RouletteTables.Outcome outcome;
        switch (packet.action) {
            case PLACE -> {
                Optional<RouletteBet> bet = RouletteBet.fromWire(packet.kind, packet.p0, packet.p1);
                ChipValue chip = packet.chip >= 0 && packet.chip < ChipValue.values().length
                        ? ChipValue.values()[packet.chip] : null;
                outcome = bet.isEmpty() ? RouletteTables.Outcome.INVALID
                        : tables.place(player, pos, bet.get(), chip, packet.count);
            }
            case CLEAR -> {
                Optional<RouletteBet> bet = RouletteBet.fromWire(packet.kind, packet.p0, packet.p1);
                outcome = bet.isEmpty() ? RouletteTables.Outcome.INVALID : tables.clear(player, pos, bet.get());
            }
            case CLEAR_ALL -> outcome = tables.clear(player, pos, null);
            case LIMITS -> outcome = tables.setLimits(player, pos, packet.p0, packet.p1);
            default -> {
                return Optional.empty();
            }
        }
        tables.send(player, pos, outcome.ordinal() + 1);
        if (menu != null) {
            menu.broadcastChanges();
        }
        return Optional.of(outcome);
    }
}
