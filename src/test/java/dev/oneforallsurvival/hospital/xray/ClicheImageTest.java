package dev.oneforallsurvival.hospital.xray;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.hospital.xray.XrayRules.Kind;
import dev.oneforallsurvival.hospital.xray.XrayRules.Mark;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** L'image d'un cliché (lot M5, tâche 5) : la même pour les mêmes marques, sans le moindre identifiant, sombre sans courant. */
class ClicheImageTest {

    private static ClicheData data(String nom, long jour, long date, Mark... marques) {
        return new ClicheData(nom, jour, date, List.of(marques));
    }

    private static int[] image(Mark... marques) {
        return ClicheImage.pixels(data("Robin", 3, 1000L, marques), true);
    }

    private static boolean rouge(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return r > 150 && g < 100 && b < 100;
    }

    private static long compterRouge(int[] pixels) {
        return Arrays.stream(pixels).filter(ClicheImageTest::rouge).count();
    }

    @Test
    void lImageALaTailleAnnoncee() {
        assertEquals(ClicheImage.WIDTH * ClicheImage.HEIGHT, image().length);
        assertEquals(ClicheImage.WIDTH * ClicheImage.HEIGHT, ClicheImage.pixels(data("", 0, 0), false).length);
    }

    @Test
    void lesMemesMarquesDonnentLesMemesPixelsMemeSousUnAutreNomEtUneAutreDate() {
        Mark marque = new Mark("left_leg", Kind.FRACTURE, false);
        int[] a = ClicheImage.pixels(data("Robin", 3, 1000L, marque), true);
        int[] b = ClicheImage.pixels(data("Lea", 99, 555555L, marque), true);
        assertArrayEquals(a, b, "ni le nom ni la date ne passent dans l'image");
        assertArrayEquals(a, ClicheImage.pixels(data("Robin", 3, 1000L, marque), true), "déterministe");
    }

    @Test
    void sansMarqueAucunPixelRouge() {
        assertEquals(0, compterRouge(image()));
    }

    @Test
    void uneMarqueAjouteDuRouge() {
        assertTrue(compterRouge(image(new Mark("left_leg", Kind.FRACTURE, false))) > 0);
    }

    @Test
    void uneFractureCacheeChangeLImage() {
        int[] visible = image(new Mark("right_arm", Kind.FRACTURE, false));
        int[] cachee = image(new Mark("right_arm", Kind.FRACTURE, true));
        assertFalse(Arrays.equals(visible, cachee));
        assertTrue(compterRouge(cachee) > 0, "la cachée est bien marquée en rouge");
    }

    @Test
    void uneFractureOuverteChangeLImage() {
        assertFalse(Arrays.equals(image(new Mark("left_leg", Kind.FRACTURE, false)),
                image(new Mark("left_leg", Kind.OPEN_FRACTURE, false))));
    }

    @Test
    void chaquePartieAUneMarqueAElle() {
        String[] parties = {"head", "body", "left_arm", "right_arm", "left_leg", "right_leg", "left_foot", "right_foot"};
        for (int i = 0; i < parties.length; i++) {
            for (int j = i + 1; j < parties.length; j++) {
                assertFalse(Arrays.equals(image(new Mark(parties[i], Kind.FRACTURE, false)),
                        image(new Mark(parties[j], Kind.FRACTURE, false))), parties[i] + " et " + parties[j]);
            }
        }
    }

    @Test
    void uneMarqueDUnePartieInconnueNeChangeRien() {
        assertArrayEquals(image(), image(new Mark("tail", Kind.FRACTURE, false)));
    }

    @Test
    void sansCourantLImageEstSombreIllisibleEtIdentiquePourTous() {
        ClicheData chargee = data("Robin", 3, 1000L, new Mark("left_leg", Kind.OPEN_FRACTURE, true),
                new Mark("head", Kind.FRACTURE, false));
        int[] eteinte = ClicheImage.pixels(chargee, false);
        assertArrayEquals(eteinte, ClicheImage.pixels(data("", 0, 0), false), "rien du cliché ne se lit sans courant");
        assertFalse(Arrays.equals(eteinte, ClicheImage.pixels(chargee, true)), "le courant change l'image");
        assertEquals(0, compterRouge(eteinte));
        for (int pixel : eteinte) {
            int clair = Math.max((pixel >> 16) & 0xFF, Math.max((pixel >> 8) & 0xFF, pixel & 0xFF));
            assertTrue(clair < 80, "image sombre : " + Integer.toHexString(pixel));
        }
    }

    @Test
    void alimenteLImageEstPlusClaireQueSansCourant() {
        long clair = Arrays.stream(image(new Mark("body", Kind.FRACTURE, false))).filter(p -> ((p >> 8) & 0xFF) > 150).count();
        assertTrue(clair > 0);
        assertNotEquals(0, clair);
    }
}
