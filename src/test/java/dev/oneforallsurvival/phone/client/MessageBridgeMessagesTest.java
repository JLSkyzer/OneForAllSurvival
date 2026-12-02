package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.phone.message.MessageRules;
import dev.oneforallsurvival.phone.message.PhoneMessageActionPacket;
import dev.oneforallsurvival.phone.message.PhoneMessageActionPacket.Action;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Lot T3, tâche 10 : les gestes de la messagerie de la page du téléphone. Seuls les gestes du contrat, aux champs exacts
 * et bien typés, numéros de 1 à 32 chiffres, textes de 1 à 280 unités (jamais coupés ici). Tout le reste ne part pas (le
 * serveur revérifie de toute façon).
 */
class MessageBridgeMessagesTest {

    private static final int SESSION = 9;
    private static final String NUMERO = "0612345678";
    private static final String ID = "123e4567-e89b-12d3-a456-426614174000";

    private static Optional<PhoneMessageActionPacket> action(String json) {
        JsonObject message = JsonParser.parseString(json).getAsJsonObject();
        return MessageBridgeMessages.toAction(message, SESSION);
    }

    @Test
    void lesGestesDuContratSontReconnus() {
        for (String a : new String[] {"msgList", "msgOpen", "msgSend", "msgResend", "msgDelete", "msgTyping"}) {
            assertTrue(MessageBridgeMessages.isMessage(a), a);
        }
        assertFalse(MessageBridgeMessages.isMessage("callDial"));
        assertFalse(MessageBridgeMessages.isMessage("unlock"));
        assertFalse(MessageBridgeMessages.isMessage(null));
    }

    @Test
    void chaqueGesteDonneLeBonPaquetAuNumeroDeSession() {
        PhoneMessageActionPacket list = action("{\"a\":\"msgList\"}").orElseThrow();
        assertEquals(new PhoneMessageActionPacket(SESSION, Action.LIST, "", ""), list);
        assertEquals(new PhoneMessageActionPacket(SESSION, Action.OPEN, NUMERO, ""),
                action("{\"a\":\"msgOpen\",\"number\":\"" + NUMERO + "\"}").orElseThrow());
        assertEquals(new PhoneMessageActionPacket(SESSION, Action.DELETE, NUMERO, ""),
                action("{\"a\":\"msgDelete\",\"number\":\"" + NUMERO + "\"}").orElseThrow());
        assertEquals(new PhoneMessageActionPacket(SESSION, Action.TYPING, NUMERO, ""),
                action("{\"a\":\"msgTyping\",\"number\":\"" + NUMERO + "\"}").orElseThrow());
        assertEquals(new PhoneMessageActionPacket(SESSION, Action.SEND, NUMERO, "Salut é 😀\nça va ?"),
                action("{\"a\":\"msgSend\",\"number\":\"" + NUMERO + "\",\"text\":\"Salut é 😀\\nça va ?\"}")
                        .orElseThrow());
        assertEquals(new PhoneMessageActionPacket(SESSION, Action.RESEND, NUMERO, ID),
                action("{\"a\":\"msgResend\",\"number\":\"" + NUMERO + "\",\"id\":\"" + ID + "\"}").orElseThrow());
    }

