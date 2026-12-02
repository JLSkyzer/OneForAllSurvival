package dev.oneforallsurvival.phone.photo;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Les fichiers JPEG des photos, rangés hors des données sauvegardées du monde : un fichier par photo, nommé d'après
 * son identifiant ({@code <id>.jpg}), jamais d'après un nom venu d'un client. Écriture par fichier temporaire puis
 * renommage atomique : un arrêt en cours d'écriture ne laisse jamais une photo à demi écrite sous son vrai nom.
 *
 * <p>Toute méthode fait une entrée-sortie : elle ne s'appelle jamais depuis le fil du serveur (mesuré au lot T4, tâche
 * 0, F6 : lire 64 Kio coûte 5 ms) mais depuis le fil de {@link PhotoStore}.
 */
public final class PhotoFiles {

    static final String EXTENSION = ".jpg";
    static final String TEMPORARY = ".tmp";

    private final Path directory;

    /** @param directory le dossier des photos ({@code <monde>/oneforallsurvival/photos}) ; créé à la première écriture */
    public PhotoFiles(Path directory) {
        this.directory = directory;
    }

    public Path directory() {
        return directory;
    }

    /** Le chemin de la photo : construit seulement d'après l'identifiant. */
    Path pathOf(UUID id) {
        return directory.resolve(id.toString() + EXTENSION);
    }

    public void write(UUID id, byte[] jpeg) throws IOException {
        Files.createDirectories(directory);
        Path target = pathOf(id);
        Path temporary = directory.resolve(id + EXTENSION + TEMPORARY);
        try {
            Files.write(temporary, jpeg);
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /** Les octets de la photo, vide si elle est absente, illisible ou plus grosse que {@code maxBytes}. */
    public Optional<byte[]> read(UUID id, int maxBytes) {
        Path path = pathOf(id);
        try {
            if (!Files.isRegularFile(path) || Files.size(path) > maxBytes) {
                return Optional.empty();
            }
            return Optional.of(Files.readAllBytes(path));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /** Supprime la photo ; vrai si un fichier a été supprimé. */
    public boolean delete(UUID id) {
        try {
            return Files.deleteIfExists(pathOf(id));
        } catch (IOException e) {
            return false;
        }
    }

    /** Les identifiants des photos présentes (les fichiers dont le nom n'est pas un identifiant sont ignorés). */
    public Set<UUID> present() {
        Set<UUID> out = new HashSet<>();
        if (!Files.isDirectory(directory)) {
            return out;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory, "*" + EXTENSION)) {
            for (Path p : stream) {
                String name = p.getFileName().toString();
                String stem = name.substring(0, name.length() - EXTENSION.length());
                try {
                    UUID id = UUID.fromString(stem);
                    // Seul le nom canonique (minuscules) compte : « 1-2-3-4-5 » est aussi lu par UUID.fromString.
                    if (id.toString().equals(stem)) {
                        out.add(id);
                    }
                } catch (IllegalArgumentException ignored) {
                    // Pas un identifiant : pas une photo.
                }
            }
        } catch (IOException e) {
            return out;
        }
        return out;
    }

    /** Efface les fichiers temporaires restés d'une écriture interrompue ; leur nombre. */
    public int deleteTemporaries() {
        int n = 0;
        if (!Files.isDirectory(directory)) {
            return 0;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory, "*" + TEMPORARY)) {
            for (Path p : stream) {
                if (Files.deleteIfExists(p)) {
                    n++;
                }
            }
        } catch (IOException e) {
            return n;
        }
        return n;
    }
}
