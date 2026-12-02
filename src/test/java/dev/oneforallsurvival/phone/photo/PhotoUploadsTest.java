package dev.oneforallsurvival.phone.photo;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.photo.PhotoUploads.Result;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** L'assembleur des envois de photos (lot T4, tâche 3) : ordre, trous, doublons, bornes, un envoi par joueur, délai. */
class PhotoUploadsTest {

    private static final int CHUNK = PhotoRules.CHUNK_BYTES;
    private static final int MAX = 65_536;
    private static final UUID ALICE = UUID.randomUUID();
    private static final UUID BOB = UUID.randomUUID();

    private final PhotoUploads uploads = new PhotoUploads(() -> MAX);

    private static byte[] image(int n) {
        byte[] out = new byte[n];
        for (int i = 0; i < n; i++) {
            out[i] = (byte) (i * 31 + 7);
        }
        return out;
    }

    private static byte[] part(byte[] image, int index) {
        int from = index * CHUNK;
        return Arrays.copyOfRange(image, from, Math.min(image.length, from + CHUNK));
    }

    private boolean begin(UUID player, int upload, int bytes) {
        return uploads.begin(player, upload, bytes, PhotoUploads.totalFor(bytes), false, 0).isPresent();
    }

    @Test
    void lImageSeReassembleDansLOrdreEtRessortIdentique() {
        byte[] image = image(CHUNK * 2 + 1234);
        assertTrue(begin(ALICE, 7, image.length));
        for (int i = 0; i < 3; i++) {
            assertEquals(Result.OK, uploads.chunk(ALICE, 7, i, part(image, i), i));
        }
        Optional<byte[]> out = uploads.end(ALICE, 7);
        assertTrue(out.isPresent());
        assertArrayEquals(image, out.get());
        assertEquals(0, uploads.inProgress());
        assertEquals(0, uploads.reservedBytes());
    }

    @Test
    void uneImageQuiTientEnUnSeulMorceauPasse() {
        byte[] image = image(CHUNK - 5);
        assertTrue(begin(ALICE, 1, image.length));
        assertEquals(Result.OK, uploads.chunk(ALICE, 1, 0, image, 1));
        assertArrayEquals(image, uploads.end(ALICE, 1).orElseThrow());
    }

    @Test
    void deuxMorceauxPleinsSansReste() {
        byte[] image = image(CHUNK * 2);
        assertEquals(2, PhotoUploads.totalFor(image.length));
        assertTrue(begin(ALICE, 1, image.length));
        assertEquals(Result.OK, uploads.chunk(ALICE, 1, 0, part(image, 0), 1));
        assertEquals(Result.OK, uploads.chunk(ALICE, 1, 1, part(image, 1), 2));
        assertArrayEquals(image, uploads.end(ALICE, 1).orElseThrow());
    }

    @Test
    void unMorceauHorsOrdreJetteTout() {
        byte[] image = image(CHUNK * 2 + 10);
        assertTrue(begin(ALICE, 1, image.length));
        assertEquals(Result.OUT_OF_ORDER, uploads.chunk(ALICE, 1, 1, part(image, 1), 1));
        assertEquals(0, uploads.inProgress());
        assertTrue(uploads.end(ALICE, 1).isEmpty());
    }

    @Test
    void unDoublonJetteTout() {
        byte[] image = image(CHUNK * 2 + 10);
        assertTrue(begin(ALICE, 1, image.length));
        assertEquals(Result.OK, uploads.chunk(ALICE, 1, 0, part(image, 0), 1));
        assertEquals(Result.OUT_OF_ORDER, uploads.chunk(ALICE, 1, 0, part(image, 0), 2));
        assertEquals(0, uploads.inProgress());
    }

    @Test
    void unMorceauManquantEmpecheLaFin() {
        byte[] image = image(CHUNK * 2 + 10);
        assertTrue(begin(ALICE, 1, image.length));
        assertEquals(Result.OK, uploads.chunk(ALICE, 1, 0, part(image, 0), 1));
        assertEquals(Result.OK, uploads.chunk(ALICE, 1, 1, part(image, 1), 2));
        // Le dernier morceau manque : la fin ne rend rien et l'envoi est retiré.
        assertTrue(uploads.end(ALICE, 1).isEmpty());
        assertEquals(0, uploads.inProgress());
    }