    /** Un texte à la borne part ; un caractère de plus ne part pas (jamais coupé ici). */
    @Test
    void leTexteEstBorneSansEtreCoupe() {
        String borne = "a".repeat(MessageRules.MAX_TEXT);
        assertEquals(borne, action("{\"a\":\"msgSend\",\"number\":\"" + NUMERO + "\",\"text\":\"" + borne + "\"}")
                .orElseThrow().text());
        assertTrue(action("{\"a\":\"msgSend\",\"number\":\"" + NUMERO + "\",\"text\":\"" + borne + "a\"}").isEmpty());
        assertTrue(action("{\"a\":\"msgSend\",\"number\":\"" + NUMERO + "\",\"text\":\"\"}").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"a\":\"msgOpen\"}",
            "{\"a\":\"msgOpen\",\"number\":\"\"}",
            "{\"a\":\"msgOpen\",\"number\":\"06 12\"}",
            "{\"a\":\"msgOpen\",\"number\":\"06a\"}",
            "{\"a\":\"msgOpen\",\"number\":612345678}",
            "{\"a\":\"msgOpen\",\"number\":null}",
            "{\"a\":\"msgOpen\",\"number\":\"123456789012345678901234567890123\"}",
            "{\"a\":\"msgOpen\",\"number\":\"0612345678\",\"extra\":1}",
            "{\"a\":\"msgOpen\",\"number\":\"٠٦١٢٣٤٥٦٧٨\"}",
            "{\"a\":\"msgList\",\"number\":\"0612345678\"}",
            "{\"a\":\"msgSend\",\"number\":\"0612345678\"}",
            "{\"a\":\"msgSend\",\"number\":\"0612345678\",\"text\":42}",
            "{\"a\":\"msgSend\",\"number\":\"0612345678\",\"text\":null}",
            "{\"a\":\"msgSend\",\"number\":\"0612345678\",\"text\":\"x\",\"id\":\"1\"}",
            "{\"a\":\"msgSend\",\"text\":\"x\"}",
            "{\"a\":\"msgResend\",\"number\":\"0612345678\"}",
            "{\"a\":\"msgResend\",\"number\":\"0612345678\",\"id\":\"pas-un-uuid\"}",
            "{\"a\":\"msgResend\",\"number\":\"0612345678\",\"id\":\"123e4567-e89b-12d3-a456-42661417400\"}",
            "{\"a\":\"msgResend\",\"number\":\"0612345678\",\"id\":12}",
            "{\"a\":\"msgResend\",\"number\":\"0612345678\",\"id\":\"123e4567-e89b-12d3-a456-426614174000\",\"text\":\"x\"}",
            "{\"a\":\"msgDelete\",\"number\":\"0612345678\",\"text\":\"\"}",
            "{\"a\":\"msgInconnu\",\"number\":\"0612345678\"}",
            "{\"a\":7}"})
    void unGesteFauxNePartPas(String json) {
        assertTrue(action(json).isEmpty(), json);
    }

    @Test
    void sansMessageRienNePart() {
        assertTrue(MessageBridgeMessages.toAction(null, SESSION).isEmpty());
    }

    // ---------------------------------------------------------------------------------------------
    // Photos (lot T4, tâche 7)
    // ---------------------------------------------------------------------------------------------

    private static final String PHOTO = "00000000-0000-4000-8000-0000000003e8";

    @Test
    void envoyerUnePhotoDonneUnGestePhotoAvecOuSansLegende() {
        assertTrue(MessageBridgeMessages.isMessage("msgSendPhoto"));
        PhoneMessageActionPacket seule = action("{\"a\":\"msgSendPhoto\",\"number\":\"" + NUMERO + "\",\"id\":\"" + PHOTO
                + "\"}").orElseThrow();
        assertEquals(new PhoneMessageActionPacket(SESSION, Action.SEND_PHOTO, NUMERO, "",
                java.util.UUID.fromString(PHOTO)), seule);
        PhoneMessageActionPacket legendee = action("{\"a\":\"msgSendPhoto\",\"number\":\"" + NUMERO + "\",\"id\":\""
                + PHOTO + "\",\"text\":\"regarde\"}").orElseThrow();
        assertEquals("regarde", legendee.text());
        // Une légende vide est permise (la photo seule), à la borne aussi ; au-delà, rien ne part.
        assertTrue(action("{\"a\":\"msgSendPhoto\",\"number\":\"" + NUMERO + "\",\"id\":\"" + PHOTO
                + "\",\"text\":\"\"}").isPresent());
        String borne = "a".repeat(MessageRules.MAX_TEXT);
        assertTrue(action("{\"a\":\"msgSendPhoto\",\"number\":\"" + NUMERO + "\",\"id\":\"" + PHOTO + "\",\"text\":\""
                + borne + "\"}").isPresent());
        assertTrue(action("{\"a\":\"msgSendPhoto\",\"number\":\"" + NUMERO + "\",\"id\":\"" + PHOTO + "\",\"text\":\""
                + borne + "a\"}").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"a\":\"msgSendPhoto\"}",
            "{\"a\":\"msgSendPhoto\",\"number\":\"0612345678\"}",
            "{\"a\":\"msgSendPhoto\",\"id\":\"00000000-0000-4000-8000-0000000003e8\"}",
            "{\"a\":\"msgSendPhoto\",\"number\":\"0612345678\",\"id\":\"pas-un-uuid\"}",
            "{\"a\":\"msgSendPhoto\",\"number\":\"0612345678\",\"id\":42}",
            "{\"a\":\"msgSendPhoto\",\"number\":\"06a\",\"id\":\"00000000-0000-4000-8000-0000000003e8\"}",
            "{\"a\":\"msgSendPhoto\",\"number\":\"0612345678\",\"id\":\"00000000-0000-4000-8000-0000000003e8\",\"x\":1}",
            "{\"a\":\"msgSendPhoto\",\"number\":\"0612345678\",\"id\":\"00000000-0000-4000-8000-0000000003e8\",\"text\":3}"})
    void unGestePhotoHorsContratNePartPas(String json) {
        assertTrue(action(json).isEmpty(), json);
    }
}
