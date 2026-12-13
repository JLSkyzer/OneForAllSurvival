package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.client.title.LostIslandTitleScreen;
import dev.oneforallsurvival.medical.CareClientState;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.medical.client.CareScreen;
import dev.oneforallsurvival.medical.client.CareScreenLayout;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Captures de l'écran de soin (lot M1, tâche 4 ; développement seulement, jamais empaqueté). Activé par
 * {@code -Doneforallsurvival.soinShots=<dossier>} (propriété Gradle {@code -PsoinShots=<dossier>}, relatif au dossier
 * du jeu), inerte sinon. Le client crée un monde plat neuf {@value #MONDE} en survie et joue le vrai geste (clic droit
 * de {@code Minecraft.startUseItem}, accroupi pour soigner un autre) : sur soi, partie grisée survolée, soin en cours,
 * sur autrui (un {@link JoueurDeTest} posé devant lui), objet à effets seuls ; à 1280x720 et à une interface de
 * 320x240. Le curseur du système n'est jamais touché : le survol passe par la position que le jeu croit avoir.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class SoinShots {
    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-soin-essai");
    private static final String DOSSIER = System.getProperty("oneforallsurvival.soinShots");
    private static final boolean ACTIF = DOSSIER != null && !DOSSIER.isBlank();
    static final String MONDE = "lostisland-essai-soin";
    private static final double GARDE_S = 900;
    /** Avec le pack ({@code -PwithPack}), les vrais objets de Medical Remedies ; sans lui, les objets d'essai. */
    private static final boolean PACK = ModList.get().isLoaded("marbledsfirstaid");
    private static final ResourceLocation PREMIERS_SECOURS = PACK ? new ResourceLocation("marbledsfirstaid", "bandages")
            : new ResourceLocation("oneforallsurvival", "test_first_aid");
    private static final ResourceLocation EFFET = PACK ? new ResourceLocation("marbledsfirstaid", "eye_drops")
            : new ResourceLocation("oneforallsurvival", "test_effect");
    private static final ResourceLocation RENDU = PACK ? new ResourceLocation("marbledsfirstaid", "medicine_bottle")
            : new ResourceLocation("minecraft", "glass_bottle");
    private static final String PATIENT = "Infirmiere_Lea";
    /**
     * Mode du bandage de fortune (tâche 5, {@code -PsoinShotsBandage}) : le vrai objet en main, au sol, son infobulle
     * dans l'inventaire et son soin sur soi par l'écran, au lieu du déroulé de la tâche 4.
     */
    private static final boolean BANDAGE = Boolean.getBoolean("oneforallsurvival.soinShots.bandage");
    private static final ResourceLocation BANDAGE_ID = new ResourceLocation("oneforallsurvival", "makeshift_bandage");
    /**
     * Mode du blessé (tâche 6, {@code -PsoinShotsBlesse}) : un vrai sprint d'abord (témoin), puis une chute mortelle
     * reçue par le joueur du client : vivant, sans écran de mort, effet « Blessé » connu du client, sprint impossible
     * (touche maintenue), icône dans le HUD et dans l'inventaire.
     */
    private static final boolean BLESSE = Boolean.getBoolean("oneforallsurvival.soinShots.blesse");
    private static final boolean SAIGNEMENT = Boolean.getBoolean("oneforallsurvival.soinShots.saignement");
    /** {@code -PsoinShotsBlessures} : minage, sang, icônes et plâtre au vrai client, voir {@link BlessuresVisuels}. */
    private static final boolean BLESSURES = Boolean.getBoolean("oneforallsurvival.soinShots.blessures");

    /**
     * Mode d'acceptation du blessé (tâche 8, {@code -PsoinShotsAcceptation}) : témoins de marche et de sprint, chute de
     * 40 blocs, zombie jusqu'au plancher, effet, lenteur, sprint coupé (touche maintenue et double appui), bandage de
     * fortune par l'écran, effet parti ; puis un creeper réel (chemin de l'explosion) et le plafond d'un bandage de First
     * Aid posé par son propre écran, lu dans le modèle du client (HUD, fait F5).
     */
    private static final boolean ACCEPTATION = Boolean.getBoolean("oneforallsurvival.soinShots.acceptation");

    /**
     * Mode du joueur à terre (lot M2, tâche 3, {@code -PsoinShotsATerre}) : saut, accroupi, sprint, clics et téléphone en
     * témoins puis à terre ; écrans ouverts à la chute (F9) ; ramper, plafond bas au relevage (F3) ; icône et écran du
     * temps restant aux deux tailles.
     */
    private static final boolean A_TERRE = Boolean.getBoolean("oneforallsurvival.soinShots.aterre");

    /**
     * Mode « du coup au garde-fou » (lot M2, tâche 8, {@code -PsoinShotsReel}) : témoins debout (pomme, coup, bloc cassé et
     * posé), le patient d'essai met le joueur à terre, mêmes gestes refusés, vitesse, écran du temps restant, temps ramené à
     * 20 s, garde-fou attendu par condition, puis relevé : blessé, convalescent, sans sprint.
     */
    private static final boolean REEL = Boolean.getBoolean("oneforallsurvival.soinShots.reel");

    /**
     * Mode de la convalescence (lot M2, tâche 5, {@code -PsoinShotsConvalescence}) : témoin debout (sprint), tombé à terre
     * puis relevé par l'équipe, le sprint est coupé (client) ; icône de l'effet dans l'inventaire aux deux tailles.
     */
    private static final boolean CONVALESCENCE = Boolean.getBoolean("oneforallsurvival.soinShots.convalescence");

    /**
     * Mode du défibrillateur (lot M2, tâche 6, {@code -PsoinShotsDefib}) : le vrai objet en main (deux charges sur trois), au
     * sol, son infobulle et sa barre de charge dans l'inventaire.
     */
    private static final boolean DEFIB = Boolean.getBoolean("oneforallsurvival.soinShots.defib");

    /**
     * Mode du stéthoscope (lot M2, tâche 7, {@code -PsoinShotsDiagnostic}) : le joueur du client, médecin, écoute le patient
     * d'essai par le vrai chemin (clic sur lui, paquet, écran en lecture seule) : blessé, à terre, convalescent et chargé
     * d'effets ; puis citoyen, la ligne en barre d'action.
     */
    private static final boolean DIAGNOSTIC = Boolean.getBoolean("oneforallsurvival.soinShots.diagnostic");

    /**
     * Mode du repère des médecins (lot M2, tâche 4, {@code -PsoinShotsRepere}) : le joueur du client est médecin, le patient
     * d'essai tombe à terre ; repère vu dans le champ, sur les côtés, derrière, de loin, caché par un mur, effacé au
     * relevage et à la déconnexion ; puis images par seconde sans et avec 20 repères (F10).
     */
    private static final boolean REPERE = Boolean.getBoolean("oneforallsurvival.soinShots.repere");
    /**
     * Mode du menotté (lot P1, tâche 5, {@code -PsoinShotsMenotte}) : le joueur du client, téléphone ouvert, est menotté par le
     * patient d'essai devenu policier (vrai chemin du serveur) : bandeau, téléphone refermé, sprint coupé, touche « se
     * débattre » frappée par {@code KeyboardHandler.keyPress} (maintenue au-delà de 2 s, relâchée, inerte sous le chat),
     * quêtes refusées, inventaire permis, puis libéré par la lutte.
     */
    private static final boolean MENOTTE = Boolean.getBoolean("oneforallsurvival.soinShots.menotte");
    /** Ce que le serveur dit de la lutte, relevé par une étape et lu par la suivante. */
    private static volatile boolean lutteServeur;
    /**
     * Mode du sang neutre (lot M3, tâche 5, {@code -PsoinShotsSang}, avec le pack) : noms et infobulles des poches et des
     * seringues lus sur le vrai client en français et en anglais, survol à l'écran, manuel d'hématologie, perfusion d'une
     * poche d'un autre groupe, prélèvement sur soi et sur un autre joueur, testeur.
     */
    private static final boolean SANG = Boolean.getBoolean("oneforallsurvival.soinShots.sang");

    /** Mode des visuels du policier (lot P1, tâche 10, {@code -PsoinShotsPolice}) : voir {@link PoliceVisuels}. */
    private static final boolean POLICE = Boolean.getBoolean("oneforallsurvival.soinShots.police");

    /** Mode des images du bureau du maire (lot maire M2, {@code -PsoinShotsBureau}) : voir {@link BureauVisuels}. */
    private static final boolean BUREAU = Boolean.getBoolean("oneforallsurvival.soinShots.bureau");

    /** Images dessinées depuis le début du jeu, et ce qu'il faut refaire à chaque image (maintenir 20 repères). */
    private static volatile long imagesVues;
    private static volatile Runnable maintien;
    /** Plus haut et plus bas atteints par le joueur du client depuis la dernière remise à zéro (échantillon par image). */
    private static volatile double yHaut = -1e9;
    private static volatile double yBas = 1e9;

    /** Mode du dossier médical (lot M3, tâche 7, {@code -PsoinShotsDossier}) : voir {@link DossierVisuels}. */
    private static final boolean DOSSIER_SHOTS = Boolean.getBoolean("oneforallsurvival.soinShots.dossier");

    /** {@code -PsoinShotsPaillasse} : l'essai réel à un client du lot M3 (tâche 8), voir {@link PaillasseVisuels}. */
    private static final boolean PAILLASSE = Boolean.getBoolean("oneforallsurvival.soinShots.paillasse");

    /** {@code -PsoinShotsCoffret} : le coffret électrique médical à l'écran (lot M5, tâche 1), voir {@link CoffretVisuels}. */
    private static final boolean COFFRET = Boolean.getBoolean("oneforallsurvival.soinShots.coffret");

    /** {@code -PsoinShotsAllonge} : s'allonger sur la table d'opération (lot M5, tâche 3), voir {@link AlongeVisuels}. */
    private static final boolean ALLONGE = Boolean.getBoolean("oneforallsurvival.soinShots.allonge");

    /** {@code -PsoinShotsCliche} : le cliché de radiographie à l'écran (lot M5, tâche 4), voir {@link ClicheVisuels}. */
    private static final boolean CLICHE = Boolean.getBoolean("oneforallsurvival.soinShots.cliche");

    /** {@code -PsoinShotsAutoclave} : l'autoclave à l'écran (lot M5, tâche 7), voir {@link AutoclaveVisuels}. */
    private static final boolean AUTOCLAVE = Boolean.getBoolean("oneforallsurvival.soinShots.autoclave");

    /** {@code -PsoinShotsCentrifuge} : la centrifugeuse et le purificateur à l'écran (lot M5, tâche 8), voir {@link CentrifugeVisuels}. */
    private static final boolean CENTRIFUGE = Boolean.getBoolean("oneforallsurvival.soinShots.centrifuge");

    /** {@code -PsoinShotsPharmacie} : les quatre machines de la pharmacie (lot M6), voir {@link PharmacieVisuels}. */
    private static final boolean PHARMACIE = Boolean.getBoolean("oneforallsurvival.soinShots.pharmacie");

    /** {@code -PsoinShotsHopital} : la salle en conditions réelles (lot M5, tâche 11), voir {@link HopitalVisuels}. */
    private static final boolean HOPITAL = Boolean.getBoolean("oneforallsurvival.soinShots.hopital");

    /** {@code -PsoinShotsSalle} : lit, moniteurs, perfusion à un vrai client (lot M6), voir {@link SalleVisuels}. */
    private static final boolean SALLE = Boolean.getBoolean("oneforallsurvival.soinShots.salle");

    /** {@code -PsoinShotsSejour} : la chambre câblée et la chaîne complète (lot M6), voir {@link SejourVisuels}. */
    private static final boolean SEJOUR = Boolean.getBoolean("oneforallsurvival.soinShots.sejour");

    /** {@code -PsoinShotsOperation} : l'opération à l'écran (lot M5, tâche 10), voir {@link OperationVisuels}. */
    private static final boolean OPERATION = Boolean.getBoolean("oneforallsurvival.soinShots.operation");

    private enum Phase { ATTENTE_TITRE, ENTREE, ATTENTE_JOUEUR, JEU, SORTIE, RETOUR, FIN }

    /**
     * Une étape : attendre {@code attente} secondes depuis la précédente, puis agir dès que {@code pret} est vrai ; au-delà
     * de {@code delai} secondes de plus, l'étape échoue sans agir.
     */
    record Etape(double attente, String nom, Consumer<Minecraft> action,
            java.util.function.Predicate<Minecraft> pret, double delai) {
        Etape(double attente, String nom, Consumer<Minecraft> action) {
            this(attente, nom, action, mc -> true, 0);
        }
    }

    /** Coups reçus par le joueur du client (serveur intégré, même JVM) et le type du dernier. */
    private static final java.util.concurrent.atomic.AtomicInteger COUPS = new java.util.concurrent.atomic.AtomicInteger();
    private static volatile String dernierCoup = "";
    private static volatile float sommeServeur = -1f;

    /** Les messages de la barre d'action reçus (clé et texte), pour le compte rendu du soin. */
    private static final List<String> BARRES = new java.util.concurrent.CopyOnWriteArrayList<>();

    @SubscribeEvent
    public static void onBarre(net.minecraftforge.client.event.ClientChatReceivedEvent event) {
        if (event instanceof net.minecraftforge.client.event.ClientChatReceivedEvent.System s && s.isOverlay()) {
            var c = event.getMessage();
            BARRES.add((c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t ? t.getKey() : "")
                    + "|" + c.getString());
        }
    }

    static boolean barreOuChat(String cle) {
        return BARRES.stream().anyMatch(b -> b.startsWith(cle + "|"));
    }

    static void effacerBarres() {
        BARRES.clear();
    }

    @SubscribeEvent
    public static void onHurt(net.minecraftforge.event.entity.living.LivingHurtEvent event) {
        if (ACTIF && event.getEntity() instanceof ServerPlayer p && !PATIENT.equals(p.getGameProfile().getName())) {
            COUPS.incrementAndGet();
            dernierCoup = event.getSource().getMsgId();
        }
    }

    private static final long DEBUT_NS = System.nanoTime();
    private static final List<String> IMAGES = new ArrayList<>();
    private static final List<String> ECHECS = new ArrayList<>();
    static final List<Etape> ETAPES = new ArrayList<>();

    private static Phase phase = Phase.ATTENTE_TITRE;
    private static long debutPhaseNs = System.nanoTime();
    private static boolean fait;
    private static int indice;
    private static FilmCapture images;
    static volatile JoueurDeTest patient;
    private static volatile boolean termineEcrit;

    static {
        if (ACTIF) {
            Thread chien = new Thread(() -> {
                try {
                    Thread.sleep((long) ((GARDE_S + 40) * 1000));
                    LOG.error("[soin-essai] FAIL délai de garde de la JVM dépassé : arrêt forcé");
                    ecrireTermine("garde de la JVM");
                    Runtime.getRuntime().halt(2);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }, "soin-essai-garde");
            chien.setDaemon(true);
            chien.start();
        }
    }

    private SoinShots() {}

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (!ACTIF || event.phase != TickEvent.Phase.END || phase == Phase.FIN) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        imagesVues++;
        Runnable m = maintien;
        if (m != null) {
            m.run();
        }
        if (mc.player != null) {
            yHaut = Math.max(yHaut, mc.player.getY());
            yBas = Math.min(yBas, mc.player.getY());
        }
        if (secondes(DEBUT_NS) > GARDE_S) {
            echec("garde", "délai de garde dépassé à la phase " + phase);
            finir(mc);
            return;
        }
        try {
            avancer(mc, secondes(debutPhaseNs));
        } catch (RuntimeException e) {
            LOG.error("[soin-essai] exception à la phase {}", phase, e);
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
                        images = new FilmCapture(mc.gameDirectory.toPath().resolve(DOSSIER), "Lost Island | soin");
                    } catch (IOException e) {
                        throw new IllegalStateException(e);
                    }
                    journal("titre atteint");
                    passer(Phase.ENTREE);
                } else if (s > 600) {
                    echec("titre", "titre jamais atteint");
                    finir(mc);
                }
            }
            case ENTREE -> entrer(mc);
            case ATTENTE_JOUEUR -> {
                if (mc.player != null && mc.level != null && mc.getSingleplayerServer() != null && mc.screen == null) {
                    mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                    mc.getTutorial().stop();
                    preparer(mc);
                    composer();
                    passer(Phase.JEU);
                } else if (s > 120) {
                    echec("monde", "joueur absent après 120 s");
                    finir(mc);
                }
            }
            case JEU -> {
                if (indice >= ETAPES.size()) {
                    passer(Phase.SORTIE);
                    return;
                }
                Etape e = ETAPES.get(indice);
                if (s >= e.attente()) {
                    boolean pret = e.pret().test(mc);
                    if (!pret && s <= e.attente() + e.delai()) {
                        return;
                    }
                    if (pret) {
                        journal("étape " + e.nom());
                        e.action().accept(mc);
                    } else {
                        echec(e.nom(), "condition jamais atteinte en " + e.delai() + " s");
                    }
                    indice++;
                    debutPhaseNs = System.nanoTime();
                }
            }
            case SORTIE -> {
                if (!fait) {
                    fait = true;
                    mc.options.keyShift.setDown(false);
                    if (mc.screen != null) {
                        mc.setScreen(null);
                    }
                    MinecraftServer serveur = mc.getSingleplayerServer();
                    serveur.execute(() -> {
                        if (patient != null && patient.connecte()) {
                            patient.quitter();
                        }
                    });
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
            journal("ancien monde d'essai effacé");
        }
        mc.tell(() -> {
            LevelSettings reglages = new LevelSettings(MONDE, GameType.SURVIVAL, false, Difficulty.PEACEFUL, false,
                    new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(MONDE, reglages, new WorldOptions(0L, false, false),
                    acces -> acces.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                            .createWorldDimensions());
            passer(Phase.ATTENTE_JOUEUR);
        });
    }

    private static void preparer(Minecraft mc) {
        MinecraftServer serveur = mc.getSingleplayerServer();
        for (String c : List.of("gamerule doDaylightCycle false", "weather clear 100000", "time set 6000",
                "gamerule naturalRegeneration false")) {
            commande(serveur, c);
        }
        serveur.execute(() -> {
            ServerLevel monde = serveur.overworld();
            int sol = monde.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
            patient = JoueurDeTest.rejoindre(monde, PATIENT, new Vec3(0.5, sol, 2.5));
        });
    }

    // --- Le déroulé ------------------------------------------------------------------------------------------------

    private static void composer() {
        if (SEJOUR) {
            SejourVisuels.composer();
            return;
        }
        if (SALLE) {
            SalleVisuels.composer();
            return;
        }
        if (HOPITAL) {
            HopitalVisuels.composer();
            return;
        }
        if (OPERATION) {
            OperationVisuels.composer();
            return;
        }
        if (PHARMACIE) {
            PharmacieVisuels.composer();
            return;
        }
        if (CENTRIFUGE) {
            CentrifugeVisuels.composer();
            return;
        }
        if (AUTOCLAVE) {
            AutoclaveVisuels.composer();
            return;
        }
        if (COFFRET) {
            CoffretVisuels.composer();
            return;
        }
        if (CLICHE) {
            ClicheVisuels.composer();
            return;
        }
        if (ALLONGE) {
            AlongeVisuels.composer();
            return;
        }
        if (PAILLASSE) {
            PaillasseVisuels.composer();
            return;
        }
        if (BUREAU) {
            BureauVisuels.composer();
            return;
        }
        if (POLICE) {
            PoliceVisuels.composer();
            return;
        }
        if (DOSSIER_SHOTS) {
            DossierVisuels.composer();
            return;
        }
        if (SANG) {
            sang("1280x720", 1280, 720, 2);
            sang("320x240", 640, 480, 2);
            return;
        }
        if (MENOTTE) {
            menotte("1280x720", 1280, 720, 2);
            menotte("320x240", 640, 480, 2);
            menotte("echelle4", 1920, 1040, 4);
            return;
        }
        if (REPERE) {
            repere("1280x720", 1280, 720, 2);
            repere("320x240", 640, 480, 2);
            images20Reperes();
            return;
        }
        if (CONVALESCENCE) {
            convalescence("1280x720", 1280, 720, 2);
            convalescence("320x240", 640, 480, 2);
            return;
        }
        if (REEL) {
            reel("1280x720", 1280, 720, 2);
            reel("320x240", 640, 480, 2);
            return;
        }
        if (A_TERRE) {
            aTerre("1280x720", 1280, 720, 2);
            aTerre("320x240", 640, 480, 2);
            return;
        }
        if (ACCEPTATION) {
            acceptation();
            return;
        }
        if (BLESSURES) {
            BlessuresVisuels.composer();
            return;
        }
        if (SAIGNEMENT) {
            saignement("1280x720", 1280, 720, 2);
            saignement("320x240", 640, 480, 2);
            return;
        }
        if (BLESSE) {
            blesse("1280x720", 1280, 720, 2);
            blesse("320x240", 640, 480, 2);
            return;
        }
        if (DIAGNOSTIC) {
            diagnostic("1280x720", 1280, 720, 2);
            diagnostic("320x240", 640, 480, 2);
            return;
        }
        if (DEFIB) {
            defibrillateur("1280x720", 1280, 720, 2);
            defibrillateur("320x240", 640, 480, 2);
            return;
        }
        if (BANDAGE) {
            bandage("1280x720", 1280, 720, 2);
            bandage("320x240", 640, 480, 2);
            return;
        }
        taille("1280x720", 1280, 720, 2);
        taille("320x240", 640, 480, 2);
    }

    /** Le joueur du client, côté serveur intégré. */
    static void surLeServeur(Minecraft mc, Consumer<ServerPlayer> action) {
        MinecraftServer serveur = mc.getSingleplayerServer();
        UUID id = mc.player.getUUID();
        serveur.execute(() -> action.accept(serveur.getPlayerList().getPlayer(id)));
    }

    /** Avancer en sprint (touches du jeu maintenues). */
    private static void courir(Minecraft mc, boolean oui) {
        mc.options.keyUp.setDown(oui);
        mc.options.keySprint.setDown(oui);
    }

    private static boolean blesseConnu(Minecraft mc) {
        return mc.player.hasEffect(dev.oneforallsurvival.medical.MedicalRegistry.WOUNDED.get());
    }

    /**
     * Les icônes « Saignement » et « Garrot » (lot M4, tâche 3) : un bras saigne, une jambe est sous garrot ; HUD, puis
     * chaque icône survolée dans l'inventaire.
     */
    private static void saignement(String t, int largeur, int hauteur, int echelle) {
        ETAPES.add(new Etape(0.5, t + " fenêtre", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle); // en mémoire seulement
            mc.resizeDisplay();
            surLeServeur(mc, joueur -> {
                joueur.removeAllEffects();
                dev.oneforallsurvival.medical.BodyWounds.clear(joueur);
                SaignementGameTests.saigne(joueur, ichttt.mods.firstaid.api.enums.EnumPlayerPart.LEFT_ARM,
                        dev.oneforallsurvival.medical.WoundKind.BLEED_LIGHT);
                dev.oneforallsurvival.medical.BodyWounds.add(joueur, new dev.oneforallsurvival.medical.Wound(
                        ichttt.mods.firstaid.api.enums.EnumPlayerPart.LEFT_LEG,
                        dev.oneforallsurvival.medical.WoundKind.BLEED_SEVERE, 0L, 0,
                        dev.oneforallsurvival.medical.BleedingRules.TOURNIQUET));
                dev.oneforallsurvival.medical.WoundsService.onChangedDimension(
                        new net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent(joueur,
                                joueur.level().dimension(), joueur.level().dimension()));
            });
        }));
        ETAPES.add(new Etape(1.5, t + " HUD", mc -> capturer(mc, t + "-saignement-hud", "icônes au HUD")));
        ETAPES.add(new Etape(0.5, t + " inventaire", mc -> mc.setScreen(
                new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player))));
        for (int i = 0; i < 2; i++) {
            int rang = i;
            ETAPES.add(new Etape(0.5, t + " survoler l'effet " + rang, mc -> {
                if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen e) {
                    souris(mc, e.getGuiLeft() + 176 + 2 + 16, e.getGuiTop() + 16 + 33 * rang);
                } else {
                    echec(t + " inventaire", "inventaire absent : " + mc.screen);
                }
            }));
            ETAPES.add(new Etape(0.5, t + " image " + rang,
                    mc -> capturer(mc, t + "-saignement-inventaire-" + rang, "inventaire, effet survolé " + rang)));
        }
        ETAPES.add(new Etape(0.2, t + " fermer", mc -> mc.setScreen(null)));
    }

    /** Le blessé : témoin de sprint, chute mortelle, pas d'écran de mort, effet, sprint coupé, HUD, inventaire. */
    private static void blesse(String t, int largeur, int hauteur, int echelle) {
        double[] depart = new double[3];
        ETAPES.add(new Etape(0.5, t + " fenêtre", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle); // en mémoire seulement
            mc.resizeDisplay();
            surLeServeur(mc, joueur -> {
                for (PartState p : FirstAidBody.parts(joueur)) {
                    FirstAidBody.set(joueur, p.part(), p.max());
                }
                joueur.getFoodData().setFoodLevel(20);
                joueur.removeEffect(dev.oneforallsurvival.medical.MedicalRegistry.WOUNDED.get());
                if (patient != null) {
                    patient.joueur().teleportTo(patient.joueur().getX() + 30, patient.joueur().getY(),
                            patient.joueur().getZ());
                }
            });
            preparerSoi(mc, BANDAGE_ID, 0f);
        }));
        // 1. Témoin : sain, le joueur sprinte bien avec les mêmes touches (effets d'un passage précédent retirés).
        ETAPES.add(new Etape(1.0, t + " témoin sprint", mc -> {
            surLeServeur(mc, joueur -> joueur.removeAllEffects());
            courir(mc, true);
        }));
        ETAPES.add(new Etape(0.8, t + " témoin vu", mc -> {
            if (!mc.player.isSprinting()) {
                echec(t + " témoin", "le joueur sain ne sprinte pas : le contrôle ne prouverait rien");
            }
            journal("témoin : sprint " + mc.player.isSprinting());
            courir(mc, false);
        }));
        // 2. La chute mortelle (1 000 points), reçue par le vrai chemin des dégâts du serveur.
        ETAPES.add(new Etape(1.0, t + " chute", mc -> {
            preparerSoi(mc, BANDAGE_ID, 0f);
            surLeServeur(mc, joueur -> {
                joueur.hurt(joueur.damageSources().fall(), 1000f);
                // First Aid aveugle un coup à la tête (cécité au coup) : la cécité empêche aussi le sprint et
                // fausserait le contrôle. On ne garde que « Blessé ».
                var effet = dev.oneforallsurvival.medical.MedicalRegistry.WOUNDED.get();
                for (var e : List.copyOf(joueur.getActiveEffects())) {
                    if (e.getEffect() != effet) {
                        joueur.removeEffect(e.getEffect());
                    }
                }
            });
        }));
        ETAPES.add(new Etape(1.5, t + " blessé vu", mc -> {
            if (!mc.player.isAlive() || mc.player.isDeadOrDying()
                    || mc.screen instanceof net.minecraft.client.gui.screens.DeathScreen) {
                echec(t + " chute", "mort : vie " + mc.player.getHealth() + ", écran " + mc.screen);
            }
            if (!blesseConnu(mc)) {
                echec(t + " chute", "effet Blessé inconnu du client");
            }
            journal("après la chute : vie " + mc.player.getHealth() + ", écran " + mc.screen);
            capturer(mc, t + "-k-blesse-hud", "blessé au plancher, HUD");
            depart[0] = mc.player.getX();
            depart[2] = mc.player.getZ();
            courir(mc, true);
        }));
        ETAPES.add(new Etape(1.0, t + " sprint coupé", mc -> {
            double fait = Math.hypot(mc.player.getX() - depart[0], mc.player.getZ() - depart[2]);
            journal(String.format(Locale.ROOT, "blessé, touches maintenues 1 s : sprint %s, %.2f blocs",
                    mc.player.isSprinting(), fait));
            if (mc.player.isSprinting()) {
                echec(t + " sprint", "le blessé sprinte");
            }
            if (fait < 0.5) {
                echec(t + " sprint", "le joueur n'a pas avancé : " + fait);
            }
            List<String> effets = mc.player.getActiveEffects().stream()
                    .map(e -> String.valueOf(ForgeRegistries.MOB_EFFECTS.getKey(e.getEffect()))).toList();
            journal("effets vus du client : " + effets);
            if (mc.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS)) {
                echec(t + " sprint", "cécité présente : le contrôle ne prouve rien");
            }
            courir(mc, false);
        }));
        ETAPES.add(new Etape(0.5, t + " inventaire", mc -> mc.setScreen(
                new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player))));
        ETAPES.add(new Etape(0.5, t + " survoler l'effet", mc -> {
            if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen e) {
                // Effets à droite du panneau, en icônes seules (panneau des recettes ouvert) : le premier est survolé.
                souris(mc, e.getGuiLeft() + 176 + 2 + 16, e.getGuiTop() + 16);
            } else {
                echec(t + " inventaire", "inventaire absent : " + mc.screen);
            }
        }));
        ETAPES.add(new Etape(0.5, t + " image inventaire", mc -> {
            capturer(mc, t + "-l-blesse-inventaire", "inventaire avec l'effet Blessé");
            mc.setScreen(null);
        }));
    }

    // --- Le menotté (lot P1, tâche 5) -------------------------------------------------------------------------------

    private static void touche(Minecraft mc, int code, int action) {
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), code, org.lwjgl.glfw.GLFW.glfwGetKeyScancode(code), action, 0);
    }

    private static void releverLaLutte(Minecraft mc) {
        surLeServeur(mc, joueur -> lutteServeur = dev.oneforallsurvival.police.RestraintService.isStruggling(joueur));
    }

    private static void attendreLutte(String nom, boolean voulue, String quoi) {
        ETAPES.add(new Etape(0.5, nom + " relevé", SoinShots::releverLaLutte));
        ETAPES.add(new Etape(0.5, nom, mc -> {
            journal(quoi + " : le serveur dit lutte = " + lutteServeur);
            if (lutteServeur != voulue) {
                echec(nom, "lutte au serveur " + lutteServeur + ", voulue " + voulue);
            }
        }));
    }

    private static void menotte(String t, int largeur, int hauteur, int echelle) {
        double[] depart = new double[2];
        int x = org.lwjgl.glfw.GLFW.GLFW_KEY_X;
        int appui = org.lwjgl.glfw.GLFW.GLFW_PRESS;
        int relache = org.lwjgl.glfw.GLFW.GLFW_RELEASE;
        ETAPES.add(new Etape(0.5, t + " fenêtre", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle); // en mémoire seulement
            mc.resizeDisplay();
            patientEnFace(mc);
            surLeServeur(mc, joueur -> {
                dev.oneforallsurvival.police.RestraintService.release(joueur,
                        dev.oneforallsurvival.police.RestraintService.Reason.STAFF, null);
                dev.oneforallsurvival.police.RestraintService.useRoll(() -> 99.9);
                joueur.getInventory().clearContent();
                joueur.removeAllEffects();
                joueur.getFoodData().setFoodLevel(20);
                for (PartState p : FirstAidBody.parts(joueur)) {
                    FirstAidBody.set(joueur, p.part(), p.max());
                }
                dev.oneforallsurvival.role.RoleSavedData.get(joueur.server).book().assign(patient.uuid(),
                        dev.oneforallsurvival.role.RoleBook.POLICE_ROLE_ID);
                // HUD chargé (leçon du 2026-12-09) : chat plein et icônes d'effets à droite.
                joueur.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.LUCK, 2400));
                joueur.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, 2400));
                for (int i = 1; i <= 12; i++) {
                    joueur.sendSystemMessage(Component.literal("Ligne de chat " + i + " : la ville parle encore."));
                }
            });
        }));
        // 1. Témoin : libre, le joueur sprinte avec les mêmes touches.
        ETAPES.add(new Etape(1.0, t + " témoin sprint", mc -> courir(mc, true)));
        ETAPES.add(new Etape(0.8, t + " témoin vu", mc -> {
            if (!mc.player.isSprinting()) {
                echec(t + " témoin", "le joueur libre ne sprinte pas : le contrôle ne prouverait rien");
            }
            journal("témoin libre : sprint " + mc.player.isSprinting() + ", menotté "
                    + dev.oneforallsurvival.police.client.RestraintClient.isCuffed());
            courir(mc, false);
        }));
        // 2. Le téléphone ouvert avant les menottes.
        ETAPES.add(new Etape(0.8, t + " téléphone en main", mc -> {
            preparerSoi(mc, TELEPHONE, 0f);
            // Un seul téléphone et chargé : batterie vide, le serveur refuse l'ouverture.
            surLeServeur(mc, joueur -> {
                ItemStack telephone = new ItemStack(ForgeRegistries.ITEMS.getValue(TELEPHONE));
                dev.oneforallsurvival.phone.PhoneItem.store(telephone, dev.oneforallsurvival.phone.PhoneConfig.capacity());
                joueur.getInventory().setItem(0, telephone);
            });
        }));
        ETAPES.add(new Etape(1.0, t + " ouvrir le téléphone", SoinShots::clicSouris));
        ETAPES.add(new Etape(2.5, t + " téléphone ouvert", mc -> {
            journal("avant les menottes, écran : " + (mc.screen == null ? "aucun" : mc.screen.getClass().getSimpleName()));
            if (mc.screen == null) {
                echec(t + " téléphone", "le téléphone ne s'est pas ouvert : sa fermeture ne prouverait rien");
            }
            surLeServeur(mc, joueur -> {
                patient.joueur().getInventory().setItem(patient.joueur().getInventory().selected,
                        new ItemStack(dev.oneforallsurvival.police.PoliceRegistry.HANDCUFFS.get()));
                dev.oneforallsurvival.police.StunEffect.apply(joueur, 400);
                var sortie = dev.oneforallsurvival.police.RestraintService.cuff(patient.joueur(), joueur,
                        net.minecraft.world.InteractionHand.MAIN_HAND);
                dev.oneforallsurvival.police.StunEffect.remove(joueur);
                journal("pose des menottes : " + sortie);
            });
        }));
        ETAPES.add(new Etape(1.5, t + " bandeau", mc -> {
            boolean menotte = dev.oneforallsurvival.police.client.RestraintClient.isCuffed();
            journal("après la pose : client menotté " + menotte + ", écran "
                    + (mc.screen == null ? "aucun" : mc.screen.getClass().getSimpleName()));
            if (!menotte) {
                echec(t + " bandeau", "le client ne se sait pas menotté");
            }
            if (mc.screen != null) {
                echec(t + " téléphone", "écran resté ouvert : " + mc.screen.getClass().getName());
            }
            capturer(mc, t + "-a-bandeau", "menotté : bandeau, chat plein, effets");
        }));
        // 3. Sprint coupé, marche possible.
        ETAPES.add(new Etape(0.5, t + " sprint menotté", mc -> {
            depart[0] = mc.player.getX();
            depart[1] = mc.player.getZ();
            viser(mc, 90f, 0f);
            courir(mc, true);
        }));
        ETAPES.add(new Etape(1.5, t + " sprint coupé", mc -> {
            double fait = Math.hypot(mc.player.getX() - depart[0], mc.player.getZ() - depart[1]);
            journal(String.format(Locale.ROOT, "menotté, touches maintenues 1,5 s : sprint %s, %.2f blocs",
                    mc.player.isSprinting(), fait));
            if (mc.player.isSprinting()) {
                echec(t + " sprint", "le menotté sprinte");
            }
            if (fait < 0.5) {
                echec(t + " sprint", "le joueur n'a pas avancé : " + fait);
            }
            courir(mc, false);
            viser(mc, 0f, 0f);
        }));
        // 4. La vraie touche, maintenue plus de 2 s (le client la redit), puis relâchée.
        ETAPES.add(new Etape(0.5, t + " appui sur X", mc -> touche(mc, x, appui)));
        attendreLutte(t + " lutte tôt", true, "X depuis 0,5 s");
        ETAPES.add(new Etape(2.5, t + " lutte longue", mc -> journal("X toujours tenue")));
        attendreLutte(t + " lutte après 3,5 s", true, "X depuis 3,5 s, au-delà du silence de 2 s");
        ETAPES.add(new Etape(0.2, t + " relâcher X", mc -> touche(mc, x, relache)));
        attendreLutte(t + " relâchée", false, "X relâchée");
        // 5. Sous le chat, la touche ne compte pas.
        ETAPES.add(new Etape(0.5, t + " chat", mc -> mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen(""))));
        ETAPES.add(new Etape(0.5, t + " X dans le chat", mc -> touche(mc, x, appui)));
        attendreLutte(t + " chat sans lutte", false, "X tapée dans le chat");
        ETAPES.add(new Etape(0.2, t + " fermer le chat", mc -> {
            touche(mc, x, relache);
            if (!(mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen)) {
                echec(t + " chat", "le chat n'est pas resté ouvert : " + mc.screen);
            }
            mc.setScreen(null);
        }));
        // 6. Les quêtes (écran ouvert par une touche, côté client) sont refusées ; l'inventaire reste permis.
        ETAPES.add(new Etape(0.5, t + " J", mc -> touche(mc, org.lwjgl.glfw.GLFW.GLFW_KEY_J, appui)));
        ETAPES.add(new Etape(0.3, t + " J relâchée", mc -> touche(mc, org.lwjgl.glfw.GLFW.GLFW_KEY_J, relache)));
        ETAPES.add(new Etape(0.7, t + " quêtes refusées", mc -> {
            journal("après J : écran " + (mc.screen == null ? "aucun" : mc.screen.getClass().getSimpleName()));
            if (mc.screen != null) {
                echec(t + " quêtes", "écran ouvert : " + mc.screen.getClass().getName());
                mc.setScreen(null);
            }
        }));
        ETAPES.add(new Etape(0.5, t + " inventaire", mc -> mc.setScreen(
                new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player))));
        ETAPES.add(new Etape(0.8, t + " inventaire permis", mc -> {
            if (!(mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen)) {
                echec(t + " inventaire", "l'inventaire est refusé : " + mc.screen);
            }
            capturer(mc, t + "-b-inventaire", "menotté, inventaire ouvert");
            mc.setScreen(null);
        }));
        // 7. La lutte finit par libérer : tirage heureux, touche tenue.
        ETAPES.add(new Etape(0.5, t + " tirage heureux", mc -> {
            surLeServeur(mc, joueur -> dev.oneforallsurvival.police.RestraintService.useRoll(() -> 0.0));
            touche(mc, x, appui);
        }));
        ETAPES.add(new Etape(2.5, t + " libéré", mc -> {
            touche(mc, x, relache);
            boolean menotte = dev.oneforallsurvival.police.client.RestraintClient.isCuffed();
            journal("après la lutte : client menotté " + menotte);
            if (menotte) {
                echec(t + " libéré", "le client se croit encore menotté");
            }
            capturer(mc, t + "-c-libere", "libéré : plus de bandeau");
            surLeServeur(mc, joueur -> {
                dev.oneforallsurvival.police.RestraintService.useRoll(null);
                joueur.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        joueur.getBoundingBox().inflate(12)).forEach(net.minecraft.world.entity.Entity::discard);
            });
        }));
    }

    // --- Le joueur à terre (lot M2, tâche 3) -----------------------------------------------------------------------

    private static final ResourceLocation TELEPHONE = new ResourceLocation("oneforallsurvival", "phone");

    private static boolean aTerreConnu(Minecraft mc) {
        return mc.player.hasEffect(dev.oneforallsurvival.medical.MedicalRegistry.DOWNED.get());
    }

    private static void methode(Minecraft mc, String nom) {
        try {
            Method m = Minecraft.class.getDeclaredMethod(nom);
            m.setAccessible(true);
            m.invoke(mc);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void remettreAZero() {
        yHaut = -1e9;
        yBas = 1e9;
    }

    /** Le coup d'un vrai joueur (le patient d'essai) : même chemin que le jeu, 1 000 points. */
    private static void mettreATerre(Minecraft mc) {
        surLeServeur(mc, joueur -> {
            joueur.invulnerableTime = 0;
            joueur.hurt(joueur.damageSources().playerAttack(patient.joueur()), 1000f);
        });
    }

    private static void aTerre(String t, int largeur, int hauteur, int echelle) {
        double[] depart = new double[3];
        ETAPES.add(new Etape(0.5, t + " fenêtre", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle); // en mémoire seulement
            mc.resizeDisplay();
            sain(mc);
            surLeServeur(mc, joueur -> {
                joueur.getInventory().clearContent();
                joueur.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.APPLE, 8));
                joueur.getInventory().setItem(1, new ItemStack(ForgeRegistries.ITEMS.getValue(TELEPHONE)));
                dev.oneforallsurvival.medical.DownedService.revive(joueur,
                        dev.oneforallsurvival.medical.DownedService.Revival.STAFF);
                if (patient != null) {
                    patient.joueur().teleportTo(patient.joueur().getX(), patient.joueur().getY(), 12.5);
                }
            });
            preparerSoi(mc, new ResourceLocation("minecraft", "apple"), 0f);
        }));
        // 1. Témoins debout : saut, accroupi, clic (usage, coup).
        ETAPES.add(new Etape(1.0, t + " témoin saut", mc -> {
            sain(mc);
            remettreAZero();
            mc.options.keyJump.setDown(true);
            mc.options.keyShift.setDown(false);
        }));
        ETAPES.add(new Etape(1.0, t + " témoin saut lu", mc -> {
            mc.options.keyJump.setDown(false);
            double saut = yHaut - yBas;
            journal(String.format(Locale.ROOT, "témoin : saut de %.2f bloc", saut));
            if (saut < 0.3) {
                echec(t + " témoin", "le joueur debout ne saute pas (" + saut + ") : le contrôle ne prouverait rien");
            }
            mc.options.keyShift.setDown(true);
        }));
        ETAPES.add(new Etape(0.6, t + " témoin accroupi lu", mc -> {
            journal("témoin : accroupi " + mc.player.isShiftKeyDown() + ", pose " + mc.player.getPose());
            if (!mc.player.isShiftKeyDown()) {
                echec(t + " témoin", "le joueur debout ne s'accroupit pas");
            }
            mc.options.keyShift.setDown(false);
        }));
        ETAPES.add(new Etape(0.6, t + " témoin clic", mc -> {
            surLeServeur(mc, joueur -> joueur.getFoodData().setFoodLevel(10)); // une pomme ne se mange pas rassasié
            methode(mc, "startUseItem");
            methode(mc, "startAttack");
        }));
        ETAPES.add(new Etape(0.12, t + " témoin clic lu", mc -> {
            journal("témoin : main qui balance " + mc.player.swinging + ", usage en cours " + mc.player.isUsingItem());
            if (!mc.player.swinging && !mc.player.isUsingItem()) {
                echec(t + " témoin", "le clic debout ne lance ni geste ni usage : swinging " + mc.player.swinging
                        + ", usage " + mc.player.isUsingItem());
            }
            mc.options.keyUse.setDown(false);
        }));
        // 2. Écran de coffre ouvert au moment de la chute (F9), usage en cours arrêté.
        ETAPES.add(new Etape(1.5, t + " coffre ouvert", mc -> surLeServeur(mc, joueur -> {
            joueur.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.APPLE, 8));
            joueur.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND); // usage long, en cours à la chute
            joueur.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inv, p) -> net.minecraft.world.inventory
                    .ChestMenu.threeRows(id, inv), Component.literal("Coffre d'essai")));
        })));
        ETAPES.add(new Etape(0.3, t + " coffre vu", mc -> {
            journal("avant la chute : écran " + mc.screen + ", usage en cours " + mc.player.isUsingItem());
            if (!mc.player.isUsingItem()) {
                echec(t + " F9", "aucun usage en cours avant la chute : le contrôle ne prouverait rien");
            }
            if (!(mc.screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen)) {
                echec(t + " F9", "le coffre n'est pas ouvert avant la chute : " + mc.screen);
            }
            mettreATerre(mc);
        }, mc -> mc.screen != null, 3));
        ETAPES.add(new Etape(0.8, t + " coffre fermé ?", mc -> {
            journal("après la chute : écran " + mc.screen + ", effet à terre connu " + aTerreConnu(mc)
                    + ", pose " + mc.player.getPose() + ", hauteur " + mc.player.getBbHeight());
            if (mc.screen != null) {
                echec(t + " F9", "un écran reste ouvert après la chute : " + mc.screen);
                mc.setScreen(null);
            }
            if (!aTerreConnu(mc)) {
                echec(t + " chute", "effet « À terre » inconnu du client");
            }
            if (mc.player.isUsingItem()) {
                echec(t + " chute", "un usage reste en cours à terre");
            }
            if (mortVu(mc)) {
                echec(t + " chute", "joueur mort ou écran de mort");
            }
        }));
        // 3. Écran de l'inventaire client (pas de menu serveur) ouvert à la chute : relevé, puis re-tombé.
        ETAPES.add(new Etape(0.3, t + " relever pour l'inventaire", mc -> surLeServeur(mc, joueur ->
                dev.oneforallsurvival.medical.DownedService.revive(joueur,
                        dev.oneforallsurvival.medical.DownedService.Revival.STAFF))));
        ETAPES.add(new Etape(1.0, t + " inventaire debout", mc -> {
            if (aTerreConnu(mc)) {
                echec(t + " relevage", "l'effet reste connu du client après le relevage");
            }
            mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        }));
        ETAPES.add(new Etape(0.5, t + " inventaire chute", mc -> mettreATerre(mc)));
        ETAPES.add(new Etape(0.8, t + " inventaire fermé ?", mc -> {
            journal("inventaire ouvert à la chute -> écran " + mc.screen);
            if (mc.screen != null) {
                echec(t + " F9", "l'inventaire reste ouvert après la chute : " + mc.screen);
                mc.setScreen(null);
            }
        }));
        // 4. À terre dehors : vues, saut, accroupi, sprint, clics, ramper.
        ETAPES.add(new Etape(0.5, t + " dehors", mc -> {
            retour(mc);
            garderATerre(mc);
        }));
        ETAPES.add(new Etape(1.2, t + " image à terre", mc -> {
            if (!aTerreConnu(mc)) {
                echec(t + " dehors", "effet « À terre » inconnu");
            }
            journal("à terre : pose " + mc.player.getPose() + ", hauteur " + mc.player.getBbHeight()
                    + ", pose forcée " + mc.player.getForcedPose());
            if (mc.player.getPose() != net.minecraft.world.entity.Pose.SWIMMING) {
                echec(t + " F3", "pas couché : pose " + mc.player.getPose());
            }
            capturer(mc, t + "-a-a-terre-dehors", "à terre, première personne, bandeau du temps restant");
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        }));
        ETAPES.add(new Etape(0.8, t + " image à terre vue de dos", mc -> {
            capturer(mc, t + "-b-a-terre-troisieme-personne", "à terre, vu de derrière : couché");
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        }));
        ETAPES.add(new Etape(0.3, t + " saut à terre", mc -> {
            remettreAZero();
            mc.options.keyJump.setDown(true);
            mc.options.keyShift.setDown(true);
        }));
        ETAPES.add(new Etape(1.2, t + " saut à terre lu", mc -> {
            mc.options.keyJump.setDown(false);
            double saut = yHaut - yBas;
            journal(String.format(Locale.ROOT, "à terre, saut maintenu 1,2 s : %.3f bloc ; accroupi %s ; pose %s", saut,
                    mc.player.isShiftKeyDown(), mc.player.getPose()));
            if (saut > 0.05) {
                echec(t + " saut", "le joueur à terre saute de " + saut);
            }
            if (mc.player.isShiftKeyDown() || mc.player.isCrouching()) {
                echec(t + " accroupi", "le joueur à terre s'accroupit");
            }
            mc.options.keyShift.setDown(false);
        }));
        ETAPES.add(new Etape(0.3, t + " ramper", mc -> {
            retour(mc);
        }));
        ETAPES.add(new Etape(0.8, t + " ramper départ", mc -> {
            noter(mc, depart);
            courir(mc, true);
        }));
        ETAPES.add(new Etape(2.0, t + " ramper lu", mc -> {
            double fait = parcouru(mc, depart);
            journal(String.format(Locale.ROOT, "à terre, avancer + sprint maintenus 2 s : %.2f bloc, sprint %s, pose %s", fait,
                    mc.player.isSprinting(), mc.player.getPose()));
            if (mc.player.isSprinting()) {
                echec(t + " sprint", "le joueur à terre sprinte");
            }
            if (fait < 0.3) {
                echec(t + " ramper", "le joueur à terre n'avance pas : " + fait);
            }
            if (fait > 4.0) {
                echec(t + " ramper", "le joueur à terre avance comme un joueur debout : " + fait);
            }
            courir(mc, false);
        }));
        // 5. Gestes : clic droit pomme (refusé), clic gauche (refusé), téléphone (permis).
        ETAPES.add(new Etape(0.8, t + " gestes", mc -> {
            mc.player.swinging = false;
            mc.player.swingTime = 0;
            mc.player.getInventory().selected = 0;
            methode(mc, "startUseItem");
            methode(mc, "startAttack");
        }));
        ETAPES.add(new Etape(0.2, t + " gestes lus", mc -> {
            journal("à terre : main qui balance " + mc.player.swinging + ", usage en cours " + mc.player.isUsingItem());
            if (mc.player.swinging) {
                echec(t + " gestes", "la main balance à terre (clic refusé côté client attendu)");
            }
            if (mc.player.isUsingItem()) {
                echec(t + " gestes", "un usage commence à terre");
            }
            mc.options.keyUse.setDown(false);
        }));
        ETAPES.add(new Etape(0.8, t + " téléphone", mc -> {
            mc.player.swinging = false;
            mc.player.swingTime = 0;
            mc.player.getInventory().selected = 1;
            methode(mc, "startUseItem");
        }));
        ETAPES.add(new Etape(0.2, t + " téléphone lu", mc -> {
            journal("téléphone en main, clic droit à terre : main qui balance " + mc.player.swinging + ", écran " + mc.screen);
            if (!mc.player.swinging) {
                echec(t + " téléphone", "le clic droit sur le téléphone est refusé à terre (Q4)");
            }
        }));
        ETAPES.add(new Etape(1.5, t + " téléphone fermé", mc -> {
            if (mc.screen != null) {
                capturer(mc, t + "-c-telephone-a-terre", "téléphone ouvert à terre (Q4)");
                mc.setScreen(null);
            }
            mc.player.getInventory().selected = 0;
        }));
        // 6. Le temps qui baisse : 9 s, et un temps long (mise en page).
        ETAPES.add(new Etape(0.3, t + " temps bas", mc -> surLeServeur(mc, joueur -> {
            var etat = dev.oneforallsurvival.medical.DownedState.get(joueur).orElseThrow();
            dev.oneforallsurvival.medical.DownedState.put(joueur,
                    new dev.oneforallsurvival.medical.DownedState(180, etat.sinceGameTime()));
        })));
        ETAPES.add(new Etape(1.2, t + " image temps bas", mc -> capturer(mc, t + "-d-temps-bas",
                "à terre, il reste environ 9 secondes")));
        // 7. Inventaire : l'icône de l'effet.
        ETAPES.add(new Etape(0.3, t + " inventaire", mc -> mc.setScreen(
                new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player))));
        ETAPES.add(new Etape(0.5, t + " survoler l'effet", mc -> {
            if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen e) {
                souris(mc, e.getGuiLeft() + 176 + 2 + 16, e.getGuiTop() + 16);
            } else {
                echec(t + " inventaire", "inventaire absent : " + mc.screen);
            }
        }));
        ETAPES.add(new Etape(0.5, t + " image inventaire", mc -> {
            capturer(mc, t + "-e-inventaire-icone", "inventaire avec l'effet « À terre »");
            mc.setScreen(null);
        }));
        // 8. Plafond bas (F3) : un couloir d'un bloc de haut, le joueur à terre y est posé, puis relevé par le personnel.
        ETAPES.add(new Etape(0.3, t + " couloir", mc -> {
            surLeServeur(mc, joueur -> {
                ServerLevel monde = joueur.serverLevel();
                int sol = monde.getHeight(Heightmap.Types.MOTION_BLOCKING, 10, 3);
                for (int z = -1; z <= 8; z++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int y = 0; y <= 1; y++) {
                            boolean paroi = dx != 0;
                            net.minecraft.core.BlockPos p = new net.minecraft.core.BlockPos(10 + dx, sol + y, z);
                            boolean plafond = dx == 0 && y == 1;
                            monde.setBlock(p, paroi || plafond ? net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()
                                    : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                        }
                    }
                }
                joueur.teleportTo(monde, 10.5, sol, 1.5, 0f, 25f);
            });
        }));
        ETAPES.add(new Etape(1.0, t + " couloir : à terre dedans", mc -> {
            journal("dans le couloir : pose " + mc.player.getPose() + ", hauteur " + mc.player.getBbHeight() + ", vie "
                    + mc.player.getHealth());
            depart[1] = sommeClient(mc);
            capturer(mc, t + "-f-plafond-bas", "à terre sous un plafond d'un bloc");
        }));
        ETAPES.add(new Etape(0.3, t + " relevage sous le plafond", mc -> surLeServeur(mc, joueur ->
                dev.oneforallsurvival.medical.DownedService.revive(joueur,
                        dev.oneforallsurvival.medical.DownedService.Revival.STAFF))));
        ETAPES.add(new Etape(1.0, t + " relevé sous le plafond", mc -> {
            journal("relevé sous un plafond d'un bloc : pose " + mc.player.getPose() + ", hauteur "
                    + mc.player.getBbHeight() + ", effet à terre connu " + aTerreConnu(mc) + ", pose forcée "
                    + mc.player.getForcedPose() + ", vie " + mc.player.getHealth() + ", somme des parties "
                    + sommeClient(mc) + " (avant " + depart[1] + ")");
            if (aTerreConnu(mc)) {
                echec(t + " relevage", "l'effet reste connu du client");
            }
            if (mc.player.getForcedPose() != null) {
                echec(t + " relevage", "pose forcée restée : " + mc.player.getForcedPose());
            }
            if (mc.player.getBbHeight() > 1.5) {
                echec(t + " F3", "debout dans un couloir d'un bloc : hauteur " + mc.player.getBbHeight());
            }
            if (!mc.player.isAlive()) {
                echec(t + " F3", "mort sous le plafond");
            }
            capturer(mc, t + "-g-releve-sous-plafond", "relevé, toujours sous le plafond");
            depart[2] = mc.player.getZ();
            mc.options.keyUp.setDown(true);
        }));
        ETAPES.add(new Etape(13.0, t + " sorti du couloir", mc -> {
            mc.options.keyUp.setDown(false);
            journal(String.format(Locale.ROOT, "sorti : z %.2f (parti de %.2f), pose %s, hauteur %.2f, vie %.2f",
                    mc.player.getZ(), depart[2], mc.player.getPose(), mc.player.getBbHeight(), mc.player.getHealth()));
            if (mc.player.getZ() < 8.0) {
                echec(t + " F3", "le joueur relevé ne sort pas du couloir : z " + mc.player.getZ());
            }
        }));
        // 9. Au relevage dehors : l'écran et l'effet partent.
        ETAPES.add(new Etape(0.3, t + " retomber dehors", mc -> {
            retour(mc);
            mettreATerre(mc);
        }));
        ETAPES.add(new Etape(1.0, t + " relevage dehors", mc -> {
            if (!aTerreConnu(mc)) {
                echec(t + " relevage", "l'effet n'est pas revenu");
            }
            surLeServeur(mc, joueur -> dev.oneforallsurvival.medical.DownedService.revive(joueur,
                    dev.oneforallsurvival.medical.DownedService.Revival.STAFF));
        }));
        ETAPES.add(new Etape(0.5, t + " relevé dehors", mc -> {
            journal("relevé dehors : pose " + mc.player.getPose() + ", hauteur " + mc.player.getBbHeight()
                    + ", effet connu " + aTerreConnu(mc));
            if (aTerreConnu(mc) || mc.player.getPose() == net.minecraft.world.entity.Pose.SWIMMING) {
                echec(t + " relevage", "toujours couché ou effet resté : " + mc.player.getPose());
            }
            capturer(mc, t + "-h-releve", "relevé : plus d'écran à terre");
        }));
    }


    // --- Du coup au garde-fou (lot M2, tâche 8) ---------------------------------------------------------------------

    private static final ResourceLocation PIERRE = new ResourceLocation("minecraft", "stone");
    private static final ResourceLocation POMME = new ResourceLocation("minecraft", "golden_apple");

    private static float sommePatient() {
        float s = 0f;
        for (PartState p : FirstAidBody.parts(patient.joueur())) {
            s += p.current();
        }
        return s;
    }

    private static void viser(Minecraft mc, float lacet, float tangage) {
        mc.player.setYRot(lacet);
        mc.player.setYHeadRot(lacet);
        mc.player.setXRot(tangage);
    }

    private static int compter(Minecraft mc, ResourceLocation id) {
        return mc.player.getInventory().countItem(ForgeRegistries.ITEMS.getValue(id));
    }

    /** Le patient d'essai loin du joueur : il ne barre plus la marche ni le regard. */
    static void patientLoin(Minecraft mc) {
        mc.getSingleplayerServer().execute(() -> {
            ServerPlayer p = patient.joueur();
            p.teleportTo(p.serverLevel(), 30.5, p.serverLevel().getHeight(Heightmap.Types.MOTION_BLOCKING, 30, 0), 0.5, 0f, 0f);
        });
    }

    /** Le patient d'essai, debout à deux blocs devant le joueur, parties pleines, sans protection d'entrée. */
    static void patientEnFace(Minecraft mc) {
        mc.getSingleplayerServer().execute(() -> {
            ServerPlayer p = patient.joueur();
            int sol = p.serverLevel().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
            p.teleportTo(0.5, sol, 2.5);
            BlesseGameTests.sansProtectionDEntree(p);
            for (PartState s : FirstAidBody.parts(p)) {
                FirstAidBody.set(p, s.part(), s.max());
            }
            p.invulnerableTime = 0;
        });
    }

    /**
     * Les quatre gestes du joueur : manger une pomme (faim à 10), frapper le patient, casser un bloc d'herbe (touche
     * maintenue 1,6 s), poser de la pierre ; debout ils agissent (témoins), à terre aucun ne passe. Vrais clics du jeu.
     */
    private static void gestes(String t, boolean terre, float lacet) {
        String q = t + (terre ? " à terre " : " debout ");
        int[] avant = new int[2];
        float[] somme = new float[1];
        net.minecraft.core.BlockPos[] cible = new net.minecraft.core.BlockPos[1];
        // Pomme
        ETAPES.add(new Etape(0.6, q + "pomme faim", mc -> {
            mc.options.keyShift.setDown(false);
            mc.player.getInventory().selected = 0;
            surLeServeur(mc, joueur -> joueur.getFoodData().setFoodLevel(10));
            viser(mc, 0f, -40f); // vers le ciel : le patient ne reçoit pas le clic
        }));
        ETAPES.add(new Etape(1.0, q + "pomme", mc -> {
            avant[0] = compter(mc, POMME);
            methode(mc, "startUseItem");
        }));
        ETAPES.add(new Etape(0.4, q + "pomme lue", mc -> {
            boolean usage = mc.player.isUsingItem();
            journal(q + "clic droit sur une pomme (faim 10) : usage en cours " + usage + ", pommes " + compter(mc, POMME)
                    + ", en main " + mc.player.getMainHandItem() + ", faim client " + mc.player.getFoodData().getFoodLevel()
                    + ", visé " + mc.hitResult.getType() + ", écran " + mc.screen);
            // Debout, l'usage de la pomme ne se voit pas du client dans ce monde (mesuré : jamais vrai, main, faim et visée
            // corrects) : le témoin du clic droit est la pierre posée (16 -> 15 debout) ; ici seul l'usage à terre est refusé.
            if (terre && usage) {
                echec(q + "pomme", "un usage commence à terre");
            }
            mc.gameMode.releaseUsingItem(mc.player);
            mc.options.keyUse.setDown(false);
            if (compter(mc, POMME) != avant[0]) {
                echec(q + "pomme", "une pomme a été consommée : " + avant[0] + " -> " + compter(mc, POMME));
            }
        }));
        // Coup sur le patient
        ETAPES.add(new Etape(0.6, q + "coup", mc -> {
            patientEnFace(mc);
            viser(mc, 0f, 0f);
        }));
        ETAPES.add(new Etape(0.5, q + "coup donné", mc -> {
            somme[0] = sommePatient();
            methode(mc, "startAttack");
        }));
        ETAPES.add(new Etape(0.6, q + "coup lu", mc -> {
            float apres = sommePatient();
            journal(String.format(Locale.ROOT, "%scoup de la main sur le patient : parties %.2f -> %.2f", q, somme[0], apres));
            if (terre ? apres < somme[0] - 0.001f : apres >= somme[0] - 0.001f) {
                echec(q + "coup", terre ? "le joueur à terre frappe : " + somme[0] + " -> " + apres
                        : "le témoin ne frappe pas : le contrôle ne prouverait rien");
            }
            mc.options.keyAttack.setDown(false);
        }));
        // Bloc cassé (touche maintenue) : un bloc qui cède d'un coup de poing, posé au niveau des yeux, le patient écarté.
        ETAPES.add(new Etape(0.6, q + "casser", mc -> {
            patientLoin(mc);
            mc.getSingleplayerServer().execute(() -> {
                ServerLevel monde = patient.joueur().serverLevel();
                int sol = monde.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
                cible[0] = new net.minecraft.core.BlockPos(0, sol + 1, 3);
                monde.setBlockAndUpdate(cible[0], net.minecraft.world.level.block.Blocks.TNT.defaultBlockState());
            });
            viser(mc, 0f, 0f);
        }));
        ETAPES.add(new Etape(1.0, q + "casser maintenu", mc -> {
            if (cible[0] == null || mc.level.getBlockState(cible[0]).isAir()) {
                echec(q + "casser", "le bloc d'essai n'est pas posé : " + cible[0]);
            }
            mc.options.keyAttack.setDown(true);
            methode(mc, "startAttack"); // la souris n'est jamais saisie : la touche seule ne lance pas la casse
        }));
        ETAPES.add(new Etape(1.6, q + "casser lu", mc -> {
            mc.options.keyAttack.setDown(false);
            boolean casse = mc.level.getBlockState(cible[0]).isAir();
            journal(q + "touche de coup maintenue 1,6 s sur " + cible[0] + " : bloc cassé " + casse + ", visé " + mc.hitResult);
            if (terre == casse) {
                echec(q + "casser", terre ? "le joueur à terre casse un bloc" : "le témoin ne casse rien");
            }
            mc.getSingleplayerServer().execute(() -> patient.joueur().serverLevel()
                    .setBlockAndUpdate(cible[0], net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()));
        }));
        // Pierre posée
        ETAPES.add(new Etape(0.5, q + "poser", mc -> {
            surLeServeur(mc, joueur -> joueur.getInventory().setItem(2,
                    new ItemStack(ForgeRegistries.ITEMS.getValue(PIERRE), 16)));
        }));
        ETAPES.add(new Etape(0.5, q + "poser clic", mc -> {
            mc.player.getInventory().selected = 2;
            viser(mc, lacet, 50f);
            avant[1] = compter(mc, PIERRE);
        }));
        ETAPES.add(new Etape(0.5, q + "poser clic droit", mc -> methode(mc, "startUseItem")));
        ETAPES.add(new Etape(0.6, q + "poser lu", mc -> {
            int apres = compter(mc, PIERRE);
            journal(q + "clic droit avec de la pierre : " + avant[1] + " -> " + apres);
            if (terre ? apres != avant[1] : apres != avant[1] - 1) {
                echec(q + "poser", terre ? "le joueur à terre pose un bloc" : "le témoin ne pose rien");
            }
            mc.options.keyUse.setDown(false);
            mc.player.getInventory().selected = 0;
            // La pierre posée barrerait la marche : le sol est dégagé.
            mc.getSingleplayerServer().execute(() -> {
                ServerLevel monde = patient.joueur().serverLevel();
                int sol = monde.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0) - 1;
                for (int x = -4; x <= 4; x++) {
                    for (int z = -2; z <= 5; z++) {
                        for (int y = sol - 1; y <= sol + 2; y++) {
                            net.minecraft.core.BlockPos b = new net.minecraft.core.BlockPos(x, y, z);
                            if (monde.getBlockState(b).is(net.minecraft.world.level.block.Blocks.STONE)) {
                                monde.setBlockAndUpdate(b, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                            }
                        }
                    }
                }
            });
        }));
    }

    private static void reel(String t, int largeur, int hauteur, int echelle) {
        double[] depart = new double[3];
        double[] temoin = new double[1];
        long[] debut = new long[1];
        ETAPES.add(new Etape(0.5, t + " fenêtre", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle); // en mémoire seulement
            mc.resizeDisplay();
            sain(mc);
            surLeServeur(mc, joueur -> {
                dev.oneforallsurvival.medical.DownedService.revive(joueur,
                        dev.oneforallsurvival.medical.DownedService.Revival.STAFF);
                joueur.removeAllEffects();
                joueur.getInventory().clearContent();
                joueur.getInventory().setItem(0, new ItemStack(ForgeRegistries.ITEMS.getValue(POMME), 8));
                joueur.getInventory().setItem(1, new ItemStack(ForgeRegistries.ITEMS.getValue(TELEPHONE)));
                joueur.invulnerableTime = 0;
            });
            retour(mc);
            patientEnFace(mc);
        }));
        // 1. Témoins debout, vrais clics.
        gestes(t, false, 0f);
        ETAPES.add(new Etape(0.6, t + " témoin marche", mc -> {
            retour(mc);
            patientLoin(mc);
        }));
        ETAPES.add(new Etape(0.8, t + " témoin marche départ", mc -> {
            noter(mc, depart);
            mc.options.keyUp.setDown(true);
        }));
        ETAPES.add(new Etape(2.0, t + " témoin marche lue", mc -> {
            mc.options.keyUp.setDown(false);
            temoin[0] = parcouru(mc, depart);
            journal(String.format(Locale.ROOT, "témoin : 2 s de marche debout = %.2f bloc", temoin[0]));
            if (temoin[0] < 2.0) {
                echec(t + " témoin marche", "le joueur debout n'avance que de " + temoin[0]);
            }
        }));
        // 2. Le patient met le joueur à terre ; mêmes gestes, tous refusés.
        ETAPES.add(new Etape(0.8, t + " avant le coup", mc -> {
            retour(mc);
            surLeServeur(mc, joueur -> {
                joueur.getInventory().setItem(0, new ItemStack(ForgeRegistries.ITEMS.getValue(POMME), 8));
                joueur.getFoodData().setFoodLevel(10);
            });
            patientEnFace(mc);
        }));
        ETAPES.add(new Etape(0.6, t + " coup mortel", mc -> mettreATerre(mc)));
        ETAPES.add(new Etape(1.5, t + " à terre vu", mc -> {
            journal("après le coup du joueur d'essai : pose " + mc.player.getPose() + ", effet " + aTerreConnu(mc)
                    + ", vie " + mc.player.getHealth());
            if (mortVu(mc)) {
                echec(t + " coup", "joueur mort ou écran de mort");
            }
            if (!aTerreConnu(mc) || mc.player.getPose() != net.minecraft.world.entity.Pose.SWIMMING) {
                echec(t + " coup", "pas à terre : effet " + aTerreConnu(mc) + ", pose " + mc.player.getPose());
            }
            garderATerre(mc);
            capturer(mc, t + "-a-a-terre", "mis à terre par un joueur : couché, bandeau du temps restant");
        }));
        // Revue du 09/12 : le chat plein (dix lignes) ne doit pas passer sous le bandeau ni le cacher.
        ETAPES.add(new Etape(0.6, t + " chat plein", mc -> {
            for (int i = 1; i <= 10; i++) {
                mc.gui.getChat().addMessage(Component.literal("<Robin> message de chat numéro " + i
                        + " pour vérifier que le bandeau ne le couvre pas"));
            }
        }));
        ETAPES.add(new Etape(0.6, t + " chat plein vu", mc -> capturer(mc, t + "-a2-a-terre-chat-plein",
                "à terre, dix lignes de chat : le bandeau les laisse lisibles")));
        gestes(t, true, 35f);
        ETAPES.add(new Etape(0.6, t + " ramper", mc -> {
            retour(mc);
        }));
        ETAPES.add(new Etape(0.8, t + " ramper départ", mc -> {
            noter(mc, depart);
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
        }));
        ETAPES.add(new Etape(2.0, t + " ramper lu", mc -> {
            double fait = parcouru(mc, depart);
            boolean sprint = mc.player.isSprinting();
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
            journal(String.format(Locale.ROOT, "à terre : 2 s de marche (sprint demandé) = %.2f bloc, sprint %s", fait, sprint));
            if (sprint) {
                echec(t + " ramper", "le joueur à terre sprinte");
            }
            if (fait < 0.2 || fait > 0.25 * Math.max(temoin[0], 1.0)) {
                echec(t + " ramper", "à terre " + fait + " bloc contre " + temoin[0] + " debout");
            }
        }));
        // 3. Le temps restant : 20 s, l'écran, puis le garde-fou attendu par condition.
        ETAPES.add(new Etape(0.5, t + " temps ramené à 20 s", mc -> surLeServeur(mc, joueur -> {
            var etat = dev.oneforallsurvival.medical.DownedState.get(joueur).orElseThrow();
            dev.oneforallsurvival.medical.DownedState.put(joueur,
                    new dev.oneforallsurvival.medical.DownedState(400, etat.sinceGameTime()));
            debut[0] = System.nanoTime();
        })));
        ETAPES.add(new Etape(1.0, t + " écran du temps", mc -> capturer(mc, t + "-b-temps-19s",
                "à terre, il reste environ 19 secondes")));
        ETAPES.add(new Etape(0.5, t + " garde-fou attendu", mc -> {
            double s = (System.nanoTime() - debut[0]) / 1e9;
            journal(String.format(Locale.ROOT, "garde-fou : le joueur se relève seul après %.1f s (temps réglé à 20 s)", s));
            if (s < 17.0 || s > 30.0) {
                echec(t + " garde-fou", "relevé après " + s + " s pour 20 s réglées");
            }
        }, mc -> !aTerreConnu(mc), 60));
        ETAPES.add(new Etape(1.2, t + " relevé", mc -> {
            boolean blesse = blesseConnu(mc);
            boolean conv = convalescentConnu(mc);
            journal("relevé : blessé " + blesse + ", convalescent " + conv + ", pose " + mc.player.getPose() + ", forcée "
                    + mc.player.getForcedPose() + ", hauteur " + mc.player.getBbHeight());
            if (!blesse || !conv || mc.player.getForcedPose() != null || mc.player.getBbHeight() < 1.5) {
                echec(t + " relevé", "blessé " + blesse + ", convalescent " + conv + ", pose " + mc.player.getPose());
            }
            // Revue du 09/12 : d'où viennent les grandes surfaces blanches de l'image à 1280x720 ? Les entités proches.
            for (var e : mc.level.entitiesForRendering()) {
                if (e != mc.player && e.distanceTo(mc.player) < 4.0) {
                    journal(String.format(Locale.ROOT, "entité proche du relevé : %s « %s » à %.2f bloc, peau %s",
                            e.getType(), e.getName().getString(), e.distanceTo(mc.player),
                            e instanceof net.minecraft.client.player.AbstractClientPlayer p ? p.getSkinTextureLocation()
                                    : "-"));
                }
            }
            capturer(mc, t + "-c-releve", "relevé par le garde-fou : debout, blessé, convalescent");
        }));
        ETAPES.add(new Etape(0.5, t + " relevé : sprint", mc -> {
            retour(mc);
            noter(mc, depart);
            courir(mc, true);
        }));
        ETAPES.add(new Etape(2.0, t + " relevé : sprint lu", mc -> {
            double fait = parcouru(mc, depart);
            boolean sprint = mc.player.isSprinting();
            courir(mc, false);
            journal(String.format(Locale.ROOT, "relevé, 2 s de marche + sprint : %.2f bloc, sprint %s", fait, sprint));
            if (sprint) {
                echec(t + " relevé", "le joueur relevé sprinte");
            }
            if (fait < 0.5) {
                echec(t + " relevé", "le joueur relevé n'avance pas : " + fait);
            }
        }));
    }

    private static boolean convalescentConnu(Minecraft mc) {
        return mc.player.hasEffect(dev.oneforallsurvival.medical.MedicalRegistry.CONVALESCENT.get());
    }

    /** Témoin debout (le sprint marche), à terre puis relevé (convalescent) : plus de sprint ; l'icône dans l'inventaire. */
    private static void convalescence(String t, int largeur, int hauteur, int echelle) {
        double[] depart = new double[3];
        double[] temoin = new double[1];
        ETAPES.add(new Etape(0.5, t + " fenêtre", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle); // en mémoire seulement
            mc.resizeDisplay();
            sain(mc);
            surLeServeur(mc, joueur -> {
                dev.oneforallsurvival.medical.MedicalEffects.remove(joueur,
                        dev.oneforallsurvival.medical.MedicalRegistry.CONVALESCENT.get());
                if (patient != null) {
                    patient.joueur().teleportTo(patient.joueur().getX(), patient.joueur().getY(), 14.5);
                }
            });
        }));
        // 1. Témoin : debout, le sprint marche.
        ETAPES.add(new Etape(1.0, t + " témoin départ", mc -> {
            retour(mc);
        }));
        ETAPES.add(new Etape(0.8, t + " témoin sprint", mc -> {
            noter(mc, depart);
            courir(mc, true);
        }));
        ETAPES.add(new Etape(2.0, t + " témoin lu", mc -> {
            temoin[0] = parcouru(mc, depart);
            journal(String.format(Locale.ROOT, "témoin : avancer + sprint 2 s : %.2f bloc, sprint %s", temoin[0],
                    mc.player.isSprinting()));
            if (!mc.player.isSprinting()) {
                echec(t + " témoin", "le joueur debout ne sprinte pas : le contrôle ne prouverait rien");
            }
            if (convalescentConnu(mc)) {
                echec(t + " témoin", "convalescent avant d'avoir été relevé");
            }
            courir(mc, false);
        }));
        // 2. Tombé à terre, relevé par l'équipe : convalescent.
        ETAPES.add(new Etape(0.5, t + " chute", mc -> mettreATerre(mc)));
        ETAPES.add(new Etape(0.8, t + " relevage", mc -> {
            if (!aTerreConnu(mc)) {
                echec(t + " chute", "effet « À terre » inconnu du client");
            }
            surLeServeur(mc, joueur -> dev.oneforallsurvival.medical.DownedService.revive(joueur,
                    dev.oneforallsurvival.medical.DownedService.Revival.STAFF));
        }));
        ETAPES.add(new Etape(0.8, t + " convalescent", mc -> {
            journal("relevé : à terre connu " + aTerreConnu(mc) + ", convalescent connu " + convalescentConnu(mc));
            if (aTerreConnu(mc) || !convalescentConnu(mc)) {
                echec(t + " relevage", "attendu : plus à terre, convalescent");
            }
            // Seule la convalescence reste (la cécité de First Aid fausserait les contrôles).
            surLeServeur(mc, joueur -> {
                var effet = dev.oneforallsurvival.medical.MedicalRegistry.CONVALESCENT.get();
                for (var e : List.copyOf(joueur.getActiveEffects())) {
                    if (e.getEffect() != effet) {
                        joueur.removeEffect(e.getEffect());
                    }
                }
            });
            retour(mc);
        }));
        ETAPES.add(new Etape(1.0, t + " sprint départ", mc -> {
            noter(mc, depart);
            courir(mc, true);
        }));
        ETAPES.add(new Etape(2.0, t + " sprint lu", mc -> {
            double fait = parcouru(mc, depart);
            journal(String.format(Locale.ROOT, "convalescent : avancer + sprint 2 s : %.2f bloc (témoin %.2f), sprint %s",
                    fait, temoin[0], mc.player.isSprinting()));
            if (mc.player.isSprinting()) {
                echec(t + " sprint", "le convalescent sprinte");
            }
            if (fait < 0.3 || fait >= temoin[0]) {
                echec(t + " sprint", "le convalescent doit avancer, moins que le témoin : " + fait + " / " + temoin[0]);
            }
            courir(mc, false);
        }));
        // 3. L'icône dans l'inventaire.
        ETAPES.add(new Etape(0.3, t + " inventaire", mc -> mc.setScreen(
                new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player))));
        ETAPES.add(new Etape(0.5, t + " survoler l'effet", mc -> {
            if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen e) {
                souris(mc, e.getGuiLeft() + 176 + 2 + 16, e.getGuiTop() + 16);
            } else {
                echec(t + " inventaire", "inventaire absent : " + mc.screen);
            }
        }));
        ETAPES.add(new Etape(0.5, t + " image inventaire", mc -> {
            capturer(mc, t + "-a-inventaire-convalescence", "inventaire avec l'effet « Convalescence »");
            mc.setScreen(null);
        }));
    }

    /** À terre sans le moindre autre effet (la cécité de First Aid gênerait la lecture des images). */
    private static void garderATerre(Minecraft mc) {
        surLeServeur(mc, joueur -> {
            var effet = dev.oneforallsurvival.medical.MedicalRegistry.DOWNED.get();
            for (var e : List.copyOf(joueur.getActiveEffects())) {
                if (e.getEffect() != effet) {
                    joueur.removeEffect(e.getEffect());
                }
            }
        });
    }

    // --- Le repère des médecins (lot M2, tâche 4) ------------------------------------------------------------------

    private static List<dev.oneforallsurvival.medical.DownedMarkersPacket.Marker> reperes() {
        return dev.oneforallsurvival.medical.client.DownedMarkersClient.markers();
    }

    /** Le joueur du client devient médecin (serveur intégré), debout au départ, regard au sud, sans effet. */
    private static void devenirMedecin(Minecraft mc) {
        surLeServeur(mc, joueur -> {
            dev.oneforallsurvival.role.RoleSavedData.get(joueur.server).book().assign(joueur.getUUID(),
                    dev.oneforallsurvival.role.RoleBook.DOCTOR_ROLE_ID);
            joueur.getInventory().clearContent();
        });
        sain(mc);
        retour(mc);
    }

    /** Le patient d'essai à cet endroit (x, z), au niveau du sol, regard au nord. */
    private static void placerPatient(Minecraft mc, double x, double z) {
        mc.getSingleplayerServer().execute(() -> {
            ServerPlayer p = patient.joueur();
            int sol = p.serverLevel().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
            p.teleportTo(x, sol, z);
        });
    }

    private static void patientATerre(Minecraft mc) {
        mc.getSingleplayerServer().execute(() -> {
            ServerPlayer p = patient.joueur();
            dev.oneforallsurvival.medical.DownedService.knockDown(p, null, p.damageSources().generic());
        });
    }

    private static void patientRelevePar(Minecraft mc, dev.oneforallsurvival.medical.DownedService.Revival how) {
        mc.getSingleplayerServer().execute(() -> dev.oneforallsurvival.medical.DownedService.revive(patient.joueur(), how));
    }

    /** Où l'icône du patient tombe à l'écran, d'après les matrices du dernier rendu : le même calcul que le repère. */
    private static dev.oneforallsurvival.medical.client.MarkerProjection.Placement place(Minecraft mc, String cas) {
        if (reperes().isEmpty()) {
            echec(cas, "aucun repère reçu par le client");
            return null;
        }
        var m = reperes().get(0);
        var clip = dev.oneforallsurvival.medical.client.DownedMarkersClient.clip(m.x(), m.y() + 1.1, m.z());
        if (clip == null) {
            echec(cas, "aucun rendu du monde encore");
            return null;
        }
        var f = mc.getWindow();
        var p = dev.oneforallsurvival.medical.client.MarkerProjection.place(clip.x(), clip.y(), clip.w(),
                f.getGuiScaledWidth(), f.getGuiScaledHeight(), 26);
        journal(String.format(Locale.ROOT, "%s : repère « %s » à %.1f %.1f %.1f, %ds ; écran %s (%d, %d) sur %dx%d, angle %.2f",
                cas, m.name(), m.x(), m.y(), m.z(), m.secondsLeft(), p.onScreen() ? "dans le champ" : "au bord", p.x(), p.y(),
                f.getGuiScaledWidth(), f.getGuiScaledHeight(), p.angle()));
        return p;
    }

    private static void repere(String t, int largeur, int hauteur, int echelle) {
        ETAPES.add(new Etape(0.5, t + " fenêtre", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle); // en mémoire seulement
            mc.resizeDisplay();
            devenirMedecin(mc);
            patientRelevePar(mc, dev.oneforallsurvival.medical.DownedService.Revival.STAFF);
            placerPatient(mc, 0.5, 6.5);
            commande(mc.getSingleplayerServer(), "gamerule doMobSpawning false");
        }));
        // 1. À terre devant soi : alerte au chat, repère dans le champ.
        ETAPES.add(new Etape(1.0, t + " chute du patient", mc -> {
            if (!reperes().isEmpty()) {
                echec(t + " témoin", "un repère existe avant la chute : " + reperes());
            }
            patientATerre(mc);
        }));
        ETAPES.add(new Etape(1.6, t + " dans le champ", mc -> {
            var p = place(mc, t + " dans le champ");
            if (p != null && !p.onScreen()) {
                echec(t + " dans le champ", "le patient, devant soi, n'est pas dans le champ");
            }
            capturer(mc, t + "-a-dans-le-champ", "patient à terre à 6 blocs devant : colonne rouge, icône, nom, distance, alerte au chat");
        }));
        // 2. Sur le côté droit (regard au sud : la droite est l'ouest, -x), derrière soi.
        ETAPES.add(new Etape(0.3, t + " à droite", mc -> placerPatient(mc, -12.5, 2.5)));
        ETAPES.add(new Etape(1.6, t + " à droite lu", mc -> {
            var p = place(mc, t + " à droite");
            if (p != null && (p.onScreen() || p.x() < mc.getWindow().getGuiScaledWidth() / 2)) {
                echec(t + " à droite", "attendu au bord droit : " + p);
            }
            capturer(mc, t + "-b-a-droite", "patient hors champ, à droite : icône au bord droit et flèche");
        }));
        ETAPES.add(new Etape(0.3, t + " derrière", mc -> placerPatient(mc, 0.5, -9.5)));
        ETAPES.add(new Etape(1.6, t + " derrière lu", mc -> {
            var p = place(mc, t + " derrière");
            if (p != null && (p.onScreen() || p.y() < mc.getWindow().getGuiScaledHeight() / 2)) {
                echec(t + " derrière", "attendu au bord bas : " + p);
            }
            capturer(mc, t + "-c-derriere", "patient derrière soi : icône en bas et flèche");
        }));
        // 3. De loin : la colonne se voit à la distance, le repère donne la distance.
        ETAPES.add(new Etape(0.3, t + " de loin", mc -> placerPatient(mc, 0.5, 110.5)));
        ETAPES.add(new Etape(1.8, t + " de loin lu", mc -> {
            var p = place(mc, t + " de loin");
            if (p != null && !p.onScreen()) {
                echec(t + " de loin", "le patient, droit devant à 110 blocs, n'est pas dans le champ");
            }
            capturer(mc, t + "-d-de-loin", "patient à 110 blocs devant : colonne vue de loin");
        }));
        // 4. Caché par un mur : un mur plein de 100 blocs de haut entre soi et lui ; la même vue sans le mur ensuite.
        ETAPES.add(new Etape(0.3, t + " mur", mc -> {
            placerPatient(mc, 0.5, 8.5);
            commande(mc.getSingleplayerServer(), "execute in minecraft:overworld run fill -14 -64 4 14 80 4 minecraft:stone");
            mc.player.setXRot(-25f);
        }));
        ETAPES.add(new Etape(2.0, t + " mur lu", mc -> {
            place(mc, t + " mur");
            capturer(mc, t + "-e-derriere-un-mur", "patient à 8 blocs derrière un mur plein : la colonne ne se voit pas au travers, l'icône reste");
        }));
        ETAPES.add(new Etape(0.3, t + " sans mur", mc -> {
            commande(mc.getSingleplayerServer(), "execute in minecraft:overworld run fill -14 -64 4 14 80 4 minecraft:air");
        }));
        ETAPES.add(new Etape(2.0, t + " sans mur lu", mc -> {
            capturer(mc, t + "-f-sans-mur", "la même vue, mur retiré : la colonne se voit");
            mc.player.setXRot(10f);
        }));
        // 5. Relevé par l'équipe : le repère disparaît tout de suite.
        ETAPES.add(new Etape(0.3, t + " relevage", mc -> {
            if (reperes().isEmpty()) {
                echec(t + " relevage", "témoin : pas de repère avant le relevage");
            }
            patientRelevePar(mc, dev.oneforallsurvival.medical.DownedService.Revival.STAFF);
        }));
        ETAPES.add(new Etape(0.45, t + " relevé lu", mc -> {
            journal("après le relevage (0,45 s) : repères " + reperes());
            if (!reperes().isEmpty()) {
                echec(t + " relevage", "le repère reste à l'écran 0,45 s après le relevage : " + reperes());
            }
            capturer(mc, t + "-g-releve", "patient relevé : plus de repère");
        }));
        // 6. Déconnexion : le repère disparaît tout de suite, puis le patient revient.
        ETAPES.add(new Etape(0.5, t + " retombe", mc -> {
            placerPatient(mc, 0.5, 6.5);
            patientATerre(mc);
        }));
        ETAPES.add(new Etape(1.6, t + " déconnexion", mc -> {
            if (reperes().isEmpty()) {
                echec(t + " déconnexion", "témoin : pas de repère avant la déconnexion");
            }
            mc.getSingleplayerServer().execute(() -> patient.quitter());
        }));
        ETAPES.add(new Etape(0.45, t + " déconnexion lue", mc -> {
            journal("après la déconnexion (0,45 s) : repères " + reperes());
            if (!reperes().isEmpty()) {
                echec(t + " déconnexion", "le repère reste 0,45 s après la déconnexion : " + reperes());
            }
            MinecraftServer serveur = mc.getSingleplayerServer();
            serveur.execute(() -> {
                ServerLevel monde = serveur.overworld();
                int sol = monde.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
                patient = JoueurDeTest.rejoindre(monde, PATIENT, new Vec3(0.5, sol, 2.5));
            });
        }));
        // 7. Le patient à terre revient connecté (son état a été sauvé) : il est encore à terre, le repère revient.
        ETAPES.add(new Etape(1.5, t + " retour du patient", mc -> {
            journal("patient revenu : repères " + reperes());
            patientRelevePar(mc, dev.oneforallsurvival.medical.DownedService.Revival.STAFF);
        }));
    }

    /** F10 : images par seconde sans repère puis avec 20 repères, en alternance (trois fois chaque), synchro coupée. */
    private static void images20Reperes() {
        double[] sans = new double[3];
        double[] avec = new double[3];
        long[] depart = new long[2];
        ETAPES.add(new Etape(0.5, "fps fenêtre", mc -> {
            mc.getWindow().setWindowed(1280, 720);
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
            mc.options.framerateLimit().set(260); // en mémoire seulement : plafond levé
            mc.options.enableVsync().set(false);
            mc.player.setXRot(10f);
            maintien = null;
            dev.oneforallsurvival.medical.client.DownedMarkersClient.clear();
        }));
        for (int i = 0; i < 3; i++) {
            int k = i;
            ETAPES.add(new Etape(2.0, "fps sans " + k, mc -> {
                maintien = null;
                dev.oneforallsurvival.medical.client.DownedMarkersClient.clear();
                depart[0] = imagesVues;
                depart[1] = System.nanoTime();
            }));
            ETAPES.add(new Etape(5.0, "fps sans lu " + k, mc -> {
                sans[k] = (imagesVues - depart[0]) / ((System.nanoTime() - depart[1]) / 1e9);
                journal(String.format(Locale.ROOT, "images par seconde sans repère, passe %d : %.1f", k, sans[k]));
                final List<dev.oneforallsurvival.medical.DownedMarkersPacket.Marker> vingt = vingtReperes(mc);
                maintien = () -> dev.oneforallsurvival.medical.client.DownedMarkersClient.set(vingt);
            }));
            ETAPES.add(new Etape(2.0, "fps avec " + k, mc -> {
                depart[0] = imagesVues;
                depart[1] = System.nanoTime();
            }));
            ETAPES.add(new Etape(5.0, "fps avec lu " + k, mc -> {
                avec[k] = (imagesVues - depart[0]) / ((System.nanoTime() - depart[1]) / 1e9);
                journal(String.format(Locale.ROOT, "images par seconde avec 20 repères, passe %d : %.1f", k, avec[k]));
                if (k == 0) {
                    capturer(mc, "fps-20-reperes", "vingt repères à l'écran (injectés au client)");
                }
                maintien = null;
                dev.oneforallsurvival.medical.client.DownedMarkersClient.clear();
            }));
        }
        ETAPES.add(new Etape(0.2, "fps bilan", mc -> {
            double ms = (sans[0] + sans[1] + sans[2]) / 3;
            double ma = (avec[0] + avec[1] + avec[2]) / 3;
            journal(String.format(Locale.ROOT, "BILAN images par seconde : sans %.1f/%.1f/%.1f (moyenne %.1f) ; avec 20 repères %.1f/%.1f/%.1f (moyenne %.1f) ; rapport %.3f",
                    sans[0], sans[1], sans[2], ms, avec[0], avec[1], avec[2], ma, ma / ms));
            double surcout = 1000.0 / ma - 1000.0 / ms;
            journal(String.format(Locale.ROOT, "coût des 20 repères : %.2f ms par image (un budget de 60 images/s vaut 16,7 ms)", surcout));
            if (surcout > 4.0) {
                echec("fps", String.format(Locale.ROOT, "20 repères coûtent %.2f ms par image (plus de 4 ms)", surcout));
            }
        }));
    }

    /** Vingt repères répartis autour du joueur : devant, sur les côtés, derrière, de près et de loin. */
    private static List<dev.oneforallsurvival.medical.DownedMarkersPacket.Marker> vingtReperes(Minecraft mc) {
        List<dev.oneforallsurvival.medical.DownedMarkersPacket.Marker> out = new ArrayList<>();
        double y = mc.player.getY();
        for (int i = 0; i < 20; i++) {
            double angle = i * (Math.PI * 2 / 20);
            double rayon = 8 + (i % 5) * 14;
            out.add(new dev.oneforallsurvival.medical.DownedMarkersPacket.Marker(new UUID(7, i), "Blesse_" + i,
                    mc.player.getX() + Math.sin(angle) * rayon, y, mc.player.getZ() + Math.cos(angle) * rayon, 60 + i * 7));
        }
        return out;
    }

    // --- Acceptation du blessé (tâche 8) ----------------------------------------------------------------------------

    private static final float PLANCHER = 6.8f;

    /** Parties pleines, faim pleine, aucun effet, plus de protection d'entrée (serveur intégré). */
    private static void sain(Minecraft mc) {
        surLeServeur(mc, joueur -> {
            for (PartState p : FirstAidBody.parts(joueur)) {
                FirstAidBody.set(joueur, p.part(), p.max());
            }
            joueur.getFoodData().setFoodLevel(20);
            joueur.removeAllEffects();
            joueur.invulnerableTime = 0;
        });
    }

    /** Seul l'effet « Blessé » gardé : la cécité et les malus de First Aid fausseraient les contrôles de sprint. */
    private static void garderBlesse(Minecraft mc) {
        surLeServeur(mc, joueur -> {
            var effet = dev.oneforallsurvival.medical.MedicalRegistry.WOUNDED.get();
            for (var e : List.copyOf(joueur.getActiveEffects())) {
                if (e.getEffect() != effet) {
                    joueur.removeEffect(e.getEffect());
                }
            }
        });
    }

    /** Au point de départ, regard au sud (vers +z), à l'horizontale. */
    private static void retour(Minecraft mc) {
        surLeServeur(mc, joueur -> {
            ServerLevel monde = joueur.serverLevel();
            int sol = monde.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
            joueur.teleportTo(monde, 0.5, sol, 0.5, 0f, 10f);
        });
    }

    private static float sommeClient(Minecraft mc) {
        float s = 0f;
        for (PartState p : FirstAidBody.parts(mc.player)) {
            s += p.current();
        }
        return s;
    }

    private static void noter(Minecraft mc, double[] depart) {
        depart[0] = mc.player.getX();
        depart[2] = mc.player.getZ();
    }

    private static double parcouru(Minecraft mc, double[] depart) {
        return Math.hypot(mc.player.getX() - depart[0], mc.player.getZ() - depart[2]);
    }

    private static boolean mortVu(Minecraft mc) {
        return !mc.player.isAlive() || mc.player.isDeadOrDying()
                || mc.screen instanceof net.minecraft.client.gui.screens.DeathScreen;
    }

    /** Le double appui sur « avancer » (sans la touche de sprint) : appui, relâche, appui, puis lecture du sprint. */
    private static void doubleAppui(String t, double[] depart, boolean attendu) {
        ETAPES.add(new Etape(1.0, t + " double appui 1", mc -> {
            retour(mc);
            mc.options.keySprint.setDown(false);
        }));
        ETAPES.add(new Etape(1.0, t + " double appui 2", mc -> {
            noter(mc, depart);
            mc.options.keyUp.setDown(true);
        }));
        ETAPES.add(new Etape(0.12, t + " double appui 3", mc -> mc.options.keyUp.setDown(false)));
        ETAPES.add(new Etape(0.12, t + " double appui 4", mc -> mc.options.keyUp.setDown(true)));
        ETAPES.add(new Etape(0.6, t + " double appui lu", mc -> {
            journal(String.format(Locale.ROOT, "%s, double appui : sprint %s, %.2f blocs", t, mc.player.isSprinting(),
                    parcouru(mc, depart)));
            if (mc.player.isSprinting() != attendu) {
                echec(t + " double appui", "sprint " + mc.player.isSprinting() + ", attendu " + attendu);
            }
            mc.options.keyUp.setDown(false);
        }));
    }

    /**
     * Le scénario d'acceptation du blessé (cahier §8) sur un vrai client : témoins sains (marche, sprint maintenu, double
     * appui), chute de 40 blocs, zombie jusqu'au plancher et trois coups de plus, effet, lenteur, sprint impossible, soin
     * au bandage de fortune par l'écran, effet parti ; creeper réel ; plafond d'un bandage de First Aid vu par le client.
     */
    private static void acceptation() {
        String t = "1280x720";
        double[] depart = new double[3];
        double[] marche = new double[2];
        int[] coupsAvant = new int[1];
        EnumPlayerPart[] choisie = new EnumPlayerPart[1];
        float[] avant = new float[1];
        ETAPES.add(new Etape(0.5, "fenêtre", mc -> {
            mc.getWindow().setWindowed(1280, 720);
            mc.options.guiScale().set(2); // en mémoire seulement
            mc.resizeDisplay();
            MinecraftServer serveur = mc.getSingleplayerServer();
            for (String c : List.of("difficulty normal", "gamerule doMobSpawning false", "gamerule mobGriefing false")) {
                commande(serveur, c);
            }
            sain(mc);
            serveur.execute(() -> {
                if (patient != null) {
                    patient.joueur().teleportTo(patient.joueur().getX() + 30, patient.joueur().getY(),
                            patient.joueur().getZ());
                }
            });
            preparerSoi(mc, BANDAGE_ID, 10f);
        }));
        // 1. Témoins sains : marche d'une seconde, sprint touche maintenue, sprint au double appui.
        ETAPES.add(new Etape(1.5, "témoin marche", mc -> {
            noter(mc, depart);
            mc.options.keyUp.setDown(true);
        }));
        ETAPES.add(new Etape(1.0, "témoin marche lue", mc -> {
            mc.options.keyUp.setDown(false);
            marche[0] = parcouru(mc, depart);
            journal(String.format(Locale.ROOT, "témoin : marche d'une seconde %.2f blocs", marche[0]));
        }));
        ETAPES.add(new Etape(1.0, "témoin sprint", mc -> {
            retour(mc);
            courir(mc, true);
        }));
        ETAPES.add(new Etape(0.8, "témoin sprint lu", mc -> {
            journal("témoin : sprint maintenu " + mc.player.isSprinting());
            if (!mc.player.isSprinting()) {
                echec("témoin sprint", "le joueur sain ne sprinte pas : le contrôle ne prouverait rien");
            }
            courir(mc, false);
        }));
        doubleAppui("témoin", depart, true);
        // 2. Un zombie (casqué contre le soleil) frappe jusqu'au plancher, puis trois coups de plus.
        ETAPES.add(new Etape(0.5, "zombie", mc -> {
            sain(mc);
            retour(mc);
            surLeServeur(mc, joueur -> {
                ServerLevel monde = joueur.serverLevel();
                int sol = monde.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
                net.minecraft.world.entity.monster.Zombie z = net.minecraft.world.entity.EntityType.ZOMBIE.create(monde);
                z.moveTo(0.5, sol, 3.0, 180f, 0f);
                z.setBaby(false);
                z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,
                        new ItemStack(net.minecraft.world.item.Items.LEATHER_HELMET));
                z.setPersistenceRequired();
                z.setTarget(joueur);
                monde.addFreshEntity(z);
            });
        }));
        ETAPES.add(new Etape(1.0, "zombie au plancher", mc -> {
            journal("blessé par le zombie après " + COUPS.get() + " coups comptés depuis le début, dernier « " + dernierCoup + " »");
            capturer(mc, "a-zombie-plancher", "le zombie frappe, le joueur est au plancher");
            coupsAvant[0] = COUPS.get();
        }, SoinShots::blesseConnu, 60));
        ETAPES.add(new Etape(0, "trois coups de plus", mc -> {
            // Blessé par un coup de mob : la somme au plancher, ou la tête ou le torse tenus à leur minimum (1 point) au
            // lieu de tuer ; jamais moins.
            float c = sommeClient(mc);
            float tete = FirstAidBody.part(mc.player, EnumPlayerPart.HEAD).orElseThrow().current();
            float torse = FirstAidBody.part(mc.player, EnumPlayerPart.BODY).orElseThrow().current();
            journal(String.format(Locale.ROOT, "trois coups de plus au plancher : vivant %s, Blessé %s, somme client %.3f, "
                    + "tête %.2f, torse %.2f, dernier « %s »", !mortVu(mc), blesseConnu(mc), c, tete, torse, dernierCoup));
            if (mortVu(mc) || !blesseConnu(mc) || c < PLANCHER - 0.05f || tete < 0.99f || torse < 0.99f
                    || !(Math.abs(c - PLANCHER) <= 0.05f || tete <= 1.01f || torse <= 1.01f) || !"mob".equals(dernierCoup)) {
                echec("zombie", "vivant " + !mortVu(mc) + ", somme " + c + ", tête " + tete + ", torse " + torse
                        + ", dernier coup " + dernierCoup);
            }
            surLeServeur(mc, joueur -> joueur.serverLevel().getEntitiesOfClass(
                    net.minecraft.world.entity.monster.Zombie.class, joueur.getBoundingBox().inflate(16)).forEach(z -> z.discard()));
            garderBlesse(mc);
        }, mc -> COUPS.get() >= coupsAvant[0] + 3, 30));
        // 3. Chute de 40 blocs (joueur remis sain), reçue par le vrai chemin du jeu (gravité, dégâts de chute au contact du sol).
        ETAPES.add(new Etape(1.0, "chute de 40 blocs", mc -> {
            courir(mc, false);
            sain(mc);
            coupsAvant[0] = COUPS.get();
            surLeServeur(mc, joueur -> {
                ServerLevel monde = joueur.serverLevel();
                int sol = monde.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
                joueur.teleportTo(monde, 0.5, sol + 40, 0.5, 0f, 10f);
                joueur.fallDistance = 0f;
            });
        }));
        ETAPES.add(new Etape(0.5, "atterri", mc -> journal("atterri, coup « " + dernierCoup + " », vie " + mc.player.getHealth()),
                mc -> COUPS.get() > coupsAvant[0] && mc.player.onGround(), 15));
        ETAPES.add(new Etape(1.5, "blessé après la chute", mc -> {
            if (mortVu(mc)) {
                echec("chute", "mort : vie " + mc.player.getHealth() + ", écran " + mc.screen);
            }
            if (!"fall".equals(dernierCoup)) {
                echec("chute", "dernier coup « " + dernierCoup + " », « fall » attendu");
            }
            if (!blesseConnu(mc)) {
                echec("chute", "effet Blessé inconnu du client");
            }
            surLeServeur(mc, joueur -> {
                float s = 0f;
                for (PartState p : FirstAidBody.parts(joueur)) {
                    s += p.current();
                }
                sommeServeur = s;
            });
            capturer(mc, "b-chute-blesse", "après une chute de 40 blocs : vivant, au plancher, HUD de First Aid");
        }));
        ETAPES.add(new Etape(0.5, "modèle du client", mc -> {
            float c = sommeClient(mc);
            journal(String.format(Locale.ROOT, "après la chute : somme des parties client %.3f, serveur %.3f, vie %.2f", c,
                    sommeServeur, mc.player.getHealth()));
            if (Math.abs(c - sommeServeur) > 0.05f || Math.abs(c - PLANCHER) > 0.05f) {
                echec("chute", "modèle du client " + c + ", serveur " + sommeServeur + ", plancher " + PLANCHER);
            }
            garderBlesse(mc);
        }));
        // 4. Blessé : lenteur (modificateur de l'effet, marche mesurée), sprint impossible des deux façons.
        ETAPES.add(new Etape(1.0, "lenteur", mc -> {
            var a = mc.player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
            var m = a.getModifier(dev.oneforallsurvival.medical.WoundedEffect.speedModifierId());
            journal("vitesse de marche du client : " + a.getValue() + ", modificateur de l'effet " + (m == null ? "absent"
                    : m.getAmount() + " " + m.getOperation()));
            if (m == null || Math.abs(m.getAmount() + 0.20) > 1e-3) {
                echec("lenteur", "modificateur de vitesse de l'effet : " + m);
            }
            retour(mc);
        }));
        ETAPES.add(new Etape(1.0, "blessé marche", mc -> {
            noter(mc, depart);
            mc.options.keyUp.setDown(true);
        }));
        ETAPES.add(new Etape(1.0, "blessé marche lue", mc -> {
            mc.options.keyUp.setDown(false);
            marche[1] = parcouru(mc, depart);
            journal(String.format(Locale.ROOT, "blessé : marche d'une seconde %.2f blocs (témoin %.2f, rapport %.2f)",
                    marche[1], marche[0], marche[1] / marche[0]));
            if (!(marche[1] < marche[0]) || marche[1] < 0.5) {
                echec("lenteur", "marche blessé " + marche[1] + ", témoin " + marche[0]);
            }
            garderBlesse(mc);
        }));
        ETAPES.add(new Etape(1.0, "blessé sprint", mc -> {
            retour(mc);
            noter(mc, depart);
            courir(mc, true);
        }));
        ETAPES.add(new Etape(1.0, "blessé sprint lu", mc -> {
            journal(String.format(Locale.ROOT, "blessé, touches maintenues 1 s : sprint %s, %.2f blocs", mc.player.isSprinting(),
                    parcouru(mc, depart)));
            if (mc.player.isSprinting() || mc.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS)) {
                echec("sprint", "sprint " + mc.player.isSprinting() + ", cécité "
                        + mc.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS));
            }
            courir(mc, false);
        }));
        doubleAppui("blessé", depart, false);
        ETAPES.add(new Etape(0.5, "image du blessé", mc -> {
            List<String> effets = mc.player.getActiveEffects().stream()
                    .map(e -> String.valueOf(ForgeRegistries.MOB_EFFECTS.getKey(e.getEffect()))).toList();
            journal("effets vus du client : " + effets);
            capturer(mc, "c-blesse-hud", "blessé, effet en haut à droite");
        }));
        // 5. Le bandage de fortune sur soi par l'écran (vrais clics), sur la partie la plus basse qu'il améliore.
        ETAPES.add(new Etape(0.5, "bandage en main", mc -> {
            garderBlesse(mc);
            preparerSoi(mc, BANDAGE_ID, -85f);
        }));
        ETAPES.add(new Etape(1.5, "clic sur soi", SoinShots::clicSouris));
        ETAPES.add(new Etape(0.3, "écran du bandage", mc -> {
            CareScreen e = (CareScreen) mc.screen;
            // La partie qui fait sortir du plancher : la tête ou le torse tenus à leur minimum d'abord (après une grosse
            // chute, First Aid répartit le reste sur toutes les parties ; le joueur reste blessé tant que la tête est à 1),
            // sinon la plus basse ; jamais une partie grisée.
            PartState bas = null;
            for (PartState p : e.opening().parts()) {
                if (e.state().blocked(p.part())) {
                    continue;
                }
                boolean critique = (p.part() == EnumPlayerPart.HEAD || p.part() == EnumPlayerPart.BODY) && p.current() <= 1.01f;
                boolean basCritique = bas != null && (bas.part() == EnumPlayerPart.HEAD || bas.part() == EnumPlayerPart.BODY)
                        && bas.current() <= 1.01f;
                if (bas == null || (critique && !basCritique) || (critique == basCritique && p.current() < bas.current())) {
                    bas = p;
                }
            }
            if (bas == null) {
                echec("bandage", "toutes les parties sont grisées : " + e.opening());
                return;
            }
            choisie[0] = bas.part();
            avant[0] = bas.current();
            journal("partie choisie : " + bas.part() + " à " + bas.current() + " sur " + bas.max());
            capturer(mc, "d-ecran-bandage", "écran du bandage sur soi, blessé");
        }, mc -> mc.screen instanceof CareScreen, 5));
        ETAPES.add(new Etape(0.3, "choix de la partie", mc -> {
            CareScreen e = ecran(mc, "choix bandage");
            if (e != null && choisie[0] != null) {
                CareScreenLayout.Box b = e.layout().figure().get(choisie[0]);
                survoler(mc, b);
                e.mouseClicked(b.x() + b.w() / 2.0, b.y() + b.h() / 2.0, 0);
            }
        }));
        ETAPES.add(new Etape(1.0, "bandage fini", mc -> {
            float apres = choisie[0] == null ? -1f : FirstAidBody.part(mc.player, choisie[0]).orElseThrow().current();
            journal(String.format(Locale.ROOT, "écran fermé après le soin : %s %.2f -> %.2f (client), somme client %.3f, "
                    + "bandages en main %d, barres %s", choisie[0], avant[0], apres, sommeClient(mc),
                    mc.player.getMainHandItem().getCount(), BARRES));
            surLeServeur(mc, joueur -> journal("serveur : " + FirstAidBody.parts(joueur) + ", blessé (règle) "
                    + dev.oneforallsurvival.medical.WoundEvents.isWounded(joueur)));
        },
                mc -> !(mc.screen instanceof CareScreen) && TreatmentService.running(mc.player.getUUID()).isEmpty(), 8));
        ETAPES.add(new Etape(0.5, "effet parti", mc -> {
            float apres = choisie[0] == null ? -1f : FirstAidBody.part(mc.player, choisie[0]).orElseThrow().current();
            int reste = mc.player.getMainHandItem().getCount();
            journal(String.format(Locale.ROOT, "après le bandage : %s %.2f -> %.2f, somme client %.3f, bandages en main %d, "
                    + "Blessé %s", choisie[0], avant[0], apres, sommeClient(mc), reste, blesseConnu(mc)));
            if (!(apres > avant[0]) || reste != 7) {
                echec("bandage", "partie " + avant[0] + " -> " + apres + ", pile " + reste + " (7 attendue)");
            }
            capturer(mc, "e-gueri", "le bandage a fait sortir du plancher : plus d'effet");
        }, mc -> !blesseConnu(mc), 5));
        // 6. Un creeper réel explose à côté du joueur sain : le chemin de l'explosion laisse vivant.
        ETAPES.add(new Etape(0.5, "creeper", mc -> {
            sain(mc);
            retour(mc);
            surLeServeur(mc, joueur -> {
                coupsAvant[0] = COUPS.get();
                ServerLevel monde = joueur.serverLevel();
                int sol = monde.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
                net.minecraft.world.entity.monster.Creeper c = net.minecraft.world.entity.EntityType.CREEPER.create(monde);
                c.moveTo(0.5, sol, 2.0, 180f, 0f);
                c.setPersistenceRequired();
                monde.addFreshEntity(c);
                c.ignite();
            });
        }));
        ETAPES.add(new Etape(1.0, "explosion", mc -> journal("explosion reçue : « " + dernierCoup + " »"),
                mc -> COUPS.get() > coupsAvant[0] && mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Creeper.class,
                        mc.player.getBoundingBox().inflate(10)).isEmpty(), 10));
        ETAPES.add(new Etape(1.5, "après l'explosion", mc -> {
            float c = sommeClient(mc);
            journal(String.format(Locale.ROOT, "après l'explosion : vivant %s, somme client %.3f, Blessé %s, coup « %s »",
                    !mortVu(mc), c, blesseConnu(mc), dernierCoup));
            if (mortVu(mc) || !(c < 34f) || !dernierCoup.startsWith("explosion")) {
                echec("creeper", "vivant " + !mortVu(mc) + ", somme " + c + ", coup " + dernierCoup);
            }
            capturer(mc, "f-creeper", "après l'explosion d'un creeper à côté");
        }));
        // 7. Le bandage de First Aid sur soi par son propre écran (bouton maintenu) : le plafond est tenu au serveur et le
        // modèle du client (HUD) le montre.
        ResourceLocation fa = new ResourceLocation("firstaid", "bandage");
        ETAPES.add(new Etape(0.5, "pansement de First Aid", mc -> {
            sain(mc);
            surLeServeur(mc, joueur -> FirstAidBody.set(joueur, EnumPlayerPart.LEFT_ARM, 2.5f));
            preparerSoi(mc, fa, -85f);
        }));
        ETAPES.add(new Etape(1.5, "clic First Aid", SoinShots::clicSouris));
        ETAPES.add(new Etape(0.5, "écran de First Aid", mc -> {
            capturer(mc, "g-firstaid-ecran", "écran de First Aid, bras gauche à 2,5 sur 4");
            try {
                Field f = mc.screen.getClass().getDeclaredField("leftArm");
                f.setAccessible(true);
                net.minecraft.client.gui.components.AbstractButton b = (net.minecraft.client.gui.components.AbstractButton) f.get(mc.screen);
                double x = b.getX() + b.getWidth() / 2.0;
                double y = b.getY() + b.getHeight() / 2.0;
                souris(mc, x, y);
                mc.screen.mouseClicked(x, y, 0);
            } catch (ReflectiveOperationException e) {
                echec("first aid", "bouton du bras gauche illisible : " + e);
            }
        }, mc -> mc.screen != null && mc.screen.getClass().getSimpleName().equals("GuiHealthScreen"), 5));
        ETAPES.add(new Etape(0.5, "pansement posé", mc -> journal("écran de First Aid fermé : pansement envoyé"),
                mc -> mc.screen == null, 10));
        ETAPES.add(new Etape(0, "plafond vu du client", mc -> {
            journal("bras gauche du client au plafond : " + FirstAidBody.part(mc.player, EnumPlayerPart.LEFT_ARM).orElseThrow().current());
        }, mc -> FirstAidBody.part(mc.player, EnumPlayerPart.LEFT_ARM).orElseThrow().current() >= 2.99f, 45));
        ETAPES.add(new Etape(3.5, "relevé du serveur", mc -> surLeServeur(mc, joueur -> sommeServeur =
                FirstAidBody.healers(joueur).size() * 100f + FirstAidBody.part(joueur, EnumPlayerPart.LEFT_ARM).orElseThrow().current())));
        ETAPES.add(new Etape(0.5, "plafond tenu", mc -> {
            float client = FirstAidBody.part(mc.player, EnumPlayerPart.LEFT_ARM).orElseThrow().current();
            journal(String.format(Locale.ROOT, "4 s après : bras gauche client %.3f ; serveur (100 × pansements actifs + bras) %.3f",
                    client, sommeServeur));
            if (Math.abs(client - 3f) > 1e-3f || Math.abs(sommeServeur - 3f) > 1e-3f) {
                echec("plafond", "client " + client + ", serveur " + sommeServeur + " (3 sans pansement actif attendu)");
            }
            capturer(mc, "h-firstaid-plafond", "HUD de First Aid, bras gauche tenu à 3 sur 4");
        }));
    }

    // --- Le stéthoscope (lot M2, tâche 7) --------------------------------------------------------------------------

    static net.minecraft.world.item.Item stethoscope() {
        ResourceLocation vrai = new ResourceLocation("hospitals", "stethoscope");
        return ModList.get().isLoaded("hospitals") ? ForgeRegistries.ITEMS.getValue(vrai)
                : ForgeRegistries.ITEMS.getValue(new ResourceLocation("oneforallsurvival", "test_stethoscope"));
    }

    /** Le patient d'essai remis à neuf : relevé, plein de vie, sans aucun effet. */
    private static void patientNeuf(ServerPlayer p) {
        if (dev.oneforallsurvival.medical.DownedService.isDowned(p)) {
            dev.oneforallsurvival.medical.DownedService.revive(p, dev.oneforallsurvival.medical.DownedService.Revival.STAFF);
        }
        for (var e : List.copyOf(p.getActiveEffects())) {
            dev.oneforallsurvival.medical.MedicalEffects.remove(p, e.getEffect());
        }
        for (PartState part : FirstAidBody.parts(p)) {
            FirstAidBody.set(p, part.part(), part.max());
        }
        p.invulnerableTime = 0;
    }

    /**
     * Un cas : le patient préparé, le joueur du client (rôle donné) à 2 blocs en face, le clic du stéthoscope sur le
     * serveur ; la capture se fait quand l'écran (médecin) ou la ligne de barre d'action (citoyen) est là.
     */
    private static void ausculter(String t, String id, String quoi, boolean medecin,
            Consumer<ServerPlayer> preparer, java.util.function.Predicate<dev.oneforallsurvival.medical.DiagnosisPacket> verif) {
        ETAPES.add(new Etape(0.8, t + " " + id + " préparer", mc -> {
            BARRES.clear();
            MinecraftServer serveur = mc.getSingleplayerServer();
            UUID moi = mc.player.getUUID();
            serveur.execute(() -> {
                ServerPlayer joueur = serveur.getPlayerList().getPlayer(moi);
                ServerPlayer p = patient.joueur();
                patientNeuf(p);
                preparer.accept(p);
                dev.oneforallsurvival.role.RoleSavedData.get(serveur).book().assign(moi, medecin
                        ? dev.oneforallsurvival.role.RoleBook.DOCTOR_ROLE_ID : dev.oneforallsurvival.role.RoleBook.DEFAULT_ROLE_ID);
                ServerLevel monde = joueur.serverLevel();
                int sol = monde.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
                p.teleportTo(monde, 0.5, sol, 2.5, 180f, 0f);
                joueur.teleportTo(monde, 0.5, sol, 0.5, 0f, 25f);
                joueur.getInventory().setItem(0, new ItemStack(stethoscope()));
                joueur.getInventory().selected = 0;
            });
        }));
        ETAPES.add(new Etape(1.0, t + " " + id + " écouter", mc -> {
            MinecraftServer serveur = mc.getSingleplayerServer();
            UUID moi = mc.player.getUUID();
            serveur.execute(() -> {
                ServerPlayer joueur = serveur.getPlayerList().getPlayer(moi);
                dev.oneforallsurvival.medical.StethoscopeService.forget(moi);
                joueur.interactOn(patient.joueur(), net.minecraft.world.InteractionHand.MAIN_HAND);
            });
        }));
        ETAPES.add(new Etape(1.2, t + " " + id + " image", mc -> {
            if (medecin) {
                if (mc.screen instanceof dev.oneforallsurvival.medical.client.DiagnosisScreen e) {
                    if (!verif.test(e.packet())) {
                        echec(t + " " + id, "fiche inattendue : " + e.packet().diagnosis());
                    }
                } else {
                    echec(t + " " + id, "fiche absente : " + mc.screen);
                }
            } else {
                if (mc.screen != null) {
                    echec(t + " " + id, "un citoyen ne doit voir aucune fiche : " + mc.screen);
                }
                if (BARRES.stream().noneMatch(b -> b.contains("stethoscope.citizen"))) {
                    echec(t + " " + id, "aucune ligne de barre d'action : " + BARRES);
                }
                journal(t + " " + id + " barre d'action : " + BARRES);
            }
            capturer(mc, t + "-" + id, quoi);
            if (mc.screen != null) {
                mc.setScreen(null);
            }
        }));
    }

    /** Le stéthoscope : trois fiches de médecin (blessé, à terre, convalescent et chargé d'effets), puis la ligne du citoyen. */
    private static void diagnostic(String t, int largeur, int hauteur, int echelle) {
        ETAPES.add(new Etape(0.5, t + " fenêtre", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle); // en mémoire seulement
            mc.resizeDisplay();
            sain(mc);
        }));
        ausculter(t, "a-blesse", "fiche d'un blessé au plancher, deux effets", true, p -> {
            BlesseGameTests.poserAuPlancher(p);
            dev.oneforallsurvival.medical.WoundEvents.update(p);
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 1800, 1));
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING, 1200, 0));
        }, d -> d.diagnosis().wounded() && d.diagnosis().downedSeconds().isEmpty()
                && d.diagnosis().convalescenceSeconds().isEmpty() && d.diagnosis().effects().size() == 2);
        ausculter(t, "b-aterre", "fiche d'un joueur à terre", true, p ->
                dev.oneforallsurvival.medical.DownedService.knockDown(p, null, p.damageSources().generic()),
                d -> d.diagnosis().downedSeconds().isPresent() && d.diagnosis().downedSeconds().getAsInt() > 250);
        ausculter(t, "c-convalescent", "fiche d'un convalescent blessé chargé d'effets (le reste est compté)", true, p -> {
            dev.oneforallsurvival.medical.DownedService.knockDown(p, null, p.damageSources().generic());
            dev.oneforallsurvival.medical.DownedService.revive(p, dev.oneforallsurvival.medical.DownedService.Revival.STAFF);
            for (var effet : List.of(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED,
                    net.minecraft.world.effect.MobEffects.DIG_SPEED, net.minecraft.world.effect.MobEffects.DAMAGE_BOOST,
                    net.minecraft.world.effect.MobEffects.JUMP, net.minecraft.world.effect.MobEffects.REGENERATION,
                    net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE,
                    net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, net.minecraft.world.effect.MobEffects.WATER_BREATHING,
                    net.minecraft.world.effect.MobEffects.NIGHT_VISION)) {
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(effet, 2400, 0));
            }
        }, d -> d.diagnosis().convalescenceSeconds().isPresent() && d.diagnosis().downedSeconds().isEmpty()
                && d.diagnosis().effects().size() >= 9);
        ausculter(t, "d-citoyen", "ligne d'un citoyen sur un joueur à terre (barre d'action)", false, p ->
                dev.oneforallsurvival.medical.DownedService.knockDown(p, null, p.damageSources().generic()), d -> true);
        ETAPES.add(new Etape(0.5, t + " rendre le rôle", mc -> {
            MinecraftServer serveur = mc.getSingleplayerServer();
            UUID moi = mc.player.getUUID();
            serveur.execute(() -> {
                patientNeuf(patient.joueur());
                dev.oneforallsurvival.role.RoleSavedData.get(serveur).book().assign(moi,
                        dev.oneforallsurvival.role.RoleBook.DEFAULT_ROLE_ID);
            });
        }));
    }

    /** Le défibrillateur : en main, au sol, infobulle et barre de charge dans l'inventaire (deux charges sur trois). */
    private static void defibrillateur(String t, int largeur, int hauteur, int echelle) {
        net.minecraft.world.item.Item objet = dev.oneforallsurvival.medical.MedicalRegistry.DEFIBRILLATOR.get();
        java.util.function.Supplier<ItemStack> pile = () -> {
            ItemStack p = new ItemStack(objet);
            dev.oneforallsurvival.machine.ItemBattery.store(p, 2000, dev.oneforallsurvival.medical.MedicalConfig.defibCapacity());
            return p;
        };
        ETAPES.add(new Etape(0.5, t + " fenêtre", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle); // en mémoire seulement
            mc.resizeDisplay();
        }));
        ETAPES.add(new Etape(1.0, t + " en main", mc -> {
            MinecraftServer serveur = mc.getSingleplayerServer();
            UUID id = mc.player.getUUID();
            serveur.execute(() -> {
                ServerLevel monde = serveur.overworld();
                ServerPlayer joueur = serveur.getPlayerList().getPlayer(id);
                int sol = monde.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
                joueur.getInventory().setItem(0, pile.get());
                joueur.teleportTo(monde, 0.5, sol, 0.5, 0f, 10f);
                if (patient != null) {
                    patient.joueur().teleportTo(patient.joueur().getX() + 30, patient.joueur().getY(),
                            patient.joueur().getZ());
                }
            });
            mc.player.getInventory().selected = 0;
        }));
        ETAPES.add(new Etape(1.5, t + " image en main", mc -> {
            if (!mc.player.getMainHandItem().is(objet)) {
                echec(t + " en main", "pas de défibrillateur en main : " + mc.player.getMainHandItem());
            }
            capturer(mc, t + "-a-en-main", "défibrillateur en main");
        }));
        ETAPES.add(new Etape(0.3, t + " au sol", mc -> {
            MinecraftServer serveur = mc.getSingleplayerServer();
            UUID id = mc.player.getUUID();
            serveur.execute(() -> {
                ServerPlayer joueur = serveur.getPlayerList().getPlayer(id);
                ServerLevel monde = serveur.overworld();
                joueur.getInventory().setItem(0, ItemStack.EMPTY);
                net.minecraft.world.entity.item.ItemEntity sol = new net.minecraft.world.entity.item.ItemEntity(monde,
                        joueur.getX(), joueur.getY() + 0.1, joueur.getZ() + 1.6, pile.get());
                sol.setDeltaMovement(Vec3.ZERO);
                sol.setPickUpDelay(32767);
                monde.addFreshEntity(sol);
                joueur.teleportTo(monde, joueur.getX(), joueur.getY(), joueur.getZ(), 0f, 50f);
            });
        }));
        ETAPES.add(new Etape(2.0, t + " image au sol", mc -> {
            long vus = mc.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    mc.player.getBoundingBox().inflate(4), e -> e.getItem().is(objet)).size();
            if (vus != 1) {
                echec(t + " au sol", "défibrillateurs au sol vus par le client : " + vus);
            }
            capturer(mc, t + "-b-au-sol", "défibrillateur au sol");
        }));
        ETAPES.add(new Etape(0.3, t + " inventaire", mc -> {
            MinecraftServer serveur = mc.getSingleplayerServer();
            UUID id = mc.player.getUUID();
            serveur.execute(() -> {
                ServerPlayer joueur = serveur.getPlayerList().getPlayer(id);
                joueur.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        joueur.getBoundingBox().inflate(4)).forEach(e -> e.discard());
                joueur.getInventory().setItem(0, pile.get());
            });
        }));
        ETAPES.add(new Etape(1.0, t + " ouvrir l'inventaire", mc -> mc.setScreen(
                new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player))));
        ETAPES.add(new Etape(0.5, t + " survoler", mc -> {
            if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen e) {
                net.minecraft.world.inventory.Slot c = e.getMenu().slots.stream()
                        .filter(sl -> sl.container == mc.player.getInventory() && sl.getContainerSlot() == 0)
                        .findFirst().orElseThrow();
                souris(mc, e.getGuiLeft() + c.x + 8, e.getGuiTop() + c.y + 8);
            } else {
                echec(t + " inventaire", "inventaire absent : " + mc.screen);
            }
        }));
        ETAPES.add(new Etape(0.5, t + " image infobulle", mc -> {
            capturer(mc, t + "-c-infobulle", "infobulle et barre de charge du défibrillateur");
            mc.setScreen(null);
        }));
    }

    /** Le bandage de fortune : en main, au sol, infobulle de l'inventaire, soin du bras gauche sur soi par l'écran. */
    private static void bandage(String t, int largeur, int hauteur, int echelle) {
        ETAPES.add(new Etape(0.5, t + " fenêtre", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle); // en mémoire seulement
            mc.resizeDisplay();
        }));
        // 1. En main, regard à l'horizon (le patient d'essai écarté du champ).
        ETAPES.add(new Etape(1.0, t + " en main", mc -> {
            preparerSoi(mc, BANDAGE_ID, 10f);
            MinecraftServer serveur = mc.getSingleplayerServer();
            serveur.execute(() -> {
                if (patient != null) {
                    patient.joueur().teleportTo(patient.joueur().getX() + 30, patient.joueur().getY(),
                            patient.joueur().getZ());
                }
            });
        }));
        ETAPES.add(new Etape(1.5, t + " image en main", mc -> {
            if (!mc.player.getMainHandItem().is(ForgeRegistries.ITEMS.getValue(BANDAGE_ID))) {
                echec(t + " en main", "pas de bandage en main : " + mc.player.getMainHandItem());
            }
            capturer(mc, t + "-f-en-main", "bandage de fortune en main");
        }));
        // 2. Au sol : un bandage jeté devant le joueur, regard vers le bas, la main vide.
        ETAPES.add(new Etape(0.3, t + " au sol", mc -> {
            MinecraftServer serveur = mc.getSingleplayerServer();
            UUID id = mc.player.getUUID();
            serveur.execute(() -> {
                ServerPlayer joueur = serveur.getPlayerList().getPlayer(id);
                ServerLevel monde = serveur.overworld();
                joueur.getInventory().setItem(0, ItemStack.EMPTY);
                net.minecraft.world.entity.item.ItemEntity objet = new net.minecraft.world.entity.item.ItemEntity(
                        monde, joueur.getX(), joueur.getY() + 0.1, joueur.getZ() + 1.6,
                        new ItemStack(ForgeRegistries.ITEMS.getValue(BANDAGE_ID), 1));
                objet.setDeltaMovement(Vec3.ZERO);
                objet.setPickUpDelay(32767);
                monde.addFreshEntity(objet);
                joueur.teleportTo(monde, joueur.getX(), joueur.getY(), joueur.getZ(), 0f, 50f);
            });
        }));
        ETAPES.add(new Etape(2.0, t + " image au sol", mc -> {
            long vus = mc.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    mc.player.getBoundingBox().inflate(4), e -> e.getItem().is(ForgeRegistries.ITEMS.getValue(BANDAGE_ID)))
                    .size();
            if (vus != 1) {
                echec(t + " au sol", "bandages au sol vus par le client : " + vus);
            }
            capturer(mc, t + "-g-au-sol", "bandage de fortune au sol");
        }));
        // 3. L'infobulle dans l'inventaire, la case 1 de la barre survolée.
        ETAPES.add(new Etape(0.3, t + " inventaire", mc -> {
            MinecraftServer serveur = mc.getSingleplayerServer();
            UUID id = mc.player.getUUID();
            serveur.execute(() -> {
                ServerPlayer joueur = serveur.getPlayerList().getPlayer(id);
                joueur.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        joueur.getBoundingBox().inflate(4)).forEach(e -> e.discard());
                joueur.getInventory().setItem(0, new ItemStack(ForgeRegistries.ITEMS.getValue(BANDAGE_ID), 16));
            });
        }));
        ETAPES.add(new Etape(1.0, t + " ouvrir l'inventaire", mc -> mc.setScreen(
                new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player))));
        ETAPES.add(new Etape(0.5, t + " survoler", mc -> {
            if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen e) {
                net.minecraft.world.inventory.Slot c = e.getMenu().slots.stream()
                        .filter(sl -> sl.container == mc.player.getInventory() && sl.getContainerSlot() == 0)
                        .findFirst().orElseThrow();
                souris(mc, e.getGuiLeft() + c.x + 8, e.getGuiTop() + c.y + 8);
            } else {
                echec(t + " inventaire", "inventaire absent : " + mc.screen);
            }
        }));
        ETAPES.add(new Etape(0.5, t + " image infobulle", mc -> {
            capturer(mc, t + "-h-infobulle", "infobulle du bandage dans l'inventaire");
            mc.setScreen(null);
        }));
        // 4. Le soin sur soi par l'écran : bras gauche à 1 point, monte à 2 (la moitié), pas au-delà.
        ETAPES.add(new Etape(0.5, t + " blesser", mc -> {
            preparerSoi(mc, BANDAGE_ID, -85f);
            blesser(mc, false);
        }));
        ETAPES.add(new Etape(1.5, t + " clic sur soi", SoinShots::clicSouris));
        ETAPES.add(new Etape(1.0, t + " écran bandage", mc -> {
            CareScreen e = ecran(mc, t + " écran bandage");
            if (e != null) {
                if (!e.opening().item().equals(BANDAGE_ID) || e.opening().useTicks() != 60) {
                    echec(t + " écran bandage", "ouverture inattendue : " + e.opening());
                }
                capturer(mc, t + "-i-ecran-bandage", "écran de soin du bandage, masque " + e.opening().blocked());
            }
        }));
        ETAPES.add(new Etape(0.2, t + " choix du bras", mc -> {
            CareScreen e = ecran(mc, t + " choix bandage");
            if (e != null) {
                CareScreenLayout.Box b = e.layout().figure().get(EnumPlayerPart.LEFT_ARM);
                survoler(mc, b);
                e.mouseClicked(b.x() + b.w() / 2.0, b.y() + b.h() / 2.0, 0);
            }
        }));
        ETAPES.add(new Etape(1.0, t + " bandage en cours", mc -> {
            CareScreen e = ecran(mc, t + " bandage en cours");
            if (e != null) {
                if (!e.state().running()) {
                    echec(t + " bandage en cours", "le soin n'a pas démarré");
                }
                capturer(mc, t + "-j-bandage-en-cours", "bras gauche bandé");
            }
        }));
        ETAPES.add(new Etape(3.0, t + " fin du bandage", mc -> {
            if (mc.screen instanceof CareScreen) {
                echec(t + " fin bandage", "l'écran reste ouvert après le soin");
                mc.setScreen(null);
            }
            MinecraftServer serveur = mc.getSingleplayerServer();
            UUID id = mc.player.getUUID();
            serveur.execute(() -> {
                ServerPlayer joueur = serveur.getPlayerList().getPlayer(id);
                float bras = FirstAidBody.part(joueur, EnumPlayerPart.LEFT_ARM).orElseThrow().current();
                int reste = joueur.getMainHandItem().getCount();
                journal("bras gauche après le bandage : " + bras + ", bandages en main : " + reste);
                if (Math.abs(bras - 2f) > 1e-4f || reste != 7) {
                    echec(t + " fin bandage", "bras " + bras + " (2 attendu), pile " + reste + " (7 attendue)");
                }
            });
        }));
    }

    private static void taille(String t, int largeur, int hauteur, int echelle) {
        ETAPES.add(new Etape(0.5, t + " fenêtre", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle); // en mémoire seulement
            mc.resizeDisplay();
        }));
        // 1. Sur soi, premiers secours : deux parties blessées, deux stabilisées (grisées), le reste intact.
        ETAPES.add(new Etape(1.0, t + " blesser", mc -> {
            preparerSoi(mc, PREMIERS_SECOURS, -85f);
            blesser(mc, false);
        }));
        ETAPES.add(new Etape(1.5, t + " clic sur soi", SoinShots::clicSouris));
        ETAPES.add(new Etape(1.0, t + " écran sur soi", mc -> {
            CareScreen e = ecran(mc, t + " sur soi");
            if (e != null) {
                if (!e.opening().choosePart() || !e.opening().patient().equals(mc.player.getUUID())) {
                    echec(t + " sur soi", "ouverture inattendue : " + e.opening());
                }
                if (mc.player.isUsingItem()) {
                    echec(t + " sur soi", "l'objet a commencé son usage");
                }
                capturer(mc, t + "-a-soi", "sur soi, choix d'une partie ; masque grisé " + e.opening().blocked());
            }
        }));
        // 2. Survol d'une partie grisée (stabilisée, pas intacte).
        ETAPES.add(new Etape(0.3, t + " survol grisée", mc -> {
            CareScreen e = ecran(mc, t + " grisée");
            if (e != null) {
                EnumPlayerPart grise = EnumPlayerPart.HEAD;
                if (!e.state().blocked(grise)) {
                    echec(t + " grisée", "la tête stabilisée n'est pas grisée : " + e.opening().blocked());
                }
                survoler(mc, e.layout().figure().get(grise));
            }
        }));
        ETAPES.add(new Etape(0.5, t + " image grisée", mc -> capturer(mc, t + "-b-grisee", "tête survolée")));
        // 3. Clic sur un bras blessé : le soin part, la barre avance.
        ETAPES.add(new Etape(0.2, t + " choix du bras", mc -> {
            CareScreen e = ecran(mc, t + " choix");
            if (e != null) {
                CareScreenLayout.Box b = e.layout().figure().get(EnumPlayerPart.LEFT_ARM);
                survoler(mc, b);
                e.mouseClicked(b.x() + b.w() / 2.0, b.y() + b.h() / 2.0, 0);
            }
        }));
        ETAPES.add(new Etape(0.45, t + " soin en cours", mc -> {
            CareScreen e = ecran(mc, t + " en cours");
            if (e != null) {
                if (!e.state().running()) {
                    echec(t + " en cours", "le soin n'a pas démarré");
                }
                capturer(mc, t + "-c-en-cours", "bras gauche en cours de soin");
            }
        }));
        ETAPES.add(new Etape(2.0, t + " fin du soin", mc -> {
            if (mc.screen instanceof CareScreen) {
                echec(t + " fin", "l'écran reste ouvert après le soin");
                mc.setScreen(null);
            }
        }));
        // 4. Sur autrui : accroupi, le regard sur le patient.
        ETAPES.add(new Etape(0.5, t + " viser le patient", mc -> {
            preparerSoi(mc, PREMIERS_SECOURS, 15f);
            blesser(mc, true);
            mc.options.keyShift.setDown(true);
        }));
        ETAPES.add(new Etape(1.5, t + " clic sur autrui", SoinShots::clicSouris));
        ETAPES.add(new Etape(1.0, t + " écran sur autrui", mc -> {
            CareScreen e = ecran(mc, t + " sur autrui");
            if (e != null) {
                if (patient == null || !e.opening().patient().equals(patient.uuid())) {
                    echec(t + " sur autrui", "patient inattendu : " + e.opening());
                }
                capturer(mc, t + "-d-autrui", "patient " + e.opening().patientName());
            }
        }));
        ETAPES.add(new Etape(0.3, t + " fermer", mc -> {
            mc.options.keyShift.setDown(false);
            if (mc.screen instanceof CareScreen e) {
                e.onClose();
            }
        }));
        // 5. Objet à effets seuls : aucune partie à choisir, le soin part seul, l'objet ne commence pas son usage.
        ETAPES.add(new Etape(1.0, t + " objet à effets", mc -> preparerSoi(mc, EFFET, -85f)));
        ETAPES.add(new Etape(1.0, t + " clic effets", SoinShots::clicSouris));
        ETAPES.add(new Etape(0.45, t + " écran effets", mc -> {
            CareScreen e = ecran(mc, t + " effets");
            if (e != null) {
                if (e.opening().choosePart()) {
                    echec(t + " effets", "une partie est à choisir");
                }
                if (mc.player.isUsingItem()) {
                    echec(t + " effets", "l'objet a commencé son usage (animation de l'autre mod)");
                }
                if (!CareClientState.takesOver(EFFET, true)) {
                    echec(t + " effets", "la liste des objets repris n'est pas arrivée");
                }
                capturer(mc, t + "-e-effets", "objet à effets seuls, état " + (e.state().running() ? "en cours" : "attente"));
            }
        }));
        ETAPES.add(new Etape(2.0, t + " fin effets", mc -> {
            if (mc.screen instanceof CareScreen) {
                echec(t + " fin effets", "l'écran reste ouvert après le soin");
                mc.setScreen(null);
            }
            int rendus = mc.player.getInventory().countItem(ForgeRegistries.ITEMS.getValue(RENDU));
            journal("objets rendus (" + RENDU + ") : " + rendus);
            if (rendus < 1) {
                echec(t + " fin effets", "aucun " + RENDU + " rendu");
            }
        }));
    }

    /** Pile neuve en main, au point de départ, tourné vers le patient ; {@code tangage} -85 : rien de visé. */
    private static void preparerSoi(Minecraft mc, ResourceLocation objet, float tangage) {
        MinecraftServer serveur = mc.getSingleplayerServer();
        UUID id = mc.player.getUUID();
        serveur.execute(() -> {
            ServerLevel monde = serveur.overworld();
            ServerPlayer joueur = serveur.getPlayerList().getPlayer(id);
            int sol = monde.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
            joueur.getInventory().setItem(0, new ItemStack(ForgeRegistries.ITEMS.getValue(objet), 8));
            joueur.teleportTo(monde, 0.5, sol, 0.5, 0f, tangage);
        });
        mc.player.getInventory().selected = 0;
    }

    /** Blessures fixes, sur soi ou sur le patient : bras gauche et jambe droite blessés, tête et pied stabilisés. */
    private static void blesser(Minecraft mc, boolean autrui) {
        MinecraftServer serveur = mc.getSingleplayerServer();
        UUID id = mc.player.getUUID();
        serveur.execute(() -> {
            Player cible = autrui ? patient.joueur() : serveur.getPlayerList().getPlayer(id);
            for (PartState s : FirstAidBody.parts(cible)) {
                FirstAidBody.set(cible, s.part(), s.max());
            }
            FirstAidBody.set(cible, EnumPlayerPart.LEFT_ARM, 1f);
            FirstAidBody.set(cible, EnumPlayerPart.RIGHT_LEG, 1.5f);
            FirstAidBody.set(cible, EnumPlayerPart.HEAD, 3f);
            FirstAidBody.set(cible, EnumPlayerPart.LEFT_FOOT, 3.5f);
        });
    }

    /** Le curseur du jeu écarté du panneau (pris en compte à l'image suivante), puis le vrai clic droit. */
    static void clicSouris(Minecraft mc) {
        souris(mc, 2, 2);
        clic(mc);
    }

    /** Le vrai clic droit du jeu. */
    private static void clic(Minecraft mc) {
        if (TreatmentService.running(mc.player.getUUID()).isPresent()) {
            echec("clic", "un soin est encore en cours");
        }
        try {
            Method m = Minecraft.class.getDeclaredMethod("startUseItem");
            m.setAccessible(true);
            m.invoke(mc);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static CareScreen ecran(Minecraft mc, String cas) {
        if (mc.screen instanceof CareScreen e) {
            return e;
        }
        echec(cas, "écran de soin absent : " + mc.screen);
        return null;
    }

    private static void survoler(Minecraft mc, CareScreenLayout.Box b) {
        souris(mc, b.x() + b.w() / 2.0, b.y() + b.h() / 2.0);
    }

    /** La position que le jeu croit au curseur (coordonnées d'interface), sans toucher au curseur du système. */
    static void souris(Minecraft mc, double gx, double gy) {
        double f = mc.getWindow().getGuiScale();
        champ(mc.mouseHandler, "xpos", gx * f);
        champ(mc.mouseHandler, "ypos", gy * f);
    }

    private static void champ(Object objet, String nom, double valeur) {
        try {
            Field f = objet.getClass().getDeclaredField(nom);
            f.setAccessible(true);
            f.setDouble(objet, valeur);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // --- Le sang sans groupe (lot M3, tâche 5) ---------------------------------------------------------------------

    private static final String[] GROUPES = {"o", "a", "b", "ab"};
    private static final java.util.regex.Pattern GROUPE_SANGUIN = java.util.regex.Pattern.compile(
            "(?<![\\p{L}\\p{N}'])(AB|A|B|O)\\s?([+]|-(?![\\p{L}])|(?![\\p{L}\\p{N}'+-]))");

    private static List<String> poches() {
        List<String> out = new ArrayList<>();
        for (String g : GROUPES) {
            out.add("bloodbag" + g + "positive");
            out.add("bloodbag" + g + "negative");
        }
        return out;
    }

    private static List<String> seringues() {
        List<String> out = new ArrayList<>();
        for (String g : GROUPES) {
            out.add("syringe_blood_" + g + "_positive");
            out.add("syringe_blood_" + g + "_negative");
        }
        return out;
    }

    private static net.minecraft.world.item.Item hospitals(String nom) {
        return ForgeRegistries.ITEMS.getValue(new ResourceLocation("hospitals", nom));
    }

    private static void langue(Minecraft mc, String code) {
        mc.options.advancedItemTooltips = false;
        mc.getLanguageManager().setSelected(code);
        mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
    }

    /** Les noms et les infobulles tels que le client les écrit, au journal ; un groupe qui y paraît est un échec. */
    private static void relever(Minecraft mc, String cas) {
        List<String> objets = new ArrayList<>(poches());
        objets.addAll(seringues());
        objets.addAll(List.of("iv_kit", "empty_syringe", "blood_type_tester", "bloodbagused", "bloodbagempty",
                "syringe_blood_mixed", "mixed_blood_bucket", "textbookblood_101"));
        for (String nom : objets) {
            List<String> lignes = new ItemStack(hospitals(nom))
                    .getTooltipLines(mc.player, net.minecraft.world.item.TooltipFlag.Default.NORMAL).stream()
                    .map(Component::getString).toList();
            journal(cas + " infobulle " + nom + " : " + String.join(" | ", lignes));
            if (lignes.stream().anyMatch(l -> GROUPE_SANGUIN.matcher(l).find())) {
                echec(cas, nom + " montre un groupe : " + lignes);
            }
        }
        journal(cas + " groupe dans la variable du client : " + dev.oneforallsurvival.medical.HospitalsBlood
                .type(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())).orElse("(aucun)"));
    }

    /** Le curseur du jeu sur la case de cet inventaire (indices du menu d'inventaire). */
    private static void survolerCase(Minecraft mc, int indice, String cas) {
        if (!(mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> ecran)) {
            echec(cas, "écran d'inventaire absent : " + mc.screen);
            return;
        }
        var caseJeu = ecran.getMenu().slots.get(indice);
        souris(mc, ecran.getGuiLeft() + caseJeu.x + 8, ecran.getGuiTop() + caseJeu.y + 8);
    }

    private static void garnir(Minecraft mc) {
        MinecraftServer serveur = mc.getSingleplayerServer();
        UUID moi = mc.player.getUUID();
        surLeServeur(mc, joueur -> {
            dev.oneforallsurvival.role.RoleSavedData.get(serveur).book().assign(moi,
                    dev.oneforallsurvival.role.RoleBook.DOCTOR_ROLE_ID);
            var inventaire = joueur.getInventory();
            inventaire.clearContent();
            joueur.removeAllEffects();
            for (PartState p : FirstAidBody.parts(joueur)) {
                FirstAidBody.set(joueur, p.part(), p.max());
            }
            List<String> sacs = poches();
            List<String> tubes = seringues();
            for (int i = 0; i < 8; i++) {
                inventaire.setItem(9 + i, new ItemStack(hospitals(sacs.get(i))));
                inventaire.setItem(18 + i, new ItemStack(hospitals(tubes.get(i))));
            }
            inventaire.setItem(0, new ItemStack(hospitals("textbookblood_101")));
            inventaire.setItem(1, new ItemStack(hospitals("iv_kit")));
            inventaire.setItem(2, new ItemStack(hospitals("empty_syringe"), 4));
            inventaire.setItem(3, new ItemStack(hospitals("blood_type_tester")));
            inventaire.setItem(27, new ItemStack(hospitals("bloodbagempty")));
            inventaire.setItem(28, new ItemStack(hospitals("bloodbagused")));
            inventaire.setItem(29, new ItemStack(hospitals("syringe_blood_mixed")));
            inventaire.setItem(30, new ItemStack(hospitals("mixed_blood_bucket")));
        });
    }

    private static void tenir(Minecraft mc, int caseBarre) {
        mc.player.getInventory().selected = caseBarre;
    }

    private static int compteClient(Minecraft mc, String nom) {
        return mc.player.getInventory().countItem(hospitals(nom));
    }

    private static void sang(String t, int largeur, int hauteur, int echelle) {
        ETAPES.add(new Etape(1.0, t + " fenêtre", mc -> {
            mc.getWindow().setWindowed(largeur, hauteur);
            mc.options.guiScale().set(echelle); // en mémoire seulement
            mc.resizeDisplay();
            langue(mc, "fr_fr");
            journal("paquets choisis : " + mc.getResourcePackRepository().getSelectedIds());
            journal("pile de hospitals:lang/en_us.json : " + mc.getResourceManager()
                    .getResourceStack(new ResourceLocation("hospitals", "lang/en_us.json")).stream()
                    .map(net.minecraft.server.packs.resources.Resource::sourcePackId).toList());
            garnir(mc);
        }));
        ETAPES.add(new Etape(2.0, t + " inventaire", mc -> {
            relever(mc, t + " fr");
            mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        }));
        // Poches A+ (case 11) et AB- (case 16), seringue B+ (case 22), kit, seringue vide, testeur, manuel.
        int[] cases = {11, 16, 22, 37, 38, 39, 36};
        String[] noms = {"poche-a", "poche-ab", "seringue", "kit", "seringue-vide", "testeur", "manuel"};
        for (int i = 0; i < cases.length; i++) {
            int indice = cases[i];
            String nom = noms[i];
            ETAPES.add(new Etape(0.5, t + " survol " + nom, mc -> survolerCase(mc, indice, t + " " + nom)));
            ETAPES.add(new Etape(0.6, t + " capture " + nom,
                    mc -> capturer(mc, t + "-fr-" + nom, "infobulle " + nom + " en français")));
        }
        ETAPES.add(new Etape(0.5, t + " anglais", mc -> {
            langue(mc, "en_us");
            relever(mc, t + " en");
            survolerCase(mc, 11, t + " en");
        }));
        ETAPES.add(new Etape(0.8, t + " capture anglais",
                mc -> capturer(mc, t + "-en-poche-a", "infobulle d'une poche en anglais")));
        ETAPES.add(new Etape(0.5, t + " manuel", mc -> {
            langue(mc, "fr_fr");
            mc.player.closeContainer();
            tenir(mc, 0);
        }));
        ETAPES.add(new Etape(0.5, t + " ouvrir le manuel", SoinShots::clic));
        ETAPES.add(new Etape(1.5, t + " capture manuel", mc -> {
            if (mc.screen == null || !mc.screen.getClass().getName().contains("Textbookblood")) {
                echec(t + " manuel", "manuel non ouvert : " + mc.screen);
            }
            capturer(mc, t + "-fr-page", "manuel d'hématologie");
        }));
        // Perfusion : blessé, et seules des poches d'autres groupes.
        ETAPES.add(new Etape(0.5, t + " blessure", mc -> {
            if (mc.screen != null) {
                mc.player.closeContainer();
            }
            tenir(mc, 1);
            surLeServeur(mc, joueur -> {
                var inventaire = joueur.getInventory();
                for (int i = 9; i < 36; i++) {
                    inventaire.setItem(i, ItemStack.EMPTY);
                }
                inventaire.setItem(9, new ItemStack(hospitals("bloodbagapositive")));
                dev.oneforallsurvival.medical.HospitalsBlood.setType(joueur, "B+");
                FirstAidBody.set(joueur, EnumPlayerPart.LEFT_ARM, 1f);
                FirstAidBody.set(joueur, EnumPlayerPart.RIGHT_LEG, 1f);
            });
        }));
        ETAPES.add(new Etape(2.0, t + " perfusion", SoinShots::clic));
        ETAPES.add(new Etape(1.5, t + " après perfusion", mc -> {
            var effets = mc.player.getActiveEffects().stream()
                    .map(e -> String.valueOf(ForgeRegistries.MOB_EFFECTS.getKey(e.getEffect()))).toList();
            journal(t + " perfusion : poche A+ " + compteClient(mc, "bloodbagapositive") + ", usagée "
                    + compteClient(mc, "bloodbagused") + ", effets " + effets);
            if (compteClient(mc, "bloodbagapositive") != 0 || compteClient(mc, "bloodbagused") != 1
                    || !effets.contains("minecraft:regeneration") || effets.contains("minecraft:slowness")
                    || effets.contains("minecraft:weakness")) {
                echec(t + " perfusion", "poche non consommée comme une poche compatible : " + effets);
            }
            capturer(mc, t + "-fr-perfusion", "après la perfusion d'une poche A+");
        }));
        // Prélèvements : sur soi, puis sur un autre joueur.
        ETAPES.add(new Etape(0.5, t + " seringue sur soi", mc -> tenir(mc, 2)));
        ETAPES.add(new Etape(0.5, t + " clic seringue", SoinShots::clic));
        ETAPES.add(new Etape(1.5, t + " seringue obtenue", mc -> {
            if (compteClient(mc, "syringe_blood_o_negative") != 1) {
                echec(t + " sur soi", "seringue commune absente");
            }
            surLeServeur(mc, joueur -> {
                dev.oneforallsurvival.medical.HospitalsBlood.setType(patient.joueur(), "AB+");
                patient.joueur().teleportTo(joueur.getX(), joueur.getY(), joueur.getZ() + 1.5);
            });
        }));
        ETAPES.add(new Etape(2.0, t + " seringue sur un autre", mc -> {
            var autre = mc.level.players().stream()
                    .filter(p -> p.getGameProfile().getName().equals(PATIENT)).findFirst().orElse(null);
            if (autre == null) {
                echec(t + " sur un autre", "patient absent du client");
                return;
            }
            mc.gameMode.attack(mc.player, autre);
        }));
        ETAPES.add(new Etape(1.5, t + " deuxième seringue", mc -> {
            int communes = compteClient(mc, "syringe_blood_o_negative");
            int autres = seringues().stream().filter(n -> !n.equals("syringe_blood_o_negative"))
                    .mapToInt(n -> compteClient(mc, n)).sum();
            journal(t + " seringues : communes " + communes + ", d'un autre groupe " + autres);
            if (communes != 2 || autres != 0) {
                echec(t + " sur un autre", "communes " + communes + ", autres " + autres);
            }
            tenir(mc, 3);
        }));
        ETAPES.add(new Etape(0.5, t + " testeur", SoinShots::clic));
        ETAPES.add(new Etape(1.0, t + " capture testeur",
                mc -> capturer(mc, t + "-fr-testeur-refus", "testeur : aucun groupe, message au chat")));
        ETAPES.add(new Etape(0.5, t + " inventaire après", mc -> mc.setScreen(
                new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player))));
        ETAPES.add(new Etape(0.8, t + " capture inventaire", mc -> {
            capturer(mc, t + "-fr-inventaire", "seringues prélevées et poche usagée");
            mc.player.closeContainer();
        }));
    }

    // --- Outils ----------------------------------------------------------------------------------------------------

    private static void commande(MinecraftServer serveur, String ligne) {
        serveur.execute(() -> {
            int r = serveur.getCommands().performPrefixedCommand(serveur.createCommandSourceStack().withSuppressedOutput(), ligne);
            if (r == 0) {
                LOG.warn("[soin-essai] commande « {} » : 0", ligne);
            }
        });
    }

    static void capturer(Minecraft mc, String nom, String quoi) {
        var f = mc.getWindow();
        images.instantane(mc, nom);
        IMAGES.add(nom + ".png");
        journal(String.format(Locale.ROOT, "image %s.png : %s (fenêtre %dx%d, GUI %dx%d)", nom, quoi, f.getWidth(),
                f.getHeight(), f.getGuiScaledWidth(), f.getGuiScaledHeight()));
    }

    static void echec(String nom, String detail) {
        ECHECS.add(nom + " : " + detail);
        LOG.error("[soin-essai] FAIL {} : {}", nom, detail);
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

    static void journal(String texte) {
        LOG.info("[soin-essai] [+{}] {}", String.format(Locale.ROOT, "%.3f s", secondes(DEBUT_NS)), texte);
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
            LOG.error("[soin-essai] termine.json non écrit", e);
        }
    }
}
