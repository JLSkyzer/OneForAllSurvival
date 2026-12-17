package dev.oneforallsurvival.substance;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.ItemStack;

/**
 * Un effet de statut des substances : affiché à l'inventaire avec sa durée. Le lait le lève, sauf pour la poussière
 * d'épave (le cahier : « on ne peut pas éviter la descente »).
 */
public class SubstanceEffect extends MobEffect {

    private final boolean milkLifts;

    public SubstanceEffect(MobEffectCategory category, int color, boolean milkLifts) {
        super(category, color);
        this.milkLifts = milkLifts;
    }

    @Override
    public List<ItemStack> getCurativeItems() {
        return milkLifts ? super.getCurativeItems() : new ArrayList<>();
    }
}
