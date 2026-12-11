package dev.oneforallsurvival.medical;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientMobEffectExtensions;

/**
 * Le porteur invisible de la gêne de minage d'un membre (garrot, fracture) : il n'y a pas d'attribut de vitesse de
 * minage, et le client calcule lui aussi l'avancée du minage. Son niveau dit la part perdue ({@link WoundViews}). Il ne
 * paraît ni à l'écran ni dans l'inventaire : une fracture cachée gêne sans se nommer.
 */
public final class LimbStrainEffect extends MobEffect {

    public LimbStrainEffect() {
        super(MobEffectCategory.HARMFUL, 0x808080);
    }

    @Override
    public List<ItemStack> getCurativeItems() {
        return new ArrayList<>();
    }

    @Override
    public void initializeClient(Consumer<IClientMobEffectExtensions> consumer) {
        consumer.accept(new IClientMobEffectExtensions() {
            @Override
            public boolean isVisibleInInventory(MobEffectInstance instance) {
                return false;
            }

            @Override
            public boolean isVisibleInGui(MobEffectInstance instance) {
                return false;
            }
        });
    }
}
