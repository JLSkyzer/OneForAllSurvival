package dev.oneforallsurvival.phone.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.oneforallsurvival.phone.shadow.PhoneShadowActionPacket;
import dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;

/**
 * Relit ce que l'application Ombre de la page dit (lot T5, tâche 11) et écrit ce que le jeu lui répond. Un canal est
 * désigné par son nom (le lecteur l'a écrit ou rejoint), un message par son numéro dans cet écran ({@link ShadowRefs}) :
 * aucun UUID n'entre dans la page, et rien de l'auteur d'un message que son pseudo, son texte et son heure.
 *
 * <p>Contrat page vers jeu : {@code {"a":"shadowHome"}} (le pseudo et les canaux rejoints),
 * {@code {"a":"shadowPseudo","pseudo":"…"}}, {@code {"a":"shadowJoin","channel":"…"}},
 * {@code {"a":"shadowLeave","channel":"…"}}, {@code {"a":"shadowOpen","channel":"…","before":m}} (0 : les plus
 * récents), {@code {"a":"shadowSend","channel":"…","text":"…"}}. Exactement ces champs, des types justes, des textes
 * bornés, un message déjà vu : sinon rien ne part. Le serveur rejoue tout (session, verrou, frein, réseau, droit).
 *
 * <p>Jeu vers page ({@code window.phone.shadow}) : {@code HOME}, {@code CHANNEL}, {@code OUTCOME}, {@code NEW},
 * {@code REMOVED}, {@code CLOSED}. Aucun texte, pseudo ni nom de canal n'est écrit dans un journal par cette classe.
 */
public final class ShadowBridgeMessages {

    private static final Set<String> GESTURES = Set.of("shadowHome", "shadowPseudo", "shadowJoin", "shadowLeave",
            "shadowOpen", "shadowSend");
    private static final Set<String> HOME = Set.of("a");
    private static final Set<String> PSEUDO = Set.of("a", "pseudo");
    private static final Set<String> CHANNEL = Set.of("a", "channel");
    private static final Set<String> OPEN = Set.of("a", "channel", "before");
    private static final Set<String> SEND = Set.of("a", "channel", "text");

    private ShadowBridgeMessages() {}

    /** Ce message est-il un geste d'Ombre ? */
    public static boolean isShadow(@Nullable String a) {
        return a != null && GESTURES.contains(a);
    }

    public static Optional<PhoneShadowActionPacket> toAction(@Nullable JsonObject message, int session,
            ShadowRefs refs) {
        if (message == null) {
            return Optional.empty();
        }
        String a = string(message.get("a"));
        if (a == null) {
            return Optional.empty();
        }
        Set<String> keys = message.keySet();
        String channel = channel(message.get("channel"));
        return switch (a) {
            case "shadowHome" -> keys.equals(HOME)
                    ? Optional.of(PhoneShadowActionPacket.home(session))
                    : Optional.empty();
            case "shadowPseudo" -> {
                String pseudo = bounded(message.get("pseudo"), PhoneShadowActionPacket.MAX_TEXT);
                yield keys.equals(PSEUDO) && pseudo != null
                        ? Optional.of(PhoneShadowActionPacket.pseudo(session, pseudo))
                        : Optional.empty();
            }
            case "shadowJoin" -> keys.equals(CHANNEL) && channel != null
                    ? Optional.of(PhoneShadowActionPacket.join(session, channel))
                    : Optional.empty();
            case "shadowLeave" -> keys.equals(CHANNEL) && channel != null
                    ? Optional.of(PhoneShadowActionPacket.leave(session, channel))
                    : Optional.empty();
            case "shadowOpen" -> {
                OptionalInt before = number(message.get("before"));
                if (!keys.equals(OPEN) || channel == null || before.isEmpty()) {
                    yield Optional.empty();
                }
                UUID after = null;
                if (before.getAsInt() != 0) {
                    after = refs.messageOf(before.getAsInt()).orElse(null);
                    if (after == null) {
                        yield Optional.empty();
                    }
                }
                yield Optional.of(PhoneShadowActionPacket.open(session, channel, after));
            }
            case "shadowSend" -> {
                String text = bounded(message.get("text"), PhoneShadowActionPacket.MAX_TEXT);
                yield keys.equals(SEND) && channel != null && text != null
                        ? Optional.of(PhoneShadowActionPacket.send(session, channel, text))
                        : Optional.empty();
            }
            default -> Optional.empty();
        };
    }

