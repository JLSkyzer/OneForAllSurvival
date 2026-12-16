package dev.oneforallsurvival.casino.slots;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client : l'état d'une machine à sous, pour tout joueur à 32 blocs ou moins (les rouleaux se dessinent dans le
 * monde) et pour celui qui a son écran ouvert (ses bornes, son dernier gain).
 *
 * <p>Le client ne reçoit que de quoi dessiner : les trois cases où les rouleaux s'arrêtent (le symbole de chacune se lit dans la
 * bande, {@link SlotReels}), l'âge du tour en tics (le client place les rouleaux selon cet âge : un joueur qui arrive en cours de
 * tour reprend au bon moment) et la cagnotte affichée. {@code age} vaut -1 quand la machine est au repos (les rouleaux sont alors
 * posés sur {@code stops}). {@code code} = résultat du dernier geste du joueur (0 : aucun, sinon {@code Outcome.ordinal() + 1}).
 */
public record SlotStatePacket(BlockPos pos, String casino, int age, int spinTicks, int resultTicks, int[] stops, boolean jackpot,
        int multiple, long stake, long paid, boolean mine, long pool, long min, long max, long floor, long ceiling,
        long fullStake, boolean manage, long lastStaked, long lastPaid, int returnTenThousandths, int code) {

    public boolean spinning() {
        return age >= 0;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(casino, 64);
        buf.writeInt(age);
        buf.writeVarInt(spinTicks);
        buf.writeVarInt(resultTicks);
        for (int i = 0; i < SlotReels.REELS; i++) {
            buf.writeByte(stops[i]);
        }
        buf.writeBoolean(jackpot);
        buf.writeVarInt(multiple);
        buf.writeVarLong(stake);
        buf.writeVarLong(paid);
        buf.writeBoolean(mine);
        buf.writeVarLong(pool);
        buf.writeVarLong(min);
        buf.writeVarLong(max);
        buf.writeVarLong(floor);
        buf.writeVarLong(ceiling);
        buf.writeVarLong(fullStake);
        buf.writeBoolean(manage);
        buf.writeLong(lastStaked);
        buf.writeLong(lastPaid);
        buf.writeVarInt(returnTenThousandths);
        buf.writeByte(code);
    }

    public static SlotStatePacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        String casino = buf.readUtf(64);
        int age = buf.readInt();
        int spinTicks = buf.readVarInt();
        int resultTicks = buf.readVarInt();
        int[] stops = new int[SlotReels.REELS];
        for (int i = 0; i < stops.length; i++) {
            stops[i] = Math.floorMod(buf.readByte(), SlotReels.length());
        }
        return new SlotStatePacket(pos, casino, age, spinTicks, resultTicks, stops, buf.readBoolean(), buf.readVarInt(),
                buf.readVarLong(), buf.readVarLong(), buf.readBoolean(), buf.readVarLong(), buf.readVarLong(),
                buf.readVarLong(), buf.readVarLong(), buf.readVarLong(), buf.readVarLong(), buf.readBoolean(),
                buf.readLong(), buf.readLong(), buf.readVarInt(), buf.readByte());
    }

    public static void handle(SlotStatePacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.casino.client.SlotClient.accept(packet)));
        context.get().setPacketHandled(true);
    }
}
