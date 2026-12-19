package dev.oneforallsurvival.client.web;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;

/**
 * Dernier recours quand le navigateur du jeu ne sert pas : la page est écrite dans
 * {@code <gameDir>/lostisland-lecture/<id>.html} et ouverte par le système. Le dossier est vidé au lancement du client
 * ({@link #clear}).
 */
public final class SystemBrowserFallback {

    public static final String DIRECTORY = "lostisland-lecture";

    private SystemBrowserFallback() {}

    /** Le fichier de {@code id} : refuse un identifiant vide ou qui contient {@code /}, {@code \} ou {@code ..}. */
    public static Path pathFor(Path gameDir, String id) {
        if (id == null || id.isEmpty() || id.contains("/") || id.contains("\\") || id.contains("..")
                || id.indexOf(':') >= 0 || id.chars().anyMatch(c -> c <= 0x20)) {
            throw new IllegalArgumentException("identifiant de document refusé : " + id);
        }
        Path dossier = gameDir.resolve(DIRECTORY).normalize();
        Path fichier = dossier.resolve(id + ".html").normalize();
        if (!fichier.startsWith(dossier)) {
            throw new IllegalArgumentException("identifiant de document refusé : " + id);
        }
        return fichier;
    }

    /** Écrit la page ; rend son chemin. */
    public static Path write(Path gameDir, String id, String html) throws IOException {
        Path fichier = pathFor(gameDir, id);
        Files.createDirectories(fichier.getParent());
        Files.writeString(fichier, html, StandardCharsets.UTF_8);
        return fichier;
    }

    /** Écrit la page dans le dossier du jeu et l'ouvre dans le navigateur du système. */
    public static void open(String id, String html) throws IOException {
        Path fichier = write(Minecraft.getInstance().gameDirectory.toPath(), id, html);
        Util.getPlatform().openFile(fichier.toFile());
    }

    /** Vide le dossier des lectures (au lancement du client). */
    public static void clear(Path gameDir) {
        Path dossier = gameDir.resolve(DIRECTORY);
        if (!Files.isDirectory(dossier)) {
            return;
        }
        try (Stream<Path> fichiers = Files.list(dossier)) {
            for (Path f : (Iterable<Path>) fichiers::iterator) {
                if (Files.isRegularFile(f)) {
                    Files.deleteIfExists(f);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
