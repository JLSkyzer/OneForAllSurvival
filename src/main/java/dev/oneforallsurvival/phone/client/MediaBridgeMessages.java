package dev.oneforallsurvival.phone.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.oneforallsurvival.phone.photo.PhotoRef;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.annotation.Nullable;

/**
 * Relit ce que les applications Photos et Appareil photo de la page disent (lot T4, tâche 6), et écrit ce que le jeu leur
 * répond. Contrat page vers jeu : {@code {"a":"photoList"}}, {@code {"a":"cameraOpen"}},
 * {@code {"a":"photoWant","ids":["<uuid>",…]}} (au plus {@value #MAX_WANTED} identifiants, tous des UUID) et
 * {@code {"a":"photoDelete","id":"<uuid>"}} ; lot T4, tâche 7 : {@code {"a":"photoSave","id":"<uuid>"}} (enregistrer dans sa
 * galerie une photo reçue en message). Exactement ces champs : un champ de plus, un type faux, un UUID mal écrit ou
 * une liste trop longue, et rien ne part. Le serveur rejoue tout (session, téléphone en main, droit de voir).
 *
 * <p>Jeu vers page ({@code window.phone.photos}) : {@code GALLERY}, {@code OUTCOME}, {@code IMAGE} (l'image en {@code data:image/jpeg;base64}
 * : elle passe par le schéma interne du mod, jamais par le réseau externe), {@code MISSING}, {@code REMOVED}. Aucune
 * image ni identifiant n'est écrit dans un journal par cette classe.
 *
 * <p>Vidéos : {@code {"a":"videoPlay","id":"<uuid>"}} demande les images d'une vidéo de la galerie ; le jeu répond par lots
 * {@code {kind:"VIDEO", id, from, frames:["data:image/jpeg;base64,…"]}}, et l'image d'une vidéo (son affiche, la première
 * image) porte {@code video:{fps, n}}.
 */
public final class MediaBridgeMessages {

    /** Vignettes demandées d'un coup au plus (les cellules qu'on voit). */
    public static final int MAX_WANTED = 24;
    /** L'image la plus lourde que la page reçoit : 1 Mio de JPEG (déjà réduite à 1 280 pixels par {@link PageImage}). */
    public static final int MAX_IMAGE_BYTES = 1_048_576;

    /** Un geste relu. */
    public sealed interface Gesture {
        /** La galerie du téléphone. */
        record Gallery() implements Gesture {}

        /** Ouvrir le viseur de l'appareil photo. */
        record Camera() implements Gesture {}

        /** Les images qu'on voit, la plus utile d'abord. */
        record Want(java.util.List<UUID> photos) implements Gesture {}

        record Delete(UUID photo) implements Gesture {}

        /** Enregistrer dans la galerie du téléphone une photo reçue en message. */
        record Save(UUID photo) implements Gesture {}

        /** Lire une vidéo : le jeu envoie ses images. */
        record Play(UUID photo) implements Gesture {}
    }

    /** Images d'une vidéo envoyées à la page par message. */
    public static final int VIDEO_BATCH = 16;

    private static final Set<String> GESTURES = Set.of("photoList", "cameraOpen", "photoWant", "photoDelete",
            "photoSave", "videoPlay");
    private static final Set<String> ONLY_A = Set.of("a");
    private static final Set<String> WANT = Set.of("a", "ids");
    private static final Set<String> DELETE = Set.of("a", "id");
    private static final Pattern UUID_TEXT = Pattern
            .compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private MediaBridgeMessages() {}

