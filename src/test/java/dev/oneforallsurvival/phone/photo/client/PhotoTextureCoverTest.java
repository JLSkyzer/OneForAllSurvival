package dev.oneforallsurvival.phone.photo.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.Test;

/** Remplir un cadre sans déformer : la part de l'image qui couvre le cadre. */
class PhotoTextureCoverTest {

    @Test
    void uneImageLargeDansUnCadrePlusHautEstCoupeSurLesCotes() {
        // 192 x 108 dans 100 x 100 : on garde 108 x 108 au milieu.
        assertArrayEquals(new float[] {42f, 0f, 108f, 108f}, PhotoTexture.coverRegion(192, 108, 100, 100), 1e-3f);
    }

    @Test
    void uneImageHauteDansUnCadrePlusLargeEstCoupeEnHautEtEnBas() {
        assertArrayEquals(new float[] {0f, 40f, 100f, 20f}, PhotoTexture.coverRegion(100, 100, 100, 20), 1e-3f);
    }

    @Test
    void laMemeProportionNEstPasCoupee() {
        assertArrayEquals(new float[] {0f, 0f, 192f, 108f}, PhotoTexture.coverRegion(192, 108, 384, 216), 1e-3f);
    }
}
