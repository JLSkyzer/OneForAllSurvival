package dev.oneforallsurvival.phone.client.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Le zoom de la molette du viseur : bornes, pas multiplicatif, retour à x1, champ de vision. */
class CameraZoomTest {

    @Test
    void ilCommenceSansZoomEtMonteParCran() {
        CameraZoom z = new CameraZoom();
        assertEquals(100, z.percent());
        assertFalse(z.zoomed());
        assertTrue(z.scroll(1, 600));
        assertEquals(Math.round(CameraZoom.STEP * 100), z.percent());
        assertTrue(z.zoomed());
        assertTrue(z.scroll(1, 600));
        assertEquals(Math.round(CameraZoom.STEP * CameraZoom.STEP * 100), z.percent());
    }

    @Test
    void ilNeDescendJamaisSousUnNiNeDepasseLeMaximum() {
        CameraZoom z = new CameraZoom();
        assertFalse(z.scroll(-5, 600), "pas de dézoom sous x1");
        assertEquals(100, z.percent());
        for (int i = 0; i < 100; i++) {
            z.scroll(1, 600);
        }
        assertEquals(600, z.percent());
        assertFalse(z.scroll(1, 600), "déjà au maximum");
        z.scroll(-1, 600);
        assertTrue(z.percent() < 600);
    }

    @Test
    void unMaximumQuiBaisseRamenePeuAPeuLeZoom() {
        CameraZoom z = new CameraZoom();
        for (int i = 0; i < 100; i++) {
            z.scroll(1, 600);
        }
        z.clamp(300);
        assertEquals(300, z.percent());
        z.clamp(50); // jamais sous x1
        assertEquals(100, z.percent());
    }

    @Test
    void lesValeursAbsurdesSontIgnoreesEtLeResetRendX1() {
        CameraZoom z = new CameraZoom();
        assertFalse(z.scroll(Double.NaN, 600));
        assertFalse(z.scroll(Double.POSITIVE_INFINITY, 600));
        assertFalse(z.scroll(0.0, 600));
        assertFalse(z.scroll(0.0001, 600));
        z.scroll(3, 600);
        z.reset();
        assertEquals(100, z.percent());
    }

    @Test
    void leChampDeVisionSuitLaTangente() {
        assertEquals(70.0, CameraZoom.zoomedFov(70.0, 1.0), 1e-9);
        assertEquals(70.0, CameraZoom.zoomedFov(70.0, 0.5), 1e-9);
        double half = Math.toRadians(70.0) / 2.0;
        assertEquals(Math.toDegrees(2.0 * Math.atan(Math.tan(half) / 2.0)), CameraZoom.zoomedFov(70.0, 2.0), 1e-9);
        assertTrue(CameraZoom.zoomedFov(70.0, 6.0) < CameraZoom.zoomedFov(70.0, 2.0));
        assertTrue(CameraZoom.zoomedFov(70.0, 6.0) > 0.0);
    }
}
