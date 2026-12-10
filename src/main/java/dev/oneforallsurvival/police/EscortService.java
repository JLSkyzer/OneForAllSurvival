package dev.oneforallsurvival.police;

import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.role.RoleGate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * L'escorte d'un menotté (lot P1, tâche 6) : un policier, un seul escorté. Au-delà de {@code escortPullDistance} blocs,
 * l'escorté est tiré vers lui (mouvement envoyé à son propre client, fait F3) ; resté à plus de
 * {@code escortSnapDistance} blocs pendant 2 s, ou le policier parti dans une autre dimension, il est replacé près de lui
 * sur une case sûre. L'escorte finit au second clic, quand les menottes s'ouvrent, quand l'un des deux se déconnecte, ou
 * quand le policier meurt, est mis à terre, menotté ou perd le rôle.
 *
 * <p>En mémoire seulement (rien à relire après un redémarrage). Fil du serveur.
 */
public final class EscortService {

    /** Le résultat d'un clic d'escorte. */
    public enum Outcome { STARTED, STOPPED, NOT_ALLOWED, NOT_CUFFED, BUSY }

    private static final String KEY = PoliceRestraints.KEY;
    /**
     * Un clic droit gardé enfoncé se répète tous les 4 tics : en deçà de cet écart depuis le clic précédent, c'est le même
     * geste, sinon l'escorte s'arrêterait aussitôt commencée.
     */
    private static final int CLICK_GAP_TICKS = 6;
    /** Hauteurs essayées autour du policier, la sienne d'abord. */
    private static final int[] SPOT_HEIGHTS = {0, 1, -1, 2, -2};
    private static final int SPOT_RADIUS = 2;

    private static final class Escort {
        private final ServerPlayer police;
        private final ServerPlayer target;
        private int farTicks;

        private Escort(ServerPlayer police, ServerPlayer target) {
            this.police = police;
            this.target = target;
        }
    }

    /** Par policier. */
    private static final Map<UUID, Escort> ESCORTS = new LinkedHashMap<>();
    private static final Map<UUID, Integer> LAST_CLICK = new HashMap<>();

    private EscortService() {}

    // --- Lecture ---------------------------------------------------------------------------------------------------

    /** Le menotté que ce policier escorte. */
    public static Optional<UUID> escortOf(UUID police) {
        Escort escort = ESCORTS.get(police);
        return escort == null ? Optional.empty() : Optional.of(escort.target.getUUID());
    }

    /** Le policier qui escorte ce menotté. */
    public static Optional<UUID> escortOfCuffed(UUID cuffed) {
        return ESCORTS.entrySet().stream().filter(e -> e.getValue().target.getUUID().equals(cuffed))
                .map(Map.Entry::getKey).findFirst();
    }

    /** Pour les essais et l'arrêt du serveur : oublie tout, sans journal. */
    public static void reset() {
        ESCORTS.clear();
        LAST_CLICK.clear();
    }

    // --- Commencer et finir ----------------------------------------------------------------------------------------

    /**
     * Le clic droit main vide d'un joueur sur un autre. Vrai si le clic concerne l'escorte (la personne est menottée, ou
     * déjà escortée par celui qui clique) ; sinon rien ne se passe.
     */
    static boolean click(ServerPlayer police, ServerPlayer target) {
        boolean mine = escortOf(police.getUUID()).filter(target.getUUID()::equals).isPresent();
        if (!mine && !Restraint.isCuffed(target)) {
            return false;
        }
        int now = police.server.getTickCount();
        Integer last = LAST_CLICK.put(police.getUUID(), now);
        if (last == null || now - last >= CLICK_GAP_TICKS) {
            toggle(police, target);
        }
        return true;
    }

