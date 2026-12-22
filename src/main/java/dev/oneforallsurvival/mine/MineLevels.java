package dev.oneforallsurvival.mine;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.mixin.MinecraftServerAccessor;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.ChunkProgressListener;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.LevelEvent;
import org.slf4j.Logger;

/**
 * Création et retrait à chaud des dimensions de la mine : un {@link ServerLevel} neuf ajouté à
 * {@code MinecraftServer.levels}, ou retiré, fermé et son dossier supprimé. À appeler hors de la boucle des niveaux
 * du serveur (fin de tic, démarrage), jamais pendant le tic d'une entité ou d'un bloc.
 */
public final class MineLevels {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final ChunkProgressListener SILENT = new ChunkProgressListener() {
        @Override
        public void updateSpawnPos(ChunkPos pos) {}

        @Override
        public void onStatusChange(ChunkPos pos, ChunkStatus status) {}

        @Override
        public void start() {}

        @Override
        public void stop() {}
    };

    private MineLevels() {}

    private static Map<ResourceKey<Level>, ServerLevel> levels(MinecraftServer server) {
        return ((MinecraftServerAccessor) server).oneforall$levels();
    }

    private static LevelStorageSource.LevelStorageAccess storage(MinecraftServer server) {
        return ((MinecraftServerAccessor) server).oneforall$storageSource();
    }

    /** La mine de cette génération si elle est chargée. */
    public static ServerLevel find(MinecraftServer server, int generation) {
        return levels(server).get(MineKeys.levelKey(generation));
    }

    /** Charge (ou crée) la dimension de cette génération avec sa graine. */
    public static ServerLevel create(MinecraftServer server, int generation, long seed) {
        ResourceKey<Level> key = MineKeys.levelKey(generation);
        ServerLevel existing = levels(server).get(key);
        if (existing != null) {
            return existing;
        }
        MineSeeds.put(key, seed);
        LevelStem stem = MineStem.build(server, MineZone.fromConfig());
        DerivedLevelData data = new DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData());
        ServerLevel level = new ServerLevel(server, Util.backgroundExecutor(), storage(server), data, key, stem,
                SILENT, false, BiomeManager.obfuscateSeed(seed), List.of(), false, server.overworld().getRandomSequences());
        levels(server).put(key, level);
        server.markWorldsDirty();
        server.getPlayerList().addWorldborderListener(level);
        MinecraftForge.EVENT_BUS.post(new LevelEvent.Load(level));
        LOGGER.info("[mine] dimension {} créée (graine {})", key.location(), seed);
        return level;
    }

    /** Un niveau retiré du serveur, fermé plus tard : {@code dueTick} = tic du serveur où on le ferme. */
    private record Retired(ServerLevel level, int generation, long dueTick) {}

    private static final List<Retired> RETIRED = new ArrayList<>();
    /** Les tics laissés aux tâches déjà confiées au serveur par le niveau (points d'intérêt, éclairage) avant sa fermeture. */
    static final int CLOSE_DELAY_TICKS = 40;

    /**
     * Retire la dimension du serveur : plus tiquée, plus trouvable. Aucun joueur ne doit y rester. Sa fermeture et la
     * suppression du dossier viennent {@link #CLOSE_DELAY_TICKS} tics plus tard ({@link #finishRetired}) : les tâches
     * qu'elle a déjà posées dans la file du serveur lisent encore ses fichiers, et sur un disque fermé elles
     * attendraient pour toujours (serveur figé, constaté).
     */
    public static void retire(MinecraftServer server, ServerLevel level, int generation) {
        ResourceKey<Level> key = level.dimension();
        levels(server).remove(key);
        MinecraftForge.EVENT_BUS.post(new LevelEvent.Unload(level));
        level.noSave = true;
        server.markWorldsDirty();
        synchronized (RETIRED) {
            RETIRED.add(new Retired(level, generation, server.getTickCount() + CLOSE_DELAY_TICKS));
        }
        LOGGER.info("[mine] dimension {} retirée du serveur, fermeture dans {} tics", key.location(), CLOSE_DELAY_TICKS);
    }

    /** Ferme les niveaux retirés dont le délai est passé (tous si {@code force}) et supprime leur dossier. */
    public static void finishRetired(MinecraftServer server, boolean force) {
        List<Retired> due = new ArrayList<>();
        server.markWorldsDirty();
        synchronized (RETIRED) {
            RETIRED.removeIf(r -> {
                if (force || server.getTickCount() >= r.dueTick()) {
                    due.add(r);
                    return true;
                }
                return false;
            });
        }
        for (Retired r : due) {
            ResourceKey<Level> key = r.level().dimension();
            try {
                r.level().close();
            } catch (IOException e) {
                LOGGER.warn("[mine] fermeture de {} : {}", key.location(), e.toString());
            }
            MineSeeds.remove(key);
            boolean deleted = delete(server, r.generation());
            LOGGER.info("[mine] dimension {} fermée, dossier {}", key.location(), deleted ? "supprimé" : "non supprimé (retenté plus tard)");
        }
    }

    private static boolean pending(int generation) {
        server.markWorldsDirty();
        synchronized (RETIRED) {
            return RETIRED.stream().anyMatch(r -> r.generation() == generation);
        }
    }

    /** Supprime le dossier de cette génération ; faux s'il en reste quelque chose (retenté plus tard). */
    public static boolean delete(MinecraftServer server, int generation) {
        Path dir = storage(server).getDimensionPath(MineKeys.levelKey(generation));
        return deleteTree(dir);
    }

    /** Supprime les dossiers des générations autres que {@code keep} qui ne sont pas chargées. */
    public static List<Integer> deleteLeftovers(MinecraftServer server, int keep) {
        List<Integer> removed = new ArrayList<>();
        Path parent = storage(server).getDimensionPath(MineKeys.levelKey(0)).getParent();
        if (parent == null || !Files.isDirectory(parent)) {
            return removed;
        }
        try (var stream = Files.list(parent)) {
            for (Path p : stream.toList()) {
                String name = p.getFileName().toString();
                if (!name.startsWith(MineKeys.PREFIX)) {
                    continue;
                }
                try {
                    int gen = Integer.parseInt(name.substring(MineKeys.PREFIX.length()));
                    if (gen != keep && find(server, gen) == null && !pending(gen) && deleteTree(p)) {
                        removed.add(gen);
                    }
                } catch (NumberFormatException ignored) {
                    // pas un dossier de la mine
                }
            }
        } catch (IOException e) {
            LOGGER.warn("[mine] lecture de {} : {}", parent, e.toString());
        }
        return removed;
    }

    /** Le dossier de cette génération existe sur le disque. */
    public static boolean exists(MinecraftServer server, int generation) {
        return Files.exists(storage(server).getDimensionPath(MineKeys.levelKey(generation)));
    }

    static boolean deleteTree(Path dir) {
        if (!Files.exists(dir)) {
            return true;
        }
        try {
            Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path d, IOException exc) throws IOException {
                    Files.delete(d);
                    return FileVisitResult.CONTINUE;
                }
            });
            return true;
        } catch (IOException e) {
            LOGGER.warn("[mine] suppression de {} incomplète : {}", dir, e.toString());
            return false;
        }
    }
}
