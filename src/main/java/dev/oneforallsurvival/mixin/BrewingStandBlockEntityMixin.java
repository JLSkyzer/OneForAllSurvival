package dev.oneforallsurvival.mixin;

import dev.oneforallsurvival.medical.BrewingGate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * L'alambic réservé au médecin : le support juge qu'il peut distiller, puis {@link BrewingGate} dit s'il le peut pour
 * celui qui l'a ouvert en dernier. La question n'est posée qu'au départ ({@code brewTime} nul : rien n'est brûlé si c'est
 * non) et au dernier tic ({@code brewTime} à 1 : le dernier joueur à l'avoir ouvert est relu).
 */
@Mixin(BrewingStandBlockEntity.class)
public abstract class BrewingStandBlockEntityMixin {

    @Shadow
    int brewTime;

    @Shadow
    private static boolean isBrewable(NonNullList<ItemStack> items) {
        throw new AssertionError();
    }

    @Redirect(method = "serverTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/BrewingStandBlockEntity;isBrewable(Lnet/minecraft/core/NonNullList;)Z"))
    private static boolean oneforallsurvival$reserveAuMedecin(NonNullList<ItemStack> items, Level level, BlockPos pos,
            BlockState state, BrewingStandBlockEntity stand) {
        if (!isBrewable(items)) {
            return false;
        }
        int left = ((BrewingStandBlockEntityMixin) (Object) stand).brewTime;
        return left > 1 || BrewingGate.allows(level, stand, items);
    }
}
