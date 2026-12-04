package dev.oneforallsurvival.phone.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.oneforallsurvival.phone.store.PhoneStoreActionPacket;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongFunction;
import javax.annotation.Nullable;

/**
 * Relit ce que l'App Store et ses applis (Annonces, Carte, Notes) disent depuis la page (lot T5, tâche 12) et écrit ce
 * que le jeu leur répond. Une annonce et une note sont désignées par leur numéro dans cet écran ({@link StoreRefs}), une
 * appli par son identifiant du code : aucun UUID n'entre dans la page, et d'un auteur d'annonce rien que son nom.
 *
 * <p>Contrat page vers jeu : {@code {"a":"storeCatalogue"}}, {@code {"a":"storeBuy","app":"notes","price":p}} (le prix
 * affiché, en cuivres), {@code {"a":"storeRemove","app":"notes"}}, {@code {"a":"adsList","mine":bool,"before":0|k}},
 * {@code {"a":"adsPost","title":"…","text":"…","price":"…","number":bool}}, {@code {"a":"adsDelete","ad":k}},
 * {@code {"a":"adsContact","ad":k}}, {@code {"a":"mapView"}}, {@code {"a":"notesList"}},
 * {@code {"a":"noteOpen","note":k}}, {@code {"a":"noteSave","note":0|k,"part":i,"parts":n,"text":"…"}} (un message de la
 * page est borné : une note longue part en morceaux, dans l'ordre), {@code {"a":"noteDelete","note":k}}. Exactement ces
 * champs, des types justes, des textes bornés, un numéro déjà vu : sinon rien ne part. Le serveur rejoue tout.
 *
 * <p>Brouillon d'une note, qui ne part jamais au serveur ({@link NoteDrafts}) :
 * {@code {"a":"noteDraft","note":0|k,"part":i,"parts":n,"text":"…"}} à chaque changement,
 * {@code {"a":"noteDraftDrop"}} quand il n'y en a plus ; le jeu le rend par {@code NOTE_DRAFT} {@code {k, original, text,
 * maxText}}.
 *
 * <p>Jeu vers page ({@code window.phone.store}) : {@code CATALOGUE}, {@code OUTCOME}, {@code ADS}, {@code CONTACT},
 * {@code MAP} (une fois toutes les parties reçues), {@code NOTES}, {@code NOTE}. Les prix des applis sont écrits par le
 * jeu, en coupures. Aucun texte, nom ni numéro n'est écrit dans un journal par cette classe.
 */
public final class StoreBridgeMessages {

    private static final Set<String> GESTURES = Set.of("storeCatalogue", "storeBuy", "storeRemove", "adsList",
            "adsPost", "adsDelete", "adsContact", "mapView", "notesList", "noteOpen", "noteSave", "noteDelete",
            "noteDraft", "noteDraftDrop");
    private static final Set<String> BARE = Set.of("a");

    /** Les réglages que la page montre. */
    public record Settings(int adsPerPlayer, int adsKeepDays, int noteMaxText, int notesPerPhone) {}

    private StoreBridgeMessages() {}

    /** Ce message est-il un geste de l'App Store ou d'une de ses applis ? */
    public static boolean isStore(@Nullable String a) {
        return a != null && GESTURES.contains(a);
    }

    /** Ce que la page dit de son brouillon ; {@code draft} nul : il n'y en a plus. */
    public record Keep(@Nullable NoteDrafts.Draft draft) {}

    /** Ce message parle-t-il du brouillon d'une note ? Il reste chez le client. */
    public static boolean isDraft(@Nullable String a) {
        return "noteDraft".equals(a) || "noteDraftDrop".equals(a);
    }

    /** Le brouillon à garder ; vide tant qu'il manque des morceaux, ou si le message est refusé. */
    public static Optional<Keep> toDraft(@Nullable JsonObject message, StoreRefs refs) {
        if (message == null) {
            return Optional.empty();
        }
        String a = string(message.get("a"));
        if ("noteDraftDrop".equals(a) && message.keySet().equals(BARE)) {
            refs.keeping.clear();
            return Optional.of(new Keep(null));
        }
        OptionalInt note = small(message.get("note"));
        OptionalInt part = small(message.get("part"));
        OptionalInt parts = small(message.get("parts"));
        String chunk = string(message.get("text"));
        if (!"noteDraft".equals(a) || !message.keySet().equals(Set.of("a", "note", "part", "parts", "text"))
                || note.isEmpty() || part.isEmpty() || parts.isEmpty() || chunk == null) {
            refs.keeping.clear();
            return Optional.empty();
        }
        UUID id = refs.notes.id(note.getAsInt()).orElse(null);
        String original = note.getAsInt() == 0 ? "" : id == null ? null : refs.noteTexts.get(id);
        if (original == null) {
            refs.keeping.clear();
            return Optional.empty();
        }
        return refs.keeping.add(note.getAsInt(), part.getAsInt(), parts.getAsInt(), chunk,
                        PhoneStoreActionPacket.MAX_NOTE_RAW)
                .map(text -> new Keep(new NoteDrafts.Draft(id, original, text)));
    }

