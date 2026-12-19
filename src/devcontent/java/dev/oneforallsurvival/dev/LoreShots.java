package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.client.title.LostIslandTitleScreen;
import dev.oneforallsurvival.client.web.WebAvailability;
import dev.oneforallsurvival.lore.LoreCatalog;
import dev.oneforallsurvival.lore.LoreDocument;
import dev.oneforallsurvival.lore.LoreDocumentBlock;
import dev.oneforallsurvival.lore.LoreRegistry;
import dev.oneforallsurvival.lore.client.LoreWebScreen;
import com.mojang.blaze3d.platform.InputConstants;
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
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;
import net.minecraft.client.CameraType;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;

/**
 * Essai réel des documents de lore (développement seulement). Activé par {@code -Doneforallsurvival.loreShots=<dossier>}
 * ({@code -PloreShots=<dossier>}, relatif au dossier du jeu) ; {@code -Doneforallsurvival.loreShots.film=true}
 * ({@code -PloreShotsFilm}) rejoue un parcours court et capture à 10 images par seconde au lieu des images fixes.
 *
 * <p>Le client crée un monde plat neuf, créatif, SANS droits d'opérateur, pose les 22 documents (blocs) sur deux rangées,
 * puis joue : l'onglet créatif « Lore » ; un gros plan de chacun des 22 modèles ; objets en main, en cadre, au sol,
 * dans la barre ; un vrai clic droit (touche « utiliser ») sur un bloc posé, dans le vide avec l'objet en main, sur un
 * bloc quelconque avec l'objet (lit sans poser) ; accroupi + clic droit (pose). Avec MCEF la page doit s'afficher
 * ({@link LoreWebScreen}), défiler et se fermer par Échap ; sans MCEF le document s'écrit dans
 * {@code lostisland-lecture/} et l'avis ne vient qu'une fois. Chaque contrôle est écrit au journal ({@code [lore-essai]}).
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class LoreShots {
    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-lore-essai");
    private static final String DOSSIER = System.getProperty("oneforallsurvival.loreShots");
    private static final boolean ACTIF = DOSSIER != null && !DOSSIER.isBlank();
    private static final boolean FILM = Boolean.getBoolean("oneforallsurvival.loreShots.film");
    /** Réglage des transformations d'affichage : des candidats essayés en mémoire sur les modèles chargés. */
    private static final boolean REGLAGE = Boolean.getBoolean("oneforallsurvival.loreShots.reglage");
    static final String MONDE = "lostisland-essai-lore";
    private static final double GARDE_S = 900;

    private enum Phase { TITRE, ENTREE, JOUEUR, ETAPES, SORTIE, RETOUR, FIN }

    /** Un pas : une action jouée une fois, {@code tenir} à chaque image, puis une condition attendue, puis une image. */
    private record Pas(String nom, Runnable action, Runnable tenir, BooleanSupplier fini, double delai, String image,
            String legende) {}

    private static final long DEBUT_NS = System.nanoTime();
    private static final List<String> ECHECS = new ArrayList<>();
    private static final List<String> IMAGES = new ArrayList<>();
    private static final List<Pas> PAS = new ArrayList<>();
    private static Phase phase = Phase.TITRE;
    private static long debutPhaseNs = System.nanoTime();
    private static boolean fait;
    private static int indice;
    private static boolean joue;
    private static long debutPasNs;
    private static FilmCapture images;
    private static volatile boolean termineEcrit;
    private static volatile BlockPos base;
    private static String legendeCourante = "";
    private static boolean mcef;

    static {
        if (ACTIF) {
            Thread chien = new Thread(() -> {
                try {
                    Thread.sleep((long) ((GARDE_S + 40) * 1000));
                    LOG.error("[lore-essai] FAIL délai de garde de la JVM dépassé : arrêt forcé");
                    ecrireTermine("garde de la JVM");
                    Runtime.getRuntime().halt(2);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }, "lore-essai-garde");
            chien.setDaemon(true);
            chien.start();
        }
    }

    private LoreShots() {}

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
            LOG.error("[lore-essai] exception à la phase {}", phase, e);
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
                    mcef = ModList.get().isLoaded("mcef");
                    if (mcef && !WebAvailability.ready() && s < 240) {
                        return; // MCEF s'initialise tout seul à l'écran titre
                    }
                    mc.options.pauseOnLostFocus = false; // en mémoire seulement
                    try {
                        images = new FilmCapture(mc.gameDirectory.toPath().resolve(DOSSIER), "Lost Island | lore");
                    } catch (IOException e) {
                        throw new IllegalStateException(e);
                    }
                    journal("titre atteint (" + mc.screen.getClass().getSimpleName() + "), mcef chargé " + mcef
                            + ", disponibilité " + WebAvailability.failure() + " après "
                            + String.format(Locale.ROOT, "%.1f s", s));
                    passer(Phase.ENTREE);
                } else if (s > 600) {
                    echec("titre", "titre jamais atteint (écran " + mc.screen + ")");
                    finir(mc);
                }
            }
            case ENTREE -> entrer(mc);
            case JOUEUR -> {
                if (mc.player != null && mc.level != null && mc.getSingleplayerServer() != null && mc.screen == null) {
                    mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                    mc.getTutorial().stop();
                    mc.getWindow().setWindowed(1280, 720);
                    mc.options.guiScale().set(2); // en mémoire seulement
                    mc.resizeDisplay();
                    composer(mc);
                    passer(Phase.ETAPES);
                } else if (s > 180) {
                    echec("monde", "joueur absent après 180 s");
                    finir(mc);
                }
            }
            case ETAPES -> etapes(mc);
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
        }
        mc.tell(() -> {
            LevelSettings reglages = new LevelSettings(MONDE, GameType.CREATIVE, false, Difficulty.PEACEFUL, false,
                    new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(MONDE, reglages, new WorldOptions(0L, false, false),
                    acces -> acces.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                            .createWorldDimensions());
            passer(Phase.JOUEUR);
        });
    }

    // --- La scène --------------------------------------------------------------------------------------------------

    private static List<LoreDocument> docs() {
        return LoreCatalog.get().all();
    }

    /** Position du bloc du document de rang {@code i} : deux rangées au sud du joueur. */
    private static BlockPos posDoc(int i) {
        BlockPos b = base;
        return i < 14 ? new BlockPos(b.getX() - 13 + 2 * i, b.getY(), b.getZ() + 8)
                : new BlockPos(b.getX() - 7 + 2 * (i - 14), b.getY(), b.getZ() + 11);
    }

    private static void poserLaScene(Minecraft mc) {
        IntegratedServer srv = mc.getSingleplayerServer();
        srv.execute(() -> {
            ServerLevel lvl = srv.overworld();
            ServerPlayer sp = srv.getPlayerList().getPlayers().get(0);
            BlockPos b = sp.blockPosition();
            lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, srv);
            lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, srv);
            lvl.setDayTime(6000);
            sp.getAbilities().flying = true;
            sp.onUpdateAbilities();
            base = b;
            int i = 0;
            for (LoreDocument d : docs()) {
                BlockPos p = posDoc(i++);
                lvl.setBlock(p, LoreRegistry.entry(d.id()).block().get().defaultBlockState()
                        .setValue(LoreDocumentBlock.FACING, Direction.NORTH), 3);
            }
            // un mur de pierre pour les cadres, au sud
            for (int x = b.getX() - 1; x <= b.getX() + 6; x++) {
                for (int y = b.getY(); y <= b.getY() + 2; y++) {
                    lvl.setBlock(new BlockPos(x, y, b.getZ() + 16), Blocks.SMOOTH_STONE.defaultBlockState(), 3);
                }
            }
            String[] cadres = {"MAT-001", "MAT-002", "MAT-006", "AUD-001", "COM-001", "COM-003"};
            for (int k = 0; k < cadres.length; k++) {
                ItemFrame frame = new ItemFrame(lvl, new BlockPos(b.getX() + k, b.getY() + (k % 2), b.getZ() + 15), Direction.NORTH);
                frame.setItem(new ItemStack(LoreRegistry.entry(cadres[k]).item().get()), false);
                lvl.addFreshEntity(frame);
            }
            String[] sol = {"MAT-004", "AUD-002", "COM-004"};
            for (int k = 0; k < sol.length; k++) {
                ItemEntity e = new ItemEntity(lvl, b.getX() + 8.5 + k, b.getY() + 0.3, b.getZ() + 13.5,
                        new ItemStack(LoreRegistry.entry(sol[k]).item().get()));
                e.setPickUpDelay(32767);
                e.setDeltaMovement(0, 0, 0);
                lvl.addFreshEntity(e);
            }
            String[] barre = {"MAT-001", "MAT-002", "MAT-006", "MAT-005", "AUD-001", "AUD-003", "COM-001", "COM-002", "COM-004"};
            for (int k = 0; k < 9; k++) {
                sp.getInventory().setItem(k, new ItemStack(LoreRegistry.entry(barre[k]).item().get()));
            }
            journal("scène posée en " + b);
        });
    }

    private static boolean sceneVue(Minecraft mc) {
        if (base == null || mc.level == null) {
            return false;
        }
        for (int i : new int[] {0, 13, 21}) {
            BlockState e = mc.level.getBlockState(posDoc(i));
            if (!(e.getBlock() instanceof LoreDocumentBlock)) {
                return false;
            }
        }
        return mc.level.getEntitiesOfClass(ItemFrame.class, new net.minecraft.world.phys.AABB(base).inflate(40)).size() >= 6;
    }

    // --- Caméra ----------------------------------------------------------------------------------------------------

    /** Place l'œil du joueur en (x, y, z), le regard à (yaw, pitch) ; tenu à chaque image. */
    private static void oeil(Minecraft mc, double x, double y, double z, float yaw, float pitch) {
        var p = mc.player;
        p.getAbilities().flying = true;
        p.setPos(x, y - p.getEyeHeight(), z);
        p.setDeltaMovement(0, 0, 0);
        p.setYRot(yaw);
        p.setXRot(pitch);
        p.yRotO = yaw;
        p.xRotO = pitch;
        p.yHeadRot = yaw;
        p.yHeadRotO = yaw;
        p.yBodyRot = yaw;
        p.yBodyRotO = yaw;
        p.xo = p.getX();
        p.yo = p.getY();
        p.zo = p.getZ();
    }

    /** Œil à 1,0 bloc au nord et 1,2 bloc au-dessus du bloc {@code p}, regard vers son centre (clic droit possible). */
    private static Runnable gros(Minecraft mc, int rang, double recul, double haut) {
        float pitch = (float) Math.toDegrees(Math.atan2(haut - 0.1, recul)); // œil au moins à 1,62 bloc du sol : les pieds ne sont jamais dans le sol (le serveur recalerait le joueur)
        return () -> {
            BlockPos p = posDoc(rang);
            oeil(mc, p.getX() + 0.5, p.getY() + haut, p.getZ() + 0.5 - recul, 0.0F, pitch);
        };
    }

    private static boolean pres(Minecraft mc, int rang) {
        return mc.player != null
                && mc.player.getEyePosition().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(posDoc(rang))) < 2.6;
    }

    // --- Les pas ---------------------------------------------------------------------------------------------------

    private static void composer(Minecraft mc) {
        pas("scene", () -> poserLaScene(mc), () -> {}, () -> sceneVue(mc), 40, null, "Les 22 documents sont posés");
        pas("attente-chunks", () -> {}, () -> {}, () -> attendu(2.0), 5, null, "");
        if (REGLAGE) {
            composerReglage(mc);
            return;
        }
        if (FILM) {
            composerFilm(mc);
            return;
        }
        // 1. onglet créatif, joueur sans aucun droit
        pas("droits", () -> {}, () -> {}, () -> true, 1, null, "");
        pas("onglet", () -> {
            boolean droits = mc.player.hasPermissions(2);
            journal("droits d'opérateur du joueur d'essai : " + droits + " (doit être faux)");
            if (droits) {
                echec("droits", "le joueur d'essai a des droits : l'essai ne prouve rien");
            }
            mc.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), false));
        }, () -> {}, () -> mc.screen instanceof CreativeModeInventoryScreen && attendu(0.7), 10, null, "");
        pas("onglet-lore", () -> choisirOnglet(mc), () -> {}, () -> attendu(1.2), 5, "01-onglet-lore", "");
        pas("onglet-ferme", () -> mc.setScreen(null), () -> {}, () -> mc.screen == null, 5, null, "");
        // 2. vue d'ensemble
        pas("ensemble", () -> {}, () -> oeil(mc, base.getX() + 0.5, base.getY() + 7.5, base.getZ() - 1.0, 0.0F, 38.0F),
                () -> attendu(1.5), 8, "02-ensemble", "");
        // 3. gros plan de chaque modèle
        int n = docs().size();
        for (int i = 0; i < n; i++) {
            LoreDocument d = docs().get(i);
            int r = i;
            pas("gros-" + d.id(), () -> {}, gros(mc, r, 1.0, 1.75), () -> pres(mc, r) && attendu(0.6), 8, "doc-" + d.id(), "");
        }
        // 4. objets : barre d'action et main, première et troisième personne
        pas("main-1", () -> mc.player.getInventory().selected = 0, () -> oeil(mc, base.getX() + 0.5, base.getY() + 3.0,
                base.getZ() + 0.5, 0.0F, 15.0F), () -> attendu(1.5), 8, "03-main-carnet", "");
        pas("main-2", () -> mc.player.getInventory().selected = 4, () -> oeil(mc, base.getX() + 0.5, base.getY() + 3.0,
                base.getZ() + 0.5, 0.0F, 15.0F), () -> attendu(1.5), 8, "03-main-cassette", "");
        pas("main-3", () -> mc.player.getInventory().selected = 6, () -> oeil(mc, base.getX() + 0.5, base.getY() + 3.0,
                base.getZ() + 0.5, 0.0F, 15.0F), () -> attendu(1.5), 8, "03-main-dossier", "");
        pas("main-4", () -> mc.player.getInventory().selected = 2, () -> oeil(mc, base.getX() + 0.5, base.getY() + 3.0,
                base.getZ() + 0.5, 0.0F, 15.0F), () -> attendu(1.5), 8, "03-main-classeur", "");
        pas("troisieme-personne", () -> {
            mc.player.getInventory().selected = 0;
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }, () -> oeil(mc, base.getX() + 0.5, base.getY() + 3.0, base.getZ() + 0.5, 0.0F, 15.0F), () -> attendu(1.5), 8,
                "04-main-troisieme-personne", "");
        pas("premiere-personne", () -> mc.options.setCameraType(CameraType.FIRST_PERSON), () -> {}, () -> attendu(0.3), 3,
                null, "");
        pas("cadres", () -> {}, () -> oeil(mc, base.getX() + 2.5, base.getY() + 1.9, base.getZ() + 12.8, 0.0F, 8.0F),
                () -> attendu(2.0), 8, "05-cadres", "");
        pas("sol", () -> {}, () -> oeil(mc, base.getX() + 9.5, base.getY() + 2.2, base.getZ() + 11.0, 0.0F, 38.0F),
                () -> attendu(2.0), 8, "06-objets-au-sol", "");
        // 5. clic droit sur un bloc posé : MAT-001, AUD-001, COM-001
        for (String id : new String[] {"MAT-001", "AUD-001", "COM-001"}) {
            int rang = rangDe(id);
            pas("avant-clic-" + id, () -> mc.player.getInventory().selected = 8 /* COM-004 : sans effet sur le bloc */,
                    gros(mc, rang, 1.0, 1.75), () -> pres(mc, rang) && viseLeBloc(mc, rang) && attendu(0.8), 8, null, "");
            pas("clic-bloc-" + id, () -> clic(mc), gros(mc, rang, 1.0, 1.75), () -> ouvert(mc, id), 25, null, "");
            documentOuvert(mc, id, "bloc");
        }
        // 6. clic droit avec l'objet : dans le vide, sur un bloc quelconque (lit sans poser)
        pas("objet-vide-AUD-003", () -> mc.player.getInventory().selected = 5,
                () -> oeil(mc, base.getX() + 0.5, base.getY() + 3.0, base.getZ() + 0.5, 0.0F, -50.0F),
                () -> attendu(0.8), 5, null, "");
        pas("clic-vide-AUD-003", () -> clic(mc),
                () -> oeil(mc, base.getX() + 0.5, base.getY() + 3.0, base.getZ() + 0.5, 0.0F, -50.0F), () -> ouvert(mc, "AUD-003"), 25,
                null, "");
        documentOuvert(mc, "AUD-003", "objet-vide");
        pas("objet-sol-COM-001", () -> mc.player.getInventory().selected = 6,
                () -> oeil(mc, base.getX() + 0.5, base.getY() + 2.6, base.getZ() - 2.0, 0.0F, 55.0F),
                () -> attendu(0.8), 5, null, "");
        pas("clic-sol-COM-001", () -> {
            marqueBlocs = compter(mc);
            clic(mc);
        }, () -> oeil(mc, base.getX() + 0.5, base.getY() + 2.6, base.getZ() - 2.0, 0.0F, 55.0F), () -> ouvert(mc, "COM-001"), 25,
                null, "");
        documentOuvert(mc, "COM-001", "objet-sol");
        pas("rien-pose", () -> {
            int apres = compter(mc);
            journal("documents posés avant/après le clic debout sur le sol : " + marqueBlocs + " / " + apres);
            if (apres != marqueBlocs) {
                echec("rien-pose", "un document a été posé sans accroupi : " + marqueBlocs + " -> " + apres);
            }
        }, () -> {}, () -> true, 1, null, "");
        // 7. accroupi + clic droit : pose
        pas("accroupi-pose", () -> {
            marqueBlocs = compter(mc);
            mc.options.keyShift.setDown(true);
        }, () -> oeil(mc, base.getX() + 0.5, base.getY() + 2.6, base.getZ() - 2.0, 0.0F, 55.0F),
                () -> attendu(0.7), 5, null, "");
        pas("accroupi-clic", () -> clic(mc), () -> oeil(mc, base.getX() + 0.5, base.getY() + 2.6, base.getZ() - 2.0, 0.0F, 55.0F),
                () -> compter(mc) == marqueBlocs + 1 || attendu(6.0), 8, null, "");
        pas("accroupi-verif", () -> {
            mc.options.keyShift.setDown(false);
            int apres = compter(mc);
            journal("documents posés avant/après accroupi + clic : " + marqueBlocs + " / " + apres + " ; écran " + mc.screen);
            if (apres != marqueBlocs + 1) {
                echec("accroupi-pose", "pose attendue : " + (marqueBlocs + 1) + ", vu " + apres);
            }
            if (mc.screen != null) {
                echec("accroupi-pose", "poser ne doit rien ouvrir, écran " + mc.screen);
            }
        }, () -> oeil(mc, base.getX() + 0.5, base.getY() + 2.6, base.getZ() - 2.0, 0.0F, 55.0F), () -> attendu(1.2), 5,
                "07-pose-accroupi", "");
        pas("bilan-avis", () -> {
            int avis = avisDansLeChat(mc, "message.oneforallsurvival.lore.fallback");
            journal("avis « fallback » de lore dans le chat : " + avis + " (attendu " + (mcef ? 0 : 1) + ")");
            if (avis != (mcef ? 0 : 1)) {
                echec("avis", "avis de repli vus " + avis + ", attendu " + (mcef ? 0 : 1));
            }
        }, () -> {}, () -> true, 1, "08-chat", "");
    }

    private static int marqueBlocs;
    private static boolean traceClic;

    /** Documents posés dans un cube autour de la base, sans les 22 de la scène. */
    private static int compter(Minecraft mc) {
        int n = 0;
        BlockPos b = base;
        for (int x = -6; x <= 6; x++) {
            for (int z = -6; z <= 6; z++) {
                for (int y = -1; y <= 1; y++) {
                    if (mc.level.getBlockState(b.offset(x, y, z)).getBlock() instanceof LoreDocumentBlock) {
                        n++;
                    }
                }
            }
        }
        return n;
    }

    private static int rangDe(String id) {
        for (int i = 0; i < docs().size(); i++) {
            if (docs().get(i).id().equals(id)) {
                return i;
            }
        }
        throw new IllegalStateException(id);
    }

    private static boolean viseLeBloc(Minecraft mc, int rang) {
        return mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult h && h.getBlockPos().equals(posDoc(rang));
    }

    /** Un vrai clic droit : la touche « utiliser » est cliquée, le jeu la traite au tic suivant. */
    private static void clic(Minecraft mc) {
        KeyMapping.click(mc.options.keyUse.getKey());
        journal("clic droit : touche " + mc.options.keyUse.getKey().getName() + ", clics en attente " + clics(mc)
                + ", mains occupées " + mc.player.isHandsBusy() + ", visée " + mc.hitResult + ", main "
                + mc.player.getMainHandItem());
    }

    private static int clics(Minecraft mc) {
        try {
            Field c = KeyMapping.class.getDeclaredField("clickCount");
            c.setAccessible(true);
            return c.getInt(mc.options.keyUse);
        } catch (ReflectiveOperationException e) {
            return -1;
        }
    }

    private static boolean ouvert(Minecraft mc, String id) {
        if (mc.screen instanceof LoreWebScreen) {
            return true;
        }
        if (!mcef) {
            return Files.exists(mc.gameDirectory.toPath().resolve("lostisland-lecture").resolve(id + ".html"))
                    && secondes(debutPasNs) > 0.5;
        }
        return false;
    }

    /** Contrôles et images de la page ouverte (avec MCEF), puis Échap ; sans MCEF, le fichier du repli. */
    private static void documentOuvert(Minecraft mc, String id, String comment) {
        if (mcef) {
            pas("page-" + comment + "-" + id, () -> {}, () -> {}, () -> attendu(3.5), 6, "page-" + comment + "-" + id, "");
            if (!comment.startsWith("objet-sol")) {
                pas("defile-" + comment + "-" + id, () -> {
                    for (int k = 0; k < 6; k++) {
                        mc.screen.mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, -5);
                    }
                }, () -> {}, () -> attendu(1.2), 4, "page-" + comment + "-" + id + "-defile", "");
            }
            pas("echap-" + comment + "-" + id, () -> {
                if (!(mc.screen instanceof LoreWebScreen)) {
                    echec("echap", "page de " + id + " fermée avant Échap : écran " + mc.screen);
                    return;
                }
                mc.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0);
            }, () -> {}, () -> mc.screen == null, 5, null, "");
        } else {
            pas("repli-" + comment + "-" + id, () -> {
                Path f = mc.gameDirectory.toPath().resolve("lostisland-lecture").resolve(id + ".html");
                try {
                    String html = Files.readString(f, StandardCharsets.UTF_8);
                    journal("repli : " + f + " (" + html.length() + " caractères, commence par "
                            + html.substring(0, 15).replace('\n', ' ') + ")");
                    if (!html.toLowerCase(Locale.ROOT).startsWith("<!doctype html")) {
                        echec("repli", id + " : fichier du repli inattendu");
                    }
                } catch (IOException e) {
                    echec("repli", id + " : " + e);
                }
            }, () -> {}, () -> attendu(1.0), 4, "repli-" + comment + "-" + id, "");
        }
    }

    private static void composerFilm(Minecraft mc) {
        // Légende et durée de chaque plan ; les images sortent à 10 par seconde (capturer à chaque tic de rendu).
        pas("f-onglet", () -> mc.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), false)),
                () -> {}, () -> attendu(0.8), 5, null, "Onglet créatif « Lore » : les 22 documents");
        pas("f-onglet-lore", () -> choisirOnglet(mc), () -> {}, () -> attendu(3.0), 8, null,
                "Onglet créatif « Lore » : les 22 documents");
        pas("f-onglet-ferme", () -> mc.setScreen(null), () -> {}, () -> mc.screen == null, 5, null, "");
        pas("f-tour-mat", () -> {}, () -> {
            double t = Math.min(1.0, secondes(debutPasNs) / 6.0);
            double x = base.getX() - 12.5 + 25.0 * t;
            oeil(mc, x, base.getY() + 1.8, base.getZ() + 6.2, 0.0F, 38.0F);
        }, () -> attendu(6.0), 12, null, "Chaque document a son modèle : carnets, chemises, classeurs");
        pas("f-tour-aud", () -> {}, () -> {
            double t = Math.min(1.0, secondes(debutPasNs) / 4.0);
            double x = base.getX() - 7.5 + 15.0 * t;
            oeil(mc, x, base.getY() + 1.8, base.getZ() + 9.3, 0.0F, 40.0F);
        }, () -> attendu(4.0), 9, null, "Cassettes audio (AUD) et dossiers cachetés (COM)");
        pas("f-main", () -> mc.player.getInventory().selected = 0, () -> oeil(mc, base.getX() + 0.5, base.getY() + 3.0,
                base.getZ() + 0.5, 0.0F, 15.0F), () -> attendu(2.0), 6, null, "Les mêmes documents en objets, en main");
        pas("f-cadres", () -> {}, () -> oeil(mc, base.getX() + 2.5, base.getY() + 1.9, base.getZ() + 12.8, 0.0F, 8.0F),
                () -> attendu(2.0), 6, null, "Dans un cadre");
        for (String id : new String[] {"MAT-001", "AUD-001"}) {
            int rang = rangDe(id);
            pas("f-vise-" + id, () -> mc.player.getInventory().selected = 8, gros(mc, rang, 1.0, 1.75),
                    () -> pres(mc, rang) && viseLeBloc(mc, rang) && attendu(1.0), 8, null, "Clic droit sur le bloc posé : " + id);
            pas("f-clic-" + id, () -> clic(mc), gros(mc, rang, 1.0, 1.75), () -> ouvert(mc, id), 25, null,
                    "Clic droit sur le bloc posé : " + id);
            pas("f-lit-" + id, () -> {}, () -> {}, () -> attendu(3.5), 8, null, "La page s'affiche dans le jeu : " + id);
            pas("f-defile-" + id, () -> {
                if (mcef && mc.screen != null) {
                    for (int k = 0; k < 8; k++) {
                        mc.screen.mouseScrolled(640, 360, -5);
                    }
                }
            }, () -> {}, () -> attendu(2.0), 5, null, "Défilement à la molette");
            pas("f-echap-" + id, () -> {
                if (mc.screen != null) {
                    mc.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0);
                }
            }, () -> {}, () -> mc.screen == null, 5, null, "Échap ferme");
        }
        pas("f-objet", () -> mc.player.getInventory().selected = 6,
                () -> oeil(mc, base.getX() + 0.5, base.getY() + 3.0, base.getZ() + 0.5, 0.0F, -50.0F), () -> attendu(1.0), 5, null,
                "Clic droit avec le document en main : on le lit sans le poser");
        pas("f-clic-objet", () -> clic(mc),
                () -> oeil(mc, base.getX() + 0.5, base.getY() + 3.0, base.getZ() + 0.5, 0.0F, -50.0F), () -> ouvert(mc, "COM-001"), 25,
                null, "Clic droit avec le document en main : on le lit sans le poser");
        pas("f-lit-objet", () -> {}, () -> {}, () -> attendu(3.0), 8, null, "Document COM-001 lu depuis la main");
        pas("f-echap-objet", () -> {
            if (mc.screen != null) {
                mc.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0);
            }
        }, () -> {}, () -> mc.screen == null, 5, null, "");
    }


    /** Un candidat d'affichage : rotation (degrés), translation (pixels de bloc), échelle. */
    private record Cand(float rx, float ry, float rz, float tx, float ty, float tz, float s) {}

    private static Cand c(float rx, float ry, float rz, float tx, float ty, float tz, float s) {
        return new Cand(rx, ry, rz, tx, ty, tz, s);
    }

    private static final Cand[] FP = {c(0, 0, 0, 0, 0, 0, 0.4F), c(60, 180, 0, 0, 0, 0, 0.5F), c(75, 180, 0, 0, -1, 0, 0.5F),
            c(75, 160, 0, 0, 0, 0, 0.5F), c(75, 200, 0, 0, 0, 0, 0.5F), c(50, 180, 10, 0, 0, 0, 0.55F),
            c(90, 180, 0, 0, -2, 0, 0.5F), c(60, 135, 0, 0, 0, 0, 0.5F), c(60, 225, 0, 0, 0, 0, 0.5F),
            c(65, 180, 25, 0, 0, 0, 0.5F), c(75, 180, 0, 0, 0, 0, 0.4F), c(-75, 180, 0, 0, 0, 0, 0.5F)};
    private static final Cand[] GUI = {c(58, 160, 0, 0, 0, 0, 1.1F), c(50, 180, 0, 0, 0, 0, 1.1F), c(60, 180, 0, 0, 0, 0, 1.1F),
            c(55, 135, 0, 0, 0, 0, 1.1F), c(55, 225, 0, 0, 0, 0, 1.1F), c(60, 160, 0, 0, 0, 0, 1.25F),
            c(70, 180, 0, 0, 0, 0, 1.25F), c(-55, 0, 0, 0, 0, 0, 1.1F)};
    private static final Cand[] FIXED = {c(90, 0, 0, 0, 0, 0, 0.9F), c(-90, 0, 0, 0, 0, 0, 0.9F), c(90, 180, 0, 0, 0, 0, 0.9F),
            c(-90, 180, 0, 0, 0, 0, 0.9F), c(90, 0, 180, 0, 0, 0, 0.9F), c(90, 180, 180, 0, 0, 0, 0.9F),
            c(-90, 0, 180, 0, 0, 0, 0.9F), c(0, 0, 0, 0, 0, 0, 0.9F)};
    private static final Cand[] TP = {c(75, 45, 0, 0, 2.5F, 0, 0.375F), c(0, 0, 0, 0, 3, 1, 0.5F), c(90, 0, 0, 0, 3, 1, 0.5F),
            c(60, 0, 0, 0, 3, 2, 0.5F), c(-90, 0, 0, 0, 3, 1, 0.5F), c(90, 90, 0, 0, 3, 1, 0.5F), c(0, 90, 0, 0, 3, 1, 0.5F),
            c(0, 0, 90, 0, 3, 1, 0.5F)};

    private static net.minecraft.world.item.ItemStack pile(String id) {
        return new ItemStack(LoreRegistry.entry(id).item().get());
    }

    /** Remplace, en mémoire, la transformation {@code contexte} du modèle de l'objet {@code id}. */
    private static void regler(Minecraft mc, String id, String contexte, Cand c) {
        try {
            var modele = mc.getItemRenderer().getModel(pile(id), mc.level, mc.player, 0);
            var transforms = modele.getTransforms();
            Field champ = net.minecraft.client.renderer.block.model.ItemTransforms.class.getField(contexte);
            var t = (net.minecraft.client.renderer.block.model.ItemTransform) champ.get(transforms);
            t.rotation.set(c.rx(), c.ry(), c.rz());
            t.translation.set(c.tx() / 16F, c.ty() / 16F, c.tz() / 16F);
            t.scale.set(c.s(), c.s(), c.s());
        } catch (ReflectiveOperationException e) {
            echec("reglage", contexte + " : " + e);
        }
    }

    private static void composerReglage(Minecraft mc) {
        for (int k = 0; k < FP.length; k++) {
            int n = k;
            pas("fp-" + n, () -> {
                mc.player.getInventory().selected = 0;
                regler(mc, "MAT-001", "firstPersonRightHand", FP[n]);
            }, () -> oeil(mc, base.getX() + 0.5, base.getY() + 3.0, base.getZ() + 0.5, 0.0F, 15.0F), () -> attendu(0.9), 5,
                    "r-fp-" + n, "");
        }
        for (int k = 0; k < TP.length; k++) {
            int n = k;
            pas("tp-" + n, () -> {
                mc.player.getInventory().selected = 0;
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                regler(mc, "MAT-001", "thirdPersonRightHand", TP[n]);
            }, () -> oeil(mc, base.getX() + 0.5, base.getY() + 3.0, base.getZ() + 0.5, 0.0F, 15.0F), () -> attendu(0.9), 5,
                    "r-tp-" + n, "");
        }
        pas("tp-fin", () -> mc.options.setCameraType(CameraType.FIRST_PERSON), () -> {}, () -> attendu(0.3), 3, null, "");
        String[] cadres = {"MAT-001", "MAT-002", "MAT-006", "AUD-001", "COM-001", "COM-003"};
        for (int k = 0; k < FIXED.length; k++) {
            int n = k;
            pas("fixed-" + n, () -> {
                for (String id : cadres) {
                    regler(mc, id, "fixed", FIXED[n]);
                }
            }, () -> oeil(mc, base.getX() + 2.5, base.getY() + 1.9, base.getZ() + 12.8, 0.0F, 8.0F), () -> attendu(0.9), 5,
                    "r-fixed-" + n, "");
        }
        pas("onglet", () -> mc.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), false)),
                () -> {}, () -> mc.screen instanceof CreativeModeInventoryScreen && attendu(0.7), 10, null, "");
        pas("onglet-lore", () -> choisirOnglet(mc), () -> {}, () -> attendu(0.6), 5, null, "");
        for (int k = 0; k < GUI.length; k++) {
            int n = k;
            pas("gui-" + n, () -> {
                for (LoreDocument d : docs()) {
                    regler(mc, d.id(), "gui", GUI[n]);
                }
            }, () -> {}, () -> attendu(0.9), 5, "r-gui-" + n, "");
        }
        pas("onglet-ferme", () -> mc.setScreen(null), () -> {}, () -> mc.screen == null, 5, null, "");
    }

    /** Sélectionne l'onglet « Lore » de l'écran créatif ouvert (méthode et champ privés, noms officiels du développement). */
    private static void choisirOnglet(Minecraft mc) {
        if (!(mc.screen instanceof CreativeModeInventoryScreen ecran)) {
            echec("onglet", "écran créatif absent : " + mc.screen);
            return;
        }
        try {
            var tab = LoreRegistry.TAB.get();
            Method select = CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", net.minecraft.world.item.CreativeModeTab.class);
            select.setAccessible(true);
            int page = pageDe(ecran, tab);
            try {
                Method setPage = CreativeModeInventoryScreen.class.getDeclaredMethod("setCurrentPage", int.class);
                setPage.setAccessible(true);
                setPage.invoke(ecran, page);
            } catch (NoSuchMethodException e) {
                journal("setCurrentPage absent : " + e);
            }
            select.invoke(ecran, tab);
            var items = ecran.getMenu().items;
            long documents = items.stream().filter(p -> p.getItem() instanceof dev.oneforallsurvival.lore.LoreDocumentItem).count();
            journal("onglet Lore choisi (page " + page + ") : " + documents + " documents dans la grille (attendu 22)");
            if (documents != 22) {
                echec("onglet", documents + " documents dans l'onglet, attendu 22");
            }
        } catch (ReflectiveOperationException e) {
            echec("onglet", e.toString());
        }
    }

    private static int pageDe(CreativeModeInventoryScreen ecran, net.minecraft.world.item.CreativeModeTab tab) {
        try {
            Method m = CreativeModeInventoryScreen.class.getDeclaredMethod("getTabPage", net.minecraft.world.item.CreativeModeTab.class);
            m.setAccessible(true);
            return (Integer) m.invoke(ecran, tab);
        } catch (ReflectiveOperationException e) {
            journal("getTabPage absent : " + e);
            return 0;
        }
    }

    private static void pas(String nom, Runnable action, Runnable tenir, BooleanSupplier fini, double delai, String image,
            String legende) {
        PAS.add(new Pas(nom, action, tenir, fini, delai, image, legende));
    }

    private static void etapes(Minecraft mc) {
        if (indice >= PAS.size()) {
            passer(Phase.SORTIE);
            return;
        }
        Pas p = PAS.get(indice);
        if (!joue) {
            joue = true;
            debutPasNs = System.nanoTime();
            traceClic = false;
            journal("pas « " + p.nom() + " »");
            p.action().run();
            return;
        }
        p.tenir().run();
        if (p.nom().startsWith("clic") && !traceClic && secondes(debutPasNs) > 0.5) {
            traceClic = true;
            journal("0,5 s après le clic : clics en attente " + clics(mc) + ", écran " + mc.screen);
        }
        if (FILM && images != null) {
            images.capturer(mc, p.legende().isEmpty() ? legendeCourante : p.legende(), "");
            if (!p.legende().isEmpty()) {
                legendeCourante = p.legende();
            }
        }
        double s = secondes(debutPasNs);
        if (p.fini().getAsBoolean()) {
            journal("pas « " + p.nom() + " » réussi en " + String.format(Locale.ROOT, "%.2f s", s));
            if (p.image() != null) {
                capturer(mc, p.image());
            }
            suivant();
        } else if (s > p.delai()) {
            echec(p.nom(), "condition non atteinte en " + p.delai() + " s (écran " + mc.screen + ")");
            if (p.image() != null) {
                capturer(mc, p.image() + "-echec");
            }
            if (mc.screen != null) {
                mc.setScreen(null);
            }
            suivant();
        }
    }

    private static void suivant() {
        indice++;
        joue = false;
    }

    private static boolean attendu(double secondes) {
        return secondes(debutPasNs) >= secondes;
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
        journal(String.format(Locale.ROOT, "image %s.png : fenêtre %dx%d, interface %dx%d échelle %.0f, écran %s", nom,
                f.getWidth(), f.getHeight(), f.getGuiScaledWidth(), f.getGuiScaledHeight(), f.getGuiScale(),
                mc.screen == null ? "aucun" : mc.screen.getClass().getSimpleName()));
    }

    private static void echec(String nom, String detail) {
        ECHECS.add(nom + " : " + detail);
        LOG.error("[lore-essai] FAIL {} : {}", nom, detail);
    }

    private static void passer(Phase suivante) {
        journal("phase " + phase + " -> " + suivante);
        phase = suivante;
        debutPhaseNs = System.nanoTime();
        fait = false;
    }

    private static void finir(Minecraft mc) {
        phase = Phase.FIN;
        if (mc.screen != null && !(mc.screen instanceof TitleScreen)) {
            mc.setScreen(null);
        }
        if (images != null) {
            images.attendre();
        }
        journal("bilan : " + (ECHECS.isEmpty() ? "TOUT PASSE" : ECHECS.size() + " ECHEC(S) " + ECHECS) + ", "
                + IMAGES.size() + " image(s)");
        ecrireTermine("normale");
        mc.stop();
    }

    private static void journal(String texte) {
        LOG.info("[lore-essai] [+{}] {}", String.format(Locale.ROOT, "%.3f s", secondes(DEBUT_NS)), texte);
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
            LOG.error("[lore-essai] termine.json non écrit", e);
        }
    }
}
