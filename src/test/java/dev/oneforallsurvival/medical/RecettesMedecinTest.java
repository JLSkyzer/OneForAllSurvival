package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Les équipements du médecin coûtent moins cher (Killian, 21/12/2026) : surcharges de la paillasse
 * ({@code bench_overrides}) pour les objets d'Hospitals, de Medical Remedies et de First Aid, recettes du mod pour le
 * reste. Lues dans les fichiers livrés ; la prise en compte par l'établi est essayée en GameTest.
 */
class RecettesMedecinTest {

    private static final Path DATA = Path.of("src/main/resources/data/oneforallsurvival");
    /** Ce qui n'est ni du début de partie ni sans araignée : plus dans une recette du médecin. */
    private static final Set<String> TROP_RARE = Set.of("minecraft:string", "minecraft:quartz", "minecraft:golden_apple",
            "minecraft:glowstone", "minecraft:gold_ingot", "minecraft:lapis_lazuli", "create:fluid_pipe",
            "hospitals:block_of_stainless_steel");

    private static JsonObject lire(Path fichier) throws Exception {
        return JsonParser.parseString(Files.readString(fichier, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static List<String> ingredients(JsonObject json) {
        List<String> out = new ArrayList<>();
        for (JsonElement e : json.getAsJsonArray("ingredients")) {
            JsonObject o = e.getAsJsonObject();
            out.add(o.has("item") ? o.get("item").getAsString() : "#" + o.get("tag").getAsString());
        }
        return out;
    }

    /** Résultat -> plafond d'ingrédients de la surcharge (la moitié, ou presque, de l'ancien total). */
    private static final Map<String, Integer> PLAFONDS = Map.of(
            "hospitals:forceps", 2, "hospitals:retractor", 3, "hospitals:surgicalscissors", 3,
            "hospitals:scalpel", 2, "hospitals:stethoscope", 3, "hospitals:hospital_bed", 5,
            "hospitals:operating_table", 4, "hospitals:centrifuge", 6, "hospitals:iv_stand", 4,
            "hospitals:empty_syringe", 2);

    @Test
    void chaqueSurchargeCiteSonObjetEtUneListeNonVide() throws Exception {
        int fichiers = 0;
        try (Stream<Path> s = Files.list(DATA.resolve("bench_overrides"))) {
            for (Path p : s.toList()) {
                JsonObject json = lire(p);
                if (!json.has("ingredients")) {
                    continue; // les sept objets retirés (hidden)
                }
                fichiers++;
                String resultat = json.get("result").getAsString();
                assertEquals(resultat.replace(':', '_') + ".json", p.getFileName().toString(), "nom du fichier");
                assertFalse(ingredients(json).isEmpty(), resultat);
                assertTrue(ingredients(json).size() <= 7, resultat + " : sept ingrédients au plus");
                for (String ing : ingredients(json)) {
                    assertFalse(TROP_RARE.contains(ing), resultat + " : " + ing + " n'est plus demandé");
                }
            }
        }
        assertTrue(fichiers >= 35, "les équipements du médecin sont surchargés : " + fichiers);
    }

    @Test
    void lesInstrumentsEtLesLitsCoutentMoitieMoinsOuPresque() throws Exception {
        for (Map.Entry<String, Integer> e : PLAFONDS.entrySet()) {
            JsonObject json = lire(DATA.resolve("bench_overrides/" + e.getKey().replace(':', '_') + ".json"));
            assertTrue(ingredients(json).size() <= e.getValue(), e.getKey() + " : " + ingredients(json));
        }
    }

    @Test
    void lesRecettesDuMod() throws Exception {
        assertEquals(3, ingredients(lire(DATA.resolve("recipes/autoclave.json"))).size(), "autoclave");
        assertEquals(3, ingredients(lire(DATA.resolve("recipes/defibrillator.json"))).size(), "défibrillateur");
        assertEquals(3, ingredients(lire(DATA.resolve("recipes/medical_cabinet.json"))).size(), "coffret");
        assertEquals(2, ingredients(lire(DATA.resolve("recipes/iv_kit.json"))).size(), "kit de perfusion");
        assertEquals(2, ingredients(lire(DATA.resolve("recipes/medical_cast.json"))).size(), "plâtre");
        assertEquals(2, ingredients(lire(DATA.resolve("recipes/activated_charcoal.json"))).size(), "charbon actif");
        for (String nom : List.of("autoclave", "defibrillator", "medical_cabinet", "iv_kit", "medical_cast",
                "activated_charcoal", "doctor_bench", "saliva_test", "empty_pill_flask")) {
            String texte = Files.readString(DATA.resolve("recipes/" + nom + ".json"), StandardCharsets.UTF_8);
            for (String rare : TROP_RARE) {
                assertFalse(texte.contains("\"" + rare + "\""), nom + " : " + rare);
            }
        }
        JsonObject bench = lire(DATA.resolve("recipes/doctor_bench.json"));
        int cases = 0;
        for (JsonElement ligne : bench.getAsJsonArray("pattern")) {
            cases += ligne.getAsString().replace(" ", "").length();
        }
        assertEquals(5, cases, "paillasse : 5 matières (deux vitres, deux barreaux, un seau d'eau)");
        assertFalse(bench.getAsJsonObject("key").has("Q"), "plus de quartz");
    }
}