    /** Le brouillon gardé, rendu à une page neuve, sous les numéros de cet écran. */
    public static JsonObject draft(NoteDrafts.Draft draft, StoreRefs refs, int maxText) {
        if (draft.note() != null) {
            refs.noteTexts.put(draft.note(), draft.original());
        }
        JsonObject o = new JsonObject();
        o.addProperty("kind", "NOTE_DRAFT");
        o.addProperty("k", refs.notes.of(draft.note()));
        o.addProperty("original", draft.original());
        o.addProperty("text", draft.text());
        o.addProperty("maxText", maxText);
        return o;
    }

    /** Les paquets d'un geste : aucun s'il est refusé (ou s'il manque des morceaux de note). */
    public static List<PhoneStoreActionPacket> toActions(@Nullable JsonObject message, int session, StoreRefs refs) {
        if (message == null) {
            return List.of();
        }
        String a = string(message.get("a"));
        if (a == null) {
            return List.of();
        }
        Set<String> keys = message.keySet();
        return switch (a) {
            case "storeCatalogue" -> one(keys.equals(BARE), () -> PhoneStoreActionPacket.catalogue(session));
            case "storeBuy" -> {
                String app = app(message.get("app"));
                OptionalLong price = number(message.get("price"), Long.MAX_VALUE >> 11);
                yield one(keys.equals(Set.of("a", "app", "price")) && app != null && price.isPresent(),
                        () -> PhoneStoreActionPacket.buy(session, app, price.getAsLong()));
            }
            case "storeRemove" -> {
                String app = app(message.get("app"));
                yield one(keys.equals(Set.of("a", "app")) && app != null,
                        () -> PhoneStoreActionPacket.uninstall(session, app));
            }
            case "adsList" -> {
                Boolean mine = bool(message.get("mine"));
                OptionalInt before = small(message.get("before"));
                if (!keys.equals(Set.of("a", "mine", "before")) || mine == null || before.isEmpty()) {
                    yield List.of();
                }
                UUID after = refs.ads.id(before.getAsInt()).orElse(null);
                yield one(before.getAsInt() == 0 || after != null,
                        () -> PhoneStoreActionPacket.adsList(session, mine, after));
            }
            case "adsPost" -> {
                String title = bounded(message.get("title"), PhoneStoreActionPacket.MAX_SHORT);
                String text = bounded(message.get("text"), PhoneStoreActionPacket.MAX_PART);
                String price = bounded(message.get("price"), PhoneStoreActionPacket.MAX_SHORT);
                Boolean number = bool(message.get("number"));
                yield one(keys.equals(Set.of("a", "title", "text", "price", "number")) && title != null
                        && text != null && price != null && number != null,
                        () -> PhoneStoreActionPacket.adsPost(session, title, text, price, number));
            }
            case "adsDelete", "adsContact" -> {
                UUID ad = seen(message.get("ad"), refs.ads);
                yield one(keys.equals(Set.of("a", "ad")) && ad != null, () -> "adsDelete".equals(a)
                        ? PhoneStoreActionPacket.adsDelete(session, ad)
                        : PhoneStoreActionPacket.adsContact(session, ad));
            }
            case "mapView" -> one(keys.equals(BARE), () -> PhoneStoreActionPacket.map(session));
            case "notesList" -> one(keys.equals(BARE), () -> PhoneStoreActionPacket.notesList(session));
            case "noteOpen", "noteDelete" -> {
                UUID note = seen(message.get("note"), refs.notes);
                yield one(keys.equals(Set.of("a", "note")) && note != null, () -> "noteOpen".equals(a)
                        ? PhoneStoreActionPacket.notesOpen(session, note)
                        : PhoneStoreActionPacket.notesDelete(session, note));
            }
            case "noteSave" -> noteSave(message, session, refs);
            default -> List.of();
        };
    }

