package dev.oneforallsurvival.medical;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Le plâtre médical (cahier du médecin, 37) : soin réservé au médecin, qui lance la consolidation d'une fracture. L'objet
 * ne fait rien seul : son geste vient des données {@code medical_items} et passe par le soin ciblé du mod.
 */
public final class CastItem extends Item {

    public CastItem(Properties properties) {
        super(properties.stacksTo(16));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.medical_cast").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.medical_cast.use")
                .withStyle(ChatFormatting.GRAY));
    }
}
