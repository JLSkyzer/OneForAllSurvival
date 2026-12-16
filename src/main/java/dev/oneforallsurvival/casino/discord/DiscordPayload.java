package dev.oneforallsurvival.casino.discord;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.time.Instant;
import java.util.Optional;

/**
 * Le message que reçoit le salon Discord (feature 121, lot C7), pur (JUnit) : un message à un encadré (« embed ») avec le
 * texte de l'alerte en jeu, le contenu du coffre, les jetons en circulation et la position du coffre, daté. Le rôle à
 * mentionner n'est prévenu que s'il est nommé dans les réglages : {@code allowed_mentions} interdit tout autre
 * ping (un nom de casino ou de joueur qui contiendrait {@code @everyone} ne réveille personne).
 * Aucune adresse n'entre dans le message.
 */
public final class DiscordPayload {

    /** Le genre du message : les quatre alertes de trésorerie et le message d'essai de {@code /casino alertes test}. */
    public enum Kind { REFUSED, ABOVE, REMINDER, RECOVERED, TEST }

    /**
     * Ce qu'il faut dire. Tous les textes sont déjà en français ; {@code vault} et {@code circulation} sont les valeurs en
     * pièces, {@code position} est facultative (coffre non posé).
     */
    public record Alert(Kind kind, String casino, String text, String vault, String circulation, Optional<String> position,
            Instant at) {}

    static final int MAX_CONTENT = 2_000;
    static final int MAX_TITLE = 256;
    static final int MAX_DESCRIPTION = 4_096;
    static final int MAX_FIELD_NAME = 256;
    static final int MAX_FIELD_VALUE = 1_024;
    static final int COLOR_ALERT = 0xE67E22;
    static final int COLOR_REMINDER = 0xE74C3C;
    static final int COLOR_RECOVERED = 0x2ECC71;
    static final int COLOR_TEST = 0x3498DB;

    private DiscordPayload() {}

    /** Le corps JSON de la requête. */
    public static String build(DiscordSettings settings, Alert alert) {
        JsonObject root = new JsonObject();
        JsonObject allowed = new JsonObject();
        allowed.add("parse", new JsonArray());
        if (settings.roleId().isPresent()) {
            String role = settings.roleId().get();
            root.addProperty("content", clip("<@&" + role + ">", MAX_CONTENT));
            JsonArray roles = new JsonArray();
            roles.add(role);
            allowed.add("roles", roles);
        }
        root.add("allowed_mentions", allowed);

        JsonObject embed = new JsonObject();
        embed.addProperty("title", clip(title(alert), MAX_TITLE));
        embed.addProperty("description", clip(alert.text(), MAX_DESCRIPTION));
        embed.addProperty("color", color(alert.kind()));
        embed.addProperty("timestamp", alert.at().toString());
        if (alert.kind() != Kind.TEST) {
            JsonArray fields = new JsonArray();
            fields.add(field("Casino", alert.casino(), true));
            fields.add(field("Coffre", alert.vault(), true));
            fields.add(field("Jetons en circulation", alert.circulation(), true));
            fields.add(field("Position du coffre", alert.position().orElse("coffre non posé"), false));
            embed.add("fields", fields);
        }
        JsonArray embeds = new JsonArray();
        embeds.add(embed);
        root.add("embeds", embeds);
        return root.toString();
    }

    static String title(Alert alert) {
        return switch (alert.kind()) {
            case REFUSED -> "Rachat refusé : " + alert.casino();
            case ABOVE -> "Jetons au-dessus du coffre : " + alert.casino();
            case REMINDER -> "Rappel de trésorerie : " + alert.casino();
            case RECOVERED -> "Trésorerie rétablie : " + alert.casino();
            case TEST -> "Message d'essai des alertes du casino";
        };
    }

    static int color(Kind kind) {
        return switch (kind) {
            case REFUSED, ABOVE -> COLOR_ALERT;
            case REMINDER -> COLOR_REMINDER;
            case RECOVERED -> COLOR_RECOVERED;
            case TEST -> COLOR_TEST;
        };
    }

    private static JsonObject field(String name, String value, boolean inline) {
        JsonObject field = new JsonObject();
        field.addProperty("name", clip(name, MAX_FIELD_NAME));
        field.addProperty("value", clip(value.isBlank() ? "-" : value, MAX_FIELD_VALUE));
        field.addProperty("inline", inline);
        return field;
    }

    /** Coupe à {@code max} caractères (points de code) avec une ellipse, sans couper une paire de substitution. */
    static String clip(String text, int max) {
        if (text == null) {
            return "";
        }
        if (text.codePointCount(0, text.length()) <= max) {
            return text;
        }
        int end = text.offsetByCodePoints(0, max - 1);
        return text.substring(0, end) + "…";
    }
}
