package dev.oneforallsurvival.hospital.xray;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.station.StationCatalog;
import dev.oneforallsurvival.hospital.station.StationKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Le cliché posé sur un négatoscope vide (lot M5, tâche 5) : une entité accrochée au bloc, qui garde l'objet cliché et le
 * dessine en image rétroéclairée ({@code ClicheRenderer}). Elle n'existe que tant que le bloc d'appui est un négatoscope
 * ({@link StationKind#LIGHT_BOX}) : bloc cassé, explosé ou remplacé, l'objet cliché tombe à sa place. Le contrôle se fait
 * toutes les {@value #CHECK_TICKS} ticks (le contrôle de {@link HangingEntity} tombe tous les 100 : trop tard pour rendre le
 * cliché tout de suite). Le serveur dit aussi, à chaque contrôle, si le négatoscope est alimenté : le client l'éclaire ou
 * l'éteint d'après cette donnée.
 *
 * <p>L'entité est posée dans le bloc même du négatoscope (une plaque mince, creuse devant elle) et regarde du côté où le
 * négatoscope regarde. Personne ne la frappe : elle part avec le bloc, ou par la reprise du médecin.
 */
public class ClicheFrameEntity extends HangingEntity {

    /** Intervalle, en ticks, du contrôle du bloc d'appui et du courant. */
    public static final int CHECK_TICKS = 5;

    private static final EntityDataAccessor<ItemStack> DATA_PLATE =
            SynchedEntityData.defineId(ClicheFrameEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Boolean> DATA_POWERED =
            SynchedEntityData.defineId(ClicheFrameEntity.class, EntityDataSerializers.BOOLEAN);

    public ClicheFrameEntity(EntityType<? extends ClicheFrameEntity> type, Level level) {
        super(type, level);
    }

    /** Un cadre au négatoscope de ce bloc, tourné du côté où le négatoscope regarde, avec ce cliché (une pile de 1). */
    public ClicheFrameEntity(Level level, BlockPos lightBox, Direction facing, ItemStack plate) {
        super(HospitalRegistry.CLICHE_FRAME.get(), level, lightBox);
        setDirection(facing);
        setPlate(plate);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(DATA_PLATE, ItemStack.EMPTY);
        entityData.define(DATA_POWERED, false);
    }

    /** L'objet cliché que porte le cadre (une copie : la pile du cadre ne se modifie pas de l'extérieur). */
    public ItemStack plate() {
        return entityData.get(DATA_PLATE).copy();
    }

    private void setPlate(ItemStack stack) {
        ItemStack one = stack.copy();
        one.setCount(1);
        entityData.set(DATA_PLATE, one);
    }

    /** Ce que le cliché montre, lu sur l'objet ; vide pour une pile sans image. */
    public java.util.Optional<ClicheData> data() {
        return ClicheData.of(entityData.get(DATA_PLATE));
    }

    /** Le négatoscope est-il alimenté (donnée suivie par le serveur, lue par le rendu) ? */
    public boolean isPowered() {
        return entityData.get(DATA_POWERED);
    }

    /** Dit au cadre si son négatoscope est alimenté (le serveur le rafraîchit tous les {@value #CHECK_TICKS} ticks). */
    public void refreshPower() {
        boolean now = PoweredRooms.isPowered(level(), getPos());
        if (now != isPowered()) {
            entityData.set(DATA_POWERED, now);
        }
    }

    @Override
    public int getWidth() {
        return 16;
    }

    @Override
    public int getHeight() {
        return 16;
    }

    /** Tient tant que son bloc est un négatoscope. */
    @Override
    public boolean survives() {
        Level level = level();
        if (!level.isLoaded(getPos())) {
            return true;
        }
        return StationCatalog.kindOf(level.getBlockState(getPos())).orElse(null) == StationKind.LIGHT_BOX;
    }

    @Override
    public void tick() {
        if (!level().isClientSide && !isRemoved() && tickCount % CHECK_TICKS == 0) {
            if (!survives()) {
                discard();
                dropItem(null);
                return;
            }
            refreshPower();
        }
        super.tick();
    }

    /** Le cliché tombe à la place du cadre (jamais sous une cause qui ne le laisse pas : le cadre n'a pas de coup à encaisser). */
    @Override
    public void dropItem(Entity from) {
        ItemStack stack = plate();
        if (!stack.isEmpty() && !level().isClientSide) {
            spawnAtLocation(stack);
        }
        setPlate(ItemStack.EMPTY);
    }

    /** Reprise par le médecin : l'objet est rendu sans tomber, le cadre part. */
    public ItemStack removeForTaking() {
        ItemStack stack = plate();
        setPlate(ItemStack.EMPTY);
        discard();
        return stack;
    }

    /** Le côté où regarde le cadre part avec le paquet d'ajout (le jeu ne le fait pas pour un {@link HangingEntity} nu). */
    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this, direction.get3DDataValue(), getPos());
    }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        setDirection(Direction.from3DDataValue(packet.getData()));
    }

    @Override
    public void playPlacementSound() {}

    /** Un cadre ne se casse pas à la main ni par un tir : seul le bloc d'appui ou le vide le fait partir. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isRemoved() || level().isClientSide) {
            return false;
        }
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            discard();
            dropItem(source.getEntity());
            return true;
        }
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("Plate", entityData.get(DATA_PLATE).save(new CompoundTag()));
        // Le jeu ne garde que la position d'un cadre nu : sans son côté, il revient tourné au sud.
        tag.putByte("Facing", (byte) direction.get3DDataValue());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setPlate(ItemStack.of(tag.getCompound("Plate")));
        Direction facing = Direction.from3DDataValue(tag.getByte("Facing"));
        if (tag.contains("Facing") && facing.getAxis().isHorizontal()) {
            setDirection(facing);
        }
    }
}
