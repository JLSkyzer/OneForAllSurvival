package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.phone.client.MediaBridgeMessages.Gesture;
import dev.oneforallsurvival.phone.photo.PhotoRef;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Les messages des applications Photos et Appareil photo de la page (lot T4, tâche 6) : relus champ par champ. */
class MediaBridgeMessagesTest {

    private static JsonObject json(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }

    private static Optional<Gesture> read(String s) {
        return MediaBridgeMessages.toGesture(json(s));
    }

    private static final String ID = "12345678-1234-4234-8234-123456789abc";

    @Test
    void lesQuatreGestesDuContratPassent() {
        assertTrue(read("{\"a\":\"photoList\"}").get() instanceof Gesture.Gallery);
        assertTrue(read("{\"a\":\"cameraOpen\"}").get() instanceof Gesture.Camera);
        assertEquals(new Gesture.Delete(UUID.fromString(ID)), read("{\"a\":\"photoDelete\",\"id\":\"" + ID + "\"}").get());
        assertEquals(new Gesture.Want(List.of(UUID.fromString(ID))), read("{\"a\":\"photoWant\",\"ids\":[\"" + ID + "\"]}").get());
    }

    @Test
    void uneListeVideEstUneDemandeVide() {
        assertEquals(new Gesture.Want(List.of()), read("{\"a\":\"photoWant\",\"ids\":[]}").get());
    }

