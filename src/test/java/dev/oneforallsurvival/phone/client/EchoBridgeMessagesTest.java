package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.phone.echo.EchoService;
import dev.oneforallsurvival.phone.echo.PhoneEchoActionPacket;
import dev.oneforallsurvival.phone.echo.PhoneEchoActionPacket.Action;
import dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket;
import dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket.Issue;
import dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket.Post;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Lot T5, tâche 10 : ce que la page dit d'Écho est relu avant de partir au serveur, et ce que le serveur dit arrive à la
 * page sans aucun UUID de publication ni de photo (des numéros de cet écran à la place).
 */
class EchoBridgeMessagesTest {

    private static final int SESSION = 31;
    private static final Pattern UUID_TEXT = Pattern
            .compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private static JsonObject json(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }

    private static Optional<EchoBridgeMessages.Gesture> relu(String s, EchoRefs refs) {
        return EchoBridgeMessages.toGesture(json(s), SESSION, refs);
    }

    private static PhoneEchoActionPacket paquet(String s, EchoRefs refs) {
        EchoBridgeMessages.Gesture g = relu(s, refs).orElseThrow();
        return ((EchoBridgeMessages.Gesture.Send) g).packet();
    }

    private static Post post(UUID id, UUID photo) {
        return new Post(id, "Maelle", false, "salut", photo, photo != null, 60_000L, 2, true, false);
    }

    @Test
    void unFilSeDemandeDepuisLeHautOuApresUnePublicationConnue() {
        EchoRefs refs = new EchoRefs();
        PhoneEchoActionPacket haut = paquet("{\"a\":\"echoPage\",\"feed\":\"MENTIONS\",\"before\":0}", refs);
        assertEquals(Action.PAGE, haut.action());
        assertEquals(EchoService.Feed.MENTIONS, haut.feed());
        assertEquals(null, haut.target());
        assertEquals(SESSION, haut.session());
        UUID id = UUID.randomUUID();
        int k = refs.post(id, null);
        assertEquals(id, paquet("{\"a\":\"echoPage\",\"feed\":\"ALL\",\"before\":" + k + "}", refs).target());
    }

    @Test
    void publierPorteLeTexteLaPhotoDeLaGalerieEtLaMairie() {
        EchoRefs refs = new EchoRefs();
        UUID photo = UUID.randomUUID();
        PhoneEchoActionPacket p = paquet(
                "{\"a\":\"echoPost\",\"text\":\"Bonjour @Robin\",\"photo\":\"" + photo + "\",\"official\":true}", refs);
        assertEquals(Action.POST, p.action());
        assertEquals("Bonjour @Robin", p.text());
        assertEquals(photo, p.photo());
        assertTrue(p.official());
        PhoneEchoActionPacket sans = paquet("{\"a\":\"echoPost\",\"text\":\"x\",\"photo\":\"\",\"official\":false}",
                refs);
        assertEquals(null, sans.photo());
        assertFalse(sans.official());
    }

    @Test
    void aimerEtSupprimerVisentUnePublicationConnueDeCetEcran() {
        EchoRefs refs = new EchoRefs();
        UUID id = UUID.randomUUID();
        int k = refs.post(id, null);
        assertEquals(Action.LIKE, paquet("{\"a\":\"echoLike\",\"post\":" + k + ",\"on\":true}", refs).action());
        assertEquals(Action.UNLIKE, paquet("{\"a\":\"echoLike\",\"post\":" + k + ",\"on\":false}", refs).action());
        PhoneEchoActionPacket del = paquet("{\"a\":\"echoDelete\",\"post\":" + k + "}", refs);
        assertEquals(Action.DELETE, del.action());
        assertEquals(id, del.target());
    }

