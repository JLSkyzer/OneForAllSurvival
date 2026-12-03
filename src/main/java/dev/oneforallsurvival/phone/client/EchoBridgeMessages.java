package dev.oneforallsurvival.phone.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.oneforallsurvival.phone.echo.EchoService;
import dev.oneforallsurvival.phone.echo.PhoneEchoActionPacket;
import dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.annotation.Nullable;

/**
 * Relit ce que l'application Écho de la page dit (lot T5, tâche 10) et écrit ce que le jeu lui répond. Une publication
 * est désignée par son numéro dans cet écran ({@link EchoRefs}) : aucun UUID de publication ni de photo d'autrui n'entre
 * dans la page. Seule la photo jointe vient de la galerie du téléphone, dont la page tient déjà les identifiants.
 *
 * <p>Contrat page vers jeu : {@code {"a":"echoPage","feed":"ALL"|"MENTIONS"|"MINE","before":k}} (0 : depuis la plus
 * récente), {@code {"a":"echoPost","text":"…","photo":""|"<uuid de la galerie>","official":bool}},
 * {@code {"a":"echoLike","post":k,"on":bool}}, {@code {"a":"echoDelete","post":k}},
 * {@code {"a":"echoThumbs","posts":[k,…]}} (les vignettes qu'on voit, au plus {@value #MAX_THUMBS}),
 * {@code {"a":"echoFull","post":k}} (l'image entière ; 0 : plus aucune). Exactement ces champs, des types justes, une
 * publication déjà vue : sinon rien ne part. Le serveur rejoue tout (session, verrou, frein, réseau, droit).
 *
 * <p>Jeu vers page ({@code window.phone.echo}) : {@code PAGE}, {@code OUTCOME}, {@code REMOVED}, {@code PHOTO_REMOVED},
 * {@code BADGE}, puis {@code THUMB} et {@code IMAGE} (en {@code data:image/jpeg;base64}), {@code THUMB_MISSING} et
 * {@code IMAGE_MISSING}. Aucun texte, nom ni identifiant n'est écrit dans un journal par cette classe.
 */
public final class EchoBridgeMessages {

    /** Vignettes demandées d'un coup au plus (les publications qu'on voit). */
    public static final int MAX_THUMBS = 20;

    /** Un geste relu. */
    public sealed interface Gesture {
        /** Un paquet à envoyer au serveur. */
        record Send(PhoneEchoActionPacket packet) implements Gesture {}

        /** Les photos des vignettes qu'on voit, la plus utile d'abord. */
        record Thumbs(List<UUID> photos) implements Gesture {}

        /** La photo à voir en entier ; nulle : la visionneuse est fermée. */
        record Full(@Nullable UUID photo) implements Gesture {}
    }

    private static final Set<String> GESTURES = Set.of("echoPage", "echoPost", "echoLike", "echoDelete", "echoThumbs",
            "echoFull");
    private static final Set<String> PAGE = Set.of("a", "feed", "before");
    private static final Set<String> POST = Set.of("a", "text", "photo", "official");
    private static final Set<String> LIKE = Set.of("a", "post", "on");
    private static final Set<String> ONE = Set.of("a", "post");
    private static final Set<String> THUMBS = Set.of("a", "posts");
    private static final Pattern UUID_TEXT = Pattern
            .compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private EchoBridgeMessages() {}

    /** Ce message est-il un geste d'Écho ? */
    public static boolean isEcho(@Nullable String a) {
        return a != null && GESTURES.contains(a);
    }

    public static Optional<Gesture> toGesture(@Nullable JsonObject message, int session, EchoRefs refs) {
        if (message == null) {
            return Optional.empty();
        }
        String a = string(message.get("a"));
        if (a == null) {
            return Optional.empty();
        }
        return switch (a) {
            case "echoPage" -> page(message, session, refs);
            case "echoPost" -> post(message, session);
            case "echoLike" -> {
                Optional<UUID> post = seen(message.get("post"), refs);
                Boolean on = bool(message.get("on"));
                yield message.keySet().equals(LIKE) && post.isPresent() && on != null
                        ? send(on ? PhoneEchoActionPacket.like(session, post.get())
                                : PhoneEchoActionPacket.unlike(session, post.get()))
                        : Optional.empty();
            }
            case "echoDelete" -> {
                Optional<UUID> post = seen(message.get("post"), refs);
                yield message.keySet().equals(ONE) && post.isPresent()
                        ? send(PhoneEchoActionPacket.delete(session, post.get()))
                        : Optional.empty();
            }
            case "echoThumbs" -> thumbs(message, refs);
            case "echoFull" -> full(message, refs);
            default -> Optional.empty();
        };
    }

    private static Optional<Gesture> send(PhoneEchoActionPacket packet) {
        return Optional.of(new Gesture.Send(packet));
    }

    private static Optional<Gesture> page(JsonObject message, int session, EchoRefs refs) {
        String feed = string(message.get("feed"));
        OptionalInt before = number(message.get("before"));
        if (!message.keySet().equals(PAGE) || feed == null || before.isEmpty()) {
            return Optional.empty();
        }
        UUID after = null;
        if (before.getAsInt() != 0) {
            after = refs.postOf(before.getAsInt()).orElse(null);
            if (after == null) {
                return Optional.empty();
            }
        }
        for (EchoService.Feed f : EchoService.Feed.values()) {
            if (f.name().equals(feed)) {
                return send(PhoneEchoActionPacket.page(session, f, after));
            }
        }
        return Optional.empty();
    }

