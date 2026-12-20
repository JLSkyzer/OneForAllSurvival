package dev.oneforallsurvival.phone.client;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Les préférences du téléphone propres à ce client (jamais envoyées au serveur), dans un petit fichier de propriétés du
 * dossier {@code config}. Pour l'instant une seule : {@code callWorld} (« Caméra : voir le monde »), éteinte par défaut :
 * ce que l'on voit autour de soi ne part à l'interlocuteur que si le joueur l'a choisi. Lecture et écriture ne lèvent
 * jamais : un fichier illisible rend les valeurs par défaut, une écriture qui échoue garde la valeur en mémoire.
 */
public final class PhoneClientPrefs {

    static final String FILE = "oneforallsurvival-phone-client.properties";
    static final String CALL_WORLD = "callWorld";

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

    /** « Caméra : voir le monde » est-elle choisie ? Faux par défaut. */
    public boolean callWorld() {
        return Boolean.parseBoolean(values.getProperty(CALL_WORLD, "false").trim());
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
