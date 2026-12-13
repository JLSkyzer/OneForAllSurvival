package dev.oneforallsurvival.police.tape;

import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Toutes les bandes de la dimension du joueur, serveur vers client : des points, jamais un nom. */
public record TapeSyncPacket(List<Line> lines) {

    public record Line(int id, double[] a, double[] b, boolean cut) {}

    public TapeSyncPacket {
        lines = List.copyOf(lines.subList(0, Math.min(lines.size(), TapeStore.MAX_TAPES)));
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(lines.size());
        for (Line line : lines) {
            buf.writeVarInt(line.id());
            for (int i = 0; i < 3; i++) {
                buf.writeDouble(line.a()[i]);
            }
            for (int i = 0; i < 3; i++) {
                buf.writeDouble(line.b()[i]);
            }
            buf.writeBoolean(line.cut());
        }
    }

    public static TapeSyncPacket decode(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > TapeStore.MAX_TAPES) {
            throw new DecoderException("bandes : " + size);
        }
        List<Line> lines = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            lines.add(new Line(buf.readVarInt(), new double[] {buf.readDouble(), buf.readDouble(), buf.readDouble()},
                    new double[] {buf.readDouble(), buf.readDouble(), buf.readDouble()}, buf.readBoolean()));
        }
        return new TapeSyncPacket(lines);
    }

    public static void handle(TapeSyncPacket packet, Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.police.tape.client.ClientTapes.receive(packet));
    }
}
