package dev.oneforallsurvival.police.alert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.police.alert.AlertMarkersPacket.Marker;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** Le paquet des repères d'alerte : aller-retour, bornes, aucun nom dans le texte (lot P5, tâche 1). */
class AlertMarkersPacketTest {

    private static AlertMarkersPacket roundTrip(AlertMarkersPacket sent) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        sent.encode(buf);
        AlertMarkersPacket got = AlertMarkersPacket.decode(buf);
        assertEquals(0, buf.readableBytes());
        return got;
    }

    @Test
    void allerRetour() {
        Marker m = new Marker(7, AlertKind.ALARM, "Bijouterie", 10.5, 64, -3.25, 240);
        AlertMarkersPacket got = roundTrip(new AlertMarkersPacket(List.of(m)));
        assertEquals(List.of(m), got.markers());
    }

    @Test
    void auPlus32RepresEnvoyes() {
        List<Marker> many = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            many.add(new Marker(i, AlertKind.WHISTLE, "x", 0, 0, 0, 10));
        }
        assertEquals(AlertMarkersPacket.MAX_MARKERS, roundTrip(new AlertMarkersPacket(many)).markers().size());
    }

    @Test
    void unNombreDeRepresTropGrandEstRefuse() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(AlertMarkersPacket.MAX_MARKERS + 1);
        assertThrows(DecoderException.class, () -> AlertMarkersPacket.decode(buf));
    }

    @Test
    void unTypeInconnuOuUneCoordonneeFolleSontRefuses() {
        FriendlyByteBuf bad = new FriendlyByteBuf(Unpooled.buffer());
        bad.writeVarInt(1);
        bad.writeVarInt(1);
        bad.writeVarInt(99);
        assertThrows(RuntimeException.class, () -> AlertMarkersPacket.decode(bad));

        FriendlyByteBuf far = new FriendlyByteBuf(Unpooled.buffer());
        far.writeVarInt(1);
        far.writeVarInt(1);
        far.writeVarInt(0);
        far.writeUtf("x", AlertRules.MAX_LABEL);
        far.writeDouble(1.0e12);
        far.writeDouble(0);
        far.writeDouble(0);
        far.writeVarInt(5);
        assertThrows(DecoderException.class, () -> AlertMarkersPacket.decode(far));
    }

    @Test
    void laChaineNeMontrePasLeNom() {
        Marker m = new Marker(1, AlertKind.WHISTLE, "Jean Dupont", 0, 0, 0, 5);
        assertFalse(m.toString().contains("Jean"));
        assertTrue(new AlertMarkersPacket(List.of(m)).toString().contains("1"));
    }
}
