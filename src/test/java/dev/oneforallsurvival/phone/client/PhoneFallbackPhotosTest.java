package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.client.web.WebScreen.Rect;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

/** L'appli « Photos » du repli (lot T4, tâche 6) : rang de la photo, cadre de l'image, mise en page à toutes les tailles. */
class PhoneFallbackPhotosTest {

    private static final int LH = 9;

    @Test
    void leRangNeBoucleJamaisEtResteDansLaListe() {
        assertEquals(0, PhoneFallbackPhotos.step(0, -1, 5));
        assertEquals(1, PhoneFallbackPhotos.step(0, 1, 5));
        assertEquals(4, PhoneFallbackPhotos.step(4, 1, 5));
        assertEquals(4, PhoneFallbackPhotos.step(2, 9, 5));
        assertEquals(0, PhoneFallbackPhotos.step(3, 1, 0));
        assertEquals(2, PhoneFallbackPhotos.clamp(7, 3));
        assertEquals(0, PhoneFallbackPhotos.clamp(-4, 3));
    }

    @Test
    void precedenteEtSuivanteNExistentQuAuDedansDeLaListe() {
        assertFalse(PhoneFallbackPhotos.hasPrevious(0, 3));
        assertTrue(PhoneFallbackPhotos.hasNext(0, 3));
        assertTrue(PhoneFallbackPhotos.hasPrevious(2, 3));
        assertFalse(PhoneFallbackPhotos.hasNext(2, 3));
        assertFalse(PhoneFallbackPhotos.hasNext(0, 0));
        assertFalse(PhoneFallbackPhotos.hasPrevious(0, 0));
    }

    @Test
    void lImageSeCaleDansLaZoneSansLaDeformerNiSortir() {
        Rect zone = new Rect(10, 20, 200, 60);
        Rect r = PhoneFallbackPhotos.fit(zone, 640, 360);
        assertTrue(r.width() <= 200 && r.height() <= 60 && r.x() >= 10 && r.y() >= 20);
        assertEquals(60, r.height(), "limitée par la hauteur");
        assertTrue(Math.abs(r.width() * 360 - r.height() * 640) <= 640, "la forme 16:9 est gardée : " + r);
        assertEquals(10 + (200 - r.width()) / 2, r.x(), "centrée");
        Rect large = PhoneFallbackPhotos.fit(new Rect(0, 0, 100, 200), 640, 360);
        assertEquals(100, large.width(), "limitée par la largeur");
        assertEquals(56, large.height(), "100 x 56,25 arrondi à l'entier inférieur");
    }

    @Test
    void uneZoneOuUneImageSansSurfaceNeDonneRien() {
        assertEquals(0, PhoneFallbackPhotos.fit(new Rect(0, 0, 0, 50), 640, 360).width());
        assertEquals(0, PhoneFallbackPhotos.fit(new Rect(0, 0, 50, 50), 0, 360).width());
        assertEquals(0, PhoneFallbackPhotos.fit(new Rect(0, 0, 50, -3), 640, 360).height());
    }

    private static Rect inner(int guiW, int guiH) {
        Rect frame = PhoneFrameLayout.fit(guiW, guiH);
        return PhoneFallbackLayout.inner(frame, LH);
    }

    private static boolean dedans(Rect r, Rect zone) {
        return r.x() >= zone.x() && r.y() >= zone.y() && r.x() + r.width() <= zone.x() + zone.width()
                && r.y() + r.height() <= zone.y() + zone.height();
    }

    private static boolean chevauche(Rect a, Rect b) {
        return a.x() < b.x() + b.width() && b.x() < a.x() + a.width() && a.y() < b.y() + b.height()
                && b.y() < a.y() + a.height();
    }

    @ParameterizedTest(name = "interface {0} x {1}")
    @CsvSource({"320, 240", "427, 240", "480, 270", "640, 328", "640, 360", "960, 540", "1920, 1080", "320, 480"})
    void lAppliPhotosTientDansLaZoneEtSesBoutonsSontLisibles(int w, int h) {
        Rect zone = inner(w, h);
        PhoneFallbackLayout.PhotosScreen p = PhoneFallbackLayout.photos(zone, LH);
        List<Rect> boutons = List.of(p.previous(), p.next(), p.delete(), p.back(), p.share());
        for (Rect b : boutons) {
            assertTrue(dedans(b, zone), "bouton hors zone : " + b + " dans " + zone);
            assertTrue(b.height() >= PhoneFallbackLayout.MIN_ROW, "bouton trop bas : " + b);
        }
        for (int i = 0; i < boutons.size(); i++) {
            for (int j = i + 1; j < boutons.size(); j++) {
                assertFalse(chevauche(boutons.get(i), boutons.get(j)), "boutons superposés " + i + " et " + j);
            }
        }
        assertTrue(dedans(p.image(), zone), "image hors zone : " + p.image());
        assertTrue(p.image().y() >= p.titleY() + LH, "l'image sur la ligne de titre");
        assertTrue(p.image().y() + p.image().height() <= p.share().y(), "l'image sur « Partager »");
        assertTrue(p.share().y() + p.share().height() <= p.previous().y(), "« Partager » sur les boutons");
        assertTrue(p.image().height() >= 20 && p.image().width() >= 40, "image trop petite à " + w + " x " + h + " : "
                + p.image());
    }

    @ParameterizedTest(name = "interface {0} x {1}")
    @CsvSource({"320, 240", "427, 240", "480, 270", "640, 328", "640, 360", "960, 540", "1920, 1080", "320, 480"})
    void lAccueilMontreLAppareilEtLesPhotosCoteACote(int w, int h) {
        Rect zone = inner(w, h);
        for (boolean fondateur : new boolean[] {true, false}) {
            PhoneFallbackLayout.Home home = PhoneFallbackLayout.home(zone, fondateur, true);
            assertTrue(dedans(home.camera(), zone) && dedans(home.photos(), zone), "hors zone");
            assertEquals(home.camera().y(), home.photos().y(), "même rangée");
            assertTrue(home.camera().x() + home.camera().width() <= home.photos().x(), "côte à côte");
            assertTrue(home.camera().height() >= PhoneFallbackLayout.MIN_ROW);
            assertTrue(home.camera().y() + home.camera().height() < home.messages().y(), "sur Messages");
            if (fondateur) {
                assertTrue(home.antenna().y() + home.antenna().height() < home.camera().y(), "Antenne sur la rangée");
            }
            // L'heure et un message de deux lignes restent au-dessus du bouton le plus haut.
            float big = Math.max(1f, Math.min(3f, zone.width() / 45f));
            int texte = zone.y() + 10 + Math.round(LH * big) + 6 + LH + 4 + 2 * (LH + 1);
            int haut = fondateur ? home.antenna().y() : home.camera().y();
            assertTrue(texte <= haut, "le texte de l'accueil sur les boutons à " + w + " x " + h + " : " + texte + " > " + haut);
        }
    }
}
