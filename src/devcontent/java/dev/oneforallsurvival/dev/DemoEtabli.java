package dev.oneforallsurvival.dev;

import com.mojang.blaze3d.platform.NativeImage;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.PoliceConfig;
import dev.oneforallsurvival.machine.ItemBattery;
import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.bench.BenchKind;
import dev.oneforallsurvival.bench.BenchRecipe;
import dev.oneforallsurvival.bench.BenchRegistry;
import dev.oneforallsurvival.bench.JobBenchBlockEntity;
import dev.oneforallsurvival.bench.PlayerWorkshop;
import dev.oneforallsurvival.bench.WorkshopEntry;
import dev.oneforallsurvival.bench.WorkshopSavedData;
import dev.oneforallsurvival.bench.client.BenchStockScreen;
import dev.oneforallsurvival.bench.client.BenchClientState;
import dev.oneforallsurvival.bench.client.BenchScreen;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.machine.ElectricMachineBlock;
import dev.oneforallsurvival.bench.JobBenchBlock;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.world.item.Items;
import java.util.function.BooleanSupplier;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Capture de contrôle de l'écran de l'établi (développement seulement, jamais empaqueté). Un client qui se
 * pilote seul : il crée un monde, donne le rôle d'ingénieur, pose l'établi, ouvre le vrai écran par le
 * vrai clic droit du bloc, puis joue un scénario avec de vraies commandes (client vers serveur) et écrit
 * une image par état dans {@code etabli-captures}. Activé par {@code -Doneforallsurvival.demo.etabli} ;
 * {@code -Doneforallsurvival.demo.etabli.metier=doctor} joue le même scénario à la paillasse du médecin (monde et
 * sous-dossier à part), {@code =police} au bureau du policier (catalogue court : les recettes sont nommées), avec en
 * plus le bureau adossé à un mur sur ses quatre côtés.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class DemoEtabli {

    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-demo-etabli");
    private static final boolean ACTIF = System.getProperty("oneforallsurvival.demo.etabli") != null;
    private static final BenchKind METIER = BenchKind.byId(
            System.getProperty("oneforallsurvival.demo.etabli.metier", "engineer"));
    private static final String MONDE = METIER == BenchKind.ENGINEER ? "demo_etabli" : "demo_etabli_" + METIER.id();
    /** Le mod qui domine le catalogue de ce métier : l'onglet filmé et la moitié de la file. */
    private static final String MOD_PRINCIPAL = METIER == BenchKind.DOCTOR ? "hospitals"
            : METIER == BenchKind.POLICE ? "oneforallsurvival" : "create";
    /** Échelle GUI demandée (3 par défaut ; Minecraft la plafonne à 3 en 1280 x 720). */
    private static final int ECHELLE = Integer.getInteger("oneforallsurvival.demo.etabli.echelle", 3);
    /** Impose l'échelle même au-delà du plafond de Minecraft (qui garde 320 x 240 au moins) : pour tester le plus serré. */
    private static final boolean FORCER = System.getProperty("oneforallsurvival.demo.etabli.forcer") != null;
    /** Sous-dossier des images quand la fenêtre n'a pas la taille par défaut (ex. 960 x 540 : 320 x 180 d'interface). */
    private static final String SOUS = System.getProperty("oneforallsurvival.demo.etabli.sous", "");

    private enum Phase { TITRE, CREATION, ATTENTE_MONDE, PREPARATION, SCENARIO, FIN }

    /** Une étape : une action, une condition de prêt, un temps de repos, puis une image éventuelle. */
    private record Etape(String nom, Runnable action, BooleanSupplier pret, long reposMs, String image) {}

    private static Phase phase = Phase.TITRE;
    private static boolean dansUneEtape;
    private static long debutPhaseNs;
    private static final List<Etape> ETAPES = new ArrayList<>();
    private static int indexEtape = -1;
    private static boolean actionFaite;
    private static long debutRepos;
    private static Path dossier;
    private static BlockPos banc;
    /** Les quatre établis d'exposition, un par état de machine, dans l'ordre de {@link #ETATS}. */
    private static final BlockPos[] vitrines = new BlockPos[4];
    /** Les bureaux adossés au mur du policier, dans l'ordre de {@link #ADOSSES}. */
    private static final BlockPos[] adosses = new BlockPos[4];
    private static final Direction[] ADOSSES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final MachineState[] ETATS = {MachineState.STOPPED, MachineState.RUNNING, MachineState.NO_POWER,
        MachineState.FAULT};
    private static volatile boolean preparationFaite;
    private static volatile boolean alimenter;
    private static boolean rouvrir;
    private static int images;
    private static String echec;

    // Les recettes choisies, par l'identifiant (le catalogue est le même côté serveur et côté client).
    private static BenchRecipe manque;
    private static BenchRecipe payable;
    private static BenchRecipe etiquette;
    private static final List<BenchRecipe> POUR_LA_FILE = new ArrayList<>();

    private DemoEtabli() {}

    // ================================================================================================
    // Boucle
    // ================================================================================================

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (!ACTIF || phase == Phase.FIN || event.phase != TickEvent.Phase.END || dansUneEtape) {
            return;
        }
        dansUneEtape = true;
        Minecraft mc = Minecraft.getInstance();
        mc.getToasts().clear(); // les notifications de recettes cacheraient le coin de l'écran
        try {
            avancer(mc);
        } catch (RuntimeException | IOException e) {
            LOG.error("[demo] échec en phase {}", phase, e);
            echec = e.toString();
            terminer(mc);
        } finally {
            dansUneEtape = false;
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (ACTIF && event.phase == TickEvent.Phase.END && phase != Phase.FIN) {
            Minecraft mc = Minecraft.getInstance();
            // La pause à la perte du focus ne doit jamais geler la démonstration : on la quitte, puis on rouvre l'écran.
            if (mc.level != null && mc.screen instanceof PauseScreen) {
                mc.setScreen(null);
                rouvrir = phase == Phase.SCENARIO;
            }
        }
    }

    /** Côté serveur : l'établi reçoit du courant tant que la démonstration le demande. */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (!ACTIF || event.phase != TickEvent.Phase.END || banc == null) {
            return;
        }
        ServerLevel monde = event.getServer().overworld();
        // L'établi d'exposition « en marche » est alimenté pour de bon ; celui « sans courant » ne l'est pas.
        if (vitrines[1] != null && monde.getBlockEntity(vitrines[1]) instanceof JobBenchBlockEntity be) {
            be.energy().receiveEnergy(100, false);
        }
        if (!alimenter) {
            return;
        }
        if (monde.getBlockEntity(banc) instanceof JobBenchBlockEntity be) {
            be.energy().receiveEnergy(100, false);
        }
    }

    private static void avancer(Minecraft mc) throws IOException {
        long maintenant = System.nanoTime();
        switch (phase) {
            case TITRE -> {
                if (mc.getOverlay() == null && mc.level == null && mc.screen != null) {
                    mc.options.pauseOnLostFocus = false; // avant le chargement du monde
                    reglerLesOptions(mc);
                    LOG.info("[demo] le jeu est prêt, création du monde");
                    phase = Phase.CREATION;
                }
            }
            case CREATION -> {
                phase = Phase.ATTENTE_MONDE;
                creerLeMonde(mc);
                debutPhaseNs = maintenant;
            }
            case ATTENTE_MONDE -> {
                if (mc.level != null && mc.player != null && mc.getSingleplayerServer() != null
                        && mc.getSingleplayerServer().isReady() && maintenant - debutPhaseNs > 6_000_000_000L) {
                    mc.setScreen(null);
                    phase = Phase.PREPARATION;
                    MinecraftServer serveur = mc.getSingleplayerServer();
                    serveur.execute(() -> preparer(serveur));
                }
            }
            case PREPARATION -> {
                if (preparationFaite) {
                    construireScenario(mc);
                    dossier = mc.gameDirectory.toPath().resolve("etabli-captures");
                    if (METIER != BenchKind.ENGINEER) {
                        dossier = dossier.resolve(METIER.id());
                    }
                    if (!SOUS.isEmpty()) {
                        dossier = dossier.resolve(SOUS);
                    }
                    Files.createDirectories(dossier);
                    Files.createDirectories(dossier.resolve("visuels"));
                    phase = Phase.SCENARIO;
                    LOG.info("[demo] scénario prêt : {} étapes", ETAPES.size());
                }
            }
            case SCENARIO -> jouer(mc);
            default -> {
            }
        }
    }

    private static void reglerLesOptions(Minecraft mc) {
        var o = mc.options;
        o.onboardAccessibility = false;
        o.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
        o.renderDistance().set(6);
        o.simulationDistance().set(6);
        o.guiScale().set(ECHELLE);
        o.enableVsync().set(false);
        o.framerateLimit().set(60);
        o.particles().set(net.minecraft.client.ParticleStatus.MINIMAL);
        mc.getToasts().clear();
        mc.mouseHandler.releaseMouse();
    }

    private static void creerLeMonde(Minecraft mc) {
        mc.options.pauseOnLostFocus = false;
        GameRules regles = new GameRules();
        regles.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        regles.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        regles.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings reglages = new LevelSettings(MONDE, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, regles,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(MONDE, reglages, new WorldOptions(0L, false, false),
                acces -> acces.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions());
    }

    // ================================================================================================
    // Préparation côté serveur : rôle, établi, recettes choisies, provisions
    // ================================================================================================

    /** Les objets distincts qu'un ingrédient accepte : sa clé de regroupement. */
    private static List<Item> cle(Ingredient ingredient) {
        List<Item> items = new ArrayList<>();
        for (ItemStack s : ingredient.getItems()) {
            items.add(s.getItem());
        }
        return items;
    }

    private static int distincts(BenchRecipe r) {
        Set<List<Item>> set = new HashSet<>();
        for (Ingredient i : r.ingredients()) {
            set.add(cle(i));
        }
        return set.size();
    }

    private static boolean avecEtiquette(BenchRecipe r) {
        return r.ingredients().stream().anyMatch(i -> i.getItems().length > 1);
    }

    private static boolean sansEtiquette(BenchRecipe r) {
        return r.ingredients().stream().noneMatch(i -> i.getItems().length != 1);
    }

    private static String mod(BenchRecipe r) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(r.result().getItem()).getNamespace();
    }

    private static void preparer(MinecraftServer serveur) {
        ServerLevel monde = serveur.overworld();
        ServerPlayer joueur = serveur.getPlayerList().getPlayers().get(0);
        RoleSavedData.get(serveur).book().assign(joueur.getUUID(), METIER.roleId());

        BlockPos ici = joueur.blockPosition();
        int y = monde.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, ici.getX() + 2,
                ici.getZ());
        banc = new BlockPos(ici.getX() + 2, y, ici.getZ());
        monde.setBlock(banc, BenchRegistry.block(METIER).defaultBlockState(), 3);
        // Les établis d'exposition : un par état, tournés vers le sud, sans block entity pour que l'état reste figé.
        for (int i = 0; i < vitrines.length; i++) {
            BlockPos p = new BlockPos(banc.getX() + 6 * i - 6, y, banc.getZ() + 8);
            vitrines[i] = p;
            monde.setBlock(p, BenchRegistry.block(METIER).defaultBlockState()
                    .setValue(JobBenchBlock.FACING, Direction.SOUTH), 3);
            if (i == 1 || i == 2) {
                // Une file en cours à cet établi : alimenté il tourne, sans courant il attend (états réels).
                PlayerWorkshop atelier = WorkshopSavedData.get(serveur).of(UUID.nameUUIDFromBytes(("vitrine" + i).getBytes()), METIER);
                atelier.add(new WorkshopEntry(UUID.randomUUID(), new net.minecraft.resources.ResourceLocation(
                        "oneforallsurvival", "test_bench_shaped"), new ItemStack(Items.STICK), List.of(), List.of(),
                        1_000_000, 0.0, monde.dimension(), p, false));
            } else if (i == 3) {
                ((dev.oneforallsurvival.machine.ElectricMachineBlockEntity) monde.getBlockEntity(p))
                        .breakDown(dev.oneforallsurvival.machine.FaultType.FUSE);
            }
        }

        if (METIER == BenchKind.POLICE) {
            // Un massif de briques de 3 x 3 x 2 et un bureau contre chacune de ses faces, le dos au mur.
            BlockPos centre = new BlockPos(banc.getX(), y, banc.getZ() + 18);
            for (BlockPos p : BlockPos.betweenClosed(centre.offset(-1, 0, -1), centre.offset(1, 1, 1))) {
                monde.setBlock(p, net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState(), 3);
            }
            for (int i = 0; i < ADOSSES.length; i++) {
                adosses[i] = centre.relative(ADOSSES[i], 2);
                monde.setBlock(adosses[i], BenchRegistry.block(METIER).defaultBlockState()
                        .setValue(JobBenchBlock.FACING, ADOSSES[i]), 3);
            }
        }

        List<BenchRecipe> toutes = new ArrayList<>(BenchCatalog.current().recipes(METIER));
        toutes.sort(Comparator.comparing(r -> r.id().toString()));
        List<BenchRecipe> create = toutes.stream().filter(r -> mod(r).equals(MOD_PRINCIPAL)).toList();
        List<BenchRecipe> base = create.size() > 40 ? create : toutes;
        LOG.info("[demo] catalogue serveur : {} recettes, {} du mod principal", toutes.size(), create.size());

        manque = base.stream().filter(r -> distincts(r) >= 4 && sansEtiquette(r)).findFirst().orElse(base.get(0));
        payable = base.stream().filter(r -> distincts(r) == 2 && sansEtiquette(r) && r.ingredients().size() <= 4
                && r != manque).findFirst().orElse(base.get(1));
        etiquette = base.stream().filter(r -> avecEtiquette(r) && distincts(r) <= 3 && r != manque && r != payable)
                .findFirst().orElse(null);
        if (METIER == BenchKind.POLICE) {
            // Quatre recettes seulement : choisies par leur nom.
            payable = nommee(toutes, "handcuffs");
            manque = nommee(toutes, "police_baton");
            etiquette = null;
            POUR_LA_FILE.add(nommee(toutes, "handcuffs_key"));
            POUR_LA_FILE.add(nommee(toutes, "evidence_bag"));
        }
        Set<String> vus = new HashSet<>();
        vus.add(payable.result().getItem().toString());
        for (BenchRecipe r : toutes) {
            if (METIER == BenchKind.POLICE || POUR_LA_FILE.size() >= 4) {
                break;
            }
            if (distincts(r) <= 2 && r.ingredients().size() <= 3 && sansEtiquette(r) && r != payable && r != manque
                    && vus.add(r.result().getItem().toString()) && mod(r).equals(
                            POUR_LA_FILE.size() % 2 == 0 ? MOD_PRINCIPAL : mod(r))) {
                POUR_LA_FILE.add(r);
            }
        }
        LOG.info("[demo] manque={} payable={} etiquette={} file={}", manque.id(), payable.id(),
                etiquette == null ? "-" : etiquette.id(), POUR_LA_FILE.stream().map(r -> r.id().toString()).toList());

        // Provisions : de quoi payer plusieurs exemplaires de ce qu'on commandera, une partie seulement du reste.
        donner(joueur, payable, 8, 0);
        for (BenchRecipe r : POUR_LA_FILE) {
            donner(joueur, r, 6, 0);
        }
        donner(joueur, manque, 1, 2);
        if (etiquette != null) {
            donner(joueur, etiquette, 1, 1);
        }
        preparationFaite = true;
    }

    private static BenchRecipe nommee(List<BenchRecipe> recettes, String nom) {
        return recettes.stream().filter(r -> r.id().getPath().equals(nom)).findFirst()
                .orElseThrow(() -> new IllegalStateException("recette absente du catalogue : " + nom));
    }

    /** Donne {@code fois} exemplaires du coût, sans les {@code sauf} derniers ingrédients distincts. */
    private static void donner(ServerPlayer joueur, BenchRecipe r, int fois, int sauf) {
        List<List<Item>> vus = new ArrayList<>();
        List<Ingredient> lignes = new ArrayList<>();
        List<Integer> nombres = new ArrayList<>();
        for (Ingredient i : r.ingredients()) {
            int idx = vus.indexOf(cle(i));
            if (idx < 0) {
                vus.add(cle(i));
                lignes.add(i);
                nombres.add(1);
            } else {
                nombres.set(idx, nombres.get(idx) + 1);
            }
        }
        int garde = Math.max(0, lignes.size() - sauf);
        for (int k = 0; k < garde; k++) {
            ItemStack[] choix = lignes.get(k).getItems();
            if (choix.length > 0) {
                joueur.getInventory().add(choix[0].copyWithCount(nombres.get(k) * fois));
            }
        }
    }

    // ================================================================================================
    // Scénario
    // ================================================================================================

    private static BenchScreen ecran(Minecraft mc) {
        return mc.screen instanceof BenchScreen s ? s : null;
    }

    private static BenchStockScreen stock(Minecraft mc) {
        return mc.screen instanceof BenchStockScreen s ? s : null;
    }

    private static void ouvrirLeBanc(Minecraft mc) {
        MinecraftServer serveur = mc.getSingleplayerServer();
        serveur.execute(() -> {
            ServerLevel monde = serveur.overworld();
            ServerPlayer joueur = serveur.getPlayerList().getPlayers().get(0);
            BlockState etat = monde.getBlockState(banc);
            etat.use(monde, joueur, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(banc), Direction.UP, banc, false));
        });
    }

    /** Place la souris (en pixels de fenêtre) : la démonstration survole sans vrai périphérique. */
    private static void souris(Minecraft mc, double xGui, double yGui) {
        double echelle = mc.getWindow().getGuiScale();
        try {
            for (String nom : new String[] {"xpos", "ypos"}) {
                Field f = net.minecraft.client.MouseHandler.class.getDeclaredField(nom);
                f.setAccessible(true);
                f.setDouble(mc.mouseHandler, nom.equals("xpos") ? xGui * echelle : yGui * echelle);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void etape(String nom, Runnable action, BooleanSupplier pret, long reposMs, String image) {
        ETAPES.add(new Etape(nom, action, pret, reposMs, image));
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

    /** Pose le joueur (créatif, en vol) à {@code d} de l'établi {@code i} et le tourne vers lui. */
    private static void regarder(Minecraft mc, int i, Vec3 d, boolean nuit) {
        regarder(mc, vitrines[i], d, nuit);
    }

    private static void regarder(Minecraft mc, BlockPos b, Vec3 d, boolean nuit) {
        MinecraftServer serveur = mc.getSingleplayerServer();
        Vec3 cible = new Vec3(b.getX() + 0.5, b.getY() + 0.45, b.getZ() + 0.5);
        Vec3 oeil = cible.add(d);
        double dx = cible.x - oeil.x;
        double dy = cible.y - oeil.y;
        double dz = cible.z - oeil.z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        mc.options.hideGui = true;
        mc.gameRenderer.setRenderHand(false);
        serveur.execute(() -> {
            ServerLevel monde = serveur.overworld();
            ServerPlayer joueur = serveur.getPlayerList().getPlayers().get(0);
            monde.setDayTime(nuit ? 18000 : 6000);
            joueur.setGameMode(GameType.CREATIVE);
            joueur.setNoGravity(true);
            joueur.teleportTo(monde, oeil.x, oeil.y - 1.62, oeil.z, yaw, pitch);
        });
    }

    private static void vue(Minecraft mc, String fichier, int i, Vec3 d, boolean nuit) {
        etape("vue " + fichier, () -> regarder(mc, i, d, nuit), () -> true, 1800, "visuels/" + fichier);
    }

    /** Les prises du bloc dans le monde, puis de l'objet, avant les écrans. */
    private static void construireVues(Minecraft mc) {
        // Les établis regardent le sud : la caméra est au sud, côté ouest (à droite de l'établi vu de face) ou est.
        Vec3 droite = new Vec3(-0.95, 0.75, 1.3);
        Vec3 gauche = new Vec3(0.95, 0.75, 1.3);
        String[] noms = {"arret", "marche", "sans_courant", "panne"};
        etape("vue calage", () -> regarder(mc, 0, droite, false), () -> true, 3000, null);
        for (int i = 0; i < 4; i++) {
            vue(mc, "bloc_" + noms[i] + "_jour.png", i, droite, false);
        }
        for (int i = 0; i < 4; i++) {
            vue(mc, "bloc_" + noms[i] + "_nuit.png", i, droite, true);
        }
        vue(mc, "bloc_arret_jour_gauche.png", 0, gauche, false);
        vue(mc, "bloc_marche_jour_face.png", 1, new Vec3(0.0, 0.6, 1.5), false);
        vue(mc, "bloc_arret_jour_dessus.png", 0, new Vec3(-0.2, 1.5, 0.7), false);
        vue(mc, "bloc_arret_jour_loin.png", 0, new Vec3(-2.2, 1.2, 2.9), false);
        vue(mc, "bloc_marche_nuit_loin.png", 1, new Vec3(-2.2, 1.2, 2.9), true);
        if (METIER == BenchKind.POLICE) {
            // Le bureau adossé, vu de trois quarts : le devant et un côté collés au mur doivent se tenir.
            for (int i = 0; i < ADOSSES.length; i++) {
                int k = i;
                Direction devant = ADOSSES[i];
                Direction cote = devant.getClockWise();
                Vec3 d = new Vec3(devant.getStepX() * 1.5 + cote.getStepX() * 0.8, 0.8,
                        devant.getStepZ() * 1.5 + cote.getStepZ() * 0.8);
                etape("vue mur " + devant.getName(), () -> regarder(mc, adosses[k], d, false), () -> true, 1800,
                        "visuels/mur_" + devant.getName() + ".png");
            }
        }
        etape("vue objet en main", () -> {
            MinecraftServer serveur = mc.getSingleplayerServer();
            mc.options.hideGui = false;
            mc.gameRenderer.setRenderHand(true);
            serveur.execute(() -> {
                ServerLevel monde = serveur.overworld();
                ServerPlayer joueur = serveur.getPlayerList().getPlayers().get(0);
                monde.setDayTime(6000);
                joueur.getInventory().setItem(joueur.getInventory().selected,
                        new ItemStack(BenchRegistry.item(METIER)));
                joueur.teleportTo(monde, banc.getX() - 3.5, banc.getY() + 0.0, banc.getZ() + 0.5, -90F, 25F);
            });
        }, () -> true, 1500, "visuels/objet_main.png");
        etape("vue inventaire", () -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(
                mc.player)), () -> true, 800, "visuels/objet_inventaire.png");
        etape("vue retour", () -> {
            souris(mc, 0, 0);
            mc.setScreen(null);
            mc.options.hideGui = false;
            mc.gameRenderer.setRenderHand(true);
            MinecraftServer serveur = mc.getSingleplayerServer();
            serveur.execute(() -> {
                ServerPlayer joueur = serveur.getPlayerList().getPlayers().get(0);
                joueur.setNoGravity(false);
                joueur.setGameMode(GameType.SURVIVAL);
                joueur.teleportTo(serveur.overworld(), banc.getX() - 1.5, banc.getY(), banc.getZ() + 0.5, -90F, 0F);
            });
        }, () -> true, 600, null);
        if (METIER == BenchKind.POLICE) {
            taser(mc);
        }
    }

    /** Le taser bricolé tel que le joueur le voit : en main, puis dans son inventaire avec sa jauge et son infobulle. */
    private static void taser(Minecraft mc) {
        etape("taser en main", () -> {
            MinecraftServer serveur = mc.getSingleplayerServer();
            serveur.execute(() -> {
                ServerPlayer joueur = serveur.getPlayerList().getPlayers().get(0);
                ItemStack taser = new ItemStack(PoliceRegistry.TASER.get());
                ItemBattery.store(taser, 4000, PoliceConfig.taserCapacity());
                joueur.getInventory().setItem(joueur.getInventory().selected, taser);
            });
        }, () -> true, 1500, "visuels/taser_main.png");
        etape("taser inventaire", () -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(
                mc.player)), () -> true, 600, null);
        etape("survol taser", () -> {
            var ecran = (net.minecraft.client.gui.screens.inventory.InventoryScreen) mc.screen;
            var slot = ecran.getMenu().slots.get(36 + mc.player.getInventory().selected);
            souris(mc, ecran.getGuiLeft() + slot.x + 8, ecran.getGuiTop() + slot.y + 8);
        }, () -> true, 800, "visuels/taser_infobulle.png");
        etape("taser fermer", () -> mc.setScreen(null), () -> true, 300, null);
    }

    private static void construireScenario(Minecraft mc) {
        if (SOUS.isEmpty()) {
            construireVues(mc);
        }
        // Mots de recherche tirés des noms réels, pour que la recherche donne des résultats quelle que soit la langue.
        etape("ouvrir", () -> ouvrirLeBanc(mc),
                () -> ecran(mc) != null && !BenchClientState.catalog().isEmpty(), 3000, "01_liste.png");
        etape("stock vide", () -> {
            int[] p = ecran(mc).hoverPoint("stock");
            mc.screen.mouseClicked(p[0], p[1], 0);
        }, () -> stock(mc) != null, 1200, "01b_stock_vide.png");
        etape("stock vide retour", () -> {
            int[] p = stock(mc).backPoint();
            mc.screen.mouseClicked(p[0], p[1], 0);
        }, () -> ecran(mc) != null, 900, null);
        etape("recherche", () -> {
            // Un mot tiré du nom réel du résultat : la recherche trouve toujours quelque chose, dans toute langue.
            String nom = BenchClientState.normalize(BenchClientState.displayName(clientDe(payable)));
            ecran(mc).setSearchText(nom.length() > 4 ? nom.substring(0, 4) : nom);
        }, () -> true, 900, "02_recherche.png");
        etape("recherche sans resultat", () -> ecran(mc).setSearchText("zzzz"), () -> true, 900,
                "02b_recherche_vide.png");
        etape("manque", () -> {
            ecran(mc).setSearchText("");
            ecran(mc).selectById(manque.id());
            ecran(mc).setQuantity(1);
        }, () -> true, 900, "03_manque.png");
        etape("payable", () -> {
            ecran(mc).selectById(payable.id());
            ecran(mc).setQuantity(3);
        }, () -> true, 900, "04_payable.png");
        if (etiquette != null) {
            etape("etiquette", () -> {
                ecran(mc).selectById(etiquette.id());
                ecran(mc).setQuantity(2);
            }, () -> true, 900, "05_etiquette.png");
        }
        etape("categorie", () -> ecran(mc).setCategory(MOD_PRINCIPAL), () -> true, 900, "06_categorie.png");
        etape("tout", () -> ecran(mc).setCategory(""), () -> true, 300, null);

        // Commandes réelles : l'écran envoie, le serveur prélève et met en file.
        Item temoin = payable.ingredients().get(0).getItems()[0].getItem();
        int[] avant = new int[1];
        etape("commandes", () -> {
            avant[0] = compter(mc, temoin);
            alimenter = true;
            ecran(mc).selectById(payable.id());
            ecran(mc).setQuantity(3);
            ecran(mc).order();
        }, () -> true, 500, null);
        for (BenchRecipe r : POUR_LA_FILE) {
            etape("commande " + r.id(), () -> {
                ecran(mc).selectById(r.id());
                ecran(mc).setQuantity(3);
                ecran(mc).order();
            }, () -> true, 400, null);
        }
        etape("file", () -> LOG.info("[demo] inventaire de {} : {} avant commande, {} après", temoin, avant[0],
                compter(mc, temoin)), () -> BenchClientState.queue().size() >= (METIER == BenchKind.POLICE ? 3 : 8), 1500,
                "07_file.png");

        // Survol : infobulles de la liste et du bouton grisé.
        etape("survol liste", () -> {
            ecran(mc).setCategory("");
            ecran(mc).selectById(payable.id());
            BenchScreen s = ecran(mc);
            int[] p = s.hoverPoint("liste");
            souris(mc, p[0], p[1]);
        }, () -> true, 800, "08_infobulle_liste.png");
        etape("survol crafter grise", () -> {
            BenchScreen s = ecran(mc);
            s.selectById(manque.id());
            s.setQuantity(1);
            int[] p = s.hoverPoint("crafter");
            souris(mc, p[0], p[1]);
        }, () -> true, 800, "09_infobulle_crafter.png");

        // Refus du serveur : on force la commande impayable, que le bouton grisé interdirait.
        etape("refus", () -> {
            ecran(mc).selectById(manque.id());
            ecran(mc).order();
            souris(mc, 0, 0);
        }, () -> !BenchClientState.lastRefusal().isEmpty(), 1200, "10_refus.png");

        // Annulation : le dernier de la file est rendu à l'inventaire.
        int[] avantAnnulation = new int[1];
        Item[] temoinAnnulation = new Item[1];
        etape("annuler", () -> {
            var file = BenchClientState.queue();
            var derniere = file.get(file.size() - 1);
            // Le témoin : un ingrédient de la recette annulée, dont le nombre doit remonter d'une unité de coût.
            temoinAnnulation[0] = clientDe(derniere.recipe()).ingredients().get(0).getItems()[0].getItem();
            avantAnnulation[0] = compter(mc, temoinAnnulation[0]);
            LOG.info("[demo] file avant annulation : {} entrées", file.size());
            ecran(mc).cancel(derniere.id());
        }, () -> true, 1500, "11_apres_annulation.png");
        etape("bilan", () -> LOG.info("[demo] file après annulation : {} entrées ; {} : {} avant, {} après",
                BenchClientState.queue().size(), temoinAnnulation[0], avantAnnulation[0],
                compter(mc, temoinAnnulation[0])), () -> true, 100, null);

        // Le stock : plus de cent piles, qu'on survole, fait défiler, vide en partie, puis qu'on quitte par le retour.
        etape("garnir stock", () -> {
            MinecraftServer serveur = mc.getSingleplayerServer();
            alimenter = false;
            serveur.execute(() -> {
                ServerPlayer joueur = serveur.getPlayerList().getPlayers().get(0);
                PlayerWorkshop atelier = WorkshopSavedData.get(serveur).of(joueur.getUUID(), METIER);
                // La file n'a plus à finir : un craft qui rendrait une pile pendant la prise fausserait le décompte.
                for (WorkshopEntry entree : new ArrayList<>(atelier.queue())) {
                    atelier.cancel(entree.id());
                }
                int n = 0;
                for (Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
                    ItemStack pile = new ItemStack(item);
                    if (n >= 130 || pile.isEmpty() || pile.getMaxStackSize() < 2) {
                        continue;
                    }
                    pile.setCount(1 + (n * 11) % pile.getMaxStackSize());
                    atelier.addToStock(pile);
                    n++;
                }
                LOG.info("[demo] stock garni : {} piles ajoutées, {} au total", n, atelier.stock().size());
            });
        }, () -> BenchClientState.stockItems() >= 1000, 300, null);
        etape("stock ouvrir", () -> {
            int[] p = ecran(mc).hoverPoint("stock");
            mc.screen.mouseClicked(p[0], p[1], 0);
        }, () -> stock(mc) != null && stock(mc).getMenu().totalStacks() >= 100, 1500, "12_stock.png");
        etape("survol stock", () -> {
            int[] p = stock(mc).slotCenter(3);
            souris(mc, p[0], p[1]);
        }, () -> true, 800, "13_stock_infobulle.png");
        etape("survol retour", () -> {
            int[] p = stock(mc).backPoint();
            souris(mc, p[0], p[1]);
        }, () -> true, 800, "13b_retour_infobulle.png");
        // L'infobulle de l'objet de l'établi, sur sa case de l'inventaire du joueur.
        etape("survol objet", () -> {
            for (net.minecraft.world.inventory.Slot slot : stock(mc).getMenu().slots) {
                if (slot.getItem().is(BenchRegistry.item(METIER))) {
                    souris(mc, stock(mc).getGuiLeft() + slot.x + 8, stock(mc).getGuiTop() + slot.y + 8);
                    return;
                }
            }
        }, () -> true, 800, "13c_objet_infobulle.png");
        int[] pilesAvant = new int[1];
        etape("stock defile", () -> {
            pilesAvant[0] = stock(mc).getMenu().totalStacks();
            LOG.info("[demo] stock : {} piles, {} lignes", pilesAvant[0], stock(mc).getMenu().totalLines());
            for (int i = 0; i < 8; i++) {
                stock(mc).mouseScrolled(10, 10, -1);
            }
        }, () -> stock(mc).firstLine() == 8, 1500, "14_stock_defile.png");
        etape("stock prise", () -> {
            pilesAvant[0] = stock(mc).getMenu().totalStacks();
            LOG.info("[demo] avant la prise : {} piles, premiere case {}", pilesAvant[0],
                    stock(mc).getMenu().slots.get(0).getItem());
            mc.gameMode.handleInventoryMouseClick(stock(mc).getMenu().containerId, 0, 0,
                    net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
        }, () -> stock(mc).getMenu().totalStacks() == pilesAvant[0] - 1, 1500, "15_stock_prise.png");
        etape("stock retour", () -> {
            LOG.info("[demo] après la prise : {} piles, premiere case {}", stock(mc).getMenu().totalStacks(),
                    stock(mc).getMenu().slots.get(0).getItem());
            int[] p = stock(mc).backPoint();
            mc.screen.mouseClicked(p[0], p[1], 0);
        }, () -> ecran(mc) != null, 1500, "16_retour.png");

        // JEI : la catégorie de ce métier ouverte, celle de l'autre en onglet voisin.
        etape("jei", () -> {
            fermer(mc);
            montrerDansJei(mc);
        }, () -> mc.screen != null && mc.screen.getClass().getName().contains("jei"), 1500, "17_jei.png");
    }

    private static void fermer(Minecraft mc) {
        mc.player.closeContainer();
        mc.setScreen(null);
    }

    /** JEI n'est pas une dépendance de compilation de {@code devcontent} : tout passe par réflexion. */
    private static void montrerDansJei(Minecraft mc) {
        try {
            Class<?> plugin = Class.forName("dev.oneforallsurvival.bench.compat.BenchJeiPlugin");
            var champRuntime = plugin.getDeclaredField("runtime");
            champRuntime.setAccessible(true);
            var champTypes = plugin.getDeclaredField("TYPES");
            champTypes.setAccessible(true);
            Object jei = champRuntime.get(null);
            if (jei == null) {
                throw new IllegalStateException("JEI n'a pas démarré");
            }
            java.util.Map<?, ?> types = (java.util.Map<?, ?>) champTypes.get(null);
            List<Object> voulus = new ArrayList<>();
            voulus.add(types.get(METIER));
            for (BenchKind autre : BenchKind.values()) {
                // Au policier, sa catégorie seule : JEI ouvre sinon la première dans son ordre à lui.
                if (autre != METIER && METIER != BenchKind.POLICE) {
                    voulus.add(types.get(autre));
                }
            }
            Object gui = Class.forName("mezz.jei.api.runtime.IJeiRuntime").getMethod("getRecipesGui").invoke(jei);
            Class.forName("mezz.jei.api.runtime.IRecipesGui").getMethod("showTypes", List.class).invoke(gui, voulus);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static BenchRecipe clientDe(BenchRecipe serveur) {
        return clientDe(serveur.id());
    }

    private static BenchRecipe clientDe(net.minecraft.resources.ResourceLocation id) {
        for (BenchRecipe r : BenchClientState.catalog()) {
            if (r.id().equals(id)) {
                return r;
            }
        }
        throw new IllegalStateException("recette absente du catalogue client : " + id);
    }

    private static long debutAction;
    private static long debutAttente;

    /** Vrai pendant les étapes « vue » et celles du taser, qui se passent de l'écran de l'établi. */
    private static boolean enMonde() {
        if (indexEtape < 0 || indexEtape >= ETAPES.size()) {
            return false;
        }
        String nom = ETAPES.get(indexEtape).nom();
        return nom.startsWith("vue") || nom.contains("taser");
    }

    private static void jouer(Minecraft mc) throws IOException {
        if (rouvrir && mc.screen == null) {
            rouvrir = false;
            if (!enMonde()) {
                ouvrirLeBanc(mc);
            }
            return;
        }
        if (indexEtape >= ETAPES.size()) {
            return;
        }
        long maintenant = System.nanoTime();
        if (indexEtape < 0) {
            indexEtape = 0;
            actionFaite = false;
        }
        if (FORCER && mc.getWindow().getGuiScale() != ECHELLE) {
            mc.getWindow().setGuiScale(ECHELLE);
            if (mc.screen != null) {
                mc.screen.resize(mc, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
            }
        }
        Etape e = ETAPES.get(indexEtape);
        if (!e.nom().startsWith("survol") && !e.nom().equals("refus")) {
            souris(mc, 1, 1); // l'ouverture de l'écran recentre le curseur réel
        }
        if (!actionFaite) {
            if (!e.nom().equals("ouvrir") && !enMonde() && ecran(mc) == null && stock(mc) == null) {
                // Borné aussi : une étape qui attend un écran qui ne viendra pas figeait le client, verrou tenu.
                if (debutAttente == 0) {
                    debutAttente = maintenant;
                } else if (maintenant - debutAttente > 30_000_000_000L) {
                    throw new IllegalStateException("écran jamais rouvert avant l'étape : " + e.nom());
                }
                return; // attend que l'écran soit rouvert
            }
            debutAttente = 0;
            LOG.info("[demo] étape : {}", e.nom());
            if (!e.nom().startsWith("survol")) {
                souris(mc, 1, 1); // le curseur réel traînerait une infobulle dans l'image
            }
            e.action().run();
            actionFaite = true;
            debutAction = maintenant;
            debutRepos = 0;
            return;
        }
        if (!e.pret().getAsBoolean()) {
            if (maintenant - debutAction > 30_000_000_000L) {
                throw new IllegalStateException("étape sans issue : " + e.nom());
            }
            return;
        }
        if (debutRepos == 0) {
            debutRepos = maintenant;
        }
        if ((maintenant - debutRepos) / 1_000_000L < e.reposMs()) {
            return;
        }
        if (e.image() != null) {
            capturer(mc, e.image());
        }
        indexEtape++;
        actionFaite = false;
        if (indexEtape >= ETAPES.size()) {
            terminer(mc);
        }
    }

    // ================================================================================================
    // Images
    // ================================================================================================

    private static void capturer(Minecraft mc, String fichier) throws IOException {
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int l = image.getWidth();
            int h = image.getHeight();
            BufferedImage img = new BufferedImage(l, h, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < l; x++) {
                    int p = image.getPixelRGBA(x, y);
                    img.setRGB(x, y, ((p & 0xFF) << 16) | (p & 0xFF00) | ((p >> 16) & 0xFF));
                }
            }
            ImageIO.write(img, "png", dossier.resolve(fichier).toFile());
            images++;
            LOG.info("[demo] image {} ({} x {}, échelle GUI {}), file: {} entrées, recherche: {} résultats", fichier, l, h,
                    mc.getWindow().getGuiScale(), BenchClientState.queue().size(),
                    ecran(mc) == null ? -1 : ecran(mc).shownRecipes().size());
        }
    }

    private static void terminer(Minecraft mc) {
        phase = Phase.FIN;
        LOG.info("[demo] terminé : {} images, {}", images, echec == null ? "sans erreur" : echec);
        mc.stop();
    }
}
