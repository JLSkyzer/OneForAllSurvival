package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.phone.message.PhoneMessageActionPacket;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VoiceBridgeMessagesTest {

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static Optional<VoiceBridgeMessages.Gesture> read(String text) {
        return VoiceBridgeMessages.toGesture(json(text));
    }

    @Test
    void aWellFormedGestureIsRead() {
        UUID id = UUID.randomUUID();
        assertEquals(new VoiceBridgeMessages.Gesture.Record(), read("{\"a\":\"voiceRec\"}").orElseThrow());
        assertEquals(new VoiceBridgeMessages.Gesture.Send("0612345678"),
                read("{\"a\":\"voiceSend\",\"number\":\"0612345678\"}").orElseThrow());
        assertEquals(new VoiceBridgeMessages.Gesture.Play(id),
                read("{\"a\":\"voicePlay\",\"id\":\"" + id + "\"}").orElseThrow());
        assertEquals(new VoiceBridgeMessages.Gesture.ImportImage(), read("{\"a\":\"photoImport\"}").orElseThrow());
        assertEquals(new VoiceBridgeMessages.Gesture.Overlay(true),
                read("{\"a\":\"msgOverlay\",\"open\":true}").orElseThrow());
    }

    @Test
    void anythingElseIsRefused() {
        assertTrue(read("{\"a\":\"voiceRec\",\"x\":1}").isEmpty(), "un champ de plus");
        assertTrue(read("{\"a\":\"voiceSend\"}").isEmpty());
        assertTrue(read("{\"a\":\"voiceSend\",\"number\":12}").isEmpty());
        assertTrue(read("{\"a\":\"voiceSend\",\"number\":\"06 12\"}").isEmpty());
        assertTrue(read("{\"a\":\"voicePlay\",\"id\":\"pas-un-uuid\"}").isEmpty());
        assertTrue(read("{\"a\":\"msgOverlay\",\"open\":\"oui\"}").isEmpty());
        assertTrue(read("{\"a\":\"inconnu\"}").isEmpty());
        assertTrue(VoiceBridgeMessages.toGesture(null).isEmpty());
        assertFalse(VoiceBridgeMessages.isVoice("msgSend"));
        assertTrue(VoiceBridgeMessages.isVoice("voicePlay"));
    }

    @Test
    void theNewMessageGesturesBecomeServerPackets() {
        var location = MessageBridgeMessages.toAction(json("{\"a\":\"msgSendLocation\",\"number\":\"0612345678\"}"), 3);
        assertEquals(PhoneMessageActionPacket.Action.SEND_LOCATION, location.orElseThrow().action());
        var contact = MessageBridgeMessages.toAction(json(
                "{\"a\":\"msgSendContact\",\"number\":\"0612345678\",\"contact\":\"0698765432\",\"name\":\"Marie\"}"), 3);
        assertEquals("0698765432\nMarie", contact.orElseThrow().text());
        assertTrue(MessageBridgeMessages.toAction(json(
                "{\"a\":\"msgSendContact\",\"number\":\"0612345678\",\"contact\":\"0698765432\",\"name\":\"  \"}"), 3).isEmpty());
        assertTrue(MessageBridgeMessages.toAction(json(
                "{\"a\":\"msgSendLocation\",\"number\":\"0612345678\",\"x\":1}"), 3).isEmpty(),
                "aucune coordonnée ne vient du client");
    }
}
