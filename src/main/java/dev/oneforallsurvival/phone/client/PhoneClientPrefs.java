package dev.oneforallsurvival.phone.client;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Les préférences du téléphone propres à ce client (jamais envoyées au serveur), dans un petit fichier de propriétés du
 * dossier {@code config}. Pour l'instant une seule : {@code callWorldCameraOn} (« Caméra : voir le monde »), ACTIVÉE par
 * défaut : caméra d'appel allumée, l'interlocuteur voit le monde autour de soi ; le joueur la coupe dans l'écran d'appel.
 * Seul son choix est écrit (jamais le défaut) et la clé est neuve : l'ancienne clé {@code callWorld}, écrite par la
 * version où le défaut était « éteinte », n'est plus lue, pour que le nouveau défaut s'applique aussi à un fichier déjà
 * écrit. Lecture et écriture ne lèvent jamais : un fichier illisible ou une valeur qui n'est ni « true » ni « false »
 * rend la valeur par défaut, une écriture qui échoue garde la valeur en mémoire.
 */
public final class PhoneClientPrefs {

    static final String FILE = "oneforallsurvival-phone-client.properties";
    /** La clé du choix ; l'ancienne {@code callWorld} (défaut « éteinte ») est volontairement ignorée. */
    static final String CALL_WORLD = "callWorldCameraOn";
    /** Le défaut : la caméra d'appel montre le monde. */
    static final boolean CALL_WORLD_DEFAULT = true;

    private static PhoneClientPrefs instance;

    private final Path file;
    private final Properties values = new Properties();

    public PhoneClientPrefs(Path file) {
        this.file = file;
        if (file != null && Files.isRegularFile(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                values.load(in);
            } catch (IOException | RuntimeException e) {
                values.clear();
            }
        }
    }

    /** Les préférences de ce client (dossier {@code config} du jeu), lues au premier besoin. */
    public static synchronized PhoneClientPrefs instance() {
        if (instance == null) {
            instance = new PhoneClientPrefs(net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get().resolve(FILE));
        }
        return instance;
    }

    /** « Caméra : voir le monde » est-elle choisie ? Vrai par défaut. */
    public boolean callWorld() {
        String value = values.getProperty(CALL_WORLD);
        if (value != null) {
            String v = value.trim();
            if (v.equalsIgnoreCase("true")) {
                return true;
            }
            if (v.equalsIgnoreCase("false")) {
                return false;
            }
        }
        return CALL_WORLD_DEFAULT;
    }

    public void setCallWorld(boolean on) {
        values.setProperty(CALL_WORLD, Boolean.toString(on));
        save();
    }

    /** Bascule et rend la nouvelle valeur. */
    public boolean toggleCallWorld() {
        boolean next = !callWorld();
        setCallWorld(next);
        return next;
    }

    private void save() {
        if (file == null) {
            return;
        }
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            try (OutputStream out = Files.newOutputStream(file)) {
                values.store(out, "Preferences du telephone de ce client (jamais envoyees au serveur)");
            }
        } catch (IOException | RuntimeException e) {
            // La valeur reste en mémoire pour cette partie.
        }
    }
}
