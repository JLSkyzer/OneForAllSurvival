package dev.oneforallsurvival.phone.client.camera;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Optional;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/**
 * L'encodeur JPEG de la capture (lot T4, tâche 5) : essaie la qualité de départ ({@value #START_QUALITY}) puis la baisse
 * par pas de {@value #STEP} jusqu'à ce que l'image tienne sous la taille permise (plafond réglable {@code photoMaxBytes}),
 * sans descendre sous le plancher ({@value #FLOOR_QUALITY}) ; une image qui ne tient pas même au plancher n'est pas
 * rendue. Les tailles mesurées à la résolution de l'écran sont dans {@code docs/verifications/lot-t4.md} (tâche 12).
 * Tourne sur un fil à part.
 */
public final class JpegEncoder {

    public static final float START_QUALITY = 0.9f;
    public static final float FLOOR_QUALITY = 0.4f;
    public static final float STEP = 0.1f;

    private JpegEncoder() {}

    /** L'image encodée et la qualité qui l'a fait tenir. */
    public record Encoded(byte[] jpeg, float quality) {
        /** Taille seulement, jamais l'image. */
        @Override
        public String toString() {
            return "Encoded[bytes=" + jpeg.length + ", quality=" + quality + "]";
        }
    }

    /** Une passe d'encodage à une qualité donnée (remplaçable par un faux dans les essais). */
    @FunctionalInterface
    public interface Writer {
        byte[] write(int[] rgb, int width, int height, float quality) throws IOException;
    }

    /** Le vrai encodeur : {@code javax.imageio}, JPEG de ligne de base. */
    public static byte[] imageIo(int[] rgb, int width, int height, float quality) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, width, height, rgb, 0, width);
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try {
            ImageWriteParam params = writer.getDefaultWriteParam();
            params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            params.setCompressionQuality(quality);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (MemoryCacheImageOutputStream stream = new MemoryCacheImageOutputStream(out)) {
                writer.setOutput(stream);
                writer.write(null, new IIOImage(image, null, null), params);
            }
            return out.toByteArray();
        } finally {
            writer.dispose();
        }
    }

    /** Les qualités essayées, de la meilleure au plancher. */
    public static float[] qualities() {
        int steps = Math.round((START_QUALITY - FLOOR_QUALITY) / STEP);
        float[] q = new float[steps + 1];
        for (int i = 0; i <= steps; i++) {
            q[i] = Math.round((START_QUALITY - i * STEP) * 10f) / 10f;
        }
        return q;
    }

    /**
     * Encode {@code rgb} ({@code width} x {@code height}) à la meilleure qualité qui tient sous {@code maxBytes} ; vide
     * si même le plancher dépasse (ou si l'encodeur échoue).
     */
    public static Optional<Encoded> encode(int[] rgb, int width, int height, int maxBytes) {
        return encode(rgb, width, height, maxBytes, JpegEncoder::imageIo);
    }

    public static Optional<Encoded> encode(int[] rgb, int width, int height, int maxBytes, Writer writer) {
        if (rgb == null || maxBytes <= 0) {
            return Optional.empty();
        }
        for (float quality : qualities()) {
            byte[] jpeg;
            try {
                jpeg = writer.write(rgb, width, height, quality);
            } catch (IOException | RuntimeException e) {
                return Optional.empty();
            }
            if (jpeg != null && jpeg.length > 0 && jpeg.length <= maxBytes) {
                return Optional.of(new Encoded(jpeg, quality));
            }
        }
        return Optional.empty();
    }
}
