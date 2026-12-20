package dev.oneforallsurvival.phone.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.oneforallsurvival.phone.message.PhoneMessageStatePacket;
import javax.annotation.Nullable;

/**
 * Lot T3, tâche 10 : ce que Java passe à la page du téléphone par {@code window.phone.messages(objet)} (contrat de
 * {@code html/phone/phone.js}). Aucune règle ici : l'état est recopié. {@code kind} vaut :
 * <ul>
 *   <li>{@code "LIST"} : {@code chats: [{number, name, preview, at (ms), out, undelivered, unread, photo, extra}]}, la plus
 *       récente d'abord ({@code photo} : le dernier message porte une photo ; {@code extra} : "", "LOCATION", "VOICE"
 *       ou "CONTACT") ;
 *   <li>{@code "THREAD"} : {@code number, name, lines: [{id, out, text, at (ms), undelivered, photo, photoGone}]}, du
 *       plus ancien au plus récent ({@code photo} : l'identifiant de la photo jointe ou "" ; {@code photoGone} : retirée
 *       par l'équipe ; {@code extra} facultatif : voir {@link #extra}) ;
 *   <li>{@code "OUTCOME"} : {@code number, outcome ("DELIVERED", "UNDELIVERED", "BAD_NUMBER", "SELF", "EMPTY",
 *       "TOO_FAST", "FULL", "NO_PHOTO"), message} (le texte du serveur, déjà traduit, "" sans texte) ;
 *   <li>{@code "TYPING"} : {@code number, name}.
 * </ul>
 */
public final class PhoneMessageJson {

    private PhoneMessageJson() {}

    /** @param message le message de l'état, déjà traduit ; nul se lit vide */
    public static JsonObject toJson(PhoneMessageStatePacket packet, @Nullable String message) {
        JsonObject v = new JsonObject();
        v.addProperty("kind", packet.kind().name());
        switch (packet.kind()) {
            case LIST -> {
                JsonArray chats = new JsonArray();
                for (PhoneMessageStatePacket.Chat c : packet.chats()) {
                    JsonObject o = new JsonObject();
                    o.addProperty("number", c.number());
                    o.addProperty("name", c.name());
                    o.addProperty("preview", c.preview());
                    o.addProperty("at", c.atMillis());
                    o.addProperty("out", c.out());
                    o.addProperty("undelivered", c.undelivered());
                    o.addProperty("unread", c.unread());
                    o.addProperty("photo", c.photo());
                    o.addProperty("extra", c.extraKind() == null ? "" : c.extraKind().name());
                    chats.add(o);
                }
                v.add("chats", chats);
            }
            case THREAD -> {
                v.addProperty("number", packet.number());
                v.addProperty("name", packet.name());
                JsonArray lines = new JsonArray();
                for (PhoneMessageStatePacket.Line l : packet.lines()) {
                    JsonObject o = new JsonObject();
                    o.addProperty("id", l.id().toString());
                    o.addProperty("out", l.out());
                    o.addProperty("text", l.text());
                    o.addProperty("at", l.atMillis());
                    o.addProperty("undelivered", l.undelivered());
                    o.addProperty("photo", l.photo() == null ? "" : l.photo().toString());
                    o.addProperty("photoGone", l.photoGone());
                    if (l.extra() != null) {
                        o.add("extra", extra(l.extra(), l.extraGone()));
                    }
                    lines.add(o);
                }
                v.add("lines", lines);
            }
            case OUTCOME -> {
                v.addProperty("number", packet.number());
                v.addProperty("outcome", packet.outcome().name());
                v.addProperty("message", message == null ? "" : message);
            }
            case TYPING -> {
                v.addProperty("number", packet.number());
                v.addProperty("name", packet.name());
            }
        }
        return v;
    }

    /**
     * Un extra de bulle : {@code {kind: "LOCATION", x, z, dim}}, {@code {kind: "VOICE", id, ms, gone}} ou
     * {@code {kind: "CONTACT", name, number}}.
     */
    static JsonObject extra(dev.oneforallsurvival.phone.message.Extra e, boolean gone) {
        JsonObject o = new JsonObject();
        o.addProperty("kind", e.kind().name());
        switch (e.kind()) {
            case LOCATION -> {
                o.addProperty("x", e.x());
                o.addProperty("z", e.z());
                o.addProperty("dim", e.label());
            }
            case VOICE -> {
                o.addProperty("id", e.ref().toString());
                o.addProperty("ms", e.n());
                o.addProperty("gone", gone);
            }
            case CONTACT -> {
                o.addProperty("name", e.label());
                o.addProperty("number", e.value());
            }
        }
        return o;
    }

    /** Le total des messages non lus d'une liste (la pastille de l'icône). */
    public static int unread(PhoneMessageStatePacket list) {
        int total = 0;
        for (PhoneMessageStatePacket.Chat c : list.chats()) {
            total += c.unread();
        }
        return total;
    }
}
