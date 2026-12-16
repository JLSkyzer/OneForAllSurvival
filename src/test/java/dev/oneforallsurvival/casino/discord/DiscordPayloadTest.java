package dev.oneforallsurvival.casino.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DiscordPayloadTest {

    private static final String URL = "https://discord.com/api/webhooks/123456789012345678/SECRET-ESSAI-abcdef";
    private static final Instant HEURE = Instant.parse("2026-12-16T20:15:30Z");

    private static DiscordSettings reglages(String extra) {
        return DiscordSettings.parse("{ \"url\": \"" + URL + "\"" + extra + " }", false).settings();
    }

    private static DiscordPayload.Alert refus() {
        return new DiscordPayload.Alert(DiscordPayload.Kind.REFUSED, "Casino du Port",
                "Casino du Port : un rachat de 40 jetons demandé par Léo a été refusé, il manque 120 cuivres.",
                "280 cuivres", "1 900 cuivres", Optional.of("12 64 -30 (minecraft:overworld)"), HEURE);
    }

    private static JsonObject embed(String body) {
        return JsonParser.parseString(body).getAsJsonObject().getAsJsonArray("embeds").get(0).getAsJsonObject();
    }

    @Test
    void leMessageReprendLeContenuDeLAlerteEtLaPositionDuCoffre() {
        String body = DiscordPayload.build(reglages(""), refus());
        JsonObject embed = embed(body);
        assertEquals("Rachat refusé : Casino du Port", embed.get("title").getAsString());
        assertTrue(embed.get("description").getAsString().contains("rachat de 40 jetons demandé par Léo"));
        assertEquals("2026-12-16T20:15:30Z", embed.get("timestamp").getAsString(), "l'heure de l'alerte");
        JsonArray fields = embed.getAsJsonArray("fields");
        StringBuilder all = new StringBuilder();
        fields.forEach(f -> all.append(f.getAsJsonObject().get("name").getAsString()).append('=')
                .append(f.getAsJsonObject().get("value").getAsString()).append(';'));
        assertTrue(all.toString().contains("Casino=Casino du Port"), all.toString());
        assertTrue(all.toString().contains("Coffre=280 cuivres"), all.toString());
        assertTrue(all.toString().contains("Jetons en circulation=1 900 cuivres"), all.toString());
        assertTrue(all.toString().contains("Position du coffre=12 64 -30 (minecraft:overworld)"), all.toString());
    }

    @Test
    void chaqueGenreADeSonTitreEtSaCouleur() {
        DiscordSettings s = reglages("");
        for (DiscordPayload.Kind kind : DiscordPayload.Kind.values()) {
            DiscordPayload.Alert a = new DiscordPayload.Alert(kind, "Le Doublon", "texte", "1", "2", Optional.empty(), HEURE);
            JsonObject e = embed(DiscordPayload.build(s, a));
            assertFalse(e.get("title").getAsString().isBlank());
            assertEquals(DiscordPayload.color(kind), e.get("color").getAsInt());
        }
        assertTrue(DiscordPayload.title(new DiscordPayload.Alert(DiscordPayload.Kind.RECOVERED, "X", "", "", "",
                Optional.empty(), HEURE)).startsWith("Trésorerie rétablie"));
        assertTrue(DiscordPayload.title(new DiscordPayload.Alert(DiscordPayload.Kind.REMINDER, "X", "", "", "",
                Optional.empty(), HEURE)).startsWith("Rappel"));
        assertEquals(DiscordPayload.COLOR_RECOVERED, DiscordPayload.color(DiscordPayload.Kind.RECOVERED));
    }

    @Test
    void unCoffreNonPoseEstDit() {
        DiscordPayload.Alert a = new DiscordPayload.Alert(DiscordPayload.Kind.ABOVE, "X", "t", "1", "2", Optional.empty(), HEURE);
        assertTrue(DiscordPayload.build(reglages(""), a).contains("coffre non posé"));
    }

    @Test
    void lAdresseNEstJamaisDansLeCorps() {
        for (DiscordPayload.Kind kind : DiscordPayload.Kind.values()) {
            DiscordPayload.Alert a = new DiscordPayload.Alert(kind, "Casino du Port", "texte", "1", "2",
                    Optional.of("0 0 0 (minecraft:overworld)"), HEURE);
            String body = DiscordPayload.build(reglages(", \"mention\": \"123456789012345678\""), a);
            assertFalse(body.contains("SECRET-ESSAI"), body);
            assertFalse(body.contains("api/webhooks"), body);
            assertFalse(body.contains("discord.com"), body);
        }
    }

    @Test
    void laMentionNePingQueLeRoleNomme() {
        JsonObject avec = JsonParser.parseString(DiscordPayload.build(reglages(", \"mention\": \"123456789012345678\""),
                refus())).getAsJsonObject();
        assertEquals("<@&123456789012345678>", avec.get("content").getAsString());
        JsonObject allowed = avec.getAsJsonObject("allowed_mentions");
        assertEquals(0, allowed.getAsJsonArray("parse").size(), "aucun ping automatique");
        assertEquals("123456789012345678", allowed.getAsJsonArray("roles").get(0).getAsString());
        JsonObject sans = JsonParser.parseString(DiscordPayload.build(reglages(""), refus())).getAsJsonObject();
        assertFalse(sans.has("content"), "sans mention, pas de contenu");
        assertFalse(sans.getAsJsonObject("allowed_mentions").has("roles"));
        assertEquals(0, sans.getAsJsonObject("allowed_mentions").getAsJsonArray("parse").size());
    }

    @Test
    void unNomPiegeNeReveilleePersonne() {
        DiscordPayload.Alert piege = new DiscordPayload.Alert(DiscordPayload.Kind.REFUSED, "@everyone @here",
                "@everyone : rachat refusé à <@123>", "1", "2", Optional.empty(), HEURE);
        JsonObject root = JsonParser.parseString(DiscordPayload.build(reglages(""), piege)).getAsJsonObject();
        assertEquals(0, root.getAsJsonObject("allowed_mentions").getAsJsonArray("parse").size(),
                "allowed_mentions.parse vide : @everyone et les pings d'utilisateurs ne partent pas");
        assertFalse(root.has("content"));
    }

    @Test
    void lesLimitesDeDiscordSontRespectees() {
        String enorme = "é".repeat(10_000);
        DiscordPayload.Alert a = new DiscordPayload.Alert(DiscordPayload.Kind.REFUSED, enorme, enorme, enorme, enorme,
                Optional.of(enorme), HEURE);
        JsonObject e = embed(DiscordPayload.build(reglages(""), a));
        assertTrue(e.get("title").getAsString().codePointCount(0, e.get("title").getAsString().length()) <= 256);
        assertTrue(e.get("description").getAsString().codePointCount(0, e.get("description").getAsString().length()) <= 4096);
        e.getAsJsonArray("fields").forEach(f -> {
            JsonObject field = f.getAsJsonObject();
            assertTrue(field.get("name").getAsString().length() <= 256);
            assertTrue(field.get("value").getAsString().length() <= 1024);
        });
        assertTrue(e.getAsJsonArray("fields").size() <= 25);
        assertEquals("a…", DiscordPayload.clip("abc", 2));
        assertEquals("abc", DiscordPayload.clip("abc", 3));
        String emoji = "😀".repeat(5);
        String coupe = DiscordPayload.clip(emoji, 3);
        assertEquals("😀😀…", coupe, "une paire de substitution n'est jamais coupée en deux");
    }

    @Test
    void leMessageDEssaiEstMarqueCommeTel() {
        DiscordPayload.Alert test = new DiscordPayload.Alert(DiscordPayload.Kind.TEST, "", "Si tu lis ce message", "", "",
                Optional.empty(), HEURE);
        JsonObject e = embed(DiscordPayload.build(reglages(""), test));
        assertTrue(e.get("title").getAsString().contains("essai"));
        assertFalse(e.has("fields"), "pas de chiffres de casino dans un essai");
    }

    @Test
    void leCorpsEstUnJsonValideEnUtf8() {
        String body = DiscordPayload.build(reglages(""), refus());
        assertTrue(body.contains("é") || body.contains("\\u00e9"));
        JsonParser.parseString(body); // ne lève pas
    }
}
