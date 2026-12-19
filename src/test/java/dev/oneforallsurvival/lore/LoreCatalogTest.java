package dev.oneforallsurvival.lore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Catalogue des documents de lore (manifeste {@code html/lore/documents.json}, importe par {@code tools/import_lore.py}). */
class LoreCatalogTest {

    private static final String RACINE = "/assets/oneforallsurvival/html/";

    private static LoreCatalog catalogue() {
        return LoreCatalog.get();
    }

    @Test
    void vingtDeuxDocuments() {
        assertEquals(22, catalogue().all().size());
    }

    @Test
    void identifiantsUniques() {
        Set<String> vus = new HashSet<>();
        for (LoreDocument d : catalogue().all()) {
            assertTrue(vus.add(d.id()), "identifiant en double : " + d.id());
        }
    }

    @Test
    void chaqueFichierExiste() throws IOException {
        for (LoreDocument d : catalogue().all()) {
            try (InputStream in = LoreCatalogTest.class.getResourceAsStream(RACINE + d.path())) {
                assertNotNull(in, "fichier absent : " + d.path());
                String debut = new String(in.readNBytes(32), StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
                assertTrue(debut.startsWith("<!doctype html"), "ne commence pas par <!doctype html : " + d.path());
            }
        }
    }

    @Test
    void cheminsEnMinuscules() {
        for (LoreDocument d : catalogue().all()) {
            assertEquals(d.path().toLowerCase(Locale.ROOT), d.path());
        }
    }

    @Test
    void documentsRetiresAbsents() {
        for (LoreDocument d : catalogue().all()) {
            for (String prefixe : List.of("ARR-", "ARV-", "EXO-", "NC-", "OMEGA-")) {
                assertTrue(!d.id().startsWith(prefixe), "document retire present : " + d.id());
            }
        }
    }

    @Test
    void indexAbsent() {
        for (LoreDocument d : catalogue().all()) {
            assertTrue(!d.path().endsWith("index.html"), d.path());
        }
    }

    @Test
    void titreDechappe() {
        String titre = catalogue().find("MAT-002").orElseThrow().title();
        assertTrue(titre.contains("Rapport d'observation n\u00b001"), titre);
    }

    @Test
    void com002Present() {
        LoreDocument d = catalogue().find("COM-002").orElseThrow();
        assertEquals("lore/enregistrements/com-002.html", d.path());
        assertEquals("mod://oneforallsurvival/lore/enregistrements/com-002.html", d.url());
    }

    @Test
    void formesParDefaut() {
        assertEquals(LoreShape.NOTEBOOK, catalogue().find("MAT-001").orElseThrow().shape());
        assertEquals(LoreShape.FOLDER, catalogue().find("MAT-004").orElseThrow().shape());
        for (String id : List.of("AUD-001", "COM-003")) {
            LoreDocument d = catalogue().find(id).orElseThrow();
            assertEquals(LoreShape.CASSETTE, d.shape());
            assertEquals(LoreFileKind.AUDIO, d.kind());
        }
        assertEquals(LoreFileKind.HTML, catalogue().find("MAT-001").orElseThrow().kind());
    }

    @Test
    void idInconnu() {
        assertTrue(catalogue().find("XX-000").isEmpty());
    }

    @Test
    void lesFormesDefilentEnRond() {
        LoreShape forme = LoreShape.SHEET;
        Set<LoreShape> vues = new HashSet<>();
        for (int i = 0; i < LoreShape.values().length; i++) {
            vues.add(forme);
            forme = forme.next();
        }
        assertEquals(LoreShape.values().length, vues.size());
        assertEquals(LoreShape.SHEET, forme);
    }
}
