package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Le réglage « Caméra : voir le monde » venu de la page : exactement ces champs, un booléen JSON. */
class CallBridgeWorldTest {

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void unBooleenSeulPasse() {
        assertEquals(Optional.of(true), CallBridgeMessages.worldChoice(json("{\"a\":\"callWorld\",\"on\":true}")));
        assertEquals(Optional.of(false), CallBridgeMessages.worldChoice(json("{\"a\":\"callWorld\",\"on\":false}")));
    }

    @Test
    void toutLeResteEstRefuse() {
        assertTrue(CallBridgeMessages.worldChoice(json("{\"a\":\"callWorld\",\"on\":\"true\"}")).isEmpty());
        assertTrue(CallBridgeMessages.worldChoice(json("{\"a\":\"callWorld\",\"on\":1}")).isEmpty());
        assertTrue(CallBridgeMessages.worldChoice(json("{\"a\":\"callWorld\"}")).isEmpty());
        assertTrue(CallBridgeMessages.worldChoice(json("{\"a\":\"callWorld\",\"on\":true,\"x\":1}")).isEmpty());
        assertTrue(CallBridgeMessages.worldChoice(json("{\"a\":\"callCamera\",\"on\":true}")).isEmpty());
        assertTrue(CallBridgeMessages.worldChoice(null).isEmpty());
    }

    @Test
    void ceNEstPasUnGesteDuServeur() {
        assertTrue(!CallBridgeMessages.isCall("callWorld"));
        assertTrue(CallBridgeMessages.toAction(json("{\"a\":\"callWorld\",\"on\":true}"), 3, null).isEmpty());
    }
}