    private static List<PhoneStoreActionPacket> noteSave(JsonObject message, int session, StoreRefs refs) {
        OptionalInt note = small(message.get("note"));
        OptionalInt part = small(message.get("part"));
        OptionalInt parts = small(message.get("parts"));
        String chunk = string(message.get("text"));
        if (!message.keySet().equals(Set.of("a", "note", "part", "parts", "text")) || note.isEmpty() || part.isEmpty()
                || parts.isEmpty() || chunk == null) {
            refs.draft.clear();
            return List.of();
        }
        UUID id = refs.notes.id(note.getAsInt()).orElse(null);
        if (note.getAsInt() != 0 && id == null) {
            refs.draft.clear();
            return List.of();
        }
        return refs.draft.add(note.getAsInt(), part.getAsInt(), parts.getAsInt(), chunk,
                        PhoneStoreActionPacket.MAX_NOTE_RAW)
                .map(text -> PhoneStoreActionPacket.notesSave(session, id, text))
                .orElse(List.of());
    }

    // --- Jeu vers page -----------------------------------------------------------------------------------------------

    /**
     * Un état du serveur pour la page ; vide tant que la carte n'a pas toutes ses parties.
     *
     * @param coins l'écriture d'un montant en coupures
     */
    public static Optional<JsonObject> state(PhoneStoreStatePacket.Body body, StoreRefs refs, Settings settings,
            LongFunction<String> coins) {
        JsonObject o = new JsonObject();
        o.addProperty("kind", body.kind().name());
        if (body instanceof PhoneStoreStatePacket.Catalogue c) {
            o.addProperty("issue", c.issue().name());
            JsonArray apps = new JsonArray();
            for (PhoneStoreStatePacket.App app : c.apps()) {
                JsonObject v = new JsonObject();
                v.addProperty("app", app.app().id());
                v.addProperty("price", app.price());
                v.addProperty("priceText", coins.apply(app.price()));
                v.addProperty("installed", app.installed());
                v.addProperty("owned", app.owned());
                apps.add(v);
            }
            o.add("apps", apps);
        } else if (body instanceof PhoneStoreStatePacket.Outcome out) {
            o.addProperty("action", out.action().name());
            o.addProperty("issue", out.issue().name());
            o.addProperty("app", out.app());
            boolean ofAd = out.action() == PhoneStoreActionPacket.Action.ADS_POST
                    || out.action() == PhoneStoreActionPacket.Action.ADS_DELETE;
            o.addProperty("item", (ofAd ? refs.ads : refs.notes).of(out.id()));
        } else if (body instanceof PhoneStoreStatePacket.Ads a) {
            o.addProperty("issue", a.issue().name());
            o.addProperty("mine", a.mineOnly());
            o.addProperty("before", refs.ads.of(a.after()));
            JsonArray ads = new JsonArray();
            for (PhoneStoreStatePacket.Ad ad : a.ads()) {
                JsonObject v = new JsonObject();
                v.addProperty("k", refs.ads.of(ad.id()));
                v.addProperty("author", ad.author());
                v.addProperty("title", ad.title());
                v.addProperty("text", ad.text());
                v.addProperty("price", ad.price());
                v.addProperty("hasNumber", ad.hasNumber());
                v.addProperty("at", ad.at());
                v.addProperty("mine", ad.mine());
                ads.add(v);
            }
            o.add("ads", ads);
            o.addProperty("perPlayer", settings.adsPerPlayer());
            o.addProperty("keepDays", settings.adsKeepDays());
        } else if (body instanceof PhoneStoreStatePacket.Contact c) {
            o.addProperty("issue", c.issue().name());
            o.addProperty("ad", refs.ads.of(c.ad()));
            o.addProperty("number", c.number().replace(" ", ""));
        } else if (body instanceof PhoneStoreStatePacket.MapPart m) {
            return map(m, refs, o);
        } else if (body instanceof PhoneStoreStatePacket.Notes n) {
            o.addProperty("issue", n.issue().name());
            JsonArray notes = new JsonArray();
            for (PhoneStoreStatePacket.Summary s : n.notes()) {
                JsonObject v = new JsonObject();
                v.addProperty("k", refs.notes.of(s.id()));
                v.addProperty("excerpt", s.excerpt());
                v.addProperty("length", s.length());
                v.addProperty("at", s.at());
                notes.add(v);
            }
            o.add("notes", notes);
            o.addProperty("maxText", settings.noteMaxText());
            o.addProperty("max", settings.notesPerPhone());
        } else if (body instanceof PhoneStoreStatePacket.Note n) {
            if (n.issue() == PhoneStoreStatePacket.Issue.OK && n.id() != null) {
                refs.noteTexts.put(n.id(), n.text());
            }
            o.addProperty("issue", n.issue().name());
            o.addProperty("k", refs.notes.of(n.id()));
            o.addProperty("text", n.text());
            o.addProperty("at", n.at());
            o.addProperty("maxText", settings.noteMaxText());
        }
        return Optional.of(o);
    }

