package dev.oneforallsurvival.medical;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.ItemStack;

/** « Infecté » : la vue d'au moins une infection ({@link WoundViews}). Elle ne dit pas le stade. */
public final class InfectedEffect extends MobEffect {

    public InfectedEffect() {
        super(MobEffectCategory.HARMFUL, 0x7D8F3C);
    }

    @Override
    public List<ItemStack> getCurativeItems() {
        return new ArrayList<>();
    }
}
