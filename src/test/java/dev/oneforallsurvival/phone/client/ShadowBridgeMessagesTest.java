package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.phone.shadow.PhoneShadowActionPacket;
import dev.oneforallsurvival.phone.shadow.PhoneShadowActionPacket.Action;
import dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket;
import dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket.Issue;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Lot T5, tâche 11 : ce que la page dit d'Ombre est relu avant de partir au serveur, et ce que le serveur dit arrive à
 * la page sans aucun UUID (les messages portent des numéros de cet écran) ni autre fait sur un auteur que son pseudo.
 */
class ShadowBridgeMessagesTest {

    private static final int SESSION = 47;
    private static final Pattern UUID_TEXT = Pattern
            .compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private static JsonObject json(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }

    private static Optional<PhoneShadowActionPacket> relu(String s, ShadowRefs refs) {
        return ShadowBridgeMessages.toAction(json(s), SESSION, refs);
    }

    private static PhoneShadowActionPacket paquet(String s) {
        return relu(s, new ShadowRefs()).orElseThrow();
    }

    private static JsonObject etat(PhoneShadowStatePacket p, ShadowRefs refs) {
        return ShadowBridgeMessages.state(p.body(), refs, 280, 24);
    }

    @Test
    void chaqueGesteDeLaPageDevientSonPaquetAuNumeroDeSession() {
        PhoneShadowActionPacket accueil = paquet("{\"a\":\"shadowHome\"}");
        assertEquals(Action.OPEN, accueil.action());
        assertEquals("", accueil.channel());
        assertEquals(SESSION, accueil.session());
        PhoneShadowActionPacket pseudo = paquet("{\"a\":\"shadowPseudo\",\"pseudo\":\"Corbeau\"}");
        assertEquals(Action.PSEUDO, pseudo.action());
        assertEquals("Corbeau", pseudo.text());
        PhoneShadowActionPacket rejoint = paquet("{\"a\":\"shadowJoin\",\"channel\":\"Quai-Nord\"}");
        assertEquals(Action.JOIN, rejoint.action());
        assertEquals("Quai-Nord", rejoint.channel());
        assertEquals(Action.LEAVE, paquet("{\"a\":\"shadowLeave\",\"channel\":\"quai\"}").action());
        PhoneShadowActionPacket envoi = paquet("{\"a\":\"shadowSend\",\"channel\":\"quai\",\"text\":\"ce soir\"}");
        assertEquals(Action.SEND, envoi.action());
        assertEquals("quai", envoi.channel());
        assertEquals("ce soir", envoi.text());
    }

