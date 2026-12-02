package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.authlib.properties.Property;
import com.mojang.blaze3d.platform.NativeImage;
import dev.oneforallsurvival.client.title.LostIslandTitleScreen;
import dev.oneforallsurvival.phone.client.PhoneWebScreen;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.Holder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.joml.Quaternionf;
import org.lwjgl.opengl.GL11;

/**
 * Sondes du lot T4, côté client (développement seulement, jamais empaquetées). Choisies par
 * {@code -Doneforallsurvival.sondeT4=<mode>} (Gradle {@code -PsondeT4=<mode>}), inertes sinon :
 * <ul>
 *   <li>{@code capture} (F2, F3, F4 client, F5) : monde neuf, caméra à des scènes de forêt et de mur dense, image lue
 *       au stade {@code AFTER_LEVEL} puis en fin d'image (pour comparer), selfie en troisième personne, encodage JPEG
 *       de chaque image à plusieurs qualités ;</li>
 *   <li>{@code modele} (F7) : dessine le modèle du joueur dans un rectangle par-dessus le téléphone ouvert (à lancer
 *       avec le mode {@code fluidite} de {@code TelephoneShots}) ;</li>
 *   <li>{@code skin} (F8) : lecture des propriétés de profil par {@code SkinManager}, sans monde.</li>
 * </ul>
 * Rien n'est écrit hors du dossier de la sonde ({@code run/sonde-t4} par défaut) ; aucun jeton n'est lu.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class SondeT4 {
    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-sonde-t4");
    private static final String MODE = System.getProperty("oneforallsurvival.sondeT4", "");
    private static final String DOSSIER = System.getProperty("oneforallsurvival.sondeT4.dossier", "sonde-t4");
    private static final boolean CAPTURE = "capture".equals(MODE);
    private static final boolean SKIN = "skin".equals(MODE);
    private static final boolean MODELE = "modele".equals(MODE);
    private static final boolean FINISH = Boolean.getBoolean("oneforallsurvival.sondeT4.finish");
    /** Tâche 12 : {@code -PsondeT4Fenetre=1920x1080} règle la fenêtre et mesure le JPEG de l'image entière. */
    private static final String FENETRE = System.getProperty("oneforallsurvival.sondeT4.fenetre", "");
    private static final String MONDE = "sonde-t4-monde";
    private static final float[] QUALITES = {0.9f, 0.8f, 0.7f, 0.6f, 0.5f, 0.4f};
    private static final double GARDE_S = 600;

    private enum Phase { ATTENTE_TITRE, ENTREE, ATTENTE_JOUEUR, JEU, SORTIE, RETOUR, FIN }

    private record Etape(String nom, Runnable action, BooleanSupplier fini, double minS, double maxS) {}

    private static final long DEBUT_NS = System.nanoTime();
    private static final List<Etape> ETAPES = new ArrayList<>();
    private static final List<String> ECHECS = new ArrayList<>();
    private static Phase phase = Phase.ATTENTE_TITRE;
    private static long debutPhaseNs = System.nanoTime();
    private static boolean fait;
    private static int indice;
    private static boolean commencee;
    private static long debutEtapeNs;
    private static Path dossier;

    // Capture en cours
    private static volatile String demande;
    private static volatile boolean demandeSelfie;
    private static boolean imageDeCapture;
    private static boolean selfieArme;
    private static volatile boolean termine;
    private static final StringBuilder STAGES = new StringBuilder();
    private static boolean cadreViseur;
    private static BlockPos spot = BlockPos.ZERO;

    // Mesure du modèle (F7)
    private static long modeleNs;
    private static long modeleMax;
    private static int modeleN;
    private static long modeleTotalNs;
    private static int modeleTotalN;

    private SondeT4() {}

    // --- Boucle -----------------------------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (!(CAPTURE || SKIN) || phase == Phase.FIN) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (event.phase == TickEvent.Phase.START) {
            if (demande != null && !imageDeCapture) {
                // Début de l'image où l'on photographie : le selfie change de caméra AVANT que l'image soit rendue.
                imageDeCapture = true;
                STAGES.setLength(0);
                if (demandeSelfie) {
                    mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                    selfieArme = true;
                }
            }
            return;
        }
        if (secondes(DEBUT_NS) > GARDE_S) {
            echec("garde", "délai de garde dépassé à la phase " + phase);
            finir(mc);
            return;
        }
        try {
            if (imageDeCapture) {
                fin(mc);
            }
            avancer(mc, secondes(debutPhaseNs));
        } catch (RuntimeException | IOException e) {
            LOG.error("[sonde-t4] exception à la phase {}", phase, e);
            echec("exception-" + phase.name().toLowerCase(Locale.ROOT), e.toString());
            finir(mc);
        }
    }

    /** Fin de l'image de capture : lecture en fin d'image (interface et main comprises), caméra rendue. */
    private static void fin(Minecraft mc) throws IOException {
        String nom = demande;
        long t0 = System.nanoTime();
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            ecrirePng(image, dossier.resolve(nom + "-fin-d-image.png"));
        }
        journal(String.format(Locale.ROOT, "%s : lecture en fin d'image (avec interface et main) %.1f ms ; stades vus avant : %s",
                nom, (System.nanoTime() - t0) / 1e6, STAGES));
        if (selfieArme) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            selfieArme = false;
        }
        imageDeCapture = false;
        demande = null;
        demandeSelfie = false;
        termine = true;
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (!CAPTURE || !imageDeCapture || demande == null) {
            return;
        }
        if (STAGES.length() < 600) {
            STAGES.append(event.getStage()).append(' ');
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        String nom = demande;
        try {
            long t0 = System.nanoTime();
            try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                long t1 = System.nanoTime();
                BufferedImage rvb = versRvb(image);
                long t2 = System.nanoTime();
                ecrirePng(image, dossier.resolve(nom + "-apres-le-monde.png"));
                journal(String.format(Locale.ROOT, "%s : AFTER_LEVEL, tampon %dx%d, lecture des pixels %.1f ms, "
                        + "conversion RVB %.1f ms, caméra %s", nom, image.getWidth(), image.getHeight(), (t1 - t0) / 1e6,
                        (t2 - t1) / 1e6, mc.options.getCameraType()));
                jpeg(nom, rvb);
            }
        } catch (IOException | RuntimeException e) {
            LOG.error("[sonde-t4] capture {}", nom, e);
            echec("capture-" + nom, e.toString());
        }
    }

    /** Un faux cadre de viseur au niveau de l'interface : il ne doit jamais se retrouver dans l'image du stade. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        if (!CAPTURE || !cadreViseur) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int l = g.guiWidth();
        int h = g.guiHeight();
        g.renderOutline(l / 10, h / 10, l * 8 / 10, h * 8 / 10, 0xFFFF0000);
        g.fill(l / 2 - 12, h * 9 / 10 - 30, l / 2 + 12, h * 9 / 10 - 6, 0xFFFFFFFF);
    }

    private static void jpeg(String nom, BufferedImage rvb) throws IOException {
        long t0 = System.nanoTime();
        BufferedImage petite = SondeT4Jpeg.reduire(rvb);
        journal(String.format(Locale.ROOT, "%s : recadrage + réduction 640x360 %.1f ms", nom, (System.nanoTime() - t0) / 1e6));
        StringBuilder b = new StringBuilder(nom + " : JPEG 640x360");
        for (float q : QUALITES) {
            long t = System.nanoTime();
            byte[] jpeg = SondeT4Jpeg.encoder(petite, q);
            double ms = (System.nanoTime() - t) / 1e6;
            Files.write(dossier.resolve(String.format(Locale.ROOT, "%s-q%02d.jpg", nom, Math.round(q * 100))), jpeg);
            b.append(String.format(Locale.ROOT, " | q%.1f : %d octets (%.1f Kio, %.1f ms)", q, jpeg.length, jpeg.length / 1024.0, ms));
        }
        journal(b.toString());
        if (!FENETRE.isEmpty()) {
            StringBuilder c = new StringBuilder(nom + " : JPEG de l'image entière " + rvb.getWidth() + "x" + rvb.getHeight());
            for (float q : QUALITES) {
                long t = System.nanoTime();
                byte[] entier = SondeT4Jpeg.encoder(rvb, q);
                double ms = (System.nanoTime() - t) / 1e6;
                c.append(String.format(Locale.ROOT, " | q%.1f : %d octets (%.1f Kio, %.1f ms)", q, entier.length, entier.length / 1024.0, ms));
                if (q == 0.9f) {
                    Files.write(dossier.resolve(nom + "-entier-q90.jpg"), entier);
                }
            }
            journal(c.toString());
        }
    }

    private static BufferedImage versRvb(NativeImage image) {
        int l = image.getWidth();
        int h = image.getHeight();
        BufferedImage img = new BufferedImage(l, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < l; x++) {
                int p = image.getPixelRGBA(x, y);
                img.setRGB(x, y, ((p & 0xFF) << 16) | (p & 0xFF00) | ((p >> 16) & 0xFF));
            }
        }
        return img;
    }

    private static void ecrirePng(NativeImage image, Path fichier) throws IOException {
        ImageIO.write(versRvb(image), "png", fichier.toFile());
    }

    // --- Phases -----------------------------------------------------------------------------------------------------

    private static void avancer(Minecraft mc, double s) throws IOException {
        switch (phase) {
            case ATTENTE_TITRE -> {
                if (mc.getOverlay() == null && mc.screen instanceof AccessibilityOnboardingScreen) {
                    mc.tell(() -> mc.setScreen(new TitleScreen()));
                } else if (mc.getOverlay() == null && mc.screen instanceof LostIslandTitleScreen) {
                    mc.options.pauseOnLostFocus = false; // en mémoire seulement
                    dossier = mc.gameDirectory.toPath().resolve(DOSSIER);
                    Files.createDirectories(dossier);
                    journal("titre atteint, mode " + MODE + ", dossier " + dossier);
                    if (SKIN) {
                        skin(mc);
                        finir(mc);
                    } else {
                        passer(Phase.ENTREE);
                    }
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
                    composer(mc);
                    passer(Phase.JEU);
                } else if (s > 180) {
                    echec("monde", "joueur absent après 180 s");
                    finir(mc);
                }
            }
            case JEU -> jouer(mc);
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
            LevelSettings reglages = new LevelSettings(MONDE, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                    new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(MONDE, reglages, new WorldOptions(20261202L, false, false),
                    acces -> acces.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL).value()
                            .createWorldDimensions());
            passer(Phase.ATTENTE_JOUEUR);
        });
    }

    private static void jouer(Minecraft mc) {
        if (indice >= ETAPES.size()) {
            passer(Phase.SORTIE);
            return;
        }
        Etape e = ETAPES.get(indice);
        if (!commencee) {
            commencee = true;
            debutEtapeNs = System.nanoTime();
            journal("étape " + e.nom());
            e.action().run();
            return;
        }
        double s = secondes(debutEtapeNs);
        if (s >= e.minS() && e.fini().getAsBoolean()) {
            indice++;
            commencee = false;
        } else if (s > e.maxS()) {
            echec(e.nom(), "délai de l'étape dépassé (" + e.maxS() + " s)");
            indice++;
            commencee = false;
        }
    }

    // --- Les scènes de la capture ---------------------------------------------------------------------------------

    private static void composer(Minecraft mc) {
        MinecraftServer serveur = mc.getSingleplayerServer();
        UUID id = mc.player.getUUID();
        String moi = mc.player.getGameProfile().getName();
        etape("reglages", () -> {
            for (String c : List.of("gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "time set 6000",
                    "weather clear 100000", "give " + moi + " minecraft:diamond_sword")) {
                commande(serveur, c);
            }
            mc.options.guiScale().set(2); // en mémoire seulement
            mc.resizeDisplay();
            if (FENETRE.matches("[0-9]+x[0-9]+")) {
                String[] d = FENETRE.split("x");
                org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), Integer.parseInt(d[0]), Integer.parseInt(d[1]));
                journal("fenêtre demandée " + FENETRE);
            }
        }, () -> FENETRE.isEmpty() || (mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight()).equals(FENETRE), 1, 15);
        etape("foret", () -> serveur.execute(() -> {
            ServerLevel monde = serveur.overworld();
            ServerPlayer joueur = serveur.getPlayerList().getPlayer(id);
            var trouve = monde.findClosestBiome3d(
                    (Holder<Biome> h) -> h.is(Biomes.FOREST) || h.is(Biomes.BIRCH_FOREST) || h.is(Biomes.DARK_FOREST),
                    monde.getSharedSpawnPos(), 2500, 32, 64);
            BlockPos base = trouve == null ? monde.getSharedSpawnPos() : trouve.getFirst();
            monde.getChunk(base.getX() >> 4, base.getZ() >> 4);
            int y = monde.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
            spot = new BlockPos(base.getX(), y, base.getZ());
            joueur.teleportTo(monde, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0f, 5f);
            LOG.info("[sonde-t4] biome trouvé {} en {}", trouve == null ? "aucun (repli sur l'apparition)" : trouve.getSecond().unwrapKey().map(k -> k.location().toString()).orElse("?"), spot);
        }), () -> mc.player.blockPosition().distSqr(spot) < 25 && mc.levelRenderer.hasRenderedAllChunks(), 6, 90);
        etape("images-stables", () -> mc.options.setCameraType(CameraType.FIRST_PERSON), () -> true, 4, 10);
        photo("paysage", false, 0f, 5f, mc, serveur, id);
        photo("paysage-ouest", false, 90f, 0f, mc, serveur, id);
        etape("mur", () -> serveur.execute(() -> {
            ServerLevel monde = serveur.overworld();
            Block[] blocs = {Blocks.OAK_LEAVES, Blocks.COBBLESTONE, Blocks.GRASS_BLOCK, Blocks.OAK_PLANKS,
                    Blocks.DIAMOND_ORE, Blocks.MOSSY_COBBLESTONE, Blocks.GRAVEL, Blocks.BIRCH_LEAVES, Blocks.TNT,
                    Blocks.RED_WOOL, Blocks.STONE_BRICKS, Blocks.IRON_ORE, Blocks.BOOKSHELF, Blocks.SPRUCE_LEAVES,
                    Blocks.NETHERRACK, Blocks.SANDSTONE};
            for (int dx = -14; dx <= 14; dx++) {
                for (int dy = -1; dy <= 14; dy++) {
                    int h = (dx * 73856093) ^ (dy * 19349663) ^ (dx * dy * 83492791);
                    monde.setBlockAndUpdate(spot.offset(dx, dy, -6), blocs[Math.floorMod(h >> 3, blocs.length)].defaultBlockState());
                }
            }
        }), () -> true, 1, 20);
        photo("mur-dense", false, 180f, 5f, mc, serveur, id);
        photo("selfie", true, 0f, 5f, mc, serveur, id);
    }

    /** Étapes de la prise d'une image : le joueur est tourné, la scène se stabilise, puis la capture. */
    private static void photo(String nom, boolean selfie, float yaw, float pitch, Minecraft mc, MinecraftServer serveur, UUID id) {
        etape(nom + "-regard", () -> serveur.execute(() -> {
            ServerPlayer joueur = serveur.getPlayerList().getPlayer(id);
            joueur.teleportTo(serveur.overworld(), spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, yaw, pitch);
        }), () -> Math.abs(net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot() - yaw)) < 1f, 2.5, 20);
        etape(nom + "-prise", () -> {
            termine = false;
            cadreViseur = true;
            demandeSelfie = selfie;
            demande = nom;
        }, () -> termine, 0.2, 20);
        etape(nom + "-apres", () -> cadreViseur = false, () -> true, 0.2, 5);
    }

    private static void etape(String nom, Runnable action, BooleanSupplier fini, double minS, double maxS) {
        ETAPES.add(new Etape(nom, action, fini, minS, maxS));
    }

    // --- F8 : skin d'un profil non suivi ----------------------------------------------------------------------------

    private static void skin(Minecraft mc) {
        String hash = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        UUID id = UUID.nameUUIDFromBytes("sonde-t4-skin".getBytes(StandardCharsets.UTF_8));
        String json = "{\"timestamp\":1,\"profileId\":\"" + id.toString().replace("-", "") + "\",\"profileName\":\"SondeSkin\","
                + "\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + hash
                + "\",\"metadata\":{\"model\":\"slim\"}}}}";
        GameProfile profil = new GameProfile(id, "SondeSkin");
        profil.getProperties().put("textures", new Property("textures", Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8))));
        Map<MinecraftProfileTexture.Type, MinecraftProfileTexture> m = mc.getSkinManager().getInsecureSkinInformation(profil);
        MinecraftProfileTexture t = m.get(MinecraftProfileTexture.Type.SKIN);
        journal("F8 getInsecureSkinInformation(profil sans signature, propriété « textures ») : " + m.size()
                + " texture(s) ; SKIN " + (t == null ? "absente" : "url " + t.getUrl().replace(hash, "<hachage>") + ", modèle "
                + t.getMetadata("model")));
        ResourceLocation def = DefaultPlayerSkin.getDefaultSkin(id);
        journal("F8 skin par défaut du même UUID : " + def + ", modèle " + DefaultPlayerSkin.getSkinModelName(id));
        Map<MinecraftProfileTexture.Type, MinecraftProfileTexture> vide =
                mc.getSkinManager().getInsecureSkinInformation(new GameProfile(UUID.randomUUID(), "SansPropriete"));
        journal("F8 profil sans propriété : " + vide.size() + " texture(s) (repli sur la skin par défaut)");
        journal("F8 quickskin chargé : " + net.minecraftforge.fml.ModList.get().isLoaded("quickskin"));
    }

    // --- F7 : le modèle par-dessus la page --------------------------------------------------------------------------

    @SubscribeEvent
    public static void onScreenPost(ScreenEvent.Render.Post event) {
        if (!MODELE || !(event.getScreen() instanceof PhoneWebScreen web)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        var r = web.frameRect();
        int x0 = r.x() + r.width() / 6;
        int x1 = r.x() + r.width() * 5 / 6;
        int y0 = r.y() + r.height() / 4;
        int y1 = y0 + r.height() / 3;
        GuiGraphics g = event.getGuiGraphics();
        if (FINISH) {
            GL11.glFinish();
        }
        long t0 = System.nanoTime();
        g.enableScissor(x0, y0, x1, y1);
        g.fill(x0, y0, x1, y1, 0xFF203040);
        int echelle = (int) ((y1 - y0) / 2.3f);
        InventoryScreen.renderEntityInInventory(g, (x0 + x1) / 2, y1 - 4, echelle, new Quaternionf().rotateZ((float) Math.PI),
                new Quaternionf(), mc.player);
        g.disableScissor();
        if (FINISH) {
            GL11.glFinish();
        }
        long d = System.nanoTime() - t0;
        if (modeleTotalN == 600) {
            try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                Path dir = mc.gameDirectory.toPath().resolve(DOSSIER);
                Files.createDirectories(dir);
                ecrirePng(image, dir.resolve("modele-sur-la-page.png"));
                LOG.info("[sonde-t4] image du modèle sur la page écrite (rectangle {},{} à {},{})", x0, y0, x1, y1);
            } catch (IOException | RuntimeException e) {
                LOG.error("[sonde-t4] image du modèle non écrite", e);
            }
        }
        modeleNs += d;
        modeleMax = Math.max(modeleMax, d);
        modeleN++;
        modeleTotalNs += d;
        modeleTotalN++;
        if (modeleN >= 1000) {
            LOG.info(String.format(Locale.ROOT, "[sonde-t4] modèle par-dessus la page%s : %d images, moyenne %.1f µs, pire %.1f µs "
                    + "(cumul %d images, moyenne %.1f µs)", FINISH ? " (glFinish avant et après)" : " (envoi des commandes seul)",
                    modeleN, modeleNs / 1e3 / modeleN, modeleMax / 1e3, modeleTotalN, modeleTotalNs / 1e3 / modeleTotalN));
            modeleNs = 0;
            modeleMax = 0;
            modeleN = 0;
        }
    }

    // --- Outils -----------------------------------------------------------------------------------------------------

    private static void commande(MinecraftServer serveur, String ligne) {
        serveur.execute(() -> serveur.getCommands().performPrefixedCommand(serveur.createCommandSourceStack().withSuppressedOutput(), ligne));
    }

    private static void echec(String nom, String detail) {
        ECHECS.add(nom + " : " + detail);
        LOG.error("[sonde-t4] FAIL {} : {}", nom, detail);
    }

    private static void passer(Phase suivante) {
        journal("phase " + phase + " -> " + suivante);
        phase = suivante;
        debutPhaseNs = System.nanoTime();
        fait = false;
    }

    private static void finir(Minecraft mc) {
        phase = Phase.FIN;
        journal("bilan : " + (ECHECS.isEmpty() ? "TOUT PASSE" : ECHECS.size() + " ECHEC(S) " + ECHECS));
        mc.stop();
    }

    private static void journal(String texte) {
        LOG.info("[sonde-t4] [+{}] {}", String.format(Locale.ROOT, "%.3f s", secondes(DEBUT_NS)), texte);
    }

    private static double secondes(long ns) {
        return (System.nanoTime() - ns) / 1e9;
    }
}
