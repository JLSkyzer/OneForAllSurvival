package dev.oneforallsurvival.dev;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.client.web.WebAvailability;
import dev.oneforallsurvival.client.web.WebBridge;
import dev.oneforallsurvival.client.web.WebFailure;
import dev.oneforallsurvival.client.web.WebScreen;
import dev.oneforallsurvival.client.web.WebScreen.Rect;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneNetView;
import dev.oneforallsurvival.phone.PhoneRegistry;
import dev.oneforallsurvival.phone.PhoneStatePacket;
import dev.oneforallsurvival.phone.PhoneStatePacket.CloseReason;
import dev.oneforallsurvival.phone.PhoneStatePacket.Kind;
import dev.oneforallsurvival.phone.PhoneStatePacket.Lock;
import dev.oneforallsurvival.phone.PhoneStatePacket.Result;
import dev.oneforallsurvival.phone.PhoneWallpapers;
import dev.oneforallsurvival.phone.WallSocketBlock;
import dev.oneforallsurvival.phone.WallSocketBlockEntity;
import dev.oneforallsurvival.phone.client.PhoneClient;
import dev.oneforallsurvival.phone.client.PhoneFallbackScreen;
import dev.oneforallsurvival.phone.client.PhoneWebScreen;
import dev.oneforallsurvival.phone.client.camera.CameraClient;
import dev.oneforallsurvival.phone.photo.client.PhotoClient;
import dev.oneforallsurvival.phone.net.AntennaBlock;
import dev.oneforallsurvival.phone.net.AntennaBlockEntity;
import dev.oneforallsurvival.phone.net.AntennaItem;
import dev.oneforallsurvival.phone.net.PhoneOperator;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.phone.net.PhoneSims;
import dev.oneforallsurvival.phone.net.OperatorActionPacket;
import dev.oneforallsurvival.phone.net.client.OperatorPanelLayout;
import dev.oneforallsurvival.phone.net.client.OperatorPanelScreen;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.gui.ModMismatchDisconnectedScreen;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;

/**
 * Essai réel du téléphone (développement seulement). Activé par {@code -Doneforallsurvival.telephoneShots=<dossier>}
 * (propriété Gradle {@code -PtelephoneShots=<dossier>}, relatif au dossier du jeu), inerte sinon. Le client crée un
 * monde plat neuf {@value #MONDE} (ou rejoint le serveur de {@code oneforallsurvival.telephoneShots.server}), se donne
 * un téléphone, puis joue le mode demandé ({@code oneforallsurvival.telephoneShots.mode}) par de vrais clics et une
 * vraie frappe relayés par l'écran ouvert : dans la page (MCEF), aux centres des boîtes du dernier {@code layout}
 * stable ; dans l'écran de repli, aux centres de ses boutons. Une image par écran.
 *
 * <ul>
 *   <li>{@code parcours} : assistant de première configuration fermé avant le code (le téléphone reste neuf), puis
 *   joué en entier (Bonjour, Configuration rapide, Fond d'écran, code, Tout est prêt ; au repli, « Fond suivant » puis
 *   le code), Réglages (fond, mode avion, changement du code), cinq faux codes (fenêtre et
 *   échelle changées écran ouvert), batterie, prise, effacement depuis l'écran, téléphone qui quitte la main
 *   ({@code PHONE_GONE}), {@code /phone reset} ({@code ERASED}), puis passage au repli en cours de route
 *   ({@code LOAD_ERROR}, {@code NO_READY}) ; sur un serveur, sans la prise ni l'effacement.</li>
 *   <li>{@code perf} : images par seconde et tas après GC sans téléphone, téléphone ouvert 60 s, après fermeture,
 *   puis cinq cycles ; horodatages dans {@code etapes.txt} pour {@code tools/telephone-memoire.ps1}.</li>
 *   <li>{@code webdisplays} : le minePad de WebDisplays sur la page d'essai du mod, puis le téléphone, puis encore le
 *   minePad ; aucun message étranger au pont du téléphone.</li>
 *   <li>{@code reseau} (lot T2, tâche 8) : un téléphone configuré (code cliqué, confirmé au clavier), deux antennes
 *   posées par un vrai {@code useItemOn} (« Mairie », fondée par le joueur ; « Lagon », d'un fondateur fictif) contre
 *   un bloc d'énergie créative, une carte émise ; puis la barre d'état sans carte (verrouillé, déverrouillé au
 *   clavier), l'appli « Antenne », la feuille « Carte SIM » (demande de carte, carte glissée par un vrai clic), le mode
 *   avion, les barres à 150 et 300 blocs, l'écran verrouillé avec l'opérateur, puis le retrait de la carte.</li>
 *   <li>{@code antenne} (lot T2, tâche 10) : l'appli « Antenne » du fondateur de Mairie, par de vrais clics (page) ou
 *   le panneau Minecraft par-dessus le repli : onglets, émission, suspension, tarif refusé puis accepté tapés au
 *   clavier, mise à jour en direct quand la source de Mairie est coupée, retour au téléphone. Dans la page, « Désactiver »
 *   touché deux fois en un dixième de seconde (rien ne part) puis confirmé, les montants relus, et l'icône grisée (le
 *   message seul) ; la page répond à ces relevés par un message {@code essai} que le témoin du pont garde (tâche 16).</li>
 *   <li>{@code prise} (lot T2, tâche 16, avec le pack) : la prise à travers son mur, câblée par de vrais clics
 *   (connecteurs de Crafts &amp; Additions, bobine de cuivre), puis le connecteur du mur remis sur « aucun » à la clé de
 *   Create ; valeurs relues au serveur.</li>
 *   <li>{@code clavier} (retours d'essai du 27/11) : les vraies touches, données par le gestionnaire de clavier du jeu
 *   ({@code KeyboardHandler.keyPress}, codes GLFW et {@code glfwGetKeyScancode}, caractère tapé comme le rappel de
 *   GLFW) : code tapé au pavé numérique (un chiffre effacé par Retour arrière), puis à la rangée du haut avec les
 *   caractères d'un clavier AZERTY sans Maj ; numéro composé au pavé et appelé par l'Entrée du pavé (relu au
 *   serveur) ; enfin la touche liée à {@code key.push_to_talk} (et {@code key.whisper} si elle est liée), téléphone
 *   ouvert : l'événement {@code InputEvent.Key} de Forge part à l'appui et au relâchement, et pas pour un chiffre.</li>
 *   <li>{@code faceid} (retours d'essai du 27/11, lot B) : Face ID activé dans les Réglages par de vrais clics et le
 *   code au clavier, puis, téléphone chargé à 100 % (la batterie passe à 99 % et son {@code UPDATE} arrive avant que la
 *   page soit prête, ce que l'essai vérifie), réouverture déverrouillée par le visage (animation relue dans la page) et
 *   ouverture tête couverte (« Visage non reconnu » relu dans la page) ; puis « Partager mon numéro » : la liste montre
 *   le second joueur d'essai, un vrai clic lui envoie le numéro, il accepte par le lien du chat, la fiche est relue dans
 *   son carnet et le joueur reçoit « accepté » dans son chat ; enfin, carte suspendue, la feuille ne montre personne et
 *   dit pourquoi.</li>
 * </ul>
 *
 * <p>{@code options.txt} n'est jamais réécrit (taille de fenêtre, échelle et plafond en mémoire seulement). La touche
 * F10 n'est jamais touchée ; aucune adresse externe n'est ouverte. Aucun code saisi n'est écrit au journal : le pont du
 * téléphone est suivi par le nom du message et ses clés seulement.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class TelephoneShots {
    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-telephone");
    private static final String DOSSIER = System.getProperty("oneforallsurvival.telephoneShots");
    private static final boolean ACTIF = DOSSIER != null && !DOSSIER.isBlank();
    private static final String MODE = System.getProperty("oneforallsurvival.telephoneShots.mode", "parcours").trim();
    @Nullable private static final String SERVEUR = System.getProperty("oneforallsurvival.telephoneShots.server");
    /** Film de la passe ({@code -PtelephoneShotsFilm}) : toute la passe en images à 30 par seconde dans {@code <dossier>/film}. */
    private static final boolean FILM = Boolean.getBoolean("oneforallsurvival.telephoneShots.film");
    private static final boolean SANS_PLAFOND = Boolean.getBoolean("oneforallsurvival.telephoneShots.sansPlafond");
    /** Langue du client pour la passe ({@code -PtelephoneShotsLangue=fr_fr}) : en mémoire seulement, jamais écrite. */
    @Nullable private static final String LANGUE = System.getProperty("oneforallsurvival.telephoneShots.langue");
    private static final String PAGE_PROP = "oneforallsurvival.phonePage";
    private static final String PAGE_DEMANDEE = System.getProperty(PAGE_PROP, "").trim();
    /** Une page de téléphone autre que la vraie : le repli est attendu à chaque ouverture, même avec MCEF. */
    private static final boolean PAGE_CASSEE = !PAGE_DEMANDEE.isEmpty() && !PAGE_DEMANDEE.equals("phone/index.html");
    private static final String SELFTEST = "mod://oneforallsurvival/web/selftest.html";
    static final String MONDE = "lostisland-essai-telephone";
    private static final double GARDE_S = 1500;
    private static final String CODE = "4821";
    private static final String NOUVEAU = "1357";
    private static final String FAUX = "0000";
    /** Le fond choisi dans l'assistant de la première ouverture (les Réglages passent ensuite à « nuit »). */
    private static final String FOND_ASSISTANT = "lagon";
    private static final double REPLI_MAX_S = 5.0;
    private static final double NO_READY_MAX_S = 6.5;
    /** Avant la mesure « avant » : chunks construits et JIT chaud (à 20 s, les images par seconde montaient encore). */
    private static final double STABILISATION_S = 90;
    private static final String FERME = "message.oneforallsurvival.phone.closed.";

    private enum Phase { TITRE, ENTREE, CONNEXION, JOUEUR, ETAPES, SORTIE, RETOUR, FIN }

    private record Pas(String nom, BooleanSupplier pret, Runnable action, BooleanSupplier fini, double delai,
            String image) {}

    private static final long DEBUT_NS = System.nanoTime();
    private static final List<String> ECHECS = new ArrayList<>();
    private static final List<String> IMAGES = new ArrayList<>();
    private static final List<Pas> PAS = new ArrayList<>();
    private static final Set<String> REUSSIES = new LinkedHashSet<>();
    private static final Map<String, Double> MESURES = new LinkedHashMap<>();
    private static Phase phase = Phase.TITRE;
    private static long debutPhaseNs = System.nanoTime();
    private static boolean fait;
    private static int indice;
    private static boolean joue;
    private static long debutPasNs;
    private static long debutAttenteNs;
    private static FilmCapture images;
    private static volatile boolean termineEcrit;
    private static boolean web;
    private static int ouvertures;
    private static int batterieAvant = -1;
    private static int batterieApresBaisse = -1;
    private static int caseDuTelephone;
    private static volatile String etatPrise = "";
    @Nullable private static Map<String, int[]> miseEnPageNotee;
    @Nullable private static volatile BlockPos prise;
    // Suivi de l'écran ouvert : dernière et avant-dernière mise en page, pont du téléphone.
    @Nullable private static Screen ecranSuivi;
    @Nullable private static Map<String, int[]> miseCourante;
    @Nullable private static Map<String, int[]> misePrecedente;
    private static long changementNs;
    private static boolean webVu;
    private static int messagesDuPont;
    private static int messagesEtrangers;
    private static final Map<String, Integer> SORTES_DU_PONT = new LinkedHashMap<>();
    // Performance : images comptées à chaque fin de rendu.
    private static long imagesRendues;
    /** Instant de fin de chaque image du jeu (tampon tournant, indice = numéro de l'image modulo la taille). */
    private static final long[] FINS_IMAGES = new long[8192];
    private static long imagesDebut;
    private static long mesureDebutNs;
    private static long ouvertureNs;
    private static long dernierCranNs;
    private static long sansMondeNs;
    private static int readyAvant;

    static {
        if (ACTIF) {
            Thread chien = new Thread(() -> {
                try {
                    Thread.sleep((long) ((GARDE_S + 40) * 1000));
                    LOG.error("[telephone] FAIL délai de garde de la JVM dépassé : arrêt forcé");
                    ecrireTermine("garde de la JVM");
                    Runtime.getRuntime().halt(2);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }, "telephone-garde");
            chien.setDaemon(true);
            chien.start();
        }
    }

    private TelephoneShots() {}

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (!ACTIF || event.phase != TickEvent.Phase.END || phase == Phase.FIN) {
            return;
        }
        imagesRendues++;
        FINS_IMAGES[(int) (imagesRendues % FINS_IMAGES.length)] = System.nanoTime();
        animerCorrespondant(Minecraft.getInstance());
        animerDuo(Minecraft.getInstance());
        filmerCagoule(Minecraft.getInstance());
        Minecraft mc = Minecraft.getInstance();
        if (secondes(DEBUT_NS) > GARDE_S) {
            echec("garde", "délai de garde dépassé à la phase " + phase);
            finir(mc);
            return;
        }
        try {
            suivre(mc);
            avancer(mc, secondes(debutPhaseNs));
        } catch (RuntimeException e) {
            LOG.error("[telephone] exception à la phase {}", phase, e);
            echec("exception-" + phase.name().toLowerCase(Locale.ROOT), e.toString());
            finir(mc);
        }
    }

    private static void avancer(Minecraft mc, double s) {
        switch (phase) {
            case TITRE -> {
                if (mc.getOverlay() == null && mc.screen instanceof AccessibilityOnboardingScreen) {
                    mc.tell(() -> mc.setScreen(new TitleScreen()));
                } else if (mc.getOverlay() == null && mc.screen instanceof TitleScreen) {
                    boolean mcef = ModList.get().isLoaded("mcef");
                    if (mcef && !WebAvailability.ready() && s < 240) {
                        return; // MCEF s'initialise à l'écran titre
                    }
                    mc.options.pauseOnLostFocus = false; // en mémoire seulement
                    if (LANGUE != null && !LANGUE.isBlank()) {
                        // Le choix du gestionnaire de langues seulement : options.languageCode n'est pas touché, et
                        // options.txt n'est pas réécrit.
                        mc.getLanguageManager().setSelected(LANGUE.trim());
                        mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
                        journal("langue du client : " + mc.getLanguageManager().getSelected() + " (en mémoire), "
                                + "options.languageCode " + mc.options.languageCode);
                    }
                    try {
                        images = new FilmCapture(mc.gameDirectory.toPath().resolve(DOSSIER), "Lost Island | téléphone");
                    } catch (IOException e) {
                        throw new IllegalStateException(e);
                    }
                    web = WebAvailability.ready() && !PAGE_CASSEE;
                    journal("titre atteint ; mode " + MODE + (SERVEUR == null ? ", monde solo" : ", serveur " + SERVEUR)
                            + " ; mcef chargé " + mcef + ", webdisplays chargé " + ModList.get().isLoaded("webdisplays")
                            + ", disponibilité " + WebAvailability.failure() + ", page "
                            + (PAGE_DEMANDEE.isEmpty() ? "phone/index.html" : PAGE_DEMANDEE) + ", parcours "
                            + (web ? "web" : "repli") + " après " + String.format(Locale.ROOT, "%.1f s", s)
                            + " ; PID " + ProcessHandle.current().pid());
                    // Une passe neuve : les horodatages d'une passe précédente dans le même dossier sont effacés.
                    ecrireFichier("etapes.txt", "", false);
                    ecrireFichier("pid.txt", ProcessHandle.current().pid() + "\n", false);
                    passer(SERVEUR == null ? Phase.ENTREE : Phase.CONNEXION);
                } else if (s > 600) {
                    echec("titre", "titre jamais atteint (écran " + mc.screen + ")");
                    finir(mc);
                }
            }
            case ENTREE -> entrer(mc);
            case CONNEXION -> {
                if (!fait) {
                    fait = true;
                    Screen parent = mc.screen;
                    mc.tell(() -> ConnectScreen.startConnecting(parent, mc, ServerAddress.parseString(SERVEUR),
                            new ServerData("Lost Island (essai du téléphone)", SERVEUR, false), false));
                    journal("connexion à " + SERVEUR);
                    passer(Phase.JOUEUR);
                }
            }
            case JOUEUR -> {
                String hors = horsDuMonde(mc);
                if (hors != null) {
                    echec("connexion", hors);
                    finir(mc);
                } else if (mc.player != null && mc.level != null && mc.screen == null
                        && (SERVEUR != null || mc.getSingleplayerServer() != null)) {
                    mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                    mc.getTutorial().stop();
                    taille(mc, 1280, 720);
                    echelle(mc, 2);
                    switch (MODE) {
                        case "perf" -> composerPerf(mc);
                        case "webdisplays" -> composerWebDisplays(mc);
                        case "reseau" -> composerReseau(mc);
                        case "antenne" -> {
                            if (SERVEUR != null) {
                                composerAntenneServeur(mc);
                            } else {
                                composerAntenne(mc);
                            }
                        }
                        case "signal" -> composerSignal(mc);
                        case "appel" -> composerAppel(mc);
                        case "clavier" -> composerClavier(mc);
                        case "fluidite" -> composerFluidite(mc);
                        case "faceid" -> composerFaceId(mc);
                        case "urgence" -> composerUrgence(mc);
                        case "prise" -> composerPriseMur(mc);
                        case "messages" -> composerMessages(mc);
                        case "messages-photo" -> composerMessagesPhoto(mc);
                        case "photos", "photos-repli" -> composerPhotos(mc);
                        case "facetime", "facetime-repli" -> composerFaceTime(mc, false);
                        case "facetime-perf" -> composerFaceTime(mc, true);
                        case "duo" -> composerDuo(mc);
                        case "duo-echo", "duo-ombre", "duo-store", "duo-abonnement" -> composerDuoDuLot(mc);
                        case "duo-police" -> composerDuoPolice(mc);
                        case "duo-police2" -> composerDuoPolice2(mc);
                        case "duo-serrures" -> composerDuoSerrures(mc);
                        case "duo-cambriolage" -> composerDuoCambriolage(mc);
                        case "duo-enquete" -> composerDuoEnquete(mc);
                        case "duo-soins" -> composerDuoSoins(mc);
                        case "duo-blessures" -> composerDuoBlessures(mc);
                        case "duo-mairie" -> composerDuoMairie(mc);
                        case "duo-bureau" -> composerDuoBureau(mc);
                        case "duo-appli-mairie" -> composerDuoAppliMairie(mc);
                        case "mairie-repli" -> composerMairieRepli(mc);
                        case "duo-reseaux" -> composerDuoReseaux(mc);
                        case "duo-aterre" -> composerDuoATerre(mc);
                        case "duo-hopital" -> composerDuoHopital(mc);
                        case "duo-sejour" -> composerDuoSejour(mc);
                        case "duo-paillasse" -> composerDuoPaillasse(mc);
                        case "duo-agri" -> composerDuoAgri(mc);
                        case "duo-elevage" -> composerDuoElevage(mc);
                        case "duo-cave" -> composerDuoCave(mc);
                        case "duo-serre" -> composerDuoSerre(mc);
                        case "duo-casino" -> composerDuoCasino(mc);
                        case "duo-aterre-cas" -> composerDuoATerreCas(mc);
                        case "duo-aterre-reel" -> composerDuoATerreReel(mc);
                        case "store-repli" -> composerStoreRepli(mc);
                        case "abonnement-repli" -> composerAbonnementRepli(mc);
            case "echo-repli" -> composerEchoRepli(mc);
            case "ombre-repli" -> composerOmbreRepli(mc);
                        case "cagoule", "film-cagoule" -> composerCagoule(mc, "film-cagoule".equals(MODE));
                        case "cagoule-chat" -> composerCagouleChat(mc);
                        case "surnom", "surnom-relance" -> composerSurnom(mc, "surnom-relance".equals(MODE));
                        default -> composer(mc);
                    }
                    if (FILM && filmCagoule == null) {
                        try {
                            filmCagoule = new FilmPrise(mc.gameDirectory.toPath().resolve(DOSSIER).resolve("film"), false);
                        } catch (IOException e) {
                            throw new IllegalStateException(e);
                        }
                    }
                    passer(Phase.ETAPES);
                } else if (s > 180) {
                    echec("monde", "joueur absent après 180 s (écran " + mc.screen + ")");
                    finir(mc);
                }
            }
            case ETAPES -> {
                String hors = horsLigneVoulu ? null : horsDuMonde(mc);
                if (hors != null) {
                    echec("deconnexion", "pendant les étapes : " + hors);
                    finir(mc);
                    return;
                }
                etapes(mc);
            }
            case SORTIE -> {
                if (!fait) {
                    fait = true;
                    mc.tell(() -> {
                        if (mc.screen != null) {
                            mc.setScreen(null);
                        }
                        mc.level.disconnect();
                        mc.clearLevel(new GenericDirtMessageScreen(Component.translatable("menu.savingLevel")));
                        mc.setScreen(new TitleScreen());
                        passer(Phase.RETOUR);
                    });
                }
            }
            case RETOUR -> {
                if (mc.screen instanceof TitleScreen || s > 120) {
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
            LevelSettings reglages = new LevelSettings(MONDE, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                    new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(MONDE, reglages, new WorldOptions(0L, false, false),
                    acces -> acces.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                            .createWorldDimensions());
            passer(Phase.JOUEUR);
        });
    }

    // --- Le parcours -----------------------------------------------------------------------------------------------

    /** Le décor et le téléphone en main, chargé au pourcentage donné. */
    private static void decor(Minecraft mc, int pourcent) {
        pas("decor", () -> {
            if (SERVEUR != null) {
                // Serveur dédié : le joueur d'essai est opérateur (ops.json du serveur, ou op par RCON).
                mc.player.connection.sendCommand("gamemode creative");
                mc.player.connection.sendCommand("difficulty peaceful");
                mc.player.connection.sendCommand("clear @s");
            }
            mc.player.connection.sendCommand("time set noon");
            mc.player.connection.sendCommand("gamerule doDaylightCycle false");
            if (SERVEUR != null) {
                int fe = 72000 * pourcent / 100;
                mc.player.connection.sendCommand("give @s oneforallsurvival:phone{energy:" + fe + "}");
            } else {
                mc.player.connection.sendCommand("give @s oneforallsurvival:phone");
            }
        }, () -> attendu(1.5), 4, null);
        if (SERVEUR == null) {
            pas("telephone-en-main", () -> serveur(mc, (srv, sp) -> {
                int i = caseDe(sp, PhoneRegistry.PHONE.get());
                if (i < 0) {
                    return;
                }
                ItemStack phone = sp.getInventory().removeItemNoUpdate(i);
                PhoneItem.store(phone, PhoneConfig.capacity() * pourcent / 100);
                sp.setItemInHand(InteractionHand.MAIN_HAND, phone);
            }), () -> mc.player.getMainHandItem().is(PhoneRegistry.PHONE.get())
                    && PhoneItem.stored(mc.player.getMainHandItem()) > 0, 5, null);
        } else {
            // Le /give arrive quand il arrive : la case est choisie (vraie molette) dès que le téléphone est là.
            pas("telephone-en-main", () -> {}, () -> {
                for (int i = 0; i < 9; i++) {
                    if (mc.player.getInventory().getItem(i).is(PhoneRegistry.PHONE.get())) {
                        mc.player.getInventory().selected = i;
                        break;
                    }
                }
                return mc.player.getMainHandItem().is(PhoneRegistry.PHONE.get())
                        && PhoneItem.stored(mc.player.getMainHandItem()) > 0;
            }, 8, null);
        }
        pas("case-du-telephone", () -> {
            caseDuTelephone = mc.player.getInventory().selected;
            journal("téléphone dans la case " + caseDuTelephone + " de la barre, "
                    + PhoneItem.stored(mc.player.getMainHandItem()) + " FE");
        }, () -> true, 1, null);
    }

    private static void composer(Minecraft mc) {
        boolean solo = SERVEUR == null;
        decor(mc, 30);

        // Un téléphone neuf fermé au milieu de l'assistant (fond « nuit » choisi, pas de code) reste neuf : la
        // réouverture reprend l'assistant au début, fond par défaut.
        ouvrir(mc, "ouverture-0", Lock.SETUP, "00-bonjour");
        assistantJusquAuFond(mc, "assistant-0", "nuit", false);
        pause("00b-fond-nuit-choisi-puis-ferme");
        echap(mc, "echap-0");

        // Première ouverture : l'assistant en entier, choix du code par clics, confirmation au clavier.
        ouvrir(mc, "ouverture-1", Lock.SETUP, "01-bonjour");
        pas("ouverture-1-neuf", () -> {}, () -> {
            if (!fond("aube") || (web && !cible(mc, "wz-start"))) {
                echec("ouverture-1-neuf", "après fermeture au milieu de l'assistant : " + resume()
                        + (mc.screen instanceof PhoneWebScreen w ? ", mise en page " + w.rects().keySet() : ""));
            }
            return true;
        }, 2, null);
        assistantJusquAuFond(mc, "assistant", FOND_ASSISTANT, true);
        assistantVersLeCode(mc, "assistant", true);
        cliquerCode(mc, "choix", CODE);
        pause("02-confirmez-le-code");
        pas("confirmation-au-clavier", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED), 10, null);
        toutEstPret(mc, "assistant", FOND_ASSISTANT, "02b-tout-est-pret");
        pause("03-accueil");
        pas("reglages", () -> stable(mc, id("app-settings", "settings")), () -> {
            noterMiseEnPage(mc);
            cliquer(mc, id("app-settings", "settings"));
        }, () -> cible(mc, id("wp-nuit", "wallpaper")) && nouvelleMiseEnPage(mc), 10, null);
        pause("04-reglages");
        if (web) {
            clic(mc, "fond-nuit", "wp-nuit", () -> fond("nuit") && attendu(0.3), 10, null);
        } else {
            for (String f : List.of("jungle", "nuit")) { // depuis le fond de l'assistant (lagon)
                clic(mc, "fond-" + f, "wallpaper", () -> fond(f) && attendu(0.3), 10, null);
            }
        }
        clic(mc, "mode-avion", id("row-airplane", "airplane"),
                () -> PhoneClient.last().map(PhoneStatePacket::airplane).orElse(false), 10, null);
        pause("05-reglages-nuit-avion");
        changerLeCode(mc);
        echap(mc, "echap-1");

        // Réouverture : verrouillée, fond nuit.
        ouvrir(mc, "ouverture-2", Lock.LOCKED, "07-verrouille-nuit");
        pas("fond-nuit-verrouille", () -> {}, () -> fond("nuit") && etat(Lock.LOCKED), 2, null);
        pas("batterie-depart", () -> {
            batterieAvant = PhoneClient.last().get().battery();
            journal("batterie à la réouverture : " + batterieAvant + " %");
        }, () -> true, 1, null);
        faux(mc, 1, 4, true, "08-faux-1-1280x720-echelle2");
        if (solo) {
            // L'échelle 4 demande au moins 960 px de haut : la fenêtre grandit d'abord, puis l'échelle passe de 2 à 4.
            pas("fenetre-1920x1040", () -> taille(mc, 1920, 1040), () -> attendu(1.5) && cible(mc, "key-0"), 5, null);
            pause("09-fenetre-1920x1040-echelle2");
            faux(mc, 2, 3, true, "10-faux-2-1920x1040-echelle2");
            pas("echelle-4", () -> echelle(mc, 4), () -> attendu(1.5) && cible(mc, "key-0")
                    && mc.getWindow().getGuiScale() == 4, 5, null);
            pause("11-echelle-4");
            faux(mc, 3, 2, true, "12-faux-3-echelle4");
            pas("echelle-2-1280x720", () -> {
                taille(mc, 1280, 720);
                echelle(mc, 2);
            }, () -> attendu(1.5) && cible(mc, "key-0"), 5, null);
        } else {
            faux(mc, 2, 3, true, null);
            faux(mc, 3, 2, true, null);
        }
        faux(mc, 4, 1, false, "13-faux-4-au-clavier");
        faux(mc, 5, 0, true, null);
        pas("blocage", () -> {}, () -> PhoneClient.last().map(p -> p.lockoutSeconds() > 0).orElse(false)
                && attendu(1.0), 5, "14-blocage");
        pas("blocage-decompte", () -> {}, () -> attendu(3.0), 5, "15-blocage-3s-plus-tard");
        if (solo) {
            pas("batterie-baisse", () -> {}, () -> {
                int b = PhoneClient.last().map(PhoneStatePacket::battery).orElse(batterieAvant);
                if (b < batterieAvant && attendu(1.0)) {
                    batterieApresBaisse = b;
                    return true;
                }
                return false;
            }, 75, "16-batterie-baisse");
            pas("batterie-baisse-releve", () -> journal("batterie : " + batterieAvant + " % puis "
                    + batterieApresBaisse + " % écran allumé"), () -> true, 1, null);
        }
        echap(mc, "echap-2");

        if (solo) {
            prise(mc);
            effacement(mc);
        }
        telephoneHorsMain(mc);
        resetParLEquipe(mc);
        pas("bilan-avis", () -> bilanAvis(mc, web ? 0 : 1), () -> true, 1, "20-chat");
        if (solo && web) {
            repliEnCoursDeRoute(mc);
        }
        // Avec MCEF, le repli en cours de route a donné un seul avis ; sans MCEF ou page cassée, un seul depuis le début.
        pas("bilan-avis-final", () -> bilanAvis(mc, web && !solo ? 0 : 1), () -> true, 1, null);
        bilanDuPont();
    }

    // --- Le réseau (lot T2, tâche 8) ---------------------------------------------------------------------------------

    private static final String MAIRIE = "Mairie";
    private static final String LAGON = "Lagon";
    @Nullable private static volatile BlockPos antenneMairie;
    @Nullable private static volatile BlockPos antenneLagon;
    private static volatile String idLagon = "";
    private static volatile String idMairie = "";
    private static volatile String etatCarte = "";
    private static volatile int fileRemplie = -1;
    private static volatile String reseauNote = "";
    private static volatile boolean antennesEnService;
    private static volatile boolean carteEmise;
    @Nullable private static volatile Vec3 departReseau;

    /**
     * La vue réseau en clair pour le journal, sans le numéro ni le titulaire de la carte d'essai (on ne dit que s'ils
     * sont là) : un numéro n'est jamais écrit dans un journal (revue de la tâche 8, M7).
     */
    private static String resumeReseau(PhoneNetView n) {
        return "sim=" + n.sim() + ", opérateur=" + n.operator() + ", barres=" + n.bars() + ", numéro "
                + (n.number().isEmpty() ? "absent" : "présent") + ", titulaire "
                + (n.holder().isEmpty() ? "absent" : "présent") + ", appli=" + n.founderApp() + ", ouvrable="
                + n.founderAppAvailable() + ", cartes="
                + n.choices().size() + ", opérateurs=" + n.requestable().size();
    }

    /** La vue réseau du dernier état reçu. */
    private static PhoneNetView vueReseau() {
        return PhoneClient.last().map(PhoneStatePacket::net).orElse(PhoneNetView.NONE);
    }

    // --- L'appli « Antenne » (lot T2, tâche 10) ------------------------------------------------------------------------

    private static volatile boolean ligneFaite;
    private static volatile String idDemande = "";
    private static volatile String idCible = "";
    private static volatile int appliDemandes = -1;
    private static volatile String appliCarte = "";
    private static volatile long appliDemain = -1L;
    private static volatile boolean appliPanneau;
    private static volatile long tarifEssaye = -1L;
    @Nullable private static volatile BlockPos antenneSeconde;
    private static volatile boolean secondeEnService;

    /**
     * Mode {@code antenne} : un téléphone configuré, Mairie fondée par le joueur (antenne posée par un vrai clic, contre
     * un bloc d'énergie créative), sa ligne glissée dans le téléphone, une demande de carte et deux cartes de plus ;
     * puis l'appli « Antenne » par un vrai clic, les onglets, une émission, une suspension, un tarif refusé (au-dessus du
     * plafond) puis un tarif accepté tapés au clavier, la mise à jour en direct quand la source de Mairie est coupée,
     * et le retour au téléphone. Dans la page (MCEF) par les boîtes du {@code layout} ; sans MCEF, le panneau Minecraft
     * ouvert par-dessus l'écran de repli, par les centres de ses onglets et boutons.
     */
    private static void composerAntenne(Minecraft mc) {
        if (SERVEUR != null) {
            echec("antenne", "le mode antenne se joue en monde solo (gestes du serveur intégré)");
            return;
        }
        decor(mc, 80);
        ouvrir(mc, "antenne-ouverture-0", Lock.SETUP, null);
        assistantJusquAuFond(mc, "antenne-assistant", "aube", false);
        assistantVersLeCode(mc, "antenne-assistant", false);
        cliquerCode(mc, "antenne-choix", CODE);
        pas("antenne-confirmation-au-clavier", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED), 10, null);
        toutEstPret(mc, "antenne-assistant", "aube", null);
        echap(mc, "antenne-echap-0");
        antennes(mc);
        // Une seconde antenne de Mairie, sa propre source : la première coupée, le téléphone garde ses barres et l'appli
        // montre en direct l'antenne passée hors tension ; la seconde coupée ensuite, le serveur ferme l'appli.
        pas("antenne-seconde-depart", () -> serveur(mc, (srv, sp) -> {
            BlockPos pied = BlockPos.containing(departReseau);
            Block creatif = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("createaddition", "creative_energy"));
            boolean pack = creatif != null && creatif != Blocks.AIR;
            sp.serverLevel().setBlockAndUpdate(pied.north(3), pack ? creatif.defaultBlockState()
                    : Blocks.STONE.defaultBlockState());
            sp.getInventory().setItem(6, new ItemStack(PhoneRegistry.ANTENNA_ITEM.get()));
            antenneSeconde = pied.north(2);
        }), () -> antenneSeconde != null && mc.player.getInventory().getItem(6).is(PhoneRegistry.ANTENNA_ITEM.get()),
                5, null);
        poserAntenne(mc, "antenne-pose-seconde", 6, () -> antenneSeconde);
        pas("antenne-telephone-en-main-2", () -> mc.player.getInventory().selected = caseDuTelephone,
                () -> mc.player.getMainHandItem().is(PhoneRegistry.PHONE.get()) && attendu(0.3), 5, null);
        pas("antenne-seconde-en-service", () -> {}, () -> {
            serveur(mc, (srv, sp) -> secondeEnService = enService(sp.serverLevel(), antenneSeconde)
                    && PhoneOperators.get(srv).byId(idMairie).map(o -> PhoneOperators.get(srv).antennasOf(o.id()).size())
                    .orElse(0) == 2);
            return secondeEnService;
        }, 20, null);
        pas("antenne-ligne", () -> serveur(mc, (srv, sp) -> {
            PhoneOperators registre = PhoneOperators.get(srv);
            Optional<PhoneOperator> mairie = registre.byId(idMairie);
            ItemStack phone = sp.getMainHandItem();
            if (mairie.isEmpty() || !phone.is(PhoneRegistry.PHONE.get())) {
                return;
            }
            if (PhoneSims.issueTo(sp, mairie.get(), sp.getUUID(), sp.getGameProfile().getName(), EconomyClock.now())
                    .isEmpty()) {
                return;
            }
            int ou = -1;
            for (int s = 0; s < sp.getInventory().getContainerSize(); s++) {
                if (sp.getInventory().getItem(s).getItem() instanceof dev.oneforallsurvival.phone.net.SimCardItem) {
                    ou = s;
                }
            }
            if (ou < 0 || PhoneSims.insert(sp, phone, ou) != PhoneSims.Insert.DONE) {
                return;
            }
            dev.oneforallsurvival.phone.net.SimCard cible = registre.issue(idMairie, null, "",
                    net.minecraft.util.RandomSource.create(), EconomyClock.now());
            registre.issue(idMairie, java.util.UUID.randomUUID(), "Jonas Mercier",
                    net.minecraft.util.RandomSource.create(), EconomyClock.now());
            idCible = cible.simId().toString();
            registre.request(idMairie, java.util.UUID.randomUUID(), "Inès Lebrun", EconomyClock.now())
                    .ifPresent(d -> idDemande = d.id().toString());
            ligneFaite = !idDemande.isEmpty();
        }), () -> ligneFaite, 5, null);
        ouvrir(mc, "antenne-ouverture-1", Lock.LOCKED, null);
        pas("antenne-deverrouillage", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED) && cible(mc, "app-antenna") && vueReseau().founderAppAvailable()
                        && attendu(0.6), 15,
                null); // le frein du téléphone (2 tics) : l'appli ne part pas dans le tic du déverrouillage
        clic(mc, "antenne-appli", "app-antenna", () -> appliPrete(mc), 15, null);
        pause("a01-appli-reseau");
        ongletAppli(mc, "antenne-onglet-cartes", "cards", OperatorPanelLayout.Tab.CARDS, "a02-appli-cartes");
        boutonAppli(mc, "antenne-emettre", () -> "op-issue-" + idDemande, OperatorActionPacket.Action.ISSUE,
                () -> idDemande, () -> {
                    lireAppli(mc);
                    return appliDemandes == 0 && attendu(0.8);
                }, "a03-demande-emise");
        boutonAppli(mc, "antenne-suspendre", () -> "op-card-" + idCible, OperatorActionPacket.Action.SUSPEND,
                () -> idCible, () -> {
                    lireAppli(mc);
                    return "SUSPENDED".equals(appliCarte) && attendu(0.8);
                }, "a04-carte-suspendue");
        // Tâche 15 : « Désactiver » ; le premier appui n'envoie rien (« Confirmer ? »), le second dans les 5 s envoie.
        // Dans la page (tâche 16), le premier est un double appui rapide : le second, avant 400 ms, ne confirme pas.
        if (web) {
            doubleAppui(mc);
        } else {
            boutonAppli(mc, "antenne-desactiver-arme", () -> "op-deact-" + idCible,
                    OperatorActionPacket.Action.DEACTIVATE, () -> idCible, () -> {
                        lireAppli(mc);
                        return "SUSPENDED".equals(appliCarte) && attendu(0.6);
                    }, "a04b-desactiver-confirmer");
        }
        boutonAppli(mc, "antenne-desactiver-confirme", () -> "op-deact-" + idCible,
                OperatorActionPacket.Action.DEACTIVATE, () -> idCible, () -> {
                    lireAppli(mc);
                    boolean parti = !web || SORTES_DU_PONT.getOrDefault("opDeactivate", 0) == desactiverAvant + 1;
                    return "DEACTIVATED".equals(appliCarte) && parti && attendu(0.8);
                }, "a04c-carte-desactivee");
        ongletAppli(mc, "antenne-onglet-tarif", "tariff", OperatorPanelLayout.Tab.TARIFF, null);
        saisirTarif(mc, "antenne-tarif-refuse", true, "a05-tarif-refuse");
        saisirTarif(mc, "antenne-tarif", false, "a06-tarif-au-lendemain");
        if (web) {
            montants(mc);
        }
        pas("antenne-retour", () -> {
            if (mc.screen instanceof PhoneWebScreen w && w.antennaSession() >= 0 && w.rects().containsKey("home-bar")) {
                cliquer(mc, "home-bar");
            } else if (mc.screen instanceof OperatorPanelScreen p) {
                p.keyPressed(GLFW.GLFW_KEY_ESCAPE, GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_ESCAPE), 0);
            }
        }, () -> {
            lireAppli(mc);
            boolean telephone = mc.screen instanceof PhoneWebScreen w ? w.antennaSession() < 0
                    : mc.screen instanceof PhoneFallbackScreen;
            return telephone && !appliPanneau && attendu(1.0);
        }, 10, "a07-retour-au-telephone");
        clic(mc, "antenne-appli-2", "app-antenna", () -> appliPrete(mc), 15, null);
        pas("antenne-source-coupee", () -> serveur(mc, (srv, sp) -> couper(sp, antenneMairie)),
                () -> appliPrete(mc) && sourceVue(mc) && attendu(1.0), 30, "a08-source-coupee-en-direct");
        pas("antenne-source-releve", () -> journal("source de la principale coupée : " + resumeAppli(mc)), () -> true, 1,
                null);
        pas("antenne-seconde-coupee", () -> serveur(mc, (srv, sp) -> couper(sp, antenneSeconde)), () -> {
            boolean fermee = mc.screen instanceof PhoneWebScreen w ? w.antennaSession() < 0
                    : mc.screen instanceof PhoneFallbackScreen;
            return (fermee || attendu(25)) && attendu(1.0);
        }, 30, null);
        // La page referme l'appli en 0,42 s et MCEF repeint ensuite : l'image une seconde après la fermeture.
        pause("a09-plus-de-barre");
        pas("antenne-seconde-releve", () -> journal("les deux sources coupées : " + resumeAppli(mc) + ", barres "
                + vueReseau().bars()), () -> true, 1, null);
        // Tâche 15 : l'icône grisée touchée n'ouvre rien ; seul le message « Pas de réseau. » répond.
        if (web) {
            iconeGrisee(mc);
        } else {
            clic(mc, "antenne-icone-grisee", "app-antenna", () -> mc.screen instanceof PhoneFallbackScreen && attendu(1.0), 10,
                    "a10-icone-grisee-message");
        }
        echap(mc, "antenne-echap-fin");
        bilanDuPont();
    }

    // --- Les appels (lot T3, tâche 11a) -------------------------------------------------------------------------------

    /** Le nom du contact, saisi caractère par caractère dans le champ natif de la page (accents compris). */
    private static final String CONTACT = "Zoé Hélène";
    /** Un numéro qu'aucune carte ne porte (les numéros émis sont tirés au hasard). */
    private static final String INCONNU = "0600000000";
    @Nullable private static volatile JoueurDeTest correspondant;
    @Nullable private static volatile java.util.UUID fondateurLagon;
    @Nullable private static volatile java.util.UUID simJoueur;
    private static volatile String numeroJoueur = "";
    private static volatile String numeroCorr = "";
    private static volatile int appelCorr;
    private static final Map<String, String> LU = new java.util.concurrent.ConcurrentHashMap<>();
    private static final List<String> FINS_APPEL = java.util.Collections.synchronizedList(new ArrayList<>());
    @Nullable private static dev.oneforallsurvival.phone.call.CallListener ecouteAppels;
    private static volatile String veille = "";
    private static int chiffres;
    private static long dernierAppuiNs;
    private static int composesAvant;

    private interface Lecture {
        String lire(MinecraftServer srv, ServerPlayer sp);
    }

    /** Une lecture au serveur intégré, rangée sous {@code cle} : la valeur de la lecture précédente de cette clé. */
    private static String lu(Minecraft mc, String cle, Lecture l) {
        serveur(mc, (srv, sp) -> LU.put(cle, l.lire(srv, sp)));
        return LU.getOrDefault(cle, "");
    }

    private static java.util.Optional<dev.oneforallsurvival.phone.call.PhoneCallStatePacket> appel() {
        return PhoneClient.lastCall();
    }

    private static boolean phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase ph) {
        return appel().map(c -> c.phase() == ph).orElse(false);
    }

    private static String cleDuMessage(@Nullable Component c) {
        if (c == null) {
            return "";
        }
        return c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
    }

    /** La consommation des deux antennes (Mairie, Lagon), dernier tic. */
    private static String consommation(ServerLevel level) {
        StringBuilder b = new StringBuilder();
        for (BlockPos pos : new BlockPos[] {antenneMairie, antenneLagon}) {
            if (level.getBlockEntity(pos) instanceof AntennaBlockEntity be && be.antennaId() != null) {
                b.append(PhoneOperators.get(level.getServer()).antenna(be.antennaId())
                        .map(r -> r.last().toString()).orElse("?"));
            } else {
                b.append('?');
            }
            b.append(' ');
        }
        return b.toString().trim();
    }

    @Nullable
    private static ServerPlayer corr() {
        JoueurDeTest j = correspondant;
        return j == null ? null : j.joueur();
    }


    // --- Mode messages (lot T3, tâche 10) --------------------------------------------------------------------------

    /** Les textes des messages d'essai, accentués (la page et le repli doivent les montrer tels quels). */
    private static final String MSG_ARRIVEE_1 = "Salut ! Tu as bien atterri ?";
    private static final String MSG_ARRIVEE_2 = "On se retrouve au phare à midi.";
    private static final String MSG_ENVOYE = "Je suis au ponton, à bientôt !";
    private static final String MSG_EN_DIRECT = "Parfait, j'arrive.";
    private static final String MSG_RATE = "Tu me reçois ? é&'";
    private static final String NOM_MAELLE = "Maëlle";
    /** L'indice, dans le fil, du message non distribué (identifiant {@code mt-resend-<indice>} de la page). */
    private static volatile int indiceNonDistribue = -1;

    /** Le fil du joueur avec le correspondant, lu au serveur : « taille|non lus|sens|état|texte » du dernier message. */
    private static String filDuJoueur(MinecraftServer srv, ServerPlayer sp) {
        java.util.Optional<dev.oneforallsurvival.phone.net.SimCard> ligne = dev.oneforallsurvival.phone.net.PhoneSims
                .line(srv, sp.getMainHandItem());
        if (ligne.isEmpty()) {
            return "?";
        }
        dev.oneforallsurvival.phone.message.PhoneMessages store = dev.oneforallsurvival.phone.message.PhoneMessages
                .get(srv);
        List<dev.oneforallsurvival.phone.message.Message> fil = store.thread(ligne.get().simId(), numeroCorr);
        int nonLus = store.unread(ligne.get().simId(), numeroCorr);
        if (fil.isEmpty()) {
            return "0|" + nonLus + "|-|-|-";
        }
        dev.oneforallsurvival.phone.message.Message dernier = fil.get(fil.size() - 1);
        return fil.size() + "|" + nonLus + "|" + dernier.dir() + "|" + dernier.status() + "|" + dernier.text();
    }

    private static void modeAvionDuJoueur(MinecraftServer srv, ServerPlayer sp, boolean on) {
        ItemStack phone = sp.getMainHandItem();
        PhoneItem.phoneId(phone).ifPresent(phoneId -> {
            dev.oneforallsurvival.phone.PhoneData data = dev.oneforallsurvival.phone.PhoneData.get(srv);
            dev.oneforallsurvival.phone.PhoneData.PhoneRecord r = data.record(phoneId);
            data.put(phoneId, new dev.oneforallsurvival.phone.PhoneData.PhoneRecord(r.owner(), r.ownerName(), r.salt(),
                    r.codeHash(), r.failures(), r.lockedUntil(), r.lockoutLevel(), r.wallpaper(), on));
        });
    }

    /** Le correspondant écrit au joueur (le serveur juge le trajet comme pour tout message). */
    private static void corrEcrit(Minecraft mc, String texte) {
        serveur(mc, (srv, sp) -> {
            ServerPlayer c = corr();
            if (c != null) {
                dev.oneforallsurvival.phone.message.MessageService.send(c, c.getMainHandItem(), false, numeroJoueur,
                        texte);
            }
        });
    }

    /**
     * Mode {@code messages} : page (MCEF) ou repli, monde solo. Téléphone configuré (code {@value #CODE}), correspondant
     * simulé (Maëlle, carnet du joueur). Deux messages reçus écran fermé (pastille de l'icône), la liste, un fil lu, un
     * message écrit au clavier et envoyé par Entrée, « X écrit… », un message reçu en direct, un message non distribué
     * puis renvoyé, la suppression avec confirmation, un nouveau message par numéro. Effets relus au serveur.
     */
    private static void composerMessages(Minecraft mc) {
        if (SERVEUR != null) {
            echec("messages", "le mode messages se joue en monde solo");
            return;
        }
        preparerAppels(mc, "messages");

        // 1. Deux messages arrivent écran fermé : le serveur pousse la liste (pastille de l'icône).
        pas("messages-carnet-et-arrivee", () -> serveur(mc, (srv, sp) -> {
            if (simJoueur != null) {
                dev.oneforallsurvival.phone.call.PhoneDirectory.get(srv).saveContact(simJoueur, numeroCorr,
                        NOM_MAELLE);
            }
            ServerPlayer c = corr();
            if (c != null) {
                dev.oneforallsurvival.phone.message.MessageService.send(c, c.getMainHandItem(), false, numeroJoueur,
                        MSG_ARRIVEE_1);
                dev.oneforallsurvival.phone.message.MessageService.send(c, c.getMainHandItem(), false, numeroJoueur,
                        MSG_ARRIVEE_2);
            }
        }), () -> PhoneClient.lastMessages().map(l -> dev.oneforallsurvival.phone.client.PhoneMessageJson.unread(l))
                .orElse(0) == 2 && lu(mc, "arrivee", TelephoneShots::filDuJoueur).startsWith("2|2|IN"), 10, null);

        // 2. Ouvrir le téléphone, le déverrouiller : l'accueil montre la pastille « 2 ».
        ouvrir(mc, "messages-ouverture-1", Lock.LOCKED, null);
        pas("messages-deverrouillage", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED) && cible(mc, "app-messages") && attendu(0.9), 15, "m01-accueil-pastille");

        // 3. La liste : une conversation au nom du carnet, deux non lus.
        clic(mc, "messages-appli", "app-messages", () -> stable(mc, id("msg-add", "msg-new")) && attendu(1.0), 10,
                "m02-liste");
        pas("messages-liste-relue", () -> releveDemande = false, () -> {
            if (!web) {
                boolean ligne = mc.screen instanceof PhoneFallbackScreen r
                        && r.widgets().containsKey("msg-chat-" + numeroCorr);
                journal("liste du repli : conversation " + (ligne ? "présente" : "absente"));
                if (!ligne) {
                    echec("messages-liste-relue", "conversation absente du repli");
                }
                return true;
            }
            JsonObject r = demander(mc, "{lignes:document.querySelectorAll('.msg-row').length,nom:"
                    + "((document.querySelector('#msg-chat-0 .tel-name')||{}).textContent||''),sous:"
                    + "((document.querySelector('#msg-chat-0 .tel-sub')||{}).textContent||''),compte:"
                    + "((document.querySelector('#msg-chat-0 .msg-count')||{}).textContent||''),pastille:"
                    + "((document.getElementById('msg-badge')||{}).textContent||'')}");
            if (r == null) {
                return false;
            }
            journal("liste de la page : " + r.get("lignes") + " ligne(s), nom « " + r.get("nom").getAsString()
                    + " », aperçu « " + r.get("sous").getAsString() + " », non lus « " + r.get("compte").getAsString()
                    + " », pastille « " + r.get("pastille").getAsString() + " »");
            if (r.get("lignes").getAsInt() != 1 || !NOM_MAELLE.equals(r.get("nom").getAsString())
                    || !r.get("sous").getAsString().contains("midi") || !"2".equals(r.get("compte").getAsString())
                    || !"2".equals(r.get("pastille").getAsString())) {
                echec("messages-liste-relue", "liste de la page inattendue : " + r);
            }
            return true;
        }, 5, null);

        // 4. Le fil : ouvrir marque lu au serveur.
        pas("messages-fil", () -> stable(mc, id("msg-chat-0", "msg-chat-" + numeroCorr)),
                () -> cliquer(mc, id("msg-chat-0", "msg-chat-" + numeroCorr)),
                () -> stable(mc, id("mt-input", "msg-input")) && lu(mc, "ouvert", TelephoneShots::filDuJoueur)
                        .startsWith("2|0|IN") && attendu(1.2), 10, "m03-fil");

        // 5. Écrire au clavier (lettres, accents, ponctuation) et envoyer par Entrée.
        clic(mc, "messages-champ", id("mt-input", "msg-input"), () -> attendu(0.4), 5, null);
        pas("messages-saisie", () -> ecrire(mc, MSG_ENVOYE), () -> attendu(0.6), 5, "m04a-saisie");
        pas("messages-entree", () -> toucheReelle(mc, GLFW.GLFW_KEY_ENTER, (char) 0), () -> {
            String f = lu(mc, "envoye", TelephoneShots::filDuJoueur);
            return f.startsWith("3|0|OUT|SENT|") && f.endsWith("|" + MSG_ENVOYE) && attendu(1.2);
        }, 10, "m04-fil-envoye");

        // 6. « Maëlle écrit… » puis son message en direct (le fil est ouvert : il est lu aussitôt).
        pas("messages-ecrit", () -> {
            releveDemande = false;
            serveur(mc, (srv, sp) -> {
                ServerPlayer c = corr();
                if (c != null) {
                    dev.oneforallsurvival.phone.message.MessageService.typing(c, c.getMainHandItem(), false,
                            numeroJoueur);
                }
            });
        }, () -> {
            if (!attendu(0.5)) {
                return false;
            }
            if (!web) {
                return true;
            }
            JsonObject r = demander(mc, "{ecrit:document.getElementById('mt-typing').classList.contains('show')}");
            if (r == null) {
                return false;
            }
            if (!r.get("ecrit").getAsBoolean()) {
                echec("messages-ecrit", "l'indicateur « écrit… » n'est pas affiché");
            }
            return true;
        }, 6, "m05-ecrit");
        pas("messages-en-direct", () -> {
            releveDemande = false;
            corrEcrit(mc, MSG_EN_DIRECT);
        }, () -> {
            String f = lu(mc, "direct", TelephoneShots::filDuJoueur);
            if (!(f.startsWith("4|0|IN|SENT|") && attendu(1.5))) {
                return false;
            }
            if (!web) {
                return true;
            }
            JsonObject r = demander(mc, "{bulles:document.querySelectorAll('.bubble').length}");
            if (r == null) {
                return false;
            }
            if (r.get("bulles").getAsInt() != 4) {
                echec("messages-en-direct", "la page montre " + r.get("bulles") + " bulle(s), 4 attendues");
            }
            return true;
        }, 10, "m06-reception-en-direct");

        // 7. Sans trajet (mode avion) : « Non distribué », puis Renvoyer.
        pas("messages-avion", () -> serveur(mc, (srv, sp) -> modeAvionDuJoueur(srv, sp, true)), () -> attendu(0.4), 3,
                null);
        clic(mc, "messages-champ-2", id("mt-input", "msg-input"), () -> attendu(0.4), 5, null);
        pas("messages-saisie-2", () -> ecrire(mc, MSG_RATE), () -> attendu(0.4), 5, null);
        pas("messages-non-distribue", () -> toucheReelle(mc, GLFW.GLFW_KEY_ENTER, (char) 0), () -> {
            String f = lu(mc, "rate", TelephoneShots::filDuJoueur);
            if (f.startsWith("5|0|OUT|UNDELIVERED|")) {
                indiceNonDistribue = 4;
                return attendu(1.5);
            }
            return false;
        }, 10, "m07-non-distribue");
        pas("messages-renvoyer", () -> {
            serveur(mc, (srv, sp) -> modeAvionDuJoueur(srv, sp, false));
        }, () -> attendu(0.4), 3, null);
        pas("messages-renvoi", () -> stable(mc, id("mt-resend-" + indiceNonDistribue, "msg-resend")),
                () -> cliquer(mc, id("mt-resend-" + indiceNonDistribue, "msg-resend")), () -> {
                    String f = lu(mc, "renvoye", TelephoneShots::filDuJoueur);
                    return f.startsWith("5|0|OUT|SENT|") && f.endsWith("|" + MSG_RATE) && attendu(1.5);
                }, 10, "m08-renvoye");

        // 8. Supprimer : confirmation, puis la conversation disparaît.
        pas("messages-supprimer", () -> stable(mc, id("mt-delete", "msg-delete")),
                () -> cliquer(mc, id("mt-delete", "msg-delete")),
                () -> stable(mc, id("alert-1", "msg-delete")) && attendu(1.0), 10, "m09-confirmer-la-suppression");
        pas("messages-supprimer-confirme", () -> stable(mc, id("alert-1", "msg-delete")),
                () -> cliquer(mc, id("alert-1", "msg-delete")),
                () -> lu(mc, "supprime", TelephoneShots::filDuJoueur).startsWith("0|0|") && attendu(1.0), 10, null);

        // 9. Nouveau message par numéro : la feuille, le numéro saisi, le fil ouvert.
        pas("messages-nouveau", () -> {
            if (web) {
                // Le fil supprimé est refermé par la page : la liste est vide, « + » ouvre la feuille.
                return stable(mc, "msg-add");
            }
            return stable(mc, "msg-new");
        }, () -> cliquer(mc, id("msg-add", "msg-new")), () -> stable(mc, id("nform-number", "msg-number"))
                && attendu(1.0), 10, null);
        clic(mc, "messages-nouveau-champ", id("nform-number", "msg-number"), () -> attendu(0.4), 5, null);
        pas("messages-nouveau-numero", () -> taper(mc, numeroCorr), () -> attendu(0.8), 5, "m10-nouveau-message");
        pas("messages-nouveau-ecrire", () -> stable(mc, id("nform-ok", "msg-write")),
                () -> cliquer(mc, id("nform-ok", "msg-write")),
                () -> stable(mc, id("mt-input", "msg-input")) && attendu(1.0), 10, null);
        echap(mc, "messages-echap");
        pas("messages-correspondant-sort", () -> serveur(mc, (srv, sp) -> {
            if (ecouteAppels != null) {
                dev.oneforallsurvival.phone.call.CallService.removeListener(ecouteAppels);
            }
            JoueurDeTest j = correspondant;
            if (j != null && j.connecte()) {
                j.quitter();
            }
            correspondant = null;
        }), () -> correspondant == null, 5, null);
        bilanDuPont();
    }

    // --- Mode « photos » (lot T4, tâches 5 et 6) ---------------------------------------------------------------------

    /** Les photos du joueur au serveur, de la plus récente à la plus ancienne (relevées après chaque prise). */
    private static final List<java.util.UUID> PHOTOS_DU_JOUEUR = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static int photosAvant;
    private static int photosTaillesAvant;
    private static long photosTaillesDernier;
    private static final int[][] TAILLES = {{640, 360}, {1280, 720}, {1920, 1080}, {2560, 1080}};
    private static final List<java.util.UUID> TAILLES_IDS = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Un clic du jeu sur une liaison (comme la souris : le jeu le traite au prochain tic, évènement de Forge compris). */
    private static void clicDeLiaison(net.minecraft.client.KeyMapping liaison) {
        net.minecraft.client.KeyMapping.click(liaison.getKey());
    }

    /** Les photos de la galerie du téléphone en main, la plus récente d'abord (lecture au serveur, rendue au tour suivant). */
    private static int compterPhotos(Minecraft mc) {
        lu(mc, "photos", (srv, sp) -> {
            var phone = dev.oneforallsurvival.phone.PhoneItem.phoneId(sp.getMainHandItem());
            List<java.util.UUID> ids = new ArrayList<>();
            if (phone.isPresent()) {
                for (var ref : dev.oneforallsurvival.phone.photo.PhoneGallery.get(srv).photos(phone.get())) {
                    ids.add(ref.id());
                }
            }
            PHOTOS_DU_JOUEUR.clear();
            PHOTOS_DU_JOUEUR.addAll(ids);
            return String.valueOf(ids.size());
        });
        return PHOTOS_DU_JOUEUR.size();
    }

    /** Une prise au serveur : taille, dimensions lues dans l'en-tête, JPEG valide pour le serveur, copie pour regarder. */
    private static void verifierLaPrise(Minecraft mc, String nom, int rang, boolean selfie) {
        pas(nom, () -> serveur(mc, (srv, sp) -> {
            var moteur = dev.oneforallsurvival.phone.photo.PhotoStore.engine(srv);
            var entrees = new ArrayList<>(moteur.index().by(sp.getUUID()));
            entrees.removeIf(e -> e.removed() != null);
            entrees.sort(Comparator.comparingLong(dev.oneforallsurvival.phone.photo.PhotoIndex.Entry::atMillis));
            if (entrees.size() <= rang) {
                LU.put(nom, "absente");
                return;
            }
            var e = entrees.get(rang);
            try {
                Path fichier = moteur.files().directory().resolve(e.id() + ".jpg");
                byte[] octets = Files.readAllBytes(fichier);
                var verdict = dev.oneforallsurvival.phone.photo.PhotoRules.check(octets, PhoneConfig.photoMaxBytes(),
                        PhoneConfig.photoMaxWidth(), PhoneConfig.photoMaxHeight());
                java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(octets));
                Files.write(mc.gameDirectory.toPath().resolve(DOSSIER).resolve(nom + ".jpg"), octets);
                LU.put(nom, verdict + "|" + img.getWidth() + "x" + img.getHeight() + "|" + octets.length + "|"
                        + e.selfie());
            } catch (IOException | RuntimeException ex) {
                LU.put(nom, "erreur " + ex);
            }
        }), () -> {
            String v = LU.getOrDefault(nom, "");
            if (v.isEmpty()) {
                return false;
            }
            journal("prise « " + nom + " » au serveur : " + v + " (verdict | dimensions | octets | selfie)");
            // Tâche 12 : la photo a la taille de la fenêtre de jeu (sous les plafonds réglables), sans recadrage.
            var taille = dev.oneforallsurvival.phone.client.camera.PhotoFrame.fit(mc.getWindow().getWidth(),
                    mc.getWindow().getHeight(), PhoneConfig.photoMaxWidth(), PhoneConfig.photoMaxHeight());
            if (!v.equals("OK|" + taille.width() + "x" + taille.height() + "|" + v.split("\\|")[2] + "|" + selfie)
                    || Integer.parseInt(v.split("\\|")[2]) > PhoneConfig.photoMaxBytes()) {
                echec(nom, "prise inattendue : " + v);
            }
            return true;
        }, 6, null);
    }

    /**
     * La taille que la page reçoit d'une photo {@code l} x {@code h} : l'original s'il tient dans 1280 pixels, sinon une copie
     * réduite aux mêmes proportions (voir {@code PageImage}, qui évite à Chromium de décoder un bitmap de 4K).
     */
    private static String tailleCotePage(int l, int h) {
        if (Math.max(l, h) <= dev.oneforallsurvival.phone.client.PageImage.MAX_SIDE) {
            return l + "x" + h;
        }
        var t = dev.oneforallsurvival.phone.client.camera.PhotoFrame.fit(l, h, dev.oneforallsurvival.phone.client.PageImage.MAX_SIDE,
                dev.oneforallsurvival.phone.client.PageImage.MAX_SIDE);
        return t.width() + "x" + t.height();
    }

    /** « LxH » répété {@code n} fois, séparé par des virgules : la taille attendue des photos prises (fenêtre sous les plafonds). */
    private static String tailleDesPrises(Minecraft mc, int n) {
        var t = dev.oneforallsurvival.phone.client.camera.PhotoFrame.fit(mc.getWindow().getWidth(),
                mc.getWindow().getHeight(), PhoneConfig.photoMaxWidth(), PhoneConfig.photoMaxHeight());
        return String.join(",", java.util.Collections.nCopies(n, t.width() + "x" + t.height()));
    }

    /** Une photo prise par le vrai chemin : clic d'attaque, évènement annulé, capture, envoi, issue du serveur. */
    private static void prendreUnePhoto(Minecraft mc, String nom, boolean selfieAttendu, int attendues,
            @Nullable String imageApres) {
        pas(nom, () -> {
            photosAvant = CameraClient.shots();
            if (CameraClient.selfie() != selfieAttendu) {
                echec(nom, "mode du viseur : selfie=" + CameraClient.selfie() + ", attendu " + selfieAttendu);
            }
            clicDeLiaison(mc.options.keyAttack);
        }, () -> CameraClient.shots() == photosAvant + 1 && compterPhotos(mc) >= attendues
                && PhotoClient.lastOutcome() != null && !CameraClient.busy() && attendu(1.4), 15, imageApres);
    }

    private static void composerPhotos(Minecraft mc) {
        if (SERVEUR != null) {
            echec("photos", "le mode photos se joue en monde solo");
            return;
        }
        decor(mc, 90);
        ouvrir(mc, "photos-ouverture-0", Lock.SETUP, null);
        assistantJusquAuFond(mc, "photos-assistant", "aube", false);
        assistantVersLeCode(mc, "photos-assistant", false);
        cliquerCode(mc, "photos-choix", CODE);
        pas("photos-confirmation-au-clavier", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED), 10, null);
        toutEstPret(mc, "photos-assistant", "aube", null);
        echap(mc, "photos-echap-0");

        // Le décor : un mur de blocs variés au nord, deux colonnes, le joueur tourné vers lui.
        pas("photos-decor", () -> serveur(mc, (srv, sp) -> {
            ServerLevel monde = sp.serverLevel();
            BlockPos o = sp.blockPosition();
            Block[] blocs = {Blocks.RED_WOOL, Blocks.OAK_PLANKS, Blocks.LIME_WOOL, Blocks.STONE_BRICKS,
                    Blocks.LAPIS_BLOCK, Blocks.GOLD_BLOCK, Blocks.BIRCH_LOG, Blocks.ORANGE_WOOL, Blocks.PURPUR_BLOCK,
                    Blocks.CYAN_TERRACOTTA, Blocks.BOOKSHELF, Blocks.MOSSY_COBBLESTONE};
            for (int dx = -7; dx <= 7; dx++) {
                for (int dy = 0; dy <= 5; dy++) {
                    int h = (dx * 73856093) ^ (dy * 19349663) ^ (dx * dy * 83492791);
                    monde.setBlockAndUpdate(o.offset(dx, dy, -8), blocs[Math.floorMod(h >> 3, blocs.length)]
                            .defaultBlockState());
                }
            }
            for (int dy = 0; dy < 3; dy++) {
                monde.setBlockAndUpdate(o.offset(3, dy, -4), Blocks.DIAMOND_BLOCK.defaultBlockState());
                monde.setBlockAndUpdate(o.offset(-3, dy, -4), Blocks.EMERALD_BLOCK.defaultBlockState());
            }
            sp.teleportTo(monde, o.getX() + 0.5, o.getY(), o.getZ() + 0.5, 180f, 6f);
        }), () -> Math.abs(net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot() - 180f)) < 1f
                && mc.levelRenderer.hasRenderedAllChunks() && attendu(3.0), 40, null);

        // Le téléphone s'ouvre (verrouillé), se déverrouille, puis l'appli « Appareil photo » par un vrai clic.
        ouvrir(mc, "photos-ouverture-1", Lock.LOCKED, null);
        pas("photos-deverrouillage", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED) && cible(mc, "app-camera") && attendu(0.9), 15, "ph00-accueil");
        pas("photos-appareil", () -> stable(mc, "app-camera"), () -> cliquer(mc, "app-camera"),
                () -> mc.screen == null && CameraClient.active() && attendu(1.0), 10, "ph01-viseur");
        pas("photos-viseur-session", () -> {}, () -> {
            String s = lu(mc, "viseur", (srv, sp) -> dev.oneforallsurvival.phone.PhoneService.session(sp.getUUID())
                    .map(x -> x.cameraOpen() ? "ouvert" : "ferme").orElse("aucune"));
            boolean libre = !mc.mouseHandler.isMouseGrabbed()
                    && GLFW.glfwGetInputMode(mc.getWindow().getWindow(), GLFW.GLFW_CURSOR) == GLFW.GLFW_CURSOR_NORMAL;
            if (!"ouvert".equals(s) && !s.isEmpty()) {
                echec("photos-viseur-session", "session du serveur : " + s);
            }
            if (!libre) {
                echec("photos-souris", "la souris est capturée pendant le viseur");
            }
            journal("viseur ouvert : session du serveur « " + s + " », souris libre " + libre + ", caméra "
                    + mc.options.getCameraType() + ", main cachée, interface cachée");
            return !s.isEmpty();
        }, 5, null);

        // Photo 1 : clic d'attaque (le bloc visé n'est pas cassé), le viseur capture, envoie, le serveur range.
        prendreUnePhoto(mc, "photos-prise-1", false, 1, "ph02-photo-enregistree");
        verifierLaPrise(mc, "photo-1", 0, false);
        pas("photos-bloc-intact", () -> {}, () -> {
            boolean intact = !mc.level.getBlockState(mc.player.blockPosition().offset(0, 0, -8)).isAir();
            if (!intact) {
                echec("photos-bloc-intact", "le clic du déclencheur a cassé un bloc");
            }
            return true;
        }, 3, null);

        // Selfie : clic droit bascule, la caméra passe devant, la prise part.
        pas("photos-bascule-selfie", () -> clicDeLiaison(mc.options.keyUse),
                () -> CameraClient.selfie() && mc.options.getCameraType() == net.minecraft.client.CameraType.THIRD_PERSON_FRONT
                        && attendu(1.2), 6, "ph03-viseur-selfie");
        prendreUnePhoto(mc, "photos-prise-2", true, 2, "ph04-selfie-enregistre");
        verifierLaPrise(mc, "photo-2-selfie", 1, true);

        // Retour en photo (clic droit), troisième prise, puis Échap : retour au téléphone.
        pas("photos-bascule-photo", () -> clicDeLiaison(mc.options.keyUse),
                () -> !CameraClient.selfie() && mc.options.getCameraType() == net.minecraft.client.CameraType.FIRST_PERSON
                        && attendu(1.0), 6, null);
        prendreUnePhoto(mc, "photos-prise-3", false, 3, null);
        verifierLaPrise(mc, "photo-3", 2, false);
        pas("photos-echap-viseur", () -> mc.pauseGame(false),
                () -> !CameraClient.active() && (web ? mc.screen instanceof PhoneWebScreen
                        : mc.screen instanceof PhoneFallbackScreen) && mc.options.getCameraType()
                                == net.minecraft.client.CameraType.FIRST_PERSON && attendu(1.5), 10, null);
        pas("photos-viseur-ferme", () -> {}, () -> {
            String s = lu(mc, "viseur2", (srv, sp) -> dev.oneforallsurvival.phone.PhoneService.session(sp.getUUID())
                    .map(x -> x.cameraOpen() ? "ouvert" : "ferme").orElse("aucune"));
            if (!s.isEmpty() && !"ferme".equals(s)) {
                echec("photos-viseur-ferme", "session du serveur après Échap : " + s);
            }
            journal("après Échap : écran " + mc.screen.getClass().getSimpleName() + ", session du serveur « " + s + " »");
            return !s.isEmpty();
        }, 5, null);

        // L'appli Photos : la galerie (trois photos), la visionneuse, la suppression confirmée.
        pas("photos-appli", () -> stable(mc, "app-photos"), () -> cliquer(mc, "app-photos"), () -> {
            if (web) {
                JsonObject r = demander(mc, "{cellules:document.querySelectorAll('.ph-cell img[src]').length,total:"
                        + "document.querySelectorAll('.ph-cell').length}");
                boolean pret = r != null && r.get("total").getAsInt() == 3 && r.get("cellules").getAsInt() == 3;
                if (r != null && !pret) {
                    releveDemande = false; // la page change : relire une fois la réponse reçue
                }
                return pret && attendu(1.5);
            }
            return cible(mc, "photo-next") && PhotoClient.gallery().size() == 3 && PhotoClient.image(
                    PhotoClient.gallery().get(0).id()) != null && attendu(1.5);
        }, 15, "ph05-galerie");
        if (web) {
            pas("photos-grille-relue", () -> releveDemande = false, () -> {
                JsonObject r = demander(mc, "{selfies:document.querySelectorAll('.ph-tag').length,compte:"
                        + texteDe("ph-count") + ",tailles:Array.prototype.map.call(document.querySelectorAll('.ph-cell img'),"
                        + "function(i){return i.naturalWidth+'x'+i.naturalHeight;}).join(',')}");
                if (r == null) {
                    return false;
                }
                journal("galerie de la page : " + r);
                if (r.get("selfies").getAsInt() != 1 || !"3 photos".equals(r.get("compte").getAsString())
                        || !r.get("tailles").getAsString().equals(tailleDesPrises(mc, 3))) {
                    echec("photos-grille-relue", "galerie inattendue : " + r);
                }
                return true;
            }, 5, null);
            pas("photos-vignette", () -> stable(mc, "ph-cell-0"), () -> cliquer(mc, "ph-cell-0"),
                    () -> cible(mc, "pv-delete") && attendu(1.5), 10, "ph06-visionneuse");
            pas("photos-visionneuse-relue", () -> releveDemande = false, () -> {
                JsonObject r = demander(mc, "{src:document.getElementById('pv-img').getAttribute('src')?1:0,nw:"
                        + "document.getElementById('pv-img').naturalWidth,titre:" + texteDe("pv-title") + "}");
                if (r == null) {
                    return false;
                }
                journal("visionneuse de la page : " + r);
                if (r.get("src").getAsInt() != 1 || r.get("nw").getAsInt() != Integer.parseInt(tailleDesPrises(mc, 1).split("x")[0])) {
                    echec("photos-visionneuse-relue", "image absente de la visionneuse : " + r);
                }
                return true;
            }, 5, null);
            pas("photos-supprimer", () -> stable(mc, "pv-delete"), () -> cliquer(mc, "pv-delete"),
                    () -> stable(mc, "alert-1") && attendu(1.0), 10, "ph07-confirmer-la-suppression");
            pas("photos-supprimer-confirme", () -> stable(mc, "alert-1"), () -> cliquer(mc, "alert-1"),
                    () -> compterPhotos(mc) == 2 && PhotoClient.gallery().size() == 2 && cible(mc, "ph-cell-1")
                            && attendu(1.5), 10, "ph08-apres-suppression");
            // Le membre de l'équipe retire une photo pendant qu'on la regarde.
            pas("photos-vignette-2", () -> stable(mc, "ph-cell-1"), () -> cliquer(mc, "ph-cell-1"),
                    () -> cible(mc, "pv-back") && attendu(1.2), 10, null);
            pas("photos-retrait-equipe", () -> {
                releveDemande = false;
                compterPhotos(mc);
                // La plus ancienne (celle qu'on regarde) : la commande de l'équipe, comme un vrai membre.
                mc.player.connection.sendCommand("phone photos retirer " + PHOTOS_DU_JOUEUR.get(1));
            }, () -> {
                JsonObject r = demander(mc, "{note:" + texteDe("pv-note") + ",suppr:document.getElementById('pv-delete')"
                        + ".classList.contains('gone')?1:0}");
                if (r == null) {
                    return false;
                }
                boolean ok = "Photo retirée par l'équipe".equals(r.get("note").getAsString());
                if (!ok) {
                    releveDemande = false;
                }
                return ok && attendu(1.5);
            }, 12, "ph09-retiree-par-l-equipe");
            pas("photos-retour-grille", () -> stable(mc, "pv-back"), () -> cliquer(mc, "pv-back"),
                    () -> cible(mc, "ph-cell-0") && !cible(mc, "ph-cell-1") && attendu(1.2), 10, "ph10-grille-apres-retrait");
        } else {
            pas("photos-repli-suivante", () -> stable(mc, "photo-next"), () -> cliquer(mc, "photo-next"),
                    () -> attendu(1.2) && PhotoClient.image(PhotoClient.gallery().get(1).id()) != null, 10,
                    "ph06-repli-photo-2");
            pas("photos-repli-supprimer", () -> stable(mc, "photo-delete"), () -> cliquer(mc, "photo-delete"),
                    () -> attendu(0.8), 6, "ph07-repli-confirmer");
            pas("photos-repli-supprimer-confirme", () -> stable(mc, "photo-delete"), () -> cliquer(mc, "photo-delete"),
                    () -> compterPhotos(mc) == 2 && PhotoClient.gallery().size() == 2 && attendu(1.5), 10,
                    "ph08-repli-apres-suppression");
            pas("photos-repli-retrait-equipe", () -> {
                compterPhotos(mc);
                mc.player.connection.sendCommand("phone photos retirer " + PHOTOS_DU_JOUEUR.get(1));
            }, () -> PhotoClient.removed(PHOTOS_DU_JOUEUR.get(1)) && attendu(1.5), 12, "ph09-repli-retiree");
        }

        // La visionneuse de l'équipe : /phone photos voir <id> d'une photo qui reste.
        echap(mc, "photos-echap-fin");
        pas("photos-voir-par-l-equipe", () -> {
            compterPhotos(mc);
            if (PHOTOS_DU_JOUEUR.isEmpty()) {
                echec("photos-voir-par-l-equipe", "plus aucune photo à voir");
                return;
            }
            mc.player.connection.sendCommand("phone photos voir " + PHOTOS_DU_JOUEUR.get(0));
        }, () -> mc.screen instanceof dev.oneforallsurvival.phone.photo.client.PhotoViewerScreen v && v.shows()
                && attendu(1.5), 12, "ph11-visionneuse-equipe");
        pas("photos-voir-fermer", () -> mc.screen.onClose(), () -> mc.screen == null, 4, null);

        // Tâche 12 : l'affichage à quatre tailles de photo (640 x 360, 1280 x 720, 1920 x 1080, 2560 x 1080 ultra-large),
        // déposées dans la galerie ; relues dans le viseur de l'équipe, puis dans la page ou le repli.
        // Une photo à la fois, une par seconde et demie : la limite de six photos par minute du serveur compte aussi les
        // photos prises plus haut ; un dépôt refusé (null) est simplement redemandé jusqu'à ce que la minute glisse.
        pas("photos-tailles-depot", () -> {
            photosTaillesAvant = compterPhotos(mc);
            TAILLES_IDS.clear();
            photosTaillesDernier = 0L;
        }, () -> {
            long maintenant = System.nanoTime();
            if (TAILLES_IDS.size() < TAILLES.length && maintenant - photosTaillesDernier > 1_500_000_000L) {
                photosTaillesDernier = maintenant;
                final int[] t = TAILLES[TAILLES_IDS.size()];
                serveur(mc, (srv, sp) -> {
                    java.util.UUID id = deposerDesOctets(sp, PhotoStockageGameTests.imageDeTaille(t[0], t[1], t[0]));
                    if (id != null) {
                        TAILLES_IDS.add(id);
                    }
                });
            }
            return TAILLES_IDS.size() == TAILLES.length && compterPhotos(mc) >= photosTaillesAvant + TAILLES.length;
        }, 80, null);
        for (int i = 0; i < TAILLES.length; i++) {
            final int rang = i;
            String nom = TAILLES[i][0] + "x" + TAILLES[i][1];
            pas("photos-tailles-equipe-" + nom, () -> mc.player.connection.sendCommand("phone photos voir "
                    + TAILLES_IDS.get(rang)),
                    () -> mc.screen instanceof dev.oneforallsurvival.phone.photo.client.PhotoViewerScreen v && v.shows()
                            && attendu(1.5), 12, "ph12-equipe-" + nom);
            pas("photos-tailles-equipe-fermer-" + nom, () -> mc.screen.onClose(), () -> mc.screen == null, 4, null);
        }
        ouvrir(mc, "photos-tailles-ouverture", Lock.LOCKED, null);
        pas("photos-tailles-deverrouillage", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED) && cible(mc, "app-photos") && attendu(0.9), 15, null);
        pas("photos-tailles-appli", () -> stable(mc, "app-photos"), () -> {
            releveDemande = false;
            cliquer(mc, "app-photos");
        }, () -> {
            if (web) {
                JsonObject r = demander(mc, "{cellules:document.querySelectorAll('.ph-cell img[src]').length,total:"
                        + "document.querySelectorAll('.ph-cell').length}");
                boolean pret = r != null && r.get("total").getAsInt() >= 4
                        && r.get("cellules").getAsInt() == r.get("total").getAsInt();
                if (r != null && !pret) {
                    releveDemande = false;
                }
                return pret && attendu(1.5);
            }
            return cible(mc, "photo-next") && PhotoClient.gallery().size() >= 4
                    && PhotoClient.image(PhotoClient.gallery().get(0).id()) != null && attendu(1.5);
        }, 15, "ph13-tailles-galerie");
        if (web) {
            pas("photos-tailles-relues", () -> releveDemande = false, () -> {
                JsonObject r = demander(mc, "{tailles:Array.prototype.map.call(document.querySelectorAll('.ph-cell img'),"
                        + "function(i){return i.naturalWidth+'x'+i.naturalHeight;}).join(',')}");
                if (r == null) {
                    return false;
                }
                journal("tailles de la galerie de la page : " + r);
                String t = r.get("tailles").getAsString();
                if (!t.startsWith(tailleCotePage(2560, 1080) + "," + tailleCotePage(1920, 1080) + "," + tailleCotePage(1280, 720) + ","
                        + tailleCotePage(640, 360))) {
                    echec("photos-tailles-relues", "tailles inattendues : " + t);
                }
                return true;
            }, 5, null);
            for (int i = 0; i < 4; i++) {
                final int rang = i;
                String nom = TAILLES[TAILLES.length - 1 - i][0] + "x" + TAILLES[TAILLES.length - 1 - i][1];
                pas("photos-tailles-vignette-" + nom, () -> stable(mc, "ph-cell-" + rang),
                        () -> cliquer(mc, "ph-cell-" + rang), () -> cible(mc, "pv-delete") && attendu(1.5),
                        10, "ph14-visionneuse-" + nom);
                pas("photos-tailles-visionneuse-relue-" + nom, () -> releveDemande = false, () -> {
                    JsonObject r = demander(mc, "{nw:document.getElementById('pv-img').naturalWidth,nh:"
                            + "document.getElementById('pv-img').naturalHeight,boite:(function(){var i=document."
                            + "getElementById('pv-img').getBoundingClientRect(),s=document.querySelector('.pv-stage')."
                            + "getBoundingClientRect();return i.left>=s.left-1&&i.right<=s.right+1&&i.top>=s.top-1&&"
                            + "i.bottom<=s.bottom+1;})()}");
                    if (r == null) {
                        return false;
                    }
                    journal("visionneuse " + nom + " : " + r);
                    String voulue = tailleCotePage(Integer.parseInt(nom.split("x")[0]), Integer.parseInt(nom.split("x")[1]));
                    if (!voulue.equals(r.get("nw").getAsInt() + "x" + r.get("nh").getAsInt()) || !r.get("boite").getAsBoolean()) {
                        echec("photos-tailles-visionneuse-relue-" + nom, "image hors du cadre ou autre taille : " + r);
                    }
                    return true;
                }, 5, null);
                pas("photos-tailles-retour-" + nom, () -> stable(mc, "pv-back"), () -> cliquer(mc, "pv-back"),
                        () -> cible(mc, "ph-cell-0") && attendu(1.2), 10, null);
            }
        } else {
            for (int i = 0; i < 4; i++) {
                String nom = TAILLES[TAILLES.length - 1 - i][0] + "x" + TAILLES[TAILLES.length - 1 - i][1];
                if (i > 0) {
                    pas("photos-tailles-repli-suivante-" + nom, () -> stable(mc, "photo-next"),
                            () -> cliquer(mc, "photo-next"), () -> attendu(1.2), 6, "ph14-repli-" + nom);
                } else {
                    pas("photos-tailles-repli-" + nom, () -> {}, () -> attendu(0.5), 4, "ph14-repli-" + nom);
                }
            }
        }
        echap(mc, "photos-tailles-echap");
        pas("photos-souris-fin", () -> {}, () -> {
            boolean libre = !mc.mouseHandler.isMouseGrabbed();
            journal("fin : souris libre " + libre + ", caméra " + mc.options.getCameraType());
            if (!libre) {
                echec("photos-souris-fin", "souris capturée");
            }
            return true;
        }, 3, null);
        bilanDuPont();
    }

    // --- Mode « messages-photo » (lot T4, tâche 7) --------------------------------------------------------------------

    private static java.util.UUID photoDuCorr;
    private static java.util.UUID photoPartagee;
    private static int photosDuJoueurAvant;
    private static final String MP_MOT_ARRIVEE = "Tu m'envoies une photo ?";
    private static final String MP_LEGENDE_RECUE = "Le phare, ce matin";

    /** Range une photo vraie (JPEG 640 x 360) au nom de {@code p}, citée par la galerie de son téléphone en main. */
    @Nullable
    private static java.util.UUID deposerUnePhoto(ServerPlayer p, int graine) {
        return deposerDesOctets(p, PhotoStockageGameTests.vraieImage(graine));
    }

    @Nullable
    private static java.util.UUID deposerDesOctets(ServerPlayer p, byte[] jpeg) {
        var phone = dev.oneforallsurvival.phone.PhoneItem.phoneId(p.getMainHandItem());
        if (phone.isEmpty()) {
            return null;
        }
        var s = dev.oneforallsurvival.phone.photo.PhotoStore.store(p, phone.get(), jpeg, false);
        if (s.outcome() != dev.oneforallsurvival.phone.photo.PhotoStore.Outcome.STORED || s.id() == null) {
            return null;
        }
        var e = dev.oneforallsurvival.phone.photo.PhotoStore.engine(p.server).index().get(s.id()).orElse(null);
        if (e != null) {
            dev.oneforallsurvival.phone.photo.PhoneGallery.get(p.server).add(phone.get(),
                    new dev.oneforallsurvival.phone.photo.PhotoRef(e.id(), e.atMillis(), e.selfie()));
        }
        return s.id();
    }

    /** Le fil du joueur avec le correspondant : {@code n|non lus|sens du dernier|photo ?|état de la photo}. */
    private static String filPhoto(MinecraftServer srv, ServerPlayer sp) {
        var ligne = dev.oneforallsurvival.phone.net.PhoneSims.line(srv, sp.getMainHandItem());
        if (ligne.isEmpty()) {
            return "?";
        }
        var store = dev.oneforallsurvival.phone.message.PhoneMessages.get(srv);
        var fil = store.thread(ligne.get().simId(), numeroCorr);
        if (fil.isEmpty()) {
            return "0|0|-|false|-";
        }
        var dernier = fil.get(fil.size() - 1);
        String etat = dernier.photo() == null ? "-"
                : dev.oneforallsurvival.phone.photo.PhotoAccess.staffMaySee(srv, dernier.photo()) ? "vivante"
                        : "retiree";
        return fil.size() + "|" + store.unread(ligne.get().simId(), numeroCorr) + "|" + dernier.dir() + "|"
                + (dernier.photo() != null) + "|" + etat;
    }

    /** Les photos de la galerie du téléphone du joueur, et celles qu'il a au quota (lecture au serveur). */
    private static String galeriePhoto(MinecraftServer srv, ServerPlayer sp) {
        var phone = dev.oneforallsurvival.phone.PhoneItem.phoneId(sp.getMainHandItem());
        int galerie = phone.map(id -> dev.oneforallsurvival.phone.photo.PhoneGallery.get(srv).count(id)).orElse(-1);
        var moteur = dev.oneforallsurvival.phone.photo.PhotoStore.engine(srv);
        boolean citee = phone.isPresent() && photoDuCorr != null
                && dev.oneforallsurvival.phone.photo.PhoneGallery.get(srv).contains(phone.get(), photoDuCorr);
        return galerie + "|" + moteur.index().countBy(sp.getUUID()) + "|" + citee;
    }

    /**
     * Mode {@code messages-photo} : page (MCEF) ou repli, monde solo, correspondant simulé (Maëlle). Le joueur partage une
     * photo de sa galerie depuis la visionneuse (la liste des conversations s'ouvre, une conversation la reçoit), Maëlle
     * en envoie une que le joueur enregistre dans sa galerie (sans nouveau fichier ni quota), puis l'équipe la retire :
     * la bulle dit « Photo retirée ». Effets relus au serveur.
     */
    private static void composerMessagesPhoto(Minecraft mc) {
        if (SERVEUR != null) {
            echec("messages-photo", "le mode messages-photo se joue en monde solo");
            return;
        }
        preparerAppels(mc, "mp");

        // 1. Deux photos dans la galerie du joueur, une dans celle de Maëlle, un mot d'elle (une conversation existe).
        pas("mp-donnees", () -> serveur(mc, (srv, sp) -> {
            dev.oneforallsurvival.phone.call.PhoneDirectory.get(srv).saveContact(simJoueur, numeroCorr, NOM_MAELLE);
            ServerPlayer c = corr();
            java.util.UUID a = deposerUnePhoto(sp, 21);
            java.util.UUID b = deposerUnePhoto(sp, 22);
            photoPartagee = b;
            if (c != null) {
                photoDuCorr = deposerUnePhoto(c, 23);
                dev.oneforallsurvival.phone.message.MessageService.send(c, c.getMainHandItem(), false, numeroJoueur,
                        MP_MOT_ARRIVEE);
            }
            journal("photos déposées : joueur " + (a != null) + " " + (b != null) + ", Maëlle " + (photoDuCorr != null));
        }), () -> photoDuCorr != null && photoPartagee != null
                && lu(mc, "mp-arrivee", TelephoneShots::filPhoto).startsWith("1|1|IN"), 10, null);

        // 2. Le téléphone s'ouvre, se déverrouille, l'appli Photos : deux photos.
        ouvrir(mc, "mp-ouverture-1", Lock.LOCKED, null);
        pas("mp-deverrouillage", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED) && cible(mc, "app-photos") && attendu(0.9), 15, "mp00-accueil");
        pas("mp-photos-appli", () -> stable(mc, "app-photos"), () -> {
            releveDemande = false;
            cliquer(mc, "app-photos");
        }, () -> {
            if (web) {
                JsonObject r = demander(mc, "{cellules:document.querySelectorAll('.ph-cell img[src]').length,total:"
                        + "document.querySelectorAll('.ph-cell').length}");
                boolean pret = r != null && r.get("total").getAsInt() == 2 && r.get("cellules").getAsInt() == 2;
                if (r != null && !pret) {
                    releveDemande = false;
                }
                return pret && attendu(1.2);
            }
            return cible(mc, "photo-share") && PhotoClient.gallery().size() == 2 && PhotoClient.image(
                    PhotoClient.gallery().get(0).id()) != null && attendu(1.2);
        }, 15, "mp01-galerie");

        // 3. « Partager » : la liste des conversations s'ouvre en mode « Envoyer la photo à… ».
        if (web) {
            pas("mp-vignette", () -> stable(mc, "ph-cell-0"), () -> cliquer(mc, "ph-cell-0"),
                    () -> cible(mc, "pv-share") && attendu(1.2), 10, "mp02-visionneuse-partager");
            pas("mp-partager", () -> stable(mc, "pv-share"), () -> {
                releveDemande = false;
                cliquer(mc, "pv-share");
            }, () -> {
                if (!stable(mc, "msg-chat-0")) {
                    return false;
                }
                JsonObject r = demander(mc, "{titre:" + texteDe("msg-title") + ",close:" + texteDe("msg-close") + "}");
                if (r == null) {
                    return false;
                }
                if (!r.has("titre")) {
                    releveDemande = false; // la réponse d'avant : redemander
                    return false;
                }
                if (!"Envoyer la photo à…".equals(r.get("titre").getAsString())
                        || !"Annuler".equals(r.get("close").getAsString())) {
                    echec("mp-partager", "titre ou bouton inattendu : " + r);
                }
                return attendu(1.2);
            }, 12, "mp03-choisir-la-conversation");
        } else {
            pas("mp-partager", () -> stable(mc, "photo-share"), () -> cliquer(mc, "photo-share"),
                    () -> stable(mc, "msg-chat-" + numeroCorr) && attendu(1.2), 12, "mp03-repli-choisir-la-conversation");
        }

        // 4. La conversation choisie reçoit la photo : le serveur la range, le fil la montre.
        pas("mp-envoyer", () -> stable(mc, id("msg-chat-0", "msg-chat-" + numeroCorr)), () -> {
            releveDemande = false;
            cliquer(mc, id("msg-chat-0", "msg-chat-" + numeroCorr));
        }, () -> {
                    if (!lu(mc, "mp-envoye", TelephoneShots::filPhoto).startsWith("2|")
                            || !lu(mc, "mp-envoye2", TelephoneShots::filPhoto).endsWith("|OUT|true|vivante")) {
                        return false;
                    }
                    if (!web) {
                        return attendu(1.5);
                    }
                    JsonObject r = demander(mc, "{images:Array.prototype.filter.call(document.querySelectorAll("
                            + "'.bubble.photo.out img'),function(i){return i.naturalWidth===640;}).length}");
                    if (r == null) {
                        return false;
                    }
                    if (r.get("images").getAsInt() != 1) {
                        releveDemande = false;
                        return false;
                    }
                    return attendu(1.5);
                }, 15, "mp04-photo-envoyee");

        // 5. Maëlle répond par une photo : « Enregistrer » dans la page, « [Photo] » dans le repli.
        pas("mp-recue", () -> {
            releveDemande = false;
            serveur(mc, (srv, sp) -> {
                ServerPlayer c = corr();
                if (c != null && photoDuCorr != null) {
                    var s = dev.oneforallsurvival.phone.message.MessageService.sendPhoto(c, c.getMainHandItem(), false,
                            numeroJoueur, photoDuCorr, MP_LEGENDE_RECUE);
                    journal("Maëlle envoie sa photo : " + s.outcome());
                }
            });
            photosDuJoueurAvant = -1;
        }, () -> {
            if (!lu(mc, "mp-recue", TelephoneShots::filPhoto).startsWith("3|")) {
                return false;
            }
            if (!web) {
                return attendu(1.5);
            }
            JsonObject r = demander(mc, "{images:Array.prototype.filter.call(document.querySelectorAll("
                    + "'.bubble.photo.in img'),function(i){return i.naturalWidth===640;}).length,legende:"
                    + "((document.querySelector('.bubble.in .mt-caption')||{}).textContent||'')}");
            if (r == null) {
                return false;
            }
            if (r.get("images").getAsInt() != 1 || !MP_LEGENDE_RECUE.equals(r.get("legende").getAsString())
                    || !stable(mc, "mt-save-2")) {
                releveDemande = false;
                return false;
            }
            return attendu(1.2);
        }, 15, "mp05-photo-recue");

        // 6. L'enregistrer : la galerie passe à trois, aucun fichier ni quota de plus.
        pas("mp-avant-enregistrer", () -> {}, () -> {
            String g = lu(mc, "mp-galerie-avant", TelephoneShots::galeriePhoto);
            if (g.isEmpty()) {
                return false;
            }
            photosDuJoueurAvant = Integer.parseInt(g.split("\\|")[1]);
            journal("avant « Enregistrer » : galerie|quota|citée = " + g);
            if (!g.startsWith("2|2|false")) {
                echec("mp-avant-enregistrer", "galerie inattendue : " + g);
            }
            return true;
        }, 5, null);
        if (web) {
            pas("mp-enregistrer", () -> stable(mc, "mt-save-2"), () -> {
                releveDemande = false;
                cliquer(mc, "mt-save-2");
            }, () -> {
                String g = lu(mc, "mp-galerie-apres", TelephoneShots::galeriePhoto);
                if (!g.startsWith("3|") || !attendu(1.5)) {
                    return false;
                }
                JsonObject r = demander(mc, "{enregistrees:document.querySelectorAll('.mt-saved').length,boutons:"
                        + "document.querySelectorAll('.mt-save').length}");
                if (r == null) {
                    return false;
                }
                journal("après « Enregistrer » : galerie|quota|citée = " + g + ", page " + r);
                if (!g.equals("3|" + photosDuJoueurAvant + "|true") || r.get("enregistrees").getAsInt() != 1
                        || r.get("boutons").getAsInt() != 0) {
                    echec("mp-enregistrer", "résultat inattendu : serveur " + g + ", page " + r);
                }
                return true;
            }, 15, "mp06-enregistree");
        } else {
            pas("mp-enregistrer", () -> {
                if (!(mc.screen instanceof PhoneFallbackScreen r) || r.photoBubbleCenter() == null) {
                    echec("mp-enregistrer", "aucune bulle photo à toucher dans le fil");
                    return;
                }
                double[] c = r.photoBubbleCenter();
                r.mouseMoved(c[0], c[1]);
                r.mouseClicked(c[0], c[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
                r.mouseReleased(c[0], c[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
            }, () -> cible(mc, "photo-save") && PhotoClient.image(photoDuCorr) != null && attendu(1.5), 12,
                    "mp06-repli-photo-du-fil");
            pas("mp-enregistrer-clic", () -> stable(mc, "photo-save"), () -> cliquer(mc, "photo-save"), () -> {
                String g = lu(mc, "mp-galerie-apres", TelephoneShots::galeriePhoto);
                if (!g.startsWith("3|") || !attendu(1.5)) {
                    return false;
                }
                journal("après « Enregistrer » : galerie|quota|citée = " + g);
                if (!g.equals("3|" + photosDuJoueurAvant + "|true")) {
                    echec("mp-enregistrer-clic", "résultat inattendu : " + g);
                }
                return true;
            }, 15, "mp07-repli-enregistree");
            pas("mp-retour-au-fil", () -> stable(mc, "photo-back"), () -> cliquer(mc, "photo-back"),
                    () -> cible(mc, "msg-send") && attendu(1.0), 10, null);
        }

        // 7. L'équipe retire la photo reçue : la bulle dit « Photo retirée ».
        pas("mp-retrait", () -> {
            releveDemande = false;
            mc.player.connection.sendCommand("phone photos retirer " + photoDuCorr);
        }, () -> {
            if (!lu(mc, "mp-retire", TelephoneShots::filPhoto).endsWith("|IN|true|retiree")) {
                return false;
            }
            if (!web) {
                return PhotoClient.removed(photoDuCorr) && attendu(1.5);
            }
            JsonObject r = demander(mc, "{note:((document.querySelector('.bubble.in .mt-photo-note')||{})"
                    + ".textContent||''),actions:document.querySelectorAll('.mt-photo-actions').length}");
            if (r == null) {
                return false;
            }
            if (!"Photo retirée".equals(r.get("note").getAsString()) || r.get("actions").getAsInt() != 0) {
                releveDemande = false;
                return false;
            }
            return attendu(1.5);
        }, 15, "mp08-photo-retiree");
        echap(mc, "mp-echap");
        pas("mp-correspondant-sort", () -> serveur(mc, (srv, sp) -> {
            if (ecouteAppels != null) {
                dev.oneforallsurvival.phone.call.CallService.removeListener(ecouteAppels);
            }
            JoueurDeTest j = correspondant;
            if (j != null && j.connecte()) {
                j.quitter();
            }
            correspondant = null;
        }), () -> correspondant == null, 5, null);
        bilanDuPont();
    }

    /** Le correspondant compose le numéro du joueur ; l'identifiant de l'appel est gardé. */
    private static void corrAppelle(Minecraft mc) {
        serveur(mc, (srv, sp) -> {
            ServerPlayer c = corr();
            dev.oneforallsurvival.phone.call.CallService.Dial d = dev.oneforallsurvival.phone.call.CallService.dial(c,
                    c.getMainHandItem(), false, numeroJoueur);
            appelCorr = d.callId();
            journal("le correspondant compose : " + d.outcome() + " " + cleDuMessage(d.message()));
        });
    }

    /** Frappe d'un texte : touche, caractère, relâche pour les lettres ASCII et l'espace ; le caractère seul sinon. */
    private static void ecrire(Minecraft mc, String texte) {
        Screen s = mc.screen;
        for (char c : texte.toCharArray()) {
            int key = c == ' ' ? GLFW.GLFW_KEY_SPACE
                    : (c < 128 && Character.isLetter(c)) ? Character.toUpperCase(c) : -1;
            int scan = key < 0 ? 0 : GLFW.glfwGetKeyScancode(key);
            if (key >= 0) {
                s.keyPressed(key, scan, Character.isUpperCase(c) ? GLFW.GLFW_MOD_SHIFT : 0);
            }
            s.charTyped(c, Character.isUpperCase(c) ? GLFW.GLFW_MOD_SHIFT : 0);
            if (key >= 0) {
                s.keyReleased(key, scan, 0);
            }
        }
    }

    /** Le numéro tapé touche par touche sur le clavier de la page (vrais clics sur {@code dial-<chiffre>}). */
    private static void auClavier(Minecraft mc, String nom, java.util.function.Supplier<String> numero,
            @Nullable String image) {
        pas(nom, () -> stable(mc, "dial-0"), () -> {
            chiffres = 0;
            dernierAppuiNs = 0;
        }, () -> {
            String n = numero.get();
            if (chiffres < n.length()) {
                String touche = "dial-" + n.charAt(chiffres);
                if ((dernierAppuiNs == 0 || secondes(dernierAppuiNs) >= 0.2) && stable(mc, touche)) {
                    cliquer(mc, touche);
                    chiffres++;
                    dernierAppuiNs = System.nanoTime();
                }
                return false;
            }
            return secondes(dernierAppuiNs) >= 0.8;
        }, 20, image);
    }

    /**
     * Décor, correspondant simulé (fondateur de Lagon, téléphone en main), téléphone du joueur mis en service et
     * déverrouillé, antennes, une carte pour chacun ; les pas sont nommés {@code <pre>-...}.
     */
    private static void preparerAppels(Minecraft mc, String pre) {
        decor(mc, 80);
        pas(pre + "-correspondant", () -> serveur(mc, (srv, sp) -> {
            JoueurDeTest j = JoueurDeTest.rejoindre(sp.serverLevel(), "Maelle",
                    Vec3.atBottomCenterOf(sp.blockPosition().west(4)));
            fondateurLagon = j.uuid();
            correspondant = j;
            ecouteAppels = new dev.oneforallsurvival.phone.call.CallListener() {
                @Override
                public void changed(dev.oneforallsurvival.phone.call.CallBook.Call call) {}

                @Override
                public void ended(dev.oneforallsurvival.phone.call.CallBook.Call call,
                        dev.oneforallsurvival.phone.call.CallBook.End reason) {
                    FINS_APPEL.add(call.id() + ":" + reason);
                }
            };
            dev.oneforallsurvival.phone.call.CallService.addListener(ecouteAppels);
        }), () -> correspondant != null, 5, null);
        ouvrir(mc, pre + "-ouverture-0", Lock.SETUP, null);
        assistantJusquAuFond(mc, pre + "-assistant", "aube", false);
        assistantVersLeCode(mc, pre + "-assistant", false);
        cliquerCode(mc, pre + "-choix", CODE);
        pas(pre + "-confirmation-au-clavier", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED), 10, null);
        toutEstPret(mc, pre + "-assistant", "aube", null);
        echap(mc, pre + "-echap-0");
        antennes(mc);
        pas(pre + "-lignes", () -> serveur(mc, (srv, sp) -> {
            PhoneOperators registre = PhoneOperators.get(srv);
            Optional<PhoneOperator> mairie = registre.byId(idMairie);
            Optional<PhoneOperator> lagon = registre.byId(idLagon);
            ServerPlayer c = corr();
            if (mairie.isEmpty() || lagon.isEmpty() || c == null) {
                return;
            }
            // Le téléphone en main d'abord : la carte émise va dans la première case libre, celle de la main
            // quand elle est vide (passe 2 : la carte du correspondant écrasée par son téléphone).
            ItemStack phoneC = new ItemStack(PhoneRegistry.PHONE.get());
            PhoneItem.store(phoneC, PhoneConfig.capacity());
            c.setItemInHand(InteractionHand.MAIN_HAND, phoneC);
            PhoneSims.issueTo(sp, mairie.get(), sp.getUUID(), sp.getGameProfile().getName(), EconomyClock.now());
            PhoneSims.issueTo(c, lagon.get(), c.getUUID(), "Maëlle", EconomyClock.now());
            for (ServerPlayer p : List.of(sp, c)) {
                for (int s = 0; s < p.getInventory().getContainerSize(); s++) {
                    if (p.getInventory().getItem(s).getItem() instanceof dev.oneforallsurvival.phone.net.SimCardItem) {
                        PhoneSims.Insert r = PhoneSims.insert(p, p.getMainHandItem(), s);
                        journal("carte de " + p.getGameProfile().getName() + " : " + r);
                        break;
                    }
                }
            }
            PhoneSims.line(srv, sp.getMainHandItem()).ifPresent(l -> {
                numeroJoueur = l.number();
                simJoueur = l.simId();
            });
            PhoneSims.line(srv, c.getMainHandItem()).ifPresent(l -> numeroCorr = l.number());
        }), () -> !numeroJoueur.isEmpty() && !numeroCorr.isEmpty(), 5, null);
    }

    // --- Le repli sans MCEF : l'abonnement et les impayés (lot T6, tâche 6) ----------------------------------------------

    @Nullable private static volatile java.util.UUID abCarteLagon;
    private static volatile String abNote = "";

    /** La pile de cette carte, mise à l'inventaire si elle n'y est pas, puis glissée dans le téléphone tenu. */
    private static boolean abGlisser(MinecraftServer srv, ServerPlayer sp, java.util.UUID simId) {
        PhoneOperators registre = PhoneOperators.get(srv);
        var carte = registre.card(simId).orElseThrow();
        for (int tour = 0; tour < 2; tour++) {
            for (int s = 0; s < sp.getInventory().getContainerSize(); s++) {
                if (dev.oneforallsurvival.phone.net.SimCardItem.simId(sp.getInventory().getItem(s))
                        .filter(simId::equals).isPresent()) {
                    PhoneSims.Insert r = PhoneSims.insert(sp, sp.getMainHandItem(), s);
                    journal("carte glissée (" + carte.number() + ") : " + r);
                    return r == PhoneSims.Insert.DONE;
                }
            }
            sp.getInventory().add(dev.oneforallsurvival.phone.net.SimCardItem.create(carte,
                    registre.byId(carte.operatorId()).orElseThrow().name()));
        }
        return false;
    }

    /** Une clôture du jour donnée, jouée à la demande : les factures d'abonnement de ce jour-là. */
    private static void abFacturer(String nom, int ilYa) {
        pas(nom, () -> serveur(Minecraft.getInstance(), (srv, sp) -> {
            int n = dev.oneforallsurvival.phone.net.PhoneBilling.SERVER.issueDay(srv,
                    java.time.LocalDate.now().minusDays(ilYa), EconomyClock.now()).size();
            abNote = nom + " : " + n + " facture(s) d'abonnement";
        }), () -> abNote.startsWith(nom + " ") && attendu(0.5), 8, null);
        pas(nom + "-releve", () -> journal(abNote), () -> true, 1, null);
    }

    /** La feuille « Carte SIM » montre un abonnement qui répond à {@code voulu}, sans message qui le cache. */
    private static BooleanSupplier abVu(Minecraft mc, java.util.function.Predicate<PhoneNetView> voulu) {
        return () -> la(mc, "sim-remove") && voulu.test(vueReseau()) && attendu(1.2);
    }

    /** L'abonnement dit par la vue, dans le journal, puis la feuille aux deux autres tailles. */
    private static void abImages(Minecraft mc, String image) {
        pas(image + "-releve", () -> journal(image + " : " + vueReseau().plan()), () -> true, 1, null);
        deuxTailles(mc, image);
    }

    private static void abRouvrirFeuille(Minecraft mc, String nom, BooleanSupplier fini, @Nullable String image) {
        clic(mc, nom + "-retour", "back", () -> la(mc, "sim"), 10, null);
        clic(mc, nom, "sim", fini, 20, image);
    }

    /** La liste du panneau Minecraft, à la molette, jusqu'en bas ({@code -1}) ou en haut ({@code 1}). */
    private static void abMolette(Minecraft mc, String nom, int sens, @Nullable String image) {
        pas(nom, () -> {
            OperatorPanelScreen p = panneau(mc);
            for (int i = 0; i < 40; i++) {
                p.mouseScrolled(p.width / 2.0, p.height / 2.0, sens);
            }
        }, () -> panneau(mc) != null && attendu(0.8), 5, image);
    }

    /**
     * Mode {@code abonnement-repli} (monde solo, sans MCEF) : la feuille « Carte SIM » du repli sous chaque régime
     * (gratuite du fondateur, facturée avec tarif de demain, impayée, suspendue, prépayée, sans carte), puis le panneau
     * Minecraft de l'opérateur ouvert par-dessus le repli (régimes, impayés, total, taxe).
     */
    private static void composerAbonnementRepli(Minecraft mc) {
        if (SERVEUR != null || web) {
            echec(MODE, "le mode " + MODE + " se joue en monde solo, au repli (sans MCEF)");
            return;
        }
        preparerAppels(mc, "ab");
        ouvrirEtDeverrouiller(mc, "ab", "settings", "ab00-accueil");
        largeursReelles(mc);
        clic(mc, "ab-reglages", "settings", () -> la(mc, "sim"), 10, null);
        clic(mc, "ab-feuille", "sim", abVu(mc, v -> v.plan() != null
                && v.plan().regime() == dev.oneforallsurvival.phone.net.PhoneBillingRules.Regime.FOUNDER), 15,
                "ab01-fondateur");
        abImages(mc, "ab01b-fondateur");

        pas("ab-carte-lagon", () -> serveur(mc, (srv, sp) -> {
            PhoneOperators registre = PhoneOperators.get(srv);
            if (!registre.setNextTariff(idLagon, 7L)) {
                return;
            }
            registre.applyNextTariffs();
            registre.setNextTariff(idLagon, 25L);
            var carte = registre.issue(idLagon, sp.getUUID(), sp.getGameProfile().getName(),
                    net.minecraft.util.RandomSource.create(), EconomyClock.now());
            if (abGlisser(srv, sp, carte.simId())) {
                abCarteLagon = carte.simId();
            }
        }), () -> abCarteLagon != null, 8, null);
        pas("ab-facturee", () -> {}, abVu(mc, v -> v.plan() != null && v.plan().tariff() == 7L
                && Long.valueOf(25L).equals(v.plan().nextTariff()) && v.plan().unpaid() == 0L), 30, "ab02-facturee");
        abImages(mc, "ab02b-facturee");

        abFacturer("ab-cloture-1", 3);
        abFacturer("ab-cloture-2", 2);
        pas("ab-impayee", () -> {}, abVu(mc, v -> v.plan() != null && v.plan().unpaid() == 14L), 30, "ab03-impayee");
        abImages(mc, "ab03b-impayee");

        pas("ab-suspendre", () -> serveur(mc, (srv, sp) -> PhoneOperators.get(srv)
                .setState(abCarteLagon, dev.oneforallsurvival.phone.net.SimCard.State.SUSPENDED)),
                abVu(mc, v -> v.plan() != null && v.plan().suspended() && v.plan().unpaid() == 14L), 30,
                "ab04-suspendue");
        abImages(mc, "ab04b-suspendue");

        pas("ab-prepayee", () -> serveur(mc, (srv, sp) -> {
            var carte = PhoneOperators.get(srv).issue(idLagon, null, "", net.minecraft.util.RandomSource.create(),
                    EconomyClock.now());
            abGlisser(srv, sp, carte.simId());
        }), abVu(mc, v -> v.plan() != null
                && v.plan().regime() == dev.oneforallsurvival.phone.net.PhoneBillingRules.Regime.PREPAID), 30,
                "ab05-prepayee");
        abImages(mc, "ab05b-prepayee");

        // « Retirer » par un vrai clic : le message tient la place de l'abonnement, puis « Abonnement : — ».
        clic(mc, "ab-retirer", "sim-remove", abVu(mc, v -> v.plan() == null), 15, "ab06-retiree-message");
        abImages(mc, "ab06b-retiree-message");
        abRouvrirFeuille(mc, "ab-sans-carte", abVu(mc, v -> v.plan() == null), "ab07-sans-carte");
        abImages(mc, "ab07b-sans-carte");

        // Le panneau : la carte de Mairie du joueur remise, des cartes de chaque régime, un impayé, la taxe à 20 %.
        pas("ab-cartes-mairie", () -> serveur(mc, (srv, sp) -> {
            PhoneOperators registre = PhoneOperators.get(srv);
            registre.setNextTariff(idMairie, 9L);
            registre.applyNextTariffs();
            registre.setNextTaxPercent(20);
            registre.applyNextTax();
            var hasard = net.minecraft.util.RandomSource.create();
            registre.issue(idMairie, java.util.UUID.randomUUID(), "Jonas Mercier", hasard, EconomyClock.now());
            registre.issue(idMairie, null, "", hasard, EconomyClock.now());
            var partie = registre.issue(idMairie, java.util.UUID.randomUUID(), "Inès Lebrun", hasard,
                    EconomyClock.now());
            dev.oneforallsurvival.phone.net.PhoneBilling.SERVER.issueDay(srv,
                    java.time.LocalDate.now().minusDays(1), EconomyClock.now());
            registre.setState(partie.simId(), dev.oneforallsurvival.phone.net.SimCard.State.DEACTIVATED);
            if (abGlisser(srv, sp, simJoueur)) {
                abNote = "mairie prête";
            }
        }), () -> abNote.equals("mairie prête") && attendu(0.5), 8, null);
        clic(mc, "ab-retour-reglages", "back", () -> la(mc, "sim"), 10, null);
        clic(mc, "ab-retour-accueil", "back", () -> la(mc, "app-antenna") && vueReseau().founderAppAvailable(), 20,
                null);
        clic(mc, "ab-appli", "app-antenna", () -> appliPrete(mc), 15, null);
        ongletAppli(mc, "ab-onglet-cartes", "cards", OperatorPanelLayout.Tab.CARDS, "ab08-panneau-cartes");
        pas("ab-panneau-releve", () -> {
            var v = panneau(mc).view();
            journal("panneau : impayés " + v.unpaidTotal() + ", taxe " + v.taxPercent() + " %, cartes " + v.cards());
            if (v.unpaidTotal() <= 0L || v.taxPercent() != 20 || v.cards().size() < 4) {
                echec("ab-panneau-releve", "vue inattendue : impayés " + v.unpaidTotal() + ", taxe " + v.taxPercent()
                        + ", cartes " + v.cards().size());
            }
        }, () -> true, 1, null);
        abMolette(mc, "ab-cartes-bas", -1, "ab09-panneau-cartes-bas");
        abMolette(mc, "ab-cartes-haut", 1, null);
        deuxTailles(mc, "ab08b-panneau-cartes");
        pas("ab-cartes-petit", () -> {
            taille(mc, 640, 480);
            echelle(mc, 2);
        }, () -> attendu(1.5) && mc.getWindow().getGuiScaledWidth() == 320, 8, null);
        pas("ab-cartes-defile", () -> {}, () -> attendu(0.3), 3, null);
        for (int cran = 1; cran <= 4; cran++) {
            pas("ab-cartes-cran-" + cran, () -> {
                OperatorPanelScreen p = panneau(mc);
                p.mouseScrolled(p.width / 2.0, p.height / 2.0, -1);
                p.mouseScrolled(p.width / 2.0, p.height / 2.0, -1);
            }, () -> attendu(0.8), 5, "ab10-panneau-320x240-cran" + cran);
        }
        abMolette(mc, "ab-cartes-fond", -1, "ab10-panneau-320x240-bas");
        ongletAppli(mc, "ab-onglet-tarif", "tariff", OperatorPanelLayout.Tab.TARIFF, "ab11-panneau-tarif-320x240");
        pas("ab-tarif-grand", () -> {
            taille(mc, 1280, 720);
            echelle(mc, 2);
        }, () -> attendu(1.5) && mc.getWindow().getGuiScaledWidth() == 640, 8, "ab11-panneau-tarif");
        pas("ab-echap-panneau", () -> mc.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE,
                GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_ESCAPE), 0),
                () -> mc.screen instanceof PhoneFallbackScreen && attendu(0.8), 10, "ab12-retour-au-telephone");
        echap(mc, "ab-echap-fin");
        sortirCorrespondant(mc, "ab-correspondant-sort");
        bilanDuPont();
    }

    // --- Le repli sans MCEF : App Store et ses applis (lot T5, tâche 13) -------------------------------------------------

    private static long cranNs;
    private static int crans;

    /** La molette de l'écran de repli, vers le bas puis vers le haut, jusqu'à ce que la commande soit là. */
    private static void defiler(Minecraft mc, String nom, String cible) {
        pas(nom + "-molette", () -> {
            crans = 0;
            cranNs = System.nanoTime();
        }, () -> {
            if (mc.screen instanceof PhoneFallbackScreen r && secondes(cranNs) >= 0.15) {
                if (r.widgets().containsKey(cible)) {
                    return secondes(cranNs) >= 0.3;
                }
                Rect f = r.frameRect();
                r.mouseScrolled(f.x() + f.width() / 2.0, f.y() + 3.0, (crans / 40) % 2 == 0 ? -1 : 1);
                crans++;
                cranNs = System.nanoTime();
            }
            return false;
        }, 25, null);
    }

    /** La commande amenée à l'écran par la molette, puis cliquée. */
    private static void clicRepli(Minecraft mc, String nom, String cible, BooleanSupplier fini, @Nullable String image) {
        defiler(mc, nom, cible);
        clic(mc, nom, cible, fini, 12, image);
    }

    private static boolean la(Minecraft mc, String nom) {
        return mc.screen instanceof PhoneFallbackScreen r && r.widgets().containsKey(nom) && attendu(1.0);
    }

    /** Un champ du repli : amené à l'écran, cliqué, puis frappé touche par touche. */
    private static void saisirRepli(Minecraft mc, String nom, String champ, String texte) {
        defiler(mc, nom, champ);
        pas(nom, () -> stable(mc, champ), () -> {
            cliquer(mc, champ);
            ecrire(mc, texte);
        }, () -> attendu(0.4), 8, null);
    }

    /** La même vue à 320 x 240, puis à l'échelle 4, puis la fenêtre rendue. */
    private static void deuxTailles(Minecraft mc, String image) {
        pas(image + "-320x240", () -> {
            taille(mc, 640, 480);
            echelle(mc, 2);
        }, () -> attendu(1.5) && mc.getWindow().getGuiScaledWidth() == 320, 8, image + "-320x240");
        pas(image + "-echelle4", () -> {
            taille(mc, 1920, 1040);
            echelle(mc, 4);
        }, () -> attendu(1.5) && mc.getWindow().getGuiScaledWidth() == 480, 8, image + "-echelle4");
        pas(image + "-retour", () -> {
            taille(mc, 1280, 720);
            echelle(mc, 2);
        }, () -> attendu(1.5) && mc.getWindow().getGuiScaledWidth() == 640, 8, null);
    }

    private static boolean installee(dev.oneforallsurvival.phone.store.StoreApp app) {
        return PhoneClient.last().map(p -> p.home().apps().contains(app)).orElse(false);
    }

    private static void sortirCorrespondant(Minecraft mc, String nom) {
        pas(nom, () -> serveur(mc, (srv, sp) -> {
            if (ecouteAppels != null) {
                dev.oneforallsurvival.phone.call.CallService.removeListener(ecouteAppels);
            }
            JoueurDeTest j = correspondant;
            if (j != null && j.connecte()) {
                j.quitter();
            }
            correspondant = null;
        }), () -> correspondant == null, 8, null);
    }

    /**
     * Mode {@code store-repli} (monde solo ; au repli : sans MCEF, ou avec MCEF et
     * {@code -PphonePage=phone/absente.html}, jamais cette page sans MCEF) : l'App Store, les Notes, les
     * Annonces et la Carte par les boutons et les champs de l'écran de repli, à la molette quand il faut. Le serveur
     * intégré est relu : trois applis achetées (une fois chacune), une note gardée puis supprimée, une annonce publiée,
     * « Contacter » vers le fil de Messages, la carte et son état inconnu en mode avion.
     */
    private static void composerStoreRepli(Minecraft mc) {
        if (SERVEUR != null || web) {
            echec(MODE, "le mode " + MODE + " se joue en monde solo, au repli (-PphonePage=phone/absente.html)");
            return;
        }
        preparerAppels(mc, "sr");
        pas("sr-donnees", () -> serveur(mc, (srv, sp) -> {
            var qui = dev.oneforallsurvival.phone.echo.EchoService.CONSOLE;
            dev.oneforallsurvival.phone.store.StoreService.publish(srv, dev.oneforallsurvival.phone.store.StoreApp.NOTES,
                    50, qui);
            dev.oneforallsurvival.phone.store.StoreService.publish(srv, dev.oneforallsurvival.phone.store.StoreApp.ADS,
                    20, qui);
            dev.oneforallsurvival.phone.store.StoreService.publish(srv, dev.oneforallsurvival.phone.store.StoreApp.MAP,
                    10, qui);
            dev.oneforallsurvival.economy.PlayerCoins.giveOrDrop(sp,
                    dev.oneforallsurvival.economy.CoinMath.decompose(100));
            ServerPlayer c = corr();
            dev.oneforallsurvival.phone.apps.AdsBook.get(srv).add(new dev.oneforallsurvival.phone.apps.AdsBook.Ad(
                    java.util.UUID.randomUUID(), c.getUUID(), "Maëlle", "Cordes à vendre",
                    "Cordes <b>solides</b>, à débattre sur le quai.", "3 pains", numeroCorr, EconomyClock.now()));
        }), () -> attendu(1.5), 6, null);

        ouvrirEtDeverrouiller(mc, "sr", "app-store", "sr01-accueil");
        deuxTailles(mc, "sr01b-accueil");
        clic(mc, "sr-magasin", "app-store", () -> la(mc, "store-get-notes"), 12, "sr02-magasin");
        deuxTailles(mc, "sr02b-magasin");
        clicRepli(mc, "sr-acheter-notes", "store-get-notes",
                () -> installee(dev.oneforallsurvival.phone.store.StoreApp.NOTES) && la(mc, "store-open-notes"),
                "sr03-installee");
        clicRepli(mc, "sr-acheter-annonces", "store-get-ads",
                () -> installee(dev.oneforallsurvival.phone.store.StoreApp.ADS) && attendu(1.5), null);
        clicRepli(mc, "sr-acheter-carte", "store-get-map",
                () -> installee(dev.oneforallsurvival.phone.store.StoreApp.MAP) && attendu(1.5), null);
        pas("sr-pieces", () -> releveDemande = false, () -> {
            String reste = lu(mc, "sr-pieces", (srv, sp) -> String.valueOf(dev.oneforallsurvival.economy.CoinMath
                    .valueOf(dev.oneforallsurvival.economy.PlayerCoins.held(sp))));
            if (!reste.equals("20")) {
                return false;
            }
            journal("trois applis achetées au repli : il reste " + reste + " cuivres sur 100");
            return true;
        }, 8, null);
        clic(mc, "sr-magasin-fermer", "store-close", () -> la(mc, "app-map"), 10, "sr04-accueil-applis");
        deuxTailles(mc, "sr04b-accueil-applis");

        // Notes : deux lignes (Entrée), enregistrée, rouverte, supprimée avec confirmation.
        clic(mc, "sr-notes", "app-notes", () -> la(mc, "nt-add"), 10, null);
        clic(mc, "sr-note-nouvelle", "nt-add", () -> la(mc, "nt-input"), 10, null);
        pas("sr-note-ecrite", () -> {
            cliquer(mc, "nt-input");
            ecrire(mc, "Cacher la lampe près de l'île.");
            mc.screen.keyPressed(GLFW.GLFW_KEY_ENTER, GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_ENTER), 0);
            ecrire(mc, "Revenir à l'aube, côté épave.");
        }, () -> attendu(1.0), 8, "sr05-note");
        deuxTailles(mc, "sr05b-note");
        clic(mc, "sr-note-enregistrer", "nt-save", () -> la(mc, "nt-row-1"), 10, "sr06-notes");
        clic(mc, "sr-note-rouvrir", "nt-row-1", () -> la(mc, "nt-delete") && la(mc, "nt-input"), 10, "sr07-note-relue");
        pas("sr-note-relue", () -> {
            if (!(mc.screen instanceof PhoneFallbackScreen r
                    && r.widgets().get("nt-input") instanceof net.minecraft.client.gui.components.MultiLineEditBox b
                    && b.getValue().contains("\n") && b.getValue().endsWith("côté épave."))) {
                echec("sr-note-relue", "la note relue n'a pas ses deux lignes");
            }
        }, () -> true, 2, null);
        clic(mc, "sr-note-supprimer", "nt-delete", () -> la(mc, "ask-1"), 8, "sr08-note-confirmer");
        clic(mc, "sr-note-supprimee", "ask-1", () -> la(mc, "nt-add") && !((PhoneFallbackScreen) mc.screen).widgets()
                .containsKey("nt-row-1"), 10, null);

        // Le brouillon reste quand le téléphone se range, puis s'abandonne.
        clic(mc, "sr-brouillon-nouveau", "nt-add", () -> la(mc, "nt-input"), 10, null);
        saisirRepli(mc, "sr-brouillon-saisi", "nt-input", "Brouillon à ne pas perdre.");
        echap(mc, "sr-brouillon-range");
        ouvrirEtDeverrouiller(mc, "sr-b", "app-notes", null);
        clic(mc, "sr-brouillon-notes", "app-notes", () -> la(mc, "nt-input"), 10, "sr08b-brouillon-rendu");
        pas("sr-brouillon-relu", () -> {
            if (!(mc.screen instanceof PhoneFallbackScreen r
                    && r.widgets().get("nt-input") instanceof net.minecraft.client.gui.components.MultiLineEditBox b
                    && b.getValue().equals("Brouillon à ne pas perdre."))) {
                echec("sr-brouillon-relu", "le brouillon n'est pas revenu après avoir rangé le téléphone");
            }
        }, () -> true, 2, null);
        clic(mc, "sr-brouillon-quitter", "nt-back", () -> la(mc, "ask-1"), 8, null);
        clic(mc, "sr-brouillon-abandonne", "ask-1", () -> la(mc, "nt-add"), 10, null);
        clic(mc, "sr-notes-fermer", "nt-close", () -> la(mc, "app-ads"), 10, null);

        // Annonces : celle de Maëlle, la sienne publiée au formulaire, puis « Contacter ».
        clic(mc, "sr-annonces", "app-ads", () -> la(mc, "ad-add") && attendu(1.5), 10, "sr09-annonces");
        deuxTailles(mc, "sr09b-annonces");
        clic(mc, "sr-annonce-nouvelle", "ad-add", () -> la(mc, "ad-title"), 10, null);
        saisirRepli(mc, "sr-annonce-titre", "ad-title", "Pêche du matin");
        saisirRepli(mc, "sr-annonce-prix", "ad-price", "2 pains");
        saisirRepli(mc, "sr-annonce-texte", "ad-text", "Poisson frais, à côté de l'épave.");
        pas("sr-annonce-formulaire", () -> {}, () -> attendu(0.5), 4, "sr10-formulaire");
        deuxTailles(mc, "sr10b-formulaire");
        clicRepli(mc, "sr-annonce-numero", "ad-number", () -> attendu(0.6), "sr11-numero-joint");
        clic(mc, "sr-annonce-publier", "ad-post", () -> la(mc, "ad-tab-all") && attendu(1.5), 12, "sr12-publiee");
        pas("sr-annonce-relue", () -> releveDemande = false, () -> "1".equals(lu(mc, "sr-annonce",
                (srv, sp) -> String.valueOf(dev.oneforallsurvival.phone.apps.AdsBook.get(srv).countOf(sp.getUUID())))),
                8, null);
        clicRepli(mc, "sr-contacter", "ad-contact-2",
                () -> mc.screen instanceof PhoneFallbackScreen r && "THREAD".equals(r.page()) && attendu(1.0),
                "sr13-contacter");
        clic(mc, "sr-fil-retour", "back", () -> la(mc, "back") && attendu(0.6), 8, null);
        clic(mc, "sr-liste-retour", "back", () -> la(mc, "app-map"), 8, null);

        // Carte : l'antenne captée, puis son état inconnu en mode avion ; le magasin grisé de même.
        clic(mc, "sr-carte", "app-map", () -> la(mc, "mp-refresh") && attendu(1.5), 10, "sr14-carte");
        deuxTailles(mc, "sr14b-carte");
        pas("sr-avion", () -> serveur(mc, (srv, sp) -> modeAvionDuJoueur(srv, sp, true)),
                () -> PhoneClient.last().map(p -> p.airplane()).orElse(false) && attendu(2.0), 15, "sr15-carte-avion");
        clic(mc, "sr-carte-fermer", "mp-close", () -> la(mc, "app-store"), 10, null);
        clic(mc, "sr-magasin-avion", "app-store", () -> la(mc, "store-close") && attendu(1.5), 10, "sr16-magasin-avion");
        // Sans réseau, une appli installée se montre et se désinstalle, et sa ligne le dit aussitôt.
        clicRepli(mc, "sr-desinstaller-avion", "store-del-map", () -> la(mc, "ask-1"), "sr17-desinstaller-avion");
        clic(mc, "sr-desinstallee-avion", "ask-1", () -> !installee(dev.oneforallsurvival.phone.store.StoreApp.MAP)
                && la(mc, "store-close") && !((PhoneFallbackScreen) mc.screen).widgets().containsKey("store-del-map")
                && attendu(1.5), 12, "sr18-desinstallee-avion");
        clic(mc, "sr-magasin-avion-fermer", "store-close", () -> la(mc, "app-store"), 10, null);
        echap(mc, "sr-fin-echap");
        sortirCorrespondant(mc, "sr-correspondant-sort");
        bilanDuPont();
    }

    private static volatile java.util.UUID postDeMaelle;

    private static int imagesDecodees(Minecraft mc) {
        return mc.screen instanceof PhoneFallbackScreen r ? r.appPictureCount() : -1;
    }

    /** Les publications du joueur gardées par le serveur : « total|avec photo ». */
    private static String sesPosts(MinecraftServer srv, ServerPlayer sp) {
        var siens = dev.oneforallsurvival.phone.echo.EchoBook.get(srv).all().stream()
                .filter(p -> !p.removed() && p.author().equals(sp.getUUID())).toList();
        return siens.size() + "|" + siens.stream().filter(p -> p.photo() != null).count();
    }

    private static void relire(Minecraft mc, String nom, ServeurLecture lecture, String attendue) {
        pas(nom, () -> releveDemande = false, () -> attendue.equals(lu(mc, nom, lecture::lire)), 10, null);
    }

    @FunctionalInterface
    private interface ServeurLecture {
        String lire(MinecraftServer srv, ServerPlayer sp);
    }

    /**
     * Mode {@code echo-repli} (monde solo, sans MCEF) : Écho par les boutons et les champs de l'écran de repli : la
     * pastille des mentions, les trois fils, « j'aime », une publication avec une photo de la galerie, sa vignette et la
     * photo en entier, la suppression confirmée, le refus sans réseau, « Publier sur Écho » depuis Photos, et les
     * textures libérées en quittant. Le serveur intégré est relu.
     */
    private static void composerEchoRepli(Minecraft mc) {
        if (SERVEUR != null || web) {
            echec(MODE, "le mode " + MODE + " se joue en monde solo, au repli (sans MCEF)");
            return;
        }
        preparerAppels(mc, "er");
        pas("er-donnees", () -> serveur(mc, (srv, sp) -> {
            var livre = dev.oneforallsurvival.phone.echo.EchoBook.get(srv);
            long maintenant = EconomyClock.now();
            livre.add(new dev.oneforallsurvival.phone.echo.EchoPost(java.util.UUID.randomUUID(),
                    java.util.UUID.randomUUID(), "Soline", false,
                    "Quelqu'un a vu la <b>caisse</b> près de l'épave ?", null, false, maintenant - 3_900_000L,
                    java.util.List.of(), false), 500);
            postDeMaelle = java.util.UUID.randomUUID();
            livre.add(new dev.oneforallsurvival.phone.echo.EchoPost(postDeMaelle, corr().getUUID(), "Maëlle", false,
                    "Salut @" + sp.getGameProfile().getName() + ", rendez-vous à côté de l'île ce soir.", null, false,
                    maintenant - 300_000L, java.util.List.of(sp.getUUID()), false), 500);
            if (deposerUnePhoto(sp, 3) == null) {
                echec("er-donnees", "la photo de la galerie n'a pas été rangée");
            }
        }), () -> attendu(2.0), 8, null);

        ouvrirEtDeverrouiller(mc, "er", "app-echo", "er01-accueil");
        deuxTailles(mc, "er01b-accueil");
        clic(mc, "er-ouvrir", "app-echo", () -> la(mc, "ec-like-0") && attendu(1.0), 12, "er02-fil");
        deuxTailles(mc, "er02b-fil");
        clic(mc, "er-mentions", "ec-tab-mentions", () -> la(mc, "ec-like-0") && attendu(1.0), 10, "er03-mentions");
        relire(mc, "er-mention-vue", (srv, sp) -> String.valueOf(
                dev.oneforallsurvival.phone.echo.EchoService.unreadMentions(sp.getUUID(), srv)), "0");
        clic(mc, "er-tous", "ec-tab-all", () -> la(mc, "ec-like-0") && attendu(1.0), 10, null);
        clicRepli(mc, "er-aimer", "ec-like-0", () -> attendu(1.2), "er04-jaime");
        relire(mc, "er-jaime-relu", (srv, sp) -> String.valueOf(
                dev.oneforallsurvival.phone.echo.EchoBook.get(srv).likeCount(postDeMaelle)), "1");

        // Une publication avec une photo de la galerie.
        clic(mc, "er-ecrire", "ec-new", () -> la(mc, "ec-input"), 10, null);
        saisirRepli(mc, "er-texte", "ec-input", "Le feu de camp est prêt, venez à côté de l'épave !");
        clicRepli(mc, "er-choisir", "ec-pick", () -> la(mc, "ec-pick-use") && imagesDecodees(mc) >= 1, "er05-choix");
        deuxTailles(mc, "er05b-choix");
        clic(mc, "er-photo-choisie", "ec-pick-use", () -> la(mc, "ec-send") && imagesDecodees(mc) >= 1
                && attendu(0.8), 12, "er06-redaction");
        deuxTailles(mc, "er06b-redaction");
        clic(mc, "er-publier", "ec-send", () -> la(mc, "ec-like-0") && attendu(1.5), 12, "er07-publiee");
        relire(mc, "er-publiee-relue", (srv, sp) -> sesPosts(srv, sp), "1|1");
        // Sans toucher « Actualiser » : la vignette, faite après la publication, arrive seule.
        defiler(mc, "er-vignette", "ec-photo-0");
        pas("er-vignette-recue", () -> {}, () -> imagesDecodees(mc) >= 1 && attendu(4.0), 15, "er08-vignette");
        deuxTailles(mc, "er08b-vignette");
        clicRepli(mc, "er-photo-entiere", "ec-photo-0", () -> la(mc, "ec-vback") && imagesDecodees(mc) >= 2
                && attendu(1.0), "er09-photo");
        deuxTailles(mc, "er09b-photo");
        clic(mc, "er-retour", "ec-vback", () -> la(mc, "ec-new"), 10, null);

        // La sienne se supprime, avec confirmation.
        clicRepli(mc, "er-supprimer", "ec-del-0", () -> la(mc, "ask-1"), "er10-confirmer");
        clic(mc, "er-supprimee", "ask-1", () -> la(mc, "ec-new") && attendu(1.5), 10, null);
        relire(mc, "er-supprimee-relue", (srv, sp) -> sesPosts(srv, sp), "0|0");

        // Sans réseau : la publication est refusée avec le mot du serveur, le brouillon reste.
        pas("er-avion", () -> serveur(mc, (srv, sp) -> modeAvionDuJoueur(srv, sp, true)),
                () -> PhoneClient.last().map(p -> p.airplane()).orElse(false) && attendu(2.0), 15, "er11-avion");
        clic(mc, "er-ecrire-avion", "ec-new", () -> la(mc, "ec-input"), 10, null);
        saisirRepli(mc, "er-texte-avion", "ec-input", "Personne ne lira ceci.");
        clicRepli(mc, "er-publier-avion", "ec-send", () -> la(mc, "ask-0") && attendu(0.8), "er12-refus");
        clic(mc, "er-compris", "ask-0", () -> la(mc, "ec-cancel"), 8, null);
        clic(mc, "er-annuler", "ec-cancel", () -> la(mc, "ec-close"), 8, null);
        pas("er-avion-fin", () -> serveur(mc, (srv, sp) -> modeAvionDuJoueur(srv, sp, false)),
                () -> PhoneClient.last().map(p -> !p.airplane()).orElse(false) && attendu(2.0), 15, null);
        clic(mc, "er-fermer", "ec-close", () -> la(mc, "app-echo"), 10, null);
        pas("er-textures-liberees", () -> {
            if (imagesDecodees(mc) != 0) {
                echec("er-textures-liberees", "textures d'Écho gardées : " + imagesDecodees(mc));
            }
        }, () -> true, 2, null);

        // « Publier sur Écho » depuis Photos.
        clic(mc, "er-photos", "app-photos", () -> la(mc, "photo-echo") && attendu(2.0), 12, "er13-photos");
        deuxTailles(mc, "er13b-photos");
        clic(mc, "er-vers-echo", "photo-echo", () -> la(mc, "ec-send") && imagesDecodees(mc) >= 1 && attendu(0.8), 12,
                "er14-depuis-photos");
        clic(mc, "er-annuler-2", "ec-cancel", () -> la(mc, "ec-close"), 8, null);
        clic(mc, "er-fermer-2", "ec-close", () -> la(mc, "app-echo"), 10, null);
        echap(mc, "er-fin-echap");
        sortirCorrespondant(mc, "er-correspondant-sort");
        bilanDuPont();
    }

    private static void touche(Minecraft mc, int code) {
        mc.screen.keyPressed(code, GLFW.glfwGetKeyScancode(code), 0);
    }

    private static boolean lit(Minecraft mc, String morceau) {
        return mc.screen instanceof PhoneFallbackScreen r && r.appWords().contains(morceau);
    }

    /**
     * Mode {@code ombre-repli} (monde solo, sans MCEF) : Ombre par les boutons et les champs de l'écran de repli : un
     * pseudo refusé puis pris (Entrée), un canal rejoint par son nom, le message d'un autre montré sous son seul pseudo,
     * l'envoi, le départ confirmé et le refus sans réseau. Le serveur intégré est relu.
     */
    private static void composerOmbreRepli(Minecraft mc) {
        if (SERVEUR != null || web) {
            echec(MODE, "le mode " + MODE + " se joue en monde solo, au repli (sans MCEF)");
            return;
        }
        preparerAppels(mc, "or");
        pas("or-donnees", () -> serveur(mc, (srv, sp) -> {
            var livre = dev.oneforallsurvival.phone.shadow.ShadowBook.get(srv);
            java.util.UUID autre = java.util.UUID.randomUUID();
            livre.join("quai-nord", "Quai-Nord", autre);
            livre.addMessage("quai-nord", new dev.oneforallsurvival.phone.shadow.ShadowBook.Message(
                    java.util.UUID.randomUUID(), autre, corr().getUUID(), "Renard",
                    "Rendez-vous au <b>vieux</b> phare, à côté de l'épave.", EconomyClock.now() - 120_000L), 200);
            // Un canal plus long qu'une page, pour « Messages précédents ».
            livre.join("longue", "Longue", autre);
            for (int i = 0; i < 110; i++) {
                livre.addMessage("longue", new dev.oneforallsurvival.phone.shadow.ShadowBook.Message(
                        java.util.UUID.randomUUID(), autre, corr().getUUID(), "Renard",
                        String.format("n%03d", i), EconomyClock.now() - 600_000L + i), 200);
            }
        }), () -> attendu(1.5), 6, null);

        ouvrirEtDeverrouiller(mc, "or", "app-shadow", "or01-accueil");
        clic(mc, "or-ouvrir", "app-shadow", () -> la(mc, "om-pseudo"), 12, "or02-pseudo");
        deuxTailles(mc, "or02b-pseudo");
        pas("or-nom-de-joueur", () -> stable(mc, "om-pseudo"), () -> {
            cliquer(mc, "om-pseudo");
            ecrire(mc, mc.getUser().getName());
            touche(mc, GLFW.GLFW_KEY_ENTER);
        }, () -> lit(mc, "disponible") && attendu(0.6), 10, "or03-pseudo-refuse");
        pas("or-pseudo", () -> stable(mc, "om-pseudo"), () -> {
            cliquer(mc, "om-pseudo");
            for (int i = 0; i < 20; i++) {
                touche(mc, GLFW.GLFW_KEY_BACKSPACE);
            }
            ecrire(mc, "Corbeau");
            touche(mc, GLFW.GLFW_KEY_ENTER);
        }, () -> la(mc, "om-channel") && lit(mc, "Corbeau") && attendu(0.8), 12, "or04-canaux");
        deuxTailles(mc, "or04b-canaux");
        saisirRepli(mc, "or-canal-nom", "om-channel", "Quai-Nord");
        clicRepli(mc, "or-rejoindre", "om-join", () -> la(mc, "om-send") && lit(mc, "Renard") && attendu(1.0),
                "or05-canal");
        deuxTailles(mc, "or05b-canal");
        pas("or-anonymat", () -> {
            String vu = ((PhoneFallbackScreen) mc.screen).appWords();
            if (vu.contains("Maëlle") || vu.matches("(?s).*[0-9a-f]{8}-[0-9a-f]{4}-.*")) {
                echec("or-anonymat", "l'écran donne à lire un nom de joueur ou un identifiant");
            }
            if (!vu.contains("<b>vieux</b>")) {
                echec("or-anonymat", "le texte n'est pas montré tel quel : " + vu);
            }
        }, () -> true, 2, null);
        pas("or-envoyer", () -> stable(mc, "om-input"), () -> {
            cliquer(mc, "om-input");
            ecrire(mc, "J'y serai à l'aube.");
            touche(mc, GLFW.GLFW_KEY_ENTER);
        }, () -> lit(mc, "l'aube") && attendu(1.0), 10, "or06-envoye");
        relire(mc, "or-envoye-relu", (srv, sp) -> String.valueOf(
                dev.oneforallsurvival.phone.shadow.ShadowBook.get(srv).messageCount("quai-nord")), "2");
        clic(mc, "or-retour", "om-back", () -> la(mc, "om-row-0") && attendu(1.0), 10, "or07-liste");
        clic(mc, "or-rouvrir", "om-row-0", () -> la(mc, "om-leave") && lit(mc, "Renard"), 10, null);
        clic(mc, "or-quitter", "om-leave", () -> la(mc, "ask-1"), 8, "or08-quitter");
        clic(mc, "or-quitte", "ask-1", () -> la(mc, "om-channel") && attendu(1.0), 10, "or09-quitte");
        relire(mc, "or-quitte-relu", (srv, sp) -> String.valueOf(dev.oneforallsurvival.phone.shadow.ShadowBook.get(srv)
                .members("quai-nord").size()), "1");
        // « Messages précédents » : les anciens se posent au-dessus, la lecture ne bouge pas.
        saisirRepli(mc, "or-longue-nom", "om-channel", "Longue");
        clicRepli(mc, "or-longue", "om-join", () -> la(mc, "om-send") && lit(mc, "n109") && attendu(1.0), null);
        // Tout en haut d'un coup : un fil de cent messages est trop long pour l'aller-retour de defiler.
        pas("or-longue-haut", () -> {}, () -> {
            if (mc.screen instanceof PhoneFallbackScreen r) {
                if (r.widgets().containsKey("om-more")) {
                    return attendu(0.5);
                }
                Rect f = r.frameRect();
                for (int i = 0; i < 4; i++) {
                    r.mouseScrolled(f.x() + f.width() / 2.0, f.y() + 3.0, 1);
                }
            }
            return false;
        }, 25, null);
        pas("or-longue-lu", () -> {
            if (!lit(mc, "n010")) {
                echec("or-longue-lu", "le plus ancien de la page n'est pas sous les yeux : "
                        + ((PhoneFallbackScreen) mc.screen).appWords());
            }
        }, () -> true, 2, "or09b-avant-precedents");
        clic(mc, "or-precedents", "om-more", () -> mc.screen instanceof PhoneFallbackScreen r
                && !r.widgets().containsKey("om-more") && attendu(1.5), 10, "or09c-apres-precedents");
        pas("or-lecture-gardee", () -> {
            String vu = ((PhoneFallbackScreen) mc.screen).appWords();
            if (!vu.contains("n010") || vu.contains("n000")) {
                echec("or-lecture-gardee", "la lecture a bougé : " + vu);
            }
        }, () -> true, 2, null);
        clic(mc, "or-longue-retour", "om-back", () -> la(mc, "om-channel") && attendu(1.0), 10, null);

        pas("or-avion", () -> serveur(mc, (srv, sp) -> modeAvionDuJoueur(srv, sp, true)),
                () -> PhoneClient.last().map(p -> p.airplane()).orElse(false) && attendu(2.0), 15, "or10-avion");
        saisirRepli(mc, "or-canal-avion", "om-channel", "Quai-Nord");
        clicRepli(mc, "or-rejoindre-avion", "om-join", () -> lit(mc, "Pas de réseau") && attendu(0.8), "or11-refus");
        clic(mc, "or-fermer", "om-close", () -> la(mc, "app-shadow"), 10, null);
        echap(mc, "or-fin-echap");
        sortirCorrespondant(mc, "or-correspondant-sort");
        bilanDuPont();
    }

    /**
     * Mode {@code appel} (lot T3, tâche 11a) : un téléphone configuré avec une carte de Mairie, un correspondant simulé
     * ({@link JoueurDeTest}) qui a fondé Lagon et porte un téléphone avec sa carte, à 4 blocs ; l'application Téléphone
     * par de vrais clics sur les boîtes de la page : onglets, contact ajouté (nom accentué tapé dans le champ natif),
     * appel composé au clavier, décroché du correspondant, Silence et Haut-parleur, île, raccroché, appels entrants
     * (déverrouillé, verrouillé refusé, verrouillé répondu), numéro inconnu. Chaque étape relue au serveur intégré.
     */
    private static void composerAppel(Minecraft mc) {
        if (SERVEUR != null || !web) {
            echec("appel", "le mode appel se joue en monde solo, dans la page (MCEF)");
            return;
        }
        preparerAppels(mc, "appel");

        // 1. Déverrouiller, l'application Téléphone, ses trois onglets.
        ouvrir(mc, "appel-ouverture-1", Lock.LOCKED, null);
        pas("appel-deverrouillage", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED) && cible(mc, "app-phone") && attendu(0.6), 15, null);
        clic(mc, "appel-appli", "app-phone", () -> stable(mc, "tel-tab-recents") && attendu(1.0), 10, null);
        clic(mc, "appel-onglet-recents", "tel-tab-recents", () -> stable(mc, "tel-tab-keypad") && attendu(0.8), 10,
                "t01-recents");
        clic(mc, "appel-onglet-contacts", "tel-tab-contacts", () -> stable(mc, "contact-add") && attendu(0.8), 10,
                "t02-contacts");
        clic(mc, "appel-onglet-clavier", "tel-tab-keypad", () -> stable(mc, "dial-call") && attendu(0.8), 10,
                "t03-clavier");

        // 2. Un contact : nom accentué dans le champ natif, numéro du correspondant.
        clic(mc, "appel-onglet-contacts-2", "tel-tab-contacts", () -> stable(mc, "contact-add") && attendu(0.4), 10,
                null);
        clic(mc, "appel-contact-nouveau", "contact-add", () -> stable(mc, "cform-name") && attendu(0.6), 10, null);
        clic(mc, "appel-contact-champ-nom", "cform-name", () -> attendu(0.3), 5, null);
        pas("appel-contact-nom", () -> ecrire(mc, CONTACT), () -> attendu(0.4), 3, null);
        clic(mc, "appel-contact-champ-numero", "cform-number", () -> attendu(0.3), 5, null);
        pas("appel-contact-numero", () -> taper(mc, numeroCorr), () -> attendu(0.6), 3, "t04-contact-saisi");
        pas("appel-contact-saisie-relue", () -> releveDemande = false, () -> {
            JsonObject r = demander(mc, "{nom:(document.getElementById('cform-name')||{}).value||'',chiffres:"
                    + "((document.getElementById('cform-number')||{}).value||'').replace(/\\s+/g,'').length}");
            if (r == null) {
                return false;
            }
            String nom = r.get("nom").getAsString();
            int n = r.get("chiffres").getAsInt();
            journal("feuille du contact : nom « " + nom + " », " + n + " chiffre(s) (" + numeroCorr.length()
                    + " attendus)");
            if (!CONTACT.equals(nom) || n != numeroCorr.length()) {
                echec("appel-contact-saisie-relue", "nom « " + nom + " », " + n + " chiffre(s)");
            }
            return true;
        }, 5, null);
        clic(mc, "appel-contact-enregistrer", "cform-save", () -> {
            String s = lu(mc, "contact", (srv, sp) -> simJoueur == null ? "?" : String.valueOf(
                    dev.oneforallsurvival.phone.call.PhoneDirectory.get(srv).contacts(simJoueur).stream()
                            .anyMatch(c -> c.number().equals(numeroCorr) && c.name().equals(CONTACT))));
            return "true".equals(s) && !cible(mc, "cform-save") && stable(mc, "contact-0") && attendu(0.8);
        }, 10, "t05-contact-dans-la-liste");

        // 3. Composer au clavier, bouton vert : « Appel… », la sonnerie au serveur.
        clic(mc, "appel-onglet-clavier-2", "tel-tab-keypad", () -> stable(mc, "dial-call") && attendu(0.4), 10, null);
        auClavier(mc, "appel-clavier-numero", () -> numeroCorr, "t06-numero-au-clavier");
        pas("appel-veille", () -> LU.remove("veille"), () -> {
            veille = lu(mc, "veille", (srv, sp) -> consommation(sp.serverLevel()));
            return !veille.isEmpty() && attendu(0.2);
        }, 3, null);
        pas("appel-veille-releve", () -> journal("consommation des antennes avant l'appel : " + veille), () -> true, 1,
                null);
        clic(mc, "appel-bouton-vert", "dial-call", () -> {
            String s = lu(mc, "sonne", (srv, sp) -> dev.oneforallsurvival.phone.call.CallService.callOf(corr())
                    .map(x -> x.state().name()).orElse("aucun"));
            return phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.OUTGOING) && "RINGING".equals(s)
                    && stable(mc, "call-hangup") && attendu(0.8);
        }, 10, "t07-appel-sortant");

        // 4. Le correspondant décroche ; Silence et Haut-parleur relus au serveur.
        pas("appel-decroche", () -> serveur(mc, (srv, sp) -> dev.oneforallsurvival.phone.call.CallService.callOf(corr())
                .ifPresent(x -> dev.oneforallsurvival.phone.call.CallService.answer(corr(), x.id()))),
                () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.ACTIVE) && attendu(3.3), 10,
                "t08-en-cours-minuteur");
        clic(mc, "appel-silence", "call-mute", () -> "true".equals(lu(mc, "muet", (srv, sp) ->
                dev.oneforallsurvival.phone.call.CallService.callOf(sp).map(x -> String.valueOf(x.callerMuted()))
                        .orElse("?"))) && attendu(0.5), 10, null);
        clic(mc, "appel-haut-parleur", "call-speaker", () -> "true true".equals(lu(mc, "hp", (srv, sp) ->
                dev.oneforallsurvival.phone.call.CallService.callOf(sp).map(x -> x.callerMuted() + " "
                        + x.callerSpeaker()).orElse("?"))) && attendu(0.8), 10, "t09-silence-haut-parleur");

        // 5. Quitter l'écran d'appel ; bouton vert champ vide pendant l'appel ; île ; raccrocher.
        clic(mc, "appel-quitter-ecran", "home-bar", () -> !cible(mc, "call-hangup") && stable(mc, "dial-call")
                && attendu(0.8), 10, "t10-clavier-pendant-l-appel");
        pas("appel-champ-vide", () -> stable(mc, "dial-back"), () -> dernierAppuiNs = 0, () -> {
            if (cible(mc, "dial-back")) {
                if ((dernierAppuiNs == 0 || secondes(dernierAppuiNs) >= 0.2) && stable(mc, "dial-back")) {
                    cliquer(mc, "dial-back");
                    dernierAppuiNs = System.nanoTime();
                }
                return false;
            }
            return secondes(dernierAppuiNs) >= 0.8;
        }, 15, null);
        pas("appel-vert-pendant-l-appel", () -> stable(mc, "dial-call"), () -> {
            composesAvant = SORTES_DU_PONT.getOrDefault("callDial", 0);
            cliquer(mc, "dial-call");
        }, () -> stable(mc, "call-hangup") && attendu(0.8), 10, "t11-vert-champ-vide-ramene-a-l-appel");
        pas("appel-vert-releve", () -> releveDemande = false, () -> {
            JsonObject r = demander(mc, "{champ:" + texteDe("dial-number") + "}");
            if (r == null) {
                return false;
            }
            int envoyes = SORTES_DU_PONT.getOrDefault("callDial", 0) - composesAvant;
            String champ = r.get("champ").getAsString();
            journal("bouton vert champ vide pendant l'appel : callDial envoyé(s) " + envoyes + ", champ "
                    + (champ.isEmpty() ? "vide" : "rempli (" + champ.replaceAll("\\D", "").length() + " chiffres)"));
            if (envoyes != 0 || !champ.isEmpty()) {
                echec("appel-vert-releve", "champ « rempli » ou appel composé : " + envoyes + " envoi(s)");
            }
            return true;
        }, 5, null);
        clic(mc, "appel-quitter-ecran-2", "home-bar", () -> !cible(mc, "call-hangup") && stable(mc, "tel-close")
                && attendu(0.6), 10, null);
        clic(mc, "appel-fermer-appli", "tel-close", () -> stable(mc, "island") && stable(mc, "app-phone")
                && attendu(1.0), 10, "t12-ile-sur-l-accueil");
        clic(mc, "appel-ile", "island", () -> stable(mc, "call-hangup") && attendu(0.8), 10, "t13-retour-par-l-ile");
        clic(mc, "appel-raccrocher", "call-hangup",
                () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.NONE) && attendu(0.7), 10,
                "t14-fin-de-l-appel");
        pas("appel-fin-serveur", () -> {}, () -> {
            String s = lu(mc, "fin", (srv, sp) -> dev.oneforallsurvival.phone.call.CallService.callOf(sp).isPresent()
                    + "|" + consommation(sp.serverLevel()));
            if (!s.startsWith("false|")) {
                return false;
            }
            boolean revenue = s.substring(6).equals(veille);
            if (revenue || attendu(6)) {
                String fin = appel().map(c -> cleDuMessage(c.message())).orElse("");
                journal("fin de l'appel : message « " + fin + " », fins au serveur " + FINS_APPEL
                        + ", consommation " + s.substring(6) + " (veille " + veille + ")");
                if (!revenue) {
                    echec("appel-fin-serveur", "consommation " + s.substring(6) + " au lieu de " + veille);
                }
                if (!fin.endsWith("call.ended.hung_up")) {
                    echec("appel-fin-serveur", "message de fin « " + fin + " »");
                }
                return true;
            }
            return false;
        }, 10, null);

        // 6. Appels entrants : déverrouillé ; puis verrouillé, refusé ; puis verrouillé, répondu.
        pas("appel-entrant", () -> corrAppelle(mc), () -> phase(
                dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.INCOMING) && stable(mc, "call-answer")
                && attendu(0.8), 10, "t15-entrant-deverrouille");
        pas("appel-entrant-abandon", () -> serveur(mc, (srv, sp) ->
                dev.oneforallsurvival.phone.call.CallService.hangUp(corr(), appelCorr)),
                () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.NONE) && attendu(3.0), 10, null);
        echap(mc, "appel-echap-1");
        ouvrir(mc, "appel-ouverture-2", Lock.LOCKED, null);
        pas("appel-entrant-verrouille", () -> corrAppelle(mc), () -> phase(
                dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.INCOMING) && stable(mc, "call-decline")
                && attendu(0.8), 10, "t16-entrant-verrouille");
        clic(mc, "appel-refuser", "call-decline", () -> FINS_APPEL.contains(appelCorr + ":DECLINED")
                && phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.NONE) && attendu(0.7), 10,
                "t17-refuse");
        pas("appel-refus-releve", () -> {}, () -> attendu(2.5), 4, null);
        pas("appel-entrant-3", () -> corrAppelle(mc), () -> phase(
                dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.INCOMING) && stable(mc, "call-answer")
                && attendu(0.5), 10, null);
        clic(mc, "appel-repondre", "call-answer", () -> "ACTIVE".equals(lu(mc, "repondu", (srv, sp) ->
                dev.oneforallsurvival.phone.call.CallService.callOf(sp).map(x -> x.state().name()).orElse("aucun")))
                && phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.ACTIVE) && stable(mc, "call-hangup")
                && attendu(2.3), 10, "t18-repondu-ecran-verrouille");
        clic(mc, "appel-raccrocher-2", "call-hangup", () -> FINS_APPEL.contains(appelCorr + ":HUNG_UP")
                && phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.NONE) && attendu(3.0), 10, null);

        // 7. Un numéro inconnu.
        pas("appel-deverrouillage-2", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED) && cible(mc, "app-phone") && attendu(0.6), 15, null);
        clic(mc, "appel-appli-2", "app-phone", () -> stable(mc, "tel-tab-keypad") && attendu(1.0), 10, null);
        clic(mc, "appel-onglet-clavier-3", "tel-tab-keypad", () -> stable(mc, "dial-call") && attendu(0.4), 10, null);
        auClavier(mc, "appel-clavier-inconnu", () -> INCONNU, null);
        pas("appel-inconnu", () -> stable(mc, "dial-call"), () -> {
            composesAvant = SORTES_DU_PONT.getOrDefault("callDial", 0);
            cliquer(mc, "dial-call");
        }, () -> {
            String k = appel().map(c -> cleDuMessage(c.message())).orElse("");
            return SORTES_DU_PONT.getOrDefault("callDial", 0) > composesAvant && !k.isEmpty()
                    && !k.contains("call.ended") && attendu(0.9);
        }, 10, "t19-numero-inconnu");
        pas("appel-inconnu-releve", () -> journal("numéro inconnu : message « "
                + appel().map(c -> cleDuMessage(c.message())).orElse("") + " », appels au serveur "
                + dev.oneforallsurvival.phone.call.CallService.calls().size()), () -> attendu(2.5), 4, null);
        echap(mc, "appel-echap-fin");
        pas("appel-correspondant-sort", () -> serveur(mc, (srv, sp) -> {
            if (ecouteAppels != null) {
                dev.oneforallsurvival.phone.call.CallService.removeListener(ecouteAppels);
            }
            JoueurDeTest j = correspondant;
            if (j != null && j.connecte()) {
                j.quitter();
            }
            correspondant = null;
        }), () -> correspondant == null, 5, null);
        bilanDuPont();
    }

    // --- Face ID et « Partager mon numéro » (retours d'essai du 27/11, lot B) ------------------------------------------

    /** L'instant où la page de l'ouverture par le visage a répondu (0 avant). */
    private static long faceVueNs;
    /** Un {@code UPDATE} a remplacé l'{@code OPEN} avant que la page de l'ouverture en cours soit prête. */
    private static boolean updateAvantPret;

    /** Vrai une fois le téléphone tenu vu plein par le client. */
    private static boolean batteriePleine(Minecraft mc) {
        return PhoneItem.stored(mc.player.getMainHandItem()) >= PhoneConfig.capacity();
    }

    /**
     * Charge à 100 % le téléphone tenu (écran fermé) : la première dépense le fait passer à 99 %, et l'{@code UPDATE}
     * qui le dit arrive avant que la page soit prête.
     */
    private static void chargerAFond(Minecraft mc, String nom) {
        pas(nom, () -> serveur(mc, (srv, sp) -> PhoneItem.store(sp.getMainHandItem(), PhoneConfig.capacity())),
                () -> batteriePleine(mc) && attendu(0.5), 5, null);
    }

    /**
     * Ouvre le téléphone par un vrai clic droit, note si un {@code UPDATE} a précédé la page prête, puis évalue
     * {@code objet} dans la page ; {@code juger} reçoit sa réponse une fois. L'image est prise {@code delai} secondes
     * après.
     */
    private static void ouvertureParLeVisage(Minecraft mc, String nom, String objet,
            java.util.function.Consumer<JsonObject> juger, double delai, String image) {
        pas(nom, () -> {
            faceVueNs = 0;
            updateAvantPret = false;
            releveDemande = false;
            ouvertures++;
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        }, () -> {
            if (!(mc.screen instanceof PhoneWebScreen w)) {
                return false;
            }
            if (!w.pageReady()) {
                updateAvantPret |= w.state().kind() == Kind.UPDATE;
                return false;
            }
            JsonObject r = demander(mc, objet);
            if (r == null) {
                return false;
            }
            if (faceVueNs == 0) {
                faceVueNs = System.nanoTime();
                journal(nom + " : page prête ; UPDATE reçu avant : " + updateAvantPret + " ; " + resume());
                if (!updateAvantPret) {
                    echec(nom, "aucun UPDATE avant la page prête : l'essai ne prouve rien");
                }
                juger.accept(r);
            }
            return secondes(faceVueNs) >= delai;
        }, 20, image);
    }
    /** Le numéro d'entité du second joueur d'essai, lu au serveur intégré (-1 avant). */
    private static int idCorr = -1;
    private static volatile String partage = "";

    private static boolean dernierResultat(Result r) {
        return PhoneClient.last().map(p -> p.last() == r).orElse(false);
    }

    /**
     * Mode {@code faceid} : page (MCEF), monde solo. Le téléphone configuré (code {@value #CODE}, carte de Mairie) et le
     * second joueur d'essai (Maelle, carte de Lagon) de {@link #preparerAppels}.
     */
    private static void composerFaceId(Minecraft mc) {
        if (SERVEUR != null || !web) {
            echec("faceid", "le mode faceid se joue en monde solo, dans la page (MCEF)");
            return;
        }
        preparerAppels(mc, "faceid");

        // 1. Face ID activé dans les Réglages : l'interrupteur, puis le code au clavier.
        ouvrir(mc, "faceid-ouverture-1", Lock.LOCKED, null);
        pas("faceid-deverrouillage", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED) && cible(mc, "app-settings") && attendu(0.6), 15, null);
        clic(mc, "faceid-reglages", "app-settings", () -> stable(mc, "row-faceid") && attendu(0.8), 10,
                "f00-reglages-face-id-coupe");
        clic(mc, "faceid-interrupteur", "row-faceid", () -> stable(mc, "key-0") && attendu(0.8), 10,
                "f01-code-pour-face-id");
        pas("faceid-code", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> dernierResultat(Result.FACE_ID_ON) && PhoneClient.last().map(PhoneStatePacket::faceId)
                        .orElse(false) && stable(mc, "row-faceid") && attendu(1.2), 10, "f02-face-id-active");
        pas("faceid-relu-au-serveur", () -> {}, () -> {
            String v = lu(mc, "faceid-actif", (srv, sp) -> PhoneItem.phoneId(sp.getMainHandItem())
                    .map(id -> Boolean.toString(dev.oneforallsurvival.phone.PhoneData.get(srv).record(id).faceId()))
                    .orElse("?"));
            if ("false".equals(v)) {
                echec("faceid-relu-au-serveur", "Face ID coupé au serveur");
                return true;
            }
            return "true".equals(v);
        }, 5, null);
        echap(mc, "faceid-echap-1");

        // 2. Réouverture à 100 %, visage découvert : déverrouillé par le serveur, animation sur l'écran verrouillé, puis
        // l'accueil.
        chargerAFond(mc, "faceid-batterie-pleine");
        ouvertureParLeVisage(mc, "faceid-ouverture-visage", "{c:document.getElementById('phone').className}", r -> {
            String classes = r.get("c").getAsString();
            journal("ouverture par le visage : classes « " + classes + " »");
            if (!classes.contains("face-scan")) {
                echec("faceid-ouverture-visage", "pas d'animation Face ID : classes « " + classes + " »");
            }
        }, 0.45, "f03-face-id-animation");
        pas("faceid-accueil", () -> {}, () -> etat(Lock.UNLOCKED) && stable(mc, "app-phone") && attendu(1.0), 10,
                "f04-accueil-par-le-visage");
        echap(mc, "faceid-echap-2");

        // 3. Tête couverte, de nouveau à 100 % : le pavé, « Visage non reconnu ».
        pas("faceid-casque", () -> serveur(mc, (srv, sp) -> sp.setItemSlot(EquipmentSlot.HEAD,
                new ItemStack(Items.IRON_HELMET))), () -> !mc.player.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), 5,
                null);
        chargerAFond(mc, "faceid-batterie-pleine-casque");
        ouvertureParLeVisage(mc, "faceid-non-reconnu", "{msg:" + texteDe("lock-msg") + "}", r -> {
            String msg = r.get("msg").getAsString();
            journal("tête couverte : « " + msg + " »");
            if (!"Visage non reconnu".equals(msg)) {
                echec("faceid-non-reconnu", "message « " + msg + " »");
            }
        }, 1.0, "f05-visage-non-reconnu");
        pas("faceid-decouvert", () -> serveur(mc, (srv, sp) -> sp.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY)),
                () -> mc.player.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), 5, null);
        pas("faceid-code-apres-casque", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED) && cible(mc, "app-phone") && attendu(0.8), 15, null);

        // 4. « Partager mon numéro » : le second joueur à 4 blocs au nord, en vue (les antennes sont à l'est et à l'ouest).
        pas("partage-place", () -> serveur(mc, (srv, sp) -> {
            ServerPlayer c = corr();
            if (c != null) {
                BlockPos ici = sp.blockPosition().north(4);
                c.teleportTo(sp.serverLevel(), ici.getX() + 0.5, ici.getY(), ici.getZ() + 0.5, 180f, 0f);
                idCorr = c.getId();
                correspondant.composantsRecus();
            }
        }), () -> idCorr >= 0, 5, null);
        clic(mc, "partage-appli", "app-phone", () -> stable(mc, "tel-tab-contacts") && attendu(1.0), 10, null);
        clic(mc, "partage-contacts", "tel-tab-contacts", () -> stable(mc, "contact-share") && attendu(0.8), 10,
                "f06-contacts");
        clic(mc, "partage-ouvrir", "contact-share", () -> stable(mc, "share-" + idCorr) && attendu(1.0), 10,
                "f07-partager-mon-numero");
        // Le numéro d'entité n'est connu qu'au pas « partage-place » : la cible se lit au moment du pas.
        pas("partage-envoyer", () -> stable(mc, "share-" + idCorr), () -> cliquer(mc, "share-" + idCorr), () -> {
            String recu = lu(mc, "offre-recue", (srv, sp) -> {
                List<String> liens = new ArrayList<>();
                for (Component c : correspondant.composantsRecus()) {
                    liens.addAll(JoueurDeTest.commandes(c));
                }
                if (!liens.isEmpty()) {
                    partage = liens.get(0);
                }
                return partage;
            });
            return recu.startsWith("/phoneshare accept ") && attendu(0.9);
        }, 10, "f08-numero-envoye");
        pas("partage-accepte", () -> serveur(mc, (srv, sp) -> {
            ServerPlayer c = corr();
            journal("le second joueur clique : " + partage);
            srv.getCommands().performPrefixedCommand(c.createCommandSourceStack(), partage.substring(1));
        }), () -> {
            String fiche = lu(mc, "fiche", (srv, sp) -> {
                ServerPlayer c = corr();
                return c == null ? "?" : PhoneSims.line(srv, c.getMainHandItem())
                        .flatMap(l -> dev.oneforallsurvival.phone.call.PhoneDirectory.get(srv).nameOf(l.simId(),
                                numeroJoueur)).orElse("");
            });
            return !fiche.isEmpty() && avisDansLeChat(mc, "message.oneforallsurvival.call.share.accepted") > 0
                    && attendu(0.8);
        }, 10, "f09-accepte");
        pas("partage-bilan", () -> journal("fiche de Maelle : « " + LU.getOrDefault("fiche", "") + " » pour le numéro du"
                + " joueur ; « accepté » dans le chat du joueur : " + avisDansLeChat(mc,
                "message.oneforallsurvival.call.share.accepted")), () -> true, 1, null);

        // 5. Carte suspendue : la feuille ne montre personne, et dit pourquoi.
        clic(mc, "partage-fermer", "share-close", () -> stable(mc, "contact-share") && attendu(0.8), 10, null);
        pas("partage-carte-suspendue", () -> serveur(mc, (srv, sp) -> PhoneOperators.get(srv).setState(simJoueur,
                dev.oneforallsurvival.phone.net.SimCard.State.SUSPENDED)), () -> PhoneClient.last()
                        .map(p -> p.net().sim() == PhoneSims.Validity.SUSPENDED).orElse(false) && attendu(0.8), 10,
                null);
        clic(mc, "partage-rouvrir", "contact-share", () -> stable(mc, "share-close") && attendu(0.6), 10, null);
        pas("partage-sans-carte", () -> releveDemande = false, () -> {
            JsonObject r = demander(mc, "{msg:" + texteDe("share-msg") + ",liste:" + texteDe("share-list") + "}");
            if (r == null || !attendu(0.5)) {
                return false;
            }
            String msg = r.get("msg").getAsString();
            String liste = r.get("liste").getAsString();
            journal("carte suspendue : mot « " + msg + " », liste « " + liste + " »");
            if (!Component.translatable("message.oneforallsurvival.call.share.no_line").getString().equals(msg)
                    || !"Carte SIM active requise".equals(liste)) {
                echec("partage-sans-carte", "mot « " + msg + " », liste « " + liste + " »");
            }
            return true;
        }, 8, "f10-sans-carte-active");
        echap(mc, "partage-echap");
        pas("faceid-correspondant-sort", () -> serveur(mc, (srv, sp) -> {
            if (ecouteAppels != null) {
                dev.oneforallsurvival.phone.call.CallService.removeListener(ecouteAppels);
            }
            JoueurDeTest j = correspondant;
            if (j != null && j.connecte()) {
                j.quitter();
            }
            correspondant = null;
        }), () -> correspondant == null, 5, null);
        bilanDuPont();
    }

    // --- Le clavier et le voice chat (retours d'essai du 27/11) --------------------------------------------------------

    /** Les caractères que tape la rangée du haut d'un clavier AZERTY sans Maj, de 0 à 9. */
    private static final String AZERTY = "à&é\"'(-è_ç";
    /** Le nom tapé par de vraies touches dans la feuille « Nouveau contact » (mode {@code clavier}). */
    private static final String NOM_AU_CLAVIER = "é&'èçà a12";
    /** Les événements {@code InputEvent.Key} de Forge relevés pendant le mode {@code clavier} : « touche:action ». */
    private static final List<String> TOUCHES_FORGE = new ArrayList<>();

    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        if (ACTIF && "clavier".equals(MODE)) {
            TOUCHES_FORGE.add(event.getKey() + ":" + event.getAction());
        }
    }

    /**
     * Une touche réelle : appui puis relâchement par le gestionnaire de clavier du jeu (comme le rappel de GLFW), et le
     * caractère {@code c} entre les deux s'il n'est pas nul (comme le rappel de caractère de GLFW).
     */
    private static void toucheReelle(Minecraft mc, int key, char c) {
        long fenetre = mc.getWindow().getWindow();
        int scan = GLFW.glfwGetKeyScancode(key);
        mc.keyboardHandler.keyPress(fenetre, key, scan, GLFW.GLFW_PRESS, 0);
        if (c != 0) {
            try {
                java.lang.reflect.Method m = net.minecraft.client.KeyboardHandler.class.getDeclaredMethod("charTyped",
                        long.class, int.class, int.class);
                m.setAccessible(true);
                m.invoke(mc.keyboardHandler, fenetre, (int) c, 0);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("caractère non tapé", e);
            }
        }
        mc.keyboardHandler.keyPress(fenetre, key, scan, GLFW.GLFW_RELEASE, 0);
    }

    /** Des chiffres au pavé numérique (le caractère du chiffre, pavé verrouillé en chiffres). */
    private static void auPave(Minecraft mc, String chiffres) {
        for (char c : chiffres.toCharArray()) {
            toucheReelle(mc, GLFW.GLFW_KEY_KP_0 + (c - '0'), c);
        }
    }

    /** Des chiffres à la rangée du haut d'un clavier AZERTY, sans Maj : la touche du chiffre, le caractère « & é " ' ( … ». */
    private static void rangeeAzerty(Minecraft mc, String chiffres) {
        for (char c : chiffres.toCharArray()) {
            toucheReelle(mc, GLFW.GLFW_KEY_0 + (c - '0'), AZERTY.charAt(c - '0'));
        }
    }

    @Nullable
    private static net.minecraft.client.KeyMapping liaison(Minecraft mc, String nom) {
        for (net.minecraft.client.KeyMapping k : mc.options.keyMappings) {
            if (nom.equals(k.getName())) {
                return k;
            }
        }
        return null;
    }

    /** Vrai une fois le téléphone déverrouillé ; un faux code parti fait échouer le pas (un chiffre compté deux fois). */
    private static boolean deverrouilleSansFauxCode(Minecraft mc, String nom) {
        if (etat(Lock.UNLOCKED) && cible(mc, "app-phone") && attendu(0.6)) {
            return true;
        }
        if (PhoneClient.last().map(p -> p.last() == Result.WRONG_CODE).orElse(false)) {
            echec(nom, "un faux code est parti : " + resume());
            return true;
        }
        return false;
    }

    /**
     * Mode {@code clavier} : page (MCEF), monde solo. Téléphone configuré (code {@value #CODE}), correspondant simulé ;
     * le code tapé au pavé puis à la rangée du haut (AZERTY sans Maj), un numéro composé au pavé et appelé par
     * l'Entrée du pavé, puis la touche « parler » du voice chat téléphone ouvert. Effets relus au serveur et dans la page.
     */
    private static void composerClavier(Minecraft mc) {
        if (SERVEUR != null || !web) {
            echec("clavier", "le mode clavier se joue en monde solo, dans la page (MCEF)");
            return;
        }
        preparerAppels(mc, "clavier");

        // 1. Le code au pavé numérique : un 9 effacé par Retour arrière, puis le code. Un chiffre compté deux fois, ou
        // un Retour arrière perdu, enverrait un faux code.
        ouvrir(mc, "clavier-ouverture-1", Lock.LOCKED, "k00-verrouille");
        pas("clavier-pave-code", () -> stable(mc, "key-0"), () -> {
            journal("pavé numérique : scancodes KP_0 " + GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_KP_0) + ", KP_9 "
                    + GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_KP_9) + ", Entrée du pavé "
                    + GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_KP_ENTER) + ", Retour arrière "
                    + GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_BACKSPACE));
            auPave(mc, "9");
            toucheReelle(mc, GLFW.GLFW_KEY_BACKSPACE, (char) 0);
            auPave(mc, CODE);
        }, () -> deverrouilleSansFauxCode(mc, "clavier-pave-code"), 10, "k01-deverrouille-au-pave");
        echap(mc, "clavier-echap-1");

        // 2. Le code à la rangée du haut, caractères d'un clavier AZERTY sans Maj.
        ouvrir(mc, "clavier-ouverture-2", Lock.LOCKED, null);
        pas("clavier-rangee-code", () -> stable(mc, "key-0"), () -> {
            journal("rangée du haut : scancodes 0 " + GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_0) + ", 1 "
                    + GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_1) + ", 9 " + GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_9));
            rangeeAzerty(mc, CODE);
        }, () -> deverrouilleSansFauxCode(mc, "clavier-rangee-code"), 10, "k02-deverrouille-rangee-azerty");

        // 3. Le numéro au pavé (un chiffre de trop effacé), appelé par l'Entrée du pavé.
        clic(mc, "clavier-appli", "app-phone", () -> stable(mc, "tel-tab-keypad") && attendu(1.0), 10, null);
        clic(mc, "clavier-onglet-clavier", "tel-tab-keypad", () -> stable(mc, "dial-call") && attendu(0.6), 10, null);
        pas("clavier-numero-au-pave", () -> stable(mc, "dial-call"), () -> {
            auPave(mc, numeroCorr + "7");
            toucheReelle(mc, GLFW.GLFW_KEY_BACKSPACE, (char) 0);
        }, () -> attendu(0.8), 5, "k03-numero-au-pave");
        pas("clavier-numero-relu", () -> releveDemande = false, () -> {
            JsonObject r = demander(mc, "{champ:" + texteDe("dial-number") + "}");
            if (r == null) {
                return false;
            }
            String vus = r.get("champ").getAsString().replaceAll("\\D", "");
            journal("numéro au pavé : " + vus.length() + " chiffre(s), attendu " + numeroCorr.length()
                    + (vus.equals(numeroCorr) ? " (identique)" : " (différent)"));
            if (!vus.equals(numeroCorr)) {
                echec("clavier-numero-relu", vus.length() + " chiffre(s) au lieu de " + numeroCorr.length());
            }
            return true;
        }, 5, null);
        pas("clavier-entree-du-pave", () -> stable(mc, "dial-call"), () -> {
            composesAvant = SORTES_DU_PONT.getOrDefault("callDial", 0);
            toucheReelle(mc, GLFW.GLFW_KEY_KP_ENTER, (char) 0);
        }, () -> {
            String s = lu(mc, "sonne-clavier", (srv, sp) -> dev.oneforallsurvival.phone.call.CallService
                    .callOf(corr()).map(x -> x.state().name()).orElse("aucun"));
            return phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.OUTGOING) && "RINGING".equals(s)
                    && stable(mc, "call-hangup") && attendu(0.8);
        }, 10, "k04-appel-par-l-entree-du-pave");
        pas("clavier-un-seul-appel", () -> {
            int n = SORTES_DU_PONT.getOrDefault("callDial", 0) - composesAvant;
            journal("Entrée du pavé : " + n + " callDial envoyé(s)");
            if (n != 1) {
                echec("clavier-un-seul-appel", n + " callDial au lieu de 1");
            }
        }, () -> true, 1, null);
        clic(mc, "clavier-raccrocher", "call-hangup",
                () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.NONE) && attendu(2.5), 10, null);

        // 3 bis. Les champs de saisie de la feuille « Nouveau contact » (essai du 30/11) : nom tapé par de vraies touches
        // (rangée du haut AZERTY sans Maj, lettre, espace, pavé numérique), numéro au pavé puis à la rangée du haut sans
        // Maj, un chiffre de trop effacé. Les événements reçus par la page sont relevés (diagnostic).
        clic(mc, "clavier-onglet-contacts", "tel-tab-contacts", () -> stable(mc, "contact-add") && attendu(0.6), 10, null);
        clic(mc, "clavier-contact-nouveau", "contact-add", () -> stable(mc, "cform-name") && attendu(0.6), 10, null);
        pas("clavier-contact-temoin", () -> executerDansLaPage((PhoneWebScreen) mc.screen,
                "window.__k=[];['keydown','keypress','keyup'].forEach(function(t){document.addEventListener(t,function(e){"
                + "window.__k.push(t.charAt(3)+':'+e.key+':'+e.keyCode+':'+e.code+(e.defaultPrevented?':x':''));},true);});"
                + "document.addEventListener('input',function(e){window.__k.push('i:'+e.inputType+':'+e.data);},true);"),
                () -> attendu(0.2), 3, null);
        clic(mc, "clavier-contact-champ-nom", "cform-name", () -> attendu(0.4), 5, null);
        pas("clavier-contact-nom", () -> {
            int[][] touches = {{GLFW.GLFW_KEY_2, 'é'}, {GLFW.GLFW_KEY_1, '&'}, {GLFW.GLFW_KEY_4, '\''},
                    {GLFW.GLFW_KEY_7, 'è'}, {GLFW.GLFW_KEY_9, 'ç'}, {GLFW.GLFW_KEY_0, 'à'}, {GLFW.GLFW_KEY_SPACE, ' '},
                    {GLFW.GLFW_KEY_Q, 'a'}, {GLFW.GLFW_KEY_KP_1, '1'}, {GLFW.GLFW_KEY_KP_2, '2'}};
            for (int[] t : touches) {
                toucheReelle(mc, t[0], (char) t[1]);
            }
        }, () -> attendu(0.5), 3, null);
        clic(mc, "clavier-contact-champ-numero", "cform-number", () -> attendu(0.4), 5, null);
        pas("clavier-contact-numero", () -> {
            int moitie = numeroCorr.length() / 2;
            auPave(mc, numeroCorr.substring(0, moitie));
            rangeeAzerty(mc, numeroCorr.substring(moitie) + "4");
            toucheReelle(mc, GLFW.GLFW_KEY_BACKSPACE, (char) 0);
        }, () -> attendu(0.6), 3, "k03b-contact-au-clavier");
        pas("clavier-contact-relu", () -> releveDemande = false, () -> {
            JsonObject r = demander(mc, "{nom:(document.getElementById('cform-name')||{}).value||'',numero:"
                    + "((document.getElementById('cform-number')||{}).value||''),evenements:(window.__k||[]).join(' ')}");
            if (r == null) {
                return false;
            }
            String nom = r.get("nom").getAsString();
            String chiffres = r.get("numero").getAsString().replaceAll("\\s+", "");
            journal("feuille au clavier : nom « " + nom + " » (attendu « " + NOM_AU_CLAVIER + " »), numéro « "
                    + r.get("numero").getAsString() + " » (" + (chiffres.equals(numeroCorr) ? "identique" : "différent")
                    + ") ; événements de la page : " + r.get("evenements").getAsString());
            if (!NOM_AU_CLAVIER.equals(nom)) {
                echec("clavier-contact-relu", "nom « " + nom + " »");
            }
            if (!chiffres.equals(numeroCorr)) {
                echec("clavier-contact-relu", "numéro « " + chiffres + " » au lieu de " + numeroCorr.length()
                        + " chiffres attendus");
            }
            return true;
        }, 5, null);
        clic(mc, "clavier-contact-annuler", "cform-cancel", () -> !cible(mc, "cform-name") && attendu(0.6), 10, null);
        clic(mc, "clavier-onglet-clavier-2", "tel-tab-keypad", () -> stable(mc, "dial-call") && attendu(0.4), 10, null);

        // 4. Le voice chat, téléphone ouvert : l'événement de Forge part pour « parler » (appui et relâchement), pas
        // pour un chiffre, et l'écran reste le téléphone.
        pas("clavier-voix", () -> mc.screen instanceof PhoneWebScreen, () -> {
            net.minecraft.client.KeyMapping parler = liaison(mc, "key.push_to_talk");
            net.minecraft.client.KeyMapping chuchoter = liaison(mc, "key.whisper");
            if (parler == null || chuchoter == null) {
                echec("clavier-voix", "liaisons du voice chat absentes (Simple Voice Chat non chargé ?)");
                return;
            }
            // Simple Voice Chat ne lie « parler » et « chuchoter » à aucune touche par défaut : liées ici en mémoire
            // seulement (options.txt n'est jamais réécrit par l'automate), puis rendues. « Chuchoter » prend un chiffre
            // du pavé : une touche du voice chat l'emporte sur le téléphone, quelle qu'elle soit.
            com.mojang.blaze3d.platform.InputConstants.Key avantParler = parler.getKey();
            com.mojang.blaze3d.platform.InputConstants.Key avantChuchoter = chuchoter.getKey();
            if (parler.isUnbound()) {
                parler.setKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_CAPS_LOCK));
            }
            if (chuchoter.isUnbound()) {
                chuchoter.setKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_KP_5));
            }
            net.minecraft.client.KeyMapping.resetMapping();
            try {
                int touche = parler.getKey().getValue();
                int t = chuchoter.getKey().getValue();
                TOUCHES_FORGE.clear();
                toucheReelle(mc, GLFW.GLFW_KEY_KP_1, '1');
                List<String> pourUnChiffre = new ArrayList<>(TOUCHES_FORGE);
                TOUCHES_FORGE.clear();
                toucheReelle(mc, touche, (char) 0);
                List<String> pourParler = new ArrayList<>(TOUCHES_FORGE);
                TOUCHES_FORGE.clear();
                toucheReelle(mc, t, (char) 0);
                List<String> pourChuchoter = new ArrayList<>(TOUCHES_FORGE);
                journal("voice chat : « parler » liée à " + parler.getKey().getName() + ", événements " + pourParler
                        + " ; « chuchoter » liée à " + chuchoter.getKey().getName() + ", événements " + pourChuchoter
                        + " ; pour un chiffre du pavé : " + pourUnChiffre + " ; écran "
                        + mc.screen.getClass().getSimpleName());
                if (!pourParler.equals(List.of(touche + ":" + GLFW.GLFW_PRESS, touche + ":" + GLFW.GLFW_RELEASE))) {
                    echec("clavier-voix", "« parler » : événements " + pourParler);
                }
                if (!pourChuchoter.equals(List.of(t + ":" + GLFW.GLFW_PRESS, t + ":" + GLFW.GLFW_RELEASE))) {
                    echec("clavier-voix", "« chuchoter » : événements " + pourChuchoter);
                }
                if (!pourUnChiffre.isEmpty()) {
                    echec("clavier-voix", "un chiffre est sorti de l'écran : " + pourUnChiffre);
                }
                if (!(mc.screen instanceof PhoneWebScreen)) {
                    echec("clavier-voix", "l'écran n'est plus le téléphone : " + mc.screen);
                }
            } finally {
                parler.setKey(avantParler);
                chuchoter.setKey(avantChuchoter);
                net.minecraft.client.KeyMapping.resetMapping();
            }
        }, () -> attendu(0.5), 5, "k05-voix-telephone-ouvert");
        echap(mc, "clavier-echap-fin");
        pas("clavier-correspondant-sort", () -> serveur(mc, (srv, sp) -> {
            if (ecouteAppels != null) {
                dev.oneforallsurvival.phone.call.CallService.removeListener(ecouteAppels);
            }
            JoueurDeTest j = correspondant;
            if (j != null && j.connecte()) {
                j.quitter();
            }
            correspondant = null;
        }), () -> correspondant == null, 5, null);
        bilanDuPont();
    }

    // --- FaceTime (lot T4, tâche 9) ---------------------------------------------------------------------------------

    /** Le correspondant simulé tourne la tête et parle : lu par {@link #animerCorrespondant}. */
    private static volatile boolean animActif;
    private static volatile boolean animParle;
    private static long animDebutNs;
    private static long animDerniereNs;
    /** Lacet de la tête montrée relevé à chaque image (écart des extrêmes), pour dire que la tête a bien tourné. */
    private static float lacetMin;
    private static float lacetMax;
    private static final int PASSES_FACETIME = 3;

    /** Chaque image du client : la tête et la voix du correspondant simulé, mises à jour au plus toutes les 45 ms. */
    private static void animerCorrespondant(Minecraft mc) {
        if (!animActif || mc.getSingleplayerServer() == null || mc.player == null) {
            return;
        }
        long now = System.nanoTime();
        if (now - animDerniereNs < 45_000_000L) {
            return;
        }
        animDerniereNs = now;
        double t = (now - animDebutNs) / 1e9;
        float lacet = (float) (40.0 * Math.sin(2 * Math.PI * t / 4.0));
        float tangage = (float) (12.0 * Math.sin(2 * Math.PI * t / 3.0));
        boolean parle = animParle;
        MinecraftServer srv = mc.getSingleplayerServer();
        srv.execute(() -> {
            ServerPlayer c = corr();
            if (c == null) {
                return;
            }
            c.yBodyRot = 0f;
            c.setYHeadRot(lacet);
            c.setXRot(tangage);
            if (parle) {
                dev.oneforallsurvival.phone.voice.VoiceService.microphone(c.getUUID(), new byte[] {1});
            }
        });
    }

    /** Un relevé de la tête montrée à cet instant (lacet min et max), appelé par les conditions des pas. */
    private static void releverLacet() {
        float yaw = dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.view()
                .sample(net.minecraft.Util.getMillis()).yaw();
        lacetMin = Math.min(lacetMin, yaw);
        lacetMax = Math.max(lacetMax, yaw);
    }

    private static boolean cameraMoi() {
        return appel().map(c -> c.cameraMine()).orElse(false);
    }

    private static boolean cameraLui() {
        return appel().map(c -> c.cameraTheirs()).orElse(false);
    }

    /**
     * Mode {@code facetime} (page) ou {@code facetime-repli} (repli, sans MCEF), et {@code facetime-perf} (scénario de
     * performance du cahier) : un contact enregistré, « FaceTime » touché (page : le bouton du contact ; repli : le
     * numéro au clavier puis « FaceTime »), le correspondant simulé décroche (caméra de l'appelant allumée), puis allume
     * la sienne, tourne la tête et parle ; Caméra touchée (coupée, rallumée) ; raccroché. Le serveur est lu à chaque pas.
     */
    private static void composerFaceTime(Minecraft mc, boolean perf) {
        if (SERVEUR != null) {
            echec("facetime", "le mode facetime se joue en monde solo");
            return;
        }
        preparerAppels(mc, "ft");
        pas("ft-contact", () -> serveur(mc, (srv, sp) -> dev.oneforallsurvival.phone.call.PhoneDirectory.get(srv)
                .saveContact(simJoueur, numeroCorr, "Maelle")), () -> attendu(0.4), 3, null);
        ouvrir(mc, "ft-ouverture", Lock.LOCKED, null);
        pas("ft-deverrouillage", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED) && cible(mc, "app-phone") && attendu(0.6), 15, null);
        clic(mc, "ft-appli", "app-phone", () -> stable(mc, id("tel-tab-recents", "dial-call")) && attendu(1.0), 10,
                null);
        if (web) {
            clic(mc, "ft-contacts", "tel-tab-contacts", () -> stable(mc, "contact-facetime-0") && attendu(0.8), 10,
                    "ft00-contacts");
            pas("ft-facetime-compose", () -> stable(mc, "contact-facetime-0"), () -> cliquer(mc, "contact-facetime-0"),
                    () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.OUTGOING)
                            && stable(mc, "call-hangup") && attendu(0.8), 10, "ft01-appel-sortant");
        } else {
            pas("ft-clavier", () -> stable(mc, "dial-call"), () -> taper(mc, numeroCorr), () -> attendu(0.8), 8,
                    "ft00-clavier");
            pas("ft-facetime-compose", () -> stable(mc, "dial-facetime"), () -> cliquer(mc, "dial-facetime"),
                    () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.OUTGOING)
                            && stable(mc, "call-hangup") && attendu(0.8), 10, "ft01-appel-sortant");
        }
        pas("ft-decroche", () -> serveur(mc, (srv, sp) -> dev.oneforallsurvival.phone.call.CallService.callOf(corr())
                .ifPresent(x -> dev.oneforallsurvival.phone.call.CallService.answer(corr(), x.id()))),
                () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.ACTIVE) && cameraMoi()
                        && !cameraLui() && stable(mc, "call-camera") && attendu(1.2), 12, null);
        facetimeSuite(mc, perf);
    }

    private static void facetimeSuite(Minecraft mc, boolean perf) {
        pas("ft-camera-de-l-autre-coupee", () -> {}, () -> attendu(0.6), 5, "ft02-camera-de-l-autre-coupee");
        pas("ft-camera-de-l-autre", () -> serveur(mc, (srv, sp) -> {
            animDebutNs = System.nanoTime();
            animParle = false;
            animActif = true;
            dev.oneforallsurvival.phone.call.CallService.setCamera(corr(), true);
        }), () -> cameraLui() && dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.view().profiled()
                && attendu(1.5), 15, "ft03-camera-de-l-autre");
        if (perf) {
            facetimePerf(mc);
            return;
        }
        pas("ft-tete-tournee", () -> {
            lacetMin = 0f;
            lacetMax = 0f;
        }, () -> {
            releverLacet();
            return lacetMax > 30f && attendu(0.2);
        }, 10, "ft04-tete-tournee");
        pas("ft-tete-tournee-releve", () -> {}, () -> {
            releverLacet();
            if (!attendu(4.2)) {
                return false;
            }
            journal(String.format(Locale.ROOT, "tête montrée : lacet de %.1f à %.1f degrés", lacetMin, lacetMax));
            if (lacetMax - lacetMin < 50f) {
                echec("ft-tete-tournee", "la tête n'a pas tourné : " + lacetMin + " à " + lacetMax);
            }
            return true;
        }, 10, "ft05-tete-de-l-autre-cote");
        pas("ft-parle", () -> animParle = true, () -> dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.view()
                .sample(net.minecraft.Util.getMillis()).talking() && attendu(0.3), 10, "ft06-parle");
        pas("ft-parle-fin", () -> animParle = false, () -> !dev.oneforallsurvival.phone.client.facetime.FaceTimeClient
                .view().sample(net.minecraft.Util.getMillis()).talking() && attendu(0.4), 10, "ft07-silence");
        clic(mc, "ft-ma-camera-coupee", "call-camera", () -> !cameraMoi() && "false".equals(lu(mc, "cam",
                (srv, sp) -> dev.oneforallsurvival.phone.call.CallService.callOf(sp)
                        .map(x -> String.valueOf(x.callerCamera())).orElse("?"))) && attendu(0.8), 10,
                "ft08-ma-camera-coupee");
        clic(mc, "ft-ma-camera-rallumee", "call-camera", () -> cameraMoi() && "true".equals(lu(mc, "cam",
                (srv, sp) -> dev.oneforallsurvival.phone.call.CallService.callOf(sp)
                        .map(x -> String.valueOf(x.callerCamera())).orElse("?"))) && attendu(0.8), 10,
                "ft09-ma-camera-rallumee");
        facetimeFin(mc);
    }

    private static void facetimeFin(Minecraft mc) {
        pas("ft-raccroche", () -> animActif = false, () -> {
            if (!attendu(0.2)) {
                return false;
            }
            cliquer(mc, "call-hangup");
            return true;
        }, 10, null);
        pas("ft-vue-oubliee", () -> {}, () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.NONE)
                && dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.view().callId() == 0 && attendu(1.0), 10,
                "ft10-apres-l-appel");
        echap(mc, "ft-echap-fin");
        pas("ft-correspondant-sort", () -> serveur(mc, (srv, sp) -> {
            if (ecouteAppels != null) {
                dev.oneforallsurvival.phone.call.CallService.removeListener(ecouteAppels);
            }
            JoueurDeTest j = correspondant;
            if (j != null && j.connecte()) {
                j.quitter();
            }
            correspondant = null;
        }), () -> correspondant == null, 5, null);
        bilanDuPont();
    }

    /**
     * Le scénario de performance du cahier : une minute en FaceTime (les deux caméras allumées, tête qui tourne, voix),
     * images par seconde et tas avant, pendant et après, trois passes, au protocole de l'essai du 30/11 (synchro verticale
     * et plafond coupés en mémoire). « Avant » et « après » sont l'appel sans caméra, sur le même écran : le témoin de la
     * passe.
     */
    private static void facetimePerf(Minecraft mc) {
        pas("ft-reglages", () -> {
            mc.options.enableVsync().set(false);
            mc.getWindow().updateVsync(false);
            mc.options.framerateLimit().set(260);
            mc.getWindow().setFramerateLimit(260);
            var f = mc.getWindow();
            journal(String.format(Locale.ROOT, "facetime réglages : fenêtre %dx%d, échelle %.0f, synchro verticale %s, "
                    + "plafond %d (illimité), distance %d, graphismes %s", f.getWidth(), f.getHeight(), f.getGuiScale(),
                    mc.options.enableVsync().get(), mc.options.framerateLimit().get(), mc.options.renderDistance().get(),
                    mc.options.graphicsMode().get()));
        }, () -> attendu(20), 25, null);
        for (int p = 1; p <= PASSES_FACETIME; p++) {
            String pre = "ftp-" + p;
            pas(pre + "-cameras-coupees", () -> serveur(mc, (srv, sp) -> {
                dev.oneforallsurvival.phone.call.CallService.setCamera(sp, false);
                dev.oneforallsurvival.phone.call.CallService.setCamera(corr(), false);
            }), () -> !cameraMoi() && !cameraLui() && attendu(3.0), 15, null);
            tas(pre + "-tas-avant");
            repos(mc, pre + "-avant", 10, true);
            pas(pre + "-cameras-allumees", () -> serveur(mc, (srv, sp) -> {
                animParle = true;
                dev.oneforallsurvival.phone.call.CallService.setCamera(sp, true);
                dev.oneforallsurvival.phone.call.CallService.setCamera(corr(), true);
            }), () -> cameraMoi() && cameraLui() && attendu(3.0), 15, p == 1 ? "ftp-pendant" : null);
            repos(mc, pre + "-pendant", 60, true);
            pas(pre + "-cameras-coupees-2", () -> serveur(mc, (srv, sp) -> {
                animParle = false;
                dev.oneforallsurvival.phone.call.CallService.setCamera(sp, false);
                dev.oneforallsurvival.phone.call.CallService.setCamera(corr(), false);
            }), () -> !cameraMoi() && !cameraLui() && attendu(3.0), 15, null);
            repos(mc, pre + "-apres", 10, true);
            tas(pre + "-tas-apres");
        }
        pas("ft-bilan", () -> {
            StringBuilder b = new StringBuilder("facetime bilan :");
            for (Map.Entry<String, Double> e : MESURES.entrySet()) {
                if (e.getKey().startsWith("ftp-")) {
                    b.append(String.format(Locale.ROOT, " %s=%.2f", e.getKey(), e.getValue()));
                }
            }
            journal(b.toString());
        }, () -> true, 1, null);
        facetimeFin(mc);
    }

    // --- Fluidité (essai du 30/11) -------------------------------------------------------------------------------------

    /** Passes de mesure du mode {@code fluidite}. */
    private static final int PASSES_FLUIDITE = 3;
    /** Sonde de la page : instants de {@code requestAnimationFrame} pendant {@code ms} millisecondes. */
    private static final String SONDE_RAF = "window.__raf=[];window.__rafFin=performance.now()+%d;(function f(t){"
            + "window.__raf.push(t);if(t<window.__rafFin){requestAnimationFrame(f);}})(performance.now());";
    private static long fenetreDebutNs;

    /**
     * Mode {@code fluidite} : monde solo, MCEF, synchro verticale et plafond coupés en mémoire. Images du jeu (durée
     * moyenne, 95e centile, pire), images peintes par le navigateur ({@code onPaint}, par seconde, coût de l'envoi de la
     * texture sur le fil du rendu, surface), et cadence de {@code requestAnimationFrame} dans la page : téléphone fermé,
     * écran verrouillé au repos, déverrouillage au clavier, accueil au repos, ouverture de l'appli Téléphone, feuille
     * « Nouveau contact », fermeture de l'appli, puis une animation CSS continue (plafond de cadence), trois passes ;
     * téléphone fermé à la fin.
     */
    private static void composerFluidite(Minecraft mc) {
        if (SERVEUR != null || !web) {
            echec("fluidite", "le mode fluidite se joue en monde solo, dans la page (MCEF)");
            return;
        }
        preparerAppels(mc, "fluidite");
        pas("fluidite-reglages", () -> {
            // En mémoire seulement : options.txt n'est pas réécrit.
            mc.options.enableVsync().set(false);
            mc.getWindow().updateVsync(false);
            mc.options.framerateLimit().set(260);
            mc.getWindow().setFramerateLimit(260);
            var f = mc.getWindow();
            journal(String.format(Locale.ROOT, "fluidite réglages : fenêtre %dx%d, échelle %.0f, synchro verticale %s, "
                    + "plafond %d (illimité), distance %d, graphismes %s", f.getWidth(), f.getHeight(), f.getGuiScale(),
                    mc.options.enableVsync().get(), mc.options.framerateLimit().get(), mc.options.renderDistance().get(),
                    mc.options.graphicsMode().get()));
        }, () -> attendu(20), 25, null);
        repos(mc, "fluidite-ferme-avant", 10, false);
        for (int p = 1; p <= PASSES_FLUIDITE; p++) {
            String pre = "fluidite-" + p;
            ouvrir(mc, pre + "-ouverture", Lock.LOCKED, null);
            pas(pre + "-taille", () -> {
                PhoneWebScreen w = (PhoneWebScreen) mc.screen;
                WebScreenSize t = WebScreenSize.of(mc, w);
                journal(String.format(Locale.ROOT, "%s : page %d x %d px réels (cadre %d x %d d'interface, échelle %.2f,"
                        + " agrandissement %.3f)", pre, t.w, t.h, w.frameRect().width(), w.frameRect().height(),
                        mc.getWindow().getGuiScale(), w.pageScale()));
            }, () -> attendu(1.5), 3, null);
            repos(mc, pre + "-verrouille-repos", 5, true);
            animation(mc, pre + "-deverrouillage", () -> stable(mc, "key-0"), () -> taper(mc, CODE), 1.5,
                    () -> etat(Lock.UNLOCKED));
            pas(pre + "-accueil", () -> {}, () -> cible(mc, "app-phone") && attendu(1.0), 10, null);
            repos(mc, pre + "-accueil-repos", 5, true);
            animation(mc, pre + "-appli-ouverture", () -> stable(mc, "app-phone"), () -> toucher(mc, "app-phone"), 1.2,
                    () -> cible(mc, "tel-close"));
            pas(pre + "-appli-contacts", () -> toucher(mc, "tel-tab-contacts"),
                    () -> stable(mc, "contact-add") && attendu(0.8), 10, null);
            animation(mc, pre + "-feuille-ouverture", () -> stable(mc, "contact-add"), () -> toucher(mc, "contact-add"),
                    1.2, () -> cible(mc, "cform-cancel"));
            animation(mc, pre + "-feuille-fermeture", () -> stable(mc, "cform-cancel"),
                    () -> toucher(mc, "cform-cancel"), 1.2, () -> !cible(mc, "cform-cancel"));
            animation(mc, pre + "-appli-fermeture", () -> stable(mc, "tel-close"), () -> toucher(mc, "tel-close"), 1.2,
                    () -> cible(mc, "app-phone"));
            pas(pre + "-animation-continue-pose", () -> executerDansLaPage((PhoneWebScreen) mc.screen,
                    "(function(){var s=document.createElement('style');s.id='__animS';s.textContent='@keyframes __va{"
                    + "from{transform:translateX(0)}to{transform:translateX(200px)}}';document.head.appendChild(s);"
                    + "var d=document.createElement('div');d.id='__anim';d.style.cssText='position:absolute;left:20px;"
                    + "top:300px;width:40px;height:40px;background:#f33;z-index:9999;pointer-events:none;"
                    + "animation:__va 1s linear infinite alternate';document.body.appendChild(d);})();"),
                    () -> attendu(0.5), 3, null);
            animation(mc, pre + "-animation-continue", () -> true, () -> {}, 5.0, () -> true);
            pas(pre + "-animation-continue-retrait", () -> executerDansLaPage((PhoneWebScreen) mc.screen,
                    "['__anim','__animS'].forEach(function(i){var e=document.getElementById(i);if(e){e.remove();}});"),
                    () -> attendu(0.5), 3, null);
            repos(mc, pre + "-accueil-repos-2", 5, true);
            echap(mc, pre + "-fermeture");
            repos(mc, pre + "-ferme", 5, false);
        }
        pas("fluidite-bilan", () -> {
            StringBuilder b = new StringBuilder("fluidite bilan :");
            for (Map.Entry<String, Double> e : MESURES.entrySet()) {
                if (e.getKey().startsWith("fluidite")) {
                    b.append(String.format(Locale.ROOT, " %s=%.2f", e.getKey(), e.getValue()));
                }
            }
            journal(b.toString());
        }, () -> true, 1, null);
    }

    /** La taille de la page en pixels réels (cadre x échelle d'interface, arrondi comme {@code WebScreen}). */
    private record WebScreenSize(int w, int h) {
        static WebScreenSize of(Minecraft mc, PhoneWebScreen s) {
            double g = mc.getWindow().getGuiScale();
            return new WebScreenSize((int) Math.round(s.frameRect().width() * g),
                    (int) Math.round(s.frameRect().height() * g));
        }
    }

    private static void toucher(Minecraft mc, String id) {
        cliquer(mc, id);
    }

    /** Repos de {@code s} secondes : images du jeu, et images peintes par le navigateur si le téléphone est ouvert. */
    private static void repos(Minecraft mc, String nom, double s, boolean ouvert) {
        pas(nom, () -> fenetreDebutNs = System.nanoTime(), () -> {
            if (!attendu(s)) {
                return false;
            }
            bilanFenetre(nom, fenetreDebutNs, System.nanoTime(), -1, -1);
            return true;
        }, s + 5, null);
    }

    /**
     * Une animation : la sonde de {@code requestAnimationFrame} posée, puis le geste ; mesure pendant {@code s} secondes
     * à partir du geste. {@code atteint} : l'état visé par le geste (relevé, échec sinon).
     */
    private static void animation(Minecraft mc, String nom, BooleanSupplier pret, Runnable geste, double s,
            BooleanSupplier atteint) {
        pas(nom, pret, () -> {
            if (mc.screen instanceof PhoneWebScreen w) {
                executerDansLaPage(w, String.format(Locale.ROOT, SONDE_RAF, (long) (s * 1000)));
            }
            fenetreDebutNs = System.nanoTime();
            geste.run();
        }, () -> attendu(s + 0.1), s + 5, null);
        pas(nom + "-releve", () -> releveDemande = false, () -> {
            JsonObject r = demander(mc, "{n:(window.__raf||[]).length,d:(function(a){return a.length>1?a[a.length-1]-a[0]"
                    + ":0;})(window.__raf||[]),pire:(function(a){var m=0;for(var i=1;i<a.length;i++){m=Math.max(m,"
                    + "a[i]-a[i-1]);}return m;})(window.__raf||[])}");
            if (r == null) {
                return false;
            }
            long fin = fenetreDebutNs + (long) (s * 1e9);
            int n = r.get("n").getAsInt();
            double d = r.get("d").getAsDouble();
            double raf = n > 1 && d > 0 ? (n - 1) * 1000.0 / d : 0;
            MESURES.put(nom + "-raf", raf);
            bilanFenetre(nom, fenetreDebutNs, fin, raf, r.get("pire").getAsDouble());
            if (!atteint.getAsBoolean()) {
                echec(nom, "état visé non atteint");
            }
            return true;
        }, 5, null);
    }

    /** Relevé d'une fenêtre : images du jeu, images peintes, et cadence de la page si mesurée ({@code raf} >= 0). */
    private static void bilanFenetre(String nom, long debut, long fin, double raf, double rafPire) {
        List<Double> durees = new ArrayList<>();
        long n = imagesRendues;
        long premier = Math.max(1, n - FINS_IMAGES.length + 2);
        for (long k = premier; k <= n; k++) {
            long a = FINS_IMAGES[(int) ((k - 1) % FINS_IMAGES.length)];
            long b = FINS_IMAGES[(int) (k % FINS_IMAGES.length)];
            if (a >= debut && b <= fin) {
                durees.add((b - a) / 1e6);
            }
        }
        durees.sort(Comparator.naturalOrder());
        double somme = 0;
        for (double x : durees) {
            somme += x;
        }
        double moy = durees.isEmpty() ? 0 : somme / durees.size();
        double p95 = durees.isEmpty() ? 0 : durees.get((int) Math.min(durees.size() - 1, Math.floor(durees.size() * 0.95)));
        double pire = durees.isEmpty() ? 0 : durees.get(durees.size() - 1);
        long[][] peintes = dev.oneforallsurvival.client.web.mcef.PaintLog.between(debut, fin);
        double secondes = (fin - debut) / 1e9;
        double cout = 0;
        double coutPire = 0;
        double surface = 0;
        double ecartPire = 0;
        for (int i = 0; i < peintes.length; i++) {
            cout += peintes[i][1] / 1e6;
            coutPire = Math.max(coutPire, peintes[i][1] / 1e6);
            surface += peintes[i][2];
            if (i > 0) {
                ecartPire = Math.max(ecartPire, (peintes[i][0] - peintes[i - 1][0]) / 1e6);
            }
        }
        double parSeconde = peintes.length / secondes;
        StringBuilder instants = new StringBuilder();
        for (int i = 0; i < Math.min(60, peintes.length); i++) {
            instants.append(i == 0 ? "" : ",").append((peintes[i][0] - debut) / 1_000_000);
        }
        journal(nom + " : images peintes à (ms depuis le début) " + instants);
        MESURES.put(nom + "-jeu-ms", moy);
        MESURES.put(nom + "-jeu-p95", p95);
        MESURES.put(nom + "-peintes-s", parSeconde);
        journal(String.format(Locale.ROOT, "%s : %.2f s ; jeu %d images, %.2f ms en moyenne (%.0f img/s), 95e centile "
                + "%.2f ms, pire %.2f ms ; navigateur %d images peintes (%.1f par s, plus long écart %.1f ms), envoi %.3f ms "
                + "en moyenne (pire %.3f ms), %.0f px par image%s", nom, secondes, durees.size(), moy,
                moy > 0 ? 1000 / moy : 0, p95, pire, peintes.length, parSeconde, ecartPire,
                peintes.length == 0 ? 0 : cout / peintes.length, coutPire, peintes.length == 0 ? 0
                        : surface / peintes.length,
                raf >= 0 ? String.format(Locale.ROOT, " ; page : requestAnimationFrame %.1f par s (plus long écart %.1f "
                        + "ms)", raf, rafPire) : ""));
    }

    // --- Les urgences (lot T3, tâche 11b) -----------------------------------------------------------------------------

    /** L'état de l'appel du joueur au serveur intégré : {@code ACTIVE}, {@code RINGING}… ou {@code aucun}. */
    private static String etatAuServeur(Minecraft mc, String cle) {
        return lu(mc, cle, (srv, sp) -> dev.oneforallsurvival.phone.call.CallService.callOf(sp)
                .map(x -> x.state().name()).orElse("aucun"));
    }

    /** Les chiffres composés au clavier du repli (champ privé, lu pour l'essai). */
    private static String chiffresComposes(Minecraft mc) {
        if (!(mc.screen instanceof PhoneFallbackScreen r)) {
            return "?";
        }
        try {
            java.lang.reflect.Field f = PhoneFallbackScreen.class.getDeclaredField("dialed");
            f.setAccessible(true);
            return f.get(r).toString();
        } catch (ReflectiveOperationException e) {
            return "?" + e;
        }
    }

    /**
     * Mode {@code urgence} (lot T3, tâche 11b), page (MCEF) ou repli : le correspondant simulé a le rôle
     * {@code policier} et un téléphone chargé ; écran verrouillé, « Urgence », « Police 17 » touché, le policier décroche
     * au serveur, appel actif relu, raccroché. Puis l'accueil (« Téléphone »), le clavier (17 et 15), un appel entrant
     * du correspondant, répondu (en cours), raccroché. Clics au centre des boîtes de la page ou des boutons du repli.
     */
    private static void composerUrgence(Minecraft mc) {
        if (SERVEUR != null) {
            echec("urgence", "le mode urgence se joue en monde solo");
            return;
        }
        preparerAppels(mc, "urgence");
        pas("urgence-policier", () -> serveur(mc, (srv, sp) -> {
            ServerPlayer c = corr();
            dev.oneforallsurvival.role.RoleSavedData roles = dev.oneforallsurvival.role.RoleSavedData.get(srv);
            roles.book().assign(c.getUUID(), "policier");
            roles.setDirty();
            PhoneItem.ensurePhoneId(c.getMainHandItem());
            dev.oneforallsurvival.phone.call.EmergencyService.forgetCooldown();
            LU.put("role", roles.book().roleOf(c.getUUID()).id());
        }), () -> "policier".equals(LU.get("role")), 5, null);

        // 1. Écran verrouillé, « Urgence », « Police 17 », le policier décroche, raccroché.
        ouvrir(mc, "urgence-ouverture", Lock.LOCKED, null);
        pas("urgence-ecran-verrouille", () -> {}, () -> stable(mc, "lock-sos") && attendu(1.0), 10,
                "u01-verrouille-bouton-urgence");
        clic(mc, "urgence-bouton", "lock-sos", () -> stable(mc, "sos-17") && stable(mc, "sos-15")
                && stable(mc, "sos-cancel") && attendu(0.8), 10, "u02-panneau-urgence");
        clic(mc, "urgence-police-17", "sos-17", () -> {
            String s = lu(mc, "implique", (srv, sp) -> String.valueOf(
                    dev.oneforallsurvival.phone.call.EmergencyService.involved(sp.getUUID())));
            return phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.OUTGOING)
                    && appel().map(c -> "17".equals(c.number())).orElse(false) && "true".equals(s)
                    && stable(mc, "call-hangup") && attendu(0.8);
        }, 10, "u03-appel-police-17");
        pas("urgence-policier-decroche", () -> serveur(mc, (srv, sp) -> {
            ServerPlayer c = corr();
            int id = appel().map(x -> x.callId()).orElse(-1);
            boolean pris = dev.oneforallsurvival.phone.call.EmergencyService.answer(c,
                    PhoneItem.phoneId(c.getMainHandItem()).orElseThrow(), id);
            journal("le policier décroche l'urgence " + id + " : " + pris);
        }), () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.ACTIVE)
                && "ACTIVE".equals(etatAuServeur(mc, "urgence-active")) && stable(mc, "call-hangup") && attendu(3.3),
                10, "u04-urgence-en-cours");
        pas("urgence-active-releve", () -> LU.remove("urgence-detail"), () -> {
            String s = lu(mc, "urgence-detail", (srv, sp) -> dev.oneforallsurvival.phone.call.CallService.callOf(sp)
                    .map(x -> x.state() + " " + x).orElse("aucun"));
            if (s.isEmpty()) {
                return false;
            }
            journal("appel d'urgence au serveur : " + s + " ; client " + appel().map(c -> c.phase() + " "
                    + c.number()).orElse(""));
            if (!s.startsWith("ACTIVE")) {
                echec("urgence-active-releve", "appel au serveur : " + s);
            }
            return true;
        }, 5, null);
        clic(mc, "urgence-raccrocher", "call-hangup", () -> phase(
                dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.NONE)
                && "aucun".equals(etatAuServeur(mc, "urgence-fin")) && attendu(0.7), 10, "u05-urgence-raccrochee");
        pas("urgence-fin-releve", () -> journal("fin de l'urgence : message « " + appel().map(c -> cleDuMessage(
                c.message())).orElse("") + " », fins au serveur " + FINS_APPEL), () -> attendu(2.5), 4, null);

        // 2. L'accueil, le clavier (17 et 15), un appel entrant répondu puis raccroché.
        pas("urgence-deverrouillage", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED) && stable(mc, "app-phone") && attendu(1.0), 15, "u06-accueil-telephone");
        if (web) {
            clic(mc, "urgence-appli", "app-phone", () -> stable(mc, "tel-tab-keypad") && attendu(1.0), 10, null);
            clic(mc, "urgence-clavier", "tel-tab-keypad", () -> stable(mc, "dial-call") && attendu(0.8), 10,
                    "u07-clavier");
        } else {
            clic(mc, "urgence-clavier", "app-phone", () -> stable(mc, "dial-call") && stable(mc, "dial-17")
                    && stable(mc, "dial-15") && attendu(0.8), 10, "u07-clavier");
        }
        if (!web) {
            // Relecture de la tâche 7 (C1) : la touche « 1 » cliquée garde le focus ; l'appel entrant reconstruit
            // l'écran et la retire. Espace ne doit plus l'actionner sous l'appel.
            clic(mc, "urgence-touche-1", "key-1", () -> chiffresComposes(mc).equals("1") && attendu(0.5), 5, null);
        }
        pas("urgence-entrant", () -> corrAppelle(mc), () -> phase(
                dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.INCOMING) && stable(mc, "call-answer")
                && attendu(0.8), 10, "u08-appel-entrant");
        if (!web) {
            pas("urgence-espace-sous-l-appel", () -> {
                Screen s = mc.screen;
                LU.put("focus-avant", String.valueOf(s.getFocused() == null ? "aucun"
                        : s.children().contains(s.getFocused()) ? "présent" : "retiré"));
                int scan = GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_SPACE);
                s.keyPressed(GLFW.GLFW_KEY_SPACE, scan, 0);
                s.charTyped(' ', 0);
                s.keyReleased(GLFW.GLFW_KEY_SPACE, scan, 0);
            }, () -> attendu(0.8), 5, null);
            pas("urgence-espace-releve", () -> {}, () -> {
                String champ = chiffresComposes(mc);
                boolean entrant = phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.INCOMING);
                journal("Espace sous l'appel entrant : focus avant « " + LU.get("focus-avant") + " », après "
                        + (mc.screen.getFocused() == null ? "aucun" : "un bouton") + ", chiffres composés « " + champ
                        + " », appel " + appel().map(c -> c.phase().name()).orElse("?"));
                if (!champ.equals("1") || !entrant) {
                    echec("urgence-espace-releve", "Espace a agi sous l'appel : « " + champ + " », entrant " + entrant);
                }
                return true;
            }, 3, null);
        }
        clic(mc, "urgence-repondre", "call-answer", () -> "ACTIVE".equals(etatAuServeur(mc, "repondu"))
                && phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.ACTIVE)
                && stable(mc, "call-hangup") && attendu(2.3), 10, "u09-appel-en-cours");
        clic(mc, "urgence-raccrocher-2", "call-hangup", () -> FINS_APPEL.contains(appelCorr + ":HUNG_UP")
                && phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.NONE) && attendu(1.5), 10,
                "u10-appel-raccroche");
        echap(mc, "urgence-echap-fin");
        pas("urgence-correspondant-sort", () -> serveur(mc, (srv, sp) -> {
            if (ecouteAppels != null) {
                dev.oneforallsurvival.phone.call.CallService.removeListener(ecouteAppels);
            }
            JoueurDeTest j = correspondant;
            if (j != null && j.connecte()) {
                j.quitter();
            }
            correspondant = null;
        }), () -> correspondant == null, 5, null);
        bilanDuPont();
    }

    // --- Les relevés dans la page (tâche 16) ----------------------------------------------------------------------------

    /** La dernière réponse de la page à un relevé de l'essai (message {@code essai}), gardée par le témoin du pont. */
    @Nullable private static volatile JsonObject releve;
    private static boolean releveDemande;
    private static double[] boutonDesactiver;
    private static long premierAppuiNs;
    private static boolean secondAppui;
    private static int desactiverAvant;

    /**
     * La page évalue {@code objet} (un littéral JavaScript) et le renvoie par le pont ; le témoin le garde dans
     * {@link #releve} sans le transmettre au jeu. Demandé une fois par pas : {@code null} tant que rien n'est revenu.
     */
    @Nullable
    private static JsonObject demander(Minecraft mc, String objet) {
        if (!releveDemande && mc.screen instanceof PhoneWebScreen w) {
            releveDemande = true;
            releve = null;
            executerDansLaPage(w, "(function(){var r=" + objet + ";r.a='essai';window.oneforall.send(r);})();");
        }
        return releve;
    }

    private static String texteDe(String id) {
        return "((document.getElementById('" + id + "')||{}).textContent||'')";
    }

    /**
     * « Désactiver » touché deux fois en un dixième de seconde : le premier appui arme (« Confirmer ? »), le second ne
     * confirme pas. La page compte elle-même les clics reçus sur le bouton et leur écart : le « rien ne part » ne vaut
     * que si les deux lui sont arrivés.
     */
    private static void doubleAppui(Minecraft mc) {
        pas("antenne-desactiver-temoin", () -> executerDansLaPage((PhoneWebScreen) mc.screen,
                "window.__appuis=[];document.addEventListener('click',function(e){if(e.target.closest&&"
                        + "e.target.closest('[id^=\"op-deact-\"]')){window.__appuis.push(performance.now());}},true);"),
                () -> attendu(0.3), 3, null);
        pas("antenne-desactiver-double", () -> stable(mc, "op-deact-" + idCible), () -> {
            desactiverAvant = SORTES_DU_PONT.getOrDefault("opDeactivate", 0);
            boutonDesactiver = centre(mc, "op-deact-" + idCible);
            secondAppui = false;
            releveDemande = false;
            premierAppuiNs = System.nanoTime();
            cliquerEn(mc, boutonDesactiver);
        }, () -> {
            if (!secondAppui) {
                if (secondes(premierAppuiNs) >= 0.1) {
                    secondAppui = true;
                    cliquerEn(mc, boutonDesactiver);
                }
                return false;
            }
            lireAppli(mc);
            if (secondes(premierAppuiNs) < 1.0) {
                return false;
            }
            JsonObject r = demander(mc, "{n:window.__appuis.length,ecart:window.__appuis.length>1?"
                    + "Math.round(window.__appuis[1]-window.__appuis[0]):-1,libelle:" + texteDe("op-deact-" + idCible) + "}");
            if (r == null) {
                return false;
            }
            int n = r.get("n").getAsInt();
            int ecart = r.get("ecart").getAsInt();
            String libelle = r.get("libelle").getAsString();
            int envoyes = SORTES_DU_PONT.getOrDefault("opDeactivate", 0) - desactiverAvant;
            String bilan = "double appui : " + n + " clic(s) reçus par la page, écart " + ecart + " ms, bouton « " + libelle
                    + " », opDeactivate envoyé(s) " + envoyes + ", carte " + appliCarte + " au serveur";
            journal(bilan);
            if (n != 2 || ecart < 0 || ecart >= 400 || !"Confirmer ?".equals(libelle) || envoyes != 0
                    || !"SUSPENDED".equals(appliCarte)) {
                echec("antenne-desactiver-double", bilan);
            }
            return true;
        }, 8, "a04b-desactiver-confirmer");
    }

    /** Les montants de l'onglet Tarif tels que la page les écrit : les coupures formatées par le jeu, jamais les cuivres bruts. */
    private static void montants(Minecraft mc) {
        pas("antenne-montants", () -> releveDemande = false, () -> {
            JsonObject r = demander(mc, "{jour:" + texteDe("ant-tariff-today") + ",demain:" + texteDe("ant-tariff-next")
                    + ",plafond:" + texteDe("ant-cap") + "}");
            dev.oneforallsurvival.phone.net.OperatorView v = vueAppli(mc);
            if (r == null || v == null || v.nextTariff() == null) {
                return false;
            }
            String jour = dev.oneforallsurvival.economy.CoinMath.format(v.tariff()).getString();
            String demain = dev.oneforallsurvival.economy.CoinMath.format(v.nextTariff()).getString();
            String plafond = dev.oneforallsurvival.economy.CoinMath.format(v.cap()).getString();
            String bilan = "montants dans la page : jour « " + r.get("jour").getAsString() + " », demain « "
                    + r.get("demain").getAsString() + " » (" + v.nextTariff() + " cuivres), plafond « "
                    + r.get("plafond").getAsString() + " » (" + v.cap() + " cuivres)";
            journal(bilan);
            if (!jour.equals(r.get("jour").getAsString()) || !demain.equals(r.get("demain").getAsString())
                    || !plafond.equals(r.get("plafond").getAsString()) || v.nextTariff() != tarifEssaye) {
                echec("antenne-montants", bilan + " ; attendus « " + jour + " », « " + demain + " », « " + plafond + " »");
            }
            return true;
        }, 6, "a06b-montants");
    }

    /**
     * L'icône grisée touchée dans la page : le geste part, l'appli ne se montre à aucun instant (un témoin de la page
     * surveille la classe {@code ant-open}), le panneau reste fermé au serveur, et seule l'alerte « Pas de réseau. »
     * répond ; « OK » rend l'accueil.
     */
    private static void iconeGrisee(Minecraft mc) {
        pas("antenne-grisee-temoin", () -> executerDansLaPage((PhoneWebScreen) mc.screen,
                "window.__appliVue=false;new MutationObserver(function(){if(document.querySelector('.ant-open')){"
                        + "window.__appliVue=true;}}).observe(document.documentElement,{attributes:true,subtree:true,"
                        + "attributeFilter:['class']});"), () -> attendu(0.3), 3, null);
        pas("antenne-icone-grisee", () -> stable(mc, "app-antenna"), () -> {
            appliAvant = SORTES_DU_PONT.getOrDefault("antennaApp", 0);
            cliquer(mc, "app-antenna");
        }, () -> {
            lireAppli(mc);
            return mc.screen instanceof PhoneWebScreen w && w.antennaSession() < 0 && stable(mc, "alert-0")
                    && attendu(1.2);
        }, 10, "a10-icone-grisee-message");
        pas("antenne-icone-grisee-releve", () -> releveDemande = false, () -> {
            lireAppli(mc);
            JsonObject r = demander(mc, "{vue:window.__appliVue,grise:document.getElementById('app-antenna').classList"
                    + ".contains('off'),titre:" + texteDe("alert-title") + ",message:" + texteDe("alert-msg") + "}");
            if (r == null) {
                return false;
            }
            int envoyes = SORTES_DU_PONT.getOrDefault("antennaApp", 0) - appliAvant;
            String bilan = "icône grisée : grisée " + r.get("grise").getAsBoolean() + ", appli montrée "
                    + r.get("vue").getAsBoolean() + ", alerte « " + r.get("titre").getAsString() + " » « "
                    + r.get("message").getAsString() + " », antennaApp envoyé(s) " + envoyes + ", panneau au serveur "
                    + appliPanneau;
            journal(bilan);
            if (!r.get("grise").getAsBoolean() || r.get("vue").getAsBoolean() || envoyes != 1 || appliPanneau
                    || !"Pas de réseau.".equals(r.get("message").getAsString())) {
                echec("antenne-icone-grisee-releve", bilan);
            }
            return true;
        }, 6, null);
        clic(mc, "antenne-icone-grisee-ok", "alert-0", () -> mc.screen instanceof PhoneWebScreen w && w.antennaSession() < 0
                && stable(mc, "app-antenna") && !w.rects().containsKey("op-close") && attendu(1.0), 10,
                "a11-accueil-apres-le-message");
    }

    // --- La prise à travers son mur (lot T2, tâche 16) ------------------------------------------------------------------

    @Nullable private static volatile BlockPos filMur;
    private static volatile String filValeurs = "";
    private static volatile int filTelephone = -1;
    private static volatile int filReserve = -1;
    private static volatile String filMode = "";
    private static int filDepart;
    private static int filAvant;
    private static long filCleNs;

    private static BlockPos prisePos() {
        return filMur.west();
    }

    private static BlockPos connecteurMur() {
        return filMur.above();
    }

    private static BlockPos filSource() {
        return filMur.offset(0, -1, 3);
    }

    private static BlockPos connecteurSource() {
        return filSource().above();
    }

    /** La charge du téléphone branché, la réserve de la prise et le mode du connecteur du mur, relus au serveur. */
    private static void lireLeFil(Minecraft mc) {
        serveur(mc, (srv, sp) -> {
            ServerLevel level = sp.serverLevel();
            filMode = dev.oneforallsurvival.dev.ReseauxDev.propriete(level.getBlockState(connecteurMur()), "mode")
                    .toLowerCase(Locale.ROOT);
            if (level.getBlockEntity(prisePos()) instanceof WallSocketBlockEntity s) {
                filTelephone = s.phone().isEmpty() ? -1 : PhoneItem.stored(s.phone());
                filReserve = s.energy().getEnergyStored();
                filValeurs = "téléphone " + filTelephone + " FE, réserve de la prise " + filReserve
                        + " FE, connecteur du mur « " + filMode + " », prise " + s.state() + ", tic " + level.getGameTime();
            } else {
                filValeurs = "aucune prise ; connecteur du mur « " + filMode + " »";
            }
        });
    }

    /** Un vrai clic droit du client sur la face {@code face} du bloc, l'objet de la case {@code slot} en main. */
    private static void utiliser(Minecraft mc, int slot, BlockPos pos, Direction face) {
        mc.player.getInventory().selected = slot;
        Vec3 point = Vec3.atCenterOf(pos).add(face.getStepX() * 0.3, face.getStepY() * 0.3, face.getStepZ() * 0.3);
        var r = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(point, face, pos, false));
        journal("clic droit en " + pos.toShortString() + " face " + face + ", main " + mc.player.getMainHandItem() + " : " + r);
    }

    private static boolean bloc(Minecraft mc, BlockPos pos, String id) {
        return id.equals(String.valueOf(ForgeRegistries.BLOCKS.getKey(mc.level.getBlockState(pos).getBlock())));
    }

    /** Les valeurs montrées sur l'image du pas en cours, déjà écrites en barre d'action. */
    private static boolean releveMontre;
    private static int filMontre = -1;
    private static String filModeMontre = "";

    /**
     * Un pas qui relit le serveur pendant {@code duree} secondes : une demi-seconde avant la fin, les valeurs sont figées,
     * écrites en barre d'action (l'image les porte) et au journal, puis jugées par {@code juger}.
     */
    private static void relever(Minecraft mc, String nom, double duree, java.util.function.Supplier<String> titre,
            Runnable juger, String image) {
        pas(nom, () -> {
            releveMontre = false;
            filAvant = filTelephone;
        }, () -> {
            if (!releveMontre) {
                lireLeFil(mc);
                if (attendu(duree - 0.5)) {
                    releveMontre = true;
                    filMontre = filTelephone;
                    filModeMontre = filMode;
                    journal(titre.get() + " : " + filValeurs);
                    mc.gui.setOverlayMessage(Component.literal("Relevé serveur : téléphone " + filMontre
                            + " FE, connecteur du mur « " + filModeMontre + " »"), false);
                    juger.run();
                }
                return false;
            }
            return attendu(duree);
        }, duree + 3, image);
    }

    private static void composerPriseMur(Minecraft mc) {
        if (SERVEUR != null) {
            echec("prise", "le mode prise se joue en monde solo (gestes du serveur intégré)");
            return;
        }
        decor(mc, 5);
        pas("fil-decor", () -> serveur(mc, (srv, sp) -> {
            ServerLevel level = sp.serverLevel();
            BlockPos pied = sp.blockPosition();
            BlockPos mur = pied.offset(3, 1, 0);
            for (BlockPos air : BlockPos.betweenClosed(pied.offset(1, 0, -2), pied.offset(4, 3, 4))) {
                level.setBlockAndUpdate(air, Blocks.AIR.defaultBlockState());
            }
            // Un pan de mur de planches (aucun bloc-entité) ; la source, trois blocs plus loin, de l'air entre les deux.
            for (BlockPos p : BlockPos.betweenClosed(mur.offset(0, -1, -1), mur.offset(0, 0, 1))) {
                level.setBlockAndUpdate(p, Blocks.OAK_PLANKS.defaultBlockState());
            }
            Block creatif = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("createaddition", "creative_energy"));
            level.setBlockAndUpdate(mur.offset(0, -1, 3), creatif.defaultBlockState());
            sp.getInventory().setItem(1, new ItemStack(PhoneRegistry.WALL_SOCKET_ITEM.get()));
            sp.getInventory().setItem(2, new ItemStack(ForgeRegistries.ITEMS.getValue(
                    new ResourceLocation("createaddition", "connector")), 2));
            sp.getInventory().setItem(3, new ItemStack(ForgeRegistries.ITEMS.getValue(
                    new ResourceLocation("createaddition", "copper_spool")), 4));
            sp.getInventory().setItem(4, new ItemStack(ForgeRegistries.ITEMS.getValue(
                    new ResourceLocation("create", "wrench"))));
            sp.setGameMode(GameType.SURVIVAL);
            sp.teleportTo(level, pied.getX() + 0.5, pied.getY(), pied.getZ() + 1.5, -90f, 8f);
            filMur = mur;
        }), () -> filMur != null && bloc(mc, filSource(), "createaddition:creative_energy")
                && bloc(mc, filMur, "minecraft:oak_planks") && !mc.player.getInventory().getItem(4).isEmpty()
                && !mc.player.getInventory().getItem(2).isEmpty() && attendu(2.0), 10, null);
        pas("fil-prise-posee", () -> utiliser(mc, 1, filMur, Direction.WEST),
                () -> mc.level.getBlockState(prisePos()).is(PhoneRegistry.WALL_SOCKET.get()) && attendu(0.5), 5, null);
        pas("fil-telephone-branche", () -> utiliser(mc, caseDuTelephone, prisePos(), Direction.WEST),
                () -> mc.player.getInventory().getItem(caseDuTelephone).isEmpty()
                        && mc.level.getBlockState(prisePos()).getValue(WallSocketBlock.PLUGGED) && attendu(0.5), 5, null);
        pas("fil-connecteur-source", () -> utiliser(mc, 2, filSource(), Direction.UP),
                () -> bloc(mc, connecteurSource(), "createaddition:connector") && attendu(0.5), 5, null);
        pas("fil-connecteur-mur", () -> utiliser(mc, 2, filMur, Direction.UP),
                () -> bloc(mc, connecteurMur(), "createaddition:connector") && attendu(0.5), 5, null);
        // Témoin : sans fil, rien n'arrive (la source est à trois blocs, rien ne la touche).
        pas("fil-sans-fil", () -> lireLeFil(mc), () -> {
            lireLeFil(mc);
            return attendu(1.0) && filTelephone >= 0;
        }, 5, null);
        relever(mc, "fil-sans-fil-releve", 4.0, () -> "sans fil, 4 s de plus (avant : " + filAvant + " FE)", () -> {
            if (filMontre != filAvant || filReserve != 0) {
                echec("fil-sans-fil-releve", "sans fil, du courant est arrivé : " + filValeurs + ", avant " + filAvant);
            }
        }, "p01-sans-fil");
        pas("fil-bobine-source", () -> utiliser(mc, 3, connecteurSource(), Direction.UP), () -> attendu(0.8), 5, null);
        pas("fil-bobine-mur", () -> utiliser(mc, 3, connecteurMur(), Direction.UP), () -> attendu(0.8), 5, null);
        pas("fil-en-charge", () -> {
            filDepart = filTelephone; // la dernière valeur lue sans fil
            mc.player.getInventory().selected = 8;
        }, () -> {
            lireLeFil(mc);
            return filTelephone >= filDepart + 2000 && "push".equals(filMode);
        }, 20, null);
        relever(mc, "fil-en-charge-releve", 3.0, () -> "connecteur sur le mur, 3 s après " + filAvant + " FE", () -> {
            if (filMontre <= filAvant || !"push".equals(filModeMontre)) {
                echec("fil-en-charge-releve", "la charge ne monte plus : " + filValeurs + ", avant " + filAvant);
            }
        }, "p02-en-charge");
        // La clé de Create sur le connecteur du mur : de « sortie » à « aucun » en un clic.
        pas("fil-cle", () -> {
            filCleNs = System.nanoTime();
            utiliser(mc, 4, connecteurMur(), Direction.UP);
        }, () -> {
            lireLeFil(mc);
            return "none".equals(filMode) && attendu(0.5);
        }, 5, "p03-cle");
        // La réserve déjà arrivée (4 000 FE au plus) finit dans le téléphone ; ensuite plus rien ne bouge.
        pas("fil-reserve-videe", () -> mc.player.getInventory().selected = 8, () -> {
            lireLeFil(mc);
            return attendu(8.0);
        }, 12, null);
        relever(mc, "fil-reste-sur-aucun", 8.0, () -> String.format(Locale.ROOT, "%.0f s après la clé (téléphone 8 s plus tôt : "
                + "%d FE)", secondes(filCleNs), filAvant), () -> {
            // Le téléphone n'est pas plein : une charge qui ne bouge plus dit bien que rien n'arrive.
            if (!"none".equals(filModeMontre) || filMontre != filAvant || filMontre >= PhoneConfig.capacity()) {
                echec("fil-reste-sur-aucun", "le connecteur ou la charge ont changé (capacité " + PhoneConfig.capacity()
                        + ") : " + filValeurs + ", avant " + filAvant);
            }
        }, "p04-reste-sur-aucun");
    }

    // --- Serveur dédié : le signal à deux téléphones et l'appli « Antenne » (lot T2, tâche 13) ------------------------

    private static int appliAvant;
    private static int fermeAvant;
    private static int tarifsAvant;

    private static final java.util.regex.Pattern CLE_VALEUR =
            java.util.regex.Pattern.compile("(\\w+)=(\\[[^\\]]*\\]|\\{[^}]*\\}|[^ ]+)");
    @Nullable private static volatile BlockPos origine;
    private static volatile int barresServeur = -2;
    private static volatile String noteServeur = "";

    /** Une commande par la console RCON du serveur dédié, sa réponse lue en {@code cle=valeur}. */
    private static Map<String, String> rconLu(String commande) {
        String r = E2eReseau.rcon(commande);
        Map<String, String> out = new LinkedHashMap<>();
        java.util.regex.Matcher m = CLE_VALEUR.matcher(r);
        while (m.find()) {
            // La dernière valeur d'une réponse de console garde sinon son retour à la ligne.
            out.put(m.group(1), m.group(2).strip());
        }
        return out;
    }

    private static List<String> liste(@Nullable String s) {
        List<String> out = new ArrayList<>();
        if (s == null || s.length() < 2) {
            return out;
        }
        for (String x : s.substring(1, s.length() - 1).split(";")) {
            if (!x.isBlank()) {
                out.add(x);
            }
        }
        return out;
    }

    private static String nomJoueur(Minecraft mc) {
        return mc.player.getGameProfile().getName();
    }

    private static String xyz(BlockPos p) {
        return p.getX() + " " + p.getY() + " " + p.getZ();
    }

    private static BlockPos antenneM() {
        return origine;
    }

    /** Lagon à 64 blocs de Mairie (quatre chunks) : chargée dès que le joueur est entre les deux. */
    private static BlockPos antenneL() {
        return origine.offset(0, 0, 64);
    }

    /** La seconde antenne de Mairie, sa propre source : la première coupée, le téléphone garde une barre. */
    private static BlockPos antenneM2() {
        return origine.offset(-3, 0, 0);
    }

    /** Les barres que le serveur calcule pour le téléphone de la case {@code slot} du joueur, à sa place. */
    private static int barresDuServeur(Minecraft mc, int slot) {
        for (String t : liste(rconLu("e2etel etat " + nomJoueur(mc)).get("telephones"))) {
            String[] p = t.split(":");
            if (Integer.parseInt(p[0]) == slot) {
                return Integer.parseInt(p[3]);
            }
        }
        return -1;
    }

    /** Le joueur (créatif, en vol) est téléporté par la console ; il ne tombe pas. */
    private static void allerA(Minecraft mc, String nom, BlockPos ou) {
        pas(nom, () -> {
            if (mc.screen != null) {
                mc.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_ESCAPE), 0);
            }
            E2eReseau.rcon("tp " + nomJoueur(mc) + " " + (ou.getX() + 0.5) + " " + ou.getY() + " " + (ou.getZ() + 0.5));
        }, () -> {
            mc.player.getAbilities().flying = true;
            mc.player.onUpdateAbilities();
            return mc.screen == null && mc.player.blockPosition().distManhattan(ou) <= 2 && attendu(1.5);
        }, 15, null);
    }

    /** Le téléphone de la case {@code slot} ouvert d'un vrai usage : les barres reçues égalent celles du serveur. */
    private static void releverBarres(Minecraft mc, String nom, int slot, int attendues, @Nullable String image) {
        pas(nom + "-case", () -> mc.player.getInventory().selected = slot,
                () -> mc.player.getInventory().selected == slot && attendu(0.2), 3, null);
        ouvrir(mc, nom, Lock.LOCKED, image);
        pas(nom + "-barres", () -> barresServeur = barresDuServeur(mc, slot), () -> {
            int vues = vueReseau().bars();
            journal(nom + " : barres reçues " + vues + ", serveur " + barresServeur + ", attendues " + attendues + " ; "
                    + resumeReseau(vueReseau()));
            if (vues != barresServeur || (attendues >= 0 && vues != attendues)) {
                echec(nom + "-barres", "reçues " + vues + ", serveur " + barresServeur + ", attendues " + attendues);
            }
            return true;
        }, 3, null);
        echap(mc, nom + "-echap");
    }

    /** Un téléphone neuf de la case {@code slot} : assistant, code, puis la carte de {@code operateur} glissée. */
    private static void configurer(Minecraft mc, String nom, int slot, String operateur) {
        pas(nom + "-case", () -> mc.player.getInventory().selected = slot,
                () -> mc.player.getInventory().selected == slot && attendu(0.2), 3, null);
        ouvrir(mc, nom + "-ouverture", Lock.SETUP, null);
        assistantJusquAuFond(mc, nom + "-assistant", "aube", false);
        assistantVersLeCode(mc, nom + "-assistant", false);
        cliquerCode(mc, nom + "-choix", CODE);
        pas(nom + "-confirmation-au-clavier", () -> stable(mc, "key-0"), () -> taper(mc, CODE), () -> etat(Lock.UNLOCKED), 10,
                null);
        toutEstPret(mc, nom + "-assistant", "aube", null);
        glisserCarte(mc, nom, operateur, null);
        echap(mc, nom + "-echap");
    }

    /** Réglages, feuille « Carte SIM », la carte de {@code operateur} glissée par un vrai clic ; retour aux Réglages. */
    private static void glisserCarte(Minecraft mc, String nom, String operateur, @Nullable String image) {
        clic(mc, nom + "-reglages", id("app-settings", "settings"), () -> cible(mc, id("row-sim", "sim")), 10, null);
        clic(mc, nom + "-feuille-sim", id("row-sim", "sim"), () -> carteDe(operateur) != null, 10, null);
        pas(nom + "-glisser", () -> carteDe(operateur) != null && stable(mc, carteDe(operateur)),
                () -> cliquer(mc, carteDe(operateur)), () -> {
                    PhoneNetView n = vueReseau();
                    return n.sim() == PhoneSims.Validity.ACTIVE && operateur.equals(n.operator()) && attendu(0.6);
                }, 10, image);
        clic(mc, nom + "-fermer-feuille", id("sim-close", "back"), () -> cible(mc, id("row-airplane", "airplane")), 10, null);
    }

    /** La commande {@code sim-choice-<case>} de la carte de cet opérateur dans la feuille, ou nul. */
    @Nullable
    private static String carteDe(String operateur) {
        for (PhoneSims.SimChoice c : vueReseau().choices()) {
            if (operateur.equals(c.operator()) && c.validity() == PhoneSims.Validity.ACTIVE) {
                return "sim-choice-" + c.slot();
            }
        }
        return null;
    }

    /**
     * Mode {@code signal} (serveur dédié) : la console fonde Mairie au nom du joueur et Lagon au nom de Fondatrice
     * (simulée), chacune avec sa source d'énergie créative ; deux téléphones configurés par de vrais clics, A avec la
     * carte de Mairie, B avec celle de Lagon (remises par la console). À 0, 100, 200 et 300 blocs de chaque antenne, A
     * puis B ouverts d'un vrai usage : barres reçues = barres du serveur. Source de Lagon coupée : B à 0, A inchangé.
     * Mode avion sur A par un vrai clic, carte retirée puis remise par la feuille. Sans MCEF (repli) : le relevé à 100
     * blocs seulement, puis « Antenne » qui ouvre le panneau Minecraft, Échap qui rend le téléphone, et un changement de
     * dimension sous le panneau qui ferme la session.
     */
    private static void composerSignal(Minecraft mc) {
        if (SERVEUR == null) {
            echec("signal", "le mode signal se joue sur un serveur dédié (-PtelephoneShotsServer)");
            return;
        }
        // L'origine se fixe à la composition : les pas qui suivent en calculent leurs places.
        BlockPos ici0 = mc.player.blockPosition();
        int x0 = ici0.getX() + 2000;
        x0 -= Math.floorMod(x0, 16);
        origine = new BlockPos(x0, 150, ici0.getZ());
        pas("signal-preparation", () -> {
            String n = nomJoueur(mc);
            for (String c : List.of("op " + n, "gamemode creative " + n, "clear " + n, "difficulty peaceful", "time set noon",
                    "gamerule doDaylightCycle false", "gamerule doMobSpawning false",
                    "give " + n + " oneforallsurvival:phone{energy:57600} 1", "give " + n + " oneforallsurvival:phone{energy:57600} 1")) {
                E2eReseau.rcon(c);
            }
            // Entre Mairie et Lagon : les deux chunks se chargent.
            E2eReseau.rcon("tp " + n + " " + (origine.getX() + 3) + " " + origine.getY() + " " + (origine.getZ() + 32));
        }, () -> attendu(5.0) && mc.player.getInventory().getItem(1).is(PhoneRegistry.PHONE.get())
                && "true".equals(rconLu("e2etel antenne " + xyz(antenneL())).get("charge"))
                && "true".equals(rconLu("e2etel antenne " + xyz(antenneM2())).get("charge")), 60, null);
        pas("signal-antennes", () -> {
            String n = nomJoueur(mc);
            noteServeur = String.join(" | ",
                    E2eReseau.rcon("e2etel fonder " + n + " " + xyz(antenneM()) + " " + MAIRIE),
                    E2eReseau.rcon("e2etel source " + xyz(antenneM().west()) + " true"),
                    // La seconde antenne posée par le fondateur rejoint Mairie (la fondation, elle, est refusée : déjà fait).
                    E2eReseau.rcon("e2etel fonder " + n + " " + xyz(antenneM2()) + " " + MAIRIE),
                    E2eReseau.rcon("e2etel source " + xyz(antenneM2().west()) + " true"),
                    E2eReseau.rcon("e2etel entrer Fondatrice " + xyz(antenneL().east(2))),
                    E2eReseau.rcon("e2etel fonder Fondatrice " + xyz(antenneL()) + " " + LAGON),
                    E2eReseau.rcon("e2etel source " + xyz(antenneL().west()) + " true"),
                    E2eReseau.rcon("e2etel quitter Fondatrice"),
                    E2eReseau.rcon("e2etel remettre " + MAIRIE + " " + n),
                    E2eReseau.rcon("e2etel remettre " + LAGON + " " + n));
            journal("préparation : " + noteServeur);
        }, () -> attendu(2.0) && "2".equals(rconLu("e2etel operateur " + MAIRIE).get("enService"))
                && "1".equals(rconLu("e2etel operateur " + LAGON).get("enService")), 30, null);
        pas("signal-antennes-en-service", () -> journal("Mairie " + rconLu("e2etel antenne " + xyz(antenneM())) + " ; Lagon "
                + rconLu("e2etel antenne " + xyz(antenneL()))), () -> true, 1, null);
        configurer(mc, "signal-a", 0, MAIRIE);
        configurer(mc, "signal-b", 1, LAGON);
        int[] distances = web ? new int[] {0, 100, 200, 300} : new int[] {100};
        int[] attendues = {4, 3, 2, 0};
        for (int i = 0; i < distances.length; i++) {
            int d = distances[i];
            int a = web ? attendues[i] : 3;
            allerA(mc, "signal-mairie-" + d, antenneM().offset(d, 0, 2));
            releverBarres(mc, "signal-mairie-" + d + "-a", 0, a, "s-mairie-" + d + "-a");
            releverBarres(mc, "signal-mairie-" + d + "-b", 1, -1, "s-mairie-" + d + "-b");
            if (web) {
                allerA(mc, "signal-lagon-" + d, antenneL().offset(d, 0, 2));
                releverBarres(mc, "signal-lagon-" + d + "-a", 0, -1, "s-lagon-" + d + "-a");
                releverBarres(mc, "signal-lagon-" + d + "-b", 1, a, "s-lagon-" + d + "-b");
            }
        }
        // Source de Lagon coupée : B à 0, A inchangé (près de Mairie, Lagon à 62 blocs : B avait 4 barres).
        allerA(mc, "signal-coupure-place", antenneM().offset(0, 0, 2));
        pas("signal-lagon-coupee", () -> {
            E2eReseau.rcon("e2etel source " + xyz(antenneL().west()) + " false");
            E2eReseau.rcon("e2etel vider " + xyz(antenneL()));
        }, () -> attendu(1.0) && "0".equals(rconLu("e2etel operateur " + LAGON).get("enService")), 20, null);
        releverBarres(mc, "signal-coupee-b", 1, 0, "s-lagon-coupee-b");
        releverBarres(mc, "signal-coupee-a", 0, 4, "s-lagon-coupee-a");
        pas("signal-lagon-retablie", () -> E2eReseau.rcon("e2etel source " + xyz(antenneL().west()) + " true"),
                () -> attendu(1.0) && "1".equals(rconLu("e2etel operateur " + LAGON).get("enService")), 20, null);
        // Mode avion sur A par un vrai clic, puis la carte retirée et remise par la feuille.
        pas("signal-a-case", () -> mc.player.getInventory().selected = 0, () -> attendu(0.2), 3, null);
        ouvrir(mc, "signal-a-ouverture", Lock.LOCKED, null);
        pas("signal-a-deverrouillage", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED) && cible(mc, id("app-settings", "settings")) && attendu(0.6), 15, null);
        clic(mc, "signal-a-reglages", id("app-settings", "settings"), () -> cible(mc, id("row-airplane", "airplane")), 10, null);
        clic(mc, "signal-mode-avion", id("row-airplane", "airplane"),
                () -> PhoneClient.last().map(p -> p.airplane() && p.net().bars() == 0).orElse(false) && attendu(0.8), 10, null);
        pause("s-mode-avion");
        clic(mc, "signal-mode-avion-coupe", id("row-airplane", "airplane"),
                () -> PhoneClient.last().map(p -> !p.airplane() && p.net().bars() == 4).orElse(false) && attendu(0.8), 25, null);
        // Le frein du téléphone (2 tics) : chaque geste attend la réponse du précédent (tâche 10).
        clic(mc, "signal-feuille-sim", id("row-sim", "sim"), () -> cible(mc, "sim-remove") && attendu(0.8), 10, null);
        clic(mc, "signal-retirer", "sim-remove", () -> vueReseau().sim() == PhoneSims.Validity.NONE && attendu(0.6), 10,
                "s-carte-retiree");
        pas("signal-remettre", () -> carteDe(MAIRIE) != null && stable(mc, carteDe(MAIRIE)), () -> cliquer(mc, carteDe(MAIRIE)),
                () -> vueReseau().sim() == PhoneSims.Validity.ACTIVE && MAIRIE.equals(vueReseau().operator())
                        && vueReseau().bars() == 4 && attendu(0.6), 10, "s-carte-remise");
        clic(mc, "signal-fermer-feuille", id("sim-close", "back"), () -> cible(mc, id("row-airplane", "airplane")), 10, null);
        if (!web) {
            // Repli : « Antenne » ouvre le panneau Minecraft par-dessus le repli ; Échap rend le téléphone.
            clic(mc, "signal-retour-accueil", "back", () -> cible(mc, "app-antenna"), 10, null);
            clic(mc, "signal-appli-antenne", "app-antenna", () -> appliPrete(mc) && attendu(1.0), 15, "s-repli-panneau-antenne");
            pas("signal-echap-panneau", () -> panneau(mc) != null,
                    () -> panneau(mc).keyPressed(GLFW.GLFW_KEY_ESCAPE, GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_ESCAPE), 0),
                    () -> mc.screen instanceof PhoneFallbackScreen && attendu(1.0)
                            && "false".equals(rconLu("e2etel etat " + nomJoueur(mc)).get("panneau"))
                            && "true".equals(rconLu("e2etel etat " + nomJoueur(mc)).get("session")), 10, "s-repli-echap");
            // Le panneau du repli remplacé par un autre écran (changement de dimension) : la session se ferme.
            clic(mc, "signal-appli-antenne-2", "app-antenna", () -> appliPrete(mc) && attendu(1.0), 15, null);
            pas("signal-dimension", () -> E2eReseau.rcon("execute in minecraft:the_nether run tp " + nomJoueur(mc) + " 0 100 0"),
                    () -> {
                        Map<String, String> e = rconLu("e2etel etat " + nomJoueur(mc));
                        return attendu(3.0) && !(mc.screen instanceof OperatorPanelScreen) && "false".equals(e.get("panneau"))
                                && "false".equals(e.get("session"));
                    }, 30, null);
            pas("signal-dimension-releve", () -> journal("changement de dimension sous le panneau : écran " + mc.screen
                    + ", serveur " + rconLu("e2etel etat " + nomJoueur(mc))), () -> true, 1, null);
            pas("signal-retour-monde", () -> E2eReseau.rcon("execute in minecraft:overworld run tp " + nomJoueur(mc) + " "
                    + xyz(antenneM().offset(0, 0, 2))), () -> attendu(4.0) && mc.player.level().dimension()
                    == net.minecraft.world.level.Level.OVERWORLD, 30, null);
        } else {
            echap(mc, "signal-echap-fin");
        }
        bilanDuPont();
    }

    /**
     * Mode {@code antenne} sur un serveur dédié (après le mode {@code signal}, même monde : le joueur a fondé Mairie, le
     * téléphone de la case 0 porte sa carte) : l'appli « Antenne » par un vrai clic, les trois onglets, une carte
     * suspendue puis réactivée, un tarif refusé puis enregistré au clavier ; la vue de la page comparée à la console
     * (cartes, consommation) ; la source de Mairie coupée, vue en direct ; la page rechargée appli ouverte (le serveur
     * ferme le panneau) ; « Accueil » avant la première vue.
     */
    private static void composerAntenneServeur(Minecraft mc) {
        // L'antenne de Mairie (fondée au mode signal) relue à la composition : les places des pas en découlent.
        Map<String, String> m0 = rconLu("e2etel operateur " + MAIRIE);
        origine = null;
        for (String a : liste(m0.get("antennes"))) {
            // La principale (la première posée au mode signal) : position:en service:détail:FE du jour:principale.
            String[] champs = a.split(":");
            if ("true".equals(champs[4])) {
                String[] t = champs[0].split(",");
                origine = new BlockPos(Integer.parseInt(t[0]), Integer.parseInt(t[1]), Integer.parseInt(t[2]));
            }
        }
        if (origine == null || !nomJoueur(mc).equals(m0.get("fondateur"))) {
            echec("antenne-serveur", "le mode antenne suit le mode signal : Mairie absente ou d'un autre (" + m0 + ")");
            return;
        }
        pas("antenne-serveur-depart", () -> {
            String n = nomJoueur(mc);
            int x = mc.player.blockPosition().getX();
            E2eReseau.rcon("op " + n);
            E2eReseau.rcon("gamemode creative " + n);
            E2eReseau.rcon("e2etel cartes " + MAIRIE + " 3");
            mc.player.getInventory().selected = 0;
            journal("départ x=" + x + " ; Mairie en " + xyz(origine));
        }, () -> attendu(1.0) && mc.player.getMainHandItem().is(PhoneRegistry.PHONE.get()), 10, null);
        allerA(mc, "antenne-serveur-place", antenneM().offset(3, 0, 2));
        ouvrir(mc, "antenne-ouverture-1", Lock.LOCKED, null);
        pas("antenne-deverrouillage", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED) && cible(mc, "app-antenna") && vueReseau().founderAppAvailable()
                        && attendu(0.6), 15, null);
        clic(mc, "antenne-appli", "app-antenna", () -> appliPrete(mc), 15, null);
        pause("a01-appli-reseau");
        pas("antenne-vue-console", () -> {}, () -> {
            dev.oneforallsurvival.phone.net.OperatorView v = vueAppli(mc);
            Map<String, String> m = rconLu("e2etel operateur " + MAIRIE);
            int total = 0;
            for (String e : m.get("etats").replace("{", "").replace("}", "").split(",")) {
                if (e.contains("=")) {
                    total += Integer.parseInt(e.split("=")[1].trim());
                }
            }
            // L'antenne principale, comparée à elle-même : la page et la console ne rangent pas leurs listes pareil.
            String console = "";
            for (String x : liste(m.get("antennes"))) {
                if (x.startsWith(origine.getX() + "," + origine.getY() + "," + origine.getZ() + ":")) {
                    console = x.split(":")[2];
                }
            }
            var a = v.antennas().stream().filter(x -> x.pos().equals(origine)).findFirst().orElseThrow().load();
            String page = a.standby() + "+" + a.clients() + "+" + a.traffic();
            journal("vue de l'appli : " + v.cardTotal() + " carte(s), consommation " + page + " ; console : " + total
                    + " carte(s), " + console + ", actives " + m.get("actives"));
            if (v.cardTotal() != total || !page.equals(console)) {
                echec("antenne-vue-console", "page " + v.cardTotal() + " / " + page + ", console " + total + " / " + console);
            }
            for (var c : v.cards()) {
                if (c.holderName().startsWith("Essai")) {
                    idCible = c.simId().toString();
                }
            }
            return !idCible.isEmpty();
        }, 5, null);
        ongletAppli(mc, "antenne-onglet-cartes", "cards", OperatorPanelLayout.Tab.CARDS, "a02-appli-cartes");
        boutonAppli(mc, "antenne-suspendre", () -> "op-card-" + idCible, OperatorActionPacket.Action.SUSPEND,
                () -> idCible, () -> {
                    lireAppli(mc);
                    return "SUSPENDED".equals(appliCarte) && attendu(0.8);
                }, "a03-carte-suspendue");
        boutonAppli(mc, "antenne-reactiver", () -> "op-card-" + idCible, OperatorActionPacket.Action.REACTIVATE,
                () -> idCible, () -> {
                    lireAppli(mc);
                    return "ACTIVE".equals(appliCarte) && attendu(0.8);
                }, "a04-carte-reactivee");
        ongletAppli(mc, "antenne-onglet-tarif", "tariff", OperatorPanelLayout.Tab.TARIFF, null);
        saisirTarif(mc, "antenne-tarif-refuse", true, "a05-tarif-refuse");
        saisirTarif(mc, "antenne-tarif", false, "a06-tarif-au-lendemain-montants");
        ongletAppli(mc, "antenne-onglet-reseau", "network", OperatorPanelLayout.Tab.NETWORK, null);
        pas("antenne-source-coupee", () -> {
            E2eReseau.rcon("e2etel source " + xyz(antenneM().west()) + " false");
            E2eReseau.rcon("e2etel vider " + xyz(antenneM()));
        }, () -> appliPrete(mc) && sourceVue(mc) && attendu(1.0), 30, "a07-source-coupee-en-direct");
        pas("antenne-source-retablie", () -> E2eReseau.rcon("e2etel source " + xyz(antenneM().west()) + " true"),
                () -> appliPrete(mc) && !sourceVue(mc) && attendu(1.0), 30, "a08-source-retablie");
        // La page rechargée, appli ouverte : la page rouverte ne connaît plus le panneau ; le serveur doit le fermer.
        pas("antenne-rechargement", () -> mc.screen instanceof PhoneWebScreen,
                () -> executerDansLaPage((PhoneWebScreen) mc.screen, "location.reload();"), () -> {
                    lireAppli(mc);
                    return attendu(4.0) && !appliPanneau && stable(mc, "app-settings");
                }, 20, "a09-apres-rechargement");
        // « Accueil » avant la première vue : l'icône puis la flèche de retour dans le même instant.
        // Le panneau est déjà fermé après le rechargement : seul le pont prouve que l'appli s'est ouverte (antennaApp) et
        // refermée (opClose) par ces deux clics (revue de la tâche 13, I2).
        pas("antenne-accueil-avant-vue", () -> mc.screen instanceof PhoneWebScreen && stable(mc, "app-antenna"), () -> {
            appliAvant = SORTES_DU_PONT.getOrDefault("antennaApp", 0);
            fermeAvant = SORTES_DU_PONT.getOrDefault("opClose", 0);
            executerDansLaPage((PhoneWebScreen) mc.screen,
                    "document.getElementById('app-antenna').click();document.getElementById('op-close').click();");
        }, () -> {
            lireAppli(mc);
            return attendu(3.0) && !appliPanneau && ((PhoneWebScreen) mc.screen).antennaSession() < 0
                    && SORTES_DU_PONT.getOrDefault("antennaApp", 0) == appliAvant + 1
                    && SORTES_DU_PONT.getOrDefault("opClose", 0) == fermeAvant + 1;
        }, 20, "a10-accueil-avant-la-vue");
        pas("antenne-accueil-avant-vue-releve", () -> journal("« Accueil » avant la vue : antennaApp " + appliAvant + " -> "
                + SORTES_DU_PONT.getOrDefault("antennaApp", 0) + ", opClose " + fermeAvant + " -> "
                + SORTES_DU_PONT.getOrDefault("opClose", 0) + ", panneau au serveur " + appliPanneau), () -> true, 1, null);
        echap(mc, "antenne-echap-fin");
        bilanDuPont();
    }

    @Nullable
    private static OperatorPanelScreen panneau(Minecraft mc) {
        return mc.screen instanceof OperatorPanelScreen p && p.back() != null ? p : null;
    }

    @Nullable
    private static dev.oneforallsurvival.phone.net.OperatorView vueAppli(Minecraft mc) {
        if (mc.screen instanceof PhoneWebScreen w) {
            return w.antennaView();
        }
        OperatorPanelScreen p = panneau(mc);
        return p == null ? null : p.view();
    }

    /** L'appli ouverte et sa vue reçue (page : boîtes stables ; repli : le panneau Minecraft par-dessus). */
    private static boolean appliPrete(Minecraft mc) {
        if (mc.screen instanceof PhoneWebScreen w) {
            return w.antennaView() != null && stable(mc, "op-tab-cards");
        }
        return panneau(mc) != null;
    }

    /** Ce que le serveur tient : demandes de Mairie, état de la carte visée, tarif de demain, panneau ouvert. */
    private static void lireAppli(Minecraft mc) {
        if (SERVEUR != null) {
            // Serveur dédié : relu par la console RCON (E2eTelephoneServeur).
            Map<String, String> op = rconLu("e2etel operateur " + MAIRIE);
            appliDemandes = liste(op.get("demandes")).size();
            appliDemain = op.get("tarifDemain") == null || "-".equals(op.get("tarifDemain")) ? -1L
                    : Long.parseLong(op.get("tarifDemain"));
            appliCarte = idCible.isEmpty() ? "" : rconLu("e2etel carte " + idCible).getOrDefault("etat", "");
            appliPanneau = "true".equals(rconLu("e2etel etat " + mc.player.getGameProfile().getName()).get("panneau"));
            return;
        }
        serveur(mc, (srv, sp) -> {
            PhoneOperators r = PhoneOperators.get(srv);
            appliDemandes = r.requestsOf(idMairie).size();
            appliCarte = idCible.isEmpty() ? "" : r.card(java.util.UUID.fromString(idCible))
                    .map(c -> c.state().name()).orElse("");
            appliDemain = r.byId(idMairie).map(o -> o.nextTariff() == null ? -1L : o.nextTariff()).orElse(-1L);
            appliPanneau = dev.oneforallsurvival.phone.net.OperatorPanels.session(sp.getUUID()).isPresent();
        });
    }

    private static String resumeAppli(Minecraft mc) {
        dev.oneforallsurvival.phone.net.OperatorView v = vueAppli(mc);
        String ecran = mc.screen == null ? "aucun" : mc.screen.getClass().getSimpleName();
        if (v == null) {
            return "écran " + ecran + ", aucune vue de l'appli (fermée)";
        }
        StringBuilder etats = new StringBuilder();
        for (var a : v.antennas()) {
            etats.append(a.main() ? "principale " : "").append(a.state()).append(' ');
        }
        return "écran " + ecran + ", numéro " + v.session() + ", antennes " + etats.toString().trim()
                + (panneau(mc) != null ? ", ligne d'état « " + panneau(mc).status() + " »" : "");
    }

    /** La source de l'antenne en {@code pos} coupée (bloc d'énergie remplacé par de la pierre), sa réserve vidée. */
    private static void couper(ServerPlayer sp, BlockPos pos) {
        BlockPos source = pos.equals(antenneMairie) ? pos.east() : pos.north();
        sp.serverLevel().setBlockAndUpdate(source, Blocks.STONE.defaultBlockState());
        if (sp.serverLevel().getBlockEntity(pos) instanceof AntennaBlockEntity be) {
            be.drainEnergy(Integer.MAX_VALUE);
        }
    }

    /** La vue de l'appli, toujours ouverte, montre une antenne qui n'est plus en marche (mise à jour en direct). */
    private static boolean sourceVue(Minecraft mc) {
        dev.oneforallsurvival.phone.net.OperatorView v = vueAppli(mc);
        return v != null && v.antennas().stream().anyMatch(a -> a.state() != dev.oneforallsurvival.machine.MachineState.RUNNING);
    }

    private static void cliquerEn(Minecraft mc, @Nullable double[] c) {
        if (c == null) {
            throw new IllegalStateException("commande absente du panneau (écran " + mc.screen + ")");
        }
        Screen s = mc.screen;
        s.mouseMoved(c[0], c[1]);
        s.mouseClicked(c[0], c[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
        s.mouseReleased(c[0], c[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }

    private static void ongletAppli(Minecraft mc, String nom, String page, OperatorPanelLayout.Tab tab,
            @Nullable String image) {
        if (web) {
            clic(mc, nom, "op-tab-" + page, () -> attendu(0.9), 10, image);
            return;
        }
        pas(nom, () -> panneau(mc) != null, () -> cliquerEn(mc, panneau(mc).centreOf(tab, null, "")),
                () -> panneau(mc) != null && panneau(mc).tab() == tab && attendu(0.5), 5, image);
    }

    private static void boutonAppli(Minecraft mc, String nom, java.util.function.Supplier<String> idPage,
            OperatorActionPacket.Action action, java.util.function.Supplier<String> arg, BooleanSupplier fini,
            @Nullable String image) {
        if (web) {
            pas(nom, () -> stable(mc, idPage.get()), () -> cliquer(mc, idPage.get()), fini, 10, image);
            return;
        }
        pas(nom, () -> panneau(mc) != null && panneau(mc).centreOf(null, action, arg.get()) != null,
                () -> cliquerEn(mc, panneau(mc).centreOf(null, action, arg.get())), fini, 10, image);
    }

    /**
     * Le tarif de demain tapé au clavier : au-dessus du plafond ({@code refus} : le serveur le refuse, le tarif de
     * demain ne bouge pas, la ligne d'état le dit), sinon le plus petit de 25 et du plafond (le serveur le note).
     */
    private static void saisirTarif(Minecraft mc, String nom, boolean refus, String image) {
        saisirTarif(mc, nom, refus, -1L, image);
    }

    /** Comme ci-dessus, mais le tarif accepté est {@code valeur} (négatif : le plus petit de 25 et du plafond). */
    private static void saisirTarif(Minecraft mc, String nom, boolean refus, long valeur, String image) {
        pas(nom + "-champ", () -> web ? stable(mc, "op-tariff-field") : panneau(mc) != null
                && panneau(mc).centreOf(null, null, "") != null, () -> {
                    dev.oneforallsurvival.phone.net.OperatorView v = vueAppli(mc);
                    long cap = v == null ? 0L : v.cap();
                    tarifEssaye = refus ? cap + 1 : valeur >= 0L ? valeur : Math.min(25L, cap);
                    if (web) {
                        cliquer(mc, "op-tariff-field");
                    } else {
                        cliquerEn(mc, panneau(mc).centreOf(null, null, ""));
                    }
                }, () -> attendu(0.3), 5, null);
        pas(nom + "-clavier", () -> true, () -> taper(mc, Long.toString(tarifEssaye)), () -> attendu(0.4), 3, null);
        pas(nom + "-enregistrer", () -> web ? stable(mc, "op-tariff-save") : panneau(mc) != null,
                () -> {
                    tarifsAvant = SORTES_DU_PONT.getOrDefault("opTariff", 0);
                    if (web) {
                        cliquer(mc, "op-tariff-save");
                    } else {
                        cliquerEn(mc, panneau(mc).centreOf(null, OperatorActionPacket.Action.SET_TARIFF, ""));
                    }
                }, () -> {
                    lireAppli(mc);
                    boolean statut = web || (panneau(mc) != null && !panneau(mc).status().isEmpty());
                    // Le geste est parti (page : un opTariff de plus au pont) et le serveur a répondu ce qu'il fallait (barre
                    // d'action : refus au-dessus du plafond, ou tarif noté) : sans geste, rien de cela n'arrive (revue, I2).
                    String attendue = dev.oneforallsurvival.phone.net.OperatorActions.MESSAGE + (refus ? "tariff_above_cap" : "tariff_set");
                    boolean parti = !web || SORTES_DU_PONT.getOrDefault("opTariff", 0) == tarifsAvant + 1;
                    return (refus ? appliDemain != tarifEssaye : appliDemain == tarifEssaye) && statut && parti
                            && attendue.equals(messageEnBarre(mc)) && attendu(1.0);
                }, 10, image);
        pas(nom + "-releve", () -> journal(nom + " : tapé " + tarifEssaye + ", demain au serveur " + appliDemain
                + " ; " + resumeAppli(mc)), () -> true, 1, null);
    }

    private static void composerReseau(Minecraft mc) {
        if (SERVEUR != null) {
            echec("reseau", "le mode reseau se joue en monde solo (gestes du serveur intégré)");
            return;
        }
        decor(mc, 80);
        largeursReelles(mc);
        // Un téléphone neuf configuré : code cliqué, confirmé au clavier.
        ouvrir(mc, "reseau-ouverture-0", Lock.SETUP, null);
        assistantJusquAuFond(mc, "reseau-assistant", "aube", false);
        assistantVersLeCode(mc, "reseau-assistant", false);
        cliquerCode(mc, "reseau-choix", CODE);
        pas("reseau-confirmation-au-clavier", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED), 10, null);
        toutEstPret(mc, "reseau-assistant", "aube", null);
        pas("reseau-sans-carte", () -> {}, () -> {
            PhoneNetView n = vueReseau();
            if (n.sim() != PhoneSims.Validity.NONE || n.founderApp() || n.founderAppAvailable()) {
                echec("reseau-sans-carte", "avant toute antenne : " + resumeReseau(n));
            }
            return true;
        }, 2, "r01-sans-carte-accueil");
        echap(mc, "reseau-echap-0");

        // Deux antennes posées par un vrai clic, contre un bloc d'énergie créative ; Mairie fondée par le joueur.
        antennes(mc);
        pas("reseau-carte-emise", () -> serveur(mc, (srv, sp) -> {
            Optional<PhoneOperator> mairie = PhoneOperators.get(srv).byFounder(sp.getUUID());
            if (mairie.isEmpty()) {
                return;
            }
            carteEmise = PhoneSims.issueTo(sp, mairie.get(), sp.getUUID(), sp.getGameProfile().getName(),
                    EconomyClock.now()).isPresent();
        }), () -> carteEmise, 5, null);

        // Verrouillé, sans carte : « Pas de SIM », rien d'autre ; déverrouillé au clavier.
        ouvrir(mc, "reseau-ouverture-1", Lock.LOCKED, "r02-verrouille-pas-de-sim");
        pas("reseau-verrouille-pas-de-sim", () -> {}, () -> {
            PhoneNetView n = vueReseau();
            journal("verrouillé sans carte : " + resumeReseau(n));
            if (n.sim() != PhoneSims.Validity.NONE || !n.number().isEmpty() || !n.choices().isEmpty()
                    || !n.requestable().isEmpty() || n.founderApp() || n.founderAppAvailable()) {
                echec("reseau-verrouille-pas-de-sim", "vue verrouillée trop bavarde : " + resumeReseau(n));
            }
            return true;
        }, 2, null);
        pas("reseau-deverrouillage-clavier", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED) && cible(mc, id("app-antenna", "app-antenna")), 10, null);
        // Le fondateur sans carte : l'icône montrée, grisée ; le toucher part et reçoit « Pas de réseau ».
        pas("reseau-icone-grisee", () -> {}, () -> {
            PhoneNetView n = vueReseau();
            journal("icône Antenne sans carte : " + resumeReseau(n));
            if (!n.founderApp() || n.founderAppAvailable()) {
                echec("reseau-icone-grisee", "icône montrée et grisée attendue : " + resumeReseau(n));
            }
            return true;
        }, 2, null);
        pause("r03-accueil-icone-antenne-grisee");
        clic(mc, "reseau-appli-antenne", id("app-antenna", "app-antenna"),
                () -> PhoneClient.last().map(p -> p.last() == Result.NO_NETWORK).orElse(false), 10, null);
        pause("r04-appli-antenne-reponse");
        if (web) {
            clic(mc, "reseau-appli-antenne-ok", "alert-0", () -> stable(mc, "app-settings") && attendu(0.5), 10, null);
        }

        // La feuille « Carte SIM » : demande de carte à Lagon, puis la carte de Mairie glissée.
        clic(mc, "reseau-reglages", id("app-settings", "settings"), () -> cible(mc, id("row-sim", "sim")), 10, null);
        clic(mc, "reseau-feuille-sim", id("row-sim", "sim"), () -> cible(mc, "sim-request")
                && carteDansLaFeuille(mc) != null, 10, null);
        pause("r05-feuille-sim-sans-carte");
        clic(mc, "reseau-demander", "sim-request", () -> cible(mc, "request-" + idLagon), 10, null);
        pause("r06-liste-des-demandes");
        taillesDuRepli(mc, "r06b-liste-des-demandes");
        pas("reseau-demande-envoyee", () -> stable(mc, "request-" + idLagon), () -> cliquer(mc, "request-" + idLagon),
                // Le bandeau « Demande envoyée » s'affiche après la réponse : l'image attend qu'il soit à l'écran.
                () -> PhoneClient.last().map(p -> p.last() == Result.SIM_REQUESTED).orElse(false) && attendu(1.2), 10,
                "r07-demande-envoyee");
        pas("reseau-demande-inscrite", () -> serveur(mc, (srv, sp) -> reseauNote = "demandes de Lagon : "
                + PhoneOperators.get(srv).requestsOf(idLagon).size()), () -> !reseauNote.isEmpty() && attendu(0.3), 3,
                null);
        pas("reseau-demande-relevee", () -> journal(reseauNote), () -> true, 1, null);
        pause(null);
        pas("reseau-file-remplie", () -> serveur(mc, (srv, sp) -> {
            PhoneOperators registre = PhoneOperators.get(srv);
            int n = 0;
            while (n < 10_000 && registre.request(idMairie, java.util.UUID.randomUUID(), "Demandeur" + n,
                    EconomyClock.now()).isPresent()) {
                n++;
            }
            fileRemplie = registre.requestsOf(idMairie).size();
        }), () -> fileRemplie > 0, 5, null);
        pas("reseau-file-relevee", () -> journal("file de Mairie remplie : " + fileRemplie + " demande(s)"),
                () -> true, 1, null);
        pas("reseau-file-pleine", () -> stable(mc, "request-" + idMairie), () -> cliquer(mc, "request-" + idMairie),
                () -> PhoneClient.last().map(p -> p.last() == Result.REQUESTS_FULL).orElse(false) && attendu(0.8), 10,
                "r07b-file-pleine");
        if (web) {
            clic(mc, "reseau-file-pleine-ok", "alert-0", () -> stable(mc, "sim-request") && attendu(0.5), 10, null);
        }
        taillesDuRepli(mc, "r07c-file-pleine");
        pas("reseau-glisser", () -> carteDansLaFeuille(mc) != null && stable(mc, carteDansLaFeuille(mc)),
                () -> cliquer(mc, carteDansLaFeuille(mc)), () -> {
                    PhoneNetView n = vueReseau();
                    return n.sim() == PhoneSims.Validity.ACTIVE && MAIRIE.equals(n.operator()) && n.bars() == 4;
                }, 10, null);
        pause("r08-carte-inseree-4-barres");
        pas("reseau-ligne", () -> {}, () -> {
            PhoneNetView n = vueReseau();
            journal("ligne : " + resumeReseau(n));
            if (n.number().isEmpty() || !mc.player.getGameProfile().getName().equals(n.holder())) {
                echec("reseau-ligne", "numéro ou titulaire absents déverrouillé : " + resumeReseau(n));
            }
            return true;
        }, 2, null);
        pas("reseau-demande-grisee", () -> {}, () -> {
            if (cible(mc, "sim-request")) {
                echec("reseau-demande-grisee", "« Demander une carte » proposée avec une carte active");
            }
            return true;
        }, 2, null);
        taillesDuRepli(mc, "r08a-carte-inseree");
        etatDeLaCarte(mc, "reseau-suspendue", dev.oneforallsurvival.phone.net.SimCard.State.SUSPENDED,
                PhoneSims.Validity.SUSPENDED, "r08b-carte-suspendue");
        taillesDuRepli(mc, "r08c-carte-suspendue");
        etatDeLaCarte(mc, "reseau-reactivee", dev.oneforallsurvival.phone.net.SimCard.State.ACTIVE,
                PhoneSims.Validity.ACTIVE, null);
        pas("reseau-reactivee-barres", () -> {}, () -> vueReseau().bars() == 4, 5, null);
        clic(mc, "reseau-fermer-feuille", id("sim-close", "back"), () -> cible(mc, id("row-airplane", "airplane")),
                10, null);

        // Mode avion : 0 barre et « Mode avion » à leur place ; puis retour.
        clic(mc, "reseau-mode-avion", id("row-airplane", "airplane"),
                () -> PhoneClient.last().map(p -> p.airplane() && p.net().bars() == 0).orElse(false), 10, null);
        pause("r09-mode-avion");
        clic(mc, "reseau-mode-avion-coupe", id("row-airplane", "airplane"),
                () -> PhoneClient.last().map(p -> !p.airplane() && p.net().bars() == 4).orElse(false), 25, null);

        // Les barres suivent le joueur (relevé du serveur toutes les 20 tics) : 2 barres à 150 blocs, 0 à 300.
        deplacer(mc, "reseau-150-blocs", 150, 2, "r10-deux-barres");
        deplacer(mc, "reseau-300-blocs", 300, 0, "r11-zero-barre");
        deplacer(mc, "reseau-retour", 0, 4, null);
        echap(mc, "reseau-echap-1");

        // Verrouillé avec une carte : l'opérateur et les barres, ni numéro ni titulaire.
        ouvrir(mc, "reseau-ouverture-2", Lock.LOCKED, "r12-verrouille-operateur");
        pas("reseau-verrouille-operateur", () -> {}, () -> {
            PhoneNetView n = vueReseau();
            journal("verrouillé avec carte : " + resumeReseau(n));
            if (n.sim() != PhoneSims.Validity.ACTIVE || !MAIRIE.equals(n.operator()) || n.bars() != 4
                    || !n.number().isEmpty() || !n.holder().isEmpty() || !n.choices().isEmpty() || n.founderApp()
                    || n.founderAppAvailable()) {
                echec("reseau-verrouille-operateur", "vue verrouillée : " + resumeReseau(n));
            }
            return true;
        }, 2, null);

        // Retrait par la feuille.
        pas("reseau-deverrouillage-2", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED) && cible(mc, id("app-settings", "settings")), 10, null);
        // Avec la carte de Mairie et du signal : l'icône vive.
        pas("reseau-icone-vive", () -> {}, () -> {
            PhoneNetView n = vueReseau();
            journal("icône Antenne avec sa carte : " + resumeReseau(n));
            if (!n.founderApp() || !n.founderAppAvailable()) {
                echec("reseau-icone-vive", "icône vive attendue : " + resumeReseau(n));
            }
            return true;
        }, 2, null);
        pause("r12b-accueil-icone-antenne-vive");
        clic(mc, "reseau-reglages-2", id("app-settings", "settings"), () -> cible(mc, id("row-sim", "sim")), 10, null);
        clic(mc, "reseau-feuille-sim-2", id("row-sim", "sim"), () -> cible(mc, "sim-remove"), 10, null);
        pause("r13-feuille-sim-carte-active");
        etatDeLaCarte(mc, "reseau-desactivee", dev.oneforallsurvival.phone.net.SimCard.State.DEACTIVATED,
                PhoneSims.Validity.DEACTIVATED, "r13b-carte-desactivee");
        taillesDuRepli(mc, "r13c-carte-desactivee");
        clic(mc, "reseau-retirer", "sim-remove", () -> {
            PhoneNetView n = vueReseau();
            return n.sim() == PhoneSims.Validity.NONE
                    && PhoneClient.last().map(p -> p.last() == Result.SIM_REMOVED || p.last() == Result.NONE)
                    .orElse(false);
        }, 10, null);
        pause("r14-carte-retiree");
        deplacer(mc, "reseau-loin-pour-la-liste", 300, 0, null);
        pas("reseau-loin-releve", () -> {}, () -> vueReseau().requestable().isEmpty() && attendu(1.5), 8, null);
        clic(mc, "reseau-liste-vide", "sim-request", () -> (web || (mc.screen instanceof PhoneFallbackScreen r
                        && r.widgets().containsKey("request-none"))) && attendu(1.0), 10,
                "r15-aucun-operateur");
        taillesDuRepli(mc, "r15b-aucun-operateur");
        deplacer(mc, "reseau-retour-2", 0, 0, null);
        echap(mc, "reseau-echap-2");
        bilanDuPont();
    }

    /**
     * Le serveur passe la carte du joueur à {@code etat} (comme le fera le panneau de l'opérateur, tâche 9) ; la vue
     * reçue (relevé toutes les 20 tics) doit porter {@code vu}.
     */
    private static void etatDeLaCarte(Minecraft mc, String nom, dev.oneforallsurvival.phone.net.SimCard.State etat,
            PhoneSims.Validity vu, @Nullable String image) {
        pas(nom, () -> serveur(mc, (srv, sp) -> {
            PhoneOperators registre = PhoneOperators.get(srv);
            etatCarte = registre.cardsOf(idMairie).stream().filter(c -> sp.getUUID().equals(c.holder())).findFirst()
                    .map(c -> registre.setState(c.simId(), etat) ? etat.name() : "refusé").orElse("aucune carte");
        }), () -> vueReseau().sim() == vu, 8, null);
        // La page renvoie sa mise en page 720 ms après le rendu : un clic plus tôt viserait l'ancienne (la feuille
        // change de hauteur avec l'état de la carte). Une seconde de pause, puis l'image.
        pause(image);
        pas(nom + "-releve", () -> journal(nom + " : registre " + etatCarte + ", vue " + resumeReseau(vueReseau())),
                () -> true, 1, null);
    }

    /**
     * Repli seulement : la même feuille à l'interface de 320 × 240 (fenêtre 640 × 480, échelle 2) et à une grande
     * interface (fenêtre 1920 × 1040, échelle 2 : 960 × 520), puis retour à 1280 × 720. Rien n'est écrit dans
     * {@code options.txt}.
     */
    private static void taillesDuRepli(Minecraft mc, String image) {
        if (web) {
            return;
        }
        pas(image + "-320x240", () -> {
            taille(mc, 640, 480);
            echelle(mc, 2);
        }, () -> attendu(1.5) && mc.getWindow().getGuiScaledWidth() == 320, 6, image + "-320x240");
        pas(image + "-960x520", () -> {
            taille(mc, 1920, 1040);
            echelle(mc, 2);
        }, () -> attendu(1.5) && mc.getWindow().getGuiScaledWidth() == 960, 6, image + "-960x520");
        pas(image + "-retour", () -> {
            taille(mc, 1280, 720);
            echelle(mc, 2);
        }, () -> attendu(1.5) && mc.getWindow().getGuiScaledWidth() == 640, 6, null);
    }

    /**
     * Les textes fixes de l'écran de repli (lot T2) dans la langue du client : la largeur réelle de la police du jeu
     * ({@code Font.width}) ne doit dépasser nulle part la borne {@code FontEstimate} qui sert aux essais JUnit
     * ({@code PhoneFallbackTextsTest}) ; sinon ces essais ne prouveraient rien.
     */
    private static void largeursReelles(Minecraft mc) {
        pas("reseau-largeurs", () -> {
            String k = "screen.oneforallsurvival.phone.";
            List<Component> textes = new ArrayList<>();
            for (String nom : List.of("settings", "antenna_app", "sim_remove", "sim_request", "no_choices",
                    "no_requestable", "back", "change_code", "lock", "erase", "erase_confirm", "sim_inserted",
                    "sim_removed", "sim_unknown", "inventory_full", "sim_requested", "already_requested", "no_network",
                    "requests_full", "not_owner", "plan.prepaid", "plan.founder", "plan.suspended", "no_sim",
                    "sim_unrecognized", "sim_suspended", "sim_inactive", "no_service")) {
                textes.add(Component.translatable(k + nom));
            }
            textes.add(Component.translatable("message.oneforallsurvival.relay.caller_airplane"));
            textes.add(Component.translatable("tooltip.oneforallsurvival.phone.no_sim"));
            textes.add(Component.translatable(k + "sim", "06 12 34 56 78"));
            textes.add(Component.translatable(k + "plan.line", Component.translatable(k + "plan.founder")));
            textes.add(Component.translatable(k + "plan.next", dev.oneforallsurvival.economy.CoinMath.format(7777L)));
            textes.add(Component.translatable(k + "plan.unpaid", dev.oneforallsurvival.economy.CoinMath.format(7777L)));
            for (String oui : List.of("on", "off")) {
                textes.add(Component.translatable(k + "airplane", Component.translatable(k + oui)));
            }
            for (String fond : PhoneWallpapers.IDS) {
                textes.add(Component.translatable(k + "wallpaper", Component.translatable(k + "wallpaper." + fond)));
            }
            int depasse = 0;
            StringBuilder plus = new StringBuilder();
            for (Component c : textes) {
                String s = c.getString();
                int reel = mc.font.width(s);
                int estime = dev.oneforallsurvival.phone.client.FontEstimate.width(s);
                if (reel > estime) {
                    depasse++;
                    plus.append(" « ").append(s).append(" » ").append(reel).append(" > ").append(estime).append(';');
                }
                if (s.equals(textes.get(0).getString()) || reel > estime) {
                    journal("largeur « " + s + " » : réelle " + reel + ", estimée " + estime);
                }
            }
            journal("largeurs : " + textes.size() + " textes fixes, " + depasse + " plus large(s) que l'estimation"
                    + plus);
            if (depasse > 0) {
                echec("reseau-largeurs", depasse + " texte(s) plus large(s) que FontEstimate :" + plus);
            }
        }, () -> true, 1, null);
    }

    /** L'identifiant de la première carte de l'inventaire proposée par la feuille ({@code sim-choice-<case>}), ou nul. */
    @Nullable
    private static String carteDansLaFeuille(Minecraft mc) {
        List<PhoneSims.SimChoice> cartes = vueReseau().choices();
        return cartes.isEmpty() ? null : "sim-choice-" + cartes.get(0).slot();
    }

    /**
     * Les deux antennes : un bloc d'énergie créative posé par le serveur, puis l'antenne tenue en main posée contre lui
     * par un vrai {@code useItemOn} sur le sol. Mairie : fondée par le joueur (le nom se donne par le serveur, le
     * panneau arrive à la tâche 9). Lagon : un opérateur d'un fondateur fictif, que l'objet porte ({@code markOperator}).
     */
    private static void antennes(Minecraft mc) {
        pas("reseau-depart", () -> serveur(mc, (srv, sp) -> {
            departReseau = sp.position();
            BlockPos pied = sp.blockPosition();
            Block creatif = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("createaddition", "creative_energy"));
            boolean pack = creatif != null && creatif != Blocks.AIR;
            sp.serverLevel().setBlockAndUpdate(pied.east(3), pack ? creatif.defaultBlockState()
                    : Blocks.STONE.defaultBlockState());
            sp.serverLevel().setBlockAndUpdate(pied.west(3), pack ? creatif.defaultBlockState()
                    : Blocks.STONE.defaultBlockState());
            PhoneOperators registre = PhoneOperators.get(srv);
            // Mode appel : Lagon est fondé par le correspondant simulé, qui peut ainsi s'émettre sa carte.
            java.util.UUID fondatrice = fondateurLagon != null ? fondateurLagon : java.util.UUID.randomUUID();
            PhoneOperators.Result lagon = registre.found(fondatrice, fondateurLagon != null ? "Maelle"
                    : "Fondatrice", LAGON, EconomyClock.now());
            if (lagon.founded()) {
                idLagon = lagon.operator().id();
            }
            ItemStack mairie = new ItemStack(PhoneRegistry.ANTENNA_ITEM.get());
            sp.getInventory().setItem(7, mairie);
            ItemStack autre = new ItemStack(PhoneRegistry.ANTENNA_ITEM.get());
            if (lagon.founded()) {
                AntennaItem.markOperator(autre, lagon.operator());
            }
            sp.getInventory().setItem(8, autre);
            antenneMairie = pied.east(2);
            antenneLagon = pied.west(2);
            journal("énergie : " + (pack ? "createaddition:creative_energy" : "pierre (pack absent)")
                    + " ; Lagon " + lagon.status());
        }), () -> antenneLagon != null && !idLagon.isEmpty()
                && mc.player.getInventory().getItem(7).is(PhoneRegistry.ANTENNA_ITEM.get())
                && mc.player.getInventory().getItem(8).is(PhoneRegistry.ANTENNA_ITEM.get()), 5, null);
        poserAntenne(mc, "reseau-pose-mairie", 7, () -> antenneMairie);
        pas("reseau-fonder-mairie", () -> serveur(mc, (srv, sp) -> {
            Optional<PhoneOperators.Result> r = AntennaBlock.found(sp, antenneMairie, MAIRIE);
            reseauNote = "fondation de Mairie : " + r.map(x -> x.status().name()).orElse("refusée");
            r.filter(PhoneOperators.Result::founded).ifPresent(x -> idMairie = x.operator().id());
        }), () -> reseauNote.startsWith("fondation") && attendu(0.3), 5, null);
        pas("reseau-fondation-relevee", () -> journal(reseauNote), () -> true, 1, null);
        poserAntenne(mc, "reseau-pose-lagon", 8, () -> antenneLagon);
        pas("reseau-telephone-en-main", () -> mc.player.getInventory().selected = caseDuTelephone,
                () -> mc.player.getMainHandItem().is(PhoneRegistry.PHONE.get()) && attendu(0.3), 5, null);
        pas("reseau-antennes-en-service", () -> {}, () -> {
            serveur(mc, (srv, sp) -> antennesEnService = enService(sp.serverLevel(), antenneMairie)
                    && enService(sp.serverLevel(), antenneLagon));
            return antennesEnService;
        }, 20, "r00-antennes");
    }

    private static boolean enService(ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof AntennaBlockEntity be) || be.antennaId() == null) {
            return false;
        }
        return PhoneOperators.get(level.getServer()).antenna(be.antennaId())
                .map(r -> AntennaBlockEntity.inService(r, level.getGameTime())).orElse(false);
    }

    /** L'antenne de la case {@code slot} de la barre, posée par un vrai clic sur le sol sous {@code ou}. */
    private static void poserAntenne(Minecraft mc, String nom, int slot, java.util.function.Supplier<BlockPos> ou) {
        pas(nom, () -> {
            mc.player.getInventory().selected = slot;
            BlockPos sol = ou.get().below();
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false));
        }, () -> mc.level.getBlockState(ou.get()).is(PhoneRegistry.ANTENNA.get()) && attendu(0.5), 5, null);
    }

    /**
     * Le joueur est replacé à {@code dx} blocs à l'est du départ (le serveur le téléporte) ; le relevé du signal doit
     * donner {@code barres} barres dans les 3 s (20 tics par relevé).
     */
    private static void deplacer(Minecraft mc, String nom, int dx, int barres, @Nullable String image) {
        pas(nom, () -> serveur(mc, (srv, sp) -> {
            Vec3 d = departReseau;
            sp.teleportTo(sp.serverLevel(), d.x + dx, d.y, d.z, sp.getYRot(), sp.getXRot());
        }), () -> vueReseau().bars() == barres && attendu(1.0), 8, image);
        pas(nom + "-releve", () -> journal(nom + " : " + resumeReseau(vueReseau())), () -> true, 1, null);
    }

    /** La prise : un bloc d'énergie créative comme mur, la prise contre lui, le téléphone branché puis repris. */
    private static void prise(Minecraft mc) {
        pas("prise-posee", () -> poserLaPrise(mc), () -> prise != null && attendu(1.0), 5, null);
        pas("brancher", () -> utiliserLaPrise(mc), () -> mc.player.getMainHandItem().isEmpty()
                && mc.level.getBlockState(prise).getValue(WallSocketBlock.PLUGGED), 5, "17-branche");
        pas("charge", () -> {}, () -> {
            lireLaPrise(mc);
            return attendu(8.0);
        }, 12, "18-en-charge");
        pas("charge-releve", () -> journal("prise : " + etatPrise), () -> true, 1, null);
        pas("reprendre", () -> utiliserLaPrise(mc), () -> mc.player.getMainHandItem().is(PhoneRegistry.PHONE.get()),
                5, null);
        ouvrir(mc, "ouverture-3", Lock.LOCKED, "19-batterie-remontee");
        pas("batterie-remontee", () -> {}, () -> {
            int b = PhoneClient.last().map(PhoneStatePacket::battery).orElse(-1);
            journal("batterie après la prise : " + b + " % (avant la prise : " + batterieApresBaisse + " %)");
            if (b <= batterieApresBaisse) {
                echec("batterie-remontee", "batterie " + b + " % après la prise, " + batterieApresBaisse + " % avant");
            }
            return true;
        }, 2, null);
    }

    /**
     * Effacement depuis l'écran : la fin du blocage attendue, déverrouillage, Réglages, Effacer, code demandé,
     * confirmation ; le serveur ferme l'écran ({@code ERASED}) ; la réouverture revient au choix du code.
     * L'écran est encore ouvert, verrouillé et bloqué, en entrant.
     */
    private static void effacement(Minecraft mc) {
        pas("fin-du-blocage", () -> {}, () -> stable(mc, "key-0") && attendu(1.0), 75, "21-fin-du-blocage");
        pas("fin-du-blocage-marge", () -> {}, () -> attendu(1.5), 3, null);
        cliquerCode(mc, "deverrouillage", NOUVEAU);
        pas("deverrouille", () -> {}, () -> etat(Lock.UNLOCKED) && cible(mc, id("app-settings", "settings")), 10,
                null);
        clic(mc, "reglages-2", id("app-settings", "settings"), () -> cible(mc, id("row-code", "erase")), 10, null);
        pause(null);
        if (web) {
            // « Effacer le téléphone » est en bas de la liste des Réglages : vraie molette au milieu de l'écran, un cran
            // à la fois, jusqu'à ce que la ligne paraisse dans la mise en page.
            pas("defiler-reglages", () -> {}, () -> {
                if (cible(mc, "row-erase")) {
                    return attendu(0.3);
                }
                if (System.nanoTime() - dernierCranNs < 250_000_000L) {
                    return false;
                }
                dernierCranNs = System.nanoTime();
                Rect f = ((PhoneWebScreen) mc.screen).frameRect();
                double x = f.x() + f.width() / 2.0;
                double y = f.y() + f.height() / 2.0;
                mc.screen.mouseMoved(x, y);
                mc.screen.mouseScrolled(x, y, -1.0);
                return false;
            }, 10, "21b-reglages-bas");
            clic(mc, "effacer", "row-erase", () -> cible(mc, "sheet-cancel") && cible(mc, "key-1"), 10, null);
            pause("22a-effacer-code-demande");
            cliquerCode(mc, "effacement", NOUVEAU);
            pas("effacement-confirmation", () -> {}, () -> stable(mc, "alert-1"), 10, null);
            pause("22-effacer-confirmation");
            clic(mc, "effacement-confirme", "alert-1", () -> fermeePar(mc, CloseReason.ERASED), 10, null);
        } else {
            pas("code-pour-effacer", () -> stable(mc, "old"), () -> remplir(mc, "old", NOUVEAU), () -> attendu(0.5), 3,
                    null);
            clic(mc, "effacer-arme", "erase", () -> attendu(0.5), 3, "22-effacer-confirmation");
            clic(mc, "effacement-confirme", "erase", () -> fermeePar(mc, CloseReason.ERASED), 10, null);
        }
        messageDeFermeture("effacement-ferme", CloseReason.ERASED, "23-efface-message");
        ouvrir(mc, "reouverture-choix-du-code", Lock.SETUP, "24-apres-effacement-bonjour");
        assistantJusquAuFond(mc, "assistant-2", "jungle", false);
        assistantVersLeCode(mc, "assistant-2", false);
        cliquerCode(mc, "rechoix", CODE);
        pause(null);
        cliquerCode(mc, "rechoix-confirmation", CODE);
        toutEstPret(mc, "assistant-2", "jungle", null);
        pas("re-deverrouille", () -> {}, () -> etat(Lock.UNLOCKED) && cible(mc, id("app-settings", "settings")), 10,
                null);
        echap(mc, "echap-4");
    }

    /** Le téléphone quitte la main, écran ouvert (vraie molette : case suivante) : le serveur ferme en {@code PHONE_GONE}. */
    private static void telephoneHorsMain(Minecraft mc) {
        ouvrir(mc, "ouverture-hors-main", null, null);
        pas("telephone-hors-main", () -> mc.player.getInventory().selected = (caseDuTelephone + 1) % 9,
                () -> fermeePar(mc, CloseReason.PHONE_GONE), 10, null);
        messageDeFermeture("telephone-hors-main-message", CloseReason.PHONE_GONE, "25-telephone-hors-main");
        pas("telephone-en-main-retour", () -> mc.player.getInventory().selected = caseDuTelephone,
                () -> mc.player.getMainHandItem().is(PhoneRegistry.PHONE.get()) && attendu(0.5), 5, null);
    }

    /** {@code /phone reset} de l'équipe, écran ouvert : le serveur ferme en {@code ERASED} ; réouverture au choix du code. */
    private static void resetParLEquipe(Minecraft mc) {
        ouvrir(mc, "ouverture-reset", null, null);
        pas("reset-equipe", () -> mc.player.connection.sendCommand("phone reset"),
                () -> fermeePar(mc, CloseReason.ERASED), 10, null);
        messageDeFermeture("reset-equipe-ferme", CloseReason.ERASED, "26-reset-equipe");
        ouvrir(mc, "ouverture-apres-reset", Lock.SETUP, "27-apres-reset-bonjour");
        if (web) {
            adresseNonPermise(mc);
        }
        echap(mc, "echap-5");
    }

    /**
     * La page part vers une adresse non permise (locale : {@code about:blank#hors-page}, jamais une page externe) ;
     * {@code McefHooks.onAddressChange} doit la ramener à la page du téléphone, à la tâche suivante, sans plantage :
     * la page renvoie {@code ready} et l'écran reste celui du téléphone, sur le même état.
     */
    private static void adresseNonPermise(Minecraft mc) {
        pas("adresse-non-permise", () -> {
            readyAvant = SORTES_DU_PONT.getOrDefault("ready", 0);
            executerDansLaPage((PhoneWebScreen) mc.screen, "location.href = 'about:blank#hors-page';");
        }, () -> {
            if (!(mc.screen instanceof PhoneWebScreen w) || SORTES_DU_PONT.getOrDefault("ready", 0) <= readyAvant
                    || !cible(mc, "wz-start") || !attendu(1.0)) {
                return false;
            }
            journal("adresse non permise : la page est revenue (signal ready "
                    + SORTES_DU_PONT.getOrDefault("ready", 0) + ", avant " + readyAvant + "), état " + w.state().lock());
            return w.state().lock() == Lock.SETUP;
        }, 10, "27b-retour-apres-adresse-non-permise");
    }

    /** Un script dans la page de l'écran web, par le chemin de l'écran lui-même ({@code WebScreen.run}). */
    private static void executerDansLaPage(PhoneWebScreen w, String script) {
        try {
            java.lang.reflect.Method run = WebScreen.class.getDeclaredMethod("run", String.class);
            run.setAccessible(true);
            run.invoke(w, script);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("script non envoyé à la page : " + e);
        }
    }

    /**
     * Repli en cours de route (MCEF chargé, page qui casse) : une page absente ({@code LOAD_ERROR}), puis une page sans
     * signal {@code ready} ({@code NO_READY}) ; le repli s'ouvre sur le même état, un seul avis en tout.
     */
    private static void repliEnCoursDeRoute(Minecraft mc) {
        pas("page-absente", () -> System.setProperty(PAGE_PROP, "phone/absente.html"), () -> true, 1, null);
        ouvrirVersLeRepli(mc, "repli-load-error", REPLI_MAX_S, "28-repli-load-error");
        echap(mc, "echap-6");
        pas("page-sans-ready", () -> System.setProperty(PAGE_PROP, "phone/phone.css"), () -> true, 1, null);
        ouvrirVersLeRepli(mc, "repli-no-ready", NO_READY_MAX_S, "29-repli-no-ready");
        echap(mc, "echap-7");
        pas("page-normale", () -> System.clearProperty(PAGE_PROP), () -> true, 1, null);
    }

    /** Ouvre le téléphone sur une page qui casse : l'écran web d'abord, puis le repli sur le même état. */
    private static void ouvrirVersLeRepli(Minecraft mc, String nom, double max, String image) {
        pas(nom, () -> {
            ouvertures++;
            webVu = false;
            ouvertureNs = System.nanoTime();
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        }, () -> mc.screen instanceof PhoneFallbackScreen && verifierLeRepli(mc, nom, max, true), max + 5, null);
        pas(nom + "-ecran", () -> {}, () -> attendu(0.8), 3, image);
    }

    /** Le repli ouvert : délai depuis l'usage, même état que le dernier reçu, écran web vu d'abord si demandé. */
    private static boolean verifierLeRepli(Minecraft mc, String nom, double max, boolean webAttenduDAbord) {
        PhoneFallbackScreen r = (PhoneFallbackScreen) mc.screen;
        double delai = secondes(ouvertureNs);
        PhoneStatePacket montre = r.state();
        PhoneStatePacket dernier = PhoneClient.last().orElse(null);
        boolean meme = dernier != null && montre.session() == dernier.session() && montre.lock() == dernier.lock()
                && montre.battery() == dernier.battery() && montre.wallpaper().equals(dernier.wallpaper());
        journal(String.format(Locale.ROOT, "%s : repli ouvert %.2f s après l'usage, écran web vu d'abord %s, état "
                + "montré %s %s %d %%, dernier reçu %s", nom, delai, webVu, montre.lock(), montre.wallpaper(),
                montre.battery(), resume()));
        if (delai > max) {
            echec(nom, String.format(Locale.ROOT, "repli après %.2f s, au plus %.1f s attendu", delai, max));
        }
        if (!meme) {
            echec(nom, "le repli ne montre pas le dernier état reçu");
        }
        if (webAttenduDAbord && !webVu) {
            echec(nom, "l'écran web n'a pas été ouvert avant le repli");
        }
        return true;
    }

    // --- Performance -----------------------------------------------------------------------------------------------

    private static void composerPerf(Minecraft mc) {
        decor(mc, 100);
        pas("perf-reglages", () -> {
            if (SANS_PLAFOND) {
                // En mémoire seulement : options.txt n'est pas réécrit.
                mc.options.enableVsync().set(false);
                mc.getWindow().updateVsync(false);
                mc.options.framerateLimit().set(260);
                mc.getWindow().setFramerateLimit(260);
            }
            var f = mc.getWindow();
            journal(String.format(Locale.ROOT, "perf réglages : fenêtre %dx%d, échelle %.0f, synchro verticale %s, "
                    + "plafond %d img/s%s, distance de rendu %d, graphismes %s, Xmx %d Mo", f.getWidth(), f.getHeight(),
                    f.getGuiScale(), mc.options.enableVsync().get(), mc.options.framerateLimit().get(),
                    mc.options.framerateLimit().get() >= 260 ? " (illimité)" : "", mc.options.renderDistance().get(),
                    mc.options.graphicsMode().get(), Runtime.getRuntime().maxMemory() / (1024 * 1024)));
            serveur(mc, (srv, sp) -> sp.teleportTo(sp.serverLevel(), 0.5, sp.getY(), 0.5, 0f, 15f));
        }, () -> attendu(STABILISATION_S), STABILISATION_S + 5, "p01-avant");
        pas("perf-debut", () -> etape("perf-debut"), () -> true, 1, null);
        mesure("perf-avant-temoin", 30); // témoin : la mesure « avant » ne bouge plus d'une fenêtre à l'autre
        mesure("perf-avant", 30);
        tas("perf-tas-avant");
        ouvrirPerf(mc, "perf-ouverture", "p02-pendant");
        mesure("perf-pendant", 60);
        echap(mc, "perf-fermeture");
        mesure("perf-apres", 30);
        tas("perf-tas-apres");
        for (int n = 1; n <= 5; n++) {
            ouvrirPerf(mc, "perf-cycle-" + n + "-ouverture", null);
            pas("perf-cycle-" + n + "-ouvert", () -> {}, () -> attendu(10.0), 12, null);
            echap(mc, "perf-cycle-" + n + "-fermeture");
            pas("perf-cycle-" + n + "-ferme", () -> {}, () -> attendu(10.0), 12, null);
            tas("perf-cycle-" + n + "-tas");
        }
        pas("perf-bilan", () -> {
            double avant = MESURES.getOrDefault("perf-avant", 0.0);
            double pendant = MESURES.getOrDefault("perf-pendant", 0.0);
            double apres = MESURES.getOrDefault("perf-apres", 0.0);
            double tasAvant = MESURES.getOrDefault("perf-tas-avant", 0.0);
            double tasApres = MESURES.getOrDefault("perf-tas-apres", 0.0);
            double[] cycles = new double[5];
            for (int n = 1; n <= 5; n++) {
                cycles[n - 1] = MESURES.getOrDefault("perf-cycle-" + n + "-tas", 0.0);
                journal(String.format(Locale.ROOT, "perf cycle=%d tas=%.1f", n, cycles[n - 1]));
            }
            journal(String.format(Locale.ROOT, "perf avant=%.1f pendant=%.1f apres=%.1f tas_avant=%.1f "
                    + "tas_apres=%.1f (img/s ; Mo après GC)", avant, pendant, apres, tasAvant, tasApres));
            journal(String.format(Locale.ROOT, "perf rapports : pendant %.1f %% d'avant, après %.1f %% ; tas %+.1f Mo ;"
                    + " %+.1f Mo par ouverture sur cinq", 100 * pendant / avant, 100 * apres / avant,
                    tasApres - tasAvant, (cycles[4] - tasApres) / 5));
            List<String> manques = TelephoneBilan.perf(avant, pendant, apres, tasAvant, tasApres, cycles);
            if (manques.isEmpty()) {
                journal("perf : tous les seuils tiennent");
            }
            for (String m : manques) {
                echec("perf", m);
            }
        }, () -> true, 1, null);
        pas("perf-fin", () -> etape("perf-fin"), () -> true, 1, null);
    }

    private static void ouvrirPerf(Minecraft mc, String nom, @Nullable String image) {
        pas(nom, () -> {
            etape(nom);
            ouvertures++;
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        }, () -> ecranPret(mc), 20, null);
        pas(nom + "-pret", () -> etape(nom + "-pret"), () -> attendu(0.8), 3, image);
    }

    /** Images par seconde comptées pendant {@code s} secondes. */
    private static void mesure(String nom, double s) {
        pas(nom, () -> {
            etape(nom + "-debut");
            imagesDebut = imagesRendues;
            mesureDebutNs = System.nanoTime();
        }, () -> {
            double ecoule = secondes(mesureDebutNs);
            if (ecoule < s) {
                return false;
            }
            double fps = (imagesRendues - imagesDebut) / ecoule;
            MESURES.put(nom, fps);
            journal(String.format(Locale.ROOT, "%s : %d images en %.2f s, %.1f img/s", nom, imagesRendues - imagesDebut,
                    ecoule, fps));
            etape(nom + "-fin");
            return true;
        }, s + 5, null);
    }

    /** Tas après deux GC à une seconde d'écart. */
    private static void tas(String nom) {
        pas(nom, System::gc, () -> {
            if (!attendu(1.0)) {
                return false;
            }
            System.gc();
            Runtime rt = Runtime.getRuntime();
            double mo = (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0);
            MESURES.put(nom, mo);
            journal(String.format(Locale.ROOT, "%s : tas après GC %.1f Mo (alloué %d Mo)", nom, mo,
                    rt.totalMemory() / (1024 * 1024)));
            etape(nom);
            return true;
        }, 5, null);
    }

    /** Horodatage d'une étape, au journal et dans {@code etapes.txt} (lu par {@code tools/telephone-memoire.ps1}). */
    private static void etape(String nom) {
        long t = System.currentTimeMillis();
        journal("etape " + nom + " " + t);
        ecrireFichier("etapes.txt", t + ";" + nom + "\n", true);
    }

    // --- WebDisplays -----------------------------------------------------------------------------------------------

    private static void composerWebDisplays(Minecraft mc) {
        decor(mc, 30);
        // Le téléphone d'abord : notre routeur de messages (oneforallQuery) est posé sur le client partagé de MCEF à la
        // première vue ; le navigateur du minePad, créé ensuite, reçoit donc la fonction et s'en sert.
        ouvrir(mc, "wd-telephone-avant", Lock.SETUP, "wd-00-telephone-avant-le-pad");
        echap(mc, "wd-telephone-avant-ferme");
        pas("wd-pad-donne", () -> serveur(mc, (srv, sp) -> {
            Item padObjet = ForgeRegistries.ITEMS.getValue(new ResourceLocation("webdisplays", "minepad"));
            if (padObjet == null || padObjet == Items.AIR) {
                return;
            }
            ItemStack pad = new ItemStack(padObjet);
            pad.getOrCreateTag().putString("PadURL", SELFTEST);
            ItemStack phone = sp.getMainHandItem().copy();
            sp.getInventory().setItem(caseDuTelephone, pad);
            sp.getInventory().setItem((caseDuTelephone + 1) % 9, phone);
        }), () -> mc.player.getMainHandItem().getItem() != PhoneRegistry.PHONE.get()
                && !mc.player.getMainHandItem().isEmpty(), 5, null);
        pas("wd-pad-cree", () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND), () -> attendu(2.0), 4,
                null);
        pas("wd-pad-ouvert", () -> {
            journal("minePad : étiquette " + mc.player.getMainHandItem().getTag());
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        }, () -> ecranDeWebDisplays(mc) && attendu(6.0), 15, "wd-01-minepad-selftest");
        pas("wd-pad-ecran", () -> journal("écran de WebDisplays : " + mc.screen.getClass().getName()), () -> true, 1,
                null);
        // Le minePad ne se ferme que par Maj+Échap (GuiMinePad.keyChanged, lu par javap) : Échap seul va à la page.
        pas("wd-pad-ferme", () -> mc.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE,
                GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_ESCAPE), GLFW.GLFW_MOD_SHIFT), () -> mc.screen == null, 5, null);
        // Le minePad dans la main gauche (son navigateur reste vivant), le téléphone dans la main droite.
        pas("wd-pad-en-main-gauche", () -> serveur(mc, (srv, sp) -> {
            ItemStack pad = sp.getInventory().getItem(caseDuTelephone).copy();
            sp.setItemSlot(EquipmentSlot.OFFHAND, pad);
            sp.getInventory().setItem(caseDuTelephone, sp.getInventory().getItem((caseDuTelephone + 1) % 9).copy());
            sp.getInventory().setItem((caseDuTelephone + 1) % 9, ItemStack.EMPTY);
        }), () -> mc.player.getMainHandItem().is(PhoneRegistry.PHONE.get()) && !mc.player.getOffhandItem().isEmpty()
                && attendu(3.0), 6, "wd-02-pad-en-main-gauche");
        ouvrir(mc, "wd-telephone", Lock.SETUP, "wd-03-telephone-bonjour");
        assistantJusquAuFond(mc, "wd-assistant", FOND_ASSISTANT, false);
        assistantVersLeCode(mc, "wd-assistant", false);
        cliquerCode(mc, "wd-choix", CODE);
        pause(null);
        cliquerCode(mc, "wd-confirmation", CODE);
        toutEstPret(mc, "wd-assistant", FOND_ASSISTANT, null);
        pas("wd-telephone-deverrouille", () -> {}, () -> etat(Lock.UNLOCKED)
                && cible(mc, id("app-settings", "settings")), 10, null);
        pause("wd-04-telephone-deverrouille-pad-vivant");
        clic(mc, "wd-reglages", id("app-settings", "settings"), () -> cible(mc, id("wp-nuit", "wallpaper")), 10, null);
        clic(mc, "wd-fond-nuit", id("wp-nuit", "wallpaper"), () -> fond(web ? "nuit" : "lagon") && attendu(0.3), 10,
                "wd-05-reglages-fond-change");
        echap(mc, "wd-telephone-ferme");
        pas("wd-pad-en-main-droite", () -> serveur(mc, (srv, sp) -> {
            ItemStack pad = sp.getOffhandItem().copy();
            ItemStack phone = sp.getMainHandItem().copy();
            sp.setItemSlot(EquipmentSlot.OFFHAND, phone);
            sp.getInventory().setItem(caseDuTelephone, pad);
        }), () -> !mc.player.getMainHandItem().is(PhoneRegistry.PHONE.get())
                && mc.player.getOffhandItem().is(PhoneRegistry.PHONE.get()), 5, null);
        pas("wd-pad-encore", () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND),
                () -> ecranDeWebDisplays(mc) && attendu(4.0), 15, "wd-06-minepad-encore");
        pas("wd-pad-encore-ferme", () -> mc.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE,
                GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_ESCAPE), GLFW.GLFW_MOD_SHIFT), () -> mc.screen == null, 5, null);
        pas("wd-bilan-pont", () -> {
            if (messagesDuPont == 0) {
                echec("wd-bilan-pont", "aucun message du téléphone reçu : le pont n'a pas répondu");
            }
        }, () -> true, 1, null);
        bilanDuPont();
    }

    private static boolean ecranDeWebDisplays(Minecraft mc) {
        return mc.screen != null && mc.screen.getClass().getName().startsWith("net.montoyo.wd");
    }

    // --- Ouvertures, fermetures, codes -----------------------------------------------------------------------------

    /**
     * Ouvre le téléphone tenu (vrai usage de l'objet) et attend l'écran prêt, au verrou attendu ({@code null} : tout
     * verrou). Repli attendu (page cassée ou sans MCEF) : l'écran de repli, dans les {@value #REPLI_MAX_S} s, sur le
     * même état.
     */
    private static void ouvrir(Minecraft mc, String nom, @Nullable Lock attendu, @Nullable String image) {
        pas(nom, () -> {
            ouvertures++;
            webVu = false;
            ouvertureNs = System.nanoTime();
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        }, () -> {
            Lock l = verrouDeLEcran(mc);
            if (l == null || (attendu != null && l != attendu) || !ecranPret(mc)) {
                return false;
            }
            if (!web) {
                return mc.screen instanceof PhoneFallbackScreen && verifierLeRepli(mc, nom, REPLI_MAX_S, PAGE_CASSEE);
            }
            return mc.screen instanceof PhoneWebScreen;
        }, 20, null);
        pas(nom + "-ecran", () -> journal(nom + " : écran " + mc.screen.getClass().getSimpleName()), () -> attendu(0.8),
                3, image);
    }

    private static void echap(Minecraft mc, String nom) {
        pas(nom, () -> {
            if (mc.screen != null) {
                mc.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_ESCAPE), 0);
            }
        }, () -> mc.screen == null, 5, null);
    }

    /** Fermé par le serveur pour cette raison : plus d'écran, dernier état {@code CLOSE} de cette raison. */
    private static boolean fermeePar(Minecraft mc, CloseReason raison) {
        return mc.screen == null && PhoneClient.last().map(p -> p.kind() == Kind.CLOSE && p.reason() == raison)
                .orElse(false);
    }

    /** Le message de fermeture en barre d'action est celui de la raison. */
    private static void messageDeFermeture(String nom, CloseReason raison, String image) {
        String attendue = FERME + raison.name().toLowerCase(Locale.ROOT);
        pas(nom, () -> {}, () -> {
            String vue = messageEnBarre(Minecraft.getInstance());
            journal(nom + " : barre d'action « " + vue + " »");
            if (!attendue.equals(vue)) {
                echec(nom, "message en barre d'action « " + vue + " », « " + attendue + " » attendu");
            }
            return true;
        }, 2, image);
    }

    /**
     * L'assistant de première configuration d'un téléphone neuf ouvert, jusqu'au choix du fond compris. Page :
     * Bonjour (complet : deux autres langues, puis la fin du tour en français), Commencer, Configuration rapide
     * (complet : Retour essayé), Continuer, la vignette de {@code fond}. Repli : « Fond suivant » jusqu'à {@code fond}
     * (pas d'assistant animé). Rien n'est envoyé au serveur avant le code.
     */
    private static void assistantJusquAuFond(Minecraft mc, String nom, String fond, boolean complet) {
        if (!web) {
            int clics = (PhoneWallpapers.IDS.indexOf(fond) - PhoneWallpapers.IDS.indexOf(PhoneWallpapers.DEFAULT) + 4)
                    % 4;
            for (int i = 1; i <= clics; i++) {
                clic(mc, nom + "-fond-suivant-" + i, "setup-wallpaper", () -> attendu(0.4), 5, null);
            }
            pause(complet ? "01b-repli-fond-" + fond + "-avant-le-code" : null);
            return;
        }
        if (complet) {
            pas(nom + "-bonjour-2", () -> {}, () -> attendu(1.7), 3, "01b-bonjour-langue-2");
            pas(nom + "-bonjour-3", () -> {}, () -> attendu(1.95), 3, "01c-bonjour-langue-3");
            pas(nom + "-bonjour-fin", () -> {}, () -> attendu(11.0), 14, "01d-bonjour-fin-du-tour");
        }
        clic(mc, nom + "-commencer", "wz-start", () -> stable(mc, "wz-quick-next"), 10,
                complet ? "01e-configuration-rapide" : null);
        if (complet) {
            clic(mc, nom + "-retour-bonjour", "wz-quick-back", () -> stable(mc, "wz-start"), 10, "01e2-retour-bonjour");
            clic(mc, nom + "-recommencer", "wz-start", () -> stable(mc, "wz-quick-next"), 10, null);
        }
        clic(mc, nom + "-continuer", "wz-quick-next", () -> stable(mc, "wz-wp-next"), 10,
                complet ? "01f-fond-d-ecran" : null);
        clic(mc, nom + "-fond-" + fond, "wz-wp-" + fond, () -> attendu(0.8), 5,
                complet ? "01g-fond-choisi-" + fond : null);
    }

    /** Du fond au code : Continuer (page ; complet : Retour depuis le code essayé, saisie oubliée), rien au repli. */
    private static void assistantVersLeCode(Minecraft mc, String nom, boolean complet) {
        if (!web) {
            return;
        }
        clic(mc, nom + "-vers-le-code", "wz-wp-next", () -> stable(mc, "key-0"), 10, complet ? "01h-choix-du-code" : null);
        if (complet) {
            clic(mc, nom + "-retour-chiffre", "key-7", () -> attendu(0.3), 5, null);
            clic(mc, nom + "-retour-au-fond", "setup-back", () -> stable(mc, "wz-wp-next"), 10, "01i-retour-au-fond");
            clic(mc, nom + "-vers-le-code-2", "wz-wp-next", () -> stable(mc, "key-0"), 10, null);
        }
    }

    /**
     * Le code posé : le serveur dit UNLOCKED, avec le fond choisi et le joueur pour propriétaire. Page : « Tout est
     * prêt » ({@code image}), puis Commencer vers l'accueil ; repli : l'accueil directement.
     */
    private static void toutEstPret(Minecraft mc, String nom, String fond, @Nullable String image) {
        pas(nom + "-serveur", () -> {}, () -> etat(Lock.UNLOCKED) && fond(fond), 10, null);
        pas(nom + "-proprietaire", () -> {
            String attendu = mc.player.getGameProfile().getName();
            String vu = PhoneClient.last().map(PhoneStatePacket::ownerName).orElse("");
            journal(nom + " : configuré, fond " + fond + ", propriétaire « " + vu + " »");
            if (!attendu.equals(vu)) {
                echec(nom + "-proprietaire", "propriétaire « " + vu + " », « " + attendu + " » attendu");
            }
        }, () -> true, 1, null);
        if (web) {
            pas(nom + "-tout-est-pret", () -> {}, () -> stable(mc, "wz-done-start"), 10, image);
            clic(mc, nom + "-vers-l-accueil", "wz-done-start", () -> stable(mc, "app-settings"), 10, null);
        }
    }

    /** Un faux code de plus (par clics ou au clavier) ; attend la réponse, sauf blocage attendu au cinquième. */
    private static void faux(Minecraft mc, int n, int restants, boolean clics, @Nullable String image) {
        if (clics) {
            cliquerCode(mc, "faux-" + n, FAUX);
        } else {
            pas("faux-" + n + "-clavier", () -> stable(mc, "key-0"), () -> taper(mc, FAUX), () -> true, 10, null);
        }
        pas("faux-" + n + "-reponse", () -> {}, () -> {
            PhoneStatePacket p = PhoneClient.last().orElse(null);
            if (p == null || p.kind() != Kind.UPDATE) {
                return false;
            }
            // Un UPDATE de batterie (pourcentage qui change) peut suivre la réponse dans le même tic et la remplacer
            // dans PhoneClient.last() avec last = NONE : on juge sur ce que la réponse a changé (essais restants,
            // blocage), qui reste vrai dans l'UPDATE suivant.
            return restants > 0
                    ? (p.last() == Result.WRONG_CODE || p.last() == Result.NONE) && p.attemptsLeft() == restants
                            && p.lockoutSeconds() == 0
                    : (p.last() == Result.LOCKED_OUT || p.last() == Result.NONE) && p.lockoutSeconds() > 0
                            && p.lock() == Lock.LOCKED;
        }, 10, null);
        pas("faux-" + n + "-releve", () -> journal("faux code " + n + " : " + resume()), () -> attendu(1.0), 3, image);
    }

    private static void changerLeCode(Minecraft mc) {
        if (web) {
            pas("feuille-du-code", () -> stable(mc, "row-code"), () -> {
                noterMiseEnPage(mc);
                cliquer(mc, "row-code");
            }, () -> cible(mc, "sheet-cancel") && cible(mc, "key-1") && nouvelleMiseEnPage(mc), 10, null);
            cliquerCode(mc, "ancien", CODE);
            pause(null);
            cliquerCode(mc, "nouveau", NOUVEAU);
            pause(null);
            cliquerCode(mc, "confirmation", NOUVEAU);
            pas("modification-du-code", () -> {},
                    () -> PhoneClient.last().map(p -> p.last() == Result.CODE_CHANGED).orElse(false), 10, null);
        } else {
            pas("champs-du-code", () -> stable(mc, "old"), () -> {
                remplir(mc, "old", CODE);
                remplir(mc, "new", NOUVEAU);
                remplir(mc, "confirm", NOUVEAU);
            }, () -> attendu(0.5), 2, "06a-champs-du-code");
            clic(mc, "modification-du-code", "change",
                    () -> PhoneClient.last().map(p -> p.last() == Result.CODE_CHANGED).orElse(false), 10, null);
        }
        pause("06-code-modifie");
    }

    /** Quatre chiffres cliqués un par un, chacun sur une mise en page stable. */
    private static void cliquerCode(Minecraft mc, String nom, String code) {
        for (int i = 0; i < code.length(); i++) {
            String touche = "key-" + code.charAt(i);
            clic(mc, nom + "-chiffre-" + (i + 1), touche, () -> attendu(0.15), 10, null);
        }
        pas(nom + "-fin", () -> {}, () -> attendu(0.5), 2, null);
    }

    /** Un clic sur la commande nommée, une fois sa boîte stable. */
    private static void clic(Minecraft mc, String nom, String cible, BooleanSupplier fini, double delai,
            @Nullable String image) {
        pas(nom, () -> stable(mc, cible), () -> cliquer(mc, cible), fini, delai, image);
    }

    private static String id(String page, String repli) {
        return web ? page : repli;
    }

    // --- Gestes réels ----------------------------------------------------------------------------------------------

    /** Clic au centre de la commande nommée, par les méthodes de l'écran (comme la souris). */
    private static void cliquer(Minecraft mc, String nom) {
        double[] c = centre(mc, nom);
        curseurFilm = c;
        curseurFilmFinNs = System.nanoTime() + 1_200_000_000L;
        Screen s = mc.screen;
        s.mouseMoved(c[0], c[1]);
        s.mouseClicked(c[0], c[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
        s.mouseReleased(c[0], c[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }

    /** Frappe au clavier : touche enfoncée, caractère, touche relâchée (ordre de GLFW). */
    private static void taper(Minecraft mc, String texte) {
        Screen s = mc.screen;
        for (char c : texte.toCharArray()) {
            int key = GLFW.GLFW_KEY_0 + (c - '0');
            int scan = GLFW.glfwGetKeyScancode(key);
            s.keyPressed(key, scan, 0);
            s.charTyped(c, 0);
            s.keyReleased(key, scan, 0);
        }
    }

    /** Un champ de l'écran de repli : clic dedans, puis frappe. */
    private static void remplir(Minecraft mc, String champ, String texte) {
        cliquer(mc, champ);
        taper(mc, texte);
    }

    /**
     * Centre d'une commande, en coordonnées d'interface. Page : boîte CSS du dernier {@code layout} x agrandissement /
     * échelle d'interface, depuis le coin du cadre. Repli : centre du bouton ou du champ.
     */
    private static double[] centre(Minecraft mc, String nom) {
        if (mc.screen instanceof PhoneWebScreen w) {
            int[] b = w.rects().get(nom);
            if (b == null) {
                throw new IllegalStateException("« " + nom + " » absent de la mise en page " + w.rects().keySet());
            }
            double k = w.pageScale() / mc.getWindow().getGuiScale();
            Rect f = w.frameRect();
            return new double[] {f.x() + (b[0] + b[2] / 2.0) * k, f.y() + (b[1] + b[3] / 2.0) * k};
        }
        if (mc.screen instanceof PhoneFallbackScreen r) {
            AbstractWidget b = r.widgets().get(nom);
            if (b == null) {
                throw new IllegalStateException("« " + nom + " » absent de l'écran de repli " + r.widgets().keySet());
            }
            return new double[] {b.getX() + b.getWidth() / 2.0, b.getY() + b.getHeight() / 2.0};
        }
        throw new IllegalStateException("aucun écran du téléphone (écran " + mc.screen + ")");
    }

    /** La commande nommée est là (et active pour le repli). */
    private static boolean cible(Minecraft mc, String nom) {
        if (mc.screen instanceof PhoneWebScreen w) {
            return w.pageReady() && w.rects().containsKey(nom);
        }
        if (mc.screen instanceof PhoneFallbackScreen r) {
            AbstractWidget b = r.widgets().get(nom);
            return b != null && b.active;
        }
        return false;
    }

    /**
     * La commande nommée est là et sa boîte ne bouge plus : même rectangle dans les deux dernières mises en page, ou
     * aucune mise en page nouvelle depuis 0,8 s (la page envoie la sienne 720 ms après la fin des animations et ne
     * renvoie jamais deux fois la même). Repli : le bouton est là et actif.
     */
    private static boolean stable(Minecraft mc, String nom) {
        if (mc.screen instanceof PhoneWebScreen w) {
            if (!w.pageReady() || w.rects() != miseCourante) {
                return false;
            }
            int[] b = miseCourante.get(nom);
            if (b == null) {
                return false;
            }
            int[] avant = misePrecedente == null ? null : misePrecedente.get(nom);
            return Arrays.equals(b, avant) || secondes(changementNs) >= 0.8;
        }
        return cible(mc, nom);
    }

    /** À chaque image : l'écran suivi, ses deux dernières mises en page, et le pont du téléphone sous surveillance. */
    private static void suivre(Minecraft mc) {
        Screen s = mc.screen;
        if (s != ecranSuivi) {
            ecranSuivi = s;
            misePrecedente = null;
            miseCourante = null;
            changementNs = System.nanoTime();
            if (s instanceof PhoneWebScreen w) {
                webVu = true;
                surveillerLePont(w);
            }
        }
        if (s instanceof PhoneWebScreen w && w.rects() != miseCourante) {
            misePrecedente = miseCourante;
            miseCourante = w.rects();
            changementNs = System.nanoTime();
        }
    }

    /** Les messages que la page du téléphone peut envoyer, et leurs clés. */
    private static final Set<String> SORTES = Set.of("ready", "layout", "close", "unlock", "setup", "erase", "lock",
            "changeCode", "wallpaper", "airplane", "insertSim", "removeSim", "requestSim", "antennaApp", "opTariff",
            "opIssue", "opRefuse", "opAnonymous", "opSuspend", "opReactivate", "opReplace", "opDeactivate", "opMain",
            "opPage", "opClose", "callDial", "callAnswer", "callDecline", "callHangup", "callMute", "callSpeaker", "callCamera", "callFaceTime",
            "contactSave", "contactRemove", "phoneApp", "textFocus", "faceId", "shareScan", "shareSend", "msgList", "msgOpen",
            "msgSend", "msgResend", "msgDelete", "msgTyping", "photoList", "photoWant", "photoDelete", "cameraOpen",
            "msgSendPhoto", "photoSave", "echoPage", "echoPost", "echoLike", "echoDelete", "echoThumbs", "echoFull", "shadowHome", "shadowPseudo",
            "shadowJoin", "shadowLeave", "shadowOpen", "shadowSend", "storeCatalogue", "storeBuy", "storeRemove",
            "adsList", "adsPost", "adsDelete", "adsContact", "mapView", "notesList", "noteOpen", "noteSave", "noteDelete",
            "noteDraft", "noteDraftDrop", "townOpen", "townLeave", "townAsk", "townTab", "townTurn", "townAct",
            "townSubmit", "townConfirm", "townCancel");
    private static final Set<String> CLES = Set.of("a", "rects", "code", "old", "new", "id", "on", "wallpaper", "slot",
            "op", "value", "n", "number", "name", "to", "field", "text", "ids", "feed", "before", "photo", "official",
            "post", "posts", "pseudo", "channel", "app", "price", "mine", "title", "ad", "note", "part", "parts", "tab", "delta",
            "k", "reason");

    /**
     * Le pont de l'écran est entouré d'un témoin qui compte chaque message par sorte (jamais son contenu : il peut
     * porter un code) et note tout message étranger à la page du téléphone (celui de la page d'essai porte
     * {@code w}, {@code h}, {@code dpr}, {@code bouton}…).
     */
    private static void surveillerLePont(PhoneWebScreen w) {
        try {
            Field f = WebScreen.class.getDeclaredField("bridge");
            f.setAccessible(true);
            WebBridge vrai = (WebBridge) f.get(w);
            if (vrai instanceof Temoin) {
                return;
            }
            f.set(w, new Temoin(vrai));
        } catch (ReflectiveOperationException | RuntimeException e) {
            echec("pont-surveille", e.toString());
        }
    }

    private record Temoin(WebBridge vrai) implements WebBridge {
        @Override
        public void onMessage(JsonObject message) {
            String a = message.has("a") && message.get("a").isJsonPrimitive() ? message.get("a").getAsString() : "?";
            if ("essai".equals(a)) {
                releve = message; // la réponse à un relevé de l'automate (tâche 16) : gardée, jamais transmise au jeu
                return;
            }
            if (!SORTES.contains(a) || !CLES.containsAll(message.keySet())) {
                messagesEtrangers++;
                LOG.warn("[telephone] message étranger au pont du téléphone : a={} clés={}", a, message.keySet());
            } else {
                messagesDuPont++;
                SORTES_DU_PONT.merge(a, 1, Integer::sum);
            }
            vrai.onMessage(message);
        }

        @Override
        public void onFailure(WebFailure failure) {
            vrai.onFailure(failure);
        }
    }

    private static void bilanDuPont() {
        pas("bilan-du-pont", () -> {
            journal("pont du téléphone : " + messagesDuPont + " message(s) de la page " + SORTES_DU_PONT + ", "
                    + messagesEtrangers + " étranger(s)");
            if (messagesEtrangers > 0) {
                echec("pont", messagesEtrangers + " message(s) étranger(s) arrivé(s) au pont du téléphone");
            }
        }, () -> true, 1, null);
    }

    /** Le verrou de l'état montré par l'écran du téléphone ouvert, ou {@code null}. */
    @Nullable
    private static Lock verrouDeLEcran(Minecraft mc) {
        if (mc.screen instanceof PhoneWebScreen w) {
            return w.state().lock();
        }
        return mc.screen instanceof PhoneFallbackScreen r ? r.state().lock() : null;
    }

    /** La page a envoyé sa première mise en page (web) ; l'écran de repli est prêt dès qu'il est ouvert. */
    private static boolean ecranPret(Minecraft mc) {
        if (mc.screen instanceof PhoneWebScreen w) {
            return w.pageReady() && !w.rects().isEmpty();
        }
        return mc.screen instanceof PhoneFallbackScreen;
    }

    private static void noterMiseEnPage(Minecraft mc) {
        miseEnPageNotee = mc.screen instanceof PhoneWebScreen w ? w.rects() : null;
    }

    /** Une mise en page reçue depuis la note (page) ; toujours vrai pour le repli. */
    private static boolean nouvelleMiseEnPage(Minecraft mc) {
        return !(mc.screen instanceof PhoneWebScreen w) || w.rects() != miseEnPageNotee;
    }

    private static boolean etat(Lock lock) {
        return PhoneClient.last().map(p -> p.lock() == lock).orElse(false);
    }

    private static boolean fond(String id) {
        return PhoneClient.last().map(p -> id.equals(p.wallpaper())).orElse(false);
    }

    private static String resume() {
        return PhoneClient.last().map(p -> p.kind() + " " + p.lock() + " " + p.last() + " essais " + p.attemptsLeft()
                + " blocage " + p.lockoutSeconds() + " s batterie " + p.battery() + " % fond " + p.wallpaper()
                + " avion " + p.airplane() + (p.kind() == Kind.CLOSE ? " raison " + p.reason() : ""))
                .orElse("aucun état");
    }

    private static void taille(Minecraft mc, int l, int h) {
        GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), l, h);
        journal("fenêtre demandée " + l + "x" + h);
    }

    private static void echelle(Minecraft mc, int e) {
        mc.options.guiScale().set(e); // en mémoire seulement
        mc.resizeDisplay();
        journal("échelle d'interface " + e);
    }

    /** La clé du message en barre d'action (texte brut s'il n'est pas traduit), ou une chaîne vide. */
    private static String messageEnBarre(Minecraft mc) {
        try {
            Field f = Gui.class.getDeclaredField("overlayMessageString");
            f.setAccessible(true);
            Component c = (Component) f.get(mc.gui);
            if (c == null) {
                return "";
            }
            return c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * La raison pour laquelle le client n'est plus (ou pas) dans un monde, ou {@code null} : un écran de déconnexion
     * (dont celui de Forge pour des mods différents, qui n'hérite pas de {@link DisconnectedScreen}), ou aucun monde
     * depuis plus de 5 s hors des écrans de connexion et de chargement.
     */
    @Nullable
    private static String horsDuMonde(Minecraft mc) {
        Screen s = mc.screen;
        if (s instanceof DisconnectedScreen d) {
            return "déconnecté : " + raison(d);
        }
        if (s instanceof ModMismatchDisconnectedScreen) {
            return "refusé, mods différents du serveur (" + s.getClass().getSimpleName() + ") : "
                    + s.getTitle().getString();
        }
        boolean attente = s instanceof ConnectScreen || s instanceof ReceivingLevelScreen
                || s instanceof LevelLoadingScreen || s instanceof GenericDirtMessageScreen
                || s instanceof ProgressScreen;
        if (mc.level != null || attente) {
            sansMondeNs = 0;
            return null;
        }
        if (sansMondeNs == 0) {
            sansMondeNs = System.nanoTime();
        }
        return secondes(sansMondeNs) > 5 ? "aucun monde depuis plus de 5 s (écran " + s + ")" : null;
    }

    private static String raison(DisconnectedScreen d) {
        try {
            Field f = DisconnectedScreen.class.getDeclaredField("reason");
            f.setAccessible(true);
            return ((Component) f.get(d)).getString();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return d.getTitle().getString();
        }
    }

    // --- La prise --------------------------------------------------------------------------------------------------

    private interface SurLeServeur {
        void run(MinecraftServer srv, ServerPlayer sp);
    }

    private static void serveur(Minecraft mc, SurLeServeur corps) {
        MinecraftServer srv = mc.getSingleplayerServer();
        if (srv == null) {
            throw new IllegalStateException("geste du serveur intégré demandé sur un serveur dédié");
        }
        java.util.UUID id = mc.player.getUUID();
        srv.execute(() -> {
            ServerPlayer sp = srv.getPlayerList().getPlayer(id);
            if (sp != null) {
                corps.run(srv, sp);
            }
        });
    }

    private static int caseDe(ServerPlayer sp, Item objet) {
        for (int s = 0; s < sp.getInventory().getContainerSize(); s++) {
            if (sp.getInventory().getItem(s).is(objet)) {
                return s;
            }
        }
        return -1;
    }

    /**
     * Deux blocs à l'est du joueur : le bloc d'énergie créative de Crafts &amp; Additions (il pousse son énergie dans
     * ses six voisins à chaque tic), et la prise collée contre lui, tournée vers le joueur.
     */
    private static void poserLaPrise(Minecraft mc) {
        serveur(mc, (srv, sp) -> {
            ServerLevel level = sp.serverLevel();
            BlockPos pied = sp.blockPosition();
            BlockPos socle = pied.east(3);
            BlockPos ici = pied.east(2);
            Block creatif = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("createaddition", "creative_energy"));
            boolean pack = creatif != null && creatif != Blocks.AIR;
            level.setBlockAndUpdate(socle, pack ? creatif.defaultBlockState() : Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(ici, PhoneRegistry.WALL_SOCKET.get().defaultBlockState()
                    .setValue(WallSocketBlock.FACING, Direction.WEST));
            journal("prise posée en " + ici.toShortString() + " contre " + (pack ? "createaddition:creative_energy"
                    : "de la pierre (pack absent : aucune énergie)"));
            // Le joueur regarde la prise (vers l'est), pour la voir sur les images.
            sp.teleportTo(level, pied.getX() + 0.5, pied.getY(), pied.getZ() + 0.5, -90f, 35f);
            prise = ici;
        });
    }

    private static void utiliserLaPrise(Minecraft mc) {
        Vec3 face = Vec3.atCenterOf(prise).add(-0.4, 0, 0);
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(face, Direction.WEST, prise,
                false));
    }

    private static void lireLaPrise(Minecraft mc) {
        serveur(mc, (srv, sp) -> {
            BlockEntity be = sp.serverLevel().getBlockEntity(prise);
            if (be instanceof WallSocketBlockEntity s) {
                int fe = be.getCapability(ForgeCapabilities.ENERGY).map(e -> e.getEnergyStored()).orElse(-1);
                etatPrise = "réserve " + fe + " FE, téléphone " + PhoneItem.stored(s.phone()) + " FE ("
                        + PhoneItem.stored(s.phone()) * 100 / PhoneConfig.capacity() + " %), état "
                        + be.getBlockState().getValue(dev.oneforallsurvival.machine.ElectricMachineBlock.STATE);
            }
        });
    }

    // --- Deux vrais clients (02/12/2026) --------------------------------------------------------------------------------

    /** Rôle de ce client dans le mode {@code duo} : {@code a} lance les gestes, {@code b} répond. */
    private static final String ROLE = System.getProperty("oneforallsurvival.telephoneShots.role", "a").trim();
    /** Le nom de l'autre vrai client (mode {@code duo}). */
    private static final String AUTRE = System.getProperty("oneforallsurvival.telephoneShots.autre", "").trim();
    private static final boolean DUO = ACTIF && TelephoneBilan.deuxClients(MODE);
    private static final boolean DUO_A = "a".equals(ROLE);
    private static final String DUO_MSG_1 = "Salut Maëlle, tu es où ?";
    private static final String DUO_MSG_2 = "Je t'attends au ponton.";
    private static final String DUO_MSG_3 = "J'arrive, à tout de suite !";
    /** Drapeaux de rendez-vous lus au serveur (console RCON), relus au plus toutes les 300 ms. */
    private static volatile Set<String> drapeauxLus = Set.of();
    private static long drapeauxLusNs;
    private static boolean echecPublie;
    /** Barre d'action et son reçus (mode {@code duo}) : relevés par les écouteurs, comptés depuis la dernière remise à zéro. */
    private static final List<String> BARRES_RECUES = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final List<String> SONS_RECUS = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** Les clés des messages de la discussion reçus (jamais leur texte), pour l'avis de retrait (mode duo-echo). */
    private static final List<String> CHAT_RECU = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** Les messages de la discussion tels qu'ils sont affichés (mode duo-mairie). */
    private static final List<String> TEXTES_RECUS = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static volatile boolean teteDuo;
    private static float teteBase;
    private static long teteDebutNs;
    @Nullable private static String saveDuo;
    private static int photosAvantDuo;

    @SubscribeEvent
    public static void onChatDuo(net.minecraftforge.client.event.ClientChatReceivedEvent event) {
        if (DUO && event instanceof net.minecraftforge.client.event.ClientChatReceivedEvent.System s && s.isOverlay()) {
            Component c = event.getMessage();
            String cle = c.getContents() instanceof TranslatableContents t ? t.getKey() : "";
            BARRES_RECUES.add(cle + "|" + c.getString());
            journal("barre d'action reçue : clé " + cle + ", texte « " + c.getString() + " »");
        }
    }

    @SubscribeEvent
    public static void onAvisDuo(net.minecraftforge.client.event.ClientChatReceivedEvent event) {
        if (DUO && event instanceof net.minecraftforge.client.event.ClientChatReceivedEvent.System s && !s.isOverlay()
                && event.getMessage().getContents() instanceof TranslatableContents t) {
            CHAT_RECU.add(t.getKey());
        }
        if (DUO && event instanceof net.minecraftforge.client.event.ClientChatReceivedEvent.System s && !s.isOverlay()) {
            TEXTES_RECUS.add(event.getMessage().getString());
            if ("duo-mairie".equals(MODE) || "duo-bureau".equals(MODE) || "duo-reseaux".equals(MODE)
                    || "duo-appli-mairie".equals(MODE) || "duo-serrures".equals(MODE) || "duo-cambriolage".equals(MODE)
                    || "duo-enquete".equals(MODE)) {
                journal("chat reçu : " + event.getMessage().getString().replace('\n', ' '));
            }
        }
    }

    /** Les bips des moniteurs entendus par ce client (lot M6). */
    private static final List<Long> BIPS = new java.util.concurrent.CopyOnWriteArrayList<>();

    @SubscribeEvent
    public static void onBipDuo(net.minecraftforge.client.event.sound.PlaySoundEvent event) {
        if (DUO && "block.note_block.bit".equals(event.getName())) {
            BIPS.add(System.nanoTime());
        }
    }

    @SubscribeEvent
    public static void onSonDuo(net.minecraftforge.client.event.sound.PlaySoundEvent event) {
        var son = event.getOriginalSound();
        if (DUO && son != null && son.getLocation().getPath().startsWith("block.note_block.chime")) {
            // getPitch() lit le son résolu, absent à ce moment (leçon du 2026-11-12) : le champ de l'instance.
            String releve = son.getLocation() + "|hauteur " + E2eExploration.hauteurDe(son) + "|source " + son.getSource();
            SONS_RECUS.add(releve);
            journal("son joué par le client : " + releve);
        }
    }

    /** Les drapeaux posés au serveur par l'un ou l'autre client ; relus au plus toutes les 300 ms. */
    private static boolean drapeau(String cle) {
        if (System.nanoTime() - drapeauxLusNs > 300_000_000L) {
            drapeauxLusNs = System.nanoTime();
            try {
                drapeauxLus = rconLu("e2etel duo drapeaux").keySet();
            } catch (IllegalStateException e) {
                journal("drapeaux illisibles : " + e.getMessage());
            }
        }
        return drapeauxLus.contains(cle);
    }

    private static void poser(String cle) {
        E2eReseau.rcon("e2etel duo poser " + cle);
        drapeauxLusNs = 0;
    }

    private static String autreRole() {
        return DUO_A ? "b" : "a";
    }

    /** Attend le drapeau de l'autre ; un échec publié par l'autre arrête l'attente (et la compte en échec ici). */
    private static void attendreDrapeau(String nom, String cle, double delai) {
        pas(nom, () -> {}, () -> {
            if (drapeau(cle)) {
                return true;
            }
            if (drapeau(autreRole() + "_echec")) {
                echec(nom, "l'autre client a échoué avant de poser « " + cle + " »");
                return true;
            }
            return false;
        }, delai, null);
    }

    @Nullable
    private static net.minecraft.world.entity.player.Player lAutre(Minecraft mc) {
        if (mc.level == null) {
            return null;
        }
        for (net.minecraft.world.entity.player.Player p : mc.level.players()) {
            if (p != mc.player && AUTRE.equals(p.getGameProfile().getName())) {
                return p;
            }
        }
        return null;
    }

    /** Tourne le joueur vers l'autre (lacet seulement, regard à l'horizontale un peu baissé). */
    private static void regarderLAutre(Minecraft mc) {
        var o = lAutre(mc);
        if (o == null) {
            return;
        }
        double dx = o.getX() - mc.player.getX();
        double dz = o.getZ() - mc.player.getZ();
        float lacet = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        mc.player.setYRot(lacet);
        mc.player.setYHeadRot(lacet);
        mc.player.setXRot(5f);
    }

    /** Chaque image du client b pendant le FaceTime : sa vraie tête tourne (lacet ±40°, tangage ±12°), envoyée au serveur. */
    private static void animerDuo(Minecraft mc) {
        if (!teteDuo || mc.player == null) {
            return;
        }
        double t = (System.nanoTime() - teteDebutNs) / 1e9;
        float lacet = teteBase + (float) (40.0 * Math.sin(2 * Math.PI * t / 4.0));
        mc.player.setYRot(lacet);
        mc.player.setYHeadRot(lacet);
        mc.player.setXRot((float) (12.0 * Math.sin(2 * Math.PI * t / 3.0)));
    }

    /** La skin du personnage dessiné dans le cadre, et celle que ce client donne à l'autre dans le monde. */
    private static String skinsDuo(Minecraft mc) {
        var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(AUTRE);
        String monde = info == null ? "absent de la liste des joueurs" : info.getSkinLocation() + " (modèle " + info.getModelName() + ")";
        String dessinee = "aucun personnage";
        try {
            Field f = dev.oneforallsurvival.phone.client.facetime.FaceTimeRenderer.class.getDeclaredField("actor");
            f.setAccessible(true);
            if (f.get(null) instanceof net.minecraft.client.player.AbstractClientPlayer a) {
                dessinee = a.getSkinTextureLocation() + " (modèle " + a.getModelName() + ")";
            }
        } catch (ReflectiveOperationException e) {
            dessinee = "illisible : " + e;
        }
        var v = dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.view();
        return "nom reçu « " + v.name() + " », propriétés de texture reçues " + v.textures().size() + ", skin dans le monde "
                + monde + ", skin dessinée dans le cadre " + dessinee + ", identiques "
                + (info != null && dessinee.startsWith(info.getSkinLocation().toString()));
    }

    /** Une réponse de la page à {@code objet}, ou {@code null} ; redemandée tant que {@code bon} la refuse. */
    @Nullable
    private static JsonObject pageDit(Minecraft mc, String objet, java.util.function.Predicate<JsonObject> bon) {
        JsonObject r = demander(mc, objet);
        if (r == null) {
            return null;
        }
        boolean ok;
        try {
            ok = bon.test(r);
        } catch (RuntimeException e) {
            // Relevé resté d'un pas précédent (autres clés) : on redemande au lieu de planter.
            ok = false;
        }
        if (!ok) {
            releveDemande = false;
            return null;
        }
        return r;
    }

    private static void ouvrirEtDeverrouiller(Minecraft mc, String pre, String cibleAccueil, @Nullable String image) {
        ouvrir(mc, pre + "-ouverture", Lock.LOCKED, null);
        pas(pre + "-deverrouillage", () -> stable(mc, "key-0"), () -> taper(mc, CODE),
                () -> etat(Lock.UNLOCKED) && cible(mc, cibleAccueil) && attendu(0.9), 15, image);
    }

    private static void entreeMessage(Minecraft mc, String nom, String texte, int sortants, @Nullable String image) {
        clic(mc, nom + "-champ", "mt-input", () -> attendu(0.4), 10, null);
        pas(nom + "-saisie", () -> ecrire(mc, texte), () -> attendu(0.6), 5, null);
        pas(nom + "-entree", () -> {
            releveDemande = false;
            toucheReelle(mc, GLFW.GLFW_KEY_ENTER, (char) 0);
        }, () -> pageDit(mc, "{n:document.querySelectorAll('.bubble.out').length}",
                r -> r.get("n").getAsInt() == sortants) != null && attendu(1.0), 15, image);
    }

    /**
     * Le début commun aux modes à deux clients : opérateur, décor et téléphone chargé, la scène et le réseau (a), sans le
     * pack (une antenne tenue pleine par la console, une carte remise à chacun), puis le téléphone configuré par de vrais
     * clics, sa carte glissée, et le drapeau {@code <rôle>_configure}.
     */
    private static void socleDuo(Minecraft mc, String moi) {
        String r = ROLE;
        pas("duo-op", () -> {
            E2eReseau.rcon("op " + moi);
            journal("duo : rôle " + r + ", moi " + moi + ", l'autre " + AUTRE + ", mode " + MODE + ", page " + web);
        }, () -> attendu(1.5), 10, null);
        decor(mc, 100);
        pas("duo-pret", () -> poser(r + "_pret"), () -> true, 5, null);

        // 1. La scène et le réseau (a), sans le pack : une antenne tenue pleine par la console.
        if (DUO_A) {
            attendreDrapeau("duo-attente-b", "b_pret", 300);
            pas("duo-scene", () -> {
                BlockPos o = mc.player.blockPosition();
                origine = new BlockPos(o.getX(), 150, o.getZ());
                BlockPos p = origine;
                BlockPos ant = antenneDuo();
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("fill " + (p.getX() - 6) + " 149 " + (p.getZ() - 6) + " " + (p.getX() + 8) + " 149 "
                                + (p.getZ() + 6) + " minecraft:smooth_stone"),
                        E2eReseau.rcon("weather clear"),
                        E2eReseau.rcon("tp " + moi + " " + (p.getX() + 0.5) + " 150 " + (p.getZ() + 0.5) + " -90 5"),
                        E2eReseau.rcon("tp " + AUTRE + " " + (p.getX() + 3.5) + " 150 " + (p.getZ() + 0.5) + " 90 5"),
                        E2eReseau.rcon("e2etel fonder " + moi + " " + xyz(ant) + " " + MAIRIE),
                        E2eReseau.rcon("e2etel duo alimenter " + xyz(ant)),
                        E2eReseau.rcon("e2etel remettre " + MAIRIE + " " + moi),
                        E2eReseau.rcon("e2etel remettre " + MAIRIE + " " + AUTRE));
                journal("scène : " + noteServeur);
            }, () -> attendu(2.0) && "1".equals(rconLu("e2etel operateur " + MAIRIE).get("enService")), 30, null);
            pas("duo-reseau", () -> poser("a_reseau"), () -> true, 5, null);
        } else {
            attendreDrapeau("duo-attente-reseau", "a_reseau", 300);
        }
        configurer(mc, "duo-tel", 0, MAIRIE);
        pas("duo-configure", () -> poser(r + "_configure"), () -> true, 5, null);
    }

    // --- Les modes à deux clients du lot T5 (tâche 9) -------------------------------------------------------------------

    /**
     * Modes {@code duo-echo}, {@code duo-ombre}, {@code duo-store} et {@code duo-abonnement} : la plomberie, puis les gestes dans la page de
     * l'appli ({@link #composerEcho}, {@link #composerOmbre}, {@link #composerStore}). Le socle commun, l'attente de
     * l'autre, le protocole relu au serveur, les
     * relevés du mode par la console ({@link E2eEcosystemeServeur}), puis la fin, chacun attendant celle de l'autre.
     */
    private static void composerDuoDuLot(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        socleDuo(mc, moi);
        attendreDrapeau("duo-attente-configure", autreRole() + "_configure", 240);
        releveDuo("duo-protocole", "e2etel protocole", PROTOCOLE_DU_BANC);
        switch (MODE) {
            case "duo-echo" -> {
                releveDuo("duo-echo-releve", "e2etel duo echo " + moi, Map.of("publications", "0", "jaime", "0",
                        "mentions", "0", "suspendu", "false", "total", "0"));
                releveDuo("duo-echo-retrait-vide", "e2etel duo echo " + moi + " retirer", Map.of("retiree", "false"));
                composerEcho(mc, moi);
            }
            case "duo-ombre" -> {
                releveDuo("duo-ombre-releve", "e2etel duo ombre " + moi, Map.of("pseudo", "false", "canaux", "0",
                        "messages", "0", "banni", "false", "total", "0"));
                releveDuo("duo-ombre-pseudo", "e2etel duo ombre " + moi + " pseudo Corbeau", Map.of("egal", "false"));
                releveDuo("duo-ombre-canal", "e2etel duo ombre " + moi + " canal quai-nord", Map.of("valide", "true",
                        "existe", "false", "membre", "false", "messages", "0"));
                composerOmbre(mc, moi);
            }
            case "duo-abonnement" -> {
                String nomB = DUO_A ? AUTRE : moi;
                // Aucune facture, rien en caisse ni au trésor, la carte de b active (portees : a remet une SIM sans nom ensuite).
                releveDuo("duo-abonnement-releve", "e2etel duo abonnement " + nomB, attendus("factures", "0", "deB", "[]",
                        "payees", "0", "dues", "0", "tarif", "0", "taxe", "0", "taxeDemain", "-1", "caisse", "0", "tresor",
                        "0", "pieces", "0", "cartes", "[ACTIVE]"));
                composerAbonnement(mc, moi, nomB);
            }
            default -> {
                // a publie Notes à 50 cuivres et reçoit 100 cuivres ; b le lit au serveur, sans pièces.
                if (DUO_A) {
                    releveDuo("duo-store-publier", "e2etel duo store notes 50", Map.of("issue", "PUBLISHED"));
                    releveDuo("duo-store-donner", "e2etel duo pieces " + moi + " 100", Map.of("pieces", "100"));
                    pas("duo-store-pose", () -> poser("a_store"), () -> true, 5, null);
                } else {
                    attendreDrapeau("duo-attente-store", "a_store", 120);
                }
                releveDuo("duo-store-releve", "e2etel duo applis " + moi, Map.of("installees", "[]", "achetees", "[]",
                        "catalogue", "[notes:50]", "achats", "0", "puits", "0"));
                releveDuo("duo-store-pieces", "e2etel duo pieces " + moi, Map.of("pieces", DUO_A ? "100" : "0"));
                composerStore(mc, moi);
            }
        }
        pas("duo-releves", () -> poser(ROLE + "_releves"), () -> true, 5,
                "d00-" + ROLE + "-" + MODE.substring("duo-".length()) + "-plomberie");
        attendreDrapeau("duo-attente-releves", autreRole() + "_releves", 120);
        bilanDuPont();
        pas("duo-fin", () -> poser(ROLE + "_fin"), () -> true, 5, null);
        attendreDrapeau("duo-attente-fin-autre", autreRole() + "_fin", 120);
    }

    // --- Les soins à deux vrais clients (lot M1, tâche 8) ----------------------------------------------------------------

    private static final ResourceLocation SERINGUE = new ResourceLocation("oneforallsurvival", "test_medical");
    private static final ResourceLocation BANDAGE_FORTUNE = new ResourceLocation("oneforallsurvival", "makeshift_bandage");
    @Nullable private static String partieSoignee;
    private static float partieAvant = -1f;
    private static Map<String, String> departSoins = Map.of();

    /** L'objet pris dans la barre (vraie case choisie) ; faux s'il n'y est pas. */
    private static boolean tenirDuo(Minecraft mc, ResourceLocation id) {
        Item objet = ForgeRegistries.ITEMS.getValue(id);
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).is(objet)) {
                mc.player.getInventory().selected = i;
                return true;
            }
        }
        return false;
    }

    private static int compteDuo(Minecraft mc, ResourceLocation id) {
        return mc.player.getInventory().countItem(ForgeRegistries.ITEMS.getValue(id));
    }

    /** Le vrai clic droit du jeu ({@code Minecraft.startUseItem}). */
    private static void clicDroitDuo(Minecraft mc) {
        try {
            java.lang.reflect.Method m = Minecraft.class.getDeclaredMethod("startUseItem");
            m.setAccessible(true);
            m.invoke(mc);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Nullable
    private static dev.oneforallsurvival.medical.client.CareScreen ecranSoin(Minecraft mc) {
        return mc.screen instanceof dev.oneforallsurvival.medical.client.CareScreen e ? e : null;
    }

    /** L'écran de soin ouvert sur l'autre joueur. */
    private static boolean soinSurLAutre(Minecraft mc) {
        var e = ecranSoin(mc);
        var o = lAutre(mc);
        return e != null && o != null && e.opening().patient().equals(o.getUUID());
    }

    /** Un vrai clic au centre de la partie dans la silhouette de l'écran de soin. */
    private static void cliquerPartie(Minecraft mc, ichttt.mods.firstaid.api.enums.EnumPlayerPart partie) {
        var e = ecranSoin(mc);
        if (e == null) {
            throw new IllegalStateException("écran de soin absent : " + mc.screen);
        }
        var b = e.layout().figure().get(partie);
        double f = mc.getWindow().getGuiScale();
        try {
            Field x = mc.mouseHandler.getClass().getDeclaredField("xpos");
            Field y = mc.mouseHandler.getClass().getDeclaredField("ypos");
            x.setAccessible(true);
            y.setAccessible(true);
            x.setDouble(mc.mouseHandler, (b.x() + b.w() / 2.0) * f);
            y.setDouble(mc.mouseHandler, (b.y() + b.h() / 2.0) * f);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
        e.mouseClicked(b.x() + b.w() / 2.0, b.y() + b.h() / 2.0, 0);
    }

    private static float partieClient(Minecraft mc, String partie) {
        return dev.oneforallsurvival.medical.FirstAidBody.part(mc.player,
                ichttt.mods.firstaid.api.enums.EnumPlayerPart.valueOf(partie)).orElseThrow().current();
    }

    private static boolean blesseClient(Minecraft mc) {
        return mc.player.hasEffect(dev.oneforallsurvival.medical.MedicalRegistry.WOUNDED.get());
    }

    private static boolean barreRecue(String cle) {
        return BARRES_RECUES.stream().anyMatch(b -> b.startsWith(cle + "|"));
    }

    /** Viser l'autre accroupi, l'objet en main. */
    private static void viserDuo(Minecraft mc, String nom, ResourceLocation objet) {
        pas(nom, () -> {
            if (!tenirDuo(mc, objet)) {
                echec(nom, "pas de " + objet + " dans la barre");
            }
            regarderLAutre(mc);
            mc.options.keyShift.setDown(true);
        }, () -> attendu(1.0), 5, null);
    }

    /**
     * Mode {@code duo-soins} (lot M1, tâche 8), serveur dédié sans le pack : a (Robin, citoyen) et b (Maëlle, médecin),
     * sans droits. a est mis au plancher par la console ; b, accroupi, fait un vrai clic droit avec une seringue d'essai
     * (soin médical) : son écran montre les parties de a, b soigne la plus basse, a relit sa partie dans son propre
     * modèle ; a tente la seringue sur b : refus et message, rien de consommé ; a pose un bandage de fortune sur le bras
     * de b, b le relit ; a recommence sur l'autre bras et recule pendant le soin : interrompu, rien de consommé. Chaque
     * attente de l'autre passe par un drapeau ({@code e2etel duo}).
     */
    private static void composerDuoSoins(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        pas("ds-pret", () -> {
            journal("duo-soins : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("ds-attente-b", "b_pret", 300);
            pas("ds-scene", () -> {
                BlockPos o = mc.player.blockPosition();
                int x = o.getX();
                int z = o.getZ();
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("deop " + nomA), E2eReseau.rcon("deop " + nomB),
                        E2eReseau.rcon("difficulty peaceful"), E2eReseau.rcon("gamerule naturalRegeneration false"),
                        E2eReseau.rcon("gamerule doMobSpawning false"), E2eReseau.rcon("time set noon"),
                        E2eReseau.rcon("weather clear"),
                        E2eReseau.rcon("fill " + (x - 4) + " 149 " + (z - 4) + " " + (x + 6) + " 149 " + (z + 4) + " minecraft:smooth_stone"),
                        E2eReseau.rcon("fill " + (x - 4) + " 150 " + (z - 4) + " " + (x + 6) + " 153 " + (z + 4) + " minecraft:air"),
                        E2eReseau.rcon("gamemode survival " + nomA), E2eReseau.rcon("gamemode survival " + nomB),
                        E2eReseau.rcon("tp " + nomA + " " + (x + 0.5) + " 150 " + (z + 0.5) + " -90 5"),
                        E2eReseau.rcon("tp " + nomB + " " + (x + 2.5) + " 150 " + (z + 0.5) + " 90 5"),
                        E2eReseau.rcon("role set " + nomA + " citoyen"), E2eReseau.rcon("role set " + nomB + " medecin"),
                        E2eReseau.rcon("clear " + nomA), E2eReseau.rcon("clear " + nomB),
                        E2eReseau.rcon("give " + nomB + " " + SERINGUE + " 4"),
                        E2eReseau.rcon("give " + nomA + " " + SERINGUE + " 2"),
                        E2eReseau.rcon("give " + nomA + " " + BANDAGE_FORTUNE + " 4"),
                        E2eReseau.rcon("e2esoins soigner " + nomB),
                        E2eReseau.rcon("e2esoins poser " + nomB + " LEFT_ARM 1"),
                        E2eReseau.rcon("e2esoins poser " + nomB + " RIGHT_ARM 1"),
                        E2eReseau.rcon("e2esoins plancher " + nomA));
                journal("scène : " + noteServeur);
            }, () -> attendu(2.0) && blesseClient(mc), 15, null);
            pas("ds-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        } else {
            attendreDrapeau("ds-attente-scene", "a_scene", 300);
        }
        releveDuo("duo-protocole", "e2etel protocole", PROTOCOLE_DU_BANC);
        // Le départ : a au plancher (Blessé connu de son client), citoyen ; b médecin ; personne n'a de droits.
        pas("ds-depart", () -> {
            Map<String, String> lu = rconLu("e2esoins parties " + moi);
            journal("départ : " + lu + ", Blessé vu du client " + blesseClient(mc));
            departSoins = lu;
            List<String> ecarts = TelephoneBilan.ecarts(lu, DUO_A
                    ? Map.of("blesse", "true", "effet", "true", "vivant", "true", "role", "citoyen", "op", "false", "somme", "6.80")
                    : Map.of("blesse", "false", "effet", "false", "role", "medecin", "op", "false", "LEFT_ARM", "1.00",
                            "RIGHT_ARM", "1.00"));
            if (!ecarts.isEmpty() || blesseClient(mc) != DUO_A) {
                echec("ds-depart", String.join(" ; ", ecarts) + " ; Blessé vu du client " + blesseClient(mc));
            }
        }, () -> attendu(0.5), 5, DUO_A ? "s00-a-au-plancher" : null);

        // 1. b soigne a avec la seringue d'essai (soin médical), par son écran.
        if (DUO_A) {
            pas("ds-soin-de-a", () -> {}, () -> {
                drapeau("b_soin_x");
                for (String d : drapeauxLus) {
                    if (d.startsWith("b_soin_")) {
                        partieSoignee = d.substring("b_soin_".length());
                        return true;
                    }
                }
                return false;
            }, 180, null);
            pas("ds-a-relit", () -> {}, () -> attendu(1.0), 5, null);
            pas("ds-a-relu", () -> {
                Map<String, String> lu = rconLu("e2esoins parties " + moi);
                float client = partieClient(mc, partieSoignee);
                float serveur = Float.parseFloat(lu.getOrDefault(partieSoignee, "-1"));
                float avantSoin = Float.parseFloat(departSoins.getOrDefault(partieSoignee, "99"));
                journal(String.format(Locale.ROOT, "a relit sa partie %s soignée par b : avant %.2f, client %.2f, serveur %.2f ; %s",
                        partieSoignee, avantSoin, client, serveur, lu));
                if (Math.abs(client - serveur) > 0.01f || !(client > avantSoin)) {
                    echec("ds-a-relu", "avant " + avantSoin + ", client " + client + ", serveur " + serveur);
                }
                poser("a_relu");
            }, () -> true, 5, "s02-a-partie-soignee");
        } else {
            viserDuo(mc, "ds-b-viser", SERINGUE);
            pas("ds-b-clic", () -> clicDroitDuo(mc), () -> soinSurLAutre(mc) && attendu(0.5), 8, "s01-b-ecran-de-a");
            pas("ds-b-choix", () -> {
                var e = ecranSoin(mc);
                dev.oneforallsurvival.medical.PartState bas = null;
                for (var p : e.opening().parts()) {
                    if (!e.state().blocked(p.part()) && (bas == null || p.current() < bas.current())) {
                        bas = p;
                    }
                }
                partieSoignee = bas.part().name();
                partieAvant = bas.current();
                journal("b choisit la partie " + partieSoignee + " de a, à " + partieAvant + " ; masque grisé "
                        + e.opening().blocked() + ", patient " + e.opening().patientName());
                cliquerPartie(mc, bas.part());
            }, () -> ecranSoin(mc) == null && attendu(1.5), 10, null);
            pas("ds-soin-de-a", () -> {
                mc.options.keyShift.setDown(false);
                journal("seringues de b après le soin : " + compteDuo(mc, SERINGUE));
                if (compteDuo(mc, SERINGUE) != 3) {
                    echec("ds-soin-de-a", "seringues de b : " + compteDuo(mc, SERINGUE) + " (3 attendues)");
                }
                poser("b_soin_" + partieSoignee);
            }, () -> true, 5, null);
            attendreDrapeau("ds-attente-relu", "a_relu", 120);
        }

        // 2. a, citoyen, tente la seringue sur b : refus, message, rien de consommé.
        if (DUO_A) {
            viserDuo(mc, "ds-a-viser-seringue", SERINGUE);
            pas("ds-a-clic-seringue", () -> {
                CHAT_RECU.clear();
                clicDroitDuo(mc);
            }, () -> CHAT_RECU.contains(dev.oneforallsurvival.role.RoleGate.DOCTOR_ONLY_KEY) && attendu(1.0), 6, null);
            pas("ds-refus-de-a", () -> {
                long n = CHAT_RECU.stream().filter(dev.oneforallsurvival.role.RoleGate.DOCTOR_ONLY_KEY::equals).count();
                journal("refus : messages « médecin seulement » " + n + ", écran " + mc.screen + ", seringues "
                        + compteDuo(mc, SERINGUE));
                if (n != 1 || ecranSoin(mc) != null || compteDuo(mc, SERINGUE) != 2) {
                    echec("ds-refus-de-a", "messages " + n + ", écran " + mc.screen + ", seringues " + compteDuo(mc, SERINGUE));
                }
                poser("a_refus");
            }, () -> true, 5, "s03-a-refus");
        } else {
            attendreDrapeau("ds-refus-de-a", "a_refus", 120);
        }

        // 3. a pose un bandage de fortune sur le bras gauche de b ; b le relit.
        if (DUO_A) {
            viserDuo(mc, "ds-a-viser-bandage", BANDAGE_FORTUNE);
            pas("ds-a-clic-bandage", () -> clicDroitDuo(mc), () -> soinSurLAutre(mc) && attendu(0.5), 8, "s04-a-ecran-de-b");
            pas("ds-a-choix-bandage", () -> cliquerPartie(mc, ichttt.mods.firstaid.api.enums.EnumPlayerPart.LEFT_ARM),
                    () -> ecranSoin(mc) == null && attendu(1.0), 10, null);
            releveDuo("ds-a-bandage-releve", "e2esoins parties " + nomB, Map.of("LEFT_ARM", "2.00", "RIGHT_ARM", "1.00"));
            releveDuo("ds-a-bandage-compte", "e2esoins compte " + moi + " " + BANDAGE_FORTUNE, Map.of("n", "3"));
            pas("ds-bandage-de-b", () -> poser("a_bandage"), () -> true, 5, null);
            attendreDrapeau("ds-attente-b-relu", "b_relu", 120);
        } else {
            attendreDrapeau("ds-bandage-de-b", "a_bandage", 120);
            pas("ds-b-relit", () -> {}, () -> attendu(1.0), 5, null);
            pas("ds-b-relu", () -> {
                float bras = partieClient(mc, "LEFT_ARM");
                journal("b relit son bras gauche bandé par a : " + bras);
                if (Math.abs(bras - 2f) > 0.01f) {
                    echec("ds-b-relu", "bras gauche " + bras + " (2 attendu)");
                }
                poser("b_relu");
            }, () -> true, 5, "s05-b-bras-bande");
        }

        // 4. a recommence sur le bras droit ; b, le patient, recule pendant le soin : interrompu, rien de consommé. (Le
        // soignant ne peut pas marcher écran ouvert : les touches vont à l'écran ; c'est le patient qui bouge, même règle
        // de 0,5 bloc des deux côtés.)
        if (DUO_A) {
            // L'écran de soin relâche toutes les touches à son ouverture : a se remet accroupi pour viser b.
            viserDuo(mc, "ds-a-viser-bandage-2", BANDAGE_FORTUNE);
            pas("ds-a-clic-bandage-2", () -> {
                BARRES_RECUES.clear();
                clicDroitDuo(mc);
            }, () -> soinSurLAutre(mc) && attendu(0.5), 8, null);
            pas("ds-a-choix-2", () -> cliquerPartie(mc, ichttt.mods.firstaid.api.enums.EnumPlayerPart.RIGHT_ARM),
                    () -> ecranSoin(mc) != null && ecranSoin(mc).state().running(), 5, "s06-a-soin-en-cours");
            // Le soin a commencé : b recule.
            pas("ds-a-attend-interruption", () -> poser("a_soin2"),
                    () -> barreRecue("message.oneforallsurvival.care.interrupted") && attendu(0.6), 8, null);
            pas("ds-interruption", () -> {
                mc.options.keyShift.setDown(false);
                journal("interrompu : écran " + mc.screen + ", barres " + BARRES_RECUES);
                poser("a_interrompu");
            }, () -> attendu(1.0), 5, "s07-a-interrompu");
            releveDuo("ds-a-interruption-releve", "e2esoins parties " + nomB, Map.of("LEFT_ARM", "2.00", "RIGHT_ARM", "1.00"));
            releveDuo("ds-a-interruption-compte", "e2esoins compte " + moi + " " + BANDAGE_FORTUNE, Map.of("n", "3"));
        } else {
            attendreDrapeau("ds-b-attente-soin2", "a_soin2", 120);
            double[] depart = new double[3];
            pas("ds-b-recule", () -> {
                depart[0] = mc.player.getX();
                depart[2] = mc.player.getZ();
                mc.options.keyDown.setDown(true);
            }, () -> attendu(1.0), 5, null);
            pas("ds-b-arret", () -> {
                mc.options.keyDown.setDown(false);
                journal(String.format(Locale.ROOT, "b a reculé de %.2f bloc(s) pendant le soin",
                        Math.hypot(mc.player.getX() - depart[0], mc.player.getZ() - depart[2])));
            }, () -> true, 5, null);
            attendreDrapeau("ds-interruption", "a_interrompu", 120);
        }
        pas("ds-fin", () -> poser(ROLE + "_fin"), () -> true, 5, null);
        attendreDrapeau("ds-attente-fin-autre", autreRole() + "_fin", 120);
    }


    private static final ResourceLocation STETHOSCOPE_ESSAI = new ResourceLocation("oneforallsurvival", "test_stethoscope");

    /** La fiche du stéthoscope affichée, ou nulle. */
    @Nullable
    private static dev.oneforallsurvival.medical.client.DiagnosisScreen fiche(Minecraft mc) {
        return mc.screen instanceof dev.oneforallsurvival.medical.client.DiagnosisScreen e ? e : null;
    }

    /** La souris du jeu (pas celle du système) posée au milieu d'une boîte de l'écran, pour son infobulle. */
    private static void survoler(Minecraft mc, dev.oneforallsurvival.medical.client.CareScreenLayout.Box b) {
        double f = mc.getWindow().getGuiScale();
        try {
            Field x = mc.mouseHandler.getClass().getDeclaredField("xpos");
            Field y = mc.mouseHandler.getClass().getDeclaredField("ypos");
            x.setAccessible(true);
            y.setAccessible(true);
            x.setDouble(mc.mouseHandler, (b.x() + b.w() / 2.0) * f);
            y.setDouble(mc.mouseHandler, (b.y() + b.h() / 2.0) * f);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static boolean signesDesTroisBlessures(Minecraft mc) {
        var e = ecranSoin(mc);
        if (e == null) {
            return false;
        }
        long s = e.opening().signs();
        var bras = ichttt.mods.firstaid.api.enums.EnumPlayerPart.LEFT_ARM;
        var jambe = ichttt.mods.firstaid.api.enums.EnumPlayerPart.LEFT_LEG;
        var infecte = ichttt.mods.firstaid.api.enums.EnumPlayerPart.RIGHT_ARM;
        return dev.oneforallsurvival.medical.WoundSigns.at(s, bras) == dev.oneforallsurvival.medical.WoundSigns.BLEEDING
                && dev.oneforallsurvival.medical.WoundSigns.at(s, jambe)
                        == dev.oneforallsurvival.medical.WoundSigns.FRACTURE
                && dev.oneforallsurvival.medical.WoundSigns.at(s, infecte) == 0;
    }

    /**
     * Mode {@code duo-hopital} (lot M5, tâche 11), serveur dédié avec le pack : a (Robin, citoyen) est le patient, b
     * (Maëlle) le médecin, sans droits. La salle de {@link HopitalScene}, coffret alimenté par son fil. b radiographie a
     * d'un vrai clic, pose le cliché au négatoscope, a le voit allumé ; a s'allonge sur la table (b le voit couché), b
     * propose d'un vrai clic sur la machine d'anesthésie, a accepte à l'écran (écran noir), b opère avec ses
     * instruments, courant coupé en plein geste puis rétabli ; a se réveille ; citoyen, il est refusé sur la
     * centrifugeuse. Chaque attente passe par un drapeau.
     */
    private static void composerDuoHopital(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        pas("dh-pret", () -> {
            journal("duo-hopital : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("dh-attente-b", "b_pret", 300);
            pas("dh-scene", () -> {
                BlockPos ici = mc.player.blockPosition();
                hopitalO = new BlockPos(ici.getX(), 150, ici.getZ());
                BlockPos o = hopitalO;
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("deop " + nomA), E2eReseau.rcon("deop " + nomB),
                        E2eReseau.rcon("difficulty peaceful"), E2eReseau.rcon("gamerule naturalRegeneration false"),
                        E2eReseau.rcon("gamerule doMobSpawning false"), E2eReseau.rcon("time set noon"),
                        E2eReseau.rcon("weather clear"), E2eReseau.rcon("gamerule doDaylightCycle false"),
                        E2eReseau.rcon("setworldspawn " + (o.getX() + 2000) + " 150 " + o.getZ()),
                        E2eReseau.rcon("e2ehopital origine " + o.getX() + " " + o.getY() + " " + o.getZ()),
                        E2eReseau.rcon("e2ehopital scene"),
                        E2eReseau.rcon("gamemode survival " + nomA), E2eReseau.rcon("gamemode survival " + nomB),
                        E2eReseau.rcon("tp " + nomA + " " + (o.getX() + 0.5) + " 150 " + (o.getZ() + 0.5) + " 0 10"),
                        E2eReseau.rcon("tp " + nomB + " " + (o.getX() + 1.5) + " 150 " + (o.getZ() + 0.5) + " 0 10"),
                        E2eReseau.rcon("role set " + nomA + " citoyen"), E2eReseau.rcon("role set " + nomB + " medecin"),
                        E2eReseau.rcon("clear " + nomA), E2eReseau.rcon("clear " + nomB),
                        E2eReseau.rcon("e2esoins soigner " + nomA), E2eReseau.rcon("e2esoins soigner " + nomB));
                journal("scène : " + noteServeur);
            }, () -> attendu(3.0), 20, null);
            pas("dh-fil", () -> journal("fil : " + E2eReseau.rcon("e2ehopital fil")), () -> attendu(0.5), 10, null);
            pas("dh-courant", () -> {}, () -> {
                Map<String, String> e = hopitalEtat();
                return entierDe(e, "energie") >= 1000 && entierDe(e, "salle") >= 5;
            }, 40, null);
            pas("dh-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        } else {
            attendreDrapeau("dh-attente-scene", "a_scene", 300);
        }
        releveDuo("duo-protocole", "e2etel protocole", PROTOCOLE_DU_BANC);
        if (!DUO_A) {
            pas("dh-b-origine", () -> {
                Map<String, String> lu = rconLu("e2ehopital etat");
                journal("salle vue de b : " + lu);
                BlockPos ici = mc.player.blockPosition();
                hopitalO = new BlockPos(ici.getX() - 1, 150, ici.getZ());
            }, () -> attendu(0.5), 5, null);
        }

        if (DUO_A) {
            // a devant le support, face à lui : le patient.
            pas("dh-a-support", () -> hopitalPlacer(moi, HopitalScene.SUPPORT, -1.0, 0f, 10f), () -> attendu(1.5), 10, null);
            pas("dh-a-devant", () -> poser("a_devant"), () -> true, 5, null);
            attendreDrapeau("dh-a-attente-radio", "b_radio", 120);
            pas("dh-a-pose-recue", () -> {
                verifier("dh-a-pose-recue", CHAT_RECU.contains("message.oneforallsurvival.xray.hold_still")
                        && CHAT_RECU.contains("message.oneforallsurvival.xray.done_patient"),
                        "messages reçus par le patient : " + CHAT_RECU);
                poser("a_radio_lue");
            }, () -> attendu(1.0), 5, "dh01-a-radio");
            attendreDrapeau("dh-a-attente-cliche", "b_cliche", 120);
            pas("dh-a-vers-negatoscope", () -> hopitalPlacer(moi, HopitalScene.NEGATOSCOPE, -1.7, 0f, 5f),
                    () -> attendu(1.5), 10, null);
            pas("dh-a-voit-cliche", () -> viserPoint(mc, net.minecraft.world.phys.Vec3.atCenterOf(hopitalO.offset(HopitalScene.NEGATOSCOPE))),
                    () -> attendu(1.5), 10, "dh02-a-negatoscope");
            pas("dh-a-cadre", () -> {
                var cadre = hopitalCadre(mc);
                verifier("dh-a-cadre", cadre != null && cadre.isPowered(), "cadre vu par le citoyen : "
                        + (cadre == null ? "aucun" : "allumé " + cadre.isPowered()));
                CHAT_RECU.clear();
                mc.player.getInventory().selected = 8;
                clicDroitDuo(mc);
            }, () -> attendu(1.0), 10, null);
            pas("dh-a-cadre-refus", () -> {
                verifier("dh-a-cadre-refus", CHAT_RECU.contains("message.oneforallsurvival.hospital.doctor_only")
                        && hopitalCadre(mc) != null, "citoyen à main nue sur le cadre : " + CHAT_RECU);
                poser("a_cliche_vu");
            }, () -> true, 5, null);
            // La table.
            pas("dh-a-blesse", () -> journal("blessure : " + E2eReseau.rcon("e2ehopital blesser " + moi)),
                    () -> attendu(0.5), 5, null);
            pas("dh-a-table", () -> hopitalPlacer(moi, HopitalScene.TABLE, -1.0, 0f, 40f), () -> attendu(1.5), 10, null);
            pas("dh-a-clic-table", () -> {
                mc.player.getInventory().selected = 8;
                viserPoint(mc, net.minecraft.world.phys.Vec3.atBottomCenterOf(hopitalO.offset(HopitalScene.TABLE))
                        .add(0, 0.7, 0));
            }, () -> attendu(0.6), 5, null);
            pas("dh-a-allonge", () -> clicDroitDuo(mc), () -> mc.player.hasEffect(
                    dev.oneforallsurvival.hospital.HospitalRegistry.LYING.get()) && attendu(1.0), 10, null);
            pas("dh-a-couche", () -> {
                verifier("dh-a-couche", mc.player.getPose() == net.minecraft.world.entity.Pose.SLEEPING,
                        "pose de a " + mc.player.getPose());
            }, () -> true, 5, "dh03-a-couche");
            // Témoin : allongé mais éveillé, la touche d'inventaire ouvre bien l'inventaire.
            pas("dh-a-e-eveille", () -> KeyMapping.click(mc.options.keyInventory.getKey()),
                    () -> mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen && attendu(0.8), 10,
                    null);
            pas("dh-a-e-ferme", () -> mc.player.closeContainer(), () -> mc.screen == null && attendu(0.5), 10, null);
            pas("dh-a-couche-dit", () -> poser("a_couche"), () -> true, 5, null);
            attendreDrapeau("dh-a-attente-propose", "b_propose", 120);
            pas("dh-a-consentement", () -> {}, () -> mc.screen instanceof dev.oneforallsurvival.hospital.client.ConsentScreen
                    && attendu(1.0), 15, "dh04-a-consentement");
            pas("dh-a-accepte", () -> {
                if (mc.screen instanceof dev.oneforallsurvival.hospital.client.ConsentScreen ecran) {
                    var bouton = ecran.layout().accept();
                    ecran.mouseClicked(bouton.x() + bouton.w() / 2.0, bouton.y() + bouton.h() / 2.0, 0);
                } else {
                    echec("dh-a-accepte", "pas d'écran de consentement : " + mc.screen);
                }
            }, () -> mc.player.hasEffect(dev.oneforallsurvival.hospital.HospitalRegistry.ANAESTHETISED.get())
                    && attendu(1.5), 10, null);
            pas("dh-a-noir", () -> {
                verifier("dh-a-noir", mc.screen == null, "écran " + mc.screen + ", endormi");
            }, () -> true, 5, "dh05-a-ecran-noir");
            // Endormi : ni inventaire, ni jet, ni échange de mains, ni clic de conteneur forgé par le client.
            pas("dh-a-diamants", () -> {
                E2eReseau.rcon("item replace entity " + moi + " hotbar.0 with minecraft:diamond 3");
                mc.player.getInventory().selected = 0;
            }, () -> mc.player.getInventory().getItem(0).getCount() == 3 && attendu(0.5), 10, null);
            pas("dh-a-touches", () -> {
                KeyMapping.click(mc.options.keyInventory.getKey());
                KeyMapping.click(mc.options.keyDrop.getKey());
                KeyMapping.click(mc.options.keySwapOffhand.getKey());
            }, () -> attendu(1.5), 10, null);
            pas("dh-a-ouvrir", () -> {
                verifier("dh-a-touches", mc.screen == null && mc.player.getInventory().getItem(0).getCount() == 3
                        && mc.player.getOffhandItem().isEmpty(), "écran " + mc.screen + ", case 0 "
                        + mc.player.getInventory().getItem(0) + ", autre main " + mc.player.getOffhandItem());
                mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
            }, () -> attendu(0.5), 10, null);
            pas("dh-a-clic-force", () -> {
                verifier("dh-a-ouvrir", mc.screen == null, "inventaire forcé par le code : " + mc.screen);
                mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, 36, 1,
                        net.minecraft.world.inventory.ClickType.THROW, mc.player);
            }, () -> attendu(1.5), 10, null);
            pas("dh-a-rien-jete", () -> {
                verifier("dh-a-rien-jete", mc.player.getInventory().getItem(0).getCount() == 3,
                        "après le clic envoyé au serveur, case 0 " + mc.player.getInventory().getItem(0));
                E2eReseau.rcon("clear " + moi + " minecraft:diamond");
                mc.player.getInventory().selected = 8;
                poser("a_endormi");
            }, () -> attendu(0.5), 10, null);
            attendreDrapeau("dh-a-attente-opere", "b_opere", 240);
            pas("dh-a-reveil", () -> {}, () -> !mc.player.hasEffect(
                    dev.oneforallsurvival.hospital.HospitalRegistry.ANAESTHETISED.get()) && attendu(1.5), 15, "dh06-a-reveil");
            pas("dh-a-convalescence", () -> {
                Map<String, String> lu = rconLu("e2ehopital blessures " + moi);
                boolean conv = mc.player.hasEffect(dev.oneforallsurvival.medical.MedicalRegistry.CONVALESCENT.get());
                verifier("dh-a-convalescence", "0".equals(lu.get("blessures")) && conv, "blessures " + lu
                        + ", convalescent " + conv);
            }, () -> true, 5, null);
            // Citoyen : refusé sur la centrifugeuse.
            pas("dh-a-centri", () -> hopitalPlacer(moi, HopitalScene.CENTRIFUGEUSE, -1.3, 0f, 25f), () -> attendu(1.5),
                    10, null);
            pas("dh-a-centri-viser", () -> {
                CHAT_RECU.clear();
                mc.player.getInventory().selected = 8;
                viserPoint(mc, net.minecraft.world.phys.Vec3.atCenterOf(hopitalO.offset(HopitalScene.CENTRIFUGEUSE)));
            }, () -> attendu(0.6), 5, null);
            pas("dh-a-centri-clic", () -> clicDroitDuo(mc), () -> attendu(1.5), 10, "dh07-a-refus");
            pas("dh-a-centri-refus", () -> {
                verifier("dh-a-centri-refus", CHAT_RECU.contains("message.oneforallsurvival.hospital.doctor_only")
                        && mc.screen == null, "messages " + CHAT_RECU + ", écran " + mc.screen);
                poser("a_refus");
            }, () -> true, 5, null);
            attendreDrapeau("dh-a-attente-fin-b", "b_fin_vue", 120);
        } else {
            var instruments = HOPITAL_INSTRUMENTS;
            attendreDrapeau("dh-b-attente-a", "a_devant", 120);
            pas("dh-b-machine", () -> {
                E2eReseau.rcon("clear " + moi);
                int i = 1;
                for (ResourceLocation id : instruments) {
                    E2eReseau.rcon("item replace entity " + moi + " hotbar." + i++ + " with " + id);
                }
                hopitalPlacer(moi, HopitalScene.RADIO, -1.3, 0f, 25f);
            }, () -> attendu(1.5), 15, null);
            pas("dh-b-viser-radio", () -> {
                CHAT_RECU.clear();
                mc.player.getInventory().selected = 0;
                viserPoint(mc, net.minecraft.world.phys.Vec3.atCenterOf(hopitalO.offset(HopitalScene.RADIO)));
            }, () -> attendu(0.6), 5, null);
            pas("dh-b-radio", () -> clicDroitDuo(mc), () -> compteDuo(mc, CLICHE_ID) >= 1 && attendu(1.0), 20, "dh01-b-cliche");
            pas("dh-b-radio-lue", () -> {
                verifier("dh-b-radio-lue", CHAT_RECU.contains("message.oneforallsurvival.xray.posing"),
                        "messages " + CHAT_RECU);
                poser("b_radio");
            }, () -> true, 5, null);
            attendreDrapeau("dh-b-attente-radio-lue", "a_radio_lue", 120);
            pas("dh-b-negatoscope", () -> hopitalPlacer(moi, HopitalScene.NEGATOSCOPE, -1.6, 0f, 5f), () -> attendu(1.5),
                    10, null);
            pas("dh-b-viser-negatoscope", () -> {
                tenirDuo(mc, CLICHE_ID);
                viserPoint(mc, net.minecraft.world.phys.Vec3.atCenterOf(hopitalO.offset(HopitalScene.NEGATOSCOPE)));
            }, () -> attendu(0.6), 5, null);
            pas("dh-b-pose", () -> clicDroitDuo(mc), () -> hopitalCadre(mc) != null && hopitalCadre(mc).isPowered()
                    && compteDuo(mc, CLICHE_ID) == 0 && attendu(1.5), 15, "dh02-b-negatoscope");
            pas("dh-b-pose-lue", () -> {
                hopitalPlacer(moi, HopitalScene.NEGATOSCOPE, -2.4, 0f, 5f);
                poser("b_cliche");
            }, () -> attendu(1.0), 5, null);
            attendreDrapeau("dh-b-attente-couche", "a_couche", 180);
            pas("dh-b-vers-table", () -> hopitalPlacer(moi, HopitalScene.ANESTHESIE, -1.5, 0f, 25f), () -> attendu(1.5),
                    10, null);
            pas("dh-b-voit-couche", () -> viserPoint(mc, net.minecraft.world.phys.Vec3.atCenterOf(hopitalO.offset(HopitalScene.TABLE))),
                    () -> lAutre(mc) != null && lAutre(mc).getPose() == net.minecraft.world.entity.Pose.SLEEPING && attendu(1.5),
                    15, "dh03-b-patient-couche");
            pas("dh-b-viser-machine", () -> {
                mc.player.getInventory().selected = 0;
                viserPoint(mc, net.minecraft.world.phys.Vec3.atCenterOf(hopitalO.offset(HopitalScene.ANESTHESIE)));
            }, () -> attendu(0.6), 5, null);
            pas("dh-b-propose", () -> clicDroitDuo(mc), () -> attendu(1.0), 10, null);
            pas("dh-b-propose-poser", () -> poser("b_propose"), () -> true, 5, null);
            attendreDrapeau("dh-b-attente-endormi", "a_endormi", 120);
            pas("dh-b-fiche", () -> {}, () -> mc.screen instanceof dev.oneforallsurvival.hospital.client.OperationScreen
                    && attendu(1.5), 15, "dh04-b-fiche");
            pas("dh-b-fermer", () -> mc.setScreen(null), () -> attendu(0.5), 5, null);
            hopitalEtape(mc, moi, 0, 1, "dh-b-etape1");
            pas("dh-b-couper", () -> journal("coupure : " + E2eReseau.rcon("e2ehopital couper")),
                    () -> hopitalOperation() != null && hopitalOperation().suspended() && attendu(1.0), 20, null);
            pas("dh-b-tenir-suspendu", () -> {
                tenirDuo(mc, instruments.get(1));
                hopitalPlacer(moi, HopitalScene.TABLE, -1.3, 0f, 30f);
            }, () -> attendu(1.2), 10, null);
            pas("dh-b-viser-suspendu", () -> {
                BARRES_RECUES.clear();
                viserPoint(mc, net.minecraft.world.phys.Vec3.atBottomCenterOf(hopitalO.offset(HopitalScene.TABLE)).add(0, 0.7, 0));
            }, () -> attendu(0.6), 5, null);
            pas("dh-b-clic-suspendu", () -> clicDroitDuo(mc), () -> attendu(1.5), 10, "dh05-b-sans-courant");
            pas("dh-b-suspendu-lu", () -> verifier("dh-b-suspendu-lu", barreRecue("message.oneforallsurvival.operation.suspended_step")
                    && hopitalOperation() != null && hopitalOperation().done() == 1,
                    "barres " + BARRES_RECUES + ", opération " + hopitalOperation()), () -> true, 5, null);
            pas("dh-b-retablir", () -> journal("rétablissement : " + E2eReseau.rcon("e2ehopital retablir")),
                    () -> hopitalOperation() != null && !hopitalOperation().suspended() && attendu(1.0), 30, null);
            for (int k = 1; k < instruments.size(); k++) {
                hopitalEtape(mc, moi, k, k + 1 == instruments.size() ? -1 : k + 1, "dh-b-etape" + (k + 1));
            }
            pas("dh-b-fin-operation", () -> {
                verifier("dh-b-fin-operation", CHAT_RECU.contains("message.oneforallsurvival.operation.done"),
                        "messages " + CHAT_RECU + ", opération " + hopitalOperation());
                poser("b_opere");
            }, () -> attendu(1.0), 10, "dh06-b-fin");
            attendreDrapeau("dh-b-attente-refus", "a_refus", 180);
            pas("dh-b-fin-vue", () -> {
                E2eReseau.rcon("gamerule doDaylightCycle true");
                poser("b_fin_vue");
            }, () -> true, 5, null);
        }
        pas("dh-fin", () -> poser(ROLE + "_fin"), () -> true, 5, null);
        attendreDrapeau("dh-attente-fin-autre", autreRole() + "_fin", 120);
    }

    /** Les instruments de l'opération « hémorragie interne », dans l'ordre (les types sont lus côté serveur seulement). */
    private static final List<ResourceLocation> HOPITAL_INSTRUMENTS = List.of(
            new ResourceLocation("hospitals", "surgicalmarker"), new ResourceLocation("hospitals", "scalpel"),
            new ResourceLocation("hospitals", "retractor"), new ResourceLocation("hospitals", "forceps"),
            new ResourceLocation("hospitals", "surgicalscissors"));
    private static final double[] SEJOUR_MESURE = new double[2];
    private static int sejourPilules;

    /** Devant la machine (au nord), le viseur en son milieu. */
    private static void sejourDevant(Minecraft mc, String moi, BlockPos machine) {
        hopitalPlacer(moi, machine, -1.6, 0f, 35f);
    }

    private static void sejourViser(Minecraft mc, BlockPos relatif) {
        viserPoint(mc, net.minecraft.world.phys.Vec3.atCenterOf(hopitalO.offset(relatif)));
    }

    private static dev.oneforallsurvival.hospital.pharmacy.PharmacyMenu sejourMenu(Minecraft mc) {
        return mc.player.containerMenu instanceof dev.oneforallsurvival.hospital.pharmacy.PharmacyMenu m ? m : null;
    }

    private static int sejourSortie(Minecraft mc) {
        var m = sejourMenu(mc);
        return m == null ? 0 : m.getSlot(dev.oneforallsurvival.hospital.pharmacy.PharmacyStations.inputs(m.kind()))
                .getItem().getCount();
    }

    /** Maj + clic (vrai paquet) sur la première case de l'inventaire qui porte cet objet. */
    private static void sejourVerser(Minecraft mc, ResourceLocation id) {
        var m = sejourMenu(mc);
        Item objet = ForgeRegistries.ITEMS.getValue(id);
        for (int i = m.kind().slots(); i < m.slots.size(); i++) {
            if (m.getSlot(i).getItem().is(objet)) {
                mc.gameMode.handleInventoryMouseClick(m.containerId, i, 0,
                        net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
                return;
            }
        }
        echec("ds2-verser", id + " absent de l'inventaire du médecin");
    }

    private static void sejourBouton(Minecraft mc, int x, int y) {
        var ecran = (dev.oneforallsurvival.hospital.client.PharmacyScreen) mc.screen;
        ecran.mouseClicked(ecran.getGuiLeft() + x, ecran.getGuiTop() + y, 0);
        ecran.mouseReleased(ecran.getGuiLeft() + x, ecran.getGuiTop() + y, 0);
    }

    /** Une machine de la chaîne, au médecin, par de vrais clics : ouvrir, garnir, (choisir), lancer, reprendre. */
    private static void sejourMachine(Minecraft mc, String moi, String nom, BlockPos machine, List<ResourceLocation> entrees,
            boolean choisir, int attendu, double delai, String image) {
        pas("ds2-b-vers-" + nom, () -> {
            mc.player.closeContainer();
            mc.player.getInventory().selected = 8;
            sejourDevant(mc, moi, machine);
        }, () -> attendu(1.5), 10, null);
        pas("ds2-b-viser-" + nom, () -> sejourViser(mc, machine), () -> attendu(0.6), 5, null);
        pas("ds2-b-ouvrir-" + nom, () -> clicDroitDuo(mc),
                () -> mc.screen instanceof dev.oneforallsurvival.hospital.client.PharmacyScreen && attendu(0.8), 10, null);
        for (ResourceLocation entree : entrees) {
            pas("ds2-b-verser-" + nom + "-" + entree.getPath(), () -> sejourVerser(mc, entree), () -> attendu(0.4), 5, null);
        }
        if (choisir) {
            pas("ds2-b-choisir-" + nom, () -> sejourBouton(mc, 162, 62), () -> sejourMenu(mc) != null
                    && sejourMenu(mc).choice() >= 0 && attendu(0.5), 10, null);
        }
        pas("ds2-b-lancer-" + nom, () -> sejourBouton(mc, 88, 94), () -> sejourSortie(mc) >= attendu, delai, image);
        pas("ds2-b-reprendre-" + nom, () -> {
            var m = sejourMenu(mc);
            for (int i = dev.oneforallsurvival.hospital.pharmacy.PharmacyStations.inputs(m.kind());
                    i < m.kind().slots(); i++) {
                mc.gameMode.handleInventoryMouseClick(m.containerId, i, 0,
                        net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
            }
        }, () -> sejourSortie(mc) == 0 && attendu(0.6), 10, null);
    }

    private static double sejourLu(String commande, String cle) {
        try {
            return Double.parseDouble(rconLu(commande).getOrDefault(cle, "-1"));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static boolean sejourBonus(Minecraft mc) {
        return mc.player.hasEffect(dev.oneforallsurvival.hospital.HospitalRegistry.MONITORED.get())
                && mc.player.hasEffect(dev.oneforallsurvival.hospital.HospitalRegistry.PERFUSED.get());
    }

    private static boolean sejourCouche(Minecraft mc) {
        return mc.player.hasEffect(dev.oneforallsurvival.hospital.HospitalRegistry.LYING.get());
    }

    /** L'inventaire du patient, hors barre vide : la première case occupée de la barre, ou -1. */
    private static int sejourCase(Minecraft mc) {
        for (int i = 0; i < 9; i++) {
            if (!mc.player.getInventory().getItem(i).isEmpty()) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Mode {@code duo-sejour} (lot M6, tâche 11), serveur dédié avec le pack : a (Robin, citoyen) est le patient, b
     * (Maëlle) le médecin, sans droits. La chambre de {@link SejourScene}, coffret alimenté par son fil. a blessé
     * s'allonge d'un vrai clic (vue depuis l'oreiller) ; b le voit couché et pose la perfusion ; le bip s'entend des deux ;
     * b coupe le courant : bonus perdus, a guérit toujours ; b produit une pilule par la chaîne en vrais clics et la jette
     * à a, qui l'avale au lit ; a convalescent se repose deux fois plus vite ; a tente la chaîne : refusé. Chaque attente
     * passe par un drapeau.
     */
    private static void composerDuoSejour(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        pas("ds2-pret", () -> {
            journal("duo-sejour : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("ds2-attente-b", "b_pret", 300);
            pas("ds2-scene", () -> {
                BlockPos ici = mc.player.blockPosition();
                hopitalO = new BlockPos(ici.getX(), 150, ici.getZ());
                BlockPos o = hopitalO;
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("deop " + nomA), E2eReseau.rcon("deop " + nomB),
                        E2eReseau.rcon("difficulty peaceful"), E2eReseau.rcon("gamerule naturalRegeneration false"),
                        E2eReseau.rcon("gamerule doMobSpawning false"), E2eReseau.rcon("time set noon"),
                        E2eReseau.rcon("weather clear"), E2eReseau.rcon("gamerule doDaylightCycle false"),
                        E2eReseau.rcon("setworldspawn " + (o.getX() + 2000) + " 150 " + o.getZ()),
                        E2eReseau.rcon("e2epharmacie origine " + o.getX() + " " + o.getY() + " " + o.getZ()),
                        E2eReseau.rcon("e2epharmacie scene"),
                        E2eReseau.rcon("gamemode survival " + nomA), E2eReseau.rcon("gamemode survival " + nomB),
                        E2eReseau.rcon("tp " + nomA + " " + (o.getX() + 0.5) + " 150 " + (o.getZ() - 1.5) + " 0 20"),
                        E2eReseau.rcon("tp " + nomB + " " + (o.getX() + 2.5) + " 150 " + (o.getZ() - 1.5) + " 0 20"),
                        E2eReseau.rcon("role set " + nomA + " citoyen"), E2eReseau.rcon("role set " + nomB + " medecin"),
                        E2eReseau.rcon("clear " + nomA), E2eReseau.rcon("clear " + nomB),
                        E2eReseau.rcon("effect clear " + nomA), E2eReseau.rcon("effect clear " + nomB),
                        E2eReseau.rcon("e2esoins soigner " + nomA), E2eReseau.rcon("e2esoins soigner " + nomB));
                journal("scène : " + noteServeur);
            }, () -> attendu(3.0), 20, null);
            pas("ds2-fil", () -> journal("fil : " + E2eReseau.rcon("e2epharmacie fil")), () -> attendu(0.5), 10, null);
            pas("ds2-courant", () -> {}, () -> {
                Map<String, String> e = rconLu("e2epharmacie etat");
                return entierDe(e, "salle") >= 6 && "true".equals(e.get("alim"));
            }, 40, null);
            pas("ds2-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        } else {
            attendreDrapeau("ds2-attente-scene", "a_scene", 300);
        }
        releveDuo("duo-protocole", "e2etel protocole", PROTOCOLE_DU_BANC);
        if (!DUO_A) {
            pas("ds2-b-origine", () -> {
                BlockPos ici = mc.player.blockPosition();
                hopitalO = new BlockPos(ici.getX() - 2, 150, ici.getZ() + 2);
                journal("salle vue de b : " + rconLu("e2epharmacie etat"));
            }, () -> attendu(0.5), 5, null);
        }

        if (DUO_A) {
            pas("ds2-a-blesse", () -> {
                journal("blessure : " + E2eReseau.rcon("e2epharmacie blesser " + moi));
                sejourDevant(mc, moi, SejourScene.LIT);
            }, () -> attendu(1.5), 10, null);
            pas("ds2-a-viser-lit", () -> {
                BARRES_RECUES.clear();
                CHAT_RECU.clear();
                mc.player.getInventory().selected = 8;
                sejourViser(mc, SejourScene.LIT);
            }, () -> attendu(0.6), 5, null);
            pas("ds2-a-allonge", () -> clicDroitDuo(mc), () -> sejourCouche(mc) && attendu(1.5), 10, null);
            pas("ds2-a-oreiller", () -> {
                var camera = mc.gameRenderer.getMainCamera().getPosition();
                verifier("ds2-a-oreiller", camera.z - mc.player.getZ() > 0.6 && camera.z - mc.player.getZ() < 0.95,
                        "caméra à " + (camera.z - mc.player.getZ()) + " du milieu du lit, vers la tête");
                verifier("ds2-a-repos", CHAT_RECU.contains("message.oneforallsurvival.bed.rest"), "messages " + CHAT_RECU);
                mc.player.setXRot(25f);
            }, () -> attendu(1.0), 5, "ds01-a-oreiller");
            pas("ds2-a-couche-dit", () -> {
                BARRES_RECUES.clear();
                BIPS.clear();
                poser("a_couche");
            }, () -> true, 5, null);
            attendreDrapeau("ds2-a-attente-perfusion", "b_perfusion", 120);
            pas("ds2-a-bonus", () -> {}, () -> sejourBonus(mc) && barreRecue("message.oneforallsurvival.bed.boost.both"),
                    15, "ds02-a-bonus");
            pas("ds2-a-bips", () -> BIPS.clear(), () -> attendu(3.5), 10, null);
            pas("ds2-a-bips-comptes", () -> {
                verifier("ds2-a-bips", BIPS.size() >= 2, BIPS.size() + " bips en 3,5 s chez le patient");
                SEJOUR_MESURE[0] = sejourLu("e2epharmacie vie " + moi, "vie");
                poser("a_bonus");
            }, () -> true, 5, null);
            attendreDrapeau("ds2-a-attente-coupe", "b_coupe", 120);
            pas("ds2-a-coupe", () -> {}, () -> !sejourBonus(mc) && barreRecue("message.oneforallsurvival.bed.boost.none")
                    && attendu(1.0), 15, "ds03-a-coupure");
            // Le repos rend un point par partie et par minute : plus d'une minute sans courant.
            pas("ds2-a-silence-debut", () -> {
                BIPS.clear();
                SEJOUR_MESURE[0] = sejourLu("e2epharmacie vie " + moi, "vie");
            }, () -> attendu(65.0), 80, null);
            pas("ds2-a-silence", () -> {
                double apres = sejourLu("e2epharmacie vie " + moi, "vie");
                verifier("ds2-a-silence", BIPS.isEmpty(), BIPS.size() + " bips sans courant");
                verifier("ds2-a-guerit-encore", sejourCouche(mc) && apres > SEJOUR_MESURE[0],
                        "vie " + SEJOUR_MESURE[0] + " puis " + apres + " sans courant");
                poser("a_coupe_vue");
            }, () -> true, 5, null);
            // La pilule : reçue et avalée au lit.
            attendreDrapeau("ds2-a-attente-pilule", "b_donne", 240);
            pas("ds2-a-recue", () -> {}, () -> sejourCase(mc) >= 0 && attendu(1.0), 15, "ds04-a-pilule-recue");
            pas("ds2-a-tenir", () -> {
                int c = sejourCase(mc);
                if (c >= 0) {
                    mc.player.getInventory().selected = c;
                }
                mc.player.setXRot(-20f);
            }, () -> attendu(1.0), 5, null);
            pas("ds2-a-avale", () -> {
                sejourPilules = mc.player.getMainHandItem().getCount();
                journal("pilule en main : " + mc.player.getMainHandItem());
                mc.options.keyUse.setDown(true);
                clicDroitDuo(mc);
            }, () -> sejourPilules > 0 && mc.player.getMainHandItem().isEmpty(), 10, null);
            pas("ds2-a-avale-lue", () -> {
                mc.options.keyUse.setDown(false);
                verifier("ds2-a-avale", mc.player.getMainHandItem().isEmpty() && sejourCouche(mc),
                        "main " + mc.player.getMainHandItem() + ", couché " + sejourCouche(mc));
                journal(E2eReseau.rcon("effect give " + moi + " oneforallsurvival:convalescent 600"));
            }, () -> attendu(1.5), 10, "ds05-a-convalescent");
            pas("ds2-a-conval-debut", () -> {
                SEJOUR_MESURE[0] = sejourLu("e2epharmacie vie " + moi, "conval");
                SEJOUR_MESURE[1] = System.nanoTime();
            }, () -> attendu(10.0), 20, null);
            pas("ds2-a-conval", () -> {
                double fait = SEJOUR_MESURE[0] - sejourLu("e2epharmacie vie " + moi, "conval");
                double secondes = (System.nanoTime() - SEJOUR_MESURE[1]) / 1e9;
                verifier("ds2-a-conval", fait > 30 * secondes && fait < 46 * secondes, "convalescence avancée de " + fait
                        + " tics en " + secondes + " s (40 par seconde attendus)");
            }, () -> true, 5, "ds06-a-convalescence");
            pas("ds2-a-debout-2", () -> mc.options.keyShift.setDown(true), () -> !sejourCouche(mc), 10, null);
            pas("ds2-a-vers-balance", () -> {
                mc.options.keyShift.setDown(false);
                sejourDevant(mc, moi, SejourScene.BALANCE);
            }, () -> attendu(1.5), 10, null);
            pas("ds2-a-viser-balance", () -> {
                CHAT_RECU.clear();
                mc.player.getInventory().selected = 8;
                sejourViser(mc, SejourScene.BALANCE);
            }, () -> attendu(0.6), 5, null);
            pas("ds2-a-clic-balance", () -> clicDroitDuo(mc), () -> attendu(1.5), 10, "ds07-a-refus");
            pas("ds2-a-refus", () -> {
                verifier("ds2-a-refus", CHAT_RECU.contains("message.oneforallsurvival.hospital.doctor_only")
                        && mc.screen == null, "messages " + CHAT_RECU + ", écran " + mc.screen);
                poser("a_refus");
            }, () -> true, 5, null);
        } else {
            attendreDrapeau("ds2-b-attente-couche", "a_couche", 180);
            pas("ds2-b-vers-lit", () -> hopitalPlacer(moi, new BlockPos(3, 0, 3), 0, 90f, 25f), () -> attendu(1.5), 10, null);
            pas("ds2-b-voit-couche", () -> {}, () -> lAutre(mc) != null
                    && lAutre(mc).getPose() == net.minecraft.world.entity.Pose.SLEEPING && attendu(1.0), 15,
                    "ds01-b-patient-couche");
            pas("ds2-b-kit", () -> {
                E2eReseau.rcon("item replace entity " + moi + " hotbar.0 with hospitals:iv_kit");
                mc.player.getInventory().selected = 0;
                hopitalPlacer(moi, SejourScene.PERCHE, -1.6, 0f, 25f);
            }, () -> !mc.player.getInventory().getItem(0).isEmpty() && attendu(1.5), 10, null);
            pas("ds2-b-viser-perche", () -> {
                CHAT_RECU.clear();
                BIPS.clear();
                viserPoint(mc, net.minecraft.world.phys.Vec3.atCenterOf(hopitalO.offset(SejourScene.PERCHE)).add(0, 0.4, 0));
            }, () -> attendu(0.6), 5, null);
            pas("ds2-b-perfuse", () -> clicDroitDuo(mc), () -> mc.player.getInventory().getItem(0).isEmpty()
                    && attendu(1.0), 10, "ds02-b-perfusion-posee");
            pas("ds2-b-perfuse-lu", () -> {
                verifier("ds2-b-perfuse", CHAT_RECU.contains("message.oneforallsurvival.iv.placed"), "messages " + CHAT_RECU);
                poser("b_perfusion");
            }, () -> true, 5, null);
            attendreDrapeau("ds2-b-attente-bonus", "a_bonus", 120);
            pas("ds2-b-regarde", () -> hopitalPlacer(moi, new BlockPos(-1, 0, 1), 0, 0f, 20f), () -> attendu(1.5), 10, null);
            pas("ds2-b-bips", () -> {
                BIPS.clear();
            }, () -> attendu(3.0), 10, "ds03-b-moniteur");
            pas("ds2-b-couper", () -> {
                verifier("ds2-b-bips", !BIPS.isEmpty(), BIPS.size() + " bips chez le médecin");
                journal("coupure : " + E2eReseau.rcon("e2epharmacie couper"));
                poser("b_coupe");
            }, () -> true, 5, null);
            attendreDrapeau("ds2-b-attente-coupe", "a_coupe_vue", 120);
            pas("ds2-b-retablir", () -> {
                journal("rétablissement : " + E2eReseau.rcon("e2epharmacie retablir"));
                E2eReseau.rcon("item replace entity " + moi + " inventory.0 with minecraft:dandelion 2");
                E2eReseau.rcon("item replace entity " + moi + " inventory.1 with minecraft:honey_bottle 1");
                E2eReseau.rcon("item replace entity " + moi + " inventory.2 with oneforallsurvival:salt 1");
            }, () -> "true".equals(rconLu("e2epharmacie etat").get("alim")) && attendu(2.0), 30, null);
            sejourMachine(mc, moi, "balance", SejourScene.BALANCE, List.of(new ResourceLocation("minecraft:dandelion"),
                    new ResourceLocation("minecraft:honey_bottle"), new ResourceLocation("oneforallsurvival:salt")),
                    false, 1, 20, null);
            sejourMachine(mc, moi, "isolateur", SejourScene.ISOLATEUR,
                    List.of(new ResourceLocation("oneforallsurvival:pill_preparation")), false, 1, 40, null);
            sejourMachine(mc, moi, "gelules", SejourScene.GELULES,
                    List.of(new ResourceLocation("oneforallsurvival:active_substance")), true, 8, 35, "ds04-b-gelules");
            pas("ds2-b-fermer", () -> {
                mc.player.closeContainer();
                // À deux blocs, un peu penché vers le bas : la pilule jetée retombe sur le lit (à plat, le jet peut dépasser le lit).
                hopitalPlacer(moi, new BlockPos(-2, 0, 3), 0, -90f, 10f);
            }, () -> mc.screen == null && attendu(1.5), 10, null);
            pas("ds2-b-tenir", () -> {
                for (int i = 0; i < 9; i++) {
                    if (mc.player.getInventory().getItem(i).getCount() == 8) {
                        mc.player.getInventory().selected = i;
                        return;
                    }
                }
                echec("ds2-b-tenir", "les huit pilules ne sont pas dans la barre");
            }, () -> attendu(0.8), 5, null);
            pas("ds2-b-jeter", () -> KeyMapping.click(mc.options.keyDrop.getKey()),
                    () -> mc.player.getMainHandItem().getCount() == 7 && attendu(3.0), 10, "ds05-b-donne");
            pas("ds2-b-donne", () -> {
                journal("jetée : " + E2eReseau.rcon("execute at " + AUTRE
                        + " run data get entity @e[type=item,distance=..8,sort=nearest,limit=1] Pos") + " / patient "
                        + E2eReseau.rcon("data get entity " + AUTRE + " Pos"));
                poser("b_donne");
            }, () -> true, 5, null);
            attendreDrapeau("ds2-b-attente-refus", "a_refus", 240);
        }
        pas("ds2-fin", () -> poser(ROLE + "_fin"), () -> true, 5, null);
        attendreDrapeau("ds2-attente-fin-autre", autreRole() + "_fin", 180);
    }

    private static BlockPos hopitalO;
    private static final ResourceLocation CLICHE_ID = new ResourceLocation("oneforallsurvival", "cliche");

    /** b : tient l'instrument de l'étape {@code rang}, vise la table et clique ; attend la progression (-1 : finie). */
    private static void hopitalEtape(Minecraft mc, String moi, int rang, int attendue, String nom) {
        pas(nom + "-tenir", () -> {
            tenirDuo(mc, HOPITAL_INSTRUMENTS.get(rang));
            hopitalPlacer(moi, HopitalScene.TABLE, -1.3, 0f, 30f);
        }, () -> attendu(1.2), 10, null);
        pas(nom + "-viser", () -> viserPoint(mc, net.minecraft.world.phys.Vec3.atBottomCenterOf(hopitalO.offset(HopitalScene.TABLE))
                .add(0, 0.7, 0)), () -> attendu(0.6), 5, null);
        pas(nom, () -> clicDroitDuo(mc), () -> {
            var op = hopitalOperation();
            return (attendue < 0 ? op == null : op != null && op.done() == attendue) && attendu(0.8);
        }, 15, rang == 0 ? "dh04b-b-instrument" : null);
    }

    private static dev.oneforallsurvival.hospital.surgery.OperationPackets.State hopitalOperation() {
        return dev.oneforallsurvival.hospital.client.OperationClient.state();
    }

    private static dev.oneforallsurvival.hospital.xray.ClicheFrameEntity hopitalCadre(Minecraft mc) {
        return mc.level.getEntitiesOfClass(dev.oneforallsurvival.hospital.xray.ClicheFrameEntity.class,
                new net.minecraft.world.phys.AABB(hopitalO.offset(HopitalScene.NEGATOSCOPE)).inflate(0.2))
                .stream().findFirst().orElse(null);
    }

    /** Place un joueur à {@code recul} blocs au nord du centre du bloc (positif vers le sud), face au sud. */
    private static void hopitalPlacer(String nom, BlockPos relatif, double recul, float lacet, float tangage) {
        BlockPos p = hopitalO.offset(relatif);
        E2eReseau.rcon("tp " + nom + " " + (p.getX() + 0.5) + " " + hopitalO.getY() + " " + (p.getZ() + 0.5 + recul) + " "
                + lacet + " " + tangage);
    }

    private static Map<String, String> hopitalEtat() {
        return rconLu("e2ehopital etat");
    }

    private static int entierDe(Map<String, String> lu, String cle) {
        try {
            return Integer.parseInt(lu.getOrDefault(cle, "-1"));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * Mode {@code duo-blessures} (lot M4, tâche 9), serveur dédié sans le pack : a (Robin, citoyen) a une hémorragie au
     * bras, une jambe cassée et un bras infecté ; b (Maëlle) les lit au stéthoscope en médecin, les voit sur l'écran de
     * soin (jamais l'infection), puis, redevenue citoyenne, ne lit que « saigne » et « boite » ; a se voit sur son propre
     * écran de soin.
     */
    private static void composerDuoBlessures(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        pas("bl-pret", () -> {
            journal("duo-blessures : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("bl-attente-b", "b_pret", 300);
            pas("bl-scene", () -> {
                BlockPos o = mc.player.blockPosition();
                int x = o.getX();
                int z = o.getZ();
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("deop " + nomA), E2eReseau.rcon("deop " + nomB),
                        E2eReseau.rcon("difficulty peaceful"), E2eReseau.rcon("gamerule naturalRegeneration false"),
                        E2eReseau.rcon("gamerule doMobSpawning false"), E2eReseau.rcon("time set noon"),
                        E2eReseau.rcon("weather clear"),
                        E2eReseau.rcon("fill " + (x - 4) + " 149 " + (z - 4) + " " + (x + 6) + " 149 " + (z + 4) + " minecraft:smooth_stone"),
                        E2eReseau.rcon("fill " + (x - 4) + " 150 " + (z - 4) + " " + (x + 6) + " 153 " + (z + 4) + " minecraft:air"),
                        E2eReseau.rcon("gamemode survival " + nomA), E2eReseau.rcon("gamemode survival " + nomB),
                        E2eReseau.rcon("tp " + nomA + " " + (x + 0.5) + " 150 " + (z + 0.5) + " -90 5"),
                        E2eReseau.rcon("tp " + nomB + " " + (x + 2.5) + " 150 " + (z + 0.5) + " 90 5"),
                        E2eReseau.rcon("role set " + nomA + " citoyen"), E2eReseau.rcon("role set " + nomB + " medecin"),
                        E2eReseau.rcon("clear " + nomA), E2eReseau.rcon("clear " + nomB),
                        E2eReseau.rcon("give " + nomB + " " + STETHOSCOPE_ESSAI + " 1"),
                        E2eReseau.rcon("give " + nomB + " " + BANDAGE_FORTUNE + " 2"),
                        E2eReseau.rcon("give " + nomB + " minecraft:spider_eye 1"),
                        E2eReseau.rcon("give " + nomA + " " + BANDAGE_FORTUNE + " 2"),
                        E2eReseau.rcon("e2esoins soigner " + nomA), E2eReseau.rcon("e2esoins soigner " + nomB),
                        E2eReseau.rcon("give " + nomA + " " + PLATRE_MEDICAL + " 1"),
                        E2eReseau.rcon("give " + nomB + " " + PLATRE_MEDICAL + " 1"),
                        E2eReseau.rcon("give " + nomB + " hospitals:clipboard 1"),
                        E2eReseau.rcon("give " + nomA + " hospitals:clipboard 1"),
                        E2eReseau.rcon("e2eblessures blesser " + nomA),
                        E2eReseau.rcon("e2eblessures jet 0.99"),
                        // Loin du point d'apparition : sa protection refuserait le lavabo à qui n'est pas opérateur.
                        E2eReseau.rcon("setworldspawn " + (x + 2000) + " 150 " + z));
                journal("scène : " + noteServeur);
            }, () -> attendu(2.0) && mc.player.hasEffect(dev.oneforallsurvival.medical.MedicalRegistry.BLEEDING.get())
                    && mc.player.hasEffect(dev.oneforallsurvival.medical.MedicalRegistry.FRACTURE.get())
                    && mc.player.hasEffect(dev.oneforallsurvival.medical.MedicalRegistry.INFECTED.get()), 20,
                    "bl00-a-trois-blessures");
            pas("bl-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        } else {
            attendreDrapeau("bl-attente-scene", "a_scene", 300);
        }
        releveDuo("duo-protocole", "e2etel protocole", PROTOCOLE_DU_BANC);
        if (!DUO_A) {
            pas("bl-infobulle", () -> {}, () -> {
                for (int i = 0; i < 36; i++) {
                    var pile = mc.player.getInventory().getItem(i);
                    if (pile.is(Items.SPIDER_EYE)) {
                        String texte = pile.getTooltipLines(mc.player, net.minecraft.world.item.TooltipFlag.Default.NORMAL)
                                .stream().map(Component::getString).collect(java.util.stream.Collectors.joining(" / "));
                        journal("infobulle d'une pilule classée : " + texte);
                        return texte.contains("antibiotique") || texte.contains("antibiotic");
                    }
                }
                return false;
            }, 10, null);
            viserDuo(mc, "bl-b-viser", STETHOSCOPE_ESSAI);
            pas("bl-b-ecoute", () -> clicDroitDuo(mc), () -> fiche(mc) != null && attendu(1.0), 8,
                    "bl01-b-fiche-medecin");
            pas("bl-b-fiche", () -> {
                var lues = fiche(mc).packet().diagnosis().wounds().stream().map(w -> w.kind() + "@" + w.part()).sorted()
                        .toList();
                journal("fiche lue par la médecin : " + fiche(mc).packet().diagnosis().wounds());
                if (!lues.equals(List.of("BLEED_SEVERE@LEFT_ARM", "FRACTURE@LEFT_LEG", "INFECTION@RIGHT_ARM"))) {
                    echec("bl-b-fiche", "blessures lues : " + lues);
                }
                survoler(mc, fiche(mc).layout().rows().get(ichttt.mods.firstaid.api.enums.EnumPlayerPart.RIGHT_ARM).zone());
            }, () -> attendu(1.0), 6, "bl02-b-fiche-survol-infection");
            pas("bl-b-ferme", () -> mc.setScreen(null), () -> attendu(0.5), 5, null);
            viserDuo(mc, "bl-b-viser-bandage", BANDAGE_FORTUNE);
            pas("bl-b-clic-bandage", () -> clicDroitDuo(mc), () -> soinSurLAutre(mc) && attendu(1.0), 8,
                    "bl03-b-soin-de-a");
            pas("bl-b-signes", () -> {
                if (!signesDesTroisBlessures(mc)) {
                    echec("bl-b-signes", "signes " + Long.toHexString(ecranSoin(mc).opening().signs()));
                }
                survoler(mc, ecranSoin(mc).layout().figure().get(ichttt.mods.firstaid.api.enums.EnumPlayerPart.LEFT_ARM));
            }, () -> attendu(1.0), 6, "bl04-b-soin-survol-bras");
            pas("bl-b-lu", () -> {
                mc.setScreen(null);
                mc.options.keyShift.setDown(false);
                poser("b_lu");
            }, () -> true, 5, null);
            soinsDuMedecin(mc, nomA, nomB);
            attendreDrapeau("bl-attente-citoyenne", "a_citoyenne", 400);
            viserDuo(mc, "bl-b-viser-citoyenne", STETHOSCOPE_ESSAI);
            pas("bl-b-ecoute-citoyenne", () -> {
                BARRES_RECUES.clear();
                clicDroitDuo(mc);
            }, () -> barreRecue("message.oneforallsurvival.stethoscope.citizen") && attendu(0.5), 8,
                    "bl06-b-citoyenne");
            pas("bl-b-citoyenne", () -> {
                mc.options.keyShift.setDown(false);
                String barre = BARRES_RECUES.stream()
                        .filter(b -> b.startsWith("message.oneforallsurvival.stethoscope.citizen|")).findFirst().orElse("");
                journal("citoyenne : " + barre + " ; écran " + mc.screen);
                if (fiche(mc) != null || !(barre.contains("Saigne et boite.") || barre.contains("Bleeding and limping."))) {
                    echec("bl-b-citoyenne", barre + " ; écran " + mc.screen);
                }
                poser("b_citoyenne_lue");
            }, () -> true, 5, null);
        } else {
            attendreDrapeau("bl-attente-lu", "b_lu", 180);
            pas("bl-a-bandage", () -> {
                if (!tenirDuo(mc, BANDAGE_FORTUNE)) {
                    echec("bl-a-bandage", "pas de bandage");
                }
                mc.options.keyShift.setDown(false);
                mc.player.setXRot(-80f);
            }, () -> attendu(1.0), 5, null);
            pas("bl-a-clic", () -> clicDroitDuo(mc), () -> ecranSoin(mc) != null && attendu(1.0), 8,
                    "bl05-a-soin-sur-soi");
            pas("bl-a-signes", () -> {
                if (!signesDesTroisBlessures(mc)) {
                    echec("bl-a-signes", "signes " + Long.toHexString(ecranSoin(mc).opening().signs()));
                }
                mc.setScreen(null);
            }, () -> true, 5, null);
            soinsDuBlesse(mc, nomA);
            pas("bl-a-role", () -> {
                noteServeur = E2eReseau.rcon("role set " + nomB + " citoyen");
                poser("a_citoyenne");
            }, () -> true, 5, null);
            attendreDrapeau("bl-attente-citoyenne-lue", "b_citoyenne_lue", 180);
        }
        pas("bl-fin", () -> poser(ROLE + "_fin"), () -> true, 5, null);
        attendreDrapeau("bl-attente-fin-autre", autreRole() + "_fin", 120);
    }

    private static final ResourceLocation PLATRE_MEDICAL = new ResourceLocation("oneforallsurvival", "medical_cast");
    private static final ResourceLocation OEIL_ID = new ResourceLocation("minecraft", "spider_eye");
    private static final ResourceLocation LAVABO_ID = new ResourceLocation("hospitals", "scrub_sink");

    /** L'état des blessures de ce joueur, tel que le serveur le tient. */
    private static String blessures(String nom) {
        return E2eReseau.rcon("e2eblessures etat " + nom);
    }

    /** Vrai si la fracture de la jambe gauche porte le drapeau du plâtre. */
    private static boolean plaquee(String etat) {
        var m = java.util.regex.Pattern.compile("FRACTURE@LEFT_LEG:(\\d+)").matcher(etat);
        return m.find() && (Integer.parseInt(m.group(1)) & dev.oneforallsurvival.medical.FractureRules.CAST) != 0;
    }

    private static void verifier(String pas, boolean vrai, String vu) {
        journal(pas + " : " + vu);
        if (!vrai) {
            echec(pas, vu);
        }
    }

    /**
     * Les gestes du blessé (rôle a, citoyen) : il arrête lui-même un saignement léger au bandage de fortune, le plâtre et
     * le dossier lui sont refusés, puis il ramasse l'antibiotique que la médecin lui donne et l'avale.
     */
    private static void soinsDuBlesse(Minecraft mc, String nomA) {
        pas("bl-a-octets", () -> {
            DOSSIERS_RECUS.set(0);
            ecouterLesOctets(mc);
            journal("saignement léger : " + E2eReseau.rcon("e2eblessures leger " + nomA + " RIGHT_LEG"));
        }, () -> attendu(1.5), 5, null);
        pas("bl-a-bandage-leger", () -> {
            tenirDuo(mc, BANDAGE_FORTUNE);
            mc.options.keyShift.setDown(false);
            mc.player.setXRot(-80f);
            clicDroitDuo(mc);
        }, () -> ecranSoin(mc) != null && attendu(1.0), 8, null);
        pas("bl-a-bandage-choix", () -> cliquerPartie(mc, ichttt.mods.firstaid.api.enums.EnumPlayerPart.RIGHT_LEG),
                () -> ecranSoin(mc) == null && attendu(1.5), 30, null);
        pas("bl-a-bandage-sac", () -> {}, () -> attendu(1.5), 5, null);
        pas("bl-a-bandage-lu", () -> {
            String etat = blessures(nomA);
            verifier("bl-a-bandage-lu", !etat.contains("BLEED_LIGHT@RIGHT_LEG") && !etat.contains("INFECTION@RIGHT_LEG")
                    && compteDuo(mc, BANDAGE_FORTUNE) == 1, etat + " ; bandages " + compteDuo(mc, BANDAGE_FORTUNE));
        }, () -> true, 5, null);
        pas("bl-a-platre", () -> {
            viderMessages();
            tenirDuo(mc, PLATRE_MEDICAL);
            mc.player.setXRot(-80f);
            clicDroitDuo(mc);
        }, () -> CHAT_RECU.contains(dev.oneforallsurvival.role.RoleGate.DOCTOR_ONLY_KEY) && attendu(1.0), 6,
                "bl07-a-platre-refus");
        pas("bl-a-platre-lu", () -> {
            String etat = blessures(nomA);
            verifier("bl-a-platre-lu", mc.screen == null && compteDuo(mc, PLATRE_MEDICAL) == 1 && !plaquee(etat),
                    "écran " + mc.screen + ", plâtres " + compteDuo(mc, PLATRE_MEDICAL) + ", " + etat);
        }, () -> true, 5, null);
        pas("bl-a-dossier", () -> {
            tenirDuo(mc, PLANCHETTE_ID);
            viserLAutre(mc);
            mc.options.keyShift.setDown(true);
            clicDroitDuo(mc);
        }, () -> attendu(1.5), 6, null);
        pas("bl-a-dossier-lu", () -> {
            mc.options.keyShift.setDown(false);
            verifier("bl-a-dossier-lu", mc.screen == null && DOSSIERS_RECUS.get() == 0,
                    "écran " + mc.screen + ", paquets de dossier " + DOSSIERS_RECUS.get());
            viderMessages();
            poser("a_refus");
        }, () -> true, 5, null);
        attendreDrapeau("bl-attente-don", "b_donne", 400);
        pas("bl-a-faim", () -> journal(E2eReseau.rcon("e2eaterre faim " + nomA + " 10")),
                () -> compteDuo(mc, OEIL_ID) >= 1 && attendu(1.0), 20, null);
        pas("bl-a-regard", () -> mc.player.setXRot(-80f), () -> attendu(0.5), 5, null);
        pas("bl-a-avale", () -> {
            if (!enMain(mc, OEIL_ID, 4)) {
                echec("bl-a-avale", "pas d'antibiotique dans le sac");
            }
            mc.player.setXRot(-80f);
            mc.options.keyUse.setDown(true);
            clicDroitDuo(mc);
        }, () -> compteDuo(mc, OEIL_ID) == 0 && attendu(1.0), 15, "bl11-a-antibiotique");
        pas("bl-a-avale-lu", () -> {
            mc.options.keyUse.setDown(false);
            verifier("bl-a-avale-lu", CHAT_RECU.contains("message.oneforallsurvival.infection.dose")
                    && !mc.player.hasEffect(net.minecraft.world.effect.MobEffects.POISON) && DOSSIERS_RECUS.get() == 0,
                    "messages " + CHAT_RECU + ", effets " + mc.player.getActiveEffects().stream()
                            .map(e -> e.getDescriptionId()).toList());
            poser("a_avale");
        }, () -> true, 5, null);
        attendreDrapeau("bl-attente-soins-finis", "b_soins_finis", 200);
    }

    /**
     * Les gestes de la médecin (rôle b) : elle plâtre la jambe, voit la consolidation avancer sur sa fiche, lit le
     * dossier, se lave les mains, panse une plaie sans l'infecter puis, mains sales, en infecte une autre, et donne un
     * antibiotique que le blessé avale.
     */
    private static void soinsDuMedecin(Minecraft mc, String nomA, String nomB) {
        var jambe = ichttt.mods.firstaid.api.enums.EnumPlayerPart.LEFT_LEG;
        attendreDrapeau("bl-attente-refus", "a_refus", 200);
        viserDuo(mc, "bl-b-viser-platre", PLATRE_MEDICAL);
        pas("bl-b-platre-ecran", () -> clicDroitDuo(mc), () -> soinSurLAutre(mc) && attendu(1.0), 8,
                "bl08-b-platre-ecran");
        pas("bl-b-platre-choix", () -> cliquerPartie(mc, jambe), () -> ecranSoin(mc) == null && attendu(1.5), 60, null);
        pas("bl-b-platre-sac", () -> mc.options.keyShift.setDown(false), () -> attendu(1.5), 5, null);
        pas("bl-b-platre-lu", () -> {
            String etat = blessures(nomA);
            verifier("bl-b-platre-lu", plaquee(etat) && compteDuo(mc, PLATRE_MEDICAL) == 0,
                    etat + " ; plâtres " + compteDuo(mc, PLATRE_MEDICAL));
        }, () -> true, 5, null);
        int[] reste = new int[2];
        for (int i = 0; i < 2; i++) {
            int tour = i;
            viserDuo(mc, "bl-b-viser-consolidation-" + i, STETHOSCOPE_ESSAI);
            pas("bl-b-consolidation-" + i, () -> clicDroitDuo(mc), () -> fiche(mc) != null && attendu(1.0), 8,
                    i == 0 ? "bl09-b-fiche-platre" : null);
            pas("bl-b-consolidation-lue-" + i, () -> {
                reste[tour] = fiche(mc).packet().diagnosis().wounds().stream()
                        .filter(w -> w.part() == jambe).mapToInt(w -> w.seconds()).max().orElse(-1);
                journal("consolidation, relevé " + tour + " : " + reste[tour] + " s restantes");
                mc.setScreen(null);
                mc.options.keyShift.setDown(false);
            }, () -> attendu(tour == 0 ? 6.0 : 0.5), 10, null);
        }
        pas("bl-b-consolidation", () -> verifier("bl-b-consolidation", reste[1] > 0 && reste[1] < reste[0],
                reste[0] + " s puis " + reste[1] + " s"), () -> true, 5, null);
        viserDuo(mc, "bl-b-viser-dossier", PLANCHETTE_ID);
        pas("bl-b-dossier", () -> clicDroitDuo(mc), () -> ecranDossier(mc) != null && attendu(1.0), 10,
                "bl10-b-dossier");
        pas("bl-b-dossier-lu", () -> {
            String tout = texteDossier(mc);
            verifier("bl-b-dossier-lu", tout.contains("nfect") && tout.contains("lâtre"), tout);
            fermerEcran(mc);
            mc.options.keyShift.setDown(false);
        }, () -> true, 5, null);

        BlockPos[] lavabo = new BlockPos[1];
        pas("bl-b-lavabo-pose", () -> {
            lavabo[0] = mc.player.blockPosition().offset(0, 0, 2);
            journal(E2eReseau.rcon("setblock " + lavabo[0].getX() + " " + lavabo[0].getY() + " " + lavabo[0].getZ() + " "
                    + LAVABO_ID));
        }, () -> bloc(mc, lavabo[0], LAVABO_ID.toString()) && attendu(1.0), 8, null);
        pas("bl-b-laver", () -> {
            mc.options.keyShift.setDown(false);
            viserPoint(mc, Vec3.atCenterOf(lavabo[0]));
            utiliser(mc, mc.player.getInventory().selected, lavabo[0], Direction.UP);
        }, () -> mc.player.hasEffect(dev.oneforallsurvival.medical.MedicalRegistry.CLEAN_HANDS.get()) && attendu(1.0), 8,
                "bl12-b-mains-propres");
        for (String partie : new String[] {"LEFT_FOOT", "RIGHT_FOOT"}) {
            boolean propre = partie.equals("LEFT_FOOT");
            pas("bl-b-plaie-" + partie, () -> {
                if (!propre) {
                    journal(E2eReseau.rcon("e2eblessures salir " + nomB));
                }
                journal(E2eReseau.rcon("e2eblessures jet 0.04"));
                journal(E2eReseau.rcon("e2eblessures leger " + nomA + " " + partie));
            }, () -> mc.player.hasEffect(dev.oneforallsurvival.medical.MedicalRegistry.CLEAN_HANDS.get()) == propre
                    && attendu(1.5), 8, null);
            viserDuo(mc, "bl-b-viser-" + partie, BANDAGE_FORTUNE);
            pas("bl-b-ecran-" + partie, () -> clicDroitDuo(mc), () -> soinSurLAutre(mc) && attendu(1.0), 8, null);
            pas("bl-b-choix-" + partie,
                    () -> cliquerPartie(mc, ichttt.mods.firstaid.api.enums.EnumPlayerPart.valueOf(partie)),
                    () -> ecranSoin(mc) == null && attendu(1.5), 30, null);
            pas("bl-b-lu-" + partie, () -> {
                mc.options.keyShift.setDown(false);
                String etat = blessures(nomA);
                verifier("bl-b-lu-" + partie, !etat.contains("BLEED_LIGHT@" + partie)
                        && etat.contains("INFECTION@" + partie) != propre,
                        (propre ? "mains propres, " : "mains sales, ") + etat);
            }, () -> true, 5, null);
        }
        pas("bl-b-don", () -> {
            journal(E2eReseau.rcon("e2eblessures jet 0.99"));
            tenirDuo(mc, OEIL_ID);
            mc.options.keyShift.setDown(false);
            viserLAutre(mc);
            // Un peu vers le bas : l'objet tombe devant le blessé, pas derrière lui.
            mc.player.setXRot(30f);
        }, () -> attendu(0.5), 5, null);
        pas("bl-b-lance", () -> {
            mc.player.drop(false);
        }, () -> compteDuo(mc, OEIL_ID) == 0 && attendu(0.5), 8, null);
        pas("bl-b-donne", () -> poser("b_donne"), () -> true, 5, null);
        attendreDrapeau("bl-attente-avale", "a_avale", 200);
        viserDuo(mc, "bl-b-viser-dose", STETHOSCOPE_ESSAI);
        pas("bl-b-dose", () -> clicDroitDuo(mc), () -> fiche(mc) != null && attendu(1.0), 8, "bl13-b-fiche-dose");
        pas("bl-b-dose-lue", () -> {
            var plaies = fiche(mc).packet().diagnosis().wounds();
            var infections = plaies.stream()
                    .filter(w -> w.kind() == dev.oneforallsurvival.medical.WoundKind.INFECTION).toList();
            verifier("bl-b-dose-lue", infections.size() == 2 && infections.stream().allMatch(w -> w.doses() == 1),
                    plaies.toString());
            mc.setScreen(null);
            mc.options.keyShift.setDown(false);
            journal(E2eReseau.rcon("e2eblessures jet -1"));
            poser("b_soins_finis");
        }, () -> true, 5, null);
    }

    private static final ResourceLocation DEFIB_ID = new ResourceLocation("oneforallsurvival", "defibrillator");
    private static final ResourceLocation POMME_ID = new ResourceLocation("minecraft", "apple");

    /**
     * Mode {@code duo-aterre} (lot M2, tâche 8), serveur dédié sans le pack : a (Robin, citoyen) et b (Maëlle, médecin),
     * sans droits. Témoin : a mange une pomme debout. Le joueur d'essai de la console frappe a (1 000 points) : a est à
     * terre, couché, et sa pomme est refusée ; le client de b reçoit sa balise (nom, position), b la voit. b, accroupi, fait
     * un vrai clic droit avec un défibrillateur chargé : a est relevé (convalescent, blessé, plus couché), la charge de b
     * passe de 3000 à 2000, et la balise disparaît du client de b (relevage réel). Chaque attente passe par un drapeau.
     */
    private static void composerDuoATerre(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        pas("da-pret", () -> {
            journal("duo-aterre : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("da-attente-b", "b_pret", 300);
            pas("da-scene", () -> {
                BlockPos o = mc.player.blockPosition();
                int x = o.getX();
                int z = o.getZ();
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("deop " + nomA), E2eReseau.rcon("deop " + nomB),
                        E2eReseau.rcon("difficulty peaceful"), E2eReseau.rcon("gamerule naturalRegeneration false"),
                        E2eReseau.rcon("gamerule doMobSpawning false"), E2eReseau.rcon("time set noon"),
                        E2eReseau.rcon("weather clear"), E2eReseau.rcon("e2eaterre ranger"),
                        E2eReseau.rcon("fill " + (x - 4) + " 149 " + (z - 4) + " " + (x + 6) + " 149 " + (z + 4) + " minecraft:smooth_stone"),
                        E2eReseau.rcon("fill " + (x - 4) + " 150 " + (z - 4) + " " + (x + 6) + " 153 " + (z + 4) + " minecraft:air"),
                        E2eReseau.rcon("gamemode survival " + nomA), E2eReseau.rcon("gamemode survival " + nomB),
                        E2eReseau.rcon("tp " + nomA + " " + (x + 0.5) + " 150 " + (z + 0.5) + " -90 5"),
                        E2eReseau.rcon("tp " + nomB + " " + (x + 2.5) + " 150 " + (z + 0.5) + " 90 5"),
                        E2eReseau.rcon("role set " + nomA + " citoyen"), E2eReseau.rcon("role set " + nomB + " medecin"),
                        E2eReseau.rcon("clear " + nomA), E2eReseau.rcon("clear " + nomB),
                        E2eReseau.rcon("give " + nomA + " minecraft:apple 4"),
                        E2eReseau.rcon("give " + nomB + " oneforallsurvival:defibrillator{energy:3000} 1"),
                        E2eReseau.rcon("e2esoins soigner " + nomA), E2eReseau.rcon("e2esoins soigner " + nomB),
                        E2eReseau.rcon("e2eaterre faim " + nomA + " 10"));
                journal("scène : " + noteServeur);
            }, () -> attendu(2.0), 15, null);
            pas("da-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        } else {
            attendreDrapeau("da-attente-scene", "a_scene", 300);
        }
        releveDuo("duo-protocole", "e2etel protocole", PROTOCOLE_DU_BANC);
        pas("da-depart", () -> {
            Map<String, String> lu = rconLu("e2eaterre etat " + moi);
            journal("départ : " + lu);
            List<String> ecarts = TelephoneBilan.ecarts(lu, Map.of("aterre", "false", "vivant", "true", "op", "false",
                    "role", DUO_A ? "citoyen" : "medecin"));
            if (!ecarts.isEmpty()) {
                echec("da-depart", String.join(" ; ", ecarts));
            }
        }, () -> attendu(0.5), 5, null);

        if (DUO_A) {
            // Témoin : debout, la pomme se mange.
            pas("da-a-temoin", () -> {
                tenirDuo(mc, POMME_ID);
                mc.options.keyShift.setDown(false);
                mc.player.setXRot(-40f); // vers le ciel : le clic ne tombe pas sur b
                clicDroitDuo(mc);
            }, () -> attendu(0.6), 5, null);
            pas("da-a-temoin-lu", () -> {
                boolean usage = mc.player.isUsingItem();
                journal("témoin : clic droit sur une pomme debout, usage en cours " + usage);
                // Informatif : l'usage de l'aliment ne se voit pas du client debout dans ce monde (voir le mode un client).
                mc.gameMode.releaseUsingItem(mc.player);
                mc.options.keyUse.setDown(false);
            }, () -> true, 5, null);
            // Le coup.
            pas("da-a-coup", () -> {
                E2eReseau.rcon("e2eaterre figurant " + AGRESSEUR_DUO + " " + (mc.player.getX() + 1.5) + " " + mc.player.getY() + " "
                        + (mc.player.getZ() - 2.0) + " false");
                noteServeur = E2eReseau.rcon("e2eaterre frapper " + moi + " 1000 1");
                journal("coup mortel : " + noteServeur);
            }, () -> mc.player.hasEffect(dev.oneforallsurvival.medical.MedicalRegistry.DOWNED.get()) && attendu(1.0), 10, null);
            pas("da-a-aterre", () -> {
                Map<String, String> lu = rconLu("e2eaterre etat " + moi);
                journal("à terre : " + lu + ", pose " + mc.player.getPose());
                List<String> ecarts = TelephoneBilan.ecarts(lu, Map.of("aterre", "true", "vivant", "true", "effet", "true",
                        "pose", "SWIMMING", "op", "false"));
                if (!ecarts.isEmpty() || mc.player.getPose() != net.minecraft.world.entity.Pose.SWIMMING) {
                    echec("da-a-aterre", String.join(" ; ", ecarts) + " ; pose " + mc.player.getPose());
                }
                E2eReseau.rcon("e2eaterre ranger"); // l'agresseur d'essai part : il barrerait le regard de b
                tenirDuo(mc, POMME_ID);
                mc.player.setXRot(-40f);
                clicDroitDuo(mc);
            }, () -> attendu(0.6), 5, "da00-a-a-terre");
            pas("da-a-pomme-refusee", () -> {
                boolean usage = mc.player.isUsingItem();
                journal("à terre : clic droit sur une pomme, usage en cours " + usage + ", pommes " + compteDuo(mc, POMME_ID));
                if (usage || compteDuo(mc, POMME_ID) != 4) {
                    echec("da-a-pomme", "usage " + usage + ", pommes " + compteDuo(mc, POMME_ID));
                }
                mc.options.keyUse.setDown(false);
                poser("a_aterre");
            }, () -> true, 5, null);
            attendreDrapeau("da-a-attente-releve", "b_releve", 240);
            pas("da-a-releve-lu", () -> {
                boolean aTerre = mc.player.hasEffect(dev.oneforallsurvival.medical.MedicalRegistry.DOWNED.get());
                boolean conv = mc.player.hasEffect(dev.oneforallsurvival.medical.MedicalRegistry.CONVALESCENT.get());
                boolean blesse = blesseClient(mc);
                journal("relevé par b au défibrillateur : à terre " + aTerre + ", convalescent " + conv + ", blessé " + blesse
                        + ", pose " + mc.player.getPose());
                // Le choc rend un cœur de plus que le plancher : au-dessus du seuil, pas de « Blessé » (mesuré : parties 10,20).
                if (aTerre || !conv || mc.player.getBbHeight() < 1.5) {
                    echec("da-a-releve", "à terre " + aTerre + ", convalescent " + conv + ", blessé " + blesse);
                }
                poser("a_releve_lu");
            }, () -> attendu(1.0), 5, "da03-a-releve");
        } else {
            attendreDrapeau("da-b-attente-aterre", "a_aterre", 120);
            pas("da-b-pose-a", () -> {}, () -> lAutre(mc) != null && lAutre(mc).getPose() == net.minecraft.world.entity.Pose.SWIMMING
                    && attendu(1.0), 15, null);
            pas("da-b-balise", () -> {}, () -> dev.oneforallsurvival.medical.client.DownedMarkersClient.markers().stream()
                    .anyMatch(m -> m.name().equals(nomA)), 15, null);
            pas("da-b-balise-lue", () -> {
                var m = dev.oneforallsurvival.medical.client.DownedMarkersClient.markers().stream()
                        .filter(x -> x.name().equals(nomA)).findFirst().orElseThrow();
                journal(String.format(Locale.ROOT, "balise reçue : %s en (%.1f ; %.1f ; %.1f), %d s restantes", m.name(), m.x(),
                        m.y(), m.z(), m.secondsLeft()));
                if (m.secondsLeft() <= 0) {
                    echec("da-b-balise", "temps restant " + m.secondsLeft());
                }
            }, () -> attendu(0.5), 5, "da01-b-balise");
            // a a glissé de deux blocs au coup : b se place à un bloc et demi de lui (à portée du geste).
            pas("da-b-approche", () -> journal("approche : " + E2eReseau.rcon("execute at " + nomA + " run tp " + nomB
                    + " ~1.5 ~ ~")), () -> attendu(1.0), 5, null);
            // a est couché : le regard de b se baisse sur le centre de sa boîte (un regard presque horizontal passerait au-dessus).
            pas("da-b-viser", () -> {
                if (!tenirDuo(mc, DEFIB_ID)) {
                    echec("da-b-viser", "pas de défibrillateur dans la barre");
                }
                var o = lAutre(mc);
                if (o != null) {
                    net.minecraft.world.phys.Vec3 d = o.getBoundingBox().getCenter().subtract(mc.player.getEyePosition());
                    double h = Math.sqrt(d.x * d.x + d.z * d.z);
                    float lacet = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0);
                    mc.player.setYRot(lacet);
                    mc.player.setYHeadRot(lacet);
                    mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, h)));
                }
            }, () -> attendu(1.0), 5, null);
            pas("da-b-choc", () -> {
                BARRES_RECUES.clear();
                journal("b vise : " + mc.hitResult + ", tangage " + mc.player.getXRot());
                clicDroitDuo(mc);
            }, () -> attendu(3.0), 8, "da02-b-choc");
            pas("da-b-relevage", () -> {
                mc.options.keyShift.setDown(false);
                Map<String, String> lu = rconLu("e2eaterre etat " + nomA);
                Map<String, String> charge = rconLu("e2eaterre defib " + moi);
                journal("après le choc : a " + lu + " ; défibrillateur de b " + charge + " ; barres d'action reçues par b "
                        + BARRES_RECUES + " ; écran " + mc.screen);
                List<String> ecarts = new ArrayList<>(TelephoneBilan.ecarts(lu, Map.of("aterre", "false", "vivant", "true",
                        "convalescent", "true")));
                ecarts.addAll(TelephoneBilan.ecarts(charge, Map.of("charge", "2000")));
                if (!ecarts.isEmpty()) {
                    echec("da-b-relevage", String.join(" ; ", ecarts));
                }
            }, () -> true, 5, null);
            pas("da-b-balise-partie", () -> {}, () -> dev.oneforallsurvival.medical.client.DownedMarkersClient.markers().stream()
                    .noneMatch(m -> m.name().equals(nomA)), 15, null);
            pas("da-b-balise-partie-lue", () -> {
                journal("balises du client de b après le relevage : " + dev.oneforallsurvival.medical.client.DownedMarkersClient
                        .markers().size());
                poser("b_releve");
            }, () -> attendu(0.5), 5, "da04-b-sans-balise");
            attendreDrapeau("da-b-attente-fin-a", "a_releve_lu", 120);
        }
        pas("da-fin", () -> {
            if (DUO_A) {
                E2eReseau.rcon("e2eaterre ranger");
            }
            poser(ROLE + "_fin");
        }, () -> true, 5, null);
        attendreDrapeau("da-attente-fin-autre", autreRole() + "_fin", 120);
    }
    /** Ce que les bancs à deux clients attendent du canal : à changer ici à chaque montée de {@code BenchNetwork.PROTOCOL}. */
    private static final Map<String, String> PROTOCOLE_DU_BANC = Map.of("version", "39", "accepte25", "true", "refuses",
            "[10:true;11:true;12:true;13:true;14:true;15:true;16:true;17:true;18:true;19:true;20:true;21:true;22:true;23:true;24:true;25:true;26:true;27:true;28:true;29:true;30:true;31:true;32:true;33:true;34:true;35:true;36:true;37:true;38:true;]");
    private static final String AGRESSEUR_DUO = "Figurant";

    // --- duo-agri (lot A de l'agriculteur) -------------------------------------------------------------------------

    private static final ResourceLocation BLE_ID = new ResourceLocation("minecraft", "wheat");

    private static dev.oneforallsurvival.farm.granary.client.GranaryScreen ecranGrenier(Minecraft mc) {
        return mc.screen instanceof dev.oneforallsurvival.farm.granary.client.GranaryScreen e ? e : null;
    }

    @Nullable
    private static dev.oneforallsurvival.farm.granary.GranaryDataPacket donneesGrenier(Minecraft mc) {
        var e = ecranGrenier(mc);
        return e == null ? null : dev.oneforallsurvival.farm.granary.client.GranaryClientData.of(e.getMenu().pos());
    }

    /** Un clic au point (depuis le coin du panneau) de l'écran du grenier. */
    private static void cliquerGrenier(Minecraft mc, int dx, int dy) {
        var e = ecranGrenier(mc);
        if (e == null) {
            echec("grenier", "écran absent : " + mc.screen);
            return;
        }
        e.mouseClicked(e.getGuiLeft() + dx, e.getGuiTop() + dy, 0);
    }

    /** Maj+clic sur la première case portant du blé, dans le grenier ({@code grenier}) ou dans le sac. */
    private static void majClicBle(Minecraft mc, boolean grenier) {
        var e = ecranGrenier(mc);
        if (e == null) {
            echec("grenier", "écran absent : " + mc.screen);
            return;
        }
        for (var slot : e.getMenu().slots) {
            if ((slot.index < dev.oneforallsurvival.farm.granary.GranaryMenu.PAGE_SLOTS) == grenier
                    && slot.getItem().is(net.minecraft.world.item.Items.WHEAT)) {
                mc.gameMode.handleInventoryMouseClick(e.getMenu().containerId, slot.index, 0,
                        net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
                return;
            }
        }
        journal("aucune case de blé " + (grenier ? "au grenier" : "au sac"));
    }

    private static void ouvrirGrenierDuo(Minecraft mc, String nom, BlockPos[] grenier, String image) {
        pas(nom + "-viser", () -> {
            fermerEcran(mc);
            mc.player.getInventory().selected = 8;
            viserPoint(mc, grenier[0].getCenter().add(0, 0.3, 0));
        }, () -> attendu(1.0), 5, null);
        pas(nom + "-ouvrir", () -> clicDroitDuo(mc), () -> ecranGrenier(mc) != null && attendu(1.5), 10, image);
    }

    private static Map<String, String> etatAgri(BlockPos[] champ, BlockPos[] grenier, String nom) {
        return rconLu("e2eagri etat " + champ[0].getX() + " " + champ[0].getY() + " " + champ[0].getZ() + " "
                + grenier[0].getX() + " " + grenier[0].getZ() + " " + nom);
    }

    /**
     * Mode {@code duo-agri}, serveur dédié : a (Robin, citoyen) et b (Maëlle, agricultrice), sans droits. La faux refuse a
     * et récolte pour b ; a vend son blé à la ville par le grenier, ne peut rien y reprendre tant que b ne l'a pas nommé,
     * puis reprend et repose sans être payé ; le registre, sa copie et l'établi réservé.
     */
    private static void composerDuoAgri(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        BlockPos[] grenier = new BlockPos[1];
        BlockPos[] banc = new BlockPos[1];
        BlockPos[] champ = new BlockPos[1];
        pas("ag-pret", () -> {
            journal("duo-agri : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("ag-attente-b", "b_pret", 400);
            pas("ag-scene", () -> {
                BlockPos o = mc.player.blockPosition();
                int x = o.getX();
                int z = o.getZ();
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("deop " + nomA), E2eReseau.rcon("deop " + nomB),
                        E2eReseau.rcon("difficulty peaceful"), E2eReseau.rcon("gamerule doMobSpawning false"),
                        E2eReseau.rcon("time set noon"), E2eReseau.rcon("weather clear"),
                        E2eReseau.rcon("setworldspawn " + (x + 500) + " 150 " + z),
                        E2eReseau.rcon("fill " + (x - 6) + " 149 " + (z - 6) + " " + (x + 6) + " 149 " + (z + 6) + " minecraft:smooth_stone"),
                        E2eReseau.rcon("fill " + (x - 6) + " 150 " + (z - 6) + " " + (x + 6) + " 153 " + (z + 6) + " minecraft:air"),
                        E2eReseau.rcon("setblock " + (x + 4) + " 150 " + z + " oneforallsurvival:granary"),
                        E2eReseau.rcon("setblock " + (x - 4) + " 150 " + z + " oneforallsurvival:farmer_bench"),
                        E2eReseau.rcon("e2eagri champ " + x + " 150 " + (z + 4)),
                        E2eReseau.rcon("gamemode survival " + nomA), E2eReseau.rcon("gamemode survival " + nomB),
                        E2eReseau.rcon("role set " + nomA + " citoyen"), E2eReseau.rcon("role set " + nomB + " agriculteur"),
                        E2eReseau.rcon("clear " + nomA), E2eReseau.rcon("clear " + nomB),
                        E2eReseau.rcon("give " + nomA + " oneforallsurvival:scythe 1"),
                        E2eReseau.rcon("give " + nomB + " oneforallsurvival:scythe 1"),
                        E2eReseau.rcon("give " + nomB + " minecraft:paper 2"),
                        E2eReseau.rcon("e2eagri tresor 1000"),
                        E2eReseau.rcon("townhall granary price minecraft:wheat 2 100"),
                        E2eReseau.rcon("tp " + nomA + " " + (x + 0.5) + " 150 " + (z + 2.5) + " 0 45"),
                        E2eReseau.rcon("tp " + nomB + " " + (x + 2.5) + " 150 " + (z + 0.5) + " -90 20"));
                journal("scène : " + noteServeur);
            }, () -> attendu(3.0), 20, null);
            pas("ag-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        } else {
            attendreDrapeau("ag-attente-scene", "a_scene", 400);
        }
        releveDuo("duo-protocole", "e2etel protocole", PROTOCOLE_DU_BANC);
        pas("ag-reperer", () -> {
            BlockPos o = mc.player.blockPosition();
            for (BlockPos p : BlockPos.betweenClosed(o.offset(-9, -1, -9), o.offset(9, 1, 9))) {
                String bloc = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(p).getBlock()).getPath();
                if (bloc.equals("granary")) {
                    grenier[0] = p.immutable();
                } else if (bloc.equals("farmer_bench")) {
                    banc[0] = p.immutable();
                }
            }
            if (grenier[0] == null || banc[0] == null) {
                echec("ag-reperer", "grenier " + grenier[0] + ", établi " + banc[0]);
                return;
            }
            champ[0] = new BlockPos(grenier[0].getX() - 4, grenier[0].getY(), grenier[0].getZ() + 4);
        }, () -> attendu(2.0), 8, null);

        // 1. a, citoyen : la faux refusée, le champ intact.
        if (DUO_A) {
            pas("ag-a-faux", () -> {
                viderMessages();
                if (!tenirDuo(mc, new ResourceLocation("oneforallsurvival", "scythe"))) {
                    echec("ag-a-faux", "pas de faux dans la barre");
                }
                viserPoint(mc, Vec3.atCenterOf(champ[0].offset(0, 0, -1)).add(0, -0.3, 0));
            }, () -> attendu(1.5), 5, null);
            pas("ag-a-faux-clic", () -> clicDroitDuo(mc),
                    () -> messageRecu("message.oneforallsurvival.farmer_only") && attendu(1.5), 8, "g01-a-faux-refusee");
            pas("ag-a-champ-intact", () -> {
                Map<String, String> vu = etatAgri(champ, grenier, moi);
                journal("après la faux d'un citoyen : " + vu);
                if (!"9".equals(vu.get("mur"))) {
                    echec("ag-a-champ-intact", vu.toString());
                }
                E2eReseau.rcon("tp " + nomA + " " + (champ[0].getX() - 3.5) + " 150 " + (champ[0].getZ() - 2.5));
                poser("a_refus");
            }, () -> true, 5, null);
            attendreDrapeau("ag-attente-recolte", "b_recolte", 120);
        } else {
            attendreDrapeau("ag-attente-refus", "a_refus", 120);
            // 2. b, agricultrice : la faux récolte et replante.
            pas("ag-b-champ", () -> {
                E2eReseau.rcon("tp " + nomB + " " + (champ[0].getX() + 0.5) + " 150 " + (champ[0].getZ() - 1.8) + " 0 45");
            }, () -> attendu(1.5), 5, null);
            pas("ag-b-viser", () -> {
                tenirDuo(mc, new ResourceLocation("oneforallsurvival", "scythe"));
                viserPoint(mc, Vec3.atCenterOf(champ[0].offset(0, 0, -1)).add(0, -0.3, 0));
            }, () -> attendu(1.0), 5, "g02-b-champ-mur");
            pas("ag-b-faux", () -> clicDroitDuo(mc), () -> attendu(2.0), 8, "g03-b-champ-recolte");
            pas("ag-b-recolte", () -> {
                E2eReseau.rcon("execute at " + moi + " run tp @e[type=item,distance=..8] " + moi);
            }, () -> compteDuo(mc, BLE_ID) >= 9 && attendu(2.0), 15, null);
            pas("ag-b-recolte-lue", () -> {
                Map<String, String> vu = etatAgri(champ, grenier, moi);
                journal("récolte de b : " + vu + ", blé " + compteDuo(mc, BLE_ID));
                if (!"9".equals(vu.get("jeune"))) {
                    echec("ag-b-recolte-lue", vu.toString());
                }
                E2eReseau.rcon("tp " + nomB + " " + (grenier[0].getX() - 1.5) + " 150 " + (grenier[0].getZ() + 1.5));
                E2eReseau.rcon("clear " + nomA);
                E2eReseau.rcon("give " + nomA + " minecraft:wheat 20");
                E2eReseau.rcon("tp " + nomA + " " + (grenier[0].getX() - 1.5) + " 150 " + (grenier[0].getZ() + 0.5));
                poser("b_recolte");
            }, () -> true, 5, null);
        }

        // 3. a vend son blé à la ville par le grenier, puis tente d'en reprendre.
        if (DUO_A) {
            ouvrirGrenierDuo(mc, "ag-a-grenier", grenier, "g04-a-grenier");
            pas("ag-a-depot", () -> majClicBle(mc, false), () -> compteDuo(mc, BLE_ID) == 0 && attendu(2.0), 8,
                    "g05-a-depot-paye");
            pas("ag-a-paye", () -> {
                Map<String, String> vu = etatAgri(champ, grenier, moi);
                journal("après le dépôt de a : " + vu);
                if (!"40".equals(vu.get("pieces")) || !"20".equals(vu.get("grenier"))) {
                    echec("ag-a-paye", vu.toString());
                }
                viderMessages();
                majClicBle(mc, true);
            }, () -> true, 5, null);
            pas("ag-a-retrait-refuse", () -> {}, () -> messageRecu("message.oneforallsurvival.granary.no_withdraw")
                    && compteDuo(mc, BLE_ID) == 0 && attendu(1.0), 8, "g06-a-retrait-refuse");
            pas("ag-a-registre", () -> cliquerGrenier(mc, 74, -6), () -> donneesGrenier(mc) != null && attendu(1.5), 10,
                    "g07-a-registre");
            pas("ag-a-registre-lu", () -> {
                var d = donneesGrenier(mc);
                journal("registre vu par a : " + d.lines() + ", droits de régler " + d.canName() + "/" + d.canPrice());
                if (d.lines().stream().noneMatch(l -> l.name().equals(moi) && l.count() == 20 && !l.withdraw())
                        || d.canName() || d.canPrice() || d.canSetRoles()) {
                    echec("ag-a-registre-lu", d.toString());
                }
                fermerEcran(mc);
                poser("a_depot");
            }, () -> true, 5, null);
            attendreDrapeau("ag-attente-nomme", "b_nomme", 120);
        } else {
            attendreDrapeau("ag-attente-depot", "a_depot", 180);
            // 4. b nomme a à l'onglet des droits, par le champ de saisie et le bouton.
            ouvrirGrenierDuo(mc, "ag-b-grenier", grenier, null);
            pas("ag-b-droits", () -> cliquerGrenier(mc, 124, -6), () -> donneesGrenier(mc) != null && attendu(1.5), 10,
                    "g08-b-droits");
            pas("ag-b-saisir", () -> {
                cliquerGrenier(mc, 60, 203);
                for (char c : nomA.toCharArray()) {
                    mc.screen.charTyped(c, 0);
                }
            }, () -> attendu(1.0), 5, null);
            pas("ag-b-nommer", () -> cliquerGrenier(mc, 164, 203), () -> donneesGrenier(mc).named().stream()
                    .anyMatch(n -> n.name().equals(nomA)) && attendu(1.0), 10, "g09-b-a-nomme");
            pas("ag-b-nomme", () -> {
                fermerEcran(mc);
                poser("b_nomme");
            }, () -> true, 5, null);
        }

        // 5. a, nommé, reprend puis repose : rien de payé.
        if (DUO_A) {
            ouvrirGrenierDuo(mc, "ag-a-grenier2", grenier, null);
            pas("ag-a-retrait", () -> majClicBle(mc, true), () -> compteDuo(mc, BLE_ID) > 0 && attendu(1.5), 8,
                    "g10-a-retrait-permis");
            pas("ag-a-repose", () -> majClicBle(mc, false), () -> compteDuo(mc, BLE_ID) == 0 && attendu(2.0), 8, null);
            pas("ag-a-repose-lu", () -> {
                Map<String, String> vu = etatAgri(champ, grenier, moi);
                journal("après reprendre et reposer : " + vu);
                if (!"40".equals(vu.get("pieces")) || !"0".equals(vu.get("dette"))) {
                    echec("ag-a-repose-lu", vu.toString());
                }
                fermerEcran(mc);
                poser("a_repose");
            }, () -> true, 5, null);
            // 6. a, citoyen : l'établi d'agriculteur refusé.
            pas("ag-a-banc", () -> E2eReseau.rcon("tp " + nomA + " " + (banc[0].getX() + 1.5) + " 150 "
                    + (banc[0].getZ() + 0.5)), () -> attendu(1.5), 5, null);
            pas("ag-a-banc-viser", () -> {
                viderMessages();
                mc.player.getInventory().selected = 8;
                viserPoint(mc, banc[0].getCenter().add(0, 0.2, 0));
            }, () -> attendu(1.0), 5, null);
            pas("ag-a-banc-clic", () -> clicDroitDuo(mc),
                    () -> messageRecu(dev.oneforallsurvival.bench.BenchKind.FARMER.roleOnlyKey()) && mc.screen == null
                            && attendu(1.0), 8, "g11-a-etabli-refuse");
            attendreDrapeau("ag-attente-copie", "b_copie", 180);
        } else {
            attendreDrapeau("ag-attente-repose", "a_repose", 180);
            // 7. b recopie le registre sur une feuille.
            ouvrirGrenierDuo(mc, "ag-b-grenier2", grenier, null);
            pas("ag-b-registre", () -> cliquerGrenier(mc, 74, -6), () -> donneesGrenier(mc) != null && attendu(1.5), 10,
                    "g12-b-registre");
            pas("ag-b-copier", () -> cliquerGrenier(mc, 170, 204),
                    () -> compteDuo(mc, new ResourceLocation("oneforallsurvival", "granary_statement")) == 1
                            && compteDuo(mc, new ResourceLocation("minecraft", "paper")) == 1 && attendu(1.5), 10, null);
            pas("ag-b-releve", () -> {
                fermerEcran(mc);
                tenirDuo(mc, new ResourceLocation("oneforallsurvival", "granary_statement"));
                var pile = mc.player.getMainHandItem();
                String infobulle = pile.getTooltipLines(mc.player, net.minecraft.world.item.TooltipFlag.NORMAL).stream()
                        .map(c -> c.getString()).toList().toString();
                journal("relevé de b : " + infobulle);
                if (!infobulle.contains(nomA)) {
                    echec("ag-b-releve", infobulle);
                }
                mc.player.setXRot(-60f);
            }, () -> attendu(1.0), 5, null);
            pas("ag-b-lire", () -> clicDroitDuo(mc), () -> attendu(2.0), 8, "g13-b-releve-lu");
            pas("ag-b-fin", () -> poser("b_copie"), () -> true, 5, null);
        }
        pas("ag-fin", () -> {
            if (DUO_A) {
                journal("rangement : " + E2eReseau.rcon("e2eagri ranger"));
            }
        }, () -> attendu(1.0), 5, null);
    }

    // --- duo-elevage (lot B de l'agriculteur) -----------------------------------------------------------------------

    private static Map<String, String> etatElevage(BlockPos o, String nom) {
        return rconLu("e2eelev etat " + o.getX() + " 150 " + o.getZ() + " " + nom);
    }

    /** Maj+clic sur la première case portant {@code id} du côté du bloc ({@code sac} faux) ou du sac ({@code sac} vrai). */
    private static void majClicElevage(Minecraft mc, boolean sac, String id) {
        var menu = mc.player.containerMenu;
        int blocs = menu.slots.size() - 36;
        for (var slot : menu.slots) {
            if ((slot.index >= blocs) == sac && slot.hasItem()
                    && BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()).toString().equals(id)) {
                mc.gameMode.handleInventoryMouseClick(menu.containerId, slot.index, 0,
                        net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
                return;
            }
        }
        journal("aucune case de " + id + (sac ? " au sac" : " dans le bloc"));
    }

    @Nullable
    private static net.minecraft.world.entity.animal.Cow vacheProche(Minecraft mc) {
        var vaches = mc.level.getEntitiesOfClass(net.minecraft.world.entity.animal.Cow.class,
                mc.player.getBoundingBox().inflate(9));
        return vaches.isEmpty() ? null : vaches.get(0);
    }

    /** Accroupi, main vide, un clic droit sur une vache : lecture exacte (agriculteur) ou refus (citoyen). */
    private static void lireUneVache(Minecraft mc, String nom, String cle, String image) {
        pas(nom + "-viser", () -> {
            viderMessages();
            fermerEcran(mc);
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).isEmpty()) {
                    mc.player.getInventory().selected = i;
                    break;
                }
            }
            var vache = vacheProche(mc);
            if (vache == null) {
                echec(nom, "aucune vache en vue");
                return;
            }
            viserPoint(mc, vache.getBoundingBox().getCenter());
            mc.options.keyShift.setDown(true);
        }, () -> mc.player.isShiftKeyDown() && attendu(1.0), 6, null);
        pas(nom + "-clic", () -> mc.gameMode.interact(mc.player, vacheProche(mc),
                net.minecraft.world.InteractionHand.MAIN_HAND), () -> messageRecu(cle) && attendu(1.0), 8, image);
        pas(nom + "-relever", () -> mc.options.keyShift.setDown(false), () -> attendu(0.5), 4, null);
    }

    /**
     * Mode {@code duo-elevage}, serveur dédié : a (Robin, citoyen) et b (Maëlle, agricultrice), sans droits, devant un
     * enclos laissé sans nourriture. a ne lit pas l'état exact (refus), b le lit ; a garnit la mangeoire (vrai clic, vrai
     * Maj+clic), nourrit une vache à la main, remplit l'abreuvoir au seau et fume de la viande au fumoir à bois ; les animaux
     * repartent, rassasiés avec eau et espace, et b relit leur état.
     */
    private static void composerDuoElevage(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        BlockPos[] origine = new BlockPos[1];
        pas("el-pret", () -> {
            journal("duo-elevage : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("el-attente-b", "b_pret", 400);
            pas("el-scene", () -> {
                BlockPos o = mc.player.blockPosition();
                int x = o.getX();
                int z = o.getZ();
                origine[0] = new BlockPos(x, 150, z);
                String nue = "{NoAI:1b,PersistenceRequired:1b,Tags:[\"e2eelev\"]}";
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("deop " + nomA), E2eReseau.rcon("deop " + nomB),
                        E2eReseau.rcon("difficulty peaceful"), E2eReseau.rcon("gamerule doMobSpawning false"),
                        E2eReseau.rcon("time set noon"), E2eReseau.rcon("weather clear"),
                        E2eReseau.rcon("setworldspawn " + (x + 500) + " 150 " + z),
                        E2eReseau.rcon("fill " + (x - 7) + " 149 " + (z - 7) + " " + (x + 7) + " 149 " + (z + 7) + " minecraft:smooth_stone"),
                        E2eReseau.rcon("fill " + (x - 7) + " 150 " + (z - 7) + " " + (x + 7) + " 154 " + (z + 7) + " minecraft:air"),
                        E2eReseau.rcon("setblock " + (x - 2) + " 150 " + (z + 2) + " oneforallsurvival:feeder"),
                        E2eReseau.rcon("setblock " + (x + 2) + " 150 " + (z + 2) + " oneforallsurvival:trough"),
                        E2eReseau.rcon("setblock " + x + " 150 " + (z + 4) + " oneforallsurvival:wood_smoker"),
                        E2eReseau.rcon("summon minecraft:cow " + (x - 1.5) + " 150 " + (z - 3.5) + " " + nue),
                        E2eReseau.rcon("summon minecraft:cow " + (x + 1.5) + " 150 " + (z - 3.5) + " " + nue),
                        E2eReseau.rcon("summon minecraft:sheep " + (x + 4.5) + " 150 " + (z - 2.5) + " " + nue),
                        E2eReseau.rcon("summon minecraft:chicken " + (x - 4.5) + " 150 " + (z - 2.5) + " " + nue),
                        E2eReseau.rcon("gamemode survival " + nomA), E2eReseau.rcon("gamemode survival " + nomB),
                        E2eReseau.rcon("role set " + nomA + " citoyen"), E2eReseau.rcon("role set " + nomB + " agriculteur"),
                        E2eReseau.rcon("clear " + nomA), E2eReseau.rcon("clear " + nomB),
                        E2eReseau.rcon("give " + nomA + " minecraft:wheat 8"),
                        E2eReseau.rcon("give " + nomA + " minecraft:wheat_seeds 4"),
                        E2eReseau.rcon("give " + nomA + " minecraft:water_bucket 1"),
                        E2eReseau.rcon("give " + nomA + " minecraft:beef 2"),
                        E2eReseau.rcon("give " + nomA + " minecraft:oak_log 2"),
                        E2eReseau.rcon("e2eelev faim " + (24_000L * 1000L)),
                        E2eReseau.rcon("tp " + nomA + " " + (x - 1.5) + " 150 " + (z + 0.5) + " 0 45"),
                        E2eReseau.rcon("tp " + nomB + " " + (x + 1.5) + " 150 " + (z + 0.5) + " 0 45"));
                journal("scène : " + noteServeur);
            }, () -> attendu(3.0), 20, null);
            pas("el-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        } else {
            attendreDrapeau("el-attente-scene", "a_scene", 400);
        }
        releveDuo("duo-protocole", "e2etel protocole", PROTOCOLE_DU_BANC);
        pas("el-reperer", () -> {
            BlockPos o = mc.player.blockPosition();
            origine[0] = new BlockPos(o.getX(), 150, o.getZ());
            for (BlockPos p : BlockPos.betweenClosed(o.offset(-9, -1, -9), o.offset(9, 1, 9))) {
                if (BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(p).getBlock()).getPath().equals("feeder")) {
                    origine[0] = new BlockPos(p.getX() + 2, 150, p.getZ() - 2);
                }
            }
            if (vacheProche(mc) == null) {
                echec("el-reperer", "aucune vache de l'enclos en vue");
            }
        }, () -> attendu(2.0), 8, "e00-enclos-affame");

        // 1. a, citoyen : l'état exact lui est refusé. 2. b, agricultrice : il lui est lu.
        if (DUO_A) {
            lireUneVache(mc, "el-a-lecture", "message.oneforallsurvival.farmer_only", "e01-a-lecture-refusee");
            pas("el-a-refus-lu", () -> poser("a_refus"), () -> true, 5, null);
            attendreDrapeau("el-attente-lecture-b", "b_lu", 120);
        } else {
            attendreDrapeau("el-attente-refus", "a_refus", 120);
            lireUneVache(mc, "el-b-lecture", "message.oneforallsurvival.livestock.report", "e02-b-etat-affame");
            pas("el-b-lu", () -> {
                Map<String, String> vu = etatElevage(origine[0], moi);
                journal("enclos affamé : " + vu);
                if (!"4".equals(vu.get("vivants")) || !"4".equals(vu.get("hungry"))) {
                    echec("el-b-lu", vu.toString());
                }
                poser("b_lu");
            }, () -> true, 5, null);
        }

        // 3. a garnit la mangeoire, nourrit une vache à la main.
        if (DUO_A) {
            pas("el-a-viser-mangeoire", () -> {
                fermerEcran(mc);
                for (int i = 0; i < 9; i++) {
                    if (mc.player.getInventory().getItem(i).isEmpty()) {
                        mc.player.getInventory().selected = i;
                        break;
                    }
                }
                viserPoint(mc, new BlockPos(origine[0].getX() - 2, 150, origine[0].getZ() + 2).getCenter().add(0, 0.2, 0));
            }, () -> attendu(1.0), 5, null);
            pas("el-a-mangeoire-clic", () -> clicDroitDuo(mc),
                    () -> mc.screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen && attendu(1.5), 10, null);
            pas("el-a-garnir", () -> {
                majClicElevage(mc, true, "minecraft:wheat");
                majClicElevage(mc, true, "minecraft:wheat_seeds");
            }, () -> attendu(1.5), 8, "e03-a-mangeoire-garnie");
            pas("el-a-garnie-lue", () -> {
                fermerEcran(mc);
                Map<String, String> vu = etatElevage(origine[0], moi);
                journal("mangeoire garnie : " + vu);
                // La mangeoire sert déjà trois animaux par pas de 5 secondes : le stock ne reste pas à 8 et 4.
                if (Integer.parseInt(vu.getOrDefault("ble", "0")) + Integer.parseInt(vu.getOrDefault("graines", "0")) < 6) {
                    echec("el-a-garnie-lue", vu.toString());
                }
            }, () -> attendu(0.5), 6, null);
            pas("el-a-main-viser", () -> {
                tenirDuo(mc, new ResourceLocation("minecraft", "wheat"));
                var vache = vacheProche(mc);
                if (vache != null) {
                    viserPoint(mc, vache.getBoundingBox().getCenter());
                }
            }, () -> attendu(1.0), 5, null);
            pas("el-a-main", () -> mc.gameMode.interact(mc.player, vacheProche(mc),
                    net.minecraft.world.InteractionHand.MAIN_HAND), () -> attendu(1.5), 8, "e04-a-nourrit-a-la-main");
            pas("el-a-mangeoire-posee", () -> poser("a_mangeoire"), () -> true, 5, null);
            attendreDrapeau("el-attente-repartis", "b_repartis", 120);
        } else {
            attendreDrapeau("el-attente-mangeoire", "a_mangeoire", 200);
            pas("el-b-repartis", () -> {}, () -> {
                Map<String, String> vu = etatElevage(origine[0], moi);
                return "0".equals(vu.get("hungry")) && "4".equals(vu.get("vivants")) && attendu(3.0);
            }, 40, "e05-b-les-animaux-repartent");
            pas("el-b-repartis-lu", () -> {
                Map<String, String> vu = etatElevage(origine[0], moi);
                journal("après la mangeoire : " + vu);
                poser("b_repartis");
            }, () -> true, 5, null);
        }

        // 4. a remplit l'abreuvoir au seau ; les animaux se rassasient ; b relit l'état.
        if (DUO_A) {
            // Les vaches ont poussé a ; hors de portée (4,5 blocs) le clic ne touche rien : a revient près de l'abreuvoir.
            pas("el-a-approche", () -> journal("a s'approche : " + E2eReseau.rcon("tp " + moi + " "
                    + (origine[0].getX() + 0.5) + " 150 " + (origine[0].getZ() + 0.5) + " 0 45")), () -> attendu(1.5), 5, null);
            pas("el-a-viser-abreuvoir", () -> {
                tenirDuo(mc, new ResourceLocation("minecraft", "water_bucket"));
                viserPoint(mc, new BlockPos(origine[0].getX() + 2, 150, origine[0].getZ() + 2).getCenter().add(0, -0.1, 0));
            }, () -> attendu(1.0), 5, null);
            pas("el-a-abreuvoir", () -> {
                String cible = mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult bhr
                        ? bhr.getType() + " " + bhr.getBlockPos() + " face " + bhr.getDirection() + " "
                        + mc.level.getBlockState(bhr.getBlockPos()).getBlock().getDescriptionId() : String.valueOf(mc.hitResult);
                journal("abreuvoir, avant le clic : visée " + cible + ", en main " + mc.player.getMainHandItem()
                        + ", accroupi " + mc.player.isShiftKeyDown() + ", écran " + mc.screen);
                clicDroitDuo(mc);
            }, () -> attendu(2.0), 8, "e06-a-abreuvoir");
            pas("el-a-abreuvoir-apres", () -> journal("abreuvoir, après le clic : en main " + mc.player.getMainHandItem()
                    + ", trou au sol " + mc.level.getBlockState(origine[0].offset(2, 0, 2)).getBlock().getDescriptionId()),
                    () -> true, 3, null);
            pas("el-a-eau-lue", () -> {
                Map<String, String> vu = etatElevage(origine[0], moi);
                journal("abreuvoir : " + vu);
                if (Integer.parseInt(vu.getOrDefault("eau", "0")) < 1000) {
                    echec("el-a-eau-lue", vu.toString());
                }
                journal("rassasiés : " + E2eReseau.rcon("e2eelev faim 0"));
                poser("a_eau");
            }, () -> true, 5, null);
            attendreDrapeau("el-attente-rassasies", "b_rassasie", 120);
        } else {
            attendreDrapeau("el-attente-eau", "a_eau", 120);
            lireUneVache(mc, "el-b-relecture", "message.oneforallsurvival.livestock.report", "e07-b-etat-rassasie");
            pas("el-b-rassasie", () -> {
                Map<String, String> vu = etatElevage(origine[0], moi);
                journal("eau et espace : " + vu);
                if (!"4".equals(vu.get("sated"))) {
                    echec("el-b-rassasie", vu.toString());
                }
                poser("b_rassasie");
            }, () -> true, 5, null);
        }

        // 5. a fume de la viande au fumoir à bois, sans courant.
        if (DUO_A) {
            pas("el-a-viser-fumoir", () -> {
                fermerEcran(mc);
                for (int i = 0; i < 9; i++) {
                    if (mc.player.getInventory().getItem(i).isEmpty()) {
                        mc.player.getInventory().selected = i;
                        break;
                    }
                }
                viserPoint(mc, new BlockPos(origine[0].getX(), 150, origine[0].getZ() + 4).getCenter().add(0, 0.2, 0));
            }, () -> attendu(1.0), 5, null);
            pas("el-a-fumoir-clic", () -> clicDroitDuo(mc),
                    () -> mc.screen instanceof dev.oneforallsurvival.food.client.SmokerScreen && attendu(1.5), 10, null);
            pas("el-a-fumoir-garnir", () -> {
                majClicElevage(mc, true, "minecraft:beef");
                majClicElevage(mc, true, "minecraft:oak_log");
            }, () -> attendu(1.5), 8, "e08-a-fumoir-garni");
            pas("el-a-fumoir-travail", () -> {
                fermerEcran(mc);
                journal("fumage : " + E2eReseau.rcon("e2eelev accelerer " + origine[0].getX() + " 150 " + (origine[0].getZ() + 4) + " 6100"));
            }, () -> attendu(1.5), 8, null);
            pas("el-a-fumoir-rouvrir", () -> clicDroitDuo(mc),
                    () -> mc.screen instanceof dev.oneforallsurvival.food.client.SmokerScreen && attendu(1.5), 10, "e09-a-ration-prete");
            pas("el-a-fumoir-prendre", () -> {
                var menu = mc.player.containerMenu;
                for (int i = 4; i < 8; i++) {
                    if (menu.slots.get(i).hasItem()) {
                        mc.gameMode.handleInventoryMouseClick(menu.containerId, i, 0,
                                net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
                    }
                }
            }, () -> compteDuo(mc, new ResourceLocation("oneforallsurvival", "smoked_meat")) >= 1 && attendu(1.5), 8, null);
            pas("el-a-fin", () -> {
                fermerEcran(mc);
                journal("rangement : " + E2eReseau.rcon("e2eelev ranger " + (origine[0].getX() + 1600) + " " + origine[0].getZ()));
                poser("a_fin");
            }, () -> true, 5, null);
        } else {
            attendreDrapeau("el-attente-fin-a", "a_fin", 240);
        }
        pas("el-fin", () -> journal("duo-elevage : fini"), () -> attendu(1.0), 5, null);
    }

    // --- duo-cave (lot C de l'agriculteur) ---------------------------------------------------------------------------

    private static Map<String, String> etatCave(BlockPos barrel, String nom) {
        return rconLu("e2ecave etat " + barrel.getX() + " " + barrel.getY() + " " + barrel.getZ() + " " + nom);
    }

    private static void mainVideDuo(Minecraft mc) {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).isEmpty()) {
                mc.player.getInventory().selected = i;
                return;
            }
        }
    }

    private static boolean cavePasse(Map<String, String> vu, String cle, String valeur) {
        return valeur.equals(vu.get(cle));
    }

    /** Vise un bloc, en prenant {@code objet} en main (ou la main vide si {@code objet} est nul). */
    private static void viserCave(Minecraft mc, String nom, java.util.function.Supplier<BlockPos> bloc, double haut, @Nullable String objet) {
        pas(nom, () -> {
            fermerEcran(mc);
            if (objet == null) {
                mainVideDuo(mc);
            } else if (!tenirDuo(mc, new ResourceLocation(objet))) {
                echec(nom, objet + " absent des 9 premières cases");
            }
            viserPoint(mc, bloc.get().getCenter().add(0, haut, 0));
        }, () -> attendu(1.0), 5, null);
    }

    /** Un vrai clic droit sur le bloc visé, jusqu'à l'ouverture de l'écran du tonneau ou de la presse. */
    private static void ouvrirCave(Minecraft mc, String nom, java.util.function.Supplier<BlockPos> bloc) {
        viserCave(mc, nom + "-viser", bloc, 0.2, null);
        pas(nom, () -> clicDroitDuo(mc), () -> mc.screen instanceof dev.oneforallsurvival.farm.cellar.client.CellarScreen
                && attendu(1.5), 10, null);
    }

    private static int menuCave(Minecraft mc, boolean notice) {
        if (mc.player.containerMenu instanceof dev.oneforallsurvival.farm.cellar.CellarMenu m) {
            return notice ? m.notice() : m.state().ordinal();
        }
        return -1;
    }

    private static void boutonCave(Minecraft mc, int id) {
        mc.gameMode.handleInventoryButtonClick(mc.player.containerMenu.containerId, id);
    }

    /**
     * Mode {@code duo-cave}, serveur dédié : a (Robin, citoyen) et b (Maëlle, agricultrice), sans droits, devant un tonneau
     * et une presse. a charge le tonneau et se voit refuser le lancement dans l'écran ; b le lance ; a l'ouvre pendant qu'il
     * travaille puis soulève le couvercle (tout lui est rendu) ; a recharge, b relance, le temps du monde avance, a reprend
     * le vin et en boit. b presse du caillé en meule, la pose, la fait vieillir ; a (citoyen) la découpe au couteau, puis b.
     */
    private static void composerDuoCave(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        BlockPos[] tonneau = new BlockPos[1];
        pas("cv-pret", () -> {
            journal("duo-cave : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("cv-attente-b", "b_pret", 400);
            pas("cv-scene", () -> {
                BlockPos o = mc.player.blockPosition();
                int x = o.getX();
                int z = o.getZ();
                tonneau[0] = new BlockPos(x - 2, 150, z + 2);
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("deop " + nomA), E2eReseau.rcon("deop " + nomB),
                        E2eReseau.rcon("difficulty peaceful"), E2eReseau.rcon("gamerule doMobSpawning false"),
                        E2eReseau.rcon("time set noon"), E2eReseau.rcon("weather clear"),
                        E2eReseau.rcon("setworldspawn " + (x + 500) + " 150 " + z),
                        E2eReseau.rcon("fill " + (x - 7) + " 149 " + (z - 7) + " " + (x + 7) + " 149 " + (z + 7) + " minecraft:smooth_stone"),
                        E2eReseau.rcon("fill " + (x - 7) + " 150 " + (z - 7) + " " + (x + 7) + " 154 " + (z + 7) + " minecraft:air"),
                        E2eReseau.rcon("setblock " + (x - 2) + " 150 " + (z + 2) + " oneforallsurvival:fermenting_barrel"),
                        E2eReseau.rcon("setblock " + (x + 2) + " 150 " + (z + 2) + " oneforallsurvival:cheese_press"),
                        E2eReseau.rcon("gamemode survival " + nomA), E2eReseau.rcon("gamemode survival " + nomB),
                        E2eReseau.rcon("role set " + nomA + " citoyen"), E2eReseau.rcon("role set " + nomB + " agriculteur"),
                        E2eReseau.rcon("clear " + nomA), E2eReseau.rcon("clear " + nomB),
                        E2eReseau.rcon("give " + nomA + " minecraft:sweet_berries 8"),
                        E2eReseau.rcon("give " + nomA + " minecraft:water_bucket 1"),
                        E2eReseau.rcon("give " + nomA + " farmersdelight:iron_knife 1"),
                        E2eReseau.rcon("give " + nomB + " oneforallsurvival:curd 4"),
                        E2eReseau.rcon("give " + nomB + " farmersdelight:iron_knife 1"),
                        E2eReseau.rcon("tp " + nomA + " " + (x - 1.5) + " 150 " + (z + 0.5) + " 0 45"),
                        E2eReseau.rcon("tp " + nomB + " " + (x + 1.5) + " 150 " + (z + 0.5) + " 0 45"));
                journal("scène : " + noteServeur);
            }, () -> attendu(3.0), 20, null);
            pas("cv-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        } else {
            attendreDrapeau("cv-attente-scene", "a_scene", 400);
        }
        releveDuo("duo-protocole", "e2etel protocole", PROTOCOLE_DU_BANC);
        pas("cv-reperer", () -> {
            BlockPos o = mc.player.blockPosition();
            tonneau[0] = new BlockPos(o.getX() - 2, 150, o.getZ() + 2);
            for (BlockPos p : BlockPos.betweenClosed(o.offset(-9, -1, -9), o.offset(9, 1, 9))) {
                if (BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(p).getBlock()).getPath().equals("fermenting_barrel")) {
                    tonneau[0] = new BlockPos(p.getX(), 150, p.getZ());
                }
            }
            if (!"ok".equals(etatCave(tonneau[0], moi).get("tonneau"))) {
                echec("cv-reperer", "aucun tonneau à " + tonneau[0]);
            }
        }, () -> attendu(2.0), 8, "c00-cave");
        BlockPos[] roue = new BlockPos[1];

        // 1. a charge le tonneau et ne peut pas le lancer ; b le lance.
        if (DUO_A) {
            ouvrirCave(mc, "cv-a-ouvrir", () -> tonneau[0]);
            pas("cv-a-charger", () -> {
                majClicElevage(mc, true, "minecraft:sweet_berries");
                majClicElevage(mc, true, "minecraft:water_bucket");
            }, () -> attendu(1.5), 8, null);
            pas("cv-a-lancer", () -> boutonCave(mc, dev.oneforallsurvival.farm.cellar.CellarMenu.BUTTON_START),
                    () -> menuCave(mc, true) == dev.oneforallsurvival.farm.cellar.CellarBlockEntity.NOTICE_FARMER_ONLY
                            && cavePasse(etatCave(tonneau[0], moi), "tonneau_etat", "0"), 8, "c01-a-refus-dans-l-ecran");
            pas("cv-a-refus-pose", () -> poser("a_refus"), () -> true, 5, null);
            attendreDrapeau("cv-attente-lance", "b_lance", 120);
            pas("cv-a-voit", () -> {}, () -> menuCave(mc, false) == 1 && attendu(1.5), 8, "c03-a-voit-le-vin-travailler");
            pas("cv-a-soulever", () -> boutonCave(mc, dev.oneforallsurvival.farm.cellar.CellarMenu.BUTTON_INTERRUPT), () -> {
                Map<String, String> vu = etatCave(tonneau[0], moi);
                return cavePasse(vu, "tonneau_etat", "0") && compteDuo(mc, new ResourceLocation("minecraft", "sweet_berries")) == 8
                        && compteDuo(mc, new ResourceLocation("minecraft", "water_bucket")) == 1 && attendu(1.0);
            }, 8, "c04-a-soulever-le-couvercle");
            pas("cv-a-rendu", () -> poser("a_rendu"), () -> true, 5, null);
            // a recharge : le lot est le même, b relance.
            pas("cv-a-recharger", () -> {
                majClicElevage(mc, true, "minecraft:sweet_berries");
                majClicElevage(mc, true, "minecraft:water_bucket");
            }, () -> attendu(1.5), 8, null);
            pas("cv-a-recharge-pose", () -> {
                fermerEcran(mc);
                poser("a_recharge");
            }, () -> true, 5, null);
            attendreDrapeau("cv-attente-relance", "b_relance", 120);
            pas("cv-a-temps", () -> journal("48 000 ticks : " + E2eReseau.rcon("e2ecave avancer " + tonneau[0].getX() + " 150 "
                    + tonneau[0].getZ() + " 48000")), () -> attendu(1.0), 6, null);
            ouvrirCave(mc, "cv-a-rouvrir", () -> tonneau[0]);
            pas("cv-a-reprendre", () -> {
                majClicElevage(mc, false, "oneforallsurvival:berry_wine");
                majClicElevage(mc, false, "minecraft:bucket");
            }, () -> compteDuo(mc, new ResourceLocation("oneforallsurvival", "berry_wine")) == 4 && attendu(1.5), 8,
                    "c05-a-reprend-le-vin");
            pas("cv-a-boire-viser", () -> {
                fermerEcran(mc);
                tenirDuo(mc, new ResourceLocation("oneforallsurvival", "berry_wine"));
                viserPoint(mc, mc.player.getEyePosition().add(0.1, 10, 0.1));
                mc.options.keyUse.setDown(true);
            }, () -> {
                if (compteDuo(mc, new ResourceLocation("oneforallsurvival", "berry_wine")) == 3) {
                    mc.options.keyUse.setDown(false);
                    return true;
                }
                return false;
            }, 10, null);
            pas("cv-a-bu", () -> {
                journal("vin bu : " + etatCave(tonneau[0], moi));
                poser("a_vin");
            }, () -> true, 5, null);
        } else {
            attendreDrapeau("cv-attente-refus", "a_refus", 200);
            ouvrirCave(mc, "cv-b-ouvrir", () -> tonneau[0]);
            pas("cv-b-lancer", () -> boutonCave(mc, dev.oneforallsurvival.farm.cellar.CellarMenu.BUTTON_START),
                    () -> cavePasse(etatCave(tonneau[0], moi), "tonneau_etat", "1") && attendu(1.0), 8,
                    "c02-b-lance-le-vin");
            pas("cv-b-lance-pose", () -> {
                fermerEcran(mc);
                poser("b_lance");
            }, () -> true, 5, null);
            attendreDrapeau("cv-attente-rendu", "a_rendu", 120);
            attendreDrapeau("cv-attente-recharge", "a_recharge", 120);
            ouvrirCave(mc, "cv-b-rouvrir", () -> tonneau[0]);
            pas("cv-b-relancer", () -> boutonCave(mc, dev.oneforallsurvival.farm.cellar.CellarMenu.BUTTON_START),
                    () -> cavePasse(etatCave(tonneau[0], moi), "tonneau_etat", "1") && attendu(1.0), 8, null);
            pas("cv-b-relance-pose", () -> {
                fermerEcran(mc);
                poser("b_relance");
            }, () -> true, 5, null);
            attendreDrapeau("cv-attente-vin", "a_vin", 240);
        }

        // 2. b presse son caillé en meule, la pose et la fait vieillir ; a la découpe au couteau, puis b.
        if (DUO_A) {
            attendreDrapeau("cv-attente-meule", "b_meule", 240);
            viserCave(mc, "cv-a-couper-viser", () -> new BlockPos(tonneau[0].getX() + 2, 150, tonneau[0].getZ()), 0.1,
                    "farmersdelight:iron_knife");
            pas("cv-a-couper", () -> clicDroitDuo(mc), () -> {
                Map<String, String> vu = etatCave(tonneau[0], moi);
                return cavePasse(vu, "meule_coupe", "1") && cavePasse(vu, "sac_affine", "1") && attendu(1.5);
            }, 10, "c09-a-coupe-une-portion");
            pas("cv-a-coupe-pose", () -> poser("a_coupe"), () -> true, 5, null);
            attendreDrapeau("cv-attente-fin-b", "b_fin", 120);
            pas("cv-a-fin", () -> poser("a_fin"), () -> true, 5, null);
        } else {
            java.util.function.Supplier<BlockPos> presse = () -> new BlockPos(tonneau[0].getX() + 4, 150, tonneau[0].getZ());
            ouvrirCave(mc, "cv-b-presse", presse);
            pas("cv-b-presser", () -> majClicElevage(mc, true, "oneforallsurvival:curd"), () -> attendu(1.5), 8, null);
            pas("cv-b-affiner", () -> boutonCave(mc, dev.oneforallsurvival.farm.cellar.CellarMenu.BUTTON_START),
                    () -> cavePasse(etatCave(tonneau[0], moi), "presse_etat", "1") && attendu(1.0), 8, "c07-b-presse-en-affinage");
            pas("cv-b-temps-presse", () -> {
                fermerEcran(mc);
                journal("6 000 ticks : " + E2eReseau.rcon("e2ecave avancer " + presse.get().getX() + " 150 " + presse.get().getZ() + " 6000"));
            }, () -> attendu(1.0), 6, null);
            ouvrirCave(mc, "cv-b-presse-rouvrir", presse);
            pas("cv-b-prendre", () -> majClicElevage(mc, false, "oneforallsurvival:cheese_wheel"),
                    () -> compteDuo(mc, new ResourceLocation("oneforallsurvival", "cheese_wheel")) == 1 && attendu(1.5), 8, null);
            viserCave(mc, "cv-b-poser-viser", () -> new BlockPos(tonneau[0].getX() + 2, 149, tonneau[0].getZ()), 0.5,
                    "oneforallsurvival:cheese_wheel");
            pas("cv-b-poser", () -> clicDroitDuo(mc), () -> {
                Map<String, String> vu = etatCave(tonneau[0], moi);
                return cavePasse(vu, "meule", "ok") && cavePasse(vu, "meule_stade", "0") && attendu(1.5);
            }, 10, null);
            pas("cv-b-vieillir", () -> journal("30 000 ticks : " + E2eReseau.rcon("e2ecave avancer " + (tonneau[0].getX() + 2)
                    + " 150 " + tonneau[0].getZ() + " 30000")), () -> cavePasse(etatCave(tonneau[0], moi), "meule_stade", "1")
                    && attendu(1.0), 8, "c08-b-meule-affinee");
            pas("cv-b-meule-pose", () -> poser("b_meule"), () -> true, 5, null);
            attendreDrapeau("cv-attente-coupe", "a_coupe", 120);
            viserCave(mc, "cv-b-couper-viser", () -> new BlockPos(tonneau[0].getX() + 2, 150, tonneau[0].getZ()), 0.1,
                    "farmersdelight:iron_knife");
            pas("cv-b-couper", () -> clicDroitDuo(mc), () -> {
                Map<String, String> vu = etatCave(tonneau[0], moi);
                return cavePasse(vu, "meule_coupe", "2") && cavePasse(vu, "sac_affine", "1") && attendu(1.5);
            }, 10, null);
            pas("cv-b-fin", () -> {
                journal("bilan : " + etatCave(tonneau[0], moi));
                poser("b_fin");
            }, () -> true, 5, null);
            attendreDrapeau("cv-attente-fin-a", "a_fin", 120);
        }
        pas("cv-fin", () -> {
            if (DUO_A) {
                journal("rangement : " + E2eReseau.rcon("e2ecave ranger " + tonneau[0].getX() + " 150 " + tonneau[0].getZ()));
            }
            journal("duo-cave : fini");
        }, () -> attendu(1.0), 5, null);
    }

    // --- duo-serre (lot D de l'agriculteur) ------------------------------------------------------------------------

    @Nullable
    private static dev.oneforallsurvival.farm.greenhouse.client.GreenhouseScreen ecranSerre(Minecraft mc) {
        return mc.screen instanceof dev.oneforallsurvival.farm.greenhouse.client.GreenhouseScreen e ? e : null;
    }

    private static boolean serreLit(Minecraft mc, dev.oneforallsurvival.farm.greenhouse.GreenhouseScan.Status statut) {
        var e = ecranSerre(mc);
        return e != null && e.getMenu().status() == statut;
    }

    private static Map<String, String> etatSerre(BlockPos controleur) {
        return rconLu("e2eserre etat " + (controleur.getX() - 1) + " " + (controleur.getY() - 1) + " "
                + (controleur.getZ() - 1));
    }

    /** Rouvre l'écran du contrôleur d'un vrai clic droit : le serveur relit le volume avant de l'ouvrir. */
    private static void rouvrirSerre(Minecraft mc, String nom, BlockPos[] controleur, String image,
            dev.oneforallsurvival.farm.greenhouse.GreenhouseScan.Status attendu) {
        pas(nom + "-viser", () -> {
            fermerEcran(mc);
            mc.player.getInventory().selected = 8;
            viserPoint(mc, controleur[0].getCenter());
        }, () -> attendu(1.0), 5, null);
        pas(nom + "-ouvrir", () -> clicDroitDuo(mc), () -> serreLit(mc, attendu) && attendu(2.0), 10, image);
    }

    /**
     * Mode {@code duo-serre}, serveur dédié : a (Robin, citoyen) et b (Maëlle, ingénieure). Une serre de verre alimentée
     * est ouverte à tous : a lit l'écran, la serre est complète et pousse. b casse une vitre du mur d'un vrai coup de poing
     * (survie) : a lit « ouverte » et la position de l'ouverture. b remet une vitre : complète de nouveau. Le courant
     * coupé, rien n'est perdu ; rendu, la serre repart.
     */
    private static void composerDuoSerre(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        BlockPos[] controleur = new BlockPos[1];
        int[] memoire = new int[4];
        long[] tic = {-1L};
        pas("se-pret", () -> {
            journal("duo-serre : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("se-attente-b", "b_pret", 400);
            pas("se-scene", () -> {
                BlockPos o = mc.player.blockPosition();
                int x = o.getX();
                int z = o.getZ();
                int cx = x + 4;
                int cz = z - 3;
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("deop " + nomA), E2eReseau.rcon("deop " + nomB),
                        E2eReseau.rcon("difficulty peaceful"), E2eReseau.rcon("gamerule doMobSpawning false"),
                        E2eReseau.rcon("time set noon"), E2eReseau.rcon("weather clear"),
                        E2eReseau.rcon("setworldspawn " + (x + 500) + " 150 " + z),
                        E2eReseau.rcon("fill " + (x - 3) + " 148 " + (z - 8) + " " + (x + 14) + " 148 " + (z + 8)
                                + " minecraft:smooth_stone"),
                        E2eReseau.rcon("fill " + (x - 3) + " 149 " + (z - 8) + " " + (x + 14) + " 156 " + (z + 8)
                                + " minecraft:air"),
                        E2eReseau.rcon("e2eserre bati " + cx + " 149 " + cz),
                        E2eReseau.rcon("e2eserre courant " + cx + " 149 " + cz + " on"),
                        E2eReseau.rcon("e2eserre reglage 20"),
                        E2eReseau.rcon("gamemode survival " + nomA), E2eReseau.rcon("gamemode survival " + nomB),
                        E2eReseau.rcon("role set " + nomA + " citoyen"), E2eReseau.rcon("role set " + nomB + " ingenieur"),
                        E2eReseau.rcon("clear " + nomA), E2eReseau.rcon("clear " + nomB),
                        E2eReseau.rcon("give " + nomB + " minecraft:glass 4"),
                        E2eReseau.rcon("tp " + nomA + " " + (cx + 2.5) + " 150 " + (cz + 2.5) + " 135 20"),
                        E2eReseau.rcon("tp " + nomB + " " + (cx + 1.5) + " 150 " + (cz + 2.5) + " 90 10"));
                journal("scène : " + noteServeur);
            }, () -> attendu(4.0), 20, null);
            pas("se-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        } else {
            attendreDrapeau("se-attente-scene", "a_scene", 400);
        }
        releveDuo("duo-protocole", "e2etel protocole", PROTOCOLE_DU_BANC);
        pas("se-reperer", () -> {
            BlockPos o = mc.player.blockPosition();
            for (BlockPos p : BlockPos.betweenClosed(o.offset(-6, -1, -6), o.offset(6, 3, 6))) {
                if (BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(p).getBlock()).getPath()
                        .equals("greenhouse_controller")) {
                    controleur[0] = p.immutable();
                }
            }
            if (controleur[0] == null) {
                echec("se-reperer", "pas de contrôleur de serre près de " + o);
            }
        }, () -> attendu(2.0), 8, null);
        BlockPos[] vitreAt = new BlockPos[1];

        // 1. a, citoyen : l'écran est ouvert à tous ; serre complète, qui pousse.
        if (DUO_A) {
            rouvrirSerre(mc, "se-a-ecran", controleur, "s01-a-serre-complete",
                    dev.oneforallsurvival.farm.greenhouse.GreenhouseScan.Status.COMPLETE);
            pas("se-a-pousse", () -> {
                // La réserve de départ (3 000 FE à 12 par tick, 12 s) est épuisée pendant l'attente de b : on la remplit.
                BlockPos c = controleur[0];
                E2eReseau.rcon("e2eserre courant " + (c.getX() - 1) + " " + (c.getY() - 1) + " " + (c.getZ() - 1) + " on");
                memoire[0] = Integer.parseInt(etatSerre(controleur[0]).getOrDefault("extras", "-1"));
            }, () -> attendu(6.0), 10, null);
            pas("se-a-pousse-lu", () -> {
                Map<String, String> vu = etatSerre(controleur[0]);
                int extras = Integer.parseInt(vu.getOrDefault("extras", "-1")) - memoire[0];
                journal("serre alimentée, vue par a : " + vu + ", croissances en plus " + extras);
                if (extras < 3 || !"RUNNING".equals(vu.get("etat"))) {
                    echec("se-a-pousse-lu", "croissances en plus " + extras + ", état " + vu);
                }
                poser("a_vu");
            }, () -> true, 5, null);
            attendreDrapeau("se-attente-casse", "b_casse", 120);
        } else {
            attendreDrapeau("se-attente-vu", "a_vu", 120);
            // 2. b, ingénieure : une vitre du mur cassée à la main, en survie.
            pas("se-b-viser", () -> {
                vitreAt[0] = controleur[0].offset(-1, 1, 2);
                mc.player.getInventory().selected = 8;
                viserPoint(mc, Vec3.atCenterOf(vitreAt[0]));
            }, () -> attendu(1.0), 5, null);
            pas("se-b-casser", () -> {
                mc.setScreen(new Screen(Component.empty()) {});
                tic[0] = -1L;
            }, () -> {
                if (!mc.level.getBlockState(vitreAt[0]).isAir()) {
                    viserPoint(mc, Vec3.atCenterOf(vitreAt[0]));
                    long t = mc.level.getGameTime();
                    if (t != tic[0]) {
                        if (tic[0] < 0L) {
                            mc.gameMode.startDestroyBlock(vitreAt[0], net.minecraft.core.Direction.EAST);
                        } else {
                            mc.gameMode.continueDestroyBlock(vitreAt[0], net.minecraft.core.Direction.EAST);
                        }
                        mc.player.swing(InteractionHand.MAIN_HAND);
                        tic[0] = t;
                    }
                    return false;
                }
                return attendu(2.0);
            }, 20, "s02-b-vitre-cassee");
            pas("se-b-casse-pose", () -> {
                mc.setScreen(null);
                journal("vitre cassée en " + vitreAt[0]);
                poser("b_casse");
            }, () -> true, 5, null);
        }

        // 3. a rouvre l'écran : « ouverte », et la position de l'ouverture.
        if (DUO_A) {
            rouvrirSerre(mc, "se-a-ouverte", controleur, "s03-a-ouverte-nommee",
                    dev.oneforallsurvival.farm.greenhouse.GreenhouseScan.Status.OPEN);
            pas("se-a-ouverte-lue", () -> {
                BlockPos dit = ecranSerre(mc).getMenu().openingAt();
                BlockPos attendue = controleur[0].offset(-1, 1, 2);
                journal("ouverture dite " + dit + ", vitre cassée " + attendue);
                if (dit.distManhattan(attendue) > 2) {
                    echec("se-a-ouverte-lue", "l'écran nomme " + dit + " pour une vitre en " + attendue);
                }
                Map<String, String> vu = etatSerre(controleur[0]);
                memoire[1] = Integer.parseInt(vu.getOrDefault("extras", "-1"));
                poser("a_ouverte");
            }, () -> true, 5, null);
            attendreDrapeau("se-attente-pose", "b_pose", 120);
        } else {
            attendreDrapeau("se-attente-ouverte", "a_ouverte", 120);
            // 4. b remet une vitre, par un vrai clic posé sur la face de la vitre voisine.
            pas("se-b-pose", () -> {
                tenirDuo(mc, new ResourceLocation("minecraft", "glass"));
                BlockPos voisine = vitreAt[0].south();
                mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
                        Vec3.atCenterOf(voisine).add(0, 0, -0.5), net.minecraft.core.Direction.NORTH, voisine, false));
            }, () -> !mc.level.getBlockState(vitreAt[0]).isAir() && attendu(1.5), 8, "s04-b-vitre-remise");
            pas("se-b-pose-posee", () -> poser("b_pose"), () -> true, 5, null);
        }

        // 5. a : complète de nouveau, rien de plus pendant l'ouverture ; puis le courant coupé et rendu.
        if (DUO_A) {
            rouvrirSerre(mc, "se-a-refermee", controleur, "s05-a-serre-refermee",
                    dev.oneforallsurvival.farm.greenhouse.GreenhouseScan.Status.COMPLETE);
            pas("se-a-coupure", () -> {
                Map<String, String> vu = etatSerre(controleur[0]);
                memoire[2] = Integer.parseInt(vu.getOrDefault("cultures", "-1"));
                memoire[3] = Integer.parseInt(vu.getOrDefault("terres", "-1"));
                BlockPos c = controleur[0];
                journal("avant la coupure : " + vu);
                E2eReseau.rcon("e2eserre courant " + (c.getX() - 1) + " " + (c.getY() - 1) + " " + (c.getZ() - 1) + " off");
            }, () -> attendu(8.0), 12, "s06-a-sans-courant");
            pas("se-a-coupure-lue", () -> {
                Map<String, String> vu = etatSerre(controleur[0]);
                journal("après la coupure : " + vu);
                if (!"NO_POWER".equals(vu.get("etat"))
                        || !String.valueOf(memoire[2]).equals(vu.get("cultures"))
                        || !String.valueOf(memoire[3]).equals(vu.get("terres"))) {
                    echec("se-a-coupure-lue", "cultures " + memoire[2] + ", terres " + memoire[3] + ", vu " + vu);
                }
                BlockPos c = controleur[0];
                memoire[0] = Integer.parseInt(vu.getOrDefault("extras", "-1"));
                E2eReseau.rcon("e2eserre courant " + (c.getX() - 1) + " " + (c.getY() - 1) + " " + (c.getZ() - 1) + " on");
            }, () -> true, 5, null);
            pas("se-a-reprise", () -> {}, () -> attendu(6.0), 10, "s07-a-reprise");
            pas("se-a-reprise-lue", () -> {
                Map<String, String> vu = etatSerre(controleur[0]);
                int extras = Integer.parseInt(vu.getOrDefault("extras", "-1")) - memoire[0];
                journal("après le retour du courant : " + vu + ", croissances en plus " + extras);
                if (!"RUNNING".equals(vu.get("etat")) || extras < 2) {
                    echec("se-a-reprise-lue", "état " + vu + ", en plus " + extras);
                }
                poser("a_fin");
            }, () -> true, 5, null);
        } else {
            attendreDrapeau("se-attente-fin", "a_fin", 240);
        }
        pas("se-fin", () -> {
            if (DUO_A) {
                BlockPos c = controleur[0];
                journal("rangement : " + E2eReseau.rcon("e2eserre ranger " + (c.getX() - 1) + " " + (c.getY() - 1) + " "
                        + (c.getZ() - 1)));
            }
        }, () -> attendu(1.0), 5, null);
    }

    // --- duo-casino (lot C1 du casino) -----------------------------------------------------------------------------

    private static Map<String, String> etatCasino(BlockPos coin, String joueur) {
        return rconLu("e2ecasino etat " + coin.getX() + " " + coin.getY() + " " + coin.getZ() + " " + joueur);
    }

    private static void appuyerCasino(Minecraft mc, int rang, int fois) {
        List<net.minecraft.client.gui.components.Button> boutons = mc.screen.children().stream()
                .filter(net.minecraft.client.gui.components.Button.class::isInstance)
                .map(net.minecraft.client.gui.components.Button.class::cast).toList();
        for (int i = 0; i < fois; i++) {
            boutons.get(rang).onPress();
        }
    }

    private static boolean ecranTapis(Minecraft mc) {
        return mc.screen instanceof dev.oneforallsurvival.casino.client.RouletteScreen e && e.state() != null;
    }

    private static void clicTapisDuo(Minecraft mc, dev.oneforallsurvival.casino.roulette.RouletteBet mise) {
        int[] c = dev.oneforallsurvival.casino.roulette.RouletteLayout.center(mise);
        var ecran = (dev.oneforallsurvival.casino.client.RouletteScreen) mc.screen;
        ecran.mouseClicked(ecran.getGuiLeft() + dev.oneforallsurvival.casino.client.RouletteScreen.CLOTH_X + c[0],
                ecran.getGuiTop() + dev.oneforallsurvival.casino.client.RouletteScreen.CLOTH_Y + c[1], 0);
    }

    private static void choisirJetonTapis(Minecraft mc, int touche) {
        mc.screen.keyPressed(touche, 0, 0);
    }

    private static boolean ecranMachine(Minecraft mc) {
        return mc.screen instanceof dev.oneforallsurvival.casino.client.SlotScreen e && e.state() != null;
    }

    private static dev.oneforallsurvival.casino.client.SlotScreen machineDuo(Minecraft mc) {
        return (dev.oneforallsurvival.casino.client.SlotScreen) mc.screen;
    }

    /** Le milieu du bloc principal de la machine à sous de la scène : contre le mur ouest, face à l'est. */
    private static net.minecraft.world.phys.Vec3 visee_machine(BlockPos coin) {
        return new Vec3(coin.getX() + 1.5, 150.5, coin.getZ() + 5.5);
    }

    private static boolean ecranCasino(Minecraft mc, int genre) {
        return mc.screen instanceof dev.oneforallsurvival.casino.client.CasinoShopScreen e && e.getMenu().kind() == genre;
    }

    /**
     * Mode {@code duo-casino}, serveur dédié : a (Robin, citoyen avec 1 000 cuivres) achète 38 jetons au PNJ vendeur d'un
     * casino que b (Maëlle) gère, puis demande un rachat que le coffre ne peut pas payer : refusé en entier, et b, gérante,
     * lit l'alerte dans sa discussion. Le coffre rempli, le même rachat passe. b ne touche que ce qu'un gérant fait : lire.
     */
    private static void composerDuoCasino(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        BlockPos[] coin = new BlockPos[1];
        String alerte = "message.oneforallsurvival.casino.alert.refused";
        pas("ca-pret", () -> {
            journal("duo-casino : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("ca-attente-b", "b_pret", 400);
            pas("ca-scene", () -> {
                BlockPos o = mc.player.blockPosition();
                coin[0] = new BlockPos(o.getX() + 2, 149, o.getZ() - 4);
                int x = coin[0].getX();
                int z = coin[0].getZ();
                String c = x + " 149 " + z;
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("deop " + nomA), E2eReseau.rcon("deop " + nomB),
                        E2eReseau.rcon("difficulty peaceful"), E2eReseau.rcon("gamerule doMobSpawning false"),
                        E2eReseau.rcon("time set noon"), E2eReseau.rcon("weather clear"),
                        E2eReseau.rcon("setworldspawn " + (x + 500) + " 150 " + z),
                        E2eReseau.rcon("e2ecasino ranger " + c),
                        E2eReseau.rcon("e2ecasino bati " + c),
                        E2eReseau.rcon("e2ecasino coffre 0"),
                        E2eReseau.rcon("gamemode survival " + nomA), E2eReseau.rcon("gamemode survival " + nomB),
                        E2eReseau.rcon("role set " + nomA + " citoyen"), E2eReseau.rcon("role set " + nomB + " citoyen"),
                        E2eReseau.rcon("clear " + nomA), E2eReseau.rcon("clear " + nomB),
                        E2eReseau.rcon("e2ecasino joueur " + nomA + " 1000"),
                        E2eReseau.rcon("e2ecasino joueur " + nomB + " 0"),
                        E2eReseau.rcon("casino statut add " + nomB + " Etape-Casino"),
                        E2eReseau.rcon("tp " + nomA + " " + (x + 4.5) + " 150 " + (z + 3.5) + " 180 5"),
                        E2eReseau.rcon("tp " + nomB + " " + (x + 6.5) + " 150 " + (z + 3.5) + " 180 5"));
                journal("scène : " + noteServeur);
            }, () -> attendu(4.0), 20, null);
            pas("ca-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        } else {
            attendreDrapeau("ca-attente-scene", "a_scene", 400);
        }
        releveDuo("duo-protocole", "e2etel protocole", PROTOCOLE_DU_BANC);
        pas("ca-reperer", () -> {
            BlockPos o = mc.player.blockPosition();
            coin[0] = new BlockPos(o.getX() - (DUO_A ? 4 : 6), 149, o.getZ() - 3);
            Map<String, String> vu = etatCasino(coin[0], nomA);
            journal("casino repéré en " + coin[0] + " : " + vu);
            if (!"1".equals(vu.get("bloc")) || !"2".equals(vu.get("pnj"))) {
                echec("ca-reperer", "coffre ou PNJ absents : " + vu);
            }
        }, () -> attendu(2.0), 8, null);

        if (DUO_A) {
            // 1. a achète 38 jetons : vrai clic droit sur le vendeur, vrais boutons.
            pas("ca-a-viser", () -> {
                fermerEcran(mc);
                mc.player.getInventory().selected = 8;
                viserPoint(mc, new Vec3(coin[0].getX() + 3.5, 150.9, coin[0].getZ() + 1.5));
            }, () -> attendu(1.0), 5, null);
            pas("ca-a-ouvrir", () -> clicDroitDuo(mc), () -> ecranCasino(mc, 0) && attendu(2.0), 10, "c01-a-vendeur");
            pas("ca-a-achete", () -> {
                appuyerCasino(mc, 5, 1);
                appuyerCasino(mc, 3, 2);
                appuyerCasino(mc, 1, 3);
            }, () -> attendu(1.0), 5, "c02-a-38-jetons");
            pas("ca-a-paye", () -> appuyerCasino(mc, 7, 1), () -> attendu(2.0), 10, "c03-a-achat-fait");
            pas("ca-a-paye-lu", () -> {
                Map<String, String> vu = etatCasino(coin[0], nomA);
                journal("après l'achat : " + vu);
                if (!"380".equals(vu.get("coffre")) || !"38".equals(vu.get("jetons")) || !"620".equals(vu.get("pieces"))) {
                    echec("ca-a-paye-lu", "coffre 380, 38 jetons et 620 cuivres attendus : " + vu);
                }
                E2eReseau.rcon("e2ecasino coffre 100");
                poser("a_achete");
            }, () -> true, 5, null);
            // 2. a demande un rachat que le coffre (100) ne peut pas payer : refusé en entier.
            pas("ca-a-viser2", () -> {
                fermerEcran(mc);
                viderMessages();
                viserPoint(mc, new Vec3(coin[0].getX() + 5.5, 150.9, coin[0].getZ() + 1.5));
            }, () -> attendu(1.0), 5, null);
            pas("ca-a-ouvrir2", () -> clicDroitDuo(mc), () -> ecranCasino(mc, 1) && attendu(2.0), 10, "c04-a-racheteur");
            pas("ca-a-rachat-refuse", () -> {
                appuyerCasino(mc, 6, 1);
                appuyerCasino(mc, 7, 1);
            }, () -> attendu(2.0), 10, "c05-a-rachat-refuse");
            pas("ca-a-refus-lu", () -> {
                Map<String, String> vu = etatCasino(coin[0], nomA);
                journal("après le refus : " + vu);
                if (!"38".equals(vu.get("jetons")) || !"620".equals(vu.get("pieces")) || !"100".equals(vu.get("coffre"))
                        || !"1".equals(vu.get("refus")) || !"1".equals(vu.get("alertes"))) {
                    echec("ca-a-refus-lu", "rien ne devait bouger, un refus et une alerte attendus : " + vu);
                }
                poser("a_refuse");
            }, () -> true, 5, null);
            attendreDrapeau("ca-attente-lu", "b_lu", 120);
            // 3. le coffre rempli, le même rachat passe.
            pas("ca-a-rachat", () -> {
                E2eReseau.rcon("e2ecasino coffre 1000");
                appuyerCasino(mc, 6, 1);
                appuyerCasino(mc, 7, 1);
            }, () -> attendu(2.0), 10, "c06-a-rachat-fait");
            pas("ca-a-rachat-lu", () -> {
                Map<String, String> vu = etatCasino(coin[0], nomA);
                journal("après le rachat : " + vu);
                if (!"0".equals(vu.get("jetons")) || !"1000".equals(vu.get("pieces")) || !"620".equals(vu.get("coffre"))
                        || !"0".equals(vu.get("circ"))) {
                    echec("ca-a-rachat-lu", "380 rendus au client, 0 jeton, 0 en circulation attendus : " + vu);
                }
                poser("a_rachat_fait");
            }, () -> true, 5, null);
            // 4. La roulette (lot C2) : a mise sur le 17 et sur le noir, b, gérante, voit le tapis avec son réglage.
            pas("ca-a-table", () -> {
                fermerEcran(mc);
                String c = coin[0].getX() + " 149 " + coin[0].getZ();
                journal("table : " + String.join(" | ", E2eReseau.rcon("e2ecasino table " + c),
                        E2eReseau.rcon("e2ecasino jetons " + nomA + " 65"), E2eReseau.rcon("e2ecasino tirage 17")));
                poser("a_table");
            }, () -> attendu(1.0), 5, null);
            pas("ca-a-viser3", () -> viserPoint(mc, new Vec3(coin[0].getX() + 4.5, 150.85, coin[0].getZ() + 5.5)),
                    () -> attendu(1.0), 5, null);
            pas("ca-a-ouvrir3", () -> clicDroitDuo(mc), () -> ecranTapis(mc) && attendu(2.0), 10, "c08-a-tapis");
            attendreDrapeau("ca-attente-b-tapis", "b_tapis", 120);
            pas("ca-a-mise", () -> {
                choisirJetonTapis(mc, 51);
                clicTapisDuo(mc, dev.oneforallsurvival.casino.roulette.RouletteBet.straight(17).orElseThrow());
                choisirJetonTapis(mc, 50);
                clicTapisDuo(mc, dev.oneforallsurvival.casino.roulette.RouletteBet.simple(
                        dev.oneforallsurvival.casino.roulette.RouletteBet.Kind.BLACK).orElseThrow());
            }, () -> attendu(2.0), 10, "c09-a-mises");
            pas("ca-a-mise-lue", () -> {
                Map<String, String> vu = etatCasino(coin[0], nomA);
                journal("après les mises : " + vu);
                if (!"35".equals(vu.get("jetons")) || !"30".equals(vu.get("tmoi")) || !"BETTING".equals(vu.get("tphase"))) {
                    echec("ca-a-mise-lue", "35 jetons en main, 30 sur le tapis, mises ouvertes attendus : " + vu);
                }
                poser("a_mise");
            }, () -> true, 5, null);
            attendreDrapeau("ca-attente-b-vu", "b_vu", 120);
            pas("ca-a-tirage", () -> journal("tirage : " + E2eReseau.rcon("e2ecasino hater "
                    + coin[0].getX() + " 149 " + coin[0].getZ())), () -> attendu(2.0), 10, "c10-a-resultat");
            pas("ca-a-tire-lu", () -> {
                Map<String, String> vu = etatCasino(coin[0], nomA);
                journal("après le tirage : " + vu);
                if (!"RESULT".equals(vu.get("tphase")) || !"17".equals(vu.get("tnum")) || !"35".equals(vu.get("jetons"))) {
                    echec("ca-a-tire-lu", "résultat 17 affiché, rien encore de payé (35 jetons) attendus : " + vu);
                }
                poser("a_tire");
            }, () -> true, 5, null);
            attendreDrapeau("ca-attente-b-pret-gain", "b_pret_gain", 120);
            pas("ca-a-paye-roulette", () -> journal("paiement : " + E2eReseau.rcon("e2ecasino hater "
                    + coin[0].getX() + " 149 " + coin[0].getZ())), () -> attendu(2.0), 10, "c11-a-gains");
            pas("ca-a-gain-lu", () -> {
                Map<String, String> vu = etatCasino(coin[0], nomA);
                journal("après le paiement : " + vu);
                if (!"945".equals(vu.get("jetons")) || !"1".equals(vu.get("lancers")) || !"30".equals(vu.get("mises"))
                        || !"910".equals(vu.get("payes")) || !"1".equals(vu.get("regLancers")) || !"IDLE".equals(vu.get("tphase"))) {
                    echec("ca-a-gain-lu", "945 jetons (25 sur le 17 paient 900, 5 sur le noir 10), 1 lancer, 30 misés, 910 payés : " + vu);
                }
                poser("a_paye_roulette");
            }, () -> true, 5, null);
            attendreDrapeau("ca-attente-b-registre", "b_registre", 120);
            // 5. La machine à sous (lot C6) : a tire le levier, b, gérante, voit les mêmes rouleaux et la même cagnotte.
            pas("ca6-a-machine", () -> {
                fermerEcran(mc);
                String c = coin[0].getX() + " 149 " + coin[0].getZ();
                journal("machine : " + String.join(" | ", E2eReseau.rcon("e2ecasino machine " + c),
                        E2eReseau.rcon("e2ecasino joueur " + nomA + " 0"), E2eReseau.rcon("e2ecasino jetons " + nomA + " 300"),
                        E2eReseau.rcon("e2ecasino sous plum,plum,plum")));
                mc.player.getInventory().selected = 8;
                viserPoint(mc, visee_machine(coin[0]));
                poser("a_machine");
            }, () -> attendu(1.5), 10, null);
            pas("ca6-a-ouvrir", () -> clicDroitDuo(mc), () -> ecranMachine(mc) && attendu(2.0), 10, "c15-a-machine");
            attendreDrapeau("ca6-attente-b-ouvert", "b_machine_ouverte", 120);
            pas("ca6-a-mise", () -> {
                var ecran = machineDuo(mc);
                int[] c = ecran.chipCenter(2);
                for (int i = 0; i < 4; i++) {
                    ecran.mouseClicked(c[0], c[1], 0);
                }
                ecran.pullButton().onPress();
            }, () -> attendu(1.0), 5, "c16-a-rouleaux-tournent");
            pas("ca6-a-tour-fini", () -> {}, () -> {
                Map<String, String> vu = etatCasino(coin[0], nomA);
                return "IDLE".equals(vu.get("mphase")) && "22".equals(vu.get("mcagnotte")) && attendu(2.0);
            }, 20, "c17-a-tour-perdu");
            pas("ca6-a-tour-lu", () -> {
                Map<String, String> vu = etatCasino(coin[0], nomA);
                var etat = machineDuo(mc).state();
                journal("après le tour perdu : " + vu + ", écran " + etat);
                if (!"200".equals(vu.get("jetons")) || etat.lastStaked() != 100L || etat.lastPaid() != 0L || etat.pool() != 22L) {
                    echec("ca6-a-tour-lu", "200 jetons en main, misé 100, reçu 0, cagnotte 22 attendus : " + vu + " / " + etat);
                }
                poser("a_machine_tiree");
            }, () -> true, 5, null);
            attendreDrapeau("ca6-attente-b-vu", "b_machine_vue", 120);
            pas("ca6-a-jackpot", () -> {
                E2eReseau.rcon("e2ecasino sous diamond,diamond,diamond");
                machineDuo(mc).pullButton().onPress();
            }, () -> attendu(1.0), 5, "c18-a-jackpot-lance");
            pas("ca6-a-jackpot-fini", () -> {}, () -> {
                Map<String, String> vu = etatCasino(coin[0], nomA);
                return "IDLE".equals(vu.get("mphase")) && "20".equals(vu.get("mcagnotte")) && attendu(2.0);
            }, 20, "c19-a-jackpot-paye");
            pas("ca6-a-jackpot-lu", () -> {
                Map<String, String> vu = etatCasino(coin[0], nomA);
                var etat = machineDuo(mc).state();
                journal("après le jackpot : " + vu + ", écran " + etat);
                if (!"124".equals(vu.get("jetons")) || etat.lastPaid() != 24L || etat.pool() != 20L) {
                    echec("ca6-a-jackpot-lu", "124 jetons (200 - 100 + 24 de cagnotte), reçu 24, cagnotte 20 attendus : "
                            + vu + " / " + etat);
                }
                E2eReseau.rcon("e2ecasino sous aucun");
                poser("a_machine_jackpot");
            }, () -> true, 5, null);
            attendreDrapeau("ca6-attente-b-bornes", "b_machine_bornes", 120);
            pas("ca-a-fini", () -> poser("a_fin"), () -> true, 5, null);
        } else {
            attendreDrapeau("ca-attente-achete", "a_achete", 120);
            attendreDrapeau("ca-attente-refuse", "a_refuse", 120);
            // b, gérante : l'alerte du refus est dans sa discussion (jamais seulement dans celle de a).
            pas("ca-b-alerte", () -> {}, () -> messageRecu(alerte) || TEXTES_RECUS.stream().anyMatch(t -> t.contains("Etape-Casino")),
                    10, "c07-b-alerte-lue");
            pas("ca-b-alerte-lue", () -> {
                journal("alerte reçue par la gérante : " + TEXTES_RECUS);
                poser("b_lu");
            }, () -> true, 5, null);
            attendreDrapeau("ca-attente-rachat", "a_rachat_fait", 120);
            // La roulette : b, gérante, ouvre le tapis (son réglage des mises est visible), puis lit lancer et alerte.
            attendreDrapeau("ca-attente-table", "a_table", 120);
            pas("ca-b-viser", () -> {
                fermerEcran(mc);
                mc.player.getInventory().selected = 8;
                viserPoint(mc, new Vec3(coin[0].getX() + 4.5, 150.85, coin[0].getZ() + 5.5));
            }, () -> attendu(1.0), 5, null);
            pas("ca-b-ouvrir", () -> clicDroitDuo(mc), () -> ecranTapis(mc) && attendu(2.0), 10, "c12-b-tapis-gerante");
            pas("ca-b-gerante", () -> {
                var etat = ((dev.oneforallsurvival.casino.client.RouletteScreen) mc.screen).state();
                journal("tapis de la gérante : " + etat);
                if (!etat.manage() || !etat.mine().isEmpty()) {
                    echec("ca-b-gerante", "la gérante doit voir le réglage des mises et aucune mise à elle : " + etat);
                }
                poser("b_tapis");
            }, () -> true, 5, null);
            attendreDrapeau("ca-attente-mise", "a_mise", 120);
            pas("ca-b-voit-mise", () -> {}, () -> {
                var etat = ((dev.oneforallsurvival.casino.client.RouletteScreen) mc.screen).state();
                return etat != null && etat.tableTotal() == 30 && etat.players() == 1 && etat.mine().isEmpty() && attendu(2.0);
            }, 10, "c13-b-voit-la-table");
            pas("ca-b-vu", () -> poser("b_vu"), () -> true, 5, null);
            attendreDrapeau("ca-attente-tire", "a_tire", 120);
            pas("ca-b-resultat", () -> {
                var etat = ((dev.oneforallsurvival.casino.client.RouletteScreen) mc.screen).state();
                journal("tapis de la gérante après le tirage : " + etat);
                if (etat.winning() != 17) {
                    echec("ca-b-resultat", "le 17 devait s'afficher aussi chez la gérante : " + etat);
                }
                TEXTES_RECUS.clear();
                poser("b_pret_gain");
            }, () -> true, 5, null);
            attendreDrapeau("ca-attente-paye-roulette", "a_paye_roulette", 120);
            pas("ca-b-alerte-roulette", () -> {}, () -> TEXTES_RECUS.stream().anyMatch(t -> t.contains("Etape-Casino")),
                    10, "c14-b-alerte-gain");
            pas("ca-b-registre", () -> {
                journal("alerte du gros gain reçue par la gérante : " + TEXTES_RECUS);
                Map<String, String> vu = etatCasino(coin[0], nomB);
                journal("registre lu par la gérante : " + vu);
                if (!"1".equals(vu.get("regLancers")) || !"910".equals(vu.get("payes")) || !"30".equals(vu.get("mises"))) {
                    echec("ca-b-registre", "1 lancer au registre, 30 misés, 910 payés attendus : " + vu);
                }
                poser("b_registre");
            }, () -> true, 5, null);
            // La machine à sous (lot C6) : b, gérante, ouvre la machine, voit les mêmes rouleaux et la même cagnotte, règle les bornes.
            attendreDrapeau("ca6-attente-machine", "a_machine", 120);
            pas("ca6-b-approcher", () -> {
                fermerEcran(mc);
                // b se tenait à 5,5 blocs de la machine : hors de portée du clic droit (4,5), elle s'approche.
                E2eReseau.rcon("tp " + nomB + " " + (coin[0].getX() + 3.5) + " 150 " + (coin[0].getZ() + 3.5) + " 180 5");
            }, () -> attendu(1.5), 5, null);
            pas("ca6-b-viser", () -> {
                fermerEcran(mc);
                mc.player.getInventory().selected = 8;
                viserPoint(mc, visee_machine(coin[0]));
            }, () -> attendu(1.0), 5, null);
            pas("ca6-b-ouvrir", () -> clicDroitDuo(mc), () -> ecranMachine(mc) && attendu(2.0), 10, "c20-b-machine-gerante");
            pas("ca6-b-gerante", () -> {
                var etat = machineDuo(mc).state();
                journal("machine vue par la gérante : " + etat);
                if (!etat.manage() || etat.mine() || etat.pool() != 20L || etat.spinning()) {
                    echec("ca6-b-gerante", "la gérante doit voir le réglage, la cagnotte de départ 20, un repos : " + etat);
                }
                poser("b_machine_ouverte");
            }, () -> true, 5, null);
            attendreDrapeau("ca6-attente-tiree", "a_machine_tiree", 120);
            pas("ca6-b-voit", () -> {}, () -> {
                var etat = machineDuo(mc).state();
                Map<String, String> vu = etatCasino(coin[0], nomB);
                String arrets = etat == null ? "" : etat.stops()[0] + "," + etat.stops()[1] + "," + etat.stops()[2];
                return etat != null && !etat.spinning() && etat.pool() == 22L && arrets.equals(vu.get("mstops")) && attendu(2.0);
            }, 15, "c21-b-voit-la-cagnotte");
            pas("ca6-b-vu", () -> {
                var etat = machineDuo(mc).state();
                journal("la gérante voit les mêmes rouleaux que le serveur et la cagnotte 22 : " + etat);
                poser("b_machine_vue");
            }, () -> true, 5, null);
            attendreDrapeau("ca6-attente-jackpot", "a_machine_jackpot", 120);
            pas("ca6-b-jackpot", () -> {}, () -> {
                var etat = machineDuo(mc).state();
                return etat != null && !etat.spinning() && etat.pool() == 20L && attendu(2.0);
            }, 15, "c22-b-cagnotte-repartie");
            pas("ca6-b-bornes", () -> {
                appuyerCasino(mc, 5, 1);
            }, () -> {
                Map<String, String> vu = etatCasino(coin[0], nomB);
                return "101".equals(vu.get("mmax")) && attendu(2.0);
            }, 10, "c23-b-regle-les-bornes");
            pas("ca6-b-bornes-lues", () -> {
                journal("bornes réglées par la gérante : " + etatCasino(coin[0], nomB));
                poser("b_machine_bornes");
            }, () -> true, 5, null);
            attendreDrapeau("ca-attente-fin", "a_fin", 120);
        }
        pas("ca-fin", () -> {
            if (DUO_A) {
                journal("rangement : " + E2eReseau.rcon("e2ecasino ranger " + coin[0].getX() + " 149 " + coin[0].getZ()));
            }
        }, () -> attendu(1.0), 5, null);
    }

    // --- duo-paillasse (lot M3, tâche 8) ---------------------------------------------------------------------------

    private static final ResourceLocation PLANCHETTE_ID = new ResourceLocation("hospitals", "clipboard");
    private static final ResourceLocation POCHE_ID = new ResourceLocation("hospitals", "bloodbagapositive");
    private static final ResourceLocation PLATRE_ID = new ResourceLocation("firstaid", "plaster");
    private static final ResourceLocation COPIE_ID = new ResourceLocation("oneforallsurvival", "medical_copy");
    private static final ResourceLocation CUIVRE_ID = new ResourceLocation("oneforallsurvival", "copper_coin");
    /** Les paquets « ouvrir un dossier » reçus par ce client, comptés sur le fil avant tout traitement. */
    private static final java.util.concurrent.atomic.AtomicInteger DOSSIERS_RECUS =
            new java.util.concurrent.atomic.AtomicInteger();

    private static void ecouterLesOctets(Minecraft mc) {
        var tuyau = mc.getConnection().getConnection().channel().pipeline();
        tuyau.addBefore("packet_handler", "essai-m3", new io.netty.channel.ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(io.netty.channel.ChannelHandlerContext ctx, Object message) throws Exception {
                if (message instanceof net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket p
                        && p.getIdentifier().equals(dev.oneforallsurvival.bench.BenchNetwork.CHANNEL_ID)) {
                    var octets = p.getData();
                    if (octets.isReadable()
                            && octets.getByte(octets.readerIndex()) == dev.oneforallsurvival.bench.BenchNetwork.ID_RECORD_OPEN) {
                        DOSSIERS_RECUS.incrementAndGet();
                    }
                    octets.release();
                }
                super.channelRead(ctx, message);
            }
        });
    }

    @Nullable
    private static dev.oneforallsurvival.medical.record.client.RecordScreen ecranDossier(Minecraft mc) {
        return mc.screen instanceof dev.oneforallsurvival.medical.record.client.RecordScreen e ? e : null;
    }

    private static String texteDossier(Minecraft mc) {
        var e = ecranDossier(mc);
        return e == null ? "" : e.rows().stream().map(r -> r.text()).collect(java.util.stream.Collectors.joining(" "));
    }

    private static void viserLAutre(Minecraft mc) {
        var o = lAutre(mc);
        if (o != null) {
            viserPoint(mc, o.getBoundingBox().getCenter().add(0, 0.2, 0));
        }
    }

    /** L'objet dans la barre : s'il est dans le sac, il y est amené par un vrai échange de cases. */
    private static boolean enMain(Minecraft mc, ResourceLocation id, int caseBarre) {
        if (tenirDuo(mc, id)) {
            return true;
        }
        Item objet = ForgeRegistries.ITEMS.getValue(id);
        for (int i = 9; i < 36; i++) {
            if (mc.player.getInventory().getItem(i).is(objet)) {
                mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, i, caseBarre,
                        net.minecraft.world.inventory.ClickType.SWAP, mc.player);
                mc.player.getInventory().selected = caseBarre;
                return true;
            }
        }
        return false;
    }

    private static void fermerEcran(Minecraft mc) {
        if (mc.player.containerMenu != mc.player.inventoryMenu) {
            mc.player.closeContainer();
        }
        mc.setScreen(null);
    }

    private static boolean messageRecu(String cle) {
        return barreRecue(cle) || CHAT_RECU.contains(cle);
    }

    private static void viderMessages() {
        BARRES_RECUES.clear();
        CHAT_RECU.clear();
    }

    private static void cliquerElement(Minecraft mc, String id) {
        if (!(mc.screen instanceof dev.oneforallsurvival.economy.client.TradeScreen e)) {
            echec("echange", "écran d'échange absent : " + mc.screen);
            return;
        }
        int[] p = e.elementCenter(id).orElseThrow();
        e.mouseClicked(p[0], p[1], 0);
    }

    /**
     * Mode {@code duo-paillasse} (lot M3, tâche 8), serveur dédié AVEC le pack ({@code deux-clients.ps1 -AvecPack}) : a
     * (Robin, citoyen) et b (Maëlle, médecin), sans droits. b fabrique un pansement à la paillasse (clic droit sur le
     * bloc, clics de l'écran, prise au stock) et le vend à a par l'échange du mod ; a le pose sur b ; b ouvre son dossier
     * avec la planchette d'Hospitals et y lit le premier secours. a est refusé à la paillasse, au dossier de b (aucun
     * paquet de dossier sur le fil) et à la poche de sang. a mis à terre puis relevé par b au défibrillateur : b lit son
     * dossier, y écrit, lui remet une copie qu'a lit. Chaque attente de l'autre passe par un drapeau.
     */
    private static void composerDuoPaillasse(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        BlockPos[] banc = new BlockPos[1];
        pas("pp-pret", () -> {
            journal("duo-paillasse : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            ecouterLesOctets(mc);
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("pp-attente-b", "b_pret", 400);
            pas("pp-scene", () -> {
                BlockPos o = mc.player.blockPosition();
                int x = o.getX();
                int z = o.getZ();
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("deop " + nomA), E2eReseau.rcon("deop " + nomB),
                        E2eReseau.rcon("difficulty peaceful"), E2eReseau.rcon("gamerule naturalRegeneration false"),
                        E2eReseau.rcon("gamerule doMobSpawning false"), E2eReseau.rcon("time set noon"),
                        E2eReseau.rcon("weather clear"), E2eReseau.rcon("e2eaterre ranger"),
                        // Le point d'apparition au loin : sa protection refuserait le clic d'un joueur sans droits sur la paillasse.
                        E2eReseau.rcon("setworldspawn " + (x + 500) + " 150 " + z),
                        E2eReseau.rcon("fill " + (x - 5) + " 149 " + (z - 4) + " " + (x + 6) + " 149 " + (z + 4) + " minecraft:smooth_stone"),
                        E2eReseau.rcon("fill " + (x - 5) + " 150 " + (z - 4) + " " + (x + 6) + " 153 " + (z + 4) + " minecraft:air"),
                        E2eReseau.rcon("setblock " + (x + 4) + " 150 " + z + " oneforallsurvival:doctor_bench"),
                        E2eReseau.rcon("gamemode survival " + nomA), E2eReseau.rcon("gamemode survival " + nomB),
                        E2eReseau.rcon("tp " + nomA + " " + (x + 0.5) + " 150 " + (z + 0.5) + " -90 5"),
                        E2eReseau.rcon("tp " + nomB + " " + (x + 2.5) + " 150 " + (z + 0.5) + " -90 5"),
                        E2eReseau.rcon("role set " + nomA + " citoyen"), E2eReseau.rcon("role set " + nomB + " medecin"),
                        E2eReseau.rcon("clear " + nomA), E2eReseau.rcon("clear " + nomB),
                        E2eReseau.rcon("give " + nomB + " hospitals:clipboard 1"),
                        E2eReseau.rcon("give " + nomB + " oneforallsurvival:defibrillator{energy:3000} 1"),
                        E2eReseau.rcon("give " + nomB + " minecraft:string 8"),
                        E2eReseau.rcon("give " + nomB + " minecraft:white_wool 8"),
                        E2eReseau.rcon("give " + nomA + " hospitals:clipboard 1"),
                        E2eReseau.rcon("give " + nomA + " hospitals:bloodbagapositive 1"),
                        E2eReseau.rcon("give " + nomA + " oneforallsurvival:copper_coin 20"),
                        E2eReseau.rcon("e2esoins soigner " + nomA), E2eReseau.rcon("e2esoins soigner " + nomB),
                        E2eReseau.rcon("e2esoins poser " + nomB + " LEFT_ARM 1"));
                journal("scène : " + noteServeur);
            }, () -> attendu(2.0), 20, null);
            pas("pp-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        } else {
            attendreDrapeau("pp-attente-scene", "a_scene", 400);
        }
        releveDuo("duo-protocole", "e2etel protocole", PROTOCOLE_DU_BANC);
        pas("pp-depart", () -> {
            Map<String, String> lu = rconLu("e2esoins parties " + moi);
            journal("départ : " + lu);
            List<String> ecarts = TelephoneBilan.ecarts(lu, Map.of("op", "false", "role", DUO_A ? "citoyen" : "medecin"));
            if (!ecarts.isEmpty()) {
                echec("pp-depart", String.join(" ; ", ecarts));
            }
            // Le bloc de la paillasse, retrouvé autour du joueur.
            BlockPos o = mc.player.blockPosition();
            for (BlockPos p : BlockPos.betweenClosed(o.offset(-6, 0, -2), o.offset(6, 0, 2))) {
                if (BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(p).getBlock()).getPath().equals("doctor_bench")) {
                    banc[0] = p.immutable();
                }
            }
            if (banc[0] == null) {
                echec("pp-depart", "paillasse introuvable");
            }
        }, () -> attendu(1.0), 8, DUO_A ? "p00-a-scene" : null);

        // 1. b fabrique le pansement à la paillasse.
        if (!DUO_A) {
            pas("pp-b-viser-banc", () -> {
                mc.player.getInventory().selected = 8;
                viserPoint(mc, banc[0].getCenter().add(0, 0.2, 0));
            }, () -> attendu(1.0), 5, null);
            pas("pp-b-ouvrir-banc", () -> clicDroitDuo(mc), () -> mc.screen instanceof dev.oneforallsurvival.bench.client.BenchScreen
                    && !dev.oneforallsurvival.bench.client.BenchClientState.catalog().isEmpty() && attendu(1.0), 10,
                    "p01-b-paillasse");
            pas("pp-b-choisir", () -> {
                var e = (dev.oneforallsurvival.bench.client.BenchScreen) mc.screen;
                var recette = dev.oneforallsurvival.bench.client.BenchClientState.catalog().stream()
                        .filter(r -> BuiltInRegistries.ITEM.getKey(r.result().getItem()).equals(PLATRE_ID)).findFirst()
                        .orElseThrow();
                journal("paillasse de b : " + dev.oneforallsurvival.bench.client.BenchClientState.catalog().size()
                        + " recettes, commande " + recette.id());
                e.selectById(recette.id());
                e.setQuantity(1);
            }, () -> attendu(0.8), 5, null);
            pas("pp-b-fabriquer", () -> {
                var e = (dev.oneforallsurvival.bench.client.BenchScreen) mc.screen;
                int[] p = e.hoverPoint("crafter");
                e.mouseClicked(p[0], p[1], 0);
            }, () -> !dev.oneforallsurvival.bench.client.BenchClientState.queue().isEmpty(), 8, "p02-b-file");
            pas("pp-b-file-finie", () -> {}, () -> dev.oneforallsurvival.bench.client.BenchClientState.queue().isEmpty()
                    && attendu(1.0), 120, null);
            pas("pp-b-stock", () -> {
                var e = (dev.oneforallsurvival.bench.client.BenchScreen) mc.screen;
                int[] p = e.hoverPoint("stock");
                e.mouseClicked(p[0], p[1], 0);
            }, () -> mc.screen instanceof dev.oneforallsurvival.bench.client.BenchStockScreen && attendu(1.0), 8,
                    "p03-b-stock");
            pas("pp-b-prendre", () -> {
                var e = (dev.oneforallsurvival.bench.client.BenchStockScreen) mc.screen;
                mc.gameMode.handleInventoryMouseClick(e.getMenu().containerId, 0, 0,
                        net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
            }, () -> compteDuo(mc, PLATRE_ID) == 1 && attendu(1.0), 8, null);
            pas("pp-b-fabrique", () -> {
                fermerEcran(mc);
                journal("b a fabriqué et pris : pansements " + compteDuo(mc, PLATRE_ID));
                mc.player.connection.sendCommand("trade " + nomA);
                poser("b_trade");
            }, () -> true, 5, null);
        } else {
            attendreDrapeau("pp-attente-trade", "b_trade", 240);
            pas("pp-a-accepte", () -> mc.player.connection.sendCommand("trade accept " + nomB), () -> true, 5, null);
        }

        // 2. L'échange : le pansement de b contre dix pièces de a, chaque confirmation par son bouton.
        pas("pp-echange-ouvert", () -> {}, () -> mc.screen instanceof dev.oneforallsurvival.economy.client.TradeScreen
                && attendu(1.0), 20, null);
        if (!DUO_A) {
            pas("pp-b-offre", () -> {
                var e = (dev.oneforallsurvival.economy.client.TradeScreen) mc.screen;
                var objet = ForgeRegistries.ITEMS.getValue(PLATRE_ID);
                for (var slot : e.getMenu().slots) {
                    if (slot.index >= dev.oneforallsurvival.economy.trade.TradeMenu.INVENTORY_START && slot.getItem().is(objet)) {
                        mc.gameMode.handleInventoryMouseClick(e.getMenu().containerId, slot.index, 0,
                                net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
                        return;
                    }
                }
                echec("pp-b-offre", "pansement absent de l'échange");
            }, () -> attendu(1.0), 5, null);
            pas("pp-b-offert", () -> poser("b_offert"), () -> true, 5, null);
            attendreDrapeau("pp-attente-pieces", "a_pieces", 60);
            pas("pp-b-confirme", () -> cliquerElement(mc, "confirm"), () -> attendu(1.5), 5, "p04-b-echange");
            pas("pp-b-confirme-pose", () -> poser("b_confirme"), () -> true, 5, null);
        } else {
            attendreDrapeau("pp-attente-offert", "b_offert", 60);
            pas("pp-a-pieces", () -> cliquerElement(mc, "coins.copper.10"), () -> attendu(1.5), 5, null);
            pas("pp-a-pieces-posees", () -> poser("a_pieces"), () -> true, 5, null);
            attendreDrapeau("pp-attente-confirme", "b_confirme", 60);
            pas("pp-a-confirme", () -> cliquerElement(mc, "confirm"), () -> attendu(1.0), 5, null);
        }
        pas("pp-echange-fait", () -> {}, () -> !(mc.screen instanceof dev.oneforallsurvival.economy.client.TradeScreen)
                && attendu(1.5), 20, null);
        pas("pp-echange-releve", () -> {
            int platres = compteDuo(mc, PLATRE_ID);
            int cuivre = compteDuo(mc, CUIVRE_ID);
            journal("après l'échange : pansements " + platres + ", pièces de cuivre " + cuivre);
            if (platres != (DUO_A ? 1 : 0) || cuivre != 10) {
                echec("pp-echange-releve", "pansements " + platres + ", cuivre " + cuivre);
            }
            fermerEcran(mc);
        }, () -> true, 5, null);

        // 3. a pose sur b le pansement acheté ; b le lit à son dossier.
        if (DUO_A) {
            pas("pp-a-prendre-platre", () -> {
                if (!enMain(mc, PLATRE_ID, 3)) {
                    echec("pp-a-prendre-platre", "pas de pansement");
                }
            }, () -> attendu(1.0), 5, null);
            viserDuo(mc, "pp-a-viser", PLATRE_ID);
            pas("pp-a-clic", () -> clicDroitDuo(mc), () -> soinSurLAutre(mc) && attendu(0.5), 8, "p05-a-soin-de-b");
            pas("pp-a-choix", () -> cliquerPartie(mc, ichttt.mods.firstaid.api.enums.EnumPlayerPart.LEFT_ARM),
                    () -> ecranSoin(mc) == null && compteDuo(mc, PLATRE_ID) == 0 && attendu(1.5), 20, null);
            pas("pp-a-pose", () -> {
                mc.options.keyShift.setDown(false);
                poser("a_pose");
            }, () -> true, 5, null);
        } else {
            attendreDrapeau("pp-attente-pose", "a_pose", 60);
            pas("pp-b-bras", () -> {}, () -> attendu(1.0), 5, null);
            pas("pp-b-bras-lu", () -> {
                float bras = partieClient(mc, "LEFT_ARM");
                journal("bras gauche de b après le pansement de a : " + bras);
                if (!(bras > 1.01f)) {
                    echec("pp-b-bras-lu", "bras " + bras);
                }
                tenirDuo(mc, PLANCHETTE_ID);
                mc.player.setXRot(-80f);
                viderMessages();
            }, () -> true, 5, null);
            pas("pp-b-ouvrir-le-sien", () -> clicDroitDuo(mc), () -> ecranDossier(mc) != null && attendu(1.0), 10,
                    "p06-b-son-dossier");
            pas("pp-b-son-dossier", () -> {
                var e = ecranDossier(mc);
                String lignes = texteDossier(mc);
                String tout = e.rows().toString();
                journal("dossier de b (planchette d'Hospitals) : " + tout + " ; paquets « ouvrir » reçus " + DOSSIERS_RECUS.get());
                if (!e.page().self() || !lignes.contains("Premier secours") || !tout.contains(nomA) || DOSSIERS_RECUS.get() < 1) {
                    echec("pp-b-son-dossier", tout + " ; paquets " + DOSSIERS_RECUS.get());
                }
                fermerEcran(mc);
                poser("b_dossier");
            }, () -> true, 5, null);
        }

        // 4. a, citoyen : paillasse, dossier de b et poche de sang, refusés.
        if (DUO_A) {
            attendreDrapeau("pp-attente-dossier", "b_dossier", 60);
            pas("pp-a-viser-banc", () -> {
                mc.player.getInventory().selected = 8;
                E2eReseau.rcon("tp " + nomA + " " + (banc[0].getX() - 1.0) + " 150 " + (banc[0].getZ() + 0.5));
            }, () -> attendu(1.5), 5, null);
            pas("pp-a-viser-banc-2", () -> {
                viderMessages();
                viserPoint(mc, banc[0].getCenter().add(0, 0.2, 0));
            }, () -> attendu(1.0), 5, null);
            pas("pp-a-clic-banc", () -> clicDroitDuo(mc),
                    () -> messageRecu(dev.oneforallsurvival.bench.BenchKind.DOCTOR.roleOnlyKey()) && attendu(1.0), 8,
                    "p07-a-paillasse-refusee");
            pas("pp-a-banc-refuse", () -> {
                journal("paillasse : écran " + mc.screen + " après le refus");
                if (mc.screen != null) {
                    echec("pp-a-banc-refuse", "écran " + mc.screen);
                }
                E2eReseau.rcon("tp " + nomA + " " + (banc[0].getX() - 3.5) + " 150 " + (banc[0].getZ() + 0.5));
            }, () -> attendu(1.5), 5, null);
            pas("pp-a-viser-b-planchette", () -> {
                viderMessages();
                tenirDuo(mc, PLANCHETTE_ID);
                viserLAutre(mc);
            }, () -> attendu(1.0), 5, null);
            pas("pp-a-clic-dossier", () -> clicDroitDuo(mc),
                    () -> messageRecu("message.oneforallsurvival.record.doctor_only") && attendu(2.0), 8,
                    "p08-a-dossier-refuse");
            pas("pp-a-dossier-refuse", () -> {
                journal("dossier de b par a : écran " + mc.screen + ", paquets « ouvrir » sur le fil " + DOSSIERS_RECUS.get());
                if (mc.screen != null || DOSSIERS_RECUS.get() != 0) {
                    echec("pp-a-dossier-refuse", "écran " + mc.screen + ", paquets " + DOSSIERS_RECUS.get());
                }
                viderMessages();
                tenirDuo(mc, POCHE_ID);
                viserLAutre(mc);
            }, () -> attendu(1.0), 5, null);
            pas("pp-a-clic-poche", () -> clicDroitDuo(mc),
                    () -> messageRecu(dev.oneforallsurvival.role.RoleGate.DOCTOR_ONLY_KEY) && attendu(1.0), 8,
                    "p09-a-poche-refusee");
            pas("pp-a-poche", () -> {
                var poche = mc.player.getMainHandItem();
                String nom = poche.getHoverName().getString();
                String infobulle = poche.getTooltipLines(mc.player, net.minecraft.world.item.TooltipFlag.NORMAL).stream()
                        .map(c -> c.getString()).toList().toString();
                journal("poche de a : « " + nom + " », infobulle " + infobulle + ", reste " + poche.getCount());
                if (poche.getCount() != 1 || (nom + infobulle).matches("(?s).*(O\\+|O-|A\\+|A-|B\\+|B-|AB).*")) {
                    echec("pp-a-poche", nom + " " + infobulle);
                }
                poser("a_refus");
            }, () -> true, 5, null);
        } else {
            attendreDrapeau("pp-attente-refus", "a_refus", 120);
        }

        // 5. a mis à terre par un joueur d'essai, relevé par b au défibrillateur.
        if (DUO_A) {
            pas("pp-a-coup", () -> {
                E2eReseau.rcon("e2eaterre figurant " + AGRESSEUR_DUO + " " + (mc.player.getX() - 1.0) + " " + mc.player.getY()
                        + " " + (mc.player.getZ() - 2.0) + " false");
                journal("coup : " + E2eReseau.rcon("e2eaterre frapper " + moi + " 1000 1"));
            }, () -> mc.player.hasEffect(dev.oneforallsurvival.medical.MedicalRegistry.DOWNED.get()) && attendu(1.5), 10, null);
            pas("pp-a-aterre", () -> {
                E2eReseau.rcon("e2eaterre ranger");
                poser("a_aterre");
            }, () -> true, 5, "p10-a-a-terre");
            attendreDrapeau("pp-attente-releve", "b_releve", 200);
            pas("pp-a-releve", () -> {
                boolean aTerre = mc.player.hasEffect(dev.oneforallsurvival.medical.MedicalRegistry.DOWNED.get());
                journal("a relevé : à terre " + aTerre);
                if (aTerre) {
                    echec("pp-a-releve", "toujours à terre");
                }
                poser("a_debout");
            }, () -> attendu(1.5), 5, null);
        } else {
            attendreDrapeau("pp-attente-aterre", "a_aterre", 60);
            pas("pp-b-approche", () -> journal("approche : " + E2eReseau.rcon("execute at " + nomA + " run tp " + nomB
                    + " ~1.5 ~ ~")), () -> attendu(1.5), 5, null);
            pas("pp-b-viser-defib", () -> {
                tenirDuo(mc, DEFIB_ID);
                mc.options.keyShift.setDown(true);
                var o = lAutre(mc);
                if (o != null) {
                    viserPoint(mc, o.getBoundingBox().getCenter());
                }
            }, () -> attendu(1.0), 5, null);
            pas("pp-b-choc", () -> clicDroitDuo(mc), () -> attendu(3.0), 8, "p11-b-choc");
            pas("pp-b-releve", () -> {
                mc.options.keyShift.setDown(false);
                Map<String, String> lu = rconLu("e2eaterre etat " + nomA);
                journal("après le choc : " + lu);
                List<String> ecarts = TelephoneBilan.ecarts(lu, Map.of("aterre", "false", "vivant", "true"));
                if (!ecarts.isEmpty()) {
                    echec("pp-b-releve", String.join(" ; ", ecarts));
                }
                poser("b_releve");
            }, () -> true, 5, null);
            attendreDrapeau("pp-attente-debout", "a_debout", 60);
        }

        // 6. b ouvre le dossier de a, y écrit, lui remet une copie ; a la lit.
        if (!DUO_A) {
            pas("pp-b-approche-2", () -> E2eReseau.rcon("execute at " + nomA + " run tp " + nomB + " ~2 ~ ~"),
                    () -> attendu(1.5), 5, null);
            pas("pp-b-viser-a", () -> {
                tenirDuo(mc, PLANCHETTE_ID);
                viserLAutre(mc);
            }, () -> attendu(1.0), 5, null);
            pas("pp-b-ouvrir-dossier-a", () -> clicDroitDuo(mc), () -> ecranDossier(mc) != null && attendu(1.0), 10, null);
            pas("pp-b-note", () -> {
                var e = ecranDossier(mc);
                for (char c : "Choc reçu, à surveiller.".toCharArray()) {
                    e.charTyped(c, 0);
                }
                var bouton = e.layout().add();
                e.mouseClicked(bouton.x() + bouton.w() / 2.0, bouton.y() + bouton.h() / 2.0, 0);
            }, () -> texteDossier(mc).contains("surveiller") && attendu(1.0), 10, "p12-b-dossier-de-a");
            pas("pp-b-lignes", () -> {
                var e = ecranDossier(mc);
                String lignes = texteDossier(mc);
                String tout = e.rows().toString();
                journal("dossier de a lu par b : " + tout);
                if (e.page().self() || !lignes.contains("Mis à terre") || !lignes.contains("défibrillateur")
                        || !tout.contains(nomB) || tout.contains(AGRESSEUR_DUO)) {
                    echec("pp-b-lignes", tout);
                }
                var bouton = e.layout().copy();
                e.mouseClicked(bouton.x() + bouton.w() / 2.0, bouton.y() + bouton.h() / 2.0, 0);
            }, () -> attendu(2.0), 8, "p13-b-copie-remise");
            pas("pp-b-copie-posee", () -> {
                fermerEcran(mc);
                poser("b_copie");
            }, () -> true, 5, null);
            attendreDrapeau("pp-attente-copie-lue", "a_copie", 120);
        } else {
            attendreDrapeau("pp-attente-copie", "b_copie", 200);
            pas("pp-a-copie", () -> {
                if (!enMain(mc, COPIE_ID, 5)) {
                    echec("pp-a-copie", "pas de copie dans le sac");
                }
                // Regard en l'air : le clic ne tombe ni sur un bloc ni sur b.
                mc.player.setXRot(-80f);
            }, () -> attendu(1.5), 8, null);
            pas("pp-a-lire", () -> clicDroitDuo(mc), () -> ecranDossier(mc) != null && attendu(1.0), 10, "p14-a-copie-lue");
            pas("pp-a-copie-lue", () -> {
                String tout = ecranDossier(mc).rows().toString();
                String lignes = texteDossier(mc);
                journal("copie lue par a : " + tout + " ; paquets « ouvrir » sur le fil " + DOSSIERS_RECUS.get());
                if (!lignes.contains("surveiller") || !lignes.contains("Mis à terre") || tout.contains(AGRESSEUR_DUO)
                        || DOSSIERS_RECUS.get() != 0) {
                    echec("pp-a-copie-lue", tout + " ; paquets " + DOSSIERS_RECUS.get());
                }
                fermerEcran(mc);
                poser("a_copie");
            }, () -> true, 5, null);
        }
        pas("pp-fin", () -> poser(ROLE + "_fin"), () -> true, 5, null);
        attendreDrapeau("pp-attente-fin-autre", autreRole() + "_fin", 200);
    }

    private static long t0Ns;
    private static long tRoleNs;
    private static long tVideNs;
    private static long tFinNs;
    private static boolean abattu;
    private static final String ALERTE_CLE = "message.oneforallsurvival.downed.alert";
    private static final String RELEVE_CLE = "message.oneforallsurvival.downed.revived";

    private static double depuisNs(long ns) {
        return (System.nanoTime() - ns) / 1e9;
    }

    private static java.util.Optional<dev.oneforallsurvival.medical.DownedMarkersPacket.Marker> repereDe(String nom) {
        return dev.oneforallsurvival.medical.client.DownedMarkersClient.markers().stream()
                .filter(m -> m.name().equals(nom)).findFirst();
    }

    /** Ticks restants à terre selon le serveur, en secondes ({@code -1} si le serveur ne le dit pas). */
    private static double restantServeur(String nom) {
        String r = rconLu("e2eaterre etat " + nom).get("restant");
        return r == null ? -1.0 : Integer.parseInt(r) / 20.0;
    }

    /**
     * Mode {@code duo-aterre-reel} (lot M2, tâche 11), serveur dédié sans le pack, AUCUN raccourci de délai : a (Robin,
     * citoyen) et b (Maëlle, médecin). b frappe a d'un vrai coup d'épée : a est à terre, b lit l'alerte et voit le repère
     * (a n'en reçoit aucun). Une vingtaine de secondes plus tard, le rôle de médecin est retiré à b : son repère disparaît
     * (3 s au plus), il ne reçoit plus d'alerte (un autre joueur est mis à terre), puis le rôle lui est rendu et le repère
     * revient. Personne ne relève a : le temps restant lu au client (bandeau) est comparé à celui du serveur à 60, 120,
     * 180 et 240 s ; à 5 minutes réelles a se relève seul (garde-fou), convalescent, le repère de b disparaît.
     */
    private static void composerDuoATerreReel(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        pas("dr-pret", () -> {
            journal("duo-aterre-reel : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("dr-attente-b", "b_pret", 300);
            pas("dr-scene", () -> {
                BlockPos o = mc.player.blockPosition();
                int x = o.getX();
                int z = o.getZ();
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("deop " + nomA), E2eReseau.rcon("deop " + nomB),
                        E2eReseau.rcon("difficulty easy"), E2eReseau.rcon("setworldspawn " + (x + 3000) + " 150 " + (z + 3000)), // la protection du point d'apparition refuse levier et lit aux joueurs sans droits
                        E2eReseau.rcon("gamerule naturalRegeneration false"),
                        E2eReseau.rcon("gamerule doMobSpawning false"), E2eReseau.rcon("gamerule doDaylightCycle false"),
                        E2eReseau.rcon("time set noon"), E2eReseau.rcon("weather clear"), E2eReseau.rcon("e2eaterre ranger"),
                        E2eReseau.rcon("fill " + (x - 6) + " 149 " + (z - 6) + " " + (x + 8) + " 149 " + (z + 6) + " minecraft:smooth_stone"),
                        E2eReseau.rcon("fill " + (x - 6) + " 150 " + (z - 6) + " " + (x + 8) + " 156 " + (z + 6) + " minecraft:air"),
                        E2eReseau.rcon("gamemode survival " + nomA), E2eReseau.rcon("gamemode survival " + nomB),
                        E2eReseau.rcon("role set " + nomA + " citoyen"), E2eReseau.rcon("role set " + nomB + " medecin"),
                        E2eReseau.rcon("clear " + nomA), E2eReseau.rcon("clear " + nomB),
                        E2eReseau.rcon("give " + nomB + " minecraft:iron_sword 1"),
                        E2eReseau.rcon("e2esoins soigner " + nomA), E2eReseau.rcon("e2esoins soigner " + nomB),
                        E2eReseau.rcon("e2esoins plancher " + nomA), // blessé : un coup d'épée est mortel
                        E2eReseau.rcon("tp " + nomA + " " + (x + 0.5) + " 150 " + (z + 0.5) + " -90 5"),
                        E2eReseau.rcon("tp " + nomB + " " + (x + 2.0) + " 150 " + (z + 0.5) + " 90 5"));
                journal("scène : " + noteServeur);
                cx = x;
                cz = z;
            }, () -> attendu(2.0), 15, null);
            pas("dr-scene-posee", () -> {
                CHAT_RECU.clear();
                poser("a_scene");
            }, () -> true, 5, null);
        } else {
            attendreDrapeau("dr-attente-scene", "a_scene", 300);
            pas("dr-b-chat-vide", () -> CHAT_RECU.clear(), () -> true, 2, null);
        }

        // ---- 1. Le coup réel de b ----
        if (DUO_A) {
            pas("dr-a-attente-coup", () -> journal("a attend le coup de b"), () -> {
                if (aTerreClient(mc)) {
                    t0Ns = System.nanoTime();
                    return true;
                }
                return false;
            }, 60, null);
            pas("dr-a-aterre-debut", () -> {
                Map<String, String> lu = rconLu("e2eaterre etat " + moi);
                journal("à terre : " + vuDeSoi(mc) + " ; serveur " + lu);
                List<String> ecarts = new ArrayList<>(TelephoneBilan.ecarts(lu, Map.of("aterre", "true", "vivant", "true",
                        "effet", "true", "pose", "SWIMMING", "op", "false")));
                double restant = restantClient(mc);
                if (restant < 295.0 || restant > 300.5) {
                    ecarts.add(String.format(Locale.ROOT, "bandeau %.1f s au départ (attendu 295 à 300)", restant));
                }
                if (!dev.oneforallsurvival.medical.client.DownedMarkersClient.markers().isEmpty()) {
                    ecarts.add("a, citoyen, a reçu un repère");
                }
                if (CHAT_RECU.contains(ALERTE_CLE)) {
                    ecarts.add("a, la victime, a reçu la ligne d'alerte");
                }
                if (!ecarts.isEmpty()) {
                    echec("dr-a-aterre-debut", String.join(" ; ", ecarts));
                }
                poser("a_aterre");
            }, () -> attendu(1.0), 5, "dr01-a-a-terre-debut");
        } else {
            for (int k = 1; k <= 3; k++) {
                final int essai = k;
                pas("dr-b-coup-" + k, () -> {
                    Map<String, String> lu = rconLu("e2eaterre etat " + nomA);
                    if ("true".equals(lu.get("aterre"))) {
                        abattu = true;
                        return;
                    }
                    tenirDuo(mc, new ResourceLocation("minecraft", "iron_sword"));
                    viserLAutreAuCentre(mc);
                    journal("b vise (essai " + essai + ") : " + mc.hitResult);
                    attaquerDuo(mc);
                }, () -> attendu(1.2), 6, null);
            }
            pas("dr-b-coup-verifie", () -> {
                Map<String, String> lu = rconLu("e2eaterre etat " + nomA);
                journal("après les coups réels de b : a " + lu);
                if (!"true".equals(lu.get("aterre"))) {
                    echec("dr-b-coup-verifie", "aucun coup réel de b n'a mis a à terre : " + lu);
                }
            }, () -> true, 5, null);
            pas("dr-b-alerte", () -> journal("b attend l'alerte et le repère"), () -> {
                if (CHAT_RECU.contains(ALERTE_CLE) && repereDe(nomA).isPresent()) {
                    t0Ns = System.nanoTime();
                    return true;
                }
                return false;
            }, 15, null);
            pas("dr-b-alerte-lue", () -> {
                var m = repereDe(nomA).orElseThrow();
                journal(String.format(Locale.ROOT, "alerte reçue (clé %s) ; repère de %s en (%.1f ; %.1f ; %.1f), %d s restantes", ALERTE_CLE,
                        m.name(), m.x(), m.y(), m.z(), m.secondsLeft()));
                if (m.secondsLeft() < 295 || m.secondsLeft() > 300) {
                    echec("dr-b-alerte-lue", "temps du repère " + m.secondsLeft() + " s au départ");
                }
            }, () -> attendu(1.0), 5, "dr02-b-repere-debut");
        }

        // ---- 2. Le médecin perd son rôle en cours de route ----
        if (DUO_A) {
            attendreDrapeau("dr-a-attente-role", "b_role_fin", 120);
        } else {
            pas("dr-b-role-attente", () -> journal("b attend 15 s avant de perdre son rôle"), () -> depuisNs(t0Ns) >= 15.0, 25, null);
            pas("dr-b-role-retire", () -> {
                CHAT_RECU.clear();
                tRoleNs = System.nanoTime();
                tVideNs = 0;
                journal("rôle retiré à b : " + E2eReseau.rcon("role set " + nomB + " citoyen"));
            }, () -> {
                if (dev.oneforallsurvival.medical.client.DownedMarkersClient.markers().isEmpty()) {
                    tVideNs = System.nanoTime();
                    return true;
                }
                return false;
            }, 12, null);
            pas("dr-b-role-lu", () -> {
                double s = (tVideNs - tRoleNs) / 1e9;
                journal(String.format(Locale.ROOT, "le repère a disparu du client de b %.2f s après le retrait du rôle", s));
                if (s > 4.5) {
                    echec("dr-b-role-lu", String.format(Locale.ROOT, "repère disparu après %.2f s (attendu 4,5 s au plus)", s));
                }
            }, () -> attendu(0.5), 5, "dr03-b-sans-repere");
            pas("dr-b-sans-role-victime", () -> {
                journal("figurant : " + E2eReseau.rcon("e2eaterre figurant " + AGRESSEUR_DUO + " " + (cx + 5.5) + " 150 " + (cz + 3.5) + " false"));
                journal("coup : " + E2eReseau.rcon("e2eaterre frapper " + AGRESSEUR_DUO + " 1000 1"));
            }, () -> attendu(3.5), 8, null);
            pas("dr-b-sans-role-verifie", () -> {
                Map<String, String> lu = rconLu("e2eaterre etat " + AGRESSEUR_DUO);
                journal("le figurant, après le coup : " + lu + " ; clés reçues par b : " + CHAT_RECU + " ; repères de b : "
                        + dev.oneforallsurvival.medical.client.DownedMarkersClient.markers().size());
                List<String> ecarts = new ArrayList<>();
                if (!"true".equals(lu.get("aterre"))) {
                    ecarts.add("le figurant n'est pas à terre : le contrôle ne prouverait rien");
                }
                if (CHAT_RECU.contains(ALERTE_CLE)) {
                    ecarts.add("b, sans rôle, a reçu une ligne d'alerte");
                }
                if (!dev.oneforallsurvival.medical.client.DownedMarkersClient.markers().isEmpty()) {
                    ecarts.add("b, sans rôle, a reçu un repère");
                }
                if (!ecarts.isEmpty()) {
                    echec("dr-b-sans-role-verifie", String.join(" ; ", ecarts));
                }
            }, () -> true, 5, null);
            pas("dr-b-role-rendu", () -> {
                E2eReseau.rcon("e2eaterre ranger");
                tRoleNs = System.nanoTime();
                journal("rôle rendu à b : " + E2eReseau.rcon("role set " + nomB + " medecin"));
            }, () -> {
                if (repereDe(nomA).isPresent()) {
                    tVideNs = System.nanoTime();
                    return true;
                }
                return false;
            }, 10, null);
            pas("dr-b-role-rendu-lu", () -> journal(String.format(Locale.ROOT,
                    "le repère de a est revenu chez b %.2f s après le retour du rôle", (tVideNs - tRoleNs) / 1e9)),
                    () -> attendu(0.5), 5, "dr04-b-repere-revenu");
            pas("dr-b-role-fini", () -> poser("b_role_fin"), () -> true, 5, null);
        }

        // ---- 3. Personne ne le relève : le bandeau suit le serveur ----
        for (int minute = 1; minute <= 4; minute++) {
            final int seuil = minute * 60;
            if (DUO_A) {
                pas("dr-a-suivi-" + seuil, () -> journal("a attend " + seuil + " s à terre"), () -> depuisNs(t0Ns) >= seuil, 80, null);
                pas("dr-a-suivi-" + seuil + "-lu", () -> {
                    double client = restantClient(mc);
                    Map<String, String> lu = rconLu("e2eaterre etat " + moi);
                    double serveur = lu.containsKey("restant") ? Integer.parseInt(lu.get("restant")) / 20.0 : -1.0;
                    journal(String.format(Locale.ROOT, "à %.1f s réelles : bandeau %.1f s, serveur %.1f s ; %s", depuisNs(t0Ns), client,
                            serveur, lu));
                    List<String> ecarts = new ArrayList<>(TelephoneBilan.ecarts(lu, Map.of("aterre", "true", "vivant", "true")));
                    if (Math.abs(client - serveur) > 2.5) {
                        ecarts.add(String.format(Locale.ROOT, "bandeau %.1f s, serveur %.1f s", client, serveur));
                    }
                    if (!ecarts.isEmpty()) {
                        echec("dr-a-suivi-" + seuil + "-lu", String.join(" ; ", ecarts));
                    }
                }, () -> attendu(seuil == 120 ? 1.0 : 0.2), 5, seuil == 120 ? "dr05-a-bandeau-a-deux-minutes" : null);
            } else if (seuil != 60) {
                pas("dr-b-suivi-" + seuil, () -> journal("b attend " + seuil + " s"), () -> depuisNs(t0Ns) >= seuil, 140, null);
                pas("dr-b-suivi-" + seuil + "-lu", () -> {
                    var m = repereDe(nomA);
                    double serveur = restantServeur(nomA);
                    journal(String.format(Locale.ROOT, "à %.1f s réelles : repère de b %s s, serveur %.1f s", depuisNs(t0Ns),
                            m.map(x -> Integer.toString(x.secondsLeft())).orElse("absent"), serveur));
                    if (m.isEmpty()) {
                        echec("dr-b-suivi-" + seuil + "-lu", "b n'a plus le repère de a");
                    } else if (Math.abs(m.get().secondsLeft() - serveur) > 3.0) {
                        echec("dr-b-suivi-" + seuil + "-lu", m.get().secondsLeft() + " s au repère, " + serveur + " s au serveur");
                    }
                }, () -> true, 5, null);
            }
        }

        // ---- 4. À cinq minutes réelles, le garde-fou ----
        if (DUO_A) {
            pas("dr-a-garde", () -> journal("a attend le garde-fou (5 min réelles)"), () -> {
                if (!aTerreClient(mc)) {
                    tFinNs = System.nanoTime();
                    return true;
                }
                return false;
            }, 100, null);
            // Le client rend la pose au tic suivant la fin de l'effet : on lit une seconde plus tard.
            pas("dr-a-garde-attente", () -> {}, () -> attendu(1.0), 5, null);
            pas("dr-a-garde-lu", () -> {
                double reel = (tFinNs - t0Ns) / 1e9;
                Map<String, String> lu = rconLu("e2eaterre etat " + moi);
                journal(String.format(Locale.ROOT, "relevé seul après %.1f s réelles ; %s ; serveur %s ; barres reçues %s", reel, vuDeSoi(mc), lu,
                        BARRES_RECUES));
                List<String> ecarts = new ArrayList<>(TelephoneBilan.ecarts(lu, Map.of("aterre", "false", "vivant", "true",
                        "convalescent", "true", "pose", "aucune")));
                if (reel < 296.0 || reel > 335.0) {
                    ecarts.add(String.format(Locale.ROOT, "relevé après %.1f s réelles (attendu 296 à 335)", reel));
                }
                double conv = convalescenceClient(mc);
                if (conv < 290.0 || conv > 300.5) {
                    ecarts.add(String.format(Locale.ROOT, "convalescence %.1f s au client", conv));
                }
                if (mc.player.getBbHeight() < 1.7) {
                    ecarts.add("a n'est pas debout : boîte " + mc.player.getBbHeight());
                }
                if (mc.player.getPose() == net.minecraft.world.entity.Pose.SWIMMING) {
                    ecarts.add("a rampe encore");
                }
                if (!ecarts.isEmpty()) {
                    echec("dr-a-garde-lu", String.join(" ; ", ecarts));
                }
                poser("a_releve");
            }, () -> attendu(0.5), 5, "dr06-a-releve-par-le-garde-fou");
            pas("dr-a-garde-convalescence", () -> {
                double client = convalescenceClient(mc);
                Map<String, String> lu = rconLu("e2eaterre etat " + moi);
                double serveur = lu.containsKey("convalescence") ? Integer.parseInt(lu.get("convalescence")) / 20.0 : -1.0;
                journal(String.format(Locale.ROOT, "convalescence : client %.1f s, serveur %.1f s", client, serveur));
                if (Math.abs(client - serveur) > 2.5) {
                    echec("dr-a-garde-convalescence", String.format(Locale.ROOT, "client %.1f s, serveur %.1f s", client, serveur));
                }
            }, () -> true, 5, null);
        } else {
            attendreDrapeau("dr-b-attente-releve", "a_releve", 130);
            pas("dr-b-flag-vu", () -> tRoleNs = System.nanoTime(), () -> repereDe(nomA).isEmpty(), 10, null);
            pas("dr-b-repere-parti", () -> {
                double s = depuisNs(tRoleNs);
                journal(String.format(Locale.ROOT, "le repère de a a disparu du client de b %.2f s après le relevage (drapeau lu)", s));
                if (s > 3.5) {
                    echec("dr-b-repere-parti", String.format(Locale.ROOT, "%.2f s", s));
                }
            }, () -> attendu(0.5), 5, "dr07-b-sans-repere-final");
        }
        pas("dr-fin", () -> {
            if (DUO_A) {
                E2eReseau.rcon("e2eaterre ranger");
            }
            poser(ROLE + "_fin");
        }, () -> true, 5, null);
        attendreDrapeau("dr-attente-fin-autre", autreRole() + "_fin", 120);
    }

    // --- Police (lot P2, tâche 9) ------------------------------------------------------------------------------------

    private static final List<String> D2_CASIER = List.of("TASE", "CUFF", "ESCORT_START", "ESCORT_END", "SEARCH",
            "CONFISCATE", "JAIL", "JAIL_END", "FINE", "FINE_PAID");
    private static long d2Reste;
    private static long d2LuNs;
    private static int d2Pieces;

    /**
     * Mode {@code duo-police2} (lot P2, tâche 9), serveur dédié sans le pack : a (policier) et b (citoyenne, en anglais),
     * sans droits. a fabrique menottes et carnet à son établi, que b ne peut pas ouvrir ; taser, menottes, escorte
     * jusqu'à la cellule, fouille et saisie ; porte fermée, verrouillée, cinq minutes par l'écran ; b ne casse aucune
     * paroi, se déconnecte, revient, purge sa fin de peine et sort ; contravention au barème prélevée aussitôt ; casier
     * et journal relus.
     */
    private static void composerDuoPolice2(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        pas("dp-pret", () -> {
            journal("duo-police2 : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            // b joue en anglais, sauf pour les images du wiki (variable DUO_POLICE_FR=1).
            if (!DUO_A && !"1".equals(System.getenv("DUO_POLICE_FR"))) {
                dpLangue(mc, "en_us");
            }
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            d2Scene(mc, nomA, nomB);
        } else {
            attendreDrapeau("d2-attente-scene", "a_scene", 400);
        }
        pas("d2-origine", () -> {
            Map<String, String> o = rconLu("e2etel duo drapeaux");
            String cle = o.keySet().stream().filter(k -> k.startsWith("origine_")).findFirst().orElse(null);
            if (cle == null) {
                echec("d2-origine", "origine non publiée : " + o);
                return;
            }
            String[] p = cle.split("_");
            dpOrigine = new BlockPos(Integer.parseInt(p[1].replace("m", "-")), 150,
                    Integer.parseInt(p[2].replace("m", "-")));
        }, () -> true, 5, null);
        if (DUO_A) {
            d2Policier(mc, nomA, nomB);
        } else {
            d2Citoyenne(mc, nomA, nomB);
        }
        pas("dp-fin", () -> {
            if (!dpDefauts.isEmpty()) {
                echec("dp-fin", dpDefauts.size() + " défaut(s) : " + String.join(" | ", dpDefauts));
            }
            mc.options.keyShift.setDown(false);
            poser(ROLE + "_fin");
        }, () -> true, 5, null);
        attendreDrapeau("dp-attente-fin-autre", autreRole() + "_fin", 300);
    }

    /**
     * La scène (a) : l'établi, la cellule (porte à l'ouest, 3 x 3 x 2 dedans, barreaux à côté de la porte, pierre
     * ailleurs), un bloc témoin dehors, les rôles et les matières.
     */
    private static void d2Scene(Minecraft mc, String nomA, String nomB) {
        attendreDrapeau("d2-attente-b", "b_pret", 400);
        pas("d2-scene", () -> {
            BlockPos o = mc.player.blockPosition();
            int x = o.getX();
            int z = o.getZ();
            String porte = "oneforallsurvival:cell_door[facing=east,half=";
            List<String> commandes = new ArrayList<>(List.of("deop " + nomA, "deop " + nomB, "difficulty easy",
                    "setworldspawn " + (x + 3000) + " 150 " + (z + 3000), "gamerule doMobSpawning false",
                    "gamerule doDaylightCycle false", "time set noon", "weather clear", "e2epolice libre",
                    "fill " + (x - 6) + " 149 " + (z - 7) + " " + (x + 20) + " 149 " + (z + 7) + " minecraft:smooth_stone",
                    "fill " + (x - 6) + " 150 " + (z - 7) + " " + (x + 20) + " 156 " + (z + 7) + " minecraft:air",
                    "fill " + (x + 8) + " 150 " + (z - 2) + " " + (x + 12) + " 152 " + (z + 2) + " minecraft:stone_bricks",
                    "fill " + (x + 9) + " 150 " + (z - 1) + " " + (x + 11) + " 151 " + (z + 1) + " minecraft:air",
                    "fill " + (x + 8) + " 150 " + (z + 1) + " " + (x + 8) + " 151 " + (z + 1) + " minecraft:iron_bars",
                    "setblock " + (x + 8) + " 150 " + z + " " + porte + "lower]",
                    "setblock " + (x + 8) + " 151 " + z + " " + porte + "upper]",
                    "setblock " + (x + 10) + " 152 " + z + " minecraft:glowstone",
                    "setblock " + (x + 1) + " 150 " + (z + 3) + " oneforallsurvival:police_bench",
                    "setblock " + (x + 3) + " 150 " + (z - 3) + " minecraft:stone",
                    "gamemode survival " + nomA, "gamemode survival " + nomB, "role set " + nomA + " policier",
                    "role set " + nomB + " citoyen", "clear " + nomA, "clear " + nomB,
                    "give " + nomA + " minecraft:iron_ingot 4", "give " + nomA + " minecraft:chain 1",
                    "give " + nomA + " minecraft:ink_sac 1", "give " + nomA + " minecraft:paper 1",
                    "give " + nomA + " minecraft:leather 1",
                    "item replace entity " + nomA + " hotbar.5 with oneforallsurvival:taser{energy:6000}",
                    "item replace entity " + nomA + " hotbar.6 with oneforallsurvival:handcuffs_key",
                    "item replace entity " + nomA + " hotbar.7 with oneforallsurvival:evidence_bag 2",
                    "item replace entity " + nomB + " hotbar.0 with minecraft:diamond 3",
                    "item replace entity " + nomB + " hotbar.1 with minecraft:iron_pickaxe",
                    "item replace entity " + nomB + " hotbar.2 with oneforallsurvival:silver_coin 60",
                    "tp " + nomA + " " + (x + 0.5) + " 150 " + (z + 0.5) + " -90 5",
                    "tp " + nomB + " " + (x + 2.5) + " 150 " + (z - 2.5) + " -90 5"));
            for (String c : commandes) {
                journal("scène : " + c + " -> " + E2eReseau.rcon(c));
            }
            poser("origine_" + Integer.toString(x).replace('-', 'm') + "_" + Integer.toString(z).replace('-', 'm'));
        }, () -> attendu(3.0), 20, null);
        pas("d2-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
    }

    private static Map<String, String> d2Detention(String nom) {
        return rconLu("e2epolice detention " + nom);
    }

    private static int d2PiecesDe(String nom) {
        return (int) dpNombre(rconLu("e2epolice pieces " + nom), "total");
    }

    private static void d2Tp(String nom, double dx, double dz, String regard) {
        E2eReseau.rcon("tp " + nom + " " + (dpOrigine.getX() + dx) + " 150 " + (dpOrigine.getZ() + dz) + " " + regard);
    }

    /** Un vrai clic droit sur la porte de la cellule, main vide, debout ou accroupi (verrou). */
    private static void d2Porte(Minecraft mc, String nom, boolean accroupi, java.util.function.BooleanSupplier fini,
            @Nullable String image) {
        pas(nom + "-viser", () -> {
            mc.player.getInventory().selected = 8;
            mc.options.keyShift.setDown(accroupi);
        }, () -> {
            viserPorte(mc);
            return attendu(1.0);
        }, 6, null);
        pas(nom, () -> clicDroitDuo(mc), () -> fini.getAsBoolean() && attendu(1.0), 10, image);
        pas(nom + "-debout", () -> mc.options.keyShift.setDown(false), () -> attendu(0.4), 4, null);
    }

    /** Le milieu du panneau de la porte, fermée ou ouverte : vu de l'ouest ou de l'est. */
    private static void viserPorte(Minecraft mc) {
        BlockPos porte = dpOrigine.offset(8, 0, 0);
        var etat = mc.level.getBlockState(porte);
        var forme = etat.getShape(mc.level, porte);
        if (forme.isEmpty()) {
            viserPoint(mc, Vec3.atCenterOf(porte));
        } else {
            var c = forme.bounds().getCenter();
            viserPoint(mc, new Vec3(porte.getX() + c.x, porte.getY() + 0.8, porte.getZ() + c.z));
        }
    }

    private static boolean d2PorteEtat(Minecraft mc, boolean ouverte, boolean verrou) {
        var etat = mc.level.getBlockState(dpOrigine.offset(8, 0, 0));
        return etat.getBlock() instanceof dev.oneforallsurvival.police.cell.CellDoorBlock
                && etat.getValue(net.minecraft.world.level.block.DoorBlock.OPEN) == ouverte
                && etat.getValue(dev.oneforallsurvival.police.cell.CellDoorBlock.LOCKED) == verrou;
    }

    private static void d2Fabriquer(Minecraft mc, String nom, ResourceLocation id, @Nullable String image) {
        pas(nom + "-choisir", () -> {
            var e = (dev.oneforallsurvival.bench.client.BenchScreen) mc.screen;
            var recette = dev.oneforallsurvival.bench.client.BenchClientState.catalog().stream()
                    .filter(r -> id.equals(BuiltInRegistries.ITEM.getKey(r.result().getItem()))).findFirst()
                    .orElseThrow();
            journal("établi de a : " + dev.oneforallsurvival.bench.client.BenchClientState.catalog().size()
                    + " recettes, commande " + recette.id());
            e.selectById(recette.id());
            e.setQuantity(1);
        }, () -> attendu(0.8), 5, image);
        pas(nom, () -> {
            var e = (dev.oneforallsurvival.bench.client.BenchScreen) mc.screen;
            int[] p = e.hoverPoint("crafter");
            e.mouseClicked(p[0], p[1], 0);
        }, () -> !dev.oneforallsurvival.bench.client.BenchClientState.queue().isEmpty(), 8, null);
        pas(nom + "-finie", () -> {}, () -> dev.oneforallsurvival.bench.client.BenchClientState.queue().isEmpty()
                && attendu(1.0), 120, null);
    }

    private static void d2Policier(Minecraft mc, String nomA, String nomB) {
        // 1. Menottes et carnet à l'établi de policier, par de vrais clics.
        pas("d2-a-viser-etabli", () -> mc.player.getInventory().selected = 8, () -> {
            viserPoint(mc, Vec3.atCenterOf(dpOrigine.offset(1, 0, 3)));
            return attendu(1.0);
        }, 6, null);
        // Souris dans un coin et avis retirés : les images de l'établi servent au wiki.
        pas("d2-a-etabli", () -> clicDroitDuo(mc), () -> {
            dpSouris(mc, 2, 2);
            mc.getToasts().clear();
            return mc.screen instanceof dev.oneforallsurvival.bench.client.BenchScreen
                    && !dev.oneforallsurvival.bench.client.BenchClientState.catalog().isEmpty() && attendu(1.0);
        }, 10, "pa01-etabli");
        d2Fabriquer(mc, "d2-a-menottes", dpMod("handcuffs"), "pa02-etabli-menottes");
        d2Fabriquer(mc, "d2-a-carnet", dpMod("fine_book"), null);
        pas("d2-a-stock", () -> {
            var e = (dev.oneforallsurvival.bench.client.BenchScreen) mc.screen;
            int[] p = e.hoverPoint("stock");
            e.mouseClicked(p[0], p[1], 0);
        }, () -> mc.screen instanceof dev.oneforallsurvival.bench.client.BenchStockScreen && attendu(1.0), 8,
                "pa03-stock");
        for (int i = 0; i < 2; i++) {
            int n = i;
            pas("d2-a-prendre-" + i, () -> {
                var e = (dev.oneforallsurvival.bench.client.BenchStockScreen) mc.screen;
                for (int c = 0; c < 9; c++) {
                    if (e.getMenu().slots.get(c).hasItem()) {
                        mc.gameMode.handleInventoryMouseClick(e.getMenu().containerId, c, 0,
                                net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
                        return;
                    }
                }
                journal("stock vide au passage " + n);
            }, () -> attendu(1.0), 5, null);
        }
        pas("d2-a-fabrique", () -> {
            fermerEcran(mc);
            int menottes = compteDuo(mc, dpMod("handcuffs"));
            int carnet = compteDuo(mc, dpMod("fine_book"));
            journal("a a fabriqué et pris : menottes " + menottes + ", carnet " + carnet);
            if (menottes != 1 || carnet != 1) {
                echec("d2-a-fabrique", "menottes " + menottes + ", carnet " + carnet);
            }
            poser("a_fabrique");
        }, () -> true, 5, null);
        attendreDrapeau("d2-a-attente-temoin", "b_temoin", 200);
        // 2. Le taser : b étourdie ; menottes ; la porte ouverte, l'escorte jusque dans la cellule ; fouille et saisie.
        pas("d2-a-place-taser", () -> {
            d2Tp(nomA, 0.5, 0.5, "-90 5");
            d2Tp(nomB, 4.5, 0.5, "90 5");
            dpTenir(mc, "d2-a-place-taser", dpMod("taser"));
        }, () -> {
            viserLAutreAuCentre(mc);
            return attendu(2.5);
        }, 8, "pa04-vise");
        pas("d2-a-tirer", () -> clicDroitDuo(mc), () -> attendu(0.2), 4, "pa05-tir");
        pas("d2-a-etourdie", () -> {}, () -> "true".equals(dpEtat(nomB).get("etourdi")), 4, null);
        pas("d2-a-charge", () -> {
            int charge = dev.oneforallsurvival.machine.ItemBattery.stored(mc.player.getMainHandItem(), 6000);
            journal("batterie du taser après un tir : " + charge);
            if (charge != 5000) {
                dpDefauts.add("batterie du taser après un tir : " + charge);
            }
            d2Tp(nomA, 3.0, 0.5, "-90 15");
            dpTenir(mc, "d2-a-charge", dpMod("handcuffs"));
        }, () -> {
            viserLAutreAuCentre(mc);
            return attendu(1.0);
        }, 6, null);
        pas("d2-a-menotter", () -> clicDroitDuo(mc), () -> "true".equals(dpEtat(nomB).get("menotte")) && attendu(1.0),
                8, "pa06-menottee");
        pas("d2-a-menotte", () -> poser("a_menotte"), () -> true, 5, null);
        attendreDrapeau("d2-a-attente-vu-menotte", "b_menottee", 60);
        pas("d2-a-devant-porte", () -> {
            d2Tp(nomB, 5.5, 0.5, "-90 5");
            d2Tp(nomA, 6.5, 0.5, "-90 5");
        }, () -> attendu(2.0), 8, null);
        d2Porte(mc, "d2-a-ouvrir", false, () -> d2PorteEtat(mc, true, false), "pa07-porte-ouverte");
        pas("d2-a-escorter-viser", () -> mc.player.getInventory().selected = 8, () -> {
            viserLAutreAuCentre(mc);
            return attendu(1.0);
        }, 6, null);
        pas("d2-a-escorter", () -> clicDroitDuo(mc), () -> nomA.equals(dpEtat(nomB).get("escorte")) && attendu(0.5), 8,
                null);
        pas("d2-a-entrer", () -> mc.options.keyUp.setDown(true), () -> {
            mc.player.setYRot(-90f);
            mc.player.setYHeadRot(-90f);
            mc.player.setXRot(5f);
            return mc.player.getX() >= dpOrigine.getX() + 11.5;
        }, 20, null);
        pas("d2-a-entre", () -> mc.options.keyUp.setDown(false), () -> attendu(2.0), 6, null);
        pas("d2-a-lacher-viser", () -> mc.player.getInventory().selected = 8, () -> {
            viserLAutreAuCentre(mc);
            return attendu(1.0);
        }, 6, "pa08-dans-la-cellule");
        pas("d2-a-lacher", () -> clicDroitDuo(mc), () -> "-".equals(dpEtat(nomB).get("escorte")) && attendu(0.5), 8,
                null);
        dpFouiller(mc, "d2-a-fouille", "pa09-fouille");
        pas("d2-a-confisquer", () -> dpCliquerCase(mc, "d2-a-confisquer",
                dpCaseFouille(mc, net.minecraft.world.item.Items.DIAMOND)),
                () -> dpFouilleDit(mc, dev.oneforallsurvival.police.SearchService.Outcome.DONE) && attendu(1.5), 10,
                "pa10-confisque");
        pas("d2-a-confisque", () -> {
            Map<String, String> r = rconLu("e2epolice sacs " + nomA);
            journal("sacs de a après la saisie : " + r);
            if (!r.getOrDefault("sacs", "").contains("*Diamond/" + nomA)) {
                dpDefauts.add("pas de sac de diamants chez a : " + r);
            }
            mc.options.keyShift.setDown(false);
        }, () -> true, 5, null);
        echap(mc, "d2-a-fouille-fin");
        // 3. a sort, ferme, verrouille et incarcère cinq minutes par l'écran.
        pas("d2-a-sortir", () -> {
            d2Tp(nomB, 10.5, 0.5, "90 5");
            d2Tp(nomA, 6.5, 0.5, "-90 5");
        }, () -> attendu(2.0), 8, null);
        d2Porte(mc, "d2-a-fermer", false, () -> d2PorteEtat(mc, false, false), null);
        d2Porte(mc, "d2-a-verrouiller", true, () -> d2PorteEtat(mc, false, true), "pa11-porte-verrouillee");
        d2Porte(mc, "d2-a-ecran", false, () -> mc.screen instanceof dev.oneforallsurvival.police.client.CellScreen,
                "pa12-ecran-cellule");
        pas("d2-a-cinq", () -> {
            if (mc.screen instanceof dev.oneforallsurvival.police.client.CellScreen) {
                var b = dev.oneforallsurvival.police.client.PoliceLayout.cell(mc.screen.width, mc.screen.height, 1, 0,
                        5).durations().get(0);
                mc.screen.mouseClicked(b.x() + b.w() / 2.0, b.y() + b.h() / 2.0, 0);
            } else {
                echec("d2-a-cinq", "écran de la cellule absent : " + mc.screen);
            }
        }, () -> "true".equals(d2Detention(nomB).get("detenu")) && attendu(1.5), 10, "pa13-incarceree");
        pas("d2-a-peine-lue", () -> {
            Map<String, String> d = d2Detention(nomB);
            Map<String, String> b = dpEtat(nomB);
            journal("détention de b : " + d + " ; " + b);
            List<String> ecarts = TelephoneBilan.ecarts(d, Map.of("duree", "300000", "verrou", "true", "ouverte",
                    "false"));
            if (!ecarts.isEmpty() || !"false".equals(b.get("menotte"))) {
                dpDefauts.add("détention : " + String.join(" ; ", ecarts) + " menotte=" + b.get("menotte"));
            }
            poser("a_incarcere");
        }, () -> true, 5, null);
        // 4. Après la déconnexion de b : la fin de peine avancée au serveur.
        attendreDrapeau("d2-a-attente-revenue", "b_revenue", 300);
        pas("d2-a-regarder", () -> {
            d2Tp(nomA, 6.5, 0.5, "-90 5");
            mc.player.getInventory().selected = 8;
        }, () -> attendu(2.0), 8, "pa14-detenue-derriere-la-porte");
        pas("d2-a-avancer", () -> E2eReseau.rcon("e2epolice peine " + nomB + " 4"),
                () -> "false".equals(d2Detention(nomB).get("detenu")) && d2PorteEtat(mc, false, false), 20, null);
        pas("d2-a-libre", () -> poser("a_libre"), () -> attendu(1.0), 5, "pa15-porte-deverrouillee");
        attendreDrapeau("d2-a-attente-sortie", "b_sortie", 120);
        // 5. La contravention « vol » du barème, par le carnet.
        pas("d2-a-face", () -> {
            d2Tp(nomB, 4.5, 3.5, "90 5");
            d2Tp(nomA, 2.5, 3.5, "-90 5");
            dpTenir(mc, "d2-a-face", dpMod("fine_book"));
            d2Pieces = d2PiecesDe(nomB);
        }, () -> {
            viserLAutreAuCentre(mc);
            return attendu(2.0);
        }, 8, null);
        pas("d2-a-carnet", () -> {
            var o = lAutre(mc);
            if (o != null) {
                mc.gameMode.interact(mc.player, o, InteractionHand.MAIN_HAND);
            }
        }, () -> mc.screen instanceof dev.oneforallsurvival.police.client.FineScreen && attendu(1.0), 8,
                "pa16-carnet");
        pas("d2-a-motif", () -> {
            var b = dev.oneforallsurvival.police.client.PoliceLayout.fine(mc.screen.width, mc.screen.height).rows()
                    .get(2);
            mc.screen.mouseClicked(b.x() + b.w() / 2.0, b.y() + b.h() / 2.0, 0);
        }, () -> attendu(0.8), 5, "pa17-carnet-confirmation");
        pas("d2-a-dresser", () -> {
            var b = dev.oneforallsurvival.police.client.PoliceLayout.fine(mc.screen.width, mc.screen.height).other();
            mc.screen.mouseClicked(b.x() + b.w() / 2.0, b.y() + b.h() / 2.0, 0);
        }, () -> "[PAID]".equals(rconLu("e2epolice amende " + nomB).get("statuts")) && attendu(1.5), 10,
                "pa18-dressee");
        pas("d2-a-payee", () -> {
            Map<String, String> f = rconLu("e2epolice amende " + nomB);
            int apres = d2PiecesDe(nomB);
            journal("amende de b : " + f + " ; pièces " + d2Pieces + " puis " + apres);
            List<String> ecarts = TelephoneBilan.ecarts(f, Map.of("n", "1", "montants", "[500]"));
            if (!ecarts.isEmpty() || d2Pieces - apres != 500) {
                dpDefauts.add("amende : " + String.join(" ; ", ecarts) + " pièces " + d2Pieces + " puis " + apres);
            }
            if (TEXTES_RECUS.stream().noneMatch(t -> t.contains("payée"))) {
                dpDefauts.add("a n'a pas lu « payée » : " + TEXTES_RECUS);
            }
            poser("a_amende");
        }, () -> true, 5, null);
        echap(mc, "d2-a-carnet-fin");
        // 6. Casier et journal relus : une ligne par étape.
        attendreDrapeau("d2-a-attente-avis", "b_avis", 60);
        pas("d2-a-casier", () -> {
            mc.gui.getChat().clearMessages(false);
            mc.player.connection.sendCommand("police record " + nomB);
        }, () -> attendu(1.5), 5, null);
        pas("d2-a-casier-ouvert", () -> mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen("")),
                () -> attendu(1.0), 5, "pa19-casier");
        echap(mc, "d2-a-casier-fin");
        pas("d2-a-registres", () -> {
            Map<String, String> casier = rconLu("e2epolice casier " + nomB);
            Map<String, String> registre = rconLu("e2epolice journal " + nomB);
            journal("casier de b : " + casier);
            journal("journal de b : " + registre);
            for (String nom : D2_CASIER) {
                long auCasier = liste(casier.get("lignes")).stream().filter(nom::equals).count();
                long auJournal = liste(registre.get("lignes")).stream().filter(nom::equals).count();
                // Le prélèvement n'a pas d'auteur : « payée » s'écrit au casier, pas au journal des gestes.
                if (auCasier != 1 || auJournal != ("FINE_PAID".equals(nom) ? 0 : 1)) {
                    dpDefauts.add(nom + " : " + auCasier + " ligne(s) au casier, " + auJournal + " au journal");
                }
            }
        }, () -> true, 5, null);
    }

    private static void d2Citoyenne(Minecraft mc, String nomA, String nomB) {
        // 1. L'établi de policier lui est refusé.
        attendreDrapeau("d2-b-attente-fabrique", "a_fabrique", 300);
        pas("d2-b-place", () -> {
            d2Tp(nomA, 0.5, -2.5, "-90 5");
            d2Tp(nomB, 1.5, 1.5, "0 30");
            mc.player.getInventory().selected = 8;
            BARRES_RECUES.clear();
            TEXTES_RECUS.clear();
        }, () -> {
            viserPoint(mc, Vec3.atCenterOf(dpOrigine.offset(1, 0, 3)));
            return attendu(2.5);
        }, 8, null);
        pas("d2-b-etabli", () -> clicDroitDuo(mc), () -> attendu(1.5), 5, "pb01-etabli-refuse");
        pas("d2-b-refuse", () -> {
            String lu = String.join(" / ", BARRES_RECUES) + " / " + String.join(" / ", TEXTES_RECUS);
            journal("refus de l'établi : écran " + mc.screen + ", messages " + lu);
            if (mc.screen != null || !lu.contains(Component.translatable(
                    dev.oneforallsurvival.role.RoleGate.POLICE_ONLY_KEY).getString())) {
                dpDefauts.add("établi : écran " + mc.screen + ", messages " + lu);
            }
        }, () -> true, 5, null);
        // Le témoin : hors détention, la même technique casse bien la pierre.
        d2Miner(mc, "d2-b-temoin", 3, 0, -3, new BlockPos(3, 0, -1));
        pas("d2-b-temoin-lu", () -> {
            String s = rconLu("e2epolice bloc " + xyz(dpOrigine.offset(3, 0, -3))).getOrDefault("b", "?");
            journal("bloc témoin après le coup de pioche : " + s);
            if (!s.contains("air")) {
                dpDefauts.add("le témoin n'a pas cassé : " + s);
            }
            poser("b_temoin");
        }, () -> true, 5, null);
        // 2. Étourdie au taser, menottée, escortée, fouillée.
        pas("d2-b-etourdie", () -> {}, () -> mc.player.hasEffect(
                dev.oneforallsurvival.police.PoliceRegistry.STUNNED.get()), 120, "pb02-etourdie");
        pas("d2-b-menottee", () -> {}, () -> dev.oneforallsurvival.police.client.RestraintClient.isCuffed()
                && attendu(1.5), 60, "pb03-menottee");
        pas("d2-b-menottee-dite", () -> poser("b_menottee"), () -> true, 5, null);
        // 3. Incarcérée : aucune paroi ne cède.
        attendreDrapeau("d2-b-attente-incarcere", "a_incarcere", 300);
        pas("d2-b-incarceree", () -> {
            String lu = String.join(" / ", TEXTES_RECUS);
            journal("messages reçus : " + lu);
            if (!lu.contains("5 min") || compteDuo(mc, dpMc("diamond")) != 0) {
                dpDefauts.add("incarcération : " + lu + " ; diamants " + compteDuo(mc, dpMc("diamond")));
            }
        }, () -> true, 5, "pb04-incarceree");
        d2Miner(mc, "d2-b-nord", 10, 0, -2, new BlockPos(10, 0, -1));
        d2Miner(mc, "d2-b-barreaux", 8, 0, 1, new BlockPos(9, 0, 1));
        d2Miner(mc, "d2-b-porte", 8, 1, 0, new BlockPos(9, 0, 0));
        pas("d2-b-parois", () -> {
            List<String> lus = new ArrayList<>();
            for (BlockPos p : List.of(new BlockPos(10, 0, -2), new BlockPos(8, 0, 1), new BlockPos(8, 1, 0))) {
                lus.add(rconLu("e2epolice bloc " + xyz(dpOrigine.offset(p.getX(), p.getY(), p.getZ())))
                        .getOrDefault("b", "?"));
            }
            journal("parois après trois coups de pioche tenus : " + lus + " ; " + TEXTES_RECUS);
            if (!lus.get(0).contains("stone_bricks") || !lus.get(1).contains("iron_bars")
                    || !lus.get(2).contains("cell_door")) {
                dpDefauts.add("paroi cédée : " + lus);
            }
        }, () -> true, 5, "pb05-paroi");
        // 4. Déconnexion puis retour : le temps hors ligne ne compte pas.
        pas("d2-b-avant", () -> {
            Map<String, String> d = d2Detention(nomB);
            d2Reste = dpNombre(d, "reste");
            d2LuNs = System.nanoTime();
            journal("avant la déconnexion : " + d);
        }, () -> true, 5, null);
        pas("d2-b-depart-jeu", () -> {
            horsLigneVoulu = true;
            mc.tell(() -> {
                if (mc.level != null) {
                    mc.level.disconnect();
                }
                mc.clearLevel(new GenericDirtMessageScreen(Component.translatable("menu.savingLevel")));
                mc.setScreen(new TitleScreen());
            });
        }, () -> mc.level == null && attendu(25.0), 40, null);
        pas("d2-b-reconnexion", () -> mc.tell(() -> ConnectScreen.startConnecting(new TitleScreen(), mc,
                ServerAddress.parseString(SERVEUR),
                new ServerData("Lost Island (essai du téléphone)", SERVEUR, false), false)),
                () -> mc.player != null && mc.level != null && mc.screen == null
                        && mc.levelRenderer.hasRenderedAllChunks() && attendu(3.0), 90, "pb06-reconnectee");
        pas("d2-b-revenue", () -> {
            horsLigneVoulu = false;
            Map<String, String> d = d2Detention(nomB);
            long ecoule = (System.nanoTime() - d2LuNs) / 1_000_000L;
            long purge = d2Reste - dpNombre(d, "reste");
            String lu = "reste avant " + d2Reste + " ms, après " + d.get("reste") + " ms : " + purge
                    + " ms purgées pour " + ecoule + " ms écoulées dont 25 s hors ligne";
            journal(lu + " ; " + d);
            if (!"true".equals(d.get("detenu")) || purge < 0 || purge > ecoule - 22_000L) {
                dpDefauts.add(lu);
            }
            TEXTES_RECUS.clear();
            poser("b_revenue");
        }, () -> true, 5, null);
        // Fin de peine : porte déverrouillée, avis, sortie à pied.
        attendreDrapeau("d2-b-attente-libre", "a_libre", 120);
        pas("d2-b-libre", () -> {
            String lu = String.join(" / ", TEXTES_RECUS);
            journal("fin de peine : " + lu);
            if (!lu.contains(Component.translatable("message.oneforallsurvival.cell.end_you.served").getString())) {
                dpDefauts.add("avis de fin de peine absent : " + lu);
            }
            d2Tp(nomB, 10.5, 0.5, "90 5");
        }, () -> attendu(2.0), 8, "pb07-libre");
        d2Porte(mc, "d2-b-ouvrir", false, () -> d2PorteEtat(mc, true, false), "pb08-porte-ouverte");
        pas("d2-b-sortir", () -> mc.options.keyUp.setDown(true), () -> {
            mc.player.setYRot(90f);
            mc.player.setYHeadRot(90f);
            mc.player.setXRot(5f);
            return mc.player.getX() <= dpOrigine.getX() + 6.5;
        }, 15, null);
        pas("d2-b-sortie", () -> {
            mc.options.keyUp.setDown(false);
            TEXTES_RECUS.clear();
            poser("b_sortie");
        }, () -> attendu(1.0), 5, null);
        // 5. La contravention reçue : l'avis dans l'inventaire.
        attendreDrapeau("d2-b-attente-amende", "a_amende", 120);
        pas("d2-b-avis-chat", () -> mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen("")),
                () -> attendu(1.0), 5, "pb09-amende-chat");
        pas("d2-b-inventaire", () -> mc.setScreen(
                new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)), () -> attendu(1.0), 5, null);
        pas("d2-b-infobulle", () -> {
            var e = (net.minecraft.client.gui.screens.inventory.InventoryScreen) mc.screen;
            for (var slot : e.getMenu().slots) {
                // L'avis d'une amende prélevée aussitôt devient un reçu dans la seconde.
                var objet = slot.getItem().getItem();
                if (objet == dev.oneforallsurvival.economy.EconomyRegistry.RECEIPT.get()
                        || objet == dev.oneforallsurvival.economy.EconomyRegistry.INVOICE.get()) {
                    dpSouris(mc, e.getGuiLeft() + slot.x + 8, e.getGuiTop() + slot.y + 8);
                    return;
                }
            }
            dpDefauts.add("aucun avis de contravention à l'inventaire de b : "
                    + E2ePoliceServeur.cases(mc.player.getInventory()));
        }, () -> attendu(1.0), 5, "pb10-avis");
        echap(mc, "d2-b-inventaire-fin");
        pas("d2-b-avis-lu", () -> poser("b_avis"), () -> true, 5, null);
    }

    /**
     * b se place en {@code devant} et mine trois secondes à la pioche le bloc de ce décalage, par le vrai chemin du
     * client (la souris n'est pas prise : le clic tenu du jeu ne tournerait pas).
     */
    private static void d2Miner(Minecraft mc, String nom, int dx, int dy, int dz, BlockPos devant) {
        pas(nom + "-place", () -> {
            d2Tp(mc.player.getGameProfile().getName(), devant.getX() + 0.5, devant.getZ() + 0.5, "0 10");
            dpTenir(mc, nom, dpMc("iron_pickaxe"));
        }, () -> {
            viserPoint(mc, Vec3.atCenterOf(dpOrigine.offset(dx, dy, dz)));
            return attendu(1.5);
        }, 6, null);
        pas(nom, () -> d2LuNs = System.nanoTime(), () -> {
            BlockPos cible = dpOrigine.offset(dx, dy, dz);
            viserPoint(mc, Vec3.atCenterOf(cible));
            if (System.nanoTime() - d2LuNs > 55_000_000L && !mc.level.getBlockState(cible).isAir()) {
                d2LuNs = System.nanoTime();
                Direction face = Direction.getNearest(mc.player.getX() - cible.getX() - 0.5,
                        mc.player.getEyeY() - cible.getY() - 0.5, mc.player.getZ() - cible.getZ() - 0.5);
                if (mc.gameMode.continueDestroyBlock(cible, face)) {
                    mc.player.swing(InteractionHand.MAIN_HAND);
                }
            }
            return attendu(3.0);
        }, 8, null);
        pas(nom + "-lache", () -> mc.gameMode.stopDestroyBlock(), () -> attendu(1.0), 4, null);
    }

    // --- Police (lot P1, tâche 11) -----------------------------------------------------------------------------------

    private static final int DP_MARCHE = 30;
    private static final String DP_NOTE = "Contrôle au ponton, sans incident.";
    private static final List<String> DP_CASIER = List.of("CUFF", "ESCORT_START", "ESCORT_END", "SEARCH", "CONFISCATE",
            "SEARCH", "CONFISCATE", "RECORD_NOTE", "UNCUFF_STRUGGLE", "SURRENDER_ASKED", "SURRENDERED", "CUFF",
            "UNCUFF_KEY");
    private static long dpDernierNs;
    private static int dpMenottesAvant;
    private static double dpEcartMax;
    private static long dpCompteAvant;
    private static float dpVieAvant;
    private static int dpFaimAvant;
    private static String dpDepart = "";
    private static BlockPos dpOrigine = BlockPos.ZERO;

    private static ResourceLocation dpMod(String chemin) {
        return new ResourceLocation("oneforallsurvival", chemin);
    }

    private static ResourceLocation dpMc(String chemin) {
        return new ResourceLocation("minecraft", chemin);
    }

    private static Map<String, String> dpEtat(String joueur) {
        return rconLu("e2epolice etat " + joueur);
    }

    /** Sélectionne la case de la barre qui tient cet objet ; l'absence est un échec du pas. */
    private static void dpTenir(Minecraft mc, String nom, ResourceLocation id) {
        if (!tenirDuo(mc, id)) {
            echec(nom, "pas de " + id + " dans la barre : " + E2ePoliceServeur.cases(mc.player.getInventory()));
        }
    }

    /** Lève le regard loin de tout joueur et de tout bloc proche. */
    private static void dpRegardLibre(Minecraft mc) {
        mc.player.setXRot(-80f);
    }

    /** Un relevé de l'état d'un joueur comparé au serveur. */
    private static void dpReleve(String nom, String joueur, Map<String, String> attendu, @Nullable String image) {
        pas(nom, () -> {
            Map<String, String> lu = dpEtat(joueur);
            journal(nom + " : " + lu);
            List<String> ecarts = TelephoneBilan.ecarts(lu, attendu);
            if (!ecarts.isEmpty()) {
                echec(nom, String.join(" ; ", ecarts));
            }
        }, () -> attendu(0.6), 5, image);
    }

    private static long dpNombre(Map<String, String> m, String cle) {
        return (long) dpReel(m, cle);
    }

    private static double dpReel(Map<String, String> m, String cle) {
        try {
            return Double.parseDouble(m.getOrDefault(cle, "-1"));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Aucun bloc ni objet fantôme : ce que ce client voit (41 cases, blocs donnés) est ce que le serveur a. */
    private static void dpSansFantome(String nom, Minecraft mc, String moi, @Nullable String image, int... blocs) {
        pas(nom, () -> {
            List<String> ecarts = new ArrayList<>();
            String serveur = rconLu("e2epolice inv " + moi).getOrDefault("cases", "?");
            String client = E2ePoliceServeur.cases(mc.player.getInventory());
            if (!serveur.equals(client)) {
                ecarts.add("inventaire : client " + client + ", serveur " + serveur);
            }
            if (!dpTotaux(serveur).equals(dpTotaux(dpDepart))) {
                ecarts.add("objets partis ou apparus au serveur : " + serveur + ", au départ " + dpDepart);
            }
            for (int i = 0; i < blocs.length; i += 3) {
                BlockPos p = dpOrigine.offset(blocs[i], blocs[i + 1], blocs[i + 2]);
                String s = rconLu("e2epolice bloc " + xyz(p)).getOrDefault("b", "?");
                String c = net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(mc.level.getBlockState(p));
                if (!s.equals(c)) {
                    ecarts.add("bloc " + xyz(p) + " : client " + c + ", serveur " + s);
                }
            }
            if (mc.screen != null) {
                ecarts.add("écran ouvert : " + mc.screen.getClass().getSimpleName());
            }
            journal(nom + " : client " + client);
            if (!ecarts.isEmpty()) {
                // Noté sans arrêter le scénario : chaque geste est jugé à part, le bilan les compte tous.
                dpDefauts.add(nom + " : " + String.join(" ; ", ecarts));
                journal("DÉFAUT " + dpDefauts.get(dpDefauts.size() - 1));
                // Le geste suivant repart d'un inventaire remis au client par le serveur.
                E2eReseau.rcon("e2epolice resync " + moi);
            }
        }, () -> attendu(0.8), 5, image);
    }

    /** « case:objet*nombre » ramené à un total par objet. */
    private static Map<String, Integer> dpTotaux(String cases) {
        Map<String, Integer> out = new java.util.TreeMap<>();
        for (String c : liste(cases)) {
            int deux = c.indexOf(':');
            int fois = c.lastIndexOf('*');
            if (deux > 0 && fois > deux) {
                out.merge(c.substring(deux + 1, fois), Integer.parseInt(c.substring(fois + 1).strip()), Integer::sum);
            }
        }
        return out;
    }

    /** Un geste du menotté, puis une seconde et demie pour que le serveur réponde. */
    private static void dpGeste(String nom, Runnable action) {
        pas(nom, action, () -> attendu(1.5), 6, null);
    }

    /** a frappe b à la matraque (vrais clics) jusqu'à l'étourdir ; {@code menotter} enchaîne alors les menottes. */
    private static void dpFrapper(Minecraft mc, String nom, String nomB, boolean menotter) {
        pas(nom, () -> dpDernierNs = 0, () -> {
            viserLAutreAuCentre(mc);
            var autre = lAutre(mc);
            mc.options.keyUp.setDown(autre != null && mc.player.distanceTo(autre) > 2.2f);
            if (System.nanoTime() - dpDernierNs < 700_000_000L) {
                return false;
            }
            dpDernierNs = System.nanoTime();
            Map<String, String> e = dpEtat(nomB);
            if (menotter && "true".equals(e.get("menotte"))) {
                mc.options.keyUp.setDown(false);
                return true;
            }
            if ("true".equals(e.get("etourdi"))) {
                if (!menotter) {
                    mc.options.keyUp.setDown(false);
                    return true;
                }
                dpTenir(mc, nom, dpMod("handcuffs"));
                clicDroitDuo(mc);
            } else {
                dpTenir(mc, nom, dpMod("police_baton"));
                attaquerDuo(mc);
                journal(nom + " : coup de matraque, b " + e);
            }
            return false;
        }, 30, null);
    }

    /** Un vrai clic sur une case de l'écran de fouille. */
    private static void dpCliquerCase(Minecraft mc, String nom, int index) {
        if (!(mc.screen instanceof dev.oneforallsurvival.police.client.SearchScreen e)) {
            echec(nom, "écran de fouille absent : " + mc.screen);
            return;
        }
        if (index < 0) {
            echec(nom, "objet absent de la fouille");
            return;
        }
        var slot = e.getMenu().slots.get(index);
        double x = e.getGuiLeft() + slot.x + 8;
        double y = e.getGuiTop() + slot.y + 8;
        e.mouseClicked(x, y, 0);
        e.mouseReleased(x, y, 0);
    }

    private static int dpCaseFouille(Minecraft mc, net.minecraft.world.item.Item objet) {
        if (mc.screen instanceof dev.oneforallsurvival.police.client.SearchScreen e) {
            for (int i = 0; i < dev.oneforallsurvival.police.SearchMenu.TARGET_SLOTS; i++) {
                if (e.getMenu().slots.get(i).getItem().is(objet)) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static boolean dpFouilleDit(Minecraft mc, dev.oneforallsurvival.police.SearchService.Outcome attendu) {
        return mc.screen instanceof dev.oneforallsurvival.police.client.SearchScreen e
                && e.getMenu().status() == attendu;
    }

    /** Pose la souris du client sur un point de l'écran (pour une infobulle), sans toucher à la souris du poste. */
    private static void dpSouris(Minecraft mc, double x, double y) {
        double f = mc.getWindow().getGuiScale();
        try {
            Field fx = net.minecraftforge.fml.util.ObfuscationReflectionHelper
                    .findField(net.minecraft.client.MouseHandler.class, "f_91507_");
            Field fy = net.minecraftforge.fml.util.ObfuscationReflectionHelper
                    .findField(net.minecraft.client.MouseHandler.class, "f_91508_");
            fx.setDouble(mc.mouseHandler, x * f);
            fy.setDouble(mc.mouseHandler, y * f);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void dpLangue(Minecraft mc, String langue) {
        mc.getLanguageManager().setSelected(langue);
        mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
    }

    /** A : fouille accroupi, main vide, par un vrai clic droit sur b. */
    private static void dpFouiller(Minecraft mc, String nom, @Nullable String image) {
        pas(nom + "-viser", () -> {
            mc.player.getInventory().selected = 8;
            mc.options.keyShift.setDown(true);
        }, () -> {
            viserLAutreAuCentre(mc);
            return attendu(1.0);
        }, 6, null);
        pas(nom, () -> clicDroitDuo(mc),
                () -> mc.screen instanceof dev.oneforallsurvival.police.client.SearchScreen && attendu(1.5), 10, image);
    }

    private static final List<String> dpDefauts = new ArrayList<>();

    /**
     * Mode {@code duo-police} (lot P1, tâche 11), serveur dédié sans le pack : a (policier) et b (citoyenne), sans
     * droits. Matraque jusqu'à l'étourdissement, menottes posées alors que b tient le viseur de son téléphone, gestes
     * d'une personne menottée (aucun bloc ni objet fantôme), escorte de 30 blocs avec une marche, fouille sans puis avec
     * un sac vide, sac scellé à la main puis saisi, casier, extrait, déconnexion de b, lutte à la touche, reddition par
     * le lien du chat et clé. Chaque relevé est lu au serveur ; chaque attente passe par un drapeau.
     */
    private static void composerDuoPolice(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        pas("dp-pret", () -> {
            journal("duo-police : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            dpScene(mc, nomA, nomB);
        } else {
            attendreDrapeau("dp-attente-scene", "a_scene", 400);
        }
        pas("dp-origine", () -> {
            Map<String, String> o = rconLu("e2etel duo drapeaux");
            String cle = o.keySet().stream().filter(k -> k.startsWith("origine_")).findFirst().orElse(null);
            if (cle == null) {
                echec("dp-origine", "origine non publiée : " + o);
                return;
            }
            String[] p = cle.split("_");
            dpOrigine = new BlockPos(Integer.parseInt(p[1].replace("m", "-")), 150,
                    Integer.parseInt(p[2].replace("m", "-")));
        }, () -> true, 5, null);
        if (DUO_A) {
            dpPolicier(mc, nomA, nomB);
        } else {
            dpCitoyenne(mc, nomA, nomB);
        }
        pas("dp-fin", () -> {
            if (DUO_A) {
                E2eReseau.rcon("e2epolice libre");
            }
            if (!dpDefauts.isEmpty()) {
                echec("dp-fin", dpDefauts.size() + " défaut(s) : " + String.join(" | ", dpDefauts));
            }
            poser(ROLE + "_fin");
        }, () -> true, 5, null);
        attendreDrapeau("dp-attente-fin-autre", autreRole() + "_fin", 300);
    }

    /** La scène (a) : une piste de 50 blocs avec une marche, de quoi toucher à tout pour b, les rôles et les objets. */
    private static void dpScene(Minecraft mc, String nomA, String nomB) {
        attendreDrapeau("dp-attente-b", "b_pret", 300);
        pas("dp-scene", () -> {
            BlockPos o = mc.player.blockPosition();
            int x = o.getX();
            int z = o.getZ();
            String sol = " 149 ";
            List<String> commandes = new ArrayList<>(List.of("deop " + nomA, "deop " + nomB, "difficulty easy",
                    "setworldspawn " + (x + 3000) + " 150 " + (z + 3000), "gamerule doMobSpawning false",
                    "gamerule doDaylightCycle false", "time set noon", "weather clear", "e2epolice libre",
                    "fill " + (x - 6) + sol + (z - 6) + " " + (x + 46) + sol + (z + 6) + " minecraft:smooth_stone",
                    "fill " + (x - 6) + " 150 " + (z - 6) + " " + (x + 46) + " 156 " + (z + 6) + " minecraft:air",
                    "fill " + (x + 18) + " 150 " + (z - 6) + " " + (x + 46) + " 150 " + (z + 6) + " minecraft:stone_bricks",
                    "setblock " + (x + 2) + " 150 " + (z + 3) + " minecraft:chest",
                    "setblock " + (x + 3) + " 150 " + (z + 3) + " minecraft:oak_door[half=lower,facing=south]",
                    "setblock " + (x + 3) + " 151 " + (z + 3) + " minecraft:oak_door[half=upper,facing=south]",
                    "setblock " + (x + 1) + " 150 " + (z + 3) + " minecraft:lever[face=floor]",
                    "setblock " + (x + 2) + " 150 " + (z - 2) + " minecraft:torch",
                    "gamemode survival " + nomA, "gamemode survival " + nomB, "role set " + nomA + " policier",
                    "role set " + nomB + " citoyen", "clear " + nomA, "clear " + nomB,
                    "give " + nomA + " oneforallsurvival:police_baton 1",
                    "give " + nomA + " oneforallsurvival:handcuffs 1",
                    "give " + nomA + " oneforallsurvival:handcuffs_key 1", "give " + nomA + " minecraft:iron_ingot 5"));
            String[] barre = {"minecraft:ender_pearl 4", "minecraft:iron_helmet 1", "minecraft:dirt 16",
                    "minecraft:water_bucket 1", "minecraft:bread 8", "minecraft:diamond 3", "", "minecraft:snowball 8"};
            for (int i = 0; i < barre.length; i++) {
                if (!barre[i].isEmpty()) {
                    commandes.add("item replace entity " + nomB + " hotbar." + i + " with " + barre[i]);
                }
            }
            commandes.addAll(List.of("e2etel photo devtel " + nomB + " - 0",
                    "tp " + nomA + " " + (x + 0.5) + " 150 " + (z + 0.5) + " -90 5",
                    "tp " + nomB + " " + (x + 2.5) + " 150 " + (z + 0.5) + " 90 5", "e2eaterre faim " + nomB + " 10"));
            for (String c : commandes) {
                journal("scène : " + c + " -> " + E2eReseau.rcon(c));
            }
            poser("origine_" + Integer.toString(x).replace('-', 'm') + "_" + Integer.toString(z).replace('-', 'm'));
        }, () -> attendu(3.0), 20, null);
        pas("dp-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
    }

    private static void dpPolicier(Minecraft mc, String nomA, String nomB) {
        // 1. Un premier étourdissement : b ne peut ni frapper ni manger.
        attendreDrapeau("dp-a-attente-telephone", "b_telephone", 400);
        dpFrapper(mc, "dp-a-etourdir", nomB, false);
        pas("dp-a-etourdi", () -> poser("a_etourdi"), () -> true, 5, "p01-a-matraque");
        // 2. b tient son viseur : un second étourdissement, puis les menottes.
        attendreDrapeau("dp-a-attente-viseur", "b_viseur", 200);
        pas("dp-a-pause", () -> {}, () -> attendu(5.0), 8, null);
        dpFrapper(mc, "dp-a-menotter", nomB, true);
        dpReleve("dp-a-menotte-releve", nomB, Map.of("menotte", "true"), "p03-a-menottes-posees");
        pas("dp-a-places", () -> {
            mc.options.keyUp.setDown(false);
            double z = dpOrigine.getZ() + 0.5;
            E2eReseau.rcon("tp " + nomB + " " + (dpOrigine.getX() + 2.5) + " 150 " + z + " 90 5");
            E2eReseau.rcon("tp " + nomA + " " + (dpOrigine.getX() + 0.5) + " 150 " + z + " -90 5");
        }, () -> attendu(1.5), 5, null);
        pas("dp-a-menotte", () -> poser("a_menotte"), () -> true, 5, null);
        // 3. Escorte, après les gestes de b.
        attendreDrapeau("dp-a-attente-contraintes", "b_contraintes", 300);
        pas("dp-a-escorte-place", () -> {
            int x = dpOrigine.getX();
            double z = dpOrigine.getZ() + 0.5;
            E2eReseau.rcon("setblock " + (x + 2) + " 150 " + (dpOrigine.getZ() - 2) + " minecraft:air");
            E2eReseau.rcon("tp " + nomB + " " + (x + 2.5) + " 150 " + z + " -90 5");
            E2eReseau.rcon("tp " + nomA + " " + (x + 4.5) + " 150 " + z + " 90 5");
            mc.player.getInventory().selected = 8;
        }, () -> {
            viserLAutreAuCentre(mc);
            return attendu(2.0);
        }, 8, null);
        pas("dp-a-escorte", () -> clicDroitDuo(mc), () -> nomA.equals(dpEtat(nomB).get("escorte")), 8, null);
        pas("dp-a-escorte-debut", () -> poser("a_escorte"), () -> true, 5, null);
        pas("dp-a-marche", () -> {
            dpEcartMax = 0;
            dpDernierNs = 0;
            mc.options.keyUp.setDown(true);
        }, () -> {
            mc.player.setYRot(-90f);
            mc.player.setYHeadRot(-90f);
            mc.player.setXRot(5f);
            double avance = mc.player.getX() - dpOrigine.getX();
            mc.options.keyJump.setDown(avance > 16.8 && avance < 18.0);
            if (System.nanoTime() - dpDernierNs > 400_000_000L) {
                dpDernierNs = System.nanoTime();
                Map<String, String> a = dpEtat(nomA);
                Map<String, String> b = dpEtat(nomB);
                double d = Math.hypot(dpReel(a, "x") - dpReel(b, "x"), dpReel(a, "z") - dpReel(b, "z"));
                dpEcartMax = Math.max(dpEcartMax, d);
                journal(String.format(java.util.Locale.ROOT, "escorte : a x=%s y=%s, b x=%s y=%s, écart %.2f",
                        a.get("x"), a.get("y"), b.get("x"), b.get("y"), d));
            }
            return avance >= 4.5 + DP_MARCHE;
        }, 30, null);
        pas("dp-a-marche-fin", () -> {
            mc.options.keyUp.setDown(false);
            mc.options.keyJump.setDown(false);
        }, () -> attendu(2.5), 6, null);
        pas("dp-a-marche-lue", () -> {
            Map<String, String> b = dpEtat(nomB);
            double d = Math.hypot(mc.player.getX() - dpReel(b, "x"), mc.player.getZ() - dpReel(b, "z"));
            String lu = String.format(java.util.Locale.ROOT,
                    "escorte de %d blocs : écart maximal %.2f en marche, %.2f à l'arrêt, b x=%s y=%s", DP_MARCHE,
                    dpEcartMax, d, b.get("x"), b.get("y"));
            journal(lu);
            if (d > 3.0 || dpEcartMax > 6.0 || dpReel(b, "y") < 150.9) {
                dpDefauts.add(lu);
            }
            poser("a_marche");
        }, () -> true, 5, null);
        pas("dp-a-retourner", () -> {}, () -> {
            regarderLAutre(mc);
            mc.player.setXRot(15f);
            return attendu(1.0);
        }, 5, "p07-a-escorte-vue");
        pas("dp-a-loin", () -> E2eReseau.rcon("tp " + nomA + " " + (dpOrigine.getX() + 8.5) + " 150 "
                + (dpOrigine.getZ() + 0.5) + " -90 5"), () -> attendu(4.0), 8, null);
        pas("dp-a-replace", () -> {
            Map<String, String> b = dpEtat(nomB);
            double d = Math.hypot(mc.player.getX() - dpReel(b, "x"), mc.player.getZ() - dpReel(b, "z"));
            String lu = String.format(java.util.Locale.ROOT, "policier déplacé loin : b à %.2f blocs, y=%s", d, b.get("y"));
            journal(lu);
            if (d > 3.3 || dpReel(b, "y") > 150.1) {
                dpDefauts.add(lu);
            }
        }, () -> true, 5, null);
        pas("dp-a-relacher-viser", () -> mc.player.getInventory().selected = 8, () -> {
            viserLAutreAuCentre(mc);
            return attendu(1.0);
        }, 5, null);
        pas("dp-a-relacher", () -> clicDroitDuo(mc), () -> "-".equals(dpEtat(nomB).get("escorte")), 8, null);
        // 4. La fouille : sans sac vide d'abord (message en anglais), puis la saisie.
        pas("dp-a-fouille-place", () -> {
            int x = dpOrigine.getX();
            double z = dpOrigine.getZ() + 0.5;
            E2eReseau.rcon("tp " + nomB + " " + (x + 10.5) + " 150 " + z + " 90 5");
            E2eReseau.rcon("tp " + nomA + " " + (x + 8.5) + " 150 " + z + " -90 5");
        }, () -> attendu(2.0), 8, null);
        pas("dp-a-attend-b", () -> poser("a_fouille"), () -> true, 5, null);
        dpFouiller(mc, "dp-a-fouille", "p08-a-fouille");
        pas("dp-a-anglais-langue", () -> dpLangue(mc, "en_us"), () -> attendu(0.5), 5, null);
        pas("dp-a-anglais", () -> dpCliquerCase(mc, "dp-a-anglais",
                dpCaseFouille(mc, net.minecraft.world.item.Items.DIAMOND)),
                () -> dpFouilleDit(mc, dev.oneforallsurvival.police.SearchService.Outcome.NO_BAG) && attendu(1.5), 10,
                "p09-a-fouille-sans-sac-en");
        pas("dp-a-anglais-lu", () -> {
            String lu = Component.translatable("gui.oneforallsurvival.police.search.status.no_bag").getString();
            journal("message anglais affiché : " + lu);
            if (!"Need an empty evidence bag.".equals(lu)) {
                dpDefauts.add("message anglais : " + lu);
            }
            dpLangue(mc, LANGUE.trim());
            E2eReseau.rcon("give " + nomA + " oneforallsurvival:evidence_bag 3");
        }, () -> attendu(2.0), 8, null);
        pas("dp-a-confisquer", () -> dpCliquerCase(mc, "dp-a-confisquer",
                dpCaseFouille(mc, net.minecraft.world.item.Items.DIAMOND)),
                () -> dpFouilleDit(mc, dev.oneforallsurvival.police.SearchService.Outcome.DONE) && attendu(2.0), 10,
                "p10-a-confisque");
        pas("dp-a-confisque", () -> {
            Map<String, String> r = rconLu("e2epolice sacs " + nomA);
            journal("sacs de a après la saisie : " + r);
            if (!r.getOrDefault("sacs", "").contains("/3*Diamond/" + nomA)) {
                echec("dp-a-confisque", "pas de sac de 3 diamants chez a : " + r);
            }
            poser("a_confisque");
        }, () -> true, 5, null);
        echap(mc, "dp-a-fouille-fin");
        // 5. Un sac scellé à la main, jeté au pied de b qui le ramasse, puis saisi tel quel.
        pas("dp-a-debout", () -> {
            mc.options.keyShift.setDown(false);
            dpRegardLibre(mc);
            dpTenir(mc, "dp-a-debout", dpMc("iron_ingot"));
        }, () -> attendu(0.8), 5, null);
        pas("dp-a-seconde-main", () -> clicDeLiaison(mc.options.keySwapOffhand),
                () -> mc.player.getOffhandItem().is(net.minecraft.world.item.Items.IRON_INGOT) && attendu(0.5), 6, null);
        pas("dp-a-sceller-viser", () -> {
            for (int i = 0; i < 9; i++) {
                var s = mc.player.getInventory().getItem(i);
                if (s.is(dev.oneforallsurvival.police.PoliceRegistry.EVIDENCE_BAG.get())
                        && !dev.oneforallsurvival.police.EvidenceBag.isSealed(s)) {
                    mc.player.getInventory().selected = i;
                }
            }
        }, () -> attendu(0.6), 5, null);
        pas("dp-a-sceller", () -> clicDroitDuo(mc),
                () -> rconLu("e2epolice sacs " + nomA).getOrDefault("sacs", "").contains("*Iron_Ingot/") && attendu(1.0),
                8, "p11-a-sac-scelle");
        pas("dp-a-en-main", () -> {
            for (int i = 0; i < 9; i++) {
                var s = mc.player.getInventory().getItem(i);
                if (dev.oneforallsurvival.police.EvidenceBag.isSealed(s)
                        && "Iron_Ingot".equals(dev.oneforallsurvival.police.EvidenceBag.contentName(s).getString()
                                .replace(' ', '_'))) {
                    mc.player.getInventory().selected = i;
                    return;
                }
            }
            if (dev.oneforallsurvival.police.EvidenceBag.isSealed(mc.player.getOffhandItem())) {
                clicDeLiaison(mc.options.keySwapOffhand);
            }
        }, () -> dev.oneforallsurvival.police.EvidenceBag.isSealed(mc.player.getMainHandItem()) && attendu(0.5), 6, null);
        pas("dp-a-jeter-place", () -> E2eReseau.rcon("tp " + nomB + " " + (dpOrigine.getX() + 9.3) + " 150 "
                + (dpOrigine.getZ() + 0.5) + " 90 5"), () -> {
            mc.player.setXRot(75f);
            return attendu(1.5);
        }, 6, null);
        pas("dp-a-jeter", () -> {
            clicDeLiaison(mc.options.keyDrop);
            mc.tell(() -> E2eReseau.rcon("tp " + nomA + " " + (dpOrigine.getX() + 6.5) + " 150 "
                    + (dpOrigine.getZ() + 0.5) + " -90 5"));
        },
                () -> rconLu("e2epolice sacs " + nomB).getOrDefault("sacs", "").contains("*Iron_Ingot/"), 10, null);
        pas("dp-a-ramasse", () -> E2eReseau.rcon("tp " + nomB + " " + (dpOrigine.getX() + 10.5) + " 150 "
                + (dpOrigine.getZ() + 0.5) + " 90 5"), () -> attendu(2.0), 6, null);
        pas("dp-a-ramasse-lu", () -> {
            Map<String, String> r = rconLu("e2epolice sacs " + nomB);
            journal("sacs de b après le ramassage : " + r);
            if (!r.getOrDefault("sacs", "").contains("/" + nomA + ">" + nomB)) {
                dpDefauts.add("chaîne de garde au ramassage : " + r);
            }
        }, () -> true, 5, null);
        pas("dp-a-revient", () -> E2eReseau.rcon("tp " + nomA + " " + (dpOrigine.getX() + 8.5) + " 150 "
                + (dpOrigine.getZ() + 0.5) + " -90 5"), () -> attendu(2.0), 6, null);
        dpFouiller(mc, "dp-a-fouille-sac", null);
        pas("dp-a-saisir-sac", () -> {
            int c = dpCaseFouille(mc, dev.oneforallsurvival.police.PoliceRegistry.EVIDENCE_BAG.get());
            if (c < 0) {
                echec("dp-a-saisir-sac", "aucun sac dans la fouille");
            } else {
                dpCliquerCase(mc, "dp-a-saisir-sac", c);
            }
        }, () -> dpFouilleDit(mc, dev.oneforallsurvival.police.SearchService.Outcome.DONE) && attendu(2.0), 10,
                "p12-a-sac-saisi");
        pas("dp-a-sac-saisi", () -> {
            Map<String, String> r = rconLu("e2epolice sacs " + nomA);
            journal("sacs de a après la saisie du sac : " + r);
            if (!r.getOrDefault("sacs", "").contains("*Iron_Ingot/" + nomA + ">" + nomB + ">" + nomA)) {
                dpDefauts.add("chaîne de garde après saisie : " + r);
            }
        }, () -> true, 5, null);
        echap(mc, "dp-a-sac-fin");
        pas("dp-a-inventaire", () -> {
            mc.options.keyShift.setDown(false);
            clicDeLiaison(mc.options.keyInventory);
        }, () -> mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen && attendu(0.5), 8, null);
        pas("dp-a-infobulle", () -> {
            var e = (net.minecraft.client.gui.screens.inventory.InventoryScreen) mc.screen;
            for (var slot : e.getMenu().slots) {
                var s = slot.getItem();
                if (dev.oneforallsurvival.police.EvidenceBag.isSealed(s)
                        && dev.oneforallsurvival.police.EvidenceBag.custody(s).size() >= 3) {
                    dpSouris(mc, e.getGuiLeft() + slot.x + 8, e.getGuiTop() + slot.y + 8);
                    return;
                }
            }
            dpDefauts.add("aucun sac à la chaîne de trois porteurs à l'inventaire de a");
        }, () -> attendu(1.0), 5, "p13-a-infobulle-sac");
        echap(mc, "dp-a-inventaire-fin");
        // 6. Casier, note, extrait.
        pas("dp-a-note", () -> {
            mc.gui.getChat().clearMessages(false);
            mc.player.connection.sendCommand("police note " + nomB + " " + DP_NOTE);
        }, () -> attendu(1.0), 5, null);
        pas("dp-a-casier", () -> mc.player.connection.sendCommand("police record " + nomB), () -> attendu(1.5), 5,
                null);
        pas("dp-a-casier-ouvert", () -> mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen("")),
                () -> attendu(1.0), 5, "p14-a-casier");
        echap(mc, "dp-a-casier-fin");
        pas("dp-a-extrait", () -> mc.player.connection.sendCommand("police extract " + nomB),
                () -> tenirDuo(mc, dpMc("written_book")) && attendu(1.0), 8, null);
        pas("dp-a-livre", () -> {
            dpRegardLibre(mc);
            clicDroitDuo(mc);
        }, () -> mc.screen instanceof net.minecraft.client.gui.screens.inventory.BookViewScreen && attendu(1.0), 8,
                "p15-a-extrait");
        echap(mc, "dp-a-livre-fin");
        // 7. b se déconnecte et revient, se débat, puis se rend.
        pas("dp-a-casier-pose", () -> poser("a_casier"), () -> true, 5, null);
        attendreDrapeau("dp-a-attente-libre", "b_libre", 400);
        pas("dp-a-menottes-neuves", () -> {
            int x = dpOrigine.getX();
            double z = dpOrigine.getZ() + 0.5;
            E2eReseau.rcon("clear " + nomB + " oneforallsurvival:handcuffs");
            E2eReseau.rcon("give " + nomA + " oneforallsurvival:handcuffs 1");
            E2eReseau.rcon("tp " + nomB + " " + (x + 10.5) + " 150 " + z + " 90 5");
            E2eReseau.rcon("tp " + nomA + " " + (x + 8.5) + " 150 " + z + " -90 5");
        }, () -> attendu(2.0), 8, null);
        pas("dp-a-demander-viser", () -> dpTenir(mc, "dp-a-demander-viser", dpMod("handcuffs")), () -> {
            viserLAutreAuCentre(mc);
            return attendu(1.0);
        }, 6, null);
        pas("dp-a-demander", () -> clicDroitDuo(mc), () -> attendu(0.8), 5, "p19-a-demande");
        pas("dp-a-demande", () -> poser("a_demande"), () -> true, 5, null);
        attendreDrapeau("dp-a-attente-rendu", "b_rendu", 40);
        pas("dp-a-cle-viser", () -> dpTenir(mc, "dp-a-cle-viser", dpMod("handcuffs_key")), () -> {
            viserLAutreAuCentre(mc);
            return attendu(1.0);
        }, 6, null);
        pas("dp-a-cle-avant", () -> dpMenottesAvant = compteDuo(mc, dpMod("handcuffs")), () -> true, 5, null);
        pas("dp-a-cle", () -> clicDroitDuo(mc), () -> "false".equals(dpEtat(nomB).get("menotte")) && attendu(1.0), 8,
                "p21-a-cle");
        pas("dp-a-cle-lu", () -> {
            journal("menottes de a : " + dpMenottesAvant + " avant la clé, " + compteDuo(mc, dpMod("handcuffs")) + " après");
            if (compteDuo(mc, dpMod("handcuffs")) != dpMenottesAvant + 1) {
                dpDefauts.add("menottes ouvertes à la clé non revenues à a : "
                        + E2ePoliceServeur.cases(mc.player.getInventory()));
            }
            poser("a_cle");
        }, () -> true, 5, null);
        pas("dp-a-registres", () -> {
            Map<String, String> casier = rconLu("e2epolice casier " + nomB);
            Map<String, String> registre = rconLu("e2epolice journal " + nomB);
            journal("casier de b : " + casier);
            journal("journal de b : " + registre);
            if (!liste(casier.get("lignes")).equals(DP_CASIER)) {
                dpDefauts.add("casier " + casier.get("lignes") + ", attendu " + DP_CASIER);
            }
            List<String> manque = new ArrayList<>(DP_CASIER);
            manque.removeAll(liste(registre.get("lignes")));
            if (!manque.isEmpty() || !liste(registre.get("lignes")).contains("STUN")) {
                dpDefauts.add("au journal manquent " + manque + " ; " + registre);
            }
        }, () -> true, 5, null);
    }

    private static void dpCitoyenne(Minecraft mc, String nomA, String nomB) {
        // 0. b règle son téléphone par de vrais clics (le viseur servira sous les menottes).
        pas("dp-b-case-tel", () -> dpTenir(mc, "dp-b-case-tel", dpMod("phone")), () -> attendu(0.5), 5, null);
        ouvrir(mc, "dp-b-tel-neuf", Lock.SETUP, null);
        assistantJusquAuFond(mc, "dp-b-assistant", "aube", false);
        assistantVersLeCode(mc, "dp-b-assistant", false);
        cliquerCode(mc, "dp-b-choix", CODE);
        pas("dp-b-confirmation", () -> stable(mc, "key-0"), () -> taper(mc, CODE), () -> etat(Lock.UNLOCKED), 10, null);
        toutEstPret(mc, "dp-b-assistant", "aube", null);
        echap(mc, "dp-b-tel-echap");
        // 1. Étourdie : ni coup, ni repas.
        pas("dp-b-pain", () -> {
            dpTenir(mc, "dp-b-pain", dpMc("bread"));
            poser("b_telephone");
        }, () -> true, 5, null);
        pas("dp-b-attente-etourdie", () -> {}, () -> {
            if (!mc.player.hasEffect(dev.oneforallsurvival.police.PoliceRegistry.STUNNED.get())) {
                return false;
            }
            dpVieAvant = (float) dpReel(dpEtat(nomA), "vie");
            dpFaimAvant = (int) dpNombre(dpEtat(nomB), "faim");
            return true;
        }, 60, null);
        pas("dp-b-essaie", () -> {
            viserLAutreAuCentre(mc);
            attaquerDuo(mc);
            mc.options.keyUse.setDown(true);
            clicDroitDuo(mc);
        }, () -> attendu(1.2), 5, "p00-b-etourdie");
        pas("dp-b-essaie-lu", () -> {
            boolean mange = mc.player.isUsingItem();
            mc.options.keyUse.setDown(false);
            Map<String, String> a = dpEtat(nomA);
            Map<String, String> b = dpEtat(nomB);
            int pains = compteDuo(mc, dpMc("bread"));
            String lu = "étourdie : a vie " + a.get("vie") + " (avant " + dpVieAvant + "), b " + b
                    + ", mange au client " + mange + ", pains " + pains;
            journal(lu);
            if (mange || (float) dpReel(a, "vie") < dpVieAvant || dpNombre(b, "faim") != dpFaimAvant || pains != 8) {
                dpDefauts.add(lu);
            }
        }, () -> true, 5, null);
        pas("dp-b-remise", () -> {}, () -> !mc.player.hasEffect(dev.oneforallsurvival.police.PoliceRegistry.STUNNED.get())
                && attendu(1.0), 15, null);
        // 2. Le viseur ouvert quand les menottes arrivent.
        attendreDrapeau("dp-b-attente-a", "a_etourdi", 60);
        pas("dp-b-reprend-tel", () -> dpTenir(mc, "dp-b-reprend-tel", dpMod("phone")), () -> attendu(0.5), 5, null);
        ouvrirEtDeverrouiller(mc, "dp-b-viseur", "app-camera", null);
        pas("dp-b-appareil", () -> stable(mc, "app-camera"), () -> cliquer(mc, "app-camera"),
                () -> mc.screen == null && CameraClient.active() && attendu(1.0), 10, "p02-b-viseur");
        pas("dp-b-viseur-pret", () -> poser("b_viseur"), () -> true, 5, null);
        pas("dp-b-menottee", () -> {}, () -> dev.oneforallsurvival.police.client.RestraintClient.isCuffed(), 90, null);
        pas("dp-b-menottee-lue", () -> {}, () -> attendu(1.5), 5, "p04-b-menottee");
        pas("dp-b-viseur-ferme", () -> {
            Map<String, String> b = dpEtat(nomB);
            journal("menottée : viseur actif " + CameraClient.active() + ", écran " + mc.screen + ", serveur " + b);
            if (CameraClient.active() || mc.screen != null || !"-".equals(b.get("tel"))) {
                dpDefauts.add("viseur " + CameraClient.active() + ", écran " + mc.screen + ", " + b);
            }
        }, () -> true, 5, null);
        // 3. Menottée : rien ne part des mains, aucun bloc ni objet fantôme chez b.
        attendreDrapeau("dp-b-attente-menotte", "a_menotte", 60);
        pas("dp-b-depart", () -> dpDepart = rconLu("e2epolice inv " + nomB).getOrDefault("cases", ""),
                () -> true, 5, null);
        dpGeste("dp-b-jet", () -> {
            dpTenir(mc, "dp-b-jet", dpMc("ender_pearl"));
            dpRegardLibre(mc);
            clicDeLiaison(mc.options.keyDrop);
        });
        dpSansFantome("dp-b-jet-lu", mc, nomB, "p05-b-apres-jet");
        dpGeste("dp-b-jet-seul", () -> {
            dpTenir(mc, "dp-b-jet-seul", dpMc("iron_helmet"));
            clicDeLiaison(mc.options.keyDrop);
        });
        dpSansFantome("dp-b-jet-seul-lu", mc, nomB, null);
        dpGeste("dp-b-echange", () -> {
            dpTenir(mc, "dp-b-echange", dpMc("ender_pearl"));
            clicDeLiaison(mc.options.keySwapOffhand);
        });
        dpSansFantome("dp-b-echange-lu", mc, nomB, null);
        dpGeste("dp-b-coffre", () -> {
            mc.player.getInventory().selected = 8;
            viserPoint(mc, Vec3.atCenterOf(dpOrigine.offset(2, 0, 3)));
            clicDroitDuo(mc);
        });
        dpSansFantome("dp-b-coffre-lu", mc, nomB, null, 2, 0, 3);
        dpGeste("dp-b-porte", () -> {
            viserPoint(mc, Vec3.atCenterOf(dpOrigine.offset(3, 0, 3)));
            clicDroitDuo(mc);
        });
        dpSansFantome("dp-b-porte-lu", mc, nomB, null, 3, 0, 3, 3, 1, 3);
        dpGeste("dp-b-levier", () -> {
            viserPoint(mc, Vec3.atLowerCornerOf(dpOrigine.offset(1, 0, 3)).add(0.5, 0.15, 0.5));
            clicDroitDuo(mc);
        });
        dpSansFantome("dp-b-levier-lu", mc, nomB, null, 1, 0, 3);
        dpGeste("dp-b-pose", () -> {
            dpTenir(mc, "dp-b-pose", dpMc("dirt"));
            viserPoint(mc, Vec3.atLowerCornerOf(dpOrigine.offset(2, -1, 2)).add(0.5, 1.0, 0.5));
            clicDroitDuo(mc);
        });
        dpSansFantome("dp-b-pose-lu", mc, nomB, null, 2, 0, 2);
        dpGeste("dp-b-seau", () -> {
            dpTenir(mc, "dp-b-seau", dpMc("water_bucket"));
            viserPoint(mc, Vec3.atLowerCornerOf(dpOrigine.offset(2, -1, 2)).add(0.5, 1.0, 0.5));
            clicDroitDuo(mc);
        });
        dpSansFantome("dp-b-seau-lu", mc, nomB, null, 2, 0, 2);
        dpGeste("dp-b-casque", () -> {
            dpTenir(mc, "dp-b-casque", dpMc("iron_helmet"));
            dpRegardLibre(mc);
            clicDroitDuo(mc);
        });
        dpSansFantome("dp-b-casque-lu", mc, nomB, "p06-b-apres-casque");
        dpGeste("dp-b-perle", () -> {
            dpTenir(mc, "dp-b-perle", dpMc("ender_pearl"));
            clicDroitDuo(mc);
        });
        dpSansFantome("dp-b-perle-lu", mc, nomB, null);
        dpGeste("dp-b-boule", () -> {
            dpTenir(mc, "dp-b-boule", dpMc("snowball"));
            clicDroitDuo(mc);
        });
        dpSansFantome("dp-b-boule-lu", mc, nomB, null);
        pas("dp-b-repas", () -> {
            dpTenir(mc, "dp-b-repas", dpMc("bread"));
            dpRegardLibre(mc);
            mc.options.keyUse.setDown(true);
            clicDroitDuo(mc);
        }, () -> attendu(2.5), 5, null);
        pas("dp-b-repas-fin", () -> mc.options.keyUse.setDown(false), () -> attendu(0.8), 5, null);
        dpSansFantome("dp-b-repas-lu", mc, nomB, null);
        dpGeste("dp-b-casse", () -> {
            mc.player.getInventory().selected = 8;
            viserPoint(mc, Vec3.atLowerCornerOf(dpOrigine.offset(2, 0, -2)).add(0.5, 0.35, 0.5));
            attaquerDuo(mc);
        });
        dpSansFantome("dp-b-casse-lu", mc, nomB, null, 2, 0, -2);
        pas("dp-b-inventaire", () -> clicDeLiaison(mc.options.keyInventory),
                () -> mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen && attendu(0.8), 8,
                null);
        dpGeste("dp-b-glisser-dehors", () -> {
            var e = (net.minecraft.client.gui.screens.inventory.InventoryScreen) mc.screen;
            // La case 38 du menu d'inventaire est la troisième de la barre (la terre) ; puis un clic hors du cadre.
            var slot = e.getMenu().slots.get(38);
            double x = e.getGuiLeft() + slot.x + 8;
            double y = e.getGuiTop() + slot.y + 8;
            e.mouseClicked(x, y, 0);
            e.mouseReleased(x, y, 0);
            e.mouseClicked(4, 4, 0);
            e.mouseReleased(4, 4, 0);
        });
        echap(mc, "dp-b-inventaire-fin");
        pas("dp-b-glisser-attente", () -> {}, () -> attendu(1.5), 4, null);
        dpSansFantome("dp-b-glisser-lu", mc, nomB, null);
        pas("dp-b-contraintes", () -> poser("b_contraintes"), () -> true, 5, null);
        // 4. Escortée.
        attendreDrapeau("dp-b-attente-escorte", "a_escorte", 60);
        pas("dp-b-escortee", () -> {}, () -> mc.player.getX() - dpOrigine.getX() > 12.0, 30, "p06b-b-escortee");
        attendreDrapeau("dp-b-attente-marche", "a_marche", 60);
        // 5. Fouillée, un objet saisi, un sac ramassé puis saisi.
        attendreDrapeau("dp-b-attente-confisque", "a_confisque", 120);
        pas("dp-b-confisquee", () -> {}, () -> attendu(1.5), 5, "p10b-b-confisquee");
        pas("dp-b-sans-diamants", () -> {
            if (compteDuo(mc, dpMc("diamond")) != 0) {
                dpDefauts.add("diamants encore chez b : " + E2ePoliceServeur.cases(mc.player.getInventory()));
            }
        }, () -> true, 5, null);
        // 6. Déconnexion, puis retour : toujours menottée, le compte n'a pas couru hors ligne.
        attendreDrapeau("dp-b-attente-casier", "a_casier", 200);
        pas("dp-b-avant", () -> {
            Map<String, String> b = dpEtat(nomB);
            dpCompteAvant = dpNombre(b, "compte");
            journal("avant la déconnexion : " + b);
        }, () -> true, 5, null);
        pas("dp-b-depart-jeu", () -> {
            horsLigneVoulu = true;
            mc.tell(() -> {
                if (mc.level != null) {
                    mc.level.disconnect();
                }
                mc.clearLevel(new GenericDirtMessageScreen(Component.translatable("menu.savingLevel")));
                mc.setScreen(new TitleScreen());
            });
        }, () -> mc.level == null && attendu(25.0), 40, null);
        pas("dp-b-reconnexion", () -> {
            dpDernierNs = System.nanoTime();
            mc.tell(() -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(SERVEUR),
                    new ServerData("Lost Island (essai du téléphone)", SERVEUR, false), false));
        }, () -> mc.player != null && mc.level != null && mc.screen == null && mc.levelRenderer.hasRenderedAllChunks()
                && dev.oneforallsurvival.police.client.RestraintClient.isCuffed() && attendu(3.0), 90, "p16-b-reconnectee");
        pas("dp-b-revenue", () -> {
            horsLigneVoulu = false;
            Map<String, String> b = dpEtat(nomB);
            long ecoule = (System.nanoTime() - dpDernierNs) / 1_000_000L;
            long delta = dpNombre(b, "compte") - dpCompteAvant;
            String lu = "compte avant " + dpCompteAvant + " ms, après " + b.get("compte") + " ms : +" + delta
                    + " ms ; reconnexion en " + ecoule + " ms, 25 s passées hors ligne";
            journal(lu + " ; " + b);
            if (!"true".equals(b.get("menotte")) || delta < 0 || delta > ecoule + 2500) {
                dpDefauts.add("menottée " + b.get("menotte") + ", " + lu);
            }
        }, () -> true, 5, null);
        // 7. Se débattre : jamais tant que le tirage l'interdit, puis libre.
        pas("dp-b-lutte-interdite", () -> {
            E2eReseau.rcon("e2epolice lutte 100");
            mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), GLFW.GLFW_KEY_X,
                    GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_X), GLFW.GLFW_PRESS, 0);
        }, () -> attendu(5.0), 8, "p17-b-se-debat");
        dpReleve("dp-b-lutte-sans-succes", nomB, Map.of("menotte", "true", "lutte", "true"), null);
        pas("dp-b-lutte", () -> E2eReseau.rcon("e2epolice lutte 0"),
                () -> !dev.oneforallsurvival.police.client.RestraintClient.isCuffed(), 6, null);
        pas("dp-b-relache", () -> {
            mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), GLFW.GLFW_KEY_X,
                    GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_X), GLFW.GLFW_RELEASE, 0);
            E2eReseau.rcon("e2epolice libre");
        }, () -> attendu(1.5), 5, "p18-b-liberee");
        pas("dp-b-libre-lu", () -> {
            Map<String, String> sol = rconLu("e2epolice sol " + nomB);
            int sur = compteDuo(mc, dpMod("handcuffs"));
            Map<String, String> a = dpEtat(nomA);
            String chezA = rconLu("e2epolice inv " + nomA).getOrDefault("cases", "");
            Map<String, String> b = dpEtat(nomB);
            // Les menottes tombent aux pieds : au sol, reprises par b, ou ramassées par a s'il est à portée. Une seule.
            int enTout = sur + dpTotaux(chezA).getOrDefault("oneforallsurvival:handcuffs", 0)
                    + (sol.getOrDefault("objets", "").contains("handcuffs*1") ? 1 : 0);
            String lu = "libérée en se débattant : au sol " + sol.get("objets") + ", chez b " + sur + ", chez a " + chezA
                    + " ; a en " + a.get("x") + " " + a.get("z") + ", b en " + b.get("x") + " " + b.get("z");
            journal(lu);
            if (enTout != 1) {
                dpDefauts.add(enTout + " paire(s) de menottes après la lutte : " + lu);
            }
            poser("b_libre");
        }, () -> true, 5, null);
        // 8. Se rendre par le lien du chat.
        attendreDrapeau("dp-b-attente-demande", "a_demande", 60);
        pas("dp-b-chat", () -> mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen("")), () -> attendu(1.0), 5,
                "p20-b-demande");
        pas("dp-b-se-rendre", () -> {
            var chat = mc.gui.getChat();
            for (int y = mc.getWindow().getGuiScaledHeight() - 20; y > 20; y--) {
                for (int x = 2; x < 340; x += 2) {
                    var style = chat.getClickedComponentStyleAt(x, y);
                    if (style != null && style.getClickEvent() != null
                            && style.getClickEvent().getValue().startsWith("/police surrender")) {
                        journal("lien « Se rendre » cliqué en " + x + " " + y);
                        mc.screen.mouseClicked(x, y, 0);
                        return;
                    }
                }
            }
            echec("dp-b-se-rendre", "lien « Se rendre » introuvable au chat");
        }, () -> dev.oneforallsurvival.police.client.RestraintClient.isCuffed() && attendu(1.0), 8, null);
        pas("dp-b-chat-ferme", () -> {
            if (mc.screen != null) {
                mc.setScreen(null);
            }
        }, () -> attendu(0.8), 5, null);
        pas("dp-b-rendue", () -> poser("b_rendu"), () -> true, 5, null);
        attendreDrapeau("dp-b-attente-cle", "a_cle", 60);
        pas("dp-b-libre-a-la-cle", () -> {
            if (dev.oneforallsurvival.police.client.RestraintClient.isCuffed()) {
                dpDefauts.add("toujours menottée après la clé");
            }
        }, () -> attendu(0.5), 5, "p22-b-liberee-a-la-cle");
    }

    // --- Rejeu à deux clients des points de M2 non prouvés (lot M2, tâche 11) ---------------------------------------------

    private static boolean aTerreClient(Minecraft mc) {
        return mc.player.hasEffect(dev.oneforallsurvival.medical.MedicalRegistry.DOWNED.get());
    }

    /** Le temps restant que le client lit sur son effet « À terre », en secondes (0 sans l'effet). */
    private static double restantClient(Minecraft mc) {
        var e = mc.player.getEffect(dev.oneforallsurvival.medical.MedicalRegistry.DOWNED.get());
        return e == null ? 0.0 : e.getDuration() / 20.0;
    }

    private static double convalescenceClient(Minecraft mc) {
        var e = mc.player.getEffect(dev.oneforallsurvival.medical.MedicalRegistry.CONVALESCENT.get());
        return e == null ? 0.0 : e.getDuration() / 20.0;
    }

    /** Le vrai clic gauche du jeu ({@code Minecraft.startAttack}). */
    private static void attaquerDuo(Minecraft mc) {
        try {
            java.lang.reflect.Method m = Minecraft.class.getDeclaredMethod("startAttack");
            m.setAccessible(true);
            m.invoke(mc);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Tourne le regard vers un point du monde. */
    private static void viserPoint(Minecraft mc, net.minecraft.world.phys.Vec3 cible) {
        net.minecraft.world.phys.Vec3 d = cible.subtract(mc.player.getEyePosition());
        double h = Math.sqrt(d.x * d.x + d.z * d.z);
        float lacet = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0);
        mc.player.setYRot(lacet);
        mc.player.setYHeadRot(lacet);
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, h)));
    }

    private static void viserLAutreAuCentre(Minecraft mc) {
        var o = lAutre(mc);
        if (o != null) {
            viserPoint(mc, o.getBoundingBox().getCenter());
        }
    }

    /** Ce que ce client sait de lui-même : posture, sommeil, vol plané, sol, boîte, effets. */
    private static String vuDeSoi(Minecraft mc) {
        var p = mc.player;
        return String.format(Locale.ROOT, "client : posture %s, dort %b, plane %b, sol %b, hauteur de boîte %.2f, y %.2f, "
                        + "à terre %b (%.1f s), convalescent %b (%.1f s)", p.getPose(), p.isSleeping(), p.isFallFlying(),
                p.onGround(), p.getBbHeight(), p.getY(), aTerreClient(mc), restantClient(mc),
                p.hasEffect(dev.oneforallsurvival.medical.MedicalRegistry.CONVALESCENT.get()), convalescenceClient(mc));
    }

    private static final double[] RAMPE = new double[3];

    /** Deux pas : avancer {@code secondes} (touche avant tenue) et mesurer ; échec sous {@code mini} blocs. */
    private static void ramper(Minecraft mc, String nom, double secondes, double mini) {
        pas(nom + "-depart", () -> {
            RAMPE[0] = mc.player.getX();
            RAMPE[2] = mc.player.getZ();
            mc.options.keyUp.setDown(true);
        }, () -> attendu(secondes), secondes + 5, null);
        pas(nom + "-mesure", () -> {
            mc.options.keyUp.setDown(false);
            double d = Math.hypot(mc.player.getX() - RAMPE[0], mc.player.getZ() - RAMPE[2]);
            journal(String.format(Locale.ROOT, "%s : %.2f bloc(s) en %.1f s, posture %s", nom, d, secondes, mc.player.getPose()));
            if (d < mini) {
                echec(nom + "-mesure", String.format(Locale.ROOT, "%.2f bloc(s) seulement (mini %.2f) : bloqué ?", d, mini));
            }
        }, () -> true, 5, null);
    }

    private static boolean leLevierEstEnMarche(String x, String y, String z) {
        return E2eReseau.rcon("execute if block " + x + " " + y + " " + z + " minecraft:lever[powered=true]")
                .contains("passed");
    }

    private static int cx;
    private static int cz;
    private static final double[] POMME = new double[2];
    private static boolean usageVu;

    /**
     * Mode {@code duo-aterre-cas} (lot M2, tâche 11), serveur dédié sans le pack : a (Robin, citoyen) et b (Maëlle,
     * médecin). Les cas limites du joueur à terre, à deux vrais clients : (1) a dort dans un lit, b le frappe vraiment
     * (épée, clic gauche) : a est à terre, hors du lit, rampe ; (2) a plane aux élytres, le joueur d'essai de la console
     * le frappe (b ne peut pas atteindre un planeur) : a cesse de planer, tombe, rampe ; (3) témoins du clic droit :
     * debout, a mange une pomme et bascule un levier ; à terre, ni l'un ni l'autre, et un temps restant ramené par la
     * console se lit au client ; (4) les vues rapprochées d'un autre joueur (relevé, debout, couché) à 1280 x 720.
     */
    private static void composerDuoATerreCas(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        pas("dc-pret", () -> {
            journal("duo-aterre-cas : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("dc-attente-b", "b_pret", 300);
            pas("dc-scene", () -> {
                BlockPos o = mc.player.blockPosition();
                cx = o.getX();
                cz = o.getZ();
                int x = cx;
                int z = cz;
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("deop " + nomA), E2eReseau.rcon("deop " + nomB),
                        E2eReseau.rcon("difficulty easy"), E2eReseau.rcon("setworldspawn " + (x + 3000) + " 150 " + (z + 3000)), // la protection du point d'apparition refuse levier et lit aux joueurs sans droits
                        E2eReseau.rcon("gamerule naturalRegeneration false"),
                        E2eReseau.rcon("gamerule doMobSpawning false"), E2eReseau.rcon("gamerule doDaylightCycle false"),
                        E2eReseau.rcon("time set 18000"), E2eReseau.rcon("weather clear"), E2eReseau.rcon("e2eaterre ranger"),
                        E2eReseau.rcon("fill " + (x - 6) + " 149 " + (z - 6) + " " + (x + 8) + " 149 " + (z + 6) + " minecraft:smooth_stone"),
                        E2eReseau.rcon("fill " + (x - 6) + " 150 " + (z - 6) + " " + (x + 8) + " 156 " + (z + 6) + " minecraft:air"),
                        E2eReseau.rcon("gamemode survival " + nomA), E2eReseau.rcon("gamemode survival " + nomB),
                        E2eReseau.rcon("role set " + nomA + " citoyen"), E2eReseau.rcon("role set " + nomB + " medecin"),
                        E2eReseau.rcon("clear " + nomA), E2eReseau.rcon("clear " + nomB),
                        E2eReseau.rcon("give " + nomA + " minecraft:apple 4"),
                        E2eReseau.rcon("give " + nomB + " minecraft:iron_sword 1"),
                        E2eReseau.rcon("e2esoins soigner " + nomA), E2eReseau.rcon("e2esoins soigner " + nomB),
                        E2eReseau.rcon("e2eaterre faim " + nomA + " 10"),
                        // Un lit (pied puis tête, tête au sud) et un levier au sol.
                        E2eReseau.rcon("setblock " + (x - 2) + " 150 " + (z + 2) + " minecraft:red_bed[facing=south,part=foot]"),
                        E2eReseau.rcon("setblock " + (x - 2) + " 150 " + (z + 3) + " minecraft:red_bed[facing=south,part=head]"),
                        E2eReseau.rcon("setblock " + (x + 1) + " 150 " + (z - 3) + " minecraft:lever[face=floor,facing=north,powered=false]"),
                        E2eReseau.rcon("tp " + nomA + " " + (x + 0.5) + " 150 " + (z + 0.5) + " -90 5"),
                        E2eReseau.rcon("tp " + nomB + " " + (x + 4.5) + " 150 " + (z + 0.5) + " 90 5"));
                journal("scène : " + noteServeur);
            }, () -> attendu(2.0), 15, null);
            pas("dc-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        } else {
            attendreDrapeau("dc-attente-scene", "a_scene", 300);
        }

        // ---- 1. Un dormeur dans un lit, frappé par b ----
        if (DUO_A) {
            pas("dc-a-lit-place", () -> {
                E2eReseau.rcon("e2esoins plancher " + nomA); // blessé : un coup de b est mortel
                E2eReseau.rcon("tp " + nomA + " " + (cx - 0.5) + " 150 " + (cz + 2.5) + " 90 30");
                E2eReseau.rcon("tp " + nomB + " " + (cx - 2.5) + " 150 " + (cz + 2.5) + " -90 5");
            }, () -> attendu(1.5), 10, null);
            pas("dc-a-lit-coucher", () -> {
                BlockPos tete = new BlockPos(cx - 2, 150, cz + 3);
                var res = mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND,
                        new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(tete),
                                Direction.UP, tete, false));
                journal("clic droit sur le lit : " + res);
            }, () -> mc.player.isSleeping() && attendu(1.0), 8, "dc01-a-dort");
            pas("dc-a-lit-lu-avant", () -> {
                Map<String, String> lu = rconLu("e2eaterre etat " + moi);
                journal("avant le coup : " + vuDeSoi(mc) + " ; serveur " + lu);
                List<String> ecarts = TelephoneBilan.ecarts(lu, Map.of("dort", "true", "aterre", "false"));
                if (!ecarts.isEmpty()) {
                    echec("dc-a-lit-lu-avant", String.join(" ; ", ecarts));
                }
                poser("a_lit");
            }, () -> true, 5, null);
            attendreDrapeau("dc-a-lit-attente-coup", "b_coup_lit", 60);
            pas("dc-a-lit-lu", () -> {
                Map<String, String> lu = rconLu("e2eaterre etat " + moi);
                journal("après le coup : " + vuDeSoi(mc) + " ; serveur " + lu);
                List<String> ecarts = new ArrayList<>(TelephoneBilan.ecarts(lu, Map.of("aterre", "true", "vivant", "true",
                        "dort", "false", "effet", "true")));
                if (mc.player.isSleeping()) {
                    ecarts.add("le client dort encore");
                }
                if (mc.player.getPose() != net.minecraft.world.entity.Pose.SWIMMING) {
                    ecarts.add("posture " + mc.player.getPose() + " au lieu de SWIMMING");
                }
                if (!ecarts.isEmpty()) {
                    echec("dc-a-lit-lu", String.join(" ; ", ecarts));
                }
            }, () -> attendu(1.0), 5, "dc02-a-hors-du-lit");
            ramper(mc, "dc-a-lit-ramper", 2.0, 0.3);
            pas("dc-a-lit-fin", () -> {
                E2eReseau.rcon("medical revive " + nomA);
                E2eReseau.rcon("e2eaterre apaiser " + nomA);
                poser("a_lit_fin");
            }, () -> attendu(1.0), 5, null);
        } else {
            attendreDrapeau("dc-b-lit-attente", "a_lit", 120);
            pas("dc-b-lit-viser", () -> viserLAutreAuCentre(mc), () -> attendu(2.0), 5, null);
            pas("dc-b-lit-coup", () -> {
                tenirDuo(mc, new ResourceLocation("minecraft", "iron_sword"));
                viserLAutreAuCentre(mc);
                journal("b vise : " + mc.hitResult);
                attaquerDuo(mc);
            }, () -> attendu(1.0), 5, null);
            pas("dc-b-lit-verifier", () -> {
                Map<String, String> lu = rconLu("e2eaterre etat " + nomA);
                journal("b a frappé le dormeur : a " + lu);
                if (!"true".equals(lu.get("aterre"))) {
                    echec("dc-b-lit-verifier", "le coup réel de b n'a pas mis a à terre : " + lu);
                }
                poser("b_coup_lit");
            }, () -> attendu(0.5), 5, "dc03-b-voit-a-hors-du-lit");
            attendreDrapeau("dc-b-lit-attente-fin", "a_lit_fin", 60);
        }

        // ---- 2. Un planeur aux élytres, mis à terre en plein vol ----
        if (DUO_A) {
            pas("dc-a-vol-place", () -> {
                E2eReseau.rcon("item replace entity " + nomA + " armor.chest with minecraft:elytra");
                E2eReseau.rcon("tp " + nomA + " " + (cx + 0.5) + " 190 " + (cz + 0.5) + " -90 20");
                E2eReseau.rcon("tp " + nomB + " " + (cx + 4.5) + " 150 " + (cz + 0.5) + " 90 5");
            }, () -> attendu(0.8) && !mc.player.onGround(), 8, null);
            pas("dc-a-vol-planer", () -> {
                boolean ok = mc.player.tryToStartFallFlying();
                if (ok) {
                    mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket(mc.player,
                            net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
                }
                journal("départ du vol plané : " + ok);
            }, () -> mc.player.isFallFlying() && attendu(1.5), 8, null);
            pas("dc-a-vol-coup", () -> {
                journal("en vol : " + vuDeSoi(mc) + " ; vitesse " + String.format(Locale.ROOT, "%.2f", mc.player.getDeltaMovement().length()));
                noteServeur = E2eReseau.rcon("e2eaterre frapper " + moi + " 1000 1");
                journal("coup mortel en plein vol : " + noteServeur);
            }, () -> aTerreClient(mc) && attendu(1.2), 10, null);
            pas("dc-a-vol-lu", () -> {
                Map<String, String> lu = rconLu("e2eaterre etat " + moi);
                journal("1,2 s après le coup : " + vuDeSoi(mc) + " ; serveur " + lu);
                List<String> ecarts = new ArrayList<>(TelephoneBilan.ecarts(lu, Map.of("aterre", "true", "vivant", "true",
                        "plane", "false")));
                if (mc.player.isFallFlying()) {
                    ecarts.add("le client plane encore");
                }
                if (!ecarts.isEmpty()) {
                    echec("dc-a-vol-lu", String.join(" ; ", ecarts));
                }
            }, () -> true, 5, "dc04-a-en-chute");
            pas("dc-a-vol-sol", () -> journal("attente du sol"), () -> mc.player.onGround() && attendu(0.5), 60, null);
            pas("dc-a-vol-sol-lu", () -> {
                Map<String, String> lu = rconLu("e2eaterre etat " + moi);
                journal("au sol : " + vuDeSoi(mc) + " ; serveur " + lu);
                List<String> ecarts = new ArrayList<>(TelephoneBilan.ecarts(lu, Map.of("aterre", "true", "vivant", "true",
                        "plane", "false", "sol", "true", "pose", "SWIMMING")));
                if (mc.player.getPose() != net.minecraft.world.entity.Pose.SWIMMING) {
                    ecarts.add("posture " + mc.player.getPose());
                }
                if (!ecarts.isEmpty()) {
                    echec("dc-a-vol-sol-lu", String.join(" ; ", ecarts));
                }
            }, () -> attendu(1.0), 5, "dc05-a-au-sol");
            ramper(mc, "dc-a-vol-ramper", 2.0, 0.3);
            pas("dc-a-vol-fin", () -> {
                E2eReseau.rcon("e2eaterre ranger");
                E2eReseau.rcon("medical revive " + nomA);
                E2eReseau.rcon("e2eaterre apaiser " + nomA);
                E2eReseau.rcon("item replace entity " + nomA + " armor.chest with minecraft:air");
                E2eReseau.rcon("tp " + nomA + " " + (cx + 0.5) + " 150 " + (cz + 0.5) + " -90 5");
                poser("a_vol_fin");
            }, () -> attendu(1.5), 5, null);
        } else {
            attendreDrapeau("dc-b-vol-attente", "a_vol_fin", 150);
        }

        // ---- 3. Le clic droit : debout, puis à terre ----
        if (DUO_A) {
            pas("dc-a-temoin-pomme", () -> {
                tenirDuo(mc, POMME_ID);
                mc.player.setXRot(-40f);
                POMME[0] = compteDuo(mc, POMME_ID);
                POMME[1] = mc.player.getFoodData().getFoodLevel();
                mc.options.keyUse.setDown(true);
            }, () -> attendu(2.6), 10, null);
            pas("dc-a-temoin-pomme-lu", () -> {
                mc.options.keyUse.setDown(false);
                int pommes = compteDuo(mc, POMME_ID);
                int faim = mc.player.getFoodData().getFoodLevel();
                journal("debout, pomme tenue 2,6 s : pommes " + (int) POMME[0] + " -> " + pommes + ", faim " + (int) POMME[1] + " -> " + faim);
                if (pommes != POMME[0] - 1 || faim <= POMME[1]) {
                    echec("dc-a-temoin-pomme-lu", "la pomme debout n'a pas été mangée : " + pommes + " pommes, faim " + faim);
                }
                POMME[0] = pommes;
                POMME[1] = faim;
            }, () -> attendu(0.4), 5, null);
            pas("dc-a-temoin-levier", () -> {
                E2eReseau.rcon("tp " + nomA + " " + (cx + 1.5) + " 150 " + (cz - 1.5) + " 180 30");
            }, () -> attendu(1.0), 5, null);
            pas("dc-a-temoin-levier-viser", () -> {
                mc.player.getInventory().selected = 8; // case vide : le clic va au levier
                viserPoint(mc, new net.minecraft.world.phys.Vec3(cx + 1.5, 150.08, cz - 2.5));
            }, () -> attendu(0.8), 5, null);
            pas("dc-a-temoin-levier-clic", () -> {
                journal("a vise : " + (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult h ? h.getBlockPos() + " " + mc.level.getBlockState(h.getBlockPos()).getBlock() : mc.hitResult));
                clicDroitDuo(mc);
            }, () -> attendu(0.8), 5, null);
            pas("dc-a-temoin-levier-lu", () -> {
                boolean marche = leLevierEstEnMarche(Integer.toString(cx + 1), "150", Integer.toString(cz - 3));
                journal("debout, clic sur le levier : en marche " + marche);
                if (!marche) {
                    echec("dc-a-temoin-levier-lu", "le levier ne s'est pas actionné debout");
                }
            }, () -> attendu(0.4), 5, "dc06-a-levier-debout");
            // À terre.
            pas("dc-a-aterre-coup", () -> {
                noteServeur = E2eReseau.rcon("e2eaterre frapper " + moi + " 1000 1");
                E2eReseau.rcon("e2eaterre ranger");
                tenirDuo(mc, POMME_ID);
                mc.player.setXRot(-40f);
            }, () -> aTerreClient(mc) && attendu(1.2), 10, null);
            pas("dc-a-aterre-pomme", () -> {
                POMME[0] = compteDuo(mc, POMME_ID);
                POMME[1] = mc.player.getFoodData().getFoodLevel();
                usageVu = false;
                mc.options.keyUse.setDown(true);
            }, () -> {
                usageVu |= mc.player.isUsingItem();
                return attendu(2.6);
            }, 10, null);
            pas("dc-a-aterre-pomme-lu", () -> {
                boolean usage = usageVu;
                mc.options.keyUse.setDown(false);
                int pommes = compteDuo(mc, POMME_ID);
                int faim = mc.player.getFoodData().getFoodLevel();
                journal("à terre, pomme tenue 2,6 s : usage vu au client " + usage + ", pommes " + (int) POMME[0] + " -> " + pommes + ", faim "
                        + (int) POMME[1] + " -> " + faim);
                if (usage || pommes != POMME[0] || faim != POMME[1]) {
                    echec("dc-a-aterre-pomme-lu", "la pomme a servi à terre : usage " + usage + ", pommes " + pommes + ", faim " + faim);
                }
            }, () -> attendu(0.4), 5, "dc07-a-pomme-refusee");
            pas("dc-a-aterre-levier-place", () -> {
                E2eReseau.rcon("tp " + nomA + " " + (cx + 1.5) + " 150 " + (cz - 1.5) + " 180 30");
                E2eReseau.rcon("setblock " + (cx + 1) + " 150 " + (cz - 3) + " minecraft:lever[face=floor,facing=north,powered=false]");
            }, () -> attendu(1.0), 5, null);
            pas("dc-a-aterre-levier-viser", () -> {
                mc.player.getInventory().selected = 8;
                viserPoint(mc, new net.minecraft.world.phys.Vec3(cx + 1.5, 150.08, cz - 2.5));
            }, () -> attendu(0.8), 5, null);
            pas("dc-a-aterre-levier-clic", () -> {
                journal("a, couché, vise : " + (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult h ? h.getBlockPos() + " " + mc.level.getBlockState(h.getBlockPos()).getBlock() : mc.hitResult));
                clicDroitDuo(mc);
            }, () -> attendu(0.8), 5, null);
            pas("dc-a-aterre-levier-lu", () -> {
                boolean marcheServeur = leLevierEstEnMarche(Integer.toString(cx + 1), "150", Integer.toString(cz - 3));
                boolean marcheClient = mc.level.getBlockState(new BlockPos(cx + 1, 150, cz - 3))
                        .getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED);
                journal("à terre, clic sur le levier : en marche au serveur " + marcheServeur + ", vu du client " + marcheClient);
                if (marcheServeur || marcheClient) {
                    echec("dc-a-aterre-levier-lu", "le levier s'est actionné à terre (serveur " + marcheServeur + ", client " + marcheClient + ")");
                }
            }, () -> attendu(0.4), 5, "dc08-a-levier-refuse");
            // Un temps restant ramené par la console doit se lire au client (le bandeau).
            pas("dc-a-resynchro", () -> {
                journal("avant : " + String.format(Locale.ROOT, "%.1f s", restantClient(mc)) + " au client ; "
                        + E2eReseau.rcon("e2eaterre reste " + moi + " 1200"));
            }, () -> attendu(4.0), 10, null);
            pas("dc-a-resynchro-lu", () -> {
                double s = restantClient(mc);
                journal(String.format(Locale.ROOT, "4 s après avoir ramené le temps à 60 s : %.1f s au client", s));
                if (s > 58.0 || s < 50.0) {
                    echec("dc-a-resynchro-lu", String.format(Locale.ROOT, "le client lit %.1f s (attendu 50 à 58)", s));
                }
            }, () -> true, 5, "dc09-a-bandeau-ramene");
            pas("dc-a-temoins-fin", () -> {
                E2eReseau.rcon("medical revive " + nomA);
                E2eReseau.rcon("e2eaterre apaiser " + nomA);
                poser("a_temoins_fin");
            }, () -> attendu(1.0), 5, null);
        } else {
            attendreDrapeau("dc-b-temoins-attente", "a_temoins_fin", 150);
        }

        // ---- 4. Les surfaces blanches : un autre joueur vu de très près, relevé puis couché ----
        if (DUO_A) {
            pas("dc-a-vue-place", () -> {
                E2eReseau.rcon("time set noon");
                E2eReseau.rcon("tp " + nomA + " " + (cx + 0.5) + " 150 " + (cz + 0.5) + " -90 0");
                E2eReseau.rcon("tp " + nomB + " " + (cx + 1.4) + " 150 " + (cz + 0.5) + " 90 0");
            }, () -> attendu(1.5), 5, null);
            pas("dc-a-vue-b", () -> viserLAutreAuCentre(mc), () -> attendu(1.0), 5, "dc10-a-b-en-face");
            pas("dc-a-vue-figurant-place", () -> {
                E2eReseau.rcon("tp " + nomB + " " + (cx + 6.5) + " 150 " + (cz + 4.5) + " 90 0");
                journal("figurant : " + E2eReseau.rcon("e2eaterre figurant " + AGRESSEUR_DUO + " " + (cx + 1.4) + " 150 " + (cz + 0.5) + " false"));
                E2eReseau.rcon("tp " + AGRESSEUR_DUO + " " + (cx + 1.4) + " 150 " + (cz + 0.5) + " 90 0");
            }, () -> attendu(2.0), 5, null);
            pas("dc-a-vue-figurant", () -> {
                mc.player.setYRot(-90f);
                mc.player.setXRot(0f);
                for (var j : mc.level.players()) {
                    journal(String.format(Locale.ROOT, "joueur vu : « %s » à %.2f bloc, peau %s, modèle %s, lumière %d", j.getGameProfile().getName(),
                            j.distanceTo(mc.player), j.getSkinTextureLocation(), j.getModelName(),
                            mc.level.getLightEngine().getRawBrightness(j.blockPosition(), 0)));
                }
            }, () -> attendu(1.0), 5, "dc11-a-figurant-en-face");
            pas("dc-a-vue-aterre", () -> {
                E2eReseau.rcon("e2eaterre ranger");
                E2eReseau.rcon("tp " + nomB + " " + (cx + 1.4) + " 150 " + (cz + 0.5) + " 90 0");
                noteServeur = E2eReseau.rcon("e2eaterre frapper " + moi + " 1000 1");
                E2eReseau.rcon("e2eaterre ranger");
            }, () -> aTerreClient(mc) && attendu(1.5), 10, null);
            pas("dc-a-vue-aterre-regard", () -> {
                viserLAutreAuCentre(mc);
                mc.player.setXRot(-10f);
                poser("a_vue");
            }, () -> attendu(1.0), 5, "dc12-a-aterre-b-tout-pres");
            // Les surfaces blanches (revue du 09/12) : d'où viennent-elles ? particules, interface ou monde.
            pas("dc-a-blanc-journal", () -> journal("à terre de jour : particules « " + mc.particleEngine.countParticles() + " », effets "
                    + mc.player.getActiveEffects().stream().map(e -> e.getEffect().getDescriptionId() + (e.isVisible() ? "(visible)" : "")).toList()
                    + ", entités proches " + mc.level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,
                            mc.player.getBoundingBox().inflate(4.0)).stream().map(e -> e.getType().toString()).toList()),
                    () -> attendu(0.5), 5, "dc15-a-aterre-de-jour");
            pas("dc-a-blanc-sans-hud", () -> mc.options.hideGui = true, () -> attendu(0.6), 5, "dc16-a-aterre-sans-interface");
            pas("dc-a-blanc-sans-particules", () -> {
                mc.options.hideGui = false;
                mc.options.particles().set(net.minecraft.client.ParticleStatus.MINIMAL);
            }, () -> attendu(0.6), 5, "dc17-a-aterre-particules-minimales");
            pas("dc-a-blanc-rendu", () -> mc.options.particles().set(net.minecraft.client.ParticleStatus.ALL), () -> attendu(0.2), 5, null);
            pas("dc-a-vue-fin", () -> {
                E2eReseau.rcon("medical revive " + nomA);
                E2eReseau.rcon("e2eaterre apaiser " + nomA);
            }, () -> attendu(0.5), 5, "dc13-a-releve-b-tout-pres");
        } else {
            attendreDrapeau("dc-b-vue-attente", "a_vue", 120);
            pas("dc-b-vue", () -> viserLAutreAuCentre(mc), () -> attendu(1.0), 5, "dc14-b-voit-a-couche-tout-pres");
        }
        pas("dc-fin", () -> {
            if (DUO_A) {
                E2eReseau.rcon("e2eaterre ranger");
            }
            poser(ROLE + "_fin");
        }, () -> true, 5, null);
        attendreDrapeau("dc-attente-fin-autre", autreRole() + "_fin", 120);
    }

    // --- L'App Store et ses applis à deux vrais clients (lot T5, tâche 12) -------------------------------------------------

    private static final String STORE_NOTE_1 = "Cacher la lampe sous la barque.";
    private static final String STORE_NOTE_2 = "Revenir demain soir.";
    private static final String STORE_TITRE = "Cordes à vendre";
    private static final String STORE_PRIX = "3 cuivres";
    private static final String STORE_TEXTE = "Cordes solides au quai.";
    private static final String STORE_MESSAGE = "Je prends les cordes.";
    private static int achatsAvant;
    /** Où se tient b avant d'aller voir la Carte de loin. */
    private static BlockPos placeCarte;

    /**
     * La preuve de l'App Store et de ses applis, par de vrais clics et de vraies touches : a touche « Obtenir » (Notes,
     * 50 cuivres) deux fois de suite : un seul achat parti, une ligne au registre, Notes à l'accueil. b, sans pièces :
     * « Pas assez de pièces », rien retiré ; la console passe le prix à 75 entre l'affichage et l'achat : « Le prix a
     * changé » ; en mode avion : téléchargement refusé. a écrit une note, la relit après reconnexion. L'équipe publie
     * Annonces et la Carte : b les obtient, a obtient Annonces et publie avec son numéro ; b « Contacter » ouvre Messages
     * vers a, qui reçoit sa réponse ; b voit à la Carte l'antenne qu'il a captée, son état inconnu sans réseau. Aucun
     * texte de note, d'annonce ou de message n'est écrit au journal.
     */
    private static void composerStore(Minecraft mc, String moi) {
        acteurSansAttente("zero");
        temoin("zero");
        if (DUO_A) {
            composerStoreA(mc, moi);
        } else {
            composerStoreB(mc, moi);
        }
    }

    private static void composerStoreA(Minecraft mc, String moi) {
        // 1. Deux touchers d'« Obtenir » à la suite : un seul achat.
        ouvrirEtDeverrouiller(mc, "store-a", "app-store", "s01-a-accueil");
        clic(mc, "store-a-ouvrir", "app-store", () -> stable(mc, "store-get-notes") && attendu(1.0), 15, "s02-a-magasin");
        pas("store-a-avant", () -> achatsAvant = SORTES_DU_PONT.getOrDefault("storeBuy", 0), () -> true, 2, null);
        clic(mc, "store-a-obtenir", "store-get-notes", () -> attendu(0.15), 5, null);
        pas("store-a-obtenir-encore", () -> cliquer(mc, "store-get-notes"), () -> attendu(0.35), 5, "s03-a-barre");
        voirOmbre(mc, "store-a-installee", installee("notes"), x -> x.get("o").getAsBoolean(), "s04-a-installee");
        pas("store-a-un-seul", () -> {
            int partis = SORTES_DU_PONT.getOrDefault("storeBuy", 0) - achatsAvant;
            journal("deux touchers d'« Obtenir » : " + partis + " achat(s) parti(s) de la page");
            if (partis != 1) {
                echec("store-a-un-seul", partis + " achats partis pour deux touchers");
            }
        }, () -> true, 2, null);
        releveDuo("store-a-releve-1", "e2etel duo applis " + moi,
                Map.of("installees", "[notes]", "achetees", "[notes]", "achats", "1", "paye", "50", "puits", "50"));
        releveDuo("store-a-pieces-1", "e2etel duo pieces " + moi, Map.of("pieces", "50"));
        acteur("achat");

        // 2. Notes à l'accueil ; une note de deux lignes (Entrée), enregistrée, relue après reconnexion.
        clic(mc, "store-a-fermer", "store-close", () -> stable(mc, "app-notes") && attendu(1.0), 10,
                "s05-a-notes-a-l-accueil");
        clic(mc, "store-a-notes", "app-notes", () -> stable(mc, "nt-add") && attendu(1.0), 10, null);
        clic(mc, "store-a-nouvelle", "nt-add", () -> stable(mc, "nt-input") && attendu(0.6), 10, null);
        saisirOmbre(mc, "store-a-ligne-1", "nt-input", STORE_NOTE_1, null);
        entreeOmbre(mc, "store-a-entree");
        pas("store-a-ligne-2", () -> {
            ecrire(mc, STORE_NOTE_2);
            releveDemande = false;
        }, () -> pageDit(mc, NOTE_SAISIE, x -> noteEntiere(x)) != null && attendu(0.8), 10, "s06-a-note-ecrite");
        clic(mc, "store-a-enregistrer", "nt-save", () -> attendu(0.3), 10, null);
        voirOmbre(mc, "store-a-enregistree", "{n:document.querySelectorAll('#nt-list .nt-row').length,e:document"
                + ".getElementById('mi-notes').classList.contains('is-edit')}",
                x -> x.get("n").getAsInt() == 1 && !x.get("e").getAsBoolean(), "s07-a-notes");
        echap(mc, "store-a-echap");
        pas("store-a-depart", () -> {
            horsLigneVoulu = true;
            mc.tell(() -> {
                if (mc.level != null) {
                    mc.level.disconnect();
                }
                mc.clearLevel(new GenericDirtMessageScreen(Component.translatable("menu.savingLevel")));
                mc.setScreen(new TitleScreen());
            });
        }, () -> mc.level == null && attendu(3.0), 20, null);
        pas("store-a-reconnexion", () -> mc.tell(() -> ConnectScreen.startConnecting(new TitleScreen(), mc,
                ServerAddress.parseString(SERVEUR), new ServerData("Lost Island (essai du téléphone)", SERVEUR, false), false)),
                () -> mc.player != null && mc.level != null && mc.screen == null && mc.levelRenderer.hasRenderedAllChunks()
                        && attendu(4.0), 90, null);
        pas("store-a-revenu", () -> horsLigneVoulu = false, () -> true, 1, null);
        ouvrirEtDeverrouiller(mc, "store-a-retour", "app-notes", null);
        clic(mc, "store-a-notes-retour", "app-notes", () -> stable(mc, "nt-row-1") && attendu(1.0), 15, null);
        clic(mc, "store-a-relire", "nt-row-1", () -> attendu(0.3), 10, null);
        voirOmbre(mc, "store-a-relue", NOTE_SAISIE, x -> noteEntiere(x), "s08-a-note-relue");
        clic(mc, "store-a-retour-liste", "nt-back", () -> stable(mc, "nt-close") && attendu(1.0), 10, null);
        clic(mc, "store-a-notes-fermer", "nt-close", () -> stable(mc, "app-store") && attendu(1.0), 10, null);

        // 3. L'équipe a publié Annonces : a l'obtient, l'ouvre depuis le magasin et publie avec son numéro.
        temoin("boutique");
        pasDEchange("boutique");
        clic(mc, "store-a-ouvrir-2", "app-store", () -> stable(mc, "store-get-annonces") && attendu(1.0), 15, null);
        clic(mc, "store-a-annonces", "store-get-annonces", () -> attendu(0.3), 10, null);
        voirOmbre(mc, "store-a-annonces-installee", installee("annonces"), x -> x.get("o").getAsBoolean(), null);
        releveDuo("store-a-releve-2", "e2etel duo applis " + moi,
                Map.of("installees", "[annonces;notes]", "achats", "2", "paye", "60"));
        releveDuo("store-a-pieces-2", "e2etel duo pieces " + moi, Map.of("pieces", "40"));
        clic(mc, "store-a-ouvrir-annonces", "store-open-annonces", () -> stable(mc, "ad-add") && attendu(1.2), 15, null);
        clic(mc, "store-a-nouvelle-annonce", "ad-add", () -> stable(mc, "ad-title") && attendu(0.8), 10, null);
        saisirOmbre(mc, "store-a-titre", "ad-title", STORE_TITRE, null);
        saisirOmbre(mc, "store-a-prix", "ad-price", STORE_PRIX, null);
        saisirOmbre(mc, "store-a-texte", "ad-text", STORE_TEXTE, null);
        clic(mc, "store-a-numero", "ad-number", () -> attendu(0.3), 10, null);
        voirOmbre(mc, "store-a-numero-joint",
                "{o:document.getElementById('ad-number').classList.contains('on')}", x -> x.get("o").getAsBoolean(),
                "s14-a-formulaire");
        clic(mc, "store-a-publier", "ad-post", () -> attendu(0.3), 10, null);
        voirOmbre(mc, "store-a-publiee", ANNONCE, x -> annonce(x, false), "s15-a-annonce-publiee");
        acteur("annonce");

        // 4. La réponse de b arrive dans les Messages de a.
        temoin("contact");
        pasDEchange("contact");
        clic(mc, "store-a-annonces-fermer", "ad-close", () -> stable(mc, "app-messages") && attendu(1.0), 10, null);
        voirOmbre(mc, "store-a-pastille", "{p:" + texteDe("msg-badge") + "}",
                x -> "1".equals(x.get("p").getAsString()), "s19-a-message-recu");
        clic(mc, "store-a-messages", "app-messages", () -> stable(mc, "msg-chat-0") && attendu(1.0), 10, null);
        clic(mc, "store-a-fil", "msg-chat-0", () -> attendu(0.3), 10, null);
        voirOmbre(mc, "store-a-lu", "{t:((document.querySelector('.bubble.in')||{}).textContent||'')}",
                x -> x.get("t").getAsString().contains(STORE_MESSAGE), "s20-a-fil");
    }

    private static void composerStoreB(Minecraft mc, String moi) {
        temoin("achat");
        pasDEchange("achat");
        // 1. Sans pièces : refus, rien retiré.
        ouvrirEtDeverrouiller(mc, "store-b", "app-store", null);
        clic(mc, "store-b-ouvrir", "app-store", () -> stable(mc, "store-get-notes") && attendu(1.0), 15, null);
        clic(mc, "store-b-obtenir", "store-get-notes", () -> attendu(0.3), 10, null);
        refusAchat(mc, "store-b-pauvre", "Pas assez de pièces.", "s09-b-pas-assez");
        releveDuo("store-b-releve-1", "e2etel duo applis " + moi,
                Map.of("installees", "[]", "achetees", "[]", "achats", "0"));

        // 2. Le prix change entre l'affichage et l'achat.
        releveDuo("store-b-prix", "e2etel duo store notes 75", Map.of("issue", "PRICE_CHANGED"));
        releveDuo("store-b-catalogue", "e2etel duo applis " + moi, Map.of("catalogue", "[notes:75]"));
        clic(mc, "store-b-obtenir-2", "store-get-notes", () -> attendu(0.3), 10, null);
        refusAchat(mc, "store-b-perime", "Le prix a changé.", "s10-b-prix-change");
        voirOmbre(mc, "store-b-nouveau-prix", "{t:((document.querySelector('.store-price')||{}).textContent||'')}",
                x -> "7 argent 5 cuivres".equals(x.get("t").getAsString()), "s11-b-nouveau-prix");

        // 3. Mode avion : le téléchargement est refusé.
        pas("store-b-avion", () -> journal("mode avion : " + E2eReseau.rcon("e2etel duo avion " + moi + " true")),
                () -> attendu(0.5), 5, null);
        voirOmbre(mc, "store-b-sans-reseau", "{h:document.getElementById('mi-store').classList.contains('is-off')}",
                x -> x.get("h").getAsBoolean(), null);
        clic(mc, "store-b-obtenir-avion", "store-get-notes", () -> attendu(0.3), 10, null);
        refusAchat(mc, "store-b-avion-refus", "Pas de réseau.", "s12-b-avion");
        releveDuo("store-b-releve-2", "e2etel duo applis " + moi,
                Map.of("installees", "[]", "achetees", "[]", "achats", "0"));
        pas("store-b-avion-fin", () -> journal("mode avion : " + E2eReseau.rcon("e2etel duo avion " + moi + " false")),
                () -> attendu(0.5), 5, null);
        voirOmbre(mc, "store-b-reseau", "{h:document.getElementById('mi-store').classList.contains('is-off')}",
                x -> !x.get("h").getAsBoolean(), null);
        clic(mc, "store-b-fermer", "store-close", () -> stable(mc, "app-store") && attendu(1.0), 10, null);

        // 4. L'équipe publie Annonces et la Carte et paie b : il les obtient.
        releveDuo("store-b-publier-annonces", "e2etel duo store annonces 10", Map.of("issue", "PUBLISHED"));
        releveDuo("store-b-publier-carte", "e2etel duo store carte 10", Map.of("issue", "PUBLISHED"));
        releveDuo("store-b-donner", "e2etel duo pieces " + moi + " 500", Map.of("pieces", "500"));
        acteurSansAttente("boutique");
        clic(mc, "store-b-ouvrir-2", "app-store", () -> stable(mc, "store-get-carte") && attendu(1.0), 15, null);
        clic(mc, "store-b-annonces", "store-get-annonces", () -> attendu(0.3), 10, null);
        voirOmbre(mc, "store-b-annonces-installee", installee("annonces"), x -> x.get("o").getAsBoolean(), null);
        clic(mc, "store-b-carte", "store-get-carte", () -> attendu(0.3), 10, null);
        voirOmbre(mc, "store-b-carte-installee", installee("carte"), x -> x.get("o").getAsBoolean(),
                "s13-b-magasin-installees");
        releveDuo("store-b-releve-3", "e2etel duo applis " + moi,
                Map.of("installees", "[annonces;carte]", "achats", "2", "paye", "20"));
        releveDuo("store-b-pieces", "e2etel duo pieces " + moi, Map.of("pieces", "480"));
        // Désinstaller la Carte : l'alerte, « Déjà achetée : gratuite », puis la réinstaller sans payer.
        clic(mc, "store-b-desinstaller", "store-del-carte", () -> stable(mc, "alert-1") && attendu(1.0), 15,
                "s13b-b-desinstaller");
        clic(mc, "store-b-desinstaller-confirme", "alert-1", () -> attendu(0.3), 10, null);
        voirOmbre(mc, "store-b-deja-achetee", "{t:(function(){var b=document.getElementById('store-get-carte');return b"
                + "?b.closest('.store-row').querySelector('.store-price').textContent:'';})()}",
                x -> "Déjà achetée : gratuite".equals(x.get("t").getAsString()), "s13c-b-deja-achetee");
        releveDuo("store-b-releve-desinstallee", "e2etel duo applis " + moi,
                Map.of("installees", "[annonces]", "achats", "2"));
        clic(mc, "store-b-reinstaller", "store-get-carte", () -> attendu(0.3), 10, null);
        voirOmbre(mc, "store-b-reinstallee", installee("carte"), x -> x.get("o").getAsBoolean(), null);
        releveDuo("store-b-releve-reinstallee", "e2etel duo applis " + moi,
                Map.of("installees", "[annonces;carte]", "achats", "2", "paye", "20"));
        // Sans réseau : les applis installées gardent « Ouvrir » et « Désinstaller ».
        pas("store-b-magasin-avion", () -> journal("mode avion : " + E2eReseau.rcon("e2etel duo avion " + moi + " true")),
                () -> attendu(0.5), 5, null);
        voirOmbre(mc, "store-b-magasin-sans-reseau", "{h:document.getElementById('mi-store').classList.contains('is-off')"
                + ",d:!!document.getElementById('store-del-carte')&&!!document.getElementById('store-del-annonces')}",
                x -> x.get("h").getAsBoolean() && x.get("d").getAsBoolean(), "s13d-b-sans-reseau-installees");
        pas("store-b-magasin-avion-fin", () -> journal("mode avion : "
                + E2eReseau.rcon("e2etel duo avion " + moi + " false")), () -> attendu(0.5), 5, null);
        voirOmbre(mc, "store-b-magasin-reseau", "{h:document.getElementById('mi-store').classList.contains('is-off')}",
                x -> !x.get("h").getAsBoolean(), null);
        clic(mc, "store-b-fermer-2", "store-close", () -> stable(mc, "app-ads") && attendu(1.0), 10, null);

        // 5. L'annonce de a : son texte comme du texte ; « Contacter » ouvre Messages vers lui, b répond.
        attendreDrapeau("store-attente-annonce", drapeauPhase(autreRole(), "annonce", false), 150);
        pasDEchange("annonce");
        clic(mc, "store-b-ouvrir-annonces", "app-ads", () -> stable(mc, "ad-contact-1") && attendu(1.0), 15, null);
        voirOmbre(mc, "store-b-annonce", ANNONCE, x -> annonce(x, true), "s16-b-annonce");
        clic(mc, "store-b-contacter", "ad-contact-1", () -> stable(mc, "mt-input") && attendu(1.0), 15,
                "s17-b-fil-vers-a");
        entreeMessage(mc, "store-b-reponse", STORE_MESSAGE, 1, "s18-b-reponse-partie");
        acteurSansAttente("contact");

        // 6. La Carte : l'antenne du banc, captée par ce téléphone ; sans réseau, son état est inconnu.
        clic(mc, "store-b-fil-retour", "mt-back", () -> stable(mc, "msg-close") && attendu(1.0), 10, null);
        clic(mc, "store-b-messages-fermer", "msg-close", () -> stable(mc, "app-map") && attendu(1.0), 10, null);
        // À une centaine de blocs de l'antenne, encore dans sa portée : le joueur et l'antenne se voient à part.
        pas("store-b-loin-charger", () -> {
            placeCarte = mc.player.blockPosition();
            journal("dalle au loin : " + E2eReseau.rcon("forceload add " + (placeCarte.getX() - 75) + " "
                    + (placeCarte.getZ() + 80)));
        }, () -> attendu(3.0), 8, null);
        pas("store-b-loin", () -> {
            int x = placeCarte.getX() - 75;
            int z = placeCarte.getZ() + 80;
            journal("au loin : " + E2eReseau.rcon("fill " + (x - 1) + " 149 " + (z - 1) + " " + (x + 1) + " 149 " + (z + 1)
                    + " minecraft:smooth_stone") + " | " + E2eReseau.rcon("tp " + moi + " " + (x + 0.5) + " 150 "
                    + (z + 0.5)));
        }, () -> mc.player.getX() < placeCarte.getX() - 60 && attendu(4.0), 20, null);
        clic(mc, "store-b-ouvrir-carte", "app-map", () -> stable(mc, "mp-refresh") && attendu(0.8), 15, null);
        voirOmbre(mc, "store-b-carte-vue", CARTE, x -> x.get("n").getAsInt() == 1 && x.get("o").getAsString()
                .equals(MAIRIE) && x.get("w").getAsString().startsWith("En service"), "s21-b-carte");
        pas("store-b-carte-avion", () -> journal("mode avion : " + E2eReseau.rcon("e2etel duo avion " + moi + " true")),
                () -> attendu(0.5), 5, null);
        voirOmbre(mc, "store-b-carte-sans-reseau", CARTE, x -> x.get("n").getAsInt() == 1 && x.get("w").getAsString()
                .startsWith("État inconnu"), "s22-b-carte-sans-reseau");
        pas("store-b-carte-avion-fin", () -> journal("mode avion : "
                + E2eReseau.rcon("e2etel duo avion " + moi + " false")), () -> attendu(0.5), 5, null);
        clic(mc, "store-b-carte-fermer", "mp-close", () -> stable(mc, "app-store") && attendu(1.0), 10, null);
        pas("store-b-retour-scene", () -> journal("retour : " + E2eReseau.rcon("tp " + moi + " " + (placeCarte.getX() + 0.5)
                + " " + placeCarte.getY() + " " + (placeCarte.getZ() + 0.5) + " 90 5") + " | "
                + E2eReseau.rcon("forceload remove " + (placeCarte.getX() - 75) + " " + (placeCarte.getZ() + 80))),
                () -> attendu(2.0), 8, null);
    }

    private static final String NOTE_SAISIE = "{t:document.getElementById('nt-input').value}";

    private static boolean noteEntiere(JsonObject x) {
        return x.get("t").getAsString().equals(STORE_NOTE_1 + "\n" + STORE_NOTE_2);
    }

    /** La première annonce montrée : t son titre, p son prix, c son texte, g aucune balise née du texte, k « Contacter ». */
    private static final String ANNONCE = "{n:document.querySelectorAll('#ad-list .ad-card').length,t:((document"
            + ".querySelector('.ad-name')||{}).textContent||''),p:((document.querySelector('.ad-cost')||{}).textContent"
            + "||''),c:((document.querySelector('.ad-body')||{}).textContent||''),g:!document.querySelector('#ad-list b'),"
            + "k:!!document.getElementById('ad-contact-1')}";

    private static boolean annonce(JsonObject x, boolean contact) {
        return x.get("n").getAsInt() == 1 && STORE_TITRE.equals(x.get("t").getAsString())
                && STORE_PRIX.equals(x.get("p").getAsString()) && STORE_TEXTE.equals(x.get("c").getAsString())
                && x.get("g").getAsBoolean() && x.get("k").getAsBoolean() == contact;
    }

    /** La légende de la Carte : n antennes, o l'opérateur de la première, w son état et où elle est. */
    private static final String CARTE = "{n:document.querySelectorAll('#mp-legend .mp-row').length,o:((document"
            + ".querySelector('.mp-operator')||{}).textContent||''),w:((document.querySelector('.mp-where')||{})"
            + ".textContent||'')}";

    private static String installee(String appli) {
        return "{o:!!document.getElementById('store-open-" + appli + "')}";
    }

    /** L'alerte d'un achat refusé, sa phrase exacte, l'image, puis « OK ». */
    private static void refusAchat(Minecraft mc, String nom, String phrase, String image) {
        voirOmbre(mc, nom, "{t:" + texteDe("alert-msg") + ",o:document.getElementById('phone').classList.contains("
                + "'alert-open')}", x -> x.get("o").getAsBoolean() && phrase.equals(x.get("t").getAsString()), image);
        clic(mc, nom + "-ok", "alert-0", () -> attendu(0.6), 10, null);
    }

    // --- Ombre à deux vrais clients (lot T5, tâche 11) --------------------------------------------------------------------

    private static final String OMBRE_A = "Corbeau";
    private static final String OMBRE_B = "Hibou";
    private static final String OMBRE_CANAL_A = "quai-nord";
    private static final String OMBRE_CANAL_B = "Quai-Nord";
    private static final String OMBRE_AUTRE_CANAL = "quai-nor";
    private static final String OMBRE_MESSAGE = "Rendez-vous derrière l'épave ce soir.";
    private static final String OMBRE_REPONSE = "J'y serai.";
    private static final String OMBRE_ENCORE = "Viens seul.";
    private static final String OMBRE_PRIS = "Ce pseudo n’est pas disponible.";
    /** Les octets des états d'Ombre reçus par b ; nul chez a. */
    @Nullable private static OctetsRecus octetsOmbre;

    /**
     * La preuve de l'appli Ombre, par de vrais clics et de vraies touches : a choisit « Corbeau » ; b essaie « corbeau »
     * puis le nom de a (« pas disponible » les deux fois) puis « Hibou » ; a rejoint « quai-nord » et écrit ; b rejoint
     * « Quai-Nord » et lit « Corbeau », jamais le nom de a (page relue et octets reçus relevés) ; b répond (arrivé chez a
     * sans rien toucher), écrit encore pendant que a est sur l'accueil (pastille) ; b rejoint « quai-nor » : vide, puis
     * le quitte ; l'horloge avance de 24 h : messages partis chez les deux ; {@code /phone ombre qui Corbeau} chez
     * l'équipe donne le nom de a (relevé en un fait, jamais écrit au journal).
     */
    private static void composerOmbre(Minecraft mc, String moi) {
        acteurSansAttente("zero");
        temoin("zero");
        if (DUO_A) {
            composerOmbreA(mc, moi);
        } else {
            composerOmbreB(mc, moi);
        }
    }

    private static void composerOmbreA(Minecraft mc, String moi) {
        // 1. Premier lancement : « Corbeau ».
        ouvrirEtDeverrouiller(mc, "ombre-a", "app-shadow", "o01-a-accueil");
        clic(mc, "ombre-a-ouvrir", "app-shadow", () -> stable(mc, "om-pseudo") && attendu(1.0), 15,
                "o02-a-choisis-ton-pseudo");
        saisirOmbre(mc, "ombre-a-pseudo", "om-pseudo", OMBRE_A, null);
        clic(mc, "ombre-a-valider", "om-pseudo-ok", () -> attendu(0.3), 10, null);
        voirOmbre(mc, "ombre-a-corbeau", "{t:" + texteDe("om-me") + "}",
                x -> ("Tu es " + OMBRE_A).equals(x.get("t").getAsString()), "o03-a-corbeau");
        releveDuo("ombre-a-releve-1", "e2etel duo ombre " + moi + " pseudo " + OMBRE_A, Map.of("egal", "true"));
        acteur("choix");

        // 2. a rejoint « quai-nord » (Entrée) et écrit (Entrée).
        saisirOmbre(mc, "ombre-a-canal", "om-channel", OMBRE_CANAL_A, null);
        entreeOmbre(mc, "ombre-a-rejoindre");
        voirOmbre(mc, "ombre-a-dans-le-canal", "{t:" + texteDe("om-title") + ",n:" + LIGNES_OMBRE + "}",
                x -> OMBRE_CANAL_A.equals(x.get("t").getAsString()) && x.get("n").getAsInt() == 0, "o06-a-canal-neuf");
        saisirOmbre(mc, "ombre-a-message", "om-input", OMBRE_MESSAGE, null);
        entreeOmbre(mc, "ombre-a-envoyer");
        voirOmbre(mc, "ombre-a-ecrit", ETAT_OMBRE, x -> x.get("n").getAsInt() == 1 && x.get("s").getAsInt() == 1,
                "o07-a-ecrit");
        releveDuo("ombre-a-releve-2", "e2etel duo ombre " + moi + " canal " + OMBRE_CANAL_A,
                Map.of("existe", "true", "membre", "true", "messages", "1", "siens", "1"));
        acteur("message");

        // 3. La réponse de b arrive sous les yeux de a, sans rien toucher.
        temoin("reponse");
        voirOmbre(mc, "ombre-a-reponse", ETAT_OMBRE, x -> x.get("n").getAsInt() == 2
                && x.get("t").getAsString().contains(OMBRE_B), "o09-a-reponse-arrivee");
        pasDEchange("reponse");

        // 4. a revient à l'accueil du téléphone : le message suivant de b allume la pastille.
        clic(mc, "ombre-a-canaux", "om-back", () -> stable(mc, "om-close") && attendu(1.0), 10, null);
        clic(mc, "ombre-a-fermer", "om-close", () -> stable(mc, "app-shadow") && attendu(1.0), 10, null);
        acteurSansAttente("absent");
        temoin("pastille");
        voirOmbre(mc, "ombre-a-pastille", "{p:document.getElementById('shadow-badge').classList.contains('gone')}",
                x -> !x.get("p").getAsBoolean(), "o10-a-pastille");
        clic(mc, "ombre-a-ouvrir-2", "app-shadow", () -> stable(mc, "om-row-0") && attendu(1.2), 15,
                "o11-a-canal-non-lu");
        clic(mc, "ombre-a-rangee", "om-row-0", () -> attendu(0.5), 10, null);
        voirOmbre(mc, "ombre-a-lu", "{n:" + LIGNES_OMBRE + ",p:document.getElementById('shadow-badge').classList"
                + ".contains('gone')}", x -> x.get("n").getAsInt() == 3 && x.get("p").getAsBoolean(), null);
        pasDEchange("pastille");

        // 5. L'horloge avance de 24 h : les messages sont partis.
        temoin("lu");
        releveDuo("ombre-a-releve-3", "e2etel duo ombre " + moi + " canal " + OMBRE_CANAL_A,
                Map.of("messages", "3", "siens", "1"));
        pasDEchange("lu");
        pas("ombre-a-horloge", () -> journal("horloge : " + E2eReseau.rcon("e2etresor horloge 1440")),
                () -> attendu(1.5), 5, null);
        clic(mc, "ombre-a-canaux-2", "om-back", () -> stable(mc, "om-row-0") && attendu(1.2), 10, null);
        clic(mc, "ombre-a-rangee-2", "om-row-0", () -> attendu(0.5), 10, null);
        voirOmbre(mc, "ombre-a-24h", ETAT_OMBRE, x -> x.get("n").getAsInt() == 0 && x.get("q").getAsBoolean(),
                "o14-a-24-heures");
        releveDuo("ombre-a-releve-4", "e2etel duo ombre " + moi + " canal " + OMBRE_CANAL_A,
                Map.of("existe", "true", "membre", "true", "messages", "0"));
        // 6. L'équipe lève l'anonymat : la réponse nomme a. Ni la réponse ni le nom n'entrent au journal.
        pas("ombre-a-qui", () -> {
            String r = E2eReseau.rcon("phone ombre qui " + OMBRE_A);
            boolean nomme = r.contains(OMBRE_A) && r.contains(moi);
            journal("/phone ombre qui " + OMBRE_A + " : le pseudo et le joueur attendu " + nomme);
            if (!nomme) {
                echec("ombre-a-qui", "la levée d'anonymat ne donne pas le joueur attendu");
            }
        }, () -> attendu(1.0), 5, null);
        acteur("horloge");
        pas("ombre-a-horloge-fin", () -> journal("horloge : " + E2eReseau.rcon("e2etresor horloge 0")),
                () -> attendu(1.0), 5, null);
    }

    private static void composerOmbreB(Minecraft mc, String moi) {
        String a = AUTRE;
        pas("ombre-b-sonde", () -> brancherLaSonde(mc, a), () -> octetsOmbre != null, 5, null);
        // 1. « corbeau » puis le nom de a : « pas disponible » ; « Hibou » passe.
        temoin("choix");
        ouvrirEtDeverrouiller(mc, "ombre-b", "app-shadow", null);
        clic(mc, "ombre-b-ouvrir", "app-shadow", () -> stable(mc, "om-pseudo") && attendu(1.0), 15, null);
        refusPseudo(mc, "ombre-b-corbeau", OMBRE_A.toLowerCase(Locale.ROOT), "o04-b-corbeau-pris");
        refusPseudo(mc, "ombre-b-nom", a, "o05-b-nom-de-joueur");
        saisirOmbre(mc, "ombre-b-hibou", "om-pseudo", OMBRE_B, null);
        clic(mc, "ombre-b-valider", "om-pseudo-ok", () -> attendu(0.3), 10, null);
        voirOmbre(mc, "ombre-b-est-hibou", "{t:" + texteDe("om-me") + "}",
                x -> ("Tu es " + OMBRE_B).equals(x.get("t").getAsString()), null);
        releveDuo("ombre-b-releve-1", "e2etel duo ombre " + moi + " pseudo " + OMBRE_B, Map.of("egal", "true"));
        pasDEchange("choix");

        // 2. b rejoint « Quai-Nord » (même canal) : « Corbeau », jamais le nom de a.
        temoin("message");
        saisirOmbre(mc, "ombre-b-canal", "om-channel", OMBRE_CANAL_B, null);
        clic(mc, "ombre-b-rejoindre", "om-join", () -> attendu(0.3), 10, null);
        voirOmbre(mc, "ombre-b-lit", etatSans(a), x -> x.get("n").getAsInt() == 1 && x.get("c").getAsBoolean()
                && !x.get("r").getAsBoolean(), "o08-b-lit-corbeau");
        releveDuo("ombre-b-releve-2", "e2etel duo ombre " + moi + " canal " + OMBRE_CANAL_B,
                Map.of("membre", "true", "messages", "1", "siens", "0"));
        pasDEchange("message");

        // 3. b répond ; puis écrit encore quand a est sur l'accueil de son téléphone.
        saisirOmbre(mc, "ombre-b-reponse", "om-input", OMBRE_REPONSE, null);
        entreeOmbre(mc, "ombre-b-repondre");
        voirOmbre(mc, "ombre-b-repondu", ETAT_OMBRE, x -> x.get("n").getAsInt() == 2 && x.get("s").getAsInt() == 1, null);
        acteur("reponse");
        temoin("absent");
        saisirOmbre(mc, "ombre-b-encore", "om-input", OMBRE_ENCORE, null);
        clic(mc, "ombre-b-envoyer", "om-send", () -> attendu(0.3), 10, null);
        voirOmbre(mc, "ombre-b-envoye", ETAT_OMBRE, x -> x.get("n").getAsInt() == 3 && x.get("s").getAsInt() == 2, null);
        acteur("pastille");

        // 4. « quai-nor » : un autre canal, vide ; puis b le quitte.
        clic(mc, "ombre-b-canaux", "om-back", () -> stable(mc, "om-channel") && attendu(1.0), 10, null);
        saisirOmbre(mc, "ombre-b-autre", "om-channel", OMBRE_AUTRE_CANAL, null);
        entreeOmbre(mc, "ombre-b-autre-rejoindre");
        voirOmbre(mc, "ombre-b-autre-vide", "{t:" + texteDe("om-title") + ",n:" + LIGNES_OMBRE + ",q:document"
                + ".getElementById('phone').classList.contains('om-is-quiet')}",
                x -> OMBRE_AUTRE_CANAL.equals(x.get("t").getAsString()) && x.get("n").getAsInt() == 0
                        && x.get("q").getAsBoolean(), "o12-b-quai-nor-vide");
        releveDuo("ombre-b-releve-3", "e2etel duo ombre " + moi + " canal " + OMBRE_AUTRE_CANAL,
                Map.of("existe", "true", "membre", "true", "messages", "0"));
        clic(mc, "ombre-b-quitter", "om-leave", () -> stable(mc, "alert-1") && attendu(0.8), 10, "o13-b-quitter");
        clic(mc, "ombre-b-confirmer", "alert-1", () -> attendu(0.3), 10, null);
        voirOmbre(mc, "ombre-b-quitte", "{n:document.querySelectorAll('#om-list .om-row').length,h:document"
                + ".getElementById('phone').classList.contains('om-is-home')}",
                x -> x.get("n").getAsInt() == 1 && x.get("h").getAsBoolean(), null);
        releveDuo("ombre-b-releve-4", "e2etel duo ombre " + moi, Map.of("pseudo", "true", "canaux", "1",
                "messages", "3", "siens", "2"));
        clic(mc, "ombre-b-rangee", "om-row-0", () -> attendu(0.5), 10, null);
        voirOmbre(mc, "ombre-b-trois", etatSans(a), x -> x.get("n").getAsInt() == 3 && !x.get("r").getAsBoolean(), null);
        releverLaSonde("ombre-b-octets");
        acteur("lu");

        // 5. 24 h plus tard : plus rien.
        temoin("horloge");
        clic(mc, "ombre-b-canaux-2", "om-back", () -> stable(mc, "om-row-0") && attendu(1.2), 10, null);
        clic(mc, "ombre-b-rangee-2", "om-row-0", () -> attendu(0.5), 10, null);
        voirOmbre(mc, "ombre-b-24h", ETAT_OMBRE, x -> x.get("n").getAsInt() == 0 && x.get("q").getAsBoolean(),
                "o15-b-24-heures");
        releveDuo("ombre-b-releve-5", "e2etel duo ombre " + moi + " canal " + OMBRE_CANAL_B,
                Map.of("existe", "true", "membre", "true", "messages", "0"));
        releverLaSonde("ombre-b-octets-fin");
        pasDEchange("horloge");
    }

    private static final String LIGNES_OMBRE = "document.querySelectorAll('#om-lines .om-msg').length";
    /** Le fil montré : n lignes, s à moi, t les pseudos, q « aucun message ». */
    private static final String ETAT_OMBRE = "(function(){var w=Array.prototype.slice.call(document.querySelectorAll("
            + "'#om-lines .om-who')).map(function(e){return e.textContent;});return{n:" + LIGNES_OMBRE
            + ",s:document.querySelectorAll('#om-lines .om-msg.mine').length,t:w.join(' '),q:document.getElementById("
            + "'phone').classList.contains('om-is-quiet')};})()";

    /** Le fil montré, et ce que l'appli entière porte : c « Corbeau » parmi les pseudos, r le nom donné quelque part. */
    private static String etatSans(String nom) {
        return "(function(){var h=document.getElementById('shadow').innerHTML.toLowerCase();var w=Array.prototype.slice"
                + ".call(document.querySelectorAll('#om-lines .om-who')).map(function(e){return e.textContent;});return{n:"
                + LIGNES_OMBRE + ",c:w.indexOf('" + OMBRE_A + "')>=0,r:h.indexOf('" + nom.toLowerCase(Locale.ROOT)
                + "')>=0};})()";
    }

    /** Attend que la page dise ce qu'on attend d'elle, une seconde de plus, puis l'image. */
    private static void voirOmbre(Minecraft mc, String nom, String objet,
            java.util.function.Predicate<JsonObject> bon, @Nullable String image) {
        pas(nom, () -> {
            releveDemande = false;
            releveNs = 0;
        }, () -> {
            if (releveNs == 0) {
                JsonObject x = pageDit(mc, objet, bon);
                if (x == null) {
                    return false;
                }
                journal(nom + " : " + (x.has("n") ? x.get("n") + " élément(s)" : "vu"));
                releveNs = System.nanoTime();
            }
            return secondes(releveNs) >= 1.0;
        }, 25, image);
    }

    /** Un clic dans le champ, le champ vidé au clavier, le texte touche par touche, relu dans la page. */
    private static void saisirOmbre(Minecraft mc, String nom, String champ, String texte, @Nullable String image) {
        clic(mc, nom + "-champ", champ, () -> attendu(0.4), 10, null);
        pas(nom + "-saisie", () -> {
            // Le clic pose le curseur au milieu du texte déjà là : on efface des deux côtés.
            for (int i = 0; i < 20; i++) {
                toucheReelle(mc, GLFW.GLFW_KEY_BACKSPACE, (char) 0);
                toucheReelle(mc, GLFW.GLFW_KEY_DELETE, (char) 0);
            }
            ecrire(mc, texte);
            releveDemande = false;
        }, () -> pageDit(mc, "{t:document.getElementById('" + champ + "').value}",
                x -> x.get("t").getAsString().equals(texte)) != null && attendu(0.8), 10, image);
    }

    /** La vraie touche Entrée, dans le champ qui a la main. */
    private static void entreeOmbre(Minecraft mc, String nom) {
        pas(nom, () -> toucheReelle(mc, GLFW.GLFW_KEY_ENTER, (char) 0), () -> attendu(0.8), 5, null);
    }

    /** Un pseudo essayé et refusé : la phrase « pas disponible » reparaît sous le champ après la saisie. */
    private static void refusPseudo(Minecraft mc, String nom, String pseudo, String image) {
        saisirOmbre(mc, nom, "om-pseudo", pseudo, null);
        voirOmbre(mc, nom + "-efface", "{e:" + texteDe("om-pseudo-error") + "}",
                x -> x.get("e").getAsString().isEmpty(), null);
        clic(mc, nom + "-valider", "om-pseudo-ok", () -> attendu(0.3), 10, null);
        voirOmbre(mc, nom + "-refus", "{e:" + texteDe("om-pseudo-error") + ",f:document.getElementById('phone')"
                + ".classList.contains('om-is-first')}",
                x -> OMBRE_PRIS.equals(x.get("e").getAsString()) && x.get("f").getAsBoolean(), image);
    }

    /** La sonde des octets reçus : les états d'Ombre (paquet {@code ID_PHONE_SHADOW_STATE}) de cette connexion. */
    private static void brancherLaSonde(Minecraft mc, String auteur) {
        var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(auteur);
        if (info == null) {
            echec("ombre-b-sonde", "l'autre joueur est inconnu de cette connexion");
            return;
        }
        OctetsRecus sonde = new OctetsRecus(BenchNetwork.CHANNEL_ID.toString(), BenchNetwork.ID_PHONE_SHADOW_STATE,
                OMBRE_A, auteur, info.getProfile().getId());
        sonde.brancher(mc.getConnection().getConnection().channel().pipeline());
        octetsOmbre = sonde;
        journal("sonde des octets reçus branchée");
    }

    private static void releverLaSonde(String nom) {
        pas(nom, () -> {
            OctetsRecus sonde = octetsOmbre;
            if (sonde == null) {
                echec(nom, "pas de sonde");
                return;
            }
            var genres = dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket.Kind.values();
            journal("octets reçus (états d'Ombre) : " + sonde.resume() + " ; par genre, lus/avec le nom : "
                    + sonde.parGenre(g -> g >= 0 && g < genres.length ? genres[g].name() : "genre " + g));
            if (!sonde.propre()) {
                echec(nom, "les octets reçus ne prouvent pas l'anonymat : " + sonde.resume());
            }
        }, () -> true, 5, null);
    }

    // --- Écho à deux vrais clients (lot T5, tâche 10) --------------------------------------------------------------------

    private static final String ECHO_TEXTE = "Bonjour à tous depuis l'épave !";
    private static final String ECHO_PHOTO = "Les ruines au sud, vous avez vu ?";
    private static final String ECHO_MENTION = "Trop belle vue, merci @";
    private static final String ECHO_SANS_RESEAU = "Il y a quelqu'un ?";
    private static final String ECHO_MAIRIE = "Réunion ce soir autour du feu.";
    private static final String ECHO_AVIS = "message.oneforallsurvival.echo.removed_notice";
    /** Le numéro, dans l'écran de ce client, de la publication visée par le prochain toucher. */
    private static String echoK = "";
    private static int echoLargeurVignette;

    /**
     * La preuve de l'appli Écho, par de vrais clics et de vraies touches : a publie un texte, puis une photo prise avec
     * l'appareil (« Publier sur Écho » depuis Photos) ; b voit le texte, la vignette puis l'image entière ; b mentionne a
     * (pastille de l'icône et onglet « Mentions » chez a) et aime sa photo (compte 1 chez a) ; a en mode avion : « Pas de
     * réseau », publication refusée ; l'équipe retire la photo de a (console) : disparue chez b sans rien toucher, avis
     * chez a ; a, mis maire par la console et sans droits d'équipe, publie comme « Mairie » : badge chez b. Aucun texte
     * n'est écrit au journal : seulement des comptes et des faits.
     */
    private static void composerEcho(Minecraft mc, String moi) {
        // Les deux relevés à zéro lus avant que quiconque publie.
        acteurSansAttente("zero");
        temoin("zero");
        if (DUO_A) {
            composerEchoA(mc, moi);
        } else {
            composerEchoB(mc);
        }
    }

    private static void composerEchoA(Minecraft mc, String moi) {
        // 1. Un texte.
        ouvrirEtDeverrouiller(mc, "echo-a", "app-echo", "e01-a-accueil");
        clic(mc, "echo-a-ouvrir", "app-echo", () -> stable(mc, "ec-new") && attendu(1.0), 15, null);
        publier(mc, "echo-a-texte", ECHO_TEXTE, null);
        voirPost(mc, "echo-a-texte-publie", moi, false, x -> x.get("t").getAsString().equals(ECHO_TEXTE), "e02-a-publie");
        releveDuo("echo-a-releve-1", "e2etel duo echo " + moi, Map.of("publications", "1", "photos", "0"));
        acteur("texte");

        // 2. Une photo prise avec l'appareil, publiée depuis la visionneuse de Photos.
        echap(mc, "echo-a-echap-1");
        pas("echo-a-face", () -> regarderLAutre(mc), () -> attendu(1.0), 5, null);
        // La plaque de nom, réduite dans le téléphone, est illisible sur le ciel : cachée le temps de la prise.
        pas("echo-a-sans-plaque", () -> journal("plaque : "
                + E2eReseau.rcon("team modify ofas_citoyen nametagVisibility never")), () -> attendu(1.0), 5, null);
        ouvrirEtDeverrouiller(mc, "echo-a-photo", "app-camera", null);
        pas("echo-a-appareil", () -> stable(mc, "app-camera"), () -> cliquer(mc, "app-camera"),
                () -> mc.screen == null && CameraClient.active() && attendu(1.5), 10, null);
        pas("echo-a-prise", () -> {
            photosAvantDuo = CameraClient.shots();
            clicDeLiaison(mc.options.keyAttack);
        }, () -> CameraClient.shots() == photosAvantDuo + 1 && PhotoClient.lastOutcome() != null && !CameraClient.busy()
                && attendu(1.4), 15, null);
        pas("echo-a-retour", () -> mc.pauseGame(false), () -> !CameraClient.active() && mc.screen instanceof PhoneWebScreen
                && attendu(1.5), 10, null);
        pas("echo-a-plaque", () -> journal("plaque : "
                + E2eReseau.rcon("team modify ofas_citoyen nametagVisibility always")), () -> attendu(0.5), 5, null);
        pas("echo-a-photos", () -> stable(mc, "app-photos"), () -> {
            releveDemande = false;
            cliquer(mc, "app-photos");
        }, () -> pageDit(mc, "{n:document.querySelectorAll('.ph-cell img[src]').length}", x -> x.get("n").getAsInt() == 1)
                != null && stable(mc, "ph-cell-0") && attendu(1.0), 15, null);
        clic(mc, "echo-a-vignette", "ph-cell-0", () -> stable(mc, "pv-echo") && attendu(1.0), 10, "e03-a-publier-sur-echo");
        clic(mc, "echo-a-vers-echo", "pv-echo", () -> stable(mc, "ec-send") && attendu(1.2), 12, null);
        clic(mc, "echo-a-champ", "ec-input", () -> attendu(0.4), 10, null);
        pas("echo-a-saisie", () -> {
            ecrire(mc, ECHO_PHOTO);
            releveDemande = false;
        }, () -> pageDit(mc, "{t:document.getElementById('ec-input').value,w:document.getElementById('ec-attach-img')"
                + ".naturalWidth}", x -> x.get("t").getAsString().equals(ECHO_PHOTO) && x.get("w").getAsInt() > 0) != null
                && attendu(1.0), 15, "e04-a-redige-avec-photo");
        envoyer(mc, "echo-a-photo-envoi");
        voirPost(mc, "echo-a-photo-publiee", moi, true, x -> x.get("t").getAsString().equals(ECHO_PHOTO),
                "e04b-a-photo-publiee");
        // Sans toucher « Actualiser » : la vignette, faite après la réponse du serveur, arrive seule.
        voirPost(mc, "echo-a-photo-vignette", moi, true, x -> x.get("img").getAsInt() > 0
                && x.get("t").getAsString().equals(ECHO_PHOTO), "e04c-a-photo-vignette");
        releveDuo("echo-a-releve-2", "e2etel duo echo " + moi, Map.of("publications", "2", "photos", "1"));
        clic(mc, "echo-a-accueil", "ec-close", () -> stable(mc, "app-echo") && attendu(1.0), 10, null);
        acteur("photo");

        // 3. b mentionne a : pastille sur l'icône, puis l'onglet « Mentions ».
        temoin("mention");
        pas("echo-a-pastille", () -> releveDemande = false, () -> pageDit(mc, "{p:" + texteDe("echo-badge") + "}",
                x -> "1".equals(x.get("p").getAsString())) != null && attendu(1.0), 20, "e07-a-pastille-sur-l-icone");
        clic(mc, "echo-a-ouvrir-2", "app-echo", () -> stable(mc, "ec-tab-mentions") && attendu(1.2), 15,
                "e08-a-pastille-sur-l-onglet");
        clic(mc, "echo-a-mentions", "ec-tab-mentions", () -> attendu(0.3), 10, null);
        pas("echo-a-mention-lue", () -> releveDemande = false, () -> pageDit(mc, "{n:document.querySelectorAll("
                + "'#ec-list .ec-post').length,m:(" + texteDe("ec-list") + ").indexOf('@" + moi + "')>=0,p:"
                + texteDe("ec-badge") + ",i:" + texteDe("echo-badge") + "}",
                x -> x.get("n").getAsInt() == 1 && x.get("m").getAsBoolean() && x.get("p").getAsString().isEmpty()
                        && x.get("i").getAsString().isEmpty()) != null && attendu(1.2), 20, "e09-a-onglet-mentions");
        pasDEchange("mention");

        // 4. b aime la photo de a : compte 1 chez a.
        temoin("aime");
        clic(mc, "echo-a-moi", "ec-tab-mine", () -> attendu(0.3), 10, null);
        voirPost(mc, "echo-a-aime-vu", moi, true, x -> "1".equals(x.get("likes").getAsString())
                && !x.get("on").getAsBoolean(), "e11-a-un-jaime");
        // « jaime » : ceux reçus par ses publications ; « aimees » : celles qu'il aime lui-même.
        releveDuo("echo-a-releve-3", "e2etel duo echo " + moi, Map.of("jaime", "1", "aimees", "0"));
        pasDEchange("aime");

        // 5. Mode avion : « Pas de réseau », la publication est refusée.
        pas("echo-a-avion", () -> journal("mode avion : " + E2eReseau.rcon("e2etel duo avion " + moi + " true")),
                () -> attendu(1.0), 5, null);
        clic(mc, "echo-a-actualiser", "ec-refresh", () -> attendu(0.3), 10, null);
        pas("echo-a-pas-de-reseau", () -> releveDemande = false, () -> pageDit(mc, "{h:document.getElementById('phone')"
                + ".classList.contains('ec-off'),n:document.querySelectorAll('#ec-list .ec-post').length}",
                x -> x.get("h").getAsBoolean() && x.get("n").getAsInt() >= 1) != null && attendu(1.0), 15,
                "e12-a-pas-de-reseau");
        clic(mc, "echo-a-nouveau-sans-reseau", "ec-new", () -> stable(mc, "ec-send") && attendu(1.0), 10, null);
        clic(mc, "echo-a-champ-sans-reseau", "ec-input", () -> attendu(0.4), 10, null);
        pas("echo-a-saisie-sans-reseau", () -> ecrire(mc, ECHO_SANS_RESEAU), () -> attendu(0.8), 5, null);
        envoyer(mc, "echo-a-envoi-sans-reseau");
        pas("echo-a-refus", () -> releveDemande = false, () -> pageDit(mc, "{o:document.getElementById('phone')"
                + ".classList.contains('alert-open'),t:" + texteDe("alert-title") + ",m:" + texteDe("alert-msg") + "}",
                x -> x.get("o").getAsBoolean() && "Publication refusée".equals(x.get("t").getAsString())
                        && "Pas de réseau.".equals(x.get("m").getAsString())) != null && stable(mc, "alert-0")
                && attendu(1.0), 15, "e13-a-publication-refusee");
        clic(mc, "echo-a-ok", "alert-0", () -> stable(mc, "ec-cancel") && attendu(0.8), 10, null);
        clic(mc, "echo-a-annuler", "ec-cancel", () -> stable(mc, "ec-new") && attendu(0.8), 10, null);
        releveDuo("echo-a-releve-4", "e2etel duo echo " + moi, Map.of("publications", "2"));
        pas("echo-a-avion-fin", () -> journal("mode avion : " + E2eReseau.rcon("e2etel duo avion " + moi + " false")),
                () -> attendu(1.0), 5, null);
        clic(mc, "echo-a-actualiser-2", "ec-refresh", () -> attendu(0.3), 10, null);
        pas("echo-a-reseau-revenu", () -> releveDemande = false, () -> pageDit(mc, "{h:document.getElementById('phone')"
                + ".classList.contains('ec-off')}", x -> !x.get("h").getAsBoolean()) != null, 15, null);
        acteur("reseau");

        // 6. L'équipe retire la dernière publication de a : avis chez a (écran fermé, dans la discussion).
        temoin("pret-retrait");
        echap(mc, "echo-a-echap-2");
        pas("echo-a-retirer", () -> {
            CHAT_RECU.clear();
            Map<String, String> r = rconLu("e2etel duo echo " + moi + " retirer");
            if (!"true".equals(r.get("retiree"))) {
                echec("echo-a-retirer", "retrait par la console : " + r);
            }
        }, () -> CHAT_RECU.contains(ECHO_AVIS) && attendu(1.5), 15, "e14-a-avis-de-retrait");
        releveDuo("echo-a-releve-5", "e2etel duo echo " + moi, Map.of("publications", "1"));
        acteur("retrait");

        // 7. Maire (et sans droits d'équipe) : « Publier comme Mairie ».
        pas("echo-a-maire", () -> journal("maire : " + E2eReseau.rcon("deop " + moi) + " | "
                + E2eReseau.rcon("role mayor set " + moi)), () -> attendu(1.5), 5, null);
        ouvrirEtDeverrouiller(mc, "echo-a-mairie", "app-echo", null);
        clic(mc, "echo-a-ouvrir-3", "app-echo", () -> stable(mc, "ec-new") && attendu(1.2), 15, null);
        clic(mc, "echo-a-nouveau-mairie", "ec-new", () -> stable(mc, "ec-official") && attendu(1.0), 10, null);
        clic(mc, "echo-a-champ-mairie", "ec-input", () -> attendu(0.4), 10, null);
        pas("echo-a-saisie-mairie", () -> ecrire(mc, ECHO_MAIRIE), () -> attendu(0.6), 5, null);
        pas("echo-a-interrupteur", () -> stable(mc, "ec-official"), () -> {
            releveDemande = false;
            cliquer(mc, "ec-official");
        }, () -> pageDit(mc, "{o:document.getElementById('phone').classList.contains('ec-as-official')}",
                x -> x.get("o").getAsBoolean()) != null && attendu(0.8), 10, "e16-a-publier-comme-mairie");
        envoyer(mc, "echo-a-envoi-mairie");
        voirPost(mc, "echo-a-mairie-publiee", "Mairie", false, x -> x.get("v").getAsBoolean()
                && x.get("t").getAsString().equals(ECHO_MAIRIE), null);
        releveDuo("echo-a-releve-6", "e2etel duo echo " + moi, Map.of("officielles", "1"));
        pas("echo-a-maire-fin", () -> journal("maire : " + E2eReseau.rcon("role mayor remove") + " | "
                + E2eReseau.rcon("op " + moi)), () -> attendu(1.0), 5, null);
        acteur("mairie");
    }

    private static void composerEchoB(Minecraft mc) {
        String a = AUTRE;
        String moi = nomJoueur(mc);
        // 1. Le texte de a.
        temoin("texte");
        ouvrirEtDeverrouiller(mc, "echo-b", "app-echo", null);
        clic(mc, "echo-b-ouvrir", "app-echo", () -> attendu(0.3), 15, null);
        voirPost(mc, "echo-b-voit-le-texte", a, false, x -> x.get("t").getAsString().equals(ECHO_TEXTE),
                "e02-b-voit-le-texte");
        pasDEchange("texte");

        // 2. La photo de a : la vignette, puis l'image entière.
        temoin("photo");
        clic(mc, "echo-b-actualiser", "ec-refresh", () -> attendu(0.3), 10, null);
        voirPost(mc, "echo-b-vignette", a, true, x -> x.get("img").getAsInt() > 0
                && x.get("t").getAsString().equals(ECHO_PHOTO), "e05-b-vignette");
        pas("echo-b-vignette-relevee", () -> journal("vignette : " + echoLargeurVignette + " px de large"), () -> true, 2,
                null);
        pas("echo-b-toucher-photo", () -> !echoK.isEmpty() && stable(mc, "ec-photo-" + echoK), () -> {
            releveDemande = false;
            cliquer(mc, "ec-photo-" + echoK);
        }, () -> {
            JsonObject x = pageDit(mc, "{w:document.getElementById('ec-vimg').naturalWidth,h:document.getElementById("
                    + "'ec-vimg').naturalHeight}", y -> y.get("w").getAsInt() > echoLargeurVignette);
            return x != null && attendu(1.0) && journalVrai("image entière : " + x.get("w") + " x " + x.get("h") + " px");
        }, 30, "e06-b-image-entiere");
        clic(mc, "echo-b-retour", "ec-vback", () -> stable(mc, "ec-new") && attendu(1.0), 10, null);
        pasDEchange("photo");

        // 3. b mentionne a.
        publier(mc, "echo-b-mention", ECHO_MENTION + a, null);
        voirPost(mc, "echo-b-mention-publiee", moi, false, x -> x.get("t").getAsString().equals(ECHO_MENTION + a), null);
        acteur("mention");

        // 4. b aime la photo de a.
        voirPost(mc, "echo-b-cible", a, true, x -> "0".equals(x.get("likes").getAsString()), null);
        pas("echo-b-aimer", () -> !echoK.isEmpty() && stable(mc, "ec-like-" + echoK), () -> cliquer(mc, "ec-like-" + echoK),
                () -> attendu(0.5), 10, null);
        voirPost(mc, "echo-b-aime", a, true, x -> "1".equals(x.get("likes").getAsString()) && x.get("on").getAsBoolean(),
                "e10-b-jaime");
        acteur("aime");

        // 5. a est en mode avion : rien à faire ici.
        temoin("reseau");
        clic(mc, "echo-b-actualiser-2", "ec-refresh", () -> attendu(0.3), 10, null);
        voirPost(mc, "echo-b-avant-retrait", a, true, x -> x.get("n").getAsInt() == 3, null);
        pasDEchange("reseau");
        acteurSansAttente("pret-retrait");

        // 6. La photo de a disparaît de l'écran de b sans rien toucher.
        temoin("retrait");
        pas("echo-b-disparue", () -> releveDemande = false, () -> pageDit(mc, "{n:document.querySelectorAll("
                + "'#ec-list .ec-post').length,p:document.querySelectorAll('#ec-list .ec-photo').length}",
                x -> x.get("n").getAsInt() == 2 && x.get("p").getAsInt() == 0) != null && attendu(1.0), 15,
                "e15-b-publication-disparue");
        pasDEchange("retrait");

        // 7. Le compte vérifié de la Mairie.
        temoin("mairie");
        clic(mc, "echo-b-actualiser-3", "ec-refresh", () -> attendu(0.3), 10, null);
        // La mairie annonce aussi d'elle-même (mandat, taux) : c'est la publication du maire qu'on cherche.
        voirPost(mc, "echo-b-badge", "Mairie\u0000" + ECHO_MAIRIE, false, x -> x.get("v").getAsBoolean()
                && x.get("t").getAsString().equals(ECHO_MAIRIE), "e17-b-badge-mairie");
        pasDEchange("mairie");
    }

    /** « Nouvelle publication », le champ, la saisie touche par touche, « Publier ». */
    private static void publier(Minecraft mc, String nom, String texte, @Nullable String image) {
        clic(mc, nom + "-nouveau", "ec-new", () -> stable(mc, "ec-send") && attendu(1.0), 10, null);
        clic(mc, nom + "-champ", "ec-input", () -> attendu(0.4), 10, null);
        pas(nom + "-saisie", () -> {
            ecrire(mc, texte);
            releveDemande = false;
        }, () -> pageDit(mc, "{t:document.getElementById('ec-input').value}",
                x -> x.get("t").getAsString().equals(texte)) != null && attendu(0.8), 10, image);
        envoyer(mc, nom + "-envoi");
    }

    /** « Publier », puis la rédaction fermée par la réponse du serveur, ou l'alerte d'un refus. */
    private static void envoyer(Minecraft mc, String nom) {
        // « a » est la clé réservée du relevé (« essai ») : l'alerte se lit sous « al ».
        pas(nom, () -> stable(mc, "ec-send"), () -> {
            releveDemande = false;
            cliquer(mc, "ec-send");
        }, () -> pageDit(mc, "{c:document.getElementById('phone').classList.contains('ecc-open'),al:document"
                + ".getElementById('phone').classList.contains('alert-open')}",
                x -> !x.get("c").getAsBoolean() || x.get("al").getAsBoolean()) != null && attendu(0.6), 15, null);
    }

    /**
     * Attend, dans le fil montré, la première publication de ce nom (avec ou sans photo) qui convient ; son numéro est
     * gardé dans {@link #echoK}.
     */
    private static void voirPost(Minecraft mc, String nom, String auteur, boolean photo,
            java.util.function.Predicate<JsonObject> bon, @Nullable String image) {
        // « auteur » peut porter, après un caractère nul, le texte exact de la publication cherchée.
        int coupe = auteur.indexOf(0);
        String qui = coupe < 0 ? auteur : auteur.substring(0, coupe);
        String texte = coupe < 0 ? ""
                : "&&p.querySelector('.ec-text').textContent==='" + auteur.substring(coupe + 1) + "'";
        String objet = "(function(){var a=Array.prototype.slice.call(document.querySelectorAll('#ec-list .ec-post'));"
                + "var f=a.filter(function(p){return p.querySelector('.ec-name').textContent==='" + qui
                + "'&&!!p.querySelector('.ec-photo')===" + photo + texte
                + ";});var p=f[0];if(!p){return{n:a.length,k:''};}"
                + "var i=p.querySelector('.ec-photo img');var l=p.querySelector('.ec-like');return{n:a.length,"
                + "k:p.id.slice(8),t:p.querySelector('.ec-text').textContent,img:i?i.naturalWidth:0,"
                + "v:!!p.querySelector('.ec-check'),likes:l.textContent,on:l.classList.contains('on')};})()";
        pas(nom, () -> {
            releveDemande = false;
            echoK = "";
        }, () -> {
            JsonObject x = pageDit(mc, objet, y -> !y.get("k").getAsString().isEmpty() && bon.test(y));
            if (x == null) {
                return false;
            }
            if (echoK.isEmpty()) {
                echoK = x.get("k").getAsString();
                if (x.get("img").getAsInt() > 0) {
                    echoLargeurVignette = x.get("img").getAsInt();
                }
                journal(nom + " : " + x.get("n") + " publication(s), photo " + photo + ", vérifié " + x.get("v")
                        + ", j'aime « " + x.get("likes").getAsString() + " »");
                releveNs = System.nanoTime();
            }
            return secondes(releveNs) >= 1.0;
        }, 30, image);
    }

    private static long releveNs;

    /** L'appli prouvée par ce mode : « echo » pour {@code duo-echo}, « ombre » pour {@code duo-ombre}. */
    private static String appliDuo() {
        return MODE.substring("duo-".length());
    }

    private static String drapeauPhase(String role, String phase, boolean vu) {
        return TelephoneBilan.drapeauDuo(role, appliDuo(), phase, vu);
    }

    /** Celui qui agit : il pose le drapeau de la phase, puis attend que l'autre dise l'avoir vue. */
    private static void acteur(String phase) {
        acteurSansAttente(phase);
        attendreDrapeau(appliDuo() + "-attente-" + phase + "-vu", drapeauPhase(autreRole(), phase, true), 90);
    }

    private static void acteurSansAttente(String phase) {
        pas("duo-" + appliDuo() + "-" + phase, () -> poser(drapeauPhase(ROLE, phase, false)), () -> true, 5, null);
    }

    /** Celui qui regarde : il attend le drapeau de la phase de l'autre. */
    private static void temoin(String phase) {
        attendreDrapeau(appliDuo() + "-attente-" + phase, drapeauPhase(autreRole(), phase, false), 90);
    }

    /** Le témoin dit avoir vu la phase. */
    private static void pasDEchange(String phase) {
        pas("duo-" + appliDuo() + "-" + phase, () -> poser(drapeauPhase(ROLE, phase, true)), () -> true, 5, null);
    }

    /** Un relevé du serveur lu par la console et comparé clé par clé ; un écart est un échec, les pas suivants se jouent. */
    private static void releveDuo(String nom, String commande, Map<String, String> attendu) {
        pas(nom, () -> {
            Map<String, String> lu = rconLu(commande);
            // La réponse de console est un tampon partagé : pendant que l'autre client relève les drapeaux, on peut lire la
            // sienne. Le relevé du protocole ne fait que lire, il se redemande ; les autres commandes, non.
            for (int essai = 0; essai < 5 && commande.equals("e2etel protocole")
                    && !lu.keySet().containsAll(attendu.keySet()); essai++) {
                try {
                    Thread.sleep(170);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
                lu = rconLu(commande);
            }
            List<String> ecarts = TelephoneBilan.ecarts(lu, attendu);
            if (!ecarts.isEmpty()) {
                echec(nom, String.join(" ; ", ecarts));
            }
        }, () -> true, 5, null);
    }

    /**
     * Mode {@code duo} : deux vrais clients sur un serveur dédié, sans le pack. {@code a} (Robin) fonde Mairie, pose son
     * antenne (tenue pleine par la console), remet une carte à chacun ; chacun configure son téléphone et glisse sa carte
     * par de vrais clics. Puis : chacun voit l'autre tenir son téléphone (pile reçue sans identifiant ni carte) ; a écrit à b
     * écran fermé (barre d'action « Message de … », son, pastille), puis écran ouvert (bandeau de la page), b répond ; a
     * prend une photo et la partage, b la voit et l'enregistre ; FaceTime de a vers b, décroché par b, caméras allumées et
     * coupées de chaque côté, la vraie tête de b qui tourne, l'anneau « parle » sur une trame de micro simulée ; raccroché.
     * Les deux clients se suivent par des drapeaux posés au serveur ({@code e2etel duo}).
     */
    private static void composerDuo(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec("duo", "le mode duo se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String r = ROLE;
        socleDuo(mc, moi);
        if (DUO_A) {
            attendreDrapeau("duo-attente-b-configure", "b_configure", 180);
            pas("duo-contacts", () -> noteServeur = E2eReseau.rcon("e2etel duo contact " + moi + " " + AUTRE + " " + AUTRE)
                    + " | " + E2eReseau.rcon("e2etel duo contact " + AUTRE + " " + moi + " " + moi), () -> {
                        journal("contacts : " + noteServeur);
                        if (!noteServeur.matches("(?s).*resultat=SAVED.*resultat=SAVED.*")) {
                            echec("duo-contacts", "carnets : " + noteServeur);
                        }
                        return true;
                    }, 5, null);
            pas("duo-contacts-poses", () -> poser("a_contacts"), () -> true, 5, null);
        } else {
            attendreDrapeau("duo-attente-contacts", "a_contacts", 180);
        }

        // 2. Le porteur d'un téléphone vu par l'autre vrai client (reste du lot T2).
        pas("duo-porteur", () -> regarderLAutre(mc), () -> {
            var o = lAutre(mc);
            if (o == null || !attendu(2.0)) {
                return false;
            }
            ItemStack vue = o.getMainHandItem();
            ItemStack mien = mc.player.getMainHandItem();
            boolean tel = vue.is(PhoneRegistry.PHONE.get());
            boolean sansId = vue.getTag() == null || !vue.getTag().contains(PhoneItem.TAG_ID);
            boolean sansCarte = vue.getTag() == null || !vue.getTag().contains(PhoneItem.TAG_SIM);
            boolean mienComplet = mien.getTag() != null && mien.getTag().contains(PhoneItem.TAG_ID)
                    && mien.getTag().contains(PhoneItem.TAG_SIM);
            journal("porteur : " + AUTRE + " à " + String.format(Locale.ROOT, "%.1f", o.distanceTo(mc.player))
                    + " blocs tient " + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(vue.getItem()) + ", étiquettes reçues "
                    + (vue.getTag() == null ? "aucune" : vue.getTag().getAllKeys()) + " ; mon téléphone porte "
                    + (mien.getTag() == null ? "aucune" : mien.getTag().getAllKeys()));
            if (!tel || !sansId || !sansCarte || !mienComplet) {
                echec("duo-porteur", "téléphone " + tel + ", sans identifiant " + sansId + ", sans carte " + sansCarte
                        + ", le mien complet " + mienComplet);
            }
            return true;
        }, 20, "d01-" + r + "-voit-" + AUTRE.toLowerCase(Locale.ROOT) + "-tenir-son-telephone");
        pas("duo-porteur-pose", () -> poser(r + "_porteur"), () -> true, 5, null);
        attendreDrapeau("duo-attente-porteur", autreRole() + "_porteur", 60);

        // 3. Messages : écran fermé chez b (barre d'action, son, pastille), puis ouvert (bandeau), puis une réponse.
        if (DUO_A) {
            attendreDrapeau("duo-attente-ecoute", "b_ecoute", 60);
            ouvrirEtDeverrouiller(mc, "duo-a-msg", "app-messages", null);
            clic(mc, "duo-a-messages", "app-messages", () -> stable(mc, "msg-add") && attendu(0.8), 10, null);
            clic(mc, "duo-a-nouveau", "msg-add", () -> stable(mc, "nform-contact-0") && attendu(0.8), 10, "d02-a-nouveau-message");
            clic(mc, "duo-a-contact", "nform-contact-0", () -> stable(mc, "mt-input") && attendu(0.8), 10, null);
            entreeMessage(mc, "duo-a-msg1", DUO_MSG_1, 1, "d03-a-message-envoye");
            pas("duo-a-msg1-pose", () -> poser("a_msg1"), () -> true, 5, null);
            attendreDrapeau("duo-attente-accueil-b", "b_accueil", 120);
            entreeMessage(mc, "duo-a-msg2", DUO_MSG_2, 2, null);
            pas("duo-a-msg2-pose", () -> poser("a_msg2"), () -> true, 5, null);
            attendreDrapeau("duo-attente-reponse", "b_reponse", 120);
            pas("duo-messages", () -> releveDemande = false, () -> pageDit(mc, "{n:document.querySelectorAll('.bubble.in')"
                    + ".length,t:((document.querySelector('.bubble.in:last-of-type')||{}).textContent||'')}",
                    x -> x.get("n").getAsInt() == 1) != null && attendu(1.0), 20, "d04-a-reponse-de-maelle");
        } else {
            pas("duo-b-ecoute", () -> {
                BARRES_RECUES.clear();
                SONS_RECUS.clear();
                poser("b_ecoute");
            }, () -> mc.screen == null, 5, null);
            pas("duo-b-barre-et-son", () -> {}, () -> {
                int nonLus = PhoneClient.lastMessages().map(l -> dev.oneforallsurvival.phone.client.PhoneMessageJson
                        .unread(l)).orElse(0);
                return !BARRES_RECUES.isEmpty() && !SONS_RECUS.isEmpty() && nonLus == 1;
            }, 120, "d05-b-barre-d-action-message-de-robin");
            pas("duo-b-barre-relevee", () -> {}, () -> {
                String barre = BARRES_RECUES.get(0);
                journal("écran fermé : barre " + BARRES_RECUES + ", sons " + SONS_RECUS + ", barre affichée « "
                        + messageEnBarre(mc) + " »");
                if (!barre.startsWith(dev.oneforallsurvival.phone.message.MessageUpdates.INCOMING + "|")
                        || !barre.endsWith("|Message de " + AUTRE) || SONS_RECUS.size() != 1
                        || !SONS_RECUS.get(0).startsWith("minecraft:block.note_block.chime|hauteur 1.3")) {
                    echec("duo-b-barre-relevee", "barre " + BARRES_RECUES + ", sons " + SONS_RECUS);
                }
                return true;
            }, 3, null);
            ouvrirEtDeverrouiller(mc, "duo-b-msg", "app-messages", null);
            pas("duo-b-pastille", () -> releveDemande = false, () -> pageDit(mc, "{p:" + texteDe("msg-badge") + "}",
                    x -> "1".equals(x.get("p").getAsString())) != null && attendu(0.8), 15, "d06-b-pastille-1");
            pas("duo-b-accueil", () -> {
                BARRES_RECUES.clear();
                SONS_RECUS.clear();
                releveDemande = false;
                poser("b_accueil");
            }, () -> {
                JsonObject t = pageDit(mc, "{s:document.getElementById('toast').classList.contains('show'),t:"
                        + texteDe("toast-text") + "}", x -> x.get("s").getAsBoolean());
                return t != null && journalVrai("bandeau de la page : « " + t.get("t").getAsString() + " »");
            }, 120, "d07-b-bandeau-message-de-robin");
            pas("duo-b-bandeau-releve", () -> releveDemande = false, () -> {
                JsonObject x = pageDit(mc, "{t:" + texteDe("toast-text") + ",p:" + texteDe("msg-badge") + "}", y -> true);
                if (x == null || !attendu(1.0)) {
                    return false;
                }
                journal("écran ouvert : bandeau « " + x.get("t").getAsString() + " », pastille « " + x.get("p").getAsString()
                        + " », barres " + BARRES_RECUES + ", sons " + SONS_RECUS);
                if (!("Message de " + AUTRE).equals(x.get("t").getAsString()) || !"2".equals(x.get("p").getAsString())
                        || !BARRES_RECUES.isEmpty() || !SONS_RECUS.isEmpty()) {
                    echec("duo-b-bandeau-releve", "bandeau, pastille ou barre/son inattendus : " + x + " " + BARRES_RECUES
                            + " " + SONS_RECUS);
                }
                return true;
            }, 10, null);
            clic(mc, "duo-b-messages", "app-messages", () -> stable(mc, "msg-chat-0") && attendu(0.8), 10, null);
            clic(mc, "duo-b-fil", "msg-chat-0", () -> stable(mc, "mt-input") && pageDit(mc,
                    "{n:document.querySelectorAll('.bubble.in').length}", x -> x.get("n").getAsInt() == 2) != null
                    && attendu(1.0), 15, "d08-b-fil-deux-messages");
            entreeMessage(mc, "duo-b-reponse", DUO_MSG_3, 1, null);
            pas("duo-messages", () -> poser("b_reponse"), () -> true, 5, null);
        }

        // 4. Photo : a la prend (vrai déclencheur), la partage ; b la voit et l'enregistre.
        if (DUO_A) {
            echap(mc, "duo-a-echap-fil");
            pas("duo-a-face", () -> regarderLAutre(mc), () -> attendu(1.0), 5, null);
            ouvrirEtDeverrouiller(mc, "duo-a-photo", "app-camera", null);
            pas("duo-a-appareil", () -> stable(mc, "app-camera"), () -> cliquer(mc, "app-camera"),
                    () -> mc.screen == null && CameraClient.active() && attendu(1.5), 10, null);
            pas("duo-a-prise", () -> {
                photosAvantDuo = CameraClient.shots();
                clicDeLiaison(mc.options.keyAttack);
            }, () -> CameraClient.shots() == photosAvantDuo + 1 && PhotoClient.lastOutcome() != null
                    && !CameraClient.busy() && attendu(1.4), 15, "d09-a-photo-prise");
            pas("duo-a-prise-relevee", () -> journal("prise : issue " + PhotoClient.lastOutcome() + ", "
                    + AUTRE + " toujours là " + (lAutre(mc) != null)), () -> true, 2, null);
            pas("duo-a-retour", () -> mc.pauseGame(false), () -> !CameraClient.active() && mc.screen instanceof PhoneWebScreen
                    && attendu(1.5), 10, null);
            pas("duo-a-photos", () -> stable(mc, "app-photos"), () -> {
                releveDemande = false;
                cliquer(mc, "app-photos");
            }, () -> pageDit(mc, "{n:document.querySelectorAll('.ph-cell img[src]').length}", x -> x.get("n").getAsInt() == 1)
                    != null && stable(mc, "ph-cell-0") && attendu(1.0), 15, null);
            clic(mc, "duo-a-vignette", "ph-cell-0", () -> stable(mc, "pv-share") && attendu(1.0), 10, null);
            clic(mc, "duo-a-partager", "pv-share", () -> stable(mc, "msg-chat-0") && attendu(1.0), 12, "d10-a-envoyer-la-photo-a");
            pas("duo-a-envoyer", () -> stable(mc, "msg-chat-0"), () -> {
                releveDemande = false;
                cliquer(mc, "msg-chat-0");
            }, () -> pageDit(mc, "{n:Array.prototype.filter.call(document.querySelectorAll('.bubble.photo.out img'),"
                    + "function(i){return i.naturalWidth>0;}).length}", x -> x.get("n").getAsInt() == 1) != null
                    && attendu(1.5), 20, "d11-a-photo-envoyee");
            pas("duo-a-photo-pose", () -> poser("a_photo"), () -> true, 5, null);
            attendreDrapeau("duo-attente-photo-b", "b_photo", 120);
            pas("duo-photo", () -> {}, () -> true, 1, null);
        } else {
            attendreDrapeau("duo-attente-photo", "a_photo", 180);
            pas("duo-b-photo-recue", () -> releveDemande = false, () -> {
                JsonObject x = pageDit(mc, "{n:Array.prototype.filter.call(document.querySelectorAll('.bubble.photo.in img'),"
                        + "function(i){return i.naturalWidth>0;}).length,w:((document.querySelector('.bubble.photo.in img')"
                        + "||{}).naturalWidth||0),h:((document.querySelector('.bubble.photo.in img')||{}).naturalHeight||0),"
                        + "save:((document.querySelector('.mt-save')||{}).id||'')}",
                        y -> y.get("n").getAsInt() == 1 && !y.get("save").getAsString().isEmpty());
                if (x == null) {
                    return false;
                }
                if (!x.get("save").getAsString().equals(saveDuo)) {
                    saveDuo = x.get("save").getAsString();
                    journal("photo reçue dans le fil : " + x.get("w") + " x " + x.get("h") + " px, bouton « " + saveDuo + " »");
                }
                return stable(mc, saveDuo) && attendu(1.0);
            }, 30, "d12-b-photo-recue");
            pas("duo-b-enregistrer", () -> saveDuo != null && stable(mc, saveDuo), () -> {
                releveDemande = false;
                cliquer(mc, saveDuo);
            }, () -> pageDit(mc, "{n:document.querySelectorAll('.mt-saved').length}", x -> x.get("n").getAsInt() == 1) != null
                    && "1".equals(rconLu("e2etel duo galerie " + moi).get("n")) && attendu(1.0), 15, "d13-b-photo-enregistree");
            pas("duo-photo", () -> poser("b_photo"), () -> true, 5, null);
        }

        // 5. FaceTime de a vers b : décroché, caméras des deux côtés, vraie tête de b, anneau « parle », coupures.
        if (DUO_A) {
            attendreDrapeau("duo-attente-b-pret-ft", "b_pret_ft", 120);
            echap(mc, "duo-a-echap-photo");
            ouvrirEtDeverrouiller(mc, "duo-a-ft", "app-phone", null);
            clic(mc, "duo-a-telephone", "app-phone", () -> stable(mc, "tel-tab-contacts") && attendu(0.8), 10, null);
            clic(mc, "duo-a-contacts", "tel-tab-contacts", () -> stable(mc, "contact-facetime-0") && attendu(0.8), 10, null);
            pas("duo-a-facetime", () -> stable(mc, "contact-facetime-0"), () -> cliquer(mc, "contact-facetime-0"),
                    () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.OUTGOING) && stable(mc, "call-hangup")
                            && attendu(0.8), 15, "d14-a-facetime-sortant");
            // C1 : pendant la sonnerie, le bouton Caméra ne change rien (ma caméra s'allumera au décroché).
            pas("duo-a-sonnerie-camera", () -> {
                cameraAvantDuo = cameraMoi();
                if (mc.screen instanceof PhoneWebScreen w && w.rects().containsKey("call-camera")) {
                    cliquer(mc, "call-camera");
                    journal("sonnerie : bouton Caméra présent, touché");
                } else {
                    journal("sonnerie : bouton Caméra absent de la page");
                }
            }, () -> attendu(1.0), 5, null);
            pas("duo-a-sonnerie-camera-relevee", () -> {}, () -> {
                journal("sonnerie : ma caméra " + cameraAvantDuo + " avant le bouton, " + cameraMoi() + " après, phase "
                        + appel().map(c -> c.phase().name()).orElse("-"));
                if (!phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.OUTGOING) || cameraMoi() != cameraAvantDuo) {
                    echec("duo-a-sonnerie-camera-relevee", "pendant la sonnerie : phase ou caméra changée (caméra "
                            + cameraAvantDuo + " puis " + cameraMoi() + ")");
                }
                return true;
            }, 3, null);
            pas("duo-a-appel-pose", () -> poser("a_appel"), () -> true, 5, null);
            pas("duo-a-decroche", () -> {}, () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.ACTIVE)
                    && cameraMoi() && !cameraLui() && attendu(1.5), 60, "d15-a-camera-de-maelle-coupee");
            pas("duo-a-decroche-pose", () -> poser("a_decroche"), () -> true, 5, null);
            // C1 : les trois boutons de l'appel décroché, et le texte « La caméra de X est coupée ».
            pas("duo-a-boutons", () -> releveDemande = false, () -> {
                JsonObject x = pageDit(mc, "{off:" + texteDe("facetime-off") + "}", y -> true);
                if (x == null) {
                    return false;
                }
                boolean boutons = stable(mc, "call-mute") && stable(mc, "call-speaker") && stable(mc, "call-camera");
                journal("appel décroché : Silence, Haut-parleur, Caméra présents " + boutons + " ; cadre « "
                        + x.get("off").getAsString() + " »");
                if (!boutons || !x.get("off").getAsString().contains(AUTRE)) {
                    echec("duo-a-boutons", "boutons " + boutons + ", cadre « " + x.get("off").getAsString() + " »");
                }
                return true;
            }, 5, null);
            ftMesure(mc, "duo-a-energie-ma-camera", 24, 4);
            attendreDrapeau("duo-attente-camera-b", "b_cam", 60);
            pas("duo-a-voit-b", () -> {}, () -> cameraLui() && dev.oneforallsurvival.phone.client.facetime.FaceTimeClient
                    .view().profiled() && attendu(2.0), 20, "d16-a-voit-maelle");
            pas("duo-a-skin", () -> journal("skin vue par a : " + skinsDuo(mc)), () -> true, 2, null);
            ftMesure(mc, "duo-a-energie-deux-cameras", 24, 4);
            pas("duo-a-tete", () -> {
                lacetMin = 0f;
                lacetMax = 0f;
            }, () -> {
                releverLacet();
                return lacetMax > 25f && attendu(0.2);
            }, 15, "d17-a-tete-de-maelle-tournee");
            pas("duo-a-tete-releve", () -> {}, () -> {
                releverLacet();
                if (!attendu(5.0)) {
                    return false;
                }
                journal(String.format(Locale.ROOT, "tête de %s vue par a : lacet de %.1f à %.1f degrés", AUTRE, lacetMin, lacetMax));
                if (lacetMax - lacetMin < 50f) {
                    echec("duo-a-tete-releve", "la tête n'a pas tourné : " + lacetMin + " à " + lacetMax);
                }
                return true;
            }, 10, "d18-a-tete-de-l-autre-cote");
            pas("duo-a-tete-pose", () -> poser("a_tete"), () -> true, 5, null);
            pas("duo-a-parle", () -> {}, () -> dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.view()
                    .sample(net.minecraft.Util.getMillis()).talking() && attendu(0.3), 30, "d19-a-anneau-maelle-parle");
            pas("duo-a-silence", () -> {}, () -> !dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.view()
                    .sample(net.minecraft.Util.getMillis()).talking() && attendu(0.4), 15, "d20-a-silence");
            clic(mc, "duo-a-camera-coupee", "call-camera", () -> !cameraMoi() && attendu(0.8), 10, "d21-a-ma-camera-coupee");
            pas("duo-a-camera-coupee-pose", () -> poser("a_cam_off"), () -> true, 5, null);
            attendreDrapeau("duo-attente-b-vu-off", "b_vu_off", 60);
            clic(mc, "duo-a-camera-rallumee", "call-camera", () -> cameraMoi() && attendu(0.8), 10, null);
            pas("duo-a-camera-rallumee-pose", () -> poser("a_cam_on"), () -> true, 5, null);
            attendreDrapeau("duo-attente-b-cam-off", "b_cam_off", 60);
            pas("duo-a-voit-b-coupee", () -> {}, () -> !cameraLui() && attendu(1.0), 15, "d22-a-camera-de-maelle-coupee");
            ftMesure(mc, "duo-a-energie-camera-de-l-autre-coupee", 24, 4);
            // C4 : les deux caméras coupées, l'appel continue : 9 FE/t à l'antenne, 2 FE/t à la batterie.
            clic(mc, "duo-a-deux-coupees", "call-camera", () -> !cameraMoi() && !cameraLui() && attendu(0.8), 10,
                    "d22b-a-deux-cameras-coupees");
            ftMesure(mc, "duo-a-energie-deux-coupees", 9, 2);
            clic(mc, "duo-a-camera-rallumee-2", "call-camera", () -> cameraMoi() && attendu(0.8), 10, null);
            pas("duo-a-vu-off-pose", () -> poser("a_vu_off"), () -> true, 5, null);
            attendreDrapeau("duo-attente-b-cam-on", "b_cam_on", 60);
            pas("duo-a-voit-b-rallumee", () -> {}, () -> cameraLui() && attendu(1.5), 15, "d23-a-camera-de-maelle-rallumee");
            clic(mc, "duo-a-raccrocher", "call-hangup", () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.NONE)
                    && dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.view().callId() == 0 && attendu(1.0), 10,
                    "d24-a-apres-l-appel");
            // C6 : au raccroché, le trafic de l'antenne retombe à zéro dans la seconde.
            ftMesure(mc, "duo-a-energie-apres-l-appel", 0, -1);
            pas("duo-a-raccroche-pose", () -> poser("a_raccroche"), () -> true, 5, null);
            attendreDrapeau("duo-attente-b-fin-ft", "b_fin_ft", 60);
            pas("duo-facetime", () -> {}, () -> true, 1, null);
            // C3 : un second FaceTime depuis le contact, refusé par b : rien ne reste.
            clic(mc, "duo-a-facetime-2", "contact-facetime-0", () -> phase(dev.oneforallsurvival.phone.call
                    .PhoneCallStatePacket.Phase.OUTGOING) && attendu(0.8), 15, null);
            pas("duo-a-appel-2-pose", () -> poser("a_appel2"), () -> true, 5, null);
            pas("duo-a-refuse", () -> {}, () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.NONE)
                    && dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.view().callId() == 0 && attendu(1.0), 60,
                    "d24b-a-facetime-refuse");
            ftMesure(mc, "duo-a-energie-apres-le-refus", 0, -1);
            attendreDrapeau("duo-attente-b-refus", "b_refus", 60);
            pas("duo-refus", () -> {}, () -> true, 1, null);
        } else {
            echap(mc, "duo-b-echap-photo");
            pas("duo-b-face", () -> regarderLAutre(mc), () -> attendu(1.0), 5, null);
            ouvrirEtDeverrouiller(mc, "duo-b-ft", "app-phone", null);
            pas("duo-b-pret-ft", () -> poser("b_pret_ft"), () -> true, 5, null);
            pas("duo-b-entrant", () -> {}, () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.INCOMING)
                    && stable(mc, "call-answer") && attendu(0.8), 120, "d25-b-facetime-entrant");
            // a touche Caméra pendant la sonnerie (C1) avant que b décroche.
            attendreDrapeau("duo-attente-appel-a", "a_appel", 60);
            clic(mc, "duo-b-repondre", "call-answer", () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.ACTIVE)
                    && cameraLui() && !cameraMoi() && dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.view().profiled()
                    && attendu(2.0), 15, "d26-b-voit-robin");
            pas("duo-b-skin", () -> journal("skin vue par b : " + skinsDuo(mc)), () -> true, 2, null);
            attendreDrapeau("duo-attente-decroche-vu", "a_decroche", 90);
            clic(mc, "duo-b-camera", "call-camera", () -> cameraMoi() && attendu(0.8), 10, null);
            pas("duo-b-tete", () -> {
                teteBase = mc.player.getYRot();
                teteDebutNs = System.nanoTime();
                teteDuo = true;
                poser("b_cam");
            }, () -> true, 5, null);
            attendreDrapeau("duo-attente-tete-vue", "a_tete", 60);
            pas("duo-b-parle", () -> {
                teteDuo = false;
                mc.player.setYRot(teteBase);
                mc.player.setYHeadRot(teteBase);
                mc.player.setXRot(5f);
                journal("parole simulée : " + E2eReseau.rcon("e2etel duo parler " + moi + " 4000"));
            }, () -> true, 5, null);
            attendreDrapeau("duo-attente-a-cam-off", "a_cam_off", 60);
            pas("duo-b-voit-a-coupee", () -> {}, () -> !cameraLui() && attendu(1.0), 15, "d27-b-camera-de-robin-coupee");
            pas("duo-b-vu-off-pose", () -> poser("b_vu_off"), () -> true, 5, null);
            attendreDrapeau("duo-attente-a-cam-on", "a_cam_on", 60);
            pas("duo-b-voit-a-rallumee", () -> {}, () -> cameraLui() && attendu(1.5), 15, "d28-b-camera-de-robin-rallumee");
            clic(mc, "duo-b-camera-coupee", "call-camera", () -> !cameraMoi() && attendu(0.8), 10, "d29-b-ma-camera-coupee");
            pas("duo-b-camera-coupee-pose", () -> poser("b_cam_off"), () -> true, 5, null);
            attendreDrapeau("duo-attente-a-vu-off", "a_vu_off", 60);
            clic(mc, "duo-b-camera-rallumee", "call-camera", () -> cameraMoi() && attendu(0.8), 10, null);
            pas("duo-b-camera-rallumee-pose", () -> poser("b_cam_on"), () -> true, 5, null);
            attendreDrapeau("duo-attente-raccroche", "a_raccroche", 60);
            pas("duo-facetime", () -> {}, () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.NONE)
                    && dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.view().callId() == 0 && attendu(1.0), 15,
                    "d30-b-apres-l-appel");
            pas("duo-b-fin-ft-pose", () -> poser("b_fin_ft"), () -> true, 5, null);
            attendreDrapeau("duo-attente-appel-2", "a_appel2", 60);
            pas("duo-b-entrant-2", () -> {}, () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.INCOMING)
                    && stable(mc, "call-decline") && attendu(0.8), 30, null);
            clic(mc, "duo-b-refuser", "call-decline", () -> phase(dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase.NONE)
                    && dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.view().callId() == 0 && attendu(1.0), 15,
                    "d30b-b-facetime-refuse");
            pas("duo-refus", () -> poser("b_refus"), () -> true, 5, null);
        }
        composerDuoSuite(mc, moi);
        echap(mc, "duo-echap-fin");
        bilanDuPont();
        pas("duo-fin", () -> poser(r + "_fin"), () -> true, 5, null);
    }

    /** Les surnoms que le mode {@code surnom} pose, puis cherche à la relance du serveur. */
    private static final String SURNOM_A = "Capitaine \u00C9clair";
    private static final String SURNOM_B = "La Pirate";

    /**
     * Mode {@code surnom} (et {@code surnom-relance}, sur le même monde gardé) : deux vrais clients sur un serveur dédié.
     * a pose son surnom par la vraie commande {@code /nickname} ; b doit voir la plaque et la liste des joueurs changer ;
     * puis b pose le sien et a le voit. À la relance du serveur, les deux surnoms sont là dès l'entrée en jeu. Chaque
     * client relève le nom d'affichage, le nom de la liste des joueurs, et capture l'image (liste des joueurs ouverte).
     */
    private static void composerSurnom(Minecraft mc, boolean relance) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec("surnom", "le mode surnom se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String r = ROLE;
        String moi = nomJoueur(mc);
        String monSurnom = DUO_A ? SURNOM_A : SURNOM_B;
        String sonSurnom = DUO_A ? SURNOM_B : SURNOM_A;
        pas("sn-regles", () -> {
            mc.player.connection.sendCommand("gamemode creative");
            mc.player.connection.sendCommand("time set noon");
            mc.player.connection.sendCommand("gamerule doDaylightCycle false");
            journal("surnom : rôle " + r + ", moi " + moi + ", l'autre " + AUTRE + (relance ? ", RELANCE" : ""));
        }, () -> attendu(1.5), 10, null);
        pas("sn-pret", () -> poser(r + "_pret"), () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("sn-attente-b", "b_pret", 300);
            pas("sn-scene", () -> {
                BlockPos o = mc.player.blockPosition();
                origine = new BlockPos(o.getX(), 150, o.getZ());
                BlockPos p = origine;
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("fill " + (p.getX() - 6) + " 149 " + (p.getZ() - 6) + " " + (p.getX() + 8) + " 149 "
                                + (p.getZ() + 6) + " minecraft:smooth_stone"),
                        E2eReseau.rcon("weather clear"),
                        E2eReseau.rcon("tp " + moi + " " + (p.getX() + 0.5) + " 150 " + (p.getZ() + 0.5) + " -90 5"),
                        E2eReseau.rcon("tp " + AUTRE + " " + (p.getX() + 3.5) + " 150 " + (p.getZ() + 0.5) + " 90 5"));
                journal("scène : " + noteServeur);
            }, () -> attendu(2.0), 20, null);
            pas("sn-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        } else {
            attendreDrapeau("sn-attente-scene", "a_scene", 300);
        }
        pas("sn-regard", () -> regarderLAutre(mc), () -> lAutre(mc) != null && attendu(2.5), 20, null);

        if (!relance) {
            // 1. Avant : chacun voit le vrai nom de l'autre.
            pas("sn-avant", () -> regarderLAutre(mc), () -> {
                journal(relevSurnom(mc, "avant"));
                boolean bon = lAutre(mc).getDisplayName().getString().contains(AUTRE);
                if (!bon) {
                    echec("sn-avant", "avant tout surnom, le nom d'affichage de l'autre est « "
                            + lAutre(mc).getDisplayName().getString() + " »");
                }
                return !bon || attendu(1.0);
            }, 10, "s01-" + r + "-avant");
            pas("sn-avant-pose", () -> poser(r + "_avant"), () -> true, 5, null);
            // 2. a pose son surnom par la vraie commande.
            if (DUO_A) {
                attendreDrapeau("sn-attente-avant-b", "b_avant", 120);
                pas("sn-a-commande", () -> mc.player.connection.sendCommand("nickname " + SURNOM_A),
                        () -> dev.oneforallsurvival.nickname.NicknameView.nickname(mc.player.getUUID()).isPresent(), 15, null);
                pas("sn-a-pose", () -> poser("a_surnom"), () -> true, 5, null);
            } else {
                attendreDrapeau("sn-attente-surnom-a", "a_surnom", 120);
            }
            if (!DUO_A) {
                pas("sn-b-voit-a", () -> {
                    regarderLAutre(mc);
                    mc.options.keyPlayerList.setDown(true);
                }, () -> {
                    var o = lAutre(mc);
                    boolean nom = o != null && o.getDisplayName().getString().contains(SURNOM_A);
                    boolean tab = tabDe(mc).contains(SURNOM_A);
                    journal(relevSurnom(mc, "après la commande de a"));
                    if (nom && tab && attendu(1.5)) {
                        return true;
                    }
                    return false;
                }, 15, "s02-b-voit-le-surnom-de-a");
                pas("sn-b-lache-liste", () -> mc.options.keyPlayerList.setDown(false), () -> true, 3, null);
                // b pose le sien : refus d'un vrai nom d'abord (la vraie commande), puis un bon surnom.
                pas("sn-b-refus", () -> mc.player.connection.sendCommand("nickname " + AUTRE),
                        () -> attendu(1.5), 5, "s03-b-refus-vrai-nom");
                pas("sn-b-commande", () -> mc.player.connection.sendCommand("nickname " + SURNOM_B),
                        () -> dev.oneforallsurvival.nickname.NicknameView.nickname(mc.player.getUUID()).isPresent(), 15, null);
                pas("sn-b-pose", () -> poser("b_surnom"), () -> true, 5, null);
            } else {
                attendreDrapeau("sn-attente-surnom-b", "b_surnom", 180);
                pas("sn-a-voit-b", () -> {
                    regarderLAutre(mc);
                    mc.options.keyPlayerList.setDown(true);
                }, () -> {
                    var o = lAutre(mc);
                    boolean nom = o != null && o.getDisplayName().getString().contains(SURNOM_B);
                    boolean tab = tabDe(mc).contains(SURNOM_B);
                    journal(relevSurnom(mc, "après la commande de b"));
                    return nom && tab && attendu(1.5);
                }, 15, "s04-a-voit-le-surnom-de-b");
                pas("sn-a-lache-liste", () -> mc.options.keyPlayerList.setDown(false), () -> true, 3, null);
            }
        } else {
            // Relance : le surnom de l'autre et le mien sont déjà là, relus du monde par le serveur.
            pas("sn-relance", () -> {
                regarderLAutre(mc);
                mc.options.keyPlayerList.setDown(true);
            }, () -> {
                var o = lAutre(mc);
                boolean nom = o != null && o.getDisplayName().getString().contains(sonSurnom);
                boolean tab = tabDe(mc).contains(sonSurnom);
                boolean mien = dev.oneforallsurvival.nickname.NicknameView.nickname(mc.player.getUUID())
                        .filter(monSurnom::equals).isPresent();
                journal(relevSurnom(mc, "après la relance du serveur") + " ; mon surnom connu " + mien);
                return nom && tab && mien && attendu(1.5);
            }, 20, "s05-" + r + "-apres-relance");
            pas("sn-relance-liste", () -> mc.options.keyPlayerList.setDown(false), () -> true, 3, null);
            pas("sn-relance-show", () -> mc.player.connection.sendCommand("nickname"), () -> attendu(1.5), 5,
                    "s06-" + r + "-nickname-seul");
        }
        pas("sn-fin", () -> poser(r + "_fin"), () -> true, 5, null);
        attendreDrapeau("sn-attente-fin-autre", (DUO_A ? "b" : "a") + "_fin", 120);
    }

    /** Le nom de l'autre dans la liste des joueurs (nom du jeu ou nom d'affichage envoyé par le serveur). */
    private static String tabDe(Minecraft mc) {
        var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(AUTRE);
        if (info == null) {
            return "(absent de la liste)";
        }
        return info.getTabListDisplayName() == null ? info.getProfile().getName() : info.getTabListDisplayName().getString();
    }

    private static String relevSurnom(Minecraft mc, String moment) {
        var o = lAutre(mc);
        return "surnom [" + moment + "] : plaque (nom d'affichage) de " + AUTRE + " = « "
                + (o == null ? "absent" : o.getDisplayName().getString()) + " », nom du profil « "
                + (o == null ? "absent" : o.getGameProfile().getName()) + " », liste des joueurs « " + tabDe(mc)
                + " », mon nom d'affichage « " + mc.player.getDisplayName().getString() + " »";
    }

    private static final String DUO_MSG_4 = "Je tape doucement…";
    private static final String DUO_MSG_5 = "Ce message part sans réseau.";
    private static final String DUO_MSG_6 = "Tu le liras en revenant.";
    private static boolean cameraAvantDuo;
    private static long ftPile0;
    private static long ftTic0;
    private static String resendDuo = "";
    private static int bullesDuo;
    private static String photoDuo = "";
    private static boolean horsLigneVoulu;
    private static int priseRafale;
    private static int galerieDuo;

    /**
     * Énergie d'un moment de l'appel (C4, C6 ; A5 hors appel) : trafic de l'antenne du banc (le même pour les deux joueurs)
     * et dépense de la batterie en main, relevés par la console à 3 s d'écart. {@code attPile} négatif : non vérifié.
     */
    private static void ftMesure(Minecraft mc, String nom, int attTrafic, int attPile) {
        String moi = nomJoueur(mc);
        // La pile se paie par blocs de 20 tics (ItemBattery.Prepaid) : laisser passer le bloc payé à l'ancien taux, puis
        // mesurer sur 6 s (env. 120 tics) avec une marge d'un bloc, sinon la mesure tombe à 3 ou 4 blocs selon la phase.
        pas(nom + "-calme", () -> {}, () -> attendu(1.2), 5, null);
        pas(nom + "-debut", () -> {
            Map<String, String> m = rconLu("e2etel facetime etat " + moi + " " + xyz(antenneDuo()) + " " + xyz(antenneDuo()));
            ftPile0 = Long.parseLong(m.getOrDefault("pile", "-1"));
            ftTic0 = Long.parseLong(m.getOrDefault("tic", "0"));
        }, () -> attendu(6.0), 9, null);
        pas(nom, () -> {}, () -> {
            Map<String, String> m = rconLu("e2etel facetime etat " + moi + " " + xyz(antenneDuo()) + " " + xyz(antenneDuo()));
            long pile = Long.parseLong(m.getOrDefault("pile", "-1"));
            long tic = Long.parseLong(m.getOrDefault("tic", "0"));
            int trafic = Integer.parseInt(m.getOrDefault("traficA", "-1"));
            double parTic = tic > ftTic0 ? (ftPile0 - pile) / (double) (tic - ftTic0) : -1;
            journal(String.format(Locale.ROOT, "%s : trafic de l'antenne %d FE/t (attendu %d), batterie %.2f FE/t sur %d tics%s"
                    + " ; appel %s, caméras appelant %s appelé %s", nom, trafic, attTrafic, parTic, tic - ftTic0,
                    attPile < 0 ? "" : " (attendu " + attPile + ")", m.get("etat"), m.get("cameraAppelant"), m.get("cameraAppele")));
            double marge = tic > ftTic0 ? 20.0 * Math.max(attPile, 0) / (tic - ftTic0) + 0.1 : 0.3;
            if (trafic != attTrafic || (attPile >= 0 && Math.abs(parTic - attPile) > marge)) {
                echec(nom, "trafic " + trafic + " (attendu " + attTrafic + "), batterie " + parTic + " FE/t (attendu " + attPile + ")");
            }
            return true;
        }, 5, null);
    }

    /**
     * La suite du banc (demande de Killian du 03/12 : automatiser {@code docs/a-tester-par-killian.md} A, B et C) :
     * « écrit… », non distribué puis renvoyé, photo sans réseau, retrait par l'équipe, suppression d'une conversation,
     * message à un joueur hors ligne ; puis a seul : viseur, batterie, selfie, cadence, sorties, galerie, visionneuse de
     * l'équipe. Chaque pas raté laisse les suivants se jouer (les drapeaux sont posés quand même).
     */
    private static void composerDuoSuite(Minecraft mc, String moi) {
        // 6. Les deux dans le fil l'un de l'autre.
        echap(mc, "duo-suite-echap");
        ouvrirEtDeverrouiller(mc, "duo-suite", "app-messages", null);
        clic(mc, "duo-suite-messages", "app-messages", () -> stable(mc, "msg-chat-0") && attendu(0.8), 10, null);
        clic(mc, "duo-suite-fil", "msg-chat-0", () -> stable(mc, "mt-input") && attendu(1.0), 10, null);
        pas("duo-suite-fil-pose", () -> poser(ROLE + "_fil"), () -> true, 5, null);
        attendreDrapeau("duo-attente-fil", autreRole() + "_fil", 120);

        // 6a. B2 « X écrit… » : b tape sans envoyer, a voit l'indicateur ; puis b envoie.
        if (DUO_A) {
            attendreDrapeau("duo-attente-tape", "b_tape", 60);
            pas("duo-a-ecrit", () -> releveDemande = false, () -> {
                JsonObject x = pageDit(mc, "{e:document.getElementById('mt-typing').classList.contains('show'),t:"
                        + texteDe("mt-typing") + "}", y -> y.get("e").getAsBoolean());
                return x != null && attendu(0.3) && journalVrai("indicateur « écrit… » affiché (trois points animés)");
            }, 10, "d31-a-maelle-ecrit");
            pas("duo-a-ecrit-pose", () -> poser("a_ecrit"), () -> true, 5, null);
            pas("duo-a-message-tape", () -> releveDemande = false, () -> pageDit(mc,
                    "{n:document.querySelectorAll('.bubble.in').length,t:((Array.prototype.slice.call(document"
                            + ".querySelectorAll('.bubble.in')).pop()||{}).textContent||'')}",
                    y -> y.get("t").getAsString().contains(DUO_MSG_4)) != null && attendu(0.8), 20, null);
            pas("duo-ecrit", () -> {}, () -> true, 1, null);
        } else {
            clic(mc, "duo-b-tape-champ", "mt-input", () -> attendu(0.4), 10, null);
            pas("duo-b-tape", () -> ecrire(mc, DUO_MSG_4), () -> attendu(0.8), 5, null);
            pas("duo-b-tape-pose", () -> poser("b_tape"), () -> true, 5, null);
            attendreDrapeau("duo-attente-ecrit-vu", "a_ecrit", 60);
            pas("duo-b-tape-entree", () -> {
                releveDemande = false;
                toucheReelle(mc, GLFW.GLFW_KEY_ENTER, (char) 0);
            }, () -> pageDit(mc, "{t:((Array.prototype.slice.call(document.querySelectorAll('.bubble.out')).pop()||{})"
                    + ".textContent||'')}", y -> y.get("t").getAsString().contains(DUO_MSG_4)) != null && attendu(0.8), 15, null);
            pas("duo-ecrit", () -> {}, () -> true, 1, null);
        }

        // 6b. B3 sans réseau (mode avion de a) : « Non distribué », réseau revenu, « Renvoyer » : b le reçoit.
        String renvoi = "{n:document.querySelectorAll('[id^=mt-resend-]').length,id:((document.querySelector("
                + "'[id^=mt-resend-]')||{}).id||''),t:((Array.prototype.slice.call(document.querySelectorAll('.bubble.out'))"
                + ".pop()||{}).textContent||'')}";
        if (DUO_A) {
            pas("duo-a-avion", () -> journal("mode avion : " + E2eReseau.rcon("e2etel duo avion " + moi + " true")),
                    () -> attendu(0.8), 5, null);
            clic(mc, "duo-a-rate-champ", "mt-input", () -> attendu(0.4), 10, null);
            pas("duo-a-rate-saisie", () -> ecrire(mc, DUO_MSG_5), () -> attendu(0.6), 5, null);
            pas("duo-a-non-distribue", () -> {
                releveDemande = false;
                toucheReelle(mc, GLFW.GLFW_KEY_ENTER, (char) 0);
            }, () -> {
                JsonObject x = pageDit(mc, renvoi, y -> y.get("n").getAsInt() == 1);
                if (x == null) {
                    return false;
                }
                resendDuo = x.get("id").getAsString();
                return attendu(1.0) && journalVrai("non distribué : « " + x.get("t").getAsString() + " », bouton « " + resendDuo + " »");
            }, 15, "d32-a-non-distribue");
            pas("duo-a-reseau-revenu", () -> journal("mode avion : " + E2eReseau.rcon("e2etel duo avion " + moi + " false")),
                    () -> attendu(0.8), 5, null);
            pas("duo-a-renvoyer", () -> !resendDuo.isEmpty() && stable(mc, resendDuo), () -> {
                releveDemande = false;
                cliquer(mc, resendDuo);
            }, () -> pageDit(mc, renvoi, y -> y.get("n").getAsInt() == 0) != null && attendu(1.0), 15, "d33-a-renvoye");
            pas("duo-a-renvoi-pose", () -> poser("a_renvoi"), () -> true, 5, null);
            pas("duo-non-distribue", () -> {}, () -> true, 1, null);
        } else {
            attendreDrapeau("duo-attente-renvoi", "a_renvoi", 120);
            pas("duo-b-renvoi-recu", () -> releveDemande = false, () -> pageDit(mc, "{t:((Array.prototype.slice.call(document"
                    + ".querySelectorAll('.bubble.in')).pop()||{}).textContent||'')}",
                    y -> y.get("t").getAsString().contains(DUO_MSG_5)) != null && attendu(1.0), 20, "d34-b-message-renvoye-recu");
            pas("duo-non-distribue", () -> {}, () -> true, 1, null);
        }

        // 6c. B4 une photo sans réseau : « Non distribué » avec la photo, puis « Renvoyer » sans doublon chez b.
        String photosOut = "{n:Array.prototype.filter.call(document.querySelectorAll('.bubble.photo.out img'),function(i)"
                + "{return i.naturalWidth>0;}).length,r:document.querySelectorAll('[id^=mt-resend-]').length,id:((document"
                + ".querySelector('[id^=mt-resend-]')||{}).id||'')}";
        if (DUO_A) {
            pas("duo-a-avion-photo", () -> journal("mode avion : " + E2eReseau.rcon("e2etel duo avion " + moi + " true")),
                    () -> attendu(0.5), 5, null);
            echap(mc, "duo-a-echap-fil-2");
            ouvrirEtDeverrouiller(mc, "duo-a-photo-2", "app-photos", null);
            clic(mc, "duo-a-photos-2", "app-photos", () -> stable(mc, "ph-cell-0") && attendu(1.0), 15, null);
            clic(mc, "duo-a-vignette-2", "ph-cell-0", () -> stable(mc, "pv-share") && attendu(1.0), 10, null);
            clic(mc, "duo-a-partager-2", "pv-share", () -> stable(mc, "msg-chat-0") && attendu(1.0), 12, null);
            pas("duo-a-photo-non-distribuee", () -> stable(mc, "msg-chat-0"), () -> {
                releveDemande = false;
                cliquer(mc, "msg-chat-0");
            }, () -> {
                JsonObject x = pageDit(mc, photosOut, y -> y.get("n").getAsInt() == 2 && y.get("r").getAsInt() == 1);
                if (x == null) {
                    return false;
                }
                resendDuo = x.get("id").getAsString();
                return attendu(1.5);
            }, 20, "d35-a-photo-non-distribuee");
            pas("duo-a-reseau-revenu-2", () -> journal("mode avion : " + E2eReseau.rcon("e2etel duo avion " + moi + " false")),
                    () -> attendu(0.8), 5, null);
            pas("duo-a-renvoyer-photo", () -> !resendDuo.isEmpty() && stable(mc, resendDuo), () -> {
                releveDemande = false;
                cliquer(mc, resendDuo);
            }, () -> pageDit(mc, photosOut, y -> y.get("n").getAsInt() == 2 && y.get("r").getAsInt() == 0) != null
                    && attendu(1.5), 20, "d36-a-photo-renvoyee");
            pas("duo-a-photo-2-pose", () -> poser("a_photo2"), () -> true, 5, null);
            attendreDrapeau("duo-attente-photo-2-b", "b_photo2", 90);
            pas("duo-photo-sans-reseau", () -> {}, () -> true, 1, null);
        } else {
            attendreDrapeau("duo-attente-photo-2", "a_photo2", 180);
            pas("duo-b-photo-2", () -> releveDemande = false, () -> {
                JsonObject x = pageDit(mc, "{n:Array.prototype.filter.call(document.querySelectorAll('.bubble.photo.in img'),"
                        + "function(i){return i.naturalWidth>0;}).length,b:document.querySelectorAll('.bubble.photo.in').length}",
                        y -> y.get("b").getAsInt() >= 2 && y.get("n").getAsInt() >= 2);
                if (x == null || !attendu(2.0)) {
                    return false;
                }
                journal("photos reçues dans le fil : " + x.get("n") + " image(s), " + x.get("b") + " bulle(s) photo");
                if (x.get("b").getAsInt() != 2) {
                    echec("duo-b-photo-2", "doublon ou manque : " + x.get("b") + " bulles photo, 2 attendues");
                }
                return true;
            }, 45, "d37-b-photo-renvoyee-recue");
            pas("duo-b-photo-2-pose", () -> poser("b_photo2"), () -> true, 5, null);
            pas("duo-photo-sans-reseau", () -> {}, () -> true, 1, null);
        }

        // 6d. B6 l'équipe retire la photo (commande d'un opérateur) : « Photo retirée » chez les deux, plus d'« Enregistrer ».
        String retiree = "{n:Array.prototype.filter.call(document.querySelectorAll('.bubble.photo'),function(b){return "
                + "b.textContent.indexOf('Photo retirée')>=0;}).length,s:document.querySelectorAll('.mt-save').length}";
        if (DUO_A) {
            pas("duo-a-retrait", () -> {
                releveDemande = false;
                photoDuo = rconLu("e2etel duo photos " + moi).getOrDefault("derniere", "-");
                journal("retrait par l'équipe de la photo " + photoDuo.substring(0, Math.min(8, photoDuo.length())) + "…");
                mc.player.connection.sendCommand("phone photos retirer " + photoDuo);
            }, () -> pageDit(mc, retiree, y -> y.get("n").getAsInt() >= 1) != null && attendu(1.5), 20, "d38-a-photo-retiree");
            pas("duo-a-retrait-pose", () -> poser("a_retrait"), () -> true, 5, null);
            pas("duo-equipe", () -> {}, () -> true, 1, null);
        } else {
            attendreDrapeau("duo-attente-retrait", "a_retrait", 120);
            pas("duo-b-retrait", () -> releveDemande = false, () -> {
                JsonObject x = pageDit(mc, retiree, y -> y.get("n").getAsInt() >= 1);
                if (x == null || !attendu(1.5)) {
                    return false;
                }
                journal("chez b après le retrait : " + x.get("n") + " bulle(s) « Photo retirée », boutons Enregistrer " + x.get("s"));
                if (x.get("s").getAsInt() != 0) {
                    echec("duo-b-retrait", "un bouton « Enregistrer » reste sous une photo retirée");
                }
                return true;
            }, 20, "d39-b-photo-retiree");
            pas("duo-equipe", () -> {}, () -> true, 1, null);
        }

        // 6e. B5 (Messages) supprimer une conversation : seule la carte de b la perd.
        if (DUO_A) {
            pas("duo-a-bulles-avant", () -> releveDemande = false, () -> {
                JsonObject x = pageDit(mc, "{n:document.querySelectorAll('.bubble').length}", y -> true);
                if (x == null) {
                    return false;
                }
                bullesDuo = x.get("n").getAsInt();
                return true;
            }, 5, null);
            pas("duo-a-bulles-pose", () -> poser("a_bulles"), () -> true, 5, null);
            attendreDrapeau("duo-attente-suppression", "b_suppr", 120);
            pas("duo-a-fil-intact", () -> releveDemande = false, () -> pageDit(mc,
                    "{n:document.querySelectorAll('.bubble').length}", y -> y.get("n").getAsInt() == bullesDuo) != null
                    && attendu(1.5), 15, "d41-a-fil-intact-apres-la-suppression-chez-b");
            pas("duo-suppression", () -> {}, () -> true, 1, null);
        } else {
            attendreDrapeau("duo-attente-bulles", "a_bulles", 120);
            clic(mc, "duo-b-supprimer", "mt-delete", () -> stable(mc, "alert-1") && attendu(1.0), 10,
                    "d40a-b-confirmer-la-suppression");
            clic(mc, "duo-b-supprimer-confirme", "alert-1", () -> attendu(1.0), 15, null);
            pas("duo-b-supprimee", () -> releveDemande = false, () -> pageDit(mc,
                    "{n:document.querySelectorAll('.msg-row').length,c:document.getElementById('msg-chat-0')?1:0}",
                    y -> y.get("n").getAsInt() == 0 && y.get("c").getAsInt() == 0) != null && attendu(0.5), 15,
                    "d40-b-conversation-supprimee");
            pas("duo-b-suppr-pose", () -> poser("b_suppr"), () -> true, 5, null);
            pas("duo-suppression", () -> {}, () -> true, 1, null);
        }

        // 6f. B (Messages) écrire à un joueur hors ligne : b quitte le serveur, a écrit, b revient et le trouve.
        if (DUO_A) {
            attendreDrapeau("duo-attente-depart", "b_parti", 120);
            pas("duo-a-b-parti", () -> {}, () -> lAutre(mc) == null && attendu(1.0), 20, null);
            clic(mc, "duo-a-hors-ligne-champ", "mt-input", () -> attendu(0.4), 10, null);
            pas("duo-a-hors-ligne-saisie", () -> ecrire(mc, DUO_MSG_6), () -> attendu(0.6), 5, null);
            pas("duo-a-hors-ligne", () -> {
                releveDemande = false;
                toucheReelle(mc, GLFW.GLFW_KEY_ENTER, (char) 0);
            }, () -> {
                JsonObject x = pageDit(mc, renvoi, y -> y.get("t").getAsString().contains(DUO_MSG_6));
                if (x == null || !attendu(1.0)) {
                    return false;
                }
                if (x.get("n").getAsInt() != 0) {
                    echec("duo-a-hors-ligne", "message à un joueur hors ligne « Non distribué »");
                }
                return true;
            }, 15, "d42-a-message-a-maelle-hors-ligne");
            pas("duo-a-hors-ligne-pose", () -> poser("a_hors"), () -> true, 5, null);
            attendreDrapeau("duo-attente-retour", "b_retour", 180);
            pas("duo-hors-ligne", () -> {}, () -> true, 1, null);
        } else {
            echap(mc, "duo-b-echap-depart");
            pas("duo-b-depart", () -> {
                horsLigneVoulu = true;
                poser("b_parti");
                mc.tell(() -> {
                    if (mc.level != null) {
                        mc.level.disconnect();
                    }
                    mc.clearLevel(new GenericDirtMessageScreen(Component.translatable("menu.savingLevel")));
                    mc.setScreen(new TitleScreen());
                });
            }, () -> mc.level == null && attendu(2.0), 20, null);
            attendreDrapeau("duo-attente-hors-ligne", "a_hors", 120);
            pas("duo-b-reconnexion", () -> mc.tell(() -> ConnectScreen.startConnecting(new TitleScreen(), mc,
                    ServerAddress.parseString(SERVEUR), new ServerData("Lost Island (essai du téléphone)", SERVEUR, false), false)),
                    () -> mc.player != null && mc.level != null && mc.screen == null && mc.levelRenderer.hasRenderedAllChunks()
                            && attendu(4.0), 90, null);
            pas("duo-b-revenu", () -> horsLigneVoulu = false, () -> true, 1, null);
            ouvrirEtDeverrouiller(mc, "duo-b-retour", "app-messages", null);
            pas("duo-b-pastille-retour", () -> releveDemande = false, () -> pageDit(mc, "{p:" + texteDe("msg-badge") + "}",
                    x -> "1".equals(x.get("p").getAsString())) != null && attendu(0.8), 15, "d43-b-pastille-au-retour");
            clic(mc, "duo-b-messages-retour", "app-messages", () -> stable(mc, "msg-chat-0") && attendu(0.8), 10, null);
            clic(mc, "duo-b-fil-retour", "msg-chat-0", () -> pageDit(mc, "{t:((Array.prototype.slice.call(document"
                    + ".querySelectorAll('.bubble.in')).pop()||{}).textContent||'')}",
                    y -> y.get("t").getAsString().contains(DUO_MSG_6)) != null && attendu(1.0), 15, "d44-b-message-lu-au-retour");
            pas("duo-b-retour-pose", () -> poser("b_retour"), () -> true, 5, null);
            pas("duo-hors-ligne", () -> {}, () -> true, 1, null);
        }

        // 7. a seul (b l'attend) : l'appareil photo (A1, A3 à A7) et la visionneuse de l'équipe.
        if (!DUO_A) {
            echap(mc, "duo-b-echap-seul");
            attendreDrapeau("duo-attente-seul", "a_seul", 420);
            pas("duo-appareil", () -> {}, () -> true, 1, null);
            return;
        }
        echap(mc, "duo-a-echap-seul");
        ouvrirEtDeverrouiller(mc, "duo-a-seul", "app-camera", null);
        // A1 viseur : plein écran, sans main ni barre ni viseur du jeu, souris libre (la garde du banc la surveille aussi).
        pas("duo-a-viseur", () -> stable(mc, "app-camera"), () -> cliquer(mc, "app-camera"), () -> {
            if (!(mc.screen == null && CameraClient.active() && attendu(1.5))) {
                return false;
            }
            boolean libre = !mc.mouseHandler.isMouseGrabbed()
                    && GLFW.glfwGetInputMode(mc.getWindow().getWindow(), GLFW.GLFW_CURSOR) == GLFW.GLFW_CURSOR_NORMAL;
            journal("viseur : caméra " + mc.options.getCameraType() + ", souris libre " + libre);
            if (!libre) {
                echec("duo-a-viseur", "la souris est capturée pendant le viseur");
            }
            return true;
        }, 10, "d45-a-viseur");
        // A5 batterie : le viseur dépense 2 FE par tic.
        ftMesure(mc, "duo-a-energie-viseur", 0, 2);
        // A3 selfie : clic droit, la caméra passe devant, clic gauche prend la photo, clic droit revient.
        pas("duo-a-selfie", () -> clicDeLiaison(mc.options.keyUse), () -> CameraClient.selfie()
                && mc.options.getCameraType() == net.minecraft.client.CameraType.THIRD_PERSON_FRONT && attendu(1.2), 6,
                "d46-a-viseur-selfie");
        pas("duo-a-selfie-prise", () -> {
            photosAvantDuo = CameraClient.shots();
            clicDeLiaison(mc.options.keyAttack);
        }, () -> CameraClient.shots() == photosAvantDuo + 1 && PhotoClient.lastOutcome() != null && !CameraClient.busy()
                && attendu(1.4), 15, "d47-a-selfie-pris");
        pas("duo-a-selfie-issue", () -> journal("selfie : issue " + PhotoClient.lastOutcome()), () -> {
            var issue = PhotoClient.lastOutcome();
            if (issue == null || issue.outcome() != dev.oneforallsurvival.phone.photo.PhotoStore.Outcome.STORED) {
                echec("duo-a-selfie-issue", "selfie non rangé : " + issue);
            }
            return true;
        }, 2, null);
        pas("duo-a-photo-retour", () -> clicDeLiaison(mc.options.keyUse), () -> !CameraClient.selfie()
                && mc.options.getCameraType() == net.minecraft.client.CameraType.FIRST_PERSON && attendu(1.0), 6, null);
        // A6 cadence : des prises jusqu'au refus « Attends un peu » (6 par minute, la photo partagée comptant aussi).
        pas("duo-a-rafale", () -> {
            priseRafale = 0;
            photosAvantDuo = CameraClient.shots();
        }, () -> {
            var issue = PhotoClient.lastOutcome();
            if (issue != null && issue.outcome() == dev.oneforallsurvival.phone.photo.PhotoStore.Outcome.TOO_FAST) {
                return true;
            }
            if (!CameraClient.busy() && CameraClient.shots() == photosAvantDuo + priseRafale && priseRafale < 10
                    && secondes(debutPasNs) > 1.5 * priseRafale) {
                priseRafale++;
                clicDeLiaison(mc.options.keyAttack);
            }
            return false;
        }, 40, null);
        pas("duo-a-cadence", () -> {}, () -> {
            if (!attendu(0.6)) {
                return false;
            }
            journal("cadence : refus « " + CameraClient.note() + " » à la prise " + priseRafale + " de la rafale (le selfie"
                    + " et les prises précédentes de la minute comptent)");
            if (!"Attends un peu".equals(CameraClient.note())) {
                echec("duo-a-cadence", "note du viseur « " + CameraClient.note() + " »");
            }
            return true;
        }, 4, "d48-a-attends-un-peu");
        // A4 sorties : Échap revient au téléphone ; l'inventaire ferme viseur et téléphone ; changer de case ferme l'écran.
        pas("duo-a-echap-viseur", () -> mc.pauseGame(false), () -> !CameraClient.active() && mc.screen instanceof PhoneWebScreen
                && mc.options.getCameraType() == net.minecraft.client.CameraType.FIRST_PERSON && attendu(1.5), 10,
                "d49-a-echap-retour-au-telephone");
        pas("duo-a-viseur-2", () -> stable(mc, "app-camera"), () -> cliquer(mc, "app-camera"),
                () -> mc.screen == null && CameraClient.active() && attendu(1.0), 10, null);
        pas("duo-a-inventaire", () -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)),
                () -> !CameraClient.active() && mc.screen instanceof net.minecraft.client.gui.screens.inventory
                        .EffectRenderingInventoryScreen<?> && attendu(1.0)
                        && journalVrai("inventaire : écran " + mc.screen.getClass().getSimpleName() + ", viseur fermé"), 6,
                "d50-a-inventaire-ferme-le-viseur");
        pas("duo-a-inventaire-ferme", () -> mc.setScreen(null), () -> mc.screen == null && attendu(0.8), 4, null);
        ouvrir(mc, "duo-a-case-ouverture", null, null);
        pas("duo-a-case", () -> mc.player.getInventory().selected = 1, () -> mc.screen == null
                && "message.oneforallsurvival.phone.closed.phone_gone".equals(messageEnBarre(mc)) && attendu(0.6), 10,
                "d51-a-telephone-plus-en-main");
        pas("duo-a-case-retour", () -> mc.player.getInventory().selected = 0, () -> attendu(0.8), 3, null);
        // A5 batterie vide : le viseur se ferme.
        ouvrirEtDeverrouiller(mc, "duo-a-pile", "app-camera", null);
        pas("duo-a-viseur-3", () -> stable(mc, "app-camera"), () -> cliquer(mc, "app-camera"),
                () -> mc.screen == null && CameraClient.active() && attendu(1.0), 10, null);
        pas("duo-a-pile-vide", () -> journal("batterie : " + E2eReseau.rcon("e2etel duo pile " + moi + " 0")),
                () -> !CameraClient.active() && attendu(1.0) && journalVrai("batterie vide : écran " + mc.screen
                        + ", barre « " + messageEnBarre(mc) + " »"), 10, "d52-a-batterie-vide");
        pas("duo-a-pile-pleine", () -> journal("batterie : " + E2eReseau.rcon("e2etel duo pile " + moi + " 10000000")),
                () -> attendu(1.0), 5, null);
        // A7 galerie : grille (la plus récente d'abord, « Selfie »), visionneuse, suppression confirmée.
        echap(mc, "duo-a-echap-galerie");
        ouvrirEtDeverrouiller(mc, "duo-a-galerie", "app-photos", null);
        pas("duo-a-galerie-grille", () -> stable(mc, "app-photos"), () -> {
            releveDemande = false;
            cliquer(mc, "app-photos");
        }, () -> {
            JsonObject x = pageDit(mc, "{n:document.querySelectorAll('.ph-cell').length,i:document.querySelectorAll("
                    + "'.ph-cell img[src]').length,s:document.querySelectorAll('.ph-tag').length,c:" + texteDe("ph-count") + "}",
                    y -> y.get("n").getAsInt() > 0 && y.get("i").getAsInt() == y.get("n").getAsInt());
            if (x == null || !attendu(1.5)) {
                return false;
            }
            galerieDuo = x.get("n").getAsInt();
            journal("galerie : " + x.get("n") + " photo(s), « " + x.get("c").getAsString() + " », étiquettes Selfie " + x.get("s"));
            if (x.get("s").getAsInt() < 1) {
                echec("duo-a-galerie-grille", "aucune étiquette « Selfie »");
            }
            return true;
        }, 20, "d53-a-galerie");
        clic(mc, "duo-a-galerie-vignette", "ph-cell-0", () -> stable(mc, "pv-delete") && attendu(1.0) && pageDit(mc, "{t:"
                + texteDe("pv-title") + "}", y -> journalVrai("visionneuse : titre « " + y.get("t").getAsString() + " »")) != null,
                10, "d54-a-visionneuse");
        clic(mc, "duo-a-galerie-supprimer", "pv-delete", () -> stable(mc, "alert-1") && attendu(1.0), 10,
                "d55a-a-confirmer-la-suppression");
        clic(mc, "duo-a-galerie-supprimee", "alert-1", () -> attendu(1.0), 15, null);
        pas("duo-a-galerie-relue", () -> releveDemande = false, () -> pageDit(mc,
                "{n:document.querySelectorAll('.ph-cell').length}", y -> y.get("n").getAsInt() == galerieDuo - 1) != null
                && attendu(0.5), 15, "d55-a-galerie-apres-suppression");
        // B6 la visionneuse de l'équipe et le journal des envois.
        echap(mc, "duo-a-echap-equipe");
        pas("duo-a-voir", () -> {
            photoDuo = rconLu("e2etel duo photos " + moi).getOrDefault("avant", "-");
            mc.player.connection.sendCommand("phone photos voir " + photoDuo);
        }, () -> mc.screen instanceof dev.oneforallsurvival.phone.photo.client.PhotoViewerScreen v && v.shows()
                && attendu(1.5), 12, "d56-a-visionneuse-de-l-equipe");
        pas("duo-a-voir-fermer", () -> mc.screen.onClose(), () -> mc.screen == null, 4, null);
        pas("duo-a-journal", () -> mc.player.connection.sendCommand("phone photos journal"), () -> attendu(1.5), 5,
                "d57-a-journal-des-photos");
        pas("duo-appareil", () -> poser("a_seul"), () -> true, 5, null);
    }

    // --- L'abonnement du téléphone à deux vrais clients (lot T6, tâche 7) ----------------------------------------------------

    /** Ce que la ligne « Abonnement » des Réglages montre : la valeur, puis « demain », l'impayé et la carte suspendue. */
    private static final String ETAT_PLAN = "{p:" + texteDe("set-plan") + ",n:" + texteDe("set-plan-next") + ",d:"
            + texteDe("set-plan-due") + ",c:" + texteDe("set-plan-cut") + "}";
    /** Les cartes de l'appli « Antenne » : titulaire, régime et impayé de chacune (« Maelle||Impayé 7 cuivres »), le total. */
    private static final String ETAT_CARTES = "(function(){return{l:[].map.call(document.querySelectorAll("
            + "'#ant-card-list .ant-item'),function(c){return[c.querySelector('.ant-line.soft').textContent,(c.querySelector("
            + "'.ant-regime')||{}).textContent||'',(c.querySelector('.ant-unpaid')||{}).textContent||''].join('|');})"
            + ".join(';'),t:" + texteDe("ant-unpaid") + "};})()";
    private static final String AVIS_PRELEVEE = "message.oneforallsurvival.debit.paid.held";
    private static final String AVIS_REFUSE = "message.oneforallsurvival.debit.refused";
    private static final String AVIS_IMPAYE = "message.oneforallsurvival.operator.founder_unpaid";
    private static final String PLAN_7 = "7 cuivres par jour";
    private static final String PLAN_IMPAYE = "Impayé : 7 cuivres";
    /** Le relevé juste avant un minuit et celui d'après (le jour du prélèvement a changé), pour calculer l'attendu. */
    private static volatile Map<String, String> aboAvant = Map.of();
    private static volatile Map<String, String> aboApres = Map.of();
    private static volatile long aboJourAvant;
    private static volatile long aboSondeNs;
    private static volatile String aboNumeroAvant = "";

    /** Des paires clé, valeur : {@code Map.of} s'arrête à dix paires. */
    private static Map<String, String> attendus(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(kv[i], kv[i + 1]);
        }
        return m;
    }

    /** Les espaces insécables de la page ramenés à des espaces simples. */
    private static String norme(JsonElement e) {
        return e.getAsString().replace('\u00a0', ' ').trim();
    }

    /** La ligne « Abonnement » comme la page doit la montrer : sa valeur, puis ses lignes fines (« demain », impayé, carte coupée). */
    private static void voirPlan(Minecraft mc, String nom, java.util.function.Predicate<String> valeur, String demain,
            String impaye, String coupee, @Nullable String image) {
        voirOmbre(mc, nom, ETAT_PLAN, x -> valeur.test(norme(x.get("p"))) && demain.equals(norme(x.get("n")))
                && impaye.equals(norme(x.get("d"))) && coupee.equals(norme(x.get("c"))), image);
    }

    private static void voirPlan(Minecraft mc, String nom, String valeur, String demain, String impaye, String coupee,
            @Nullable String image) {
        voirPlan(mc, nom, valeur::equals, demain, impaye, coupee, image);
    }

    private static void comparerAbonnement(String nom, java.util.function.Supplier<Map<String, String>> attendu) {
        pas(nom, () -> {
            List<String> ecarts = TelephoneBilan.ecarts(aboApres, attendu.get());
            if (ecarts.isEmpty()) {
                journal(nom + " : relevé conforme");
            } else {
                echec(nom, String.join(" ; ", ecarts));
            }
        }, () -> true, 3, null);
    }

    /** Un relevé du serveur demandé à l'instant du pas, comparé à ce qu'on attend. */
    private static void releveAbonnement(String nom, String nomB, Map<String, String> attendu) {
        releveDuo(nom, "e2etel duo abonnement " + nomB, attendu);
    }

    /**
     * Un minuit joué sur le serveur du banc : le relevé d'avant gardé dans {@code aboAvant}, l'horloge trois secondes avant
     * la frontière du jour de paie (F4 du lot T6), puis le relevé d'après dans {@code aboApres} dès que le jour du
     * prélèvement a changé (la clôture a émis, présenté et noté le jour).
     */
    private static void minuit(String nom, String nomB) {
        pas(nom + "-avant", () -> {
            aboAvant = rconLu("e2etel duo abonnement " + nomB);
            aboJourAvant = Long.parseLong(aboAvant.getOrDefault("jour", "-1"));
            journal(nom + " : avant " + aboAvant);
        }, () -> true, 5, null);
        pas(nom, () -> {
            aboSondeNs = 0;
            journal(nom + " : horloge " + E2eReseau.rcon("e2etresor horloge frontiere 3"));
        }, () -> {
            if (aboSondeNs != 0 && secondes(aboSondeNs) < 0.5) {
                return false;
            }
            aboSondeNs = System.nanoTime();
            Map<String, String> r = rconLu("e2etel duo abonnement " + nomB);
            if (Long.parseLong(r.getOrDefault("jour", "-1")) <= aboJourAvant) {
                return false;
            }
            aboApres = r;
            journal(nom + " : après " + r);
            return attendu(1.0);
        }, 40, null);
    }

    /** L'appli « Antenne » ouverte depuis l'accueil (l'icône n'est cliquable qu'une fois le téléphone prêt). */
    private static void antenneOuvrir(Minecraft mc, String nom) {
        pas(nom, () -> stable(mc, "app-antenna") && vueReseau().founderAppAvailable(), () -> cliquer(mc, "app-antenna"),
                () -> appliPrete(mc), 15, null);
    }

    /** L'appli fermée par sa flèche : le téléphone retrouve son accueil. */
    private static void antenneFermer(Minecraft mc, String nom) {
        clic(mc, nom, "op-close", () -> mc.screen instanceof PhoneWebScreen w && w.antennaSession() < 0
                && stable(mc, "app-antenna") && attendu(1.0), 15, null);
    }

    /** a donne des pièces à b par la console (et lit ce que b porte ensuite). */
    private static void donnerA(String nom, String nomB, int cuivres, int attendues) {
        pas(nom, () -> {
            String r = E2eReseau.rcon("e2etel duo abonnement " + nomB + " donner " + cuivres);
            journal(nom + " : " + r);
            if (!r.contains("pieces=" + attendues)) {
                echec(nom, r);
            }
        }, () -> true, 5, null);
    }

    private static void composerAbonnement(Minecraft mc, String moi, String nomB) {
        if (DUO_A) {
            // b porte sa carte nominative dans son téléphone ; la SIM sans nom reste dans son inventaire jusqu'à l'étape 7.
            pas("abo-a-sim", () -> {
                String r = E2eReseau.rcon("e2etel duo abonnement " + nomB + " sim");
                journal("SIM sans nom : " + r);
                if (!r.contains("mise=true")) {
                    echec("abo-a-sim", r);
                }
            }, () -> true, 5, null);
        }
        acteurSansAttente("zero");
        temoin("zero");
        if (DUO_A) {
            composerAbonnementA(mc, nomB);
        } else {
            composerAbonnementB(mc, nomB);
        }
    }

    /**
     * La preuve de l'abonnement à deux vrais clients, par de vrais clics : a (Robin, fondateur de Mairie, carte nommée à lui)
     * fixe le tarif de demain à 7 dans l'appli « Antenne » ; b (Maelle, carte nommée de Mairie, une SIM sans nom dans son
     * inventaire) lit les Réglages. Minuit : le tarif entre en vigueur (aucune facture, le jour clos était à 0), b paie 7 (avis
     * « prélevée », caisse de a + 7), puis la taxe passe à 20 % pour demain et b est vidé : refus (avis chez b et chez a, impayé
     * dans les Réglages de b et sur sa carte chez a). Carte suspendue : plus de facture, « Carte suspendue » chez b. Réactivée et
     * 20 cuivres de plus : deux factures payées, l'ancienne à 0 % de taxe et la nouvelle à 20 %. b glisse la SIM sans nom
     * (« Prépayée ») : au minuit suivant, aucune facture pour elle, et la carte nominative restée dans l'inventaire de b est
     * facturée. À chaque minuit, le relevé du serveur dit : jamais de facture pour a ni pour la SIM sans nom.
     */
    private static void composerAbonnementA(Minecraft mc, String nomB) {
        Map<String, String> jamais = attendus("fondateur", "0", "sansNom", "0");

        // 1. a ouvre l'Antenne : la SIM sans nom « Prépayée », sa carte « Gratuite » ; tarif de demain à 7 ; ses Réglages.
        ouvrirEtDeverrouiller(mc, "abo-a", "app-antenna", "q01-a-accueil");
        antenneOuvrir(mc, "abo-a-antenne");
        ongletAppli(mc, "abo-a-onglet-cartes", "cards", OperatorPanelLayout.Tab.CARDS, null);
        voirOmbre(mc, "abo-a-regimes", ETAT_CARTES, x -> {
            String l = norme(x.get("l"));
            return l.contains("SIM sans nom|Prépayée|") && l.contains("Robin|Gratuite|") && l.contains("Maelle||");
        }, "q02-a-regimes-des-cartes");
        ongletAppli(mc, "abo-a-onglet-tarif", "tariff", OperatorPanelLayout.Tab.TARIFF, null);
        saisirTarif(mc, "abo-a-tarif", false, 7L, "q03-a-tarif-de-demain");
        voirOmbre(mc, "abo-a-demain", "{n:" + texteDe("ant-tariff-next") + ",t:" + texteDe("ant-tax") + "}",
                x -> "7 cuivres".equals(norme(x.get("n"))) && "0 %".equals(norme(x.get("t"))), null);
        antenneFermer(mc, "abo-a-fermer");
        clic(mc, "abo-a-reglages", "app-settings", () -> stable(mc, "row-sim") && attendu(0.8), 10, null);
        voirPlan(mc, "abo-a-gratuite", "Gratuite (fondateur)", "", "", "", "q04-a-reglages-gratuite");
        clic(mc, "abo-a-accueil-2", "home-bar", () -> stable(mc, "app-antenna") && attendu(0.8), 10, null);
        acteur("tarif");

        // 2. Premier minuit : le tarif entre en vigueur, le jour clos était à 0 : aucune facture.
        minuit("abo-a-m1", nomB);
        comparerAbonnement("abo-a-m1-releve", () -> attendus("factures", "0", "deB", "[]", "tarif", "7", "taxe", "0",
                "fondateur", "0", "sansNom", "0", "caisse", "0", "tresor", "0", "pieces", "0"));
        acteur("minuit1");

        // 3. b reçoit 20 cuivres ; minuit : facture payée, caisse de a + 7.
        donnerA("abo-a-donner-1", nomB, 20, 20);
        minuit("abo-a-m2", nomB);
        comparerAbonnement("abo-a-m2-releve", () -> attendus("factures", "1", "payees", "1", "dues", "0", "dueTotal", "0",
                "taxes", "[0]", "fondateur", "0", "sansNom", "0", "caisse", "7", "tresor", "0", "pieces", "13"));
        acteur("paye");

        // 4. Taxe de 20 % dès demain ; b vidé ; minuit : refus, avis chez a, impayé sur la carte de b dans l'Antenne.
        pas("abo-a-taxe", () -> {
            CHAT_RECU.clear();
            journal("taxe : " + E2eReseau.rcon("operator tax 20"));
        }, () -> true, 5, null);
        releveAbonnement("abo-a-taxe-releve", nomB, attendus("taxe", "0", "taxeDemain", "20"));
        pas("abo-a-vider", () -> {
            String r = E2eReseau.rcon("e2etel duo abonnement " + nomB + " vider");
            journal("b vidé : " + r);
            if (!r.contains("retire=true") || !r.contains("pieces=0")) {
                echec("abo-a-vider", r);
            }
        }, () -> true, 5, null);
        minuit("abo-a-m3", nomB);
        comparerAbonnement("abo-a-m3-releve", () -> attendus("factures", "2", "payees", "1", "dues", "1", "dueTotal", "7",
                "taxes", "[0]", "taxe", "20", "taxeDemain", "-1", "fondateur", "0", "sansNom", "0", "caisse", "7",
                "tresor", "0", "pieces", "0"));
        pas("abo-a-avis", () -> journal("avis reçus par a : " + CHAT_RECU),
                () -> CHAT_RECU.contains(AVIS_IMPAYE) && attendu(1.0), 15, null);
        antenneOuvrir(mc, "abo-a-antenne-2");
        ongletAppli(mc, "abo-a-onglet-cartes-2", "cards", OperatorPanelLayout.Tab.CARDS, null);
        voirOmbre(mc, "abo-a-impaye", ETAT_CARTES, x -> norme(x.get("l")).contains("Maelle||Impayé 7 cuivres")
                && "Impayés : 7 cuivres".equals(norme(x.get("t"))), "q05-a-impaye-sur-la-carte");
        antenneFermer(mc, "abo-a-fermer-2");
        acteur("refus");

        // 5. a suspend la carte de b (vrai clic) ; minuit : aucune facture nouvelle.
        antenneOuvrir(mc, "abo-a-antenne-3");
        ongletAppli(mc, "abo-a-onglet-cartes-3", "cards", OperatorPanelLayout.Tab.CARDS, null);
        pas("abo-a-carte-de-b", () -> {
            var v = vueAppli(mc);
            if (v != null) {
                v.cards().stream().filter(c -> nomB.equals(c.holderName())).findFirst()
                        .ifPresent(c -> idCible = c.simId().toString());
            }
        }, () -> !idCible.isEmpty(), 10, null);
        boutonAppli(mc, "abo-a-suspendre", () -> "op-card-" + idCible, OperatorActionPacket.Action.SUSPEND, () -> idCible,
                () -> {
                    lireAppli(mc);
                    return "SUSPENDED".equals(appliCarte) && attendu(0.8);
                }, "q06-a-carte-suspendue");
        antenneFermer(mc, "abo-a-fermer-3");
        minuit("abo-a-m4", nomB);
        comparerAbonnement("abo-a-m4-releve", () -> attendus("factures", "2", "payees", "1", "dues", "1", "dueTotal", "7",
                "cartes", "[SUSPENDED]", "fondateur", "0", "sansNom", "0", "caisse", "7", "tresor", "0", "pieces", "0"));
        acteur("suspendue");

        // 6. a réactive ; b reçoit 20 cuivres ; minuit : l'ancienne facture (0 %) et la nouvelle (20 %) sont payées.
        antenneOuvrir(mc, "abo-a-antenne-4");
        ongletAppli(mc, "abo-a-onglet-cartes-4", "cards", OperatorPanelLayout.Tab.CARDS, null);
        boutonAppli(mc, "abo-a-reactiver", () -> "op-card-" + idCible, OperatorActionPacket.Action.REACTIVATE, () -> idCible,
                () -> {
                    lireAppli(mc);
                    return "ACTIVE".equals(appliCarte) && attendu(0.8);
                }, "q07-a-carte-reactivee");
        antenneFermer(mc, "abo-a-fermer-4");
        donnerA("abo-a-donner-2", nomB, 20, 20);
        minuit("abo-a-m5", nomB);
        comparerAbonnement("abo-a-m5-releve", () -> {
            // L'attendu se calcule sur le relevé d'avant ce minuit (leçon du 2026-11-18).
            Map<String, String> m = new LinkedHashMap<>(TelephoneBilan.abonnementPaye(aboAvant));
            m.put("factures", "3");
            m.put("cartes", "[ACTIVE]");
            m.putAll(jamais);
            return m;
        });
        acteur("reactivee");

        // 7. b glisse la SIM sans nom ; minuit : aucune facture pour elle, la carte nominative de b est facturée.
        temoin("glisse");
        pasDEchange("glisse");
        minuit("abo-a-m6", nomB);
        comparerAbonnement("abo-a-m6-releve", () -> attendus("factures", "4", "payees", "3", "dues", "1", "dueTotal", "7",
                "taxes", "[0;0;20]", "cartes", "[ACTIVE]", "portees", "1", "fondateur", "0", "sansNom", "0", "caisse",
                "20", "tresor", "1", "pieces", "6"));
        acteur("sansnom");
        pas("abo-a-horloge-fin", () -> journal("horloge : " + E2eReseau.rcon("e2etresor horloge 0")), () -> attendu(1.0),
                5, null);
    }

    private static void composerAbonnementB(Minecraft mc, String nomB) {
        // Les Réglages restent ouverts : la ligne « Abonnement » se met à jour à chaque changement du serveur.
        ouvrirEtDeverrouiller(mc, "abo-b", "app-settings", null);
        clic(mc, "abo-b-reglages", "app-settings", () -> stable(mc, "row-sim") && attendu(0.8), 10, null);

        // 1. Le tarif de demain est celui de a.
        temoin("tarif");
        voirPlan(mc, "abo-b-demain", v -> v.startsWith("0 cuivre"), "Demain : 7 cuivres", "", "",
                "q10-b-tarif-de-demain");
        pasDEchange("tarif");

        // 2. Premier minuit : « 7 cuivres par jour », aucune facture.
        temoin("minuit1");
        voirPlan(mc, "abo-b-7-par-jour", PLAN_7, "", "", "", "q11-b-7-cuivres-par-jour");
        releveAbonnement("abo-b-m1-releve", nomB, attendus("factures", "0", "tarif", "7", "payees", "0", "pieces", "0"));
        pas("abo-b-chat-0", () -> CHAT_RECU.clear(), () -> true, 2, null);
        pasDEchange("minuit1");

        // 3. 20 cuivres reçus, minuit : facture prélevée.
        temoin("paye");
        pas("abo-b-avis-prelevee", () -> journal("avis reçus par b : " + CHAT_RECU),
                () -> CHAT_RECU.contains(AVIS_PRELEVEE) && attendu(1.0), 15, null);
        releveAbonnement("abo-b-m2-releve", nomB, attendus("factures", "1", "payees", "1", "dues", "0", "pieces", "13",
                "caisse", "7", "tresor", "0"));
        voirPlan(mc, "abo-b-prelevee", PLAN_7, "", "", "", "q12-b-apres-prelevement");
        pas("abo-b-chat-1", () -> CHAT_RECU.clear(), () -> true, 2, null);
        pasDEchange("paye");

        // 4. Vidé, minuit : refus, avis, impayé dans les Réglages.
        temoin("refus");
        pas("abo-b-avis-refus", () -> journal("avis reçus par b : " + CHAT_RECU),
                () -> CHAT_RECU.contains(AVIS_REFUSE) && attendu(1.0), 15, null);
        voirPlan(mc, "abo-b-impaye", PLAN_7, "", PLAN_IMPAYE, "", "q13-b-impaye");
        pasDEchange("refus");

        // 5. Carte suspendue : « Carte suspendue », la dette reste due.
        temoin("suspendue");
        voirPlan(mc, "abo-b-suspendue", PLAN_7, "", PLAN_IMPAYE, "Carte suspendue : seules les urgences passent",
                "q14-b-carte-suspendue");
        releveAbonnement("abo-b-m4-releve", nomB, attendus("factures", "2", "dues", "1", "dueTotal", "7", "cartes",
                "[SUSPENDED]"));
        pasDEchange("suspendue");

        // 6. Réactivée, 20 cuivres de plus : les deux factures sont payées.
        temoin("reactivee");
        voirPlan(mc, "abo-b-reactivee", PLAN_7, "", "", "", "q15-b-dette-payee");
        releveAbonnement("abo-b-m5-releve", nomB, attendus("factures", "3", "payees", "3", "dues", "0", "taxes",
                "[0;0;20]", "pieces", "6", "caisse", "20", "tresor", "1", "cartes", "[ACTIVE]"));
        pasDEchange("reactivee");

        // 7. b glisse la SIM sans nom (feuille « Carte SIM », vrai clic) : « Prépayée » aux Réglages.
        clic(mc, "abo-b-feuille-sim", "row-sim", () -> carteDe(MAIRIE) != null, 10, null);
        pas("abo-b-glisser", () -> carteDe(MAIRIE) != null && stable(mc, carteDe(MAIRIE)), () -> {
            aboNumeroAvant = vueReseau().number();
            cliquer(mc, carteDe(MAIRIE));
        }, () -> {
            PhoneNetView n = vueReseau();
            return n.sim() == PhoneSims.Validity.ACTIVE && !n.number().equals(aboNumeroAvant) && attendu(0.6);
        }, 10, "q16-b-sim-sans-nom-glissee");
        clic(mc, "abo-b-fermer-feuille", "sim-close", () -> cible(mc, "row-airplane") && attendu(0.5), 10, null);
        acteur("glisse");

        // 8. Le minuit suivant : « Prépayée », aucune facture pour la SIM sans nom ; la carte nominative est facturée.
        temoin("sansnom");
        voirPlan(mc, "abo-b-prepayee", "Prépayée", "", "", "", "q17-b-prepayee");
        releveAbonnement("abo-b-m6-releve", nomB, attendus("factures", "4", "payees", "3", "dues", "1", "dueTotal", "7",
                "portees", "1", "sansNom", "0", "fondateur", "0", "pieces", "6"));
        pasDEchange("sansnom");
    }

    /** L'antenne du banc à deux clients : sur la dalle, à deux blocs au nord des joueurs. */
    private static BlockPos antenneDuo() {
        return origine.offset(2, 0, -3);
    }

    private static boolean journalVrai(String texte) {
        journal(texte);
        return true;
    }

    // --- La mairie à deux vrais clients (lot maire M1, tâche 7) -------------------------------------------------------

    private static final String MAIRIE_TITRE = "Fête du port";
    private static final String MAIRIE_TEXTE = "Rendez-vous samedi au quai.";
    private static final String MAIRIE_MOTIF = "financer le port";
    private static BlockPos mairieO;

    private static boolean chatContient(String... morceaux) {
        return TEXTES_RECUS.stream().anyMatch(t -> {
            for (String m : morceaux) {
                if (!t.contains(m)) {
                    return false;
                }
            }
            return true;
        });
    }

    /** Le point commun de l'aire, calculé de la même façon par les deux clients : loin de l'apparition (protection). */
    private static BlockPos mairieAire() {
        return new BlockPos(300, 150, -300);
    }

    private static long valeurMairie(Minecraft mc) {
        long n = 0;
        for (ItemStack s : mc.player.getInventory().items) {
            n += dev.oneforallsurvival.economy.CoinMath.valueOf(s) + dev.oneforallsurvival.economy.Purse.total(s);
        }
        return n;
    }

    private static int painsMairie(Minecraft mc) {
        return mc.player.getInventory().countItem(net.minecraft.world.item.Items.BREAD);
    }

    private static void mainVide(Minecraft mc) {
        for (int i = 8; i >= 0; i--) {
            if (mc.player.getInventory().getItem(i).isEmpty()) {
                mc.player.getInventory().selected = i;
                return;
            }
        }
    }

    private static void clicBloc(Minecraft mc, BlockPos pos, net.minecraft.core.Direction face) {
        var point = net.minecraft.world.phys.Vec3.atCenterOf(pos)
                .add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(point, face, pos, false));
    }

    private static void clicCase(Minecraft mc, int caseMenu, int bouton) {
        mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, caseMenu, bouton,
                net.minecraft.world.inventory.ClickType.PICKUP, mc.player);
    }

    private static int casePain(Minecraft mc) {
        for (var s : mc.player.containerMenu.slots) {
            if (s.container == mc.player.getInventory() && s.getContainerSlot() < 36
                    && s.getItem().is(net.minecraft.world.item.Items.BREAD)) {
                return s.index;
            }
        }
        return -1;
    }

    private static void clicGui(Minecraft mc, int x, int y) {
        var s = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) mc.screen;
        mc.screen.mouseClicked(s.getGuiLeft() + x, s.getGuiTop() + y, 0);
    }

    private static boolean gestionOuverte(Minecraft mc) {
        return mc.screen instanceof dev.oneforallsurvival.economy.client.StallOwnerScreen;
    }

    private static dev.oneforallsurvival.economy.stall.StallOwnerMenu gestionEtal(Minecraft mc) {
        return ((dev.oneforallsurvival.economy.client.StallOwnerScreen) mc.screen).getMenu();
    }

    private static void taperEcran(Minecraft mc, String texte) {
        for (char c : texte.toCharArray()) {
            mc.screen.charTyped(c, 0);
        }
    }

    /** a achète un lot (4 pains, 100 cuivres) à l'étal de b par un vrai clic droit puis « Acheter ». */
    private static void acheterMairie(Minecraft mc, String nom, BlockPos etal, long taxeAttendue, String image) {
        long[] avant = new long[4];
        pas(nom + "-vitrine", () -> {
            mc.setScreen(null);
            mainVide(mc);
            avant[0] = valeurMairie(mc);
            avant[1] = painsMairie(mc);
            avant[2] = Long.parseLong(rconLu("e2emairie etat").get("tresor"));
            avant[3] = Long.parseLong(rconLu("e2ecommerce comptes").get("sales_tax"));
            clicBloc(mc, etal, net.minecraft.core.Direction.SOUTH);
        }, () -> mc.screen instanceof dev.oneforallsurvival.economy.client.StallShopScreen s
                && s.getMenu().saleAvailable(0) >= 1 && attendu(1.0), 10, image);
        pas(nom + "-achat", () -> clicGui(mc, 8 + 154 - 42 - 2 + 21,
                        dev.oneforallsurvival.economy.stall.StallShopMenu.LIST_Y
                                + (dev.oneforallsurvival.economy.stall.StallShopMenu.ROW_H - 14) / 2 + 7),
                () -> painsMairie(mc) == avant[1] + 4 && valeurMairie(mc) == avant[0] - 100 && attendu(1.0), 10, null);
        pas(nom + "-compte", () -> {
            long tresor = Long.parseLong(rconLu("e2emairie etat").get("tresor"));
            long taxe = Long.parseLong(rconLu("e2ecommerce comptes").get("sales_tax")) - avant[3];
            journal(nom + " : pains " + avant[1] + " -> " + painsMairie(mc) + ", pièces " + avant[0] + " -> "
                    + valeurMairie(mc) + ", taxe encaissée " + taxe + ", trésor " + avant[2] + " -> " + tresor);
            if (taxe != taxeAttendue || tresor != avant[2] + taxeAttendue) {
                echec(nom + "-compte", "taxe " + taxe + ", trésor " + avant[2] + " -> " + tresor);
            }
            mc.player.closeContainer();
        }, () -> mc.screen == null && attendu(0.5), 5, null);
    }

    /**
     * Mode {@code duo-mairie}, serveur dédié sans le pack : a (Robin, simple citoyen, l'acheteur) et b (Maëlle, la maire
     * et la vendeuse), sans droits. b pose et garnit son étal par de vrais clics, fixe la taxe et publie une annonce en
     * tapant les commandes ; a les lit au chat, achète avant puis après minuit, lit le tableau, son clic droit et le
     * registre. Chaque attente de l'autre passe par un drapeau ({@code e2etel duo}).
     */
    private static void composerDuoMairie(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        BlockPos o = mairieAire();
        BlockPos etal = o.offset(4, 0, 0);
        BlockPos tableau = o.offset(10, 0, 0);
        pas("dm-pret", () -> {
            journal("duo-mairie : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE + ", langue "
                    + mc.getLanguageManager().getSelected());
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("dm-attente-b", "b_pret", 300);
            pas("dm-transfert", () -> noteServeur = String.join(" | ",
                    E2eReseau.rcon("deop " + nomA), E2eReseau.rcon("deop " + nomB),
                    E2eReseau.rcon("gamemode spectator " + nomA), E2eReseau.rcon("gamemode spectator " + nomB),
                    E2eReseau.rcon("tp " + nomA + " " + xyz(o.offset(0, 1, 5))),
                    E2eReseau.rcon("tp " + nomB + " " + xyz(o.offset(4, 1, 3)))),
                    () -> mc.level.getChunkSource().hasChunk(o.getX() >> 4, o.getZ() >> 4) && attendu(4.0), 20, null);
            pas("dm-scene", () -> {
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("difficulty peaceful"), E2eReseau.rcon("gamerule doMobSpawning false"),
                        E2eReseau.rcon("time set noon"), E2eReseau.rcon("gamerule doDaylightCycle false"),
                        E2eReseau.rcon("weather clear"),
                        E2eReseau.rcon("fill " + xyz(o.offset(-6, -1, -4)) + " " + xyz(o.offset(14, -1, 8))
                                + " minecraft:smooth_stone"),
                        E2eReseau.rcon("fill " + xyz(o.offset(-6, 0, -4)) + " " + xyz(o.offset(14, 3, 8)) + " minecraft:air"),
                        E2eReseau.rcon("gamemode survival " + nomA), E2eReseau.rcon("gamemode survival " + nomB),
                        E2eReseau.rcon("tp " + nomA + " " + (o.getX() + 1.5) + " 150 " + (o.getZ() + 2.5) + " -90 5"),
                        E2eReseau.rcon("tp " + nomB + " " + (etal.getX() + 0.5) + " 150 " + (etal.getZ() + 2.5) + " 180 40"),
                        E2eReseau.rcon("role set " + nomA + " citoyen"), E2eReseau.rcon("role set " + nomB + " citoyen"),
                        E2eReseau.rcon("clear " + nomA), E2eReseau.rcon("clear " + nomB),
                        E2eReseau.rcon("eco salary set mayor 0"),
                        E2eReseau.rcon("give " + nomB + " oneforallsurvival:market_stall"),
                        E2eReseau.rcon("give " + nomB + " minecraft:bread 24"),
                        E2eReseau.rcon("eco give " + nomA + " 200 argent de l'essai"),
                        E2eReseau.rcon("e2emairie tableau " + xyz(tableau)));
                journal("scène : " + noteServeur);
            }, () -> valeurMairie(mc) == 200 && mc.level.getBlockState(tableau)
                    .is(dev.oneforallsurvival.economy.EconomyRegistry.TOWN_BOARD.get()) && attendu(2.0), 20, null);
            pas("dm-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
            pas("dm-nommer", () -> {
                journal("nomination : " + E2eReseau.rcon("role mayor set " + nomB));
                poser("a_nomme");
            }, () -> chatContient(nomB, "maire") && attendu(1.5), 10, "m01-annonce-nomination");
        } else {
            attendreDrapeau("dm-attente-scene", "a_scene", 300);
            attendreDrapeau("dm-attente-nomme", "a_nomme", 120);
            pas("dm-nommee", () -> {}, () -> chatContient(moi, "maire") && attendu(1.5), 10, "m01-annonce-nomination");

            // La vendeuse : son étal posé et garni par de vrais clics.
            pas("dm-poser-etal", () -> {
                if (!tenirDuo(mc, new ResourceLocation("oneforallsurvival", "market_stall"))) {
                    echec("dm-poser-etal", "pas d'étal dans la barre");
                }
            }, () -> attendu(1.0), 5, null);
            pas("dm-pose", () -> clicBloc(mc, etal.below(), net.minecraft.core.Direction.UP),
                    () -> mc.level.getBlockState(etal).is(dev.oneforallsurvival.economy.EconomyRegistry.MARKET_STALL.get())
                            && attendu(1.0), 10, null);
            pas("dm-gestion", () -> {
                mainVide(mc);
                clicBloc(mc, etal, net.minecraft.core.Direction.SOUTH);
            }, () -> gestionOuverte(mc) && attendu(0.8), 10, null);
            pas("dm-moitie", () -> clicCase(mc, casePain(mc), 1),
                    () -> gestionEtal(mc).getCarried().getCount() == 12 && attendu(0.5), 5, null);
            pas("dm-au-stock", () -> clicCase(mc, dev.oneforallsurvival.economy.stall.StallOwnerMenu.STOCK_START, 0),
                    () -> gestionEtal(mc).getCarried().isEmpty() && attendu(0.8), 5, null);
            pas("dm-onglet-offres", () -> clicGui(mc, 8 + (160 - 3 * 2) / 4 + 2 + (160 - 3 * 2) / 8, 18 + 7),
                    () -> gestionEtal(mc).view() == dev.oneforallsurvival.economy.stall.StallOwnerMenu.VIEW_OFFERS
                            && attendu(0.5), 5, null);
            int[] caseModele = new int[1];
            pas("dm-modele", () -> {
                clicGui(mc, dev.oneforallsurvival.economy.stall.StallOwnerMenu.STOCK_X - 1 + 9, 50 + 9);
                caseModele[0] = casePain(mc);
                clicCase(mc, caseModele[0], 0);
            }, () -> !gestionEtal(mc).getCarried().isEmpty() && attendu(0.8), 5, null);
            pas("dm-offre", () -> {
                int y = 70 + 2 + 3;
                clicGui(mc, 8 + 3 + 6, y);
                mc.screen.keyPressed(GLFW.GLFW_KEY_END, 0, 0);
                mc.screen.keyPressed(GLFW.GLFW_KEY_BACKSPACE, 0, 0);
                mc.screen.keyPressed(GLFW.GLFW_KEY_BACKSPACE, 0, 0);
                taperEcran(mc, "4");
                clicGui(mc, 8 + 24 + 2 + 3 + 10, y);
                taperEcran(mc, "100");
                clicGui(mc, 8 + (160 - 40 - 40 - 4) + 2 + 20, 84 + 6);
            }, () -> {
                var be = mc.level.getBlockEntity(etal) instanceof dev.oneforallsurvival.economy.stall.MarketStallBlockEntity m
                        ? m : null;
                var offre = be == null ? null : be.offers().get(0);
                return offre != null && offre.lot() == 4 && offre.price() == 100 && attendu(1.0);
            }, 10, "m02-b-offre");
            pas("dm-fermer-etal", () -> clicCase(mc, caseModele[0], 0), () -> attendu(0.8), 5, null);
            pas("dm-etal-pret", () -> {
                mc.player.closeContainer();
                Map<String, String> lu = rconLu("e2ecommerce etal lire " + xyz(etal));
                journal("étal de " + moi + " relu au serveur : " + lu);
                if (!lu.getOrDefault("offres", "").contains("0:breadx4@100")) {
                    echec("dm-etal-pret", String.valueOf(lu));
                }
                E2eReseau.rcon("tp " + moi + " " + (etal.getX() + 2.5) + " 150 " + (etal.getZ() + 1.5) + " 90 5");
                poser("b_etal");
            }, () -> mc.screen == null && attendu(1.5), 10, null);
            pas("dm-taxe", () -> mc.player.connection.sendCommand("townhall tax sales 5 " + MAIRIE_MOTIF),
                    () -> CHAT_RECU.contains("command.oneforallsurvival.townhall.sales_tax.set")
                            && chatContient("5 %", MAIRIE_MOTIF) && attendu(1.5), 10, "m03-b-taxe-fixee");
            pas("dm-taxe-fixee", () -> poser("b_taxe"), () -> true, 5, null);
        }
        if (DUO_A) {
            attendreDrapeau("dm-attente-etal", "b_etal", 180);
            attendreDrapeau("dm-attente-taxe", "b_taxe", 120);
            pas("dm-lire-taxe", () -> E2eReseau.rcon("tp " + moi + " " + (etal.getX() + 0.5) + " 150 "
                            + (etal.getZ() + 2.5) + " 180 30"),
                    () -> chatContient("5 %", MAIRIE_MOTIF) && attendu(2.0), 10, "m04-a-annonce-taxe");
            acheterMairie(mc, "dm-achat-avant", etal, 0L, "m05-a-vitrine");
            pas("dm-minuit", () -> journal("minuit : " + E2eReseau.rcon("e2etresor horloge frontiere 3")),
                    () -> attendu(4.0) && "5".equals(rconLu("e2emairie etat").get("taxe")), 20, null);
            acheterMairie(mc, "dm-achat-apres", etal, 5L, "m06-a-vitrine-lendemain");
            pas("dm-achats-finis", () -> poser("a_achats"), () -> true, 5, null);
            attendreDrapeau("dm-attente-annonce", "b_annonce", 180);
            pas("dm-lire-annonce", () -> {}, () -> chatContient(MAIRIE_TITRE, MAIRIE_TEXTE) && attendu(1.5), 10,
                    "m09-a-annonce-fete");
            pas("dm-au-tableau", () -> {
                mainVide(mc);
                E2eReseau.rcon("tp " + moi + " " + (tableau.getX() + 0.5) + " 150 " + (tableau.getZ() + 3.5) + " 180 -8");
            }, () -> {
                var s = dev.oneforallsurvival.economy.client.TownFinancesCache.get();
                long ms = net.minecraft.Util.getMillis();
                long dans = Math.floorMod(ms, dev.oneforallsurvival.economy.client.TownBoardRenderer.FACE_MILLIS);
                return attendu(3.0) && s != null && MAIRIE_TITRE.equals(s.announcementTitle())
                        && dev.oneforallsurvival.economy.client.TownBoardRenderer.announcementFace(ms)
                        && dans > 2_000L && dans < 8_000L;
            }, 40, "m10-a-tableau");
            pas("dm-clic-tableau", () -> {
                TEXTES_RECUS.clear();
                mc.gui.getChat().clearMessages(false);
                clicBloc(mc, tableau, net.minecraft.core.Direction.SOUTH);
            }, () -> chatContient(MAIRIE_TITRE, MAIRIE_TEXTE) && attendu(1.5), 10, "m11-a-clic-tableau");
            pas("dm-registre", () -> {
                TEXTES_RECUS.clear();
                mc.gui.getChat().clearMessages(false);
                mc.player.connection.sendCommand("townhall log");
            }, () -> chatContient("n° 1 ") && chatContient(MAIRIE_MOTIF) && attendu(1.5), 10, "m12-a-registre");
            pas("dm-registre-refus", () -> {
                TEXTES_RECUS.clear();
                mc.gui.getChat().clearMessages(false);
                mc.player.connection.sendCommand("townhall tax sales 1");
            }, () -> chatContient(net.minecraft.network.chat.Component.translatable(
                    "command.oneforallsurvival.townhall.sales_tax.denied").getString()) && attendu(1.0), 10,
                    "m13-a-refus-taxe");
        } else {
            attendreDrapeau("dm-attente-achats", "a_achats", 240);
            pas("dm-caisse", () -> {
                Map<String, String> lu = rconLu("e2ecommerce etal lire " + xyz(etal));
                journal("étal après les deux achats : " + lu);
                if (!"195".equals(lu.get("caisse"))) {
                    echec("dm-caisse", "caisse " + lu.get("caisse") + " (100 + 95 attendus)");
                }
                E2eReseau.rcon("tp " + moi + " " + (etal.getX() + 0.5) + " 150 " + (etal.getZ() + 2.5) + " 180 30");
            }, () -> attendu(2.0), 10, null);
            pas("dm-sa-caisse", () -> {
                mainVide(mc);
                clicBloc(mc, etal, net.minecraft.core.Direction.SOUTH);
            }, () -> gestionOuverte(mc) && attendu(1.0), 10, "m07-b-gestion-apres");
            pas("dm-annonce", () -> {
                mc.player.closeContainer();
                mc.player.connection.sendCommand("townhall announce " + MAIRIE_TITRE + " | " + MAIRIE_TEXTE);
            }, () -> CHAT_RECU.contains("command.oneforallsurvival.townhall.announce.done")
                    && chatContient(MAIRIE_TITRE, MAIRIE_TEXTE) && attendu(1.5), 10, "m08-b-annonce");
            pas("dm-annonce-publiee", () -> poser("b_annonce"), () -> true, 5, null);
        }
        pas("dm-fin", () -> poser(ROLE + "_fin"), () -> true, 5, null);
        attendreDrapeau("dm-attente-fin-autre", autreRole() + "_fin", 120);
    }

    // --- L'appli Mairie à deux vrais clients (lot Maire M4) ------------------------------------------------------------

    private static final String APPLI_MOTIF = "entretenir le quai";

    /** Les gestes et les lignes que la page de l'appli montre. */
    private static final String APPLI_ETAT = "{tete:" + "((document.getElementById('tw-head')||{}).textContent||''),"
            + "liste:((document.getElementById('tw-list')||{}).textContent||''),"
            + "onglets:document.querySelectorAll('#tw-tabs [id^=tw-tab-]').length,"
            + "gestes:document.querySelectorAll('#mi-town [id^=tw-act-]').length}";

    private static void voirMairie(Minecraft mc, String nom, int onglets, int gestes, String dansLaPage,
            @Nullable String image) {
        voirOmbre(mc, nom, APPLI_ETAT, x -> x.get("onglets").getAsInt() == onglets && (gestes < 0 ? x.get("gestes").getAsInt() > 0 : x.get("gestes").getAsInt() == gestes)
                && (x.get("tete").getAsString() + " " + x.get("liste").getAsString()).contains(dansLaPage), image);
    }

    /** Une condition relue au serveur par la console, attendue au plus dix secondes. */
    private static void auServeur(String nom, BooleanSupplier vrai) {
        pas(nom, () -> {}, () -> attendu(0.5) && vrai.getAsBoolean(), 10, null);
    }

    /**
     * Mode {@code duo-appli-mairie}, serveur dédié sans le pack : a (Robin, simple citoyen) et b (Maëlle, la maire),
     * sans droits d'équipe, chacun avec un téléphone sur le réseau de la scène. b, nommée, trouve l'appli sur son
     * accueil, change la taxe sur les ventes et publie une annonce par la page ; a obtient l'appli gratuite à l'App
     * Store, lit les quatre onglets sans un seul geste, puis l'équipe retire le grade et l'appli de b se ferme.
     */
    private static void composerDuoAppliMairie(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        socleDuo(mc, moi);
        attendreDrapeau("duo-attente-configure", autreRole() + "_configure", 240);
        releveDuo("duo-protocole", "e2etel protocole", PROTOCOLE_DU_BANC);
        if (DUO_A) {
            appliCitoyen(mc, nomA, nomB);
        } else {
            appliMaire(mc, nomB);
        }
        bilanDuPont();
        pas("duo-fin", () -> poser(ROLE + "_fin"), () -> true, 5, null);
        attendreDrapeau("duo-attente-fin-autre", autreRole() + "_fin", 180);
    }

    private static void appliCitoyen(Minecraft mc, String moi, String nomB) {
        releveDuo("am-a-publier", "e2etel duo store mairie 0", Map.of("issue", "PUBLISHED"));
        pas("am-a-scene", () -> journal("scène : " + String.join(" | ",
                E2eReseau.rcon("eco salary set mayor 0"), E2eReseau.rcon("eco treasury give 5000 budget de départ"),
                E2eReseau.rcon("role set " + moi + " citoyen"), E2eReseau.rcon("role set " + nomB + " citoyen"),
                E2eReseau.rcon("deop " + moi), E2eReseau.rcon("deop " + nomB),
                E2eReseau.rcon("role mayor set " + nomB))), () -> attendu(2.0), 15, null);
        acteur("scene");

        // 1. La maire a changé la taxe et publié : le citoyen a reçu l'annonce, puis obtient l'appli gratuite.
        temoin("fait");
        pasDEchange("fait");
        pas("am-a-annonce-recue", () -> {}, () -> chatContient(MAIRIE_TITRE, MAIRIE_TEXTE) && attendu(1.0), 15, null);
        ouvrirEtDeverrouiller(mc, "am-a", "app-store", "t08-a-accueil-sans-mairie");
        pas("am-a-sans-appli", () -> {
            if (cible(mc, "app-town")) {
                echec("am-a-sans-appli", "un citoyen qui n'a rien obtenu a l'appli à l'accueil");
            }
        }, () -> true, 5, null);
        clic(mc, "am-a-magasin", "app-store", () -> stable(mc, "store-get-mairie") && attendu(1.0), 15,
                "t09-a-magasin-gratuit");
        clic(mc, "am-a-obtenir", "store-get-mairie", () -> attendu(0.4), 10, null);
        voirOmbre(mc, "am-a-obtenue", installee("mairie"), x -> x.get("o").getAsBoolean(), "t10-a-obtenue");
        releveDuo("am-a-releve", "e2etel duo applis " + moi, Map.of("installees", "[mairie]", "achats", "0",
                "puits", "0"));
        clic(mc, "am-a-magasin-fermer", "store-close", () -> stable(mc, "app-town") && attendu(1.0), 10,
                "t11-a-appli-a-l-accueil");
        clic(mc, "am-a-ouvrir", "app-town", () -> stable(mc, "tw-tab-taxes") && attendu(1.0), 15, null);
        voirMairie(mc, "am-a-tresor", 4, 0, "Lecture seule", "t12-a-tresor-lu");
        clic(mc, "am-a-taxes", "tw-tab-taxes", () -> attendu(0.5), 10, null);
        voirMairie(mc, "am-a-taxes-lues", 4, 0, "3 %", "t13-a-taxes-lues");
        clic(mc, "am-a-annonces", "tw-tab-announcements", () -> attendu(0.5), 10, null);
        voirMairie(mc, "am-a-annonces-lues", 4, 0, MAIRIE_TITRE, "t14-a-annonces-lues");
        clic(mc, "am-a-registre", "tw-tab-record", () -> attendu(0.5), 10, null);
        voirMairie(mc, "am-a-registre-lu", 4, 0, APPLI_MOTIF, "t15-a-registre-lu");

        // 2. L'équipe retire le grade pendant que l'appli de la maire est ouverte.
        acteur("lu");
        pas("am-a-retrait", () -> journal("grade : " + E2eReseau.rcon("role mayor remove")), () -> attendu(1.0), 10, null);
        acteur("retire");
        echap(mc, "am-a-echap");
    }

    private static void appliMaire(Minecraft mc, String moi) {
        temoin("scene");
        pasDEchange("scene");
        ouvrirEtDeverrouiller(mc, "am-b", "app-town", "t01-b-accueil-maire");
        clic(mc, "am-b-ouvrir", "app-town", () -> stable(mc, "tw-tab-taxes") && attendu(1.0), 15, null);
        voirOmbre(mc, "am-b-tresor", APPLI_ETAT, x -> x.get("onglets").getAsInt() == 5
                && !x.get("tete").getAsString().contains("Lecture seule"), "t02-b-tresor");

        // La taxe sur les ventes : saisie, confirmation, preuve au serveur.
        clic(mc, "am-b-taxes", "tw-tab-taxes", () -> stable(mc, "tw-act-0") && attendu(0.8), 10, "t03-b-taxes");
        clic(mc, "am-b-changer", "tw-act-0", () -> stable(mc, "tw-f-value") && attendu(0.6), 10, null);
        saisirOmbre(mc, "am-b-taux", "tw-f-value", "3", null);
        saisirOmbre(mc, "am-b-motif", "tw-f-reason", APPLI_MOTIF, "t04-b-formulaire");
        clic(mc, "am-b-envoyer", "tw-submit", () -> stable(mc, "tw-ok") && attendu(0.6), 10, "t05-b-confirmation");
        clic(mc, "am-b-confirmer", "tw-ok", () -> attendu(0.4), 10, null);
        auServeur("am-b-taxe-au-serveur", () -> "3".equals(etatBureau(moi).get("demain")));
        voirMairie(mc, "am-b-taxe-montree", 5, -1, "3 %", "t06-b-taxe-de-demain");

        // L'annonce.
        clic(mc, "am-b-annonces", "tw-tab-announcements", () -> stable(mc, "tw-act-0") && attendu(0.8), 10, null);
        clic(mc, "am-b-publier", "tw-act-0", () -> stable(mc, "tw-f-title") && attendu(0.6), 10, null);
        saisirOmbre(mc, "am-b-titre", "tw-f-title", MAIRIE_TITRE, null);
        saisirOmbre(mc, "am-b-texte", "tw-f-text", MAIRIE_TEXTE, null);
        clic(mc, "am-b-annoncer", "tw-submit", () -> attendu(0.4), 10, null);
        auServeur("am-b-annonce-au-serveur", () -> rconLu("e2emairie etat").getOrDefault("annonces", "")
                .contains(MAIRIE_TITRE.replace(' ', '_')));
        voirMairie(mc, "am-b-annonce-montree", 5, 1, MAIRIE_TITRE, "t07-b-annonce");
        acteur("fait");

        // Démise, l'appli restée ouverte se ferme et quitte l'accueil.
        temoin("lu");
        pas("am-b-encore-ouverte", () -> {
            if (!cible(mc, "tw-tab-announcements")) {
                echec("am-b-encore-ouverte", "l'appli devait être restée ouverte");
            }
        }, () -> true, 5, null);
        pasDEchange("lu");
        temoin("retire");
        pas("am-b-fermee", () -> {}, () -> !cible(mc, "tw-tab-announcements") && !cible(mc, "app-town")
                && stable(mc, "app-store") && attendu(1.5), 15, "t16-b-demise");
        pasDEchange("retire");
        echap(mc, "am-b-echap");
    }

    // --- L'appli Mairie au repli, en solo (lot Maire M4) ---------------------------------------------------------------

    private static void composerMairieRepli(Minecraft mc) {
        if (SERVEUR != null || web) {
            echec(MODE, "le mode " + MODE + " se joue en monde solo, au repli (-PphonePage=phone/absente.html)");
            return;
        }
        String moi = nomJoueur(mc);
        preparerAppels(mc, "mr");
        pas("mr-maire", () -> serveur(mc, (srv, sp) -> {
            var commandes = srv.getCommands();
            var source = srv.createCommandSourceStack();
            commandes.performPrefixedCommand(source, "eco treasury give 5000 fonds de l'essai");
            commandes.performPrefixedCommand(source, "eco salary set mayor 0");
            commandes.performPrefixedCommand(source, "role mayor set " + moi);
        }), () -> attendu(1.5), 6, null);
        ouvrirEtDeverrouiller(mc, "mr", "app-mairie", "mr01-accueil");
        clic(mc, "mr-ouvrir", "app-mairie", () -> la(mc, "tw-tab-taxes"), 12, "mr02-tresor");
        deuxTailles(mc, "mr02b-tresor");
        clicRepli(mc, "mr-taxes", "tw-tab-taxes", () -> la(mc, "tw-act-0"), "mr03-taxes");
        clicRepli(mc, "mr-changer", "tw-act-0", () -> la(mc, "tw-f-value"), null);
        saisirRepli(mc, "mr-taux", "tw-f-value", "3");
        saisirRepli(mc, "mr-motif", "tw-f-reason", APPLI_MOTIF);
        deuxTailles(mc, "mr04-formulaire");
        clicRepli(mc, "mr-envoyer", "tw-submit", () -> la(mc, "tw-ok"), "mr05-confirmation");
        clicRepli(mc, "mr-confirmer", "tw-ok", () -> "3".equals(String.valueOf(lu(mc, "mr-taxe", (srv, sp) -> String
                .valueOf(dev.oneforallsurvival.townhall.TownTaxes.get(srv).nextSalesPercent().orElse(-1))))), null);
        clicRepli(mc, "mr-annonces", "tw-tab-announcements", () -> la(mc, "tw-act-0"), "mr06-annonces");
        clicRepli(mc, "mr-publier", "tw-act-0", () -> la(mc, "tw-f-title"), null);
        saisirRepli(mc, "mr-titre", "tw-f-title", MAIRIE_TITRE);
        saisirRepli(mc, "mr-texte", "tw-f-text", MAIRIE_TEXTE);
        clicRepli(mc, "mr-annoncer", "tw-submit", () -> la(mc, "tw-tab-record") && attendu(1.5), "mr07-annonce-publiee");
        clicRepli(mc, "mr-registre", "tw-tab-record", () -> attendu(1.5), "mr08-registre");
        deuxTailles(mc, "mr08b-registre");
        pas("mr-retrait", () -> serveur(mc, (srv, sp) -> srv.getCommands()
                        .performPrefixedCommand(srv.createCommandSourceStack(), "role mayor remove")),
                () -> !cible(mc, "tw-tab-record") && cible(mc, "app-store") && !cible(mc, "app-mairie") && attendu(1.5), 10,
                "mr09-demis");
        echap(mc, "mr-echap");
    }

    // --- Le bureau du maire à deux vrais clients (lot maire M2, tâche 7) -----------------------------------------------

    private static final String BUREAU_OPERATEUR = "Ondes";
    private static final String BUREAU_MOTIF = "payer le ponton";
    /** 280 caractères exactement : la borne d'une annonce. */
    private static final String BUREAU_TEXTE = "Assemblée ce samedi au pied du phare. "
            .repeat(8).substring(0, 276) + "FIN.";

    private static dev.oneforallsurvival.townhall.client.TownHallScreen bureauOuvert(Minecraft mc) {
        return mc.screen instanceof dev.oneforallsurvival.townhall.client.TownHallScreen s ? s : null;
    }

    private static boolean element(Minecraft mc, String id) {
        var s = bureauOuvert(mc);
        return s != null && s.elementCenter(id).isPresent();
    }

    /** Un vrai clic sur un élément de l'écran du bureau (ou d'un écran de coffre). */
    private static void clicElement(Minecraft mc, String id) {
        var s = (dev.oneforallsurvival.economy.client.CoinAccountScreen<?>) mc.screen;
        var c = s.elementCenter(id).orElseThrow();
        s.mouseClicked(c[0], c[1], 0);
        s.mouseReleased(c[0], c[1], 0);
    }

    /** Écrit les champs de la saisie ouverte puis clique « Confirmer ». */
    private static void saisir(Minecraft mc, String... champs) {
        if (!(mc.screen instanceof dev.oneforallsurvival.townhall.client.DeskFormScreen f)) {
            throw new IllegalStateException("pas de saisie à l'écran : " + mc.screen);
        }
        for (int i = 0; i < champs.length; i += 2) {
            f.write(champs[i], champs[i + 1]);
        }
        int[] c = f.buttonCenter("confirm");
        f.mouseClicked(c[0], c[1], 0);
    }

    private static boolean saisie(Minecraft mc) {
        return mc.screen instanceof dev.oneforallsurvival.townhall.client.DeskFormScreen;
    }

    private static boolean confirmation(Minecraft mc) {
        return mc.screen instanceof dev.oneforallsurvival.townhall.client.DeskConfirmScreen;
    }

    private static void accepterConfirmation(Minecraft mc) {
        var c = (dev.oneforallsurvival.townhall.client.DeskConfirmScreen) mc.screen;
        int[] ok = c.buttonCenter("confirm");
        c.mouseClicked(ok[0], ok[1], 0);
    }

    private static Map<String, String> etatBureau(String nom) {
        return rconLu("e2emairie bureau " + nom);
    }

    private static long nombre(Map<String, String> lu, String cle) {
        return Long.parseLong(lu.getOrDefault(cle, "-1"));
    }

    private static void viderChat(Minecraft mc) {
        TEXTES_RECUS.clear();
        CHAT_RECU.clear();
        mc.gui.getChat().clearMessages(false);
    }

    /**
     * Mode {@code duo-bureau}, serveur dédié sans le pack : a (Robin, citoyen, client anglais) et b (Maëlle, la maire),
     * sans droits. Tous les gestes du maire passent par son écran, avec de vrais clics : taxes, forfait et responsable
     * d'un opérateur puis sa suppression en deux temps, versement à a présent puis absent (vraie déconnexion), annonce de
     * 280 caractères ; a lit, se voit refuser le bureau, met des pièces dans son coffre, paie l'impôt à minuit et lit le
     * tableau et le registre ; l'équipe retire le grade et l'écran de b se ferme. Chaque attente de l'autre passe par un
     * drapeau ({@code e2etel duo}).
     */
    private static void composerDuoBureau(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        BlockPos o = mairieAire();
        BlockPos bureau = o.offset(4, 0, 0);
        BlockPos tableau = o.offset(10, 0, 0);
        BlockPos coffre = o.offset(-2, 0, 0);
        BlockPos antenne = o.offset(-5, 0, -2);
        pas("db-pret", () -> {
            journal("duo-bureau : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE + ", langue "
                    + mc.getLanguageManager().getSelected());
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            bureauCitoyen(mc, moi, nomB, o, bureau, tableau, coffre, antenne);
        } else {
            bureauMaire(mc, moi, nomA, o, bureau);
        }
        pas("db-fin", () -> poser(ROLE + "_fin"), () -> true, 5, null);
        attendreDrapeau("db-attente-fin-autre", autreRole() + "_fin", 300);
    }

    private static void bureauMaire(Minecraft mc, String moi, String nomA, BlockPos o, BlockPos bureau) {
        attendreDrapeau("db-b-attente-scene", "a_scene", 400);
        pas("db-b-poser", () -> {
            if (!tenirDuo(mc, new ResourceLocation("oneforallsurvival", "treasury"))) {
                echec("db-b-poser", "pas de bureau dans la barre");
            }
            mc.player.setYRot(180f);
            mc.player.setYHeadRot(180f);
        }, () -> attendu(1.5), 5, null);
        pas("db-b-pose", () -> clicBloc(mc, bureau.below(), net.minecraft.core.Direction.UP),
                () -> mc.level.getBlockState(bureau).is(dev.oneforallsurvival.economy.EconomyRegistry.TREASURY.get())
                        && attendu(1.5), 10, "n00-b-bureau-pose");
        pas("db-b-ouvrir", () -> {
            mainVide(mc);
            clicBloc(mc, bureau, net.minecraft.core.Direction.SOUTH);
        }, () -> bureauOuvert(mc) != null && attendu(1.5), 10, "n01-b-bureau");

        // 1. Les taux, à l'onglet Taxes (impôt : réglage 4 ; ventes : réglage 1).
        pas("db-b-onglet-taxes", () -> clicElement(mc, "tab.taxes"), () -> element(mc, "change.3") && attendu(0.8), 10,
                "n02-b-taxes");
        pas("db-b-impot", () -> clicElement(mc, "change.3"), () -> saisie(mc) && attendu(0.8), 5, null);
        pas("db-b-impot-saisi", () -> saisir(mc, "value", "2", "reason", BUREAU_MOTIF),
                () -> confirmation(mc) && attendu(0.8), 5, "n03-b-impot-confirmation");
        pas("db-b-impot-fixe", () -> accepterConfirmation(mc),
                () -> "2".equals(etatBureau(moi).get("impotDemain")) && element(mc, "change.0") && attendu(0.8), 10, null);
        pas("db-b-ventes", () -> clicElement(mc, "change.0"), () -> saisie(mc) && attendu(0.8), 5, null);
        pas("db-b-ventes-saisi", () -> saisir(mc, "value", "5", "reason", BUREAU_MOTIF),
                () -> confirmation(mc) && attendu(0.8), 5, null);
        pas("db-b-ventes-fixe", () -> accepterConfirmation(mc),
                () -> "5".equals(etatBureau(moi).get("demain")) && attendu(1.0), 10, "n04-b-taux-de-demain");
        pas("db-b-taxes-faites", () -> poser("b_taxes"), () -> true, 5, null);

        // 2. L'opérateur de a : forfait, responsable (b puis a de nouveau), suppression en deux temps.
        attendreDrapeau("db-b-attente-ondes", "a_ondes", 200);
        pas("db-b-onglet-reseaux", () -> clicElement(mc, "tab.networks"),
                () -> element(mc, "remove.0") && attendu(1.0), 10, "n05-b-reseaux");
        pas("db-b-forfait", () -> clicElement(mc, "price.0"), () -> saisie(mc) && attendu(0.8), 5, null);
        pas("db-b-forfait-fixe", () -> saisir(mc, "value", "7", "reason", BUREAU_MOTIF),
                () -> "7".equals(rconLu("e2emairie operateur " + BUREAU_OPERATEUR).get("tarifDemain")) && attendu(1.5), 10,
                "n06-b-forfait-de-demain");
        pas("db-b-responsable", () -> clicElement(mc, "owner.0"), () -> saisie(mc) && attendu(0.8), 5, null);
        pas("db-b-responsable-fixe", () -> saisir(mc, "name", moi, "reason", BUREAU_MOTIF),
                () -> moi.equals(rconLu("e2emairie operateur " + BUREAU_OPERATEUR).get("fondateur")) && attendu(1.5), 10,
                "n07-b-responsable-change");
        pas("db-b-responsable-retour", () -> clicElement(mc, "owner.0"), () -> saisie(mc) && attendu(0.8), 5, null);
        pas("db-b-responsable-rendu", () -> saisir(mc, "name", nomA, "reason", BUREAU_MOTIF),
                () -> nomA.equals(rconLu("e2emairie operateur " + BUREAU_OPERATEUR).get("fondateur")) && attendu(1.5), 10,
                null);
        pas("db-b-supprimer", () -> clicElement(mc, "remove.0"), () -> saisie(mc) && attendu(0.8), 5, null);
        pas("db-b-supprimer-motif", () -> saisir(mc, "reason", BUREAU_MOTIF), () -> confirmation(mc) && attendu(1.0), 10,
                "n08-b-suppression-confirmation");
        pas("db-b-supprime", () -> accepterConfirmation(mc),
                () -> "false".equals(rconLu("e2emairie operateur " + BUREAU_OPERATEUR).get("existe")) && attendu(1.5), 10,
                "n09-b-supprime");
        pas("db-b-supprime-pose", () -> poser("b_supprime"), () -> true, 5, null);

        // 3. Le versement : à a présent (500), puis absent (100).
        attendreDrapeau("db-b-attente-prevenu", "a_prevenu", 120);
        pas("db-b-onglet-tresor", () -> clicElement(mc, "tab.treasury"), () -> element(mc, "pay") && attendu(1.0), 10,
                null);
        verser(mc, "db-b-verse", nomA, "500", () -> nombre(etatBureau(nomA), "porte") == 500L, "n10-b-verse");
        pas("db-b-verse-pose", () -> poser("b_verse"), () -> true, 5, null);
        attendreDrapeau("db-b-attente-parti", "a_parti", 120);
        pas("db-b-a-absent", () -> {}, () -> "false".equals(etatBureau(nomA).get("present")) && attendu(1.0), 30, null);
        verser(mc, "db-b-verse2", nomA, "100", () -> nombre(etatBureau(nomA), "attente") == 100L, "n11-b-verse-absent");
        pas("db-b-verse2-pose", () -> poser("b_verse2"), () -> true, 5, null);

        // 4. Minuit : a a rempli son coffre et ses poches.
        attendreDrapeau("db-b-attente-coffre", "a_coffre", 300);
        long[] avant = new long[3];
        pas("db-b-minuit", () -> {
            Map<String, String> lu = etatBureau(nomA);
            avant[0] = nombre(lu, "porte") + nombre(lu, "coffre") + nombre(lu, "attente");
            avant[1] = nombre(lu, "tresor");
            avant[2] = (avant[0] - 500L) * 2L / 100L;
            journal("avant minuit : " + lu + ", impôt attendu " + avant[2]);
            journal("minuit : " + E2eReseau.rcon("e2etresor horloge frontiere 3"));
        }, () -> "2".equals(etatBureau(nomA).get("impot")) && attendu(4.0), 30, null);
        pas("db-b-impot-releve", () -> {
            Map<String, String> lu = etatBureau(nomA);
            long total = nombre(lu, "porte") + nombre(lu, "coffre") + nombre(lu, "attente");
            long tresor = nombre(lu, "tresor");
            journal("après minuit : " + lu + " ; a " + avant[0] + " -> " + total + ", trésor " + avant[1] + " -> " + tresor);
            if (avant[2] <= 0L || total != avant[0] - avant[2] || tresor != avant[1] + avant[2]
                    || !"5".equals(lu.get("taxe"))) {
                echec("db-b-impot-releve", "impôt attendu " + avant[2] + " : " + lu);
            }
            poser("b_minuit");
        }, () -> true, 5, null);
        // Minuit referme tout écran ouvert (le prélèvement ramasse les pièces du curseur) : le bureau se rouvre.
        pas("db-b-rouvrir", () -> {
            mainVide(mc);
            clicBloc(mc, bureau, net.minecraft.core.Direction.SOUTH);
        }, () -> bureauOuvert(mc) != null && attendu(1.5), 10, null);
        pas("db-b-mouvements", () -> {
            clicElement(mc, "tab.record");
            clicElement(mc, "tab.treasury");
        }, () -> element(mc, "pay") && attendu(1.5), 10, "n12-b-tresor-apres-impot");

        // 5. L'annonce de 280 caractères.
        pas("db-b-onglet-annonces", () -> clicElement(mc, "tab.announcements"),
                () -> element(mc, "publish") && attendu(0.8), 10, null);
        pas("db-b-annonce-saisie", () -> {
            var s = bureauOuvert(mc);
            s.mouseClicked(s.getGuiLeft() + 40, s.getGuiTop() + 35, 0);
            taperEcran(mc, MAIRIE_TITRE);
            s.mouseClicked(s.getGuiLeft() + 40, s.getGuiTop() + 70, 0);
            taperEcran(mc, BUREAU_TEXTE);
        }, () -> attendu(1.0), 5, "n13-b-annonce-saisie");
        pas("db-b-annonce", () -> clicElement(mc, "publish"),
                () -> rconLu("e2emairie etat").getOrDefault("annonces", "")
                        .contains(MAIRIE_TITRE.replace(' ', '_')) && attendu(1.5), 10, "n14-b-annonce-publiee");
        pas("db-b-annonce-pose", () -> poser("b_annonce"), () -> true, 5, null);

        // 6. L'équipe retire le grade, l'écran resté ouvert se ferme, le bureau ne s'ouvre plus.
        attendreDrapeau("db-b-attente-lu", "a_lu", 200);
        pas("db-b-ouvert-avant", () -> {
            if (bureauOuvert(mc) == null) {
                echec("db-b-ouvert-avant", "le bureau devait être resté ouvert : " + mc.screen);
            }
        }, () -> true, 5, null);
        pas("db-b-grade-retire", () -> journal("grade : " + E2eReseau.rcon("role mayor remove")),
                () -> mc.screen == null && attendu(1.5), 10, "n20-b-ecran-ferme");
        pas("db-b-refus", () -> {
            BARRES_RECUES.clear();
            mainVide(mc);
            clicBloc(mc, bureau, net.minecraft.core.Direction.SOUTH);
        }, () -> barreRecue("message.oneforallsurvival.treasury.open_denied") && mc.screen == null && attendu(0.8), 10,
                "n21-b-refus");
    }

    /** Un versement par l'écran : « Verser à un joueur », saisie, confirmation, puis la preuve au serveur. */
    private static void verser(Minecraft mc, String nom, String beneficiaire, String montant, BooleanSupplier recu,
            String image) {
        pas(nom + "-ouvrir", () -> clicElement(mc, "pay"), () -> saisie(mc) && attendu(0.8), 5, null);
        pas(nom + "-saisie", () -> saisir(mc, "name", beneficiaire, "amount", montant, "reason", BUREAU_MOTIF),
                () -> confirmation(mc) && attendu(0.8), 5, null);
        pas(nom, () -> accepterConfirmation(mc), () -> recu.getAsBoolean() && attendu(1.5), 10, image);
    }

    private static void bureauCitoyen(Minecraft mc, String moi, String nomB, BlockPos o, BlockPos bureau,
            BlockPos tableau, BlockPos coffre, BlockPos antenne) {
        attendreDrapeau("db-a-attente-b", "b_pret", 300);
        pas("db-a-transfert", () -> noteServeur = String.join(" | ",
                E2eReseau.rcon("deop " + moi), E2eReseau.rcon("deop " + nomB),
                E2eReseau.rcon("gamemode spectator " + moi), E2eReseau.rcon("gamemode spectator " + nomB),
                E2eReseau.rcon("tp " + moi + " " + xyz(o.offset(0, 1, 5))),
                E2eReseau.rcon("tp " + nomB + " " + xyz(o.offset(4, 1, 3)))),
                () -> mc.level.getChunkSource().hasChunk(o.getX() >> 4, o.getZ() >> 4) && attendu(4.0), 20, null);
        pas("db-a-scene", () -> {
            noteServeur = String.join(" | ",
                    E2eReseau.rcon("difficulty peaceful"), E2eReseau.rcon("gamerule doMobSpawning false"),
                    E2eReseau.rcon("time set noon"), E2eReseau.rcon("gamerule doDaylightCycle false"),
                    E2eReseau.rcon("weather clear"),
                    E2eReseau.rcon("fill " + xyz(o.offset(-8, -1, -4)) + " " + xyz(o.offset(14, -1, 8))
                            + " minecraft:smooth_stone"),
                    E2eReseau.rcon("fill " + xyz(o.offset(-8, 0, -4)) + " " + xyz(o.offset(14, 3, 8)) + " minecraft:air"),
                    E2eReseau.rcon("gamemode survival " + moi), E2eReseau.rcon("gamemode survival " + nomB),
                    E2eReseau.rcon("tp " + moi + " " + (o.getX() + 1.5) + " 150 " + (o.getZ() + 2.5) + " -90 10"),
                    E2eReseau.rcon("tp " + nomB + " " + (bureau.getX() + 0.5) + " 150 " + (bureau.getZ() + 2.5) + " 180 35"),
                    E2eReseau.rcon("role set " + moi + " citoyen"), E2eReseau.rcon("role set " + nomB + " citoyen"),
                    E2eReseau.rcon("clear " + moi), E2eReseau.rcon("clear " + nomB),
                    E2eReseau.rcon("eco salary set mayor 0"),
                    E2eReseau.rcon("give " + nomB + " oneforallsurvival:treasury"),
                    E2eReseau.rcon("eco treasury give 5000 fonds de l'essai"),
                    E2eReseau.rcon("e2emairie tableau " + xyz(tableau)),
                    E2eReseau.rcon("role mayor set " + nomB));
            journal("scène : " + noteServeur);
        }, () -> mc.level.getBlockState(tableau).is(dev.oneforallsurvival.economy.EconomyRegistry.TOWN_BOARD.get())
                && attendu(2.0), 20, null);
        pas("db-a-scene-posee", () -> poser("a_scene"), () -> true, 5, null);

        // 1. L'annonce des taux, en anglais autour d'un texte enregistré en français.
        attendreDrapeau("db-a-attente-taxes", "b_taxes", 200);
        pas("db-a-lire-taxes", () -> {}, () -> chatContient("2 %", BUREAU_MOTIF) && chatContient("5 %", BUREAU_MOTIF)
                && attendu(1.5), 10, "n04-a-annonces-taux");

        // 2. a fonde son opérateur (console : la saisie du nom à l'antenne a son propre essai).
        pas("db-a-fonder", () -> journal("opérateur : " + E2eReseau.rcon("e2etel fonder " + moi + " " + xyz(antenne)
                        + " " + BUREAU_OPERATEUR)),
                () -> "true".equals(rconLu("e2emairie operateur " + BUREAU_OPERATEUR).get("existe")) && attendu(1.0), 20,
                null);
        pas("db-a-fonde", () -> {
            viderChat(mc);
            poser("a_ondes");
        }, () -> true, 5, null);
        attendreDrapeau("db-a-attente-supprime", "b_supprime", 200);
        pas("db-a-prevenu", () -> {}, () -> CHAT_RECU.contains("message.oneforallsurvival.operator.removed_founder")
                && chatContient(BUREAU_OPERATEUR, BUREAU_MOTIF) && attendu(1.5), 10, "n09-a-prevenu");
        pas("db-a-prevenu-pose", () -> {
            viderChat(mc);
            poser("a_prevenu");
        }, () -> true, 5, null);

        // 3. Les versements : présent, puis absent (vraie déconnexion et vrai retour).
        attendreDrapeau("db-a-attente-verse", "b_verse", 120);
        pas("db-a-recu", () -> {}, () -> CHAT_RECU.contains("message.oneforallsurvival.townhall.paid")
                && valeurMairie(mc) == 500L && attendu(1.5), 10, "n10-a-recu");
        pas("db-a-depart", () -> {
            horsLigneVoulu = true;
            poser("a_parti");
            mc.tell(() -> {
                if (mc.level != null) {
                    mc.level.disconnect();
                }
                mc.clearLevel(new GenericDirtMessageScreen(Component.translatable("menu.savingLevel")));
                mc.setScreen(new TitleScreen());
            });
        }, () -> mc.level == null && attendu(2.0), 20, null);
        attendreDrapeau("db-a-attente-verse2", "b_verse2", 120);
        pas("db-a-reconnexion", () -> mc.tell(() -> ConnectScreen.startConnecting(new TitleScreen(), mc,
                ServerAddress.parseString(SERVEUR), new ServerData("Lost Island (essai du téléphone)", SERVEUR, false),
                false)),
                () -> mc.player != null && mc.level != null && mc.screen == null && mc.levelRenderer.hasRenderedAllChunks()
                        && attendu(4.0), 90, null);
        pas("db-a-revenu", () -> horsLigneVoulu = false, () -> true, 1, null);
        pas("db-a-pieces-recues", () -> {}, () -> valeurMairie(mc) == 600L && attendu(1.0), 10, "n11-a-recu-au-retour");

        // 4. Le bureau est refusé à a.
        pas("db-a-devant", () -> E2eReseau.rcon("tp " + moi + " " + (bureau.getX() + 0.5) + " 150 "
                + (bureau.getZ() + 2.5) + " 180 35"), () -> attendu(2.0), 5, "n15-a-devant-le-bureau");
        pas("db-a-refus", () -> {
            BARRES_RECUES.clear();
            mainVide(mc);
            clicBloc(mc, bureau, net.minecraft.core.Direction.SOUTH);
        }, () -> barreRecue("message.oneforallsurvival.treasury.open_denied") && mc.screen == null && attendu(0.8), 10,
                "n16-a-refus");

        // 5. Le coffre-fort (posé et rempli par de vrais clics), des pièces en poche, puis minuit.
        pas("db-a-coffre-place", () -> {
            E2eReseau.rcon("give " + moi + " oneforallsurvival:safe");
            E2eReseau.rcon("tp " + moi + " " + (coffre.getX() + 0.5) + " 150 " + (coffre.getZ() + 2.5) + " 180 35");
        }, () -> attendu(2.0), 8, null);
        pas("db-a-coffre-tenu", () -> {
            if (!tenirDuo(mc, new ResourceLocation("oneforallsurvival", "safe"))) {
                echec("db-a-coffre-tenu", "pas de coffre-fort dans la barre");
            }
        }, () -> attendu(1.0), 5, null);
        pas("db-a-coffre-pose", () -> clicBloc(mc, coffre.below(), net.minecraft.core.Direction.UP),
                () -> mc.level.getBlockState(coffre).is(dev.oneforallsurvival.economy.EconomyRegistry.SAFE.get())
                        && attendu(1.0), 10, null);
        pas("db-a-coffre-ouvert", () -> {
            mainVide(mc);
            clicBloc(mc, coffre, net.minecraft.core.Direction.SOUTH);
        }, () -> mc.screen instanceof dev.oneforallsurvival.economy.client.SafeScreen && attendu(1.0), 10, null);
        pas("db-a-depot", () -> clicElement(mc, "deposit_all"),
                () -> nombre(etatBureau(moi), "coffre") == 600L && attendu(1.0), 10, "n17-a-coffre");
        pas("db-a-poches", () -> {
            mc.player.closeContainer();
            E2eReseau.rcon("eco give " + moi + " 2000 argent de l'essai");
        }, () -> valeurMairie(mc) == 2000L && mc.screen == null && attendu(1.0), 10, null);
        pas("db-a-coffre-pret", () -> {
            viderChat(mc);
            poser("a_coffre");
        }, () -> true, 5, null);
        attendreDrapeau("db-a-attente-minuit", "b_minuit", 120);
        pas("db-a-impot", () -> {}, () -> CHAT_RECU.contains("message.oneforallsurvival.townhall.levy")
                && attendu(1.5), 10, "n12-a-impot");

        // 6. L'annonce au tableau, tout le registre.
        attendreDrapeau("db-a-attente-annonce", "b_annonce", 200);
        pas("db-a-au-tableau", () -> {
            mainVide(mc);
            E2eReseau.rcon("tp " + moi + " " + (tableau.getX() + 0.5) + " 150 " + (tableau.getZ() + 3.5) + " 180 -8");
        }, () -> attendu(3.0), 10, "n18-a-devant-le-tableau");
        pas("db-a-clic-tableau", () -> {
            viderChat(mc);
            clicBloc(mc, tableau, net.minecraft.core.Direction.SOUTH);
        }, () -> chatContient(MAIRIE_TITRE) && chatContient("FIN.") && attendu(1.5), 10, "n18b-a-annonce-au-tableau");
        pas("db-a-registre-1", () -> {
            viderChat(mc);
            mc.player.connection.sendCommand("townhall log");
        }, () -> chatContient("n° ") && attendu(1.5), 10, "n19-a-registre-1");
        List<String> registre = new ArrayList<>();
        pas("db-a-registre-2", () -> {
            registre.addAll(TEXTES_RECUS);
            viderChat(mc);
            mc.player.connection.sendCommand("townhall log 2");
        }, () -> chatContient("n° 1 ") && attendu(1.5), 10, "n19b-a-registre-2");
        pas("db-a-registre-lu", () -> {
            registre.addAll(TEXTES_RECUS);
            String tout = String.join("\n", registre);
            journal("registre lu par a : " + tout.replace('\n', '/'));
            for (String attendu : List.of(BUREAU_MOTIF, BUREAU_OPERATEUR, moi, "500", MAIRIE_TITRE)) {
                if (!tout.contains(attendu)) {
                    echec("db-a-registre-lu", "au registre manque « " + attendu + " »");
                }
            }
            poser("a_lu");
        }, () -> true, 5, null);
    }

    // --- Les réseaux vus par le maire, à deux vrais clients (lot maire M3, tâche 5) --------------------------------

    private static final String DZ_FOURNISSEUR = "Quai";
    private static final String DZ_OPERATEUR = "Ondes";
    private static final String DZ_MOTIF = "payer le ponton";
    private static final String DZ_TIERS = "Tiers";

    private static Map<String, String> dzFournisseur() {
        return rconLu("e2emairie fournisseur " + DZ_FOURNISSEUR);
    }

    private static Map<String, String> dzOperateur() {
        return rconLu("e2emairie operateur " + DZ_OPERATEUR);
    }

    private static boolean dzAvis(String... cles) {
        for (String cle : cles) {
            if (!CHAT_RECU.contains("message.oneforallsurvival." + cle)) {
                return false;
            }
        }
        return true;
    }

    private static void dzDevant(String moi, BlockPos bloc, int recul, int pitch) {
        E2eReseau.rcon("tp " + moi + " " + (bloc.getX() + 0.5) + " 150 " + (bloc.getZ() + recul + 0.5) + " 180 " + pitch);
    }

    /** Un vrai clic à ce point de l'écran. */
    private static void dzClic(Minecraft mc, double x, double y) {
        mc.screen.mouseClicked(x, y, 0);
        if (mc.screen != null) {
            mc.screen.mouseReleased(x, y, 0);
        }
    }

    private static void dzClic(Minecraft mc, dev.oneforallsurvival.grid.supplier.client.PowerPanelLayout.Rect r) {
        dzClic(mc, r.x() + r.w() / 2.0, r.y() + r.h() / 2.0);
    }

    private static dev.oneforallsurvival.grid.supplier.client.PowerPanelScreen dzPoste(Minecraft mc) {
        return mc.screen instanceof dev.oneforallsurvival.grid.supplier.client.PowerPanelScreen s ? s : null;
    }

    private static boolean dzPosteOuvert(Minecraft mc) {
        var s = dzPoste(mc);
        return s != null && s.layout() != null;
    }

    /** Un clic dans le champ puis le texte tapé touche par touche. */
    private static void dzEcrire(Minecraft mc, dev.oneforallsurvival.grid.supplier.client.PowerPanelLayout.Rect champ,
            String texte) {
        dzClic(mc, champ);
        taperEcran(mc, texte);
    }

    /** Le rang du client abonné {@code nom} dans la liste du panneau, ou -1. */
    private static int dzRang(Minecraft mc, String nom) {
        var s = dzPoste(mc);
        if (s != null) {
            for (int i = 0; i < s.state().clients().size(); i++) {
                if (s.state().clients().get(i).subscriber().equals(nom)) {
                    return i;
                }
            }
        }
        return -1;
    }

    /** Le bouton {@code b} (0 : accepter, couper ou rétablir) de la ligne de ce client. */
    private static void dzBouton(Minecraft mc, String client, int b) {
        int i = dzRang(mc, client);
        if (i < 0) {
            throw new IllegalStateException("client absent du panneau : " + client);
        }
        dzClic(mc, dzPoste(mc).layout().rows().get(i).buttons().get(b));
    }

    private static boolean dzCoupe(Minecraft mc, String client, boolean coupe) {
        int i = dzRang(mc, client);
        return i >= 0 && dzPoste(mc).state().clients().get(i).cut() == coupe;
    }

    private static boolean dzDisjoncteurFerme(Minecraft mc, BlockPos pos) {
        var etat = mc.level.getBlockState(pos);
        return etat.hasProperty(dev.oneforallsurvival.grid.BreakerBlock.CLOSED)
                && etat.getValue(dev.oneforallsurvival.grid.BreakerBlock.CLOSED);
    }

    private static OperatorPanelScreen dzAntenne(Minecraft mc) {
        return mc.screen instanceof OperatorPanelScreen s ? s : null;
    }

    /** Les champs visibles du panneau de l'antenne, du haut vers le bas (le motif est le premier). */
    private static List<net.minecraft.client.gui.components.EditBox> dzChamps(Minecraft mc) {
        return mc.screen.children().stream()
                .filter(c -> c instanceof net.minecraft.client.gui.components.EditBox e && e.visible)
                .map(c -> (net.minecraft.client.gui.components.EditBox) c)
                .sorted(Comparator.comparingInt((net.minecraft.client.gui.components.EditBox e) -> e.getY())).toList();
    }

    private static void dzClicAntenne(Minecraft mc, double[] c) {
        if (c == null) {
            throw new IllegalStateException("élément absent du panneau de l'antenne");
        }
        dzClic(mc, c[0], c[1]);
    }

    private static boolean dzBloc(Minecraft mc, BlockPos pos, String id) {
        return mc.level.getBlockState(pos).is(ForgeRegistries.BLOCKS.getValue(
                new ResourceLocation("oneforallsurvival", id)));
    }

    /** Pose réelle : l'objet de la barre, un clic droit sur le sol. */
    private static void dzPoser(Minecraft mc, String nom, String moi, String id, BlockPos pos) {
        pas(nom + "-devant", () -> {
            if (mc.screen != null) {
                mc.setScreen(null);
            }
            dzDevant(moi, pos, 2, 40);
        }, () -> attendu(2.0), 10, null);
        pas(nom + "-tenir", () -> {
            if (!tenirDuo(mc, new ResourceLocation("oneforallsurvival", id))) {
                echec(nom + "-tenir", "pas de " + id + " dans la barre");
            }
        }, () -> attendu(0.8), 5, null);
        pas(nom, () -> clicBloc(mc, pos.below(), net.minecraft.core.Direction.UP),
                () -> dzBloc(mc, pos, id) && attendu(1.0), 10, null);
    }

    /** Le clic droit main vide sur ce bloc. */
    private static void dzOuvrir(Minecraft mc, BlockPos pos) {
        mainVide(mc);
        clicBloc(mc, pos, net.minecraft.core.Direction.SOUTH);
    }

    private static void dzFermer(Minecraft mc, String nom) {
        pas(nom, () -> {
            if (mc.screen != null) {
                mc.screen.onClose();
            }
        }, () -> mc.screen == null && attendu(0.6), 5, null);
    }

    private static void dzBureau(Minecraft mc, String nom, String moi, BlockPos bureau, String image) {
        pas(nom + "-devant", () -> dzDevant(moi, bureau, 2, 35), () -> attendu(1.8), 10, null);
        pas(nom + "-ouvrir", () -> dzOuvrir(mc, bureau), () -> bureauOuvert(mc) != null && attendu(1.0), 10, null);
        pas(nom + "-reseaux", () -> clicElement(mc, "tab.networks"),
                () -> element(mc, "cap.power") && attendu(1.5), 10, image);
    }

    private static void dzTchat(Minecraft mc, String nom, String image) {
        pas(nom, () -> mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen("")), () -> attendu(1.0), 5, image);
        pas(nom + "-ferme", () -> mc.setScreen(null), () -> mc.screen == null && attendu(0.5), 5, null);
    }

    private static BlockPos dzPosAntenne(BlockPos o) {
        return o.offset(-5, 0, -2);
    }

    private static BlockPos dzPosBureau(BlockPos o) {
        return o.offset(4, 0, 0);
    }

    private static BlockPos dzPosTableau(BlockPos o) {
        return o.offset(10, 0, 0);
    }

    private static BlockPos dzPosCompteur(BlockPos o) {
        return o.offset(-1, 0, 4);
    }

    private static BlockPos dzPosCompteurTiers(BlockPos o) {
        return o.offset(-4, 0, 4);
    }

    private static BlockPos dzPosDisjoncteur(BlockPos o) {
        return o.offset(-5, 0, 4);
    }

    /**
     * Mode {@code duo-reseaux}, serveur dédié sans le pack : a (Robin, ingénieur, client anglais) fonde un fournisseur et
     * un opérateur ; b (Maëlle, la maire, sans droits) est sa cliente et agit sur ses réseaux depuis le bureau, les deux
     * panneaux et à la main. a lit ce qu'on lui dit. Chaque attente de l'autre passe par un drapeau.
     */
    private static void composerDuoReseaux(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String autre = AUTRE;
        BlockPos o = mairieAire();
        pas("dz-pret", () -> {
            journal("duo-reseaux : rôle " + ROLE + ", moi " + moi + ", l'autre " + autre + ", langue "
                    + mc.getLanguageManager().getSelected());
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        releveDuo("duo-protocole", "e2etel protocole", PROTOCOLE_DU_BANC);
        if (DUO_A) {
            dzFondateur(mc, moi, autre, o);
        } else {
            dzMaire(mc, moi, autre, o);
        }
        pas("dz-fin", () -> poser(ROLE + "_fin"), () -> true, 5, null);
        attendreDrapeau("dz-attente-fin-autre", autreRole() + "_fin", 300);
    }

    // --- a : Robin, le fondateur -----------------------------------------------------------------------------------

    private static void dzFondateur(Minecraft mc, String moi, String nomB, BlockPos o) {
        BlockPos poste = o;
        BlockPos antenne = dzPosAntenne(o);
        BlockPos bureau = dzPosBureau(o);
        BlockPos tableau = dzPosTableau(o);
        BlockPos compteur = dzPosCompteur(o);
        attendreDrapeau("dz-a-attente-b", "b_pret", 300);
        pas("dz-a-transfert", () -> noteServeur = String.join(" | ",
                E2eReseau.rcon("deop " + moi), E2eReseau.rcon("deop " + nomB),
                E2eReseau.rcon("gamemode spectator " + moi), E2eReseau.rcon("gamemode spectator " + nomB),
                E2eReseau.rcon("tp " + moi + " " + xyz(o.offset(0, 1, 5))),
                E2eReseau.rcon("tp " + nomB + " " + xyz(o.offset(4, 1, 3)))),
                () -> mc.level.getChunkSource().hasChunk(o.getX() >> 4, o.getZ() >> 4) && attendu(4.0), 20, null);
        pas("dz-a-scene", () -> {
            noteServeur = String.join(" | ",
                    E2eReseau.rcon("difficulty peaceful"), E2eReseau.rcon("gamerule doMobSpawning false"),
                    E2eReseau.rcon("time set noon"), E2eReseau.rcon("gamerule doDaylightCycle false"),
                    E2eReseau.rcon("weather clear"),
                    E2eReseau.rcon("fill " + xyz(o.offset(-8, -1, -4)) + " " + xyz(o.offset(14, -1, 8))
                            + " minecraft:smooth_stone"),
                    E2eReseau.rcon("fill " + xyz(o.offset(-8, 0, -4)) + " " + xyz(o.offset(14, 3, 8)) + " minecraft:air"),
                    E2eReseau.rcon("gamemode survival " + moi), E2eReseau.rcon("gamemode survival " + nomB),
                    E2eReseau.rcon("tp " + moi + " " + (poste.getX() + 0.5) + " 150 " + (poste.getZ() + 2.5) + " 180 40"),
                    E2eReseau.rcon("tp " + nomB + " " + (bureau.getX() + 0.5) + " 150 " + (bureau.getZ() + 2.5) + " 180 35"),
                    E2eReseau.rcon("role set " + moi + " ingenieur"), E2eReseau.rcon("role set " + nomB + " citoyen"),
                    E2eReseau.rcon("clear " + moi), E2eReseau.rcon("clear " + nomB),
                    E2eReseau.rcon("eco salary set mayor 0"), E2eReseau.rcon("eco salary set engineer 0"),
                    E2eReseau.rcon("give " + moi + " oneforallsurvival:power_station"),
                    E2eReseau.rcon("give " + moi + " oneforallsurvival:antenna"),
                    E2eReseau.rcon("give " + moi + " oneforallsurvival:tester"),
                    E2eReseau.rcon("give " + nomB + " oneforallsurvival:treasury"),
                    E2eReseau.rcon("give " + nomB + " oneforallsurvival:meter"),
                    E2eReseau.rcon("give " + nomB + " minecraft:diamond_pickaxe"),
                    E2eReseau.rcon("eco give " + nomB + " 100 argent de l'essai"),
                    E2eReseau.rcon("setblock " + xyz(dzPosCompteurTiers(o)) + " oneforallsurvival:meter"),
                    E2eReseau.rcon("setblock " + xyz(dzPosDisjoncteur(o)) + " oneforallsurvival:breaker"),
                    E2eReseau.rcon("e2emairie tableau " + xyz(tableau)),
                    E2eReseau.rcon("role mayor set " + nomB));
            journal("scène : " + noteServeur);
        }, () -> dzBloc(mc, tableau, "town_board") && attendu(2.0), 20, null);
        pas("dz-a-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        attendreDrapeau("dz-a-attente-pose", "b_pose", 200);

        // 1. a fonde son fournisseur (poste) et son opérateur (antenne), par leurs panneaux.
        dzPoser(mc, "dz-a-poste", moi, "power_station", poste);
        pas("dz-a-poste-ouvrir", () -> dzOuvrir(mc, poste), () -> dzPosteOuvert(mc) && attendu(1.0), 10, null);
        pas("dz-a-poste-nom", () -> {
            taperEcran(mc, DZ_FOURNISSEUR);
            mc.screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        }, () -> "true".equals(dzFournisseur().get("existe")) && attendu(1.5), 10, "r01-a-poste-fonde");
        dzFermer(mc, "dz-a-poste-ferme");
        dzPoser(mc, "dz-a-antenne", moi, "antenna", antenne);
        pas("dz-a-antenne-ouvrir", () -> dzOuvrir(mc, antenne), () -> dzAntenne(mc) != null && attendu(1.0), 10, null);
        pas("dz-a-antenne-nom", () -> {
            taperEcran(mc, DZ_OPERATEUR);
            mc.screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        }, () -> "true".equals(dzOperateur().get("existe")) && attendu(1.5), 10, "r02-a-antenne-fondee");
        dzFermer(mc, "dz-a-antenne-ferme");

        // b est raccordée comme abonnée : a inscrit son nom sur le compteur posé par b, puis jumelle au testeur.
        pas("dz-a-compteur-devant", () -> dzDevant(moi, compteur, 2, 40), () -> attendu(2.0), 10, null);
        pas("dz-a-inscrire", () -> dzOuvrir(mc, compteur),
                () -> mc.screen instanceof dev.oneforallsurvival.grid.client.SubscriberNameScreen && attendu(1.0), 10,
                null);
        pas("dz-a-inscrit", () -> {
            taperEcran(mc, nomB);
            mc.screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        }, () -> mc.screen == null && attendu(1.0), 10, null);
        pas("dz-a-testeur-devant", () -> dzDevant(moi, poste, 2, 40), () -> attendu(2.0), 10, null);
        pas("dz-a-testeur-poste", () -> {
            if (!tenirDuo(mc, new ResourceLocation("oneforallsurvival", "tester"))) {
                echec("dz-a-testeur-poste", "pas de testeur dans la barre");
            }
            clicBloc(mc, poste, net.minecraft.core.Direction.SOUTH);
        }, () -> dzAvis("power.hold") && attendu(0.5), 10, null);
        pas("dz-a-testeur-devant-compteur", () -> dzDevant(moi, compteur, 2, 40), () -> attendu(1.5), 10, null);
        pas("dz-a-jumeler", () -> clicBloc(mc, compteur, net.minecraft.core.Direction.SOUTH),
                () -> dzAvis("power.paired") && attendu(1.0), 10, "r03-a-jumele");
        pas("dz-a-jumele", () -> {
            viderChat(mc);
            poser("a_jumele");
        }, () -> true, 5, null);
        attendreDrapeau("dz-a-attente-accord", "b_accord", 120);
        pas("dz-a-accepter-devant", () -> dzDevant(moi, poste, 2, 40), () -> attendu(2.0), 10, null);
        pas("dz-a-accepter-ouvrir", () -> dzOuvrir(mc, poste),
                () -> dzPosteOuvert(mc) && dzRang(mc, nomB) >= 0 && attendu(1.0), 10, "r04-a-demande");
        pas("dz-a-accepter", () -> dzBouton(mc, nomB, 0),
                () -> dzFournisseur().getOrDefault("clients", "").contains(nomB + ":ACTIVE") && attendu(1.0), 10, null);
        // L'abonné simulé (état imposé par la console), puis le tarif du fondateur : chez lui, aucun motif.
        pas("dz-a-tiers", () -> journal("tiers : " + E2eReseau.rcon("fournisseurdessai abonner " + DZ_FOURNISSEUR + " "
                        + xyz(dzPosCompteurTiers(o)) + " " + xyz(dzPosDisjoncteur(o)) + " " + DZ_TIERS)),
                () -> dzFournisseur().getOrDefault("clients", "").contains(DZ_TIERS + ":ACTIVE") && attendu(0.5), 10,
                null);
        pas("dz-a-prix", () -> {
            if (dzPoste(mc).layout().reasonField() != null) {
                echec("dz-a-prix", "le fondateur ne doit pas avoir de champ « Motif » chez lui");
            }
            dzEcrire(mc, dzPoste(mc).layout().price().box(), "10");
            dzClic(mc, dzPoste(mc).layout().price().button());
        }, () -> "10".equals(dzFournisseur().get("prixDemain")) && attendu(1.2), 10, null);
        pas("dz-a-abonnement", () -> {
            dzEcrire(mc, dzPoste(mc).layout().subscription().box(), "5");
            dzClic(mc, dzPoste(mc).layout().subscription().button());
        }, () -> attendu(1.5), 10, "r05-a-tarif-regle");
        dzFermer(mc, "dz-a-tarif-ferme");
        pas("dz-a-minuit-1", () -> journal("minuit 1 : " + E2eReseau.rcon("e2etresor horloge frontiere 3")),
                () -> attendu(5.0) && "10".equals(dzFournisseur().get("prix"))
                        && "5".equals(dzFournisseur().get("abonnement")), 30, null);
        pas("dz-a-prix-pose", () -> {
            journal("après minuit 1 : " + dzFournisseur());
            viderChat(mc);
            poser("a_prix");
        }, () -> true, 5, null);

        // 2. La maire abaisse le plafond du courant.
        attendreDrapeau("dz-a-attente-plafond", "b_plafond", 200);
        pas("dz-a-plafond", () -> {}, () -> dzAvis("power.cap_lowered") && attendu(1.5), 15, null);
        dzTchat(mc, "dz-a-plafond-tchat", "r09-a-prevenu-plafond");
        pas("dz-a-plafond-lu", () -> {
            viderChat(mc);
            poser("a_plafond");
        }, () -> true, 5, null);

        // 3. Le forfait réglé par la maire au panneau de l'antenne : a lit le registre.
        attendreDrapeau("dz-a-attente-forfait", "b_forfait", 200);
        pas("dz-a-forfait-avis", () -> {}, () -> dzAvis("operator.tariff_by_mayor") && attendu(1.0), 15, null);
        pas("dz-a-registre-forfait", () -> {
            viderChat(mc);
            mc.player.connection.sendCommand("townhall log");
        }, () -> chatContient(DZ_OPERATEUR, DZ_MOTIF) && attendu(1.5), 10, null);
        dzTchat(mc, "dz-a-registre-tchat", "r13-a-registre-forfait");
        pas("dz-a-forfait-lu", () -> {
            viderChat(mc);
            poser("a_forfait");
        }, () -> true, 5, null);

        // 4. Coupure puis rétablissement de l'abonné simulé.
        attendreDrapeau("dz-a-attente-coupe", "b_coupe", 200);
        pas("dz-a-coupe", () -> {}, () -> dzAvis("townhall.field.cut", "townhall.field.restore") && attendu(1.0), 15,
                null);
        dzTchat(mc, "dz-a-coupe-tchat", "r17-a-prevenu-coupure");
        pas("dz-a-coupe-lu", () -> {
            viderChat(mc);
            poser("a_coupe");
        }, () -> true, 5, null);

        // 5. L'antenne cassée : a est prévenu et lit le tableau de la mairie.
        attendreDrapeau("dz-a-attente-casse", "b_casse", 200);
        pas("dz-a-casse", () -> {}, () -> dzAvis("townhall.field.break_antenna") && attendu(1.0), 15, null);
        pas("dz-a-tableau-devant", () -> {
            mainVide(mc);
            dzDevant(moi, tableau, 3, -8);
        }, () -> attendu(2.5), 10, null);
        pas("dz-a-tableau", () -> {
            viderChat(mc);
            mainVide(mc);
            clicBloc(mc, tableau, net.minecraft.core.Direction.SOUTH);
        }, () -> chatContient("Sur le terrain", "antenne") && attendu(1.5), 10, null);
        pas("dz-a-tableau-lu", () -> journal("tableau de la mairie : " + String.join(" / ", TEXTES_RECUS)
                .replace('\n', '/')), () -> true, 5, null);
        dzTchat(mc, "dz-a-tableau-tchat", "r20-a-tableau-sur-le-terrain");
        pas("dz-a-casse-lue", () -> {
            viderChat(mc);
            poser("a_casse");
        }, () -> true, 5, null);

        // 6. Le fournisseur passe à la maire, puis revient.
        attendreDrapeau("dz-a-attente-chef", "b_chef", 200);
        pas("dz-a-perdu", () -> {}, () -> dzAvis("power.owner_lost") && attendu(1.0), 15, null);
        pas("dz-a-perdu-lu", () -> poser("a_chef"), () -> true, 5, null);
        attendreDrapeau("dz-a-attente-rendu", "b_rendu", 200);
        pas("dz-a-rendu", () -> {}, () -> dzAvis("power.owner_new") && attendu(1.0), 15, null);
        dzTchat(mc, "dz-a-rendu-tchat", "r23-a-deux-avis-de-responsable");
        pas("dz-a-rendu-lu", () -> {
            viderChat(mc);
            poser("a_rendu");
        }, () -> true, 5, null);

        // 7. Minuit : le prix est ramené au plafond.
        attendreDrapeau("dz-a-attente-minuit", "b_minuit", 200);
        pas("dz-a-minuit", () -> {}, () -> dzAvis("power.price_capped") && attendu(1.0), 15, null);
        dzTchat(mc, "dz-a-minuit-tchat", "r25-a-prix-ramene");
        pas("dz-a-minuit-lu", () -> {
            viderChat(mc);
            poser("a_minuit");
        }, () -> true, 5, null);

        // 8. Suppression de l'opérateur (a présent), puis du fournisseur (a absent).
        attendreDrapeau("dz-a-attente-op", "b_op", 200);
        pas("dz-a-op", () -> {}, () -> dzAvis("operator.removed_founder")
                && chatContient(DZ_OPERATEUR, DZ_MOTIF) && attendu(1.0), 15, null);
        dzTchat(mc, "dz-a-op-tchat", "r28-a-operateur-supprime");
        long[] avant = new long[1];
        pas("dz-a-depart", () -> {
            avant[0] = valeurMairie(mc);
            journal("avant de partir, a porte " + avant[0] + " ; serveur " + etatBureau(moi) + " ; fournisseur "
                    + dzFournisseur());
            horsLigneVoulu = true;
            poser("a_parti");
            mc.tell(() -> {
                if (mc.level != null) {
                    mc.level.disconnect();
                }
                mc.clearLevel(new GenericDirtMessageScreen(Component.translatable("menu.savingLevel")));
                mc.setScreen(new TitleScreen());
            });
        }, () -> mc.level == null && attendu(2.0), 20, null);
        attendreDrapeau("dz-a-attente-fo", "b_fo", 200);
        pas("dz-a-reconnexion", () -> {
            viderChat(mc);
            mc.tell(() -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(SERVEUR),
                    new ServerData("Lost Island (essai du téléphone)", SERVEUR, false), false));
        }, () -> mc.player != null && mc.level != null && mc.screen == null && mc.levelRenderer.hasRenderedAllChunks()
                && attendu(4.0), 90, null);
        pas("dz-a-revenu", () -> horsLigneVoulu = false, () -> true, 1, null);
        pas("dz-a-caisse-recue", () -> {}, () -> dzAvis("power.supplier_removed_founder")
                && valeurMairie(mc) == avant[0] + 5L && attendu(1.0), 15, null);
        pas("dz-a-caisse-lue", () -> journal("de retour, a porte " + valeurMairie(mc) + " (avant : " + avant[0] + ")"),
                () -> true, 5, null);
        dzTchat(mc, "dz-a-retour-tchat", "r31-a-fournisseur-supprime-au-retour");
        pas("dz-a-revenu-pose", () -> poser("a_revenu"), () -> true, 5, null);

        // 9. a se voit refuser le bureau.
        attendreDrapeau("dz-a-attente-libre", "b_libre", 200);
        // À côté de b, qui se tient devant le bureau : au même endroit, l'image serait prise de l'intérieur de son corps.
        pas("dz-a-bureau-devant", () -> E2eReseau.rcon("tp " + moi + " " + (bureau.getX() + 2.0) + " 150 "
                + (bureau.getZ() + 2.5) + " 145 35"), () -> attendu(2.0), 10, null);
        pas("dz-a-refus", () -> {
            BARRES_RECUES.clear();
            dzOuvrir(mc, bureau);
        }, () -> barreRecue("message.oneforallsurvival.treasury.open_denied") && mc.screen == null && attendu(0.8), 10,
                "r32-a-bureau-refuse");
        pas("dz-a-refus-pose", () -> poser("a_refus"), () -> true, 5, null);
    }

    // --- b : Maëlle, la maire --------------------------------------------------------------------------------------

    private static void dzMaire(Minecraft mc, String moi, String nomA, BlockPos o) {
        BlockPos poste = o;
        BlockPos antenne = dzPosAntenne(o);
        BlockPos bureau = dzPosBureau(o);
        BlockPos compteur = dzPosCompteur(o);
        attendreDrapeau("dz-b-attente-scene", "a_scene", 300);
        dzPoser(mc, "dz-b-bureau", moi, "treasury", bureau);
        dzPoser(mc, "dz-b-compteur", moi, "meter", compteur);
        pas("dz-b-pose", () -> {
            viderChat(mc);
            poser("b_pose");
        }, () -> true, 5, null);

        // 1. L'accord, par le lien du tchat.
        attendreDrapeau("dz-b-attente-jumele", "a_jumele", 200);
        pas("dz-b-tchat", () -> mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen("")), () -> attendu(1.0), 5,
                "r04-b-demande-de-raccordement");
        pas("dz-b-accord", () -> {
            var chat = mc.gui.getChat();
            for (int y = mc.getWindow().getGuiScaledHeight() - 20; y > 20; y--) {
                for (int x = 2; x < 340; x += 2) {
                    var style = chat.getClickedComponentStyleAt(x, y);
                    if (style != null && style.getClickEvent() != null
                            && style.getClickEvent().getValue().startsWith("/power consent")) {
                        journal("lien d'accord cliqué en " + x + " " + y);
                        mc.screen.mouseClicked(x, y, 0);
                        return;
                    }
                }
            }
            echec("dz-b-accord", "lien d'accord introuvable au tchat");
        }, () -> dzFournisseur().getOrDefault("clients", "").contains(moi + ":AWAITING_ACCEPT") && attendu(0.8), 10, null);
        pas("dz-b-tchat-ferme", () -> mc.setScreen(null), () -> attendu(0.8), 5, null);
        pas("dz-b-accord-pose", () -> poser("b_accord"), () -> true, 5, null);

        // 2. Le plafond du courant, depuis l'onglet Réseaux.
        attendreDrapeau("dz-b-attente-prix", "a_prix", 200);
        dzBureau(mc, "dz-b-plafond", moi, bureau, "r06-b-reseaux-avant");
        pas("dz-b-plafond-saisie", () -> clicElement(mc, "cap.power"), () -> saisie(mc) && attendu(0.8), 5, null);
        pas("dz-b-plafond-saisi", () -> saisir(mc, "value", "3", "reason", DZ_MOTIF),
                () -> confirmation(mc) && attendu(0.8), 5, "r07-b-plafond-confirmation");
        pas("dz-b-plafond-fixe", () -> accepterConfirmation(mc),
                () -> "3".equals(dzFournisseur().get("plafondDemain")) && element(mc, "cap.power") && attendu(2.0), 10,
                "r08-b-reseaux-prix-de-demain");
        dzFermer(mc, "dz-b-plafond-ferme");
        pas("dz-b-plafond-pose", () -> poser("b_plafond"), () -> true, 5, null);

        // 3. Le forfait, au panneau de l'antenne de a : sans motif puis avec.
        attendreDrapeau("dz-b-attente-plafond-lu", "a_plafond", 200);
        pas("dz-b-antenne-devant", () -> dzDevant(moi, antenne, 2, 30), () -> attendu(2.0), 10, null);
        pas("dz-b-antenne-ouvrir", () -> dzOuvrir(mc, antenne), () -> dzAntenne(mc) != null && attendu(1.0), 10, null);
        String[] forfaitAvant = new String[1];
        pas("dz-b-onglet-tarif", () -> {
            forfaitAvant[0] = dzOperateur().get("tarifDemain");
            dzClicAntenne(mc, dzAntenne(mc).centreOf(OperatorPanelLayout.Tab.TARIFF, null, ""));
        }, () -> dzAntenne(mc).tab() == OperatorPanelLayout.Tab.TARIFF && dzChamps(mc).size() == 2 && attendu(0.8), 10,
                null);
        pas("dz-b-forfait-sans-motif", () -> {
            dzClicAntenne(mc, dzAntenne(mc).centreOf(null, null, ""));
            taperEcran(mc, "7");
            dzClicAntenne(mc, dzAntenne(mc).centreOf(null, OperatorActionPacket.Action.SET_TARIFF, ""));
        }, () -> attendu(2.0), 10, "r10-b-forfait-sans-motif");
        pas("dz-b-forfait-refuse", () -> {
            String lu = dzOperateur().get("tarifDemain");
            journal("forfait après « Fixer » sans motif : " + forfaitAvant[0] + " -> " + lu);
            if (!forfaitAvant[0].equals(lu) || "7".equals(lu)) {
                echec("dz-b-forfait-refuse", "le forfait a bougé sans motif : " + lu);
            }
        }, () -> true, 5, null);
        pas("dz-b-forfait-motif", () -> {
            var motif = dzChamps(mc).get(0);
            dzClic(mc, motif.getX() + motif.getWidth() / 2.0, motif.getY() + 4);
            taperEcran(mc, DZ_MOTIF);
        }, () -> attendu(1.0), 5, "r11-b-forfait-motif-ecrit");
        pas("dz-b-forfait-fixe", () -> dzClicAntenne(mc,
                        dzAntenne(mc).centreOf(null, OperatorActionPacket.Action.SET_TARIFF, "")),
                () -> "7".equals(dzOperateur().get("tarifDemain")) && attendu(1.5), 10, "r12-b-forfait-regle");
        dzFermer(mc, "dz-b-antenne-ferme");
        pas("dz-b-forfait-pose", () -> poser("b_forfait"), () -> true, 5, null);

        // 4. Couper puis rétablir l'abonné simulé, au poste de a.
        attendreDrapeau("dz-b-attente-forfait-lu", "a_forfait", 200);
        pas("dz-b-poste-devant", () -> dzDevant(moi, poste, 2, 40), () -> attendu(2.0), 10, null);
        pas("dz-b-poste-ouvrir", () -> dzOuvrir(mc, poste),
                () -> dzPosteOuvert(mc) && dzRang(mc, DZ_TIERS) >= 0 && dzPoste(mc).layout().reasonField() != null
                        && attendu(1.0), 10, "r14-b-poste-motif-vide");
        pas("dz-b-couper-sans-motif", () -> dzBouton(mc, DZ_TIERS, 0), () -> attendu(2.0), 10, null);
        pas("dz-b-pas-coupe", () -> {
            String lu = dzFournisseur().get("clients");
            journal("clients après « Couper » sans motif : " + lu);
            if (!lu.contains(DZ_TIERS + ":ACTIVE:false")) {
                echec("dz-b-pas-coupe", "coupé sans motif : " + lu);
            }
        }, () -> true, 5, null);
        pas("dz-b-motif", () -> dzEcrire(mc, dzPoste(mc).layout().reasonField(), DZ_MOTIF), () -> attendu(0.8), 5, null);
        pas("dz-b-couper", () -> dzBouton(mc, DZ_TIERS, 0),
                () -> dzCoupe(mc, DZ_TIERS, true) && dzFournisseur().get("clients").contains(DZ_TIERS + ":ACTIVE:true")
                        && !dzDisjoncteurFerme(mc, dzPosDisjoncteur(o)) && attendu(1.5), 10, "r15-b-coupe");
        pas("dz-b-retablir", () -> dzBouton(mc, DZ_TIERS, 0),
                () -> dzCoupe(mc, DZ_TIERS, false)
                        && dzFournisseur().get("clients").contains(DZ_TIERS + ":ACTIVE:false")
                        && dzDisjoncteurFerme(mc, dzPosDisjoncteur(o)) && attendu(1.5), 10, "r16-b-retabli");
        dzFermer(mc, "dz-b-poste-ferme");
        pas("dz-b-coupe-pose", () -> poser("b_coupe"), () -> true, 5, null);

        // 5. Casser l'antenne de a, accroupie, à la pioche (clic gauche tenu).
        attendreDrapeau("dz-b-attente-coupe-lue", "a_coupe", 200);
        pas("dz-b-casse-devant", () -> dzDevant(moi, antenne, 2, 30), () -> attendu(2.5), 10, null);
        pas("dz-b-casse-tenir", () -> {
            if (!tenirDuo(mc, new ResourceLocation("minecraft", "diamond_pickaxe"))) {
                echec("dz-b-casse-tenir", "pas de pioche dans la barre");
            }
        }, () -> attendu(1.0), 5, "r18-b-devant-l-antenne");
        long[] tic = {-1L};
        pas("dz-b-casser", () -> {
            // Sous un écran vide : sans souris prise, le jeu annule à chaque tic un minage tenu.
            mc.setScreen(new Screen(Component.empty()) {});
            mc.options.keyShift.setDown(true);
            tic[0] = -1L;
        }, () -> {
            if (dzBloc(mc, antenne, "antenna")) {
                long t = mc.level.getGameTime();
                if (t != tic[0]) {
                    if (tic[0] < 0L) {
                        mc.gameMode.startDestroyBlock(antenne, net.minecraft.core.Direction.SOUTH);
                    } else {
                        mc.gameMode.continueDestroyBlock(antenne, net.minecraft.core.Direction.SOUTH);
                    }
                    mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                    tic[0] = t;
                }
                return false;
            }
            return attendu(3.0);
        }, 30, null);
        pas("dz-b-cassee", () -> {
            mc.options.keyShift.setDown(false);
            mc.setScreen(null);
        }, () -> !dzBloc(mc, antenne, "antenna") && attendu(1.5), 5, "r19-b-antenne-cassee");
        pas("dz-b-casse-pose", () -> poser("b_casse"), () -> true, 5, null);

        // 6. Le fournisseur passe à la maire, puis est rendu à a.
        attendreDrapeau("dz-b-attente-casse-lue", "a_casse", 200);
        dzBureau(mc, "dz-b-chef", moi, bureau, null);
        pas("dz-b-chef-saisie", () -> clicElement(mc, "owner.0"), () -> saisie(mc) && attendu(0.8), 5, null);
        pas("dz-b-chef-saisi", () -> saisir(mc, "name", moi, "reason", DZ_MOTIF),
                () -> confirmation(mc) && attendu(0.8), 5, "r21-b-responsable-confirmation");
        pas("dz-b-chef-fait", () -> accepterConfirmation(mc),
                () -> moi.equals(dzFournisseur().get("fondateur")) && element(mc, "owner.0") && attendu(1.5), 10,
                "r22-b-responsable-change");
        pas("dz-b-chef-pose", () -> poser("b_chef"), () -> true, 5, null);
        attendreDrapeau("dz-b-attente-chef-lu", "a_chef", 200);
        pas("dz-b-rendre-saisie", () -> clicElement(mc, "owner.0"), () -> saisie(mc) && attendu(0.8), 5, null);
        pas("dz-b-rendre-saisi", () -> saisir(mc, "name", nomA, "reason", DZ_MOTIF),
                () -> confirmation(mc) && attendu(0.8), 5, null);
        pas("dz-b-rendu-fait", () -> accepterConfirmation(mc),
                () -> nomA.equals(dzFournisseur().get("fondateur")) && attendu(1.5), 10, null);
        dzFermer(mc, "dz-b-rendre-ferme");
        pas("dz-b-rendu-pose", () -> poser("b_rendu"), () -> true, 5, null);

        // 7. Minuit : le prix ramené au plafond, la cliente prévenue et prélevée de son abonnement.
        attendreDrapeau("dz-b-attente-rendu-lu", "a_rendu", 200);
        long[] avant = new long[1];
        pas("dz-b-minuit", () -> {
            viderChat(mc);
            avant[0] = valeurMairie(mc);
            journal("minuit 2 : " + E2eReseau.rcon("e2etresor horloge frontiere 3"));
        }, () -> attendu(5.0) && "3".equals(dzFournisseur().get("prix")) && dzAvis("power.tariff")
                && valeurMairie(mc) == avant[0] - 5L && "5".equals(dzFournisseur().get("caisse")), 30, null);
        pas("dz-b-minuit-lu", () -> journal("après minuit 2 : " + dzFournisseur() + " ; b porte " + valeurMairie(mc)
                + " (avant " + avant[0] + ")"), () -> true, 5, null);
        dzTchat(mc, "dz-b-minuit-tchat", "r24-b-prevenue-du-tarif");
        dzBureau(mc, "dz-b-apres-minuit", moi, bureau, "r26-b-reseaux-au-plafond");
        pas("dz-b-minuit-pose", () -> poser("b_minuit"), () -> true, 5, null);

        // 8. Suppression de l'opérateur (a présent), puis du fournisseur (a absent), en deux temps.
        attendreDrapeau("dz-b-attente-minuit-lu", "a_minuit", 200);
        pas("dz-b-op-motif", () -> clicElement(mc, "remove.1"), () -> saisie(mc) && attendu(0.8), 5, null);
        pas("dz-b-op-confirmation", () -> saisir(mc, "reason", DZ_MOTIF), () -> confirmation(mc) && attendu(1.0), 10,
                "r27-b-suppression-operateur");
        pas("dz-b-op-supprime", () -> accepterConfirmation(mc),
                () -> "false".equals(dzOperateur().get("existe")) && element(mc, "remove.0") && attendu(1.5), 10, null);
        pas("dz-b-op-pose", () -> poser("b_op"), () -> true, 5, null);
        attendreDrapeau("dz-b-attente-parti", "a_parti", 200);
        pas("dz-b-a-absent", () -> {}, () -> "false".equals(etatBureau(nomA).get("present")) && attendu(1.0), 30, null);
        pas("dz-b-fo-motif", () -> clicElement(mc, "remove.0"), () -> saisie(mc) && attendu(0.8), 5, null);
        pas("dz-b-fo-confirmation", () -> saisir(mc, "reason", DZ_MOTIF), () -> confirmation(mc) && attendu(1.0), 10,
                "r29-b-suppression-fournisseur");
        pas("dz-b-fo-supprime", () -> accepterConfirmation(mc),
                () -> "false".equals(dzFournisseur().get("existe")) && attendu(2.0), 10, "r30-b-reseaux-vides");
        pas("dz-b-fo-lu", () -> journal("a absent après la suppression : " + etatBureau(nomA)), () -> true, 5, null);
        dzFermer(mc, "dz-b-fo-ferme");
        pas("dz-b-fo-pose", () -> poser("b_fo"), () -> true, 5, null);
        attendreDrapeau("dz-b-attente-revenu", "a_revenu", 200);
        long[] libre = new long[1];
        pas("dz-b-minuit-3", () -> {
            viderChat(mc);
            libre[0] = valeurMairie(mc);
            journal("minuit 3 : " + E2eReseau.rcon("e2etresor horloge frontiere 3"));
        }, () -> attendu(8.0), 20, null);
        pas("dz-b-libre", () -> {
            journal("après le minuit suivant, b porte " + valeurMairie(mc) + " (avant " + libre[0] + "), avis " + CHAT_RECU);
            if (valeurMairie(mc) != libre[0] || CHAT_RECU.stream().anyMatch(c -> c.contains(".debit."))) {
                echec("dz-b-libre", "b a encore payé : " + valeurMairie(mc) + " / " + libre[0]);
            }
            poser("b_libre");
        }, () -> true, 5, null);

        // 9. Le grade retiré par l'équipe : le bureau ouvert se ferme et ne se rouvre plus.
        attendreDrapeau("dz-b-attente-refus", "a_refus", 200);
        dzBureau(mc, "dz-b-fin", moi, bureau, null);
        pas("dz-b-grade-retire", () -> journal("grade : " + E2eReseau.rcon("role mayor remove")),
                () -> mc.screen == null && attendu(1.5), 10, "r33-b-ecran-ferme");
        pas("dz-b-refus", () -> {
            BARRES_RECUES.clear();
            dzOuvrir(mc, bureau);
        }, () -> barreRecue("message.oneforallsurvival.treasury.open_denied") && mc.screen == null && attendu(0.8), 10,
                "r34-b-refus");
    }

    // --- Mode duo-cambriolage (lot P5) -----------------------------------------------------------------------------

    private static final BlockPos CB = new BlockPos(500, 150, -1500);

    private static BlockPos cb(int x, int y, int z) {
        return CB.offset(x, y, z);
    }

    private static void cbTp(String nom, double x, double z, double lacet) {
        E2eReseau.rcon("tp " + nom + " " + (CB.getX() + x) + " 150 " + (CB.getZ() + z) + " " + lacet + " 20");
    }

    private static Map<String, String> cbEtat(BlockPos pos) {
        return rconLu("e2epolice5 etat " + xyz(pos));
    }

    private static Map<String, String> cbAlertes() {
        return rconLu("e2epolice5 alertes");
    }

    /**
     * Mode {@code duo-cambriolage} (lot P5, tâche 7), serveur dédié avec le pack : a (Robin, citoyen) est le cambrioleur,
     * b (Maëlle, policière) est propriétaire d'une boutique (un coffre sous serrure, un transmetteur d'alarme « Boutique »,
     * un enregistreur de passage, une plaque de pression). a coupe le courant, crochète le coffre (le transmetteur est
     * muet, l'enregistreur ne note rien), remet le courant ; b lit le trou à l'enregistreur et constate la serrure forcée.
     * Puis a marche sur la plaque : le transmetteur sonne, b voit l'alerte. a ressort et rentre sous une citrouille :
     * « Inconnu masqué ». Enfin a siffle ; b répond.
     *
     * <p><b>La coupure de courant est simulée</b> : un alimentateur d'essai du serveur ({@code e2epolice5 courant}) remplit
     * la réserve des deux machines et la coupe ; le disjoncteur, le compteur et le réseau réels ne sont pas dans ce banc.
     */
    private static void composerDuoCambriolage(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        BlockPos coffre = cb(3, 0, 0);
        BlockPos alarme = cb(4, 0, 0);
        BlockPos plaque = cb(5, 0, 0);
        BlockPos enregistreur = cb(1, 0, 1);
        pas("cb-pret", () -> {
            journal("duo-cambriolage : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("cb-attente-b", "b_pret", 400);
            // Zone chargée avant le sol (voir le mode duo-enquete).
            pas("cb-scene-charge", () -> journal("zone chargée : " + E2eReseau.rcon("forceload add " + (CB.getX() - 10) + " "
                    + (CB.getZ() - 10) + " " + (CB.getX() + 13) + " " + (CB.getZ() + 10))), () -> attendu(4.0), 10, null);
            pas("cb-scene", () -> {
                int x = CB.getX();
                int z = CB.getZ();
                List<String> commandes = List.of("deop " + nomA, "deop " + nomB, "gamerule doMobSpawning false",
                        "gamerule doDaylightCycle false", "time set noon", "weather clear",
                        "setworldspawn " + (x + 3000) + " 150 " + z,
                        "fill " + (x - 9) + " 149 " + (z - 9) + " " + (x + 12) + " 149 " + (z + 9) + " minecraft:smooth_stone",
                        "fill " + (x - 9) + " 150 " + (z - 9) + " " + (x + 12) + " 155 " + (z + 9) + " minecraft:air",
                        "setblock " + xyz(coffre) + " minecraft:chest[facing=west]",
                        "role set " + nomA + " citoyen", "role set " + nomB + " policier", "clear " + nomA, "clear " + nomB,
                        "gamemode survival " + nomA, "gamemode survival " + nomB,
                        "item replace entity " + nomA + " hotbar.0 with oneforallsurvival:lockpick 16",
                        "item replace entity " + nomA + " hotbar.1 with oneforallsurvival:whistle",
                        "item replace entity " + nomB + " hotbar.0 with oneforallsurvival:lock 4",
                        "e2eserrure tirages 0",
                        "e2epolice5 effacer",
                        "e2epolice5 alarme " + xyz(alarme) + " " + nomB + " Boutique",
                        "e2epolice5 enregistreur " + xyz(enregistreur) + " " + nomB,
                        "setblock " + xyz(plaque) + " minecraft:stone_pressure_plate",
                        "e2epolice5 courant " + xyz(alarme) + " on", "e2epolice5 courant " + xyz(enregistreur) + " on");
                for (String c : commandes) {
                    journal("scène : " + c + " -> " + E2eReseau.rcon(c));
                }
                cbTp(nomA, -5.5, 0.5, -90);
                cbTp(nomB, -3.5, 3.5, -90);
            }, () -> attendu(3.0), 30, null);
            pas("cb-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        } else {
            attendreDrapeau("cb-attente-scene", "a_scene", 400);
        }
        releveDuo("duo-protocole", "e2etel protocole", PROTOCOLE_DU_BANC);

        // 1. b pose sa serrure sur le coffre. a attend.
        if (DUO_A) {
            attendreDrapeau("cb-a-attente-serrure", "b_serrure", 200);
        } else {
            pas("cb-b-vers-coffre", () -> {
                cbTp(nomB, 1.5, 0.5, -90);
                viderChat(mc);
            }, () -> attendu(1.5), 6, null);
            srClic(mc, "cb-b-serrure", "lock", Vec3.atCenterOf(coffre).add(-0.4, 0.2, 0),
                    () -> "true".equals(srSerrure(coffre).get("posee")), "cb01-b-serrure-du-coffre");
            pas("cb-b-recule", () -> {
                cbTp(nomB, -3.5, 3.5, -60);
                poser("b_serrure");
            }, () -> true, 5, null);
        }

        // 2. a coupe le courant, entre dans la zone et crochète : l'alarme est muette, l'enregistreur ne note rien.
        if (DUO_A) {
            pas("cb-a-coupe", () -> {
                journal("coupure simulée : " + E2eReseau.rcon("e2epolice5 courant " + xyz(alarme) + " off") + " "
                        + E2eReseau.rcon("e2epolice5 courant " + xyz(enregistreur) + " off"));
                cbTp(nomA, 1.5, 0.5, -90);
                viderChat(mc);
            }, () -> "false".equals(cbEtat(alarme).get("sous")) && attendu(1.5), 10, "cb02-a-courant-coupe");
            srCrocheter(mc, "cb-a-crochet", Vec3.atCenterOf(coffre).add(-0.4, 0.2, 0),
                    () -> "true".equals(srSerrure(coffre).get("forcee")), "cb03-a-crochetage", "cb04-a-coffre-force");
            pas("cb-a-muet", () -> journal("après le crochetage, courant coupé : alertes " + cbAlertes()),
                    () -> "0".equals(cbAlertes().get("n")) && attendu(1.0), 10, null);
            // Le coffre crocheté s'est ouvert devant a : on le referme, sinon le clic droit du sifflet tomberait dans le coffre.
            pas("cb-a-trou", () -> fermerEcran(mc), () -> attendu(11.0), 20, null);
            pas("cb-a-courant", () -> {
                journal("courant rendu : " + E2eReseau.rcon("e2epolice5 courant " + xyz(alarme) + " on") + " "
                        + E2eReseau.rcon("e2epolice5 courant " + xyz(enregistreur) + " on"));
                poser("a_courant");
            }, () -> "RUNNING".equals(cbEtat(enregistreur).get("etat")) && attendu(1.5), 10, null);
        } else {
            attendreDrapeau("cb-b-attente-courant", "a_courant", 300);
            // 3. b lit le trou et constate la serrure forcée.
            pas("cb-b-bilan", () -> {
                Map<String, String> r = cbEtat(enregistreur);
                journal("enregistreur : " + r + " ; alertes " + cbAlertes() + " ; serrure " + srSerrure(coffre));
                // b (le policier) est lui-même passé dans la zone en posant sa serrure : le registre le note, c'est voulu.
                // Ce qui compte : le cambrioleur, lui, n'y figure pas, puisque le courant était coupé.
                if (!"1".equals(r.get("trous")) || String.valueOf(r.get("noms")).contains(nomA)
                        || !"0".equals(cbAlertes().get("n")) || !"true".equals(srSerrure(coffre).get("forcee"))) {
                    echec("cb-b-bilan", "trou, entrées, alertes ou serrure : " + r);
                }
                cbTp(nomB, -1.5, 3.5, -60);
                mainVide(mc);
            }, () -> attendu(1.5), 8, null);
            srClic(mc, "cb-b-lit-le-trou", null, Vec3.atCenterOf(enregistreur).add(-0.4, 0, 0),
                    () -> mc.screen instanceof dev.oneforallsurvival.police.recorder.client.RecorderScreen,
                    "cb05-b-le-trou-au-registre");
            pas("cb-b-ferme", () -> fermerEcran(mc), () -> attendu(0.8), 5, null);
            pas("cb-b-constate", () -> {
                // à 3,5 blocs : à 1,5 le coffre remplissait tout l'écran (image cb06 du 16/12, un aplat brun)
                cbTp(nomB, -0.5, 0.5, -90);
                viserPoint(mc, Vec3.atCenterOf(coffre).add(-0.4, 0.2, 0));
            }, () -> attendu(1.5), 6, "cb06-b-serrure-forcee-constatee");
            pas("cb-b-recule-2", () -> cbTp(nomB, -3.5, 3.5, -60), () -> attendu(1.0), 5, null);
        }
        if (DUO_A) {
            attendreDrapeau("cb-a-attente-constat", "b_constate", 200);
        } else {
            pas("cb-b-constat-pose", () -> poser("b_constate"), () -> true, 5, null);
        }

        // 4. Le courant est revenu : a marche sur la plaque, le transmetteur sonne, b voit l'alerte.
        if (DUO_A) {
            pas("cb-a-plaque", () -> cbTp(nomA, 5.5, 0.5, 90), () -> "1".equals(cbAlertes().get("n"))
                    && attendu(2.0), 15, "cb07-a-la-plaque");
            pas("cb-a-plaque-lue", () -> {
                journal("alerte : " + cbAlertes());
                poser("a_plaque");
            }, () -> true, 5, null);
            attendreDrapeau("cb-a-attente-alerte", "b_alerte", 200);
        } else {
            attendreDrapeau("cb-b-attente-plaque", "a_plaque", 200);
            pas("cb-b-alerte", () -> {}, () -> messageRecu("message.oneforallsurvival.alert.line.alarm") && attendu(2.0), 15,
                    "cb08-b-alerte-et-repere");
            pas("cb-b-alerte-lue", () -> {
                journal("alerte vue par b : " + cbAlertes());
                poser("b_alerte");
            }, () -> true, 5, null);
        }

        // 5. a ressort, met une citrouille, rentre : « Inconnu masqué » ; b relit le registre.
        if (DUO_A) {
            pas("cb-a-ressort", () -> {
                cbTp(nomA, -5.5, 0.5, -90);
                E2eReseau.rcon("item replace entity " + nomA + " armor.head with minecraft:carved_pumpkin");
            }, () -> attendu(2.0), 6, null);
            pas("cb-a-rentre", () -> cbTp(nomA, 1.5, 0.5, -90), () -> "1".equals(cbEtat(enregistreur).get("masques"))
                    && attendu(1.5), 15, "cb09-a-sous-la-citrouille");
            pas("cb-a-masque", () -> {
                journal("registre : " + cbEtat(enregistreur));
                poser("a_masque");
            }, () -> true, 5, null);
            attendreDrapeau("cb-a-attente-lu", "b_lu", 200);
        } else {
            attendreDrapeau("cb-b-attente-masque", "a_masque", 200);
            pas("cb-b-vers-registre", () -> {
                cbTp(nomB, -1.5, 3.5, -60);
                mainVide(mc);
            }, () -> attendu(1.5), 8, null);
            srClic(mc, "cb-b-lit-masque", null, Vec3.atCenterOf(enregistreur).add(-0.4, 0, 0),
                    () -> mc.screen instanceof dev.oneforallsurvival.police.recorder.client.RecorderScreen,
                    "cb10-b-inconnu-masque");
            pas("cb-b-lu", () -> {
                fermerEcran(mc);
                poser("b_lu");
            }, () -> true, 5, null);
        }

        // 6. a siffle ; b lit l'appel et répond (la commande du bouton [Répondre]).
        if (DUO_A) {
            pas("cb-a-siffle-viser", () -> {
                E2eReseau.rcon("item replace entity " + nomA + " armor.head with minecraft:air");
                E2eReseau.rcon("e2epolice5 effacer");
                // a regarde vers l'ouest (le coffre derrière lui : un clic droit sur lui l'ouvrirait au lieu de siffler) et b
                // s'éloigne à plus de 6 blocs : à moins, le policier prendrait l'alerte tout seul à l'arrivée.
                cbTp(nomA, -5.5, 0.5, 90);
                cbTp(nomB, 9.5, 0.5, 90);
                srTenir(mc, "cb-a-siffle-viser", "whistle");
            }, () -> attendu(1.5), 6, null);
            pas("cb-a-siffle", () -> clicDroitDuo(mc), () -> "1".equals(cbAlertes().get("n")) && attendu(1.5), 10,
                    "cb11-a-siffle");
            pas("cb-a-siffle-pose", () -> poser("a_siffle"), () -> true, 5, null);
            attendreDrapeau("cb-a-attente-repondu", "b_repondu", 200);
            pas("cb-a-cloture", () -> journal("alertes après la réponse : " + cbAlertes()),
                    () -> "0".equals(cbAlertes().get("n")) && attendu(1.0), 10, null);
        } else {
            attendreDrapeau("cb-b-attente-siffle", "a_siffle", 200);
            pas("cb-b-appel", () -> {}, () -> messageRecu("message.oneforallsurvival.alert.line.whistle") && attendu(2.0), 15,
                    "cb12-b-lit-l-appel");
            pas("cb-b-repond", () -> mc.player.connection.sendCommand("police alert respond"),
                    () -> messageRecu("message.oneforallsurvival.alert.taken_you") && attendu(1.5), 10, null);
            pas("cb-b-repondu", () -> poser("b_repondu"), () -> true, 5, null);
        }
        pas("cb-fin", () -> {
            mc.options.keyUse.setDown(false);
            mc.options.keyShift.setDown(false);
            if (DUO_A) {
                journal("rangement : " + E2eReseau.rcon("e2epolice5 ranger"));
            }
            poser(ROLE + "_fin");
        }, () -> true, 5, null);
        attendreDrapeau("cb-attente-fin-autre", autreRole() + "_fin", 400);
    }

    // --- Mode duo-enquete (lot P4) ---------------------------------------------------------------------------------

    private static final BlockPos EQ = new BlockPos(700, 150, -700);
    private static final String EQ_VICTIME = "Victime";

    private static void eqTp(String nom, double x, double z, double lacet) {
        E2eReseau.rcon("tp " + nom + " " + (EQ.getX() + x) + " 150 " + (EQ.getZ() + z) + " " + lacet + " 20");
    }

    @Nullable
    private static net.minecraft.world.entity.player.Player eqVictime(Minecraft mc) {
        for (net.minecraft.world.entity.player.Player p : mc.level.players()) {
            if (EQ_VICTIME.equals(p.getGameProfile().getName())) {
                return p;
            }
        }
        return null;
    }

    private static Map<String, String> eqPreuves(String nom) {
        return rconLu("e2epolice preuves " + nom);
    }

    /** Le nom de l'agresseur d'essai ne doit apparaître dans aucun texte que ce client a reçu ni lu. */
    private static void eqSansNom(String ou, String texte) {
        if (texte.toLowerCase(java.util.Locale.ROOT).contains("agresseur")) {
            echec(ou, "le nom de l'agresseur apparaît : " + texte);
        }
    }

    private static void composerDuoEnquete(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        pas("en-pret", () -> {
            journal("duo-enquete : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("en-attente-b", "b_pret", 400);
            // La zone de la scène est chargée avant de poser le sol : sinon le « fill » répond « That position is not
            // loaded », et les joueurs, téléportés dans le vide, sont renvoyés pour vol (passe intégrée du 16/12).
            pas("en-scene-charge", () -> journal("zone chargée : " + E2eReseau.rcon("forceload add " + (EQ.getX() - 9) + " "
                    + (EQ.getZ() - 9) + " " + (EQ.getX() + 15) + " " + (EQ.getZ() + 9))), () -> attendu(4.0), 10, null);
            pas("en-scene", () -> {
                int x = EQ.getX();
                int z = EQ.getZ();
                List<String> commandes = List.of("deop " + nomA, "deop " + nomB, "difficulty peaceful",
                        "gamerule naturalRegeneration false", "gamerule doMobSpawning false", "time set noon",
                        "weather clear", "setworldspawn " + (x + 3000) + " 150 " + z, "e2eaterre ranger",
                        "e2epolice purge-taches",
                        "fill " + (x - 8) + " 149 " + (z - 8) + " " + (x + 14) + " 149 " + (z + 8) + " minecraft:smooth_stone",
                        "fill " + (x - 8) + " 150 " + (z - 8) + " " + (x + 14) + " 155 " + (z + 8) + " minecraft:air",
                        "role set " + nomA + " policier", "role set " + nomB + " medecin",
                        "clear " + nomA, "clear " + nomB, "gamemode survival " + nomA, "gamemode survival " + nomB,
                        "give " + nomA + " oneforallsurvival:swab 4",
                        "item replace entity " + nomA + " weapon.offhand with oneforallsurvival:uv_lamp{energy:3000}",
                        "give " + nomB + " hospitals:clipboard 1");
                for (String c : commandes) {
                    journal("scène : " + c + " -> " + E2eReseau.rcon(c));
                }
                eqTp(nomA, 0.5, 2.5, -90);
                eqTp(nomB, 9.5, 2.5, 90);
                journal("figurant : " + E2eReseau.rcon("e2eaterre figurant " + EQ_VICTIME + " " + (x + 3.5) + " 150 "
                        + (z + 0.5) + " false"));
            }, () -> attendu(3.0), 30, null);
            pas("en-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        } else {
            attendreDrapeau("en-attente-scene", "a_scene", 400);
        }
        releveDuo("duo-protocole", "e2etel protocole", PROTOCOLE_DU_BANC);
        if (DUO_A) {
            eqPolicier(mc, nomA, nomB);
        } else {
            eqMedecin(mc, nomA, nomB);
        }
        pas("en-fin", () -> {
            mc.options.keyUse.setDown(false);
            eqSansNom("en-fin", String.join(" | ", TEXTES_RECUS));
            poser(ROLE + "_fin");
        }, () -> true, 5, null);
        attendreDrapeau("en-attente-fin-autre", autreRole() + "_fin", 400);
    }

    /** a : Robin, policier. La victime saigne le long d'une piste, est mise à terre ; lampe UV, écouvillon, constat lu. */
    private static void eqPolicier(Minecraft mc, String nomA, String nomB) {
        double[] etapes = {3.5, 5.5, 7.5};
        // 1. La victime se déplace en saignant : une tache par seconde sous elle.
        pas("en-a-saigne", () -> E2eReseau.rcon("e2eblessures leger " + EQ_VICTIME + " LEFT_ARM"),
                () -> attendu(7.0), 10, null);
        for (int i = 1; i < etapes.length; i++) {
            double x = etapes[i];
            pas("en-a-piste-" + i, () -> eqTp(EQ_VICTIME, x, 0.5, 0), () -> attendu(7.0), 10, null);
        }
        pas("en-a-agression", () -> {
            journal("agression : " + E2eReseau.rcon("e2eaterre frapper " + EQ_VICTIME + " 100 1"));
        }, () -> "true".equals(rconLu("e2eaterre etat " + EQ_VICTIME).getOrDefault("aterre", "false"))
                || rconLu("e2eaterre traces " + EQ_VICTIME).getOrDefault("mises", "0").equals("1"), 20, null);
        pas("en-a-agressee", () -> poser("a_agression"), () -> true, 5, null);
        // 2. La lampe UV (main gauche) montre la piste de taches à son seul porteur.
        pas("en-a-vers-la-piste", () -> {
            eqTp(nomA, 0.5, 2.5, -70);
            mc.player.setXRot(35f);
            viderChat(mc);
        }, () -> attendu(2.5), 8, "en01-a-taches-a-la-lampe-uv");
        pas("en-a-lampe-lue", () -> {
            Map<String, String> p = eqPreuves(nomA);
            journal("preuves vues par a : " + p);
            long proches = Long.parseLong(p.getOrDefault("proches", "0"));
            long lampe = Long.parseLong(p.getOrDefault("lampe", "-1"));
            if (proches < 3 || lampe <= 0 || lampe >= 3000) {
                echec("en-a-lampe-lue", "taches proches " + proches + ", charge de la lampe " + lampe);
            }
        }, () -> true, 5, null);
        // 3. Le prélèvement : écouvillon en main, lampe dans l'autre, vrai clic sur la première tache.
        Vec3 premiere = new Vec3(EQ.getX() + 3.5, EQ.getY() + 0.0, EQ.getZ() + 0.5);
        pas("en-a-ecouvillon-viser", () -> {
            eqTp(nomA, 3.5, 2.5, 180);
            if (!tenirDuo(mc, dpMod("swab"))) {
                echec("en-a-ecouvillon-viser", "pas d'écouvillon dans la barre");
            }
            viserPoint(mc, premiere);
        }, () -> {
            viserPoint(mc, premiere);
            return attendu(1.5);
        }, 8, null);
        pas("en-a-ecouvillon", () -> clicDroitDuo(mc), () -> {
            Map<String, String> p = eqPreuves(nomA);
            return "1".equals(p.get("echantillons")) && "1".equals(p.get("prelevees")) && attendu(1.0);
        }, 15, "en02-a-prelevement-de-la-tache");
        pas("en-a-sans-nom", () -> {
            Map<String, String> p = eqPreuves(nomA);
            journal("échantillon : " + p);
            if (!"false".equals(p.get("nomOuGroupe")) || !"3".equals(p.get("ecouvillons"))) {
                echec("en-a-sans-nom", p.toString());
            }
        }, () -> true, 5, null);
        pas("en-a-deuxieme-clic", () -> {
            viserPoint(mc, premiere);
            clicDroitDuo(mc);
        }, () -> attendu(2.0), 6, null);
        pas("en-a-une-seule-fois", () -> {
            Map<String, String> p = eqPreuves(nomA);
            if (!"1".equals(p.get("echantillons")) || !"3".equals(p.get("ecouvillons"))) {
                echec("en-a-une-seule-fois", p.toString());
            }
            poser("a_requiert");
        }, () -> true, 5, null);
        // 4. Réquisition (en jeu, de vive voix) : b établit le constat et le lui jette ; a le ramasse et le lit.
        attendreDrapeau("en-a-attente-constat", "b_constat", 300);
        // Le constat jeté retombe à quelques blocs de b, pas sous les pieds de a : a va se placer sur l'objet au sol
        // (passe intégrée du 16/12 : « en-a-ramasser » restait sans objet à 8,5 blocs).
        pas("en-a-ramasser", () -> mainVide(mc), () -> {
            if (compteDuo(mc, dpMod("assault_report")) > 0) {
                return true;
            }
            net.minecraft.world.item.Item constat = ForgeRegistries.ITEMS.getValue(dpMod("assault_report"));
            var au_sol = mc.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    mc.player.getBoundingBox().inflate(60), e -> e.getItem().is(constat));
            if (!au_sol.isEmpty() && au_sol.get(0).distanceToSqr(mc.player) > 0.5) {
                var e = au_sol.get(0);
                E2eReseau.rcon("tp " + nomA + " " + e.getX() + " " + e.getY() + " " + e.getZ());
            }
            return false;
        }, 20, null);
        pas("en-a-lire-clic", () -> {
            tenirDuo(mc, dpMod("assault_report"));
            mc.player.setXRot(-80f);
            clicDroitDuo(mc);
        }, () -> ecranDossier(mc) != null && attendu(1.2), 10, "en05-a-constat-lu");
        pas("en-a-constat-lu", () -> {
            String tout = ecranDossier(mc).rows().toString();
            String lignes = texteDossier(mc);
            journal("constat lu par a : " + tout);
            eqSansNom("en-a-constat-lu", tout);
            if (!lignes.contains("contondante") || !lignes.contains("mis à terre")) {
                echec("en-a-constat-lu", lignes);
            }
            fermerEcran(mc);
        }, () -> true, 5, null);
    }

    /** b : Maëlle, médecin. Ouvre le dossier de la victime, établit le constat, le remet au policier. */
    private static void eqMedecin(Minecraft mc, String nomA, String nomB) {
        attendreDrapeau("en-b-attente-requisition", "a_requiert", 400);
        pas("en-b-pres-de-la-victime", () -> {
            eqTp(nomB, 5.5, 1.5, 0);
            viderChat(mc);
            if (!tenirDuo(mc, PLANCHETTE_ID)) {
                echec("en-b-pres-de-la-victime", "pas de porte-bloc dans la barre");
            }
        }, () -> attendu(1.5), 8, null);
        pas("en-b-viser", () -> {
            var v = eqVictime(mc);
            if (v == null) {
                echec("en-b-viser", "la victime n'est pas visible");
            } else {
                viserPoint(mc, v.getBoundingBox().getCenter());
            }
        }, () -> {
            var v = eqVictime(mc);
            if (v != null) {
                viserPoint(mc, v.getBoundingBox().getCenter());
            }
            return attendu(1.2);
        }, 8, null);
        pas("en-b-dossier", () -> clicDroitDuo(mc), () -> ecranDossier(mc) != null && attendu(1.2), 10,
                "en03-b-dossier-de-la-victime");
        pas("en-b-constat", () -> {
            var bouton = ecranDossier(mc).layout().report();
            ecranDossier(mc).mouseClicked(bouton.x() + bouton.w() / 2.0, bouton.y() + bouton.h() / 2.0, 0);
        }, () -> texteDossier(mc).contains("Constat") && attendu(1.5), 10, "en04-b-constat-au-dossier");
        pas("en-b-constat-lu", () -> {
            String tout = ecranDossier(mc).rows().toString();
            journal("dossier de la victime lu par b : " + tout);
            eqSansNom("en-b-constat-lu", tout);
            Map<String, String> c = rconLu("e2epolice constat " + nomB);
            journal("constat de b : " + c);
            if (!"1".equals(c.get("constats")) || !"false".equals(c.get("fuite"))
                    || Integer.parseInt(c.getOrDefault("lignes", "0")) < 1) {
                echec("en-b-constat-lu", c.toString());
            }
            fermerEcran(mc);
        }, () -> true, 5, null);
        pas("en-b-jeter", () -> {
            eqTp(nomB, 9.5, 3.5, 90);
            if (!tenirDuo(mc, dpMod("assault_report"))) {
                echec("en-b-jeter", "pas de constat dans la barre");
            }
        }, () -> attendu(1.5), 6, null);
        pas("en-b-jete", () -> {
            mc.player.setYRot(90f);
            mc.player.setXRot(10f);
            mc.player.drop(false);
        }, () -> compteDuo(mc, dpMod("assault_report")) == 0, 10, null);
        pas("en-b-constat-remis", () -> {
            eqTp(nomB, 11.5, 4.5, 90);
            poser("b_constat");
        }, () -> true, 5, null);
    }

    // --- Mode duo-serrures (lot P3) --------------------------------------------------------------------------------

    private static final BlockPos SR = new BlockPos(500, 150, -500);

    private static BlockPos sr(int x, int y, int z) {
        return SR.offset(x, y, z);
    }

    private static void srTp(String nom, double x, double z, double lacet) {
        E2eReseau.rcon("tp " + nom + " " + (SR.getX() + x) + " 150 " + (SR.getZ() + z) + " " + lacet + " 20");
    }

    private static void srTenir(Minecraft mc, String nom, String id) {
        if (!tenirDuo(mc, dpMod(id))) {
            echec(nom, "pas de " + id + " dans la barre");
        }
    }

    private static Map<String, String> srSerrure(BlockPos pos) {
        return rconLu("e2eserrure serrure " + xyz(pos));
    }

    /** Un vrai clic droit sur le point visé, avec ce qu'on tient ({@code objet} nul : main vide). */
    private static void srClic(Minecraft mc, String nom, @Nullable String objet, Vec3 cible, BooleanSupplier fini,
            @Nullable String image) {
        pas(nom + "-viser", () -> {
            if (objet == null) {
                mainVide(mc);
            } else {
                srTenir(mc, nom, objet);
            }
            viserPoint(mc, cible);
        }, () -> {
            viserPoint(mc, cible);
            return attendu(1.0);
        }, 6, null);
        pas(nom, () -> clicDroitDuo(mc), () -> fini.getAsBoolean() && attendu(1.0), 15, image);
    }

    /** Un point du ruban tendu, dit par le serveur : {@code "m"} son milieu, {@code "b"} près d'un bout. */
    private static Vec3 srRuban(String point) {
        Map<String, String> r = rconLu("e2eserrure bandes");
        return new Vec3(Double.parseDouble(r.getOrDefault(point + "x", "0")),
                Double.parseDouble(r.getOrDefault(point + "y", "0")),
                Double.parseDouble(r.getOrDefault(point + "z", "0")));
    }

    private static void srGauche(Minecraft mc) {
        try {
            java.lang.reflect.Method m = Minecraft.class.getDeclaredMethod("startAttack");
            m.setAccessible(true);
            m.invoke(mc);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Un vrai maintien du clic droit avec le crochet, jusqu'à ce que {@code fini} : la touche reste enfoncée. */
    private static void srCrocheter(Minecraft mc, String nom, Vec3 cible, BooleanSupplier fini, String enCours,
            String apres) {
        pas(nom + "-viser", () -> {
            srTenir(mc, nom, "lockpick");
            viserPoint(mc, cible);
        }, () -> {
            viserPoint(mc, cible);
            return attendu(1.0);
        }, 6, null);
        pas(nom, () -> {
            mc.options.keyUse.setDown(true);
            clicDroitDuo(mc);
        }, () -> mc.player.isUsingItem() && attendu(3.0), 8, enCours);
        pas(nom + "-cede", () -> {}, () -> {
            if (!fini.getAsBoolean()) {
                return false;
            }
            mc.options.keyUse.setDown(false);
            return attendu(1.0);
        }, 30, apres);
    }

    private static void srScene(Minecraft mc, String nomA, String nomB) {
        attendreDrapeau("sr-attente-b", "b_pret", 400);
        pas("sr-scene", () -> {
            int x = SR.getX();
            int z = SR.getZ();
            List<String> commandes = new ArrayList<>(List.of("deop " + nomA, "deop " + nomB, "gamerule doMobSpawning false",
                    "gamerule doDaylightCycle false", "time set noon", "weather clear",
                    "setworldspawn " + (x + 3000) + " 150 " + z, "gamemode creative " + nomA,
                    "tp " + nomA + " " + x + " 153 " + z,
                    "fill " + (x - 8) + " 149 " + (z - 8) + " " + (x + 14) + " 149 " + (z + 8) + " minecraft:smooth_stone",
                    "fill " + (x - 8) + " 150 " + (z - 8) + " " + (x + 14) + " 155 " + (z + 8) + " minecraft:air",
                    "setblock " + xyz(sr(3, 0, -1)) + " minecraft:stone_bricks",
                    "setblock " + xyz(sr(3, 1, -1)) + " minecraft:stone_bricks",
                    "setblock " + xyz(sr(3, 0, 1)) + " minecraft:stone_bricks",
                    "setblock " + xyz(sr(3, 1, 1)) + " minecraft:stone_bricks",
                    "setblock " + xyz(sr(3, 0, 0)) + " minecraft:oak_door[facing=east,half=lower]",
                    "setblock " + xyz(sr(3, 1, 0)) + " minecraft:oak_door[facing=east,half=upper]",
                    "setblock " + xyz(sr(1, 0, 3)) + " minecraft:chest[facing=north]",
                    "setblock " + xyz(sr(1, 0, -4)) + " oneforallsurvival:safe[facing=south]",
                    "setblock " + xyz(sr(4, 0, -4)) + " oneforallsurvival:market_stall",
                    "fill " + xyz(sr(8, 0, -4)) + " " + xyz(sr(8, 1, -4)) + " minecraft:stone_bricks",
                    "fill " + xyz(sr(8, 0, -2)) + " " + xyz(sr(8, 0, -2)) + " minecraft:oak_log",
                    "fill " + xyz(sr(8, 0, 2)) + " " + xyz(sr(8, 0, 2)) + " minecraft:oak_log",
                    "role set " + nomA + " policier", "role set " + nomB + " citoyen",
                    "role mayor set " + nomB, "clear " + nomA, "clear " + nomB,
                    "gamemode survival " + nomA, "gamemode survival " + nomB,
                    "item replace entity " + nomA + " hotbar.0 with oneforallsurvival:lockpick 16",
                    "item replace entity " + nomA + " hotbar.1 with oneforallsurvival:crime_tape 4",
                    "item replace entity " + nomA + " hotbar.2 with oneforallsurvival:wanted_poster 4",
                    "item replace entity " + nomB + " hotbar.0 with oneforallsurvival:lock 4",
                    "item replace entity " + nomB + " hotbar.1 with oneforallsurvival:lockpick 16",
                    "item replace entity " + nomB + " hotbar.2 with oneforallsurvival:treasury",
                    "e2eserrure coffrefort " + xyz(sr(1, 0, -4)) + " " + nomA,
                    "e2eserrure etal " + xyz(sr(4, 0, -4)) + " " + nomA,
                    "e2eserrure tirages 0"));
            for (String c : commandes) {
                journal("scène : " + c + " -> " + E2eReseau.rcon(c));
            }
            srTp(nomA, -2.5, 0.5, -90);
            srTp(nomB, 1.5, 0.5, -90);
        }, () -> attendu(3.0), 30, null);
        pas("sr-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
    }

    private static void composerDuoSerrures(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec(MODE, "le mode " + MODE + " se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String moi = nomJoueur(mc);
        String nomA = DUO_A ? moi : AUTRE;
        String nomB = DUO_A ? AUTRE : moi;
        pas("sr-pret", () -> {
            journal("duo-serrures : rôle " + ROLE + ", moi " + moi + ", l'autre " + AUTRE);
            poser(ROLE + "_pret");
        }, () -> true, 5, null);
        if (DUO_A) {
            srScene(mc, nomA, nomB);
            srPolicier(mc, nomA, nomB);
        } else {
            attendreDrapeau("sr-attente-scene", "a_scene", 400);
            srHabitante(mc, nomA, nomB);
        }
        pas("sr-fin", () -> {
            mc.options.keyUse.setDown(false);
            mc.options.keyShift.setDown(false);
            mc.options.keyUp.setDown(false);
            poser(ROLE + "_fin");
        }, () -> true, 5, null);
        attendreDrapeau("sr-attente-fin-autre", autreRole() + "_fin", 400);
    }

    /** a : Robin, policier. */
    private static void srPolicier(Minecraft mc, String nomA, String nomB) {
        BlockPos porte = sr(3, 0, 0);
        BlockPos coffre = sr(1, 0, 3);
        Vec3 panneau = Vec3.atCenterOf(porte).add(-0.4, 0.4, 0);
        // 1. La porte verrouillée de b : refusée, puis crochetée.
        attendreDrapeau("sr-a-attente-serrures", "b_serrures", 200);
        pas("sr-a-aller", () -> {
            srTp(nomA, 1.5, 0.5, -90);
            viderChat(mc);
        }, () -> attendu(1.5), 6, null);
        srClic(mc, "sr-a-refus", null, panneau,
                () -> !mc.level.getBlockState(porte).getValue(net.minecraft.world.level.block.DoorBlock.OPEN),
                "sr02-a-porte-fermee-a-cle");
        srCrocheter(mc, "sr-a-crochet", panneau,
                () -> mc.level.getBlockState(porte).getValue(net.minecraft.world.level.block.DoorBlock.OPEN)
                        && "true".equals(srSerrure(porte).get("forcee")),
                "sr03-a-crochetage", "sr04-a-porte-forcee");
        pas("sr-a-force", () -> poser("a_force"), () -> true, 5, null);
        // 2. Le mandat reçu de b : perquisition du coffre, puis annulation.
        attendreDrapeau("sr-a-attente-papier", "b_papier", 300);
        pas("sr-a-ramasser", () -> {
            srTp(nomA, 4.6, 3.5, -90);
            mainVide(mc);
        }, () -> compteDuo(mc, dpMod("warrant")) > 0, 20, null);
        // L'icône n'est plus étirée par l'animation de ramassage.
        pas("sr-a-recu", () -> {}, () -> attendu(1.5), 4, "sr08-a-mandat-recu");
        pas("sr-a-devant-coffre", () -> srTp(nomA, 1.5, 1.5, 0), () -> attendu(1.5), 6, null);
        srClic(mc, "sr-a-perquisition", null, Vec3.atCenterOf(coffre).add(0, 0.2, -0.4),
                () -> mc.screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen,
                "sr09-a-perquisition");
        pas("sr-a-perquise", () -> poser("a_perquise"), () -> true, 5, null);
        pas("sr-a-referme", () -> {}, () -> mc.screen == null && attendu(1.0), 120, "sr11-a-coffre-referme");
        // 3. La bande : la tendre, lire qui l'a franchie, la retirer après la coupe.
        attendreDrapeau("sr-a-attente-annule", "b_annule", 100);
        pas("sr-a-devant-bande", () -> srTp(nomA, 6.5, -2.5, 0), () -> attendu(1.5), 6, null);
        srClic(mc, "sr-a-bande-1", "crime_tape", Vec3.atCenterOf(sr(8, 0, -2)).add(0, 0, 0.5),
                () -> true, null);
        pas("sr-a-autre-bout", () -> srTp(nomA, 6.5, 2.5, 180), () -> attendu(1.5), 6, null);
        srClic(mc, "sr-a-bande-2", "crime_tape", Vec3.atCenterOf(sr(8, 0, 2)).add(0, 0, -0.5),
                () -> "1".equals(rconLu("e2eserrure bandes").get("nombre")), null);
        pas("sr-a-recul", () -> {
            srTp(nomA, 6.0, 1.0, -110);
            mainVide(mc);
        }, () -> attendu(1.5), 6, "sr12-a-bande-tendue");
        pas("sr-a-tendue", () -> poser("a_bande"), () -> true, 5, null);
        attendreDrapeau("sr-a-attente-traversee", "b_traverse", 100);
        Vec3 ruban = new Vec3(SR.getX() + 8.5, SR.getY() + 0.5, SR.getZ() + 0.5);
        srClic(mc, "sr-a-lire", null, ruban,
                () -> messageRecu("message.oneforallsurvival.crime_tape.line.crossed"), "sr14-a-lit-les-passages");
        pas("sr-a-lu", () -> poser("a_lu"), () -> true, 5, null);
        attendreDrapeau("sr-a-attente-coupe", "b_coupe", 100);
        pas("sr-a-voit-coupee", () -> {
            viderChat(mc);
            viserPoint(mc, ruban);
        }, () -> attendu(1.0), 6, null);
        pas("sr-a-relire", () -> clicDroitDuo(mc),
                () -> messageRecu("message.oneforallsurvival.crime_tape.line.cut") && attendu(1.0), 10,
                "sr16-a-bande-coupee");
        pas("sr-a-retirer-viser", () -> {
            mainVide(mc);
            mc.options.keyShift.setDown(true);
            viserPoint(mc, srRuban("b"));
        }, () -> {
            viserPoint(mc, srRuban("b"));
            return attendu(1.2);
        }, 6, null);
        pas("sr-a-retirer", () -> srGauche(mc), () -> "0".equals(rconLu("e2eserrure bandes").get("nombre"))
                && attendu(1.0), 10, "sr17-a-bande-retiree");
        pas("sr-a-debout", () -> mc.options.keyShift.setDown(false), () -> attendu(0.5), 4, null);
        // 4. L'avis de recherche : affiché, lu par b, puis clos.
        BlockPos mur = sr(8, 1, -4);
        BlockPos affiche = mur.west();
        pas("sr-a-devant-mur", () -> srTp(nomA, 6.0, -3.5, -90), () -> attendu(1.5), 6, null);
        srClic(mc, "sr-a-affiche", "wanted_poster", Vec3.atCenterOf(mur).add(-0.5, 0, 0),
                () -> mc.screen instanceof dev.oneforallsurvival.police.client.PosterScreen, null);
        pas("sr-a-ecrit", () -> {
            String[] textes = {nomB, "Vol de pommes à l'étal", "Vue près de la porte forcée.", "20 cuivres"};
            int i = 0;
            for (var enfant : mc.screen.children()) {
                if (enfant instanceof net.minecraft.client.gui.components.EditBox champ && i < 4) {
                    champ.setValue(textes[i++]);
                }
            }
        }, () -> attendu(1.0), 6, "sr18-a-formulaire");
        pas("sr-a-poster", () -> {
            for (var enfant : mc.screen.children()) {
                if (enfant instanceof net.minecraft.client.gui.components.Button bouton && bouton.active) {
                    mc.screen.mouseClicked(bouton.getX() + 4, bouton.getY() + 4, 0);
                    return;
                }
            }
            echec("sr-a-poster", "aucun bouton actif");
        }, () -> "true".equals(rconLu("e2eserrure affiche " + xyz(affiche)).get("ecrite")) && attendu(1.5), 10,
                "sr19-a-affiche");
        pas("sr-a-affichee", () -> {
            srTp(nomA, 3.0, -5.5, -90);
            poser("a_affiche");
        }, () -> true, 5, null);
        attendreDrapeau("sr-a-attente-lue", "b_lu", 100);
        pas("sr-a-revenir", () -> srTp(nomA, 6.0, -3.5, -90), () -> attendu(1.5), 6, null);
        pas("sr-a-clore-viser", () -> {
            mainVide(mc);
            mc.options.keyShift.setDown(true);
            viserPoint(mc, Vec3.atCenterOf(affiche).add(0.45, 0, 0));
        }, () -> attendu(1.2), 6, null);
        pas("sr-a-clore", () -> clicDroitDuo(mc),
                () -> "true".equals(rconLu("e2eserrure affiche " + xyz(affiche)).get("close")) && attendu(1.5), 10,
                "sr21-a-affaire-close");
        pas("sr-a-clos", () -> {
            mc.options.keyShift.setDown(false);
            poser("a_clos");
        }, () -> true, 5, null);
        // 5. Le coffre-fort de a a été forcé : il lit la trace.
        attendreDrapeau("sr-a-attente-vol", "b_vole", 200);
        pas("sr-a-devant-fort", () -> {
            srTp(nomA, 1.5, -2.2, 180);
            viderChat(mc);
        }, () -> attendu(1.5), 6, null);
        srClic(mc, "sr-a-trace", null, Vec3.atCenterOf(sr(1, 0, -4)).add(0, 0.2, 0.4),
                () -> messageRecu("message.oneforallsurvival.breakin.line"), null);
        // Le coffre-fort refermé : la trace se lit dans le chat.
        pas("sr-a-trace-lue", () -> fermerEcran(mc), () -> attendu(1.0), 4, "sr25-a-lit-l-effraction");
    }

    /** b : Maëlle, habitante et maire. */
    private static void srHabitante(Minecraft mc, String nomA, String nomB) {
        BlockPos porte = sr(3, 0, 0);
        BlockPos coffre = sr(1, 0, 3);
        BlockPos bureau = sr(6, 0, 3);
        Vec3 panneau = Vec3.atCenterOf(porte).add(-0.4, 0.4, 0);
        // 1. Une serrure sur sa porte et sur son coffre.
        // Le chat d'arrivée couvrirait le message de la pose.
        pas("sr-b-devant-porte", () -> viderChat(mc), () -> attendu(2.0), 6, null);
        srClic(mc, "sr-b-serrure-porte", "lock", panneau,
                () -> "true".equals(srSerrure(porte).get("posee")) && compteDuo(mc, dpMod("key")) == 1,
                "sr01-b-serrure-porte");
        pas("sr-b-devant-coffre", () -> srTp(nomB, 1.5, 1.5, 0), () -> attendu(1.5), 6, null);
        srClic(mc, "sr-b-serrure-coffre", "lock", Vec3.atCenterOf(coffre).add(0, 0.2, -0.4),
                () -> "true".equals(srSerrure(coffre).get("posee")), "sr01b-b-serrure-coffre");
        pas("sr-b-recule", () -> {
            srTp(nomB, 0.5, 2.0, -130);
            mainVide(mc);
        }, () -> attendu(1.5), 6, null);
        pas("sr-b-serrures", () -> poser("b_serrures"), () -> true, 5, null);
        attendreDrapeau("sr-b-attente-force", "a_force", 200);
        pas("sr-b-voit", () -> viserPoint(mc, panneau), () -> attendu(1.0), 6, "sr05-b-voit-la-porte-forcee");
        // 2. Le mandat, au bureau, par de vrais clics.
        pas("sr-b-vers-bureau", () -> {
            srTp(nomB, 6.5, 1.2, 0);
            srTenir(mc, "sr-b-vers-bureau", "treasury");
        }, () -> attendu(1.5), 6, null);
        pas("sr-b-pose-bureau", () -> clicBloc(mc, bureau.below(), net.minecraft.core.Direction.UP),
                () -> mc.level.getBlockState(bureau).is(dev.oneforallsurvival.economy.EconomyRegistry.TREASURY.get())
                        && attendu(1.5), 10, null);
        pas("sr-b-ouvrir", () -> {
            mainVide(mc);
            clicBloc(mc, bureau, net.minecraft.core.Direction.NORTH);
        }, () -> bureauOuvert(mc) != null && attendu(1.5), 10, null);
        pas("sr-b-onglet", () -> clicElement(mc, "tab.warrants"),
                () -> element(mc, "issue.zone") && attendu(1.0), 10, "sr06-b-onglet-mandats");
        pas("sr-b-zone", () -> clicElement(mc, "issue.zone"), () -> saisie(mc) && attendu(0.8), 5, null);
        pas("sr-b-zone-saisie", () -> {
            var f = (dev.oneforallsurvival.townhall.client.DeskFormScreen) mc.screen;
            f.write("where", coffre.getX() + " " + coffre.getZ());
            f.write("radius", "3");
            f.write("reason", "Vol de pommes à l'étal");
        }, () -> attendu(1.0), 5, "sr07-b-saisie-du-mandat");
        pas("sr-b-zone-confirmer", () -> {
            var f = (dev.oneforallsurvival.townhall.client.DeskFormScreen) mc.screen;
            int[] c = f.buttonCenter("confirm");
            f.mouseClicked(c[0], c[1], 0);
        }, () -> element(mc, "revoke.0") && compteDuo(mc, dpMod("warrant")) == 1 && attendu(1.0), 10,
                "sr07b-b-mandat-delivre");
        // 3. Elle remet le papier à a : elle le jette (vraie touche), il le ramasse.
        pas("sr-b-fermer-bureau", () -> fermerEcran(mc), () -> attendu(0.8), 5, null);
        pas("sr-b-jeter", () -> {
            srTp(nomB, 6.5, 3.5, 90);
            srTenir(mc, "sr-b-jeter", "warrant");
        }, () -> attendu(1.5), 6, null);
        pas("sr-b-jete", () -> {
            mc.player.setYRot(90f);
            mc.player.setXRot(10f);
            viderChat(mc);
            mc.player.drop(false);
        }, () -> compteDuo(mc, dpMod("warrant")) == 0, 10, null);
        pas("sr-b-papier", () -> {
            srTp(nomB, 8.5, 4.5, 90);
            poser("b_papier");
        }, () -> true, 5, null);
        // 4. La perquisition chez elle : elle est prévenue, puis annule le mandat.
        attendreDrapeau("sr-b-attente-perquise", "a_perquise", 200);
        pas("sr-b-avis", () -> {}, () -> messageRecu("message.oneforallsurvival.warrant.notice") && attendu(1.0), 10,
                "sr10-b-avis-de-perquisition");
        pas("sr-b-revenir", () -> srTp(nomB, 6.5, 1.2, 0), () -> attendu(1.5), 6, null);
        pas("sr-b-rouvrir", () -> {
            mainVide(mc);
            clicBloc(mc, bureau, net.minecraft.core.Direction.NORTH);
        }, () -> bureauOuvert(mc) != null && attendu(1.5), 10, null);
        pas("sr-b-onglet-2", () -> clicElement(mc, "tab.warrants"),
                () -> element(mc, "revoke.0") && attendu(1.0), 10, null);
        pas("sr-b-annuler", () -> clicElement(mc, "revoke.0"), () -> saisie(mc) && attendu(0.8), 5, null);
        pas("sr-b-annule", () -> saisir(mc, "reason", "Perquisition faite"),
                () -> "0".equals(rconLu("e2eserrure mandats").get("nombre")) && attendu(1.5), 10, null);
        pas("sr-b-ferme-2", () -> {
            fermerEcran(mc);
            srTp(nomB, 6.5, 0.5, -90);
            poser("b_annule");
        }, () -> attendu(0.5), 5, null);
        // 5. Elle franchit la bande (en marchant), puis la coupe.
        attendreDrapeau("sr-b-attente-bande", "a_bande", 100);
        pas("sr-b-face", () -> {
            srTp(nomB, 7.0, 0.5, -90);
            mainVide(mc);
        }, () -> attendu(1.5), 6, "sr13-b-devant-la-bande");
        pas("sr-b-marche", () -> {
            mc.player.setYRot(-90f);
            mc.options.keyUp.setDown(true);
        }, () -> {
            if (mc.player.getX() < SR.getX() + 9.5) {
                return false;
            }
            mc.options.keyUp.setDown(false);
            return attendu(0.5);
        }, 15, null);
        pas("sr-b-traverse", () -> {
            srTp(nomB, 10.0, 0.5, 90);
            poser("b_traverse");
        }, () -> true, 5, null);
        attendreDrapeau("sr-b-attente-lu", "a_lu", 100);
        pas("sr-b-couper-viser", () -> {
            mainVide(mc);
            viserPoint(mc, srRuban("m"));
        }, () -> {
            viserPoint(mc, srRuban("m"));
            return attendu(1.2);
        }, 6, null);
        pas("sr-b-couper", () -> srGauche(mc),
                () -> "1".equals(rconLu("e2eserrure bandes").get("coupees")) && attendu(1.0), 10,
                "sr15-b-bande-coupee");
        pas("sr-b-coupe", () -> poser("b_coupe"), () -> true, 5, null);
        // 6. L'affiche à son nom : elle la lit.
        attendreDrapeau("sr-b-attente-affiche", "a_affiche", 150);
        BlockPos affiche = sr(8, 1, -4).west();
        pas("sr-b-devant-affiche", () -> {
            srTp(nomB, 6.0, -3.5, -90);
            mainVide(mc);
        }, () -> attendu(1.5), 6, "sr20-b-voit-l-affiche");
        srClic(mc, "sr-b-lire", null, Vec3.atCenterOf(affiche).add(0.45, 0, 0),
                () -> mc.screen instanceof dev.oneforallsurvival.police.client.PosterScreen, "sr20b-b-lit-l-avis");
        pas("sr-b-lu", () -> {
            fermerEcran(mc);
            srTp(nomB, 4.5, -2.0, 180);
            poser("b_lu");
        }, () -> attendu(1.0), 5, null);
        attendreDrapeau("sr-b-attente-clos", "a_clos", 100);
        // 7. Elle force le coffre-fort puis l'étal de a.
        pas("sr-b-devant-fort", () -> srTp(nomB, 1.5, -2.2, 180), () -> attendu(1.5), 6, null);
        srCrocheter(mc, "sr-b-fort", Vec3.atCenterOf(sr(1, 0, -4)).add(0, 0.2, 0.4),
                () -> "true".equals(srSerrure(sr(1, 0, -4)).get("force")), "sr22-b-force-le-coffre-fort",
                "sr23-b-coffre-fort-vide");
        pas("sr-b-devant-etal", () -> srTp(nomB, 4.5, -2.2, 180), () -> attendu(2.5), 8, null);
        srCrocheter(mc, "sr-b-etal", Vec3.atCenterOf(sr(4, 0, -4)).add(0, 0.2, 0.4),
                () -> mc.screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen,
                "sr23b-b-force-l-etal", "sr24-b-stock-de-l-etal");
        pas("sr-b-prendre", () -> mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, 0, 0,
                net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player), () -> {
            Map<String, String> poches = rconLu("e2eserrure poches " + nomB);
            return "3".equals(poches.get("pommes")) && "102".equals(poches.get("total")) && attendu(1.0);
        }, 10, "sr24b-b-butin");
        pas("sr-b-vole", () -> {
            fermerEcran(mc);
            poser("b_vole");
        }, () -> true, 5, null);
    }

    // --- Pas -------------------------------------------------------------------------------------------------------

    private static void pas(String nom, Runnable action, BooleanSupplier fini, double delai, String image) {
        PAS.add(new Pas(nom, () -> true, action, fini, delai, image));
    }

    private static void pas(String nom, BooleanSupplier pret, Runnable action, BooleanSupplier fini, double delai,
            String image) {
        PAS.add(new Pas(nom, pret, action, fini, delai, image));
    }

    /** Laisse la page finir ses animations (720 ms) avant l'image. */
    private static void pause(@Nullable String image) {
        pas((image == null ? "pause" : image) + "-attente", () -> {}, () -> attendu(1.0), 3, image);
    }

    private static void etapes(Minecraft mc) {
        if (indice >= PAS.size()) {
            passer(Phase.SORTIE);
            return;
        }
        Pas p = PAS.get(indice);
        if (!joue) {
            if (debutAttenteNs == 0) {
                debutAttenteNs = System.nanoTime();
                journal("pas « " + p.nom() + " »");
            }
            if (!p.pret().getAsBoolean()) {
                if (secondes(debutAttenteNs) > p.delai()) {
                    echec(p.nom(), "cible jamais stable en " + p.delai() + " s (écran " + mc.screen + ", état "
                            + resume() + (mc.screen instanceof PhoneWebScreen w ? ", mise en page "
                            + w.rects().keySet() : "") + ")");
                    suivant();
                }
                return;
            }
            joue = true;
            debutPasNs = System.nanoTime();
            if (FILM && filmCagoule != null) {
                filmCagoule.plan(p.nom(), "");
            }
            try {
                p.action().run();
            } catch (IllegalStateException e) {
                echec(p.nom(), e.getMessage());
                suivant();
            }
            return;
        }
        double s = secondes(debutPasNs);
        if (p.fini().getAsBoolean()) {
            journal("pas « " + p.nom() + " » réussi en " + String.format(Locale.ROOT, "%.2f s", s));
            REUSSIES.add(p.nom());
            if (p.image() != null) {
                capturer(mc, p.image());
            }
            suivant();
        } else if (s > p.delai()) {
            echec(p.nom(), "condition non atteinte en " + p.delai() + " s (écran " + mc.screen + ", état " + resume()
                    + (mc.screen instanceof PhoneWebScreen w ? ", mise en page " + w.rects().keySet() : "") + ")");
            if (p.image() != null) {
                capturer(mc, p.image() + "-echec");
            }
            suivant();
        }
    }

    private static void suivant() {
        indice++;
        joue = false;
        debutAttenteNs = 0;
    }

    // --- Mode cagoule (et film-cagoule) -------------------------------------------------------------------------------

    /** Le surnom que a prend dans le mode {@code film-cagoule}. */
    private static final String CG_SURNOM = "Capitaine Éclair";
    /** Le film du mode {@code film-cagoule} : une suite d'images par client, à 30 par seconde. */
    @Nullable private static FilmPrise filmCagoule;
    /** Le dernier clic du film (coordonnées d'interface) : le curseur y reste dessiné 1,2 s. */
    @Nullable private static volatile double[] curseurFilm;
    private static volatile long curseurFilmFinNs;
    private static volatile String filmTitre = "";
    private static volatile String filmLegende = "";

    /** Appelé à chaque image : le film du mode {@code film-cagoule}, s'il tourne. */
    private static void filmerCagoule(Minecraft mc) {
        if (filmCagoule != null && phase != Phase.FIN) {
            double[] curseur = FILM && System.nanoTime() < curseurFilmFinNs ? curseurFilm : null;
            filmCagoule.capturer(mc, filmTitre, filmLegende, curseur, false);
        }
    }

    /** Un plan du film : titre, légende, et repère dans {@code plans.csv} (sert à caler les deux points de vue). */
    private static void plan(String nom, String titre, String legende) {
        filmTitre = titre;
        filmLegende = legende;
        if (filmCagoule != null) {
            filmCagoule.plan(nom, titre);
        }
    }

    /** Ce que ce client voit de l'autre : plaque (règle du mod), icône de parole de Simple Voice Chat, nom du tab. */
    private static String relevCagoule(Minecraft mc, String moment) {
        var o = lAutre(mc);
        if (o == null) {
            return "cagoule [" + moment + "] : l'autre est absent";
        }
        boolean parle = false;
        try {
            var client = de.maxhenkel.voicechat.voice.client.ClientManager.getClient();
            parle = client != null && client.getTalkCache().isTalking(o);
        } catch (RuntimeException | LinkageError e) {
            journal("talkcache illisible : " + e);
        }
        String vp = dev.oneforallsurvival.identity.client.MaskedNamesClient.maskedNameOf(o.getUUID());
        return "cagoule [" + moment + "] : tête de " + AUTRE + " = " + o.getItemBySlot(EquipmentSlot.HEAD)
                + ", plaque cachée par le mod " + dev.oneforallsurvival.identity.NameVisibility.hidesName(o)
                + ", nom d'affichage « " + o.getDisplayName().getString() + " », parle (Simple Voice Chat) " + parle
                + ", nom pour les addons de voix « " + (vp == null ? "(nom d'origine)" : vp) + " », Voice Physics chargé "
                + ModList.get().isLoaded("vc_audio_distance") + ", liste des joueurs « " + tabDe(mc) + " »";
    }

    private static boolean parleSelonSvc(Minecraft mc) {
        var o = lAutre(mc);
        try {
            var client = de.maxhenkel.voicechat.voice.client.ClientManager.getClient();
            return o != null && client != null && client.getTalkCache().isTalking(o);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * Mode {@code cagoule} (preuve) et {@code film-cagoule} (preuve filmée, surnom compris) : deux vrais clients sur un
     * serveur dédié. a (le porteur) et b (le témoin) se font face. Film : a prend un surnom (b voit la plaque et le tab
     * changer), essaie le vrai nom de b (refusé), se reconnecte (le surnom reste). Puis, dans les deux modes : a met la
     * cagoule (donnée par la console, mise par le vrai clic droit), b ne voit plus sa plaque, même accroupi ; a « parle »
     * (tonalité envoyée par la console dans un canal d'entité de Simple Voice Chat, {@code e2evoix}) : b voit l'icône de
     * parole sans nom ; a retire la cagoule, la plaque revient.
     */
    private static void composerCagoule(Minecraft mc, boolean film) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec("cagoule", "le mode cagoule se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String r = ROLE;
        String moi = nomJoueur(mc);
        String robin = DUO_A ? moi : AUTRE;
        String pdv = DUO_A ? "Point de vue de " + moi + " (porte la cagoule)" : "Point de vue de " + moi + " (témoin)";
        if (film) {
            try {
                filmCagoule = new FilmPrise(mc.gameDirectory.toPath().resolve(DOSSIER).resolve("film"), true);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
        pas("cg-regles", () -> {
            plan("debut", pdv, "Deux joueurs sur un serveur : " + robin + " et son témoin.");
            mc.player.connection.sendCommand("gamemode survival");
            mc.options.hideGui = false;
            journal("cagoule : rôle " + r + ", moi " + moi + ", l'autre " + AUTRE + (film ? ", FILM" : ""));
        }, () -> attendu(1.0), 10, null);
        pas("cg-pret", () -> poser(r + "_pret"), () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("cg-attente-b", "b_pret", 300);
            pas("cg-scene", () -> {
                BlockPos o = mc.player.blockPosition();
                origine = new BlockPos(o.getX(), 150, o.getZ());
                BlockPos p = origine;
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("gamerule logAdminCommands false"),
                        E2eReseau.rcon("fill " + (p.getX() - 8) + " 149 " + (p.getZ() - 8) + " " + (p.getX() + 10) + " 149 "
                                + (p.getZ() + 8) + " minecraft:grass_block"),
                        E2eReseau.rcon("fill " + (p.getX() - 8) + " 150 " + (p.getZ() - 8) + " " + (p.getX() + 10) + " 153 "
                                + (p.getZ() + 8) + " minecraft:air"),
                        E2eReseau.rcon("time set 6000"),
                        E2eReseau.rcon("gamerule doDaylightCycle false"),
                        E2eReseau.rcon("weather clear"),
                        E2eReseau.rcon("item replace entity " + moi + " armor.head with air"),
                        E2eReseau.rcon("clear " + moi + " oneforallsurvival:cagoule"),
                        E2eReseau.rcon("tp " + moi + " " + (p.getX() + 0.5) + " 150 " + (p.getZ() + 0.5) + " -90 5"),
                        E2eReseau.rcon("tp " + AUTRE + " " + (p.getX() + 4.5) + " 150 " + (p.getZ() + 0.5) + " 90 5"));
                journal("scène : " + noteServeur);
            }, () -> attendu(2.5), 20, null);
            pas("cg-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        } else {
            attendreDrapeau("cg-attente-scene", "a_scene", 300);
        }
        pas("cg-regard", () -> {
            regarderLAutre(mc);
            mc.gui.getChat().clearMessages(false);
            plan("sync-scene", pdv, "Ils se font face. Au-dessus de la tête : le vrai nom.");
        }, () -> lAutre(mc) != null && attendu(3.0), 20, null);
        pas("cg-avant", () -> regarderLAutre(mc), () -> {
            journal(relevCagoule(mc, "avant"));
            return attendu(1.0);
        }, 10, "c01-" + r + "-avant");

        if (film) {
            // 1. Le surnom.
            if (DUO_A) {
                pas("cg-a-surnom", () -> {
                    plan("sync-surnom", pdv, robin + " tape /nickname " + CG_SURNOM);
                    mc.player.connection.sendCommand("nickname " + CG_SURNOM);
                }, () -> dev.oneforallsurvival.nickname.NicknameView.nickname(mc.player.getUUID()).isPresent()
                        && attendu(3.0), 20, "c02-a-surnom-pris");
                pas("cg-a-surnom-pose", () -> poser("a_surnom"), () -> true, 5, null);
                attendreDrapeau("cg-attente-tab-b", "b_tab", 60);
                pas("cg-a-refus", () -> {
                    plan("sync-refus", pdv, "Prendre le nom d'un autre joueur : refusé.");
                    mc.player.connection.sendCommand("nickname " + AUTRE);
                }, () -> attendu(4.0), 10, "c03-a-refus-nom-d-un-autre");
                pas("cg-a-depart", () -> {
                    horsLigneVoulu = true;
                    plan("sync-depart", pdv, robin + " se déconnecte, puis revient.");
                    poser("a_parti");
                    mc.tell(() -> {
                        if (mc.level != null) {
                            mc.level.disconnect();
                        }
                        mc.clearLevel(new GenericDirtMessageScreen(Component.translatable("menu.savingLevel")));
                        mc.setScreen(new TitleScreen());
                    });
                }, () -> mc.level == null && attendu(3.0), 20, null);
                pas("cg-a-reconnexion", () -> mc.tell(() -> ConnectScreen.startConnecting(new TitleScreen(), mc,
                        ServerAddress.parseString(SERVEUR), new ServerData("Lost Island (essai de la cagoule)", SERVEUR, false),
                        false)), () -> mc.player != null && mc.level != null && mc.screen == null
                        && mc.levelRenderer.hasRenderedAllChunks() && attendu(3.0), 90, null);
                pas("cg-a-revenu", () -> {
                    horsLigneVoulu = false;
                    regarderLAutre(mc);
                    plan("sync-revenu", pdv, "De retour : le surnom est toujours là.");
                    poser("a_revenu");
                }, () -> attendu(3.0), 10, "c04-a-revenu");
                attendreDrapeau("cg-attente-revenu-vu", "b_revenu_vu", 60);
            } else {
                attendreDrapeau("cg-attente-surnom", "a_surnom", 120);
                pas("cg-b-voit-surnom", () -> {
                    regarderLAutre(mc);
                    plan("sync-surnom-vu", pdv, "La plaque de l'autre devient « " + CG_SURNOM + " ».");
                }, () -> {
                    var o = lAutre(mc);
                    return o != null && o.getDisplayName().getString().contains(CG_SURNOM) && attendu(2.5);
                }, 20, "c02-b-voit-le-surnom");
                pas("cg-b-tab", () -> {
                    mc.options.keyPlayerList.setDown(true);
                    filmLegende = "Et dans la liste des joueurs (Tab) aussi.";
                }, () -> tabDe(mc).contains(CG_SURNOM) && attendu(3.0), 15, "c03-b-tab-surnom");
                pas("cg-b-tab-fin", () -> {
                    mc.options.keyPlayerList.setDown(false);
                    poser("b_tab");
                }, () -> true, 3, null);
                attendreDrapeau("cg-attente-depart", "a_parti", 60);
                pas("cg-b-depart-vu", () -> plan("sync-depart-vu", pdv, AUTRE + " se déconnecte, puis revient."),
                        () -> true, 3, null);
                attendreDrapeau("cg-attente-revenu", "a_revenu", 120);
                pas("cg-b-revenu", () -> {
                    regarderLAutre(mc);
                    plan("sync-revenu-vu", pdv, "Il revient : toujours « " + CG_SURNOM + " ».");
                }, () -> {
                    var o = lAutre(mc);
                    return o != null && o.getDisplayName().getString().contains(CG_SURNOM) && attendu(3.0);
                }, 30, "c04-b-surnom-apres-reconnexion");
                pas("cg-b-revenu-pose", () -> poser("b_revenu_vu"), () -> true, 5, null);
            }
        }

        // 2. La cagoule.
        if (DUO_A) {
            pas("cg-a-donnee", () -> {
                plan("sync-cagoule", pdv, "Une cagoule (laine noire et ficelle, sur la table ordinaire).");
                journal("cagoule donnée : " + E2eReseau.rcon("item replace entity " + moi
                        + " hotbar.0 with oneforallsurvival:cagoule"));
                mc.player.getInventory().selected = 0;
            }, () -> mc.player.getMainHandItem().is(dev.oneforallsurvival.identity.IdentityRegistry.CAGOULE.get())
                    && attendu(2.0), 15, "c05-a-cagoule-en-main");
            pas("cg-a-mise", () -> {
                filmLegende = robin + " la met (clic droit).";
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            }, () -> mc.player.getItemBySlot(EquipmentSlot.HEAD).is(dev.oneforallsurvival.identity.IdentityRegistry.CAGOULE.get())
                    && attendu(2.0), 15, null);
            pas("cg-a-mise-pose", () -> poser("a_cagoule"), () -> attendu(2.5), 5, "c06-a-cagoule-portee");
            attendreDrapeau("cg-attente-vu", "b_cache", 60);
            pas("cg-a-accroupi", () -> {
                filmLegende = "Accroupi, rien non plus.";
                mc.options.keyShift.setDown(true);
                poser("a_accroupi");
            }, () -> attendu(3.0), 5, null);
            pas("cg-a-debout", () -> mc.options.keyShift.setDown(false), () -> true, 3, null);
            pas("cg-a-parle", () -> {
                plan("sync-parle", pdv, robin + " parle (Simple Voice Chat).");
                journal("parole : " + E2eReseau.rcon("e2evoix parler " + moi + " 5000"));
                poser("a_parle");
            }, () -> attendu(5.5), 10, null);
            attendreDrapeau("cg-attente-parle-vu", "b_parle_vu", 60);
            pas("cg-a-retire", () -> {
                plan("sync-retire", pdv, robin + " retire la cagoule.");
                journal("retrait : " + E2eReseau.rcon("item replace entity " + moi + " armor.head with air")
                        + " | " + E2eReseau.rcon("give " + moi + " oneforallsurvival:cagoule"));
            }, () -> mc.player.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && attendu(1.0), 15, null);
            pas("cg-a-retire-pose", () -> poser("a_retire"), () -> true, 5, null);
            attendreDrapeau("cg-attente-revient", "b_revient", 60);
        } else {
            attendreDrapeau("cg-attente-cagoule", "a_cagoule", 120);
            pas("cg-b-cache", () -> {
                regarderLAutre(mc);
                plan("sync-cagoule-vu", pdv, "Cagoule sur la tête : plus de nom au-dessus.");
            }, () -> {
                var o = lAutre(mc);
                boolean cache = o != null && dev.oneforallsurvival.identity.NameVisibility.hidesName(o);
                journal(relevCagoule(mc, "cagoule mise"));
                return cache && attendu(3.0);
            }, 20, "c07-b-plus-de-plaque");
            pas("cg-b-tab-cagoule", () -> mc.options.keyPlayerList.setDown(true),
                    () -> attendu(1.5), 5, "c08-b-tab-inchange");
            pas("cg-b-tab-cagoule-fin", () -> {
                mc.options.keyPlayerList.setDown(false);
                poser("b_cache");
            }, () -> true, 3, null);
            attendreDrapeau("cg-attente-accroupi", "a_accroupi", 60);
            pas("cg-b-accroupi", () -> regarderLAutre(mc), () -> {
                var o = lAutre(mc);
                return o != null && o.isCrouching() && attendu(1.5);
            }, 10, "c09-b-accroupi-sans-plaque");
            attendreDrapeau("cg-attente-parle", "a_parle", 60);
            pas("cg-b-parle", () -> {
                regarderLAutre(mc);
                plan("sync-parle-vu", pdv, "Il parle : l'icône de voix, sans nom.");
            }, () -> {
                boolean parle = parleSelonSvc(mc);
                if (parle) {
                    journal(relevCagoule(mc, "pendant la parole"));
                }
                return parle && attendu(1.5);
            }, 15, "c10-b-parle-sans-nom");
            pas("cg-b-parle-hud", () -> {}, () -> parleSelonSvc(mc) ? attendu(1.0) : attendu(0.5), 6,
                    "c11-b-parle-hud");
            pas("cg-b-parle-pose", () -> poser("b_parle_vu"), () -> true, 5, null);
            attendreDrapeau("cg-attente-retire", "a_retire", 60);
            pas("cg-b-revient", () -> {
                regarderLAutre(mc);
                plan("sync-retire-vu", pdv, "Cagoule retirée : le nom revient.");
            }, () -> {
                var o = lAutre(mc);
                boolean revenu = o != null && !dev.oneforallsurvival.identity.NameVisibility.hidesName(o);
                journal(relevCagoule(mc, "cagoule retirée"));
                return revenu && attendu(3.0);
            }, 20, "c12-b-plaque-revenue");
            pas("cg-b-revient-pose", () -> poser("b_revient"), () -> true, 5, null);
        }
        pas("cg-fin", () -> {
            plan("fin", pdv, "");
            poser(r + "_fin");
        }, () -> attendu(2.0), 5, null);
        if (film) {
            pas("cg-film-fin", () -> {
                journal("film : " + (filmCagoule == null ? 0 : filmCagoule.images()) + " images");
                if (filmCagoule != null) {
                    filmCagoule.terminer("");
                    filmCagoule = null;
                }
            }, () -> true, 3, null);
        }
    }

    // --- Mode cagoule-chat : Tab, chat et message de mort d'un joueur cagoulé (suite du 03/12) ----------------------

    /** Les textes du chat de ce client, du plus récent au plus ancien. */
    @SuppressWarnings("unchecked")
    private static List<String> chatDe(Minecraft mc) {
        try {
            Field f = ChatComponent.class.getDeclaredField("allMessages");
            f.setAccessible(true);
            List<String> out = new ArrayList<>();
            for (GuiMessage m : (List<GuiMessage>) f.get(mc.gui.getChat())) {
                out.add(m.content().getString());
            }
            return out;
        } catch (ReflectiveOperationException e) {
            return List.of("(chat illisible : " + e + ")");
        }
    }

    /** Vrai si un message du chat contient {@code texte}, et nomme l'autre « Inconnu masqué » ({@code masque}) ou non. */
    private static boolean chatVu(Minecraft mc, String texte, boolean masque) {
        String inconnu = dev.oneforallsurvival.identity.NameVisibility.maskedName().getString();
        return chatDe(mc).stream().anyMatch(m -> m.contains(texte)
                && (masque ? m.contains(inconnu) && !m.contains(AUTRE) : m.contains(AUTRE) && !m.contains(inconnu)));
    }

    /**
     * Mode {@code cagoule-chat} : a porte la cagoule (posée par la console), b est un joueur ordinaire. b lit
     * « Inconnu masqué » dans le Tab, dans le chat quand a écrit, et dans le message de mort de a. Puis b entre dans
     * l'équipe (op, niveau 2) : il lit le vrai nom dans le Tab et le chat. Les deux joueurs sont ôtés de l'équipe au début.
     */
    private static void composerCagouleChat(Minecraft mc) {
        if (SERVEUR == null || AUTRE.isEmpty()) {
            echec("cagoule-chat", "le mode se joue sur un serveur dédié, avec -PtelephoneShotsAutre");
            return;
        }
        String r = ROLE;
        String moi = nomJoueur(mc);
        String inconnu = dev.oneforallsurvival.identity.NameVisibility.maskedName().getString();
        String bonjour = "Bonjour ! Devinez qui je suis.";
        String encore = "Et maintenant, qui suis-je ?";
        pas("cc-regles", () -> {
            mc.player.connection.sendCommand("gamemode survival");
            mc.options.hideGui = false;
            journal("cagoule-chat : rôle " + r + ", moi " + moi + ", l'autre " + AUTRE + ", hors équipe : "
                    + E2eReseau.rcon("deop " + moi));
        }, () -> attendu(1.5), 10, null);
        pas("cc-pret", () -> poser(r + "_pret"), () -> true, 5, null);
        if (DUO_A) {
            attendreDrapeau("cc-attente-b", "b_pret", 300);
            pas("cc-scene", () -> {
                BlockPos o = mc.player.blockPosition();
                origine = new BlockPos(o.getX(), 150, o.getZ());
                BlockPos p = origine;
                noteServeur = String.join(" | ",
                        E2eReseau.rcon("gamerule logAdminCommands false"),
                        E2eReseau.rcon("gamerule showDeathMessages true"),
                        E2eReseau.rcon("fill " + (p.getX() - 8) + " 149 " + (p.getZ() - 8) + " " + (p.getX() + 10) + " 149 "
                                + (p.getZ() + 8) + " minecraft:grass_block"),
                        E2eReseau.rcon("fill " + (p.getX() - 8) + " 150 " + (p.getZ() - 8) + " " + (p.getX() + 10) + " 153 "
                                + (p.getZ() + 8) + " minecraft:air"),
                        E2eReseau.rcon("time set 6000"),
                        E2eReseau.rcon("gamerule doDaylightCycle false"),
                        E2eReseau.rcon("weather clear"),
                        E2eReseau.rcon("setworldspawn " + p.getX() + " 150 " + p.getZ()),
                        E2eReseau.rcon("tp " + moi + " " + (p.getX() + 0.5) + " 150 " + (p.getZ() + 0.5) + " -90 5"),
                        E2eReseau.rcon("tp " + AUTRE + " " + (p.getX() + 4.5) + " 150 " + (p.getZ() + 0.5) + " 90 5"),
                        E2eReseau.rcon("item replace entity " + moi + " armor.head with oneforallsurvival:cagoule"));
                journal("scène : " + noteServeur);
            }, () -> mc.player.getItemBySlot(EquipmentSlot.HEAD).is(dev.oneforallsurvival.identity.IdentityRegistry.CAGOULE.get())
                    && attendu(2.5), 20, null);
            pas("cc-scene-posee", () -> poser("a_scene"), () -> true, 5, null);
        } else {
            attendreDrapeau("cc-attente-scene", "a_scene", 300);
        }
        pas("cc-regard", () -> {
            regarderLAutre(mc);
            mc.gui.getChat().clearMessages(false);
        }, () -> lAutre(mc) != null && attendu(2.0), 20, null);
        if (DUO_A) {
            attendreDrapeau("cc-attente-tab", "b_tab", 60);
            pas("cc-a-ecrit", () -> mc.player.connection.sendChat(bonjour),
                    () -> chatDe(mc).stream().anyMatch(m -> m.contains(bonjour)) && attendu(2.0), 15, "c21-a-son-chat");
            pas("cc-a-ecrit-pose", () -> {
                journal("chat de a : " + chatDe(mc));
                poser("a_chat");
            }, () -> true, 5, null);
            attendreDrapeau("cc-attente-chat-vu", "b_chat", 60);
            pas("cc-a-mort", () -> journal("mort : " + E2eReseau.rcon("kill " + moi)),
                    () -> mc.player.isDeadOrDying() && attendu(2.0), 15, null);
            pas("cc-a-mort-pose", () -> poser("a_mort"), () -> true, 5, null);
            attendreDrapeau("cc-attente-mort-vue", "b_mort", 60);
            pas("cc-a-reapparait", () -> mc.tell(() -> {
                mc.player.respawn();
                mc.setScreen(null);
            }), () -> mc.player != null && mc.player.isAlive() && mc.screen == null && attendu(2.0), 30, null);
            pas("cc-a-recagoule", () -> journal("cagoule remise : " + E2eReseau.rcon("item replace entity " + moi
                    + " armor.head with oneforallsurvival:cagoule")), () -> mc.player.getItemBySlot(EquipmentSlot.HEAD)
                    .is(dev.oneforallsurvival.identity.IdentityRegistry.CAGOULE.get()) && attendu(1.5), 15, null);
            pas("cc-a-recagoule-pose", () -> poser("a_revenu"), () -> true, 5, null);
            attendreDrapeau("cc-attente-equipe", "b_op", 90);
            pas("cc-a-ecrit-encore", () -> mc.player.connection.sendChat(encore),
                    () -> chatDe(mc).stream().anyMatch(m -> m.contains(encore)) && attendu(1.0), 15, null);
            pas("cc-a-ecrit-encore-pose", () -> poser("a_chat2"), () -> true, 5, null);
            attendreDrapeau("cc-attente-fin-b", "b_fini", 90);
        } else {
            pas("cc-b-tab", () -> mc.options.keyPlayerList.setDown(true), () -> {
                String tab = tabDe(mc);
                return tab.equals(inconnu) && attendu(2.0);
            }, 20, "c20-b-tab-inconnu-masque");
            pas("cc-b-tab-fin", () -> {
                journal("Tab de b, cagoule portée : « " + tabDe(mc) + " »");
                mc.options.keyPlayerList.setDown(false);
                poser("b_tab");
            }, () -> true, 3, null);
            attendreDrapeau("cc-attente-chat", "a_chat", 60);
            pas("cc-b-chat", () -> {}, () -> chatVu(mc, bonjour, true) && attendu(1.5), 15, "c22-b-chat-inconnu-masque");
            pas("cc-b-chat-pose", () -> {
                journal("chat de b : " + chatDe(mc));
                poser("b_chat");
            }, () -> true, 5, null);
            attendreDrapeau("cc-attente-mort", "a_mort", 60);
            pas("cc-b-mort", () -> {}, () -> chatDe(mc).stream().anyMatch(m -> m.contains(inconnu) && !m.contains(AUTRE)
                    && !m.contains(bonjour)) && attendu(1.5), 15, "c23-b-mort-inconnu-masque");
            pas("cc-b-mort-pose", () -> {
                journal("chat de b après la mort : " + chatDe(mc));
                poser("b_mort");
            }, () -> true, 5, null);
            attendreDrapeau("cc-attente-revenu", "a_revenu", 90);
            pas("cc-b-op", () -> journal("b entre dans l'équipe : " + E2eReseau.rcon("op " + moi)),
                    () -> tabDe(mc).equals(AUTRE) && attendu(1.0), 20, null);
            pas("cc-b-op-tab", () -> mc.options.keyPlayerList.setDown(true), () -> attendu(2.0), 5,
                    "c24-b-equipe-tab-vrai-nom");
            pas("cc-b-op-tab-fin", () -> {
                journal("Tab de b, équipe : « " + tabDe(mc) + " »");
                mc.options.keyPlayerList.setDown(false);
                poser("b_op");
            }, () -> true, 3, null);
            attendreDrapeau("cc-attente-chat2", "a_chat2", 60);
            pas("cc-b-chat2", () -> {}, () -> chatVu(mc, encore, false) && attendu(1.5), 15, "c25-b-equipe-chat-vrai-nom");
            pas("cc-b-chat2-pose", () -> {
                journal("chat de b, équipe : " + chatDe(mc) + " ; hors équipe : " + E2eReseau.rcon("deop " + moi));
                poser("b_fini");
            }, () -> true, 5, null);
        }
        pas("cc-fin", () -> poser(r + "_fin"), () -> attendu(1.0), 5, null);
    }

    private static boolean attendu(double secondes) {
        return secondes(debutPasNs) >= secondes;
    }

    /** Les avis « mode simplifié » du chat : {@code attendus} en tout, ouvertures comptées. */
    private static void bilanAvis(Minecraft mc, int attendus) {
        StringBuilder detail = new StringBuilder();
        int tous = 0;
        for (WebFailure f : WebFailure.values()) {
            int n = avisDansLeChat(mc, f.translationKey());
            tous += n;
            if (n > 0) {
                detail.append(' ').append(f.name()).append('=').append(n);
            }
        }
        String bilan = "ouvertures " + ouvertures + ", avis « mode simplifié » dans le chat : " + tous
                + (detail.length() > 0 ? " (" + detail.toString().trim() + ")" : "");
        journal(bilan);
        if (tous != attendus) {
            echec("avis", bilan + ", " + attendus + " attendu(s)");
        }
    }

    @SuppressWarnings("unchecked")
    private static int avisDansLeChat(Minecraft mc, String cle) {
        try {
            Field f = ChatComponent.class.getDeclaredField("allMessages");
            f.setAccessible(true);
            int n = 0;
            for (GuiMessage m : (List<GuiMessage>) f.get(mc.gui.getChat())) {
                if (m.content().getContents() instanceof TranslatableContents t && cle.equals(t.getKey())) {
                    n++;
                }
            }
            return n;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // --- Journal et fin --------------------------------------------------------------------------------------------

    private static void capturer(Minecraft mc, String nom) {
        images.instantane(mc, nom);
        IMAGES.add(nom + ".png");
        var f = mc.getWindow();
        String cadre = mc.screen instanceof PhoneWebScreen w ? " ; cadre " + w.frameRect() + ", agrandissement "
                + String.format(Locale.ROOT, "%.3f", w.pageScale()) + ", boîtes " + w.rects().size()
                : mc.screen instanceof PhoneFallbackScreen r ? " ; cadre " + r.frameRect() + ", page " + r.page()
                : mc.screen != null ? " ; écran " + mc.screen.getClass().getSimpleName() : "";
        journal(String.format(Locale.ROOT, "image %s.png : fenêtre %dx%d, interface %dx%d échelle %.0f%s ; %s", nom,
                f.getWidth(), f.getHeight(), f.getGuiScaledWidth(), f.getGuiScaledHeight(), f.getGuiScale(), cadre,
                resume()));
        ecrireReperes(mc, nom);
    }

    /**
     * À côté de l'image, {@code <nom>.json} : le centre de chaque boîte de la page (MCEF) visible dans le cadre du
     * téléphone, en pourcentage de l'image, au format des repères de l'atelier du wiki ({@code build_visuals.py} les
     * ramène au recadrage).
     */
    private static void ecrireReperes(Minecraft mc, String nom) {
        if (!(mc.screen instanceof PhoneWebScreen w) || !w.pageReady()) {
            return;
        }
        var f = mc.getWindow();
        double k = w.pageScale() / f.getGuiScale();
        Rect c = w.frameRect();
        JsonObject points = new JsonObject();
        for (Map.Entry<String, int[]> e : new java.util.TreeMap<>(w.rects()).entrySet()) {
            int[] b = e.getValue();
            double gx = c.x() + (b[0] + b[2] / 2.0) * k;
            double gy = c.y() + (b[1] + b[3] / 2.0) * k;
            if (b[2] <= 0 || b[3] <= 0 || gx < c.x() || gy < c.y() || gx > c.x() + c.width() || gy > c.y() + c.height()) {
                continue;
            }
            com.google.gson.JsonArray a = new com.google.gson.JsonArray();
            a.add(Math.round(gx * f.getGuiScale() / f.getWidth() * 10000) / 100.0);
            a.add(Math.round(gy * f.getGuiScale() / f.getHeight() * 10000) / 100.0);
            points.add(e.getKey(), a);
        }
        JsonObject o = new JsonObject();
        o.addProperty("image", nom + ".png");
        o.addProperty("largeur", f.getWidth());
        o.addProperty("hauteur", f.getHeight());
        o.addProperty("echelle", (int) f.getGuiScale());
        o.add("reperes", points);
        ecrireFichier(nom + ".json", new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(o) + "\n",
                false);
    }

    private static void echec(String nom, String detail) {
        ECHECS.add(nom + " : " + detail);
        LOG.error("[telephone] FAIL {} : {}", nom, detail);
        if (DUO && !echecPublie && phase != Phase.FIN && (nom.startsWith("exception-") || nom.equals("garde")
                || nom.equals("deconnexion"))) {
            // Seul un arrêt de ce client (exception, garde, déconnexion) est publié : l'autre cesse de m'attendre
            // (attendreDrapeau). Un pas en échec ne l'est pas : les drapeaux suivants sont posés quand même, les autres
            // points restent prouvables.
            echecPublie = true;
            try {
                poser(ROLE + "_echec");
            } catch (IllegalStateException e) {
                LOG.error("[telephone] échec non publié à l'autre client : {}", e.getMessage());
            }
        }
    }

    private static void passer(Phase suivante) {
        journal("phase " + phase + " -> " + suivante);
        phase = suivante;
        debutPhaseNs = System.nanoTime();
        fait = false;
    }

    private static void finir(Minecraft mc) {
        phase = Phase.FIN;
        if (mc.screen instanceof PhoneWebScreen || mc.screen instanceof PhoneFallbackScreen
                || mc.screen instanceof OperatorPanelScreen) {
            mc.setScreen(null);
        }
        if (images != null) {
            images.attendre();
        }
        if (filmCagoule != null) {
            journal("film : " + filmCagoule.images() + " images");
            filmCagoule.terminer("");
            filmCagoule = null;
        }
        List<String> manquantes = TelephoneBilan.manquantes(
                TelephoneBilan.attendues(MODE, SERVEUR != null, web), REUSSIES);
        for (String m : manquantes) {
            echec("etapes", "étape attendue manquante : " + m);
        }
        journal("bilan : " + (ECHECS.isEmpty() ? "TOUT PASSE" : ECHECS.size() + " ECHEC(S) " + ECHECS) + ", "
                + IMAGES.size() + " image(s), " + REUSSIES.size() + " pas réussis");
        ecrireTermine("normale");
        mc.stop();
    }

    private static void journal(String texte) {
        LOG.info("[telephone] [+{}] {}", String.format(Locale.ROOT, "%.3f s", secondes(DEBUT_NS)), texte);
    }

    private static double secondes(long ns) {
        return (System.nanoTime() - ns) / 1e9;
    }

    private static void ecrireFichier(String nom, String texte, boolean ajout) {
        try {
            Path dossier = Minecraft.getInstance().gameDirectory.toPath().resolve(DOSSIER);
            Files.createDirectories(dossier);
            if (ajout) {
                Files.writeString(dossier.resolve(nom), texte, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND);
            } else {
                Files.writeString(dossier.resolve(nom), texte, StandardCharsets.UTF_8);
            }
        } catch (IOException | RuntimeException e) {
            LOG.error("[telephone] {} non écrit", nom, e);
        }
    }

    private static synchronized void ecrireTermine(String fin) {
        if (termineEcrit || DOSSIER == null) {
            return;
        }
        termineEcrit = true;
        String json = "{\"fin\": \"" + fin + "\", \"echecs\": " + ECHECS.size() + ", \"images\": " + IMAGES.size()
                + "}\n";
        try {
            Path dossier = Minecraft.getInstance().gameDirectory.toPath().resolve(DOSSIER);
            Files.createDirectories(dossier);
            Files.writeString(dossier.resolve("termine.json"), json, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            LOG.error("[telephone] termine.json non écrit", e);
        }
    }
}
