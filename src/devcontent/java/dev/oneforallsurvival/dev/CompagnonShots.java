package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.client.title.LostIslandTitleScreen;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Captures des compagnons (développement seulement, jamais empaqueté). Activé par
 * {@code -Doneforallsurvival.compagnonShots=<dossier>} (propriété Gradle {@code -PcompagnonShots=<dossier>}, relatif
 * au dossier du jeu), inerte sinon. Le client crée un monde plat neuf, y fait apparaître chaque compagnon par la vraie
 * commande {@code /compagnon}, le montre de face au repos puis en marche (le joueur avance, invisible, le compagnon le suit),
 * puis tous ensemble, et ferme le jeu. {@code options.txt} n'est jamais réécrit.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CompagnonShots {
    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-compagnon-essai");
    private static final String DOSSIER = System.getProperty("oneforallsurvival.compagnonShots");
    private static final boolean ACTIF = DOSSIER != null && !DOSSIER.isBlank();
    private static final String MONDE = "lostisland-essai-compagnon";
    private static final double GARDE_S = 600;
    /** Vitesse du joueur pendant la marche (blocs par seconde) : celle d'une marche vive. */
    private static final double VITESSE = 2.0;

    private enum Phase { ATTENTE_TITRE, ENTREE, ATTENTE_JOUEUR, JEU, SORTIE, RETOUR, FIN }

    /** Une scène : son nom et les personnages montrés ensemble. */
    private record Scene(String nom, List<String> persos) {}

    private static final long DEBUT_NS = System.nanoTime();
    private static final List<String> IMAGES = new ArrayList<>();
    private static final List<String> ECHECS = new ArrayList<>();
    private static final List<Scene> SCENES = List.of(new Scene("rudeus", List.of("rudeus")),
            new Scene("roxy", List.of("roxy")), new Scene("sylphiette", List.of("sylphiette")),
            new Scene("anya", List.of("anya")),
            new Scene("tous", List.of("rudeus", "roxy", "sylphiette", "anya")));

    private static Phase phase = Phase.ATTENTE_TITRE;
    private static long debutPhaseNs = System.nanoTime();
    private static boolean fait;
    private static int indice;
    private static int etape;
    private static FilmCapture images;
    private static UUID idJoueur;
    private static volatile boolean termineEcrit;
    /** Début de la marche (ns) ; 0 : le joueur est immobile. */
    private static long marcheNs;

    static {
        if (ACTIF) {
            Thread chien = new Thread(() -> {
                try {
                    Thread.sleep((long) ((GARDE_S + 40) * 1000));
                    LOG.error("[compagnon-essai] FAIL délai de garde de la JVM dépassé : arrêt forcé");
                    ecrireTermine("garde de la JVM");
                    Runtime.getRuntime().halt(2);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }, "compagnon-essai-garde");
            chien.setDaemon(true);
            chien.start();
        }
    }

    private CompagnonShots() {}

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (!ACTIF || event.phase != TickEvent.Phase.END || phase == Phase.FIN) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (secondes(DEBUT_NS) > GARDE_S) {
            echec("garde", "délai de garde dépassé à la phase " + phase);
            finir(mc);
            return;
        }
        try {
            avancer(mc, secondes(debutPhaseNs));
        } catch (RuntimeException e) {
            LOG.error("[compagnon-essai] exception à la phase {}", phase, e);
            echec("exception-" + phase.name().toLowerCase(Locale.ROOT), e.toString());
            finir(mc);
        }
    }

    private static void avancer(Minecraft mc, double s) {
        switch (phase) {
            case ATTENTE_TITRE -> {
                if (mc.getOverlay() == null && mc.screen instanceof AccessibilityOnboardingScreen) {
                    mc.tell(() -> mc.setScreen(new TitleScreen()));
                } else if (mc.getOverlay() == null && mc.screen instanceof LostIslandTitleScreen) {
                    mc.options.pauseOnLostFocus = false; // en mémoire seulement
                    try {
                        images = new FilmCapture(mc.gameDirectory.toPath().resolve(DOSSIER), "Lost Island | compagnons");
                    } catch (IOException e) {
                        throw new IllegalStateException(e);
                    }
                    journal("titre atteint");
                    passer(Phase.ENTREE);
                } else if (s > 400) {
                    echec("titre", "titre jamais atteint");
                    finir(mc);
                }
            }
            case ENTREE -> entrer(mc);
            case ATTENTE_JOUEUR -> {
                if (mc.player != null && mc.level != null && mc.getSingleplayerServer() != null && mc.screen == null) {
                    mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                    mc.getTutorial().stop();
                    idJoueur = mc.player.getUUID();
                    mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                    mc.options.hideGui = true;
                    mc.options.fov().set(32); // gros plan, en mémoire seulement
                    mc.getWindow().setWindowed(1280, 720);
                    mc.resizeDisplay();
                    preparer(mc.getSingleplayerServer());
                    passer(Phase.JEU);
                } else if (s > 120) {
                    echec("monde", "joueur absent après 120 s");
                    finir(mc);
                }
            }
            case JEU -> jouer(mc, s);
            case SORTIE -> {
                if (!fait) {
                    fait = true;
                    mc.tell(() -> {
                        mc.level.disconnect();
                        mc.clearLevel(new GenericDirtMessageScreen(Component.translatable("menu.savingLevel")));
                        mc.setScreen(new TitleScreen());
                        passer(Phase.RETOUR);
                    });
                }
            }
            case RETOUR -> {
                if (mc.screen instanceof LostIslandTitleScreen || s > 120) {
                    finir(mc);
                }
            }
            default -> {
            }
        }
    }

    private static void entrer(Minecraft mc) {
        if (fait) {
            return;
        }
        fait = true;
        Path monde = mc.gameDirectory.toPath().resolve("saves").resolve(MONDE);
        if (Files.isDirectory(monde)) {
            try (Stream<Path> tout = Files.walk(monde)) {
                for (Path p : tout.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(p);
                }
            } catch (IOException e) {
                throw new IllegalStateException("monde d'essai non effacé : " + monde, e);
            }
        }
        mc.tell(() -> {
            LevelSettings reglages = new LevelSettings(MONDE, GameType.CREATIVE, false, Difficulty.PEACEFUL, false,
                    new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(MONDE, reglages, new WorldOptions(0L, false, false),
                    acces -> acces.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                            .createWorldDimensions());
            passer(Phase.ATTENTE_JOUEUR);
        });
    }

    private static void preparer(MinecraftServer serveur) {
        ServerPlayer joueur = serveur.getPlayerList().getPlayer(idJoueur);
        serveur.execute(() -> {
            for (String c : List.of("gamerule doDaylightCycle false", "weather clear 100000", "time set 6000",
                    "effect give " + joueur.getGameProfile().getName() + " minecraft:invisibility 100000 0 true")) {
                serveur.getCommands().performPrefixedCommand(serveur.createCommandSourceStack().withSuppressedOutput(), c);
            }
            placerJoueur(joueur, 0.0);
        });
    }

    /** Le joueur sur sa piste : départ (0,5 ; sol ; 0,5), il regarde vers +z, avance de {@code distance} blocs. */
    private static void placerJoueur(ServerPlayer joueur, double distance) {
        ServerLevel monde = joueur.serverLevel();
        int sol = monde.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
        joueur.teleportTo(monde, 0.5, sol, 0.5 + distance, 0f, 0f);
    }

    // --- Déroulé ---------------------------------------------------------------------------------------------------

    /** Par scène : 0 apparition, 1 repos, 2 départ, 3 marche (deux images), 4 rangement. */
    private static void jouer(Minecraft mc, double s) {
        MinecraftServer serveur = mc.getSingleplayerServer();
        if (indice >= SCENES.size()) {
            passer(Phase.SORTIE);
            return;
        }
        Scene scene = SCENES.get(indice);
        switch (etape) {
            case 0 -> {
                journal("scène « " + scene.nom() + " »");
                for (String perso : scene.persos()) {
                    commandeJoueur(serveur, "compagnon " + perso);
                }
                etape = 1;
                debutPhaseNs = System.nanoTime();
            }
            case 1 -> {
                if (s > 3.5) {
                    capturer(mc, scene.nom() + "-1-repos", "au repos");
                    marcheNs = System.nanoTime();
                    etape = 2;
                    debutPhaseNs = System.nanoTime();
                }
            }
            case 2 -> {
                marcher(serveur);
                if (s > 3.0) {
                    capturer(mc, scene.nom() + "-2-marche", "en marche");
                    etape = 3;
                    debutPhaseNs = System.nanoTime();
                }
            }
            case 3 -> {
                marcher(serveur);
                if (s > 0.28) {
                    capturer(mc, scene.nom() + "-3-marche", "en marche, un peu plus tard");
                    etape = 4;
                    debutPhaseNs = System.nanoTime();
                }
            }
            case 4 -> {
                marcheNs = 0;
                for (String perso : scene.persos()) {
                    commandeJoueur(serveur, "compagnon " + perso);
                }
                serveur.execute(() -> placerJoueur(serveur.getPlayerList().getPlayer(idJoueur), 0.0));
                indice++;
                etape = 0;
                debutPhaseNs = System.nanoTime();
            }
            default -> {
            }
        }
    }

    private static void marcher(MinecraftServer serveur) {
        if (marcheNs == 0) {
            return;
        }
        double distance = secondes(marcheNs) * VITESSE;
        serveur.execute(() -> placerJoueur(serveur.getPlayerList().getPlayer(idJoueur), distance));
    }

    // --- Outils ----------------------------------------------------------------------------------------------------

    /** La commande, tapée par le joueur lui-même avec les droits du staff. */
    private static void commandeJoueur(MinecraftServer serveur, String ligne) {
        serveur.execute(() -> {
            ServerPlayer joueur = serveur.getPlayerList().getPlayer(idJoueur);
            int r = serveur.getCommands().performPrefixedCommand(joueur.createCommandSourceStack().withPermission(2), ligne);
            if (r == 0) {
                LOG.warn("[compagnon-essai] commande « {} » : 0", ligne);
            }
        });
    }

    private static void capturer(Minecraft mc, String nom, String quoi) {
        images.instantane(mc, nom);
        IMAGES.add(nom + ".png");
        journal("image " + nom + ".png : " + quoi);
    }

    private static void echec(String nom, String detail) {
        ECHECS.add(nom + " : " + detail);
        LOG.error("[compagnon-essai] FAIL {} : {}", nom, detail);
    }

    private static void passer(Phase suivante) {
        journal("phase " + phase + " -> " + suivante);
        phase = suivante;
        debutPhaseNs = System.nanoTime();
        fait = false;
    }

    private static void finir(Minecraft mc) {
        phase = Phase.FIN;
        if (images != null) {
            images.attendre();
        }
        journal("bilan : " + (ECHECS.isEmpty() ? "TOUT PASSE" : ECHECS.size() + " ECHEC(S)") + ", " + IMAGES.size() + " image(s)");
        ecrireTermine("normale");
        mc.stop();
    }

    private static void journal(String texte) {
        LOG.info("[compagnon-essai] [+{}] {}", String.format(Locale.ROOT, "%.3f s", secondes(DEBUT_NS)), texte);
    }

    private static double secondes(long ns) {
        return (System.nanoTime() - ns) / 1e9;
    }

    private static synchronized void ecrireTermine(String fin) {
        if (termineEcrit || DOSSIER == null) {
            return;
        }
        termineEcrit = true;
        String json = "{\"fin\": \"" + fin + "\", \"echecs\": " + ECHECS.size() + ", \"images\": " + IMAGES.size() + "}\n";
        try {
            Path dossier = Minecraft.getInstance().gameDirectory.toPath().resolve(DOSSIER);
            Files.createDirectories(dossier);
            Files.writeString(dossier.resolve("termine.json"), json, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            LOG.error("[compagnon-essai] termine.json non écrit", e);
        }
    }
}
