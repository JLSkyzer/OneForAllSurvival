package dev.oneforallsurvival.companion;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/** Suivre son joueur : s'approcher quand il s'éloigne, courir quand il est loin, le rejoindre d'un bond quand il est très loin. */
final class CompanionFollowGoal extends Goal {

    private final CompanionEntity mob;
    private final double speed;
    private final float startDistance;
    private final float stopDistance;
    private final float teleportDistance;
    private ServerPlayer target;
    private int recalcDelay;

    CompanionFollowGoal(CompanionEntity mob, double speed, float startDistance, float stopDistance, float teleportDistance) {
        this.mob = mob;
        this.speed = speed;
        this.startDistance = startDistance;
        this.stopDistance = stopDistance;
        this.teleportDistance = teleportDistance;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        ServerPlayer player = mob.ownerPlayer();
        if (player == null || player.isSpectator() || player.level() != mob.level()) {
            return false;
        }
        if (mob.distanceToSqr(player) < startDistance * startDistance) {
            return false;
        }
        target = player;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return target != null && target.isAlive() && target.level() == mob.level()
                && mob.distanceToSqr(target) > stopDistance * stopDistance;
    }

    @Override
    public void start() {
        recalcDelay = 0;
    }

    @Override
    public void stop() {
        target = null;
        mob.getNavigation().stop();
    }

    @Override
    public void tick() {
        mob.getLookControl().setLookAt(target, 10.0F, mob.getMaxHeadXRot());
        if (--recalcDelay > 0) {
            return;
        }
        recalcDelay = adjustedTickDelay(10);
        double distanceSqr = mob.distanceToSqr(target);
        if (distanceSqr >= teleportDistance * teleportDistance) {
            teleportToTarget();
            return;
        }
        PathNavigation navigation = mob.getNavigation();
        double pace = distanceSqr > 100.0D ? speed * 1.35D : speed;
        if (!navigation.moveTo(target, pace) && distanceSqr > 64.0D) {
            teleportToTarget();   // aucun chemin et toujours loin : il vous rejoint
        }
    }

    private void teleportToTarget() {
        BlockPos center = target.blockPosition();
        for (int i = 0; i < 14; i++) {
            int dx = mob.getRandom().nextInt(7) - 3;
            int dz = mob.getRandom().nextInt(7) - 3;
            if (Math.abs(dx) < 2 && Math.abs(dz) < 2) {
                continue;
            }
            if (tryTeleportTo(center.getX() + dx, center.getY(), center.getZ() + dz)) {
                return;
            }
        }
        mob.moveTo(target.getX(), target.getY(), target.getZ(), mob.getYRot(), mob.getXRot());
        mob.getNavigation().stop();
    }

    private boolean tryTeleportTo(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        BlockPathTypes below = WalkNodeEvaluator.getBlockPathTypeStatic(mob.level(), pos.mutable().move(0, -1, 0));
        if (below != BlockPathTypes.WALKABLE) {
            return false;
        }
        if (!mob.level().noCollision(mob, mob.getBoundingBox().move(pos.getX() + 0.5D - mob.getX(), pos.getY() - mob.getY(),
                pos.getZ() + 0.5D - mob.getZ()))) {
            return false;
        }
        mob.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, mob.getYRot(), mob.getXRot());
        mob.getNavigation().stop();
        return true;
    }
}
