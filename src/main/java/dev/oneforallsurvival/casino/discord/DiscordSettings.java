package dev.oneforallsurvival.casino.discord;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Les réglages de l'envoi sur Discord (feature 121, lot C7), lus dans {@code config/oneforall/alertes-discord.json} du
 * serveur. Pur (JUnit). <b>L'adresse du webhook est un secret</b> : elle ne sort jamais de cet objet par un message, un
 * journal ou {@link #toString()} ; seul {@link #uri()} la rend, à l'envoi.
 *
 * <p>Le fichier n'est pas une configuration Forge : Forge n'envoie aux joueurs que les siennes.
 */
public final class DiscordSettings {

    /** Les évènements que le fichier peut activer (liste ouverte : d'autres alertes du serveur pourront s'y ajouter). */
    public enum Event {
        RACHAT_REFUSE("rachat_refuse"),
        JETONS_AU_DESSUS_DU_COFFRE("jetons_au_dessus_du_coffre"),
        TRESORERIE_RETABLIE("tresorerie_retablie");

        private final String key;

        Event(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }

        static Optional<Event> byKey(String key) {
            for (Event event : values()) {
                if (event.key.equals(key)) {
                    return Optional.of(event);
                }
            }
            return Optional.empty();
        }
    }

    /** Pourquoi l'envoi est coupé, ou {@link #ON}. */
    public enum State { ON, DISABLED, NO_URL, BAD_URL }

    /** Le résultat de la lecture : les réglages, ce qu'il faut signaler (sans l'adresse), et si le fichier était lisible. */
    public record Parsed(DiscordSettings settings, List<String> warnings, boolean readable) {}

    private static final Pattern ROLE = Pattern.compile("^(?:<@&)?(\\d{15,25})>?$");
    private static final Pattern LOCATION = Pattern.compile("line (\\d+) column (\\d+)");
    private static final Set<String> HOSTS = Set.of("discord.com", "discordapp.com", "ptb.discord.com", "canary.discord.com");
    private static final String PATH_PREFIX = "/api/webhooks/";

    private final boolean active;
    private final String url;
    private final Optional<String> roleId;
    private final Set<Event> events;
    private final boolean loopbackAllowed;

    DiscordSettings(boolean active, String url, Optional<String> roleId, Set<Event> events, boolean loopbackAllowed) {
        this.active = active;
        this.url = url == null ? "" : url.trim();
        this.roleId = roleId;
        this.events = events.isEmpty() ? EnumSet.noneOf(Event.class) : EnumSet.copyOf(events);
        this.loopbackAllowed = loopbackAllowed;
    }

    /** Rien n'est envoyé. */
    public static DiscordSettings disabled() {
        return new DiscordSettings(false, "", Optional.empty(), EnumSet.noneOf(Event.class), false);
    }

    /** Le contenu du fichier créé au premier lancement : adresse vide, donc aucun envoi. */
    public static String defaultFile() {
        return """
                {
                  "actif": true,
                  "url": "",
                  "mention": "",
                  "evenements": ["rachat_refuse", "jetons_au_dessus_du_coffre", "tresorerie_retablie"]
                }
                """;
    }

    /**
     * Lit le fichier. {@code loopbackAllowed} n'est vrai que pour les essais (adresse {@code http} sur {@code 127.0.0.1}).
     * Un fichier illisible rend {@code readable == false} et des réglages coupés ; rien du contenu n'est recopié dans les
     * avertissements (au plus la ligne et la colonne de l'erreur).
     */
    public static Parsed parse(String json, boolean loopbackAllowed) {
        List<String> warnings = new ArrayList<>();
        JsonObject root;
        try {
            JsonElement element = JsonParser.parseString(json == null ? "" : json);
            if (!element.isJsonObject()) {
                warnings.add("le fichier doit contenir un objet JSON");
                return new Parsed(disabled(), warnings, false);
            }
            root = element.getAsJsonObject();
        } catch (RuntimeException e) {
            Matcher where = LOCATION.matcher(String.valueOf(e.getMessage()));
            warnings.add("JSON invalide" + (where.find() ? " (ligne " + where.group(1) + ", colonne " + where.group(2) + ")" : ""));
            return new Parsed(disabled(), warnings, false);
        }
        boolean active = true;
        String url = "";
        Optional<String> role = Optional.empty();
        Set<Event> events = EnumSet.allOf(Event.class);
        try {
            if (root.has("actif")) {
                active = bool(root.get("actif"));
            }
            if (root.has("url") && !root.get("url").isJsonNull()) {
                url = text(root.get("url"));
            }
            if (root.has("mention") && !root.get("mention").isJsonNull()) {
                String mention = text(root.get("mention")).trim();
                if (!mention.isEmpty()) {
                    Matcher m = ROLE.matcher(mention);
                    if (m.matches()) {
                        role = Optional.of(m.group(1));
                    } else {
                        warnings.add("« mention » ignorée : un identifiant de rôle Discord (chiffres) est attendu");
                    }
                }
            }
            if (root.has("evenements") && !root.get("evenements").isJsonNull()) {
                events = EnumSet.noneOf(Event.class);
                JsonArray array = root.get("evenements").getAsJsonArray();
                int rank = 0;
                for (JsonElement item : array) {
                    rank++;
                    String key = text(item).trim().toLowerCase(Locale.ROOT);
                    Optional<Event> known = Event.byKey(key);
                    if (known.isPresent()) {
                        events.add(known.get());
                    } else {
                        warnings.add("évènement inconnu ignoré (n° " + rank + " de la liste)");
                    }
                }
            }
        } catch (RuntimeException e) {
            warnings.add("un champ du fichier n'a pas le bon type (actif : booléen, url et mention : texte, evenements : liste de textes)");
            return new Parsed(disabled(), warnings, false);
        }
        DiscordSettings settings = new DiscordSettings(active, url, role, events, loopbackAllowed);
        if (settings.state() == State.BAD_URL) {
            warnings.add("adresse refusée : ce n'est pas l'adresse d'un webhook Discord (https, discord.com, chemin de webhook)");
        }
        return new Parsed(settings, warnings, true);
    }

    /** Un booléen JSON, pas un texte qui y ressemble. */
    private static boolean bool(JsonElement element) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()) {
            return element.getAsBoolean();
        }
        throw new IllegalStateException("pas un booléen");
    }

    /** Un texte JSON, pas un nombre ni un objet. */
    private static String text(JsonElement element) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            return element.getAsString();
        }
        throw new IllegalStateException("pas un texte");
    }

    public State state() {
        if (!active) {
            return State.DISABLED;
        }
        if (url.isEmpty()) {
            return State.NO_URL;
        }
        return uri().isPresent() ? State.ON : State.BAD_URL;
    }

    public boolean sendable() {
        return state() == State.ON;
    }

    public boolean active() {
        return active;
    }

    public Optional<String> roleId() {
        return roleId;
    }

    public Set<Event> events() {
        return events.isEmpty() ? EnumSet.noneOf(Event.class) : EnumSet.copyOf(events);
    }

    /** Ce genre d'alerte part-il ? Le rappel groupé prolonge les deux alertes de manque : l'une des deux suffit. */
    public boolean sends(DiscordPayload.Kind kind) {
        return switch (kind) {
            case REFUSED -> events.contains(Event.RACHAT_REFUSE);
            case ABOVE -> events.contains(Event.JETONS_AU_DESSUS_DU_COFFRE);
            case REMINDER -> events.contains(Event.RACHAT_REFUSE) || events.contains(Event.JETONS_AU_DESSUS_DU_COFFRE);
            case RECOVERED -> events.contains(Event.TRESORERIE_RETABLIE);
            case TEST -> true;
        };
    }

    /** L'adresse vérifiée. À ne jamais écrire dans un journal ni un message. */
    public Optional<URI> uri() {
        if (url.isEmpty()) {
            return Optional.empty();
        }
        try {
            URI uri = new URI(url);
            if (uri.getRawUserInfo() != null || uri.getRawFragment() != null || uri.getHost() == null) {
                return Optional.empty();
            }
            String path = uri.getRawPath() == null ? "" : uri.getRawPath();
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            boolean discord = "https".equalsIgnoreCase(uri.getScheme()) && HOSTS.contains(host)
                    && path.startsWith(PATH_PREFIX) && path.length() > PATH_PREFIX.length();
            boolean loopback = loopbackAllowed && "http".equalsIgnoreCase(uri.getScheme())
                    && ("127.0.0.1".equals(host) || "localhost".equals(host)) && path.startsWith(PATH_PREFIX);
            return discord || loopback ? Optional.of(uri) : Optional.empty();
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
    }

    /** Sans l'adresse, jamais. */
    @Override
    public String toString() {
        return "DiscordSettings[état=" + state() + ", adresse=" + (url.isEmpty() ? "vide" : "masquée") + ", mention="
                + roleId.isPresent() + ", évènements=" + events + "]";
    }
}
