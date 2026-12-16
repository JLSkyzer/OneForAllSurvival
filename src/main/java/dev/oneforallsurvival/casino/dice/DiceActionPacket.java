package dev.oneforallsurvival.casino.dice;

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
 * Client vers serveur : un geste à la table de dés dont le joueur a l'écran ouvert. Le serveur ne croit rien : joueur en ligne,
 * menu de cette table ouvert et à portée, jetons pris dans l'inventaire du serveur, tour et règles relus par la table. Le client
 * ne donne jamais un dé : {@code THROW} ne porte aucune valeur, les faces sont tirées par le serveur.
 *
 * <p>Actions : {@code BET} (poser {@code count} jetons de la valeur {@code chip} : ouvrir l'offre ou égaler celle du premier
 * joueur), {@code CLEAR} (reprendre sa mise), {@code LIMITS} (un gérant règle {@code p0} = minimum, {@code p1} = maximum, dans les
 * bornes de l'équipe), {@code COMMISSION} (un gérant règle {@code p0} pour cent de commission, dans les bornes de l'équipe),
 * {@code THROW} (lancer ses deux dés).
 */
public record DiceActionPacket(BlockPos pos, int action, int chip, int count, int p0, int p1) {

    public static final int BET = 0;
    public static final int CLEAR = 1;
    public static final int LIMITS = 2;
    public static final int COMMISSION = 3;
    public static final int THROW = 4;

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeByte(action);
        buf.writeByte(chip);
        buf.writeByte(count);
        buf.writeInt(p0);
        buf.writeInt(p1);
    }

    public static DiceActionPacket decode(FriendlyByteBuf buf) {
        return new DiceActionPacket(buf.readBlockPos(), buf.readByte(), buf.readByte(), buf.readByte(), buf.readInt(),
                buf.readInt());
    }

    public static void handle(DiceActionPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            apply(sender, packet);
        }
        context.get().setPacketHandled(true);
    }

    /** Le contrôle et le geste, sans le réseau ; vide si le paquet n'a rien à faire (client menteur, parti, trop loin). */
    public static Optional<DiceTables.Outcome> apply(ServerPlayer player, DiceActionPacket packet) {
        MinecraftServer server = player.server;
        if (player.connection == null || !player.connection.isAcceptingMessages()
                || server.getPlayerList().getPlayer(player.getUUID()) != player) {
            return Optional.empty();
        }
        if (!(player.containerMenu instanceof DiceMenu menu) || !menu.pos().equals(packet.pos) || !menu.stillValid(player)) {
            return Optional.empty();
        }
        GlobalPos pos = GlobalPos.of(player.level().dimension(), packet.pos);
        DiceTables tables = DiceTables.get(server);
        DiceTables.Outcome outcome;
        switch (packet.action) {
            case BET -> {
                ChipValue chip = packet.chip >= 0 && packet.chip < ChipValue.values().length
                        ? ChipValue.values()[packet.chip] : null;
                outcome = tables.bet(player, pos, chip, packet.count);
            }
            case CLEAR -> outcome = tables.clear(player, pos);
            case LIMITS -> outcome = tables.setLimits(player, pos, packet.p0, packet.p1);
            case COMMISSION -> outcome = tables.setCommission(player, pos, packet.p0);
            case THROW -> outcome = tables.throwDice(player, pos);
            default -> {
                return Optional.empty();
            }
        }
        tables.send(player, pos, outcome.ordinal() + 1);
        menu.broadcastChanges();
        return Optional.of(outcome);
    }
}
