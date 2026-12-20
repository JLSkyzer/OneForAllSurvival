package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Les recettes des premiers secours ouverts à tous (demande de Killian du 19/12/2026) : peu chères, sans forme, et
 * jamais de ficelle ni d'ingrédient de mob rare. Lues dans les fichiers livrés ; le chargement par le jeu (surcharge
 * des recettes des autres mods) est essayé en GameTest.
 */
class PremiersSecoursRecettesTest {

    private static final Path DATA = Path.of("src/main/resources/data");

    /** Fichier de recette (relatif à data/) -> quantité rendue. */
    private static final Map<String, Integer> OUVERTES_A_TOUS = Map.of(
            "oneforallsurvival/recipes/makeshift_bandage.json", 3,
            "firstaid/recipes/bandage.json", 2,
            "firstaid/recipes/plaster.json", 2,
            "marbledsfirstaid/recipes/cloth.json", 2,
            "marbledsfirstaid/recipes/bandaid.json", 3,
            "marbledsfirstaid/recipes/bandages.json", 2,
            "marbledsfirstaid/recipes/splint.json", 2,
            "hospitals/recipes/tqr.json", 4);

    /** Les seuls tags permis : bois, laine et feuillage ne contiennent ni ficelle ni drop de mob rare. */
    private static final Set<String> TAGS_PERMIS = Set.of("minecraft:wool", "minecraft:leaves", "minecraft:planks");

    private static JsonObject lire(String fichier) throws Exception {
        return JsonParser.parseString(Files.readString(DATA.resolve(fichier), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static List<JsonObject> ingredients(JsonObject recette) {
        List<JsonObject> out = new ArrayList<>();
        JsonArray liste = recette.getAsJsonArray("ingredients");
        for (JsonElement e : liste) {
            out.add(e.getAsJsonObject());
        }
        return out;
    }

    @Test
    void aucuneRecetteOuverteATousNExigeDeFicelle() throws Exception {
        for (String fichier : OUVERTES_A_TOUS.keySet()) {
            for (JsonObject ing : ingredients(lire(fichier))) {
                assertFalse("minecraft:string".equals(ing.has("item") ? ing.get("item").getAsString() : ""),
                        fichier + " : plus de ficelle (il n'y a pas toujours d'araignée)");
                if (ing.has("tag")) {
                    assertTrue(TAGS_PERMIS.contains(ing.get("tag").getAsString()),
                            fichier + " : tag " + ing.get("tag") + " non vérifié sans ficelle");
                }
            }
        }
        for (JsonObject ing : ingredients(lire("oneforallsurvival/recipes/medical_cast.json"))) {
            assertFalse(ing.has("item") && ing.get("item").getAsString().equals("minecraft:string"), "plâtre sans ficelle");
        }
    }

    @Test
    void lesRecettesSontSansFormeEtRendentLaQuantiteVoulue() throws Exception {
        for (Map.Entry<String, Integer> e : OUVERTES_A_TOUS.entrySet()) {
            JsonObject recette = lire(e.getKey());
            assertEquals("minecraft:crafting_shapeless", recette.get("type").getAsString(), e.getKey());
            assertEquals(e.getValue(), recette.getAsJsonObject("result").get("count").getAsInt(), e.getKey());
            assertTrue(ingredients(recette).size() <= 3, e.getKey() + " : trois ingrédients au plus");
        }
    }

    @Test
    void leBandageDeFortuneEstLaineEtPapierPourTrois() throws Exception {
        JsonObject r = lire("oneforallsurvival/recipes/makeshift_bandage.json");
        List<JsonObject> ing = ingredients(r);
        assertEquals(2, ing.size());
        assertEquals("minecraft:wool", ing.get(0).get("tag").getAsString());
        assertEquals("minecraft:paper", ing.get(1).get("item").getAsString());
        assertEquals("oneforallsurvival:makeshift_bandage", r.getAsJsonObject("result").get("item").getAsString());
    }

    @Test
    void lePlatreCouteMoinsQueLAncien() throws Exception {
        JsonObject r = lire("oneforallsurvival/recipes/medical_cast.json");
        assertEquals(2, ingredients(r).size(), "1 poudre d'os + 1 bandage de fortune (21/12/2026 : moitié moins)");
        assertEquals("oneforallsurvival:medical_cast", r.getAsJsonObject("result").get("item").getAsString());
    }

    @Test
    void lesRecettesDesAutresModsNeSChargentQueAvecLeurMod() throws Exception {
        for (String fichier : List.of("marbledsfirstaid/recipes/cloth.json", "marbledsfirstaid/recipes/bandaid.json",
                "marbledsfirstaid/recipes/bandages.json", "marbledsfirstaid/recipes/splint.json")) {
            assertEquals("marbledsfirstaid", lire(fichier).getAsJsonArray("conditions").get(0).getAsJsonObject()
                    .get("modid").getAsString(), fichier);
        }
        assertEquals("hospitals", lire("hospitals/recipes/tqr.json").getAsJsonArray("conditions").get(0)
                .getAsJsonObject().get("modid").getAsString());
    }

    @Test
    void lesObjetsOuvertsATousSeFabriquentALaTableEtPasSeulementALaPaillasse() throws Exception {
        String tag = Files.readString(DATA.resolve("oneforallsurvival/tags/items/table_only.json"), StandardCharsets.UTF_8);
        for (String objet : List.of("oneforallsurvival:makeshift_bandage", "firstaid:bandage", "firstaid:plaster",
                "marbledsfirstaid:cloth", "marbledsfirstaid:bandaid", "marbledsfirstaid:bandages",
                "marbledsfirstaid:splint", "hospitals:tourniquet")) {
            assertTrue(tag.contains("\"" + objet + "\""), objet + " : doit rester sur la table, pas à la paillasse");
        }
    }
}
