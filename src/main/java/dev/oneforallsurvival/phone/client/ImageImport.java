package dev.oneforallsurvival.phone.client;

import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.client.camera.JpegEncoder;
import dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket;
import dev.oneforallsurvival.phone.photo.PhotoRules;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

/**
 * « Importer une image depuis le PC » du bouton « + » de Messages : une boîte de dialogue du système (tinyfd, déjà dans
 * les bibliothèques de Minecraft : rien à installer) fait choisir un fichier PNG, JPEG ou BMP ; l'image est lue, réduite
 * (côté le plus long au plus {@link #SIDES}) et recodée en JPEG sous {@code photoMaxBytes}, puis envoyée comme n'importe
 * quelle photo (mêmes plafonds du serveur : taille, dimensions, nombre, frein). Le fichier choisi est refusé au-delà de
 * {@value #MAX_FILE_BYTES} octets, avant même d'être lu. Tout se passe sur un fil à part ; rien n'est écrit sur le disque.
 */
final class ImageImport {

    static final long MAX_FILE_BYTES = 25L * 1024 * 1024;
    /** Les côtés essayés, du plus grand au plus petit, jusqu'à ce que le JPEG tienne sous la taille permise. */
    static final int[] SIDES = {1920, 1280, 800, 480};

    /** Ce que donne le choix : le JPEG prêt, ou la raison de l'échec (« CANCEL » : fenêtre fermée sans choix). */
    record Result(@Nullable byte[] jpeg, String reason) {
        static Result ok(byte[] jpeg) {
            return new Result(jpeg, "");
        }

        static Result fail(String reason) {
            return new Result(null, reason);
        }
    }

    private ImageImport() {}

    /** Les dimensions réduites pour que le côté le plus long ne dépasse pas {@code maxSide} ; jamais agrandi, jamais nul. */
    static int[] fit(int width, int height, int maxSide) {
        int longest = Math.max(width, height);
        if (longest <= maxSide) {
            return new int[] {Math.max(1, width), Math.max(1, height)};
        }
        double ratio = (double) maxSide / longest;
        return new int[] {Math.max(1, (int) Math.round(width * ratio)), Math.max(1, (int) Math.round(height * ratio))};
    }

    /** Les paquets d'un envoi complet de cette image (comme une photo, sans selfie). */
    static List<PhoneMediaUploadPacket> packets(int session, int upload, byte[] jpeg) {
        int total = (jpeg.length + PhotoRules.CHUNK_BYTES - 1) / PhotoRules.CHUNK_BYTES;
        List<PhoneMediaUploadPacket> out = new ArrayList<>(total + 2);
        out.add(PhoneMediaUploadPacket.begin(session, upload, jpeg.length, false));
        for (int i = 0; i < total; i++) {
            int from = i * PhotoRules.CHUNK_BYTES;
            int to = Math.min(jpeg.length, from + PhotoRules.CHUNK_BYTES);
            byte[] part = new byte[to - from];
            System.arraycopy(jpeg, from, part, 0, part.length);
            out.add(PhoneMediaUploadPacket.chunk(session, upload, i, total, part));
        }
        out.add(PhoneMediaUploadPacket.end(session, upload));
        return out;
    }

    /** Ouvre la boîte de choix sur un fil à part et rend le résultat à {@code done} (sur ce même fil). */
    static void pick(Consumer<Result> done) {
        Thread t = new Thread(() -> {
            Result r;
            try {
                r = choose();
            } catch (Throwable e) {
                // Pas de boîte de dialogue disponible (bibliothèque native absente, système sans interface).
                r = Result.fail("NO_DIALOG");
            }
            done.accept(r);
        }, "oneforallsurvival-import-image");
        t.setDaemon(true);
        t.start();
    }

    private static Result choose() throws IOException {
        String path;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer filters = stack.mallocPointer(5);
            for (String pattern : new String[] {"*.png", "*.jpg", "*.jpeg", "*.bmp", "*.gif"}) {
                filters.put(stack.UTF8(pattern));
            }
            filters.flip();
            path = TinyFileDialogs.tinyfd_openFileDialog("Choisir une image", "", filters,
                    "Images (png, jpg, bmp, gif)", false);
        }
        if (path == null || path.isEmpty()) {
            return Result.fail("CANCEL");
        }
        File file = new File(path);
        if (!file.isFile()) {
            return Result.fail("UNREADABLE");
        }
        if (file.length() > MAX_FILE_BYTES) {
            return Result.fail("FILE_TOO_BIG");
        }
        BufferedImage source = ImageIO.read(Files.newInputStream(file.toPath()));
        if (source == null) {
            return Result.fail("UNREADABLE");
        }
        int max = PhoneConfig.photoMaxBytes();
        for (int side : SIDES) {
            int[] size = fit(source.getWidth(), source.getHeight(), side);
            BufferedImage flat = new BufferedImage(size[0], size[1], BufferedImage.TYPE_INT_RGB);
            Graphics2D g = flat.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, size[0], size[1]);
                g.drawImage(source, 0, 0, size[0], size[1], null);
            } finally {
                g.dispose();
            }
            int[] rgb = flat.getRGB(0, 0, size[0], size[1], null, 0, size[0]);
            Optional<JpegEncoder.Encoded> jpeg = JpegEncoder.encode(rgb, size[0], size[1], max);
            if (jpeg.isPresent()) {
                return Result.ok(jpeg.get().jpeg());
            }
        }
        return Result.fail("TOO_BIG");
    }
}
