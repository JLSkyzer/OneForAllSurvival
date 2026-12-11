package dev.oneforallsurvival.medical;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.ItemStack;

/**
 * « Garrot » : la vue d'un membre sous garrot ({@link WoundViews}). La gêne de marche et d'attaque est posée en
 * modificateurs d'attribut, celle du minage par {@link LimbStrainEffect}.
 */
public final class TourniquetEffect extends MobEffect {

    public TourniquetEffect() {
        super(MobEffectCategory.HARMFUL, 0xB08A52);
    }

    @Override
    public List<ItemStack> getCurativeItems() {
        return new ArrayList<>();
    }
}
