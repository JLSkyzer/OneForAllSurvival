package dev.oneforallsurvival.phone.client.camera;

import dev.oneforallsurvival.phone.photo.VideoContainer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Une prise de vidéo, règle pure (le temps et les images sont donnés) : cadence fixe ({@link FramePacer}), durée au plus
 * {@code maxSeconds}, taille au plus {@code maxBytes}. Chaque image reçoit un budget d'octets (la part qui lui revient du
 * total) que l'encodeur JPEG respecte ; la prise s'arrête d'elle-même quand le temps ou la place est épuisé
 * ({@link End}), ou sur demande. Toutes les images ont la taille de la première (une image d'une autre taille, fenêtre
 * redimensionnée, est jetée). Le résultat est un {@link VideoContainer} ; aucune image n'est écrite ailleurs qu'en mémoire.
 */
public final class VideoRecording {

    /** Pourquoi la prise est finie. */
    public enum End { NONE, STOPPED, TIME, SIZE }

    /** Octets réservés à l'en-tête du conteneur (le segment de commentaire). */
    static final int OVERHEAD = 128;
    /** Une vidéo plus courte que cela n'en est pas une. */
    public static final int MIN_FRAMES = 2;

    private final int fps;
    private final long maxMillis;
    private final int maxBytes;
    private final FramePacer pacer;
    private final List<byte[]> frames = new ArrayList<>();
    private boolean recording;
    private long startedAt;
    private int bytes;
    private int width;
    private int height;
    private End end = End.NONE;

    public VideoRecording(int fps, int maxSeconds, int maxBytes) {
        this.fps = Math.max(1, Math.min(VideoContainer.MAX_FPS, fps));
        this.maxMillis = Math.max(1, maxSeconds) * 1000L;
        this.maxBytes = Math.max(OVERHEAD + 1024, maxBytes);
        this.pacer = new FramePacer(this.fps);
    }

    public void start(long nowMillis) {
        frames.clear();
        bytes = 0;
        width = 0;
        height = 0;
        end = End.NONE;
        recording = true;
        startedAt = nowMillis;
        pacer.reset();
    }

    public boolean recording() {
        return recording;
    }

    public End end() {
        return end;
    }

    public int fps() {
        return fps;
    }

    public int frameCount() {
        return frames.size();
    }

    public int bytes() {
        return bytes;
    }

    public long elapsedMillis(long nowMillis) {
        return recording ? Math.max(0L, nowMillis - startedAt) : 0L;
    }

    public long remainingMillis(long nowMillis) {
        return recording ? Math.max(0L, maxMillis - elapsedMillis(nowMillis)) : 0L;
    }

    /** Les octets qu'une image peut peser : la part du total, sans dépasser ce qu'il reste. */
    public int frameBudget() {
        long frameCount = Math.max(1L, fps * (maxMillis / 1000L));
        int share = (int) Math.max(2048L, (maxBytes - OVERHEAD) / frameCount);
        return Math.max(1024, Math.min(share, maxBytes - OVERHEAD - bytes));
    }

    /**
     * À appeler à chaque tic : arrête la prise quand le temps ou la place est épuisé (rend alors la raison), sinon
     * {@link End#NONE}. La place est épuisée quand il ne reste plus de quoi loger une image minimale.
     */
    public End check(long nowMillis) {
        if (!recording) {
            return end;
        }
        if (elapsedMillis(nowMillis) >= maxMillis) {
            return finish(End.TIME);
        }
        if (maxBytes - OVERHEAD - bytes < 2048) {
            return finish(End.SIZE);
        }
        return End.NONE;
    }

    /** Une image est-elle due (prise lancée par {@link #captureStarted}) ? */
    public boolean frameDue(long nowMillis) {
        return recording && pacer.due(nowMillis);
    }

    public void captureStarted(long nowMillis) {
        pacer.started(nowMillis);
    }

    /** La capture est revenue sans image (échec) : la suivante repart à son heure. */
    public void captureFailed() {
        pacer.finished();
    }

    /** Une image encodée est revenue. Vrai si elle est gardée ; jetée si la prise est finie, hors budget ou d'une autre taille. */
    public boolean add(byte[] jpeg, int imageWidth, int imageHeight) {
        pacer.finished();
        if (!recording || jpeg == null || jpeg.length == 0 || jpeg.length > maxBytes - OVERHEAD - bytes) {
            return false;
        }
        if (frames.isEmpty()) {
            width = imageWidth;
            height = imageHeight;
        } else if (imageWidth != width || imageHeight != height) {
            return false;
        }
        frames.add(jpeg);
        bytes += jpeg.length;
        return true;
    }

    /** Arrêt demandé par le joueur. */
    public End stop() {
        return recording ? finish(End.STOPPED) : end;
    }

    private End finish(End why) {
        recording = false;
        end = why;
        return why;
    }

    /** La vidéo faite ; vide s'il y a moins de {@value #MIN_FRAMES} images. */
    public Optional<byte[]> build() {
        if (recording || frames.size() < MIN_FRAMES) {
            return Optional.empty();
        }
        return Optional.of(VideoContainer.build(frames, fps, width, height));
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }
}
