package dev.oneforallsurvival.mine;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.role.RoleGate;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.util.FakePlayer;
import org.slf4j.Logger;

/**
 * La mine : génération courante, entrée et sortie des joueurs, reset à chaud. Tout ce qui crée, retire ou fait changer
 * de dimension passe par {@link #later} et s'exécute en fin de tic, hors de la boucle des niveaux du serveur.
 */
public final class MineWorld {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Où le joueur arrive sur la plate-forme, par rapport au portail de retour posé en (0, y, 0). */
    public static final double ARRIVAL_X = 0.5;
    public static final double ARRIVAL_Z = 2.5;
    private static final int PLATFORM_RADIUS = 3;
    public static final int PORTAL_COOLDOWN_TICKS = 60;

    /** L'horloge (heure réelle en millisecondes) ; les essais la remplacent. */
    public static volatile LongSupplier clock = System::currentTimeMillis;
    /** Le fuseau des heures de reset : celui du serveur. */
    public static volatile ZoneId zone = ZoneId.systemDefault();

    /** Pour les essais : la graine du prochain reset (consommée une fois). */
    public static volatile Long forcedSeed;

    private static final List<Runnable> QUEUE = new ArrayList<>();
    private static final Map<UUID, Long> COOLDOWN = new ConcurrentHashMap<>();
    private static boolean resetRequested;
    private static int sentWarnings;
    private static Instant warnedBoundary = Instant.EPOCH;
    private static long retryAfterMillis;

    private MineWorld() {}

    // ------------------------------------------------------------------------------------------
    // File de fin de tic

    /** Exécute {@code task} à la fin du tic en cours. */
    public static synchronized void later(Runnable task) {
        QUEUE.add(task);
    }

    /** Demande un reset à chaud, fait à la fin du tic. */
    public static synchronized void requestReset() {
        resetRequested = true;
    }

