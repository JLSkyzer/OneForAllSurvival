package dev.oneforallsurvival.casino.roulette;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client : l'état d'une table de roulette pour le joueur qui a son écran ouvert (phase, temps restant,
 * dernier numéro et historique, bornes, ses mises, ce que le dernier lancer lui a rapporté). Le client ne reçoit que de
 * quoi dessiner : le tirage et les gains restent au serveur. {@code code} = résultat du dernier geste du joueur (0 : aucun,
 * sinon {@code Outcome.ordinal() + 1}).
 */
public record RouletteStatePacket(BlockPos pos, String casino, int phase, int remaining, int winning,
        List<Integer> history, long min, long max, long floor, long ceiling, boolean manage, List<Mine> mine,
        long lastStaked, long lastPaid, int players, long tableTotal, int code) {

    /** Une mise du joueur : son genre, ses deux paramètres et les unités posées. */
    public record Mine(int kind, int p0, int p1, long units) {}

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(casino, 64);
        buf.writeByte(phase);
        buf.writeVarInt(remaining);
        buf.writeByte(winning);
        buf.writeVarInt(history.size());
        history.forEach(buf::writeByte);
        buf.writeVarLong(min);
        buf.writeVarLong(max);
        buf.writeVarLong(floor);
        buf.writeVarLong(ceiling);
        buf.writeBoolean(manage);
        buf.writeVarInt(mine.size());
        for (Mine m : mine) {
            buf.writeByte(m.kind);
            buf.writeByte(m.p0);
            buf.writeByte(m.p1);
            buf.writeVarLong(m.units);
        }
        buf.writeLong(lastStaked);
        buf.writeLong(lastPaid);
        buf.writeVarInt(players);
        buf.writeVarLong(tableTotal);
        buf.writeByte(code);
    }

    public static RouletteStatePacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        String casino = buf.readUtf(64);
        int phase = buf.readByte();
        int remaining = buf.readVarInt();
        int winning = buf.readByte();
        int historySize = Math.min(buf.readVarInt(), 64);
        List<Integer> history = new ArrayList<>();
        for (int i = 0; i < historySize; i++) {
            history.add((int) buf.readByte());
        }
        long min = buf.readVarLong();
        long max = buf.readVarLong();
        long floor = buf.readVarLong();
        long ceiling = buf.readVarLong();
        boolean manage = buf.readBoolean();
        int mineSize = Math.min(buf.readVarInt(), 1024);
        List<Mine> mine = new ArrayList<>();
        for (int i = 0; i < mineSize; i++) {
            mine.add(new Mine(buf.readByte(), buf.readByte(), buf.readByte(), buf.readVarLong()));
        }
        long lastStaked = buf.readLong();
        long lastPaid = buf.readLong();
        int players = buf.readVarInt();
        long total = buf.readVarLong();
        int code = buf.readByte();
        return new RouletteStatePacket(pos, casino, phase, remaining, winning, history, min, max, floor, ceiling, manage,
                mine, lastStaked, lastPaid, players, total, code);
    }

    public static void handle(RouletteStatePacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.casino.client.RouletteScreen.accept(packet)));
        context.get().setPacketHandled(true);
    }
}
