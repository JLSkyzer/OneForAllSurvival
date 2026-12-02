package dev.oneforallsurvival.phone.client;

import dev.oneforallsurvival.phone.client.camera.JpegEncoder;
import dev.oneforallsurvival.phone.client.camera.PhotoFrame;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Optional;
import javax.imageio.ImageIO;

/**
 * L'image que la page du téléphone reçoit (lot T4, tâche 12), règle pure : une photo à la résolution de l'écran du
 * joueur (jusqu'à 3 840 x 2 160 par défaut) serait décodée en grand par Chromium pour chaque vignette de la galerie
 * (33 Mio de pixels pour une image 4K). La page est affichée sur 390 pixels CSS : elle reçoit donc l'image réduite à
 * {@value #MAX_SIDE} pixels au plus (côté le plus long, rapport conservé), recodée en JPEG sous
 * {@value MediaBridgeMessages#MAX_IMAGE_BYTES} octets. Une image déjà assez petite et assez légère est rendue telle
 * quelle. L'original reste intact dans le cache du client (le repli et la visionneuse de l'équipe le lisent en entier).
 * Décodage sur le fil appelant : un résultat par photo est gardé par l'écran.
 */
public final class PageImage {

    /** Le côté le plus long de l'image envoyée à la page. */
    public static final int MAX_SIDE = 1280;

    private PageImage() {}

    /** L'image à envoyer à la page, ou vide si le JPEG ne se lit pas ou ne tient pas même au plancher de qualité. */
    public static Optional<byte[]> forPage(byte[] jpeg) {
        if (jpeg == null || jpeg.length == 0) {
            return Optional.empty();
        }
        BufferedImage image;
        try {
            image = ImageIO.read(new ByteArrayInputStream(jpeg));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
        if (image == null) {
            return Optional.empty();
        }
        int w = image.getWidth();
        int h = image.getHeight();
        PhotoFrame.Size size = PhotoFrame.fit(w, h, MAX_SIDE, MAX_SIDE);
        if (size.empty()) {
            return Optional.empty();
        }
        if (size.width() == w && size.height() == h && jpeg.length <= MediaBridgeMessages.MAX_IMAGE_BYTES) {
            return Optional.of(jpeg);
        }
        int[] rgb = PhotoFrame.reduce(new PhotoFrame.Pixels() {
            @Override
            public int width() {
                return w;
            }

            @Override
            public int height() {
                return h;
            }

            @Override
            public int rgb(int x, int y) {
                return image.getRGB(x, y) & 0xFFFFFF;
            }
        }, size);
        if (rgb == null) {
            return Optional.empty();
        }
        return JpegEncoder.encode(rgb, size.width(), size.height(), MediaBridgeMessages.MAX_IMAGE_BYTES)
                .map(JpegEncoder.Encoded::jpeg);
    }
}
