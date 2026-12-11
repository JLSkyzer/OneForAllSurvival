package dev.oneforallsurvival.grid.supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** L'aller-retour des gestes du panneau du poste, motif compris (lot maire M3, tâche 2). */
class PowerActionPacketTest {

    private static final BlockPos POSTE = new BlockPos(12, 70, -40);

    @Test
    void leMotifFaitLAllerRetourASaBorne() {
        String motif = "m".repeat(PowerActionPacket.MAX_REASON);
        for (PowerActionPacket p : new PowerActionPacket[] {PowerActionPacket.price(POSTE, 5L, motif),
                PowerActionPacket.subscription(POSTE, 7L, motif),
                PowerActionPacket.onMeter(PowerActionPacket.CUT, POSTE, new UUID(1, 2), motif),
                PowerActionPacket.openTill(POSTE)}) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            try {
                p.encode(buf);
                assertEquals(p, PowerActionPacket.decode(buf));
                assertEquals(0, buf.readableBytes());
            } finally {
                buf.release();
            }
        }
    }

    @Test
    void unMotifTropLongNeSeLitPas() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeVarInt(PowerActionPacket.SET_PRICE);
            buf.writeBlockPos(POSTE);
            buf.writeBoolean(false);
            buf.writeLong(5L);
            buf.writeUtf("");
            buf.writeUtf("m".repeat(PowerActionPacket.MAX_REASON + 1));
            assertThrows(DecoderException.class, () -> PowerActionPacket.decode(buf));
        } finally {
            buf.release();
        }
    }
}
