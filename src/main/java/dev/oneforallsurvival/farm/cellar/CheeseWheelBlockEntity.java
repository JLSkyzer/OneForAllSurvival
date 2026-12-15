package dev.oneforallsurvival.farm.cellar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * L'âge d'une meule posée : un cumul de ticks du monde, mis à jour à chaque lecture ({@link #settle}) avec la lumière du
 * moment (double dans un endroit sombre et frais). Rien ne tourne en boucle : une meule déchargée retrouve son âge à son
 * retour (écart écoulé depuis la dernière lecture, à la lumière d'alors), et serveur éteint le temps du monde ne court pas.
 */
public final class CheeseWheelBlockEntity extends BlockEntity {

    private static final String TAG_AGE = "age";
    private static final String TAG_LAST = "last";

    /** Âge cumulé en ticks d'affinage. */
    private long age;
    /** Marque « pas de date » : une vraie date peut être négative quand les essais reculent l'horloge. */
    private static final long UNSET = Long.MIN_VALUE;

    /** Date du monde de la dernière lecture ; {@link #UNSET} tant que la meule n'a pas été lue dans un monde. */
    private long last = UNSET;

    public CheeseWheelBlockEntity(BlockPos pos, BlockState state) {
        super(CellarRegistry.CHEESE_WHEEL_BE.get(), pos, state);
    }

    public long age() {
        return age;
    }

    /** Essais : vieillit la meule de {@code ticks} d'affinage d'un coup. */
    public void addAge(long ticks) {
        age += Math.max(0, ticks);
        setChanged();
        syncStage();
    }

    /** Essais : la dernière lecture recule de {@code ticks}, comme si ce temps du monde s'était écoulé depuis. */
    public void rewind(long ticks) {
        if (last != UNSET) {
            last -= ticks;
        }
        setChanged();
    }

    public CheeseStage stage() {
        return CellarRules.stage(age, CellarConfig.agedAfterTicks(), CellarConfig.oldAfterTicks());
    }

    /** Cumule l'âge depuis la dernière lecture, à la lumière de maintenant, puis met l'étage du bloc à jour. */
    public void settle() {
        if (level == null || level.isClientSide) {
            return;
        }
        long now = level.getGameTime();
        if (last == UNSET) {
            last = now;
        }
        boolean dark = CellarRules.isDark(level.getBrightness(LightLayer.BLOCK, worldPosition),
                level.getBrightness(LightLayer.SKY, worldPosition), CellarConfig.darkLightMax());
        long step = CellarRules.agingStep(now - last, dark, CellarConfig.darkFactor());
        age = step > Long.MAX_VALUE - age ? Long.MAX_VALUE : age + step;
        last = now;
        setChanged();
        syncStage();
    }

    private void syncStage() {
        if (level == null || level.isClientSide) {
            return;
        }
        BlockState current = getBlockState();
        if (current.getBlock() instanceof CheeseWheelBlock && current.getValue(CheeseWheelBlock.STAGE) != stage()) {
            level.setBlock(worldPosition, current.setValue(CheeseWheelBlock.STAGE, stage()), 3);
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, CheeseWheelBlockEntity be) {
        if (level.getGameTime() % 40 == Math.floorMod(pos.hashCode(), 40)) {
            be.settle();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putLong(TAG_AGE, age);
        tag.putLong(TAG_LAST, last);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        age = tag.getLong(TAG_AGE);
        // Un âge venu de l'objet (BlockEntityTag) n'a pas de dernière lecture : elle part de la pose.
        last = tag.contains(TAG_LAST) ? tag.getLong(TAG_LAST) : UNSET;
    }
}
