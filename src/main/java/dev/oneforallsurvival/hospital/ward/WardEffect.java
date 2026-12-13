package dev.oneforallsurvival.hospital.ward;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.ItemStack;

/**
 * Les deux icônes d'un bonus du lit (lot M6) : « Sous surveillance » et « Sous perfusion ». Elles ne font rien d'elles
 * mêmes ; le serveur les pose et les retire ({@link BedService}), ni le lait ni une pilule ne les enlèvent.
 */
public final class WardEffect extends MobEffect {

    public WardEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x7FC8A9);
    }

    @Override
    public List<ItemStack> getCurativeItems() {
        return new ArrayList<>();
    }
}
