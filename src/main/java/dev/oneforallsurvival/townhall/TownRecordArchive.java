package dev.oneforallsurvival.townhall;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

/**
 * Les lignes du registre qui débordent de {@code townRecordLines} : ajoutées, une ligne de texte chacune, à
 * {@code <monde>/oneforallsurvival/registre-mairie.txt}. Le fichier n'est jamais réécrit ni tronqué.
 */
public final class TownRecordArchive {

    private static final Logger LOGGER = LogUtils.getLogger();

    private final Path file;

    public TownRecordArchive(Path file) {
        this.file = file;
    }

    public static TownRecordArchive forServer(MinecraftServer server) {
        return new TownRecordArchive(
                server.getWorldPath(LevelResource.ROOT).resolve("oneforallsurvival").resolve("registre-mairie.txt"));
    }

    public Path file() {
        return file;
    }

    /** Ajoute ces lignes à la suite du fichier ; faux (et une ligne au journal du serveur) si l'écriture échoue. */
    public boolean append(List<String> lines) {
        if (lines.isEmpty()) {
            return true;
        }
        StringBuilder text = new StringBuilder();
        for (String line : lines) {
            text.append(line).append('\n');
        }
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, text, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            return true;
        } catch (IOException | RuntimeException e) {
            LOGGER.error("Registre de la mairie : écriture de l'archive {} impossible, {} ligne(s) gardée(s) en mémoire",
                    file, lines.size(), e);
            return false;
        }
    }
}
