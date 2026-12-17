package dev.oneforallsurvival.casino.roulette;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client : de quoi dessiner la roue et la bille d'une table, pour tout joueur à
 * {@link RouletteTables#NEAR_RANGE} blocs ou moins (feature 115). Le numéro tiré, la graine, l'âge du lancer en tics, sa
 * durée et le temps d'affichage qui suit. Le mouvement entier se calcule de ces valeurs ({@link RouletteWheel}), donc tous
 * les joueurs voient le même lancer et un arrivant le reprend au bon moment. {@code winning} vaut -1 pour une table qui n'a
 * pas encore lancé.
 */
public record RouletteSpinPacket(BlockPos pos, int winning, int seed, int age, int spinTicks, int holdTicks) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeByte(winning);
        buf.writeInt(seed);
        buf.writeVarInt(age);
        buf.writeVarInt(spinTicks);
        buf.writeVarInt(holdTicks);
    }

    public static RouletteSpinPacket decode(FriendlyByteBuf buf) {
        return new RouletteSpinPacket(buf.readBlockPos(), buf.readByte(), buf.readInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt());
    }

    public static void handle(RouletteSpinPacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.casino.client.RouletteSpins.accept(packet)));
        context.get().setPacketHandled(true);
    }
}
