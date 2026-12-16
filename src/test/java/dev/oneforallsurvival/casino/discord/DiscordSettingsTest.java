package dev.oneforallsurvival.casino.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DiscordSettingsTest {

    /** Une adresse d'essai au bon format, avec un jeton repérable : jamais une vraie adresse. */
    private static final String URL = "https://discord.com/api/webhooks/123456789012345678/SECRET-ESSAI-abcdef";

    private static String file(String url, String extra) {
        return "{ \"actif\": true, \"url\": \"" + url + "\"" + extra + " }";
    }

    @Test
    void leFichierCreeAuPremierLancementEstValideEtSansAdresse() {
        DiscordSettings.Parsed parsed = DiscordSettings.parse(DiscordSettings.defaultFile(), false);
        assertTrue(parsed.readable());
        assertTrue(parsed.warnings().isEmpty(), "le fichier par défaut ne doit rien signaler : " + parsed.warnings());
        assertEquals(DiscordSettings.State.NO_URL, parsed.settings().state());
        assertFalse(parsed.settings().sendable(), "adresse vide : rien n'est envoyé");
        assertEquals(EnumSet.allOf(DiscordSettings.Event.class), parsed.settings().events());
        assertTrue(DiscordSettings.defaultFile().contains("\"url\": \"\""));
    }

    @Test
    void uneAdresseDeWebhookDiscordEstAcceptee() {
        DiscordSettings s = DiscordSettings.parse(file(URL, ""), false).settings();
        assertEquals(DiscordSettings.State.ON, s.state());
        assertTrue(s.sendable());
        assertTrue(s.uri().isPresent());
    }

    @Test
    void lesAutresAdressesSontRefusees() {
        String[] mauvaises = {
            "http://discord.com/api/webhooks/1/abc",
            "https://example.com/api/webhooks/1/abc",
            "https://discord.com.evil.example/api/webhooks/1/abc",
            "https://discord.com/other/1/abc",
            "https://discord.com/api/webhooks/",
            "https://user:pw@discord.com/api/webhooks/1/abc",
            "http://127.0.0.1:1234/api/webhooks/1/abc",
            "pas une adresse",
        };
        for (String url : mauvaises) {
            DiscordSettings.Parsed parsed = DiscordSettings.parse(file(url, ""), false);
            assertTrue(parsed.readable());
            assertEquals(DiscordSettings.State.BAD_URL, parsed.settings().state(), url);
            assertFalse(parsed.settings().sendable());
            assertFalse(parsed.warnings().stream().anyMatch(w -> w.contains(url)), "l'adresse ne se répète pas : " + url);
        }
    }

    @Test
    void laBoucleLocaleNEstOuvertePourLesEssais() {
        String local = "http://127.0.0.1:4242/api/webhooks/1/abc";
        assertEquals(DiscordSettings.State.BAD_URL, DiscordSettings.parse(file(local, ""), false).settings().state());
        assertEquals(DiscordSettings.State.ON, DiscordSettings.parse(file(local, ""), true).settings().state());
        assertEquals(DiscordSettings.State.BAD_URL, DiscordSettings.parse(
                file("http://192.168.1.5/api/webhooks/1/abc", ""), true).settings().state(),
                "même en essai, seule la boucle locale est permise");
    }

    @Test
    void actifFauxCoupeTout() {
        DiscordSettings s = DiscordSettings.parse("{ \"actif\": false, \"url\": \"" + URL + "\" }", false).settings();
        assertEquals(DiscordSettings.State.DISABLED, s.state());
        assertFalse(s.sendable());
    }

    @Test
    void lAdresseNeSortJamaisParToString() {
        DiscordSettings s = DiscordSettings.parse(file(URL, ", \"mention\": \"123456789012345678\""), false).settings();
        assertFalse(s.toString().contains("SECRET-ESSAI"), s.toString());
        assertFalse(s.toString().contains("123456789012345678/"), s.toString());
        assertFalse(s.toString().contains("discord.com"), s.toString());
    }

    @Test
    void laMentionEstUnIdentifiantDeRole() {
        assertEquals(Optional.of("123456789012345678"),
                DiscordSettings.parse(file(URL, ", \"mention\": \"123456789012345678\""), false).settings().roleId());
        assertEquals(Optional.of("123456789012345678"),
                DiscordSettings.parse(file(URL, ", \"mention\": \"<@&123456789012345678>\""), false).settings().roleId());
        assertEquals(Optional.empty(), DiscordSettings.parse(file(URL, ", \"mention\": \"\""), false).settings().roleId());
        DiscordSettings.Parsed autre = DiscordSettings.parse(file(URL, ", \"mention\": \"@everyone\""), false);
        assertEquals(Optional.empty(), autre.settings().roleId(), "@everyone n'est pas un rôle accepté");
        assertEquals(1, autre.warnings().size());
        assertFalse(autre.warnings().get(0).contains("everyone"));
    }

    @Test
    void lesEvenementsFiltrentLesGenresEtLeRappelSuitLesAlertesDeManque() {
        DiscordSettings seul = DiscordSettings.parse(file(URL, ", \"evenements\": [\"tresorerie_retablie\"]"), false).settings();
        assertTrue(seul.sends(DiscordPayload.Kind.RECOVERED));
        assertFalse(seul.sends(DiscordPayload.Kind.REFUSED));
        assertFalse(seul.sends(DiscordPayload.Kind.ABOVE));
        assertFalse(seul.sends(DiscordPayload.Kind.REMINDER), "sans alerte de manque, pas de rappel");
        DiscordSettings refus = DiscordSettings.parse(file(URL, ", \"evenements\": [\"rachat_refuse\"]"), false).settings();
        assertTrue(refus.sends(DiscordPayload.Kind.REFUSED));
        assertTrue(refus.sends(DiscordPayload.Kind.REMINDER));
        assertFalse(refus.sends(DiscordPayload.Kind.ABOVE));
        assertFalse(refus.sends(DiscordPayload.Kind.RECOVERED));
        DiscordSettings sans = DiscordSettings.parse(file(URL, ", \"evenements\": []"), false).settings();
        assertFalse(sans.sends(DiscordPayload.Kind.REFUSED) || sans.sends(DiscordPayload.Kind.RECOVERED));
        assertTrue(sans.sends(DiscordPayload.Kind.TEST), "l'essai passe toujours");
    }

    @Test
    void lesEvenementsAbsentsValentTousEtUnNomInconnuEstSignaleSansEtreRecopie() {
        DiscordSettings.Parsed tous = DiscordSettings.parse(file(URL, ""), false);
        assertEquals(EnumSet.allOf(DiscordSettings.Event.class), tous.settings().events());
        DiscordSettings.Parsed inconnu = DiscordSettings.parse(
                file(URL, ", \"evenements\": [\"rachat_refuse\", \"https://secret.example/jeton\"]"), false);
        assertEquals(EnumSet.of(DiscordSettings.Event.RACHAT_REFUSE), inconnu.settings().events());
        assertEquals(1, inconnu.warnings().size());
        assertFalse(inconnu.warnings().get(0).contains("secret"), inconnu.warnings().get(0));
    }

    @Test
    void unFichierIllisibleCoupeEtNeRecopieRien() {
        for (String json : new String[] {"", "pas du json", "[1,2]", "{ \"url\": ", "{ \"actif\": \"peut-etre\" }",
                "{ \"evenements\": 3 }"}) {
            DiscordSettings.Parsed parsed = DiscordSettings.parse(json, false);
            assertFalse(parsed.readable(), json);
            assertFalse(parsed.settings().sendable());
            assertFalse(parsed.warnings().isEmpty());
        }
        DiscordSettings.Parsed cassé = DiscordSettings.parse("{ \"url\": \"" + URL + "\" \"actif\": true }", false);
        assertFalse(cassé.readable());
        assertFalse(cassé.warnings().toString().contains("SECRET-ESSAI"), cassé.warnings().toString());
    }
}
