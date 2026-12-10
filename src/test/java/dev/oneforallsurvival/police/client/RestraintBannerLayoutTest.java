package dev.oneforallsurvival.police.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

class RestraintBannerLayoutTest {

    /** Une police d'essai : six pixels par caractère, comme la plupart des lettres du jeu. */
    private static final ToIntFunction<String> POLICE = s -> 6 * s.length();

    private static final String PHRASE = "Menotté — maintenez [X] pour vous débattre";
    private static final String TITRE = "Menotté";
    private static final String SUITE = "maintenez [X] pour vous débattre";

    private static RestraintBannerLayout.Layout page(int largeur) {
        return RestraintBannerLayout.compute(largeur, PHRASE, TITRE, SUITE, POLICE);
    }

    private static void dansLeBandeau(RestraintBannerLayout.Layout l, int largeur) {
        assertTrue(l.bandX() >= RestraintBannerLayout.SIDE, "le coin de First Aid reste libre : " + l);
        assertTrue(l.bandX() + l.bandW() <= largeur - RestraintBannerLayout.SIDE, "le coin des effets aussi : " + l);
        for (RestraintBannerLayout.Line ligne : new RestraintBannerLayout.Line[] {l.first(), l.second()}) {
            if (ligne != null) {
                assertTrue(ligne.x() >= l.bandX() && ligne.x() + ligne.w() <= l.bandX() + l.bandW(), "texte dedans : " + l);
                assertTrue(ligne.y() >= l.bandY() && ligne.y() + 9 <= l.bandY() + l.bandH(), "texte dedans : " + l);
                assertTrue(ligne.scale() >= RestraintBannerLayout.MIN_SCALE, "lisible : " + l);
            }
        }
    }

    /** 1280 x 720 à l'échelle 2 (640) et 1920 x 1040 à l'échelle 4 (480) : la phrase tient sur une ligne. */
    @Test
    void surUnEcranOrdinaireUneSeuleLigne() {
        for (int largeur : new int[] {640, 480}) {
            RestraintBannerLayout.Layout l = page(largeur);
            assertNull(l.second(), "une ligne à " + largeur);
            assertEquals(PHRASE, l.first().text());
            assertEquals(1f, l.first().scale());
            dansLeBandeau(l, largeur);
        }
    }

    /** L'interface la plus étroite (320) : deux lignes entières, sans coupure. */
    @Test
    void aTroisCentVingtPixelsDeuxLignesEntieres() {
        RestraintBannerLayout.Layout l = page(320);
        assertNotNull(l.second());
        assertEquals(TITRE, l.first().text());
        assertEquals(SUITE, l.second().text());
        dansLeBandeau(l, 320);
    }

    /** Une touche au nom très long : la seconde ligne rétrécit puis se coupe, sans sortir du bandeau. */
    @Test
    void unNomDeToucheInterminableEstCoupe() {
        String longue = "maintenez [Bouton de souris supplémentaire numéro douze] pour vous débattre";
        RestraintBannerLayout.Layout l = RestraintBannerLayout.compute(320, TITRE + " " + longue, TITRE, longue, POLICE);
        assertTrue(l.second().text().endsWith("…"), l.second().text());
        dansLeBandeau(l, 320);
    }
}
