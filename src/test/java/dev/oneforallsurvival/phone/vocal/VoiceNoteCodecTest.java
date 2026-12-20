package dev.oneforallsurvival.phone.vocal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class VoiceNoteCodecTest {

    private static short[] tone(int samples, int rate) {
        short[] out = new short[samples];
        for (int i = 0; i < samples; i++) {
            out[i] = (short) (12000 * Math.sin(2 * Math.PI * 440 * i / rate));
        }
        return out;
    }

    @Test
    void aVoiceRoundTripsCloseToTheOriginal() {
        short[] pcm = tone(VoiceNoteCodec.SAMPLE_RATE, VoiceNoteCodec.SAMPLE_RATE);
        byte[] blob = VoiceNoteCodec.encode(pcm, VoiceNoteCodec.SAMPLE_RATE);
        var decoded = VoiceNoteCodec.decode(blob).orElseThrow();
        assertEquals(pcm.length, decoded.samples().length);
        assertEquals(VoiceNoteCodec.SAMPLE_RATE, decoded.rate());
        assertEquals(1000, decoded.millis());
        double error = 0;
        double energy = 0;
        for (int i = 0; i < pcm.length; i++) {
            error += Math.pow(pcm[i] - decoded.samples()[i], 2);
            energy += Math.pow(pcm[i], 2);
        }
        assertTrue(error / energy < 0.02, "rapport d'erreur " + error / energy);
    }

    @Test
    void sixtySecondsFitInTheDefaultSizeLimit() {
        byte[] blob = VoiceNoteCodec.encode(new short[60 * VoiceNoteCodec.SAMPLE_RATE], VoiceNoteCodec.SAMPLE_RATE);
        assertTrue(blob.length < 400_000, "taille " + blob.length);
        assertEquals(VoiceNoteCodec.Check.OK, VoiceNoteCodec.check(blob, 400_000, 60));
        assertEquals(60_000, VoiceNoteCodec.durationMillis(blob));
    }

    @Test
    void theServerRefusesWhatIsTooBigTooLongOrNotAVoiceNote() {
        byte[] ninety = VoiceNoteCodec.encode(new short[90 * VoiceNoteCodec.SAMPLE_RATE], VoiceNoteCodec.SAMPLE_RATE);
        assertEquals(VoiceNoteCodec.Check.TOO_LONG, VoiceNoteCodec.check(ninety, 2_000_000, 60));
        assertEquals(VoiceNoteCodec.Check.TOO_BIG, VoiceNoteCodec.check(ninety, 1_000, 60));
        assertEquals(VoiceNoteCodec.Check.EMPTY, VoiceNoteCodec.check(new byte[0], 1_000, 60));
        assertEquals(VoiceNoteCodec.Check.EMPTY, VoiceNoteCodec.check(null, 1_000, 60));
        assertEquals(VoiceNoteCodec.Check.BAD_FORMAT, VoiceNoteCodec.check(new byte[40], 1_000, 60));
        byte[] good = VoiceNoteCodec.encode(tone(2000, VoiceNoteCodec.SAMPLE_RATE), VoiceNoteCodec.SAMPLE_RATE);
        // Un octet de trop ou de moins : la taille doit être exacte.
        assertEquals(VoiceNoteCodec.Check.BAD_FORMAT, VoiceNoteCodec.check(Arrays.copyOf(good, good.length + 1), 100_000, 60));
        assertEquals(VoiceNoteCodec.Check.BAD_FORMAT, VoiceNoteCodec.check(Arrays.copyOf(good, good.length - 1), 100_000, 60));
        // Une durée annoncée énorme avec peu d'octets : refusée sans rien décoder.
        byte[] lying = good.clone();
        lying[6] = 0x7F;
        assertEquals(VoiceNoteCodec.Check.BAD_FORMAT, VoiceNoteCodec.check(lying, 100_000, 60));
        // Une fréquence hors bornes.
        byte[] fast = good.clone();
        fast[4] = 0x7F;
        assertEquals(VoiceNoteCodec.Check.BAD_FORMAT, VoiceNoteCodec.check(fast, 100_000, 60));
        assertTrue(VoiceNoteCodec.decode(lying).isEmpty());
    }

    @Test
    void encodingIsDeterministicAndRefusesAnOutOfRangeRate() {
        short[] pcm = tone(500, VoiceNoteCodec.SAMPLE_RATE);
        assertArrayEquals(VoiceNoteCodec.encode(pcm, VoiceNoteCodec.SAMPLE_RATE),
                VoiceNoteCodec.encode(pcm, VoiceNoteCodec.SAMPLE_RATE));
        assertThrows(IllegalArgumentException.class, () -> VoiceNoteCodec.encode(pcm, 100));
        // Un nombre impair d'échantillons passe aussi.
        assertEquals(501, VoiceNoteCodec.decode(VoiceNoteCodec.encode(tone(501, VoiceNoteCodec.SAMPLE_RATE),
                VoiceNoteCodec.SAMPLE_RATE)).orElseThrow().samples().length);
    }
}
