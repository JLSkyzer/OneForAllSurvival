package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Les préférences du client : éteintes par défaut, gardées sur le disque, jamais d'exception. */
class PhoneClientPrefsTest {

    @TempDir
    Path temp;

    @Test
    void laCameraDuMondeEstEteinteParDefaut() {
        assertFalse(new PhoneClientPrefs(temp.resolve("absent.properties")).callWorld());
    }

    @Test
    void lAChoixSeGardeEtSeRelit() {
        Path file = temp.resolve("dossier").resolve("prefs.properties");
        PhoneClientPrefs a = new PhoneClientPrefs(file);
        assertTrue(a.toggleCallWorld());
        assertTrue(Files.isRegularFile(file));
        assertTrue(new PhoneClientPrefs(file).callWorld(), "relu par un autre lancement");
        assertFalse(a.toggleCallWorld());
        assertFalse(new PhoneClientPrefs(file).callWorld());
    }

    @Test
    void unFichierIllisibleOuUneValeurFausseRendentLeDefaut() throws Exception {
        Path file = temp.resolve("mauvais.properties");
        Files.writeString(file, "callWorld=peut-etre\n");
        assertFalse(new PhoneClientPrefs(file).callWorld());
        Files.write(file, new byte[] {(byte) 0xFF, 0x5C, 0x75, 0x00});
        assertFalse(new PhoneClientPrefs(file).callWorld());
    }

    @Test
    void sansFichierLaValeurResteEnMemoire() {
        PhoneClientPrefs p = new PhoneClientPrefs(null);
        p.setCallWorld(true);
        assertEquals(true, p.callWorld());
    }
}
