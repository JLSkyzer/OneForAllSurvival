package dev.oneforallsurvival.lore;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Un bloc et un objet par document, chacun avec ses fichiers de modèle, de texture et de langue (sortie de gen_models_lore.py). */
class LoreModelsTest {

    private static final String RACINE = "/assets/oneforallsurvival/";

    private static JsonObject json(String chemin) throws IOException {
        try (InputStream in = LoreModelsTest.class.getResourceAsStream(RACINE + chemin)) {
            assertNotNull(in, "fichier absent : " + chemin);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void chaqueDocumentADesFichiersEtUneTexturePropres() throws IOException {
        Set<String> textures = new HashSet<>();
        for (LoreDocument d : LoreCatalog.get().all()) {
            String nom = d.registryName();
            JsonObject bloc = json("models/block/" + nom + ".json");
            JsonObject objet = json("models/item/" + nom + ".json");
            JsonObject etats = json("blockstates/" + nom + ".json");
            assertEquals(4, etats.getAsJsonObject("variants").size(), nom + " : quatre orientations");
            String texture = bloc.getAsJsonObject("textures").get("t").getAsString();
            assertEquals("oneforallsurvival:block/" + nom, texture);
            assertTrue(textures.add(texture), "texture partagée entre deux documents : " + texture);
            assertEquals(texture, objet.getAsJsonObject("textures").get("t").getAsString());
            try (InputStream png = LoreModelsTest.class.getResourceAsStream(RACINE + "textures/block/" + nom + ".png")) {
                assertNotNull(png, "texture absente : " + nom);
            }
            JsonArray elements = bloc.getAsJsonArray("elements");
            assertTrue(elements.size() >= 3, nom + " : un modèle à plusieurs éléments, pas un cube plat");
            assertTrue(objet.has("display") && objet.getAsJsonObject("display").has("gui")
                    && objet.getAsJsonObject("display").has("firstperson_righthand")
                    && objet.getAsJsonObject("display").has("fixed") && objet.getAsJsonObject("display").has("ground"),
                    nom + " : transformations d'affichage");
        }
    }

    @Test
    void lesModelesDeFamillesDifferentes() throws IOException {
        Set<String> familles = new HashSet<>();
        for (LoreDocument d : LoreCatalog.get().all()) {
            familles.add(LoreModels.of(d.id()).family());
        }
        assertTrue(familles.containsAll(Set.of("carnet", "chemise", "cassette", "dossier_cachete")), familles.toString());
        assertEquals(LoreModels.of("MAT-001").family(), "carnet");
        assertEquals(LoreModels.of("AUD-001").family(), "cassette");
        assertEquals(LoreModels.of("COM-001").family(), "dossier_cachete");
    }

    @Test
    void hauteursEtEmprisesCoherentes() {
        for (LoreDocument d : LoreCatalog.get().all()) {
            LoreModels.Info i = LoreModels.get().get(d.id());
            assertNotNull(i, "document sans emprise : " + d.id());
            assertTrue(i.height() >= 1 && i.height() <= 4, d.id() + " hauteur " + i.height());
            assertTrue(i.x0() >= 0 && i.z0() >= 0 && i.x1() <= 16 && i.z1() <= 16 && i.x0() < i.x1() && i.z0() < i.z1(),
                    d.id() + " emprise hors du bloc");
        }
    }

    @Test
    void emprisePivoteCommeLeBlockstate() {
        LoreModels.Info i = new LoreModels.Info("x", 2, 3.0, 1.0, 13.0, 15.0); // 10 de large (x), 14 de long (z)
        assertArrayEquals(new double[] {3, 1, 13, 15}, i.box(0));
        assertArrayEquals(new double[] {1, 3, 15, 13}, i.box(1)); // est : 14 de large, 10 de long
        assertArrayEquals(new double[] {3, 1, 13, 15}, i.box(2));
        assertArrayEquals(new double[] {1, 3, 15, 13}, i.box(3));
        // un modèle décalé vers l'avant (nord) passe devant à l'est
        LoreModels.Info d = new LoreModels.Info("x", 1, 2.0, 2.0, 6.0, 5.0);
        assertArrayEquals(new double[] {11, 2, 14, 6}, d.box(1));
        assertArrayEquals(new double[] {10, 11, 14, 14}, d.box(2));
        assertArrayEquals(new double[] {2, 10, 5, 14}, d.box(3));
        assertArrayEquals(d.box(0), d.box(4));
    }

    @Test
    void nomsDeRegistre() {
        assertEquals("lore_mat_001", LoreCatalog.get().find("MAT-001").orElseThrow().registryName());
        assertEquals("lore_com_004", LoreCatalog.get().find("COM-004").orElseThrow().registryName());
        Set<String> vus = new HashSet<>();
        for (LoreDocument d : LoreCatalog.get().all()) {
            assertTrue(vus.add(d.registryName()), "nom en double : " + d.registryName());
        }
    }

    @Test
    void langueFrancaisePuisReplisAnglais() throws IOException {
        JsonObject fr = json("lang/fr_fr.json");
        JsonObject en = json("lang/en_us.json");
        for (LoreDocument d : LoreCatalog.get().all()) {
            String cle = "block.oneforallsurvival." + d.registryName();
            assertEquals(d.title(), fr.get(cle).getAsString(), cle);
            assertTrue(en.has(cle), "repli anglais absent : " + cle);
            assertTrue(fr.get(cle).getAsString().startsWith(d.id() + " \u2014 "), cle);
        }
        for (String cle : new String[] {"tooltip.oneforallsurvival.lore.read", "tooltip.oneforallsurvival.lore.place",
                "message.oneforallsurvival.lore.fallback", "message.oneforallsurvival.lore.unknown_document",
                "itemGroup.oneforallsurvival.lore"}) {
            assertTrue(fr.has(cle) && en.has(cle), cle);
        }
        assertTrue(!fr.has("block.oneforallsurvival.lore_document"), "ancien bloc unique à retirer");
    }
}
