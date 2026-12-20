package dev.oneforallsurvival.phone.vocal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VoiceNoteStoreTest {

    @TempDir
    Path dir;

    @Test
    void writesReadsAndDeletesByIdentifierOnly() {
        VoiceNoteStore store = new VoiceNoteStore(dir.resolve("voicenotes"));
        UUID id = UUID.randomUUID();
        byte[] blob = {1, 2, 3, 4};
        assertTrue(store.reserve(blob.length, 100));
        assertTrue(store.write(id, blob));
        assertTrue(store.exists(id));
        assertEquals(4, store.totalBytes());
        assertArrayEquals(blob, store.read(id, 100).orElseThrow());
        assertTrue(store.read(id, 3).isEmpty(), "plus gros que la borne de lecture");
        assertTrue(store.delete(id));
        assertFalse(store.exists(id));
        assertEquals(0, store.totalBytes());
        assertFalse(store.delete(id));
    }

    @Test
    void theTotalIsCappedAndAFailedReservationIsGivenBack() {
        VoiceNoteStore store = new VoiceNoteStore(dir);
        assertTrue(store.reserve(60, 100));
        assertFalse(store.reserve(60, 100), "au-delà du plafond");
        assertEquals(60, store.totalBytes());
        store.release(60);
        assertTrue(store.reserve(100, 100));
    }

    @Test
    void aNewStoreFindsTheFilesAndSweepsTemporaryOnes() throws Exception {
        VoiceNoteStore first = new VoiceNoteStore(dir);
        UUID id = UUID.randomUUID();
        first.reserve(3, 100);
        first.write(id, new byte[] {9, 9, 9});
        Files.write(dir.resolve(UUID.randomUUID() + ".vnote.tmp"), new byte[] {1});
        Files.write(dir.resolve("pas-un-id.vnote"), new byte[] {1});
        VoiceNoteStore second = new VoiceNoteStore(dir);
        assertEquals(java.util.Set.of(id), second.ids());
        assertEquals(3, second.totalBytes());
        try (var files = Files.list(dir)) {
            assertEquals(2, files.count(), "le fichier .tmp est parti, l'autre est ignoré");
        }
    }

    @Test
    void aNameThatIsNotAnIdentifierIsNeverRead() {
        assertEquals(null, VoiceNoteStore.idOf("../../etc.vnote"));
        assertEquals(null, VoiceNoteStore.idOf("AAAA.vnote"));
        UUID id = UUID.randomUUID();
        assertEquals(id, VoiceNoteStore.idOf(id + ".vnote"));
    }
}
