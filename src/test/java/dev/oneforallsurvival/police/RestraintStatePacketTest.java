package dev.oneforallsurvival.police;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class RestraintStatePacketTest {

    private static RestraintStatePacket aller(RestraintStatePacket packet) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        packet.encode(buf);
        RestraintStatePacket lu = RestraintStatePacket.decode(buf);
        assertEquals(0, buf.readableBytes());
        return lu;
    }

    @Test
    void allerEtRetour() {
        UUID id = UUID.randomUUID();
        for (RestraintStatePacket p : new RestraintStatePacket[] {RestraintStatePacket.free(),
                new RestraintStatePacket(true, 0L, Optional.empty()),
                new RestraintStatePacket(true, 1_234_567L, Optional.of(id))}) {
            assertEquals(p, aller(p));
        }
    }

    @Test
    void lesBornesSontPoseesALaConstruction() {
        assertEquals(0L, new RestraintStatePacket(true, -5L, Optional.empty()).connectedMillis());
        assertEquals(RestraintStatePacket.MAX_CONNECTED_MILLIS,
                new RestraintStatePacket(true, Long.MAX_VALUE, Optional.empty()).connectedMillis());
        RestraintStatePacket libre = new RestraintStatePacket(false, 9_000L, Optional.of(UUID.randomUUID()));
        assertEquals(RestraintStatePacket.free(), libre);
    }

    @Test
    void unCompteHorsBornesEstRefuseALaLecture() {
        for (long faux : new long[] {-1L, RestraintStatePacket.MAX_CONNECTED_MILLIS + 1}) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeBoolean(true);
            buf.writeVarLong(faux);
            buf.writeBoolean(false);
            assertThrows(DecoderException.class, () -> RestraintStatePacket.decode(buf));
        }
    }

    @Test
    void leTexteNeDitAucunIdentifiant() {
        UUID id = UUID.randomUUID();
        String texte = new RestraintStatePacket(true, 1L, Optional.of(id)).toString();
        assertFalse(texte.contains(id.toString()), texte);
        assertFalse(texte.contains(id.toString().substring(0, 8)), texte);
    }
}
