package dev.oneforallsurvival.client.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Le repli navigateur du système : où la page est écrite, et quels identifiants sont refusés. */
class SystemBrowserFallbackTest {

    @Test
    void lePathEstDansLeDossierDeLecture(@TempDir Path dir) {
        Path p = SystemBrowserFallback.pathFor(dir, "MAT-004");
        assertEquals(dir.resolve("lostisland-lecture").resolve("MAT-004.html"), p);
    }

    @Test
    void identifiantsDangereuxRefuses(@TempDir Path dir) {
        for (String id : new String[] {"../x", "a/b", "a\\b", "..", "", null, "C:x", "a b", "x\n"}) {
            assertThrows(IllegalArgumentException.class, () -> SystemBrowserFallback.pathFor(dir, id), String.valueOf(id));
        }
    }

    @Test
    void ecritPuisVideLeDossier(@TempDir Path dir) throws IOException {
        Path p = SystemBrowserFallback.write(dir, "COM-001", "<!doctype html><p>é</p>");
        assertEquals("<!doctype html><p>é</p>", Files.readString(p, StandardCharsets.UTF_8));
        SystemBrowserFallback.clear(dir);
        assertTrue(Files.notExists(p));
        assertTrue(Files.isDirectory(dir.resolve("lostisland-lecture")));
    }
}
