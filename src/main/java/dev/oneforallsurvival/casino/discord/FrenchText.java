package dev.oneforallsurvival.casino.discord;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.LiteralContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.slf4j.Logger;

/**
 * Rend en français un texte du jeu (clé de traduction et arguments) sur le serveur, qui ne parle pas la langue des joueurs :
 * le salon Discord de l'équipe lit le même texte que le joueur d'une partie en français. Les clés viennent de
 * {@code fr_fr.json} du mod ; une clé inconnue retombe sur le rendu du serveur.
 */
public final class FrenchText {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String RESOURCE = "/assets/oneforallsurvival/lang/fr_fr.json";
    /** Les mêmes marques que le jeu : {@code %s}, {@code %1$s}, {@code %%}. */
    private static final Pattern MARK = Pattern.compile("%(?:(\\d+)\\$)?([\\d.]*[a-zA-Z%])");

    private static volatile Map<String, String> table;

    private FrenchText() {}

    /** Les textes français du mod, lus une fois (dans le fil d'envoi, jamais dans le fil du serveur). */
    public static Map<String, String> table() {
        Map<String, String> loaded = table;
        if (loaded == null) {
            Map<String, String> built = new HashMap<>();
            try (InputStream in = FrenchText.class.getResourceAsStream(RESOURCE)) {
                if (in != null) {
                    JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                    root.entrySet().forEach(e -> built.put(e.getKey(), e.getValue().getAsString()));
                }
            } catch (IOException | RuntimeException e) {
                LOGGER.warn("Casino : les textes français de l'alerte Discord sont illisibles ({})", e.getClass().getSimpleName());
            }
            table = built;
            loaded = built;
        }
        return loaded;
    }

    /** Le texte en français, d'après {@code fr_fr.json}. */
    public static String render(Component component) {
        return render(component, table()::get);
    }

    /** Le texte, d'après cette table de recherche (clé vers motif, {@code null} si inconnue). */
    public static String render(Component component, Function<String, String> lookup) {
        StringBuilder out = new StringBuilder();
        append(out, component, lookup);
        return out.toString();
    }

    private static void append(StringBuilder out, Component component, Function<String, String> lookup) {
        ComponentContents contents = component.getContents();
        if (contents instanceof LiteralContents literal) {
            out.append(literal.text());
        } else if (contents instanceof TranslatableContents translatable) {
            String pattern = lookup.apply(translatable.getKey());
            if (pattern == null) {
                out.append(MutableComponent.create(contents).getString());
            } else {
                Object[] raw = translatable.getArgs();
                String[] args = new String[raw.length];
                for (int i = 0; i < raw.length; i++) {
                    args[i] = raw[i] instanceof Component c ? render(c, lookup) : String.valueOf(raw[i]);
                }
                out.append(format(pattern, args));
            }
        } else {
            out.append(MutableComponent.create(contents).getString());
        }
        for (Component sibling : component.getSiblings()) {
            append(out, sibling, lookup);
        }
    }

    /** Remplit {@code %s}, {@code %n$s} et {@code %%} comme le jeu ; un argument manquant reste tel quel. */
    public static String format(String pattern, String... args) {
        Matcher matcher = MARK.matcher(pattern);
        StringBuilder out = new StringBuilder();
        int next = 0;
        int last = 0;
        while (matcher.find()) {
            out.append(pattern, last, matcher.start());
            last = matcher.end();
            String spec = matcher.group(2);
            if (spec.equals("%")) {
                out.append('%');
                continue;
            }
            int index = matcher.group(1) != null ? Integer.parseInt(matcher.group(1)) - 1 : next++;
            out.append(index >= 0 && index < args.length ? args[index] : matcher.group());
        }
        out.append(pattern, last, pattern.length());
        return out.toString();
    }
}
