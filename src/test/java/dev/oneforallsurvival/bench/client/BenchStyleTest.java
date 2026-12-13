package dev.oneforallsurvival.bench.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.bench.BenchKind;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * Les deux habillages d'établi : celui de l'ingénieur est celui d'avant les métiers, octet pour octet, et chaque
 * texte de celui du médecin se lit sur le fond où il est dessiné (contraste d'au moins 4,5 pour 1, mesuré sur les
 * pixels des textures).
 */
class BenchStyleTest {

    @Test
    void laPaletteDeLIngenieurEstCelleDAvant() {
        BenchStyle.Colors c = BenchStyle.ENGINEER.colors();
        assertEquals(new BenchStyle.Colors(
                0xFFE9C06E, 0xFFC8963C, 0xFFEAE3D6, 0xFF9C9588, 0xFF8AD070, 0xFFF0614F, 0xFF1C140A, 0xFF7C766C,
                0xFFE9C06E, 0xFFFFFFFF, true, 0xFFC8963C, 0xFFE9C06E, 0xFF7A5519, 0xFF14110E, 0xFF14110E, 0xFF2A2622,
                0xFF2E2A25, 0xFF4A3716, 0xFF1B1916, 0xFF0C0B09, 0xFF4A453D, 0x40FFE9B0, 0, 0xFFEAE3D6, 0xFF9C9588), c);
    }

