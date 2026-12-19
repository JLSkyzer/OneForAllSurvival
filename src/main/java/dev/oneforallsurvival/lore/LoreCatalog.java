package dev.oneforallsurvival.lore;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Le catalogue des documents de lore : le manifeste {@code html/lore/documents.json}, écrit par
 * {@code tools/import_lore.py}, dans l'ordre. Chargé une fois depuis le classpath ({@link #get()}). Un identifiant
 * inconnu (document retiré dans une version suivante) donne un vide, jamais une erreur.
 */
public final class LoreCatalog {

    static final String MANIFEST = "/assets/oneforallsurvival/html/lore/documents.json";

    private static LoreCatalog instance;

    private final List<LoreDocument> documents;
    private final Map<String, LoreDocument> parId;

    private LoreCatalog(List<LoreDocument> documents) {
        this.documents = List.copyOf(documents);
        Map<String, LoreDocument> index = new LinkedHashMap<>();
        for (LoreDocument d : documents) {
            if (index.put(d.id(), d) != null) {
                throw new IllegalArgumentException("identifiant en double dans le manifeste : " + d.id());
            }
        }
        this.parId = index;
    }

    /** Lit un manifeste JSON (tableau d'objets {@code id}, {@code title}, {@code category}, {@code path}, {@code shape}, {@code kind}). */
    public static LoreCatalog load(InputStream json) {
        try (InputStreamReader reader = new InputStreamReader(json, StandardCharsets.UTF_8)) {
            JsonArray tableau = JsonParser.parseReader(reader).getAsJsonArray();
            List<LoreDocument> lus = new ArrayList<>();
            for (JsonElement element : tableau) {
                JsonObject o = element.getAsJsonObject();
                lus.add(new LoreDocument(o.get("id").getAsString(), o.get("title").getAsString(),
                        o.get("category").getAsString(), o.get("path").getAsString(),
                        LoreShape.valueOf(o.get("shape").getAsString()),
                        LoreFileKind.valueOf(o.get("kind").getAsString())));
            }
            return new LoreCatalog(lus);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Le catalogue du mod, chargé une fois depuis le classpath. */
    public static synchronized LoreCatalog get() {
        if (instance == null) {
            try (InputStream in = LoreCatalog.class.getResourceAsStream(MANIFEST)) {
                if (in == null) {
                    throw new IllegalStateException("manifeste de lore absent : " + MANIFEST);
                }
                instance = load(in);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return instance;
    }

    public Optional<LoreDocument> find(String id) {
        return Optional.ofNullable(id == null ? null : parId.get(id));
    }

    /** Tous les documents, dans l'ordre du manifeste. */
    public List<LoreDocument> all() {
        return documents;
    }
}
