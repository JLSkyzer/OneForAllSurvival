package dev.oneforallsurvival.dev;

import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/**
 * Sonde du lot T4 (développement seulement, jamais empaquetée) : encodage JPEG par {@code javax.imageio} et lecture de
 * l'en-tête sans décoder l'image. Partagée par la sonde du client et celle du serveur ({@link SondeT4},
 * {@link SondeT4Serveur}) ; aucune classe du client de Minecraft ici.
 */
final class SondeT4Jpeg {
    static final int LARGEUR = 640;
    static final int HAUTEUR = 360;

    private SondeT4Jpeg() {}

    /** Recadrage 16:9 au centre puis réduction à 640 x 360 (moyenne de zone), en RVB sans alpha. */
    static BufferedImage reduire(BufferedImage src) {
        int l = src.getWidth();
        int h = src.getHeight();
        int cl = l;
        int ch = h;
        if (l * HAUTEUR > h * LARGEUR) {
            cl = h * LARGEUR / HAUTEUR; // trop large : on rogne les côtés
        } else {
            ch = l * HAUTEUR / LARGEUR; // trop haute : on rogne haut et bas
        }
        BufferedImage rogne = src.getSubimage((l - cl) / 2, (h - ch) / 2, cl, ch);
        Image petite = rogne.getScaledInstance(LARGEUR, HAUTEUR, Image.SCALE_AREA_AVERAGING);
        BufferedImage sortie = new BufferedImage(LARGEUR, HAUTEUR, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sortie.createGraphics();
        try {
            g.drawImage(petite, 0, 0, null);
        } finally {
            g.dispose();
        }
        return sortie;
    }

    /** JPEG de qualité {@code qualite} (0 à 1) d'une image RVB. */
    static byte[] encoder(BufferedImage rvb, float qualite) throws IOException {
        ImageWriter ecrivain = ImageIO.getImageWritersByFormatName("jpeg").next();
        try {
            ImageWriteParam p = ecrivain.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(qualite);
            ByteArrayOutputStream sortie = new ByteArrayOutputStream();
            try (MemoryCacheImageOutputStream flux = new MemoryCacheImageOutputStream(sortie)) {
                ecrivain.setOutput(flux);
                ecrivain.write(null, new IIOImage(rvb, null, null), p);
            }
            return sortie.toByteArray();
        } finally {
            ecrivain.dispose();
        }
    }

    /** Dimensions lues dans l'en-tête (lecteur ImageIO, sans décoder les pixels) : {largeur, hauteur}. */
    static int[] dimensions(byte[] jpeg) throws IOException {
        try (ImageInputStream flux = ImageIO.createImageInputStream(new ByteArrayInputStream(jpeg))) {
            ImageReader lecteur = ImageIO.getImageReaders(flux).next();
            try {
                lecteur.setInput(flux, true, true);
                return new int[] {lecteur.getWidth(0), lecteur.getHeight(0)};
            } finally {
                lecteur.dispose();
            }
        }
    }

    /** Dimensions lues à la main dans le premier marqueur SOF (0xC0 à 0xCF hors DHT, JPG, DAC), ou {@code null}. */
    static int[] dimensionsSof(byte[] j) {
        if (j.length < 4 || (j[0] & 0xFF) != 0xFF || (j[1] & 0xFF) != 0xD8) {
            return null;
        }
        int i = 2;
        while (i + 4 <= j.length) {
            if ((j[i] & 0xFF) != 0xFF) {
                return null;
            }
            int m = j[i + 1] & 0xFF;
            if (m == 0xFF) {
                i++;
                continue;
            }
            int taille = ((j[i + 2] & 0xFF) << 8) | (j[i + 3] & 0xFF);
            boolean sof = m >= 0xC0 && m <= 0xCF && m != 0xC4 && m != 0xC8 && m != 0xCC;
            if (sof) {
                if (i + 9 > j.length) {
                    return null;
                }
                int h = ((j[i + 5] & 0xFF) << 8) | (j[i + 6] & 0xFF);
                int l = ((j[i + 7] & 0xFF) << 8) | (j[i + 8] & 0xFF);
                return new int[] {l, h};
            }
            i += 2 + taille;
        }
        return null;
    }
}