    /** Les parties de la carte, dans l'ordre ; à la dernière, les antennes de la dimension du joueur, proches d'abord. */
    private static Optional<JsonObject> map(PhoneStoreStatePacket.MapPart m, StoreRefs refs, JsonObject o) {
        if (m.part() == 0) {
            refs.mapParts.clear();
            refs.mapNext = 0;
        }
        if (m.part() != refs.mapNext) {
            refs.mapParts.clear();
            refs.mapNext = 0;
            return Optional.empty();
        }
        refs.mapParts.addAll(m.antennas());
        refs.mapNext++;
        if (refs.mapNext < m.parts()) {
            return Optional.empty();
        }
        List<PhoneStoreStatePacket.Antenna> here = refs.mapParts.stream()
                .filter(a -> a.dimension().equals(m.dimension()))
                .sorted(Comparator.comparingDouble((PhoneStoreStatePacket.Antenna a) -> distance(a, m)))
                .toList();
        o.addProperty("issue", m.issue().name());
        o.addProperty("network", m.network());
        o.addProperty("range", m.range());
        o.addProperty("x", m.x());
        o.addProperty("z", m.z());
        o.addProperty("total", here.size());
        o.addProperty("elsewhere", refs.mapParts.size() - here.size());
        JsonArray antennas = new JsonArray();
        here.stream().limit(StoreRefs.MAP_SHOWN).forEach(a -> {
            JsonObject v = new JsonObject();
            v.addProperty("operator", a.operator());
            v.addProperty("x", a.x());
            v.addProperty("z", a.z());
            v.addProperty("state", a.state().name());
            antennas.add(v);
        });
        o.add("antennas", antennas);
        refs.mapParts.clear();
        refs.mapNext = 0;
        return Optional.of(o);
    }

    private static double distance(PhoneStoreStatePacket.Antenna a, PhoneStoreStatePacket.MapPart m) {
        double dx = (double) a.x() - m.x();
        double dz = (double) a.z() - m.z();
        return dx * dx + dz * dz;
    }

    // --- Outils ------------------------------------------------------------------------------------------------------

    private static List<PhoneStoreActionPacket> one(boolean accepted,
            java.util.function.Supplier<PhoneStoreActionPacket> packet) {
        return accepted ? List.of(packet.get()) : List.of();
    }

    /** Un identifiant d'appli : une chaîne courte de lettres minuscules (le serveur juge laquelle existe). */
    @Nullable
    private static String app(@Nullable JsonElement e) {
        String s = string(e);
        return s != null && s.matches("[a-z]{1,16}") ? s : null;
    }

    @Nullable
    private static UUID seen(@Nullable JsonElement e, StoreRefs.Numbers numbers) {
        OptionalInt k = small(e);
        return k.isEmpty() ? null : numbers.id(k.getAsInt()).orElse(null);
    }

    @Nullable
    private static String bounded(@Nullable JsonElement e, int max) {
        String s = string(e);
        return s == null || s.length() > max ? null : s;
    }

    private static OptionalInt small(@Nullable JsonElement e) {
        OptionalLong n = number(e, Integer.MAX_VALUE);
        return n.isEmpty() ? OptionalInt.empty() : OptionalInt.of((int) n.getAsLong());
    }

    /** Un entier de 0 à {@code max}, écrit comme un nombre. */
    private static OptionalLong number(@Nullable JsonElement e, long max) {
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            return OptionalLong.empty();
        }
        double d = e.getAsDouble();
        return d >= 0 && d <= max && d == Math.rint(d) ? OptionalLong.of((long) d) : OptionalLong.empty();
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
