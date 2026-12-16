package dev.oneforallsurvival.casino;

import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/**
 * Le PNJ du casino (features 112 et 113) : vendeur ou racheteur de jetons, relié à un coffre de casino dès son apparition.
 * Invulnérable et immobile (sans intelligence), il ne disparaît jamais seul. Son nom et son apparence se règlent par
 * commande. Un clic droit ouvre l'écran d'échange ({@link CasinoShopMenu}) ; le serveur fait tout le reste.
 */
public final class CasinoNpcEntity extends Mob {

    public static final int VENDOR = 0;
    public static final int BUYER = 1;
    /** Les apparences : le villageois et le colporteur (textures du jeu). */
    public static final int LOOKS = 2;
    /** Distance maximale d'un joueur à son PNJ pour échanger, au carré (6 blocs). */
    public static final double MAX_DISTANCE_SQR = 36.0D;

    private static final EntityDataAccessor<Integer> DATA_KIND =
            SynchedEntityData.defineId(CasinoNpcEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_LOOK =
            SynchedEntityData.defineId(CasinoNpcEntity.class, EntityDataSerializers.INT);

    @Nullable
    private String casino;

    public CasinoNpcEntity(EntityType<? extends CasinoNpcEntity> type, Level level) {
        super(type, level);
        setInvulnerable(true);
        setPersistenceRequired();
        setNoAi(true);
        setCustomNameVisible(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0D).add(Attributes.MOVEMENT_SPEED, 0.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DATA_KIND, VENDOR);
        entityData.define(DATA_LOOK, 0);
    }

    public int kind() {
        return entityData.get(DATA_KIND);
    }

    public int look() {
        return entityData.get(DATA_LOOK);
    }

    public void setLook(int look) {
        entityData.set(DATA_LOOK, Math.floorMod(look, LOOKS));
    }

    @Nullable
    public String casino() {
        return casino;
    }

    /** Le nom affiché par défaut du genre de PNJ. */
    public static Component defaultName(int kind) {
        return Component.translatable("entity.oneforallsurvival.casino_npc." + (kind == BUYER ? "buyer" : "vendor"));
    }

    /** Fait apparaître un PNJ relié à ce casino. */
    public static CasinoNpcEntity spawn(ServerLevel level, Vec3 pos, float yaw, int kind, String casino) {
        CasinoNpcEntity npc = CasinoRegistry.NPC.get().create(level);
        npc.casino = casino;
        npc.entityData.set(DATA_KIND, kind == BUYER ? BUYER : VENDOR);
        npc.setCustomName(defaultName(kind));
        npc.moveTo(pos.x, pos.y, pos.z, yaw, 0.0F);
        npc.setYHeadRot(yaw);
        npc.setYBodyRot(yaw);
        level.addFreshEntity(npc);
        return npc;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeLeashed(Player player) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // Invulnérable, sauf aux dégâts qui contournent l'invulnérabilité (/kill, le vide), comme tout PNJ.
        return super.hurt(source, amount);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            open(serverPlayer);
        }
        return InteractionResult.CONSUME;
    }

    private void open(ServerPlayer player) {
        Optional<String> name = casino == null ? Optional.empty()
                : CasinoAccounts.get(player.server).displayName(casino);
        if (name.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.oneforallsurvival.casino.npc.orphan"), true);
            return;
        }
        int id = getId();
        int kind = kind();
        String casinoName = name.get();
        NetworkHooks.openScreen(player,
                new SimpleMenuProvider((cid, inv, p) -> new CasinoShopMenu(cid, inv, id, kind, true),
                        Component.literal(casinoName)),
                buf -> {
                    buf.writeInt(id);
                    buf.writeInt(kind);
                });
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (casino != null) {
            tag.putString("Casino", casino);
        }
        tag.putInt("Kind", kind());
        tag.putInt("Look", look());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        casino = tag.contains("Casino") ? tag.getString("Casino") : null;
        entityData.set(DATA_KIND, tag.getInt("Kind") == BUYER ? BUYER : VENDOR);
        setLook(tag.getInt("Look"));
        setNoAi(true);
        setInvulnerable(true);
    }
}