    /** Commence l'escorte de {@code cuffed}, ou la termine si ce policier l'escorte déjà. */
    public static Outcome toggle(ServerPlayer police, ServerPlayer cuffed) {
        if (police == cuffed || !RoleGate.requirePolice(police) || DownedService.isDowned(police)
                || PoliceRestraints.level(police) != RestraintRules.Level.FREE) {
            return Outcome.NOT_ALLOWED;
        }
        Escort mine = ESCORTS.get(police.getUUID());
        if (mine != null && mine.target.getUUID().equals(cuffed.getUUID())) {
            end(police.getUUID(), "lâché par le policier");
            return Outcome.STOPPED;
        }
        if (!PoliceRestraints.mayAct(police, cuffed)) {
            return Outcome.NOT_ALLOWED;
        }
        if (!Restraint.isCuffed(cuffed)) {
            return Outcome.NOT_CUFFED;
        }
        Component name = PoliceLog.visibleName(cuffed);
        if (mine != null) {
            police.displayClientMessage(Component.translatable(KEY + "escort_busy_police"), true);
            return Outcome.BUSY;
        }
        if (escortOfCuffed(cuffed.getUUID()).isPresent()) {
            police.displayClientMessage(Component.translatable(KEY + "escort_busy_target", name), true);
            return Outcome.BUSY;
        }
        if (police.level() != cuffed.level() || police.distanceTo(cuffed) > PoliceConfig.actionReach()) {
            police.displayClientMessage(Component.translatable(KEY + "too_far", name), true);
            return Outcome.NOT_ALLOWED;
        }
        ESCORTS.put(police.getUUID(), new Escort(police, cuffed));
        cuffed.stopRiding();
        if (cuffed.isSleeping()) {
            cuffed.stopSleeping();
        }
        RestraintService.sync(cuffed);
        PoliceLog.gesture(police, cuffed, PoliceAction.ESCORT_START, "escorte commencée");
        police.sendSystemMessage(Component.translatable(KEY + "escort_started", name));
        cuffed.sendSystemMessage(Component.translatable(KEY + "escort_started_you", police.getDisplayName()));
        return Outcome.STARTED;
    }

    /** Les menottes viennent de s'ouvrir : l'escorte de cette personne finit. */
    static void released(ServerPlayer cuffed) {
        escortOfCuffed(cuffed.getUUID()).ifPresent(police -> end(police, "menottes ouvertes"));
    }

    /** Retire l'escorte de ce policier : journal, casier, avis aux deux, état du client de l'escorté. */
    private static void end(UUID policeId, String detail) {
        Escort escort = ESCORTS.remove(policeId);
        if (escort == null) {
            return;
        }
        MinecraftServer server = escort.police.server;
        ServerPlayer police = Optional.ofNullable(server.getPlayerList().getPlayer(policeId)).orElse(escort.police);
        ServerPlayer target = Optional.ofNullable(server.getPlayerList().getPlayer(escort.target.getUUID()))
                .orElse(escort.target);
        RestraintService.sync(target);
        PoliceLog.gesture(police, target, PoliceAction.ESCORT_END, "fin d'escorte (" + detail + ")");
        police.sendSystemMessage(Component.translatable(KEY + "escort_ended", PoliceLog.visibleName(target)));
        target.sendSystemMessage(Component.translatable(KEY + "escort_ended_you", police.getDisplayName()));
    }

