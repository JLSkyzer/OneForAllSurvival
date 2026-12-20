package dev.oneforallsurvival.phone.client.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.photo.VideoContainer;
import org.junit.jupiter.api.Test;

/** Une prise de vidéo : cadence, durée et taille plafonnées, taille unique des images, montage du conteneur. */
class VideoRecordingTest {

    private static byte[] fake(int size) {
        byte[] b = new byte[Math.max(size, 4)];
        b[0] = (byte) 0xFF;
        b[1] = (byte) 0xD8;
        b[b.length - 2] = (byte) 0xFF;
        b[b.length - 1] = (byte) 0xD9;
        return b;
    }

    @Test
    void laCadenceDonneUneImageParIntervalleSansRafale() {
        VideoRecording r = new VideoRecording(5, 15, 3_000_000);
        r.start(1_000L);
        assertTrue(r.frameDue(1_000L));
        r.captureStarted(1_000L);
        assertFalse(r.frameDue(1_100L), "une prise est en cours");
        assertTrue(r.add(fake(500), 100, 50));
        assertFalse(r.frameDue(1_100L), "pas avant 200 ms");
        assertTrue(r.frameDue(1_200L));
        r.captureStarted(5_000L); // un long retard : la suivante n'est due qu'un intervalle après ce départ
        r.add(fake(500), 100, 50);
        assertFalse(r.frameDue(5_100L));
        assertTrue(r.frameDue(5_200L));
    }

    @Test
    void laPriseFinitAuTempsMaximum() {
        VideoRecording r = new VideoRecording(6, 15, 3_000_000);
        r.start(0L);
        assertEquals(VideoRecording.End.NONE, r.check(14_999L));
        assertEquals(1L, r.remainingMillis(14_999L));
        assertEquals(VideoRecording.End.TIME, r.check(15_000L));
        assertFalse(r.recording());
        assertEquals(VideoRecording.End.TIME, r.end());
    }

    @Test
    void laPriseFinitQuandLaPlaceEstEpuisee() {
        VideoRecording r = new VideoRecording(6, 15, 10_000);
        r.start(0L);
        assertTrue(r.frameBudget() >= 1024 && r.frameBudget() <= 10_000);
        assertTrue(r.add(fake(8_000), 64, 36));
        assertFalse(r.add(fake(7_000), 64, 36), "n'entre pas");
        assertEquals(VideoRecording.End.SIZE, r.check(1_000L));
    }

    @Test
    void chaqueImageTientDansLaPartDuTotal() {
        VideoRecording r = new VideoRecording(6, 15, 3_145_728);
        int share = r.frameBudget();
        assertTrue(share * 6L * 15L <= 3_145_728L, "90 images au budget tiennent sous le plafond : " + share);
        assertTrue(share >= 2048);
    }

    @Test
    void uneImageDUneAutreTailleEstJeteeEtLeMontageExigeDeuxImages() {
        VideoRecording r = new VideoRecording(6, 15, 3_000_000);
        r.start(0L);
        assertTrue(r.add(fake(2000), 96, 54));
        assertFalse(r.add(fake(2000), 64, 36), "fenêtre redimensionnée");
        r.stop();
        assertTrue(r.build().isEmpty(), "une seule image : pas une vidéo");
        r.start(0L);
        assertTrue(r.add(fake(2000), 96, 54));
        assertTrue(r.add(fake(2000), 96, 54));
        assertEquals(VideoRecording.End.STOPPED, r.stop());
        byte[] built = r.build().orElseThrow();
        VideoContainer.Header h = VideoContainer.header(built).orElseThrow();
        assertEquals(2, h.frames());
        assertEquals(6, h.fps());
        assertEquals(96, h.width());
    }

    @Test
    void uneImageQuiArriveApresLArretEstJetee() {
        VideoRecording r = new VideoRecording(6, 15, 3_000_000);
        r.start(0L);
        r.stop();
        assertFalse(r.add(fake(1000), 96, 54));
        assertTrue(r.build().isEmpty());
        assertEquals(0, r.frameCount());
    }
}
