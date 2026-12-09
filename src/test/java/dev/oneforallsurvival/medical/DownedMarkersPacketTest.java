package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.medical.DownedMarkersPacket.Marker;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class DownedMarkersPacketTest {

    private static Marker marker(int i) {
        return new Marker(new UUID(0, i), "Robin" + i, 10.5 + i, 64, -20.25, 300 - i);
    }

    private static DownedMarkersPacket relu(DownedMarkersPacket packet) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        packet.encode(buf);
        DownedMarkersPacket back = DownedMarkersPacket.decode(buf);
        assertEquals(0, buf.readableBytes(), "tout est lu");
        return back;
    }

    @Test
    void uneListeSeRelitTelleQuelle() {
        DownedMarkersPacket p = new DownedMarkersPacket(List.of(marker(1), marker(2)));
        assertEquals(p, relu(p));
    }

    @Test
    void uneListeVideEffaceTout() {
        assertTrue(relu(new DownedMarkersPacket(List.of())).markers().isEmpty());
    }

    @Test
    void laListeEstBorneeALaConstruction() {
        List<Marker> many = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            many.add(marker(i));
        }
        assertEquals(DownedMarkersPacket.MAX_MARKERS, new DownedMarkersPacket(many).markers().size());
    }

    @Test
    void unNomTropLongEstCoupe() {
        Marker m = new Marker(UUID.randomUUID(), "x".repeat(100), 0, 0, 0, 5);
        assertEquals(DownedMarkersPacket.MAX_NAME, m.name().length());
    }

    @Test
    void leTempsRestantEstBorne() {
        assertEquals(0, new Marker(UUID.randomUUID(), "a", 0, 0, 0, -5).secondsLeft());
        assertEquals(DownedMarkersPacket.MAX_SECONDS,
                new Marker(UUID.randomUUID(), "a", 0, 0, 0, Integer.MAX_VALUE).secondsLeft());
    }

    @Test
    void unCompteHorsBornesEstRefuseAvantDeRienLire() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(DownedMarkersPacket.MAX_MARKERS + 1);
        assertThrows(DecoderException.class, () -> DownedMarkersPacket.decode(buf));
    }

    @Test
    void uneCoordonneeHorsBornesEstRefusee() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(1);
        buf.writeUUID(UUID.randomUUID());
        buf.writeUtf("Robin", DownedMarkersPacket.MAX_NAME);
        buf.writeDouble(Double.NaN);
        buf.writeDouble(64);
        buf.writeDouble(0);
        buf.writeVarInt(10);
        assertThrows(DecoderException.class, () -> DownedMarkersPacket.decode(buf));
    }

    @Test
    void uneCoordonneeNonFinieEstRamenee() {
        Marker m = new Marker(UUID.randomUUID(), "Robin", Double.POSITIVE_INFINITY, 64, 0, 10);
        Marker back = relu(new DownedMarkersPacket(List.of(m))).markers().get(0);
        assertEquals(0.0, back.x());
    }

    @Test
    void leToStringNeMontreNiIdentifiantNiNom() {
        Marker m = new Marker(UUID.randomUUID(), "Robin", 1, 2, 3, 10);
        String text = m.toString() + new DownedMarkersPacket(List.of(m));
        assertFalse(text.contains(m.player().toString()), text);
        assertFalse(text.contains("Robin"), text);
    }
}
