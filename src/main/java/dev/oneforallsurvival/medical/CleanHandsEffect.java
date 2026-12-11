package dev.oneforallsurvival.medical;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.ItemStack;

/** « Mains propres » : posée par un lavage ({@link HandWashing}). */
public final class CleanHandsEffect extends MobEffect {

    public CleanHandsEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xA8DDE8);
    }

    @Override
    public List<ItemStack> getCurativeItems() {
        return new ArrayList<>();
    }
}
