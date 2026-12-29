package dev.oneforallsurvival.companion;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Un compagnon : il suit son joueur comme un chien, ne se bat jamais et ne subit rien. Il n'existe que tant que son
 * joueur est en ligne, et apparaît ou disparaît par {@code /compagnon} ({@link CompanionManager#toggle}).
 */
public final class CompanionEntity extends PathfinderMob {

    private static final EntityDataAccessor<Integer> DATA_KIND =
            SynchedEntityData.defineId(CompanionEntity.class, EntityDataSerializers.INT);
    private static final String TAG_KIND = "Kind";
    private static final String TAG_OWNER = "Owner";
    /** Vérification du propriétaire : tous les dix tics suffit. */
    private static final int OWNER_CHECK_PERIOD = 10;

    @Nullable
    private UUID owner;

    public CompanionEntity(EntityType<? extends CompanionEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCustomNameVisible(false);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.3D)
                .add(Attributes.FOLLOW_RANGE, 32.0D);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new CompanionFollowGoal(this, 1.1D, 4.0F, 2.5F, 18.0F));
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(3, new RandomLookAroundGoal(this));
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DATA_KIND, 0);
    }

    public CompanionKind kind() {
        return CompanionKind.byOrdinal(entityData.get(DATA_KIND));
    }

    public void setKind(CompanionKind kind) {
        entityData.set(DATA_KIND, kind.ordinal());
        refreshDimensions();
    }

    @Nullable
    public UUID ownerId() {
        return owner;
    }

    public void setOwner(@Nullable UUID owner) {
        this.owner = owner;
    }

    /** Le joueur suivi, s'il est en ligne ; côté client, toujours nul. */
    @Nullable
    public ServerPlayer ownerPlayer() {
        if (owner == null || !(level() instanceof ServerLevel serverLevel)) {
            return null;
        }
        return serverLevel.getServer().getPlayerList().getPlayer(owner);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_KIND.equals(key)) {
            refreshDimensions();
        }
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        CompanionKind kind = kind();
        return EntityDimensions.scalable(kind.width(), kind.height());
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions dimensions) {
        return dimensions.height * 0.92F;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt(TAG_KIND, kind().ordinal());
        if (owner != null) {
            tag.putUUID(TAG_OWNER, owner);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(DATA_KIND, CompanionKind.byOrdinal(tag.getInt(TAG_KIND)).ordinal());
        owner = tag.hasUUID(TAG_OWNER) ? tag.getUUID(TAG_OWNER) : null;
        refreshDimensions();
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (tickCount % OWNER_CHECK_PERIOD != 0) {
            return;
        }
        ServerPlayer player = ownerPlayer();
        if (player == null || !player.isAlive()) {
            discard();   // son joueur est parti : un compagnon ne reste jamais seul dans le monde
        } else if (player.level() != level()) {
            CompanionManager.followAcrossDimension(player, this);
        }
    }

    // -- Il ne subit rien et ne gêne personne ----------------------------------------------------------------------

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean canBeHitByProjectile() {
        return false;
    }

    @Override
    public boolean canBeLeashed(Player player) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceSqr) {
        return false;
    }

    /** Le chapeau et les nattes dépassent de la boîte : on l'élargit pour qu'ils ne disparaissent pas au bord de l'écran. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(0.7D, 0.2D, 0.7D);
    }

    /** Un joueur ne gêne pas son compagnon : il se pose à côté de lui, jamais dans un mur. */
    public void placeNear(ServerPlayer player) {
        Vec3 base = player.position();
        float yaw = player.getYRot();
        for (int i = 0; i < 8; i++) {
            double angle = Math.toRadians(yaw + 180.0D + (kind().ordinal() - 1.5D) * 80.0D + i * 45.0D);
            Vec3 candidate = base.add(-Math.sin(angle) * 1.4D, 0.0D, Math.cos(angle) * 1.4D);
            moveTo(candidate.x, candidate.y, candidate.z, yaw, 0.0F);
            if (level().noCollision(this)) {
                return;
            }
        }
        moveTo(base.x, base.y, base.z, yaw, 0.0F);
    }
}
