package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Les préférences du client : la caméra du monde est activée par défaut, le choix est gardé sur le disque, jamais d'exception. */
class PhoneClientPrefsTest {

    @TempDir
    Path temp;

    @Test
    void laCameraDuMondeEstActiveeParDefaut() {
        assertTrue(new PhoneClientPrefs(temp.resolve("absent.properties")).callWorld());
    }

    @Test
    void unFichierDeLAncienneVersionNeGardePasLEteint() throws Exception {
        // L'ancienne version écrivait « callWorld=false » (défaut éteint) : la clé neuve laisse le nouveau défaut s'appliquer.
        Path file = temp.resolve("ancien.properties");
        Files.writeString(file, "callWorld=false\n");
        assertTrue(new PhoneClientPrefs(file).callWorld(), "l'ancienne clé n'est plus lue");
        Files.writeString(file, "callWorld=true\n");
        assertTrue(new PhoneClientPrefs(file).callWorld());
    }

    @Test
    void leChoixDeCouperLaCameraSeGardeSousLaCleNeuve() throws Exception {
        Path file = temp.resolve("choix.properties");
        PhoneClientPrefs a = new PhoneClientPrefs(file);
        a.setCallWorld(false);
        assertFalse(new PhoneClientPrefs(file).callWorld(), "coupée par le joueur : elle le reste");
        String written = Files.readString(file);
        assertTrue(written.contains("callWorldCameraOn=false"), written);
        assertFalse(written.contains("callWorld="), "l'ancienne clé n'est pas réécrite : " + written);
    }

    @Test
    void sansChoixAucunFichierNEstEcrit() {
        Path file = temp.resolve("jamais.properties");
        new PhoneClientPrefs(file).callWorld();
        assertFalse(Files.exists(file), "le défaut n'est jamais écrit");
    }

    @Test
    void lAChoixSeGardeEtSeRelit() {
        Path file = temp.resolve("dossier").resolve("prefs.properties");
        PhoneClientPrefs a = new PhoneClientPrefs(file);
        assertFalse(a.toggleCallWorld(), "activée par défaut : la bascule la coupe");
        assertTrue(Files.isRegularFile(file));
        assertFalse(new PhoneClientPrefs(file).callWorld(), "relu par un autre lancement");
        assertTrue(a.toggleCallWorld());
        assertTrue(new PhoneClientPrefs(file).callWorld());
    }

    @Test
    void unFichierIllisibleOuUneValeurFausseRendentLeDefaut() throws Exception {
        Path file = temp.resolve("mauvais.properties");
        Files.writeString(file, "callWorldCameraOn=peut-etre\n");
        assertTrue(new PhoneClientPrefs(file).callWorld());
        Files.write(file, new byte[] {(byte) 0xFF, 0x5C, 0x75, 0x00});
        assertTrue(new PhoneClientPrefs(file).callWorld());
    }

    @Test
    void sansFichierLaValeurResteEnMemoire() {
        PhoneClientPrefs p = new PhoneClientPrefs(null);
        p.setCallWorld(false);
        assertEquals(false, p.callWorld());
    }
}
