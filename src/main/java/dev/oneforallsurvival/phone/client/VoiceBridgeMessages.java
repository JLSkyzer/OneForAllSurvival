package dev.oneforallsurvival.phone.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.oneforallsurvival.phone.message.PhoneMessageActionPacket;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.annotation.Nullable;

/**
 * Relit ce que la page du téléphone dit du micro, de la lecture des vocaux et de l'import d'une image du PC (bouton « + »
 * de Messages). Contrat page vers jeu : {@code {"a":"voiceRec"}} (commencer à enregistrer), {@code {"a":"voiceSend",
 * "number":"<chiffres>"}} (arrêter et envoyer à ce numéro), {@code {"a":"voiceCancel"}}, {@code {"a":"voicePlay","id":
 * "<uuid>"}}, {@code {"a":"voiceStopPlay"}}, {@code {"a":"photoImport"}}. Exactement ces champs : un champ de plus, un
 * type faux ou un UUID mal écrit, et rien ne part. Le serveur rejoue tout (téléphone en main, carte, droit d'écouter).
 *
 * <p>Jeu vers page ({@code window.phone.voice}) : {@code REC {ms, level, full}}, {@code REC_ERROR {reason}},
 * {@code SENT {}}, {@code SHORT {}}, {@code PLAY {id, ms, total}}, {@code ENDED {id}}, {@code READY {id}},
 * {@code MISSING {id}}, {@code PLAY_ERROR {id}}, {@code IMPORT {state, reason, id}} ({@code state} : {@code WAIT},
 * {@code SENDING}, {@code DONE} avec l'identifiant de la photo rangée, {@code FAIL} avec {@code reason}).
 */
public final class VoiceBridgeMessages {

    /** Un geste relu. */
    public sealed interface Gesture {
        record Record() implements Gesture {}

        record Send(String number) implements Gesture {}

        record Cancel() implements Gesture {}

        record Play(UUID id) implements Gesture {}

        record StopPlay() implements Gesture {}

        record ImportImage() implements Gesture {}

        /** Une couche (visionneuse, feuille, menu, enregistrement) est ouverte ou fermée dans le fil. */
        record Overlay(boolean open) implements Gesture {}
    }

    private static final Set<String> GESTURES = Set.of("voiceRec", "voiceSend", "voiceCancel", "voicePlay",
            "voiceStopPlay", "photoImport", "msgOverlay");
    private static final Set<String> ONLY_A = Set.of("a");
    private static final Set<String> SEND = Set.of("a", "number");
    private static final Set<String> PLAY = Set.of("a", "id");
    private static final Set<String> OVERLAY = Set.of("a", "open");
    private static final Pattern DIGITS = Pattern.compile("[0-9]{1," + PhoneMessageActionPacket.MAX_NUMBER + "}");
    private static final Pattern UUID_TEXT = Pattern
            .compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private VoiceBridgeMessages() {}

    public static boolean isVoice(@Nullable String a) {
        return a != null && GESTURES.contains(a);
    }

    public static Optional<Gesture> toGesture(@Nullable JsonObject message) {
        if (message == null) {
            return Optional.empty();
        }
        String a = string(message.get("a"));
        if (a == null) {
            return Optional.empty();
        }
        return switch (a) {
            case "voiceRec" -> only(message, new Gesture.Record());
            case "voiceCancel" -> only(message, new Gesture.Cancel());
            case "voiceStopPlay" -> only(message, new Gesture.StopPlay());
            case "photoImport" -> only(message, new Gesture.ImportImage());
            case "voiceSend" -> {
                String number = string(message.get("number"));
                yield message.keySet().equals(SEND) && number != null && DIGITS.matcher(number).matches()
                        ? Optional.of(new Gesture.Send(number)) : Optional.empty();
            }
            case "msgOverlay" -> {
                JsonElement open = message.get("open");
                yield message.keySet().equals(OVERLAY) && open != null && open.isJsonPrimitive()
                        && open.getAsJsonPrimitive().isBoolean() ? Optional.of(new Gesture.Overlay(open.getAsBoolean()))
                        : Optional.empty();
            }
            case "voicePlay" -> {
                String id = string(message.get("id"));
                yield message.keySet().equals(PLAY) && id != null && UUID_TEXT.matcher(id).matches()
                        ? Optional.of(new Gesture.Play(UUID.fromString(id))) : Optional.empty();
            }
            default -> Optional.empty();
        };
    }

    private static Optional<Gesture> only(JsonObject message, Gesture gesture) {
        return message.keySet().equals(ONLY_A) ? Optional.of(gesture) : Optional.empty();
    }

    // --- Jeu vers page -----------------------------------------------------------------------------------------------

    public static JsonObject of(String kind) {
        JsonObject o = new JsonObject();
        o.addProperty("kind", kind);
        return o;
    }

    public static JsonObject withId(String kind, UUID id) {
        JsonObject o = of(kind);
        o.addProperty("id", id.toString());
        return o;
    }

    public static JsonObject recording(int ms, float level, boolean full) {
        JsonObject o = of("REC");
        o.addProperty("ms", ms);
        o.addProperty("level", Math.round(Math.max(0f, Math.min(1f, level)) * 100) / 100.0);
        o.addProperty("full", full);
        return o;
    }

    public static JsonObject playing(UUID id, int ms, int total) {
        JsonObject o = withId("PLAY", id);
        o.addProperty("ms", ms);
        o.addProperty("total", total);
        return o;
    }

    public static JsonObject importing(String state, String reason, @Nullable UUID photo) {
        JsonObject o = of("IMPORT");
        o.addProperty("state", state);
        o.addProperty("reason", reason);
        o.addProperty("id", photo == null ? "" : photo.toString());
        return o;
    }

    @Nullable
    private static String string(@Nullable JsonElement e) {
        if (e == null || !e.isJsonPrimitive()) {
            return null;
        }
        JsonPrimitive p = e.getAsJsonPrimitive();
        return p.isString() ? p.getAsString() : null;
    }
}
