package dev.oneforallsurvival.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * Les modèles OBJ des tables et de la machine (tools/casino/*_blender.py) : ils gardent l'emprise des blocs posés, leur poids en
 * faces reste petit, et chaque matière trouve sa texture.
 */
class CasinoModelsTest {

    private static final String ASSETS = "/assets/oneforallsurvival/";

    private static String lire(String chemin) throws IOException {
        try (InputStream in = CasinoModelsTest.class.getResourceAsStream(ASSETS + chemin)) {
            assertNotNull(in, chemin);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** Vérifie les bornes (en blocs) du modèle d'un bloc et rend son nombre de faces. */
    private static int verifier(String nom, double xMin, double xMax, double yMax) throws IOException {
        JsonObject json = JsonParser.parseString(lire("models/block/" + nom + ".json")).getAsJsonObject();
        String obj = lire("models/block/casino/" + nom + ".obj");
        String mtl = lire("models/block/casino/" + nom + ".mtl");
        JsonObject textures = json.getAsJsonObject("textures");
        for (String ligne : mtl.split("\n")) {
            if (ligne.startsWith("map_Kd #")) {
                String cle = ligne.substring("map_Kd #".length()).trim();
                assertTrue(textures.has(cle), nom + " : texture " + cle);
                String texture = textures.get(cle).getAsString().replace("oneforallsurvival:", "");
                assertNotNull(CasinoModelsTest.class.getResource(ASSETS + "textures/" + texture + ".png"), texture);
            }
        }
        int faces = 0;
        for (String ligne : obj.split("\n")) {
            if (ligne.startsWith("f ")) {
                // Le chargeur OBJ de Forge ne lit que quatre sommets : le reste d'un plus grand polygone disparaîtrait.
                int sommets = ligne.substring(2).trim().split(" ").length;
                assertTrue(sommets == 3 || sommets == 4, nom + " : face à " + sommets + " sommets");
                faces++;
            } else if (ligne.startsWith("v ")) {
                String[] p = ligne.split(" ");
                double x = Double.parseDouble(p[1]);
                double y = Double.parseDouble(p[2]);
                double z = Double.parseDouble(p[3]);
                assertTrue(x >= xMin && x <= xMax, nom + " : x " + x);
                assertTrue(y >= 0D && y <= yMax, nom + " : y " + y);
                assertTrue(z >= -0.01D && z <= 1.01D, nom + " : z " + z);
            }
        }
        assertTrue(faces > 100 && faces < 1000, nom + " : " + faces + " faces");
        return faces;
    }

    @Test
    void lesTablesGardentLeurEmpriseDeDeuxBlocs() throws IOException {
        // Deux blocs de large, le décor posé sur le feutre ne monte que de quelques pixels au-dessus de la boîte (14).
        verifier("blackjack_table", -0.01D, 2.01D, 17D / 16D);
        verifier("dice_table", -0.01D, 2.01D, 17.2D / 16D);
    }

    @Test
    void laMachineTientSurDeuxBlocsDeHaut() throws IOException {
        // Seul le levier dépasse sur le côté, comme celui du gabarit d'avant (de l'autre côté).
        verifier("slot_machine", -2.2D / 16D, 1.01D, 2.001D);
    }

    @Test
    void leFeutreResteALaHauteurOuSePosentCartesEtJetons() throws IOException {
        for (String nom : new String[] {"blackjack_table", "dice_table"}) {
            String obj = lire("models/block/casino/" + nom + ".obj");
            String[] lignes = obj.split("\n");
            java.util.List<Double> hauteurs = new java.util.ArrayList<>();
            boolean feutre = false;
            double aire = 0D;
            java.util.List<double[]> points = new java.util.ArrayList<>();
            for (String ligne : lignes) {
                if (ligne.startsWith("v ")) {
                    String[] v = ligne.split(" ");
                    hauteurs.add(Double.parseDouble(v[2]));
                    points.add(new double[] {Double.parseDouble(v[1]), Double.parseDouble(v[3])});
                } else if (ligne.startsWith("usemtl ")) {
                    feutre = ligne.contains("feutre");
                } else if (feutre && ligne.startsWith("f ")) {
                    String[] coins = ligne.substring(2).trim().split(" ");
                    double double_aire = 0D;
                    for (int i = 0; i < coins.length; i++) {
                        int rang = Integer.parseInt(coins[i].split("/")[0]) - 1;
                        assertEquals(14D / 16D, hauteurs.get(rang), 1.0e-4, nom);
                        double[] a = points.get(rang);
                        double[] b = points.get(Integer.parseInt(coins[(i + 1) % coins.length].split("/")[0]) - 1);
                        double_aire += a[0] * b[1] - b[0] * a[1];
                    }
                    aire += Math.abs(double_aire) / 2D;
                }
            }
            // Le feutre couvre toute la table (2 x 1 blocs, coins coupés).
            assertTrue(aire > 1.9D && aire <= 2.0D, nom + " : feutre de " + aire + " bloc carré");
        }
    }
}
