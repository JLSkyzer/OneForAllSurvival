package dev.oneforallsurvival.phone.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.oneforallsurvival.phone.message.PhoneMessageActionPacket;
import dev.oneforallsurvival.phone.message.PhoneMessageActionPacket.Action;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import javax.annotation.Nullable;

/**
 * Relit un geste de l'application Messages de la page du téléphone (lot T3, tâche 10) avant d'en faire un
 * {@link PhoneMessageActionPacket}, au numéro de session que Java tient. Contrat : {@code {"a":"msgList"}} ;
 * {@code {"a":"msgOpen"|"msgDelete"|"msgTyping","number":"…"}} ; {@code {"a":"msgSend","number":"…","text":"…"}} ;
 * {@code {"a":"msgResend","number":"…","id":"<uuid>"}} ; lot T4, tâche 7 :
 * {@code {"a":"msgSendLocation","number":"…"}} (la position est lue par le serveur) ;
 * {@code {"a":"msgSendContact","number":"…","contact":"<chiffres>","name":"<1 à 32 car.>"}} ;
 * {@code {"a":"msgSendPhoto","number":"…","id":"<uuid de la photo>"}} (avec, au choix, {@code "text":"…"}, une légende de
 * 0 à {@value PhoneMessageActionPacket#MAX_TEXT} unités). Un numéro : de 1 à
 * {@value PhoneMessageActionPacket#MAX_NUMBER} chiffres ASCII, sans espace (la page les retire) ; un texte : une chaîne
 * de 1 à {@value PhoneMessageActionPacket#MAX_TEXT} unités UTF-16 (jamais coupé ici : un texte trop long ne part pas, la
 * page borne sa saisie) ; un identifiant : un UUID écrit en minuscules ou majuscules. Exactement ces champs : un champ de
 * plus, un type faux ou une valeur hors borne, et rien ne part. Le serveur rejoue tout (téléphone porté, carte,
 * nettoyage du texte, frein).
 */
public final class MessageBridgeMessages {

    private static final Set<String> GESTURES = Set.of("msgList", "msgOpen", "msgSend", "msgResend", "msgDelete",
            "msgTyping", "msgSendPhoto", "msgSendLocation", "msgSendContact");
    private static final Set<String> ONLY_A = Set.of("a");
    private static final Set<String> NUMBER = Set.of("a", "number");
    private static final Set<String> SEND = Set.of("a", "number", "text");
    private static final Set<String> RESEND = Set.of("a", "number", "id");
    private static final Set<String> CONTACT = Set.of("a", "number", "contact", "name");
    private static final Set<String> SEND_PHOTO = Set.of("a", "number", "id");
    private static final Set<String> SEND_PHOTO_TEXT = Set.of("a", "number", "id", "text");
    private static final Pattern DIGITS = Pattern.compile("[0-9]{1," + PhoneMessageActionPacket.MAX_NUMBER + "}");
    private static final Pattern UUID_TEXT = Pattern
            .compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private MessageBridgeMessages() {}

    /** Ce message est-il un geste de la messagerie ? */
    public static boolean isMessage(@Nullable String a) {
        return a != null && GESTURES.contains(a);
    }

    public static Optional<PhoneMessageActionPacket> toAction(@Nullable JsonObject message, int session) {
        if (message == null) {
            return Optional.empty();
        }
        String a = string(message.get("a"));
        if (a == null) {
            return Optional.empty();
        }
        String number = number(message.get("number"));
        return switch (a) {
            case "msgList" -> exactly(message, ONLY_A)
                    ? Optional.of(new PhoneMessageActionPacket(session, Action.LIST, "", ""))
                    : Optional.empty();
            case "msgOpen" -> numbered(message, session, Action.OPEN, number);
            case "msgDelete" -> numbered(message, session, Action.DELETE, number);
            case "msgTyping" -> numbered(message, session, Action.TYPING, number);
            case "msgSend" -> {
                String text = string(message.get("text"));
                yield exactly(message, SEND) && number != null && text != null && !text.isEmpty()
                        && text.length() <= PhoneMessageActionPacket.MAX_TEXT
                        ? Optional.of(new PhoneMessageActionPacket(session, Action.SEND, number, text))
                        : Optional.empty();
            }
            case "msgSendLocation" -> numbered(message, session, Action.SEND_LOCATION, number);
            case "msgSendContact" -> {
                String contact = number(message.get("contact"));
                String name = string(message.get("name"));
                yield exactly(message, CONTACT) && number != null && contact != null && name != null
                        && !name.isBlank() && name.length() <= dev.oneforallsurvival.phone.call.ContactRules.MAX_NAME && name.indexOf('\n') < 0
                        ? Optional.of(new PhoneMessageActionPacket(session, Action.SEND_CONTACT, number,
                                contact + "\n" + name))
                        : Optional.empty();
            }
            case "msgResend" -> {
                String id = string(message.get("id"));
                yield exactly(message, RESEND) && number != null && id != null && UUID_TEXT.matcher(id).matches()
                        ? Optional.of(new PhoneMessageActionPacket(session, Action.RESEND, number, id))
                        : Optional.empty();
            }
            case "msgSendPhoto" -> {
                String id = string(message.get("id"));
                String text = message.has("text") ? string(message.get("text")) : "";
                boolean fields = exactly(message, SEND_PHOTO) || exactly(message, SEND_PHOTO_TEXT);
                yield fields && number != null && id != null && UUID_TEXT.matcher(id).matches() && text != null
                        && text.length() <= PhoneMessageActionPacket.MAX_TEXT
                        ? Optional.of(new PhoneMessageActionPacket(session, Action.SEND_PHOTO, number, text,
                                java.util.UUID.fromString(id)))
                        : Optional.empty();
            }
            default -> Optional.empty();
        };
    }

    private static Optional<PhoneMessageActionPacket> numbered(JsonObject message, int session, Action action,
            @Nullable String number) {
        return exactly(message, NUMBER) && number != null
                ? Optional.of(new PhoneMessageActionPacket(session, action, number, ""))
                : Optional.empty();
    }

    /** Un numéro écrit par la page : de 1 à 32 chiffres ASCII, sinon {@code null}. */
    @Nullable
    private static String number(@Nullable JsonElement e) {
        String s = string(e);
        return s != null && DIGITS.matcher(s).matches() ? s : null;
    }

    private static boolean exactly(JsonObject message, Set<String> keys) {
        return message.keySet().equals(keys);
    }

    /** La chaîne JSON, ou {@code null} pour tout autre type (nombre, booléen, tableau, objet, null). */
    @Nullable
    private static String string(@Nullable JsonElement e) {
        if (e == null || !e.isJsonPrimitive()) {
            return null;
        }
        JsonPrimitive p = e.getAsJsonPrimitive();
        return p.isString() ? p.getAsString() : null;
    }
}
