package dev.oneforallsurvival.phone.photo;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Les fichiers de photos, dans un dossier temporaire à l'essai. */
class PhotoFilesTest {

    @TempDir
    Path temp;

    private PhotoFiles files() {
        return new PhotoFiles(temp.resolve("oneforallsurvival").resolve("photos"));
    }

    @Test
    void ecrireRelireSupprimer() throws IOException {
        PhotoFiles files = files();
        UUID id = UUID.randomUUID();
        byte[] data = TestJpegs.jpegOfSize(5_000);
        files.write(id, data);
        assertArrayEquals(data, files.read(id, 65_536).orElseThrow());
        assertEquals(Set.of(id), files.present());
        assertTrue(files.delete(id));
        assertTrue(files.read(id, 65_536).isEmpty());
        assertFalse(files.delete(id), "supprimer deux fois ne fait rien");
        assertTrue(files.present().isEmpty());
    }

    @Test
    void leNomVientDeLIdentifiantJamaisDUnNomRecu() throws IOException {
        PhotoFiles files = files();
        UUID id = UUID.randomUUID();
        files.write(id, TestJpegs.jpeg());
        assertEquals(id + ".jpg", files.pathOf(id).getFileName().toString());
        assertTrue(files.pathOf(id).startsWith(files.directory()));
    }

    @Test
    void ecrireSansLaisserDeFichierTemporaire() throws IOException {
        PhotoFiles files = files();
        UUID id = UUID.randomUUID();
        files.write(id, TestJpegs.jpeg());
        files.write(id, TestJpegs.jpegOfSize(2_000));
        try (var stream = Files.list(files.directory())) {
            assertEquals(1, stream.count(), "un seul fichier : le renommage a remplacé");
        }
        assertEquals(2_000, files.read(id, 65_536).orElseThrow().length);
    }

    @Test
    void unTemporaireRestantNEstPasUnePhotoEtSeNettoie() throws IOException {
        PhotoFiles files = files();
        UUID id = UUID.randomUUID();
        Files.createDirectories(files.directory());
        Files.write(files.directory().resolve(id + ".jpg.tmp"), new byte[] {1, 2, 3});
        assertTrue(files.present().isEmpty());
        assertTrue(files.read(id, 65_536).isEmpty());
        assertEquals(1, files.deleteTemporaries());
        assertEquals(0, files.deleteTemporaries());
    }

    @Test
    void unFichierOrphelinEstTrouveEtLesNomsEtrangersIgnores() throws IOException {
        PhotoFiles files = files();
        UUID orphan = UUID.randomUUID();
        files.write(orphan, TestJpegs.jpeg());
        Files.write(files.directory().resolve("photo.jpg"), new byte[] {1});
        Files.write(files.directory().resolve("1-2-3-4-5.jpg"), new byte[] {1});
        Files.write(files.directory().resolve(UUID.randomUUID().toString().toUpperCase() + ".jpg"), new byte[] {1});
        Files.write(files.directory().resolve("notes.txt"), new byte[] {1});
        assertEquals(Set.of(orphan), files.present());
    }

    @Test
    void uneLectureAuDelaDeLaBorneOuDUnDossierAbsentRendVide() throws IOException {
        PhotoFiles files = files();
        assertTrue(files.present().isEmpty(), "dossier absent");
        assertTrue(files.read(UUID.randomUUID(), 10).isEmpty());
        UUID id = UUID.randomUUID();
        files.write(id, TestJpegs.jpegOfSize(5_000));
        assertTrue(files.read(id, 4_999).isEmpty());
        assertTrue(files.read(id, 5_000).isPresent());
    }
}
