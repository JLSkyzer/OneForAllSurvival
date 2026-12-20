package dev.oneforallsurvival.phone.client.camera;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * La prise d'images réduites de la vue du joueur, pour les vidéos et la caméra d'appel (comme {@link PhotoCapture} pour les
 * photos). Chaque usage a sa case ({@link Slot}) : une seule demande à la fois par case, plusieurs cases peuvent attendre
 * la même image du monde. Au stade {@code AFTER_LEVEL} de l'image qui suit (le monde est rendu, ni la main ni l'interface
 * ne le sont : le téléphone tenu n'est jamais dans l'image), le tampon principal est lu une fois ; la réduction et
 * l'encodage JPEG se font sur un fil à part, le résultat revient au fil principal. Rien n'est écrit sur le disque ni
 * journalisé de l'image.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class FrameGrab {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-camera");
    static final long TIMEOUT_MILLIS = 3000L;

    /** Une image prise : le JPEG et sa taille. */
    public record Frame(byte[] jpeg, int width, int height) {
        @Override
        public String toString() {
            return "Frame[" + width + "x" + height + ", " + jpeg.length + " octets]";
        }
    }

    private record Pending(Consumer<Optional<Frame>> done, int maxBytes, int maxWidth, int maxHeight, long since) {}

    /** La case d'un usage. */
    public static final class Slot {
        private volatile Pending pending;

        /** Demande une image : {@code done} la reçoit (vide si la prise échoue) sur le fil principal. */
        public void request(int maxBytes, int maxWidth, int maxHeight, Consumer<Optional<Frame>> done) {
            pending = new Pending(done, maxBytes, maxWidth, maxHeight, System.currentTimeMillis());
        }

        public boolean waiting() {
            return pending != null;
        }

        /** Oublie la demande en attente ; son rappel n'est pas appelé. */
        public void cancel() {
            pending = null;
        }
    }

    private static final List<Slot> SLOTS = new CopyOnWriteArrayList<>();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread t = new Thread(task, "oneforallsurvival-frame-grab");
        t.setDaemon(true);
        return t;
    });

    private FrameGrab() {}

    public static Slot slot() {
        Slot slot = new Slot();
        SLOTS.add(slot);
        return slot;
    }

    /** Chaque tic du client : une demande restée sans stade de rendu échoue (le monde ne se rend pas, par exemple). */
    public static void tick() {
        long now = System.currentTimeMillis();
        for (Slot slot : SLOTS) {
            Pending p = slot.pending;
            if (p != null && now - p.since() > TIMEOUT_MILLIS) {
                slot.pending = null;
                p.done().accept(Optional.empty());
            }
        }
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        List<Pending> taken = new java.util.ArrayList<>(2);
        for (Slot slot : SLOTS) {
            Pending p = slot.pending;
            if (p != null) {
                slot.pending = null;
                taken.add(p);
            }
        }
        if (taken.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        NativeImage image;
        try {
            image = Screenshot.takeScreenshot(mc.getMainRenderTarget());
        } catch (RuntimeException e) {
            LOG.warn("[appareil-photo] lecture du tampon refusée : {}", e.toString());
            for (Pending p : taken) {
                mc.execute(() -> p.done().accept(Optional.empty()));
            }
            return;
        }
        WORKER.execute(() -> {
            try {
                for (Pending p : taken) {
                    Optional<Frame> frame = encode(image, p);
                    mc.execute(() -> p.done().accept(frame));
                }
            } finally {
                image.close();
            }
        });
    }

    private static Optional<Frame> encode(NativeImage image, Pending p) {
        try {
            PhotoFrame.Size size = PhotoFrame.fit(image.getWidth(), image.getHeight(), p.maxWidth(), p.maxHeight());
            int[] rgb = PhotoFrame.reduce(new PhotoFrame.Pixels() {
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
                    int px = image.getPixelRGBA(x, y);
                    return ((px & 0xFF) << 16) | (px & 0xFF00) | ((px >> 16) & 0xFF);
                }
            }, size);
            if (rgb == null) {
                return Optional.empty();
            }
            return JpegEncoder.encode(rgb, size.width(), size.height(), p.maxBytes())
                    .map(e -> new Frame(e.jpeg(), size.width(), size.height()));
        } catch (RuntimeException e) {
            LOG.warn("[appareil-photo] image réduite ratée : {}", e.toString());
            return Optional.empty();
        }
    }
}
