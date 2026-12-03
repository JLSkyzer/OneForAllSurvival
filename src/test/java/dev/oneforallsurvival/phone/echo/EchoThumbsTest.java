package dev.oneforallsurvival.phone.echo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Random;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** La vignette d'une photo : réduite à la largeur voulue, jamais agrandie, sous le plafond d'octets, JPEG lisible. */
class EchoThumbsTest {

    private static byte[] jpeg(int w, int h, long seed) throws IOException {
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(seed);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                // Un dégradé bruité : proche d'une vraie photo, difficile à comprimer.
                int base = (x * 255 / w) << 16 | (y * 255 / h) << 8 | 128;
                image.setRGB(x, y, base ^ (random.nextInt(24) * 0x010101));
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", out);
        return out.toByteArray();
    }

    private static BufferedImage read(byte[] jpeg) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(jpeg));
    }

    @Test
    void uneGrandePhotoSeReduitALaLargeurVoulueEnGardantLesProportions() throws IOException {
        BufferedImage v = read(EchoThumbs.make(jpeg(1920, 1080, 1), 480, 49_152));
        assertEquals(480, v.getWidth());
        assertEquals(270, v.getHeight(), 1, "16 : 9 gardé à un pixel près");
    }

    @Test
    void uneTresGrandePhotoSeDecodeSousEchantillonneEtSeReduitDeMemeFacon() throws IOException {
        byte[] out = EchoThumbs.make(jpeg(3840, 2160, 2), 480, 49_152);
        BufferedImage v = read(out);
        assertEquals(480, v.getWidth());
        assertEquals(270, v.getHeight(), 1);
        assertTrue(out.length <= 49_152, "taille : " + out.length);
    }

    @Test
    void uneVignetteTientSousLePlafondEtLaQualiteBaissePourCela() throws IOException {
        byte[] grosse = EchoThumbs.make(jpeg(1280, 720, 3), 480, 49_152);
        byte[] serree = EchoThumbs.make(jpeg(1280, 720, 3), 480, 9_000);
        assertTrue(grosse.length <= 49_152);
        assertTrue(serree.length <= 9_000, "sous 9 000 octets : " + serree.length);
        assertTrue(serree.length < grosse.length);
    }

    @Test
    void unePetitePhotoNEstJamaisAgrandie() throws IOException {
        BufferedImage v = read(EchoThumbs.make(jpeg(320, 240, 4), 480, 49_152));
        assertEquals(320, v.getWidth());
        assertEquals(240, v.getHeight());
    }

    @Test
    void uneImageIllisibleOuInconnueEstRefusee() {
        assertThrows(IOException.class, () -> EchoThumbs.make(new byte[] {1, 2, 3, 4}, 480, 49_152));
        assertThrows(IOException.class, () -> EchoThumbs.make(new byte[0], 480, 49_152));
        assertThrows(IOException.class, () -> EchoThumbs.make("pas une image".getBytes(), 480, 49_152));
    }

    @Test
    void unPlafondImpossibleEstRefuseAuLieuDEcrireUneVignetteTropLourde() {
        assertThrows(IOException.class, () -> EchoThumbs.make(jpeg(1280, 720, 5), 480, 10));
    }
}