    @Test
    void unMorceauTropPetitOuUnResteFauxJetteTout() {
        byte[] image = image(CHUNK * 2 + 10);
        assertTrue(begin(ALICE, 1, image.length));
        assertEquals(Result.BAD_SIZE, uploads.chunk(ALICE, 1, 0, new byte[CHUNK - 1], 1));
        assertEquals(0, uploads.inProgress());
        assertTrue(begin(ALICE, 2, image.length));
        assertEquals(Result.OK, uploads.chunk(ALICE, 2, 0, part(image, 0), 1));
        assertEquals(Result.OK, uploads.chunk(ALICE, 2, 1, part(image, 1), 1));
        // Le dernier doit être le reste exact : un octet de trop dépasse la taille annoncée.
        assertEquals(Result.BAD_SIZE, uploads.chunk(ALICE, 2, 2, new byte[11], 1));
        assertEquals(0, uploads.inProgress());
    }

    @Test
    void unMorceauAuDelaDuTotalEstRefuse() {
        byte[] image = image(CHUNK + 10);
        assertTrue(begin(ALICE, 1, image.length));
        assertEquals(Result.OK, uploads.chunk(ALICE, 1, 0, part(image, 0), 1));
        assertEquals(Result.OK, uploads.chunk(ALICE, 1, 1, part(image, 1), 1));
        // Tous les morceaux sont là : un de plus est hors ordre (rang égal au total).
        assertEquals(Result.OUT_OF_ORDER, uploads.chunk(ALICE, 1, 2, new byte[10], 1));
        assertEquals(0, uploads.inProgress());
    }

    @Test
    void unTotalMenteurOuUneTailleHorsBorneNOuvrePasLEnvoi() {
        assertFalse(uploads.begin(ALICE, 1, CHUNK * 2, 1, false, 0).isPresent());
        assertFalse(uploads.begin(ALICE, 1, CHUNK, 5, false, 0).isPresent());
        assertFalse(uploads.begin(ALICE, 1, 0, 0, false, 0).isPresent());
        assertFalse(uploads.begin(ALICE, 1, -5, 0, false, 0).isPresent());
        assertFalse(uploads.begin(ALICE, 1, MAX + 1, PhotoUploads.totalFor(MAX + 1), false, 0).isPresent());
        assertEquals(0, uploads.inProgress());
        assertEquals(0, uploads.reservedBytes());
        assertTrue(uploads.begin(ALICE, 1, MAX, PhotoUploads.totalFor(MAX), false, 0).isPresent());
    }

    @Test
    void unSecondEnvoiDuMemeJoueurEstRefuseEtLePremierResteIntact() {
        byte[] image = image(CHUNK + 5);
        assertTrue(begin(ALICE, 1, image.length));
        assertEquals(Result.OK, uploads.chunk(ALICE, 1, 0, part(image, 0), 1));
        assertFalse(begin(ALICE, 2, 100));
        assertEquals(1, uploads.inProgress());
        assertEquals(Result.OK, uploads.chunk(ALICE, 1, 1, part(image, 1), 2));
        assertArrayEquals(image, uploads.end(ALICE, 1).orElseThrow());
    }

    @Test
    void deuxJoueursEnvoientEnMemeTempsSansSeMelanger() {
        byte[] a = image(CHUNK + 100);
        byte[] b = image(CHUNK + 200);
        b[0] = 42;
        assertTrue(begin(ALICE, 1, a.length));
        assertTrue(begin(BOB, 1, b.length));
        assertEquals(Result.OK, uploads.chunk(ALICE, 1, 0, part(a, 0), 1));
        assertEquals(Result.OK, uploads.chunk(BOB, 1, 0, part(b, 0), 1));
        assertEquals(Result.OK, uploads.chunk(BOB, 1, 1, part(b, 1), 2));
        assertEquals(Result.OK, uploads.chunk(ALICE, 1, 1, part(a, 1), 2));
        assertArrayEquals(a, uploads.end(ALICE, 1).orElseThrow());
        assertArrayEquals(b, uploads.end(BOB, 1).orElseThrow());
    }

    @Test
    void unAutreNumeroDEnvoiJetteLEnvoi() {
        byte[] image = image(CHUNK + 5);
        assertTrue(begin(ALICE, 1, image.length));
        assertEquals(Result.WRONG_UPLOAD, uploads.chunk(ALICE, 2, 0, part(image, 0), 1));
        assertEquals(0, uploads.inProgress());
        assertEquals(Result.NO_UPLOAD, uploads.chunk(BOB, 1, 0, part(image, 0), 1));
    }

