package dev.oneforallsurvival.phone.photo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.photo.PhotoRules.Check;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Random;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** Les règles pures des photos : ce qu'un JPEG acceptable doit être, et le frein à l'envoi. */
class PhotoRulesTest {

    private static final int MAX = 1_572_864;
    private static final int MAX_W = 3_840;
    private static final int MAX_H = 2_160;

    @Test
    void unJpegDeLaBorneEstAccepteUnOctetDePlusEstRefuse() {
        assertEquals(Check.OK, PhotoRules.check(TestJpegs.jpegOfSize(MAX), MAX, MAX_W, MAX_H));
        assertEquals(Check.TOO_BIG, PhotoRules.check(TestJpegs.jpegOfSize(MAX + 1), MAX, MAX_W, MAX_H));
        assertEquals(Check.OK, PhotoRules.check(TestJpegs.jpegOfSize(MAX - 1), MAX, MAX_W, MAX_H));
    }

    @Test
    void videEtNulSontRefuses() {
        assertEquals(Check.EMPTY, PhotoRules.check(new byte[0], MAX, MAX_W, MAX_H));
        assertEquals(Check.EMPTY, PhotoRules.check(null, MAX, MAX_W, MAX_H));
    }

    @Test
    void lesDimensionsAuxBornesPassentAuDelaSontRefusees() {
        assertEquals(Check.OK, PhotoRules.check(TestJpegs.jpeg(MAX_W, MAX_H, 0), MAX, MAX_W, MAX_H));
        assertEquals(Check.OK, PhotoRules.check(TestJpegs.jpeg(640, 360, 0), MAX, MAX_W, MAX_H));
        assertEquals(Check.OK, PhotoRules.check(TestJpegs.jpeg(1, 1, 0), MAX, MAX_W, MAX_H));
        assertEquals(Check.BAD_SIZE, PhotoRules.check(TestJpegs.jpeg(MAX_W + 1, MAX_H, 0), MAX, MAX_W, MAX_H));
        assertEquals(Check.BAD_SIZE, PhotoRules.check(TestJpegs.jpeg(MAX_W, MAX_H + 1, 0), MAX, MAX_W, MAX_H));
        assertEquals(Check.BAD_SIZE, PhotoRules.check(TestJpegs.jpeg(0, 360, 0), MAX, MAX_W, MAX_H));
        assertEquals(Check.BAD_SIZE, PhotoRules.check(TestJpegs.jpeg(640, 0, 0), MAX, MAX_W, MAX_H));
        // En-tête menteur : 65 535 x 65 535 (la taille ne se lit jamais en signé).
        assertEquals(Check.BAD_SIZE, PhotoRules.check(TestJpegs.jpeg(65_535, 65_535, 0), MAX, MAX_W, MAX_H));
        assertEquals(Check.BAD_SIZE, PhotoRules.check(TestJpegs.jpeg(40_000, 360, 0), MAX, MAX_W, MAX_H));
    }

    @Test
    void lesPlafondsDeDimensionSontCeuxQuOnPasse() {
        // Un écran de 2560 x 1440 passe sous les plafonds par défaut, pas sous des plafonds 1920 x 1080.
        byte[] qhd = TestJpegs.jpeg(2560, 1440, 0);
        assertEquals(Check.OK, PhotoRules.check(qhd, MAX, MAX_W, MAX_H));
        assertEquals(Check.BAD_SIZE, PhotoRules.check(qhd, MAX, 1920, 1080));
        // Un seul côté dépassant suffit : ultra-large 3440 x 1440 sous une largeur de 3000.
        assertEquals(Check.BAD_SIZE, PhotoRules.check(TestJpegs.jpeg(3440, 1440, 0), MAX, 3000, 2160));
        assertEquals(Check.OK, PhotoRules.check(TestJpegs.jpeg(3000, 2160, 0), MAX, 3000, 2160));
    }

    @Test
    void lePlafondDOctetsEstCeluiQuOnPasse() {
        byte[] jpeg = TestJpegs.jpegOfSize(300_000);
        assertEquals(Check.OK, PhotoRules.check(jpeg, 300_000, MAX_W, MAX_H));
        assertEquals(Check.TOO_BIG, PhotoRules.check(jpeg, 299_999, MAX_W, MAX_H));
    }

