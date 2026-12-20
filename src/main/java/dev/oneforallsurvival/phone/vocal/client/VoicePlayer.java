package dev.oneforallsurvival.phone.vocal.client;

import dev.oneforallsurvival.phone.vocal.VoiceNoteCodec;
import javax.annotation.Nullable;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

/**
 * La lecture d'un vocal reçu, par {@code javax.sound.sampled} : le fichier est décodé ({@link VoiceNoteCodec#decode}) puis
 * écrit par un fil dans la sortie audio par défaut. {@link #millis} dit où l'on en est, {@link #finished} quand c'est fini.
 */
final class VoicePlayer {

    private final VoiceNoteCodec.Pcm pcm;
    private final SourceDataLine line;
    private volatile boolean running = true;
    private volatile boolean finished;
    private volatile int writtenSamples;
    private final Thread thread;

    private VoicePlayer(VoiceNoteCodec.Pcm pcm, SourceDataLine line) {
        this.pcm = pcm;
        this.line = line;
        this.thread = new Thread(this::play, "oneforallsurvival-vocal-lecture");
        this.thread.setDaemon(true);
    }

    /** Commence à lire ; nul si le fichier ne se décode pas ou si aucune sortie audio n'est disponible. */
    @Nullable
    static VoicePlayer start(byte[] blob) {
        VoiceNoteCodec.Pcm decoded = VoiceNoteCodec.decode(blob).orElse(null);
        if (decoded == null) {
            return null;
        }
        AudioFormat format = new AudioFormat(decoded.rate(), 16, 1, true, false);
        try {
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
            if (!AudioSystem.isLineSupported(info)) {
                return null;
            }
            SourceDataLine line = (SourceDataLine) AudioSystem.getLine(info);
            line.open(format);
            line.start();
            VoicePlayer player = new VoicePlayer(decoded, line);
            player.thread.start();
            return player;
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
            return null;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private void play() {
        short[] samples = pcm.samples();
        byte[] block = new byte[4096];
        int at = 0;
        while (running && at < samples.length) {
            int n = Math.min(block.length / 2, samples.length - at);
            for (int i = 0; i < n; i++) {
                block[2 * i] = (byte) samples[at + i];
                block[2 * i + 1] = (byte) (samples[at + i] >> 8);
            }
            line.write(block, 0, n * 2);
            at += n;
            writtenSamples = at;
        }
        if (running) {
            line.drain();
        }
        line.close();
        finished = true;
    }

    int totalMillis() {
        return pcm.millis();
    }

    /** Où l'on en est (millisecondes), d'après ce que la sortie a vraiment joué. */
    int millis() {
        long played = line.isOpen() ? line.getLongFramePosition() : writtenSamples;
        return (int) Math.min(pcm.millis(), played * 1000L / pcm.rate());
    }

    boolean finished() {
        return finished;
    }

    void stop() {
        running = false;
        line.stop();
        line.flush();
    }
}
