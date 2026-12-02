package dev.oneforallsurvival.phone.photo.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.photo.PhotoRules;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Le cache des images du client (lot T4, tâche 4) : borne, éviction de la moins récente, oubli. */
class PhotoCacheTest {

    private static byte[] image(int n, int graine) {
        byte[] out = new byte[n];
        java.util.Arrays.fill(out, (byte) graine);
        return out;
    }

    @Test
    void uneImageRangeeSeRelitIdentique() {
        PhotoCache cache = new PhotoCache(1_000);
        UUID id = UUID.randomUUID();
        assertTrue(cache.put(id, image(300, 7)));
        assertArrayEquals(image(300, 7), cache.get(id));
        assertEquals(300, cache.bytes());
        assertEquals(1, cache.size());
    }

    @Test
    void laBorneEstEnOctetsEtLaMoinsRecemmentLueEstEvincee() {
        PhotoCache cache = new PhotoCache(1_000);
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        cache.put(a, image(400, 1));
        cache.put(b, image(400, 2));
        // a est relue : b devient la moins récente.
        assertNotNull(cache.get(a));
        cache.put(c, image(400, 3));
        assertTrue(cache.contains(a));
        assertFalse(cache.contains(b), "la moins récemment lue part la première");
        assertTrue(cache.contains(c));
        assertEquals(800, cache.bytes());
        assertTrue(cache.bytes() <= 1_000);
    }

    private static void assertNotNull(Object o) {
        org.junit.jupiter.api.Assertions.assertNotNull(o);
    }

    @Test
    void uneImagePlusGrosseQueToutLeCacheNEntrePasEtNeVidePasLesAutres() {
        PhotoCache cache = new PhotoCache(1_000);
        UUID petite = UUID.randomUUID();
        cache.put(petite, image(100, 1));
        assertFalse(cache.put(UUID.randomUUID(), image(1_001, 2)));
        assertTrue(cache.contains(petite));
        assertEquals(100, cache.bytes());
        assertFalse(cache.put(UUID.randomUUID(), new byte[0]));
        assertFalse(cache.put(UUID.randomUUID(), null));
    }

    @Test
    void remplacerUneImageNeCompteQueLaNouvelle() {
        PhotoCache cache = new PhotoCache(1_000);
        UUID a = UUID.randomUUID();
        cache.put(a, image(400, 1));
        cache.put(a, image(100, 2));
        assertEquals(100, cache.bytes());
        assertEquals(1, cache.size());
        assertArrayEquals(image(100, 2), cache.get(a));
    }

    @Test
    void oublierUnePhotoEtToutVideLaMemoire() {
        PhotoCache cache = new PhotoCache(1_000);
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        cache.put(a, image(100, 1));
        cache.put(b, image(200, 2));
        cache.forget(a);
        assertNull(cache.get(a));
        assertEquals(200, cache.bytes());
        cache.forget(a);
        assertEquals(200, cache.bytes(), "oublier deux fois ne compte pas deux fois");
        cache.clear();
        assertEquals(0, cache.bytes());
        assertEquals(0, cache.size());
    }

    @Test
    void laBorneDuJeuEstDeSoixanteQuatreMioEtTientSoixanteQuatrePhotosDUnMio() {
        PhotoCache cache = new PhotoCache();
        assertEquals(64L * 1024 * 1024, PhotoCache.DEFAULT_MAX_BYTES);
        // Tâche 12 : une photo à la résolution de l'écran pèse jusqu'à photoMaxBytes (1 Mio par défaut).
        for (int i = 0; i < 100; i++) {
            cache.put(UUID.randomUUID(), image(1_048_576, i));
        }
        assertTrue(cache.bytes() <= PhotoCache.DEFAULT_MAX_BYTES);
        assertEquals(64, cache.size(), "64 photos de 1 Mio tiennent dans 64 Mio");
    }

    @Test
    void leDownloadReassembleDansLOrdreEtRefuseLeReste() {
        byte[] image = image(PhotoRules.CHUNK_BYTES * 2 + 17, 9);
        PhotoDownload ok = new PhotoDownload();
        assertEquals(PhotoDownload.Result.MORE, ok.accept(0, 3, java.util.Arrays.copyOfRange(image, 0, PhotoRules.CHUNK_BYTES)));
        assertEquals(PhotoDownload.Result.MORE, ok.accept(1, 3, java.util.Arrays.copyOfRange(image, PhotoRules.CHUNK_BYTES, 2 * PhotoRules.CHUNK_BYTES)));
        assertNull(ok.image(), "pas fini");
        assertEquals(PhotoDownload.Result.DONE, ok.accept(2, 3, java.util.Arrays.copyOfRange(image, 2 * PhotoRules.CHUNK_BYTES, image.length)));
        assertArrayEquals(image, ok.image());

        // Hors ordre, doublon, total qui change, morceau plein trop court au milieu, morceau trop gros : tout est rejeté.
        PhotoDownload horsOrdre = new PhotoDownload();
        assertEquals(PhotoDownload.Result.BAD, horsOrdre.accept(1, 3, new byte[PhotoRules.CHUNK_BYTES]));
        assertNull(horsOrdre.image());
        assertEquals(PhotoDownload.Result.BAD, horsOrdre.accept(0, 3, new byte[PhotoRules.CHUNK_BYTES]),
                "une fois rejetée, l'image le reste");
        PhotoDownload doublon = new PhotoDownload();
        doublon.accept(0, 3, new byte[PhotoRules.CHUNK_BYTES]);
        assertEquals(PhotoDownload.Result.BAD, doublon.accept(0, 3, new byte[PhotoRules.CHUNK_BYTES]));
        PhotoDownload total = new PhotoDownload();
        total.accept(0, 3, new byte[PhotoRules.CHUNK_BYTES]);
        assertEquals(PhotoDownload.Result.BAD, total.accept(1, 4, new byte[PhotoRules.CHUNK_BYTES]));
        PhotoDownload court = new PhotoDownload();
        assertEquals(PhotoDownload.Result.BAD, court.accept(0, 3, new byte[PhotoRules.CHUNK_BYTES - 1]));
        PhotoDownload gros = new PhotoDownload();
        assertEquals(PhotoDownload.Result.BAD, gros.accept(0, 1, new byte[PhotoRules.CHUNK_BYTES + 1]));
        PhotoDownload vide = new PhotoDownload();
        assertEquals(PhotoDownload.Result.BAD, vide.accept(0, 1, new byte[0]));
        PhotoDownload trop = new PhotoDownload();
        assertEquals(PhotoDownload.Result.BAD, trop.accept(0, 1000, new byte[10]));
    }
}