    private static Optional<Gesture> post(JsonObject message, int session) {
        String text = string(message.get("text"));
        String photo = string(message.get("photo"));
        Boolean official = bool(message.get("official"));
        if (!message.keySet().equals(POST) || text == null || text.length() > PhoneEchoActionPacket.MAX_TEXT
                || photo == null || official == null || !(photo.isEmpty() || UUID_TEXT.matcher(photo).matches())) {
            return Optional.empty();
        }
        return send(PhoneEchoActionPacket.post(session, text, photo.isEmpty() ? null : UUID.fromString(photo),
                official));
    }

    private static Optional<Gesture> thumbs(JsonObject message, EchoRefs refs) {
        JsonElement raw = message.get("posts");
        if (!message.keySet().equals(THUMBS) || raw == null || !raw.isJsonArray()
                || raw.getAsJsonArray().size() > MAX_THUMBS) {
            return Optional.empty();
        }
        Set<UUID> photos = new LinkedHashSet<>();
        for (JsonElement e : raw.getAsJsonArray()) {
            OptionalInt k = number(e);
            if (k.isEmpty()) {
                return Optional.empty();
            }
            // Une publication disparue entre le dessin et la demande : ignorée, les autres restent voulues.
            refs.photoOf(k.getAsInt()).ifPresent(photos::add);
        }
        return Optional.of(new Gesture.Thumbs(List.copyOf(photos)));
    }

    private static Optional<Gesture> full(JsonObject message, EchoRefs refs) {
        OptionalInt k = number(message.get("post"));
        if (!message.keySet().equals(ONE) || k.isEmpty()) {
            return Optional.empty();
        }
        if (k.getAsInt() == 0) {
            return Optional.of(new Gesture.Full(null));
        }
        return refs.photoOf(k.getAsInt()).map(Gesture.Full::new);
    }

    // --- Jeu vers page -----------------------------------------------------------------------------------------------

    /** Un état du serveur pour la page : les mêmes faits, les identifiants remplacés par les numéros de cet écran. */
    public static JsonObject state(PhoneEchoStatePacket.Body body, EchoRefs refs, int maxText) {
        JsonObject o = new JsonObject();
        o.addProperty("kind", body.kind().name());
        if (body instanceof PhoneEchoStatePacket.Page p) {
            o.addProperty("feed", p.feed().name());
            o.addProperty("before", refs.known(p.before()));
            o.addProperty("issue", p.issue().name());
            o.addProperty("mayOfficial", p.mayOfficial());
            o.addProperty("unread", p.unread());
            o.addProperty("maxText", maxText);
            o.add("posts", posts(p.posts(), refs));
        } else if (body instanceof PhoneEchoStatePacket.Outcome out) {
            JsonArray view = posts(out.view(), refs);
            o.addProperty("action", out.action().name());
            o.addProperty("issue", out.issue().name());
            o.addProperty("post", refs.known(out.post()));
            o.add("view", view);
        } else if (body instanceof PhoneEchoStatePacket.Removed r) {
            o.addProperty("post", refs.known(r.post()));
            refs.dropPhoto(r.post());
        } else if (body instanceof PhoneEchoStatePacket.PhotoRemoved r) {
            o.addProperty("post", refs.known(r.post()));
            refs.dropPhoto(r.post());
        } else if (body instanceof PhoneEchoStatePacket.Badge b) {
            o.addProperty("unread", b.unread());
        }
        return o;
    }

    private static JsonArray posts(List<PhoneEchoStatePacket.Post> posts, EchoRefs refs) {
        JsonArray list = new JsonArray();
        for (PhoneEchoStatePacket.Post p : new ArrayList<>(posts)) {
            JsonObject o = new JsonObject();
            o.addProperty("k", refs.post(p.id(), p.photo()));
            o.addProperty("name", p.name());
            o.addProperty("verified", p.verified());
            o.addProperty("text", p.text());
            o.addProperty("photo", p.photo() != null);
            o.addProperty("thumb", p.thumb());
            o.addProperty("at", p.atMinute());
            o.addProperty("likes", p.likes());
            o.addProperty("liked", p.likedByMe());
            o.addProperty("mine", p.mine());
            list.add(o);
        }
        return list;
    }

    /** Une vignette ({@code THUMB}) ou une image entière ({@code IMAGE}) ; vide si elle manque ou pèse trop. */
    public static Optional<JsonObject> image(String kind, int post, @Nullable byte[] jpeg) {
        if (jpeg == null || jpeg.length == 0 || jpeg.length > MediaBridgeMessages.MAX_IMAGE_BYTES) {
            return Optional.empty();
        }
        JsonObject o = about(kind, post);
        o.add("src", new JsonPrimitive("data:image/jpeg;base64," + Base64.getEncoder().encodeToString(jpeg)));
        return Optional.of(o);
    }

    /** Un mot sur une publication ({@code THUMB_MISSING}, {@code IMAGE_MISSING}). */
    public static JsonObject about(String kind, int post) {
        JsonObject o = new JsonObject();
        o.addProperty("kind", kind);
        o.addProperty("post", post);
        return o;
    }

    // --- Outils ------------------------------------------------------------------------------------------------------

    private static Optional<UUID> seen(@Nullable JsonElement e, EchoRefs refs) {
        OptionalInt k = number(e);
        return k.isPresent() ? refs.postOf(k.getAsInt()) : Optional.empty();
    }

    /** Un entier positif ou nul, écrit comme un nombre. */
    private static OptionalInt number(@Nullable JsonElement e) {
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            return OptionalInt.empty();
        }
        double d = e.getAsDouble();
        return d >= 0 && d <= Integer.MAX_VALUE && d == Math.rint(d) ? OptionalInt.of((int) d) : OptionalInt.empty();
    }

    @Nullable
    private static Boolean bool(@Nullable JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() ? e.getAsBoolean() : null;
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
