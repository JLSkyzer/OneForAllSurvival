package dev.oneforallsurvival.phone.vocal;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Les fichiers des messages vocaux, hors des données sauvegardées du monde : un fichier par vocal, nommé d'après son
 * identifiant ({@code <id>.vnote}), jamais d'après un nom venu d'un client. Écriture par fichier temporaire puis
 * renommage atomique. Garde en mémoire la liste des fichiers présents et leur taille totale (lue une fois, au
 * premier usage), pour que le serveur sache sans disque si un vocal existe et s'il reste de la place.
 *
 * <p>{@link #write}, {@link #read} et {@link #delete} font des entrées-sorties : jamais depuis le fil du serveur.
 */
public final class VoiceNoteStore {

    static final String EXTENSION = ".vnote";
    static final String TEMPORARY = ".tmp";

    private final Path directory;
    private final Set<UUID> present = ConcurrentHashMap.newKeySet();
    private final AtomicLong total = new AtomicLong();

    /** Ouvre le dossier (créé à la première écriture) et en relève le contenu. */
    public VoiceNoteStore(Path directory) {
        this.directory = directory;
        scan();
    }

    public Path directory() {
        return directory;
    }

    Path pathOf(UUID id) {
        return directory.resolve(id + EXTENSION);
    }

    private void scan() {
        if (!Files.isDirectory(directory)) {
            return;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory)) {
            for (Path p : stream) {
                String name = p.getFileName().toString();
                if (name.endsWith(TEMPORARY)) {
                    Files.deleteIfExists(p);
                } else if (name.endsWith(EXTENSION)) {
                    UUID id = idOf(name);
                    if (id != null) {
                        present.add(id);
                        total.addAndGet(Files.size(p));
                    }
                }
            }
        } catch (IOException e) {
            // Un dossier illisible : la liste reste ce qu'on a relevé.
        }
    }

    static UUID idOf(String fileName) {
        String stem = fileName.substring(0, fileName.length() - EXTENSION.length());
        try {
            UUID id = UUID.fromString(stem);
            return id.toString().equals(stem) ? id : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public boolean exists(UUID id) {
        return present.contains(id);
    }

    public Set<UUID> ids() {
        return Set.copyOf(present);
    }

    /** Les octets gardés sur le disque, tous vocaux confondus. */
    public long totalBytes() {
        return total.get();
    }

    /** Réserve {@code bytes} octets avant l'écriture ; faux (rien de réservé) si le plafond serait dépassé. */
    public boolean reserve(long bytes, long maxTotal) {
        while (true) {
            long now = total.get();
            if (now + bytes > maxTotal) {
                return false;
            }
            if (total.compareAndSet(now, now + bytes)) {
                return true;
            }
        }
    }

    /** Rend une réservation qui n'a pas abouti. */
    public void release(long bytes) {
        total.addAndGet(-bytes);
    }

    /** Écrit le vocal ; la réservation de {@link #reserve} devient sa taille. Rend faux si l'écriture échoue (réservation rendue). */
    public boolean write(UUID id, byte[] blob) {
        try {
            Files.createDirectories(directory);
            Path target = pathOf(id);
            Path temporary = directory.resolve(id + EXTENSION + TEMPORARY);
            try {
                Files.write(temporary, blob);
                try {
                    Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
            present.add(id);
            return true;
        } catch (IOException e) {
            release(blob.length);
            return false;
        }
    }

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

    /** Supprime le vocal ; vrai si un fichier est parti. */
    public boolean delete(UUID id) {
        Path path = pathOf(id);
        try {
            long size = Files.isRegularFile(path) ? Files.size(path) : 0L;
            boolean gone = Files.deleteIfExists(path);
            present.remove(id);
            if (gone) {
                total.addAndGet(-size);
            }
            return gone;
        } catch (IOException e) {
            return false;
        }
    }

    /** L'ancienneté d'un fichier, en millisecondes depuis sa dernière écriture ; 0 s'il est illisible. */
    public long ageMillis(UUID id) {
        try {
            return Math.max(0L, System.currentTimeMillis() - Files.getLastModifiedTime(pathOf(id)).toMillis());
        } catch (IOException e) {
            return 0L;
        }
    }
}
