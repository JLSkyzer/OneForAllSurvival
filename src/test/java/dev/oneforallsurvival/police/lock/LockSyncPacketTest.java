package dev.oneforallsurvival.police.lock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class LockSyncPacketTest {

    @Test
    void allerRetour() {
        LockSyncPacket sent = new LockSyncPacket(42L, List.of(new LockSyncPacket.Mark(new BlockPos(1, 70, -3), false),
                new LockSyncPacket.Mark(new BlockPos(2, 71, -3), true)));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        sent.encode(buf);
        assertEquals(sent, LockSyncPacket.decode(buf));
    }

    @Test
    void unNombreHorsBornesEstRefuse() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeLong(0L);
        buf.writeVarInt(LockSyncPacket.MAX_MARKS + 1);
        assertThrows(DecoderException.class, () -> LockSyncPacket.decode(buf));
    }
}
