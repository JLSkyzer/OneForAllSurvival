package dev.oneforallsurvival.casino.dice;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client : l'état d'une table de dés, pour tout joueur à 32 blocs ou moins (les dés posés sur la table se dessinent
 * dans le monde) et pour celui qui a son écran ouvert (son lancer permis, ses bornes, son dernier gain).
 *
 * <p>Aucune identité à la table : seulement la place (« Place 1 », « Place 2 ») et celle du joueur ({@code mySeat}, -1 s'il
 * regarde seulement). Chaque lancer porte son âge en tics (le temps écoulé depuis qu'il est lancé) : le client en tire l'animation
 * (roulé de {@link DiceRules#ROLL_TICKS} tics), donc un joueur qui arrive en cours de lancer reprend au bon moment. Les faces
 * lancées sont envoyées d'emblée : comme sur une vraie table, le roulé est un spectacle, le résultat est déjà joué. {@code code} =
 * résultat du dernier geste du joueur (0 : aucun, sinon {@code Outcome.ordinal() + 1}).
 */
public record DiceStatePacket(BlockPos pos, String casino, int phase, int remaining, List<SeatView> seats, int mySeat,
        boolean canThrow, long offered, int lockedPercent, int percent, int winner, boolean forfeit, int ties, long min,
        long max, long floor, long ceiling, int commissionFloor, int commissionCeiling, boolean manage, long lastStaked,
        long lastPaid, int code) {

    /** Une place occupée : son numéro (0 ou 1), sa mise, ses deux dés (0 : pas encore lancés) et l'âge du lancer (-1 : pas lancé). */
    public record SeatView(int index, long staked, int first, int second, int throwAge) {
        public boolean thrown() {
            return first > 0;
        }
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(casino, 64);
        buf.writeByte(phase);
        buf.writeVarInt(remaining);
        buf.writeByte(seats.size());
        for (SeatView seat : seats) {
            buf.writeByte(seat.index);
            buf.writeVarLong(seat.staked);
            buf.writeByte(seat.first);
            buf.writeByte(seat.second);
            buf.writeInt(seat.throwAge);
        }
        buf.writeByte(mySeat);
        buf.writeBoolean(canThrow);
        buf.writeVarLong(offered);
        buf.writeByte(lockedPercent);
        buf.writeByte(percent);
        buf.writeByte(winner);
        buf.writeBoolean(forfeit);
        buf.writeVarInt(ties);
        buf.writeVarLong(min);
        buf.writeVarLong(max);
        buf.writeVarLong(floor);
        buf.writeVarLong(ceiling);
        buf.writeByte(commissionFloor);
        buf.writeByte(commissionCeiling);
        buf.writeBoolean(manage);
        buf.writeLong(lastStaked);
        buf.writeLong(lastPaid);
        buf.writeByte(code);
    }

    public static DiceStatePacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        String casino = buf.readUtf(64);
        int phase = buf.readByte();
        int remaining = buf.readVarInt();
        int seatCount = Math.min(buf.readByte(), DiceTable.SEATS);
        List<SeatView> seats = new ArrayList<>();
        for (int i = 0; i < seatCount; i++) {
            seats.add(new SeatView(buf.readByte(), buf.readVarLong(), buf.readByte(), buf.readByte(), buf.readInt()));
        }
        return new DiceStatePacket(pos, casino, phase, remaining, seats, buf.readByte(), buf.readBoolean(), buf.readVarLong(),
                buf.readByte(), buf.readByte(), buf.readByte(), buf.readBoolean(), buf.readVarInt(), buf.readVarLong(),
                buf.readVarLong(), buf.readVarLong(), buf.readVarLong(), buf.readByte(), buf.readByte(), buf.readBoolean(),
                buf.readLong(), buf.readLong(), buf.readByte());
    }

    public static void handle(DiceStatePacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.casino.client.DiceClient.accept(packet)));
        context.get().setPacketHandled(true);
    }
}