    // --- Chaque tic ------------------------------------------------------------------------------------------------

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            tick(event.getServer());
        }
    }

    public static void tick(MinecraftServer server) {
        // Copie : une escorte qui finit quitte la table pendant le parcours.
        for (UUID policeId : new ArrayList<>(ESCORTS.keySet())) {
            Escort escort = ESCORTS.get(policeId);
            if (escort == null) {
                continue;
            }
            ServerPlayer police = server.getPlayerList().getPlayer(policeId);
            ServerPlayer target = server.getPlayerList().getPlayer(escort.target.getUUID());
            if (police == null) {
                end(policeId, "le policier est parti");
            } else if (target == null || !target.isAlive() || !Restraint.isCuffed(target)) {
                end(policeId, "la personne escortée n'est plus là");
            } else if (!police.isAlive() || DownedService.isDowned(police) || Restraint.isCuffed(police)
                    || !RoleGate.canDoPoliceWork(police)) {
                end(policeId, "le policier ne peut plus escorter");
            } else {
                follow(escort, police, target);
            }
        }
    }

    private static void follow(Escort escort, ServerPlayer police, ServerPlayer target) {
        if (target.level() != police.level()) {
            replace(police, target);
            escort.farTicks = 0;
            return;
        }
        double distance = police.position().distanceTo(target.position());
        escort.farTicks = distance > PoliceConfig.escortSnapDistance() ? escort.farTicks + 1 : 0;
        switch (EscortRules.step(distance, escort.farTicks)) {
            case SNAP -> {
                if (replace(police, target)) {
                    escort.farTicks = 0;
                } else {
                    pull(police, target, distance);
                }
            }
            case PULL -> pull(police, target, distance);
            case NONE -> { }
        }
    }

    /**
     * Tire l'escorté vers le policier. Seulement quand il a un appui (sol, eau, échelle) : un mouvement envoyé à chaque tic
     * à un joueur en l'air le ferait planer.
     */
    private static void pull(ServerPlayer police, ServerPlayer target, double distance) {
        boolean floating = target.isInWater() || target.onClimbable();
        if (!target.onGround() && !floating) {
            return;
        }
        Vec3 to = police.position().subtract(target.position());
        Vec3 flat = new Vec3(to.x, 0, to.z);
        Vec3 along = flat.lengthSqr() < 1e-6 ? Vec3.ZERO
                : flat.normalize().scale(EscortRules.pullSpeed(distance, PoliceConfig.escortPullDistance()));
        // Au sol : la petite chute d'un tic garde le client « au sol » ; une marche plus haute se saute.
        double y = floating ? Mth.clamp(to.y * 0.1, -0.15, 0.2) : to.y > 0.5 ? 0.42 : -0.0784;
        target.setDeltaMovement(along.x, y, along.z);
        target.hurtMarked = true;
    }

    // --- Replacer --------------------------------------------------------------------------------------------------

    /** Replace l'escorté près du policier. Faux s'il n'y a aucune place sûre : on réessaiera au tic suivant. */
    private static boolean replace(ServerPlayer police, ServerPlayer target) {
        Optional<Vec3> spot = spotNear(police, target);
        if (spot.isEmpty()) {
            return false;
        }
        boolean elsewhere = target.level() != police.level();
        Vec3 at = spot.get();
        target.stopRiding();
        target.setDeltaMovement(Vec3.ZERO);
        target.teleportTo(police.serverLevel(), at.x, at.y, at.z, target.getYRot(), target.getXRot());
        target.resetFallDistance();
        if (elsewhere) {
            RestraintService.sync(target);
        }
        return true;
    }

    /**
     * Une case sûre près du policier : sol plein, deux blocs libres, en vue de lui (jamais derrière un mur), d'abord dans
     * son dos. À défaut, la place même du policier s'il a un appui (une dalle, un bateau n'offrent pas de case pleine).
     */
    private static Optional<Vec3> spotNear(ServerPlayer police, ServerPlayer target) {
        ServerLevel level = police.serverLevel();
        BlockPos origin = police.blockPosition();
        Vec3 behind = police.position().subtract(Vec3.directionFromRotation(0, police.getYRot()).scale(1.5));
        List<BlockPos> candidates = new ArrayList<>();
        for (int dy : SPOT_HEIGHTS) {
            for (int dx = -SPOT_RADIUS; dx <= SPOT_RADIUS; dx++) {
                for (int dz = -SPOT_RADIUS; dz <= SPOT_RADIUS; dz++) {
                    if (dx != 0 || dz != 0) {
                        candidates.add(origin.offset(dx, dy, dz));
                    }
                }
            }
        }
        // Le tri est stable : à égalité, la hauteur du policier passe avant les autres.
        candidates.sort(Comparator.comparingDouble(pos -> Vec3.atBottomCenterOf(pos).distanceToSqr(behind)));
        for (BlockPos pos : candidates) {
            Vec3 at = Vec3.atBottomCenterOf(pos);
            BlockPos below = pos.below();
            BlockState floor = level.getBlockState(below);
            if (floor.isFaceSturdy(level, below, Direction.UP) && !floor.is(Blocks.MAGMA_BLOCK)
                    && passable(level, pos) && passable(level, pos.above())
                    && level.getWorldBorder().isWithinBounds(pos) && fits(level, target, at)
                    && inSight(police, police.getEyePosition(), at.add(0, 1.2, 0))
                    && inSight(police, police.position().add(0, 0.6, 0), at.add(0, 0.6, 0))) {
                return Optional.of(at);
            }
        }
        boolean supported = police.onGround() || police.isInWater() || police.isPassenger();
        return supported && fits(level, target, police.position()) ? Optional.of(police.position()) : Optional.empty();
    }

    /** Une case où se tenir sans mal : sans collision, sans fluide, ni feu, ni portail, ni neige poudreuse. */
    private static boolean passable(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty()
                && !state.is(BlockTags.FIRE) && !state.is(BlockTags.PORTALS) && !state.is(Blocks.POWDER_SNOW);
    }

    private static boolean fits(ServerLevel level, ServerPlayer target, Vec3 at) {
        return level.noCollision(target, target.getDimensions(Pose.STANDING).makeBoundingBox(at));
    }

    private static boolean inSight(ServerPlayer police, Vec3 from, Vec3 to) {
        return police.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, police))
                .getType() == HitResult.Type.MISS;
    }

    // --- Départs ---------------------------------------------------------------------------------------------------

    /** Une déconnexion, du policier ou de l'escorté, termine l'escorte aussitôt. */
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        end(id, "le policier est parti");
        escortOfCuffed(id).ifPresent(police -> end(police, "la personne escortée est partie"));
        LAST_CLICK.remove(id);
    }

    /** La mort du policier termine son escorte (il réapparaîtra vivant : le tic ne la verrait pas). */
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer police) {
            end(police.getUUID(), "le policier est mort");
        }
    }
}
