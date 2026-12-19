package dev.oneforallsurvival.medical;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.ItemStack;

/**
 * « Convalescence » (cahier, 45) : ce qui suit tout relevage. Un simple avertissement, comme « Blessé » : seul le
 * sprint est plus lent ({@link WoundedSprint}). Sa durée est le temps qu'il reste, décompté connecté et sauvé avec le joueur. Posé par
 * {@link DownedService#revive} seulement ; ni le lait ni les pilules ne l'enlèvent ({@link MedicalEffects}). Avec « Blessé »,
 * le sprint n'est ralenti qu'une fois.
 */
public final class ConvalescentEffect extends MobEffect {

    public ConvalescentEffect() {
        super(MobEffectCategory.HARMFUL, 0x9A8F5C);
    }

    @Override
    public List<ItemStack> getCurativeItems() {
        return new ArrayList<>();
    }
}
