package dev.oneforallsurvival.casino.blackjack;

import dev.oneforallsurvival.casino.ChipValue;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur : un geste à la table de blackjack dont le joueur a l'écran ouvert. Le serveur ne croit rien : joueur en
 * ligne, menu de cette table ouvert et à portée, jetons pris dans l'inventaire du serveur, tour et règles relus par la table.
 *
 * <p>Actions : {@code BET} (poser {@code count} jetons de la valeur {@code chip}), {@code CLEAR} (reprendre sa mise),
 * {@code LIMITS} (un gérant règle {@code p0} = minimum, {@code p1} = maximum, dans les bornes de l'équipe), puis les quatre
 * gestes de la main : {@code HIT}, {@code STAND}, {@code DOUBLE}, {@code SPLIT}.
 */
public record BlackjackActionPacket(BlockPos pos, int action, int chip, int count, int p0, int p1) {

    public static final int BET = 0;
    public static final int CLEAR = 1;
    public static final int LIMITS = 2;
    public static final int HIT = 3;
    public static final int STAND = 4;
    public static final int DOUBLE = 5;
    public static final int SPLIT = 6;

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeByte(action);
        buf.writeByte(chip);
        buf.writeByte(count);
        buf.writeInt(p0);
        buf.writeInt(p1);
    }

    public static BlackjackActionPacket decode(FriendlyByteBuf buf) {
        return new BlackjackActionPacket(buf.readBlockPos(), buf.readByte(), buf.readByte(), buf.readByte(), buf.readInt(),
                buf.readInt());
    }

    public static void handle(BlackjackActionPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            apply(sender, packet);
        }
        context.get().setPacketHandled(true);
    }

    /** Le contrôle et le geste, sans le réseau ; vide si le paquet n'a rien à faire (client menteur, parti, trop loin). */
    public static Optional<BlackjackTables.Outcome> apply(ServerPlayer player, BlackjackActionPacket packet) {
        MinecraftServer server = player.server;
        if (player.connection == null || !player.connection.isAcceptingMessages()
                || server.getPlayerList().getPlayer(player.getUUID()) != player) {
            return Optional.empty();
        }
        if (!(player.containerMenu instanceof BlackjackMenu menu) || !menu.pos().equals(packet.pos)
                || !menu.stillValid(player)) {
            return Optional.empty();
        }
        GlobalPos pos = GlobalPos.of(player.level().dimension(), packet.pos);
        BlackjackTables tables = BlackjackTables.get(server);
        BlackjackTables.Outcome outcome;
        switch (packet.action) {
            case BET -> {
                ChipValue chip = packet.chip >= 0 && packet.chip < ChipValue.values().length
                        ? ChipValue.values()[packet.chip] : null;
                outcome = tables.bet(player, pos, chip, packet.count);
            }
            case CLEAR -> outcome = tables.clear(player, pos);
            case LIMITS -> outcome = tables.setLimits(player, pos, packet.p0, packet.p1);
            case HIT -> outcome = tables.act(player, pos, BlackjackTable.Action.HIT);
            case STAND -> outcome = tables.act(player, pos, BlackjackTable.Action.STAND);
            case DOUBLE -> outcome = tables.act(player, pos, BlackjackTable.Action.DOUBLE);
            case SPLIT -> outcome = tables.act(player, pos, BlackjackTable.Action.SPLIT);
            default -> {
                return Optional.empty();
            }
        }
        tables.send(player, pos, outcome.ordinal() + 1);
        menu.broadcastChanges();
        return Optional.of(outcome);
    }
}