    @Test
    void lesVignettesEtLImageEntiereSeDemandentParPublication() {
        EchoRefs refs = new EchoRefs();
        UUID a = UUID.randomUUID();
        UUID photoA = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        int ka = refs.post(a, photoA);
        int kb = refs.post(b, null);
        EchoBridgeMessages.Gesture g = relu("{\"a\":\"echoThumbs\",\"posts\":[" + ka + "," + kb + "," + ka + "]}", refs)
                .orElseThrow();
        assertEquals(List.of(photoA), ((EchoBridgeMessages.Gesture.Thumbs) g).photos());
        assertEquals(photoA, ((EchoBridgeMessages.Gesture.Full) relu("{\"a\":\"echoFull\",\"post\":" + ka + "}", refs)
                .orElseThrow()).photo());
        assertEquals(null, ((EchoBridgeMessages.Gesture.Full) relu("{\"a\":\"echoFull\",\"post\":0}", refs)
                .orElseThrow()).photo());
        assertTrue(relu("{\"a\":\"echoFull\",\"post\":" + kb + "}", refs).isEmpty(), "pas de photo : rien à voir");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"a\":\"echoPage\",\"feed\":\"ALL\"}", "{\"a\":\"echoPage\",\"feed\":\"TOUT\",\"before\":0}",
            "{\"a\":\"echoPage\",\"feed\":\"ALL\",\"before\":99}", "{\"a\":\"echoPage\",\"feed\":\"ALL\",\"before\":-1}",
            "{\"a\":\"echoPage\",\"feed\":\"ALL\",\"before\":1.5}",
            "{\"a\":\"echoPage\",\"feed\":\"ALL\",\"before\":\"0\"}",
            "{\"a\":\"echoPost\",\"text\":\"x\",\"photo\":\"abc\",\"official\":false}",
            "{\"a\":\"echoPost\",\"text\":\"x\",\"photo\":\"\"}",
            "{\"a\":\"echoPost\",\"text\":1,\"photo\":\"\",\"official\":false}",
            "{\"a\":\"echoPost\",\"text\":\"x\",\"photo\":\"\",\"official\":\"true\"}",
            "{\"a\":\"echoPost\",\"text\":\"x\",\"photo\":\"\",\"official\":false,\"id\":2}",
            "{\"a\":\"echoLike\",\"post\":1}", "{\"a\":\"echoLike\",\"post\":7,\"on\":true}",
            "{\"a\":\"echoDelete\",\"post\":0}", "{\"a\":\"echoThumbs\",\"posts\":1}",
            "{\"a\":\"echoThumbs\",\"posts\":[\"1\"]}", "{\"a\":\"echoFull\"}", "{\"a\":\"echoAutre\"}"})
    void unMessageMalForméNePartPas(String s) {
        EchoRefs refs = new EchoRefs();
        refs.post(UUID.randomUUID(), null);
        assertTrue(relu(s, refs).isEmpty(), s);
    }

    @Test
    void unTexteTropGrosNePartPasEnTier() {
        String gros = "a".repeat(PhoneEchoActionPacket.MAX_TEXT + 1);
        assertTrue(relu("{\"a\":\"echoPost\",\"text\":\"" + gros + "\",\"photo\":\"\",\"official\":false}",
                new EchoRefs()).isEmpty());
        String juste = "a".repeat(PhoneEchoActionPacket.MAX_TEXT);
        assertTrue(relu("{\"a\":\"echoPost\",\"text\":\"" + juste + "\",\"photo\":\"\",\"official\":false}",
                new EchoRefs()).isPresent());
    }

    @Test
    void tropDeVignettesDemandeesRienNePart() {
        EchoRefs refs = new EchoRefs();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i <= EchoBridgeMessages.MAX_THUMBS; i++) {
            b.append(i == 0 ? "" : ",").append(refs.post(UUID.randomUUID(), UUID.randomUUID()));
        }
        assertTrue(relu("{\"a\":\"echoThumbs\",\"posts\":[" + b + "]}", refs).isEmpty());
    }

    @Test
    void unePageArriveALaPageSansAucunIdentifiant() {
        EchoRefs refs = new EchoRefs();
        UUID id = UUID.randomUUID();
        UUID photo = UUID.randomUUID();
        UUID avant = UUID.randomUUID();
        int kAvant = refs.post(avant, null);
        JsonObject o = EchoBridgeMessages.state(PhoneEchoStatePacket.page(EchoService.Feed.ALL, avant, Issue.OK, true, 3,
                List.of(post(id, photo))).body(), refs, 280);
        assertFalse(UUID_TEXT.matcher(o.toString()).find(), o.toString());
        assertEquals("PAGE", o.get("kind").getAsString());
        assertEquals("ALL", o.get("feed").getAsString());
        assertEquals(kAvant, o.get("before").getAsInt());
        assertEquals("OK", o.get("issue").getAsString());
        assertTrue(o.get("mayOfficial").getAsBoolean());
        assertEquals(3, o.get("unread").getAsInt());
        assertEquals(280, o.get("maxText").getAsInt());
        JsonObject p = o.getAsJsonArray("posts").get(0).getAsJsonObject();
        assertEquals("Maelle", p.get("name").getAsString());
        assertTrue(p.get("photo").getAsBoolean() && p.get("thumb").getAsBoolean() && p.get("liked").getAsBoolean());
        assertEquals(2, p.get("likes").getAsInt());
        assertEquals(60_000L, p.get("at").getAsLong());
        int k = p.get("k").getAsInt();
        assertEquals(Optional.of(id), refs.postOf(k));
        assertEquals(Optional.of(photo), refs.photoOf(k));
        assertEquals(List.of(k), refs.postsShowing(photo));
        // La même publication garde son numéro.
        assertEquals(k, refs.post(id, photo));
    }

    @Test
    void uneIssueUneDisparitionEtLaPastilleArriventSansIdentifiant() {
        EchoRefs refs = new EchoRefs();
        UUID id = UUID.randomUUID();
        UUID photo = UUID.randomUUID();
        int k = refs.post(id, photo);
        JsonObject issue = EchoBridgeMessages.state(
                PhoneEchoStatePacket.outcome(Action.LIKE, Issue.OK, id, post(id, photo)).body(), refs, 280);
        assertEquals("OUTCOME", issue.get("kind").getAsString());
        assertEquals("LIKE", issue.get("action").getAsString());
        assertEquals(k, issue.get("post").getAsInt());
        assertEquals(1, issue.getAsJsonArray("view").size());
        JsonObject sans = EchoBridgeMessages
                .state(PhoneEchoStatePacket.outcome(Action.POST, Issue.NO_NETWORK, null, null).body(), refs, 280);
        assertEquals(0, sans.get("post").getAsInt());
        JsonObject perdue = EchoBridgeMessages.state(PhoneEchoStatePacket.photoRemoved(id).body(), refs, 280);
        assertEquals("PHOTO_REMOVED", perdue.get("kind").getAsString());
        assertEquals(Optional.empty(), refs.photoOf(k));
        JsonObject partie = EchoBridgeMessages.state(PhoneEchoStatePacket.removed(id).body(), refs, 280);
        assertEquals("REMOVED", partie.get("kind").getAsString());
        assertEquals(k, partie.get("post").getAsInt());
        JsonObject badge = EchoBridgeMessages.state(PhoneEchoStatePacket.badge(4).body(), refs, 280);
        assertEquals("BADGE", badge.get("kind").getAsString());
        assertEquals(4, badge.get("unread").getAsInt());
        for (JsonObject o : List.of(issue, sans, perdue, partie, badge)) {
            assertFalse(UUID_TEXT.matcher(o.toString()).find(), o.toString());
        }
    }

    @Test
    void lesImagesPartentParPublication() {
        JsonObject vignette = EchoBridgeMessages.image("THUMB", 5, new byte[] {1, 2, 3}).orElseThrow();
        assertEquals("THUMB", vignette.get("kind").getAsString());
        assertEquals(5, vignette.get("post").getAsInt());
        assertEquals("data:image/jpeg;base64,AQID", vignette.get("src").getAsString());
        assertTrue(EchoBridgeMessages.image("IMAGE", 5, new byte[0]).isEmpty());
        assertTrue(EchoBridgeMessages.image("IMAGE", 5, new byte[MediaBridgeMessages.MAX_IMAGE_BYTES + 1]).isEmpty());
        assertEquals("THUMB_MISSING", EchoBridgeMessages.about("THUMB_MISSING", 5).get("kind").getAsString());
    }

    @Test
    void lesGestesDEchoSontReconnus() {
        for (String a : List.of("echoPage", "echoPost", "echoLike", "echoDelete", "echoThumbs", "echoFull")) {
            assertTrue(EchoBridgeMessages.isEcho(a), a);
        }
        assertFalse(EchoBridgeMessages.isEcho("photoWant"));
        assertFalse(EchoBridgeMessages.isEcho(null));
    }
}
