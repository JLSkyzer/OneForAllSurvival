package dev.oneforallsurvival.medical;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.ItemStack;

/**
 * « Antalgique » : tant qu'il dure, les malus de First Aid ne se posent pas ({@link PillService}) et la gêne des
 * fractures est suspendue ({@link WoundViews}). Il ne guérit rien.
 */
public final class PainkillerEffect extends MobEffect {

    public PainkillerEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xE9E2F2);
    }

    @Override
    public List<ItemStack> getCurativeItems() {
        return new ArrayList<>();
    }
}