    /** Ce message est-il un geste des photos ? */
    public static boolean isMedia(@Nullable String a) {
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
            case "photoList" -> exactly(message, ONLY_A) ? Optional.of(new Gesture.Gallery()) : Optional.empty();
            case "cameraOpen" -> exactly(message, ONLY_A) ? Optional.of(new Gesture.Camera()) : Optional.empty();
            case "photoWant" -> want(message);
            case "photoDelete" -> {
                UUID id = uuid(message.get("id"));
                yield exactly(message, DELETE) && id != null ? Optional.of(new Gesture.Delete(id)) : Optional.empty();
            }
            case "videoPlay" -> {
                UUID id = uuid(message.get("id"));
                yield exactly(message, DELETE) && id != null ? Optional.of(new Gesture.Play(id)) : Optional.empty();
            }
            case "photoSave" -> {
                UUID id = uuid(message.get("id"));
                yield exactly(message, DELETE) && id != null ? Optional.of(new Gesture.Save(id)) : Optional.empty();
            }
            default -> Optional.empty();
        };
    }

    private static Optional<Gesture> want(JsonObject message) {
        JsonElement raw = message.get("ids");
        if (!exactly(message, WANT) || raw == null || !raw.isJsonArray() || raw.getAsJsonArray().size() > MAX_WANTED) {
            return Optional.empty();
        }
        java.util.List<UUID> ids = new ArrayList<>();
        for (JsonElement e : raw.getAsJsonArray()) {
            UUID id = uuid(e);
            if (id == null) {
                return Optional.empty();
            }
            if (!ids.contains(id)) {
                ids.add(id);
            }
        }
        return Optional.of(new Gesture.Want(java.util.List.copyOf(ids)));
    }

    // --- Jeu vers page -----------------------------------------------------------------------------------------------

    /** La galerie : {@code {kind:"GALLERY", photos:[{id, at, selfie}]}}, la plus récente en tête. */
    public static JsonObject gallery(java.util.List<PhotoRef> photos) {
        JsonArray list = new JsonArray();
        for (PhotoRef ref : photos) {
            JsonObject p = new JsonObject();
            p.addProperty("id", ref.id().toString());
            p.addProperty("at", ref.atMillis());
            p.addProperty("selfie", ref.selfie());
            list.add(p);
        }
        JsonObject o = new JsonObject();
        o.addProperty("kind", "GALLERY");
        o.add("photos", list);
        return o;
    }

    /** Une image : {@code {kind:"IMAGE", id, src:"data:image/jpeg;base64,…"}} ; vide si elle est trop lourde. */
    public static Optional<JsonObject> image(UUID photo, byte[] jpeg) {
        if (jpeg == null || jpeg.length == 0 || jpeg.length > MAX_IMAGE_BYTES) {
            return Optional.empty();
        }
        JsonObject o = new JsonObject();
        o.addProperty("kind", "IMAGE");
        o.addProperty("id", photo.toString());
        o.add("src", new JsonPrimitive("data:image/jpeg;base64," + Base64.getEncoder().encodeToString(jpeg)));
        return Optional.of(o);
    }

    /**
     * L'affiche d'une vidéo : comme {@link #image(UUID, byte[])} (la première image), avec {@code video:{fps, n}}. Sans
     * en-tête, une image ordinaire.
     */
    public static Optional<JsonObject> image(UUID photo, byte[] jpeg,
            @Nullable dev.oneforallsurvival.phone.photo.VideoContainer.Header video) {
        Optional<JsonObject> o = image(photo, jpeg);
        if (video != null) {
            o.ifPresent(j -> {
                JsonObject info = new JsonObject();
                info.addProperty("fps", video.fps());
                info.addProperty("n", video.frames());
                j.add("video", info);
            });
        }
        return o;
    }

    /**
     * Un lot d'images d'une vidéo : {@code {kind:"VIDEO", id, from, frames:[…]}}, {@code from} le rang de la première ; vide
     * si une image est vide ou plus lourde que {@value #MAX_IMAGE_BYTES} octets.
     */
    public static Optional<JsonObject> videoFrames(UUID photo, int from, java.util.List<byte[]> frames) {
        JsonArray list = new JsonArray();
        for (byte[] f : frames) {
            if (f == null || f.length == 0 || f.length > MAX_IMAGE_BYTES) {
                return Optional.empty();
            }
            list.add(new JsonPrimitive("data:image/jpeg;base64," + Base64.getEncoder().encodeToString(f)));
        }
        JsonObject o = new JsonObject();
        o.addProperty("kind", "VIDEO");
        o.addProperty("id", photo.toString());
        o.addProperty("from", Math.max(0, from));
        o.add("frames", list);
        return Optional.of(o);
    }

    /**
     * L'issue d'un envoi ou d'un enregistrement ({@code {kind:"OUTCOME", outcome:"PLAYER_FULL"}} : la galerie est pleine) :
     * la page n'en lit que ce qu'elle vient de demander ({@code photoSave}).
     */
    public static JsonObject outcome(String outcome) {
        JsonObject o = new JsonObject();
        o.addProperty("kind", "OUTCOME");
        o.addProperty("outcome", outcome);
        return o;
    }

    public static JsonObject missing(UUID photo) {
        return withId("MISSING", photo);
    }

    public static JsonObject removed(UUID photo) {
        return withId("REMOVED", photo);
    }

    private static JsonObject withId(String kind, UUID photo) {
        JsonObject o = new JsonObject();
        o.addProperty("kind", kind);
        o.addProperty("id", photo.toString());
        return o;
    }

    // --- Outils ------------------------------------------------------------------------------------------------------

    private static boolean exactly(JsonObject message, Set<String> keys) {
        return message.keySet().equals(keys);
    }

    @Nullable
    private static UUID uuid(@Nullable JsonElement e) {
        String s = string(e);
        return s != null && UUID_TEXT.matcher(s).matches() ? UUID.fromString(s) : null;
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