    static void drain(MinecraftServer server) {
        MineLevels.finishRetired(server, false);
        List<Runnable> tasks;
        boolean reset;
        synchronized (MineWorld.class) {
            tasks = new ArrayList<>(QUEUE);
            QUEUE.clear();
            reset = resetRequested;
            resetRequested = false;
        }
        for (Runnable t : tasks) {
            try {
                t.run();
            } catch (RuntimeException e) {
                LOGGER.error("[mine] tâche en échec", e);
            }
        }
        if (reset) {
            try {
                resetNow(server);
            } catch (RuntimeException e) {
                LOGGER.error("[mine] reset en échec", e);
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Planning

    public static boolean isStale(MinecraftServer server) {
        MineSavedData d = MineSavedData.get(server);
        return d.generation() > 0 && MineSchedule.isStale(d.lastResetMillis(), Instant.ofEpochMilli(clock.getAsLong()),
                zone, MineConfig.resetHour(), MineConfig.resetIntervalHours());
    }

    public static Instant nextReset() {
        return MineSchedule.nextBoundary(Instant.ofEpochMilli(clock.getAsLong()), zone, MineConfig.resetHour(),
                MineConfig.resetIntervalHours());
    }

    /** Une fois par seconde : reset prévu, ou avertissements aux joueurs présents. */
    static void secondTick(MinecraftServer server) {
        MineSavedData d = MineSavedData.get(server);
        if (d.generation() == 0) {
            return;
        }
        long now = clock.getAsLong();
        if (isStale(server)) {
            if (now >= retryAfterMillis) {
                try {
                    resetNow(server);
                } catch (RuntimeException e) {
                    LOGGER.error("[mine] reset prévu en échec, nouvel essai dans une minute", e);
                    retryAfterMillis = now + 60_000L;
                }
            }
            return;
        }
        Instant next = nextReset();
        if (!next.equals(warnedBoundary)) {
            warnedBoundary = next;
            sentWarnings = 0;
        }
        long remaining = (next.toEpochMilli() - now) / 1000L;
        int due = MineSchedule.dueWarning(remaining, sentWarnings);
        if (due > 0) {
            sentWarnings = MineSchedule.markSent(sentWarnings, due);
            for (ServerPlayer p : playersInMine(server)) {
                p.sendSystemMessage(Component.translatable("message.oneforallsurvival.mine.warning." + due));
            }
        }
    }

    public static List<ServerPlayer> playersInMine(MinecraftServer server) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (MineKeys.isMine(p.level())) {
                out.add(p);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------------------------------
    // Démarrage

    /** Au démarrage : dossiers périmés supprimés, mine périmée régénérée avant que quiconque y entre, mine habitée rechargée. */
    public static void onStart(MinecraftServer server) {
        MineSavedData d = MineSavedData.get(server);
        if (d.generation() == 0) {
            return;
        }
        if (isStale(server)) {
            LOGGER.info("[mine] mine périmée au démarrage (dernier reset {}), reset avant toute entrée",
                    Instant.ofEpochMilli(d.lastResetMillis()));
            resetNow(server);
            return;
        }
        MineLevels.deleteLeftovers(server, d.generation());
        boolean inhabited = d.visits().values().stream().anyMatch(v -> v.generation() == d.generation());
        if (inhabited) {
            level(server);
        }
    }

    // ------------------------------------------------------------------------------------------
    // La mine courante

    /** La dimension de la mine courante ; elle est créée (et sa plate-forme bâtie) au premier besoin. */
    public static ServerLevel level(MinecraftServer server) {
        MineSavedData d = MineSavedData.get(server);
        if (d.generation() == 0) {
            d.startGeneration(1, RandomSource.create().nextLong(), clock.getAsLong());
            server.overworld().getDataStorage().save();
        }
        ServerLevel level = MineLevels.find(server, d.generation());
        if (level == null) {
            if (!MineLevels.exists(server, d.generation())) {
                d.startGeneration(d.generation(), d.seed(), d.lastResetMillis());
            }
            level = MineLevels.create(server, d.generation(), d.seed());
        }
        if (!d.arrivalReady()) {
            buildArrival(level, d);
        }
        return level;
    }

    /** La mine courante si elle est chargée, sans la créer. */
    public static ServerLevel loaded(MinecraftServer server) {
        MineSavedData d = MineSavedData.get(server);
        return d.generation() == 0 ? null : MineLevels.find(server, d.generation());
    }

    static void buildArrival(ServerLevel level, MineSavedData d) {
        for (int cx = -2; cx <= 1; cx++) {
            for (int cz = -2; cz <= 1; cz++) {
                level.getChunk(cx, cz);
            }
        }
        int y = groundY(level, 0, 0);
        BlockState floor = Blocks.STONE_BRICKS.defaultBlockState();
        for (int dx = -PLATFORM_RADIUS; dx <= PLATFORM_RADIUS; dx++) {
            for (int dz = -PLATFORM_RADIUS; dz <= PLATFORM_RADIUS; dz++) {
                level.setBlock(new BlockPos(dx, y - 1, dz), floor, 2);
                for (int dy = 0; dy <= 5; dy++) {
                    level.setBlock(new BlockPos(dx, y + dy, dz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        level.setBlock(new BlockPos(0, y, 0), MineRegistry.PORTAL.get().defaultBlockState(), 3);
        d.setArrival(y);
        level.getServer().overworld().getDataStorage().save();
    }

    /** Le premier bloc libre au-dessus du sol (arbres et feuillages ignorés). */
    static int groundY(ServerLevel level, int x, int z) {
        int y = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
        while (y > level.getMinBuildHeight() + 2) {
            BlockState below = level.getBlockState(new BlockPos(x, y - 1, z));
            if (below.is(BlockTags.LOGS) || below.is(BlockTags.LEAVES) || below.is(BlockTags.REPLACEABLE)) {
                y--;
            } else {
                break;
            }
        }
        return y;
    }

    // ------------------------------------------------------------------------------------------
    // Reset à chaud

    /**
     * Le reset : joueurs ramenés à leur portail d'entrée, génération suivante (graine neuve) inscrite et sauvée, ancienne
     * dimension retirée du serveur, fermée, son dossier supprimé. La nouvelle dimension se crée à la prochaine entrée.
     */
    public static void resetNow(MinecraftServer server) {
        MineSavedData d = MineSavedData.get(server);
        int oldGen = d.generation();
        ServerLevel old = oldGen == 0 ? null : MineLevels.find(server, oldGen);
        if (old != null) {
            for (ServerPlayer p : new ArrayList<>(old.players())) {
                p.sendSystemMessage(Component.translatable("message.oneforallsurvival.mine.reset_now"));
                leaveNow(p);
            }
        }
        int newGen = oldGen + 1;
        Long forced = forcedSeed;
        forcedSeed = null;
        long seed = forced != null ? forced : RandomSource.create().nextLong();
        d.startGeneration(newGen, seed, clock.getAsLong());
        server.overworld().getDataStorage().save();
        sentWarnings = 0;
        if (old != null) {
            MineLevels.retire(server, old, oldGen);
        } else if (oldGen > 0 && !MineLevels.delete(server, oldGen)) {
            LOGGER.warn("[mine] dossier de la génération {} non supprimé, nouvel essai au prochain reset ou démarrage", oldGen);
        }
        MineLevels.deleteLeftovers(server, newGen);
        LOGGER.info("[mine] reset : génération {} -> {} (graine {})", oldGen, newGen, seed);
    }

    // ------------------------------------------------------------------------------------------
    // Entrée et sortie

    /** Le joueur peut-il se servir du portail ? */
    public static boolean allowed(ServerPlayer player) {
        String role = MineConfig.accessRole();
        return role.isEmpty() || RoleGate.canDoWork(player, role);
    }

    /** Le joueur touche un portail : entrée depuis le monde, retour s'il est dans la mine (fin de tic). */
    public static void portalTouched(ServerPlayer player, BlockPos portal) {
        if (player instanceof FakePlayer) {
            return;
        }
        long tick = player.server.getTickCount();
        Long until = COOLDOWN.get(player.getUUID());
        if (until != null && tick < until) {
            return;
        }
        COOLDOWN.put(player.getUUID(), tick + PORTAL_COOLDOWN_TICKS);
        queueTravel(player, portal);
    }

    /** Portail et commandes : une seconde action du même tic ne doit jamais inverser le trajet. */
    static void queueTravel(ServerPlayer player, BlockPos portal) {
        ServerLevel source = player.serverLevel();
        BlockPos pos = portal.immutable();
        later(() -> {
            if (player.serverLevel() != source || !player.isAlive() || player.hasDisconnected()) {
                return;
            }
            if (MineKeys.isMine(source)) {
                leaveNow(player);
            } else {
                enterNow(player, pos);
            }
        });
    }

    private static void enterNow(ServerPlayer player, BlockPos portal) {
        MinecraftServer server = player.server;
        if (!allowed(player)) {
            player.sendSystemMessage(Component.translatable("message.oneforallsurvival.mine.denied"));
            return;
        }
        ServerLevel mine = level(server);
        MineSavedData d = MineSavedData.get(server);
        ResourceKey<Level> from = player.level().dimension();
        d.putVisit(player.getUUID(), new MineSavedData.Visit(d.generation(), from.location(), portal, player.getYRot()));
        mine.getChunk(0, 0);
        player.teleportTo(mine, ARRIVAL_X, d.arrivalY(), ARRIVAL_Z, 180f, 0f);
        COOLDOWN.put(player.getUUID(), (long) server.getTickCount() + PORTAL_COOLDOWN_TICKS);
        long minutes = Math.max(1, (nextReset().toEpochMilli() - clock.getAsLong()) / 60_000L);
        player.sendSystemMessage(Component.translatable("message.oneforallsurvival.mine.enter", minutes));
    }

    /** Ramène le joueur à son portail d'entrée (ou au spawn du monde) ; fin de tic seulement. */
    public static void leaveNow(ServerPlayer player) {
        MinecraftServer server = player.server;
        MineSavedData d = MineSavedData.get(server);
        MineSavedData.Visit v = d.visit(player.getUUID());
        if (v == null && !MineKeys.isMine(player.level())) {
            return;
        }
        ServerLevel target = null;
        BlockPos portal = null;
        float yaw = player.getYRot();
        if (v != null) {
            target = server.getLevel(ResourceKey.create(Registries.DIMENSION, v.dimension()));
            portal = v.portal();
            yaw = v.yaw();
        }
        double x;
        double y;
        double z;
        boolean auPortail = target != null && !MineKeys.isMine(target) && portal != null;
        if (auPortail) {
            BlockPos spot = MinePortalSpot.find(target, portal);
            x = spot.getX() + 0.5;
            y = spot.getY();
            z = spot.getZ() + 0.5;
        } else {
            target = server.overworld();
            BlockPos spawn = target.getSharedSpawnPos();
            target.getChunk(spawn.getX() >> 4, spawn.getZ() >> 4);
            BlockPos top = target.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, spawn);
            x = top.getX() + 0.5;
            y = top.getY();
            z = top.getZ() + 0.5;
        }
        LOGGER.info("[mine] retour {} -> {} ({})", player.level().dimension().location(), target.dimension().location(),
                auPortail ? "portail" : "apparition");
        player.teleportTo(target, x, y, z, yaw, 0f);
        if (player.serverLevel() != target) {
            LOGGER.warn("[mine] retour non effectué, dimension actuelle : {}", player.level().dimension().location());
            return;
        }
        d.removeVisit(player.getUUID());
        COOLDOWN.put(player.getUUID(), (long) server.getTickCount() + PORTAL_COOLDOWN_TICKS);
    }

    /** À la connexion : un joueur resté dans une mine qui n'existe plus (ou qui n'est plus chargée) est ramené dehors. */
    static void onLogin(ServerPlayer player) {
        MineSavedData d = MineSavedData.get(player.server);
        MineSavedData.Visit v = d.visit(player.getUUID());
        if (v == null) {
            return;
        }
        boolean inCurrentMine = MineKeys.isMine(player.level()) && MineKeys.generation(player.level().dimension()) == d.generation()
                && v.generation() == d.generation();
        if (inCurrentMine) {
            return;
        }
        later(() -> {
            if (player.hasDisconnected()) {
                return;
            }
            player.sendSystemMessage(Component.translatable("message.oneforallsurvival.mine.reset_offline"));
            leaveNow(player);
        });
    }

    /** Chaque seconde : un visiteur qui n'est plus dans la mine (autre commande, autre mod) perd sa visite. */
    static void forgetVisitors(MinecraftServer server) {
        MineSavedData d = MineSavedData.get(server);
        if (d.visits().isEmpty()) {
            return;
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (d.visit(p.getUUID()) != null && !MineKeys.isMine(p.level())) {
                d.removeVisit(p.getUUID());
            }
        }
    }

    public static void forgetCooldown(UUID id) {
        COOLDOWN.remove(id);
    }
}
