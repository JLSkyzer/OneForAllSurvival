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

    private enum Phase { ATTENTE_TITRE, ENTREE, ATTENTE_JOUEUR, JEU, SORTIE, RETOUR, FIN }

    /** Une étape : attendre {@code attente} secondes depuis la précédente, puis agir. */
    private record Etape(double attente, String nom, Consumer<Minecraft> action) {}

    private static final long DEBUT_NS = System.nanoTime();
    private static final List<String> IMAGES = new ArrayList<>();
    private static final List<String> ECHECS = new ArrayList<>();
    private static final List<Etape> ETAPES = new ArrayList<>();

    private static Phase phase = Phase.ATTENTE_TITRE;
    private static long debutPhaseNs = System.nanoTime();
    private static boolean fait;
    private static int indice;
    private static FilmCapture images;
    private static volatile JoueurDeTest patient;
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
                    journal("étape " + e.nom());
                    e.action().accept(mc);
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
        if (BLESSE) {
            blesse("1280x720", 1280, 720, 2);
            blesse("320x240", 640, 480, 2);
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
    private static void surLeServeur(Minecraft mc, Consumer<ServerPlayer> action) {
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
    private static void clicSouris(Minecraft mc) {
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
    private static void souris(Minecraft mc, double gx, double gy) {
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

    // --- Outils ----------------------------------------------------------------------------------------------------

    private static void commande(MinecraftServer serveur, String ligne) {
        serveur.execute(() -> {
            int r = serveur.getCommands().performPrefixedCommand(serveur.createCommandSourceStack().withSuppressedOutput(), ligne);
            if (r == 0) {
                LOG.warn("[soin-essai] commande « {} » : 0", ligne);
            }
        });
    }

    private static void capturer(Minecraft mc, String nom, String quoi) {
        var f = mc.getWindow();
        images.instantane(mc, nom);
        IMAGES.add(nom + ".png");
        journal(String.format(Locale.ROOT, "image %s.png : %s (fenêtre %dx%d, GUI %dx%d)", nom, quoi, f.getWidth(),
                f.getHeight(), f.getGuiScaledWidth(), f.getGuiScaledHeight()));
    }

    private static void echec(String nom, String detail) {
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

    private static void journal(String texte) {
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