    @Test
    void lesTexturesDeLIngenieurNOntPasBouge() throws IOException, NoSuchAlgorithmException {
        Map<String, String> avant = Map.of(
                "bench_metal", "4ddde89a8ac104c6ffae540fd851fa10a4e5c0623aec6d20cd7091195a33b34f",
                "bench_well", "1c05d88653a348a27cb9d6916d12f6c6931e9af4817645fda0b98f00a3e476a5",
                "bench_brass", "012a29af322501df7df49a60089e2f1434658a4d918b3f076391f0c3e73be013",
                "bench_frame", "7dbdfda16dc408e20245e87089c13c09bec34f45fcdf67341103b27155359885",
                "bench_rivet", "4851fb4acc2b647bcbc81567647c0120633c98ea0e89877473e1f67d9232bfc8",
                "bench_slot", "e8ec0545cf378e8c9ded687885a05e9342c61be341c5a0b8c7f120a9fc7c933e",
                "bench_button", "f2c4ba800534aa5ab009234d0244da77c036db332afe0514d93a5bbd0d87421b");
        for (Map.Entry<String, String> e : avant.entrySet()) {
            try (InputStream in = ressource(e.getKey())) {
                String lu = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(in.readAllBytes()));
                assertEquals(e.getValue(), lu, e.getKey());
            }
        }
    }

    @Test
    void chaqueTexteDuMedecinSeLitSurSonFond() throws IOException {
        BenchStyle.Colors c = BenchStyle.DOCTOR.colors();
        BufferedImage plaque = png("doctor_bench_metal");
        BufferedImage papier = png("doctor_bench_well");
        BufferedImage liquide = png("doctor_bench_brass");
        BufferedImage boutons = png("doctor_bench_button");
        List<String> illisibles = new ArrayList<>();

        // Sur le carrelage du panneau : titre, vitesse, décomptes du stock.
        for (int fond : pixels(plaque, 0, 0, 16, 16)) {
            juger(illisibles, "titre sur le panneau", c.title(), fond, 4.5);
            juger(illisibles, "texte sur le panneau", c.text(), fond, 4.5);
            juger(illisibles, "texte pâle sur le panneau", c.textDim(), fond, 4.5);
        }
        // Sur le papier et les lignes posées dessus.
        List<Integer> fonds = new ArrayList<>(pixels(papier, 0, 0, 16, 16));
        fonds.addAll(List.of(c.rowHover(), c.rowSelected(), c.wellFill(), BenchStyle.CARD, BenchStyle.CARD_HOVER,
                BenchStyle.DRAWER, BenchStyle.LABEL));
        for (int fond : fonds) {
            juger(illisibles, "titre", c.title(), fond, 4.5);
            juger(illisibles, "intertitre", c.heading(), fond, 4.5);
            juger(illisibles, "texte", c.text(), fond, 4.5);
            juger(illisibles, "texte pâle", c.textDim(), fond, 4.5);
            juger(illisibles, "possédé", c.textOk(), fond, 4.5);
            juger(illisibles, "manque", c.textBad(), fond, 4.5);
        }
        // Le champ de recherche a son fond.
        juger(illisibles, "saisie de la recherche", c.searchText(), c.searchFill(), 4.5);
        juger(illisibles, "invite et décompte de la recherche", c.searchHint(), c.searchFill(), 4.5);
        // Le pourcentage chevauche la partie remplie et la partie vide de la barre.
        for (int fond : pixels(liquide, 0, 0, 16, 16)) {
            juger(illisibles, "pourcentage sur le liquide", c.barText(), fond, 4.5);
        }
        // Boutons : grisé (exempté de la règle, 3 pour 1 demandés), normal, survolé, principal.
        for (int fond : pixels(boutons, 2, 2, 8, 8)) {
            juger(illisibles, "bouton grisé", c.textDisabled(), fond, 3.0);
        }
        for (int fond : pixels(boutons, 2, 14, 8, 8)) {
            juger(illisibles, "bouton", c.text(), fond, 4.5);
        }
        for (int fond : pixels(boutons, 2, 26, 8, 8)) {
            juger(illisibles, "bouton survolé", c.buttonHoverText(), fond, 4.5);
        }
        for (int v : new int[] {38, 50}) {
            for (int fond : pixels(boutons, 2, v, 8, 8)) {
                juger(illisibles, "bouton principal", c.textOnAccent(), fond, 4.5);
            }
        }
        assertTrue(illisibles.isEmpty(), String.join("\n", illisibles.stream().distinct().toList()));
    }

    @Test
    void lesTexturesDuMedecinOntLesTaillesDeCellesDeLIngenieur() throws IOException {
        for (String nom : List.of("metal", "well", "brass", "frame", "rivet", "slot", "button")) {
            BufferedImage a = png("bench_" + nom);
            BufferedImage b = png("doctor_bench_" + nom);
            assertEquals(a.getWidth(), b.getWidth(), nom);
            assertEquals(a.getHeight(), b.getHeight(), nom);
        }
    }

    @Test
    void lePolicierASonHabillage() throws IOException {
        assertTrue(BenchStyle.of(BenchKind.POLICE) != BenchStyle.ENGINEER, "le policier porte encore celui de l'ingénieur");
        for (String nom : List.of("metal", "well", "brass", "frame", "rivet", "slot", "button")) {
            BufferedImage a = png("bench_" + nom);
            BufferedImage b = png("police_bench_" + nom);
            assertEquals(a.getWidth(), b.getWidth(), nom);
            assertEquals(a.getHeight(), b.getHeight(), nom);
        }
        assertEquals(16, png("police_bench_cork").getWidth(), "le liège de la file");
    }

    @Test
    void chaqueTexteDuPolicierSeLitSurSonFond() throws IOException {
        BenchStyle.Colors c = BenchStyle.of(BenchKind.POLICE).colors();
        List<String> illisibles = new ArrayList<>();

        // L'acier du panneau : titre, vitesse, décomptes du stock.
        for (int fond : pixels(png("police_bench_metal"), 0, 0, 16, 16)) {
            juger(illisibles, "titre sur le panneau", c.title(), fond, 4.5);
            juger(illisibles, "texte sur le panneau", c.text(), fond, 4.5);
            juger(illisibles, "texte pâle sur le panneau", c.textDim(), fond, 4.5);
        }
        // Le papier kraft, et tout ce qui est posé dessus : feuilles, chemises, formulaire, tampon, fiches.
        List<Integer> fonds = new ArrayList<>(pixels(png("police_bench_well"), 0, 0, 16, 16));
        fonds.addAll(List.of(c.rowHover(), c.rowSelected(), c.wellFill()));
        fonds.addAll(BenchStyle.policePapers());
        for (int fond : fonds) {
            juger(illisibles, "titre", c.title(), fond, 4.5);
            juger(illisibles, "intertitre", c.heading(), fond, 4.5);
            juger(illisibles, "texte", c.text(), fond, 4.5);
            juger(illisibles, "texte pâle", c.textDim(), fond, 4.5);
            juger(illisibles, "possédé", c.textOk(), fond, 4.5);
            juger(illisibles, "manque", c.textBad(), fond, 4.5);
        }
        juger(illisibles, "saisie de la recherche", c.searchText(), c.searchFill(), 4.5);
        juger(illisibles, "invite et décompte de la recherche", c.searchHint(), c.searchFill(), 4.5);
        // Le pourcentage chevauche la bande jaune et la piste vide.
        for (int fond : pixels(png("police_bench_brass"), 0, 0, 16, 16)) {
            juger(illisibles, "pourcentage sur la bande", c.barText(), fond, 4.5);
        }
        juger(illisibles, "pourcentage sur la piste", c.barText(), c.wellFill(), 4.5);
        BufferedImage boutons = png("police_bench_button");
        for (int fond : pixels(boutons, 2, 2, 8, 8)) {
            juger(illisibles, "bouton grisé", c.textDisabled(), fond, 3.0);
        }
        for (int fond : pixels(boutons, 2, 14, 8, 8)) {
            juger(illisibles, "bouton", c.text(), fond, 4.5);
        }
        for (int fond : pixels(boutons, 2, 26, 8, 8)) {
            juger(illisibles, "bouton survolé", c.buttonHoverText(), fond, 4.5);
        }
        for (int v : new int[] {38, 50}) {
            for (int fond : pixels(boutons, 2, v, 8, 8)) {
                juger(illisibles, "bouton principal", c.textOnAccent(), fond, 4.5);
            }
        }
        assertTrue(illisibles.isEmpty(), String.join("\n", illisibles.stream().distinct().toList()));
    }

    @Test
    void lAgriculteurASonHabillage() throws IOException {
        assertTrue(BenchStyle.of(BenchKind.FARMER) != BenchStyle.ENGINEER, "l'agriculteur porte encore celui de l'ingénieur");
        for (String nom : List.of("metal", "well", "brass", "frame", "rivet", "slot", "button")) {
            BufferedImage a = png("bench_" + nom);
            BufferedImage b = png("farmer_bench_" + nom);
            assertEquals(a.getWidth(), b.getWidth(), nom);
            assertEquals(a.getHeight(), b.getHeight(), nom);
        }
        assertEquals(16, png("farmer_bench_sack").getWidth(), "la toile de la file");
    }

    @Test
    void chaqueTexteDeLAgriculteurSeLitSurSonFond() throws IOException {
        BenchStyle.Colors c = BenchStyle.of(BenchKind.FARMER).colors();
        List<String> illisibles = new ArrayList<>();

        // Le bois du panneau : titre, vitesse, décomptes du stock.
        for (int fond : pixels(png("farmer_bench_metal"), 0, 0, 16, 16)) {
            juger(illisibles, "titre sur le panneau", c.title(), fond, 4.5);
            juger(illisibles, "texte sur le panneau", c.text(), fond, 4.5);
            juger(illisibles, "texte pâle sur le panneau", c.textDim(), fond, 4.5);
        }
        // La toile des listes, les étiquettes, les planchettes.
        List<Integer> fonds = new ArrayList<>(pixels(png("farmer_bench_well"), 0, 0, 16, 16));
        fonds.addAll(List.of(c.rowHover(), c.rowSelected(), c.wellFill()));
        fonds.addAll(BenchStyle.farmerPapers());
        for (int fond : fonds) {
            juger(illisibles, "titre", c.title(), fond, 4.5);
            juger(illisibles, "intertitre", c.heading(), fond, 4.5);
            juger(illisibles, "texte", c.text(), fond, 4.5);
            juger(illisibles, "texte pâle", c.textDim(), fond, 4.5);
            juger(illisibles, "possédé", c.textOk(), fond, 4.5);
            juger(illisibles, "manque", c.textBad(), fond, 4.5);
        }
        juger(illisibles, "saisie de la recherche", c.searchText(), c.searchFill(), 4.5);
        juger(illisibles, "invite et décompte de la recherche", c.searchHint(), c.searchFill(), 4.5);
        // Le pourcentage chevauche la paille et la piste vide.
        for (int fond : pixels(png("farmer_bench_brass"), 0, 0, 16, 16)) {
            juger(illisibles, "pourcentage sur la paille", c.barText(), fond, 4.5);
        }
        juger(illisibles, "pourcentage sur la piste", c.barText(), c.wellFill(), 4.5);
        BufferedImage boutons = png("farmer_bench_button");
        for (int fond : pixels(boutons, 2, 2, 8, 8)) {
            juger(illisibles, "bouton grisé", c.textDisabled(), fond, 3.0);
        }
        for (int fond : pixels(boutons, 2, 14, 8, 8)) {
            juger(illisibles, "bouton", c.text(), fond, 4.5);
        }
        for (int fond : pixels(boutons, 2, 26, 8, 8)) {
            juger(illisibles, "bouton survolé", c.buttonHoverText(), fond, 4.5);
        }
        for (int v : new int[] {38, 50}) {
            for (int fond : pixels(boutons, 2, v, 8, 8)) {
                juger(illisibles, "bouton principal", c.textOnAccent(), fond, 4.5);
            }
        }
        assertTrue(illisibles.isEmpty(), String.join("\n", illisibles.stream().distinct().toList()));
    }

    private static InputStream ressource(String nom) {
        InputStream in = BenchStyleTest.class
                .getResourceAsStream("/assets/oneforallsurvival/textures/gui/" + nom + ".png");
        assertNotNull(in, "texture absente : " + nom);
        return in;
    }

    private static BufferedImage png(String nom) throws IOException {
        try (InputStream in = ressource(nom)) {
            return ImageIO.read(in);
        }
    }

    private static List<Integer> pixels(BufferedImage image, int x, int y, int w, int h) {
        List<Integer> pixels = new ArrayList<>();
        for (int px = x; px < x + w; px++) {
            for (int py = y; py < y + h; py++) {
                pixels.add(image.getRGB(px, py));
            }
        }
        return pixels;
    }

    private static void juger(List<String> illisibles, String quoi, int texte, int fond, double minimum) {
        double a = luminance(texte);
        double b = luminance(fond);
        double contraste = (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
        if (contraste < minimum) {
            illisibles.add(String.format(java.util.Locale.ROOT, "%s : %06X sur %06X = %.2f", quoi, texte & 0xFFFFFF,
                    fond & 0xFFFFFF, contraste));
        }
    }

    private static double luminance(int argb) {
        double[] canaux = {(argb >> 16 & 0xFF) / 255.0, (argb >> 8 & 0xFF) / 255.0, (argb & 0xFF) / 255.0};
        for (int i = 0; i < 3; i++) {
            canaux[i] = canaux[i] <= 0.04045 ? canaux[i] / 12.92 : Math.pow((canaux[i] + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * canaux[0] + 0.7152 * canaux[1] + 0.0722 * canaux[2];
    }
}
