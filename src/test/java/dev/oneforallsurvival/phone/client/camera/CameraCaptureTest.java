package dev.oneforallsurvival.phone.client.camera;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket;
import dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket.Part;
import dev.oneforallsurvival.phone.photo.PhotoRules;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * La capture du lot T4, tâche 5, côté règles pures : cadrage 16:9 et réduction à 640 x 360, boucle de qualité du JPEG
 * (de 0,9 à 0,4, sous 64 Kio), découpage en morceaux de 30 000 octets, transitions du viseur.
 */
class CameraCaptureTest {

    private static final int MAX = 65_536;

    // --- Cadrage -----------------------------------------------------------------------------------------------------

    @ParameterizedTest(name = "{0} x {1} -> {2},{3} {4} x {5}")
    @CsvSource({
        "1280, 720, 0, 0, 1280, 720",
        "1920, 1080, 0, 0, 1920, 1080",
        "1000, 720, 0, 79, 1000, 562",
        "2560, 1080, 320, 0, 1920, 1080",
        "640, 360, 0, 0, 640, 360",
        "100, 100, 0, 22, 100, 56"})
    void leCadrageEstLePlusGrandSeizeNeuviemeCentre(int w, int h, int x, int y, int cw, int ch) {
        PhotoFrame.Crop c = PhotoFrame.crop(w, h);
        assertEquals(new PhotoFrame.Crop(x, y, cw, ch), c);
        assertTrue(c.x() >= 0 && c.y() >= 0 && c.x() + c.width() <= w && c.y() + c.height() <= h);
        // 16:9 à un pixel près (arrondi vers le bas)
        assertTrue(Math.abs(c.width() * 9 - c.height() * 16) <= 16, "pas du 16:9 : " + c);
    }

    @Test
    void uneImageSansSurfaceNAPasDeCadre() {
        assertEquals(new PhotoFrame.Crop(0, 0, 0, 0), PhotoFrame.crop(0, 720));
        assertEquals(new PhotoFrame.Crop(0, 0, 0, 0), PhotoFrame.crop(1280, -3));
    }

