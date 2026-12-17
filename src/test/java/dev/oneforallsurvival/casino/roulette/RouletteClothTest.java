package dev.oneforallsurvival.casino.roulette;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Les jetons du monde se posent sur les cases peintes : mêmes cotes que la texture, et la bonne case. */
class RouletteClothTest {

    private static double cote(String python, String nom) {
        Matcher m = Pattern.compile("(?m)^" + nom + " = ([0-9.]+)").matcher(python);
        assertTrue(m.find(), "cote absente de roulette_layout.py : " + nom);
        return Double.parseDouble(m.group(1));
    }

    @Test
    void lesCotesSontCellesDeLaTexture() throws IOException {
        Path fichier = Path.of("tools/casino/roulette_layout.py");
        String py = Files.readString(fichier, StandardCharsets.UTF_8);
        assertEquals(cote(py, "LAYOUT_X"), RouletteCloth.LAYOUT_X);
        assertEquals(cote(py, "ZERO_W") / 16.0, RouletteCloth.ZERO_W);
        assertEquals(cote(py, "CELL_W") / 16.0, RouletteCloth.CELL_W);
        assertEquals(cote(py, "FAR_Z"), RouletteCloth.FAR_Z);
        assertEquals(cote(py, "CELL_D"), RouletteCloth.CELL_D);
        assertEquals(cote(py, "DOZEN_D"), RouletteCloth.DOZEN_D);
        assertEquals(cote(py, "SIMPLE_D"), RouletteCloth.SIMPLE_D);
    }

    @Test
    void lesMisesTombentSurLeurCase() {
        // La première case après le 0, rangée proche du joueur : le 1 ; au fond : le 3.
        double[] un = RouletteCloth.center(RouletteBet.straight(1).orElseThrow());
        double[] trois = RouletteCloth.center(RouletteBet.straight(3).orElseThrow());
        assertArrayEquals(new double[] {2.5 - 0.625, 16.5 + 1.75}, un, 1e-9);
        assertArrayEquals(new double[] {2.5 - 0.625, 16.5 + 2 * 3.5 + 1.75}, trois, 1e-9);
        // Le 36 est le dernier, à droite du joueur (x le plus petit) et au fond.
        double[] dernier = RouletteCloth.center(RouletteBet.straight(36).orElseThrow());
        assertArrayEquals(new double[] {2.5 - 11.5 * 1.25, trois[1]}, dernier, 1e-9);
        // La colonne 1 (1, 4, 7...) est la rangée proche, au bout de la grille.
        double[] colonne = RouletteCloth.center(RouletteBet.column(1).orElseThrow());
        assertArrayEquals(new double[] {2.5 - 12.5 * 1.25, un[1]}, colonne, 1e-9);
        // Une mise simple est sous les douzaines, plus près du joueur.
        double[] rouge = RouletteCloth.center(RouletteBet.simple(RouletteBet.Kind.RED).orElseThrow());
        assertTrue(rouge[1] < 16.5 - 4 && rouge[1] > 16.5 - 9, "rangée des mises simples : " + rouge[1]);
    }

    @Test
    void quatreJoueursSurLaMemeCaseNeSeCouvrentPas() {
        for (RouletteBet bet : new RouletteBet[] {RouletteBet.straight(17).orElseThrow(),
                RouletteBet.simple(RouletteBet.Kind.BLACK).orElseThrow()}) {
            for (int a = 0; a < 4; a++) {
                for (int b = a + 1; b < 4; b++) {
                    double[] u = RouletteCloth.offset(bet, a);
                    double[] v = RouletteCloth.offset(bet, b);
                    assertTrue(Math.hypot(u[0] - v[0], u[1] - v[1]) >= 0.55, bet + " : " + a + " et " + b);
                }
            }
        }
    }
}
