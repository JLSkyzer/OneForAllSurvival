package dev.oneforallsurvival.dev;

import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Sonde du lot T4, côté serveur dédié (développement seulement, jamais empaquetée) : faits F4 (ImageIO écrit et lit du
 * JPEG sans affichage) et F6 (coût disque de 3 000 photos de 64 Kio). Active seulement pour
 * {@code -Doneforallsurvival.sondeT4=serveur} (Gradle {@code -PsondeT4Serveur}) sur un serveur dédié ; rien n'est
 * journalisé de l'image, seulement des tailles et des durées. Les fichiers d'essai vivent dans un dossier du monde
 * d'essai, effacé au début et à la fin ; le serveur s'arrête ensuite.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SondeT4Serveur {
    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-sonde-t4-serveur");
    private static final boolean ACTIF = "serveur".equals(System.getProperty("oneforallsurvival.sondeT4"));
    private static final int PHOTOS = 3000;
    private static final int OCTETS = 64 * 1024;

    private SondeT4Serveur() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer serveur = event.getServer();
        if (!ACTIF || !serveur.isDedicatedServer()) {
            return;
        }
        boolean ok = false;
        try {
            LOG.info("[sonde-t4] serveur dédié, fil {}", Thread.currentThread().getName());
            f4(serveur);
            f6(serveur);
            ok = true;
        } catch (Throwable t) {
            LOG.error("[sonde-t4] FAIL", t);
        } finally {
            LOG.info("[sonde-t4] bilan : {}", ok ? "TERMINÉ" : "ÉCHEC");
            serveur.halt(false);
        }
    }

    // --- F4 : ImageIO sans affichage ---------------------------------------------------------------------------------

    private static void f4(MinecraftServer serveur) throws IOException {
        LOG.info("[sonde-t4] F4 java.awt.headless={} GraphicsEnvironment.isHeadless={} java {} {}",
                System.getProperty("java.awt.headless"), GraphicsEnvironment.isHeadless(),
                System.getProperty("java.version"), System.getProperty("java.vm.name"));
        LOG.info("[sonde-t4] F4 lecteurs jpeg: {}, écrivains jpeg: {}",
                javax.imageio.ImageIO.getImageReadersByFormatName("jpeg").hasNext(),
                javax.imageio.ImageIO.getImageWritersByFormatName("jpeg").hasNext());
        // Image synthétique 1280 x 720 (dégradés + bruit), réduite comme le fera le client, encodée puis relue.
        BufferedImage src = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB);
        Random hasard = new Random(42);
        for (int y = 0; y < 720; y++) {
            for (int x = 0; x < 1280; x++) {
                int bruit = hasard.nextInt(24);
                src.setRGB(x, y, ((x * 255 / 1280 + bruit) & 0xFF) << 16 | ((y * 255 / 720 + bruit) & 0xFF) << 8 | (x + y + bruit & 0xFF));
            }
        }
        BufferedImage petite = SondeT4Jpeg.reduire(src);
        byte[] jpeg = SondeT4Jpeg.encoder(petite, 0.7f);
        int[] d = SondeT4Jpeg.dimensions(jpeg);
        int[] sof = SondeT4Jpeg.dimensionsSof(jpeg);
        BufferedImage relue = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(jpeg));
        LOG.info("[sonde-t4] F4 JPEG synthétique : {} octets, en-tête ImageIO {}x{}, SOF à la main {}x{}, décodé {}x{}",
                jpeg.length, d[0], d[1], sof == null ? -1 : sof[0], sof == null ? -1 : sof[1], relue.getWidth(),
                relue.getHeight());
        boolean marqueurs = (jpeg[0] & 0xFF) == 0xFF && (jpeg[1] & 0xFF) == 0xD8
                && (jpeg[jpeg.length - 2] & 0xFF) == 0xFF && (jpeg[jpeg.length - 1] & 0xFF) == 0xD9;
        LOG.info("[sonde-t4] F4 marqueurs de début (FFD8) et de fin (FFD9) : {}", marqueurs);
        // Les JPEG encodés par le client (sonde « capture »), s'il y en a.
        String dossier = System.getProperty("oneforallsurvival.sondeT4.jpegs");
        if (dossier != null && !dossier.isBlank()) {
            Path p = Path.of(dossier);
            if (Files.isDirectory(p)) {
                try (Stream<Path> l = Files.list(p)) {
                    for (Path f : l.filter(x -> x.toString().endsWith(".jpg")).sorted().toList()) {
                        byte[] b = Files.readAllBytes(f);
                        int[] dd = SondeT4Jpeg.dimensions(b);
                        int[] ss = SondeT4Jpeg.dimensionsSof(b);
                        LOG.info("[sonde-t4] F4 jpeg du client {} : {} octets, ImageIO {}x{}, SOF {}x{}", f.getFileName(),
                                b.length, dd[0], dd[1], ss == null ? -1 : ss[0], ss == null ? -1 : ss[1]);
                    }
                }
            } else {
                LOG.info("[sonde-t4] F4 dossier des jpeg du client absent : {}", dossier);
            }
        }
        // Fichier tronqué et faux JPEG : ce que les lecteurs répondent.
        try {
            SondeT4Jpeg.dimensions(Arrays.copyOf(jpeg, 100));
            LOG.info("[sonde-t4] F4 JPEG tronqué à 100 octets : en-tête lu quand même");
        } catch (Exception e) {
            LOG.info("[sonde-t4] F4 JPEG tronqué à 100 octets : {}", e.getClass().getSimpleName());
        }
        try {
            SondeT4Jpeg.dimensions(new byte[] {1, 2, 3, 4, 5, 6, 7, 8});
            LOG.info("[sonde-t4] F4 faux JPEG : en-tête lu quand même");
        } catch (Exception e) {
            LOG.info("[sonde-t4] F4 faux JPEG : {}", e.getClass().getSimpleName());
        }
    }

    // --- F6 : fichiers ----------------------------------------------------------------------------------------------

    private static void f6(MinecraftServer serveur) throws IOException {
        Path racine = serveur.getWorldPath(LevelResource.ROOT).resolve("oneforallsurvival-sonde-t4");
        Path photos = racine.resolve("photos");
        effacer(racine);
        Files.createDirectories(photos);
        byte[] contenu = new byte[OCTETS];
        new Random(7).nextBytes(contenu);
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < PHOTOS; i++) {
            ids.add(UUID.randomUUID());
        }
        double[] ecrire = new double[PHOTOS];
        double[] lire = new double[PHOTOS];
        double[] supprimer = new double[PHOTOS];
        for (int i = 0; i < PHOTOS; i++) {
            long t = System.nanoTime();
            Path tmp = photos.resolve(ids.get(i) + ".tmp");
            Path fin = photos.resolve(ids.get(i) + ".jpg");
            Files.write(tmp, contenu);
            Files.move(tmp, fin, StandardCopyOption.ATOMIC_MOVE);
            ecrire[i] = (System.nanoTime() - t) / 1e6;
        }
        for (int i = 0; i < PHOTOS; i++) {
            long t = System.nanoTime();
            byte[] b = Files.readAllBytes(photos.resolve(ids.get(i) + ".jpg"));
            lire[i] = (System.nanoTime() - t) / 1e6;
            if (b.length != OCTETS) {
                throw new IllegalStateException("taille relue " + b.length);
            }
        }
        // Balayage : dossier listé, comparé à un index de 3 000 entrées dont 10 % ne sont plus cités.
        Set<UUID> cites = new HashSet<>(ids.subList(0, PHOTOS * 9 / 10));
        long t0 = System.nanoTime();
        Set<UUID> presentes = new HashSet<>();
        try (Stream<Path> l = Files.list(photos)) {
            for (Path p : l.toList()) {
                String n = p.getFileName().toString();
                if (n.endsWith(".jpg")) {
                    presentes.add(UUID.fromString(n.substring(0, n.length() - 4)));
                }
            }
        }
        List<UUID> orphelines = new ArrayList<>();
        for (UUID id : presentes) {
            if (!cites.contains(id)) {
                orphelines.add(id);
            }
        }
        double listage = (System.nanoTime() - t0) / 1e6;
        long t1 = System.nanoTime();
        for (UUID id : orphelines) {
            Files.delete(photos.resolve(id + ".jpg"));
        }
        double suppressionOrphelines = (System.nanoTime() - t1) / 1e6;
        for (int i = 0; i < PHOTOS; i++) {
            Path f = photos.resolve(ids.get(i) + ".jpg");
            long t = System.nanoTime();
            boolean existait = Files.deleteIfExists(f);
            supprimer[i] = existait ? (System.nanoTime() - t) / 1e6 : -1;
        }
        double[] sup = Arrays.stream(supprimer).filter(x -> x >= 0).toArray();
        LOG.info("[sonde-t4] F6 {} fichiers de {} octets dans {} ; disque du monde d'essai (cache système non vidé : "
                + "la relecture suit l'écriture)", PHOTOS, OCTETS, racine.getFileName());
        LOG.info("[sonde-t4] F6 écriture (temporaire puis renommage atomique) : {}", stats(ecrire));
        LOG.info("[sonde-t4] F6 lecture : {}", stats(lire));
        LOG.info("[sonde-t4] F6 suppression : {}", stats(sup));
        LOG.info("[sonde-t4] F6 balayage : listage de {} fichiers + comparaison à l'index = {} ms au total ; {} orphelines "
                + "supprimées en {} ms ({} ms par fichier)", presentes.size(), fmt(listage), orphelines.size(),
                fmt(suppressionOrphelines), fmt(suppressionOrphelines / Math.max(1, orphelines.size())));
        effacer(racine);
        LOG.info("[sonde-t4] F6 dossier d'essai effacé : {}", !Files.exists(racine));
    }

    private static String stats(double[] ms) {
        double[] t = ms.clone();
        Arrays.sort(t);
        double somme = Arrays.stream(t).sum();
        return String.format(Locale.ROOT, "n=%d moyenne %.3f ms, médiane %.3f ms, p99 %.3f ms, pire %.3f ms", t.length,
                somme / t.length, t[t.length / 2], t[(int) (t.length * 0.99)], t[t.length - 1]);
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.3f", v);
    }

    private static void effacer(Path dossier) throws IOException {
        if (!Files.exists(dossier)) {
            return;
        }
        try (Stream<Path> tout = Files.walk(dossier)) {
            for (Path p : tout.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.delete(p);
            }
        }
    }
}
