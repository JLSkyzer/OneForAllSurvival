package dev.oneforallsurvival.phone.client.camera;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * La capture d'une photo (lot T4, tâche 5). Au stade {@code AFTER_LEVEL} de l'image qui suit la demande (le monde est
 * rendu, ni la main ni l'interface ne le sont encore : tâche 0, F2), le tampon principal est lu : c'est la seule chose
 * qui reste sur le fil de rendu (4 à 7 ms mesurés). La réduction (seulement si l'écran dépasse les plafonds {@code photoMaxWidth} x
 * {@code photoMaxHeight}) et l'encodage JPEG (qualité 0,9 descendant jusqu'à 0,4 pour tenir sous {@code photoMaxBytes})
 * se font sur un fil à part ; le résultat revient au fil
 * principal du client par {@link Minecraft#execute}. Rien n'est écrit sur le disque du client, rien n'est journalisé de
 * l'image (tailles seulement). Une demande qui n'a pas son stade au bout de {@value #TIMEOUT_MILLIS} ms échoue.
 *
 * <p>Fil de rendu et fil principal du client : une seule demande à la fois ({@link CameraMode#trigger}).
 */
public final class PhotoCapture {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-camera");
    static final long TIMEOUT_MILLIS = 3000L;

    private record Pending(Consumer<Optional<byte[]>> done, int maxBytes, int maxWidth, int maxHeight, long since) {}

    private static volatile Pending pending;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread t = new Thread(task, "oneforallsurvival-photo-capture");
        t.setDaemon(true);
        return t;
    });

    private PhotoCapture() {}

    /**
     * Demande une photo : l'image qui suit est lue au stade {@code AFTER_LEVEL}. {@code done} reçoit le JPEG (vide si la
     * lecture, la réduction ou l'encodage échoue, ou si l'image ne tient pas sous {@code maxBytes}) sur le fil principal.
     */
    public static void request(int maxBytes, int maxWidth, int maxHeight, Consumer<Optional<byte[]>> done) {
        pending = new Pending(done, maxBytes, maxWidth, maxHeight, System.currentTimeMillis());
    }

    /** Une demande est-elle en attente de son stade ? */
    public static boolean waiting() {
        return pending != null;
    }

    /** Oublie la demande en attente (sortie du viseur, déconnexion) ; son rappel n'est pas appelé. */
    public static void cancel() {
        pending = null;
    }

    /** Chaque tic du client : une demande restée sans stade échoue (le monde ne se rend pas, par exemple). */
    public static void tick() {
        Pending p = pending;
        if (p != null && System.currentTimeMillis() - p.since() > TIMEOUT_MILLIS) {
            pending = null;
            LOG.warn("[appareil-photo] capture sans stade de rendu depuis {} ms : abandonnée", TIMEOUT_MILLIS);
            p.done().accept(Optional.empty());
        }
    }

    /** Au stade {@code AFTER_LEVEL} : lit le tampon, confie le reste au fil à part. */
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        Pending p = pending;
        if (p == null) {
            return;
        }
        pending = null;
        Minecraft mc = Minecraft.getInstance();
        NativeImage image;
        long t0 = System.nanoTime();
        try {
            image = Screenshot.takeScreenshot(mc.getMainRenderTarget());
        } catch (RuntimeException e) {
            LOG.warn("[appareil-photo] lecture du tampon refusée : {}", e.toString());
            mc.execute(() -> p.done().accept(Optional.empty()));
            return;
        }
        double readMs = (System.nanoTime() - t0) / 1e6;
        WORKER.execute(() -> {
            Optional<byte[]> jpeg = Optional.empty();
            long t1 = System.nanoTime();
            try {
                PhotoFrame.Size size = PhotoFrame.fit(image.getWidth(), image.getHeight(), p.maxWidth(), p.maxHeight());
                int[] rgb = PhotoFrame.reduce(new NativePixels(image), size);
                if (rgb != null) {
                    Optional<JpegEncoder.Encoded> encoded = JpegEncoder.encode(rgb, size.width(), size.height(), p.maxBytes());
                    jpeg = encoded.map(JpegEncoder.Encoded::jpeg);
                    LOG.info("[appareil-photo] tampon {}x{} lu en {} ms ; photo {}x{}, encodée en {} ms : {}",
                            image.getWidth(), image.getHeight(), String.format(java.util.Locale.ROOT, "%.1f", readMs), size.width(), size.height(),
                            String.format(java.util.Locale.ROOT, "%.1f", (System.nanoTime() - t1) / 1e6),
                            encoded.map(JpegEncoder.Encoded::toString).orElse("trop lourde, abandonnée"));
                }
            } catch (RuntimeException e) {
                LOG.warn("[appareil-photo] capture ratée : {}", e.toString());
            } finally {
                image.close();
            }
            Optional<byte[]> result = jpeg;
            mc.execute(() -> p.done().accept(result));
        });
    }

    /** Les pixels du tampon du jeu (octets R, V, B, A dans cet ordre) comme source de {@link PhotoFrame}. */
    private static final class NativePixels implements PhotoFrame.Pixels {
        private final NativeImage image;

        NativePixels(NativeImage image) {
            this.image = image;
        }

        @Override
        public int width() {
            return image.getWidth();
        }

        @Override
        public int height() {
            return image.getHeight();
        }

        @Override
        public int rgb(int x, int y) {
            int p = image.getPixelRGBA(x, y);
            return ((p & 0xFF) << 16) | (p & 0xFF00) | ((p >> 16) & 0xFF);
        }
    }
}