    @Test
    void laReductionMoyenneLaZoneEtGardeLesBords() {
        // 1280 x 720 : chaque pixel de sortie est la moyenne d'un carré de 2 x 2 ; colonne gauche rouge, droite bleue.
        int w = 1280;
        int h = 720;
        int[] rgb = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                rgb[y * w + x] = x < w / 2 ? 0xFF0000 : 0x0000FF;
            }
        }
        int[] out = PhotoFrame.reduce(PhotoFrame.of(rgb, w, h));
        assertEquals(PhotoFrame.WIDTH * PhotoFrame.HEIGHT, out.length);
        assertEquals(0xFF0000, out[0]);
        assertEquals(0x0000FF, out[PhotoFrame.WIDTH - 1]);
        assertEquals(0xFF0000, out[(PhotoFrame.HEIGHT - 1) * PhotoFrame.WIDTH + 319]);
        assertEquals(0x0000FF, out[(PhotoFrame.HEIGHT - 1) * PhotoFrame.WIDTH + 320]);
        // une moyenne : damier noir et blanc -> gris
        int[] damier = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                damier[y * w + x] = ((x + y) & 1) == 0 ? 0xFFFFFF : 0x000000;
            }
        }
        assertEquals(0x7F7F7F, PhotoFrame.reduce(PhotoFrame.of(damier, w, h))[1000] & 0xFFFFFF);
    }

    @Test
    void uneImageTropHauteEstRogneeEnHautEtEnBas() {
        // 640 x 720 : on garde 640 x 360 au milieu ; la bande du haut (jaune) et du bas (verte) n'y sont plus.
        int w = 640;
        int h = 720;
        int[] rgb = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                rgb[y * w + x] = y < 180 ? 0xFFFF00 : y >= 540 ? 0x00FF00 : 0x123456;
            }
        }
        int[] out = PhotoFrame.reduce(PhotoFrame.of(rgb, w, h));
        for (int p : out) {
            assertEquals(0x123456, p);
        }
    }

    @Test
    void uneImageAuDessousDeLaCibleSEtireSansSortirDuTableau() {
        int[] rgb = new int[320 * 180];
        java.util.Arrays.fill(rgb, 0xABCDEF);
        int[] out = PhotoFrame.reduce(PhotoFrame.of(rgb, 320, 180));
        assertEquals(PhotoFrame.WIDTH * PhotoFrame.HEIGHT, out.length);
        assertEquals(0xABCDEF, out[out.length - 1]);
        assertNull(PhotoFrame.reduce(new PhotoFrame.Pixels() {
            @Override
            public int width() {
                return 0;
            }

            @Override
            public int height() {
                return 10;
            }

            @Override
            public int rgb(int x, int y) {
                return 0;
            }
        }));
        assertThrows(IllegalArgumentException.class, () -> PhotoFrame.of(new int[5], 2, 2));
    }

    // --- JPEG --------------------------------------------------------------------------------------------------------

    private static int[] scene() {
        // Un dégradé et quelques formes : proche d'une vraie scène, bien sous 64 Kio dès 0,9.
        int[] rgb = new int[PhotoFrame.WIDTH * PhotoFrame.HEIGHT];
        for (int y = 0; y < PhotoFrame.HEIGHT; y++) {
            for (int x = 0; x < PhotoFrame.WIDTH; x++) {
                int r = x * 255 / PhotoFrame.WIDTH;
                int g = y * 255 / PhotoFrame.HEIGHT;
                int b = ((x / 40 + y / 40) & 1) == 0 ? 200 : 60;
                rgb[y * PhotoFrame.WIDTH + x] = (r << 16) | (g << 8) | b;
            }
        }
        return rgb;
    }

    private static int[] bruit(long graine) {
        Random hasard = new Random(graine);
        int[] rgb = new int[PhotoFrame.WIDTH * PhotoFrame.HEIGHT];
        for (int i = 0; i < rgb.length; i++) {
            rgb[i] = hasard.nextInt(0x1000000);
        }
        return rgb;
    }

    @Test
    void lesQualitesVontDeNeufDixiemesAQuatreDixiemes() {
        assertArrayEquals(new float[] {0.9f, 0.8f, 0.7f, 0.6f, 0.5f, 0.4f}, JpegEncoder.qualities());
    }

    @Test
    void uneSceneLegereGardeLaQualiteDeDepartEtLeJpegEstValide() {
        Optional<JpegEncoder.Encoded> e = JpegEncoder.encode(scene(), MAX);
        assertTrue(e.isPresent());
        assertEquals(0.9f, e.get().quality());
        assertTrue(e.get().jpeg().length <= MAX);
        assertEquals(PhotoRules.Check.OK, PhotoRules.check(e.get().jpeg(), MAX), "le serveur doit l'accepter");
    }

    @Test
    void laQualiteDescendJusquAATenirSousLaBorne() {
        // Un faux encodeur dont la taille décroît avec la qualité : 0,9 -> 90 000 octets, 0,8 -> 80 000, ... 0,5 -> 50 000.
        List<Float> essais = new ArrayList<>();
        JpegEncoder.Writer faux = (rgb, w, h, q) -> {
            essais.add(q);
            return new byte[Math.round(q * 100_000)];
        };
        Optional<JpegEncoder.Encoded> e = JpegEncoder.encode(new int[4], 2, 2, 65_536, faux);
        assertTrue(e.isPresent());
        assertEquals(0.6f, e.get().quality(), "0,6 -> 60 000 octets, la première qui tient");
        assertEquals(List.of(0.9f, 0.8f, 0.7f, 0.6f), essais, "pas de passe de plus que nécessaire");
    }

    @Test
    void uneImageQuiNeTientPasAuPlancherNEstPasRendue() {
        List<Float> essais = new ArrayList<>();
        JpegEncoder.Writer lourd = (rgb, w, h, q) -> {
            essais.add(q);
            return new byte[70_000];
        };
        assertTrue(JpegEncoder.encode(new int[4], 2, 2, 65_536, lourd).isEmpty());
        assertEquals(6, essais.size());
        assertEquals(0.4f, essais.get(5), "le plancher est essayé, pas en dessous");
        // Du vrai bruit ne tient pas sous 64 Kio, même à 0,4.
        assertTrue(JpegEncoder.encode(bruit(1), MAX).isEmpty());
    }

    @Test
    void unEncodeurEnPanneOuUneBorneNulleNeRendentRien() {
        assertTrue(JpegEncoder.encode(new int[4], 2, 2, 65_536, (r, w, h, q) -> {
            throw new java.io.IOException("panne");
        }).isEmpty());
        assertTrue(JpegEncoder.encode(scene(), 0).isEmpty());
        assertTrue(JpegEncoder.encode(null, MAX).isEmpty());
    }

    @Test
    void laBornePileEstAcceptee() {
        Optional<JpegEncoder.Encoded> e = JpegEncoder.encode(new int[4], 2, 2, 1000, (r, w, h, q) -> new byte[1000]);
        assertTrue(e.isPresent());
        assertEquals(0.9f, e.get().quality());
        assertTrue(JpegEncoder.encode(new int[4], 2, 2, 999, (r, w, h, q) -> new byte[1000]).isEmpty());
    }

    @Test
    void leToStringNeMontreAucunOctet() {
        String s = new JpegEncoder.Encoded(new byte[] {1, 2, 3}, 0.7f).toString();
        assertTrue(s.contains("bytes=3") && !s.contains("[B@") && !s.contains("1, 2"), s);
    }

    // --- Découpage ---------------------------------------------------------------------------------------------------

    private static byte[] octets(int n) {
        byte[] b = new byte[n];
        for (int i = 0; i < n; i++) {
            b[i] = (byte) (i * 31 + 7);
        }
        return b;
    }

    @ParameterizedTest(name = "{0} octets -> {1} morceaux")
    @CsvSource({"1, 1", "29999, 1", "30000, 1", "30001, 2", "60000, 2", "60001, 3", "65536, 3"})
    void leDecoupageFaitDesMorceauxDeTrenteMilleOctetsEtLeResteAlaFin(int n, int morceaux) {
        byte[] jpeg = octets(n);
        List<PhoneMediaUploadPacket> p = PhotoUploader.packets(7, 42, jpeg, true);
        assertEquals(morceaux + 2, p.size());
        assertEquals(Part.BEGIN, p.get(0).part());
        assertEquals(n, p.get(0).bytes());
        assertEquals(morceaux, p.get(0).total());
        assertTrue(p.get(0).selfie());
        assertEquals(Part.END, p.get(p.size() - 1).part());
        ByteArrayOutputStream bout = new ByteArrayOutputStream();
        for (int i = 0; i < morceaux; i++) {
            PhoneMediaUploadPacket c = p.get(i + 1);
            assertEquals(Part.CHUNK, c.part());
            assertEquals(i, c.index());
            assertEquals(morceaux, c.total());
            assertEquals(7, c.session());
            assertEquals(42, c.upload());
            assertTrue(c.data().length <= PhotoRules.CHUNK_BYTES);
            if (i < morceaux - 1) {
                assertEquals(PhotoRules.CHUNK_BYTES, c.data().length, "seul le dernier est plus court");
            }
            bout.write(c.data(), 0, c.data().length);
        }
        assertArrayEquals(jpeg, bout.toByteArray(), "remis bout à bout, identique");
    }

    @Test
    void uneImageVideOuTropGrosseNeFaitAucunPaquet() {
        assertTrue(PhotoUploader.packets(1, 1, new byte[0], false).isEmpty());
        assertTrue(PhotoUploader.packets(1, 1, null, false).isEmpty());
        assertTrue(PhotoUploader.packets(1, 1, new byte[PhoneMediaUploadPacket.MAX_BYTES + 1], false).isEmpty());
        // 64 morceaux au plus : au-delà, rien (la lecture du serveur refuserait le BEGIN)
        assertTrue(PhotoUploader.packets(1, 1, new byte[PhotoRules.CHUNK_BYTES * 64 + 1], false).isEmpty());
        assertFalse(PhotoUploader.packets(1, 1, new byte[PhotoRules.CHUNK_BYTES * 34], false).isEmpty());
    }

    @Test
    void lePlusGrosEnvoiDeLaCaptureTientEnTroisMorceaux() {
        assertEquals(3 + 2, PhotoUploader.packets(1, 1, new byte[MAX], false).size());
    }

    @Test
    void lesPaquetsNeMontrentAucunOctetDansLeurToString() {
        for (PhoneMediaUploadPacket p : PhotoUploader.packets(1, 2, octets(40_000), false)) {
            assertFalse(p.toString().contains("[B@"), p.toString());
        }
    }

    // --- Le viseur ---------------------------------------------------------------------------------------------------

    @Test
    void leViseurSOuvreUneFoisEtSeFerme() {
        CameraMode m = new CameraMode();
        assertFalse(m.active());
        assertTrue(m.enter(5, false, 1000));
        assertTrue(m.active());
        assertEquals(5, m.session());
        assertFalse(m.enter(6, true, 1100), "un seul viseur à la fois");
        assertEquals(5, m.session());
        assertFalse(m.selfie());
        m.exit();
        assertFalse(m.active());
        m.exit(); // sans effet
        assertTrue(m.enter(6, true, 2000));
        assertTrue(m.selfie());
    }

    @Test
    void leSelfieSeBasculeSeulementViseurOuvert() {
        CameraMode m = new CameraMode();
        assertFalse(m.toggleSelfie());
        m.enter(1, false, 0);
        assertTrue(m.toggleSelfie());
        assertTrue(m.selfie());
        assertTrue(m.toggleSelfie());
        assertFalse(m.selfie());
    }

    @Test
    void leDeclencheurRefuseLOccupeEtLeTropTot() {
        CameraMode m = new CameraMode();
        assertEquals(CameraMode.Shot.INACTIVE, m.trigger(0));
        m.enter(1, false, 0);
        assertEquals(CameraMode.Shot.TAKEN, m.trigger(10_000));
        assertEquals(CameraMode.Shot.BUSY, m.trigger(10_050), "la photo se prépare");
        m.done();
        assertEquals(CameraMode.Shot.TOO_SOON, m.trigger(10_000 + CameraMode.MIN_GAP_MILLIS - 1));
        assertEquals(CameraMode.Shot.TAKEN, m.trigger(10_000 + CameraMode.MIN_GAP_MILLIS));
    }

    @Test
    void leViseurExpireACinqMinutesPile() {
        CameraMode m = new CameraMode();
        assertFalse(m.expired(10_000_000), "fermé : jamais expiré");
        m.enter(1, false, 1_000);
        assertFalse(m.expired(1_000 + CameraMode.MAX_MILLIS - 1));
        assertTrue(m.expired(1_000 + CameraMode.MAX_MILLIS));
        assertEquals(300_000L, CameraMode.MAX_MILLIS);
    }

    @Test
    void sortirLibereLeDeclencheur() {
        CameraMode m = new CameraMode();
        m.enter(1, false, 0);
        assertEquals(CameraMode.Shot.TAKEN, m.trigger(5_000));
        m.exit();
        assertFalse(m.busy());
        m.enter(2, false, 6_000);
        assertEquals(CameraMode.Shot.TOO_SOON, m.trigger(5_100), "le frein suit le temps, pas le viseur");
        assertEquals(CameraMode.Shot.TAKEN, m.trigger(6_000));
    }
}
