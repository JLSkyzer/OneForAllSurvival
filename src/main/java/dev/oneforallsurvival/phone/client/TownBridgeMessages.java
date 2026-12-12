package dev.oneforallsurvival.phone.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;

/**
 * L'appli Mairie entre la page et le jeu (lot Maire M4). La page ne connaît ni droit ni règle : elle dessine l'écran que
 * le jeu lui écrit ({@code window.phone.town}, un {@link TownScreen}) et ne renvoie que des rangs et ce que le joueur a
 * tapé.
 *
 * <p>Page vers jeu, champs exacts : {@code {"a":"townOpen"}}, {@code {"a":"townLeave"}}, {@code {"a":"townAsk"}},
 * {@code {"a":"townTab","tab":"TAXES"}}, {@code {"a":"townTurn","delta":-1|1}}, {@code {"a":"townAct","k":3}},
 * {@code {"a":"townSubmit", …les champs du formulaire ouvert}}, {@code {"a":"townConfirm"}}, {@code {"a":"townCancel"}}.
 * Tout autre message est ignoré. Aucun texte n'est écrit dans un journal.
 */
final class TownBridgeMessages {

    private static final Set<String> GESTURES = Set.of("townOpen", "townLeave", "townAsk", "townTab", "townTurn",
            "townAct", "townSubmit", "townConfirm", "townCancel");
    private static final Set<String> FIELDS = Set.of("value", "name", "title", "text", "reason");
    /** Une saisie au-delà n'est pas même lue ; le contrôleur et le serveur bornent ensuite chaque champ. */
    private static final int MAX_FIELD = 1_024;

    private TownBridgeMessages() {}

    static boolean isTown(@Nullable String a) {
        return a != null && GESTURES.contains(a);
    }

    /**
     * Fait ce que dit la page.
     *
     * @return vrai s'il faut lui rendre l'écran
     */
    static boolean handle(JsonObject message, TownController town) {
        String a = string(message.get("a"));
        if (!isTown(a)) {
            return false;
        }
        Set<String> keys = message.keySet();
        boolean bare = keys.equals(Set.of("a"));
        switch (a) {
            case "townOpen" -> {
                if (bare) {
                    town.open();
                    return true;
                }
            }
            case "townLeave" -> {
                if (bare) {
                    town.cancel();
                }
            }
            case "townAsk" -> {
                if (bare) {
                    town.ask();
                }
            }
            case "townTab" -> {
                String tab = string(message.get("tab"));
                if (tab != null && keys.equals(Set.of("a", "tab"))) {
                    town.tab(tab);
                    return true;
                }
            }
            case "townTurn" -> {
                Integer delta = integer(message.get("delta"));
                if (delta != null && Math.abs(delta) == 1 && keys.equals(Set.of("a", "delta"))) {
                    town.turn(delta);
                    return true;
                }
            }
            case "townAct" -> {
                Integer k = integer(message.get("k"));
                if (k != null && keys.equals(Set.of("a", "k"))) {
                    town.press(k);
                    return true;
                }
            }
            case "townSubmit" -> {
                Map<String, String> values = new HashMap<>();
                for (String key : keys) {
                    if (key.equals("a")) {
                        continue;
                    }
                    String value = string(message.get(key));
                    if (!FIELDS.contains(key) || value == null || value.length() > MAX_FIELD) {
                        return false;
                    }
                    values.put(key, value);
                }
                town.submit(values);
                return true;
            }
            case "townConfirm" -> {
                if (bare) {
                    town.confirm();
                    return true;
                }
            }
            case "townCancel" -> {
                if (bare) {
                    town.cancel();
                    return true;
                }
            }
            default -> { }
        }
        return false;
    }

    static JsonObject screen(TownScreen screen) {
        JsonObject o = new JsonObject();
        JsonArray tabs = new JsonArray();
        for (TownScreen.Tab tab : screen.tabs()) {
            JsonObject t = new JsonObject();
            t.addProperty("id", tab.id());
            t.addProperty("label", tab.label());
            t.addProperty("on", tab.on());
            tabs.add(t);
        }
        o.add("tabs", tabs);
        o.add("head", strings(screen.head()));
        o.addProperty("status", screen.status());
        o.addProperty("bad", screen.statusBad());
        o.addProperty("message", screen.message());
        JsonArray items = new JsonArray();
        for (TownScreen.Item item : screen.items()) {
            JsonObject i = new JsonObject();
            i.addProperty("title", item.title());
            i.addProperty("detail", item.detail());
            i.add("acts", acts(item.acts()));
            items.add(i);
        }
        o.add("items", items);
        o.add("foot", acts(screen.foot()));
        TownScreen.Form form = screen.form();
        if (form != null) {
            JsonObject f = new JsonObject();
            f.addProperty("serial", form.serial());
            f.addProperty("title", form.title());
            f.addProperty("submit", form.submit());
            f.addProperty("error", form.error());
            JsonArray fields = new JsonArray();
            for (TownScreen.Field field : form.fields()) {
                JsonObject x = new JsonObject();
                x.addProperty("id", field.id());
                x.addProperty("label", field.label());
                x.addProperty("kind", field.kind());
                x.addProperty("max", field.max());
                fields.add(x);
            }
            f.add("fields", fields);
            o.add("form", f);
        }
        TownScreen.Confirm confirm = screen.confirm();
        if (confirm != null) {
            JsonObject c = new JsonObject();
            c.addProperty("title", confirm.title());
            c.add("lines", strings(confirm.lines()));
            c.addProperty("ok", confirm.ok());
            c.addProperty("cancel", confirm.cancel());
            c.addProperty("danger", confirm.danger());
            o.add("confirm", c);
        }
        return o;
    }

    private static JsonArray strings(List<String> list) {
        JsonArray out = new JsonArray();
        list.forEach(out::add);
        return out;
    }

    private static JsonArray acts(List<TownScreen.Act> list) {
        JsonArray out = new JsonArray();
        for (TownScreen.Act act : list) {
            JsonObject o = new JsonObject();
            o.addProperty("k", act.k());
            o.addProperty("label", act.label());
            o.addProperty("danger", act.danger());
            o.addProperty("active", act.active());
            out.add(o);
        }
        return out;
    }

    @Nullable
    private static String string(@Nullable JsonElement e) {
        return e instanceof JsonPrimitive p && p.isString() ? p.getAsString() : null;
    }

    @Nullable
    private static Integer integer(@Nullable JsonElement e) {
        if (!(e instanceof JsonPrimitive p) || !p.isNumber()) {
            return null;
        }
        double d = p.getAsDouble();
        return d == Math.rint(d) && Math.abs(d) <= 1_000_000 ? (int) d : null;
    }
}
