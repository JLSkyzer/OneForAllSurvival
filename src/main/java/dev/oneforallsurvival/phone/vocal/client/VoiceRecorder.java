package dev.oneforallsurvival.phone.vocal.client;

import dev.oneforallsurvival.phone.vocal.VoiceNoteCodec;
import java.io.ByteArrayOutputStream;
import javax.annotation.Nullable;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.TargetDataLine;

/**
 * La capture du micro du joueur (mono, 16 bits, {@link VoiceNoteCodec#SAMPLE_RATE} Hz), par {@code javax.sound.sampled} :
 * la page du téléphone (MCEF) ne donne aucun accès au micro, la capture est donc faite ici, côté Java. Un fil lit le
 * micro jusqu'à {@link #stop} ou jusqu'à la durée maximale ; {@link #millis} et {@link #level} se lisent à tout moment
 * (le fil du rendu les montre à la page). Rien n'est écrit sur le disque.
 */
final class VoiceRecorder {

    private final TargetDataLine line;
    private final int maxSamples;
    private final ByteArrayOutputStream pcm = new ByteArrayOutputStream();
    private volatile boolean running = true;
    private volatile int samples;
    private volatile float level;
    private final Thread thread;

    private VoiceRecorder(TargetDataLine line, int maxSeconds) {
        this.line = line;
        this.maxSamples = maxSeconds * VoiceNoteCodec.SAMPLE_RATE;
        this.thread = new Thread(this::capture, "oneforallsurvival-vocal-micro");
        this.thread.setDaemon(true);
    }

    /** Ouvre le micro par défaut et commence ; nul si le micro n'est pas disponible (absent, pris, refusé). */
    @Nullable
    static VoiceRecorder start(int maxSeconds) {
        AudioFormat format = new AudioFormat(VoiceNoteCodec.SAMPLE_RATE, 16, 1, true, false);
        try {
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);
            if (!AudioSystem.isLineSupported(info)) {
                return null;
            }
            TargetDataLine line = (TargetDataLine) AudioSystem.getLine(info);
            line.open(format);
            line.start();
            VoiceRecorder recorder = new VoiceRecorder(line, maxSeconds);
            recorder.thread.start();
            return recorder;
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
            return null;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private void capture() {
        byte[] buffer = new byte[2048];
        while (running && samples < maxSamples) {
            int read = line.read(buffer, 0, buffer.length);
            if (read <= 0) {
                break;
            }
            int usable = Math.min(read & ~1, (maxSamples - samples) * 2);
            int peak = 0;
            synchronized (pcm) {
                pcm.write(buffer, 0, usable);
            }
            for (int i = 0; i + 1 < usable; i += 2) {
                peak = Math.max(peak, Math.abs((short) ((buffer[i + 1] << 8) | (buffer[i] & 0xFF))));
            }
            level = Math.min(1f, peak / 20000f);
            samples += usable / 2;
        }
        running = false;
    }

    int millis() {
        return (int) (samples * 1000L / VoiceNoteCodec.SAMPLE_RATE);
    }

    float level() {
        return level;
    }

    /** La durée maximale est atteinte ou le micro s'est arrêté : plus rien ne s'ajoute. */
    boolean finished() {
        return !running;
    }

    /** Arrête et rend ce qui a été capturé. */
    short[] stop() {
        running = false;
        try {
            line.stop();
            line.close();
            thread.join(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        byte[] bytes;
        synchronized (pcm) {
            bytes = pcm.toByteArray();
        }
        short[] out = new short[bytes.length / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (short) ((bytes[2 * i + 1] << 8) | (bytes[2 * i] & 0xFF));
        }
        return out;
    }

    /** Arrête et jette. */
    void cancel() {
        stop();
    }
}
