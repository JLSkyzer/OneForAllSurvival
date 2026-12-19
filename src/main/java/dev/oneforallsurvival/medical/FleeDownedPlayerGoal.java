package dev.oneforallsurvival.medical;

import java.util.EnumSet;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;

/**
 * Un monstre à moins de {@link DownedRules#FLEE_RADIUS} blocs d'un joueur à terre s'éloigne de lui (19/12/2026). Objectif
 * de déplacement ajouté côté serveur à chaque {@link Monster} qui arrive dans le monde, une seule fois, priorité 1 (avant
 * l'attaque et la flânerie), un peu plus vite que la marche. Il ne touche ni aux mobs qui ne sont pas des monstres (loup,
 * golem : ils perdent seulement leur cible, voir {@link DownedService}), ni à ceux qui n'ont pas de navigation, ni aux
 * autres mods : un monstre d'un autre mod reçoit le même objectif, rien de plus. Le réglage {@code downedMobsFlee} le coupe
 * (relu à chaque essai : pas besoin de redémarrer).
 */
public final class FleeDownedPlayerGoal extends Goal {

    /** Un peu plus vite que la marche (1,0). */
    static final double SPEED = 1.25;
    /** Le danger est regardé toutes les ce nombre de tics, pas à chaque tic. */
    private static final int CHECK_TICKS = 10;

    private final PathfinderMob mob;
    @Nullable
    private Path path;
    private int nextCheck;

    public FleeDownedPlayerGoal(PathfinderMob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    /** Le joueur à terre le plus proche à portée de fuite de ce mob, si le réglage est actif. */
    public static Optional<ServerPlayer> threat(Mob mob) {
        if (!(mob.level() instanceof ServerLevel level) || !MedicalConfig.downedMobsFlee()) {
            return Optional.empty();
        }
        ServerPlayer nearest = null;
        double best = Double.MAX_VALUE;
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || !DownedService.isDowned(player)) {
                continue;
            }
            double distance = player.distanceToSqr(mob);
            if (distance < best && DownedRules.shouldFlee(true, true, distance, DownedRules.FLEE_RADIUS)) {
                nearest = player;
                best = distance;
            }
        }
        return Optional.ofNullable(nearest);
    }

    /** Ce mob a-t-il déjà cet objectif ? */
    public static boolean hasGoal(Mob mob) {
        return mob.goalSelector.getAvailableGoals().stream().anyMatch(w -> w.getGoal() instanceof FleeDownedPlayerGoal);
    }

    /** Un monstre qui arrive dans un monde du serveur reçoit l'objectif (une seule fois). */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Monster monster)
                || monster.getNavigation() == null || hasGoal(monster)) {
            return;
        }
        monster.goalSelector.addGoal(1, new FleeDownedPlayerGoal(monster));
    }

    @Override
    public boolean canUse() {
        if (mob.tickCount < nextCheck) {
            return false;
        }
        nextCheck = mob.tickCount + CHECK_TICKS;
        Optional<ServerPlayer> from = threat(mob);
        if (from.isEmpty()) {
            return false;
        }
        Vec3 away = DefaultRandomPos.getPosAway(mob, 16, 7, from.get().position());
        if (away == null || from.get().distanceToSqr(away) < from.get().distanceToSqr(mob)) {
            return false;
        }
        path = mob.getNavigation().createPath(away.x, away.y, away.z, 0);
        return path != null;
    }

    @Override
    public boolean canContinueToUse() {
        return !mob.getNavigation().isDone() && threat(mob).isPresent();
    }

    @Override
    public void start() {
        mob.getNavigation().moveTo(path, SPEED);
    }

    @Override
    public void tick() {
        mob.getNavigation().setSpeedModifier(SPEED);
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        path = null;
    }
}
