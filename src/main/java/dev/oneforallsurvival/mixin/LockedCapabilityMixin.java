package dev.oneforallsurvival.mixin;

import dev.oneforallsurvival.police.lock.LockedItemHandler;
import dev.oneforallsurvival.police.lock.Locks;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Trémies, wagonnets à trémie, entonnoirs et tuyaux prennent par la capacité d'objets du bloc (Forge l'ajoute aux
 * coffres et aux tonneaux) : sous serrure, elle n'en laisse rien sortir. La capacité reste présente, sinon la trémie
 * vanilla retomberait sur le {@code Container} et viderait le coffre quand même.
 */
@Mixin({ChestBlockEntity.class, BaseContainerBlockEntity.class})
public abstract class LockedCapabilityMixin {

    @Unique
    private LazyOptional<?> oneforall$source;

    @Unique
    private LazyOptional<IItemHandler> oneforall$locked;

    @Inject(method = "getCapability", at = @At("RETURN"), cancellable = true, remap = false)
    private <T> void oneforall$guard(Capability<T> capability, Direction side,
            CallbackInfoReturnable<LazyOptional<T>> cir) {
        Object self = this;
        if (capability != ForgeCapabilities.ITEM_HANDLER
                || !(self instanceof ChestBlockEntity || self instanceof BarrelBlockEntity)) {
            return;
        }
        LazyOptional<T> original = cir.getReturnValue();
        if (!original.isPresent()) {
            return;
        }
        if (oneforall$locked == null || oneforall$source != original || !oneforall$locked.isPresent()) {
            IItemHandler inner = (IItemHandler) original.orElseThrow(IllegalStateException::new);
            BlockEntity be = (BlockEntity) self;
            LazyOptional<IItemHandler> wrapped = LazyOptional.of(() -> new LockedItemHandler(inner,
                    () -> be.getLevel() instanceof ServerLevel level && Locks.isShut(level, be.getBlockPos())));
            original.addListener(gone -> wrapped.invalidate());
            oneforall$source = original;
            oneforall$locked = wrapped;
        }
        cir.setReturnValue(oneforall$locked.cast());
    }
}