    @Test
    void laFinSousUnAutreNumeroNeRendRien() {
        byte[] image = image(10);
        assertTrue(begin(ALICE, 1, image.length));
        assertEquals(Result.OK, uploads.chunk(ALICE, 1, 0, image, 1));
        assertTrue(uploads.end(ALICE, 9).isEmpty());
        assertEquals(0, uploads.inProgress());
    }

    @Test
    void lAnnulationJetteLEnvoiDeCeNumeroSeulement() {
        assertTrue(begin(ALICE, 1, 100));
        assertFalse(uploads.cancel(ALICE, 2));
        assertEquals(1, uploads.inProgress());
        assertTrue(uploads.cancel(ALICE, 1));
        assertEquals(0, uploads.inProgress());
        assertFalse(uploads.cancel(ALICE, 1));
        assertTrue(begin(ALICE, 3, 100));
    }

    @Test
    void unEnvoiSansMorceauPendantTrenteSecondesEstAbandonneALaBorneExacte() {
        assertTrue(uploads.begin(ALICE, 1, 100, 1, false, 1_000).isPresent());
        assertTrue(uploads.begin(BOB, 4, 100, 1, false, 1_300).isPresent());
        // À un tic de la borne : rien.
        assertTrue(uploads.expired(1_000 + PhotoUploads.TIMEOUT_TICKS - 1).isEmpty());
        // À la borne exacte : le premier part, avec son numéro.
        List<PhotoUploads.Dropped> dropped = uploads.expired(1_000 + PhotoUploads.TIMEOUT_TICKS);
        assertEquals(List.of(new PhotoUploads.Dropped(ALICE, 1)), dropped);
        assertEquals(1, uploads.inProgress());
        assertTrue(uploads.begin(ALICE, 2, 100, 1, false, 1_600).isPresent());
        // Le second part à son tour.
        assertEquals(List.of(new PhotoUploads.Dropped(BOB, 4)), uploads.expired(1_300 + PhotoUploads.TIMEOUT_TICKS));
    }

    @Test
    void unMorceauRemetLeDelaiAZero() {
        byte[] image = image(CHUNK + 5);
        assertTrue(uploads.begin(ALICE, 1, image.length, 2, false, 0).isPresent());
        assertEquals(Result.OK, uploads.chunk(ALICE, 1, 0, part(image, 0), 500));
        assertTrue(uploads.expired(500 + PhotoUploads.TIMEOUT_TICKS - 1).isEmpty());
        assertEquals(1, uploads.expired(500 + PhotoUploads.TIMEOUT_TICKS).size());
    }

    @Test
    void lesEnvoisJetesRendentLaMemoire() {
        for (int i = 0; i < 20; i++) {
            UUID p = UUID.randomUUID();
            assertTrue(uploads.begin(p, 1, MAX, PhotoUploads.totalFor(MAX), false, 0).isPresent());
        }
        assertEquals(20L * MAX, uploads.reservedBytes());
        uploads.clear();
        assertEquals(0, uploads.reservedBytes());
        assertTrue(begin(ALICE, 1, 100));
        uploads.drop(ALICE);
        assertEquals(0, uploads.reservedBytes());
    }

    @Test
    void laMemoireParJoueurNeDepasseJamaisLePlafond() {
        assertTrue(uploads.begin(ALICE, 1, MAX, PhotoUploads.totalFor(MAX), false, 0).isPresent());
        // Un second envoi refusé ne réserve rien de plus.
        assertFalse(uploads.begin(ALICE, 2, MAX, PhotoUploads.totalFor(MAX), false, 0).isPresent());
        assertEquals(MAX, uploads.reservedBytes());
    }

    @Test
    void leSelfieAnnonceAuDebutEstGardePourLaFinEtLeDescriptifNeDitRienDuJoueur() {
        assertTrue(uploads.begin(ALICE, 1, 100, 1, true, 0).isPresent());
        assertTrue(uploads.pending(ALICE).orElseThrow().selfie());
        assertFalse(uploads.pending(ALICE).orElseThrow().toString().contains(ALICE.toString()));
    }
}