    @Test
    void lesDoublonsSontRetiresEtLOrdreGarde() {
        String autre = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa";
        Gesture.Want w = (Gesture.Want) read("{\"a\":\"photoWant\",\"ids\":[\"" + autre + "\",\"" + ID + "\",\"" + autre
                + "\"]}").get();
        assertEquals(List.of(UUID.fromString(autre), UUID.fromString(ID)), w.photos());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"a\":\"photoList\",\"x\":1}",
        "{\"a\":\"cameraOpen\",\"selfie\":true}",
        "{\"a\":\"photoDelete\"}",
        "{\"a\":\"photoDelete\",\"id\":42}",
        "{\"a\":\"photoDelete\",\"id\":\"pas-un-uuid\"}",
        "{\"a\":\"photoDelete\",\"id\":\"12345678-1234-4234-8234-123456789abcd\"}",
        "{\"a\":\"photoDelete\",\"id\":\"12345678-1234-4234-8234-123456789abc\",\"x\":1}",
        "{\"a\":\"photoWant\"}",
        "{\"a\":\"photoWant\",\"ids\":\"12345678-1234-4234-8234-123456789abc\"}",
        "{\"a\":\"photoWant\",\"ids\":[42]}",
        "{\"a\":\"photoWant\",\"ids\":[\"nope\"]}",
        "{\"a\":\"photoWant\",\"ids\":[],\"x\":1}",
        "{\"a\":\"photoGet\",\"id\":\"12345678-1234-4234-8234-123456789abc\"}",
        "{\"a\":7}",
        "{}"})
    void toutCeQuiDepasseLeContratNePartPas(String message) {
        assertTrue(read(message).isEmpty(), message);
    }

    @Test
    void uneListeTropLongueNePartPas() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i <= MediaBridgeMessages.MAX_WANTED; i++) {
            ids.add("\"" + new UUID(0L, i + 1L) + "\"");
        }
        assertTrue(read("{\"a\":\"photoWant\",\"ids\":[" + String.join(",", ids) + "]}").isEmpty());
        ids.remove(0);
        assertTrue(read("{\"a\":\"photoWant\",\"ids\":[" + String.join(",", ids) + "]}").isPresent(), "24 passent");
    }

    @Test
    void unMessageNul() {
        assertTrue(MediaBridgeMessages.toGesture(null).isEmpty());
        assertFalse(MediaBridgeMessages.isMedia(null));
        assertFalse(MediaBridgeMessages.isMedia("msgList"));
        assertTrue(MediaBridgeMessages.isMedia("photoWant"));
    }

    @Test
    void laGalerieEstLaListeDuServeurDansSonOrdre() {
        UUID a = UUID.fromString(ID);
        UUID b = new UUID(5L, 6L);
        JsonObject o = MediaBridgeMessages.gallery(List.of(new PhotoRef(a, 2000L, false), new PhotoRef(b, 1000L, true)));
        assertEquals("GALLERY", o.get("kind").getAsString());
        var photos = o.getAsJsonArray("photos");
        assertEquals(2, photos.size());
        assertEquals(a.toString(), photos.get(0).getAsJsonObject().get("id").getAsString());
        assertEquals(2000L, photos.get(0).getAsJsonObject().get("at").getAsLong());
        assertTrue(photos.get(1).getAsJsonObject().get("selfie").getAsBoolean());
        assertFalse(photos.get(0).getAsJsonObject().get("selfie").getAsBoolean());
        assertEquals(java.util.Set.of("kind", "photos"), o.keySet());
    }

    @Test
    void uneImageVaEnDataJpegEtRevientIdentique() {
        byte[] jpeg = new byte[] {(byte) 0xFF, (byte) 0xD8, 1, 2, 3, (byte) 0xFF, (byte) 0xD9};
        UUID photo = UUID.fromString(ID);
        JsonObject o = MediaBridgeMessages.image(photo, jpeg).get();
        assertEquals("IMAGE", o.get("kind").getAsString());
        assertEquals(photo.toString(), o.get("id").getAsString());
        String src = o.get("src").getAsString();
        assertTrue(src.startsWith("data:image/jpeg;base64,"));
        assertTrue(java.util.Arrays.equals(jpeg, Base64.getDecoder().decode(src.substring(src.indexOf(',') + 1))));
        assertTrue(src.matches("^data:image/jpeg;base64,[A-Za-z0-9+/]+={0,2}$"), "la page n'accepte que cette forme");
    }

    @Test
    void uneImageVideOuTropLourdeNeVaPasALaPage() {
        UUID photo = UUID.fromString(ID);
        assertTrue(MediaBridgeMessages.image(photo, new byte[0]).isEmpty());
        assertTrue(MediaBridgeMessages.image(photo, null).isEmpty());
        assertTrue(MediaBridgeMessages.image(photo, new byte[MediaBridgeMessages.MAX_IMAGE_BYTES + 1]).isEmpty());
        assertTrue(MediaBridgeMessages.image(photo, new byte[MediaBridgeMessages.MAX_IMAGE_BYTES]).isPresent());
    }

    @Test
    void introuvableEtRetireeNePortentQueLIdentifiant() {
        UUID photo = UUID.fromString(ID);
        assertEquals("MISSING", MediaBridgeMessages.missing(photo).get("kind").getAsString());
        assertEquals("REMOVED", MediaBridgeMessages.removed(photo).get("kind").getAsString());
        assertEquals(java.util.Set.of("kind", "id"), MediaBridgeMessages.removed(photo).keySet());
    }

    // ---------------------------------------------------------------------------------------------
    // Enregistrer une photo reçue (lot T4, tâche 7)
    // ---------------------------------------------------------------------------------------------

    @Test
    void enregistrerUnePhotoRecueEstUnGesteDuContrat() {
        assertTrue(MediaBridgeMessages.isMedia("photoSave"));
        assertEquals(new Gesture.Save(UUID.fromString(ID)), read("{\"a\":\"photoSave\",\"id\":\"" + ID + "\"}").get());
        for (String mauvais : new String[] {"{\"a\":\"photoSave\"}", "{\"a\":\"photoSave\",\"id\":42}",
                "{\"a\":\"photoSave\",\"id\":\"pas-un-uuid\"}",
                "{\"a\":\"photoSave\",\"id\":\"" + ID + "\",\"x\":1}"}) {
            assertTrue(read(mauvais).isEmpty(), mauvais);
        }
    }

    @Test
    void lIssueQueLaPageLitNEstQueSonNom() {
        JsonObject o = MediaBridgeMessages.outcome("PLAYER_FULL");
        assertEquals("OUTCOME", o.get("kind").getAsString());
        assertEquals("PLAYER_FULL", o.get("outcome").getAsString());
        assertEquals(2, o.size());
    }
}
