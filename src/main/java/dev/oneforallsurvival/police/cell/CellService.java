package dev.oneforallsurvival.police.cell;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceConfig;
import dev.oneforallsurvival.police.PoliceLog;
import dev.oneforallsurvival.police.PoliceRestraints;
import dev.oneforallsurvival.police.Restraint;
import dev.oneforallsurvival.police.RestraintService;
import dev.oneforallsurvival.role.RoleGate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongSupplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.network.PacketDistributor;

/**
 * L'incarcération (feature 61) : incarcérer un menotté dans une cellule close, compter la peine en temps connecté,
 * constater l'évasion, libérer. Toute peine finit : purgée, levée par la police ou l'équipe, par la mort, par la sortie du
 * détenu ou par la disparition de la porte.
 *
 * <p>Fil du serveur seulement. L'horloge est injectable pour les essais.
 */
public final class CellService {

    /** Ce qu'a donné une demande ; les noms de {@link CellRules.Result} y sont repris tels quels. */
    public enum Outcome {
        DONE, NOT_ALLOWED, ALREADY, NOT_CUFFED, TOO_FAR, BAD_DURATION, OPEN, TOO_BIG, DOOR_OPEN, OTHER_OPENING,
        DOOR_NOT_IN_WALL
    }

    /** Pourquoi une peine finit. */
    public enum CellRelease { SERVED, POLICE, STAFF, DEATH, ESCAPED, CELL_GONE }

    /** Distance au plus entre le policier et la porte, en blocs. */
    public static final double DOOR_REACH = 6.0;

    private static final String MESSAGE = "message.oneforallsurvival.cell.";
    private static final int SAMPLE_PERIOD_TICKS = 20;
    /** Écart compté au plus entre deux échantillons d'un détenu (comme les menottes). */
    private static final long MAX_GAP_MILLIS = 60_000L;
    private static final long MINUTE = 60_000L;

    /** Par détenu connecté : l'instant jusqu'où sa peine est comptée. */
    private static final Map<UUID, Long> LAST = new HashMap<>();
    /** Par détenu vu hors de sa cellule : depuis quand. */
    private static final Map<UUID, Long> OUTSIDE = new HashMap<>();
    private static LongSupplier clock = System::currentTimeMillis;
    private static int tickCounter;

    private CellService() {}

    /** Pour les essais : l'horloge du compte (millisecondes) ; {@code null} rend l'heure réelle. */
    public static void useClock(LongSupplier source) {
        clock = source == null ? System::currentTimeMillis : source;
    }

    /** Pour les essais et l'arrêt : oublie les comptes en mémoire. */
    public static void reset() {
        LAST.clear();
        OUTSIDE.clear();
        tickCounter = 0;
    }

    public static boolean isJailed(Player player) {
        return Detention.isJailed(player);
    }

    /** Les détenus connus derrière cette porte (moitié basse), connectés ou non. */
    public static Set<UUID> occupants(ServerLevel level, BlockPos door) {
        return CellBook.get(level.getServer()).occupants(GlobalPos.of(level.dimension(), door));
    }

    // --- Incarcérer ------------------------------------------------------------------------------------------------

    /** {@code officer} incarcère {@code target}, menotté dans la cellule de la porte {@code door}, pour {@code minutes}. */
    public static Outcome jail(ServerPlayer officer, ServerPlayer target, BlockPos door, int minutes) {
        if (!mayWork(officer) || officer.getUUID().equals(target.getUUID()) || target.hasDisconnected()
                || !PoliceRestraints.mayAct(officer, target)) {
            return Outcome.NOT_ALLOWED;
        }
        Component name = PoliceLog.visibleName(target);
        if (isJailed(target)) {
            return refuse(officer, Outcome.ALREADY, name);
        }
        if (!Restraint.isCuffed(target)) {
            return refuse(officer, Outcome.NOT_CUFFED, name);
        }
        ServerLevel level = officer.serverLevel();
        BlockState state = level.getBlockState(door);
        if (!(state.getBlock() instanceof CellDoorBlock block)) {
            return refuse(officer, Outcome.DOOR_NOT_IN_WALL, name);
        }
        BlockPos base = CellDoorBlock.lower(state, door);
        if (target.level() != level || !nearDoor(officer, base)) {
            return refuse(officer, Outcome.TOO_FAR, name);
        }
        if (minutes < 1 || minutes > PoliceConfig.cellMaxMinutes()) {
            officer.sendSystemMessage(Component.translatable(MESSAGE + "refused.bad_duration",
                    PoliceConfig.cellMaxMinutes()));
            return Outcome.BAD_DURATION;
        }
        CellRules.Cell cell = cellAround(level, target, base);
        if (cell.result() != CellRules.Result.OK) {
            return refuse(officer, Outcome.valueOf(cell.result().name()), name);
        }
        Detention.write(target, new Detention(officer.getUUID(), officer.getGameProfile().getName(), minutes * MINUTE,
                0L, level.dimension(), base, List.copyOf(cell.inside()), EconomyClock.now()));
        CellBook.get(level.getServer()).add(GlobalPos.of(level.dimension(), base), target.getUUID());
        block.setLocked(level, base, true);
        target.stopRiding();
        LAST.put(target.getUUID(), clock.getAsLong());
        OUTSIDE.remove(target.getUUID());
        // Après la peine écrite : les menottes tombent et vont au policier.
        RestraintService.release(target, RestraintService.Reason.JAILED, officer);
        PoliceLog.gesture(officer, target, PoliceAction.JAIL, "incarcéré " + minutes + " min");
        officer.sendSystemMessage(Component.translatable(MESSAGE + "jailed", name, minutes));
        target.sendSystemMessage(Component.translatable(MESSAGE + "jailed_you", minutes, base.getX(), base.getY(),
                base.getZ()));
        return Outcome.DONE;
    }

