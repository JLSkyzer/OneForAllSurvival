package dev.oneforallsurvival.smoking.hookah;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Les modèles Blender des chichas (art/chicha/outils/construire_chicha.py) : emprise, faces, teintes et fichiers cités. */
class HookahModelsTest {

    private static final String ASSETS = "/assets/oneforallsurvival/";

    private static String lire(String chemin) throws IOException {
        try (InputStream in = HookahModelsTest.class.getResourceAsStream(ASSETS + chemin)) {
            assertNotNull(in, chemin);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void verifier(String nom, int tuyaux, double hauteur) throws IOException {
        String obj = lire("models/block/hookah/" + nom + ".obj");
        Set<String> objets = new HashSet<>();
        for (String ligne : obj.split("\r?\n")) {
            if (ligne.startsWith("o ")) {
                objets.add(ligne.substring(2).trim());
            } else if (ligne.startsWith("f ")) {
                // Le chargeur OBJ de Forge ne lit que quatre sommets par face.
                int sommets = ligne.substring(2).trim().split(" ").length;
                assertTrue(sommets == 3 || sommets == 4, nom + " : face à " + sommets + " sommets");
            } else if (ligne.startsWith("v ")) {
                String[] p = ligne.split(" ");
                double x = Double.parseDouble(p[1]);
                double y = Double.parseDouble(p[2]);
                double z = Double.parseDouble(p[3]);
                assertTrue(x >= 0 && x <= 1 && z >= 0 && z <= 1, nom + " : hors du bloc " + ligne);
                assertTrue(y >= -1.0e-4 && y <= hauteur, nom + " : hauteur " + y);
            }
        }
        for (int i = 0; i < tuyaux; i++) {
            assertTrue(objets.contains("tuyau_" + i) && objets.contains("prise_" + i), nom + " : tuyau " + i);
        }
        String mtl = lire("models/block/hookah/" + nom + ".mtl");
        assertTrue(mtl.contains("forge_TintIndex 0") && mtl.contains("forge_TintIndex 1")
                && mtl.contains("forge_TintIndex 2"), nom + " : teintes");
        // Une matière sans indice serait teintée comme le verre : forge:obj prend 0 par défaut.
        assertEquals(mtl.split("newmtl ", -1).length, mtl.split("forge_TintIndex ", -1).length, nom);

        JsonObject etat = JsonParser.parseString(lire("blockstates/" + nom + ".json")).getAsJsonObject();
        int parties = 0;
        for (JsonElement partie : etat.getAsJsonArray("multipart")) {
            String modele = partie.getAsJsonObject().getAsJsonObject("apply").get("model").getAsString();
            JsonObject json = JsonParser.parseString(
                    lire("models/" + modele.substring("oneforallsurvival:".length()) + ".json")).getAsJsonObject();
            assertEquals("forge:obj", json.get("loader").getAsString());
            for (String cache : json.getAsJsonObject("visibility").keySet()) {
                assertTrue(objets.contains(cache), modele + " : objet inconnu " + cache);
            }
            parties++;
        }
        // Par orientation : le corps, la braise et un tuyau au repos par prise.
        assertEquals(4 * (2 + tuyaux), parties, nom);
        assertNotNull(HookahModelsTest.class.getResource(ASSETS + "textures/block/hookah.png"));
    }

    @Test
    void lesTroisModelesTiennentDansLeurEmprise() throws IOException {
        verifier("hookah", 1, 1.0);
        verifier("double_hookah", 2, 1.0);
        verifier("grand_hookah", 4, 1.5);
    }
}
