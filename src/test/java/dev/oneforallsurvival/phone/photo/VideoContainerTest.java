package dev.oneforallsurvival.phone.photo;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Le format des vidéos : une suite de JPEG avec un en-tête dans un segment de commentaire de la première image. */
class VideoContainerTest {

    private static List<byte[]> frames(int n, int w, int h) {
        List<byte[]> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(TestJpegs.jpeg(w, h, 100 + i * 7));
        }
        return out;
    }

    private static byte[] video(int n, int fps, int w, int h) {
        return VideoContainer.build(frames(n, w, h), fps, w, h);
    }

    @Test
    void unAllerRetourRendLesImagesEtL_enTete() {
        List<byte[]> src = frames(5, 96, 54);
        byte[] v = VideoContainer.build(src, 6, 96, 54);
        VideoContainer.Header h = VideoContainer.header(v).orElseThrow();
        assertEquals(6, h.fps());
        assertEquals(5, h.frames());
        assertEquals(96, h.width());
        assertEquals(54, h.height());
        assertEquals(833L, h.durationMillis());
        List<byte[]> back = VideoContainer.frames(v);
        assertEquals(5, back.size());
        for (int i = 0; i < 5; i++) {
            assertArrayEquals(src.get(i), back.get(i), "image " + i);
        }
    }

    @Test
    void laVideoEntiereEstUnePhotoValablePourLaChaineDesPhotos() {
        byte[] v = video(4, 6, 96, 54);
        assertEquals(PhotoRules.Check.OK, PhotoRules.check(v, 1_000_000, 480, 270));
        assertEquals(VideoContainer.Check.OK, VideoContainer.check(v, 1_000_000, 480, 270, 15));
    }

    @Test
    void unePhotoOrdinaireNEstPasUneVideo() {
        byte[] photo = TestJpegs.jpeg(96, 54, 100);
        assertFalse(VideoContainer.isVideo(photo));
        assertEquals(VideoContainer.Check.NOT_VIDEO, VideoContainer.check(photo, 1_000_000, 480, 270, 15));
        assertTrue(VideoContainer.frames(photo).isEmpty());
    }

    @Test
    void lesLimitesSontJugees() {
        byte[] v = video(4, 6, 96, 54);
        assertEquals(VideoContainer.Check.EMPTY, VideoContainer.check(new byte[0], 10, 10, 10, 1));
        assertEquals(VideoContainer.Check.EMPTY, VideoContainer.check(null, 10, 10, 10, 1));
        assertEquals(VideoContainer.Check.TOO_BIG, VideoContainer.check(v, v.length - 1, 480, 270, 15));
        assertEquals(VideoContainer.Check.OK, VideoContainer.check(v, v.length, 480, 270, 15));
        assertEquals(VideoContainer.Check.BAD_SIZE, VideoContainer.check(v, 1_000_000, 95, 270, 15));
        assertEquals(VideoContainer.Check.BAD_SIZE, VideoContainer.check(v, 1_000_000, 480, 53, 15));
        // 90 images à 6 par seconde : 15 s ; avec un plafond de 10 s (une seconde de tolérance), c'est trop long.
        byte[] long15 = video(90, 6, 32, 18);
        assertEquals(VideoContainer.Check.OK, VideoContainer.check(long15, 10_000_000, 480, 270, 15));
        assertEquals(VideoContainer.Check.TOO_LONG, VideoContainer.check(long15, 10_000_000, 480, 270, 10));
    }

    @Test
    void uneSuiteTronqueeOuTrafiqueeEstRefusee() {
        byte[] v = video(4, 6, 96, 54);
        byte[] cut = java.util.Arrays.copyOf(v, v.length - 5);
        assertEquals(VideoContainer.Check.BAD_FRAMES, VideoContainer.check(cut, 1_000_000, 480, 270, 15));
        assertTrue(VideoContainer.frames(cut).isEmpty());
        // Une image de plus que l'en-tête ne l'annonce.
        byte[] extra = java.util.Arrays.copyOf(v, v.length + TestJpegs.jpeg(96, 54, 3).length);
        byte[] one = TestJpegs.jpeg(96, 54, 3);
        System.arraycopy(one, 0, extra, v.length, one.length);
        assertEquals(VideoContainer.Check.BAD_FRAMES, VideoContainer.check(extra, 1_000_000, 480, 270, 15));
        // Des octets de déchet à la fin.
        byte[] junk = java.util.Arrays.copyOf(v, v.length + 3);
        assertEquals(VideoContainer.Check.BAD_FRAMES, VideoContainer.check(junk, 1_000_000, 480, 270, 15));
    }

    @Test
    void uneImageDUneAutreTailleEstRefusee() {
        List<byte[]> mixed = frames(3, 96, 54);
        mixed.set(1, TestJpegs.jpeg(64, 36, 1));
        byte[] v = VideoContainer.build(mixed, 6, 96, 54);
        assertEquals(VideoContainer.Check.BAD_SIZE, VideoContainer.check(v, 1_000_000, 480, 270, 15));
    }

    @Test
    void unEnTeteFauxOuIllisibleNEstPasUneVideo() {
        byte[] v = video(2, 6, 96, 54);
        byte[] bad = v.clone();
        bad[8] = 'X'; // dans « OFAV1 »
        assertTrue(VideoContainer.header(bad).isEmpty());
        assertTrue(VideoContainer.header(new byte[] {(byte) 0xFF, (byte) 0xD8}).isEmpty());
        assertTrue(VideoContainer.header(null).isEmpty());
    }

    @Test
    void laConstructionRefuseCeQuiNEstPasUnJpegOuHorsBornes() {
        assertThrows(IllegalArgumentException.class, () -> VideoContainer.build(List.of(), 6, 10, 10));
        assertThrows(IllegalArgumentException.class, () -> VideoContainer.build(List.of(new byte[] {1, 2, 3, 4}), 6, 10, 10));
        assertThrows(IllegalArgumentException.class, () -> VideoContainer.build(frames(1, 32, 18), 0, 32, 18));
        assertThrows(IllegalArgumentException.class, () -> VideoContainer.build(frames(1, 32, 18), 31, 32, 18));
    }
}
