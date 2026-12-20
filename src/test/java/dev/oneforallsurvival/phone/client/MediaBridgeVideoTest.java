package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.phone.photo.VideoContainer;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Le contrat de la page pour les vidéos : le geste « lire », l'affiche qui porte {@code video}, les lots d'images. */
class MediaBridgeVideoTest {

    private static final UUID ID = UUID.fromString("11111111-2222-3333-4444-555555555555");

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void leGesteLireNeSAcceptePasUnChampDePlus() {
        var play = MediaBridgeMessages.toGesture(json("{\"a\":\"videoPlay\",\"id\":\"" + ID + "\"}"));
        assertEquals(new MediaBridgeMessages.Gesture.Play(ID), play.orElseThrow());
        assertTrue(MediaBridgeMessages.isMedia("videoPlay"));
        assertTrue(MediaBridgeMessages.toGesture(json("{\"a\":\"videoPlay\",\"id\":\"" + ID + "\",\"x\":1}")).isEmpty());
        assertTrue(MediaBridgeMessages.toGesture(json("{\"a\":\"videoPlay\",\"id\":\"pas-un-uuid\"}")).isEmpty());
        assertTrue(MediaBridgeMessages.toGesture(json("{\"a\":\"videoPlay\"}")).isEmpty());
    }

    @Test
    void lAfficheDUneVideoPorteFpsEtNombreDImages() {
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, 1, 2, 3, (byte) 0xFF, (byte) 0xD9};
        JsonObject photo = MediaBridgeMessages.image(ID, jpeg, new VideoContainer.Header(6, 40, 480, 270)).orElseThrow();
        assertEquals("IMAGE", photo.get("kind").getAsString());
        assertEquals(6, photo.getAsJsonObject("video").get("fps").getAsInt());
        assertEquals(40, photo.getAsJsonObject("video").get("n").getAsInt());
        JsonObject plain = MediaBridgeMessages.image(ID, jpeg, null).orElseThrow();
        assertFalse(plain.has("video"));
    }

    @Test
    void lesLotsDImagesPortentLeRangDeLaPremiere() {
        byte[] a = {(byte) 0xFF, (byte) 0xD8, 1, (byte) 0xFF, (byte) 0xD9};
        JsonObject lot = MediaBridgeMessages.videoFrames(ID, 16, List.of(a, a)).orElseThrow();
        assertEquals("VIDEO", lot.get("kind").getAsString());
        assertEquals(16, lot.get("from").getAsInt());
        assertEquals(2, lot.getAsJsonArray("frames").size());
        assertTrue(lot.getAsJsonArray("frames").get(0).getAsString().startsWith("data:image/jpeg;base64,"));
    }

    @Test
    void uneImageVideOuTropLourdeAnnuleLeLot() {
        byte[] a = {(byte) 0xFF, (byte) 0xD8, 1, (byte) 0xFF, (byte) 0xD9};
        assertTrue(MediaBridgeMessages.videoFrames(ID, 0, List.of(a, new byte[0])).isEmpty());
        assertTrue(MediaBridgeMessages.videoFrames(ID, 0,
                List.of(new byte[MediaBridgeMessages.MAX_IMAGE_BYTES + 1])).isEmpty());
    }
}