    // --- Jeu vers page -----------------------------------------------------------------------------------------------

    /**
     * Un état du serveur pour la page : les mêmes faits, les identifiants de messages remplacés par les numéros de cet
     * écran ; l'accueil et un canal portent les réglages que la page montre.
     */
    public static JsonObject state(PhoneShadowStatePacket.Body body, ShadowRefs refs, int maxText, int keepHours) {
        JsonObject o = new JsonObject();
        o.addProperty("kind", body.kind().name());
        if (body instanceof PhoneShadowStatePacket.Home h) {
            o.addProperty("issue", h.issue().name());
            o.addProperty("pseudo", h.pseudo());
            JsonArray channels = new JsonArray();
            for (PhoneShadowStatePacket.Entry e : h.channels()) {
                JsonObject c = new JsonObject();
                c.addProperty("name", e.name());
                c.addProperty("key", e.key());
                c.addProperty("fresh", e.fresh());
                channels.add(c);
            }
            o.add("channels", channels);
            settings(o, maxText, keepHours);
        } else if (body instanceof PhoneShadowStatePacket.Channel c) {
            o.addProperty("issue", c.issue().name());
            o.addProperty("name", c.name());
            o.addProperty("key", c.key());
            o.addProperty("before", refs.known(c.before()));
            JsonArray messages = new JsonArray();
            for (PhoneShadowStatePacket.Line l : c.messages()) {
                JsonObject m = new JsonObject();
                m.addProperty("m", refs.message(l.id()));
                m.addProperty("pseudo", l.pseudo());
                m.addProperty("text", l.text());
                m.addProperty("at", l.atMinute());
                m.addProperty("mine", l.mine());
                messages.add(m);
            }
            o.add("messages", messages);
            settings(o, maxText, keepHours);
        } else if (body instanceof PhoneShadowStatePacket.Outcome out) {
            o.addProperty("action", out.action().name());
            o.addProperty("issue", out.issue().name());
            o.addProperty("name", out.name());
            o.addProperty("key", out.key());
        } else if (body instanceof PhoneShadowStatePacket.New n) {
            o.addProperty("key", n.key());
        } else if (body instanceof PhoneShadowStatePacket.Removed r) {
            o.addProperty("key", r.key());
            o.addProperty("m", refs.known(r.message()));
        } else if (body instanceof PhoneShadowStatePacket.Closed c) {
            o.addProperty("key", c.key());
        }
        return o;
    }

    private static void settings(JsonObject o, int maxText, int keepHours) {
        o.addProperty("maxText", maxText);
        o.addProperty("keepHours", keepHours);
    }

    // --- Outils ------------------------------------------------------------------------------------------------------

    /** Un nom de canal : une chaîne non vide et bornée (vide, « ouvrir » voudrait dire l'accueil). */
    @Nullable
    private static String channel(@Nullable JsonElement e) {
        String s = bounded(e, PhoneShadowActionPacket.MAX_CHANNEL);
        return s == null || s.isBlank() ? null : s;
    }

    @Nullable
    private static String bounded(@Nullable JsonElement e, int max) {
        String s = string(e);
        return s == null || s.length() > max ? null : s;
    }

    /** Un entier positif ou nul, écrit comme un nombre. */
    private static OptionalInt number(@Nullable JsonElement e) {
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            return OptionalInt.empty();
        }
        double d = e.getAsDouble();
        return d >= 0 && d <= Integer.MAX_VALUE && d == Math.rint(d) ? OptionalInt.of((int) d) : OptionalInt.empty();
    }

    /** La chaîne JSON, ou {@code null} pour tout autre type. */
    @Nullable
    private static String string(@Nullable JsonElement e) {
        if (e == null || !e.isJsonPrimitive()) {
            return null;
        }
        JsonPrimitive p = e.getAsJsonPrimitive();
        return p.isString() ? p.getAsString() : null;
    }
}
