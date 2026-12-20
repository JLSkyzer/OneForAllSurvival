package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket;
import dev.oneforallsurvival.phone.photo.PhotoRules;
import org.junit.jupiter.api.Test;

class ImageImportTest {

    @Test
    void aBigImageIsShrunkKeepingItsRatioAndASmallOneIsNeverEnlarged() {
        assertArrayEquals(new int[] {1920, 1080}, ImageImport.fit(3840, 2160, 1920));
        assertArrayEquals(new int[] {1080, 1920}, ImageImport.fit(2160, 3840, 1920));
        assertArrayEquals(new int[] {640, 480}, ImageImport.fit(640, 480, 1920));
        assertArrayEquals(new int[] {1, 1}, ImageImport.fit(0, 0, 100));
        assertEquals(1, ImageImport.fit(10_000, 1, 100)[1], "jamais une dimension nulle");
    }

    @Test
    void theSidesAreTriedFromTheBiggestDown() {
        for (int i = 1; i < ImageImport.SIDES.length; i++) {
            assertTrue(ImageImport.SIDES[i] < ImageImport.SIDES[i - 1]);
        }
    }

    @Test
    void anImportedImageGoesUpLikeAnyPhoto() {
        byte[] jpeg = new byte[PhotoRules.CHUNK_BYTES * 2 + 17];
        var packets = ImageImport.packets(4, 50_001, jpeg);
        assertEquals(5, packets.size());
        assertEquals(PhoneMediaUploadPacket.Part.BEGIN, packets.get(0).part());
        assertEquals(PhoneMediaUploadPacket.Part.END, packets.get(4).part());
        assertEquals(17, packets.get(3).data().length);
    }
}