    @Test
    void unCanalSeLitDepuisLeBasOuAvantUnMessageDejaVu() {
        ShadowRefs refs = new ShadowRefs();
        PhoneShadowActionPacket bas = relu("{\"a\":\"shadowOpen\",\"channel\":\"quai\",\"before\":0}", refs)
                .orElseThrow();
        assertEquals(Action.OPEN, bas.action());
        assertNull(bas.before());
        UUID id = UUID.randomUUID();
        int k = refs.message(id);
        assertEquals(id, relu("{\"a\":\"shadowOpen\",\"channel\":\"quai\",\"before\":" + k + "}", refs).orElseThrow()
                .before());
        assertTrue(relu("{\"a\":\"shadowOpen\",\"channel\":\"quai\",\"before\":" + (k + 1) + "}", refs).isEmpty(),
                "un numéro jamais donné");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"a\":\"shadowHome\",\"x\":1}",
            "{\"a\":\"shadowPseudo\"}",
            "{\"a\":\"shadowPseudo\",\"pseudo\":3}",
            "{\"a\":\"shadowJoin\",\"channel\":\"\"}",
            "{\"a\":\"shadowJoin\",\"channel\":\"   \"}",
            "{\"a\":\"shadowJoin\",\"channel\":\"quai\",\"text\":\"x\"}",
            "{\"a\":\"shadowLeave\",\"channel\":true}",
            "{\"a\":\"shadowOpen\",\"channel\":\"quai\"}",
            "{\"a\":\"shadowOpen\",\"channel\":\"\",\"before\":0}",
            "{\"a\":\"shadowOpen\",\"channel\":\"quai\",\"before\":-1}",
            "{\"a\":\"shadowOpen\",\"channel\":\"quai\",\"before\":0.5}",
            "{\"a\":\"shadowOpen\",\"channel\":\"quai\",\"before\":\"0\"}",
            "{\"a\":\"shadowSend\",\"channel\":\"quai\"}",
            "{\"a\":\"shadowSend\",\"channel\":\"quai\",\"text\":null}",
            "{\"a\":\"shadowDelete\",\"channel\":\"quai\"}",
            "{\"a\":7}"})
    void unGesteMalFaitNeFaitRienPartir(String s) {
        assertTrue(relu(s, new ShadowRefs()).isEmpty(), s);
    }

    @Test
    void unTexteTropLongPourUnPaquetNeFaitRienPartir() {
        String canal = "c".repeat(PhoneShadowActionPacket.MAX_CHANNEL + 1);
        assertTrue(relu("{\"a\":\"shadowJoin\",\"channel\":\"" + canal + "\"}", new ShadowRefs()).isEmpty());
        String texte = "t".repeat(PhoneShadowActionPacket.MAX_TEXT + 1);
        assertTrue(relu("{\"a\":\"shadowSend\",\"channel\":\"quai\",\"text\":\"" + texte + "\"}", new ShadowRefs())
                .isEmpty());
        assertTrue(relu("{\"a\":\"shadowPseudo\",\"pseudo\":\"" + texte + "\"}", new ShadowRefs()).isEmpty());
    }

    @Test
    void seulsLesGestesDOmbreSontPrisPourDesGestesDOmbre() {
        for (String a : new String[] {"shadowHome", "shadowPseudo", "shadowJoin", "shadowLeave", "shadowOpen",
                "shadowSend"}) {
            assertTrue(ShadowBridgeMessages.isShadow(a), a);
            assertFalse(EchoBridgeMessages.isEcho(a) || MessageBridgeMessages.isMessage(a)
                    || MediaBridgeMessages.isMedia(a) || CallBridgeMessages.isCall(a)
                    || AntennaBridgeMessages.isAntenna(a), a);
        }
        assertFalse(ShadowBridgeMessages.isShadow("echoPage") || ShadowBridgeMessages.isShadow(null));
    }

    @Test
    void lAccueilArriveALaPageAvecSesCanaux() {
        JsonObject o = etat(PhoneShadowStatePacket.home(Issue.OK, "Corbeau",
                List.of(new PhoneShadowStatePacket.Entry("Quai-Nord", "quai-nord", true))), new ShadowRefs());
        assertEquals(Set.of("kind", "issue", "pseudo", "channels", "maxText", "keepHours"), o.keySet());
        assertEquals("HOME", o.get("kind").getAsString());
        assertEquals("Corbeau", o.get("pseudo").getAsString());
        JsonObject c = o.getAsJsonArray("channels").get(0).getAsJsonObject();
        assertEquals(Set.of("name", "key", "fresh"), c.keySet());
        assertTrue(c.get("fresh").getAsBoolean());
        assertEquals(280, o.get("maxText").getAsInt());
        assertEquals(24, o.get("keepHours").getAsInt());
    }

    @Test
    void unCanalArriveSansAucunIdentifiantEtSansRienDeLAuteurQueSonPseudo() {
        ShadowRefs refs = new ShadowRefs();
        UUID un = UUID.randomUUID();
        UUID deux = UUID.randomUUID();
        JsonObject o = etat(PhoneShadowStatePacket.channel(Issue.OK, "Quai-Nord", "quai-nord", null,
                List.of(new PhoneShadowStatePacket.Line(un, "Corbeau", "ce soir", 120_000L, false),
                        new PhoneShadowStatePacket.Line(deux, "Hibou", "vu", 180_000L, true))), refs);
        assertFalse(UUID_TEXT.matcher(o.toString()).find(), o.toString());
        assertEquals(0, o.get("before").getAsInt());
        JsonObject m = o.getAsJsonArray("messages").get(0).getAsJsonObject();
        assertEquals(Set.of("m", "pseudo", "text", "at", "mine"), m.keySet(), "rien d'autre sur un auteur");
        assertEquals("Corbeau", m.get("pseudo").getAsString());
        assertEquals(un, refs.messageOf(m.get("m").getAsInt()).orElseThrow());
        assertTrue(o.getAsJsonArray("messages").get(1).getAsJsonObject().get("mine").getAsBoolean());
        // Le même message revu garde son numéro ; retiré, la page le reconnaît.
        JsonObject retire = etat(PhoneShadowStatePacket.removed("quai-nord", deux), refs);
        assertEquals(refs.known(deux), retire.get("m").getAsInt());
        assertEquals(2, retire.get("m").getAsInt());
        assertFalse(UUID_TEXT.matcher(retire.toString()).find());
    }

    @Test
    void uneIssueUneNouveauteEtUnCanalFermeArriventSansIdentifiant() {
        ShadowRefs refs = new ShadowRefs();
        JsonObject issue = etat(PhoneShadowStatePacket.outcome(Action.SEND, Issue.OK, "Quai-Nord", "quai-nord",
                UUID.randomUUID()), refs);
        assertEquals(Set.of("kind", "action", "issue", "name", "key"), issue.keySet());
        assertEquals("SEND", issue.get("action").getAsString());
        JsonObject neuf = etat(PhoneShadowStatePacket.fresh("quai-nord"), refs);
        assertEquals(Set.of("kind", "key"), neuf.keySet());
        assertEquals("NEW", neuf.get("kind").getAsString());
        assertEquals("CLOSED", etat(PhoneShadowStatePacket.closed("quai-nord"), refs).get("kind").getAsString());
        assertEquals(0, etat(PhoneShadowStatePacket.removed("quai-nord", UUID.randomUUID()), refs).get("m")
                .getAsInt(), "un message jamais montré");
    }
}
