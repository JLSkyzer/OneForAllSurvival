package dev.oneforallsurvival.mixin;

import dev.oneforallsurvival.hospital.sterile.Sterility;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * La réparation à l'établi rend un objet neuf, sans ses marques : deux scalpels sales y ressortaient stériles, sans
 * autoclave. Un instrument sale dans la grille, et il n'y a plus de réparation.
 */
@Mixin(RepairItemRecipe.class)
public abstract class RepairItemRecipeMixin {

    @Inject(method = "matches(Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/world/level/Level;)Z",
            at = @At("RETURN"), cancellable = true)
    private void oneforallsurvival$dirtyInstrumentsDoNotRepair(CraftingContainer grid, Level level,
            CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ()) {
            return;
        }
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
            if (Sterility.isDirty(grid.getItem(slot))) {
                result.setReturnValue(false);
                return;
            }
        }
    }
}
