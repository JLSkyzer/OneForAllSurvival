package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** L'image envoyée à la page (lot T4, tâche 12) : réduite à 1 280 pixels, jamais agrandie, rapport conservé. */
class PageImageTest {

    private static byte[] jpeg(int w, int h) throws IOException {
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                image.setRGB(x, y, ((x * 255 / w) << 16) | ((y * 255 / h) << 8) | 0x40);
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", out);
        return out.toByteArray();
    }

    private static int[] taille(byte[] jpeg) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(jpeg));
        return new int[] {image.getWidth(), image.getHeight()};
    }

    @Test
    void uneImageDejaPetiteEtLegereEstRendueTelleQuelle() throws IOException {
        byte[] petite = jpeg(1280, 720);
        assertArrayEquals(petite, PageImage.forPage(petite).orElseThrow());
        byte[] mini = jpeg(640, 360);
        assertArrayEquals(mini, PageImage.forPage(mini).orElseThrow());
    }

    @ParameterizedTest(name = "{0} x {1} -> {2} x {3}")
    @CsvSource({"1920, 1080, 1280, 720", "2560, 1440, 1280, 720", "2560, 1080, 1280, 540", "3840, 2160, 1280, 720",
        "1080, 1920, 720, 1280"})
    void uneGrandeImageEstReduiteSansChangerSonRapport(int w, int h, int ew, int eh) throws IOException {
        byte[] reduite = PageImage.forPage(jpeg(w, h)).orElseThrow();
        assertArrayEquals(new int[] {ew, eh}, taille(reduite));
        assertTrue(reduite.length <= MediaBridgeMessages.MAX_IMAGE_BYTES);
    }

    @Test
    void ceQuiNeSeLitPasNeDonneRien() {
        assertTrue(PageImage.forPage(null).isEmpty());
        assertTrue(PageImage.forPage(new byte[0]).isEmpty());
        assertTrue(PageImage.forPage("pas une image".getBytes()).isEmpty());
    }

    @Test
    void laPageAccepteLaPlusGrosseImageQuElleRecoit() {
        assertEquals(1280, PageImage.MAX_SIDE);
    }
}
