package dev.oneforallsurvival.police;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class StrugglePacketTest {

    @Test
    void allerEtRetourSurUnSeulOctet() {
        for (boolean tenue : new boolean[] {true, false}) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            new StrugglePacket(tenue).encode(buf);
            assertEquals(1, buf.readableBytes());
            assertEquals(new StrugglePacket(tenue), StrugglePacket.decode(buf));
        }
    }
}