    @Test
    void unFauxJpegEstRefuse() {
        assertEquals(Check.NOT_JPEG, PhotoRules.check("coucou, ceci n'est pas une image".getBytes(), MAX, MAX_W, MAX_H));
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 0};
        assertEquals(Check.NOT_JPEG, PhotoRules.check(png, MAX, MAX_W, MAX_H));
        assertEquals(Check.NOT_JPEG, PhotoRules.check(new byte[] {(byte) 0xFF}, MAX, MAX_W, MAX_H));
        assertEquals(Check.NOT_JPEG, PhotoRules.check(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, MAX, MAX_W, MAX_H));
    }

    @Test
    void unFichierTronqueEstRefuse() {
        byte[] full = TestJpegs.jpeg();
        // Sans le marqueur de fin.
        assertEquals(Check.NOT_JPEG, PhotoRules.check(Arrays.copyOf(full, full.length - 2), MAX, MAX_W, MAX_H));
        // Coupé en plein cadre de taille, mais terminé par un faux marqueur de fin.
        byte[] cut = Arrays.copyOf(full, 8);
        cut[6] = (byte) 0xFF;
        cut[7] = (byte) 0xD9;
        assertEquals(Check.UNREADABLE, PhotoRules.check(cut, MAX, MAX_W, MAX_H));
        // Début et fin, rien entre eux : pas de cadre de taille.
        assertEquals(Check.UNREADABLE, PhotoRules.check(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9}, MAX, MAX_W, MAX_H));
    }

    @Test
    void unSegmentQuiDepasseOuUneLongueurFolleEstIllisible() {
        byte[] lying = TestJpegs.jpeg();
        // Longueur du cadre de taille : 0xFFFF alors que le fichier ne la contient pas.
        lying[4] = (byte) 0xFF;
        lying[5] = (byte) 0xFF;
        assertEquals(Check.UNREADABLE, PhotoRules.check(lying, MAX, MAX_W, MAX_H));
        byte[] tooShort = TestJpegs.jpeg();
        tooShort[4] = 0;
        tooShort[5] = 5;
        assertEquals(Check.UNREADABLE, PhotoRules.check(tooShort, MAX, MAX_W, MAX_H));
        byte[] zero = TestJpegs.jpeg();
        zero[4] = 0;
        zero[5] = 0;
        assertEquals(Check.UNREADABLE, PhotoRules.check(zero, MAX, MAX_W, MAX_H));
    }

    @Test
    void uneVraieImageEncodeeParImageIoEstAcceptee() throws Exception {
        BufferedImage image = new BufferedImage(1920, 1080, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(7);
        for (int y = 0; y < 1080; y++) {
            for (int x = 0; x < 1920; x++) {
                image.setRGB(x, y, random.nextInt(0x1000000));
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "jpg", out));
        byte[] jpeg = out.toByteArray();
        assertEquals(Check.OK, PhotoRules.check(jpeg, 10_000_000, MAX_W, MAX_H));
        // La même image avec une borne plus basse que sa taille.
        assertEquals(Check.TOO_BIG, PhotoRules.check(jpeg, jpeg.length - 1, MAX_W, MAX_H));
        // Une image trop grande.
        BufferedImage big = new BufferedImage(MAX_W + 1, 360, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream bigOut = new ByteArrayOutputStream();
        ImageIO.write(big, "jpg", bigOut);
        assertEquals(Check.BAD_SIZE, PhotoRules.check(bigOut.toByteArray(), 10_000_000, MAX_W, MAX_H));
    }

    @Test
    void desOctetsAuHasardNeFontJamaisLeverUneException() {
        Random random = new Random(42);
        for (int i = 0; i < 5_000; i++) {
            byte[] junk = new byte[random.nextInt(200)];
            random.nextBytes(junk);
            if (junk.length > 4 && i % 2 == 0) {
                junk[0] = (byte) 0xFF;
                junk[1] = (byte) 0xD8;
                junk[junk.length - 2] = (byte) 0xFF;
                junk[junk.length - 1] = (byte) 0xD9;
            }
            PhotoRules.check(junk, MAX, MAX_W, MAX_H);
        }
    }

    @Test
    void leMorceauLaisseDeLaPlaceSousLaLimiteDuPaquet() {
        // 32 767 octets de charge au plus (lot T4, tâche 0, F1), au moins 2 Kio de marge pour le reste du paquet.
        assertTrue(PhotoRules.CHUNK_BYTES <= 32_767 - 2_048);
        assertEquals(30_000, PhotoRules.CHUNK_BYTES);
    }

    // ---------------------------------------------------------------------------------------------
    // Le frein
    // ---------------------------------------------------------------------------------------------

    @Test
    void leFreinLaisseSixPhotosParMinuteEtRefuseLaSeptieme() {
        PhotoRules.Throttle throttle = new PhotoRules.Throttle();
        UUID a = UUID.randomUUID();
        for (int i = 0; i < 6; i++) {
            assertTrue(throttle.allow(a, 1_000L, 6), "envoi " + i);
        }
        assertFalse(throttle.allow(a, 10_000L, 6));
        // Un refus ne compte pas : à la fin de la minute du premier envoi, une place revient.
        assertFalse(throttle.allow(a, 60_999L, 6));
        // Les six envois sont sortis de la fenêtre ensemble : six de plus passent, pas sept.
        for (int i = 0; i < 6; i++) {
            assertTrue(throttle.allow(a, 61_000L, 6), "envoi suivant " + i);
        }
        assertFalse(throttle.allow(a, 61_001L, 6));
    }

    @Test
    void leFreinEstParJoueur() {
        PhotoRules.Throttle throttle = new PhotoRules.Throttle();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        assertTrue(throttle.allow(a, 0, 1));
        assertFalse(throttle.allow(a, 1, 1));
        assertTrue(throttle.allow(b, 1, 1));
    }

    @Test
    void uneHorlogeQuiReculeOublieLeFrein() {
        PhotoRules.Throttle throttle = new PhotoRules.Throttle();
        UUID a = UUID.randomUUID();
        assertTrue(throttle.allow(a, 1_000_000, 1));
        assertFalse(throttle.allow(a, 1_000_100, 1));
        assertTrue(throttle.allow(a, 10, 1));
    }

    @Test
    void purgeOublieLesJoueursSortisDeLaFenetre() {
        PhotoRules.Throttle throttle = new PhotoRules.Throttle();
        throttle.allow(UUID.randomUUID(), 0, 6);
        throttle.allow(UUID.randomUUID(), 50_000, 6);
        assertEquals(2, throttle.tracked());
        throttle.purge(70_000);
        assertEquals(1, throttle.tracked());
        throttle.purge(200_000);
        assertEquals(0, throttle.tracked());
    }
}
