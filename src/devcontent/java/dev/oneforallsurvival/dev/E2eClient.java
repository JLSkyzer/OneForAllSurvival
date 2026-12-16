package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.BenchRecipe;
import dev.oneforallsurvival.bench.BenchRegistry;
import dev.oneforallsurvival.bench.client.BenchClientState;
import dev.oneforallsurvival.bench.client.BenchStockScreen;
import dev.oneforallsurvival.bench.client.BenchScreen;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Preuve de bout en bout contre un serveur dédié (développement seulement, jamais empaqueté). Un vrai
 * client se connecte à {@code -Doneforallsurvival.e2e=<hôte>}, se fait Ingénieur par la vraie commande
 * {@code /role}, pose un établi, l'ouvre par un vrai clic droit, commande un craft court, attend le stock,
 * le retire, joue le métier de réparation ({@link E2eReparation}), les vivres ({@link E2eVivres}) et le réseau
 * ({@link E2eReseau}), la protection du lot 5 ({@link E2eProtection}), la vie de la ville du lot 6 ({@link E2eVille}),
 * l'exploration du lot 7 ({@link E2eExploration}), la monnaie, le commerce, le butin des mobs, le trésor et les salaires
 * ({@link E2eMonnaie}, {@link E2eCommerce}, {@link E2eButin}, {@link E2eTresor}), les quêtes ({@link E2eQuetes}), le
 * prélèvement et le fournisseur d'électricité ({@link E2eElectricite}), puis arrête le serveur par {@code /stop}.
 * Avec {@code -Doneforallsurvival.e2e.relance}, après une vraie relance du serveur, il relit ce que la première
 * phase a laissé. Chaque contrôle écrit une ligne {@code PASS} ou {@code FAIL} dans le journal ; le client
 * quitte à la fin.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class E2eClient {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-e2e");
    private static final String HOTE = System.getProperty("oneforallsurvival.e2e");
    private static final boolean ACTIF = HOTE != null && !HOTE.isEmpty();
    private static final boolean RELANCE = System.getProperty("oneforallsurvival.e2e.relance") != null;
    private static final boolean SEULE_PROTECTION = System.getenv("E2E_PROTECTION_SEULE") != null;
    private static final boolean SEULE_VILLE = System.getenv("E2E_VILLE_SEULE") != null;
    private static final boolean SEULE_EXPLORATION = System.getenv("E2E_EXPLORATION_SEULE") != null;
    private static final boolean SEULE_MONNAIE = System.getenv("E2E_MONNAIE_SEULE") != null;
    private static final boolean SEULE_TELEPHONE = System.getenv("E2E_TELEPHONE_SEUL") != null;
    private static final boolean SEULE_SOINS = System.getenv("E2E_SOINS_SEULE") != null;
    private static final boolean SEULE_PAILLASSE = System.getenv("E2E_PAILLASSE_SEULE") != null;
    private static final boolean SEULE_BLESSURES = System.getenv("E2E_BLESSURES_SEULE") != null;
    private static final boolean SEULE_HOPITAL = System.getenv("E2E_HOPITAL_SEULE") != null;
    private static final boolean SEULE_AGRICULTEUR = System.getenv("E2E_AGRICULTEUR_SEUL") != null;
    private static final boolean SEULE_ELEVAGE = System.getenv("E2E_ELEVAGE_SEUL") != null;
    private static final boolean SEULE_CAVE = System.getenv("E2E_CAVE_SEUL") != null;
    private static final boolean SEULE_SERRE = System.getenv("E2E_SERRE_SEULE") != null;
    private static final boolean SEULE_CASINO = System.getenv("E2E_CASINO_SEULE") != null;
    private static final boolean SEULE_PHARMACIE = System.getenv("E2E_PHARMACIE_SEULE") != null;
    private static final boolean SEULE_ATERRE = System.getenv("E2E_ATERRE_SEULE") != null;
    private static final boolean SEULE_POLICE = System.getenv("E2E_POLICE_SEULE") != null;
    private static final boolean SEULE_MAIRIE = System.getenv("E2E_MAIRIE_SEULE") != null;
    private static final int COPIES = 2;
    /**
     * Une connexion réussie prend environ 8 s avec le pack (7,5 à 10,5 s sur 11 relevés du 2026-11-06, de la
     * ligne « connexion » au premier PASS) ; au-delà, on relève l'état du canal.
     */
    private static final double DIAGNOSTIC_CONNEXION_S = 17;

    private enum Phase { TITRE, CONNEXION, CATALOGUE, PROVISIONS, POSER, OUVRIR, COMMANDER, STOCK, OUVRIR_STOCK, PRENDRE,
        REPARATION, VIVRES, RESEAU, PROTECTION, VILLE, EXPLORATION, MONNAIE, COMMERCE, BUTIN, QUETES, TRESOR, ELECTRICITE, TELEPHONE, SOINS, ATERRE, POLICE, MAIRIE, PAILLASSE, BLESSURES, HOPITAL, PHARMACIE, AGRICULTEUR, ELEVAGE, CAVE, SERRE, CASINO, LAMPE_ARRET,
        LAMPE_RELANCE, ARRET, FIN,
        DEPART, DEPART_SORTIE, DEPART_RETOUR }

    private static Phase phase = Phase.TITRE;
    private static long debutPhase = System.nanoTime();
    private static boolean actionFaite;
    private static int echecs;
    private static BenchRecipe recette;
    private static List<ItemStack> cout = new ArrayList<>();
    private static BlockPos banc;
    private static int avantInventaire;
    private static long debutCraft;
    private static int dernierSecondes = -1;
    /** Le stock persiste d'un essai à l'autre : on mesure ce qu'il gagne, pas sa valeur. */
    private static int stockAvant;
    private static int attendusRetrait;

    private static FilmCapture film;
    private static String derniereLigne = "";
    private static boolean diagnosticFait;
    /** Vrai quand le contrôle de la somme de départ (et la reconnexion du premier passage) est fait. */
    private static boolean departFait;

    /**
     * Délai de garde de tout l'essai, en secondes : au-delà, le client se ferme quel que soit l'écran où il est resté
     * (connexion coupée, écran de déconnexion, menu bloqué). Un second fil, qui ne dépend pas de la boucle du jeu, arrête
     * la JVM 40 s plus tard si la fermeture ordinaire n'a pas abouti.
     */
    private static final double GARDE_S = RELANCE ? 900 : 2700;
    private static final long DEBUT_ESSAI_NS = System.nanoTime();
    private static boolean gardeDeclenchee;

    static {
        if (ACTIF) {
            Thread chien = new Thread(() -> {
                try {
                    Thread.sleep((long) ((GARDE_S + 40) * 1000));
                    LOG.error("[e2e] FAIL delai de garde de la JVM depasse : arret force");
                    Runtime.getRuntime().halt(2);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }, "e2e-garde");
            chien.setDaemon(true);
            chien.start();
        }
    }

    private E2eClient() {}

    private static String legende() {
        return switch (phase) {
            case TITRE -> "Client réel : menu principal";
            case CONNEXION -> "Connexion au serveur dédié (127.0.0.1, pas de serveur intégré)";
            case CATALOGUE -> "Le catalogue de l'établi arrive par le réseau, dès la connexion";
            case PROVISIONS -> "Commandes réelles : /role set, /clear, /give";
            case POSER -> "Pose de l'établi par un clic droit";
            case OUVRIR -> "Clic droit sur l'établi : le serveur ouvre l'écran";
            case COMMANDER -> "Commande de 2 crafts à l'établi";
            case STOCK -> "Le serveur fabrique : la file avance, le stock grandit";
            case OUVRIR_STOCK -> "Ouverture du stock";
            case PRENDRE -> "Récupération de la pile fabriquée";
            case REPARATION -> E2eReparation.legende();
            case VIVRES -> E2eVivres.legende();
            case RESEAU -> E2eReseau.legende();
            case PROTECTION -> E2eProtection.legende();
            case VILLE -> E2eVille.legende();
            case EXPLORATION -> E2eExploration.legende();
            case MONNAIE -> E2eMonnaie.legende();
            case COMMERCE -> E2eCommerce.legende();
            case BUTIN -> E2eButin.legende();
            case QUETES -> E2eQuetes.legende();
            case TRESOR -> E2eTresor.legende();
            case ELECTRICITE -> E2eElectricite.legende();
            case TELEPHONE -> E2eTelephone.legende();
            case MAIRIE -> E2eTelephone.legende();
            case DEPART -> "Somme de départ : 500 cuivres à la première connexion, rien de plus après la reconnexion";
            case DEPART_SORTIE, DEPART_RETOUR -> "Le client se déconnecte puis se reconnecte au serveur dédié";
            case BLESSURES -> "Lot M4 : Dev saigne, boite, s'infecte ; paillasse, vrai paracétamol, déconnexion";
            case HOPITAL -> "Lot M5 : hôpital réel, " + E2eHopital.legende();
            case PHARMACIE -> "Lot M6 : lit et pharmacie, " + E2ePharmacie.legende();
            case AGRICULTEUR -> "Lot A de l'agriculteur : " + E2eAgri.legende();
            case ELEVAGE -> "Lot B de l'agriculteur : " + E2eElevage.legende();
            case CAVE -> "Lot C de l'agriculteur : " + E2eCave.legende();
            case SERRE -> "Lot D de l'agriculteur : " + E2eSerre.legende();
            case CASINO -> "Lot C1 du casino : " + E2eCasino.legende();
            case SOINS -> "Lot M1 : Dev sans droits tombe, reste blessé, se reconnecte ; stimpack refusé, médecin simulé";
            case POLICE -> "Lot Policier P1 : matraque sous First Aid, menottes, escorte, fouille, casier";
            case ATERRE -> "Lot M2 : Dev sans droits mis à terre par un joueur, déconnecté à terre, garde-fou ; stéthoscope, défibrillateur";
            case LAMPE_ARRET -> "La lampe est portée au moment de l'arrêt du serveur";
            case LAMPE_RELANCE -> "Relance : la lampe portée à l'arrêt est retirée, les lumières sont comptées";
            case ARRET -> "Arrêt du serveur par /stop";
            default -> "Fin";
        };
    }

    private static String valeurs() {
        return "catalogue " + BenchClientState.catalog().size() + " recettes (gén. " + BenchClientState.generation()
                + ") | file " + BenchClientState.queue().size() + " | stock " + BenchClientState.stockItems()
                + " | vitesses serveur x" + BenchClientState.manualSpeed() + " / x" + BenchClientState.poweredSpeed()
                + (derniereLigne.isEmpty() ? "" : " | " + derniereLigne);
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (!ACTIF || event.phase != TickEvent.Phase.END || film == null) {
            return;
        }
        film.capturer(Minecraft.getInstance(), legende(), valeurs());
    }

    private static void passer(Phase suivante) {
        phase = suivante;
        debutPhase = System.nanoTime();
        actionFaite = false;
    }

    private static double secondes() {
        return (System.nanoTime() - debutPhase) / 1e9;
    }

    private static long dernierSondageNs;
    private static boolean joignable;

    /**
     * Le serveur dédié a-t-il fini de démarrer ? Le port du jeu s'ouvre avant la fin du démarrage (vu : connexion
     * refusée 0,4 s avant « Done ») ; la console RCON, elle, n'écoute qu'après : c'est elle qu'on sonde, une fois par
     * seconde au plus (le menu principal attend), sur le port de {@code run-server/server.properties}. Vrai pour de bon
     * dès la première réponse.
     */
    private static boolean serveurJoignable() {
        if (joignable) {
            return true;
        }
        if (System.nanoTime() - dernierSondageNs < 1_000_000_000L) {
            return false;
        }
        dernierSondageNs = System.nanoTime();
        ServerAddress adresse = ServerAddress.parseString(HOTE);
        java.util.Properties p = new java.util.Properties();
        try (java.io.InputStream in = java.nio.file.Files.newInputStream(Minecraft.getInstance().gameDirectory.toPath()
                .resolve("../run-server/server.properties").normalize())) {
            p.load(in);
        } catch (java.io.IOException e) {
            LOG.info("[e2e] server.properties illisible : {}", e.getMessage());
            return false;
        }
        int port = Integer.parseInt(p.getProperty("rcon.port", "25575"));
        try (java.net.Socket s = new java.net.Socket()) {
            s.connect(new java.net.InetSocketAddress(adresse.getHost(), port), 500);
            joignable = true;
            LOG.info("[e2e] serveur demarre (console RCON joignable sur {}:{})", adresse.getHost(), port);
        } catch (java.io.IOException e) {
            LOG.info("[e2e] serveur pas encore joignable : {}", e.getMessage());
        }
        return joignable;
    }

    /** L'étape du téléphone jouée seule ({@code E2E_TELEPHONE_SEUL}) : elle écrit elle-même l'horloge de sa relance. */
    static boolean telephoneSeul() {
        return SEULE_TELEPHONE;
    }

    /** L'adresse du serveur dédié, pour la reconnexion de l'étape des soins. */
    static String hote() {
        return HOTE;
    }

    static void pass(String texte) {
        LOG.info("[e2e] PASS {}", texte);
    }

    static void fail(String texte) {
        echecs++;
        LOG.error("[e2e] FAIL {}", texte);
        passer(Phase.ARRET);
    }

    /** Un échec consigné sans arrêter l'essai : la suite ne dépend pas du pas qui vient d'échouer. */
    static void failSoft(String texte) {
        echecs++;
        LOG.error("[e2e] FAIL {}", texte);
    }

    @SubscribeEvent
    public static void onChat(ClientChatReceivedEvent event) {
        if (ACTIF) {
            LOG.info("[e2e] chat : {}", event.getMessage().getString());
            String m = event.getMessage().getString();
            derniereLigne = m.length() > 70 ? m.substring(0, 70) : m;
            E2eReparation.recevoir(event.getMessage());
            E2eVivres.recevoir(event.getMessage());
            E2eReseau.recevoir(event.getMessage());
            E2eProtection.recevoir(event.getMessage());
            E2eVille.recevoir(event.getMessage());
            E2eCommerce.recevoir(event.getMessage());
            E2eTresor.recevoir(event.getMessage());
            E2eElectricite.recevoir(event.getMessage());
            E2eTelephone.recevoir(event.getMessage());
            E2eMairie.recevoir(event.getMessage());
            E2eHopital.recevoir(event.getMessage());
            E2ePharmacie.recevoir(event.getMessage());
        }
    }

    @SubscribeEvent
    public static void onSound(net.minecraftforge.client.event.sound.PlaySoundEvent event) {
        if (ACTIF) {
            E2eExploration.sonRecu(event);
        }
    }

    private static int compter(Minecraft mc, Item item) {
        int n = 0;
        for (ItemStack s : mc.player.getInventory().items) {
            if (s.is(item)) {
                n += s.getCount();
            }
        }
        return n;
    }

    private static String cle(Ingredient ingredient) {
        StringBuilder sb = new StringBuilder();
        for (ItemStack s : ingredient.getItems()) {
            sb.append(BuiltInRegistries.ITEM.getKey(s.getItem())).append(',');
        }
        return sb.toString();
    }

    /** La recette la plus courte, sans étiquette, d'au plus quatre ingrédients distincts. */
    private static BenchRecipe choisir() {
        BenchRecipe meilleure = null;
        for (BenchRecipe r : BenchClientState.catalog()) {
            boolean simple = r.ingredients().stream().noneMatch(i -> i.getItems().length != 1);
            Map<String, Integer> distincts = new LinkedHashMap<>();
            r.ingredients().forEach(i -> distincts.merge(cle(i), 1, Integer::sum));
            if (!simple || distincts.size() > 4 || r.ingredients().size() > 6
                    || BuiltInRegistries.ITEM.getKey(r.result().getItem()).getNamespace().equals("oneforallsurvival")) {
                continue;
            }
            if (meilleure == null || r.seconds() < meilleure.seconds()) {
                meilleure = r;
            }
        }
        return meilleure;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (!ACTIF || event.phase != TickEvent.Phase.END || phase == Phase.FIN) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        // Une touche pressée par une personne devant la fenetre (chat, par exemple) ne doit pas fausser l'essai.
        if (mc.level != null && mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen) {
            LOG.info("[e2e] ecran de chat ouvert par une touche etrangere : ferme");
            mc.setScreen(null);
        }
        if (!gardeDeclenchee && (System.nanoTime() - DEBUT_ESSAI_NS) / 1e9 > GARDE_S) {
            gardeDeclenchee = true;
            echecs++;
            LOG.error("[e2e] FAIL delai de garde de l'essai depasse ({} s), phase {}, ecran {} : fermeture du client", GARDE_S, phase, mc.screen);
            LOG.info("[e2e] bilan : {} ECHEC(S)", echecs);
            phase = Phase.FIN;
            if (film != null) {
                film.terminer(echecs + " echec(s)");
            }
            mc.stop();
            return;
        }
        try {
            avancer(mc);
        } catch (RuntimeException e) {
            LOG.error("[e2e] exception en phase {}", phase, e);
            fail("exception en phase " + phase + " : " + e);
        }
        // La réparation a ses propres délais, pas par pas.
        if (phase != Phase.TITRE && phase != Phase.FIN && phase != Phase.ARRET && phase != Phase.REPARATION && phase != Phase.VIVRES
                && phase != Phase.RESEAU && phase != Phase.PROTECTION && phase != Phase.VILLE && phase != Phase.EXPLORATION
                && phase != Phase.MONNAIE && phase != Phase.COMMERCE && phase != Phase.BUTIN && phase != Phase.QUETES && phase != Phase.TRESOR && phase != Phase.ELECTRICITE && phase != Phase.TELEPHONE && phase != Phase.SOINS && phase != Phase.ATERRE && phase != Phase.POLICE && phase != Phase.MAIRIE && phase != Phase.PAILLASSE && phase != Phase.BLESSURES && phase != Phase.HOPITAL && phase != Phase.PHARMACIE && phase != Phase.AGRICULTEUR && phase != Phase.ELEVAGE && phase != Phase.CAVE && phase != Phase.SERRE && phase != Phase.CASINO && phase != Phase.DEPART_RETOUR && secondes() > 180) {
            fail("delai depasse en phase " + phase);
        }
    }

    private static void avancer(Minecraft mc) {
        switch (phase) {
            case TITRE -> {
                // Borne aussi l'attente du serveur au menu (sonde de la console RCON) : au-delà, le client se ferme.
                if (secondes() > 300) {
                    fail("menu principal jamais atteint ou serveur muet en 300 s (console RCON joignable : " + joignable
                            + "), ecran " + mc.screen);
                    return;
                }
                // Premier lancement d'un dossier neuf : l'écran d'accessibilité précède le menu.
                if (mc.getOverlay() == null && mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) {
                    mc.setScreen(new TitleScreen());
                    return;
                }
                if (mc.getOverlay() == null && mc.level == null && mc.screen instanceof TitleScreen) {
                    // Le client peut être lancé en même temps que le serveur (relance : la seconde couveuse du lot 5, dans
                    // les chunks de l'apparition, compte dès le démarrage du serveur) : il attend que le serveur réponde.
                    if (!serveurJoignable()) {
                        return;
                    }
                    mc.options.pauseOnLostFocus = false;
                    mc.options.onboardAccessibility = false;
                    mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                    LOG.info("[e2e] connexion a {}", HOTE);
                    try {
                        film = new FilmCapture(mc.gameDirectory.toPath().resolve(RELANCE ? "frames-e2e-relance" : "frames-e2e"),
                                "One For All Survival | serveur dédié");
                    } catch (java.io.IOException e) {
                        throw new IllegalStateException(e);
                    }
                    if (RELANCE) {
                        LOG.info("[e2e] phase de relance : relecture de ce que la premiere phase a laisse");
                    }
                    ConnectScreen.startConnecting(mc.screen, mc, ServerAddress.parseString(HOTE),
                            new ServerData("e2e", HOTE, false), false);
                    passer(Phase.CONNEXION);
                }
            }
            case CONNEXION -> {
                if (mc.screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen) {
                    fail("ecran de deconnexion pendant la connexion : " + mc.screen.getTitle().getString());
                    return;
                }
                if (mc.player == null && secondes() > 90) {
                    fail("connexion non etablie en 90 s, ecran " + mc.screen);
                    return;
                }
                if (mc.player != null && mc.level != null) {
                    if (mc.getSingleplayerServer() == null) {
                        pass("connecte a un serveur distant (aucun serveur integre) : " + mc.getCurrentServer().ip);
                    } else {
                        fail("serveur integre present : ce n'est pas un serveur dedie");
                        return;
                    }
                    passer(Phase.CATALOGUE);
                } else if (!diagnosticFait && secondes() > DIAGNOSTIC_CONNEXION_S) {
                    diagnosticFait = true;
                    diagnostiquerLaConnexion(mc);
                }
            }
            case CATALOGUE -> {
                // Le monde d'essai a des monstres : un essai précédent peut s'être terminé joueur mort.
                if (mc.player.isDeadOrDying()) {
                    LOG.info("[e2e] joueur mort a la connexion : reapparition");
                    mc.player.respawn();
                    return;
                }
                // Le catalogue doit arriver a la connexion, sans qu'aucun etabli n'ait ete ouvert.
                if (!BenchClientState.catalog().isEmpty()) {
                    if (!departFait && RELANCE && (SEULE_TELEPHONE || SEULE_PROTECTION || SEULE_SOINS || SEULE_ATERRE || SEULE_POLICE || SEULE_MAIRIE || SEULE_PAILLASSE || SEULE_BLESSURES || SEULE_HOPITAL || SEULE_PHARMACIE || SEULE_AGRICULTEUR || SEULE_ELEVAGE || SEULE_CAVE || SEULE_SERRE || SEULE_CASINO)) {
                        // L'étape jouée seule (téléphone ou lot 5) n'a pas joué le lot E1 : e2e-monnaie.txt est celui d'un
                        // autre monde, la somme de départ ne se relit pas ici (elle l'est au passage complet).
                        LOG.info("[e2e] relance d'une etape seule : somme de depart non relue (lot E1 non joue)");
                        departFait = true;
                    }
                    if (!departFait) {
                        pass("catalogue recu par le reseau a la connexion : " + BenchClientState.catalog().size()
                                + " recettes, generation " + BenchClientState.generation() + ", apres " + String.format("%.1f", secondes()) + " s");
                        // Le lot E1 d'abord : les autres lots vident l'inventaire, donc la somme de départ se contrôle avant.
                        E2eMonnaie.commencerDepart();
                        passer(Phase.DEPART);
                        return;
                    }
                    if (SEULE_CAVE) {
                        // L'étape de la cave seule (variable d'environnement E2E_CAVE_SEUL).
                        if (RELANCE) {
                            E2eCave.relance();
                        } else {
                            E2eCave.premierePhase();
                        }
                        passer(Phase.CAVE);
                    } else if (SEULE_ELEVAGE) {
                        // L'étape de l'éleveur seule (variable d'environnement E2E_ELEVAGE_SEUL).
                        if (RELANCE) {
                            E2eElevage.relance();
                        } else {
                            E2eElevage.premierePhase();
                        }
                        passer(Phase.ELEVAGE);
                    } else if (SEULE_CASINO) {
                        // L'étape du casino (lot C1) seule (variable d'environnement E2E_CASINO_SEULE).
                        if (RELANCE) {
                            E2eCasino.relance();
                        } else {
                            E2eCasino.premierePhase();
                        }
                        passer(Phase.CASINO);
                    } else if (SEULE_SERRE) {
                        // L'étape de la serre (lot D de l'agriculteur) seule (variable d'environnement E2E_SERRE_SEULE).
                        if (RELANCE) {
                            E2eSerre.relance();
                        } else {
                            E2eSerre.premierePhase();
                        }
                        passer(Phase.SERRE);
                    } else if (SEULE_AGRICULTEUR) {
                        // L'étape de l'agriculteur seule (variable d'environnement E2E_AGRICULTEUR_SEUL).
                        if (RELANCE) {
                            E2eAgri.relance();
                        } else {
                            E2eAgri.premierePhase();
                        }
                        passer(Phase.AGRICULTEUR);
                    } else if (SEULE_PHARMACIE) {
                        // L'étape du lit et de la pharmacie seule (variable d'environnement E2E_PHARMACIE_SEULE) : le
                        // premier passage laisse la perche et les machines garnies, la relance les relit.
                        if (RELANCE) {
                            E2ePharmacie.relance();
                        } else {
                            E2ePharmacie.premierePhase();
                        }
                        passer(Phase.PHARMACIE);
                    } else if (SEULE_HOPITAL) {
                        // L'étape de l'hôpital seule (variable d'environnement E2E_HOPITAL_SEULE) : le premier passage
                        // laisse le traitement figé, la relance le relit.
                        if (RELANCE) {
                            E2eHopital.relance();
                        } else {
                            E2eHopital.premierePhase();
                        }
                        passer(Phase.HOPITAL);
                    } else if (SEULE_BLESSURES) {
                        // L'étape des blessures seule (variable d'environnement E2E_BLESSURES_SEULE) : Dev finit blessé, la
                        // relance retrouve ses blessures.
                        if (RELANCE) {
                            E2eBlessures.relance();
                        } else {
                            E2eBlessures.premierePhase(true);
                        }
                        passer(Phase.BLESSURES);
                    } else if (SEULE_PAILLASSE) {
                        // L'étape de la paillasse seule (variable d'environnement E2E_PAILLASSE_SEULE).
                        if (RELANCE) {
                            E2ePaillasse.relance();
                        } else {
                            E2ePaillasse.premierePhase();
                        }
                        passer(Phase.PAILLASSE);
                    } else if (SEULE_MAIRIE) {
                        // L'étape de la mairie seule (variable d'environnement E2E_MAIRIE_SEULE), au premier passage (avec le
                        // minuit) et à la relance.
                        if (RELANCE) {
                            E2eMairie.relancePhase();
                        } else {
                            E2eMairie.premierePhase(true, false);
                        }
                        passer(Phase.MAIRIE);
                    } else if (SEULE_POLICE) {
                        // L'étape de la police seule (variable d'environnement E2E_POLICE_SEULE) : le figurant reste
                        // menotté à la fin du premier passage, la relance le relit.
                        if (RELANCE) {
                            E2ePolice.relance();
                        } else {
                            E2ePolice.premierePhase(true);
                        }
                        passer(Phase.POLICE);
                    } else if (SEULE_ATERRE) {
                        // L'étape du joueur à terre seule (variable d'environnement E2E_ATERRE_SEULE) : Dev finit le premier
                        // passage à terre, la relance le relit à terre puis le garde-fou le relève.
                        if (RELANCE) {
                            E2eATerre.relance();
                        } else {
                            E2eATerre.premierePhase(true);
                        }
                        passer(Phase.ATERRE);
                    } else if (SEULE_SOINS) {
                        // L'étape des soins seule (variable d'environnement E2E_SOINS_SEULE) : Dev finit le premier passage
                        // blessé, la relance le relit blessé puis le soigne.
                        if (RELANCE) {
                            E2eSoins.relance();
                        } else {
                            E2eSoins.premierePhase(true);
                        }
                        passer(Phase.SOINS);
                    } else if (SEULE_TELEPHONE) {
                        // L'étape du téléphone seule (variable d'environnement E2E_TELEPHONE_SEUL), au premier passage et à la relance.
                        if (RELANCE) {
                            E2eTelephone.relance();
                        } else {
                            E2eTelephone.premierePhase();
                        }
                        passer(Phase.TELEPHONE);
                    } else if (SEULE_MONNAIE) {
                        // Les étapes de l'économie seules (variable d'environnement E2E_MONNAIE_SEULE) : E1, E2, E4, E5 puis E3 au
                        // premier passage ; à la relance, E2 d'abord (voir la phase COMMERCE), puis E1, E3, E4, et E5 en dernier.
                        if (RELANCE) {
                            E2eCommerce.relance();
                            passer(Phase.COMMERCE);
                        } else {
                            E2eMonnaie.premierePhase();
                            passer(Phase.MONNAIE);
                        }
                    } else if (SEULE_EXPLORATION) {
                        // Essai de mise au point de l'étape du lot 7 seule (variable d'environnement E2E_EXPLORATION_SEULE).
                        if (RELANCE) {
                            passer(Phase.LAMPE_RELANCE);
                        } else {
                            E2eExploration.premierePhase();
                            passer(Phase.EXPLORATION);
                        }
                    } else if (SEULE_VILLE) {
                        // Essai de mise au point de l'étape du lot 6 seule (variable d'environnement E2E_VILLE_SEULE).
                        if (RELANCE) {
                            E2eVille.relance();
                        } else {
                            E2eVille.premierePhase();
                        }
                        passer(Phase.VILLE);
                    } else if (SEULE_PROTECTION) {
                        // Essai de mise au point de l'étape du lot 5 seule (variable d'environnement E2E_PROTECTION_SEULE).
                        if (RELANCE) {
                            E2eProtection.relance();
                        } else {
                            E2eProtection.premierePhase();
                        }
                        passer(Phase.PROTECTION);
                    } else if (RELANCE) {
                        // La lampe portée à l'arrêt est retirée en premier (trois secondes), puis l'étape du lot 5 : le compteur de
                        // coupure de la couveuse court tant que le monde tourne.
                        passer(Phase.LAMPE_RELANCE);
                    } else {
                        passer(Phase.PROVISIONS);
                    }
                } else if (secondes() > 40) {
                    fail("aucun catalogue recu 40 s apres la connexion");
                }
            }
            case DEPART -> {
                E2eMonnaie.Suite suite = E2eMonnaie.depart(mc, RELANCE);
                if (phase != Phase.DEPART) {
                    return;
                }
                if (suite == E2eMonnaie.Suite.FINI) {
                    departFait = true;
                    passer(Phase.CATALOGUE);
                } else if (suite == E2eMonnaie.Suite.RECONNECTER) {
                    passer(Phase.DEPART_SORTIE);
                }
            }
            case DEPART_SORTIE -> {
                if (!actionFaite) {
                    LOG.info("[e2e] deconnexion du client (premier passage, controle de la somme de depart)");
                    mc.level.disconnect();
                    mc.clearLevel();
                    mc.setScreen(new TitleScreen());
                    actionFaite = true;
                    return;
                }
                if (mc.getOverlay() == null && mc.level == null && mc.screen instanceof TitleScreen && secondes() > 2) {
                    LOG.info("[e2e] reconnexion a {}", HOTE);
                    ConnectScreen.startConnecting(mc.screen, mc, ServerAddress.parseString(HOTE), new ServerData("e2e", HOTE, false), false);
                    passer(Phase.DEPART_RETOUR);
                } else if (secondes() > 60) {
                    fail("titre jamais atteint apres la deconnexion, ecran " + mc.screen);
                }
            }
            case DEPART_RETOUR -> {
                if (mc.screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen) {
                    fail("ecran de deconnexion pendant la reconnexion : " + mc.screen.getTitle().getString());
                    return;
                }
                if (mc.player != null && mc.level != null && !BenchClientState.catalog().isEmpty()) {
                    pass("client reconnecte au serveur dedie apres " + String.format("%.1f", secondes()) + " s");
                    E2eMonnaie.commencerDepart();
                    passer(Phase.DEPART);
                } else if (secondes() > 120) {
                    fail("reconnexion non etablie en 120 s, ecran " + mc.screen);
                }
            }
            case PROVISIONS -> {
                String nom = mc.player.getGameProfile().getName();
                if (!actionFaite) {
                    recette = choisir();
                    if (recette == null) {
                        fail("aucune recette simple au catalogue");
                        return;
                    }
                    LOG.info("[e2e] recette choisie : {} ({} s), resultat {}", recette.id(), recette.seconds(),
                            recette.result());
                    // Le joueur est en survie : pas de monstres pendant l'essai.
                    mc.player.connection.sendCommand("difficulty peaceful");
                    // Une aire plate autour du joueur : il a pu réapparaître n'importe où, les essais précédents laissent des blocs.
                    BlockPos ici = mc.player.blockPosition();
                    mc.player.connection.sendCommand("fill " + (ici.getX() - 6) + " " + ici.getY() + " " + (ici.getZ() - 6) + " "
                            + (ici.getX() + 6) + " " + (ici.getY() + 4) + " " + (ici.getZ() + 6) + " air");
                    mc.player.connection.sendCommand("fill " + (ici.getX() - 6) + " " + (ici.getY() - 1) + " " + (ici.getZ() - 6) + " "
                            + (ici.getX() + 6) + " " + (ici.getY() - 1) + " " + (ici.getZ() + 6) + " stone");
                    mc.player.connection.sendCommand("role set " + nom + " ingenieur");
                    mc.player.connection.sendCommand("clear " + nom);
                    mc.player.connection.sendCommand("give " + nom + " oneforallsurvival:engineer_bench");
                    cout = new ArrayList<>();
                    Map<String, ItemStack> lignes = new LinkedHashMap<>();
                    for (Ingredient i : recette.ingredients()) {
                        ItemStack s = i.getItems()[0];
                        lignes.merge(cle(i), s.copyWithCount(COPIES), (a, b) -> {
                            a.grow(COPIES);
                            return a;
                        });
                    }
                    for (ItemStack s : lignes.values()) {
                        cout.add(s);
                        mc.player.connection.sendCommand("give " + nom + " "
                                + BuiltInRegistries.ITEM.getKey(s.getItem()) + " " + s.getCount());
                    }
                    actionFaite = true;
                    return;
                }
                boolean pret = compter(mc, BenchRegistry.ENGINEER_BENCH_ITEM.get()) >= 1;
                for (ItemStack s : cout) {
                    pret &= compter(mc, s.getItem()) >= s.getCount();
                }
                if (pret) {
                    pass("commandes /role et /give executees par le serveur, provisions recues");
                    passer(Phase.POSER);
                } else if (secondes() > 30) {
                    fail("provisions non recues");
                }
            }
            case POSER -> {
                if (secondes() < 1.5) {
                    return;
                }
                var joueur = mc.player;
                int fente = -1;
                for (int i = 0; i < 9; i++) {
                    if (joueur.getInventory().getItem(i).is(BenchRegistry.ENGINEER_BENCH_ITEM.get())) {
                        fente = i;
                    }
                }
                if (fente < 0) {
                    fail("l'etabli n'est pas dans la barre d'action");
                    return;
                }
                joueur.getInventory().selected = fente;
                BlockPos pieds = joueur.blockPosition();
                BlockPos cible = null;
                // Forge refuse un clic au-delà de 4,5 + 1,5 blocs de l'oeil : rester à 4 blocs au plus des pieds,
                // dans toutes les directions (les établis des essais précédents occupent les premières places).
                double meilleure = Double.MAX_VALUE;
                for (int dx = -4; dx <= 4; dx++) {
                    for (int dz = -4; dz <= 4; dz++) {
                        double dist = dx * dx + dz * dz;
                        if (dist < 4 || dist > 16 || dist >= meilleure) {
                            continue;
                        }
                        BlockPos p = pieds.offset(dx, 0, dz);
                        if (mc.level.getBlockState(p.below()).isSolidRender(mc.level, p.below())
                                && mc.level.getBlockState(p).isAir() && mc.level.getBlockState(p.above()).isAir()) {
                            cible = p;
                            meilleure = dist;
                        }
                    }
                }
                if (cible == null) {
                    fail("aucun emplacement libre autour du joueur " + pieds);
                    return;
                }
                BlockPos sol = cible.below();
                var res = mc.gameMode.useItemOn(joueur, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false));
                banc = cible;
                LOG.info("[e2e] pose en {} : {}", cible, res);
                passer(Phase.OUVRIR);
            }
            case OUVRIR -> {
                if (!actionFaite) {
                    if (!mc.level.getBlockState(banc).is(BenchRegistry.ENGINEER_BENCH.get())) {
                        if (secondes() > 10) {
                            fail("l'etabli n'a pas ete pose en " + banc);
                        }
                        return;
                    }
                    pass("etabli pose par un clic droit reel en " + banc);
                    var res = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(banc), Direction.UP, banc, false));
                    LOG.info("[e2e] clic droit sur l'etabli : {}", res);
                    actionFaite = true;
                    debutPhase = System.nanoTime();
                    return;
                }
                if (mc.screen instanceof BenchScreen) {
                    pass("ecran de l'etabli ouvert par clic droit reel (role Ingenieur accepte par le serveur)");
                    passer(Phase.COMMANDER);
                } else if (secondes() > 15) {
                    fail("l'ecran ne s'est pas ouvert, ecran actuel : " + mc.screen);
                }
            }
            case COMMANDER -> {
                if (secondes() < 1.0 || !(mc.screen instanceof BenchScreen ecran)) {
                    return;
                }
                avantInventaire = compter(mc, cout.get(0).getItem());
                stockAvant = BenchClientState.stockItems();
                boolean trouvee = ecran.selectById(recette.id());
                ecran.setQuantity(COPIES);
                LOG.info("[e2e] selection de la recette : {} ; {} recettes montrees", trouvee, ecran.shownRecipes().size());
                ecran.order();
                debutCraft = System.nanoTime();
                LOG.info("[e2e] commande de {} x {} ; {} : {} avant", COPIES, recette.id(), cout.get(0).getItem(),
                        avantInventaire);
                passer(Phase.STOCK);
            }
            case STOCK -> {
                if (!actionFaite) {
                    if (secondes() < 2) {
                        return;
                    }
                    int apres = compter(mc, cout.get(0).getItem());
                    if ((int) secondes() != dernierSecondes) {
                        dernierSecondes = (int) secondes();
                        LOG.info("[e2e] attente : {} {} en inventaire, file {}", apres, cout.get(0).getItem(),
                                BenchClientState.queue().size());
                        if (dernierSecondes == 3) {
                            StringBuilder sb = new StringBuilder();
                            for (int i = 0; i < mc.player.getInventory().items.size(); i++) {
                                ItemStack st = mc.player.getInventory().items.get(i);
                                if (!st.isEmpty()) {
                                    sb.append(i).append('=').append(st).append(' ');
                                }
                            }
                            LOG.info("[e2e] inventaire client : {}", sb);
                            mc.player.connection.sendCommand("data get entity " + mc.player.getGameProfile().getName() + " Inventory");
                        }
                    }
                    if (apres >= avantInventaire || BenchClientState.queue().isEmpty()) {
                        if (secondes() > 15) {
                            fail("commande non prise en compte : " + apres + " apres, file " + BenchClientState.queue().size());
                        }
                        return;
                    }
                    pass("commande acceptee : ingredients preleves (" + avantInventaire + " -> " + apres
                            + "), file de " + BenchClientState.queue().size() + " fabrication(s), vitesses serveur main x"
                            + BenchClientState.manualSpeed() + " / alimente x" + BenchClientState.poweredSpeed());
                    actionFaite = true;
                }
                int attendus = recette.result().getCount() * COPIES;
                if (BenchClientState.stockItems() >= stockAvant + attendus) {
                    pass("craft termine cote serveur : stock " + stockAvant + " -> " + BenchClientState.stockItems() + " objet(s) apres "
                            + String.format("%.1f", (System.nanoTime() - debutCraft) / 1e9) + " s");
                    passer(Phase.OUVRIR_STOCK);
                } else if (secondes() > 120) {
                    fail("stock toujours a " + BenchClientState.stockItems() + " apres 120 s");
                }
            }
            case OUVRIR_STOCK -> {
                if (!actionFaite) {
                    if (!(mc.screen instanceof BenchScreen ecran)) {
                        fail("ecran de l'etabli ferme : " + mc.screen);
                        return;
                    }
                    int[] p = ecran.hoverPoint("stock");
                    mc.screen.mouseClicked(p[0], p[1], 0);
                    actionFaite = true;
                    return;
                }
                if (mc.screen instanceof BenchStockScreen s && s.getMenu().totalStacks() >= 1) {
                    pass("ecran de stock ouvert : " + s.getMenu().totalStacks() + " pile(s)");
                    passer(Phase.PRENDRE);
                } else if (secondes() > 15) {
                    fail("stock non ouvert, ecran : " + mc.screen);
                }
            }
            case PRENDRE -> {
                if (!(mc.screen instanceof BenchStockScreen s)) {
                    return;
                }
                if (!actionFaite) {
                    int fente = -1;
                    for (int i = 0; i < s.getMenu().slots.size() && fente < 0; i++) {
                        if (s.getMenu().slots.get(i).getItem().is(recette.result().getItem())) {
                            fente = i;
                        }
                    }
                    if (fente < 0) {
                        fail("aucune pile de " + recette.result().getItem() + " dans le stock");
                        return;
                    }
                    attendusRetrait = s.getMenu().slots.get(fente).getItem().getCount();
                    avantInventaire = compter(mc, recette.result().getItem());
                    LOG.info("[e2e] retrait de la pile {} : {}", fente, s.getMenu().slots.get(fente).getItem());
                    mc.gameMode.handleInventoryMouseClick(s.getMenu().containerId, fente, 0, ClickType.QUICK_MOVE, mc.player);
                    actionFaite = true;
                    return;
                }
                int gagne = compter(mc, recette.result().getItem()) - avantInventaire;
                if (gagne >= attendusRetrait && gagne >= recette.result().getCount() * COPIES) {
                    pass("stock retire : +" + gagne + " " + recette.result().getItem() + " dans l'inventaire");
                    E2eReparation.premierePhase();
                    passer(Phase.REPARATION);
                } else if (secondes() > 15) {
                    fail("retrait : +" + gagne + " au lieu de " + attendusRetrait);
                }
            }
            case REPARATION -> {
                if (E2eReparation.avancer(mc) && phase == Phase.REPARATION) {
                    if (RELANCE) {
                        E2eVivres.relance();
                    } else {
                        E2eVivres.premierePhase();
                    }
                    passer(Phase.VIVRES);
                }
            }
            case VIVRES -> {
                if (E2eVivres.avancer(mc) && phase == Phase.VIVRES) {
                    if (RELANCE) {
                        E2eReseau.relance();
                    } else {
                        E2eReseau.premierePhase();
                    }
                    passer(Phase.RESEAU);
                }
            }
            case RESEAU -> {
                if (E2eReseau.avancer(mc) && phase == Phase.RESEAU) {
                    // Le lot 6 avant le lot 5 au premier passage : le compteur de coupure de la seconde couveuse (lot 5) court
                    // tant que le monde tourne, et son étape doit finir juste avant l'arrêt du serveur.
                    if (RELANCE) {
                        E2eVille.relance();
                    } else {
                        E2eVille.premierePhase();
                    }
                    passer(Phase.VILLE);
                }
            }
            case PROTECTION -> {
                if (E2eProtection.avancer(mc) && phase == Phase.PROTECTION) {
                    if (RELANCE && !SEULE_PROTECTION) {
                        E2eReparation.relance();
                        passer(Phase.REPARATION);
                    } else if (SEULE_PROTECTION) {
                        passer(Phase.ARRET);
                    } else {
                        // Premier passage : le joueur porte la lampe juste avant /stop (quelques secondes seulement).
                        passer(Phase.LAMPE_ARRET);
                    }
                }
            }
            case VILLE -> {
                if (E2eVille.avancer(mc) && phase == Phase.VILLE) {
                    if (SEULE_VILLE) {
                        passer(Phase.ARRET);
                    } else if (RELANCE) {
                        E2eExploration.relance();
                        passer(Phase.EXPLORATION);
                    } else {
                        // Le lot 7 avant le lot 5 : l'étape du lot 5 finit juste avant l'arrêt du serveur.
                        E2eExploration.premierePhase();
                        passer(Phase.EXPLORATION);
                    }
                }
            }
            case EXPLORATION -> {
                if (E2eExploration.avancer(mc) && phase == Phase.EXPLORATION) {
                    if (RELANCE) {
                        E2eCommerce.relance();
                        passer(Phase.COMMERCE);
                    } else if (SEULE_EXPLORATION) {
                        passer(Phase.LAMPE_ARRET);
                    } else {
                        // Le lot E1 avant le lot 5 : l'étape du lot 5 finit juste avant l'arrêt du serveur.
                        E2eMonnaie.premierePhase();
                        passer(Phase.MONNAIE);
                    }
                }
            }
            case MONNAIE -> {
                if (E2eMonnaie.avancer(mc) && phase == Phase.MONNAIE) {
                    if (RELANCE) {
                        // Le lot E3 en dernier à la relance : son étape injecte de l'argent au trésor et paie les salaires dus,
                        // ce qui changerait les comptes que relisent les étapes de la monnaie et du commerce.
                        E2eTresor.relance();
                        passer(Phase.TRESOR);
                    } else {
                        // Le lot E2 juste après le lot E1, dont il reprend le monde (registre, second joueur).
                        E2eCommerce.premierePhase();
                        passer(Phase.COMMERCE);
                    }
                }
            }
            case COMMERCE -> {
                if (E2eCommerce.avancer(mc) && phase == Phase.COMMERCE) {
                    if (RELANCE) {
                        // À la relance, l'étape du commerce passe avant celle de la monnaie : la première reconnexion du second
                        // joueur après l'arrêt doit être la sienne, pour lire la livraison de son attente et l'avis de paiement.
                        E2eMonnaie.relance();
                        passer(Phase.MONNAIE);
                    } else {
                        // Le lot E4 (butin) entre E2 et E3 : la réécriture des références d'E1 et d'E2 faite à la fin d'E3 compte
                        // déjà les pièces du butin, que Dev range dans son coffre-fort.
                        E2eButin.premierePhase();
                        passer(Phase.BUTIN);
                    }
                }
            }
            case BUTIN -> {
                if (E2eButin.avancer(mc) && phase == Phase.BUTIN) {
                    // Les quêtes (E5) après le butin : au premier passage avant le trésor (E3), dont la réécriture des références
                    // d'E1 et d'E2 compte déjà les pièces des quêtes ; à la relance en dernier (réclamations et saut d'horloge au
                    // lundi après tous les contrôles exacts des autres étapes).
                    if (RELANCE) {
                        // L'électricité (E6) avant les quêtes, qui restent les dernières : ses contrôles relisent les prélèvements
                        // faits au démarrage, Dev vide la caisse du poste après les contrôles exacts des autres étapes.
                        E2eElectricite.relance();
                        passer(Phase.ELECTRICITE);
                    } else {
                        E2eQuetes.premierePhase();
                        passer(Phase.QUETES);
                    }
                }
            }
            case QUETES -> {
                if (E2eQuetes.avancer(mc) && phase == Phase.QUETES) {
                    if (RELANCE) {
                        // La mairie en dernier à la relance : son achat taxé vient après tous les contrôles exacts.
                        E2eMairie.relancePhase();
                        passer(Phase.MAIRIE);
                    } else {
                        // Le téléphone (T2) après les quêtes et juste avant le trésor : il note le tarif du lendemain avant
                        // que le trésor n'avance l'horloge de deux minuits (le tarif entre en vigueur au démarrage de la relance).
                        E2eTelephone.premierePhase();
                        passer(Phase.TELEPHONE);
                    }
                }
            }
            case TRESOR -> {
                if (E2eTresor.avancer(mc) && phase == Phase.TRESOR) {
                    if (RELANCE) {
                        // Le butin en dernier à la relance : ses nouvelles pièces viennent après tous les contrôles exacts.
                        E2eButin.relance();
                        passer(Phase.BUTIN);
                    } else {
                        // La mairie juste après le trésor, dont elle reprend le bloc ; elle ne joue aucun minuit.
                        E2eMairie.premierePhase(false, !SEULE_MONNAIE);
                        passer(Phase.MAIRIE);
                    }
                }
            }
            case MAIRIE -> {
                if (E2eTelephone.avancer(mc) && phase == Phase.MAIRIE) {
                    if (RELANCE && !SEULE_MAIRIE) {
                        // La paillasse (lot M3) après la mairie à la relance : elle ne fait que relire.
                        E2ePaillasse.relance();
                        passer(Phase.PAILLASSE);
                    } else if (RELANCE || SEULE_MAIRIE) {
                        passer(Phase.ARRET);
                    } else {
                        // L'électricité (E6) après le trésor : les deux minuits de l'horloge du trésor factureraient sinon le jour de
                        // l'essai avant l'arrêt ; ils tombent ainsi au démarrage de la relance (scénario d'acceptation).
                        E2eElectricite.premierePhase();
                        passer(Phase.ELECTRICITE);
                    }
                }
            }
            case ELECTRICITE -> {
                if (E2eElectricite.avancer(mc) && phase == Phase.ELECTRICITE) {
                    if (RELANCE) {
                        // Le téléphone après l'électricité, avant les quêtes qui restent les dernières.
                        E2eTelephone.relance();
                        passer(Phase.TELEPHONE);
                    } else if (SEULE_MONNAIE) {
                        passer(Phase.ARRET);
                    } else if (System.getenv("E2E_SANS_SOINS") != null) {
                        // Contrôle A/B : le passage complet sans l'étape des soins.
                        E2eProtection.premierePhase();
                        passer(Phase.PROTECTION);
                    } else {
                        // Les soins (lot M1) juste avant le lot 5, qui reste le dernier avant l'arrêt du serveur ; ils rendent
                        // Dev soigné, opérateur et à son rôle.
                        E2eSoins.premierePhase(false);
                        passer(Phase.SOINS);
                    }
                }
            }
            case SOINS -> {
                if (E2eSoins.avancer(mc) && phase == Phase.SOINS) {
                    if (SEULE_SOINS) {
                        passer(Phase.ARRET);
                    } else {
                        // Le joueur à terre (lot M2) après les soins, avant le lot 5 qui reste le dernier avant l'arrêt.
                        E2eATerre.premierePhase(false);
                        passer(Phase.ATERRE);
                    }
                }
            }
            case ATERRE -> {
                if (E2eATerre.avancer(mc) && phase == Phase.ATERRE) {
                    if (SEULE_ATERRE) {
                        passer(Phase.ARRET);
                    } else {
                        // La police (lot P1) après le joueur à terre ; elle rend Dev opérateur et à son rôle.
                        E2ePolice.premierePhase(false);
                        passer(Phase.POLICE);
                    }
                }
            }
            case POLICE -> {
                if (E2ePolice.avancer(mc) && phase == Phase.POLICE) {
                    if (SEULE_POLICE) {
                        passer(Phase.ARRET);
                    } else {
                        // La paillasse (lot M3) après la police, avant le lot 5 qui reste le dernier ; elle rend Dev à son
                        // sac, à son rôle et opérateur.
                        E2ePaillasse.premierePhase();
                        passer(Phase.PAILLASSE);
                    }
                }
            }
            case PAILLASSE -> {
                if (E2ePaillasse.avancer(mc) && phase == Phase.PAILLASSE) {
                    if (SEULE_PAILLASSE) {
                        passer(Phase.ARRET);
                    } else if (RELANCE) {
                        // L'hôpital (lot M5) après la paillasse à la relance : il relit sa salle, à l'écart.
                        E2eHopital.relance();
                        passer(Phase.HOPITAL);
                    } else {
                        // Les blessures (lot M4) après la paillasse ; elles rendent Dev à son sac, à son rôle et opérateur.
                        E2eBlessures.premierePhase(false);
                        passer(Phase.BLESSURES);
                    }
                }
            }
            case BLESSURES -> {
                if (E2eBlessures.avancer(mc) && phase == Phase.BLESSURES) {
                    if (SEULE_BLESSURES) {
                        passer(Phase.ARRET);
                    } else {
                        // L'hôpital (lot M5) après les blessures ; il rend Dev soigné, à son rôle et opérateur.
                        E2eHopital.premierePhase();
                        passer(Phase.HOPITAL);
                    }
                }
            }
            case HOPITAL -> {
                if (E2eHopital.avancer(mc) && phase == Phase.HOPITAL) {
                    if (SEULE_HOPITAL) {
                        passer(Phase.ARRET);
                    } else if (RELANCE) {
                        // Le lit et la pharmacie (lot M6) après l'hôpital à la relance : ils relisent leur chambre.
                        E2ePharmacie.relance();
                        passer(Phase.PHARMACIE);
                    } else {
                        // Le lit et la pharmacie (lot M6) après l'hôpital ; ils rendent Dev à son rôle et opérateur.
                        E2ePharmacie.premierePhase();
                        passer(Phase.PHARMACIE);
                    }
                }
            }
            case PHARMACIE -> {
                if (E2ePharmacie.avancer(mc) && phase == Phase.PHARMACIE) {
                    if (SEULE_PHARMACIE) {
                        passer(Phase.ARRET);
                    } else if (RELANCE) {
                        // L'agriculteur (lot A) en dernier à la relance : il relit son grenier.
                        E2eAgri.relance();
                        passer(Phase.AGRICULTEUR);
                    } else {
                        // L'agriculteur (lot A) après la pharmacie ; il rend Dev à son sac, à son rôle et opérateur.
                        E2eAgri.premierePhase();
                        passer(Phase.AGRICULTEUR);
                    }
                }
            }
            case SERRE -> {
                if (E2eSerre.avancer(mc) && phase == Phase.SERRE) {
                    passer(Phase.ARRET);
                }
            }
            case CASINO -> {
                if (E2eCasino.avancer(mc) && phase == Phase.CASINO) {
                    passer(Phase.ARRET);
                }
            }
            case AGRICULTEUR -> {
                if (E2eAgri.avancer(mc) && phase == Phase.AGRICULTEUR) {
                    if (SEULE_AGRICULTEUR) {
                        passer(Phase.ARRET);
                    } else if (RELANCE) {
                        // L'éleveur (lot B) relit son enclos, sa mangeoire et son abreuvoir à la relance.
                        E2eElevage.relance();
                        passer(Phase.ELEVAGE);
                    } else {
                        // L'éleveur (lot B) après l'agriculteur ; il rend Dev à son sac, à son rôle et opérateur.
                        E2eElevage.premierePhase();
                        passer(Phase.ELEVAGE);
                    }
                }
            }
            case ELEVAGE -> {
                if (E2eElevage.avancer(mc) && phase == Phase.ELEVAGE) {
                    if (SEULE_ELEVAGE) {
                        passer(Phase.ARRET);
                    } else if (RELANCE) {
                        // La cave (lot C) relit son vin en cours et sa meule entamée à la relance.
                        E2eCave.relance();
                        passer(Phase.CAVE);
                    } else {
                        // La cave (lot C) après l'éleveur ; elle rend Dev à son sac, à son rôle et opérateur.
                        E2eCave.premierePhase();
                        passer(Phase.CAVE);
                    }
                }
            }
            case CAVE -> {
                if (E2eCave.avancer(mc) && phase == Phase.CAVE) {
                    if (SEULE_CAVE || RELANCE) {
                        passer(Phase.ARRET);
                    } else {
                        // Les blessures et l'hôpital ont écrit au dossier de Dev ce que la paillasse relit après la relance.
                        E2ePaillasse.renoterDossier(mc);
                        E2eProtection.premierePhase();
                        passer(Phase.PROTECTION);
                    }
                }
            }
            case TELEPHONE -> {
                if (E2eTelephone.avancer(mc) && phase == Phase.TELEPHONE) {
                    if (SEULE_TELEPHONE) {
                        passer(Phase.ARRET);
                    } else if (RELANCE) {
                        E2eQuetes.relance();
                        passer(Phase.QUETES);
                    } else {
                        // Le lot E3 après le téléphone, dont il reprend le monde (coffre-fort de Dev, registre).
                        E2eTresor.premierePhase();
                        passer(Phase.TRESOR);
                    }
                }
            }
            case LAMPE_ARRET -> {
                if (E2eExploration.armerLaLampe(mc) && phase == Phase.LAMPE_ARRET) {
                    passer(Phase.ARRET);
                }
            }
            case LAMPE_RELANCE -> {
                if (E2eExploration.relanceLampe(mc) && phase == Phase.LAMPE_RELANCE) {
                    if (SEULE_EXPLORATION) {
                        E2eExploration.relance();
                        passer(Phase.EXPLORATION);
                    } else {
                        E2eProtection.relance();
                        passer(Phase.PROTECTION);
                    }
                }
            }
            case ARRET -> {
                if (!actionFaite) {
                    LOG.info("[e2e] bilan : {}", echecs == 0 ? "TOUT PASSE" : echecs + " ECHEC(S)");
                    mc.options.keyShift.setDown(false);
                    if (mc.player != null) {
                        mc.setScreen(null);
                        // D'abord : le joueur doit être opérateur pour que les commandes de rangement et /stop passent.
                        // Le lot 6 d'abord : après un échec sous la douche, le joueur n'est plus opérateur, et un joueur qui n'est
                        // pas opérateur est expulsé « pour spam » dès qu'il envoie une dizaine de commandes d'affilée.
                        E2eCave.rangerAvantArret(mc);
                        E2eElevage.noterAvantArret(mc);
                        E2eElevage.rangerAvantArret(mc);
                        E2eSerre.rangerAvantArret(mc);
                        E2eCasino.rangerAvantArret(mc);
                        E2eAgri.rangerAvantArret(mc);
                        E2ePharmacie.rangerAvantArret(mc);
                        E2eHopital.rangerAvantArret(mc);
                        E2eBlessures.rangerAvantArret(mc);
                        E2ePaillasse.rangerAvantArret(mc);
                        E2eMairie.rangerAvantArret(mc);
                        E2ePolice.rangerAvantArret(mc);
                        E2eATerre.rangerAvantArret(mc);
                        E2eSoins.rangerAvantArret(mc);
                        E2eVille.rangerAvantArret(mc);
                        E2eMonnaie.rangerAvantArret(mc);
                        E2eCommerce.rangerAvantArret(mc);
                        E2eTresor.rangerAvantArret(mc);
                        E2eButin.rangerAvantArret(mc);
                        E2eQuetes.rangerAvantArret(mc);
                        E2eElectricite.rangerAvantArret(mc);
                        E2eTelephone.rangerAvantArret(mc);
                        E2eExploration.rangerAvantArret(mc);
                        E2eProtection.rangerAvantArret(mc);
                        E2eVivres.rangerAvantArret(mc);
                        E2eReseau.rangerAvantArret(mc);
                        mc.player.connection.sendCommand("stop");
                        LOG.info("[e2e] /stop envoye");
                    }
                    actionFaite = true;
                    return;
                }
                // Le serveur ferme la connexion ; sinon, on quitte au bout de 30 s.
                if (mc.level == null || secondes() > 30) {
                    phase = Phase.FIN;
                    if (film != null) {
                        film.terminer(echecs == 0 ? null : echecs + " echec(s)");
                    }
                    LOG.info("[e2e] fin du client");
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    /**
     * Le client cale-t-il à la connexion ? Relevé du canal, la question restée ouverte au lot 1 : lecture
     * coupée, inscription au sélecteur, lecture en attente. Tout par réflexion : rien de cela n'est une API.
     */
    private static void diagnostiquerLaConnexion(Minecraft mc) {
        try {
            if (!(mc.screen instanceof ConnectScreen)) {
                LOG.info("[e2e-diag] {} s apres le debut : ecran {}", DIAGNOSTIC_CONNEXION_S, mc.screen);
                return;
            }
            java.lang.reflect.Field champ = ConnectScreen.class.getDeclaredField("connection");
            champ.setAccessible(true);
            net.minecraft.network.Connection connexion = (net.minecraft.network.Connection) champ.get(mc.screen);
            if (connexion == null) {
                LOG.info("[e2e-diag] pas encore de connexion");
                return;
            }
            java.lang.reflect.Field canal = net.minecraft.network.Connection.class.getDeclaredField("channel");
            canal.setAccessible(true);
            io.netty.channel.Channel c = (io.netty.channel.Channel) canal.get(connexion);
            StringBuilder sb = new StringBuilder("canal ").append(c == null ? "null" : c.getClass().getSimpleName());
            if (c != null) {
                sb.append(" open=").append(c.isOpen()).append(" active=").append(c.isActive())
                        .append(" autoRead=").append(c.config().isAutoRead());
                java.lang.reflect.Method cle = io.netty.channel.nio.AbstractNioChannel.class.getDeclaredMethod("selectionKey");
                cle.setAccessible(true);
                java.nio.channels.SelectionKey k = (java.nio.channels.SelectionKey) cle.invoke(c);
                sb.append(" interestOps=").append(k.interestOps()).append(" readyOps=").append(k.readyOps());
                java.lang.reflect.Field attente = io.netty.channel.nio.AbstractNioChannel.class.getDeclaredField("readPending");
                attente.setAccessible(true);
                sb.append(" readPending=").append(attente.getBoolean(c));
            }
            LOG.info("[e2e-diag] {} s, ecran de connexion toujours ouvert : {}", DIAGNOSTIC_CONNEXION_S, sb);
            // Expérience (-Doneforallsurvival.e2e.relire) : si la lecture a été retirée, un simple read() la remet-il ?
            if (c != null && Boolean.getBoolean("oneforallsurvival.e2e.relire")) {
                LOG.info("[e2e-diag] channel.read() demande par l'experience");
                c.read();
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("[e2e-diag] releve impossible", e);
        }
    }
}