    /**
     * La cellule autour de {@code target}. Adossé à des barreaux ou à une vitre, ses pieds sont dans la case de la paroi :
     * les autres cases que son corps touche sont alors essayées. Dehors, le corps ne touche jamais l'intérieur.
     */
    public static CellRules.Cell cellAround(ServerLevel level, ServerPlayer target, BlockPos door) {
        BlockPos feet = target.blockPosition();
        CellRules.Cell cell = CellRules.scan(level, feet, door);
        if (cell.result() == CellRules.Result.OK) {
            return cell;
        }
        AABB box = target.getBoundingBox().deflate(1.0e-3);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, feet.getY(), box.minZ),
                BlockPos.containing(box.maxX, feet.getY(), box.maxZ))) {
            if (pos.equals(feet) || pos.equals(door)) {
                continue;
            }
            CellRules.Cell other = CellRules.scan(level, pos.immutable(), door);
            if (other.result() == CellRules.Result.OK) {
                return other;
            }
        }
        return cell;
    }

    private static Outcome refuse(ServerPlayer officer, Outcome outcome, Component name) {
        officer.sendSystemMessage(Component.translatable(
                MESSAGE + "refused." + outcome.name().toLowerCase(Locale.ROOT), name));
        return outcome;
    }

    /** Le métier ou l'équipe, jamais un faux joueur, ni à terre, ni étourdi, ni menotté. */
    public static boolean mayWork(ServerPlayer officer) {
        return !(officer instanceof FakePlayer) && RoleGate.requirePolice(officer) && CellDoorBlock.keyHolder(officer);
    }

    public static boolean nearDoor(ServerPlayer player, BlockPos door) {
        return player.position().distanceToSqr(Vec3.atBottomCenterOf(door)) <= DOOR_REACH * DOOR_REACH;
    }

    // --- L'écran de la porte ---------------------------------------------------------------------------------------

    /** Un menotté plus loin de la porte que cela n'est pas cherché. */
    private static final double SCREEN_SEARCH = 8.0;

    /**
     * Le porteur de clé clique la porte fermée à clé : s'il y a un menotté à incarcérer derrière ou un détenu de cette
     * porte, l'écran s'ouvre ; un menotté derrière dans une pièce qui n'est pas une cellule est dit au policier. Faux :
     * personne, la porte s'ouvre comme d'habitude.
     */
    static boolean openScreen(ServerPlayer officer, BlockPos door) {
        if (!mayWork(officer)) {
            return false;
        }
        ServerLevel level = officer.serverLevel();
        BlockState state = level.getBlockState(door);
        if (!(state.getBlock() instanceof CellDoorBlock)) {
            return false;
        }
        List<CellOpenPacket.Person> held = new ArrayList<>();
        for (UUID id : occupants(level, door)) {
            ServerPlayer detainee = level.getServer().getPlayerList().getPlayer(id);
            if (detainee != null && Detention.read(detainee).map(d -> d.door().equals(door)).orElse(false)) {
                held.add(new CellOpenPacket.Person(detainee.getId(), PoliceLog.visibleName(detainee).getString(),
                        remainingMinutes(detainee).orElse(0)));
            }
        }
        List<CellOpenPacket.Person> cuffed = new ArrayList<>();
        Outcome refused = null;
        Component refusedName = null;
        Vec3 center = Vec3.atBottomCenterOf(door);
        Vec3 normal = Vec3.atLowerCornerOf(state.getValue(DoorBlock.FACING).getNormal());
        double side = Math.signum(officer.position().subtract(center).dot(normal));
        for (ServerPlayer player : level.players()) {
            if (player == officer || !Restraint.isCuffed(player) || isJailed(player)
                    || player.position().distanceToSqr(center) > SCREEN_SEARCH * SCREEN_SEARCH
                    || Math.signum(player.position().subtract(center).dot(normal)) == side) {
                continue;
            }
            CellRules.Result result = cellAround(level, player, door).result();
            if (result == CellRules.Result.OK) {
                cuffed.add(new CellOpenPacket.Person(player.getId(), PoliceLog.visibleName(player).getString(), 0));
            } else {
                refused = Outcome.valueOf(result.name());
                refusedName = PoliceLog.visibleName(player);
            }
        }
        if (cuffed.isEmpty() && held.isEmpty()) {
            if (refused == null) {
                return false;
            }
            refuse(officer, refused, refusedName);
            return true;
        }
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> officer),
                new CellOpenPacket(door, cuffed, held, PoliceConfig.cellMaxMinutes()));
        return true;
    }

    /** Un geste de l'écran : la porte doit en être une, à portée, et l'auteur porter la clé. */
    public static void receive(ServerPlayer officer, CellActionPacket packet) {
        ServerLevel level = officer.serverLevel();
        BlockPos door = packet.door();
        if (!mayWork(officer) || !level.hasChunkAt(door) || !nearDoor(officer, door)) {
            return;
        }
        BlockState state = level.getBlockState(door);
        if (!(state.getBlock() instanceof CellDoorBlock block) || !CellDoorBlock.lower(state, door).equals(door)) {
            return;
        }
        if (packet.action() == CellActionPacket.Action.OPEN) {
            block.open(officer, level, door);
            return;
        }
        if (level.getEntity(packet.target()) instanceof ServerPlayer target) {
            if (packet.action() == CellActionPacket.Action.JAIL) {
                jail(officer, target, door, packet.minutes());
            } else {
                freeByPolice(officer, target, door);
            }
        }
    }

    // --- Libérer ---------------------------------------------------------------------------------------------------

    /** La libération par un policier, depuis la porte {@code door} de la cellule du détenu. Jamais un détenu à terre. */
    public static Outcome freeByPolice(ServerPlayer officer, ServerPlayer target, BlockPos door) {
        if (!mayWork(officer) || officer.getUUID().equals(target.getUUID())
                || !PoliceRestraints.mayAct(officer, target)) {
            return Outcome.NOT_ALLOWED;
        }
        Detention detention = Detention.read(target).orElse(null);
        if (detention == null || !detention.door().equals(door)
                || !detention.dimension().equals(officer.level().dimension())) {
            return Outcome.NOT_ALLOWED;
        }
        if (!nearDoor(officer, door)) {
            return refuse(officer, Outcome.TOO_FAR, PoliceLog.visibleName(target));
        }
        release(target, CellRelease.POLICE, officer);
        return Outcome.DONE;
    }

    /**
     * Met fin à la peine de {@code target} : ligne au journal et au casier, avis, porte déverrouillée si plus personne n'y
     * est détenu (sauf évasion). Faux si ce joueur n'est pas détenu.
     */
    public static boolean release(ServerPlayer target, CellRelease why, @Nullable ServerPlayer by) {
        Detention was = Detention.read(target).orElse(null);
        if (was == null) {
            return false;
        }
        MinecraftServer server = target.server;
        Detention.write(target, null);
        LAST.remove(target.getUUID());
        OUTSIDE.remove(target.getUUID());
        GlobalPos door = GlobalPos.of(was.dimension(), was.door());
        CellBook book = CellBook.get(server);
        book.remove(door, target.getUUID());
        if (why != CellRelease.ESCAPED && why != CellRelease.CELL_GONE && book.occupants(door).isEmpty()) {
            unlock(server, was);
        }
        PoliceLog.gesture(by != null ? by : target, target,
                why == CellRelease.ESCAPED ? PoliceAction.JAIL_ESCAPE : PoliceAction.JAIL_END, switch (why) {
                    case SERVED -> "peine purgée";
                    case POLICE -> "libéré par la police";
                    case STAFF -> "libéré par l'équipe";
                    case DEATH -> "peine levée par la mort";
                    case ESCAPED -> "évasion";
                    case CELL_GONE -> "peine levée : la porte de la cellule a disparu";
                });
        target.sendSystemMessage(Component.translatable(MESSAGE + "end_you." + why.name().toLowerCase(Locale.ROOT)));
        Component name = PoliceLog.visibleName(target);
        if (why == CellRelease.ESCAPED) {
            for (ServerPlayer police : server.getPlayerList().getPlayers()) {
                if (police != target && RoleGate.canDoPoliceWork(police)) {
                    police.sendSystemMessage(Component.translatable(MESSAGE + "escaped", name));
                }
            }
        } else {
            ServerPlayer jailer = server.getPlayerList().getPlayer(was.by());
            if (jailer != null && jailer != target) {
                jailer.sendSystemMessage(Component.translatable(MESSAGE + "end_other", name));
            }
            if (by != null && by != target && by != jailer) {
                by.sendSystemMessage(Component.translatable(MESSAGE + "end_other", name));
            }
        }
        return true;
    }

    private static void unlock(MinecraftServer server, Detention was) {
        ServerLevel level = server.getLevel(was.dimension());
        if (level != null && level.getBlockState(was.door()).getBlock() instanceof CellDoorBlock block) {
            block.setLocked(level, was.door(), false);
        }
    }

    // --- Temps connecté et évasion ---------------------------------------------------------------------------------

    public static void tick(MinecraftServer server) {
        if (++tickCounter < SAMPLE_PERIOD_TICKS) {
            return;
        }
        tickCounter = 0;
        sample(server, clock.getAsLong());
    }

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            tick(event.getServer());
        }
    }

    /**
     * Crédite chaque détenu connecté jusqu'à {@code now}, libère les peines purgées, puis regarde où sont les autres. Une
     * horloge qui recule ne compte rien.
     */
    public static void sample(MinecraftServer server, long now) {
        for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
            Detention detention = Detention.read(player).orElse(null);
            if (detention == null) {
                continue;
            }
            Long last = LAST.get(player.getUUID());
            long gap = last == null ? 0L : Math.min(Math.max(0L, now - last), MAX_GAP_MILLIS);
            LAST.put(player.getUUID(), now);
            if (gap > 0L) {
                detention = detention.withServed(detention.servedMillis() + gap);
                Detention.write(player, detention);
            }
            if (detention.served()) {
                release(player, CellRelease.SERVED, null);
            } else {
                watch(server, player, detention, now);
            }
        }
    }

    private static void watch(MinecraftServer server, ServerPlayer player, Detention detention, long now) {
        ServerLevel level = server.getLevel(detention.dimension());
        // Un chunk non chargé ne dit rien de la porte : on ne conclut pas.
        if (level == null || level.hasChunkAt(detention.door())
                && !(level.getBlockState(detention.door()).getBlock() instanceof CellDoorBlock)) {
            release(player, CellRelease.CELL_GONE, null);
            return;
        }
        // À terre, il ne s'évade pas : on a pu l'emporter.
        if (inside(player, detention) || DownedService.isDowned(player) || player.isDeadOrDying()) {
            OUTSIDE.remove(player.getUUID());
            return;
        }
        long since = OUTSIDE.computeIfAbsent(player.getUUID(), id -> now);
        if (now - since < PoliceConfig.cellEscapeGraceSeconds() * 1000L) {
            return;
        }
        BlockState door = level.getBlockState(detention.door());
        boolean locked = door.getBlock() instanceof CellDoorBlock && door.getValue(CellDoorBlock.LOCKED);
        // Porte déverrouillée par la police : il sort libre.
        release(player, locked ? CellRelease.ESCAPED : CellRelease.POLICE, null);
    }

    /** Vrai si le corps du détenu touche sa cellule (l'embrasure d'une porte ouverte comprise). */
    private static boolean inside(ServerPlayer player, Detention detention) {
        if (!player.level().dimension().equals(detention.dimension())) {
            return false;
        }
        Set<BlockPos> cells = new HashSet<>(detention.inside());
        BlockState door = player.level().getBlockState(detention.door());
        if (door.getBlock() instanceof CellDoorBlock && door.getValue(DoorBlock.OPEN)) {
            cells.add(detention.door());
            cells.add(detention.door().above());
        }
        AABB box = player.getBoundingBox().deflate(1.0e-3);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            if (cells.contains(pos)) {
                return true;
            }
        }
        return false;
    }

    /** Le temps restant d'un détenu, en minutes entamées ; vide s'il n'est pas détenu. */
    public static Optional<Integer> remainingMinutes(ServerPlayer player) {
        return Detention.read(player).map(d -> (int) ((d.remainingMillis() + MINUTE - 1) / MINUTE));
    }

    // --- Connexion, mort, arrêt ------------------------------------------------------------------------------------

    /** Connexion : le compte repart de maintenant (rien hors ligne). */
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isJailed(player)) {
            LAST.put(player.getUUID(), clock.getAsLong());
            OUTSIDE.remove(player.getUUID());
        }
    }

    /** Déconnexion : crédite jusqu'à l'instant, puis oublie. */
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Long last = LAST.remove(player.getUUID());
        OUTSIDE.remove(player.getUUID());
        if (last != null) {
            Detention.read(player).ifPresent(d -> Detention.write(player, d.withServed(
                    d.servedMillis() + Math.min(Math.max(0L, clock.getAsLong() - last), MAX_GAP_MILLIS))));
        }
    }

    /** La mort met fin à la peine, comme aux menottes ; la mise à terre non. */
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isJailed(player)) {
            release(player, CellRelease.DEATH, null);
        }
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        reset();
    }
}
