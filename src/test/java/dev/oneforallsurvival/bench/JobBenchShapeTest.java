package dev.oneforallsurvival.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/**
 * La forme du bureau de police : ses boîtes écrites en clair pour les quatre orientations (devant au nord, à l'est,
 * au sud, à l'ouest), et le modèle dessiné qui tient dedans.
 */
class JobBenchShapeTest {

    /** Devant au nord : le panneau de liège est au sud (z = 16), contre le mur. */
    private static final String[] NORD = {
        "0 0 2 5 10 15", "13 0 2 15 10 4", "13 0 13 15 10 15", "5 3 14 13 10 15", "0 10 0 16 12 16",
        "0 12 15 11 16 16", "1 12 9 6.5 15.5 14", "9 12 3 13 12.75 6.5", "10 12.75 3.75 12 16 5.75",
        "12 12 10 15 12.75 13", "13 12.75 11.5 14 15 12.5", "11.5 14 8.5 14.5 16 12.5",
    };
    private static final String[] EST = {
        "1 0 0 14 10 5", "12 0 13 14 10 15", "1 0 13 3 10 15", "1 3 5 2 10 13", "0 10 0 16 12 16",
        "0 12 0 1 16 11", "2 12 1 7 15.5 6.5", "9.5 12 9 13 12.75 13", "10.25 12.75 10 12.25 16 12",
        "3 12 12 6 12.75 15", "3.5 12.75 13 4.5 15 14", "3.5 14 11.5 7.5 16 14.5",
    };
    private static final String[] SUD = {
        "11 0 1 16 10 14", "1 0 12 3 10 14", "1 0 1 3 10 3", "3 3 1 11 10 2", "0 10 0 16 12 16",
        "5 12 0 16 16 1", "9.5 12 2 15 15.5 7", "3 12 9.5 7 12.75 13", "4 12.75 10.25 6 16 12.25",
        "1 12 3 4 12.75 6", "2 12.75 3.5 3 15 4.5", "1.5 14 3.5 4.5 16 7.5",
    };
    private static final String[] OUEST = {
        "2 0 11 15 10 16", "2 0 1 4 10 3", "13 0 1 15 10 3", "14 3 3 15 10 11", "0 10 0 16 12 16",
        "15 12 5 16 16 16", "9 12 9.5 14 15.5 15", "3 12 3 6.5 12.75 7", "3.75 12.75 4 5.75 16 6",
        "10 12 1 13 12.75 4", "11.5 12.75 2 12.5 15 3", "8.5 14 1.5 12.5 16 4.5",
    };

    private static List<String> lire(Direction facing) {
        return JobBenchBoxes.of(BenchKind.POLICE, facing).stream().map(b -> {
            StringBuilder texte = new StringBuilder();
            for (double v : b) {
                String n = v == Math.rint(v) ? Long.toString((long) v) : Double.toString(v);
                texte.append(texte.length() == 0 ? "" : " ").append(n);
            }
            return texte.toString();
        }).sorted().toList();
    }

    private static List<String> trie(String[] boites) {
        return Arrays.stream(boites).sorted().toList();
    }

    @Test
    void lesQuatreOrientationsDuBureau() {
        assertEquals(trie(NORD), lire(Direction.NORTH), "nord");
        assertEquals(trie(EST), lire(Direction.EAST), "est");
        assertEquals(trie(SUD), lire(Direction.SOUTH), "sud");
        assertEquals(trie(OUEST), lire(Direction.WEST), "ouest");
    }

    @Test
    void leModeleDessineTientDansLaForme() throws IOException {
        for (String etat : List.of("stopped", "running", "no_power", "fault")) {
            JsonObject modele;
            String chemin = "/assets/oneforallsurvival/models/block/police_bench_" + etat + ".json";
            try (InputStream in = JobBenchShapeTest.class.getResourceAsStream(chemin)) {
                modele = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            }
            List<double[]> boites = JobBenchBoxes.of(BenchKind.POLICE, Direction.NORTH);
            List<String> dehors = new ArrayList<>();
            for (JsonElement e : modele.getAsJsonArray("elements")) {
                JsonObject element = e.getAsJsonObject();
                double[] de = trois(element.getAsJsonArray("from"));
                double[] a = trois(element.getAsJsonArray("to"));
                // Les feuilles posées à plat (moins d'un demi-seizième d'épaisseur ou presque) ne comptent pas.
                if (a[1] - de[1] <= 0.25) {
                    continue;
                }
                double[] centre = {(de[0] + a[0]) / 2, (de[1] + a[1]) / 2, (de[2] + a[2]) / 2};
                boolean dedans = boites.stream().anyMatch(b -> centre[0] >= b[0] && centre[0] <= b[3]
                        && centre[1] >= b[1] && centre[1] <= b[4] && centre[2] >= b[2] && centre[2] <= b[5]);
                if (!dedans) {
                    dehors.add(element.get("name").getAsString());
                }
            }
            assertTrue(dehors.isEmpty(), etat + " : hors de la forme : " + dehors);
        }
    }

    @Test
    void leModeleDeLAgriculteurTientDansSaForme() throws IOException {
        for (String etat : List.of("stopped", "running", "no_power", "fault")) {
            JsonObject modele;
            String chemin = "/assets/oneforallsurvival/models/block/farmer_bench_" + etat + ".json";
            try (InputStream in = JobBenchShapeTest.class.getResourceAsStream(chemin)) {
                modele = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            }
            List<double[]> boites = JobBenchBoxes.of(BenchKind.FARMER, Direction.NORTH);
            List<String> dehors = new ArrayList<>();
            for (JsonElement e : modele.getAsJsonArray("elements")) {
                JsonObject element = e.getAsJsonObject();
                double[] de = trois(element.getAsJsonArray("from"));
                double[] a = trois(element.getAsJsonArray("to"));
                if (a[1] - de[1] <= 0.25) {
                    continue;
                }
                double[] centre = {(de[0] + a[0]) / 2, (de[1] + a[1]) / 2, (de[2] + a[2]) / 2};
                boolean dedans = boites.stream().anyMatch(b -> centre[0] >= b[0] && centre[0] <= b[3]
                        && centre[1] >= b[1] && centre[1] <= b[4] && centre[2] >= b[2] && centre[2] <= b[5]);
                if (!dedans) {
                    dehors.add(element.get("name").getAsString());
                }
            }
            assertTrue(dehors.isEmpty(), etat + " : hors de la forme : " + dehors);
        }
    }

    private static double[] trois(JsonArray a) {
        return new double[] {a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()};
    }
}
